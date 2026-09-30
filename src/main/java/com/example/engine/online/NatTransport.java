package com.example.engine.online;

import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

import com.example.engine.netcode.Transport;

public final class NatTransport implements Transport {
    public enum Route { UNKNOWN, PROBING, DIRECT, RELAY, FAILED }

    static final int PROBE = 0xF0;
    static final int PROBE_ACK = 0xF1;
    static final int RELAY = 0xF2;
    static final int QUERY = 0xF3;
    static final int INFO = 0xF4;

    private static final double PROBE_EVERY = 0.1;
    private static final int MAX_INFO = 400;

    public float punchTime = 2.5f;

    private final Transport inner;
    private final Map<SocketAddress, Peer> peers = new HashMap<>();
    private final Map<SocketAddress, Peer> byReal = new HashMap<>();
    private final Map<Long, Peer> byToken = new HashMap<>();
    private final Map<SocketAddress, Answer> answers = new HashMap<>();
    private final byte[] scratch = new byte[2048];
    private final byte[] wrapped = new byte[2048 + 9];
    private final SocketAddress[] source = new SocketAddress[1];

    private Supplier<byte[]> info;
    private DoubleSupplier clock = () -> System.nanoTime() / 1.0e9;
    private double lastPump = -1.0;
    private long relayed;
    private long direct;

    private static final class Peer {
        SocketAddress virtual;
        List<SocketAddress> candidates;
        SocketAddress relay;
        long token;
        Route route = Route.PROBING;
        SocketAddress direct;
        double started;
        double probed = -1.0;
    }

    public static final class Answer {
        public final byte[] data;
        public final float ping;
        final int nonce;
        final double asked;

        Answer(int nonce, double asked, byte[] data, float ping) {
            this.nonce = nonce;
            this.asked = asked;
            this.data = data;
            this.ping = ping;
        }
    }

    public NatTransport(Transport inner) {
        this.inner = inner;
    }

    public NatTransport clock(DoubleSupplier clock) {
        this.clock = clock;
        return this;
    }

    public NatTransport info(Supplier<byte[]> info) {
        this.info = info;
        return this;
    }

    public Transport inner() {
        return inner;
    }

    public void introduce(SocketAddress virtual, List<SocketAddress> candidates, SocketAddress relay, long token) {
        forget(virtual);

        Peer peer = new Peer();
        peer.virtual = virtual;
        peer.candidates = new ArrayList<>(candidates);

        if (!peer.candidates.contains(virtual)) {
            peer.candidates.add(0, virtual);
        }
        peer.relay = relay;
        peer.token = token;
        peer.started = now();
        peers.put(virtual, peer);
        byToken.put(token, peer);
        probe(peer);
    }

    public void forget(SocketAddress virtual) {
        Peer old = peers.remove(virtual);

        if (old != null) {
            byToken.remove(old.token);

            if (old.direct != null) {
                byReal.remove(old.direct);
            }
        }
    }

    public Route route(SocketAddress virtual) {
        Peer peer = peers.get(virtual);
        return peer == null ? Route.UNKNOWN : peer.route;
    }

    public SocketAddress direct(SocketAddress virtual) {
        Peer peer = peers.get(virtual);
        return peer == null ? null : peer.direct;
    }

    public long relayedPackets() {
        return relayed;
    }

    public long directPackets() {
        return direct;
    }

    public void query(SocketAddress server) {
        int nonce = Crypto.randomInt();
        byte[] ask = new byte[40];
        ask[0] = (byte) QUERY;
        putInt(ask, 1, nonce);
        answers.put(server, new Answer(nonce, now(), null, -1.0f));
        inner.send(server, ask, ask.length);
    }

    public Answer answer(SocketAddress server) {
        Answer answer = answers.get(server);
        return answer == null || answer.data == null ? null : answer;
    }

    @Override
    public void send(SocketAddress to, byte[] data, int length) {
        Peer peer = peers.get(to);

        if (peer == null) {
            inner.send(to, data, length);
            return;
        }

        switch (peer.route) {
            case DIRECT -> {
                direct++;
                inner.send(peer.direct, data, length);
            }
            case RELAY -> {
                if (length + 9 <= wrapped.length) {
                    wrapped[0] = (byte) RELAY;
                    putLong(wrapped, 1, peer.token);
                    System.arraycopy(data, 0, wrapped, 9, length);
                    relayed++;
                    inner.send(peer.relay, wrapped, length + 9);
                }
            }
            default -> {
                for (SocketAddress candidate : peer.candidates) {
                    inner.send(candidate, data, length);
                }
            }
        }
    }

