package com.example.engine.nav;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;

public final class NavMesh {
    private static final int[] DX = NavBuilder.DX;
    private static final int[] DZ = NavBuilder.DZ;

    public int searchLimit = 8192;
    public float bakeTime;

    private final float minX;
    private final float minY;
    private final float minZ;
    private final float cs;
    private final float ch;
    private final float climb;
    private final int w;
    private final int d;

    private final int[] start;
    private final int[] count;
    private final int[] floor;
    private final int[] link;
    private final int[] owner;

    private int polys;
    private int[] x0 = new int[256];
    private int[] z0 = new int[256];
    private int[] x1 = new int[256];
    private int[] z1 = new int[256];
    private int[] island;
    private int islands;
    private float[] areaSum;

    private int[] linkFirst;
    private int[] linkCount;
    private int[] linkTo = new int[1024];
    private float[] linkPoint = new float[1024 * 6];
    private int links;

    private int generation;
    private int[] seen;
    private int[] closed;
    private float[] cost;
    private float[] total;
    private int[] parent;
    private int[] via;
    private float[] at;
    private int[] heapNode = new int[256];
    private float[] heapKey = new float[256];
    private int heapSize;
    private float[] portals = new float[64 * 6];

    NavMesh(NavConfig config, NavBuilder built) {
        this.minX = config.minX;
        this.minY = config.minY;
        this.minZ = config.minZ;
        this.cs = config.cellSize;
        this.ch = config.cellHeight;
        this.climb = config.climb;
        this.w = built.width();
        this.d = built.depth();
        this.start = built.start;
        this.count = built.count;
        this.floor = built.floor;
        this.link = built.link;
        this.owner = built.owner;

        rectangles(built.spanX, built.spanZ, Math.max(config.largest, 1));
        portals();
        findIslands();
        areas();

        seen = new int[polys];
        closed = new int[polys];
        cost = new float[polys];
        total = new float[polys];
        parent = new int[polys];
        via = new int[polys];
        at = new float[polys * 3];
    }

    public static NavMesh bake(NavInput input, NavConfig config) {
        return NavBuilder.build(input, config);
    }

    public int polygons() {
        return polys;
    }

    public int connections() {
        return links;
    }

    public int islands() {
        return islands;
    }

    public float area() {
        return polys == 0 ? 0.0f : areaSum[polys - 1];
    }

    public String report() {
        return String.format(Locale.ROOT, "Navigationsnetz: %d Flaechen, %d Uebergaenge, %d Inseln, %.0f m2, gebaut in %.1f ms",
                polys, links / 2, islands, area(), bakeTime);
    }

    public boolean onMesh(Vertex point) {
        return locate(point.x, point.y, point.z) >= 0;
    }

    public Vertex nearest(Vertex point, float range) {
        int span = nearestSpan(point.x, point.y, point.z, range);
        return span < 0 ? null : inside(span, point.x, point.z);
    }

    public float height(float x, float z, float near) {
        int span = locate(x, near, z);
        return span < 0 ? Float.NaN : floorY(span);
    }

    public boolean reachable(Vertex from, Vertex to) {
        int a = nearestSpan(from.x, from.y, from.z, 2.0f);
        int b = nearestSpan(to.x, to.y, to.z, 2.0f);
        return a >= 0 && b >= 0 && island[owner[a]] == island[owner[b]];
    }

    public List<Vertex> find(Vertex from, Vertex to) {
        List<Vertex> path = new ArrayList<>();
        find(from, to, path);
        return path;
    }

    public boolean find(Vertex from, Vertex to, List<Vertex> path) {
        path.clear();

        int s = nearestSpan(from.x, from.y, from.z, 3.0f);
        int e = nearestSpan(to.x, to.y, to.z, 3.0f);

        if (s < 0 || e < 0) {
            return false;
        }

        Vertex a = inside(s, from.x, from.z);
        Vertex b = inside(e, to.x, to.z);
        int first = owner[s];
        int goal = owner[e];

        if (first == goal) {
            path.add(a);
            path.add(b);
            return true;
        }

        int reached = search(first, goal, a, b);
        boolean complete = reached == goal;

        if (!complete) {
            b = closestIn(reached, b);
        }

        pull(first, reached, a, b, path);
        return complete;
    }

