package com.example.engine.physics;

import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;

public final class Part {
    public final Shape shape;
    public final Vertex offset;
    public final Rotation turn;
    public final RigidBody body;

    final Vertex center = new Vertex();
    final float[] axes = new float[9];
    final float[] box = new float[6];
    final int id;

    Part(RigidBody body, Shape shape, Vertex offset, Rotation turn, int id) {
        this.body = body;
        this.shape = shape;
        this.offset = offset;
        this.turn = turn;
        this.id = id;
    }

    void place() {
        Vertex at = body.rotation.rotate(offset);
        center.set(body.position.x + at.x, body.position.y + at.y, body.position.z + at.z);
        body.rotation.times(turn).matrix(axes);

        if (shape.kind == Shape.Kind.MESH) {
            float[] b = shape.mesh.bounds();
            System.arraycopy(b, 0, box, 0, 6);
            return;
        }
        if (shape.kind == Shape.Kind.TERRAIN) {
            box[0] = box[1] = box[2] = -Float.MAX_VALUE;
            box[3] = box[4] = box[5] = Float.MAX_VALUE;
            return;
        }

        for (int i = 0; i < 3; i++) {
            float extent;

            if (shape.kind == Shape.Kind.SPHERE) {
                extent = shape.radius;
            } else if (shape.kind == Shape.Kind.CAPSULE) {
                extent = Math.abs(axes[i * 3 + 1]) * shape.halfHeight + shape.radius;
            } else {
                extent = Math.abs(axes[i * 3]) * shape.half.x + Math.abs(axes[i * 3 + 1]) * shape.half.y
                        + Math.abs(axes[i * 3 + 2]) * shape.half.z;
            }
            float c = i == 0 ? center.x : i == 1 ? center.y : center.z;
            box[i] = c - extent;
            box[i + 3] = c + extent;
        }
    }

    Vertex axis(int i) {
        return new Vertex(axes[i], axes[3 + i], axes[6 + i]);
    }

    Vertex toWorld(float x, float y, float z) {
        return new Vertex(center.x + axes[0] * x + axes[1] * y + axes[2] * z,
                center.y + axes[3] * x + axes[4] * y + axes[5] * z,
                center.z + axes[6] * x + axes[7] * y + axes[8] * z);
    }

    Vertex toLocal(Vertex p) {
        float dx = p.x - center.x;
        float dy = p.y - center.y;
        float dz = p.z - center.z;
        return new Vertex(axes[0] * dx + axes[3] * dy + axes[6] * dz,
                axes[1] * dx + axes[4] * dy + axes[7] * dz,
                axes[2] * dx + axes[5] * dy + axes[8] * dz);
    }

    Vertex segmentEnd(float sign) {
        float h = shape.halfHeight * sign;
        return new Vertex(center.x + axes[1] * h, center.y + axes[4] * h, center.z + axes[7] * h);
    }
}
