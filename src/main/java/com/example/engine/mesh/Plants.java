package com.example.engine.mesh;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.example.engine.math.Vertex;

public final class Plants {
    public static final float TREE_HEIGHT = 7.0f;

    private Plants() {
    }

    public static Mesh trunk(long seed) {
        Random random = new Random(seed);
        MeshBuffer b = new MeshBuffer();
        Vertex lean = new Vertex(random.nextFloat() - 0.5f, 0.0f, random.nextFloat() - 0.5f).mul(0.5f);

        tube(b, new Vertex(), new Vertex(0.0f, TREE_HEIGHT * 0.9f, 0.0f), lean, 0.26f, 0.07f, 10, 9, true);

        int branches = 6 + random.nextInt(3);

        for (int i = 0; i < branches; i++) {
            float angle = (i + random.nextFloat() * 0.6f) / branches * 6.2831853f;
            float at = 0.42f + 0.4f * (i + random.nextFloat()) / branches;
            float length = 2.6f - at * 1.4f + random.nextFloat() * 0.6f;
            Vertex start = new Vertex(lean.x * at, TREE_HEIGHT * 0.9f * at, lean.z * at);
            Vertex direction = new Vertex((float) Math.cos(angle), 0.55f + random.nextFloat() * 0.5f,
                    (float) Math.sin(angle)).normalize().mul(length);
            Vertex sag = new Vertex(0.0f, -0.25f, 0.0f);

            tube(b, start, direction, sag, 0.09f - at * 0.05f, 0.02f, 5, 3, false);
        }
        return b.mesh(false);
    }

    public static Mesh crown(long seed) {
        Random random = new Random(seed);
        MeshBuffer b = new MeshBuffer();
        Vertex centre = new Vertex(0.0f, TREE_HEIGHT * 0.72f, 0.0f);
        Vertex radii = new Vertex(2.7f, 2.3f, 2.7f);
        int cards = 46;

        for (int i = 0; i < cards; i++) {
            Vertex dir = randomDirection(random);
            float out = 0.5f + 0.5f * random.nextFloat();
            Vertex middle = centre.add(new Vertex(dir.x * radii.x, dir.y * radii.y, dir.z * radii.z).mul(out));
            float size = 1.7f + random.nextFloat() * 0.9f;

            Vertex facing = randomDirection(random);
            Vertex helper = Math.abs(facing.y) < 0.9f ? new Vertex(0.0f, 1.0f, 0.0f) : new Vertex(1.0f, 0.0f, 0.0f);
            Vertex across = facing.cross(helper).normalize().mul(size * 0.5f);
            Vertex up = facing.cross(across).normalize().mul(size * 0.5f);

            int first = -1;

            for (int k = 0; k < 4; k++) {
                float su = (k == 1 || k == 2) ? 1.0f : -1.0f;
                float sv = k >= 2 ? 1.0f : -1.0f;
                Vertex corner = middle.add(across.mul(su)).add(up.mul(sv));
                Vertex normal = corner.subtract(centre).normalize().mul(0.8f).add(facing.mul(0.2f)).normalize();
                int index = b.vertex(corner, normal, su * 0.5f + 0.5f, sv * 0.5f + 0.5f);

                if (k == 0) {
                    first = index;
                }
            }
            b.triangle(first, first + 1, first + 2);
            b.triangle(first, first + 2, first + 3);
        }
        return b.mesh(false);
    }

