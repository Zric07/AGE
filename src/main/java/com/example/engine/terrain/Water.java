package com.example.engine.terrain;

import com.example.engine.math.Vertex;

public final class Water {
    public float height;
    public float x1;
    public float z1;
    public float x2;
    public float z2;

    public Vertex color = new Vertex(0.02f, 0.09f, 0.10f);
    public float clarity = 6.0f;
    public float waves = 0.25f;
    public float foam = 1.0f;

    public Water(float height, float x1, float z1, float x2, float z2) {
        this.height = height;
        this.x1 = Math.min(x1, x2);
        this.z1 = Math.min(z1, z2);
        this.x2 = Math.max(x1, x2);
        this.z2 = Math.max(z1, z2);
    }

    public Water color(float r, float g, float b) {
        color = new Vertex(r, g, b);
        return this;
    }

    public Water clarity(float meters) {
        clarity = Math.max(meters, 0.1f);
        return this;
    }

    public Water waves(float meters) {
        waves = Math.max(meters, 0.0f);
        return this;
    }

    public boolean covers(float x, float z) {
        return x >= x1 && x <= x2 && z >= z1 && z <= z2;
    }

    public float depth(Vertex point) {
        return covers(point.x, point.z) ? height - point.y : -1.0f;
    }

    public boolean below(Vertex point) {
        return depth(point) > 0.0f;
    }
}
