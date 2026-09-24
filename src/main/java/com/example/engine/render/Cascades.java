package com.example.engine.render;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;

public class Cascades {
    public static final int MAX = 4;
    public static final float FAR_SHADOWS = 150.0f;
    public static final float FARTHEST = 1200.0f;

    private static final float NEAR_PLANE = 0.1f;

    private final ShadowMap map = new ShadowMap();
    private final Matrix[] matrices = new Matrix[MAX];
    private final Vertex[] centres = new Vertex[MAX];

    private float[] radii = new float[0];
    private int count;
    private float reach;

    public static int levels(int wanted, float view) {
        int near = Math.min(Math.max(wanted, 1), MAX - 1);
        return view > FAR_SHADOWS ? near + 1 : near;
    }

    public static float reach(float view, float far) {
        return Math.min(Math.max(view, far), FARTHEST);
    }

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
        return snap(point, sun, span, ShadowMap.SIZE);
    }

    public static Vertex snap(Vertex point, Vertex sun, float span, int resolution) {
        Vertex dir = sun.normalize();
        Vertex right = dir.cross(up(dir)).normalize();
        Vertex up = right.cross(dir).normalize();

        float texel = span / resolution;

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
        this.reach = far;
        radii = radii(this.count, far, firstRange);

        map.create(this.count);
    }

    public float reach() {
        return reach;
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
        if (level == 0) {
            return true;
        }
        long every = level >= 3 ? 8L : 2L * level;
        return frame % every == level % every;
    }

    public Vertex centre(int level) {
        return centres[level];
    }

    public Matrix matrix(int level) {
        return matrices[level];
    }

    public ShadowMap map() {
        return map;
    }

    public void aim(int level, Vertex sun, Vertex eye) {
        aim(level, sun, eye, null);
    }

    public void aim(int level, Vertex sun, Vertex eye, Vertex forward) {
        Vertex centre = eye;

        if (forward != null) {
            centre = eye.add(forward.normalize().mul(radii[level] * 0.45f));
        }
        centres[level] = snap(centre, sun, span(level), map.size());
        matrices[level] = lightMatrix(sun, radii[level], centres[level]);
    }

    public void destroy() {
        map.destroy();
    }
}
