package com.example.engine.math;

public class Vertex {
    public float x, y, z;

    public Vertex(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Vertex() {
        this(0, 0, 0);
    }

    public Vertex set(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    public Vertex set(Vertex o) {
        return set(o.x, o.y, o.z);
    }

    public Vertex copy() {
        return new Vertex(x, y, z);
    }

    public float lengthSquared() {
        return x * x + y * y + z * z;
    }

    public float distance(Vertex o) {
        float dx = x - o.x;
        float dy = y - o.y;
        float dz = z - o.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public Vertex add(Vertex o) {
        return new Vertex(x + o.x, y + o.y, z + o.z);
    }

    public Vertex subtract(Vertex o) {
        return new Vertex(x - o.x, y - o.y, z - o.z);
    }

    public Vertex mul(float s) {
        return new Vertex(x * s, y * s, z * s);
    }

    public Vertex negate() {
        return new Vertex(-x, -y, -z);
    }

    public float length() {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    public Vertex normalize() {
        float l = length();
        return l == 0 ? new Vertex() : new Vertex(x / l, y / l, z / l);
    }

    public float dot(Vertex o) {
        return x * o.x + y * o.y + z * o.z;
    }

    public Vertex cross(Vertex o) {
        return new Vertex(
                y * o.z - z * o.y,
                z * o.x - x * o.z,
                x * o.y - y * o.x);
    }

    @Override
    public String toString() {
        return String.format("(%.2f, %.2f, %.2f)", x, y, z);
    }
}
