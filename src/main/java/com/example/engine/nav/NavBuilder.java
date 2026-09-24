package com.example.engine.nav;

import java.util.Arrays;

final class NavBuilder {
    static final int[] DX = { -1, 0, 1, 0 };
    static final int[] DZ = { 0, 1, 0, -1 };
    static final int OPEN = 0xffff;

    private final NavConfig c;
    private final int w;
    private final int d;
    private final int climb;
    private final int tall;

    private int[] head;
    private int[] low = new int[4096];
    private int[] high = new int[4096];
    private int[] next = new int[4096];
    private boolean[] walk = new boolean[4096];
    private int used;
    private int free = -1;

    private final float[] in = new float[36];
    private final float[] row = new float[36];
    private final float[] rest = new float[36];
    private final float[] cell = new float[36];
    private final float[] spare = new float[36];
    private final float[] other = new float[36];
    private final float[] gap = new float[12];
    private final int[] counts = new int[2];

    private int[] mark;
    private int[] fillLow;
    private int[] fillHigh;
    private boolean[] fillWalk;
    private int[] touched = new int[256];
    private int touches;
    private int filling = -1;

    int[] start;
    int[] count;
    int[] floor;
    int[] ceiling;
    int[] link;
    int[] spanX;
    int[] spanZ;
    int[] owner;
    int spans;

    NavBuilder(NavConfig config) {
        this.c = config;
        this.w = config.width();
        this.d = config.depth();
        this.climb = (int) Math.floor(config.climb / config.cellHeight);
        this.tall = (int) Math.ceil(config.agentHeight / config.cellHeight);
        this.head = new int[w * d];
        Arrays.fill(head, -1);
    }

    static NavMesh build(NavInput input, NavConfig config) {
        long began = System.nanoTime();
        NavBuilder builder = new NavBuilder(config);

        builder.rasterize(input);
        builder.filter();
        builder.compact();
        builder.erode();

        NavMesh mesh = new NavMesh(config, builder);
        mesh.bakeTime = (System.nanoTime() - began) / 1_000_000.0f;
        return mesh;
    }

    int width() {
        return w;
    }

    int depth() {
        return d;
    }

    private void rasterize(NavInput input) {
        float[] t = input.corners();
        float limit = (float) Math.cos(Math.toRadians(c.slope));

        for (int i = 0; i < input.triangles(); i++) {
            int o = i * 9;
            int group = input.solid(i);

            if (group != filling) {
                flush();
                filling = group;
            }

            float ux = t[o + 3] - t[o];
            float uy = t[o + 4] - t[o + 1];
            float uz = t[o + 5] - t[o + 2];
            float vx = t[o + 6] - t[o];
            float vy = t[o + 7] - t[o + 1];
            float vz = t[o + 8] - t[o + 2];
            float nx = uy * vz - uz * vy;
            float ny = uz * vx - ux * vz;
            float nz = ux * vy - uy * vx;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

            if (length < 1e-9f) {
                continue;
            }
            triangle(t, o, Math.abs(ny) / length >= limit);
        }
        flush();
        filling = -1;
    }

    private void emit(int x, int z, int a, int b, boolean walkable) {
        if (filling < 0) {
            add(x, z, a, b, walkable);
            return;
        }

        if (mark == null) {
            mark = new int[w * d];
            fillLow = new int[w * d];
            fillHigh = new int[w * d];
            fillWalk = new boolean[w * d];
            Arrays.fill(mark, -1);
        }

        int column = z * w + x;

        if (mark[column] != filling) {
            mark[column] = filling;
            fillLow[column] = a;
            fillHigh[column] = b;
            fillWalk[column] = walkable;

            if (touches == touched.length) {
                touched = Arrays.copyOf(touched, touches * 2);
            }
            touched[touches++] = column;
            return;
        }

        fillLow[column] = Math.min(fillLow[column], a);

        if (b > fillHigh[column] + climb) {
            fillWalk[column] = walkable;
        } else if (b + climb >= fillHigh[column]) {
            fillWalk[column] |= walkable;
        }
        fillHigh[column] = Math.max(fillHigh[column], b);
    }

    private void flush() {
        for (int i = 0; i < touches; i++) {
            int column = touched[i];
            add(column % w, column / w, fillLow[column], fillHigh[column], fillWalk[column]);
        }
        touches = 0;
    }

