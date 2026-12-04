package com.widrop.app;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_PICK = 10;
    private static final String ME = "Bu telefon";

    private ImageView qr;
    private TextView urlView, status, receivedEmpty;
    private LinearLayout filesBox, messagesBox, receivedBox;
    private Button toggle;
    private EditText msg;
    private String shownUrl;
    private int shownMsgId = 0;

    private final Runnable onChange = this::render;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        qr = findViewById(R.id.qr);
        urlView = findViewById(R.id.url);
        status = findViewById(R.id.status);
        receivedEmpty = findViewById(R.id.receivedEmpty);
        filesBox = findViewById(R.id.files);
        messagesBox = findViewById(R.id.messages);
        receivedBox = findViewById(R.id.received);
        toggle = findViewById(R.id.toggle);
        msg = findViewById(R.id.msg);

        findViewById(R.id.pick).setOnClickListener(v -> pickFiles());
        findViewById(R.id.copy).setOnClickListener(v -> {
            String u = Store.get().getUrl();
            if (u != null) copyText(u);
        });
        findViewById(R.id.send).setOnClickListener(v -> {
            String t = msg.getText().toString().trim();
            if (!t.isEmpty()) {
                Store.get().addMessage(ME, t);
                msg.setText("");
            }
        });
        toggle.setOnClickListener(v -> {
            if (Store.get().getUrl() != null) {
                startService(new Intent(this, ServerService.class).setAction(ServerService.ACTION_STOP));
            } else {
                startServer();
            }
        });

        askPermissions();
        startServer();
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onStart() {
        super.onStart();
        Store.get().addListener(onChange);
        render();
    }

    @Override
    protected void onStop() {
        Store.get().removeListener(onChange);
        super.onStop();
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
    }

    private void startServer() {
        Intent i = new Intent(this, ServerService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
    }

    // ------------------------------------------------------------ dosya seçme / paylaş menüsü

    private void pickFiles() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ_PICK);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            ClipData cd = data.getClipData();
            for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        for (Uri u : uris) {
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            String[] meta = meta(u);
            Store.get().addFile(u, meta[0], Long.parseLong(meta[1]), mimeOf(u, meta[0]), null);
        }
    }

    @SuppressWarnings("deprecation")
    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri u = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
            else {
                CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
                if (text != null && text.length() > 0) {
                    Store.get().addMessage(ME, text.toString());
                    toast("Metin iPhone'a gönderilmek üzere eklendi");
                }
            }
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> list = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        }
        intent.setAction(null); // döndürmede tekrar eklenmesin
        if (uris.isEmpty()) return;

        // Paylaş menüsünden gelen izinler geçicidir; dosyaları uygulama önbelleğine kopyalarız.
        Store.get().setActivity(uris.size() + " dosya hazırlanıyor…");
        new Thread(() -> {
            int ok = 0;
            for (Uri u : uris) {
                try {
                    String[] meta = meta(u);
                    String name = FileSaver.sanitize(meta[0]);
                    File dir = new File(getCacheDir(), "shared/" + System.nanoTime());
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                    File f = new File(dir, name);
                    try (InputStream in = getContentResolver().openInputStream(u);
                         OutputStream os = new FileOutputStream(f)) {
                        if (in == null) continue;
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                    }
                    Store.get().addFile(Uri.fromFile(f), name, f.length(), mimeOf(u, name), f);
                    ok++;
                } catch (Exception ignored) {
                }
            }
            Store.get().setActivity(ok + " dosya iPhone'a gönderilmeye hazır");
        }).start();
    }

    /** {ad, boyut} */
    private String[] meta(Uri u) {
        String name = null;
        long size = -1;
        try (Cursor c = getContentResolver().query(u,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                if (!c.isNull(0)) name = c.getString(0);
                if (!c.isNull(1)) size = c.getLong(1);
            }
        } catch (Exception ignored) {
        }
        if (name == null) {
            name = u.getLastPathSegment();
            if (name == null) name = "dosya";
        }
        return new String[]{name, String.valueOf(size)};
    }

    private String mimeOf(Uri u, String name) {
        String m = null;
        try { m = getContentResolver().getType(u); } catch (Exception ignored) {}
        return FileSaver.guessMime(name, m);
    }

    // ------------------------------------------------------------ ekran

    private void render() {
        Store s = Store.get();
        String url = s.getUrl();
        status.setText(s.getActivity() == null ? "" : s.getActivity());
        toggle.setText(url != null ? "Durdur" : "Başlat");
        if (url == null ? shownUrl != null : !url.equals(shownUrl)) {
            shownUrl = url;
            urlView.setText(url == null ? "Paylaşım kapalı" : url);
            qr.setImageBitmap(url == null ? null : makeQr(url, 720));
            qr.setVisibility(url == null ? View.INVISIBLE : View.VISIBLE);
        }

        // paylaşılan dosyalar
        filesBox.removeAllViews();
        List<Store.SharedFile> files = s.getFiles();
        if (files.isEmpty()) filesBox.addView(gray("Paylaşılan dosya yok. Eklediğiniz dosyalar iPhone'daki sayfada görünür."));
        for (Store.SharedFile f : files) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = new TextView(this);
            t.setText(f.name + "\n" + NetUtil.humanSize(f.size));
            t.setTextColor(Color.parseColor("#111827"));
            t.setPadding(0, dp(6), 0, dp(6));
            row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            Button rm = new Button(this);
            rm.setText("Kaldır");
            rm.setOnClickListener(v -> Store.get().removeFile(f.id));
            row.addView(rm);
            filesBox.addView(row);
        }

        // mesajlar (yalnızca yenileri ekle)
        for (Store.Message m : s.getMessagesSince(shownMsgId)) {
            shownMsgId = m.id;
            TextView t = new TextView(this);
            String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(m.time));
            t.setText(m.from + " · " + time + "\n" + m.text);
            t.setTextIsSelectable(true);
            t.setTextColor(Color.parseColor("#111827"));
            t.setPadding(dp(10), dp(8), dp(10), dp(8));
            t.setBackgroundColor(Color.parseColor(ME.equals(m.from) ? "#DBEAFE" : "#F3F4F6"));
            t.setOnLongClickListener(v -> { copyText(m.text); return true; });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(6);
            messagesBox.addView(t, lp);
        }

        // alınanlar
        receivedBox.removeAllViews();
        List<Store.Received> rec = s.getReceived();
        receivedEmpty.setVisibility(rec.isEmpty() ? View.VISIBLE : View.GONE);
        for (Store.Received r : rec) {
            TextView t = new TextView(this);
            t.setText(r.name + "  (" + NetUtil.humanSize(r.size) + ")\n" + r.location);
            t.setTextColor(Color.parseColor("#111827"));
            t.setPadding(0, dp(6), 0, dp(6));
            if (r.uri != null) {
                t.setOnClickListener(v -> openFile(r.uri));
            }
            receivedBox.addView(t);
        }
    }

    private void openFile(Uri uri) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, getContentResolver().getType(uri));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Exception e) {
            toast("Bu dosyayı açacak uygulama yok");
        }
    }

    private TextView gray(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Color.parseColor("#6B7280"));
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private void copyText(String s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("WiDrop", s));
        toast("Kopyalandı");
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private static Bitmap makeQr(String text, int size) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints);
            int w = m.getWidth(), h = m.getHeight();
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    px[y * w + x] = m.get(x, y) ? Color.BLACK : Color.WHITE;
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.RGB_565);
        } catch (Exception e) {
            return null;
        }
    }
}
