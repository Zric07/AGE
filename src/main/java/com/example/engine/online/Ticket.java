package com.example.engine.online;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class Ticket {
    public final String match;
    public final String player;
    public final String name;
    public final int team;
    public final int rating;
    public final byte[] client;
    public final byte[] server;
    public final long expires;

    public Ticket(String match, String player, String name, int team, int rating, byte[] client, byte[] server, long expires) {
        this.match = match;
        this.player = player;
        this.name = name;
        this.team = team;
        this.rating = rating;
        this.client = client;
        this.server = server;
        this.expires = expires;
    }

    public byte[] sign(Identity master) {
        byte[] body = body();
        byte[] signature = master.sign(body);
        byte[] out = new byte[64 + body.length];
        System.arraycopy(signature, 0, out, 0, 64);
        System.arraycopy(body, 0, out, 64, body.length);
        return out;
    }

    public static Ticket read(byte[] data, byte[] masterSignKey) {
        if (data == null || data.length < 65 || data.length > 600) {
            return null;
        }

        byte[] signature = Arrays.copyOf(data, 64);
        byte[] body = Arrays.copyOfRange(data, 64, data.length);

        if (!Crypto.verify(masterSignKey, body, signature)) {
            return null;
        }

        String[] f = Fields.split(new String(body, StandardCharsets.UTF_8), 8);
        byte[] client = Crypto.unhex(f[5]);
        byte[] server = Crypto.unhex(f[6]);

        if (client == null || server == null) {
            return null;
        }
        return new Ticket(f[0], f[1], f[2], Fields.whole(f[3], -1), Fields.whole(f[4], 1500), client, server,
                Fields.wholeLong(f[7], 0L));
    }

    public String check(byte[] clientKey, byte[] serverKey, long nowSeconds) {
        if (expires < nowSeconds) {
            return "Eintrittskarte abgelaufen";
        }
        if (!Crypto.same(client, clientKey)) {
            return "Eintrittskarte gehoert jemand anderem";
        }
        if (!Crypto.same(server, serverKey)) {
            return "Eintrittskarte gilt fuer einen anderen Server";
        }
        return null;
    }

    private byte[] body() {
        return Fields.join(match, player, name, team, rating, Crypto.hex(client), Crypto.hex(server), expires)
                .getBytes(StandardCharsets.UTF_8);
    }
}
