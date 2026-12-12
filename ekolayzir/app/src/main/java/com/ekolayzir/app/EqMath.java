package com.ekolayzir.app;

/**
 * Ekolayzır eğrisinin saf hesapları (Android'e bağlı değil, masaüstünde test edilebilir).
 *
 * Kullanıcı 10 kontrol bandını ayarlar; bunlar log-frekans ekseninde yumuşak bir eğriye
 * dönüştürülür. Bas/tiz rafları ve AutoEq düzeltmesi bu eğriye eklenir. Sonuç, cihazdaki
 * DynamicsProcessing efektinin 31 dar bandına (1/3 oktav) örneklenir; böylece kaba
 * 10 bantlı bir ekolayzır yerine pürüzsüz bir eğri elde edilir.
 */
public final class EqMath {
    private EqMath() {}

    /** Kullanıcının gördüğü 10 bandın merkez frekansları (Hz). */
    public static final float[] CENTERS = {31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f};
    public static final String[] CENTER_LABELS = {"31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"};

    public static final float BAND_MIN_DB = -12f;
    public static final float BAND_MAX_DB = 12f;

    /** DynamicsProcessing'e giden dar bant sayısı: 20 Hz - 20 kHz arası 1/3 oktav. */
    public static final int DSP_BANDS = 31;

    /** Bas rafının köşe frekansı ve tiz rafının köşe frekansı (Hz). */
    static final float BASS_CORNER = 110f;
    static final float TREBLE_CORNER = 5500f;

    /** i. dar bandın merkez frekansı. */
    public static float dspCenter(int i) {
        return (float) (20.0 * Math.pow(1000.0, i / (double) (DSP_BANDS - 1)));
    }

    /**
     * DynamicsProcessing bantlarının üst kesim frekansları. Her bant, bir önceki kesimden
     * kendi kesimine kadar olan aralığı kapsar; kesimler iki merkezin geometrik ortasıdır.
     */
    public static float[] dspCutoffs() {
        float[] c = new float[DSP_BANDS];
        double half = Math.pow(1000.0, 1.0 / (2.0 * (DSP_BANDS - 1)));
        for (int i = 0; i < DSP_BANDS; i++) {
            c[i] = (float) (dspCenter(i) * half);
        }
        c[DSP_BANDS - 1] = 24000f; // son bant Nyquist'e kadar her şeyi kapsasın
        return c;
    }

    /** 10 kontrol noktasından log-frekansta monoton kübik (Fritsch-Carlson) ara değer. */
    public static float bandCurve(float[] gains, float f) {
        int n = CENTERS.length;
        double x = log2(f);
        double x0 = log2(CENTERS[0]);
        double xn = log2(CENTERS[n - 1]);
        if (x <= x0) return gains[0];
        if (x >= xn) return gains[n - 1];

        double[] xs = new double[n];
        for (int i = 0; i < n; i++) xs[i] = log2(CENTERS[i]);
        double[] d = new double[n - 1];
        for (int i = 0; i < n - 1; i++) d[i] = (gains[i + 1] - gains[i]) / (xs[i + 1] - xs[i]);
        double[] m = new double[n];
        m[0] = d[0];
        m[n - 1] = d[n - 2];
        for (int i = 1; i < n - 1; i++) {
            m[i] = (d[i - 1] * d[i] <= 0) ? 0 : (d[i - 1] + d[i]) / 2.0;
        }
        for (int i = 0; i < n - 1; i++) {
            if (d[i] == 0) { m[i] = 0; m[i + 1] = 0; continue; }
            double a = m[i] / d[i], b = m[i + 1] / d[i];
            double s = a * a + b * b;
            if (s > 9) {
                double t = 3 / Math.sqrt(s);
                m[i] = t * a * d[i];
                m[i + 1] = t * b * d[i];
            }
        }
        int k = 0;
        while (k < n - 2 && x > xs[k + 1]) k++;
        double h = xs[k + 1] - xs[k];
        double t = (x - xs[k]) / h;
        double t2 = t * t, t3 = t2 * t;
        double h00 = 2 * t3 - 3 * t2 + 1, h10 = t3 - 2 * t2 + t;
        double h01 = -2 * t3 + 3 * t2, h11 = t3 - t2;
        return (float) (h00 * gains[k] + h10 * h * m[k] + h01 * gains[k + 1] + h11 * h * m[k + 1]);
    }

    /** Yumuşak alçak raf: f << köşe için tam kazanç, f >> köşe için 0. */
    public static float bassShelf(float gainDb, float f) {
        if (gainDb == 0) return 0;
        double r = f / BASS_CORNER;
        return (float) (gainDb / (1 + r * r));
    }

    /** Yumuşak yüksek raf: f >> köşe için tam kazanç. */
    public static float trebleShelf(float gainDb, float f) {
        if (gainDb == 0) return 0;
        double r = TREBLE_CORNER / f;
        return (float) (gainDb / (1 + r * r));
    }

    /** AutoEq noktaları arasında log-frekansta doğrusal ara değer. Nokta yoksa 0. */
    public static float autoEqAt(float[] freqs, float[] gains, float f) {
        if (freqs == null || freqs.length == 0) return 0;
        if (f <= freqs[0]) return gains[0];
        int n = freqs.length;
        if (f >= freqs[n - 1]) return gains[n - 1];
        int lo = 0, hi = n - 1;
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (freqs[mid] <= f) lo = mid; else hi = mid;
        }
        double t = (log2(f) - log2(freqs[lo])) / (log2(freqs[hi]) - log2(freqs[lo]));
        return (float) (gains[lo] + t * (gains[hi] - gains[lo]));
    }

    /** Bir frekanstaki toplam düzeltme (dB), ön kazanç hariç. */
    public static float total(float[] bands, float bass, float treble,
                              float[] aeF, float[] aeG, float f) {
        return bandCurve(bands, f) + bassShelf(bass, f) + trebleShelf(treble, f) + autoEqAt(aeF, aeG, f);
    }

    /** Dar bantların kazançları. */
    public static float[] dspGains(float[] bands, float bass, float treble, float[] aeF, float[] aeG) {
        float[] g = new float[DSP_BANDS];
        for (int i = 0; i < DSP_BANDS; i++) {
            g[i] = clamp(total(bands, bass, treble, aeF, aeG, dspCenter(i)), -24f, 24f);
        }
        return g;
    }

    /**
     * Otomatik ön kazanç: eğrinin en yüksek yükseltmesi kadar sesi önden kıs, böylece
     * yükseltilen bantlar kırpılmaya (cızırtı) yol açmaz.
     */
    public static float autoPreamp(float[] dspGains) {
        float max = 0;
        for (float g : dspGains) max = Math.max(max, g);
        return -max;
    }

    public static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static double log2(double v) {
        return Math.log(v) / Math.log(2);
    }
}