    public float trace(Vertex from, Vertex to) {
        int s = locate(from.x, from.y, from.z);

        if (s < 0) {
            return 0.0f;
        }

        float dx = to.x - from.x;
        float dz = to.z - from.z;
        int cx = cellX(from.x);
        int cz = cellZ(from.z);
        int tx = cellX(to.x);
        int tz = cellZ(to.z);
        int stepX = dx > 0.0f ? 1 : -1;
        int stepZ = dz > 0.0f ? 1 : -1;
        float nextX = Math.abs(dx) < 1e-9f ? Float.MAX_VALUE
                : ((minX + (cx + (stepX > 0 ? 1 : 0)) * cs) - from.x) / dx;
        float nextZ = Math.abs(dz) < 1e-9f ? Float.MAX_VALUE
                : ((minZ + (cz + (stepZ > 0 ? 1 : 0)) * cs) - from.z) / dz;
        float deltaX = Math.abs(dx) < 1e-9f ? Float.MAX_VALUE : cs / Math.abs(dx);
        float deltaZ = Math.abs(dz) < 1e-9f ? Float.MAX_VALUE : cs / Math.abs(dz);

        while (cx != tx || cz != tz) {
            int dir;
            float t;

            if (nextX < nextZ) {
                dir = stepX > 0 ? 2 : 0;
                t = nextX;
                nextX += deltaX;
                cx += stepX;
            } else {
                dir = stepZ > 0 ? 1 : 3;
                t = nextZ;
                nextZ += deltaZ;
                cz += stepZ;
            }

            if (t > 1.0f) {
                return 1.0f;
            }

            int n = link[s * 4 + dir];

            if (n < 0) {
                return Math.max(t, 0.0f);
            }
            s = n;
        }
        return 1.0f;
    }

    public boolean clear(Vertex from, Vertex to) {
        return trace(from, to) >= 1.0f;
    }

    public Vertex random(Random random) {
        if (polys == 0) {
            return null;
        }

        float pick = random.nextFloat() * area();
        int p = Arrays.binarySearch(areaSum, 0, polys, pick);
        p = Math.min(p < 0 ? -p - 1 : p, polys - 1);

        int cx = x0[p] + random.nextInt(x1[p] - x0[p] + 1);
        int cz = z0[p] + random.nextInt(z1[p] - z0[p] + 1);
        int span = spanOf(cx, cz, p);
        float x = minX + (cx + random.nextFloat()) * cs;
        float z = minZ + (cz + random.nextFloat()) * cs;

        return new Vertex(x, floorY(span), z);
    }

    public Vertex random(Vertex around, float radius, Random random) {
        int s = nearestSpan(around.x, around.y, around.z, 2.0f);

        for (int attempt = 0; attempt < 24 && s >= 0; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            float r = radius * (float) Math.sqrt(random.nextDouble());
            Vertex wanted = new Vertex(around.x + (float) Math.cos(angle) * r, around.y,
                    around.z + (float) Math.sin(angle) * r);
            int e = locate(wanted.x, around.y, wanted.z);

            if (e >= 0 && island[owner[e]] == island[owner[s]]) {
                return inside(e, wanted.x, wanted.z);
            }
        }
        return s < 0 ? null : inside(s, around.x, around.z);
    }

