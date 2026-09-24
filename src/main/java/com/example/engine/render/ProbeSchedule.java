package com.example.engine.render;

import java.util.Arrays;

import com.example.engine.math.Vertex;

public final class ProbeSchedule {
    public static final float FRESH = 1.0f;
    public static final float URGENT = 0.75f;
    public static final float DIRTY = 0.7f;
    public static final float ROUTINE = 0.3f;

    private int nx = 2;
    private int ny = 2;
    private int nz = 2;
    private Vertex min = new Vertex();
    private Vertex step = new Vertex(1, 1, 1);
    private boolean[] fresh = new boolean[8];
    private boolean[] dirty = new boolean[8];
    private boolean[] urgent = new boolean[8];
    private int cursor;

    public void layout(Vertex min, Vertex step, int nx, int ny, int nz) {
        this.min = min;
        this.step = step;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        fresh = new boolean[nx * ny * nz];
        dirty = new boolean[nx * ny * nz];
        urgent = new boolean[nx * ny * nz];
        cursor = 0;
    }

    public int count() {
        return nx * ny * nz;
    }

    public Vertex min() {
        return min;
    }

    public Vertex step() {
        return step;
    }

    public int index(int x, int y, int z) {
        return (z * ny + y) * nx + x;
    }

    public Vertex position(int index) {
        int x = index % nx;
        int y = (index / nx) % ny;
        int z = index / (nx * ny);
        return new Vertex(min.x + x * step.x, min.y + y * step.y, min.z + z * step.z);
    }

    public boolean fresh(int index) {
        return fresh[index];
    }

    public boolean dirty(int index) {
        return dirty[index] || urgent[index];
    }

    public int pending() {
        int total = 0;

        for (int i = 0; i < fresh.length; i++) {
            if (fresh[i] || dirty[i] || urgent[i]) {
                total++;
            }
        }
        return total;
    }

    public void markAll() {
        Arrays.fill(dirty, true);
    }

    public int markAround(Vertex center, float radius) {
        float reach = radius + Math.max(step.x, Math.max(step.y, step.z));
        int x0 = cell(center.x - reach, min.x, step.x, nx, false);
        int x1 = cell(center.x + reach, min.x, step.x, nx, true);
        int y0 = cell(center.y - reach, min.y, step.y, ny, false);
        int y1 = cell(center.y + reach, min.y, step.y, ny, true);
        int z0 = cell(center.z - reach, min.z, step.z, nz, false);
        int z1 = cell(center.z + reach, min.z, step.z, nz, true);
        int marked = 0;

        for (int z = z0; z <= z1; z++) {
            float dz = min.z + z * step.z - center.z;

            for (int y = y0; y <= y1; y++) {
                float dy = min.y + y * step.y - center.y;

                for (int x = x0; x <= x1; x++) {
                    float dx = min.x + x * step.x - center.x;

                    if (dx * dx + dy * dy + dz * dz <= reach * reach) {
                        urgent[index(x, y, z)] = true;
                        marked++;
                    }
                }
            }
        }
        return marked;
    }

    private static int cell(float value, float start, float size, int count, boolean upper) {
        float at = (value - start) / Math.max(size, 1e-6f);
        int index = upper ? (int) Math.ceil(at) : (int) Math.floor(at);
        return Math.max(0, Math.min(count - 1, index));
    }

    public int[] follow(Vertex eye, float lower) {
        float wantX = snap(eye.x - step.x * (nx - 1) * 0.5f, step.x);
        float wantY = snap(eye.y - lower, step.y);
        float wantZ = snap(eye.z - step.z * (nz - 1) * 0.5f, step.z);

        int dx = Math.round((wantX - min.x) / step.x);
        int dy = Math.round((wantY - min.y) / step.y);
        int dz = Math.round((wantZ - min.z) / step.z);

        if (Math.abs(dx) < 2 && Math.abs(dz) < 2 && dy == 0) {
            return null;
        }

        shift(dx, dy, dz);
        return new int[] { dx, dy, dz };
    }

    public void shift(int dx, int dy, int dz) {
        boolean[] nextFresh = new boolean[fresh.length];
        boolean[] nextDirty = new boolean[dirty.length];
        boolean[] nextUrgent = new boolean[urgent.length];

        for (int z = 0; z < nz; z++) {
            for (int y = 0; y < ny; y++) {
                for (int x = 0; x < nx; x++) {
                    int sx = x + dx;
                    int sy = y + dy;
                    int sz = z + dz;
                    int to = index(x, y, z);

                    if (sx < 0 || sy < 0 || sz < 0 || sx >= nx || sy >= ny || sz >= nz) {
                        nextFresh[to] = true;
                    } else {
                        int from = index(sx, sy, sz);
                        nextFresh[to] = fresh[from];
                        nextDirty[to] = dirty[from];
                        nextUrgent[to] = urgent[from];
                    }
                }
            }
        }

        fresh = nextFresh;
        dirty = nextDirty;
        urgent = nextUrgent;
        min = new Vertex(min.x + dx * step.x, min.y + dy * step.y, min.z + dz * step.z);
    }

    public int pick(Vertex eye, int[] probes, float[] weights, int most) {
        int picked = 0;

        picked = nearest(fresh, eye, probes, weights, picked, most, FRESH);
        picked = nearest(urgent, eye, probes, weights, picked, most, URGENT);
        picked = nearest(dirty, eye, probes, weights, picked, most, DIRTY);

        if (picked == 0 && fresh.length > 0) {
            probes[0] = cursor;
            weights[0] = ROUTINE;
            cursor = (cursor + 1) % fresh.length;
            picked = 1;
        }

        for (int k = 0; k < picked; k++) {
            fresh[probes[k]] = false;
            dirty[probes[k]] = false;
            urgent[probes[k]] = false;
        }
        return picked;
    }

    private int nearest(boolean[] flags, Vertex eye, int[] probes, float[] weights, int picked, int most, float weight) {
        while (picked < most) {
            int best = -1;
            float bestDistance = Float.MAX_VALUE;

            for (int i = 0; i < flags.length; i++) {
                if (!flags[i] || taken(probes, picked, i)) {
                    continue;
                }

                Vertex p = position(i);
                float dx = p.x - eye.x;
                float dy = p.y - eye.y;
                float dz = p.z - eye.z;
                float distance = dx * dx + dy * dy + dz * dz;

                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = i;
                }
            }

            if (best < 0) {
                return picked;
            }

            probes[picked] = best;
            weights[picked] = weight;
            picked++;
        }
        return picked;
    }

    private static boolean taken(int[] probes, int picked, int index) {
        for (int k = 0; k < picked; k++) {
            if (probes[k] == index) {
                return true;
            }
        }
        return false;
    }

    private static float snap(float value, float step) {
        return (float) Math.floor(value / step) * step;
    }
}
