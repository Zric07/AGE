package com.example.engine.netcode;

import java.nio.charset.StandardCharsets;

public final class BitReader {
    private static final int MAX_TEXT = 4096;

    private byte[] data;
    private int end;
    private int at;
    private long scratch;
    private int filled;
    private boolean broken;

    public BitReader() {
        this(new byte[0], 0, 0);
    }

    public BitReader(byte[] data, int offset, int length) {
        wrap(data, offset, length);
    }

    public BitReader wrap(byte[] data, int offset, int length) {
        this.data = data;
        this.at = offset;
        this.end = Math.min(offset + length, data.length);
        this.scratch = 0L;
        this.filled = 0;
        this.broken = false;
        return this;
    }

    public boolean broken() {
        return broken;
    }

    public int remainingBits() {
        return (end - at) * 8 + filled;
    }

    public int bits(int count) {
        while (filled < count) {
            if (at >= end) {
                broken = true;
                return 0;
            }
            scratch |= (data[at++] & 0xFFL) << filled;
            filled += 8;
        }

        long mask = count == 32 ? 0xFFFFFFFFL : (1L << count) - 1L;
        int value = (int) (scratch & mask);

        scratch >>>= count;
        filled -= count;
        return value;
    }

    public boolean flag() {
        return bits(1) == 1;
    }

    public int varint() {
        int value = 0;

        for (int shift = 0; shift < 35; shift += 7) {
            int b = bits(8);
            value |= (b & 0x7F) << shift;

            if ((b & 0x80) == 0 || broken) {
                return value;
            }
        }
        broken = true;
        return 0;
    }

    public int signed() {
        int zig = varint();
        return (zig >>> 1) ^ -(zig & 1);
    }

    public int small() {
        int zig = bits(1) == 0 ? bits(4) : varint();
        return (zig >>> 1) ^ -(zig & 1);
    }

    public String text() {
        int length = varint();

        if (length < 0 || length > MAX_TEXT || length * 8 > remainingBits()) {
            broken = true;
            return "";
        }

        byte[] raw = new byte[length];

        for (int i = 0; i < length; i++) {
            raw[i] = (byte) bits(8);
        }
        return new String(raw, StandardCharsets.UTF_8);
    }

    public void raw(byte[] target, int offset, int length) {
        for (int i = 0; i < length; i++) {
            target[offset + i] = (byte) bits(8);
        }
    }
}
