package com.example.game.night;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.example.engine.audio.Audio;
import com.example.engine.audio.Music;
import com.example.engine.audio.Sound;
import com.example.engine.audio.SoundEvent;
import com.example.engine.world.Player;
import com.example.engine.math.Vertex;

class NightSounds {
    private static final float HEAR_RANGE = 22.0f;
    private static final float FEAR_RANGE = 14.0f;

    private final Audio audio;
    private final Map<String, Vertex> lastSeen = new HashMap<>();

    private Music lobbyMusic;
    private Music nightMusic;
    private Sound hit;
    private Sound step;
    private SoundEvent steps;
    private SoundEvent landing;
    private Sound heart;

    private boolean wasOnGround = true;
    private float footTimer;
    private float heartTimer;

    NightSounds(Audio audio) {
        this.audio = audio;
    }

    void start() {
        hit = audio.load("/sounds/treffer.wav");
        step = audio.load("/sounds/schritt.wav");
        heart = Sound.tone(Audio.RATE, 0.26f, 52.0f, 7.0f);

        if (step == null) {
            step = Sound.noise(Audio.RATE, 0.10f, 200.0f, 80.0f, 11.0f);
        }

        steps = new SoundEvent(step).pitch(0.88f, 1.12f).volume(0.8f, 1.0f).limit(4).range(1.5f, HEAR_RANGE);
        landing = new SoundEvent(audio.load("/sounds/landen.wav"), step).pitch(0.9f, 1.05f).limit(2);

        lobbyMusic = audio.music("/music/lobby.wav").volume(0.34f).loop(true);
        nightMusic = audio.music("/music/nacht.wav").volume(0.30f).loop(true);
    }

    void stop() {
        lobbyMusic.stop(0.3f);
        nightMusic.stop(0.3f);
    }

    void lobby() {
        audio.playMusic(lobbyMusic, 1.5f);
    }

    void night() {
        lastSeen.clear();
        audio.playMusic(nightMusic, 2.5f);
    }

    void dawn() {
        nightMusic.stop(4.0f);
    }

    void hit(float volume) {
        audio.play(hit, volume);
    }

    void steps(Player player, float dt) {
        if (player.body.onGround && !wasOnGround) {
            landing.play(audio, 0.45f);
        }
        wasOnGround = player.body.onGround;

        footTimer -= dt;

        float pace = player.running() ? 0.32f : player.crouching ? 0.85f : 0.48f;
        boolean walking = player.body.onGround
                && new Vertex(player.body.velocity.x, 0.0f, player.body.velocity.z).length() > 0.8f;

        if (walking && footTimer <= 0.0f) {
            footTimer = pace;
            steps.play(audio, player.crouching ? 0.10f : 0.26f);
        }
    }

    void others(List<Participant> players, Vertex me, float dt) {
        for (Participant other : players) {
            if (other.local) {
                continue;
            }

            Vertex before = lastSeen.put(other.id, other.position);
            float moved = before == null ? 0.0f : other.position.subtract(before).length();
            float distance = other.position.subtract(me).length();

            if (moved > 0.04f && distance < HEAR_RANGE && Math.random() < dt * 3.0) {
                steps.playAt(audio, other.position, 0.5f);
            }
        }
    }

    void heartbeat(Vertex danger, Vertex me, float dt) {
        float distance = danger == null ? Float.MAX_VALUE : danger.subtract(me).length();

        if (distance > FEAR_RANGE) {
            heartTimer = 0.0f;
            return;
        }

        heartTimer -= dt;

        if (heartTimer <= 0.0f) {
            float closeness = 1.0f - distance / FEAR_RANGE;

            heartTimer = 1.05f - closeness * 0.62f;
            audio.play(heart, 0.22f + closeness * 0.55f);
        }
    }
}
