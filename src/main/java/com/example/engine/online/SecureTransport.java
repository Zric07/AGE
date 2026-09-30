package com.example.engine.online;

import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.DoubleSupplier;

import com.example.engine.netcode.Transport;

public final class SecureTransport implements Transport {
    public interface Admission {
        String admit(SocketAddress from, byte[] clientKey, byte[] payload);
    }

    public enum State { NONE, CONNECTING, READY, FAILED }

    static final int KEY_REQUEST = 0xE0;
    static final int HELLO = 0xE1;
    static final int WELCOME = 0xE2;
    static final int DATA = 0xE3;
    static final int REFUSE = 0xE4;
    static final int KEY = 0xE5;

    public static final int OVERHEAD = 9 + Crypto.TAG;

    private static final byte[] NAME = "AGEJ sicher 1".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_QUEUE = 64;
    private static final int MAX_PAYLOAD = 600;
    private static final double RETRY = 0.25;
    private static final double GIVE_UP = 10.0;
    private static final double IDLE = 60.0;
    private static final int MAX_PER_UPDATE = 4096;

    public boolean trustOnFirstUse = true;
    public boolean serve;

    private final Transport inner;
    private final Identity identity;
    private final Map<SocketAddress, byte[]> trusted = new HashMap<>();
    private final Map<SocketAddress, byte[]> payloads = new HashMap<>();
    private final Map<SocketAddress, Session> sessions = new HashMap<>();
    private final Map<Integer, Session> served = new HashMap<>();
    private final Map<SocketAddress, Outgoing> connecting = new HashMap<>();
    private final Map<SocketAddress, byte[][]> welcomes = new HashMap<>();
    private final Map<SocketAddress, double[]> limits = new HashMap<>();
    private final Map<SocketAddress, String> failures = new HashMap<>();
    private final byte[] scratch = new byte[2048];
    private final byte[] packet = new byte[2048 + OVERHEAD];
    private final SocketAddress[] source = new SocketAddress[1];

    private Admission admission = (from, key, payload) -> null;
    private DoubleSupplier clock = () -> System.nanoTime() / 1.0e9;
    private double lastPump = -1.0;
    private double globalTokens = 200.0;
    private double globalAt;
    private int handshakes;
    private int refused;
    private int broken;
    private int replayed;

    private static final class Session {
        final SocketAddress address;
        final int id;
        final boolean responder;
        final Crypto.Aead send;
        final Crypto.Aead receive;
        final byte[] peerKey;
        final byte[] payload;
        SocketAddress real;
        long sent;
        long highest = -1;
        long window;
        double heard;

        Session(SocketAddress address, int id, boolean responder, byte[] sendKey, byte[] receiveKey,
                byte[] peerKey, byte[] payload, double now) {
            this.address = address;
            this.real = address;
            this.id = id;
            this.responder = responder;
            this.send = new Crypto.Aead(sendKey);
            this.receive = new Crypto.Aead(receiveKey);
            this.peerKey = peerKey;
            this.payload = payload;
            this.heard = now;
        }
    }

    private static final class Outgoing {
        final ArrayDeque<byte[]> queue = new ArrayDeque<>();
        byte[] ephemeral;
        byte[] ephemeralPublic;
        byte[] chain;
        byte[] hash;
        byte[] hello;
        byte[] server;
        double started;
        double sentAt = -1.0;
        boolean asking;
    }

    public SecureTransport(Transport inner, Identity identity) {
        this.inner = inner;
        this.identity = identity == null ? Identity.create() : identity;
    }

    public SecureTransport admission(Admission admission) {
        this.admission = admission == null ? (from, key, payload) -> null : admission;
        return this;
    }

    public SecureTransport clock(DoubleSupplier clock) {
        this.clock = clock;
        return this;
    }

    public SecureTransport serving(boolean on) {
        serve = on;
        return this;
    }

    public Identity identity() {
        return identity;
    }

    public Transport inner() {
        return inner;
    }

