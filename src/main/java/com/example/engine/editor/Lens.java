package com.example.engine.editor;

import com.example.engine.math.Vertex;
import com.example.engine.render.Camera;

public final class Lens {
    public Vertex eye = new Vertex();
    public Vertex forward = new Vertex(0.0f, 0.0f, -1.0f);
    public Vertex right = new Vertex(1.0f, 0.0f, 0.0f);
    public Vertex up = new Vertex(0.0f, 1.0f, 0.0f);
    public float width = 1.0f;
    public float height = 1.0f;
    private float tanY = 1.0f;
    private float aspect = 1.0f;

    public void update(Camera camera, float width, float height) {
        this.eye = camera.position;
        this.forward = camera.forward();
        this.right = camera.right();
        this.up = right.cross(forward).normalize();
        this.width = Math.max(width, 1.0f);
        this.height = Math.max(height, 1.0f);
        this.tanY = (float) Math.tan(Math.toRadians(camera.fieldOfView) * 0.5);
        this.aspect = this.width / this.height;
    }

    public boolean project(float x, float y, float z, float[] out) {
        float dx = x - eye.x;
        float dy = y - eye.y;
        float dz = z - eye.z;
        float depth = dx * forward.x + dy * forward.y + dz * forward.z;

        if (depth < 0.05f) {
            return false;
        }

        float sx = (dx * right.x + dy * right.y + dz * right.z) / (depth * tanY * aspect);
        float sy = (dx * up.x + dy * up.y + dz * up.z) / (depth * tanY);
        out[0] = (sx + 1.0f) * 0.5f * width;
        out[1] = (1.0f - sy) * 0.5f * height;
        out[2] = depth;
        return true;
    }

    public Vertex ray(float screenX, float screenY) {
        float sx = (screenX / width * 2.0f - 1.0f) * tanY * aspect;
        float sy = (1.0f - screenY / height * 2.0f) * tanY;
        return new Vertex(forward.x + right.x * sx + up.x * sy, forward.y + right.y * sx + up.y * sy,
                forward.z + right.z * sx + up.z * sy).normalize();
    }

    public float scaleAt(Vertex point) {
        float dx = point.x - eye.x;
        float dy = point.y - eye.y;
        float dz = point.z - eye.z;
        return Math.max(dx * forward.x + dy * forward.y + dz * forward.z, 0.5f) * tanY * 0.25f;
    }

    public static float hitBox(Vertex origin, Vertex direction, float[] box) {
        float near = 0.0f;
        float far = Float.MAX_VALUE;
        float[] o = { origin.x, origin.y, origin.z };
        float[] d = { direction.x, direction.y, direction.z };

        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(d[axis]) < 1e-8f) {
                if (o[axis] < box[axis] || o[axis] > box[axis + 3]) {
                    return -1.0f;
                }
                continue;
            }

            float a = (box[axis] - o[axis]) / d[axis];
            float b = (box[axis + 3] - o[axis]) / d[axis];
            near = Math.max(near, Math.min(a, b));
            far = Math.min(far, Math.max(a, b));

            if (near > far) {
                return -1.0f;
            }
        }
        return near;
    }

    public static float hitSphere(Vertex origin, Vertex direction, Vertex centre, float radius) {
        float ox = origin.x - centre.x;
        float oy = origin.y - centre.y;
        float oz = origin.z - centre.z;
        float b = ox * direction.x + oy * direction.y + oz * direction.z;
        float c = ox * ox + oy * oy + oz * oz - radius * radius;
        float h = b * b - c;

        if (h < 0.0f) {
            return -1.0f;
        }

        float t = -b - (float) Math.sqrt(h);
        return t >= 0.0f ? t : c <= 0.0f ? 0.0f : -1.0f;
    }

    public static float alongAxis(Vertex origin, Vertex direction, Vertex point, Vertex axis) {
        Vertex w = origin.subtract(point);
        float a = direction.dot(direction);
        float b = direction.dot(axis);
        float c = axis.dot(axis);
        float d = direction.dot(w);
        float e = axis.dot(w);
        float denominator = a * c - b * b;

        if (Math.abs(denominator) < 1e-6f) {
            return 0.0f;
        }
        return (a * e - b * d) / denominator;
    }

    public static Vertex onPlane(Vertex origin, Vertex direction, float height) {
        if (Math.abs(direction.y) < 1e-5f) {
            return null;
        }

        float t = (height - origin.y) / direction.y;
        return t < 0.0f ? null : origin.add(direction.mul(t));
    }
}