    private void triangle(float[] t, int o, boolean walkable) {
        float minX = Math.min(t[o], Math.min(t[o + 3], t[o + 6]));
        float maxX = Math.max(t[o], Math.max(t[o + 3], t[o + 6]));
        float minY = Math.min(t[o + 1], Math.min(t[o + 4], t[o + 7]));
        float maxY = Math.max(t[o + 1], Math.max(t[o + 4], t[o + 7]));
        float minZ = Math.min(t[o + 2], Math.min(t[o + 5], t[o + 8]));
        float maxZ = Math.max(t[o + 2], Math.max(t[o + 5], t[o + 8]));

        if (maxX < c.minX || minX > c.maxX || maxZ < c.minZ || minZ > c.maxZ || maxY < c.minY || minY > c.maxY) {
            return;
        }

        float cs = c.cellSize;
        int z0 = (int) Math.floor((minZ - c.minZ) / cs);
        int z1 = Math.min((int) Math.floor((maxZ - c.minZ) / cs), d - 1);
        float[] poly = in;
        float[] after = spare;
        int n = 3;

        System.arraycopy(t, o, poly, 0, 9);

        for (int z = z0; z <= z1; z++) {
            divide(poly, n, row, after, c.minZ + (z + 1) * cs, 2);
            int rowCount = counts[0];
            n = counts[1];
            float[] swap = poly;
            poly = after;
            after = swap;

            if (rowCount < 3 || z < 0) {
                continue;
            }
            columns(z, rowCount, walkable);
        }
    }

    private void columns(int z, int n, boolean walkable) {
        float cs = c.cellSize;
        float minX = row[0];
        float maxX = row[0];

        for (int i = 1; i < n; i++) {
            minX = Math.min(minX, row[i * 3]);
            maxX = Math.max(maxX, row[i * 3]);
        }

        int x0 = (int) Math.floor((minX - c.minX) / cs);
        int x1 = Math.min((int) Math.floor((maxX - c.minX) / cs), w - 1);
        float[] poly = rest;
        float[] after = other;
        float[] piece = cell;

        System.arraycopy(row, 0, poly, 0, n * 3);

        for (int x = x0; x <= x1; x++) {
            divide(poly, n, piece, after, c.minX + (x + 1) * cs, 0);
            int m = counts[0];
            n = counts[1];
            float[] swap = poly;
            poly = after;
            after = swap;

            if (m < 3 || x < 0) {
                continue;
            }

            float lowest = piece[1];
            float highest = piece[1];

            for (int i = 1; i < m; i++) {
                lowest = Math.min(lowest, piece[i * 3 + 1]);
                highest = Math.max(highest, piece[i * 3 + 1]);
            }

            lowest -= c.minY;
            highest -= c.minY;

            float top = c.maxY - c.minY;

            if (highest < 0.0f || lowest > top) {
                continue;
            }

            int a = (int) Math.floor(Math.max(lowest, 0.0f) / c.cellHeight + 0.001f);
            int b = (int) Math.ceil(Math.min(highest, top) / c.cellHeight - 0.001f);

            b = Math.min(Math.max(b, 1), OPEN - 1);
            emit(x, z, Math.min(a, b - 1), b, walkable);
        }
    }

    private void divide(float[] from, int n, float[] below, float[] above, float line, int axis) {
        int m = 0;
        int k = 0;
        int on = 0;

        for (int i = 0; i < n; i++) {
            gap[i] = line - from[i * 3 + axis];

            if (gap[i] == 0.0f) {
                on++;
            }
        }

        for (int i = 0, j = n - 1; i < n; j = i, i++) {
            boolean a = gap[j] >= 0.0f;
            boolean b = gap[i] >= 0.0f;

            if (a != b) {
                float s = gap[j] / (gap[j] - gap[i]);

                for (int q = 0; q < 3; q++) {
                    float v = from[j * 3 + q] + (from[i * 3 + q] - from[j * 3 + q]) * s;
                    below[m * 3 + q] = v;
                    above[k * 3 + q] = v;
                }
                m++;
                k++;

                if (gap[i] > 0.0f) {
                    System.arraycopy(from, i * 3, below, m * 3, 3);
                    m++;
                } else if (gap[i] < 0.0f) {
                    System.arraycopy(from, i * 3, above, k * 3, 3);
                    k++;
                }
            } else {
                if (gap[i] >= 0.0f) {
                    System.arraycopy(from, i * 3, below, m * 3, 3);
                    m++;

                    if (gap[i] != 0.0f) {
                        continue;
                    }
                }
                System.arraycopy(from, i * 3, above, k * 3, 3);
                k++;
            }
        }
        counts[0] = m;
        counts[1] = on == n ? 0 : k;
    }

    void add(int x, int z, int a, int b, boolean walkable) {
        int column = z * w + x;
        int before = -1;
        int at = head[column];

        while (at >= 0) {
            if (low[at] > b) {
                break;
            }
            if (high[at] < a) {
                before = at;
                at = next[at];
                continue;
            }

            if (high[at] > b + climb) {
                walkable = walk[at];
            } else if (b <= high[at] + climb) {
                walkable |= walk[at];
            }

            a = Math.min(a, low[at]);
            b = Math.max(b, high[at]);

            int gone = at;
            at = next[at];
            release(gone);

            if (before >= 0) {
                next[before] = at;
            } else {
                head[column] = at;
            }
        }

        int made = claim();
        low[made] = a;
        high[made] = b;
        walk[made] = walkable;
        next[made] = at;

        if (before >= 0) {
            next[before] = made;
        } else {
            head[column] = made;
        }
    }

