package com.example.engine.math;

public final class Rotation {
    public float x;
    public float y;
    public float z;
    public float w = 1.0f;

    public Rotation() {
    }

    public Rotation(float x, float y, float z, float w) {
        set(x, y, z, w);
    }

    public Rotation set(float x, float y, float z, float w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
        return this;
    }

    public Rotation set(Rotation o) {
        return set(o.x, o.y, o.z, o.w);
    }

    public Rotation copy() {
        return new Rotation(x, y, z, w);
    }

    public static Rotation axis(Vertex axis, float degrees) {
        Vertex a = axis.normalize();
        float half = (float) Math.toRadians(degrees) * 0.5f;
        float s = (float) Math.sin(half);
        return new Rotation(a.x * s, a.y * s, a.z * s, (float) Math.cos(half));
    }

    public static Rotation euler(Vertex degrees) {
        Rotation yaw = axis(new Vertex(0, 1, 0), degrees.y);
        Rotation pitch = axis(new Vertex(1, 0, 0), degrees.x);
        Rotation roll = axis(new Vertex(0, 0, 1), degrees.z);
        return yaw.times(pitch).times(roll);
    }

    public Vertex euler() {
        float[] m = matrix(new float[9]);
        float pitch = (float) Math.asin(Math.max(-1.0f, Math.min(1.0f, -m[5])));
        float yaw;
        float roll;

        if (Math.abs(m[5]) < 0.9999f) {
            yaw = (float) Math.atan2(m[2], m[8]);
            roll = (float) Math.atan2(m[3], m[4]);
        } else {
            yaw = (float) Math.atan2(-m[6], m[0]);
            roll = 0.0f;
        }
        return new Vertex((float) Math.toDegrees(pitch), (float) Math.toDegrees(yaw), (float) Math.toDegrees(roll));
    }

    public Rotation times(Rotation b) {
        return new Rotation(
                w * b.x + x * b.w + y * b.z - z * b.y,
                w * b.y - x * b.z + y * b.w + z * b.x,
                w * b.z + x * b.y - y * b.x + z * b.w,
                w * b.w - x * b.x - y * b.y - z * b.z);
    }

    public Rotation inverse() {
        return new Rotation(-x, -y, -z, w);
    }

    public Rotation normalize() {
        float length = (float) Math.sqrt(x * x + y * y + z * z + w * w);

        if (length < 1e-8f) {
            return set(0, 0, 0, 1);
        }
        return set(x / length, y / length, z / length, w / length);
    }

    public Vertex rotate(Vertex v) {
        float tx = 2.0f * (y * v.z - z * v.y);
        float ty = 2.0f * (z * v.x - x * v.z);
        float tz = 2.0f * (x * v.y - y * v.x);
        return new Vertex(v.x + w * tx + (y * tz - z * ty),
                v.y + w * ty + (z * tx - x * tz),
                v.z + w * tz + (x * ty - y * tx));
    }

    public Vertex unrotate(Vertex v) {
        return inverse().rotate(v);
    }

    public void spin(Vertex omega, float dt) {
        float h = dt * 0.5f;
        float nx = x + h * (omega.x * w + omega.y * z - omega.z * y);
        float ny = y + h * (omega.y * w + omega.z * x - omega.x * z);
        float nz = z + h * (omega.z * w + omega.x * y - omega.y * x);
        float nw = w - h * (omega.x * x + omega.y * y + omega.z * z);
        set(nx, ny, nz, nw);
        normalize();
    }

    public float[] matrix(float[] m) {
        float xx = x * x, yy = y * y, zz = z * z;
        float xy = x * y, xz = x * z, yz = y * z;
        float wx = w * x, wy = w * y, wz = w * z;
        m[0] = 1 - 2 * (yy + zz);
        m[1] = 2 * (xy - wz);
        m[2] = 2 * (xz + wy);
        m[3] = 2 * (xy + wz);
        m[4] = 1 - 2 * (xx + zz);
        m[5] = 2 * (yz - wx);
        m[6] = 2 * (xz - wy);
        m[7] = 2 * (yz + wx);
        m[8] = 1 - 2 * (xx + yy);
        return m;
    }

    public static Rotation between(Vertex from, Vertex to) {
        Vertex a = from.normalize();
        Vertex b = to.normalize();
        float d = a.dot(b);

        if (d < -0.9999f) {
            Vertex side = Math.abs(a.x) < 0.9f ? new Vertex(1, 0, 0) : new Vertex(0, 1, 0);
            return axis(a.cross(side), 180.0f);
        }
        Vertex c = a.cross(b);
        return new Rotation(c.x, c.y, c.z, 1.0f + d).normalize();
    }

    public static Rotation slerp(Rotation a, Rotation b, float t) {
        float[] one = { a.x, a.y, a.z, a.w };
        float[] two = { b.x, b.y, b.z, b.w };
        float[] out = new float[4];
        Quat.slerp(one, 0, two, 0, t, out, 0);
        return new Rotation(out[0], out[1], out[2], out[3]);
    }

    public Matrix matrix(Vertex position) {
        float[] r = matrix(new float[9]);
        Matrix out = Matrix.identity();
        out.m[0] = r[0];
        out.m[1] = r[3];
        out.m[2] = r[6];
        out.m[4] = r[1];
        out.m[5] = r[4];
        out.m[6] = r[7];
        out.m[8] = r[2];
        out.m[9] = r[5];
        out.m[10] = r[8];
        out.m[12] = position.x;
        out.m[13] = position.y;
        out.m[14] = position.z;
        return out;
    }

    @Override
    public String toString() {
        return String.format("(%.3f, %.3f, %.3f, %.3f)", x, y, z, w);
    }
}