    public static Mesh rock(long seed) {
        Random random = new Random(seed);
        int stacks = 14;
        int slices = 20;
        int waves = 7;
        Vertex[] axis = new Vertex[waves];
        float[] frequency = new float[waves];
        float[] phase = new float[waves];

        for (int w = 0; w < waves; w++) {
            axis[w] = randomDirection(random);
            frequency[w] = 1.5f + w * 1.1f + random.nextFloat();
            phase[w] = random.nextFloat() * 6.2831853f;
        }

        Vertex squash = new Vertex(0.9f + random.nextFloat() * 0.3f, 0.55f + random.nextFloat() * 0.2f,
                0.8f + random.nextFloat() * 0.3f);
        MeshBuffer b = new MeshBuffer();

        for (int j = 0; j <= stacks; j++) {
            float theta = (float) Math.PI * j / stacks;

            for (int i = 0; i <= slices; i++) {
                float phi = 6.2831853f * (i % slices) / slices;
                Vertex d = new Vertex((float) (Math.sin(theta) * Math.cos(phi)), (float) Math.cos(theta),
                        (float) (Math.sin(theta) * Math.sin(phi)));
                float bump = 0.0f;

                for (int w = 0; w < waves; w++) {
                    float s = (float) Math.sin(d.dot(axis[w]) * frequency[w] + phase[w]);
                    bump += (1.0f - Math.abs(s)) / (1.0f + w * 0.7f);
                }

                float radius = 0.75f + bump * 0.12f;
                Vertex p = new Vertex(d.x * squash.x, d.y * squash.y, d.z * squash.z).mul(radius);
                b.vertex(p, d, (float) i / slices * 2.0f, (float) j / stacks);
            }
        }

        for (int j = 0; j < stacks; j++) {
            for (int i = 0; i < slices; i++) {
                int a = j * (slices + 1) + i;
                int c = a + slices + 1;
                b.triangle(a, a + 1, c + 1);
                b.triangle(a, c + 1, c);
            }
        }
        return b.mesh(true);
    }

    public static Mesh boulder(long seed) {
        Random random = new Random(seed * 31L + 5L);
        List<Vertex> points = new ArrayList<>();
        List<int[]> faces = new ArrayList<>();
        icosphere(points, faces, 4);

        Vertex squash = new Vertex(0.95f + random.nextFloat() * 0.3f, 0.6f + random.nextFloat() * 0.25f,
                0.8f + random.nextFloat() * 0.3f);
        int cuts = 7 + random.nextInt(5);
        Vertex[] planes = new Vertex[cuts];
        float[] depth = new float[cuts];

        for (int k = 0; k < cuts; k++) {
            Vertex d = randomDirection(random);
            planes[k] = new Vertex(d.x, d.y * 0.6f + 0.25f, d.z).normalize();
            depth[k] = 0.55f + random.nextFloat() * 0.3f;
        }

        float shift = random.nextFloat() * 50.0f;
        MeshBuffer b = new MeshBuffer();

        for (Vertex d : points) {
            float radius = 1.0f + 0.22f * (noise(d.mul(1.3f), shift) - 0.5f) + 0.08f * (noise(d.mul(3.1f), shift + 7.0f) - 0.5f)
                    + 0.03f * (noise(d.mul(7.3f), shift + 13.0f) - 0.5f);
            Vertex p = new Vertex(d.x * squash.x, d.y * squash.y, d.z * squash.z).mul(radius * 0.75f);

            for (int k = 0; k < cuts; k++) {
                float over = p.dot(planes[k]) - depth[k] * 0.75f;

                if (over > 0.0f) {
                    p = p.subtract(planes[k].mul(over * 0.92f));
                }
            }

            if (p.y < -0.3f) {
                p.y = -0.3f + (p.y + 0.3f) * 0.2f;
            }

            float u = (float) (Math.atan2(d.z, d.x) / (2.0 * Math.PI)) + 0.5f;
            float v = (float) (Math.acos(Math.max(-1.0f, Math.min(1.0f, d.y))) / Math.PI);
            b.vertex(p, d, u * 3.0f, v * 1.5f);
        }

        for (int[] f : faces) {
            b.triangle(f[0], f[1], f[2]);
        }
        return b.mesh(true);
    }

