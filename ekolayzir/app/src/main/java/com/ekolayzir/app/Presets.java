package com.ekolayzir.app;

import java.util.LinkedHashMap;
import java.util.Map;

/** Hazır ön ayarlar (10 bant: 31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz). */
public final class Presets {
    private Presets() {}

    public static final String FLAT = "Düz";
    public static final String CUSTOM = "Özel";

    public static final Map<String, float[]> BUILT_IN = new LinkedHashMap<>();

    static {
        BUILT_IN.put(FLAT,                new float[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        BUILT_IN.put("Bas güçlendirme",   new float[]{7, 6, 4.5f, 2, 0, 0, 0, 0, 0, 0});
        BUILT_IN.put("Bas azalt",         new float[]{-6, -5, -3.5f, -1.5f, 0, 0, 0, 0, 0, 0});
        BUILT_IN.put("Tiz güçlendirme",   new float[]{0, 0, 0, 0, 0, 0.5f, 2, 4, 5.5f, 6});
        BUILT_IN.put("Vokal / Konuşma",   new float[]{-3, -2.5f, -1, 1, 3, 4, 3.5f, 2, 0, -1});
        BUILT_IN.put("Pop",               new float[]{-1, 1, 3, 4, 3, 0, -1, -1, 1, 2});
        BUILT_IN.put("Rock",              new float[]{5, 4, 3, 1, -1, -1, 1, 3, 4, 4.5f});
        BUILT_IN.put("Klasik",            new float[]{4, 3, 2, 1, 0, 0, 0, 1.5f, 2.5f, 3.5f});
        BUILT_IN.put("Caz",               new float[]{3, 2, 1, 2, -1.5f, -1.5f, 0, 1.5f, 3, 3.5f});
        BUILT_IN.put("Elektronik",        new float[]{6, 5, 1.5f, 0, -2, 1.5f, 0, 1.5f, 4.5f, 5.5f});
        BUILT_IN.put("Hip-Hop",           new float[]{6, 5, 2, 3, -1, -1, 1, -0.5f, 2, 3});
        BUILT_IN.put("Akustik",           new float[]{3.5f, 3, 2.5f, 1, 1.5f, 1.5f, 2.5f, 3, 2.5f, 1.5f});
        BUILT_IN.put("Gece (yumuşak)",    new float[]{-2, -1, 0, 0, 1, 1.5f, 1, -1, -3, -4});
        BUILT_IN.put("Telefon hoparlörü", new float[]{-8, -6, -2, 1, 2, 2.5f, 2, 1.5f, 1, 0});
        BUILT_IN.put("Oyun (ayak sesi)",  new float[]{-3, -2, -1, 0, 1, 2, 4, 5, 3, 1});
    }
}
