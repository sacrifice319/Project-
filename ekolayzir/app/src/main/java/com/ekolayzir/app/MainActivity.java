package com.ekolayzir.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private EqModel model;
    private float dp;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Switch power;
    private TextView status;
    private EqCurveView graph;
    private Spinner presetSpinner;
    private final List<String> presetNames = new ArrayList<>();
    private boolean ignoreSpinner;
    /** bindModel arayüzü doldururken dinleyiciler modeli değiştirmesin. */
    private boolean binding;
    private SeekBar bassBar, trebleBar, preampBar;
    private TextView bassLabel, trebleLabel, preampLabel, autoEqLabel;
    private CheckBox autoPreampBox, limiterBox, perSessionBox;
    private Button autoEqRemove;

    private final Runnable statusTicker = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            handler.postDelayed(this, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        model = EqModel.load(this);
        setContentView(buildUi());
        bindModel();
    }

    @Override
    protected void onResume() {
        super.onResume();
        model = EqModel.load(this); // kutucuk ya da bildirimden değişmiş olabilir
        bindModel();
        handler.post(statusTicker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(statusTicker);
        super.onPause();
    }

    // ------------------------------------------------------------------ arayüz

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = vertical();
        root.setPadding(px(16), px(16), px(16), px(24));
        scroll.addView(root);

        // Başlık + aç/kapa
        LinearLayout header = horizontal();
        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(getColor(R.color.text));
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        power = new Switch(this);
        power.setScaleX(1.25f);
        power.setScaleY(1.25f);
        power.setOnCheckedChangeListener((v, on) -> {
            if (binding || on == model.enabled) return;
            model.enabled = on;
            if (on) askNotificationPermission();
            changed();
        });
        header.addView(power);
        root.addView(header);

        status = new TextView(this);
        status.setTextColor(getColor(R.color.text_dim));
        status.setTextSize(13);
        status.setPadding(0, px(4), 0, px(12));
        root.addView(status);

        // Grafik
        LinearLayout graphCard = card();
        graph = new EqCurveView(this);
        graph.setListener((band, gain, finished) -> {
            markCustom();
            changed();
        });
        graphCard.addView(graph, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(260)));
        TextView hint = small("Noktaları parmağınızla yukarı/aşağı sürükleyin.");
        hint.setGravity(Gravity.CENTER);
        graphCard.addView(hint);
        root.addView(graphCard);

        // Ön ayarlar
        LinearLayout presetCard = card();
        presetCard.addView(sectionTitle("Ön ayar"));
        presetSpinner = new Spinner(this);
        presetSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (ignoreSpinner) return;
                String name = presetNames.get(pos);
                if (name.equals(Presets.CUSTOM)) return;
                if (model.applyPreset(MainActivity.this, name)) {
                    bindModel();
                    changed();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) {
            }
        });
        presetCard.addView(presetSpinner);
        LinearLayout presetButtons = horizontal();
        presetButtons.addView(button("Kaydet", v -> savePresetDialog()), weight());
        presetButtons.addView(button("Sil", v -> deletePreset()), weight());
        presetButtons.addView(button("Sıfırla", v -> {
            model.applyPreset(this, Presets.FLAT);
            model.aeF = new float[0];
            model.aeG = new float[0];
            model.autoEqName = "";
            bindModel();
            changed();
        }), weight());
        presetCard.addView(presetButtons);
        root.addView(presetCard);

        // Bas / tiz / ön kazanç
        LinearLayout toneCard = card();
        toneCard.addView(sectionTitle("Ton"));
        bassLabel = small("");
        toneCard.addView(bassLabel);
        bassBar = slider(36, p -> {
            model.bass = -6 + p * 0.5f;
            markCustom();
            changed();
        });
        toneCard.addView(bassBar);
        trebleLabel = small("");
        toneCard.addView(trebleLabel);
        trebleBar = slider(36, p -> {
            model.treble = -6 + p * 0.5f;
            markCustom();
            changed();
        });
        toneCard.addView(trebleBar);
        preampLabel = small("");
        toneCard.addView(preampLabel);
        preampBar = slider(48, p -> {
            model.preamp = -12 + p * 0.5f;
            changed();
        });
        toneCard.addView(preampBar);
        autoPreampBox = check("Otomatik ön kazanç (yükseltmede cızırtıyı önler)", on -> {
            model.autoPreamp = on;
            changed();
        });
        toneCard.addView(autoPreampBox);
        limiterBox = check("Sınırlayıcı (ani ses patlamalarını keser)", on -> {
            model.limiter = on;
            changed();
        });
        toneCard.addView(limiterBox);
        root.addView(toneCard);

        // AutoEq
        LinearLayout aeCard = card();
        aeCard.addView(sectionTitle("Kulaklık düzeltmesi (AutoEq)"));
        autoEqLabel = small("");
        aeCard.addView(autoEqLabel);
        LinearLayout aeButtons = horizontal();
        aeButtons.addView(button("Profil yapıştır", v -> autoEqDialog()), weight());
        autoEqRemove = button("Kaldır", v -> {
            model.aeF = new float[0];
            model.aeG = new float[0];
            model.autoEqName = "";
            bindModel();
            changed();
        });
        aeButtons.addView(autoEqRemove, weight());
        aeButtons.addView(button("autoeq.app", v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://autoeq.app")));
            } catch (RuntimeException e) {
                toast("Tarayıcı açılamadı.");
            }
        }), weight());
        aeCard.addView(aeButtons);
        root.addView(aeCard);

        // Mod
        LinearLayout modeCard = card();
        modeCard.addView(sectionTitle("Çalışma modu"));
        perSessionBox = check("Uygulama modu", on -> {
            model.perSession = on;
            changed();
        });
        modeCard.addView(perSessionBox);
        modeCard.addView(small("Kapalıyken ekolayzır tüm sistem sesine uygulanır (önerilen). "
                + "Cihazınız buna izin vermiyorsa açın: o zaman yalnızca ekolayzır desteği bildiren "
                + "müzik uygulamalarında çalışır."));
        root.addView(modeCard);

        return scroll;
    }

    private void bindModel() {
        if (power == null) return;
        binding = true;
        power.setChecked(model.enabled);
        graph.setModel(model);

        ignoreSpinner = true;
        presetNames.clear();
        presetNames.addAll(Presets.BUILT_IN.keySet());
        presetNames.addAll(EqModel.customPresetNames(this));
        if (!presetNames.contains(model.preset)) {
            model.preset = Presets.CUSTOM;
            presetNames.add(Presets.CUSTOM);
        }
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, presetNames);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        presetSpinner.setAdapter(a);
        presetSpinner.setSelection(presetNames.indexOf(model.preset), false);
        presetSpinner.post(() -> ignoreSpinner = false);

        bassBar.setProgress(Math.round((model.bass + 6) * 2));
        trebleBar.setProgress(Math.round((model.treble + 6) * 2));
        preampBar.setProgress(Math.round((model.preamp + 12) * 2));
        autoPreampBox.setChecked(model.autoPreamp);
        limiterBox.setChecked(model.limiter);
        perSessionBox.setChecked(model.perSession);
        binding = false;
        updateLabels();
    }

    private void updateLabels() {
        bassLabel.setText(String.format(Locale.ROOT, "Bas: %+.1f dB", model.bass));
        trebleLabel.setText(String.format(Locale.ROOT, "Tiz: %+.1f dB", model.treble));
        float pre = model.effectivePreamp(model.dspGains());
        preampLabel.setText(String.format(Locale.ROOT, "Ön kazanç: %+.1f dB%s", pre,
                model.autoPreamp ? " (otomatik)" : ""));
        preampBar.setEnabled(!model.autoPreamp);
        if (model.hasAutoEq()) {
            autoEqLabel.setText("Etkin: " + (model.autoEqName.isEmpty() ? "AutoEq profili" : model.autoEqName)
                    + " (" + model.aeF.length + " nokta). Grafikteki eğriye eklenmiştir.");
        } else {
            autoEqLabel.setText("autoeq.app sitesinde kulaklığınızı seçin, \"GraphicEQ\" ya da "
                    + "\"ParametricEQ\" çıktısını kopyalayıp buraya yapıştırın.");
        }
        autoEqRemove.setEnabled(model.hasAutoEq());
        graph.invalidate();
    }

    private void updateStatus() {
        String s;
        if (!model.enabled) {
            s = "Kapalı";
        } else {
            String st = EqService.status();
            s = st == null ? "Başlatılıyor…" : st;
        }
        String err = EqService.lastError;
        if (model.enabled && err != null) s += "\n⚠ " + err;
        status.setText(s);
    }

    // ---------------------------------------------------------------- işlemler

    private void changed() {
        model.save(this);
        updateLabels();
        try {
            EqService.refresh(this);
        } catch (RuntimeException e) {
            toast("Servis başlatılamadı: " + e.getMessage());
        }
        handler.postDelayed(this::updateStatus, 300);
    }

    private void markCustom() {
        if (Presets.CUSTOM.equals(model.preset)) return;
        model.preset = Presets.CUSTOM;
        ignoreSpinner = true;
        if (!presetNames.contains(Presets.CUSTOM)) {
            presetNames.add(Presets.CUSTOM);
            ((ArrayAdapter<?>) presetSpinner.getAdapter()).notifyDataSetChanged();
        }
        presetSpinner.setSelection(presetNames.indexOf(Presets.CUSTOM), false);
        presetSpinner.post(() -> ignoreSpinner = false);
    }

    private void savePresetDialog() {
        EditText name = new EditText(this);
        name.setHint("Ön ayar adı");
        name.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Ön ayarı kaydet")
                .setView(padded(name))
                .setPositiveButton("Kaydet", (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty() || Presets.BUILT_IN.containsKey(n) || n.equals(Presets.CUSTOM)) {
                        toast("Geçerli ve hazır ayarlardan farklı bir ad girin.");
                        return;
                    }
                    model.saveAsCustom(this, n);
                    model.save(this);
                    bindModel();
                    toast("\"" + n + "\" kaydedildi.");
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private void deletePreset() {
        String n = model.preset;
        if (!EqModel.customPresetNames(this).contains(n)) {
            toast("Yalnızca kendi kaydettiğiniz ön ayarlar silinebilir.");
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage("\"" + n + "\" silinsin mi?")
                .setPositiveButton("Sil", (d, w) -> {
                    EqModel.deleteCustom(this, n);
                    model.preset = Presets.CUSTOM;
                    model.save(this);
                    bindModel();
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private void autoEqDialog() {
        LinearLayout box = vertical();
        EditText name = new EditText(this);
        name.setHint("Kulaklık adı (isteğe bağlı)");
        name.setSingleLine(true);
        box.addView(name);
        EditText text = new EditText(this);
        text.setHint("GraphicEQ: 20 -3.1; 21 -3.0; …\nya da\nFilter 1: ON PK Fc 105 Hz Gain -2.3 dB Q 0.70");
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        text.setMinLines(5);
        text.setMaxLines(10);
        text.setGravity(Gravity.TOP);
        box.addView(text);
        new AlertDialog.Builder(this)
                .setTitle("AutoEq profili")
                .setView(padded(box))
                .setPositiveButton("Uygula", (d, w) -> {
                    try {
                        AutoEqParser.Result r = AutoEqParser.parse(text.getText().toString());
                        model.aeF = r.freqs;
                        model.aeG = r.gains;
                        String n = name.getText().toString().trim();
                        model.autoEqName = n.isEmpty() ? r.kind : n;
                        bindModel();
                        changed();
                        toast("AutoEq profili uygulandı (" + r.kind + ").");
                    } catch (IllegalArgumentException e) {
                        toast(e.getMessage());
                    }
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    // ---------------------------------------------------------------- yardımcılar

    private interface IntChange { void on(int progress); }
    private interface BoolChange { void on(boolean checked); }

    private SeekBar slider(int max, IntChange c) {
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setPadding(px(16), px(10), px(16), px(10));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser) c.on(p);
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        return s;
    }

    private CheckBox check(String label, BoolChange c) {
        CheckBox b = new CheckBox(this);
        b.setText(label);
        b.setTextColor(getColor(R.color.text));
        b.setOnCheckedChangeListener((v, on) -> {
            if (!binding) c.on(on);
        });
        return b;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout card() {
        LinearLayout l = vertical();
        l.setPadding(px(14), px(12), px(14), px(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getColor(R.color.card));
        bg.setCornerRadius(px(16));
        l.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(12);
        l.setLayoutParams(lp);
        return l;
    }

    private TextView sectionTitle(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(getColor(R.color.text));
        t.setPadding(0, 0, 0, px(6));
        return t;
    }

    private TextView small(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setTextColor(getColor(R.color.text_dim));
        return t;
    }

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout horizontal() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    private View padded(View v) {
        LinearLayout l = vertical();
        l.setPadding(px(20), px(8), px(20), 0);
        l.addView(v);
        return l;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private int px(float v) {
        return Math.round(v * dp);
    }
}
