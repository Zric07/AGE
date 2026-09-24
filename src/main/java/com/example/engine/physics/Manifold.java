package com.example.engine.physics;

import com.example.engine.math.Rotation;

final class Manifold {
    static final int MOST = 4;
    static final float SLOP = 0.005f;
    static final float STIFFNESS = 0.25f;
    static final float MAX_PUSH = 4.0f;

    static final class Point {
        float px, py, pz;
        float nx, ny, nz;
        float ux, uy, uz;
        float vx, vy, vz;
        float ax, ay, az;
        float bx, by, bz;
        float depth;
        float localX, localY, localZ;
        float normalMass, tangentMass1, tangentMass2;
        float target;
        float normalImpulse, tangentImpulse1, tangentImpulse2;
    }

    final RigidBody a;
    final RigidBody b;
    final Part partA;
    final Part partB;
    final Point[] points = new Point[MOST];
    private final float[] old = new float[MOST * 6];
    private final int[] pick = new int[MOST];
    int count;
    float friction;
    float bounce;
    float rolling;
    int touched;
    float rollingImpulse;

    Manifold(Part partA, Part partB) {
        this.partA = partA;
        this.partB = partB;
        this.a = partA.body;
        this.b = partB.body;

        for (int i = 0; i < MOST; i++) {
            points[i] = new Point();
        }
    }

    void update(Contacts found) {
        int before = count;

        for (int i = 0; i < before; i++) {
            Point p = points[i];
            int k = i * 6;
            old[k] = p.localX;
            old[k + 1] = p.localY;
            old[k + 2] = p.localZ;
            old[k + 3] = p.normalImpulse;
            old[k + 4] = p.tangentImpulse1;
            old[k + 5] = p.tangentImpulse2;
        }

        count = found.reduce(MOST, pick);
        Rotation turn = a.rotation;

        for (int i = 0; i < count; i++) {
            Point p = points[i];
            int k = pick[i] * 7;
            float[] d = found.data;
            p.px = d[k];
            p.py = d[k + 1];
            p.pz = d[k + 2];
            p.nx = d[k + 3];
            p.ny = d[k + 4];
            p.nz = d[k + 5];
            p.depth = d[k + 6];

            float rx = p.px - a.position.x;
            float ry = p.py - a.position.y;
            float rz = p.pz - a.position.z;
            float tx = 2.0f * (-turn.y * rz + turn.z * ry);
            float ty = 2.0f * (-turn.z * rx + turn.x * rz);
            float tz = 2.0f * (-turn.x * ry + turn.y * rx);
            p.localX = rx + turn.w * tx + (-turn.y * tz + turn.z * ty);
            p.localY = ry + turn.w * ty + (-turn.z * tx + turn.x * tz);
            p.localZ = rz + turn.w * tz + (-turn.x * ty + turn.y * tx);
            p.normalImpulse = 0.0f;
            p.tangentImpulse1 = 0.0f;
            p.tangentImpulse2 = 0.0f;

            for (int j = 0; j < before; j++) {
                int o = j * 6;
                float dx = old[o] - p.localX;
                float dy = old[o + 1] - p.localY;
                float dz = old[o + 2] - p.localZ;

                if (dx * dx + dy * dy + dz * dz < 0.0025f) {
                    p.normalImpulse = old[o + 3];
                    p.tangentImpulse1 = old[o + 4];
                    p.tangentImpulse2 = old[o + 5];
                    break;
                }
            }
        }

        friction = (float) Math.sqrt(a.friction * b.friction);
        bounce = Math.max(a.bounce, b.bounce);
        rolling = Math.max(a.rolling, b.rolling);
    }

    void prepare(float dt) {
        for (int i = 0; i < count; i++) {
            Point p = points[i];
            p.ax = p.px - a.position.x;
            p.ay = p.py - a.position.y;
            p.az = p.pz - a.position.z;
            p.bx = p.px - b.position.x;
            p.by = p.py - b.position.y;
            p.bz = p.pz - b.position.z;

            if (Math.abs(p.nx) < 0.57735f) {
                float l = (float) Math.sqrt(p.ny * p.ny + p.nz * p.nz);
                p.ux = 0.0f;
                p.uy = p.nz / l;
                p.uz = -p.ny / l;
            } else {
                float l = (float) Math.sqrt(p.nx * p.nx + p.ny * p.ny);
                p.ux = p.ny / l;
                p.uy = -p.nx / l;
                p.uz = 0.0f;
            }
            p.vx = p.ny * p.uz - p.nz * p.uy;
            p.vy = p.nz * p.ux - p.nx * p.uz;
            p.vz = p.nx * p.uy - p.ny * p.ux;

            p.normalMass = mass(p, p.nx, p.ny, p.nz);
            p.tangentMass1 = mass(p, p.ux, p.uy, p.uz);
            p.tangentMass2 = mass(p, p.vx, p.vy, p.vz);

            float approach = relative(p, p.nx, p.ny, p.nz);

            if (p.depth > 0.0f) {
                p.target = Math.min(STIFFNESS / dt * Math.max(p.depth - SLOP, 0.0f), MAX_PUSH);
            } else {
                p.target = p.depth / dt;
            }
            if (approach < -1.0f && bounce > 0.0f) {
                p.target = Math.max(p.target, -bounce * approach);
            }
        }
    }

    private float mass(Point p, float x, float y, float z) {
        float k = a.inverseMass + b.inverseMass + angular(a, p.ax, p.ay, p.az, x, y, z)
                + angular(b, p.bx, p.by, p.bz, x, y, z);
        return k > 0.0f ? 1.0f / k : 0.0f;
    }

