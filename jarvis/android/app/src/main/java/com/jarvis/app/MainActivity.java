package com.jarvis.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/**
 * JARVIS - API key gerektirmeyen telefon asistanı.
 *
 * Ses tanıma ve sesli okuma telefonun kendi servisleriyle yapılır (key yok).
 * İki mod:
 *  - Claude uygulaması: Promptu telefondaki Claude uygulamasına gönderir.
 *  - Bilgisayar: Promptu bilgisayarınızda çalışan Jarvis'e (jarvis.py --server)
 *    gönderir; Claude Code orada, bilgisayarınızda çalışır ve cevap burada okunur.
 */
public class MainActivity extends Activity {

    private static final int REQ_SPEECH = 1;
    private static final String CLAUDE_PACKAGE = "com.anthropic.claude";

    private EditText input, hostField, tokenField;
    private TextView output;
    private RadioButton modePc;
    private TextToSpeech tts;
    private SharedPreferences prefs;
    private boolean busy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("jarvis", MODE_PRIVATE);
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("tr", "TR"));
        });
        buildUi();
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null) input.setText(text);
        } else if (Intent.ACTION_ASSIST.equals(action)) {
            startListening();
        }
    }

    // ------------------------------------------------------------------ arayüz
    private void buildUi() {
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("J.A.R.V.I.S.");
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.rgb(0, 200, 255));
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        RadioGroup modes = new RadioGroup(this);
        modes.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton modeClaude = new RadioButton(this);
        modeClaude.setText("Claude uygulaması");
        modeClaude.setId(View.generateViewId());
        modePc = new RadioButton(this);
        modePc.setText("Bilgisayar");
        modePc.setId(View.generateViewId());
        modes.addView(modeClaude);
        modes.addView(modePc);
        root.addView(modes);

        hostField = field("Bilgisayar adresi (ör. 192.168.1.20:8765)",
                prefs.getString("host", ""), InputType.TYPE_CLASS_TEXT);
        tokenField = field("Jarvis şifresi (bilgisayarda yazar)",
                prefs.getString("token", ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(hostField);
        root.addView(tokenField);

        modes.setOnCheckedChangeListener((g, id) -> {
            boolean pc = id == modePc.getId();
            hostField.setVisibility(pc ? View.VISIBLE : View.GONE);
            tokenField.setVisibility(pc ? View.VISIBLE : View.GONE);
            prefs.edit().putBoolean("pc", pc).apply();
        });
        if (prefs.getBoolean("pc", false)) modes.check(modePc.getId());
        else modes.check(modeClaude.getId());

        Button mic = new Button(this);
        mic.setText("🎤  Konuş");
        mic.setTextSize(22);
        mic.setOnClickListener(v -> startListening());
        LinearLayout.LayoutParams micLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(90));
        micLp.topMargin = dp(12);
        root.addView(mic, micLp);

        input = field("…ya da buraya yazın", "", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        root.addView(input);

        LinearLayout row = new LinearLayout(this);
        Button send = new Button(this);
        send.setText("Gönder");
        send.setOnClickListener(v -> send(input.getText().toString()));
        Button reset = new Button(this);
        reset.setText("Yeni sohbet");
        reset.setOnClickListener(v -> send("yeni sohbet"));
        row.addView(send, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(reset, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(row);

        output = new TextView(this);
        output.setTextSize(17);
        output.setTextIsSelectable(true);
        output.setPadding(0, dp(12), 0, 0);
        output.setText("Hazır, efendim.");
        root.addView(output);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private EditText field(String hint, String value, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setInputType(type);
        return e;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ------------------------------------------------------------------ ses
    private void startListening() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Dinliyorum efendim…");
        try {
            startActivityForResult(i, REQ_SPEECH);
        } catch (ActivityNotFoundException e) {
            toast("Bu telefonda ses tanıma bulunamadı (Google uygulamasını kurun).");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SPEECH && resultCode == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) {
                input.setText(r.get(0));
                send(r.get(0));
            }
        }
    }

    private void speak(String text) {
        if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
    }

    // ------------------------------------------------------------------ gönderme
    private void send(String text) {
        text = text.trim();
        if (text.isEmpty()) return;
        if (modePc.isChecked()) askPc(text);
        else sendToClaudeApp(text);
    }

    /** Promptu telefondaki Claude uygulamasına gönderir (panoya da kopyalar). */
    private void sendToClaudeApp(String text) {
        ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cb.setPrimaryClip(ClipData.newPlainText("jarvis", text));

        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT, text);
        share.setPackage(CLAUDE_PACKAGE);
        try {
            startActivity(share);
            toast("Claude'a gönderildi (panoya da kopyalandı).");
        } catch (ActivityNotFoundException e) {
            try {
                String url = "https://claude.ai/new?q=" + URLEncoder.encode(text, "UTF-8");
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                toast("Claude tarayıcıda açıldı (prompt panoda).");
            } catch (Exception ex) {
                toast("Claude açılamadı; prompt panoya kopyalandı.");
            }
        }
    }

    /** Promptu bilgisayardaki Jarvis sunucusuna gönderir ve cevabı okur. */
    private void askPc(String text) {
        String host = hostField.getText().toString().trim();
        String token = tokenField.getText().toString().trim();
        if (host.isEmpty() || token.isEmpty()) {
            toast("Bilgisayar adresini ve şifreyi girin.");
            return;
        }
        if (busy) {
            toast("Önceki cevap bekleniyor…");
            return;
        }
        prefs.edit().putString("host", host).putString("token", token).apply();
        busy = true;
        output.setText("Düşünüyorum…");

        new Thread(() -> {
            String reply;
            try {
                String base = host.startsWith("http") ? host : "http://" + host;
                HttpURLConnection c = (HttpURLConnection) new URL(base + "/ask").openConnection();
                c.setRequestMethod("POST");
                c.setConnectTimeout(8000);
                c.setReadTimeout(15 * 60 * 1000);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                JSONObject body = new JSONObject();
                body.put("prompt", text);
                body.put("token", token);
                try (OutputStream os = c.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = c.getResponseCode();
                InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int n;
                while (is != null && (n = is.read(b)) > 0) buf.write(b, 0, n);
                String resp = buf.toString("UTF-8");
                reply = code == 401 ? "Şifre yanlış."
                        : new JSONObject(resp).optString("reply", resp);
            } catch (Exception e) {
                reply = "Bilgisayara ulaşılamadı: " + e.getMessage()
                        + "\nAynı Wi-Fi'da mısınız ve 'python jarvis.py --server' açık mı?";
            }
            final String r = reply;
            runOnUiThread(() -> {
                busy = false;
                output.setText(r);
                speak(r);
            });
        }).start();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
