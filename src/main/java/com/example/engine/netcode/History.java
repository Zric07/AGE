package com.example.engine.netcode;

import java.util.Arrays;
import java.util.List;

public final class History {
    private final int size;
    private final int[] ticks;
    private final int[][] ids;
    private final float[][] points;
    private final int[] counts;

    public History(int size) {
        this.size = size;
        ticks = new int[size];
        ids = new int[size][16];
        points = new float[size][48];
        counts = new int[size];
        Arrays.fill(ticks, -1);
    }

    public int span() {
        return size;
    }

    public void record(int tick, List<EntityState> entities, Hitboxes boxes) {
        int slot = Math.floorMod(tick, size);
        int n = 0;

        for (EntityState state : entities) {
            if (boxes.has(state.kind) && !state.has(EntityState.DEAD)) {
                n++;
            }
        }

        if (ids[slot].length < n) {
            ids[slot] = new int[n * 2];
            points[slot] = new float[n * 6];
        }

        int i = 0;

        for (EntityState state : entities) {
            if (boxes.has(state.kind) && !state.has(EntityState.DEAD)) {
                ids[slot][i] = state.id;
                points[slot][i * 3] = state.x;
                points[slot][i * 3 + 1] = state.y;
                points[slot][i * 3 + 2] = state.z;
                i++;
            }
        }

        ticks[slot] = tick;
        counts[slot] = n;
    }

    public boolean position(int id, float tick, float[] out) {
        int before = (int) Math.floor(tick);
        float blend = tick - before;
        int a = find(before, id);
        int b = find(before + 1, id);

        if (a >= 0 && b >= 0) {
            float[] pa = points[Math.floorMod(before, size)];
            float[] pb = points[Math.floorMod(before + 1, size)];

            for (int k = 0; k < 3; k++) {
                out[k] = pa[a * 3 + k] + (pb[b * 3 + k] - pa[a * 3 + k]) * blend;
            }
            return true;
        }
        if (a >= 0) {
            copy(Math.floorMod(before, size), a, out);
            return true;
        }
        if (b >= 0) {
            copy(Math.floorMod(before + 1, size), b, out);
            return true;
        }
        return false;
    }

    public boolean holds(int tick) {
        return ticks[Math.floorMod(tick, size)] == tick;
    }

    private void copy(int slot, int index, float[] out) {
        out[0] = points[slot][index * 3];
        out[1] = points[slot][index * 3 + 1];
        out[2] = points[slot][index * 3 + 2];
    }

    private int find(int tick, int id) {
        int slot = Math.floorMod(tick, size);

        if (ticks[slot] != tick) {
            return -1;
        }

        int[] list = ids[slot];
        int low = 0;
        int high = counts[slot] - 1;

        while (low <= high) {
            int middle = (low + high) >>> 1;

            if (list[middle] < id) {
                low = middle + 1;
            } else if (list[middle] > id) {
                high = middle - 1;
            } else {
                return middle;
            }
        }
        return -1;
    }
}