    private static void icosphere(List<Vertex> points, List<int[]> faces, int depth) {
        float t = (1.0f + (float) Math.sqrt(5.0)) / 2.0f;
        float[][] corners = { { -1, t, 0 }, { 1, t, 0 }, { -1, -t, 0 }, { 1, -t, 0 }, { 0, -1, t }, { 0, 1, t },
                { 0, -1, -t }, { 0, 1, -t }, { t, 0, -1 }, { t, 0, 1 }, { -t, 0, -1 }, { -t, 0, 1 } };
        int[][] start = { { 0, 11, 5 }, { 0, 5, 1 }, { 0, 1, 7 }, { 0, 7, 10 }, { 0, 10, 11 }, { 1, 5, 9 }, { 5, 11, 4 },
                { 11, 10, 2 }, { 10, 7, 6 }, { 7, 1, 8 }, { 3, 9, 4 }, { 3, 4, 2 }, { 3, 2, 6 }, { 3, 6, 8 }, { 3, 8, 9 },
                { 4, 9, 5 }, { 2, 4, 11 }, { 6, 2, 10 }, { 8, 6, 7 }, { 9, 8, 1 } };

        for (float[] c : corners) {
            points.add(new Vertex(c[0], c[1], c[2]).normalize());
        }
        for (int[] f : start) {
            faces.add(f);
        }

        for (int level = 0; level < depth; level++) {
            Map<Long, Integer> middle = new HashMap<>();
            List<int[]> next = new ArrayList<>();

            for (int[] f : faces) {
                int a = middle(points, middle, f[0], f[1]);
                int b = middle(points, middle, f[1], f[2]);
                int c = middle(points, middle, f[2], f[0]);
                next.add(new int[] { f[0], a, c });
                next.add(new int[] { f[1], b, a });
                next.add(new int[] { f[2], c, b });
                next.add(new int[] { a, b, c });
            }
            faces.clear();
            faces.addAll(next);
        }
    }

    private static int middle(List<Vertex> points, Map<Long, Integer> known, int a, int b) {
        long key = Math.min(a, b) * 1_000_000L + Math.max(a, b);
        Integer found = known.get(key);

        if (found != null) {
            return found;
        }

        Vertex m = points.get(a).add(points.get(b)).normalize();
        points.add(m);
        known.put(key, points.size() - 1);
        return points.size() - 1;
    }

    private static float noise(Vertex p, float shift) {
        float x = p.x + shift, y = p.y + shift * 0.7f, z = p.z + shift * 1.3f;
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        float fx = x - ix, fy = y - iy, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        float result = 0.0f;

        for (int k = 0; k < 8; k++) {
            int dx = k & 1, dy = (k >> 1) & 1, dz = (k >> 2) & 1;
            float w = (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy) * (dz == 1 ? fz : 1 - fz);
            result += w * hash(ix + dx, iy + dy, iz + dz);
        }
        return result;
    }

    private static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    private static void tube(MeshBuffer b, Vertex start, Vertex direction, Vertex bend, float r0, float r1,
                             int sides, int rings, boolean flare) {
        Vertex axis = direction.normalize();
        Vertex helper = Math.abs(axis.y) < 0.9f ? new Vertex(0.0f, 1.0f, 0.0f) : new Vertex(1.0f, 0.0f, 0.0f);
        Vertex u = axis.cross(helper).normalize();
        Vertex v = axis.cross(u).normalize();
        float length = direction.length();
        int base = b.vertices();

        for (int ring = 0; ring <= rings; ring++) {
            float t = (float) ring / rings;
            Vertex centre = start.add(direction.mul(t)).add(bend.mul(t * t));
            float radius = r0 + (r1 - r0) * t;

            if (flare) {
                radius *= 1.0f + 0.5f * (float) Math.exp(-t * 18.0f);
            }

            for (int side = 0; side <= sides; side++) {
                float angle = 6.2831853f * side / sides;
                Vertex normal = u.mul((float) Math.cos(angle)).add(v.mul((float) Math.sin(angle)));
                b.vertex(centre.add(normal.mul(radius)), normal, (float) side / sides * 2.0f, t * length / 1.5f);
            }
        }

        for (int ring = 0; ring < rings; ring++) {
            for (int side = 0; side < sides; side++) {
                int a = base + ring * (sides + 1) + side;
                int c = a + sides + 1;
                b.triangle(a, c + 1, c);
                b.triangle(a, a + 1, c + 1);
            }
        }
    }

    private static Vertex randomDirection(Random random) {
        float y = random.nextFloat() * 2.0f - 1.0f;
        float angle = random.nextFloat() * 6.2831853f;
        float ring = (float) Math.sqrt(1.0f - y * y);
        return new Vertex(ring * (float) Math.cos(angle), y, ring * (float) Math.sin(angle));
    }
}
