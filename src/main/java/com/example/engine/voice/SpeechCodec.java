package com.example.engine.voice;

import java.util.Arrays;

public final class SpeechCodec {
    public static final int RATE = 16000;
    public static final int FRAME = 256;
    public static final int[] BITRATES = { 12000, 16000, 24000, 32000 };

    static final int[] BANDS = { 0, 4, 8, 12, 16, 20, 24, 28, 32, 40, 48, 56, 64, 76, 88, 100, 116, 132, 156, 180, 212, 256 };

    private static final int COUNT = BANDS.length - 1;
    private static final float SCALE = 32768.0f;
    private static final float SHAPE = 0.4f;
    private static final float DEADZONE = 0.1f;
    private static final int STEPS = 128;
    private static final int PREFIX = 14;

    private final Mdct mdct = new Mdct(FRAME);
    private final float[] history = new float[FRAME * 2];
    private final float[] spectrum = new float[FRAME];
    private final float[] decoded = new float[FRAME];
    private final float[] previous = new float[FRAME];
    private final float[] output = new float[FRAME * 2];
    private final float[] tail = new float[FRAME];
    private final int[] level = new int[COUNT];
    private final int[] quantized = new int[FRAME];
    private final float[] steps = new float[COUNT];
    private final short[] model = new short[160];
    private final RangeCoder.Encoder encoder = new RangeCoder.Encoder();
    private final RangeCoder.Decoder decoder = new RangeCoder.Decoder();

    private int bytes;
    private int lost;
    private long noise = 0x2545F491L;

    public SpeechCodec(int bitrate) {
        bitrate(bitrate);
    }

    public void bitrate(int bitrate) {
        int clamped = Math.max(6000, Math.min(bitrate, 64000));
        bytes = Math.max(8, clamped * FRAME / RATE / 8);
    }

    public int maxBytes() {
        return bytes;
    }

    public void reset() {
        Arrays.fill(history, 0.0f);
        Arrays.fill(tail, 0.0f);
        Arrays.fill(previous, 0.0f);
        lost = 0;
    }

    public int encode(float[] pcm, int offset, byte[] out, int outOffset) {
        System.arraycopy(history, FRAME, history, 0, FRAME);

        for (int i = 0; i < FRAME; i++) {
            history[FRAME + i] = pcm[offset + i] * SCALE;
        }
        mdct.forward(history, 0, spectrum);

        for (int b = 0; b < COUNT; b++) {
            double sum = 0.0;

            for (int i = BANDS[b]; i < BANDS[b + 1]; i++) {
                sum += spectrum[i] * spectrum[i];
            }

            double rms = Math.sqrt(sum / (BANDS[b + 1] - BANDS[b]) + 1e-9);
            level[b] = Math.max(0, Math.min(63, (int) Math.round(2.0 * Math.log(rms) / Math.log(2.0))));
        }

        int low = 0;
        int high = STEPS - 1;

        while (low < high) {
            int middle = (low + high) >>> 1;

            if (write(middle) <= bytes) {
                high = middle;
            } else {
                low = middle + 1;
            }
        }

        write(low);
        return encoder.copy(out, outOffset);
    }

    public int decode(byte[] data, int offset, int length, float[] pcm, int pcmOffset) {
        if (data == null || length <= 0) {
            conceal();
        } else {
            lost = 0;
            read(data, offset, length);
            System.arraycopy(decoded, 0, previous, 0, FRAME);
        }

        mdct.inverse(decoded, output);

        for (int i = 0; i < FRAME; i++) {
            pcm[pcmOffset + i] = (output[i] + tail[i]) / SCALE;
        }
        System.arraycopy(output, FRAME, tail, 0, FRAME);
        return FRAME;
    }

    private int write(int step) {
        RangeCoder.Encoder out = encoder.reset();
        Arrays.fill(model, (short) (RangeCoder.ONE / 2));
        out.direct(step, 7);
        out.direct(level[0], 6);

        for (int b = 1; b < COUNT; b++) {
            signed(out, level[b] - level[b - 1], 0);
        }

        steps(step);

        for (int b = 0; b < COUNT; b++) {
            int kind = Math.min(3, b / 6);
            float inverse = 1.0f / steps[b];
            boolean any = false;

            for (int i = BANDS[b]; i < BANDS[b + 1]; i++) {
                float scaled = Math.abs(spectrum[i]) * inverse;
                int value = Math.min((int) (scaled + 0.5f - DEADZONE), 16000);
                quantized[i] = spectrum[i] < 0.0f ? -value : value;
                any |= value != 0;
            }

            out.bit(model, 20 + kind, any ? 1 : 0);

            if (!any) {
                continue;
            }

            int context = 0;

            for (int i = BANDS[b]; i < BANDS[b + 1]; i++) {
                int value = quantized[i];
                int magnitude = Math.abs(value);
                out.bit(model, 24 + kind * 3 + context, magnitude == 0 ? 0 : 1);

                if (magnitude != 0) {
                    magnitude(out, magnitude - 1, 40 + kind * (PREFIX + 1));
                    out.direct(value < 0 ? 1 : 0, 1);
                }
                context = Math.min(2, magnitude);
            }
        }
        return out.finish();
    }

