package com.example.engine.netcode;

import java.net.SocketAddress;
import java.util.List;

public final class Forge {
    private final Transport transport;
    private final SocketAddress server;
    private final Link link;

    public Forge(Transport transport, SocketAddress server, int token) {
        this.transport = transport;
        this.server = server;
        this.link = new Link(server, 0.0);
        this.link.token = token;
    }

    public static int token(NetServer server, int playerId) {
        return server.player(playerId).link.token;
    }

    public Forge ahead(NetServer server, int playerId) {
        link.jump(server.player(playerId).link.remoteSequence() + 200);
        return this;
    }

    public void commands(double now, int newest, Command... list) {
        BitWriter out = new BitWriter();
        Protocol.header(out, Protocol.DATA);
        out.bits(link.token, 32);
        link.write(out, now);
        out.varint(0);
        out.bits(list.length, 4);
        out.bits(newest, 32);

        Command before = null;

        for (Command c : list) {
            c.write(out, before);
            before = c;
        }
        byte[] packet = out.finish();
        transport.send(server, packet, packet.length);
    }

    public void raw(byte[] data) {
        transport.send(server, data, data.length);
    }

    public void data(double now, byte[] payload) {
        BitWriter out = new BitWriter();
        Protocol.header(out, Protocol.DATA);
        out.bits(link.token, 32);
        link.write(out, now);
        out.raw(payload, 0, payload.length);
        byte[] packet = out.finish();
        transport.send(server, packet, packet.length);
    }

    public static Link link(double now) {
        return new Link(null, now);
    }

    public static byte[] packet(Link link, double now, byte[] payload) {
        BitWriter out = new BitWriter();
        link.write(out, now);
        out.raw(payload, 0, payload.length);
        return out.finish();
    }

    public static byte[] open(Link link, byte[] packet, double now) {
        BitReader in = new BitReader(packet, 0, packet.length);

        if (!link.read(in, now)) {
            return null;
        }
        byte[] rest = new byte[in.remainingBits() / 8];
        in.raw(rest, 0, rest.length);
        return rest;
    }

    public static List<byte[]> split(byte[] packet) {
        return new Pieces().split(packet, 7);
    }

    static byte[] join(Pieces pieces, byte[] piece) {
        BitReader in = new BitReader(piece, 0, piece.length);
        in.bits(16);
        in.bits(3);
        in.bits(32);
        return pieces.join(in, 0.0);
    }

    public static byte[] backwards(List<byte[]> parts) {
        Pieces pieces = new Pieces();
        byte[] whole = null;

        for (int i = parts.size() - 1; i >= 0; i--) {
            byte[] result = join(pieces, parts.get(i));

            if (result != null) {
                whole = result;
            }
        }
        return whole;
    }

    public static int encode(Snapshot now, Snapshot base) {
        BitWriter out = new BitWriter();
        Snapshot.write(out, now, base);
        return out.finish().length;
    }

    public static Snapshot roundtrip(Snapshot now, Snapshot base) {
        BitWriter out = new BitWriter();
        Snapshot.write(out, now, base);
        byte[] data = out.finish();
        Snapshot into = new Snapshot();
        Snapshot.read(new BitReader(data, 0, data.length), base, into, 10000);
        return into;
    }

    public static Command roundtrip(Command c, Command before) {
        BitWriter out = new BitWriter();
        c.write(out, before);
        byte[] data = out.finish();
        Command read = new Command();
        read.read(new BitReader(data, 0, data.length), before);
        return read;
    }
}
