package com.example.engine.netcode;

import java.net.SocketAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Link {
    private static final int RING = 1024;
    private static final int MAX_MESSAGE = 1024;
    private static final int RELIABLE_BUDGET = 480;
    private static final int MAX_PENDING = 256;

    public final SocketAddress address;
    public int reliableBudget = RELIABLE_BUDGET;
    int token;

    private int sequence;
    private int remote = -1;
    private int remoteBits;
    private final int[] sentSeq = new int[RING];
    private final double[] sentAt = new double[RING];
    private final boolean[] acked = new boolean[RING];

    private double rtt = 0.1;
    private double jitter;
    private float loss;
    private double lastReceived;
    private double lastSent = -1.0;

    private long bytesOut;
    private long bytesIn;
    private long windowOut;
    private long windowIn;
    private double windowStart;
    private float rateOut;
    private float rateIn;

    private final List<Outgoing> outgoing = new ArrayList<>();
    private final Map<Integer, byte[]> early = new HashMap<>();
    private final ArrayDeque<byte[]> delivered = new ArrayDeque<>();
    private int nextOut;
    private int nextIn;
    private boolean overflow;

    private static final class Outgoing {
        int id;
        byte[] data;
        double lastSent = -1.0;
    }

    public Link(SocketAddress address, double now) {
        this.address = address;
        this.lastReceived = now;
        this.windowStart = now;
        Arrays.fill(sentSeq, -1);
    }

    public double rtt() {
        return rtt;
    }

    public double jitter() {
        return jitter;
    }

    public float loss() {
        return loss;
    }

    public float kilobytesOut() {
        return rateOut / 1024.0f;
    }

    public float kilobytesIn() {
        return rateIn / 1024.0f;
    }

    public long totalOut() {
        return bytesOut;
    }

    public long totalIn() {
        return bytesIn;
    }

    public double silence(double now) {
        return now - lastReceived;
    }

    public double sinceSent(double now) {
        return lastSent < 0.0 ? Double.MAX_VALUE : now - lastSent;
    }

    int remoteSequence() {
        return remote;
    }

    void jump(int next) {
        sequence = next & 0xFFFF;
    }

    public boolean overflowed() {
        return overflow;
    }

    public void reliable(byte[] message) {
        if (outgoing.size() >= MAX_PENDING) {
            overflow = true;
            return;
        }

        Outgoing entry = new Outgoing();
        entry.id = nextOut;
        entry.data = message;
        nextOut = (nextOut + 1) & 0xFFFF;
        outgoing.add(entry);
    }

    public boolean due(double now) {
        double wait = Math.max(rtt * 1.25, 0.03);

        for (Outgoing entry : outgoing) {
            if (entry.lastSent < 0.0 || now - entry.lastSent >= wait) {
                return true;
            }
        }
        return false;
    }

    public int pending() {
        return outgoing.size();
    }

    public byte[] takeMessage() {
        return delivered.poll();
    }

    public int write(BitWriter out, double now) {
        int seq = sequence;
        int slot = seq % RING;

        sentSeq[slot] = seq;
        sentAt[slot] = now;
        acked[slot] = false;
        sequence = (sequence + 1) & 0xFFFF;
        lastSent = now;

        out.bits(seq, 16);
        out.bits(remote < 0 ? 0xFFFF : remote, 16);
        out.bits(remoteBits, 32);
        out.bits((nextIn - 1) & 0xFFFF, 16);

        int budget = reliableBudget;
        int count = 0;
        double wait = Math.max(rtt * 1.25, 0.03);

        for (Outgoing entry : outgoing) {
            if ((entry.lastSent < 0.0 || now - entry.lastSent >= wait) && entry.data.length <= budget) {
                count++;
                budget -= entry.data.length + 4;
            }
            if (budget <= 0) {
                break;
            }
        }

        out.varint(count);
        budget = reliableBudget;
        int written = 0;

        for (Outgoing entry : outgoing) {
            if (count == 0) {
                break;
            }
            if ((entry.lastSent < 0.0 || now - entry.lastSent >= wait) && entry.data.length <= budget) {
                out.bits(entry.id, 16);
                out.varint(entry.data.length);
                out.raw(entry.data, 0, entry.data.length);
                entry.lastSent = now;
                budget -= entry.data.length + 4;
                count--;
                written++;
            }
        }
        return written;
    }

    public void counted(int sentBytes, int receivedBytes, double now) {
        bytesOut += sentBytes;
        bytesIn += receivedBytes;
        windowOut += sentBytes;
        windowIn += receivedBytes;

        if (now - windowStart >= 1.0) {
            double span = now - windowStart;
            rateOut = (float) (windowOut / span);
            rateIn = (float) (windowIn / span);
            windowOut = 0;
            windowIn = 0;
            windowStart = now;
        }
    }

    public boolean read(BitReader in, double now) {
        int seq = in.bits(16);
        int ack = in.bits(16);
        int ackBits = in.bits(32);
        int reliableAck = in.bits(16);

        if (in.broken() || !fresh(seq)) {
            return false;
        }

        lastReceived = now;
        acknowledge(ack, now);

        for (int i = 0; i < 32; i++) {
            if ((ackBits & (1 << i)) != 0) {
                acknowledge((ack - 1 - i) & 0xFFFF, now);
            }
        }

        settle(reliableAck);

        int count = in.varint();

        for (int i = 0; i < count && !in.broken(); i++) {
            int id = in.bits(16);
            int length = in.varint();

            if (length < 0 || length > MAX_MESSAGE || length * 8 > in.remainingBits()) {
                return false;
            }

            byte[] data = new byte[length];
            in.raw(data, 0, length);
            accept(id, data);
        }
        return !in.broken();
    }

    private boolean fresh(int seq) {
        if (remote < 0) {
            remote = seq;
            remoteBits = 0;
            return true;
        }

        int diff = (seq - remote) & 0xFFFF;

        if (diff == 0) {
            return false;
        }

        if (diff < 32768) {
            remoteBits = diff > 32 ? 0 : (diff == 32 ? 0 : remoteBits << diff) | (1 << (diff - 1));
            remote = seq;
            return true;
        }

        int back = ((remote - seq) & 0xFFFF) - 1;

        if (back >= 32 || (remoteBits & (1 << back)) != 0) {
            return false;
        }
        remoteBits |= 1 << back;
        return true;
    }

    private void acknowledge(int seq, double now) {
        if (seq == 0xFFFF && sentSeq[seq % RING] != seq) {
            return;
        }

        int slot = seq % RING;

        if (sentSeq[slot] != seq || acked[slot]) {
            return;
        }

        acked[slot] = true;
        double sample = now - sentAt[slot];

        if (sample >= 0.0 && sample < 5.0) {
            double error = sample - rtt;
            rtt += error * 0.1;
            jitter += (Math.abs(error) - jitter) * 0.1;
        }
        loss *= 0.98f;

        int old = (seq - 40) & 0xFFFF;
        int oldSlot = old % RING;

        if (sentSeq[oldSlot] == old && !acked[oldSlot]) {
            acked[oldSlot] = true;
            loss += 0.02f;
        }
    }

    private void settle(int reliableAck) {
        outgoing.removeIf(entry -> ((reliableAck - entry.id) & 0xFFFF) < 32768);
    }

    private void accept(int id, byte[] data) {
        int ahead = (id - nextIn) & 0xFFFF;

        if (ahead >= 32768 || ahead > MAX_PENDING) {
            return;
        }

        if (ahead == 0) {
            delivered.add(data);
            nextIn = (nextIn + 1) & 0xFFFF;

            byte[] next;

            while ((next = early.remove(nextIn)) != null) {
                delivered.add(next);
                nextIn = (nextIn + 1) & 0xFFFF;
            }
        } else if (early.size() < MAX_PENDING) {
            early.putIfAbsent(id, data);
        }
    }
}
