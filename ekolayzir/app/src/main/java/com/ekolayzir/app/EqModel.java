package com.ekolayzir.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Ekolayzırın tüm ayarları; SharedPreferences'ta saklanır. */
public final class EqModel {
    private static final String PREFS = "eq";

    public boolean enabled;
    /** true: müzik uygulamalarının bildirdiği ses oturumlarına bağlan; false: tüm sistem (oturum 0). */
    public boolean perSession;
    public float[] bands = new float[EqMath.CENTERS.length];
    public float bass;
    public float treble;
    public float preamp;
    public boolean autoPreamp = true;
    public boolean limiter = true;
    public String preset = Presets.FLAT;
    public String autoEqName = "";
    public float[] aeF = new float[0];
    public float[] aeG = new float[0];

    public static EqModel load(Context c) {
        SharedPreferences p = prefs(c);
        EqModel m = new EqModel();
        m.enabled = p.getBoolean("enabled", false);
        m.perSession = p.getBoolean("perSession", false);
        float[] b = parse(p.getString("bands", ""));
        if (b.length == m.bands.length) m.bands = b;
        m.bass = p.getFloat("bass", 0);
        m.treble = p.getFloat("treble", 0);
        m.preamp = p.getFloat("preamp", 0);
        m.autoPreamp = p.getBoolean("autoPreamp", true);
        m.limiter = p.getBoolean("limiter", true);
        m.preset = p.getString("preset", Presets.FLAT);
        m.autoEqName = p.getString("autoEqName", "");
        m.aeF = parse(p.getString("aeF", ""));
        m.aeG = parse(p.getString("aeG", ""));
        if (m.aeF.length != m.aeG.length) {
            m.aeF = new float[0];
            m.aeG = new float[0];
        }
        return m;
    }

    public void save(Context c) {
        prefs(c).edit()
                .putBoolean("enabled", enabled)
                .putBoolean("perSession", perSession)
                .putString("bands", join(bands))
                .putFloat("bass", bass)
                .putFloat("treble", treble)
                .putFloat("preamp", preamp)
                .putBoolean("autoPreamp", autoPreamp)
                .putBoolean("limiter", limiter)
                .putString("preset", preset)
                .putString("autoEqName", autoEqName)
                .putString("aeF", join(aeF))
                .putString("aeG", join(aeG))
                .apply();
    }

    public boolean hasAutoEq() {
        return aeF.length > 1;
    }

    public float[] dspGains() {
        return EqMath.dspGains(bands, bass, treble, aeF, aeG);
    }

    /** Cihaza uygulanacak ön kazanç (dB). */
    public float effectivePreamp(float[] dspGains) {
        return autoPreamp ? EqMath.autoPreamp(dspGains) : preamp;
    }

    public float totalAt(float f) {
        return EqMath.total(bands, bass, treble, aeF, aeG, f);
    }

    // --- Kullanıcının kaydettiği ön ayarlar (10 bant + bas + tiz) ---

    public static List<String> customPresetNames(Context c) {
        List<String> out = new ArrayList<>();
        JSONObject o = customPresets(c);
        Iterator<String> it = o.keys();
        while (it.hasNext()) out.add(it.next());
        return out;
    }

    public void saveAsCustom(Context c, String name) {
        JSONObject o = customPresets(c);
        try {
            JSONObject v = new JSONObject();
            v.put("bands", join(bands));
            v.put("bass", bass);
            v.put("treble", treble);
            o.put(name, v);
        } catch (JSONException ignored) {
        }
        prefs(c).edit().putString("custom", o.toString()).apply();
        preset = name;
    }

    public static void deleteCustom(Context c, String name) {
        JSONObject o = customPresets(c);
        o.remove(name);
        prefs(c).edit().putString("custom", o.toString()).apply();
    }

    /** Hazır ya da kullanıcı ön ayarını uygular. Bulunamazsa false. */
    public boolean applyPreset(Context c, String name) {
        float[] builtIn = Presets.BUILT_IN.get(name);
        if (builtIn != null) {
            bands = builtIn.clone();
            bass = 0;
            treble = 0;
            preset = name;
            return true;
        }
        JSONObject v = customPresets(c).optJSONObject(name);
        if (v == null) return false;
        float[] b = parse(v.optString("bands", ""));
        if (b.length != bands.length) return false;
        bands = b;
        bass = (float) v.optDouble("bass", 0);
        treble = (float) v.optDouble("treble", 0);
        preset = name;
        return true;
    }

    private static JSONObject customPresets(Context c) {
        try {
            return new JSONObject(prefs(c).getString("custom", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String join(float[] a) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(a[i]);
        }
        return sb.toString();
    }

    static float[] parse(String s) {
        if (s == null || s.isEmpty()) return new float[0];
        String[] parts = s.split(",");
        float[] out = new float[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) out[i] = Float.parseFloat(parts[i]);
        } catch (NumberFormatException e) {
            return new float[0];
        }
        return out;
    }
}
