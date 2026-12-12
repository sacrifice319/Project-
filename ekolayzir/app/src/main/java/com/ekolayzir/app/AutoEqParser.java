package com.ekolayzir.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AutoEq kulaklık düzeltme profillerini okur (autoeq.app ya da AutoEq GitHub deposundaki
 * dosyalar). Desteklenen biçimler:
 *  - "GraphicEQ: 20 -3.1; 21 -3.0; ..." (Wavelet / EqualizerAPO GraphicEQ)
 *  - "Preamp: -6.2 dB" + "Filter 1: ON PK Fc 105 Hz Gain -2.3 dB Q 0.70" (ParametricEQ)
 *  - Her satırda "frekans kazanç" ya da "frekans,kazanç" (basit liste)
 * Sonuç, log-frekansta sıralı (frekans, kazanç dB) noktalarıdır.
 */
public final class AutoEqParser {
    private AutoEqParser() {}

    public static final class Result {
        public final float[] freqs;
        public final float[] gains;
        public final String kind;

        Result(float[] freqs, float[] gains, String kind) {
            this.freqs = freqs;
            this.gains = gains;
            this.kind = kind;
        }
    }

    private static final double FS = 48000.0;
    private static final int SAMPLE_POINTS = 96;

    private static final Pattern NUM = Pattern.compile("[-+]?\\d+(?:[.,]\\d+)?");
    private static final Pattern FILTER = Pattern.compile(
            "Filter\\s*\\d*\\s*:\\s*ON\\s+([A-Z]+)\\s+Fc\\s+([-+\\d.,]+)\\s*Hz" +
            "(?:\\s+Gain\\s+([-+\\d.,]+)\\s*dB)?(?:\\s+Q\\s+([-+\\d.,]+))?",
            Pattern.CASE_INSENSITIVE);

