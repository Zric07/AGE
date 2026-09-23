package com.example.engine.audio;

import java.util.Arrays;

final class Reverb {
    private static final int[] COMBS = { 1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617 };
    private static final int[] PASSES = { 556, 441, 341, 225 };
    private static final int SPREAD = 23;
    private static final float INPUT = 0.015f;
    private static final int LONGEST_DELAY = Audio.RATE / 12;

    private final float[][] comb = new float[16][];
    private final int[] combAt = new int[16];
    private final float[] combStore = new float[16];
    private final float[][] pass = new float[8][];
    private final int[] passAt = new int[8];
    private final float[] early = new float[LONGEST_DELAY];
    private int earlyAt;

    private float feedback = 0.84f;
    private float damp = 0.2f;
    private int predelay = 441;

    Reverb() {
        for (int i = 0; i < 8; i++) {
            comb[i] = new float[COMBS[i]];
            comb[i + 8] = new float[COMBS[i] + SPREAD];
        }
        for (int i = 0; i < 4; i++) {
            pass[i] = new float[PASSES[i]];
            pass[i + 4] = new float[PASSES[i] + SPREAD];
        }
    }

    void set(float size, float damping) {
        feedback = 0.7f + 0.28f * size;
        damp = 0.05f + 0.5f * damping;
        predelay = Math.min((int) ((0.004f + 0.035f * size) * Audio.RATE), LONGEST_DELAY - 1);
    }

    void process(float[] input, float[] output, int frames, float wet) {
        for (int i = 0; i < frames; i++) {
            early[earlyAt] = input[i] * INPUT + 1.0e-20f;
            int from = earlyAt - predelay;
            float in = early[from < 0 ? from + LONGEST_DELAY : from];
            earlyAt = earlyAt + 1 == LONGEST_DELAY ? 0 : earlyAt + 1;

            float left = 0.0f;
            float right = 0.0f;

            for (int c = 0; c < 8; c++) {
                left += comb(c, in);
                right += comb(c + 8, in);
            }
            for (int a = 0; a < 4; a++) {
                left = allpass(a, left);
                right = allpass(a + 4, right);
            }

            output[i * 2] += left * wet;
            output[i * 2 + 1] += right * wet;
        }
    }

    void clear() {
        for (float[] line : comb) {
            Arrays.fill(line, 0.0f);
        }
        for (float[] line : pass) {
            Arrays.fill(line, 0.0f);
        }
        Arrays.fill(early, 0.0f);
        Arrays.fill(combStore, 0.0f);
    }

    private float comb(int c, float in) {
        float[] line = comb[c];
        int at = combAt[c];
        float out = line[at];

        combStore[c] = out * (1.0f - damp) + combStore[c] * damp;
        line[at] = in + combStore[c] * feedback;
        combAt[c] = at + 1 == line.length ? 0 : at + 1;
        return out;
    }

    private float allpass(int a, float in) {
        float[] line = pass[a];
        int at = passAt[a];
        float stored = line[at];

        line[at] = in + stored * 0.5f;
        passAt[a] = at + 1 == line.length ? 0 : at + 1;
        return stored - in;
    }
}
