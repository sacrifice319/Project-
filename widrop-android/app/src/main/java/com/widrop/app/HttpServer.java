package com.widrop.app;

import android.content.Context;
import android.database.Cursor;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Bağımlılıksız, küçük bir HTTP/1.1 sunucusu. iPhone (Safari) veya herhangi bir tarayıcı
 * aynı Wi-Fi ağı üzerinden bağlanıp dosya gönderip alabilir ve mesajlaşabilir.
 */
final class HttpServer {

    private final Context ctx;
    private final String token;
    private final String deviceName;
    private ServerSocket server;
    private ExecutorService pool;
    private volatile boolean running;

    HttpServer(Context ctx, String token, String deviceName) {
        this.ctx = ctx.getApplicationContext();
        this.token = token;
        this.deviceName = deviceName;
    }

    /** Sunucuyu başlatır ve dinlediği portu döndürür. */
    int start() throws IOException {
        IOException last = null;
        for (int port : new int[]{8080, 8888, 8000, 9090, 0}) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(port));
                server = s;
                break;
            } catch (IOException e) {
                last = e;
            }
        }
        if (server == null) throw last != null ? last : new IOException("Port açılamadı");
        running = true;
        pool = Executors.newCachedThreadPool();
        Thread t = new Thread(this::acceptLoop, "widrop-accept");
        t.start();
        return server.getLocalPort();
    }

    void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (IOException ignored) {}
        if (pool != null) pool.shutdownNow();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket s = server.accept();
                pool.execute(() -> handle(s));
            } catch (IOException e) {
                if (!running) return;
            }
        }
    }

    // ------------------------------------------------------------------ istek işleme

    private void handle(Socket sock) {
        try (Socket s = sock) {
            s.setSoTimeout(60_000);
            s.setTcpNoDelay(true);
            InputStream in = new BufferedInputStream(s.getInputStream(), 64 * 1024);
            OutputStream out = new BufferedOutputStream(s.getOutputStream(), 64 * 1024);

            String head = readHead(in);
            if (head == null) return;
            String[] lines = head.split("\r\n");
            String[] rl = lines[0].split(" ");
            if (rl.length < 2) return;
            String method = rl[0].toUpperCase(Locale.ROOT);
            String target = rl[1];

            Map<String, String> headers = new HashMap<>();
            for (int i = 1; i < lines.length; i++) {
                int c = lines[i].indexOf(':');
                if (c > 0) headers.put(lines[i].substring(0, c).trim().toLowerCase(Locale.ROOT),
                        lines[i].substring(c + 1).trim());
            }

            String path = target;
            String query = "";
            int q = target.indexOf('?');
            if (q >= 0) { path = target.substring(0, q); query = target.substring(q + 1); }
            Map<String, String> params = parseQuery(query);

            boolean authed = token.equals(params.get("k"));

            if ("100-continue".equalsIgnoreCase(headers.get("expect"))) {
                out.write("HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.flush();
            }

            if (method.equals("GET") && path.equals("/")) {
                if (authed) sendAsset(out, "index.html", "text/html; charset=utf-8");
                else sendText(out, 403, "text/html; charset=utf-8", LOCKED_PAGE);
            } else if (!authed) {
                sendText(out, 403, "text/plain; charset=utf-8", "Yetkisiz. Uygulamadaki QR kodunu okutun.");
            } else if (method.equals("GET") && path.equals("/api/state")) {
                sendState(out, parseInt(params.get("since"), 0));
            } else if (method.equals("POST") && path.equals("/api/upload")) {
                handleUpload(in, out, headers, params);
            } else if (method.equals("POST") && path.equals("/api/message")) {
                handleMessage(in, out, headers, params);
            } else if (method.equals("GET") && path.startsWith("/dl/")) {
                handleDownload(out, parseInt(path.substring(4), -1), "1".equals(params.get("inline")));
            } else {
                sendText(out, 404, "text/plain; charset=utf-8", "Bulunamadı");
            }
            out.flush();
        } catch (Exception ignored) {
            // bağlantı koptu vb.
        }
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(1024);
        int state = 0;
        while (b.size() < 32 * 1024) {
            int c = in.read();
            if (c < 0) return null;
            b.write(c);
            if ((state == 0 || state == 2) && c == '\r') state++;
            else if ((state == 1 || state == 3) && c == '\n') state++;
            else state = (c == '\r') ? 1 : 0;
            if (state == 4) {
                String s = b.toString("ISO-8859-1");
                return s.substring(0, s.length() - 4);
            }
        }
        return null;
    }

    private static Map<String, String> parseQuery(String q) {
        Map<String, String> m = new HashMap<>();
        if (q == null || q.isEmpty()) return m;
        for (String part : q.split("&")) {
            int e = part.indexOf('=');
            try {
                if (e < 0) m.put(URLDecoder.decode(part, "UTF-8"), "");
                else m.put(URLDecoder.decode(part.substring(0, e), "UTF-8"),
                        URLDecoder.decode(part.substring(e + 1), "UTF-8"));
            } catch (Exception ignored) {
            }
        }
        return m;
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (Exception e) { return def; }
    }

    private static long contentLength(Map<String, String> h) {
        try { return Long.parseLong(h.get("content-length")); } catch (Exception e) { return -1; }
    }

    // ------------------------------------------------------------------ uç noktalar

    private void sendState(OutputStream out, int since) throws IOException, JSONException {
        JSONObject o = new JSONObject();
        o.put("device", deviceName);
        JSONArray files = new JSONArray();
        for (Store.SharedFile f : Store.get().getFiles()) {
            JSONObject j = new JSONObject();
            j.put("id", f.id);
            j.put("name", f.name);
            j.put("size", f.size);
            j.put("mime", f.mime);
            files.put(j);
        }
        o.put("files", files);
        JSONArray msgs = new JSONArray();
        List<Store.Message> list = Store.get().getMessagesSince(since);
        for (Store.Message m : list) {
            JSONObject j = new JSONObject();
            j.put("id", m.id);
            j.put("from", m.from);
            j.put("text", m.text);
            j.put("time", m.time);
            msgs.put(j);
        }
        o.put("messages", msgs);
        sendText(out, 200, "application/json; charset=utf-8", o.toString());
    }

    private void handleUpload(InputStream in, OutputStream out, Map<String, String> h,
                              Map<String, String> params) throws IOException {
        long len = contentLength(h);
        if (len < 0) {
            sendText(out, 411, "text/plain; charset=utf-8", "Content-Length gerekli");
            return;
        }
        String name = params.get("name");
        if (name == null || name.isEmpty()) name = "dosya";
        final String shown = FileSaver.sanitize(name);
        String mime = h.get("content-type");
        try {
            FileSaver.save(ctx, name, mime, in, len, (done, total) ->
                    Store.get().setActivity("Alınıyor: " + shown + "  %" + (total > 0 ? done * 100 / total : 100)));
            Store.get().setActivity("Alındı: " + shown);
            sendText(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
        } catch (IOException e) {
            Store.get().setActivity("Hata: " + shown + " alınamadı");
            sendText(out, 500, "text/plain; charset=utf-8", "Kaydedilemedi: " + e.getMessage());
        }
    }

    private void handleMessage(InputStream in, OutputStream out, Map<String, String> h,
                               Map<String, String> params) throws IOException {
        long len = contentLength(h);
        if (len < 0 || len > 1024 * 1024) {
            sendText(out, 413, "text/plain; charset=utf-8", "Mesaj çok uzun");
            return;
        }
        ByteArrayOutputStream b = new ByteArrayOutputStream((int) len);
        FileSaver.copy(in, b, len, null);
        String text = b.toString("UTF-8").trim();
        String from = params.get("from");
        if (from == null || from.trim().isEmpty()) from = "Tarayıcı";
        if (from.length() > 40) from = from.substring(0, 40);
        if (!text.isEmpty()) Store.get().addMessage(from.trim(), text);
        sendText(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
    }

    private void handleDownload(OutputStream out, int id, boolean inline) throws IOException {
        Store.SharedFile f = Store.get().findFile(id);
        if (f == null) {
            sendText(out, 404, "text/plain; charset=utf-8", "Dosya artık paylaşılmıyor");
            return;
        }
        long size = f.size;
        if (size < 0) size = querySize(f);
        try (InputStream is = ctx.getContentResolver().openInputStream(f.uri)) {
            if (is == null) throw new IOException("açılamadı");
            String enc = URLEncoder.encode(f.name, "UTF-8").replace("+", "%20");
            String ascii = f.name.replaceAll("[^\\x20-\\x7e]", "_").replace("\"", "_");
            StringBuilder hd = new StringBuilder();
            hd.append("HTTP/1.1 200 OK\r\n");
            hd.append("Content-Type: ").append(f.mime).append("\r\n");
            if (size >= 0) hd.append("Content-Length: ").append(size).append("\r\n");
            hd.append("Content-Disposition: ").append(inline ? "inline" : "attachment")
                    .append("; filename=\"").append(ascii).append("\"; filename*=UTF-8''").append(enc).append("\r\n");
            hd.append("Cache-Control: no-store\r\nConnection: close\r\n\r\n");
            out.write(hd.toString().getBytes(StandardCharsets.UTF_8));
            Store.get().setActivity("Gönderiliyor: " + f.name);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
            Store.get().setActivity("Gönderildi: " + f.name);
        } catch (SecurityException | IOException e) {
            sendText(out, 410, "text/plain; charset=utf-8", "Dosya okunamadı: " + e.getMessage());
        }
    }

    private long querySize(Store.SharedFile f) {
        try (Cursor c = ctx.getContentResolver().query(f.uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getLong(0);
        } catch (Exception ignored) {
        }
        return -1;
    }

    private void sendAsset(OutputStream out, String name, String type) throws IOException {
        try (InputStream is = ctx.getAssets().open(name)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = is.read(buf)) > 0) b.write(buf, 0, n);
            sendBytes(out, 200, type, b.toByteArray());
        }
    }

    private static void sendText(OutputStream out, int code, String type, String body) throws IOException {
        sendBytes(out, code, type, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void sendBytes(OutputStream out, int code, String type, byte[] body) throws IOException {
        String status;
        switch (code) {
            case 200: status = "OK"; break;
            case 403: status = "Forbidden"; break;
            case 404: status = "Not Found"; break;
            case 410: status = "Gone"; break;
            case 411: status = "Length Required"; break;
            case 413: status = "Payload Too Large"; break;
            default: status = "Error";
        }
        String hd = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(hd.getBytes(StandardCharsets.US_ASCII));
        out.write(body);
    }

    private static final String LOCKED_PAGE =
            "<!doctype html><html lang=tr><head><meta charset=utf-8>"
            + "<meta name=viewport content='width=device-width,initial-scale=1'><title>WiDrop</title></head>"
            + "<body style='font-family:-apple-system,sans-serif;text-align:center;padding:40px'>"
            + "<h2>WiDrop</h2><p>Bağlanmak için Android telefondaki WiDrop uygulamasında görünen "
            + "QR kodunu iPhone kamerasıyla okutun.</p></body></html>";
}