    public Mesh mesh(float lift) {
        float[] plain = new float[polys * 4 * 8];
        int[] indices = new int[polys * 6];
        float inset = Math.min(cs * 0.15f, 0.04f);

        for (int p = 0; p < polys; p++) {
            int[][] corner = { { x0[p], z0[p] }, { x0[p], z1[p] }, { x1[p], z1[p] }, { x1[p], z0[p] } };
            float[][] edge = {
                    { minX + x0[p] * cs + inset, minZ + z0[p] * cs + inset },
                    { minX + x0[p] * cs + inset, minZ + (z1[p] + 1) * cs - inset },
                    { minX + (x1[p] + 1) * cs - inset, minZ + (z1[p] + 1) * cs - inset },
                    { minX + (x1[p] + 1) * cs - inset, minZ + z0[p] * cs + inset } };

            for (int k = 0; k < 4; k++) {
                int o = (p * 4 + k) * 8;
                plain[o] = edge[k][0];
                plain[o + 1] = floorY(spanOf(corner[k][0], corner[k][1], p)) + lift;
                plain[o + 2] = edge[k][1];
                plain[o + 4] = 1.0f;
                plain[o + 6] = k == 2 || k == 3 ? 1.0f : 0.0f;
                plain[o + 7] = k == 1 || k == 2 ? 1.0f : 0.0f;
            }

            int v = p * 4;
            int o = p * 6;
            indices[o] = v;
            indices[o + 1] = v + 1;
            indices[o + 2] = v + 2;
            indices[o + 3] = v;
            indices[o + 4] = v + 2;
            indices[o + 5] = v + 3;
        }
        return Mesh.build(plain, indices, false);
    }

    int cellX(float x) {
        return (int) Math.floor((x - minX) / cs);
    }

    int cellZ(float z) {
        return (int) Math.floor((z - minZ) / cs);
    }

    float floorY(int span) {
        return minY + floor[span] * ch;
    }

    int locate(float x, float y, float z) {
        int cx = cellX(x);
        int cz = cellZ(z);

        if (cx < 0 || cz < 0 || cx >= w || cz >= d) {
            return -1;
        }

        int column = cz * w + cx;
        int best = -1;
        float bestCost = 3.0f;

        for (int k = start[column], end = k + count[column]; k < end; k++) {
            if (owner[k] < 0) {
                continue;
            }

            float dy = floorY(k) - y;
            float score = dy > climb ? dy * 3.0f : Math.abs(dy);

            if (score < bestCost) {
                bestCost = score;
                best = k;
            }
        }
        return best;
    }

    int nearestSpan(float x, float y, float z, float range) {
        int found = locate(x, y, z);

        if (found >= 0) {
            return found;
        }

        int cx = cellX(x);
        int cz = cellZ(z);
        int rings = (int) Math.ceil(range / cs);
        float bestScore = Float.MAX_VALUE;

        for (int r = 1; r <= rings; r++) {
            for (int j = -r; j <= r; j++) {
                for (int i = -r; i <= r; i++) {
                    if (Math.abs(i) != r && Math.abs(j) != r) {
                        continue;
                    }

                    int nx = cx + i;
                    int nz = cz + j;

                    if (nx < 0 || nz < 0 || nx >= w || nz >= d) {
                        continue;
                    }

                    int column = nz * w + nx;
                    float px = Math.max(minX + nx * cs, Math.min(x, minX + (nx + 1) * cs)) - x;
                    float pz = Math.max(minZ + nz * cs, Math.min(z, minZ + (nz + 1) * cs)) - z;

                    for (int k = start[column], end = k + count[column]; k < end; k++) {
                        if (owner[k] < 0) {
                            continue;
                        }

                        float dy = floorY(k) - y;

                        if (dy > 3.0f || dy < -3.0f) {
                            continue;
                        }

                        float score = px * px + pz * pz + dy * dy * 4.0f;

                        if (score < bestScore) {
                            bestScore = score;
                            found = k;
                        }
                    }
                }
            }
            if (found >= 0 && bestScore <= (r * cs) * (r * cs)) {
                break;
            }
        }
        return found;
    }

