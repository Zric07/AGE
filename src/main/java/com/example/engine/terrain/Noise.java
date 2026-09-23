package com.example.engine.terrain;

public final class Noise {
    private final int[] table = new int[512];

    public Noise(long seed) {
        int[] order = new int[256];

        for (int i = 0; i < 256; i++) {
            order[i] = i;
        }

        long state = seed * 6364136223846793005L + 1442695040888963407L;

        for (int i = 255; i > 0; i--) {
            state = state * 6364136223846793005L + 1442695040888963407L;
            int j = (int) ((state >>> 33) % (i + 1));
            int swap = order[i];
            order[i] = order[j];
            order[j] = swap;
        }

        for (int i = 0; i < 512; i++) {
            table[i] = order[i & 255];
        }
    }

    public float at(float x, float y) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        float xf = x - xi;
        float yf = y - yi;
        int a = xi & 255;
        int b = yi & 255;

        float u = fade(xf);
        float v = fade(yf);

        float n00 = gradient(table[table[a] + b], xf, yf);
        float n10 = gradient(table[table[a + 1] + b], xf - 1, yf);
        float n01 = gradient(table[table[a] + b + 1], xf, yf - 1);
        float n11 = gradient(table[table[a + 1] + b + 1], xf - 1, yf - 1);

        float bottom = n00 + (n10 - n00) * u;
        float top = n01 + (n11 - n01) * u;
        return (bottom + (top - bottom) * v) * 1.4142f;
    }

    public float fractal(float x, float y, int octaves) {
        float sum = 0.0f;
        float amplitude = 0.5f;
        float frequency = 1.0f;

        for (int i = 0; i < octaves; i++) {
            sum += at(x * frequency + i * 17.3f, y * frequency - i * 9.1f) * amplitude;
            amplitude *= 0.5f;
            frequency *= 2.03f;
        }
        return sum;
    }

    public float ridged(float x, float y, int octaves) {
        float sum = 0.0f;
        float amplitude = 0.5f;
        float frequency = 1.0f;
        float weight = 1.0f;

        for (int i = 0; i < octaves; i++) {
            float n = 1.0f - Math.abs(at(x * frequency + i * 31.7f, y * frequency + i * 5.3f));
            n *= n * weight;
            weight = Math.min(Math.max(n * 1.6f, 0.0f), 1.0f);
            sum += n * amplitude;
            amplitude *= 0.5f;
            frequency *= 2.01f;
        }
        return sum;
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static float gradient(int hash, float x, float y) {
        switch (hash & 7) {
            case 0: return x + y;
            case 1: return -x + y;
            case 2: return x - y;
            case 3: return -x - y;
            case 4: return x;
            case 5: return -x;
            case 6: return y;
            default: return -y;
        }
    }
}
