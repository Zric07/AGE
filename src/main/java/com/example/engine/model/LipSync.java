package com.example.engine.model;

import java.util.Map;
import java.util.WeakHashMap;

import com.example.engine.audio.Sound;

public final class LipSync {
    public static final int FRAMES_PER_SECOND = 60;
    public static final int A = 0;
    public static final int O = 1;
    public static final int E = 2;
    public static final int M = 3;

    private static final Map<Sound, LipSync> KNOWN = new WeakHashMap<>();

    final float[] visemes;
    final int frames;

    private LipSync(float[] visemes, int frames) {
        this.visemes = visemes;
        this.frames = frames;
    }

    public static synchronized LipSync of(Sound sound, int rate) {
        return KNOWN.computeIfAbsent(sound, s -> analyse(s.samples, rate));
    }

    public static LipSync analyse(float[] samples, int rate) {
        int window = Math.max(rate / FRAMES_PER_SECOND, 1);
        int frames = samples.length / window + 1;
        float[] out = new float[frames * 4];
        float low = 0.0f;
        float lowPass = 1.0f - (float) Math.exp(-2.0 * Math.PI * 700.0 / rate);
        float before = 0.0f;

        for (int f = 0; f < frames; f++) {
            int start = f * window;
            int end = Math.min(start + window, samples.length);
            double energy = 0.0;
            double lowEnergy = 0.0;
            int crossings = 0;

            for (int i = start; i < end; i++) {
                float s = samples[i];
                energy += s * s;
                low += (s - low) * lowPass;
                lowEnergy += low * low;

                if (i > start && (samples[i - 1] < 0.0f) != (s < 0.0f)) {
                    crossings++;
                }
            }

            int n = Math.max(end - start, 1);
            float rms = (float) Math.sqrt(energy / n);
            float db = 20.0f * (float) Math.log10(Math.max(rms, 1e-6f));
            float level = Math.max(0.0f, Math.min(1.0f, (db + 48.0f) / 36.0f));
            float zcr = crossings / (float) n;
            float roundness = energy > 1e-12 ? Math.max(0.0f, Math.min(1.0f, ((float) (lowEnergy / energy) - 0.55f) / 0.4f)) : 0.0f;
            float hiss = Math.max(0.0f, Math.min(1.0f, (zcr - 0.12f) / 0.2f));
            int o = f * 4;

            if (level > 0.06f) {
                out[o + A] = level * (1.0f - hiss) * (1.0f - roundness);
                out[o + O] = level * (1.0f - hiss) * roundness;
                out[o + E] = level * hiss;
            }
            if (before < 0.06f && level > 0.25f) {
                out[o + M] = 0.8f;
            }
            before = level;
        }
        return new LipSync(out, frames);
    }

    public float weight(int viseme, float time) {
        float at = time * FRAMES_PER_SECOND;
        int f = (int) Math.floor(at);

        if (f < 0 || f >= frames) {
            return 0.0f;
        }
        float t = at - f;
        float a = visemes[f * 4 + viseme];
        float b = f + 1 < frames ? visemes[(f + 1) * 4 + viseme] : 0.0f;
        return a + (b - a) * t;
    }

    public float duration() {
        return frames / (float) FRAMES_PER_SECOND;
    }
}
