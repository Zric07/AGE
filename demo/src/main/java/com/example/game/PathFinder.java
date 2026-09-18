package com.example.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

import com.example.math.Vertex;

public class PathFinder {
    private static final int[] STEP_X = { 1, -1, 0, 0, 1, 1, -1, -1 };
    private static final int[] STEP_Z = { 0, 0, 1, -1, 1, -1, 1, -1 };

    public float cellSize = 1.0f;
    public float agentRadius = 0.4f;
    public int limit = 4000;

    private final int cells;
    private final float origin;
    private final boolean[] blocked;

    public PathFinder(float halfExtent, float cellSize) {
        this.cellSize = cellSize;
        this.cells = Math.max(1, Math.round(halfExtent * 2.0f / cellSize));
        this.origin = -halfExtent;
        this.blocked = new boolean[cells * cells];
    }

    public int size() {
        return cells;
    }

    public void bake(List<Collider> colliders, float height) {
        for (int z = 0; z < cells; z++) {
            for (int x = 0; x < cells; x++) {
                blocked[z * cells + x] = occupied(colliders, centre(x, z, height));
            }
        }
    }

    public boolean blocked(int x, int z) {
        return outside(x, z) || blocked[z * cells + x];
    }

    public int cellX(float world) {
        return (int) Math.floor((world - origin) / cellSize);
    }

    public int cellZ(float world) {
        return cellX(world);
    }

    public Vertex centre(int x, int z, float y) {
        return new Vertex(origin + (x + 0.5f) * cellSize, y, origin + (z + 0.5f) * cellSize);
    }

    public List<Vertex> find(Vertex from, Vertex to, float height) {
        int startX = cellX(from.x);
        int startZ = cellZ(from.z);
        int goalX = cellX(to.x);
        int goalZ = cellZ(to.z);

        List<Vertex> path = new ArrayList<>();

        if (outside(startX, startZ) || outside(goalX, goalZ) || blocked(goalX, goalZ)) {
            return path;
        }

        int total = cells * cells;
        float[] cost = new float[total];
        int[] cameFrom = new int[total];
        boolean[] closed = new boolean[total];

        java.util.Arrays.fill(cost, Float.MAX_VALUE);
        java.util.Arrays.fill(cameFrom, -1);

        int start = startZ * cells + startX;
        int goal = goalZ * cells + goalX;

        cost[start] = 0.0f;

        PriorityQueue<int[]> open = new PriorityQueue<>((a, b) -> Integer.compare(a[1], b[1]));
        open.add(new int[] { start, 0 });

        int visited = 0;

        while (!open.isEmpty() && visited++ < limit) {
            int at = open.poll()[0];

            if (at == goal) {
                return rebuild(cameFrom, goal, height);
            }
            if (closed[at]) {
                continue;
            }
            closed[at] = true;

            int x = at % cells;
            int z = at / cells;

            for (int i = 0; i < STEP_X.length; i++) {
                int nx = x + STEP_X[i];
                int nz = z + STEP_Z[i];

                if (blocked(nx, nz)) {
                    continue;
                }

                boolean diagonal = STEP_X[i] != 0 && STEP_Z[i] != 0;

                if (diagonal && (blocked(x + STEP_X[i], z) || blocked(x, z + STEP_Z[i]))) {
                    continue;
                }

                int next = nz * cells + nx;
                float stepCost = diagonal ? 1.41421f : 1.0f;
                float candidate = cost[at] + stepCost;

                if (candidate < cost[next]) {
                    cost[next] = candidate;
                    cameFrom[next] = at;

                    float guess = candidate + distance(nx, nz, goalX, goalZ);
                    open.add(new int[] { next, (int) (guess * 100.0f) });
                }
            }
        }

        return path;
    }

    private List<Vertex> rebuild(int[] cameFrom, int goal, float height) {
        List<Vertex> path = new ArrayList<>();

        for (int at = goal; at >= 0; at = cameFrom[at]) {
            path.add(centre(at % cells, at / cells, height));
        }

        Collections.reverse(path);
        return path;
    }

    private boolean occupied(List<Collider> colliders, Vertex point) {
        for (Collider collider : colliders) {
            if (!collider.solid) {
                continue;
            }

            Vertex closest = collider.closestPoint(point);

            if (point.subtract(closest).length() < agentRadius) {
                return true;
            }
        }
        return false;
    }

    private boolean outside(int x, int z) {
        return x < 0 || z < 0 || x >= cells || z >= cells;
    }

    private static float distance(int ax, int az, int bx, int bz) {
        int dx = Math.abs(ax - bx);
        int dz = Math.abs(az - bz);

        return Math.max(dx, dz) + 0.41421f * Math.min(dx, dz);
    }
}
