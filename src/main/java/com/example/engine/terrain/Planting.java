package com.example.engine.terrain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

public final class Planting {
    public static final int X = 0;
    public static final int Y = 1;
    public static final int Z = 2;
    public static final int YAW = 3;
    public static final int SIZE = 4;

    private final Terrain terrain;
    private final List<Water> waters;
    private float x1 = -100.0f;
    private float z1 = -100.0f;
    private float x2 = 100.0f;
    private float z2 = 100.0f;
    private int layer = -1;
    private float steepest = 35.0f;
    private float spacing = 0.0f;
    private float small = 1.0f;
    private float big = 1.0f;
    private float sink = 0.1f;

    public Planting(Terrain terrain, List<Water> waters) {
        this.terrain = terrain;
        this.waters = waters;
    }

    public Planting area(float x1, float z1, float x2, float z2) {
        this.x1 = Math.min(x1, x2);
        this.z1 = Math.min(z1, z2);
        this.x2 = Math.max(x1, x2);
        this.z2 = Math.max(z1, z2);
        return this;
    }

    public Planting on(int layer) {
        this.layer = layer;
        return this;
    }

    public Planting steepest(float degrees) {
        steepest = degrees;
        return this;
    }

    public Planting spacing(float meters) {
        spacing = Math.max(meters, 0.0f);
        return this;
    }

    public Planting size(float small, float big) {
        this.small = small;
        this.big = Math.max(small, big);
        return this;
    }

    public Planting sink(float meters) {
        sink = meters;
        return this;
    }

    public List<float[]> spots(int count, long seed) {
        Random random = new Random(seed);
        List<float[]> spots = new ArrayList<>();
        Map<Long, List<float[]>> near = new HashMap<>();
        int tries = count * 30;

        for (int attempt = 0; attempt < tries && spots.size() < count; attempt++) {
            float x = x1 + (x2 - x1) * random.nextFloat();
            float z = z1 + (z2 - z1) * random.nextFloat();
            float keep = random.nextFloat();
            float yaw = random.nextFloat() * 360.0f;
            float size = small + (big - small) * random.nextFloat();

            if (layer >= 0 && keep > smooth(0.3f, 0.8f, terrain.weight(layer, x, z))) {
                continue;
            }
            if (terrain.slope(x, z) > steepest) {
                continue;
            }

            float y = terrain.height(x, z);

            if (wet(x, y, z) || crowded(near, x, z)) {
                continue;
            }

            float[] spot = { x, y - sink * size, z, yaw, size };
            spots.add(spot);

            if (spacing > 0.0f) {
                near.computeIfAbsent(key(x, z), k -> new ArrayList<>()).add(spot);
            }
        }
        return spots;
    }

    public static Node place(Scene scene, float[] spot, Mesh mesh, Material material) {
        return scene.add(mesh, material).position(spot[X], spot[Y], spot[Z]).rotation(0.0f, spot[YAW], 0.0f)
                .scale(spot[SIZE]);
    }

    private boolean wet(float x, float y, float z) {
        for (Water water : waters) {
            if (water.covers(x, z) && y < water.height + 0.2f) {
                return true;
            }
        }
        return false;
    }

    private boolean crowded(Map<Long, List<float[]>> near, float x, float z) {
        if (spacing <= 0.0f) {
            return false;
        }

        int cx = (int) Math.floor(x / spacing);
        int cz = (int) Math.floor(z / spacing);

        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                List<float[]> list = near.get(pack(cx + dx, cz + dz));

                if (list == null) {
                    continue;
                }

                for (float[] other : list) {
                    float ox = other[X] - x;
                    float oz = other[Z] - z;

                    if (ox * ox + oz * oz < spacing * spacing) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private long key(float x, float z) {
        return pack((int) Math.floor(x / spacing), (int) Math.floor(z / spacing));
    }

    private static long pack(int x, int z) {
        return (long) x << 32 | (z & 0xffffffffL);
    }

    private static float smooth(float edge0, float edge1, float x) {
        float t = Math.min(Math.max((x - edge0) / (edge1 - edge0), 0.0f), 1.0f);
        return t * t * (3 - 2 * t);
    }
}
