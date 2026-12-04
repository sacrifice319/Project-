package com.widrop.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class HttpServerTest {
    private HttpServer server;
    private String base;
    private Context ctx;

    @Before
    public void setUp() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        server = new HttpServer(ctx, "secret", "Test Phone");
        int port = server.start();
        base = "http://127.0.0.1:" + port;
    }

    @After
    public void tearDown() { server.stop(); }

    private static class Resp { int code; byte[] body; String disp; }

    private Resp req(String method, String path, byte[] body, String type) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setRequestMethod(method);
        if (body != null) {
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(body.length);
            c.setRequestProperty("Content-Type", type);
            try (OutputStream os = c.getOutputStream()) { os.write(body); }
        }
        Resp r = new Resp();
        r.code = c.getResponseCode();
        r.disp = c.getHeaderField("Content-Disposition");
        InputStream in = r.code < 400 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        if (in != null) { byte[] buf = new byte[8192]; int n; while ((n = in.read(buf)) > 0) b.write(buf, 0, n); }
        r.body = b.toByteArray();
        return r;
    }

    @Test
    public void rejectsWithoutToken() throws Exception {
        assertEquals(403, req("GET", "/", null, null).code);
        assertEquals(403, req("GET", "/api/state", null, null).code);
        assertEquals(403, req("GET", "/api/state?k=wrong", null, null).code);
    }

    @Test
    public void servesPageWithToken() throws Exception {
        Resp r = req("GET", "/?k=secret", null, null);
        assertEquals(200, r.code);
        assertTrue(new String(r.body, StandardCharsets.UTF_8).contains("Telefona gönder"));
    }

    @Test
    public void messagesRoundTrip() throws Exception {
        byte[] t = "Merhaba iPhone'dan ğüşiöç".getBytes(StandardCharsets.UTF_8);
        assertEquals(200, req("POST", "/api/message?k=secret&from=" + URLEncoder.encode("Ayşe", "UTF-8"),
                t, "text/plain; charset=utf-8").code);
        Store.get().addMessage("Bu telefon", "Cevap");
        JSONObject s = new JSONObject(new String(req("GET", "/api/state?k=secret&since=0", null, null).body, StandardCharsets.UTF_8));
        assertEquals("Test Phone", s.getString("device"));
        boolean found = false;
        for (int i = 0; i < s.getJSONArray("messages").length(); i++) {
            JSONObject m = s.getJSONArray("messages").getJSONObject(i);
            if (m.getString("from").equals("Ayşe") && m.getString("text").equals("Merhaba iPhone'dan ğüşiöç")) found = true;
        }
        assertTrue(found);
    }

    @Test
    public void uploadSavesFile() throws Exception {
        byte[] data = new byte[3 * 1024 * 1024 + 17];
        new Random(1).nextBytes(data);
        Resp r = req("POST", "/api/upload?k=secret&name=" + URLEncoder.encode("../tatil fotoğrafı.jpg", "UTF-8"),
                data, "image/jpeg");
        assertEquals(new String(r.body), 200, r.code);
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "WiDrop");
        File f = new File(dir, "tatil fotoğrafı.jpg");
        assertTrue(f.getAbsolutePath(), f.exists());
        assertTrue(java.util.Arrays.equals(data, Files.readAllBytes(f.toPath())));
        assertEquals("tatil fotoğrafı.jpg", Store.get().getReceived().get(0).name);
    }

    @Test
    public void downloadSharedFile() throws Exception {
        File tmp = new File(ctx.getCacheDir(), "rapor.pdf");
        byte[] data = new byte[200_000];
        new Random(2).nextBytes(data);
        try (FileOutputStream fo = new FileOutputStream(tmp)) { fo.write(data); }
        Store.SharedFile sf = Store.get().addFile(Uri.fromFile(tmp), "Rapor ğ.pdf", data.length, "application/pdf", null);

        JSONObject s = new JSONObject(new String(req("GET", "/api/state?k=secret", null, null).body, StandardCharsets.UTF_8));
        assertTrue(s.getJSONArray("files").toString().contains("Rapor ğ.pdf"));

        Resp r = req("GET", "/dl/" + sf.id + "?k=secret", null, null);
        assertEquals(200, r.code);
        assertTrue(java.util.Arrays.equals(data, r.body));
        assertTrue(r.disp, r.disp.startsWith("attachment") && r.disp.contains("UTF-8''Rapor%20%C4%9F.pdf"));

        Store.get().removeFile(sf.id);
        assertEquals(404, req("GET", "/dl/" + sf.id + "?k=secret", null, null).code);
    }
}
