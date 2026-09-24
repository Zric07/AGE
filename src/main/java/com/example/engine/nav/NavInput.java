package com.example.engine.nav;

import java.util.Arrays;

import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;
import com.example.engine.terrain.Heightmap;

public final class NavInput {
    private static final int[] BOX = {
            0, 2, 1, 0, 3, 2,
            4, 5, 6, 4, 6, 7,
            0, 1, 5, 0, 5, 4,
            2, 3, 7, 2, 7, 6,
            1, 2, 6, 1, 6, 5,
            0, 4, 7, 0, 7, 3
    };

    private float[] corners = new float[9 * 256];
    private int[] solid = new int[256];
    private int count;
    private int solids;
    private int current = -1;

    public int triangles() {
        return count;
    }

    public float[] corners() {
        return corners;
    }

    int solid(int triangle) {
        return solid[triangle];
    }

    public void clear() {
        count = 0;
        solids = 0;
    }

    public NavInput beginSolid() {
        current = solids++;
        return this;
    }

    public NavInput endSolid() {
        current = -1;
        return this;
    }

    public NavInput triangle(float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz) {
        if ((count + 1) * 9 > corners.length) {
            corners = Arrays.copyOf(corners, corners.length * 2);
            solid = Arrays.copyOf(solid, solid.length * 2);
        }

        solid[count] = current;

        int o = count * 9;

        corners[o] = ax;
        corners[o + 1] = ay;
        corners[o + 2] = az;
        corners[o + 3] = bx;
        corners[o + 4] = by;
        corners[o + 5] = bz;
        corners[o + 6] = cx;
        corners[o + 7] = cy;
        corners[o + 8] = cz;
        count++;
        return this;
    }

    public NavInput mesh(float[] triangles) {
        for (int o = 0; o + 8 < triangles.length; o += 9) {
            triangle(triangles[o], triangles[o + 1], triangles[o + 2],
                    triangles[o + 3], triangles[o + 4], triangles[o + 5],
                    triangles[o + 6], triangles[o + 7], triangles[o + 8]);
        }
        return this;
    }

    public NavInput box(Vertex centre, Vertex half, Rotation turn) {
        float[] point = new float[24];
        int outer = current;

        if (outer < 0) {
            beginSolid();
        }

        for (int i = 0; i < 8; i++) {
            float x = (i == 1 || i == 2 || i == 5 || i == 6) ? half.x : -half.x;
            float y = i >= 4 ? half.y : -half.y;
            float z = (i == 2 || i == 3 || i == 6 || i == 7) ? half.z : -half.z;
            Vertex p = turn == null ? new Vertex(x, y, z) : turn.rotate(new Vertex(x, y, z));

            point[i * 3] = centre.x + p.x;
            point[i * 3 + 1] = centre.y + p.y;
            point[i * 3 + 2] = centre.z + p.z;
        }

        for (int t = 0; t < BOX.length; t += 3) {
            int a = BOX[t] * 3;
            int b = BOX[t + 1] * 3;
            int c = BOX[t + 2] * 3;

            triangle(point[a], point[a + 1], point[a + 2], point[b], point[b + 1], point[b + 2],
                    point[c], point[c + 1], point[c + 2]);
        }

        if (outer < 0) {
            endSolid();
        }
        return this;
    }

    public NavInput sphere(Vertex centre, float radius) {
        float side = radius * 0.8f;
        return box(centre, new Vertex(side, radius, side), null);
    }

    public NavInput capsule(Vertex centre, float radius, float halfHeight, Rotation turn) {
        return box(centre, new Vertex(radius, halfHeight + radius, radius), turn);
    }

    public NavInput terrain(Heightmap map, NavConfig area) {
        float step = map.spacing;
        int fromX = Math.max(0, (int) Math.floor((area.minX - map.originX) / step));
        int fromZ = Math.max(0, (int) Math.floor((area.minZ - map.originZ) / step));
        int toX = Math.min(map.size - 1, (int) Math.ceil((area.maxX - map.originX) / step));
        int toZ = Math.min(map.size - 1, (int) Math.ceil((area.maxZ - map.originZ) / step));

        for (int j = fromZ; j < toZ; j++) {
            for (int i = fromX; i < toX; i++) {
                float x0 = map.originX + i * step;
                float z0 = map.originZ + j * step;
                float x1 = x0 + step;
                float z1 = z0 + step;
                float h00 = map.sample(i, j);
                float h10 = map.sample(i + 1, j);
                float h01 = map.sample(i, j + 1);
                float h11 = map.sample(i + 1, j + 1);

                triangle(x0, h00, z0, x0, h01, z1, x1, h11, z1);
                triangle(x0, h00, z0, x1, h11, z1, x1, h10, z0);
            }
        }
        return this;
    }

    public float[] bounds() {
        float[] box = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE,
                -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };

        for (int i = 0; i < count * 9; i += 3) {
            for (int k = 0; k < 3; k++) {
                box[k] = Math.min(box[k], corners[i + k]);
                box[k + 3] = Math.max(box[k + 3], corners[i + k]);
            }
        }
        return box;
    }
}
