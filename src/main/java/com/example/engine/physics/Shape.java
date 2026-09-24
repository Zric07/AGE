package com.example.engine.physics;

import com.example.engine.math.Vertex;
import com.example.engine.terrain.Heightmap;

public final class Shape {
    public enum Kind { SPHERE, BOX, CAPSULE, MESH, TERRAIN }

    public final Kind kind;
    public final float radius;
    public final float halfHeight;
    public final Vertex half;
    public final TriangleMesh mesh;
    public final Heightmap terrain;

    private Shape(Kind kind, float radius, float halfHeight, Vertex half, TriangleMesh mesh, Heightmap terrain) {
        this.kind = kind;
        this.radius = radius;
        this.halfHeight = halfHeight;
        this.half = half;
        this.mesh = mesh;
        this.terrain = terrain;
    }

    public static Shape sphere(float radius) {
        return new Shape(Kind.SPHERE, radius, 0.0f, new Vertex(radius, radius, radius), null, null);
    }

    public static Shape box(float hx, float hy, float hz) {
        return new Shape(Kind.BOX, 0.0f, 0.0f, new Vertex(hx, hy, hz), null, null);
    }

    public static Shape capsule(float radius, float length) {
        float halfHeight = Math.max(length * 0.5f - radius, 0.0f);
        return new Shape(Kind.CAPSULE, radius, halfHeight, new Vertex(radius, halfHeight + radius, radius), null, null);
    }

    public static Shape mesh(TriangleMesh mesh) {
        return new Shape(Kind.MESH, 0.0f, 0.0f, new Vertex(), mesh, null);
    }

    public static Shape terrain(Heightmap map) {
        return new Shape(Kind.TERRAIN, 0.0f, 0.0f, new Vertex(), null, map);
    }

    public boolean solid() {
        return kind == Kind.SPHERE || kind == Kind.BOX || kind == Kind.CAPSULE;
    }

    public float volume() {
        switch (kind) {
            case SPHERE: return 4.18879f * radius * radius * radius;
            case BOX: return 8.0f * half.x * half.y * half.z;
            case CAPSULE: return 3.14159f * radius * radius * (2.0f * halfHeight + 1.33333f * radius);
            default: return 0.0f;
        }
    }

    public Vertex inertia(float mass) {
        switch (kind) {
            case SPHERE: {
                float i = 0.4f * mass * radius * radius;
                return new Vertex(i, i, i);
            }
            case BOX: {
                float x = 4 * half.x * half.x;
                float y = 4 * half.y * half.y;
                float z = 4 * half.z * half.z;
                return new Vertex(mass * (y + z) / 12.0f, mass * (x + z) / 12.0f, mass * (x + y) / 12.0f);
            }
            case CAPSULE: {
                float length = 2.0f * halfHeight + 2.0f * radius;
                float across = mass * (3.0f * radius * radius + length * length) / 12.0f;
                return new Vertex(across, 0.5f * mass * radius * radius, across);
            }
            default:
                return new Vertex();
        }
    }

    public float inner() {
        switch (kind) {
            case SPHERE:
            case CAPSULE: return radius;
            case BOX: return Math.min(half.x, Math.min(half.y, half.z));
            default: return 0.0f;
        }
    }

    public float reach() {
        switch (kind) {
            case SPHERE: return radius;
            case CAPSULE: return halfHeight + radius;
            case BOX: return half.length();
            default: return 0.0f;
        }
    }
}
