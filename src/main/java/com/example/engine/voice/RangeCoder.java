package com.example.engine.voice;

import java.util.Arrays;

final class RangeCoder {
    static final int ONE = 2048;
    private static final int SHIFT = 4;
    private static final long TOP = 1L << 24;
    private static final long MASK = 0xFFFFFFFFL;

    private RangeCoder() {
    }

    static final class Encoder {
        private byte[] out = new byte[512];
        private int length;
        private long low;
        private long range = MASK;
        private int cache;
        private long pending = 1;

        Encoder reset() {
            length = 0;
            low = 0;
            range = MASK;
            cache = 0;
            pending = 1;
            return this;
        }

        void bit(short[] model, int at, int bit) {
            long bound = (range >>> 11) * model[at];

            if (bit == 0) {
                range = bound;
                model[at] = (short) (model[at] + ((ONE - model[at]) >> SHIFT));
            } else {
                low += bound;
                range -= bound;
                model[at] = (short) (model[at] - (model[at] >> SHIFT));
            }
            normalize();
        }

        void direct(int value, int count) {
            for (int i = count - 1; i >= 0; i--) {
                range >>>= 1;

                if (((value >>> i) & 1) != 0) {
                    low += range;
                }
                normalize();
            }
        }

        int finish() {
            for (int i = 0; i < 5; i++) {
                shift();
            }
            while (length > 1 && out[length - 1] == 0) {
                length--;
            }
            return length - 1;
        }

        int copy(byte[] target, int offset) {
            System.arraycopy(out, 1, target, offset, length - 1);
            return length - 1;
        }

        byte[] bytes() {
            return out;
        }

        int size() {
            return length + (int) pending + 4;
        }

        private void normalize() {
            while (range < TOP) {
                range = (range << 8) & MASK;
                shift();
            }
        }

        private void shift() {
            if (low < 0xFF000000L || low > MASK) {
                int carry = (int) (low >>> 32);
                int temp = cache;

                do {
                    put((temp + carry) & 0xFF);
                    temp = 0xFF;
                } while (--pending != 0);
                cache = (int) ((low >>> 24) & 0xFF);
            }
            pending++;
            low = (low & 0x00FFFFFFL) << 8;
        }

        private void put(int value) {
            if (length == out.length) {
                out = Arrays.copyOf(out, out.length * 2);
            }
            out[length++] = (byte) value;
        }
    }

    static final class Decoder {
        private byte[] in;
        private int at;
        private int end;
        private long range;
        private long code;

        Decoder start(byte[] data, int offset, int length) {
            in = data;
            at = offset;
            end = offset + length;
            range = MASK;
            code = 0;

            for (int i = 0; i < 4; i++) {
                code = ((code << 8) | next()) & MASK;
            }
            return this;
        }

        int bit(short[] model, int index) {
            long bound = (range >>> 11) * model[index];
            int bit;

            if (code < bound) {
                range = bound;
                model[index] = (short) (model[index] + ((ONE - model[index]) >> SHIFT));
                bit = 0;
            } else {
                code -= bound;
                range -= bound;
                model[index] = (short) (model[index] - (model[index] >> SHIFT));
                bit = 1;
            }
            normalize();
            return bit;
        }

        int direct(int count) {
            int value = 0;

            for (int i = 0; i < count; i++) {
                range >>>= 1;
                int bit = code >= range ? 1 : 0;

                if (bit == 1) {
                    code -= range;
                }
                value = (value << 1) | bit;
                normalize();
            }
            return value;
        }

        private void normalize() {
            while (range < TOP) {
                range = (range << 8) & MASK;
                code = ((code << 8) | next()) & MASK;
            }
        }

        private int next() {
            return at < end ? in[at++] & 0xFF : 0;
        }
    }
}
