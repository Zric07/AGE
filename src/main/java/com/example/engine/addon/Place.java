package com.example.engine.addon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.world.World;

public final class Place {
    public static final int X = 0;
    public static final int Y = 1;
    public static final int Z = 2;
    public static final int NX = 3;
    public static final int NY = 4;
    public static final int NZ = 5;
    private static final int RECORD = 13;

    public final World world;
    public final List<Node> parts;
    public final Vertex position;
    public final String name;
    private final Function<String, Mesh> meshes;
    private final Function<String, Material> materials;
    private final BiFunction<String, Supplier<Mesh>, Mesh> shapes;
    private final Map<Node, float[]> seen = new HashMap<>();

    public Place(World world, List<Node> parts, Vertex position, String name, Function<String, Mesh> meshes,
                 Function<String, Material> materials, BiFunction<String, Supplier<Mesh>, Mesh> shapes) {
        this.world = world;
        this.parts = parts;
        this.position = position;
        this.name = name;
        this.meshes = meshes;
        this.materials = materials;
        this.shapes = shapes;
    }

    public Mesh mesh(String wanted) {
        return meshes.apply(wanted);
    }

    public Material material(String wanted) {
        return materials.apply(wanted);
    }

    public Mesh shape(String key, Supplier<Mesh> maker) {
        return shapes.apply(key, maker);
    }

    public Matrix model() {
        return parts.isEmpty() ? Matrix.translate(position.x, position.y, position.z) : parts.get(0).model();
    }

    public float area(float steepest) {
        float lowest = lowest(steepest);
        float total = 0.0f;

        for (Node node : parts) {
            float[] t = triangles(node);

            for (int i = 0; i < t.length; i += RECORD) {
                if (t[i + 10] >= lowest) {
                    total += t[i + 12];
                }
            }
        }
        return total;
    }

    public List<float[]> surface(int count, long seed, float steepest) {
        List<float[]> points = new ArrayList<>();
        float lowest = lowest(steepest);
        List<float[]> tables = new ArrayList<>();
        List<Integer> offsets = new ArrayList<>();
        List<Float> sums = new ArrayList<>();
        float total = 0.0f;

        for (Node node : parts) {
            float[] t = triangles(node);

            for (int i = 0; i < t.length; i += RECORD) {
                if (t[i + 10] >= lowest && t[i + 12] > 0.0f) {
                    total += t[i + 12];
                    tables.add(t);
                    offsets.add(i);
                    sums.add(total);
                }
            }
        }

        if (sums.isEmpty() || count <= 0) {
            return points;
        }

        Random random = new Random(seed * 7919L + 17L);

        for (int k = 0; k < count; k++) {
            float pick = random.nextFloat() * total;
            int low = 0;
            int high = sums.size() - 1;

            while (low < high) {
                int middle = (low + high) >>> 1;

                if (sums.get(middle) < pick) {
                    low = middle + 1;
                } else {
                    high = middle;
                }
            }

            float[] t = tables.get(low);
            int o = offsets.get(low);
            float u = random.nextFloat();
            float v = random.nextFloat();

            if (u + v > 1.0f) {
                u = 1.0f - u;
                v = 1.0f - v;
            }

            float[] p = new float[6];

            for (int d = 0; d < 3; d++) {
                p[d] = t[o + d] + (t[o + 3 + d] - t[o + d]) * u + (t[o + 6 + d] - t[o + d]) * v;
                p[3 + d] = t[o + 9 + d];
            }
            points.add(p);
        }
        return points;
    }

    private static float lowest(float steepest) {
        return (float) Math.cos(Math.toRadians(Math.min(Math.max(steepest, 0.0f), 180.0f))) - 1e-4f;
    }

    private float[] triangles(Node node) {
        return seen.computeIfAbsent(node, Place::build);
    }

    private static float[] build(Node node) {
        Mesh mesh = node.mesh;

        if (mesh == null) {
            return new float[0];
        }

        float[] m = node.model().m;
        float[] v = mesh.verts;
        int[] index = mesh.indices;
        float[] out = new float[index.length / 3 * RECORD];
        int w = 0;

        for (int i = 0; i + 2 < index.length; i += 3) {
            for (int k = 0; k < 3; k++) {
                int s = index[i + k] * Mesh.STRIDE;
                float x = v[s], y = v[s + 1], z = v[s + 2];
                out[w + k * 3] = m[0] * x + m[4] * y + m[8] * z + m[12];
                out[w + k * 3 + 1] = m[1] * x + m[5] * y + m[9] * z + m[13];
                out[w + k * 3 + 2] = m[2] * x + m[6] * y + m[10] * z + m[14];
            }

            float x1 = out[w + 3] - out[w], y1 = out[w + 4] - out[w + 1], z1 = out[w + 5] - out[w + 2];
            float x2 = out[w + 6] - out[w], y2 = out[w + 7] - out[w + 1], z2 = out[w + 8] - out[w + 2];
            float nx = y1 * z2 - z1 * y2, ny = z1 * x2 - x1 * z2, nz = x1 * y2 - y1 * x2;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

            if (length < 1e-12f) {
                continue;
            }

            float sx = 0.0f, sy = 0.0f, sz = 0.0f;

            for (int k = 0; k < 3; k++) {
                int s = index[i + k] * Mesh.STRIDE + 3;
                sx += m[0] * v[s] + m[4] * v[s + 1] + m[8] * v[s + 2];
                sy += m[1] * v[s] + m[5] * v[s + 1] + m[9] * v[s + 2];
                sz += m[2] * v[s] + m[6] * v[s + 1] + m[10] * v[s + 2];
            }
            if (nx * sx + ny * sy + nz * sz < 0.0f) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }

            out[w + 9] = nx / length;
            out[w + 10] = ny / length;
            out[w + 11] = nz / length;
            out[w + 12] = length * 0.5f;
            w += RECORD;
        }
        return java.util.Arrays.copyOf(out, w);
    }
}
