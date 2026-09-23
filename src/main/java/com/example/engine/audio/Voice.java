package com.example.engine.audio;

import com.example.engine.math.Vertex;
import com.example.engine.scene.Node;

public final class Voice {
    static final int DELAY = 64;

    public final Sound sound;
    public final Bus bus;
    public final boolean loop;

    volatile float volume;
    volatile float pitch = 1.0f;
    volatile boolean positional;
    volatile float x;
    volatile float y;
    volatile float z;
    volatile float vx;
    volatile float vy;
    volatile float vz;
    volatile float near = 1.0f;
    volatile float far = 60.0f;
    volatile int priority;
    volatile float fadeIn;
    volatile float stopAfter = -1.0f;
    volatile float occlusionTarget;
    volatile boolean finished;
    volatile boolean paused;

    private long movedAt;
    Node followed;

    double cursor;
    float gain;
    float left;
    float right;
    float send;
    float coefLeft = 1.0f;
    float coefRight = 1.0f;
    float lowLeft;
    float lowRight;
    float doppler = 1.0f;
    float occlusion;
    float fade = 1.0f;
    float fadeStep;
    float audibility;
    boolean real;
    float targetLeft;
    float targetRight;
    float targetSend;
    float targetCoefLeft = 1.0f;
    float targetCoefRight = 1.0f;
    float targetDelayLeft;
    float targetDelayRight;
    float step = 1.0f;
    boolean benched;
    boolean started;
    final float[] delay = new float[DELAY];
    int delayAt;
    float delayLeft;
    float delayRight;

    Voice(Sound sound, Bus bus, float volume, boolean loop) {
        this.sound = sound;
        this.bus = bus;
        this.volume = volume;
        this.loop = loop;
    }

    public Voice volume(float value) {
        volume = Math.max(value, 0.0f);
        return this;
    }

    public float volume() {
        return volume;
    }

    public Voice pitch(float value) {
        pitch = Math.min(Math.max(value, 0.1f), 4.0f);
        return this;
    }

    public Voice at(Vertex where) {
        return at(where.x, where.y, where.z);
    }

    public Voice at(float px, float py, float pz) {
        long now = System.nanoTime();

        if (positional && movedAt != 0L) {
            float dt = (now - movedAt) / 1.0e9f;

            if (dt > 0.001f && dt < 0.5f) {
                float sx = (px - x) / dt;
                float sy = (py - y) / dt;
                float sz = (pz - z) / dt;

                if (sx * sx + sy * sy + sz * sz > Audio.TELEPORT * Audio.TELEPORT) {
                    vx = 0.0f;
                    vy = 0.0f;
                    vz = 0.0f;
                } else {
                    float blend = Math.min(dt * 10.0f, 1.0f);
                    vx += (sx - vx) * blend;
                    vy += (sy - vy) * blend;
                    vz += (sz - vz) * blend;
                }
            }
        }

        x = px;
        y = py;
        z = pz;
        movedAt = now;
        positional = true;
        return this;
    }

    public Voice follow(Node node) {
        followed = node;

        if (node != null) {
            at(node.center());
        }
        return this;
    }

    public Voice velocity(float x, float y, float z) {
        vx = x;
        vy = y;
        vz = z;
        return this;
    }

    public Voice range(float near, float far) {
        this.near = Math.max(near, 0.01f);
        this.far = Math.max(far, this.near + 0.01f);
        return this;
    }

    public Voice priority(int value) {
        priority = value;
        return this;
    }

    public Voice fadeIn(float seconds) {
        fadeIn = Math.max(seconds, 0.0f);
        return this;
    }

    public void stop() {
        stop(0.02f);
    }

    public void stop(float seconds) {
        stopAfter = Math.max(seconds, 0.005f);
    }

    public Voice pause(boolean on) {
        paused = on;
        return this;
    }

    public boolean playing() {
        return !finished;
    }

    public boolean audible() {
        return real && !finished;
    }

    public boolean positional() {
        return positional;
    }

    public Vertex position() {
        return new Vertex(x, y, z);
    }

    public float occlusion() {
        return occlusion;
    }

    public float time() {
        return (float) (cursor / Audio.RATE);
    }
}
