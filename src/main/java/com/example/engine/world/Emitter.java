package com.example.engine.world;

import com.example.engine.math.Vertex;
import com.example.engine.scene.Light;
import com.example.engine.scene.ParticleKind;

public class Emitter {
    public ParticleKind kind = ParticleKind.GLOW;
    public Vertex position = new Vertex(0, 0, 0);
    public Vertex direction = new Vertex(0, 1, 0);
    public Vertex color = new Vertex(1, 1, 1);

    public float spread = 0.6f;
    public float size = 0.06f;
    public float life = 1.2f;
    public float rate = 12.0f;
    public Light light;
    public float brightness;
    public float[] points;

    private float pending;
    private float clock;

    public int due(float dt) {
        pending += rate * dt;

        int count = (int) pending;
        pending -= count;

        return count;
    }

    public void flicker(float dt) {
        if (light == null) {
            return;
        }
        clock += dt;
        float wave = (float) (Math.sin(clock * 11.0) * 0.5 + Math.sin(clock * 17.3 + 1.3) * 0.3 + Math.sin(clock * 5.1) * 0.2);
        light.intensity = brightness * (1.0f + 0.12f * wave);
    }

    public static Emitter fire(Vertex at, float size) {
        Emitter fire = new Emitter();
        fire.kind = ParticleKind.FIRE;
        fire.position = at;
        fire.direction = new Vertex(0.0f, 0.6f * size, 0.0f);
        fire.spread = 0.5f * size;
        fire.color = new Vertex(1.0f, 1.0f, 1.0f);
        fire.size = 0.16f * size;
        fire.life = 0.8f;
        fire.rate = 60.0f * Math.max(size, 0.2f);
        return fire;
    }

    public static Emitter smoke(Vertex at, float size) {
        Emitter smoke = new Emitter();
        smoke.kind = ParticleKind.SMOKE;
        smoke.position = at;
        smoke.direction = new Vertex(0.0f, 0.8f, 0.0f);
        smoke.spread = 0.3f;
        smoke.color = new Vertex(0.35f, 0.34f, 0.33f);
        smoke.size = 0.3f * size;
        smoke.life = 5.0f;
        smoke.rate = 10.0f * Math.max(size, 0.3f);
        return smoke;
    }

    public static Emitter sparks(Vertex at, Vertex direction, float rate) {
        Emitter sparks = new Emitter();
        sparks.kind = ParticleKind.SPARK;
        sparks.position = at;
        sparks.direction = direction;
        sparks.spread = 3.0f;
        sparks.color = new Vertex(1.0f, 0.8f, 0.5f);
        sparks.size = 0.015f;
        sparks.life = 1.4f;
        sparks.rate = rate;
        return sparks;
    }
}
