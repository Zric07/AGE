package com.example.engine.mesh;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class Simplify {
    private record Point(float x, float y, float z) {
    }

    private final float[] verts;
    private final int count;
    private final int[] same;
    private final boolean[] locked;
    private final double[] quadrics;

    private int[] result;
    private int length;
    private float worst;

    private int[] start;
    private int[] around;
    private int[] target;
    private double[] cost;
    private boolean[] touched;
    private int[] moved;
    private final float[] before = new float[3];
    private final float[] after = new float[3];

    private Simplify(float[] verts, int[] indices) {
        this.verts = verts;
        this.count = verts.length / Mesh.STRIDE;
        this.same = weld();
        this.locked = new boolean[count];
        this.quadrics = new double[count * 11];
        this.result = indices.clone();
        this.length = indices.length;

        lockSeamsAndBorders();
        planes();
    }

    public static int[] run(float[] verts, int[] indices, int wanted, float limit, float[] error) {
        Simplify simplify = new Simplify(verts, indices);
        simplify.reduce(Math.max(wanted, 3), (double) limit * limit);
        error[0] = simplify.worst;
        return Arrays.copyOf(simplify.result, simplify.length);
    }

    private int[] weld() {
        Map<Point, Integer> first = new HashMap<>();
        int[] same = new int[count];

        for (int v = 0; v < count; v++) {
            Point point = new Point(x(v), y(v), z(v));
            same[v] = first.computeIfAbsent(point, key -> first.size());
        }

        int[] owner = new int[first.size()];
        Arrays.fill(owner, -1);

        for (int v = 0; v < count; v++) {
            if (owner[same[v]] < 0) {
                owner[same[v]] = v;
            }
            same[v] = owner[same[v]];
        }
        return same;
    }

    private void lockSeamsAndBorders() {
        int[] copies = new int[count];

        for (int v = 0; v < count; v++) {
            copies[same[v]]++;
        }
        for (int v = 0; v < count; v++) {
            locked[v] = copies[same[v]] > 1;
        }

        Set<Long> edges = new HashSet<>();

        for (int i = 0; i < length; i += 3) {
            for (int k = 0; k < 3; k++) {
                edges.add(edge(same[result[i + k]], same[result[i + (k + 1) % 3]]));
            }
        }

        for (int i = 0; i < length; i += 3) {
            for (int k = 0; k < 3; k++) {
                int a = result[i + k];
                int b = result[i + (k + 1) % 3];

                if (!edges.contains(edge(same[b], same[a]))) {
                    locked[a] = true;
                    locked[b] = true;
                }
            }
        }
    }

    private static long edge(int a, int b) {
        return (long) a << 32 | (b & 0xffffffffL);
    }

    private void planes() {
        for (int i = 0; i < length; i += 3) {
            int a = same[result[i]];
            int b = same[result[i + 1]];
            int c = same[result[i + 2]];

            double ux = x(b) - x(a), uy = y(b) - y(a), uz = z(b) - z(a);
            double vx = x(c) - x(a), vy = y(c) - y(a), vz = z(c) - z(a);
            double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            double area = Math.sqrt(nx * nx + ny * ny + nz * nz);

            if (area < 1e-12) {
                continue;
            }

            nx /= area;
            ny /= area;
            nz /= area;
            double d = -(nx * x(a) + ny * y(a) + nz * z(a));
            double[] plane = { nx * nx, nx * ny, nx * nz, nx * d, ny * ny, ny * nz, ny * d, nz * nz, nz * d, d * d, 1.0 };

            for (int corner : new int[] { a, b, c }) {
                for (int k = 0; k < 11; k++) {
                    quadrics[corner * 11 + k] += plane[k] * area;
                }
            }
        }
    }

    private void reduce(int wanted, double limit) {
        target = new int[count];
        cost = new double[count];
        touched = new boolean[count];
        moved = new int[count];

        while (length > wanted) {
            neighbours();
            choose();

            int budget = (length - wanted) / 6 + 1;
            int done = collapse(budget, limit);

            if (done == 0) {
                return;
            }
            rewrite();
        }
    }

    private void neighbours() {
        start = new int[count + 1];

        for (int i = 0; i < length; i++) {
            start[result[i] + 1]++;
        }
        for (int v = 0; v < count; v++) {
            start[v + 1] += start[v];
        }

        around = new int[length];
        int[] fill = Arrays.copyOf(start, count);

        for (int i = 0; i < length; i++) {
            around[fill[result[i]]++] = i / 3;
        }
    }

    private void choose() {
        Arrays.fill(target, -1);
        Arrays.fill(cost, Double.MAX_VALUE);

        for (int i = 0; i < length; i += 3) {
            for (int k = 0; k < 3; k++) {
                int from = result[i + k];

                for (int j = 1; j < 3; j++) {
                    int to = result[i + (k + j) % 3];

                    if (locked[from] || same[from] == same[to]) {
                        continue;
                    }

                    double error = error(same[from], to);

                    if (error < cost[from]) {
                        cost[from] = error;
                        target[from] = to;
                    }
                }
            }
        }
    }

    private int collapse(int budget, double limit) {
        int candidates = 0;
        long[] order = new long[count];

        for (int v = 0; v < count; v++) {
            if (target[v] >= 0 && cost[v] <= limit) {
                order[candidates++] = (long) Float.floatToIntBits((float) cost[v]) << 32 | v;
            }
        }

        Arrays.sort(order, 0, candidates);
        Arrays.fill(touched, false);

        for (int v = 0; v < count; v++) {
            moved[v] = v;
        }

        int done = 0;

        for (int n = 0; n < candidates && done < budget; n++) {
            int from = (int) (order[n] & 0xffffffffL);
            int to = target[from];

            if (touched[same[from]] || touched[same[to]] || flips(from, to)) {
                continue;
            }

            for (int t = start[from]; t < start[from + 1]; t++) {
                int triangle = around[t] * 3;

                for (int k = 0; k < 3; k++) {
                    touched[same[result[triangle + k]]] = true;
                }
            }

            for (int k = 0; k < 11; k++) {
                quadrics[same[to] * 11 + k] += quadrics[same[from] * 11 + k];
            }

            moved[from] = to;
            worst = Math.max(worst, (float) Math.sqrt(Math.max(cost[from], 0.0)));
            done++;
        }
        return done;
    }

    private boolean flips(int from, int to) {
        for (int t = start[from]; t < start[from + 1]; t++) {
            int triangle = around[t] * 3;
            int a = result[triangle], b = result[triangle + 1], c = result[triangle + 2];

            if (same[a] == same[to] || same[b] == same[to] || same[c] == same[to]) {
                continue;
            }

            normal(same[a], same[b], same[c], -1, -1, before);
            normal(same[a], same[b], same[c], same[from], same[to], after);
            float lengthBefore = (float) Math.sqrt(dot(before, before));
            float lengthAfter = (float) Math.sqrt(dot(after, after));

            if (lengthAfter <= lengthBefore * 1e-3f || dot(before, after) <= 0.25f * lengthBefore * lengthAfter) {
                return true;
            }
        }
        return false;
    }

    private void normal(int a, int b, int c, int from, int to, float[] out) {
        a = a == from ? to : a;
        b = b == from ? to : b;
        c = c == from ? to : c;

        float ux = x(b) - x(a), uy = y(b) - y(a), uz = z(b) - z(a);
        float vx = x(c) - x(a), vy = y(c) - y(a), vz = z(c) - z(a);
        out[0] = uy * vz - uz * vy;
        out[1] = uz * vx - ux * vz;
        out[2] = ux * vy - uy * vx;
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private void rewrite() {
        int kept = 0;

        for (int i = 0; i < length; i += 3) {
            int a = moved[result[i]], b = moved[result[i + 1]], c = moved[result[i + 2]];

            if (same[a] != same[b] && same[b] != same[c] && same[a] != same[c]) {
                result[kept++] = a;
                result[kept++] = b;
                result[kept++] = c;
            }
        }
        length = kept;
    }

    private double error(int owner, int to) {
        int q = owner * 11;
        double[] m = quadrics;
        double x = x(to), y = y(to), z = z(to);

        double value = m[q] * x * x + 2 * m[q + 1] * x * y + 2 * m[q + 2] * x * z + 2 * m[q + 3] * x
                + m[q + 4] * y * y + 2 * m[q + 5] * y * z + 2 * m[q + 6] * y
                + m[q + 7] * z * z + 2 * m[q + 8] * z + m[q + 9];

        return m[q + 10] > 0.0 ? Math.max(value, 0.0) / m[q + 10] : 0.0;
    }

    private float x(int v) {
        return verts[v * Mesh.STRIDE];
    }

    private float y(int v) {
        return verts[v * Mesh.STRIDE + 1];
    }

    private float z(int v) {
        return verts[v * Mesh.STRIDE + 2];
    }
}