    private Vertex inside(int span, float x, float z) {
        int column = columnOf(span);
        int cx = column % w;
        int cz = column / w;
        float margin = cs * 0.01f;
        float px = Math.max(minX + cx * cs + margin, Math.min(x, minX + (cx + 1) * cs - margin));
        float pz = Math.max(minZ + cz * cs + margin, Math.min(z, minZ + (cz + 1) * cs - margin));

        return new Vertex(px, floorY(span), pz);
    }

    private int columnOf(int span) {
        int lowest = 0;
        int highest = w * d - 1;

        while (lowest < highest) {
            int middle = (lowest + highest + 1) >>> 1;

            if (start[middle] <= span) {
                lowest = middle;
            } else {
                highest = middle - 1;
            }
        }
        while (count[lowest] == 0 || span >= start[lowest] + count[lowest]) {
            lowest--;
        }
        return lowest;
    }

    private Vertex closestIn(int p, Vertex point) {
        int cx = Math.max(x0[p], Math.min(cellX(point.x), x1[p]));
        int cz = Math.max(z0[p], Math.min(cellZ(point.z), z1[p]));
        return inside(spanOf(cx, cz, p), point.x, point.z);
    }

    private int spanOf(int cx, int cz, int p) {
        int column = cz * w + cx;

        for (int k = start[column], end = k + count[column]; k < end; k++) {
            if (owner[k] == p) {
                return k;
            }
        }
        return -1;
    }

    private void rectangles(int[] spanX, int[] spanZ, int largest) {
        for (int s = 0; s < owner.length; s++) {
            if (owner[s] != -1) {
                continue;
            }

            int width = 1;
            int cur = s;

            while (width < largest) {
                int n = link[cur * 4 + 2];

                if (n < 0 || owner[n] != -1) {
                    break;
                }
                cur = n;
                width++;
            }

            int height = 1;
            int rowStart = s;

            while (height < largest && fits(rowStart, width)) {
                rowStart = link[rowStart * 4 + 1];
                height++;
            }

            int p = claim(spanX[s], spanZ[s], spanX[s] + width - 1, spanZ[s] + height - 1);
            int row = s;

            for (int j = 0; j < height; j++) {
                int c = row;

                for (int i = 0; i < width; i++) {
                    owner[c] = p;
                    c = link[c * 4 + 2];
                }
                row = link[row * 4 + 1];
            }
        }
    }

    private boolean fits(int rowStart, int width) {
        int above = rowStart;
        int c = link[rowStart * 4 + 1];

        for (int i = 0; i < width; i++) {
            if (c < 0 || owner[c] != -1 || link[above * 4 + 1] != c) {
                return false;
            }
            if (i < width - 1) {
                above = link[above * 4 + 2];
                int n = link[c * 4 + 2];

                if (above < 0 || n < 0) {
                    return false;
                }
                c = n;
            }
        }
        return true;
    }

    private int claim(int ax, int az, int bx, int bz) {
        if (polys == x0.length) {
            int size = polys * 2;
            x0 = Arrays.copyOf(x0, size);
            z0 = Arrays.copyOf(z0, size);
            x1 = Arrays.copyOf(x1, size);
            z1 = Arrays.copyOf(z1, size);
        }
        x0[polys] = ax;
        z0[polys] = az;
        x1[polys] = bx;
        z1[polys] = bz;
        return polys++;
    }

    private void portals() {
        linkFirst = new int[polys];
        linkCount = new int[polys];

        for (int p = 0; p < polys; p++) {
            linkFirst[p] = links;

            for (int dir = 0; dir < 4; dir++) {
                side(p, dir);
            }
            linkCount[p] = links - linkFirst[p];
        }
    }