    private int claim() {
        if (free >= 0) {
            int made = free;
            free = next[made];
            return made;
        }
        if (used == low.length) {
            int size = used * 2;
            low = Arrays.copyOf(low, size);
            high = Arrays.copyOf(high, size);
            next = Arrays.copyOf(next, size);
            walk = Arrays.copyOf(walk, size);
        }
        return used++;
    }

    private void release(int span) {
        next[span] = free;
        free = span;
    }

    private void filter() {
        for (int column = 0; column < w * d; column++) {
            boolean lastWalk = false;
            int lastHigh = 0;

            for (int s = head[column]; s >= 0; s = next[s]) {
                boolean was = walk[s];

                if (!walk[s] && lastWalk && high[s] - lastHigh <= climb) {
                    walk[s] = true;
                }
                lastWalk = was;
                lastHigh = high[s];
            }

            for (int s = head[column]; s >= 0; s = next[s]) {
                int top = next[s] >= 0 ? low[next[s]] : OPEN;

                if (top - high[s] < tall) {
                    walk[s] = false;
                }
            }
        }
    }

    private void compact() {
        int total = 0;

        for (int column = 0; column < w * d; column++) {
            for (int s = head[column]; s >= 0; s = next[s]) {
                if (walk[s]) {
                    total++;
                }
            }
        }

        start = new int[w * d];
        count = new int[w * d];
        floor = new int[total];
        ceiling = new int[total];
        spanX = new int[total];
        spanZ = new int[total];
        link = new int[total * 4];
        spans = total;

        int at = 0;

        for (int z = 0; z < d; z++) {
            for (int x = 0; x < w; x++) {
                int column = z * w + x;
                start[column] = at;

                for (int s = head[column]; s >= 0; s = next[s]) {
                    if (walk[s]) {
                        floor[at] = high[s];
                        ceiling[at] = next[s] >= 0 ? low[next[s]] : OPEN;
                        spanX[at] = x;
                        spanZ[at] = z;
                        at++;
                    }
                }
                count[column] = at - start[column];
            }
        }

        head = null;
        low = null;
        high = null;
        next = null;
        walk = null;
        connect(null);
    }

    private void connect(boolean[] alive) {
        Arrays.fill(link, -1);

        for (int i = 0; i < spans; i++) {
            if (alive != null && !alive[i]) {
                continue;
            }
            for (int dir = 0; dir < 4; dir++) {
                int nx = spanX[i] + DX[dir];
                int nz = spanZ[i] + DZ[dir];

                if (nx < 0 || nz < 0 || nx >= w || nz >= d) {
                    continue;
                }

                int column = nz * w + nx;

                for (int k = start[column], end = k + count[column]; k < end; k++) {
                    if (alive != null && !alive[k]) {
                        continue;
                    }

                    int bottom = Math.max(floor[i], floor[k]);
                    int top = Math.min(ceiling[i], ceiling[k]);

                    if (top - bottom >= tall && Math.abs(floor[k] - floor[i]) <= climb) {
                        link[i * 4 + dir] = k;
                        break;
                    }
                }
            }
        }
    }

    private void erode() {
        int reach = (int) Math.ceil(c.agentRadius / c.cellSize) * 2;
        int[] far = new int[spans];

        for (int i = 0; i < spans; i++) {
            boolean border = false;

            for (int dir = 0; dir < 4; dir++) {
                border |= link[i * 4 + dir] < 0;
            }
            far[i] = border ? 0 : 255;
        }

        for (int i = 0; i < spans; i++) {
            far[i] = relax(far, i, 0, 3);
            far[i] = relax(far, i, 3, 2);
        }
        for (int i = spans - 1; i >= 0; i--) {
            far[i] = relax(far, i, 2, 1);
            far[i] = relax(far, i, 1, 0);
        }

        boolean[] alive = new boolean[spans];

        for (int i = 0; i < spans; i++) {
            alive[i] = far[i] >= reach;
        }
        connect(alive);

        owner = new int[spans];
        Arrays.fill(owner, -1);

        for (int i = 0; i < spans; i++) {
            if (!alive[i]) {
                owner[i] = -2;
            }
        }
    }

    private int relax(int[] far, int i, int dir, int turn) {
        int best = far[i];
        int side = link[i * 4 + dir];

        if (side >= 0) {
            best = Math.min(best, far[side] + 2);
            int corner = link[side * 4 + turn];

            if (corner >= 0) {
                best = Math.min(best, far[corner] + 3);
            }
        }
        return best;
    }
}
