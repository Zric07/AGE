package com.example.render;
import com.example.math.Matrix;
import com.example.math.Vertex;

public class Cascades {
    public static final int MAX = 3;

    private final ShadowMap[] maps = new ShadowMap[MAX];
    private final Matrix[] matrices = new Matrix[MAX];
    private final float[] spans = new float[MAX];
    private final float[] ends = new float[MAX];
    private final Vertex[] centres = new Vertex[MAX];

    private int count = 1;

    public void create(int count, float near, float far, float firstRange) {
        this.count = Math.min(Math.max(count, 1), MAX);

        float[] splits = ShadowMap.splits(this.count, near, far);

        for (int i = 0; i < this.count; i++) {
            maps[i] = new ShadowMap();
            maps[i].create();

            ends[i] = splits[i];
            spans[i] = firstRange * 2.0f * (float) Math.pow(2.5, i);
            centres[i] = new Vertex(0, 0, 0);
        }
    }

    public int count() {
        return count;
    }

    public float[] ends() {
        return ends;
    }

    public float[] spans() {
        return spans;
    }

    public float range(int level) {
        return spans[level] * 0.5f;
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

    public void aim(Vertex sun, Vertex eye, Vertex forward) {
        for (int i = 0; i < count; i++) {
            float distance = i == 0 ? 0.0f : ends[i - 1];
            Vertex centre = eye.add(forward.mul(distance + range(i) * 0.5f));

            centre = new Vertex(snap(centre.x, i), 0.0f, snap(centre.z, i));

            centres[i] = centre;
            matrices[i] = ShadowMap.lightMatrix(sun, range(i), centre);
        }
    }

    public void destroy() {
        for (int i = 0; i < count; i++) {
            maps[i].destroy();
        }
    }

    private float snap(float value, int level) {
        float texel = spans[level] / ShadowMap.SIZE;
        return Math.round(value / texel) * texel;
    }
}
