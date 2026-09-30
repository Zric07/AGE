package com.example.engine.voice;

import java.net.SocketAddress;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

import com.example.engine.netcode.EntityState;
import com.example.engine.netcode.NetPlayer;
import com.example.engine.netcode.NetServer;
import com.example.engine.netcode.Transport;
import com.example.engine.online.Mux;

public final class VoiceRelay {
    public float nearRange = 25.0f;
    public int bytesPerSecond = 8000;
    public boolean allowAll = true;

    private final Transport transport;
    private final NetServer server;
    private final byte[] incoming = new byte[2048];
    private final byte[] outgoing = new byte[2048];
    private final SocketAddress[] from = new SocketAddress[1];
    private final Map<Integer, float[]> budgets = new HashMap<>();
    private final Set<Long> blocked = new HashSet<>();
    private ToIntFunction<NetPlayer> team = player -> 0;
    private long forwarded;
    private long refused;

    public VoiceRelay(Transport transport, NetServer server) {
        this.transport = transport;
        this.server = server;
    }

    public VoiceRelay team(ToIntFunction<NetPlayer> team) {
        this.team = team;
        return this;
    }

    public void block(NetPlayer listener, NetPlayer speaker, boolean on) {
        long key = (long) listener.id << 32 | (speaker.id & 0xFFFFFFFFL);

        if (on) {
            blocked.add(key);
        } else {
            blocked.remove(key);
        }
    }

    public long forwarded() {
        return forwarded;
    }

    public long refused() {
        return refused;
    }

    public void update() {
        int length;
        double now = server.time();

        while ((length = transport.receive(incoming, from)) >= 0) {
            if (length < 7 || (incoming[0] & 0xFF) != Mux.VOICE || incoming[1] != VoiceChat.UP) {
                continue;
            }

            NetPlayer speaker = server.player(from[0]);

            if (speaker == null || !afford(speaker, length, now)) {
                refused++;
                continue;
            }

            int channel = incoming[4] & 0xFF;

            if (channel == VoiceChat.ALL && !allowAll) {
                channel = VoiceChat.TEAM;
            }

            outgoing[0] = (byte) Mux.VOICE;
            outgoing[1] = (byte) VoiceChat.DOWN;
            outgoing[2] = (byte) speaker.id;
            outgoing[3] = (byte) (speaker.id >>> 8);
            System.arraycopy(incoming, 2, outgoing, 4, length - 2);
            int size = length + 2;
            int speakerTeam = team.applyAsInt(speaker);

            for (NetPlayer listener : server.players()) {
                if (listener == speaker || blocked.contains((long) listener.id << 32 | (speaker.id & 0xFFFFFFFFL))) {
                    continue;
                }
                if (channel == VoiceChat.TEAM && team.applyAsInt(listener) != speakerTeam) {
                    continue;
                }
                if (channel == VoiceChat.NEAR && !near(speaker.entity, listener.entity)) {
                    continue;
                }

                transport.send(listener.link.address, outgoing, size);
                forwarded++;
            }
        }
    }

    private boolean near(EntityState a, EntityState b) {
        if (a == null || b == null) {
            return false;
        }

        float dx = a.x - b.x;
        float dy = a.y - b.y;
        float dz = a.z - b.z;
        return dx * dx + dy * dy + dz * dz <= nearRange * nearRange;
    }

    private boolean afford(NetPlayer speaker, int length, double now) {
        float[] budget = budgets.computeIfAbsent(speaker.id, id -> new float[] { bytesPerSecond, (float) now });
        budget[0] = Math.min(bytesPerSecond, budget[0] + (float) (now - budget[1]) * bytesPerSecond);
        budget[1] = (float) now;

        if (budget[0] < length) {
            return false;
        }
        budget[0] -= length;
        return true;
    }
}
