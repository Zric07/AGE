package com.example.engine.terrain;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;

public final class MeshBrush {
    public static final int FINE_TRIANGLES = 16000;
    public static final int MOST_TRIANGLES = 200000;
    private static final int S = Mesh.STRIDE;

    public final class Stroke {
        private final int[] touched;
        private final float[] before;
        private final float[] after;

        private Stroke(int[] touched, float[] before, float[] after) {
            this.touched = touched;
            this.before = before;
            this.after = after;
        }

        public void undo() {
            put(before);
        }

        public void redo() {
            put(after);
        }

        public int size() {
            return touched.length;
        }

        private void put(float[] values) {
            for (int i = 0; i < touched.length; i++) {
                int g = touched[i];
                pos[g * 3] = values[i * 3];
                pos[g * 3 + 1] = values[i * 3 + 1];
                pos[g * 3 + 2] = values[i * 3 + 2];
            }
            edited = true;
            show();
        }
    }

    private final Mesh mesh;
    private final int groups;
    private final int[] group;
    private final float[] pos;
    private final float[] normal;
    private final int[] memberStart;
    private final int[] members;
    private final int[] nearStart;
    private final int[] near;
    private final int[] triangles;
    private final float[] scratch;
    private final boolean[] marked;
    private int[] stroke = new int[256];
    private float[] strokeBefore = new float[768];
    private int strokeCount;
    private boolean painting;
    private boolean edited;
    private final Vertex flatPoint = new Vertex();
    private final Vertex flatNormal = new Vertex(0.0f, 1.0f, 0.0f);
    private final Vertex lastNormal = new Vertex(0.0f, 1.0f, 0.0f);
    private Noise noise;

    public MeshBrush(Mesh mesh) {
        this.mesh = mesh;
        int count = mesh.verts.length / S;
        float[] v = mesh.verts;
        group = new int[count];
        Map<Long, Integer> seen = new HashMap<>();
        float cell = Math.max(mesh.radius(), 0.001f) * 1e-5f;
        int made = 0;

        for (int i = 0; i < count; i++) {
            long key = key(v[i * S], v[i * S + 1], v[i * S + 2], cell);
            Integer known = seen.get(key);

            if (known == null) {
                seen.put(key, made);
                group[i] = made++;
            } else {
                group[i] = known;
            }
        }

        groups = made;
        pos = new float[groups * 3];
        normal = new float[groups * 3];
        scratch = new float[groups * 3];
        marked = new boolean[groups];
        memberStart = new int[groups + 1];
        members = new int[count];

        for (int i = 0; i < count; i++) {
            int g = group[i];
            pos[g * 3] = v[i * S];
            pos[g * 3 + 1] = v[i * S + 1];
            pos[g * 3 + 2] = v[i * S + 2];
            memberStart[g + 1]++;
        }
        for (int g = 0; g < groups; g++) {
            memberStart[g + 1] += memberStart[g];
        }

        int[] fill = Arrays.copyOf(memberStart, groups);

        for (int i = 0; i < count; i++) {
            members[fill[group[i]]++] = i;
        }

        int[] index = mesh.indices;
        triangles = new int[index.length];

        for (int i = 0; i < index.length; i++) {
            triangles[i] = group[index[i]];
        }

        long[] edges = new long[triangles.length * 2];
        int edgeCount = 0;

        for (int t = 0; t + 2 < triangles.length; t += 3) {
            for (int k = 0; k < 3; k++) {
                int a = triangles[t + k];
                int b = triangles[t + (k + 1) % 3];

                if (a != b) {
                    edges[edgeCount++] = (long) a << 32 | b;
                    edges[edgeCount++] = (long) b << 32 | a;
                }
            }
        }

        Arrays.sort(edges, 0, edgeCount);
        nearStart = new int[groups + 1];
        int[] list = new int[edgeCount];
        int unique = 0;
        long previous = -1L;

        for (int i = 0; i < edgeCount; i++) {
            if (edges[i] == previous) {
                continue;
            }
            previous = edges[i];
            int a = (int) (edges[i] >>> 32);
            list[unique++] = (int) edges[i];
            nearStart[a + 1]++;
        }
        for (int g = 0; g < groups; g++) {
            nearStart[g + 1] += nearStart[g];
        }
        near = Arrays.copyOf(list, unique);
        normals();
    }

