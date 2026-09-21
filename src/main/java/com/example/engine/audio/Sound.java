package com.example.engine.audio;

public class Sound {
    public final float[] samples;

    public Sound(float[] samples) {
        this.samples = samples;
    }

    public float duration(int rate) {
        return (float) samples.length / rate;
    }

    public static Sound noise(int rate, float seconds, float startHz, float endHz, float decay) {
        int count = (int) (rate * seconds);
        float[] samples = new float[count];

        long state = 22695477L;
        float phase = 0.0f;

        for (int i = 0; i < count; i++) {
            float t = (float) i / count;
            float hz = startHz + (endHz - startHz) * t;

            phase += hz / rate;

            state = state * 1103515245L + 12345L;
            float random = ((state >> 16) & 0x7FFF) / 16383.5f - 1.0f;

            float tone = (float) Math.sin(phase * 2.0 * Math.PI);
            float envelope = (float) Math.exp(-t * decay);

            samples[i] = (tone * 0.6f + random * 0.4f) * envelope;
        }

        return new Sound(samples);
    }

    public static Sound tone(int rate, float seconds, float hz, float decay) {
        int count = (int) (rate * seconds);
        float[] samples = new float[count];

        for (int i = 0; i < count; i++) {
            float t = (float) i / count;
            float phase = (float) (2.0 * Math.PI * hz * i / rate);

            samples[i] = (float) Math.sin(phase) * (float) Math.exp(-t * decay);
        }

        return new Sound(samples);
    }
}