    public SecureTransport trust(SocketAddress address, byte[] serverKey) {
        if (serverKey != null && serverKey.length == Crypto.KEY) {
            trusted.put(address, serverKey.clone());
        }
        return this;
    }

    public byte[] trusted(SocketAddress address) {
        byte[] key = trusted.get(address);
        return key == null ? null : key.clone();
    }

    public SecureTransport hello(SocketAddress address, byte[] payload) {
        if (payload != null && payload.length <= MAX_PAYLOAD) {
            payloads.put(address, payload.clone());
        }
        return this;
    }

    public State state(SocketAddress address) {
        if (sessions.containsKey(address)) {
            return State.READY;
        }
        if (connecting.containsKey(address)) {
            return State.CONNECTING;
        }
        return failures.containsKey(address) ? State.FAILED : State.NONE;
    }

    public String reason(SocketAddress address) {
        return failures.getOrDefault(address, "");
    }

    public boolean ready(SocketAddress address) {
        return sessions.containsKey(address);
    }

    public byte[] peerKey(SocketAddress address) {
        Session session = sessions.get(address);
        return session == null ? null : session.peerKey.clone();
    }

    public byte[] payload(SocketAddress address) {
        Session session = sessions.get(address);
        return session == null || session.payload == null ? null : session.payload.clone();
    }

    public SocketAddress real(SocketAddress address) {
        Session session = sessions.get(address);
        return session == null ? null : session.real;
    }

    public int sessions() {
        return sessions.size();
    }

    public int handshakes() {
        return handshakes;
    }

    public int refused() {
        return refused;
    }

    public int broken() {
        return broken;
    }

    public int replayed() {
        return replayed;
    }

    public void connect(SocketAddress address) {
        if (!sessions.containsKey(address)) {
            outgoing(address);
        }
    }

    public void forget(SocketAddress address) {
        Session session = sessions.remove(address);

        if (session != null && session.responder) {
            served.remove(session.id);
        }
        connecting.remove(address);
        welcomes.remove(address);
    }

    @Override
    public void send(SocketAddress to, byte[] data, int length) {
        Session session = sessions.get(to);

        if (session != null) {
            seal(session, data, 0, length);
            return;
        }

        Outgoing out = outgoing(to);

        if (out != null && out.queue.size() < MAX_QUEUE) {
            out.queue.add(Arrays.copyOf(data, length));
        }
    }

