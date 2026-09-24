package com.example.engine.netcode;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

public final class NetPlayer {
    static final int SENT = 32;

    public final int id;
    public final EntityState entity;
    public final Link link;
    public String name;
    public Object data;

    final ArrayDeque<Command> queue = new ArrayDeque<>();
    final Command last = new Command();
    final Snapshot[] sent = new Snapshot[SENT];
    final Pieces pieces = new Pieces();
    final Map<String, Double> cooldowns = new HashMap<>();

    int queued = -1;
    int processed = -1;
    float budget;
    int snapshotAck = -1;
    float viewTick;
    float suspicion;
    int packets;
    double packetWindow;
    int strikes;
    String lastOffence = "";
    boolean gone;
    boolean buffering = true;

    NetPlayer(int id, String name, EntityState entity, Link link) {
        this.id = id;
        this.name = name;
        this.entity = entity;
        this.link = link;

        for (int i = 0; i < SENT; i++) {
            sent[i] = new Snapshot();
        }
    }

    public int ping() {
        return (int) Math.round(link.rtt() * 1000.0);
    }

    public float loss() {
        return link.loss();
    }

    public float suspicion() {
        return suspicion;
    }

    public int strikes() {
        return strikes;
    }

    public String lastOffence() {
        return lastOffence;
    }

    public float viewTick() {
        return viewTick;
    }

    public int processed() {
        return processed;
    }

    public int queued() {
        return queue.size();
    }

    public Command lastCommand() {
        return last;
    }

    boolean ready(String action, float seconds, double now) {
        Double until = cooldowns.get(action);

        if (until != null && now < until) {
            return false;
        }
        cooldowns.put(action, now + seconds);
        return true;
    }
}
