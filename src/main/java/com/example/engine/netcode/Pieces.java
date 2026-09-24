package com.example.engine.netcode;

import java.util.ArrayList;
import java.util.List;

final class Pieces {
    private static final int PIECE = Protocol.MTU - 32;
    private static final int MAX_PIECES = 64;
    private static final int GROUPS = 4;

    private static final class Group {
        int id;
        byte[][] parts;
        int arrived;
        double started;
    }

    private final List<Group> groups = new ArrayList<>();
    private int nextGroup;

    List<byte[]> split(byte[] packet, int token) {
        List<byte[]> made = new ArrayList<>();
        int count = (packet.length + PIECE - 1) / PIECE;

        if (count > MAX_PIECES) {
            return made;
        }

        int group = nextGroup;
        nextGroup = (nextGroup + 1) & 0xFFFF;

        for (int i = 0; i < count; i++) {
            int from = i * PIECE;
            int length = Math.min(PIECE, packet.length - from);
            BitWriter out = new BitWriter(length + 16);

            Protocol.header(out, Protocol.PIECE);
            out.bits(token, 32).bits(group, 16).bits(i, 8).bits(count, 8).varint(length);
            out.raw(packet, from, length);
            made.add(out.finish());
        }
        return made;
    }

    byte[] join(BitReader in, double now) {
        int group = in.bits(16);
        int index = in.bits(8);
        int count = in.bits(8);
        int length = in.varint();

        if (in.broken() || count < 1 || count > MAX_PIECES || index >= count || length <= 0
                || length > PIECE || length * 8 > in.remainingBits()) {
            return null;
        }

        Group found = null;

        for (Group g : groups) {
            if (g.id == group) {
                found = g;
            }
        }

        if (found == null) {
            groups.removeIf(g -> now - g.started > 1.0);

            if (groups.size() >= GROUPS) {
                groups.remove(0);
            }

            found = new Group();
            found.id = group;
            found.parts = new byte[count][];
            found.started = now;
            groups.add(found);
        }

        if (found.parts.length != count || found.parts[index] != null) {
            return null;
        }

        byte[] part = new byte[length];
        in.raw(part, 0, length);
        found.parts[index] = part;
        found.arrived++;

        if (found.arrived < count) {
            return null;
        }

        groups.remove(found);
        int total = 0;

        for (byte[] p : found.parts) {
            total += p.length;
        }

        byte[] whole = new byte[total];
        int at = 0;

        for (byte[] p : found.parts) {
            System.arraycopy(p, 0, whole, at, p.length);
            at += p.length;
        }
        return whole;
    }
}
