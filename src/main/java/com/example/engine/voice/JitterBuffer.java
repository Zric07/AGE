package com.example.engine.voice;

final class JitterBuffer {
    static final float FRAME_SECONDS = (float) SpeechCodec.FRAME / SpeechCodec.RATE;

    private static final int SLOTS = 64;
    private static final int GIVE_UP = 8;

    private final byte[][] data = new byte[SLOTS][];
    private final int[] lengths = new int[SLOTS];
    private final int[] seqs = new int[SLOTS];
    private boolean playing;
    private int next;
    private int missing;
    private int delay = 3;
    private double base = Double.NaN;
    private double spread;
    private double firstAt = -1.0;
    private int newest = -1;
    private int late;
    private int concealed;
    private int end = -1;

    JitterBuffer() {
        java.util.Arrays.fill(seqs, -1);
    }

    boolean playing() {
        return playing;
    }

    int delay() {
        return delay;
    }

    int late() {
        return late;
    }

    int concealed() {
        return concealed;
    }

    void end(int seq) {
        end = seq & 0xFFFF;

        if (!playing) {
            firstAt = -1.0;
            newest = -1;
        }
    }

    void push(int seq, byte[] source, int offset, int length, double now) {
        end = -1;

        if (playing && before(seq, next)) {
            late++;
            return;
        }

        double expected = seq * FRAME_SECONDS;
        double offsetTime = now - expected;

        if (Double.isNaN(base) || offsetTime < base || Math.abs(offsetTime - base) > 2.0) {
            base = offsetTime;
        } else {
            base += 0.0005;
            spread = Math.max(offsetTime - base, spread * 0.995);
        }
        delay = Math.max(2, Math.min(10, 2 + (int) Math.ceil(spread / FRAME_SECONDS)));

        int slot = seq & (SLOTS - 1);

        if (data[slot] == null || data[slot].length < length) {
            data[slot] = new byte[Math.max(length, 64)];
        }
        System.arraycopy(source, offset, data[slot], 0, length);
        lengths[slot] = length;
        seqs[slot] = seq;

        if (newest < 0 || before(newest, seq)) {
            newest = seq;
        }

        if (!playing) {
            if (firstAt < 0.0) {
                firstAt = now;
                next = seq;
            } else if (before(seq, next)) {
                next = seq;
            }
            if (((newest - next) & 0xFFFF) + 1 >= delay || now - firstAt >= delay * FRAME_SECONDS) {
                playing = true;
                missing = 0;
            }
        } else if (((newest - next) & 0xFFFF) > delay + 6) {
            next = (newest - delay) & 0xFFFF;
        }
    }

    int pop(byte[][] out) {
        if (!playing) {
            return -2;
        }

        int slot = next & (SLOTS - 1);
        int length = -1;

        if (seqs[slot] == next) {
            out[0] = data[slot];
            length = lengths[slot];
            seqs[slot] = -1;
            missing = 0;
        } else if (next == end) {
            playing = false;
            firstAt = -1.0;
            newest = -1;
            end = -1;
            return -2;
        } else {
            missing++;
            concealed++;

            if (missing > GIVE_UP) {
                playing = false;
                firstAt = -1.0;
                newest = -1;
                return -2;
            }
        }
        next = (next + 1) & 0xFFFF;
        return length;
    }

    private static boolean before(int a, int b) {
        int diff = (b - a) & 0xFFFF;
        return diff != 0 && diff < 32768;
    }
}
