package com.example.engine.online;

import java.net.SocketAddress;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.DoubleSupplier;

import com.example.engine.netcode.Transport;

public final class Relay implements Transport {
    public int bytesPerSecond = 96 * 1024;
    public float idle = 60.0f;

    private final Transport inner;
    private final Map<Long, Pair> pairs = new HashMap<>();
    private final byte[] scratch = new byte[2048 + 16];
    private final SocketAddress[] source = new SocketAddress[1];
    private DoubleSupplier clock = () -> System.nanoTime() / 1.0e9;
    private long forwarded;
    private double expired;
    private long refused;

    private static final class Pair {
        SocketAddress a;
        SocketAddress b;
        double heard;
        double budget;
        double budgetAt;
    }

    public Relay(Transport inner) {
        this.inner = inner;
    }

    public Relay clock(DoubleSupplier clock) {
        this.clock = clock;
        return this;
    }

    public void open(long token, SocketAddress a, SocketAddress b) {
        Pair pair = new Pair();
        pair.a = a;
        pair.b = b;
        pair.heard = clock.getAsDouble();
        pair.budget = bytesPerSecond;
        pair.budgetAt = pair.heard;
        pairs.put(token, pair);
    }

    public void close(long token) {
        pairs.remove(token);
    }

    public int pairs() {
        return pairs.size();
    }

    public long forwarded() {
        return forwarded;
    }

    public long refused() {
        return refused;
    }

    @Override
    public void send(SocketAddress to, byte[] data, int length) {
        inner.send(to, data, length);
    }

    @Override
    public int receive(byte[] buffer, SocketAddress[] from) {
        while (true) {
            int length = inner.receive(scratch, source);

            if (length < 0) {
                expire();
                return -1;
            }

            int type = length > 0 ? scratch[0] & 0xFF : -1;

            if (type == NatTransport.RELAY) {
                forward(source[0], length);
                continue;
            }
            if (type == NatTransport.PROBE || type == NatTransport.PROBE_ACK) {
                continue;
            }

            int copied = Math.min(length, buffer.length);
            System.arraycopy(scratch, 0, buffer, 0, copied);
            from[0] = source[0];
            return copied;
        }
    }

    @Override
    public SocketAddress local() {
        return inner.local();
    }

    @Override
    public void close() {
        inner.close();
    }

    private void forward(SocketAddress sender, int length) {
        if (length < 10) {
            return;
        }

        Pair pair = pairs.get(NatTransport.getLong(scratch, 1));

        if (pair == null) {
            refused++;
            return;
        }

        SocketAddress target = sender.equals(pair.a) ? pair.b : sender.equals(pair.b) ? pair.a : null;
        double now = clock.getAsDouble();
        pair.budget = Math.min(bytesPerSecond, pair.budget + (now - pair.budgetAt) * bytesPerSecond);
        pair.budgetAt = now;

        if (target == null || pair.budget < length) {
            refused++;
            return;
        }

        pair.budget -= length;
        pair.heard = now;
        forwarded++;
        inner.send(target, scratch, length);
    }

    private void expire() {
        if (pairs.isEmpty()) {
            return;
        }

        double now = clock.getAsDouble();

        if (now - expired < 1.0) {
            return;
        }
        expired = now;
        Iterator<Pair> all = pairs.values().iterator();

        while (all.hasNext()) {
            if (now - all.next().heard > idle) {
                all.remove();
            }
        }
    }
}
