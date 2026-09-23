package com.example.engine.audio;

import com.example.engine.math.Vertex;

public final class ReverbZone {
    public final Vertex center;
    public final Vertex half;
    public final float size;
    public final float damping;
    public final float wet;

    public ReverbZone(Vertex center, Vertex half, float size, float damping, float wet) {
        this.center = center;
        this.half = half;
        this.size = clamp(size);
        this.damping = clamp(damping);
        this.wet = clamp(wet);
    }

    public boolean contains(Vertex p) {
        if (center == null) {
            return true;
        }
        return Math.abs(p.x - center.x) <= half.x && Math.abs(p.y - center.y) <= half.y
                && Math.abs(p.z - center.z) <= half.z;
    }

    public float volume() {
        if (half == null) {
            return Float.MAX_VALUE;
        }
        return half.x * half.y * half.z * 8.0f;
    }

    private static float clamp(float v) {
        return Math.min(Math.max(v, 0.0f), 1.0f);
    }
}
