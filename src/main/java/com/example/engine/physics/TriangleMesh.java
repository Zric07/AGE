package com.example.engine.physics;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;

public final class TriangleMesh {
    interface Visitor {
        void triangle(float[] t, int at);
    }

    private static final int LEAF = 4;

    final float[] corners;
    private final int count;
    private final int[] order;
    private float[] nodeBox = new float[64 * 6];
    private int[] nodeData = new int[64 * 3];
    private int nodes;
    private final float[] bounds = new float[6];

    public TriangleMesh(float[] corners) {
        this.corners = corners;
        this.count = corners.length / 9;
        this.order = new int[count];

        for (int i = 0; i < count; i++) {
            order[i] = i;
        }
        if (count > 0) {
            build(0, count);
            System.arraycopy(nodeBox, 0, bounds, 0, 6);
        }
    }

    public static TriangleMesh of(Mesh mesh, Matrix model) {
        int[] indices = mesh.allIndices();
        int triangles = mesh.triangles(0);
        int first = mesh.firstIndex(0);
        float[] m = model.m;
        float[] out = new float[triangles * 9];

        for (int t = 0; t < triangles; t++) {
            for (int k = 0; k < 3; k++) {
                int v = indices[first + t * 3 + k] * Mesh.STRIDE;
                float x = mesh.verts[v];
                float y = mesh.verts[v + 1];
                float z = mesh.verts[v + 2];
                int o = t * 9 + k * 3;
                out[o] = m[0] * x + m[4] * y + m[8] * z + m[12];
                out[o + 1] = m[1] * x + m[5] * y + m[9] * z + m[13];
                out[o + 2] = m[2] * x + m[6] * y + m[10] * z + m[14];
            }
        }
        return new TriangleMesh(out);
    }

    public int triangles() {
        return count;
    }

    public float[] corners() {
        return corners;
    }

    public float[] bounds() {
        return bounds;
    }

    private int build(int from, int to) {
        int node = nodes++;

        if (nodes * 6 > nodeBox.length) {
            nodeBox = java.util.Arrays.copyOf(nodeBox, nodeBox.length * 2);
            nodeData = java.util.Arrays.copyOf(nodeData, nodeData.length * 2);
        }

        float[] b = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        float[] c = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };

        for (int i = from; i < to; i++) {
            int t = order[i] * 9;

            for (int a = 0; a < 3; a++) {
                float mid = 0.0f;

                for (int k = 0; k < 3; k++) {
                    float v = corners[t + k * 3 + a];
                    b[a] = Math.min(b[a], v);
                    b[a + 3] = Math.max(b[a + 3], v);
                    mid += v / 3.0f;
                }
                c[a] = Math.min(c[a], mid);
                c[a + 3] = Math.max(c[a + 3], mid);
            }
        }
        System.arraycopy(b, 0, nodeBox, node * 6, 6);

        if (to - from <= LEAF) {
            nodeData[node * 3] = from;
            nodeData[node * 3 + 1] = to - from;
            nodeData[node * 3 + 2] = -1;
            return node;
        }

        int axis = 0;

        for (int a = 1; a < 3; a++) {
            if (c[a + 3] - c[a] > c[axis + 3] - c[axis]) {
                axis = a;
            }
        }

        float split = (c[axis] + c[axis + 3]) * 0.5f;
        int middle = from;

        for (int i = from; i < to; i++) {
            int t = order[i] * 9;
            float mid = (corners[t + axis] + corners[t + 3 + axis] + corners[t + 6 + axis]) / 3.0f;

            if (mid < split) {
                int swap = order[i];
                order[i] = order[middle];
                order[middle] = swap;
                middle++;
            }
        }

        if (middle == from || middle == to) {
            middle = (from + to) / 2;
        }

        nodeData[node * 3 + 1] = 0;
        build(from, middle);
        nodeData[node * 3 + 2] = build(middle, to);
        return node;
    }

    void query(float[] box, Visitor visitor) {
        if (count == 0) {
            return;
        }

        int[] stack = new int[64];
        int top = 0;
        stack[top++] = 0;

        while (top > 0) {
            int node = stack[--top];
            int b = node * 6;

            if (box[0] > nodeBox[b + 3] || box[3] < nodeBox[b] || box[1] > nodeBox[b + 4] || box[4] < nodeBox[b + 1]
                    || box[2] > nodeBox[b + 5] || box[5] < nodeBox[b + 2]) {
                continue;
            }

            if (nodeData[node * 3 + 2] < 0) {
                int start = nodeData[node * 3];
                int n = nodeData[node * 3 + 1];

                for (int i = 0; i < n; i++) {
                    visitor.triangle(corners, order[start + i] * 9);
                }
                continue;
            }

            if (top + 2 < stack.length) {
                stack[top++] = node + 1;
                stack[top++] = nodeData[node * 3 + 2];
            }
        }
    }

    float raycast(Vertex origin, Vertex direction, float reach, Vertex normal) {
        float[] box = {
            Math.min(origin.x, origin.x + direction.x * reach), Math.min(origin.y, origin.y + direction.y * reach),
            Math.min(origin.z, origin.z + direction.z * reach), Math.max(origin.x, origin.x + direction.x * reach),
            Math.max(origin.y, origin.y + direction.y * reach), Math.max(origin.z, origin.z + direction.z * reach)
        };
        float[] best = { reach, -1.0f };

        query(box, (t, at) -> {
            float d = Collide.rayTriangle(origin, direction, t, at, best[0]);

            if (d >= 0.0f && d < best[0]) {
                best[0] = d;
                best[1] = 1.0f;
                Vertex n = Collide.triangleNormal(t, at);
                normal.set(n);
            }
        });
        return best[1] > 0.0f ? best[0] : -1.0f;
    }
}
