package com.ekolayzir.app;

import android.media.audiofx.DynamicsProcessing;

/**
 * Bir ses oturumuna bağlı DynamicsProcessing efekti (Android 9+).
 * Oturum 0 tüm sistemin çıkış karışımıdır; root gerekmez, MODIFY_AUDIO_SETTINGS yeterlidir.
 */
final class DspEngine {
    private static final float LIMITER_THRESHOLD_DB = -1f;

    final int session;
    private final DynamicsProcessing dp;
    private final float[] cutoffs = EqMath.dspCutoffs();

    /** onRegain: başka bir uygulamaya kaptırılan kontrol geri gelince ayarları yeniden uygula. */
    DspEngine(int session, Runnable onRegain) {
        this.session = session;
        DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,                      // kanal sayısı
                true, EqMath.DSP_BANDS, // ön EQ
                false, 0,               // çok bantlı kompresör yok
                false, 0,               // son EQ yok
                true)                   // sınırlayıcı (limiter)
                .setPreferredFrameDuration(10f)
                .build();
        // En yüksek öncelik: başka bir efekt uygulaması oturumu ele geçirmesin.
        dp = new DynamicsProcessing(Integer.MAX_VALUE, session, cfg);
        dp.setControlStatusListener((effect, granted) -> {
            if (granted) onRegain.run();
        });
    }

    void apply(EqModel m) {
        float[] gains = m.dspGains();
        for (int i = 0; i < EqMath.DSP_BANDS; i++) {
            dp.setPreEqBandAllChannelsTo(i, new DynamicsProcessing.EqBand(true, cutoffs[i], gains[i]));
        }
        dp.setInputGainAllChannelsTo(m.effectivePreamp(gains));
        dp.setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(
                true, m.limiter, 0,
                1f,    // atak (ms)
                60f,   // bırakma (ms)
                10f,   // oran
                LIMITER_THRESHOLD_DB,
                0f));  // son kazanç
        dp.setEnabled(true);
    }

    boolean hasControl() {
        try {
            return dp.hasControl();
        } catch (RuntimeException e) {
            return false;
        }
    }

    void release() {
        try {
            dp.setEnabled(false);
        } catch (RuntimeException ignored) {
        }
        dp.release();
    }
}