    private static float angular(RigidBody body, float rx, float ry, float rz, float x, float y, float z) {
        if (body.inverseMass == 0.0f) {
            return 0.0f;
        }
        float cx = ry * z - rz * y;
        float cy = rz * x - rx * z;
        float cz = rx * y - ry * x;
        float[] m = body.inverseInertia;
        float ix = m[0] * cx + m[1] * cy + m[2] * cz;
        float iy = m[3] * cx + m[4] * cy + m[5] * cz;
        float iz = m[6] * cx + m[7] * cy + m[8] * cz;
        return cx * ix + cy * iy + cz * iz;
    }

    private float relative(Point p, float x, float y, float z) {
        float vbx = b.velocity.x + b.spin.y * p.bz - b.spin.z * p.by;
        float vby = b.velocity.y + b.spin.z * p.bx - b.spin.x * p.bz;
        float vbz = b.velocity.z + b.spin.x * p.by - b.spin.y * p.bx;
        float vax = a.velocity.x + a.spin.y * p.az - a.spin.z * p.ay;
        float vay = a.velocity.y + a.spin.z * p.ax - a.spin.x * p.az;
        float vaz = a.velocity.z + a.spin.x * p.ay - a.spin.y * p.ax;
        return (vbx - vax) * x + (vby - vay) * y + (vbz - vaz) * z;
    }

    private void apply(Point p, float x, float y, float z, float amount) {
        float jx = x * amount;
        float jy = y * amount;
        float jz = z * amount;
        impulse(a, p.ax, p.ay, p.az, -jx, -jy, -jz);
        impulse(b, p.bx, p.by, p.bz, jx, jy, jz);
    }

    static void impulse(RigidBody body, float rx, float ry, float rz, float jx, float jy, float jz) {
        if (body.inverseMass == 0.0f) {
            return;
        }
        body.velocity.x += jx * body.inverseMass;
        body.velocity.y += jy * body.inverseMass;
        body.velocity.z += jz * body.inverseMass;
        float cx = ry * jz - rz * jy;
        float cy = rz * jx - rx * jz;
        float cz = rx * jy - ry * jx;
        float[] m = body.inverseInertia;
        body.spin.x += m[0] * cx + m[1] * cy + m[2] * cz;
        body.spin.y += m[3] * cx + m[4] * cy + m[5] * cz;
        body.spin.z += m[6] * cx + m[7] * cy + m[8] * cz;
    }

    void warmStart() {
        for (int i = 0; i < count; i++) {
            Point p = points[i];
            apply(p, p.nx, p.ny, p.nz, p.normalImpulse);
            apply(p, p.ux, p.uy, p.uz, p.tangentImpulse1);
            apply(p, p.vx, p.vy, p.vz, p.tangentImpulse2);
        }
    }

    void solve() {
        float total = 0.0f;

        for (int i = 0; i < count; i++) {
            Point p = points[i];
            float limit = friction * p.normalImpulse;

            float t1 = -relative(p, p.ux, p.uy, p.uz) * p.tangentMass1;
            float old1 = p.tangentImpulse1;
            p.tangentImpulse1 = Math.max(-limit, Math.min(old1 + t1, limit));
            apply(p, p.ux, p.uy, p.uz, p.tangentImpulse1 - old1);

            float t2 = -relative(p, p.vx, p.vy, p.vz) * p.tangentMass2;
            float old2 = p.tangentImpulse2;
            p.tangentImpulse2 = Math.max(-limit, Math.min(old2 + t2, limit));
            apply(p, p.vx, p.vy, p.vz, p.tangentImpulse2 - old2);

            float vn = relative(p, p.nx, p.ny, p.nz);
            float change = (p.target - vn) * p.normalMass;
            float old = p.normalImpulse;
            p.normalImpulse = Math.max(old + change, 0.0f);
            apply(p, p.nx, p.ny, p.nz, p.normalImpulse - old);
            total += p.normalImpulse;
        }

        if (rolling > 0.0f && total > 0.0f) {
            roll(total);
        }
    }

    private void roll(float total) {
        float wx = b.spin.x - a.spin.x;
        float wy = b.spin.y - a.spin.y;
        float wz = b.spin.z - a.spin.z;
        float length = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);

        if (length < 1e-5f) {
            return;
        }

        float dx = wx / length;
        float dy = wy / length;
        float dz = wz / length;
        float k = direction(a, dx, dy, dz) + direction(b, dx, dy, dz);

        if (k <= 0.0f) {
            return;
        }

        float limit = rolling * total * 0.1f;
        float amount = Math.min(length / k, limit);
        turn(a, dx * amount, dy * amount, dz * amount);
        turn(b, -dx * amount, -dy * amount, -dz * amount);
    }

    private static float direction(RigidBody body, float x, float y, float z) {
        float[] m = body.inverseInertia;
        return x * (m[0] * x + m[1] * y + m[2] * z) + y * (m[3] * x + m[4] * y + m[5] * z)
                + z * (m[6] * x + m[7] * y + m[8] * z);
    }

    private static void turn(RigidBody body, float x, float y, float z) {
        if (body.inverseMass == 0.0f) {
            return;
        }
        float[] m = body.inverseInertia;
        body.spin.x += m[0] * x + m[1] * y + m[2] * z;
        body.spin.y += m[3] * x + m[4] * y + m[5] * z;
        body.spin.z += m[6] * x + m[7] * y + m[8] * z;
    }

    float strongest() {
        float most = 0.0f;

        for (int i = 0; i < count; i++) {
            most = Math.max(most, points[i].normalImpulse);
        }
        return most;
    }
}
