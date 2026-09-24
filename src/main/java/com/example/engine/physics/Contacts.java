package com.example.engine.physics;

import com.example.engine.math.Vertex;

final class Contacts {
    float[] data = new float[7 * 32];
    int count;
    boolean flip;

    void clear() {
        count = 0;
        flip = false;
    }

    void add(Vertex p, Vertex n, float depth) {
        add(p.x, p.y, p.z, n.x, n.y, n.z, depth);
    }

    void add(float px, float py, float pz, float nx, float ny, float nz, float depth) {
        if ((count + 1) * 7 > data.length) {
            data = java.util.Arrays.copyOf(data, data.length * 2);
        }
        int at = count * 7;
        float sign = flip ? -1.0f : 1.0f;
        data[at] = px;
        data[at + 1] = py;
        data[at + 2] = pz;
        data[at + 3] = nx * sign;
        data[at + 4] = ny * sign;
        data[at + 5] = nz * sign;
        data[at + 6] = depth;
        count++;
    }

    float depth(int i) {
        return data[i * 7 + 6];
    }

    Vertex point(int i) {
        return new Vertex(data[i * 7], data[i * 7 + 1], data[i * 7 + 2]);
    }

    Vertex normal(int i) {
        return new Vertex(data[i * 7 + 3], data[i * 7 + 4], data[i * 7 + 5]);
    }

    float deepest() {
        float most = -Float.MAX_VALUE;

        for (int i = 0; i < count; i++) {
            most = Math.max(most, depth(i));
        }
        return most;
    }

    int reduce(int most, int[] pick) {
        if (count <= most) {
            for (int i = 0; i < count; i++) {
                pick[i] = i;
            }
            return count;
        }

        int first = 0;

        for (int i = 1; i < count; i++) {
            if (depth(i) > depth(first)) {
                first = i;
            }
        }
        pick[0] = first;

        for (int k = 1; k < most; k++) {
            int best = -1;
            float bestScore = -1.0f;

            for (int i = 0; i < count; i++) {
                float score = Float.MAX_VALUE;

                for (int j = 0; j < k; j++) {
                    score = Math.min(score, distance(i, pick[j]));
                }
                score += depth(i) * 0.1f;

                if (score > bestScore) {
                    bestScore = score;
                    best = i;
                }
            }
            pick[k] = best;
        }
        return most;
    }

    private float distance(int i, int j) {
        float dx = data[i * 7] - data[j * 7];
        float dy = data[i * 7 + 1] - data[j * 7 + 1];
        float dz = data[i * 7 + 2] - data[j * 7 + 2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
