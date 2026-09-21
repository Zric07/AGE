package com.example.engine.mesh;

public class Rig {
    public static Mesh limb(float length, float radius, int segments, int rings) {
        Mesh mesh = Mesh.capsule(length, radius, segments, rings);

        int count = mesh.verts.length / Mesh.STRIDE;
        float[] index = new float[count * 2];
        float[] weight = new float[count * 2];

        for (int i = 0; i < count; i++) {
            float y = mesh.verts[i * Mesh.STRIDE + 1];
            float along = Math.min(1.0f, Math.max(0.0f, (y + length * 0.5f) / length));

            float upper = smooth(along);

            index[i * 2] = 0.0f;
            index[i * 2 + 1] = 1.0f;
            weight[i * 2] = 1.0f - upper;
            weight[i * 2 + 1] = upper;
        }

        return mesh.skin(index, weight);
    }

    private static float smooth(float t) {
        return t * t * (3.0f - 2.0f * t);
    }
}
