package com.example.engine.voice;

public final class VoiceInput {
    public float threshold = 9.0f;
    public float floorDb = -58.0f;
    public float hangover = 0.35f;
    public float targetDb = -20.0f;
    public float maxGain = 8.0f;
    public boolean autoGain = true;

    private float noise = -60.0f;
    private float gain = 1.0f;
    private float hold;
    private float level = -90.0f;
    private float highX;
    private float highY;
    private boolean speech;

    public boolean process(float[] frame, int offset, int count) {
        double sum = 0.0;

        for (int i = offset; i < offset + count; i++) {
            float x = frame[i];
            float y = 0.97f * (highY + x - highX);
            highX = x;
            highY = y;
            frame[i] = y;
            sum += y * y;
        }

        float rms = (float) Math.sqrt(sum / count + 1e-12);
        level = (float) (20.0 * Math.log10(rms));
        float seconds = (float) count / SpeechCodec.RATE;

        if (level < noise) {
            noise += (level - noise) * 0.3f;
        } else {
            noise += Math.min(level - noise, 6.0f) * seconds * 0.4f;
        }

        boolean loud = level > Math.max(noise + threshold, floorDb);

        if (loud) {
            hold = hangover;
        } else {
            hold -= seconds;
        }
        speech = loud || hold > 0.0f;

        if (autoGain && loud) {
            float wanted = (float) Math.pow(10.0, (targetDb - level) / 20.0);
            wanted = Math.max(0.5f, Math.min(wanted, maxGain));
            gain += (wanted - gain) * Math.min(1.0f, seconds * 2.0f);
        }

        float peak = 0.0f;

        for (int i = offset; i < offset + count; i++) {
            frame[i] *= gain;
            peak = Math.max(peak, Math.abs(frame[i]));
        }
        if (peak > 0.98f) {
            float down = 0.98f / peak;

            for (int i = offset; i < offset + count; i++) {
                frame[i] *= down;
            }
            gain *= down;
        }
        return speech;
    }

    public boolean speech() {
        return speech;
    }

    public float level() {
        return level;
    }

    public float noise() {
        return noise;
    }

    public float gain() {
        return gain;
    }
}
