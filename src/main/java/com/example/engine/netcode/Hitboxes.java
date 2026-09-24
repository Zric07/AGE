package com.example.engine.netcode;

import java.util.HashMap;
import java.util.Map;

public final class Hitboxes {
    private final Map<Integer, float[]> shapes = new HashMap<>();

    public Hitboxes add(int kind, float radius, float height) {
        shapes.put(kind, new float[] { radius, height });
        return this;
    }

    public boolean has(int kind) {
        return shapes.containsKey(kind);
    }

    public float radius(int kind) {
        float[] shape = shapes.get(kind);
        return shape == null ? 0.0f : shape[0];
    }

    public float height(int kind) {
        float[] shape = shapes.get(kind);
        return shape == null ? 0.0f : shape[1];
    }

    public static float capsule(float ox, float oy, float oz, float dx, float dy, float dz,
                                float cx, float cy, float cz, float radius, float height) {
        float bottom = cy + radius;
        float top = cy + Math.max(height - radius, radius);
        float best = -1.0f;

        float a = dx * dx + dz * dz;
        float px = ox - cx;
        float pz = oz - cz;
        float b = 2.0f * (px * dx + pz * dz);
        float c = px * px + pz * pz - radius * radius;

        if (a > 1e-9f) {
            float disc = b * b - 4.0f * a * c;

            if (disc >= 0.0f) {
                float t = (-b - (float) Math.sqrt(disc)) / (2.0f * a);
                float hy = oy + dy * t;

                if (t >= 0.0f && hy >= bottom && hy <= top) {
                    best = t;
                }
            }
        }

        float low = sphere(ox, oy, oz, dx, dy, dz, cx, bottom, cz, radius);
        float high = sphere(ox, oy, oz, dx, dy, dz, cx, top, cz, radius);

        if (low >= 0.0f && (best < 0.0f || low < best)) {
            best = low;
        }
        if (high >= 0.0f && (best < 0.0f || high < best)) {
            best = high;
        }
        return best;
    }

    private static float sphere(float ox, float oy, float oz, float dx, float dy, float dz,
                                float cx, float cy, float cz, float radius) {
        float px = ox - cx;
        float py = oy - cy;
        float pz = oz - cz;
        float b = px * dx + py * dy + pz * dz;
        float c = px * px + py * py + pz * pz - radius * radius;
        float disc = b * b - c;

        if (disc < 0.0f) {
            return -1.0f;
        }

        float t = -b - (float) Math.sqrt(disc);
        return t >= 0.0f ? t : (c <= 0.0f ? 0.0f : -1.0f);
    }
}