    @Override
    public int receive(byte[] buffer, SocketAddress[] from) {
        pump();

        for (int i = 0; i < MAX_PER_UPDATE; i++) {
            int length = inner.receive(scratch, source);

            if (length < 0) {
                return -1;
            }
            if (length < 1) {
                continue;
            }

            int type = scratch[0] & 0xFF;

            if (type == DATA) {
                int opened = data(source[0], length, buffer, from);

                if (opened >= 0) {
                    return opened;
                }
            } else {
                control(type, source[0], length);
            }
        }
        return -1;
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

    private Outgoing outgoing(SocketAddress to) {
        Outgoing out = connecting.get(to);

        if (out != null) {
            return out;
        }

        failures.remove(to);
        out = new Outgoing();
        out.started = now();
        connecting.put(to, out);

        byte[] key = trusted.get(to);

        if (key == null) {
            if (!trustOnFirstUse) {
                fail(to, "Schluessel des Servers unbekannt");
                return null;
            }
            out.asking = true;
        } else {
            prepare(out, key, payloads.get(to));
        }
        transmit(to, out);
        return out;
    }

    private void prepare(Outgoing out, byte[] server, byte[] payload) {
        out.server = server;
        out.ephemeral = Crypto.x25519Private();
        out.ephemeralPublic = Crypto.x25519Public(out.ephemeral);

        byte[] chain = Crypto.sha256(NAME);
        byte[] hash = Crypto.sha256(NAME, server);
        hash = Crypto.sha256(hash, out.ephemeralPublic);

        byte[][] step = Crypto.hkdf(chain, Crypto.x25519(out.ephemeral, server));
        chain = step[0];
        byte[] first = Crypto.seal(step[1], hash, identity.raw());
        hash = Crypto.sha256(hash, first);

        step = Crypto.hkdf(chain, identity.agree(server));
        chain = step[0];
        byte[] second = Crypto.seal(step[1], hash, payload == null ? new byte[0] : payload);
        hash = Crypto.sha256(hash, second);

        byte[] hello = new byte[1 + Crypto.KEY + first.length + second.length];
        hello[0] = (byte) HELLO;
        System.arraycopy(out.ephemeralPublic, 0, hello, 1, Crypto.KEY);
        System.arraycopy(first, 0, hello, 1 + Crypto.KEY, first.length);
        System.arraycopy(second, 0, hello, 1 + Crypto.KEY + first.length, second.length);

        out.chain = chain;
        out.hash = hash;
        out.hello = hello;
        out.asking = false;
    }

    private void transmit(SocketAddress to, Outgoing out) {
        out.sentAt = now();

        if (out.asking) {
            byte[] ask = new byte[64];
            ask[0] = (byte) KEY_REQUEST;
            inner.send(to, ask, ask.length);
        } else {
            inner.send(to, out.hello, out.hello.length);
        }
    }

    private void pump() {
        double now = now();

        if (now - lastPump < 0.005) {
            return;
        }
        lastPump = now;

        Iterator<Map.Entry<SocketAddress, Outgoing>> all = connecting.entrySet().iterator();

        while (all.hasNext()) {
            Map.Entry<SocketAddress, Outgoing> entry = all.next();
            Outgoing out = entry.getValue();

            if (now - out.started > GIVE_UP) {
                all.remove();
                failures.put(entry.getKey(), "keine Antwort");
            } else if (now - out.sentAt >= RETRY) {
                transmit(entry.getKey(), out);
            }
        }

        if (sessions.size() > 0) {
            Iterator<Session> each = sessions.values().iterator();

            while (each.hasNext()) {
                Session session = each.next();

                if (now - session.heard > IDLE) {
                    each.remove();

                    if (session.responder) {
                        served.remove(session.id);
                    }
                    welcomes.remove(session.address);
                }
            }
        }

        if (limits.size() > 1024) {
            limits.clear();
        }
    }

    private void seal(Session session, byte[] data, int offset, int length) {
        if (length > scratch.length || session.sent >= 0xFFFFFFFFL) {
            return;
        }

        long counter = session.sent++;
        packet[0] = (byte) DATA;
        putInt(packet, 1, session.id);
        putInt(packet, 5, (int) counter);

        int sealed = session.send.seal(counter, packet, 9, data, offset, length, packet, 9);

        if (sealed > 0) {
            inner.send(session.real, packet, 9 + sealed);
        }
    }

    private int data(SocketAddress address, int length, byte[] buffer, SocketAddress[] from) {
        if (length < OVERHEAD) {
            return -1;
        }

        int id = getInt(scratch, 1);
        long counter = getInt(scratch, 5) & 0xFFFFFFFFL;
        Session session = sessions.get(address);

        if (session == null || session.id != id) {
            session = served.get(id);
        }
        if (session == null) {
            return -1;
        }

        if (!fresh(session, counter)) {
            replayed++;
            return -1;
        }
        if (length - 9 - Crypto.TAG > buffer.length) {
            return -1;
        }

        int opened = session.receive.open(counter, scratch, 9, scratch, 9, length - 9, buffer, 0);

        if (opened < 0) {
            broken++;
            return -1;
        }

        accept(session, counter);
        session.heard = now();

        if (!address.equals(session.real)) {
            session.real = address;
        }
        from[0] = session.address;
        return opened;
    }

    private static boolean fresh(Session session, long counter) {
        if (counter > session.highest) {
            return true;
        }

        long back = session.highest - counter;
        return back < 64 && (session.window & (1L << back)) == 0;
    }

    private static void accept(Session session, long counter) {
        if (counter > session.highest) {
            long shift = counter - session.highest;
            session.window = shift >= 64 ? 0L : session.window << shift;
            session.window |= 1L;
            session.highest = counter;
        } else {
            session.window |= 1L << (session.highest - counter);
        }
    }

    private void control(int type, SocketAddress address, int length) {
        switch (type) {
            case KEY_REQUEST -> {
                if (serve && length >= 64 && allowed(address)) {
                    byte[] answer = new byte[1 + Crypto.KEY];
                    answer[0] = (byte) KEY;
                    System.arraycopy(identity.raw(), 0, answer, 1, Crypto.KEY);
                    inner.send(address, answer, answer.length);
                }
            }
            case KEY -> key(address, length);
            case HELLO -> {
                if (serve) {
                    hello(address, length);
                }
            }
            case WELCOME -> welcome(address, length);
            case REFUSE -> refusal(address, length);
            default -> {
            }
        }
    }

    private void key(SocketAddress address, int length) {
        Outgoing out = connecting.get(address);

        if (out == null || !out.asking || length != 1 + Crypto.KEY) {
            return;
        }

        byte[] key = Arrays.copyOfRange(scratch, 1, 1 + Crypto.KEY);
        trusted.put(address, key);
        prepare(out, key, payloads.get(address));
        transmit(address, out);
    }

    private boolean allowed(SocketAddress address) {
        double now = now();
        globalTokens = Math.min(200.0, globalTokens + (now - globalAt) * 200.0);
        globalAt = now;

        double[] limit = limits.computeIfAbsent(address, key -> new double[] { 4.0, now });
        limit[0] = Math.min(4.0, limit[0] + (now - limit[1]) * 2.0);
        limit[1] = now;

        if (limit[0] < 1.0 || globalTokens < 1.0) {
            return false;
        }
        limit[0] -= 1.0;
        globalTokens -= 1.0;
        return true;
    }

    private void hello(SocketAddress address, int length) {
        int fixed = 1 + Crypto.KEY + Crypto.KEY + Crypto.TAG;

        if (length < fixed + Crypto.TAG || length > fixed + Crypto.TAG + MAX_PAYLOAD) {
            return;
        }

        byte[] ephemeral = Arrays.copyOfRange(scratch, 1, 1 + Crypto.KEY);
        byte[][] known = welcomes.get(address);

        if (known != null && Arrays.equals(known[0], ephemeral)) {
            inner.send(address, known[1], known[1].length);
            return;
        }
        if (!allowed(address)) {
            return;
        }

        try {
            byte[] first = Arrays.copyOfRange(scratch, 1 + Crypto.KEY, fixed);
            byte[] second = Arrays.copyOfRange(scratch, fixed, length);
            byte[] own = identity.raw();

            byte[] chain = Crypto.sha256(NAME);
            byte[] hash = Crypto.sha256(Crypto.sha256(NAME, own), ephemeral);
            byte[][] step = Crypto.hkdf(chain, identity.agree(ephemeral));
            chain = step[0];
            byte[] client = Crypto.open(step[1], hash, first);

            if (client == null || client.length != Crypto.KEY) {
                broken++;
                return;
            }
            hash = Crypto.sha256(hash, first);

            step = Crypto.hkdf(chain, identity.agree(client));
            chain = step[0];
            byte[] payload = Crypto.open(step[1], hash, second);

            if (payload == null) {
                broken++;
                return;
            }
            hash = Crypto.sha256(hash, second);

            String reason = admission.admit(address, client, payload);

            if (reason != null) {
                refused++;
                refuse(address, ephemeral, reason);
                return;
            }

            byte[] mine = Crypto.x25519Private();
            byte[] minePublic = Crypto.x25519Public(mine);
            hash = Crypto.sha256(hash, minePublic);
            chain = Crypto.hkdf(chain, Crypto.x25519(mine, ephemeral))[0];
            step = Crypto.hkdf(chain, Crypto.x25519(mine, client));
            chain = step[0];

            int id;

            do {
                id = Crypto.randomInt();
            } while (id == 0 || served.containsKey(id));

            byte[] idBytes = new byte[4];
            putInt(idBytes, 0, id);
            byte[] third = Crypto.seal(step[1], hash, idBytes);
            hash = Crypto.sha256(hash, third);
            byte[][] keys = Crypto.hkdf(chain, hash);

            Session old = sessions.get(address);

            if (old != null && old.responder) {
                served.remove(old.id);
            }

            Session session = new Session(address, id, true, keys[1], keys[0], client, payload, now());
            sessions.put(address, session);
            served.put(id, session);
            handshakes++;

            byte[] welcome = new byte[1 + Crypto.KEY + third.length];
            welcome[0] = (byte) WELCOME;
            System.arraycopy(minePublic, 0, welcome, 1, Crypto.KEY);
            System.arraycopy(third, 0, welcome, 1 + Crypto.KEY, third.length);
            welcomes.put(address, new byte[][] { ephemeral, welcome });
            inner.send(address, welcome, welcome.length);
        } catch (IllegalArgumentException bad) {
            broken++;
        }
    }

    private void refuse(SocketAddress address, byte[] ephemeral, String reason) {
        byte[] text = reason.getBytes(StandardCharsets.UTF_8);
        byte[] answer = new byte[1 + 8 + Math.min(text.length, 200)];
        answer[0] = (byte) REFUSE;
        System.arraycopy(ephemeral, 0, answer, 1, 8);
        System.arraycopy(text, 0, answer, 9, answer.length - 9);
        inner.send(address, answer, answer.length);
    }

    private void welcome(SocketAddress address, int length) {
        Outgoing out = connecting.get(address);

        if (out == null || out.hello == null || length != 1 + Crypto.KEY + 4 + Crypto.TAG) {
            return;
        }

        try {
            byte[] theirs = Arrays.copyOfRange(scratch, 1, 1 + Crypto.KEY);
            byte[] third = Arrays.copyOfRange(scratch, 1 + Crypto.KEY, length);
            byte[] hash = Crypto.sha256(out.hash, theirs);
            byte[] chain = Crypto.hkdf(out.chain, Crypto.x25519(out.ephemeral, theirs))[0];
            byte[][] step = Crypto.hkdf(chain, identity.agree(theirs));
            chain = step[0];
            byte[] idBytes = Crypto.open(step[1], hash, third);

            if (idBytes == null) {
                broken++;
                return;
            }

            hash = Crypto.sha256(hash, third);
            byte[][] keys = Crypto.hkdf(chain, hash);
            Session session = new Session(address, getInt(idBytes, 0), false, keys[0], keys[1], out.server, null, now());

            connecting.remove(address);
            sessions.put(address, session);
            handshakes++;

            for (byte[] data : out.queue) {
                seal(session, data, 0, data.length);
            }
        } catch (IllegalArgumentException bad) {
            broken++;
        }
    }

    private void refusal(SocketAddress address, int length) {
        Outgoing out = connecting.get(address);

        if (out == null || out.ephemeralPublic == null || length < 9) {
            return;
        }
        for (int i = 0; i < 8; i++) {
            if (scratch[1 + i] != out.ephemeralPublic[i]) {
                return;
            }
        }

        connecting.remove(address);
        fail(address, new String(scratch, 9, length - 9, StandardCharsets.UTF_8));
    }

    private void fail(SocketAddress address, String reason) {
        connecting.remove(address);
        failures.put(address, reason);
    }

    private static void putInt(byte[] target, int at, int value) {
        target[at] = (byte) (value >>> 24);
        target[at + 1] = (byte) (value >>> 16);
        target[at + 2] = (byte) (value >>> 8);
        target[at + 3] = (byte) value;
    }

    private static int getInt(byte[] source, int at) {
        return (source[at] & 0xFF) << 24 | (source[at + 1] & 0xFF) << 16 | (source[at + 2] & 0xFF) << 8 | source[at + 3] & 0xFF;
    }
}
