package com.example.engine.voice;

final class Mdct {
    final int size;
    final float[] window;

    private final int half;
    private final int quarter;
    private final float[] preCos;
    private final float[] preSin;
    private final float[] postCos;
    private final float[] postSin;
    private final float[] fftCos;
    private final float[] fftSin;
    private final int[] reverse;
    private final float[] folded;
    private final float[] re;
    private final float[] im;
    private final float[] spectrum;

    Mdct(int size) {
        this.size = size;
        this.half = size / 2;
        this.quarter = size / 4;
        window = new float[size * 2];

        for (int n = 0; n < size * 2; n++) {
            window[n] = (float) Math.sin(Math.PI * (n + 0.5) / (size * 2));
        }

        preCos = new float[half];
        preSin = new float[half];
        postCos = new float[half];
        postSin = new float[half];

        for (int n = 0; n < half; n++) {
            double pre = -Math.PI * (4 * n + 1) / (4.0 * size);
            double post = -Math.PI * n / size;
            preCos[n] = (float) Math.cos(pre);
            preSin[n] = (float) Math.sin(pre);
            postCos[n] = (float) Math.cos(post);
            postSin[n] = (float) Math.sin(post);
        }

        fftCos = new float[half / 2];
        fftSin = new float[half / 2];

        for (int k = 0; k < half / 2; k++) {
            fftCos[k] = (float) Math.cos(-2.0 * Math.PI * k / half);
            fftSin[k] = (float) Math.sin(-2.0 * Math.PI * k / half);
        }

        int bits = Integer.numberOfTrailingZeros(half);
        reverse = new int[half];

        for (int i = 0; i < half; i++) {
            reverse[i] = Integer.reverse(i) >>> (32 - bits);
        }

        folded = new float[size];
        re = new float[half];
        im = new float[half];
        spectrum = new float[size];
    }

    void forward(float[] input, int offset, float[] output) {
        for (int n = 0; n < quarter; n++) {
            float a = input[offset + n] * window[n];
            float bReversed = input[offset + size - 1 - n] * window[size - 1 - n];
            float cReversed = input[offset + size + half - 1 - n] * window[size + half - 1 - n];
            float d = input[offset + size + half + n] * window[size + half + n];
            float c = input[offset + size + n] * window[size + n];
            float dReversed = input[offset + 2 * size - 1 - n] * window[2 * size - 1 - n];
            float b = input[offset + half + n] * window[half + n];
            float aReversed = input[offset + half - 1 - n] * window[half - 1 - n];

            folded[n] = -cReversed - d;
            folded[half - 1 - n] = -c - dReversed;
            folded[half + n] = a - bReversed;
            folded[size - 1 - n] = aReversed - b;
        }
        dct4(folded, output);
    }

    void inverse(float[] coefficients, float[] output) {
        dct4(coefficients, spectrum);
        float scale = 1.0f / half;

        for (int n = 0; n < half; n++) {
            float first = spectrum[n] * scale;
            float second = spectrum[half + n] * scale;
            output[n] = second * window[n];
            output[size - 1 - n] = -second * window[size - 1 - n];
            output[size + half - 1 - n] = -first * window[size + half - 1 - n];
            output[size + half + n] = -first * window[size + half + n];
        }
    }

    private void dct4(float[] v, float[] out) {
        for (int n = 0; n < half; n++) {
            float x = v[2 * n];
            float y = v[size - 1 - 2 * n];
            int at = reverse[n];
            re[at] = x * preCos[n] - y * preSin[n];
            im[at] = x * preSin[n] + y * preCos[n];
        }

        for (int length = 2; length <= half; length <<= 1) {
            int step = half / length;
            int middle = length >> 1;

            for (int start = 0; start < half; start += length) {
                for (int k = 0; k < middle; k++) {
                    float c = fftCos[k * step];
                    float s = fftSin[k * step];
                    int i = start + k;
                    int j = i + middle;
                    float tr = re[j] * c - im[j] * s;
                    float ti = re[j] * s + im[j] * c;
                    re[j] = re[i] - tr;
                    im[j] = im[i] - ti;
                    re[i] += tr;
                    im[i] += ti;
                }
            }
        }

        for (int k = 0; k < half; k++) {
            float x = re[k] * postCos[k] - im[k] * postSin[k];
            float y = re[k] * postSin[k] + im[k] * postCos[k];
            out[2 * k] = x;
            out[size - 1 - 2 * k] = -y;
        }
    }
}