    /** Metni çözer; tanınan bir şey yoksa IllegalArgumentException atar. */
    public static Result parse(String text) {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Metin boş.");
        }
        int g = text.toLowerCase(Locale.ROOT).indexOf("graphiceq:");
        if (g >= 0) return parseGraphic(text.substring(g + "graphiceq:".length()));
        if (FILTER.matcher(text).find()) return parseParametric(text);
        return parsePlainList(text);
    }

    private static float num(String s) {
        return Float.parseFloat(s.replace(',', '.'));
    }

    private static Result parseGraphic(String body) {
        TreeMap<Float, Float> pts = new TreeMap<>();
        for (String part : body.split(";")) {
            Matcher m = NUM.matcher(part);
            List<Float> v = new ArrayList<>();
            while (m.find()) v.add(num(m.group()));
            if (v.size() >= 2 && v.get(0) > 0) pts.put(v.get(0), v.get(1));
        }
        return fromMap(pts, "GraphicEQ");
    }

    private static Result parsePlainList(String text) {
        TreeMap<Float, Float> pts = new TreeMap<>();
        for (String line : text.split("\\r?\\n")) {
            String l = line.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            // "20,-3.1" ya da "20 -3.1" ya da "20;-3.1"; virgül ondalık ayıracı olarak da gelebilir
            String[] parts = l.split("[\\s;\\t]+|,(?=\\s*[-+]?\\d)");
            if (parts.length < 2) continue;
            try {
                float f = num(parts[0].trim());
                float gain = num(parts[1].trim());
                if (f > 0) pts.put(f, gain);
            } catch (NumberFormatException ignored) {
                // başlık satırı (ör. "frequency,raw") atlanır
            }
        }
        return fromMap(pts, "Liste");
    }

    private static Result fromMap(TreeMap<Float, Float> pts, String kind) {
        if (pts.size() < 2) {
            throw new IllegalArgumentException("Tanınan bir AutoEq profili bulunamadı.");
        }
        float[] f = new float[pts.size()];
        float[] g = new float[pts.size()];
        int i = 0;
        for (Map.Entry<Float, Float> e : pts.entrySet()) {
            f[i] = e.getKey();
            g[i] = EqMath.clamp(e.getValue(), -24f, 24f);
            i++;
        }
        return new Result(f, g, kind);
    }

    private static Result parseParametric(String text) {
        List<double[]> biquads = new ArrayList<>();
        Matcher m = FILTER.matcher(text);
        while (m.find()) {
            String type = m.group(1).toUpperCase(Locale.ROOT);
            double fc = num(m.group(2));
            double gain = m.group(3) != null ? num(m.group(3)) : 0;
            double q = m.group(4) != null ? num(m.group(4)) : 0.707;
            if (fc <= 0 || fc >= FS / 2 || q <= 0) continue;
            double[] c;
            switch (type) {
                case "PK":
                case "PEQ":
                    c = peaking(fc, gain, q);
                    break;
                case "LS":
                case "LSC":
                case "LSQ":
                    c = lowShelf(fc, gain, q);
                    break;
                case "HS":
                case "HSC":
                case "HSQ":
                    c = highShelf(fc, gain, q);
                    break;
                default:
                    continue; // LP/HP/notch gibi filtreler kulaklık düzeltmesinde kullanılmaz
            }
            biquads.add(c);
        }
        if (biquads.isEmpty()) {
            throw new IllegalArgumentException("Parametrik profilde desteklenen filtre (PK/LSC/HSC) yok.");
        }
        float[] f = new float[SAMPLE_POINTS];
        float[] g = new float[SAMPLE_POINTS];
        for (int i = 0; i < SAMPLE_POINTS; i++) {
            double freq = 20.0 * Math.pow(1000.0, i / (double) (SAMPLE_POINTS - 1));
            double db = 0;
            for (double[] c : biquads) db += magnitudeDb(c, freq);
            f[i] = (float) freq;
            g[i] = EqMath.clamp((float) db, -24f, 24f);
        }
        return new Result(f, g, "ParametricEQ (" + biquads.size() + " filtre)");
    }

    // --- RBJ Audio EQ Cookbook katsayıları: {b0, b1, b2, a0, a1, a2} ---

    static double[] peaking(double fc, double gainDb, double q) {
        double a = Math.pow(10, gainDb / 40), w0 = 2 * Math.PI * fc / FS;
        double alpha = Math.sin(w0) / (2 * q), cos = Math.cos(w0);
        return new double[]{1 + alpha * a, -2 * cos, 1 - alpha * a, 1 + alpha / a, -2 * cos, 1 - alpha / a};
    }

    static double[] lowShelf(double fc, double gainDb, double q) {
        double a = Math.pow(10, gainDb / 40), w0 = 2 * Math.PI * fc / FS;
        double alpha = Math.sin(w0) / (2 * q), cos = Math.cos(w0), s = 2 * Math.sqrt(a) * alpha;
        return new double[]{
                a * ((a + 1) - (a - 1) * cos + s),
                2 * a * ((a - 1) - (a + 1) * cos),
                a * ((a + 1) - (a - 1) * cos - s),
                (a + 1) + (a - 1) * cos + s,
                -2 * ((a - 1) + (a + 1) * cos),
                (a + 1) + (a - 1) * cos - s};
    }

    static double[] highShelf(double fc, double gainDb, double q) {
        double a = Math.pow(10, gainDb / 40), w0 = 2 * Math.PI * fc / FS;
        double alpha = Math.sin(w0) / (2 * q), cos = Math.cos(w0), s = 2 * Math.sqrt(a) * alpha;
        return new double[]{
                a * ((a + 1) + (a - 1) * cos + s),
                -2 * a * ((a - 1) + (a + 1) * cos),
                a * ((a + 1) + (a - 1) * cos - s),
                (a + 1) - (a - 1) * cos + s,
                2 * ((a - 1) - (a + 1) * cos),
                (a + 1) - (a - 1) * cos - s};
    }

    /** Biquad'ın verilen frekanstaki genlik tepkisi (dB). */
    static double magnitudeDb(double[] c, double freq) {
        double w = 2 * Math.PI * freq / FS;
        double c1 = Math.cos(w), s1 = Math.sin(w), c2 = Math.cos(2 * w), s2 = Math.sin(2 * w);
        double nr = c[0] + c[1] * c1 + c[2] * c2, ni = -(c[1] * s1 + c[2] * s2);
        double dr = c[3] + c[4] * c1 + c[5] * c2, di = -(c[4] * s1 + c[5] * s2);
        return 10 * Math.log10((nr * nr + ni * ni) / (dr * dr + di * di));
    }
}
