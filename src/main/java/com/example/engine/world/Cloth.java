package com.example.engine.world;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

public final class Cloth {
    private static final int SUBSTEPS = 2;
    private static final int ITERATIONS = 8;

    public final Mesh mesh;
    public final Node node;
    public final Vertex wind = new Vertex();
    public float stiffness = 1.0f;
    public float bending = 0.5f;
    public float damping = 0.015f;
    public float drag = 3.0f;
    public float thickness = 0.02f;
    public float gravityScale = 0.55f;
    public float floor = -Float.MAX_VALUE;

    private final int columns;
    private final int rows;
    private final float[] pos;
    private final float[] prev;
    private final float[] weight;
    private final float[] anchor;
    private final int[] first;
    private final int[] second;
    private final float[] rest;
    private final float[] strength;
    private final List<float[]> spheres = new ArrayList<>();
    private final List<float[]> capsules = new ArrayList<>();
    private Matrix follow;
    private float clock;

    private Cloth(Mesh mesh, Node node, int columns, int rows) {
        this.mesh = mesh;
        this.node = node;
        this.columns = columns;
        this.rows = rows;

        int count = columns * rows;
        pos = new float[count * 3];
        prev = new float[count * 3];
        weight = new float[count];
        anchor = new float[count * 3];

        for (int i = 0; i < count; i++) {
            pos[i * 3] = mesh.verts[i * Mesh.STRIDE];
            pos[i * 3 + 1] = mesh.verts[i * Mesh.STRIDE + 1];
            pos[i * 3 + 2] = mesh.verts[i * Mesh.STRIDE + 2];
            weight[i] = 1.0f;
        }
        System.arraycopy(pos, 0, prev, 0, pos.length);
        System.arraycopy(pos, 0, anchor, 0, pos.length);

        List<int[]> links = new ArrayList<>();
        List<Float> kinds = new ArrayList<>();

        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < columns; x++) {
                link(links, kinds, x, y, x + 1, y, 1.0f);
                link(links, kinds, x, y, x, y + 1, 1.0f);
                link(links, kinds, x, y, x + 1, y + 1, 0.5f);
                link(links, kinds, x + 1, y, x, y + 1, 0.5f);
                link(links, kinds, x, y, x + 2, y, -1.0f);
                link(links, kinds, x, y, x, y + 2, -1.0f);
            }
        }

        first = new int[links.size()];
        second = new int[links.size()];
        rest = new float[links.size()];
        strength = new float[links.size()];

        for (int i = 0; i < links.size(); i++) {
            first[i] = links.get(i)[0];
            second[i] = links.get(i)[1];
            strength[i] = kinds.get(i);
            float dx = pos[first[i] * 3] - pos[second[i] * 3];
            float dy = pos[first[i] * 3 + 1] - pos[second[i] * 3 + 1];
            float dz = pos[first[i] * 3 + 2] - pos[second[i] * 3 + 2];
            rest[i] = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    public static Cloth hanging(Scene scene, Material material, Vertex corner, float width, float height, int columns,
                                int rows) {
        int cols = Math.max(columns, 2);
        int lines = Math.max(rows, 2);
        float[] verts = new float[cols * lines * Mesh.STRIDE];
        int[] indices = new int[(cols - 1) * (lines - 1) * 6];

        for (int y = 0; y < lines; y++) {
            for (int x = 0; x < cols; x++) {
                int o = (y * cols + x) * Mesh.STRIDE;
                float u = x / (float) (cols - 1);
                float v = y / (float) (lines - 1);
                verts[o] = corner.x + u * width;
                verts[o + 1] = corner.y - v * height;
                verts[o + 2] = corner.z + (x + y) % 2 * 0.001f;
                verts[o + 5] = 1.0f;
                verts[o + 6] = u;
                verts[o + 7] = 1.0f - v;
                verts[o + 8] = 1.0f;
                verts[o + 11] = 1.0f;
            }
        }

        int k = 0;

        for (int y = 0; y + 1 < lines; y++) {
            for (int x = 0; x + 1 < cols; x++) {
                int a = y * cols + x;
                int b = a + 1;
                int c = a + cols;
                int d = c + 1;
                indices[k++] = a;
                indices[k++] = c;
                indices[k++] = b;
                indices[k++] = b;
                indices[k++] = c;
                indices[k++] = d;
            }
        }

        Mesh mesh = new Mesh(verts, indices).dynamic();
        mesh.reshape();
        material.doubleSided = true;
        Node node = scene.add(mesh, material);
        return new Cloth(mesh, node, cols, lines);
    }

    public int columns() {
        return columns;
    }

    public int rows() {
        return rows;
    }

    public Cloth pin(int column, int row) {
        weight[index(column, row)] = 0.0f;
        return this;
    }

    public Cloth release(int column, int row) {
        weight[index(column, row)] = 1.0f;
        return this;
    }

    public Cloth pinTop() {
        for (int x = 0; x < columns; x++) {
            pin(x, 0);
        }
        return this;
    }

    public Cloth pinCorners() {
        return pin(0, 0).pin(columns - 1, 0);
    }

    public Cloth pinLeft() {
        for (int y = 0; y < rows; y++) {
            pin(0, y);
        }
        return this;
    }

    public boolean pinned(int column, int row) {
        return weight[index(column, row)] == 0.0f;
    }

    public Cloth follow(Matrix transform) {
        follow = transform;
        return this;
    }

    public int sphere(Vertex centre, float radius) {
        spheres.add(new float[] { centre.x, centre.y, centre.z, radius });
        return spheres.size() - 1;
    }

    public void moveSphere(int which, Vertex centre) {
        float[] s = spheres.get(which);
        s[0] = centre.x;
        s[1] = centre.y;
        s[2] = centre.z;
    }

    public int capsule(Vertex a, Vertex b, float radius) {
        capsules.add(new float[] { a.x, a.y, a.z, b.x, b.y, b.z, radius });
        return capsules.size() - 1;
    }

    public void moveCapsule(int which, Vertex a, Vertex b) {
        float[] c = capsules.get(which);
        c[0] = a.x;
        c[1] = a.y;
        c[2] = a.z;
        c[3] = b.x;
        c[4] = b.y;
        c[5] = b.z;
    }

    public Vertex point(int column, int row) {
        int i = index(column, row) * 3;
        return new Vertex(pos[i], pos[i + 1], pos[i + 2]);
    }

    public void step(float dt, Vertex sceneWind, float gravity) {
        if (dt <= 0.0f) {
            return;
        }

        float h = Math.min(dt, 1.0f / 30.0f) / SUBSTEPS;

        for (int s = 0; s < SUBSTEPS; s++) {
            clock += h;
            integrate(h, sceneWind, gravity);
            placePins();

            for (int i = 0; i < ITERATIONS; i++) {
                solve();
            }
            collide();
        }
    }

    public void show() {
        float[] verts = mesh.verts;

        for (int i = 0; i < weight.length; i++) {
            verts[i * Mesh.STRIDE] = pos[i * 3];
            verts[i * Mesh.STRIDE + 1] = pos[i * 3 + 1];
            verts[i * Mesh.STRIDE + 2] = pos[i * 3 + 2];
        }
        mesh.reshape();
        node.reshaped();
    }

    private void integrate(float h, Vertex sceneWind, float gravity) {
        float keep = 1.0f - damping;
        float gust = 1.0f + 0.35f * (float) Math.sin(clock * 1.7f) + 0.2f * (float) Math.sin(clock * 4.3f + 1.1f);
        float windX = (sceneWind.x + wind.x) * gust;
        float windY = (sceneWind.y + wind.y) * gust;
        float windZ = (sceneWind.z + wind.z) * gust;
        float[] verts = mesh.verts;

        for (int i = 0; i < weight.length; i++) {
            if (weight[i] == 0.0f) {
                continue;
            }

            int p = i * 3;
            float vx = (pos[p] - prev[p]) * keep;
            float vy = (pos[p + 1] - prev[p + 1]) * keep;
            float vz = (pos[p + 2] - prev[p + 2]) * keep;
            float nx = verts[i * Mesh.STRIDE + 3];
            float ny = verts[i * Mesh.STRIDE + 4];
            float nz = verts[i * Mesh.STRIDE + 5];
            float relX = windX - vx / h;
            float relY = windY - vy / h;
            float relZ = windZ - vz / h;
            float push = (relX * nx + relY * ny + relZ * nz) * drag;
            float ax = nx * push;
            float ay = ny * push + gravity * gravityScale;
            float az = nz * push;

            prev[p] = pos[p];
            prev[p + 1] = pos[p + 1];
            prev[p + 2] = pos[p + 2];
            pos[p] += vx + ax * h * h;
            pos[p + 1] += vy + ay * h * h;
            pos[p + 2] += vz + az * h * h;
        }
    }

    private void placePins() {
        for (int i = 0; i < weight.length; i++) {
            if (weight[i] != 0.0f) {
                continue;
            }

            int p = i * 3;
            float x = anchor[p];
            float y = anchor[p + 1];
            float z = anchor[p + 2];

            if (follow != null) {
                float[] m = follow.m;
                pos[p] = m[0] * x + m[4] * y + m[8] * z + m[12];
                pos[p + 1] = m[1] * x + m[5] * y + m[9] * z + m[13];
                pos[p + 2] = m[2] * x + m[6] * y + m[10] * z + m[14];
            } else {
                pos[p] = x;
                pos[p + 1] = y;
                pos[p + 2] = z;
            }
            prev[p] = pos[p];
            prev[p + 1] = pos[p + 1];
            prev[p + 2] = pos[p + 2];
        }
    }

    private void solve() {
        for (int c = 0; c < first.length; c++) {
            int a = first[c];
            int b = second[c];
            float wa = weight[a];
            float wb = weight[b];
            float total = wa + wb;

            if (total == 0.0f) {
                continue;
            }

            float k = strength[c] < 0.0f ? bending : strength[c] * stiffness;
            int pa = a * 3;
            int pb = b * 3;
            float dx = pos[pb] - pos[pa];
            float dy = pos[pb + 1] - pos[pa + 1];
            float dz = pos[pb + 2] - pos[pa + 2];
            float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

            if (length < 1e-7f) {
                continue;
            }

            float move = (length - rest[c]) / length * Math.min(k, 1.0f) / total;
            pos[pa] += dx * move * wa;
            pos[pa + 1] += dy * move * wa;
            pos[pa + 2] += dz * move * wa;
            pos[pb] -= dx * move * wb;
            pos[pb + 1] -= dy * move * wb;
            pos[pb + 2] -= dz * move * wb;
        }
    }

    private void collide() {
        for (int i = 0; i < weight.length; i++) {
            if (weight[i] == 0.0f) {
                continue;
            }

            int p = i * 3;

            for (float[] s : spheres) {
                pushOut(p, s[0], s[1], s[2], s[3] + thickness);
            }

            for (float[] c : capsules) {
                float abx = c[3] - c[0];
                float aby = c[4] - c[1];
                float abz = c[5] - c[2];
                float lengthSq = abx * abx + aby * aby + abz * abz;
                float t = lengthSq < 1e-8f ? 0.0f
                        : ((pos[p] - c[0]) * abx + (pos[p + 1] - c[1]) * aby + (pos[p + 2] - c[2]) * abz) / lengthSq;
                t = Math.max(0.0f, Math.min(1.0f, t));
                pushOut(p, c[0] + abx * t, c[1] + aby * t, c[2] + abz * t, c[6] + thickness);
            }

            if (pos[p + 1] < floor + thickness) {
                pos[p + 1] = floor + thickness;
                prev[p] = pos[p] + (prev[p] - pos[p]) * 0.5f;
                prev[p + 2] = pos[p + 2] + (prev[p + 2] - pos[p + 2]) * 0.5f;
            }
        }
    }

    private void pushOut(int p, float cx, float cy, float cz, float radius) {
        float dx = pos[p] - cx;
        float dy = pos[p + 1] - cy;
        float dz = pos[p + 2] - cz;
        float distanceSq = dx * dx + dy * dy + dz * dz;

        if (distanceSq >= radius * radius) {
            return;
        }

        float distance = (float) Math.sqrt(distanceSq);

        if (distance < 1e-6f) {
            pos[p + 1] = cy + radius;
            return;
        }

        float scale = radius / distance;
        pos[p] = cx + dx * scale;
        pos[p + 1] = cy + dy * scale;
        pos[p + 2] = cz + dz * scale;
    }

    private void link(List<int[]> links, List<Float> kinds, int x1, int y1, int x2, int y2, float kind) {
        if (x2 < 0 || y2 < 0 || x2 >= columns || y2 >= rows || x1 >= columns || y1 >= rows) {
            return;
        }
        links.add(new int[] { index(x1, y1), index(x2, y2) });
        kinds.add(kind);
    }

    private int index(int column, int row) {
        return row * columns + column;
    }
}