    private void side(int p, int dir) {
        boolean alongZ = dir == 0 || dir == 2;
        int from = alongZ ? z0[p] : x0[p];
        int to = alongZ ? z1[p] : x1[p];
        int fixed = dir == 0 ? x0[p] : dir == 2 ? x1[p] : dir == 1 ? z1[p] : z0[p];
        float line = alongZ
                ? minX + (dir == 2 ? fixed + 1 : fixed) * cs
                : minZ + (dir == 1 ? fixed + 1 : fixed) * cs;
        int runStart = from;
        int runOwner = -2;
        float runHeight = 0.0f;
        float lastHeight = 0.0f;

        for (int i = from; i <= to + 1; i++) {
            int q = -1;
            float height = 0.0f;

            if (i <= to) {
                int cx = alongZ ? fixed : i;
                int cz = alongZ ? i : fixed;
                int s = spanOf(cx, cz, p);
                int n = s < 0 ? -1 : link[s * 4 + dir];

                if (n >= 0 && owner[n] >= 0) {
                    q = owner[n];
                    height = (floorY(s) + floorY(n)) * 0.5f;
                }
            }

            if (q != runOwner || i > to) {
                if (runOwner >= 0) {
                    float a = (alongZ ? minZ : minX) + runStart * cs;
                    float b = (alongZ ? minZ : minX) + i * cs;
                    addLink(runOwner, dir, alongZ, line, a, runHeight, b, lastHeight);
                }
                runOwner = q;
                runStart = i;
                runHeight = height;
            }
            lastHeight = height;
        }
    }

    private void addLink(int to, int dir, boolean alongZ, float line, float a, float ya, float b, float yb) {
        if (links == linkTo.length) {
            linkTo = Arrays.copyOf(linkTo, links * 2);
            linkPoint = Arrays.copyOf(linkPoint, links * 12);
        }

        float ax = alongZ ? line : a;
        float az = alongZ ? a : line;
        float bx = alongZ ? line : b;
        float bz = alongZ ? b : line;
        float mx = (ax + bx) * 0.5f;
        float mz = (az + bz) * 0.5f;
        boolean aLeft = area2(0.0f, 0.0f, DX[dir], DZ[dir], ax - mx, az - mz) < 0.0f;
        int o = links * 6;

        linkTo[links] = to;
        linkPoint[o] = aLeft ? ax : bx;
        linkPoint[o + 1] = aLeft ? ya : yb;
        linkPoint[o + 2] = aLeft ? az : bz;
        linkPoint[o + 3] = aLeft ? bx : ax;
        linkPoint[o + 4] = aLeft ? yb : ya;
        linkPoint[o + 5] = aLeft ? bz : az;
        links++;
    }

    private void findIslands() {
        island = new int[polys];
        Arrays.fill(island, -1);
        int[] stack = new int[Math.max(polys, 1)];

        for (int p = 0; p < polys; p++) {
            if (island[p] >= 0) {
                continue;
            }

            int top = 0;
            stack[top++] = p;
            island[p] = islands;

            while (top > 0) {
                int q = stack[--top];

                for (int l = linkFirst[q], end = l + linkCount[q]; l < end; l++) {
                    int r = linkTo[l];

                    if (island[r] < 0) {
                        island[r] = islands;
                        stack[top++] = r;
                    }
                }
            }
            islands++;
        }
    }

    private void areas() {
        areaSum = new float[Math.max(polys, 1)];
        float sum = 0.0f;

        for (int p = 0; p < polys; p++) {
            sum += (x1[p] - x0[p] + 1) * (z1[p] - z0[p] + 1) * cs * cs;
            areaSum[p] = sum;
        }
    }

