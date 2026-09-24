package com.example.engine.nav;

import com.example.engine.math.Vertex;

public final class NavConfig {
    public float cellSize = 0.25f;
    public float cellHeight = 0.1f;
    public float agentRadius = 0.4f;
    public float agentHeight = 1.8f;
    public float climb = 0.45f;
    public float slope = 45.0f;
    public int largest = 48;

    public float minX = -50.0f;
    public float minY = -20.0f;
    public float minZ = -50.0f;
    public float maxX = 50.0f;
    public float maxY = 60.0f;
    public float maxZ = 50.0f;

    public static NavConfig around(Vertex centre, float halfExtent) {
        NavConfig config = new NavConfig();

        config.minX = centre.x - halfExtent;
        config.minZ = centre.z - halfExtent;
        config.maxX = centre.x + halfExtent;
        config.maxZ = centre.z + halfExtent;
        return config;
    }

    public NavConfig agent(float radius, float height, float climb) {
        this.agentRadius = radius;
        this.agentHeight = height;
        this.climb = climb;
        return this;
    }

    public NavConfig cells(float size, float height) {
        this.cellSize = size;
        this.cellHeight = height;
        return this;
    }

    public NavConfig heights(float low, float high) {
        this.minY = low;
        this.maxY = high;
        return this;
    }

    public int width() {
        return Math.max(1, (int) Math.ceil((maxX - minX) / cellSize));
    }

    public int depth() {
        return Math.max(1, (int) Math.ceil((maxZ - minZ) / cellSize));
    }
}
