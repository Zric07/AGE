package com.example.engine.world;

import com.example.engine.math.Vertex;

public class Emitter {
    public Vertex position = new Vertex(0, 0, 0);
    public Vertex direction = new Vertex(0, 1, 0);
    public Vertex color = new Vertex(1, 1, 1);

    public float spread = 0.6f;
    public float size = 0.06f;
    public float life = 1.2f;
    public float rate = 12.0f;

    private float pending;

    public int due(float dt) {
        pending += rate * dt;

        int count = (int) pending;
        pending -= count;

        return count;
    }
}
