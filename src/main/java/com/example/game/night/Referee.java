package com.example.game.night;

import com.example.engine.net.Multiplayer;
import com.example.engine.net.Peer;

class Referee {
    private static final float STATE_STEP = 0.25f;
    private static final float MONSTER_REACH = 1.9f;
    private static final float MONSTER_BLOW = 1.1f;
    private static final float CLAIM_SLACK = 2.5f;

    private final Multiplayer net;
    private final Match match;

    private float stateTimer;
    private float blowTimer;

    Referee(Multiplayer net, Match match) {
        this.net = net;
        this.match = match;
    }

    boolean hosting() {
        return !net.running() || net.leader();
    }

    void update(float dt) {
        if (!hosting()) {
            return;
        }

        stateTimer += dt;

        if (stateTimer >= STATE_STEP) {
            stateTimer = 0.0f;
            share();
        }
    }

    void startNight() {
        if (hosting() && match.start()) {
            share();
        }
    }

    void received(Peer from, String message) {
        String rest = message.length() > 2 ? message.substring(2).trim() : "";

        if (message.startsWith("n ")) {
            if (!hosting() && from.id.equals(net.leaderId())) {
                match.read(message);
            }
        } else if (message.startsWith("x ") && hosting()) {
            claim(from.id, rest);
        } else if (message.startsWith("t ") && hosting() && rest.equals(from.id)) {
            kill(from.id);
        }
    }

    boolean strike(Participant me, float dt) {
        blowTimer -= dt;

        if (!me.monster() || !me.alive || blowTimer > 0.0f) {
            return false;
        }

        for (Participant other : match.alive()) {
            if (other.position.subtract(me.position).length() < MONSTER_REACH) {
                blowTimer = MONSTER_BLOW;

                if (hosting()) {
                    claim(me.id, other.id);
                } else {
                    net.send("x " + other.id);
                }
                return true;
            }
        }

        return false;
    }

    void died(Participant me) {
        if (!me.alive) {
            return;
        }

        if (hosting()) {
            kill(me.id);
        } else {
            net.send("t " + me.id);
            match.kill(me.id);
        }
    }

    private void claim(String hunter, String victim) {
        Participant monster = match.player(hunter);
        Participant prey = match.player(victim);

        if (monster == null || prey == null || !match.isMonster(hunter) || prey.monster() || !prey.alive) {
            return;
        }
        if (monster.position.subtract(prey.position).length() <= MONSTER_REACH + CLAIM_SLACK) {
            kill(victim);
        }
    }

    private void kill(String id) {
        match.kill(id);
        share();
    }

    private void share() {
        if (net.running()) {
            net.send(match.write());
        }
    }
}