    @Override
    public int receive(byte[] buffer, SocketAddress[] from) {
        pump();

        while (true) {
            int length = inner.receive(scratch, source);

            if (length < 0) {
                return -1;
            }
            if (length == 0) {
                continue;
            }

            SocketAddress sender = source[0];
            int type = scratch[0] & 0xFF;

            switch (type) {
                case PROBE, PROBE_ACK -> {
                    if (length >= 13) {
                        probed(type, sender);
                    }
                    continue;
                }
                case QUERY -> {
                    queried(sender, length);
                    continue;
                }
                case INFO -> {
                    informed(sender, length);
                    continue;
                }
                case RELAY -> {
                    int opened = unwrap(sender, length, buffer, from);

                    if (opened >= 0) {
                        return opened;
                    }
                    continue;
                }
                default -> {
                }
            }

            Peer peer = byReal.get(sender);
            int copied = Math.min(length, buffer.length);
            System.arraycopy(scratch, 0, buffer, 0, copied);
            from[0] = peer != null ? peer.virtual : sender;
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

    private double now() {
        return clock.getAsDouble();
    }

    private void pump() {
        double now = now();

        if (now - lastPump < 0.01) {
            return;
        }
        lastPump = now;

        for (Peer peer : peers.values()) {
            if (peer.route != Route.PROBING) {
                continue;
            }
            if (now - peer.started > punchTime) {
                peer.route = peer.relay != null ? Route.RELAY : Route.FAILED;
            } else if (now - peer.probed >= PROBE_EVERY) {
                probe(peer);
            }
        }
    }

    private void probe(Peer peer) {
        peer.probed = now();
        byte[] probe = new byte[13];
        probe[0] = (byte) PROBE;
        putLong(probe, 1, peer.token);

        for (int i = 0; i < peer.candidates.size(); i++) {
            putInt(probe, 9, i);
            inner.send(peer.candidates.get(i), probe, probe.length);
        }
    }

    private void probed(int type, SocketAddress sender) {
        Peer peer = byToken.get(getLong(scratch, 1));

        if (peer == null) {
            return;
        }

        if (type == PROBE) {
            byte[] ack = new byte[13];
            System.arraycopy(scratch, 0, ack, 0, 13);
            ack[0] = (byte) PROBE_ACK;
            inner.send(sender, ack, ack.length);
        }

        if (peer.route != Route.DIRECT) {
            peer.route = Route.DIRECT;
            peer.direct = sender;
            byReal.put(sender, peer);
        }
    }

    private void queried(SocketAddress sender, int length) {
        if (info == null || length < 32) {
            return;
        }

        byte[] data = info.get();
        int size = Math.min(data.length, Math.min(MAX_INFO, length * 3 - 5));
        byte[] reply = new byte[5 + size];
        reply[0] = (byte) INFO;
        System.arraycopy(scratch, 1, reply, 1, 4);
        System.arraycopy(data, 0, reply, 5, size);
        inner.send(sender, reply, reply.length);
    }

    private void informed(SocketAddress sender, int length) {
        Answer asked = answers.get(sender);

        if (asked == null || length < 5 || getInt(scratch, 1) != asked.nonce) {
            return;
        }

        byte[] data = new byte[length - 5];
        System.arraycopy(scratch, 5, data, 0, data.length);
        answers.put(sender, new Answer(asked.nonce, asked.asked, data, (float) ((now() - asked.asked) * 1000.0)));
    }

    private int unwrap(SocketAddress sender, int length, byte[] buffer, SocketAddress[] from) {
        if (length < 10) {
            return -1;
        }

        Peer peer = byToken.get(getLong(scratch, 1));

        if (peer == null || peer.relay == null || !peer.relay.equals(sender)) {
            return -1;
        }
        if (peer.route == Route.PROBING) {
            peer.route = Route.RELAY;
        }

        int copied = Math.min(length - 9, buffer.length);
        System.arraycopy(scratch, 9, buffer, 0, copied);
        from[0] = peer.virtual;
        return copied;
    }

    static void putInt(byte[] target, int at, int value) {
        for (int i = 0; i < 4; i++) {
            target[at + i] = (byte) (value >>> (24 - i * 8));
        }
    }

    static int getInt(byte[] source, int at) {
        int value = 0;

        for (int i = 0; i < 4; i++) {
            value = value << 8 | (source[at + i] & 0xFF);
        }
        return value;
    }

    static void putLong(byte[] target, int at, long value) {
        for (int i = 0; i < 8; i++) {
            target[at + i] = (byte) (value >>> (56 - i * 8));
        }
    }

    static long getLong(byte[] source, int at) {
        long value = 0;

        for (int i = 0; i < 8; i++) {
            value = value << 8 | (source[at + i] & 0xFF);
        }
        return value;
    }
}
