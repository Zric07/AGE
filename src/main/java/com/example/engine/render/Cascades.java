package com.example.engine.render;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;

public class Cascades {
    public static final int MAX = 3;

    private static final float NEAR_PLANE = 0.1f;

    private final ShadowMap[] maps = new ShadowMap[MAX];
    private final Matrix[] matrices = new Matrix[MAX];
    private final Vertex[] centres = new Vertex[MAX];

    private float[] radii = new float[0];
    private int count;

    public static float[] radii(int count, float far, float firstRange) {
        float[] radii = new float[count];
        float furthest = far * 0.75f;

        if (count == 1) {
            radii[0] = furthest;
            return radii;
        }

        float growth = (float) Math.pow(furthest / firstRange, 1.0 / (count - 1));

        for (int i = 0; i < count; i++) {
            radii[i] = firstRange * (float) Math.pow(growth, i);
        }

        return radii;
    }

    public static Vertex snap(Vertex point, Vertex sun, float span) {
        Vertex dir = sun.normalize();
        Vertex right = dir.cross(up(dir)).normalize();
        Vertex up = right.cross(dir).normalize();

        float texel = span / ShadowMap.SIZE;

        float x = Math.round(point.dot(right) / texel) * texel;
        float y = Math.round(point.dot(up) / texel) * texel;
        float z = point.dot(dir);

        return right.mul(x).add(up.mul(y)).add(dir.mul(z));
    }

    private static Vertex up(Vertex dir) {
        return Math.abs(dir.y) > 0.99f ? new Vertex(0.0f, 0.0f, 1.0f) : new Vertex(0.0f, 1.0f, 0.0f);
    }

    private static Matrix lightMatrix(Vertex sun, float radius, Vertex centre) {
        Vertex dir = sun.normalize();
        Matrix view = Matrix.lookAt(centre.subtract(dir.mul(radius * 2.0f)), centre, up(dir));

        float far = radius * 4.0f;
        Matrix ortho = new Matrix();

        ortho.m[0] = 1.0f / radius;
        ortho.m[5] = 1.0f / radius;
        ortho.m[10] = -2.0f / (far - NEAR_PLANE);
        ortho.m[14] = -(far + NEAR_PLANE) / (far - NEAR_PLANE);
        ortho.m[15] = 1.0f;

        return ortho.multiply(view);
    }

    public void create(int count, float far, float firstRange) {
        this.count = Math.min(Math.max(count, 1), MAX);
        radii = radii(this.count, far, firstRange);

        for (int i = 0; i < this.count; i++) {
            maps[i] = new ShadowMap();
            maps[i].create();
        }
    }

    public int count() {
        return count;
    }

    public float radius(int level) {
        return radii[level];
    }

    public float span(int level) {
        return radii[level] * 2.0f;
    }

    public float end(int level) {
        return radii[level] * 0.9f;
    }

    public float depthRange(int level) {
        return radii[level] * 4.0f - NEAR_PLANE;
    }

    public boolean due(int level, long frame) {
        return level == 0 || frame % (2L * level) == level;
    }

    public Vertex centre(int level) {
        return centres[level];
    }

    public Matrix matrix(int level) {
        return matrices[level];
    }

    public ShadowMap map(int level) {
        return maps[level];
    }

    public void aim(int level, Vertex sun, Vertex eye) {
        centres[level] = snap(eye, sun, span(level));
        matrices[level] = lightMatrix(sun, radii[level], centres[level]);
    }

    public void destroy() {
        for (int i = 0; i < count; i++) {
            maps[i].destroy();
        }
    }
}
