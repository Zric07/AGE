package com.example.engine.netcode;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class BitWriter {
    private byte[] data;
    private long scratch;
    private int filled;
    private int bytes;

    public BitWriter() {
        this(256);
    }

    public BitWriter(int capacity) {
        data = new byte[Math.max(capacity, 16)];
    }

    public BitWriter reset() {
        scratch = 0L;
        filled = 0;
        bytes = 0;
        return this;
    }

    public BitWriter bits(int value, int count) {
        long masked = count == 32 ? value & 0xFFFFFFFFL : value & ((1L << count) - 1L);

        scratch |= masked << filled;
        filled += count;

        while (filled >= 8) {
            put((byte) scratch);
            scratch >>>= 8;
            filled -= 8;
        }
        return this;
    }

    public BitWriter flag(boolean on) {
        return bits(on ? 1 : 0, 1);
    }

    public BitWriter varint(int value) {
        int rest = value;

        while ((rest & ~0x7F) != 0) {
            bits((rest & 0x7F) | 0x80, 8);
            rest >>>= 7;
        }
        return bits(rest, 8);
    }

    public BitWriter signed(int value) {
        return varint((value << 1) ^ (value >> 31));
    }

    public BitWriter small(int value) {
        int zig = (value << 1) ^ (value >> 31);

        if (zig < 16) {
            bits(0, 1);
            return bits(zig, 4);
        }
        bits(1, 1);
        return varint(zig);
    }

    public BitWriter text(String text) {
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        varint(raw.length);

        for (byte b : raw) {
            bits(b, 8);
        }
        return this;
    }

    public BitWriter raw(byte[] source, int offset, int length) {
        for (int i = 0; i < length; i++) {
            bits(source[offset + i], 8);
        }
        return this;
    }

    public int bitLength() {
        return bytes * 8 + filled;
    }

    public int length() {
        return bytes + (filled > 0 ? 1 : 0);
    }

    public byte[] finish() {
        if (filled > 0) {
            put((byte) scratch);
            scratch = 0L;
            filled = 0;
        }
        return Arrays.copyOf(data, bytes);
    }

    public int finishInto(byte[] target, int offset) {
        if (filled > 0) {
            put((byte) scratch);
            scratch = 0L;
            filled = 0;
        }
        System.arraycopy(data, 0, target, offset, bytes);
        return bytes;
    }

    private void put(byte value) {
        if (bytes == data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
        data[bytes++] = value;
    }
}