    private static long key(float x, float y, float z, float cell) {
        long ix = Math.round(x / cell) & 0x1FFFFF;
        long iy = Math.round(y / cell) & 0x1FFFFF;
        long iz = Math.round(z / cell) & 0x1FFFFF;
        return ix << 42 | iy << 21 | iz;
    }

    public Mesh mesh() {
        return mesh;
    }

    public int points() {
        return groups;
    }

    public int triangleCount() {
        return triangles.length / 3;
    }

    public boolean edited() {
        return edited;
    }

    public void saved() {
        edited = false;
    }

    public void changed() {
        edited = true;
    }

    public Vertex lastNormal() {
        return lastNormal;
    }

    public float hit(Vertex origin, Vertex direction) {
        return raycast(pos, triangles, origin, direction, lastNormal);
    }

    public static float raycast(Mesh mesh, Vertex origin, Vertex direction, Vertex normalOut) {
        int count = mesh.verts.length / S;
        float[] points = new float[count * 3];

        for (int i = 0; i < count; i++) {
            System.arraycopy(mesh.verts, i * S, points, i * 3, 3);
        }
        return raycast(points, mesh.indices, origin, direction, normalOut);
    }

    private static float raycast(float[] p, int[] tri, Vertex o, Vertex d, Vertex normalOut) {
        float best = -1.0f;

        for (int t = 0; t + 2 < tri.length; t += 3) {
            int a = tri[t] * 3, b = tri[t + 1] * 3, c = tri[t + 2] * 3;
            float e1x = p[b] - p[a], e1y = p[b + 1] - p[a + 1], e1z = p[b + 2] - p[a + 2];
            float e2x = p[c] - p[a], e2y = p[c + 1] - p[a + 1], e2z = p[c + 2] - p[a + 2];
            float hx = d.y * e2z - d.z * e2y, hy = d.z * e2x - d.x * e2z, hz = d.x * e2y - d.y * e2x;
            float det = e1x * hx + e1y * hy + e1z * hz;

            if (Math.abs(det) < 1e-12f) {
                continue;
            }

            float inv = 1.0f / det;
            float sx = o.x - p[a], sy = o.y - p[a + 1], sz = o.z - p[a + 2];
            float u = (sx * hx + sy * hy + sz * hz) * inv;

            if (u < 0.0f || u > 1.0f) {
                continue;
            }

            float qx = sy * e1z - sz * e1y, qy = sz * e1x - sx * e1z, qz = sx * e1y - sy * e1x;
            float w = (d.x * qx + d.y * qy + d.z * qz) * inv;

            if (w < 0.0f || u + w > 1.0f) {
                continue;
            }

            float t0 = (e2x * qx + e2y * qy + e2z * qz) * inv;

            if (t0 > 1e-5f && (best < 0.0f || t0 < best)) {
                best = t0;

                if (normalOut != null) {
                    float nx = e1y * e2z - e1z * e2y, ny = e1z * e2x - e1x * e2z, nz = e1x * e2y - e1y * e2x;
                    float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

                    if (length > 1e-12f) {
                        normalOut.set(nx / length, ny / length, nz / length);
                    }
                }
            }
        }
        return best;
    }

