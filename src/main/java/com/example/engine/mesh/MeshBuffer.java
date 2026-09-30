package com.example.engine.mesh;

import java.util.Arrays;

import com.example.engine.math.Vertex;

final class MeshBuffer {
    private float[] data = new float[4096];
    private int[] indices = new int[4096];
    private int floats;
    private int count;

    int vertex(Vertex p, Vertex n, float u, float v) {
        if (floats + 8 > data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
        data[floats++] = p.x;
        data[floats++] = p.y;
        data[floats++] = p.z;
        data[floats++] = n.x;
        data[floats++] = n.y;
        data[floats++] = n.z;
        data[floats++] = u;
        data[floats++] = v;
        return floats / 8 - 1;
    }

    int vertices() {
        return floats / 8;
    }

    int triangles() {
        return count / 3;
    }

    void triangle(int a, int b, int c) {
        if (count + 3 > indices.length) {
            indices = Arrays.copyOf(indices, indices.length * 2);
        }
        indices[count++] = a;
        indices[count++] = b;
        indices[count++] = c;
    }

    Mesh mesh(boolean smooth) {
        return Mesh.build(Arrays.copyOf(data, floats), Arrays.copyOf(indices, count), smooth);
    }
}