    private int search(int first, int goal, Vertex a, Vertex b) {
        generation++;
        heapSize = 0;

        seen[first] = generation;
        cost[first] = 0.0f;
        parent[first] = -1;
        via[first] = -1;
        at[first * 3] = a.x;
        at[first * 3 + 1] = a.y;
        at[first * 3 + 2] = a.z;
        total[first] = distance(a.x, a.y, a.z, b);
        push(first, total[first]);

        int best = first;
        float bestLeft = gap(first, b);
        int expanded = 0;

        while (heapSize > 0 && expanded < searchLimit) {
            float key = heapKey[0];
            int p = pop();

            if (closed[p] == generation || key > total[p] + 1e-4f) {
                continue;
            }
            closed[p] = generation;
            expanded++;

            if (p == goal) {
                return goal;
            }

            float left = gap(p, b);

            if (left < bestLeft) {
                bestLeft = left;
                best = p;
            }

            float px = at[p * 3];
            float py = at[p * 3 + 1];
            float pz = at[p * 3 + 2];

            for (int l = linkFirst[p], end = l + linkCount[p]; l < end; l++) {
                int q = linkTo[l];

                if (closed[q] == generation) {
                    continue;
                }

                int o = l * 6;
                float ex = linkPoint[o + 3] - linkPoint[o];
                float ez = linkPoint[o + 5] - linkPoint[o + 2];
                float length = ex * ex + ez * ez;
                float t = length < 1e-9f ? 0.0f
                        : Math.max(0.0f, Math.min(1.0f, ((px - linkPoint[o]) * ex + (pz - linkPoint[o + 2]) * ez) / length));
                float qx = linkPoint[o] + ex * t;
                float qy = linkPoint[o + 1] + (linkPoint[o + 4] - linkPoint[o + 1]) * t;
                float qz = linkPoint[o + 2] + ez * t;
                float step = (float) Math.sqrt((qx - px) * (qx - px) + (qy - py) * (qy - py) + (qz - pz) * (qz - pz));
                float g = cost[p] + step;

                if (seen[q] == generation && g >= cost[q]) {
                    continue;
                }

                seen[q] = generation;
                cost[q] = g;
                parent[q] = p;
                via[q] = l;
                at[q * 3] = qx;
                at[q * 3 + 1] = qy;
                at[q * 3 + 2] = qz;
                total[q] = g + distance(qx, qy, qz, b);
                push(q, total[q]);
            }
        }
        return best;
    }

    private float gap(int p, Vertex b) {
        float dx = Math.max(Math.max(minX + x0[p] * cs - b.x, b.x - (minX + (x1[p] + 1) * cs)), 0.0f);
        float dz = Math.max(Math.max(minZ + z0[p] * cs - b.z, b.z - (minZ + (z1[p] + 1) * cs)), 0.0f);
        float dy = at[p * 3 + 1] - b.y;
        return dx * dx + dz * dz + dy * dy;
    }