    public boolean begin(Vertex at, float radius, TerrainBrush settings) {
        strokeCount = 0;
        painting = true;
        flatPoint.set(at);
        float sx = 0.0f, sy = 0.0f, sz = 0.0f;
        float r2 = radius * radius;

        for (int g = 0; g < groups; g++) {
            if (distance2(g, at) < r2) {
                sx += normal[g * 3];
                sy += normal[g * 3 + 1];
                sz += normal[g * 3 + 2];
            }
        }

        float length = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);

        if (length > 1e-6f) {
            flatNormal.set(sx / length, sy / length, sz / length);
        } else {
            flatNormal.set(lastNormal);
        }
        return true;
    }

    public void apply(Vertex at, float radius, TerrainBrush settings, float dt) {
        if (!painting || settings.mode == TerrainBrush.Mode.PAINT) {
            return;
        }

        float r2 = radius * radius;
        float rise = settings.strength * Math.max(radius, 0.05f) * 1.2f * dt;
        float pull = Math.min(settings.strength * 10.0f * dt, 1.0f);
        TerrainBrush.Mode mode = settings.mode;
        boolean any = false;

        if (mode == TerrainBrush.Mode.SMOOTH) {
            System.arraycopy(pos, 0, scratch, 0, pos.length);
        }

        for (int g = 0; g < groups; g++) {
            float d2 = distance2(g, at);

            if (d2 >= r2) {
                continue;
            }

            float w = weight((float) Math.sqrt(d2), radius, settings.hardness);

            if (w <= 0.0f) {
                continue;
            }

            remember(g);
            any = true;
            int o = g * 3;

            switch (mode) {
                case RAISE -> push(o, rise * w);
                case LOWER -> push(o, -rise * w);
                case NOISE -> push(o, rise * w * 0.6f * bumps(pos[o], pos[o + 1], pos[o + 2], radius));
                case FLATTEN -> {
                    float along = (pos[o] - flatPoint.x) * flatNormal.x + (pos[o + 1] - flatPoint.y) * flatNormal.y
                            + (pos[o + 2] - flatPoint.z) * flatNormal.z;
                    pos[o] -= flatNormal.x * along * pull * w;
                    pos[o + 1] -= flatNormal.y * along * pull * w;
                    pos[o + 2] -= flatNormal.z * along * pull * w;
                }
                default -> {
                    int from = nearStart[g];
                    int to = nearStart[g + 1];

                    if (to > from) {
                        float ax = 0.0f, ay = 0.0f, az = 0.0f;

                        for (int k = from; k < to; k++) {
                            int n = near[k] * 3;
                            ax += scratch[n];
                            ay += scratch[n + 1];
                            az += scratch[n + 2];
                        }
                        float share = 1.0f / (to - from);
                        float f = pull * w;
                        pos[o] += (ax * share - pos[o]) * f;
                        pos[o + 1] += (ay * share - pos[o + 1]) * f;
                        pos[o + 2] += (az * share - pos[o + 2]) * f;
                    }
                }
            }
        }

        if (any) {
            edited = true;
            show();
        }
    }

    public Stroke end() {
        painting = false;

        if (strokeCount == 0) {
            return null;
        }

        int[] touched = Arrays.copyOf(stroke, strokeCount);
        float[] before = Arrays.copyOf(strokeBefore, strokeCount * 3);
        float[] after = new float[strokeCount * 3];

        for (int i = 0; i < strokeCount; i++) {
            int g = touched[i];
            marked[g] = false;
            System.arraycopy(pos, g * 3, after, i * 3, 3);
        }
        strokeCount = 0;
        return new Stroke(touched, before, after);
    }

    private void remember(int g) {
        if (marked[g]) {
            return;
        }
        marked[g] = true;

        if (strokeCount == stroke.length) {
            stroke = Arrays.copyOf(stroke, stroke.length * 2);
            strokeBefore = Arrays.copyOf(strokeBefore, strokeBefore.length * 2);
        }
        stroke[strokeCount] = g;
        System.arraycopy(pos, g * 3, strokeBefore, strokeCount * 3, 3);
        strokeCount++;
    }

    private void push(int o, float amount) {
        pos[o] += normal[o] * amount;
        pos[o + 1] += normal[o + 1] * amount;
        pos[o + 2] += normal[o + 2] * amount;
    }

    private float distance2(int g, Vertex at) {
        float dx = pos[g * 3] - at.x, dy = pos[g * 3 + 1] - at.y, dz = pos[g * 3 + 2] - at.z;
        return dx * dx + dy * dy + dz * dz;
    }

    private static float weight(float distance, float radius, float hardness) {
        float d = distance / Math.max(radius, 0.0001f);

        if (d >= 1.0f) {
            return 0.0f;
        }

        float t = Math.min((1.0f - d) / Math.max(1.0f - hardness, 0.001f), 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    private float bumps(float x, float y, float z, float radius) {
        if (noise == null) {
            noise = new Noise(4242L);
        }
        float scale = 1.0f / Math.max(radius * 0.35f, 0.02f);
        return noise.fractal((x + y * 0.61f) * scale, (z - y * 0.37f) * scale, 3) * 2.0f;
    }

    private void normals() {
        Arrays.fill(normal, 0.0f);

        for (int t = 0; t + 2 < triangles.length; t += 3) {
            int a = triangles[t] * 3, b = triangles[t + 1] * 3, c = triangles[t + 2] * 3;
            float x1 = pos[b] - pos[a], y1 = pos[b + 1] - pos[a + 1], z1 = pos[b + 2] - pos[a + 2];
            float x2 = pos[c] - pos[a], y2 = pos[c + 1] - pos[a + 1], z2 = pos[c + 2] - pos[a + 2];
            float nx = y1 * z2 - z1 * y2, ny = z1 * x2 - x1 * z2, nz = x1 * y2 - y1 * x2;

            for (int k = 0; k < 3; k++) {
                int g = triangles[t + k] * 3;
                normal[g] += nx;
                normal[g + 1] += ny;
                normal[g + 2] += nz;
            }
        }

        for (int g = 0; g < groups; g++) {
            int o = g * 3;
            float length = (float) Math.sqrt(normal[o] * normal[o] + normal[o + 1] * normal[o + 1] + normal[o + 2] * normal[o + 2]);

            if (length > 1e-12f) {
                normal[o] /= length;
                normal[o + 1] /= length;
                normal[o + 2] /= length;
            } else {
                normal[o + 1] = 1.0f;
            }
        }
    }

    private void show() {
        normals();
        float[] v = mesh.verts;

        for (int g = 0; g < groups; g++) {
            int o = g * 3;

            for (int k = memberStart[g]; k < memberStart[g + 1]; k++) {
                int at = members[k] * S;
                v[at] = pos[o];
                v[at + 1] = pos[o + 1];
                v[at + 2] = pos[o + 2];
                v[at + 3] = normal[o];
                v[at + 4] = normal[o + 1];
                v[at + 5] = normal[o + 2];
            }
        }
        mesh.refresh();
    }

    public void writeObj(Path file) throws IOException {
        Path folder = file.toAbsolutePath().getParent();

        if (folder != null) {
            Files.createDirectories(folder);
        }

        float[] v = mesh.verts;
        int count = v.length / S;

        try (BufferedWriter out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            out.write("# AGEJ Editor: geformtes Objekt\n");

            for (int i = 0; i < count; i++) {
                out.write(String.format(Locale.ROOT, "v %.5f %.5f %.5f\n", v[i * S], v[i * S + 1], v[i * S + 2]));
            }
            for (int i = 0; i < count; i++) {
                out.write(String.format(Locale.ROOT, "vt %.5f %.5f\n", v[i * S + 6], v[i * S + 7]));
            }
            for (int i = 0; i < count; i++) {
                out.write(String.format(Locale.ROOT, "vn %.4f %.4f %.4f\n", v[i * S + 3], v[i * S + 4], v[i * S + 5]));
            }
            int[] index = mesh.indices;

            for (int t = 0; t + 2 < index.length; t += 3) {
                int a = index[t] + 1, b = index[t + 1] + 1, c = index[t + 2] + 1;
                out.write("f " + a + "/" + a + "/" + a + " " + b + "/" + b + "/" + b + " " + c + "/" + c + "/" + c + "\n");
            }
        }
    }

    public static Mesh refine(Mesh source) {
        return refine(source, FINE_TRIANGLES);
    }

    public static Mesh refine(Mesh source, int wanted) {
        int count = source.verts.length / S;
        float[] v = source.verts;
        float cell = Math.max(source.radius(), 0.001f) * 1e-5f;
        Map<Long, Integer> known = new HashMap<>();
        FloatList points = new FloatList();
        int[] at = new int[count];

        for (int i = 0; i < count; i++) {
            long key = key(v[i * S], v[i * S + 1], v[i * S + 2], cell);
            Integer index = known.get(key);

            if (index == null) {
                index = points.size() / 3;
                known.put(key, index);
                points.add(v[i * S], v[i * S + 1], v[i * S + 2]);
            }
            at[i] = index;
        }

        int tris = source.indices.length / 3;
        int[] cornerPoint = new int[tris * 3];
        float[] cornerUv = new float[tris * 6];
        float[] cornerNormal = new float[tris * 9];

        for (int c = 0; c < tris * 3; c++) {
            int vertex = source.indices[c];
            cornerPoint[c] = at[vertex];
            cornerUv[c * 2] = v[vertex * S + 6];
            cornerUv[c * 2 + 1] = v[vertex * S + 7];
            System.arraycopy(v, vertex * S + 3, cornerNormal, c * 3, 3);
        }

        while (tris < wanted && tris * 4L <= MOST_TRIANGLES) {
            Map<Long, Integer> middle = new HashMap<>();
            int[] nextPoint = new int[tris * 12];
            float[] nextUv = new float[tris * 24];
            float[] nextNormal = new float[tris * 36];

            for (int t = 0; t < tris; t++) {
                int[] p = new int[6];
                float[] uv = new float[12];
                float[] n = new float[18];

                for (int k = 0; k < 3; k++) {
                    int c = t * 3 + k;
                    p[k] = cornerPoint[c];
                    uv[k * 2] = cornerUv[c * 2];
                    uv[k * 2 + 1] = cornerUv[c * 2 + 1];
                    System.arraycopy(cornerNormal, c * 3, n, k * 3, 3);
                }
                for (int k = 0; k < 3; k++) {
                    int a = k;
                    int b = (k + 1) % 3;
                    int pa = p[a];
                    int pb = p[b];
                    long edge = pa < pb ? (long) pa << 32 | pb : (long) pb << 32 | pa;
                    Integer mid = middle.get(edge);

                    if (mid == null) {
                        mid = points.size() / 3;
                        middle.put(edge, mid);
                        points.add(curved(points, pa, pb, n, a * 3, b * 3));
                    }
                    p[3 + k] = mid;
                    uv[(3 + k) * 2] = (uv[a * 2] + uv[b * 2]) * 0.5f;
                    uv[(3 + k) * 2 + 1] = (uv[a * 2 + 1] + uv[b * 2 + 1]) * 0.5f;

                    for (int d = 0; d < 3; d++) {
                        n[(3 + k) * 3 + d] = (n[a * 3 + d] + n[b * 3 + d]) * 0.5f;
                    }
                }

                int[][] split = { { 0, 3, 5 }, { 3, 1, 4 }, { 5, 4, 2 }, { 3, 4, 5 } };

                for (int s = 0; s < 4; s++) {
                    for (int k = 0; k < 3; k++) {
                        int c = (t * 4 + s) * 3 + k;
                        int from = split[s][k];
                        nextPoint[c] = p[from];
                        nextUv[c * 2] = uv[from * 2];
                        nextUv[c * 2 + 1] = uv[from * 2 + 1];
                        System.arraycopy(n, from * 3, nextNormal, c * 3, 3);
                    }
                }
            }

            cornerPoint = nextPoint;
            cornerUv = nextUv;
            cornerNormal = nextNormal;
            tris *= 4;
        }

        Map<Long, Integer> vertexOf = new HashMap<>();
        FloatList plain = new FloatList();
        int[] indices = new int[tris * 3];

        for (int c = 0; c < tris * 3; c++) {
            int p = cornerPoint[c];
            long key = (long) p << 32 | (long) (Math.round(cornerUv[c * 2] * 4096.0f) & 0xFFFF) << 16
                    | (long) (Math.round(cornerUv[c * 2 + 1] * 4096.0f) & 0xFFFF);
            Integer vertex = vertexOf.get(key);

            if (vertex == null) {
                vertex = plain.size() / 8;
                vertexOf.put(key, vertex);
                plain.add(points.get(p * 3), points.get(p * 3 + 1), points.get(p * 3 + 2));
                plain.add(cornerNormal[c * 3], cornerNormal[c * 3 + 1], cornerNormal[c * 3 + 2]);
                plain.add(cornerUv[c * 2], cornerUv[c * 2 + 1]);
            }
            indices[c] = vertex;
        }

        Mesh made = Mesh.build(plain.toArray(), indices, false).dynamic();
        new MeshBrush(made).show();
        return made;
    }

    private static float[] curved(FloatList points, int pa, int pb, float[] n, int na, int nb) {
        float[] a = { points.get(pa * 3), points.get(pa * 3 + 1), points.get(pa * 3 + 2) };
        float[] b = { points.get(pb * 3), points.get(pb * 3 + 1), points.get(pb * 3 + 2) };
        float[] out = new float[3];
        float[] ea = unit(n[na], n[na + 1], n[na + 2]);
        float[] eb = unit(n[nb], n[nb + 1], n[nb + 2]);
        float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        float wa = dx * ea[0] + dy * ea[1] + dz * ea[2];
        float wb = -(dx * eb[0] + dy * eb[1] + dz * eb[2]);

        for (int d = 0; d < 3; d++) {
            float near = (2.0f * a[d] + b[d] - wa * ea[d]) / 3.0f;
            float far = (2.0f * b[d] + a[d] - wb * eb[d]) / 3.0f;
            out[d] = (a[d] + 3.0f * near + 3.0f * far + b[d]) / 8.0f;
        }
        return out;
    }

    private static float[] unit(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-8f ? new float[3] : new float[] { x / length, y / length, z / length };
    }

    public static Vertex point(Matrix m, Vertex p) {
        float[] a = m.m;
        return new Vertex(a[0] * p.x + a[4] * p.y + a[8] * p.z + a[12], a[1] * p.x + a[5] * p.y + a[9] * p.z + a[13],
                a[2] * p.x + a[6] * p.y + a[10] * p.z + a[14]);
    }

    public static Vertex direction(Matrix m, Vertex d) {
        float[] a = m.m;
        return new Vertex(a[0] * d.x + a[4] * d.y + a[8] * d.z, a[1] * d.x + a[5] * d.y + a[9] * d.z,
                a[2] * d.x + a[6] * d.y + a[10] * d.z);
    }

    private static final class FloatList {
        private float[] data = new float[1024];
        private int size;

        void add(float... values) {
            if (size + values.length > data.length) {
                data = Arrays.copyOf(data, Math.max(data.length * 2, size + values.length));
            }
            System.arraycopy(values, 0, data, size, values.length);
            size += values.length;
        }

        float get(int index) {
            return data[index];
        }

        int size() {
            return size;
        }

        float[] toArray() {
            return Arrays.copyOf(data, size);
        }
    }
}