    private void read(byte[] data, int offset, int length) {
        RangeCoder.Decoder in = decoder.start(data, offset, length);
        Arrays.fill(model, (short) (RangeCoder.ONE / 2));
        int step = in.direct(7);
        level[0] = in.direct(6);

        for (int b = 1; b < COUNT; b++) {
            level[b] = Math.max(0, Math.min(63, level[b - 1] + signed(in, 0)));
        }

        steps(step);

        for (int b = 0; b < COUNT; b++) {
            int kind = Math.min(3, b / 6);
            int from = BANDS[b];
            int to = BANDS[b + 1];

            if (in.bit(model, 20 + kind) == 0) {
                Arrays.fill(decoded, from, to, 0.0f);
                fill(b, 0.0f, to - from);
                continue;
            }

            int context = 0;
            float sum = 0.0f;
            int zeros = 0;

            for (int i = from; i < to; i++) {
                int magnitude = in.bit(model, 24 + kind * 3 + context) == 0 ? 0 : 1 + magnitude(in, 40 + kind * (PREFIX + 1));

                if (magnitude != 0 && in.direct(1) == 1) {
                    decoded[i] = -magnitude * steps[b];
                } else {
                    decoded[i] = magnitude * steps[b];
                }
                sum += decoded[i] * decoded[i];
                zeros += magnitude == 0 ? 1 : 0;
                context = Math.min(2, magnitude);
            }
            fill(b, sum, zeros);
        }
    }

    private void fill(int band, float energy, int zeros) {
        if (zeros == 0) {
            return;
        }

        int from = BANDS[band];
        int to = BANDS[band + 1];
        float target = (float) Math.pow(2.0, level[band] * 0.5);
        float wanted = target * target * (to - from) * 0.55f - energy;

        if (wanted <= 0.0f) {
            return;
        }

        float amplitude = (float) Math.sqrt(3.0 * wanted / zeros);

        for (int i = from; i < to; i++) {
            if (decoded[i] == 0.0f) {
                decoded[i] = amplitude * random();
            }
        }
    }

    private void conceal() {
        lost++;
        float fade = lost > 6 ? 0.0f : (float) Math.pow(0.72, lost);

        for (int i = 0; i < FRAME; i++) {
            decoded[i] = previous[i] * fade * (i > 24 && random() < 0.0f ? -1.0f : 1.0f);
        }
    }

    private void steps(int step) {
        for (int b = 0; b < COUNT; b++) {
            steps[b] = (float) Math.pow(2.0, step * 0.25 - 8.0 + SHAPE * level[b] * 0.5);
        }
    }

    private float random() {
        noise ^= noise << 13;
        noise ^= noise >>> 17;
        noise ^= noise << 5;
        return ((noise & 0xFFFFFF) / (float) 0x800000) - 1.0f;
    }

    private void signed(RangeCoder.Encoder out, int value, int base) {
        out.bit(model, base, value == 0 ? 0 : 1);

        if (value == 0) {
            return;
        }

        out.bit(model, base + 1, value < 0 ? 1 : 0);
        int magnitude = Math.abs(value) - 1;

        for (int i = 0; i < 8; i++) {
            if (magnitude == i) {
                out.bit(model, base + 2 + i, 0);
                return;
            }
            out.bit(model, base + 2 + i, 1);
        }
        out.direct(Math.min(magnitude - 8, 63), 6);
    }

    private int signed(RangeCoder.Decoder in, int base) {
        if (in.bit(model, base) == 0) {
            return 0;
        }

        boolean negative = in.bit(model, base + 1) == 1;
        int magnitude = 0;

        while (magnitude < 8 && in.bit(model, base + 2 + magnitude) == 1) {
            magnitude++;
        }
        if (magnitude == 8) {
            magnitude += in.direct(6);
        }
        magnitude++;
        return negative ? -magnitude : magnitude;
    }

    private void magnitude(RangeCoder.Encoder out, int value, int base) {
        int group = 32 - Integer.numberOfLeadingZeros(value + 1) - 1;

        for (int i = 0; i < PREFIX; i++) {
            if (i == group) {
                out.bit(model, base + i, 0);
                break;
            }
            out.bit(model, base + i, 1);
        }
        if (group > 0) {
            out.direct(value + 1 - (1 << group), group);
        }
    }

    private int magnitude(RangeCoder.Decoder in, int base) {
        int group = 0;

        while (group < PREFIX && in.bit(model, base + group) == 1) {
            group++;
        }
        return (1 << group) - 1 + (group > 0 ? in.direct(group) : 0);
    }
}