    private static float distance(float x, float y, float z, Vertex b) {
        float dx = b.x - x;
        float dy = b.y - y;
        float dz = b.z - z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private void push(int node, float key) {
        if (heapSize == heapNode.length) {
            heapNode = Arrays.copyOf(heapNode, heapSize * 2);
            heapKey = Arrays.copyOf(heapKey, heapSize * 2);
        }

        int i = heapSize++;

        while (i > 0) {
            int up = (i - 1) >> 1;

            if (heapKey[up] <= key) {
                break;
            }
            heapNode[i] = heapNode[up];
            heapKey[i] = heapKey[up];
            i = up;
        }
        heapNode[i] = node;
        heapKey[i] = key;
    }

    private int pop() {
        int top = heapNode[0];
        int lastNode = heapNode[--heapSize];
        float lastKey = heapKey[heapSize];
        int i = 0;

        while (true) {
            int child = i * 2 + 1;

            if (child >= heapSize) {
                break;
            }
            if (child + 1 < heapSize && heapKey[child + 1] < heapKey[child]) {
                child++;
            }
            if (heapKey[child] >= lastKey) {
                break;
            }
            heapNode[i] = heapNode[child];
            heapKey[i] = heapKey[child];
            i = child;
        }
        heapNode[i] = lastNode;
        heapKey[i] = lastKey;
        return top;
    }

    private void pull(int first, int last, Vertex a, Vertex b, List<Vertex> path) {
        int steps = 0;

        for (int p = last; p != first; p = parent[p]) {
            steps++;
        }

        int n = steps + 2;

        if (portals.length < n * 6) {
            portals = new float[n * 6 * 2];
        }

        portal(0, a.x, a.y, a.z, a.x, a.y, a.z);
        portal(n - 1, b.x, b.y, b.z, b.x, b.y, b.z);

        int i = steps;

        for (int p = last; p != first; p = parent[p]) {
            int o = via[p] * 6;
            portal(i--, linkPoint[o], linkPoint[o + 1], linkPoint[o + 2],
                    linkPoint[o + 3], linkPoint[o + 4], linkPoint[o + 5]);
        }

        funnel(n, path);
    }

    private void portal(int i, float lx, float ly, float lz, float rx, float ry, float rz) {
        int o = i * 6;
        portals[o] = lx;
        portals[o + 1] = ly;
        portals[o + 2] = lz;
        portals[o + 3] = rx;
        portals[o + 4] = ry;
        portals[o + 5] = rz;
    }

    private void funnel(int n, List<Vertex> path) {
        float[] q = portals;
        int apex = 0;
        int left = 0;
        int right = 0;
        float apexX = q[0], apexY = q[1], apexZ = q[2];
        float leftX = q[0], leftY = q[1], leftZ = q[2];
        float rightX = q[3], rightY = q[4], rightZ = q[5];

        path.add(new Vertex(apexX, apexY, apexZ));

        for (int i = 1; i < n; i++) {
            int o = i * 6;
            float lx = q[o], ly = q[o + 1], lz = q[o + 2];
            float rx = q[o + 3], ry = q[o + 4], rz = q[o + 5];

            if (area2(apexX, apexZ, rightX, rightZ, rx, rz) <= 0.0f) {
                if (same(apexX, apexZ, rightX, rightZ) || area2(apexX, apexZ, leftX, leftZ, rx, rz) > 0.0f) {
                    rightX = rx;
                    rightY = ry;
                    rightZ = rz;
                    right = i;
                } else {
                    add(path, leftX, leftY, leftZ);
                    apexX = leftX;
                    apexY = leftY;
                    apexZ = leftZ;
                    apex = left;
                    rightX = apexX;
                    rightY = apexY;
                    rightZ = apexZ;
                    right = apex;
                    i = apex;
                    continue;
                }
            }

            if (area2(apexX, apexZ, leftX, leftZ, lx, lz) >= 0.0f) {
                if (same(apexX, apexZ, leftX, leftZ) || area2(apexX, apexZ, rightX, rightZ, lx, lz) < 0.0f) {
                    leftX = lx;
                    leftY = ly;
                    leftZ = lz;
                    left = i;
                } else {
                    add(path, rightX, rightY, rightZ);
                    apexX = rightX;
                    apexY = rightY;
                    apexZ = rightZ;
                    apex = right;
                    leftX = apexX;
                    leftY = apexY;
                    leftZ = apexZ;
                    left = apex;
                    i = apex;
                }
            }
        }

        int o = (n - 1) * 6;
        add(path, q[o], q[o + 1], q[o + 2]);
    }

    private static void add(List<Vertex> path, float x, float y, float z) {
        Vertex last = path.get(path.size() - 1);

        if (Math.abs(last.x - x) > 1e-4f || Math.abs(last.z - z) > 1e-4f || Math.abs(last.y - y) > 1e-3f) {
            path.add(new Vertex(x, y, z));
        }
    }

    private static boolean same(float ax, float az, float bx, float bz) {
        return (ax - bx) * (ax - bx) + (az - bz) * (az - bz) < 1e-8f;
    }

    static float area2(float ax, float az, float bx, float bz, float cx, float cz) {
        return (cx - ax) * (bz - az) - (bx - ax) * (cz - az);
    }
}
