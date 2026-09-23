package com.example.engine.mesh;

import java.util.Arrays;
import java.util.Random;

import com.example.engine.math.Vertex;

public final class Plants {
    public static final float TREE_HEIGHT = 7.0f;

    private Plants() {
    }

    private static final class Builder {
        float[] data = new float[4096];
        int[] indices = new int[4096];
        int floats;
        int count;

        int vertex(Vertex p, Vertex n, float u, float v) {
            if (floats + 8 > data.length) {
                data = Arrays.copyOf(data, data.length * 2);
            }
            data[floats++] = p.x;
            data[floats++] = p.y;
            data[floats++] = p.z;
            data[floats++] = n.x;
            data[floats++] = n.y;
            data[floats++] = n.z;
            data[floats++] = u;
            data[floats++] = v;
            return floats / 8 - 1;
        }

        void triangle(int a, int b, int c) {
            if (count + 3 > indices.length) {
                indices = Arrays.copyOf(indices, indices.length * 2);
            }
            indices[count++] = a;
            indices[count++] = b;
            indices[count++] = c;
        }

        Mesh mesh(boolean smooth) {
            return Mesh.build(Arrays.copyOf(data, floats), Arrays.copyOf(indices, count), smooth);
        }
    }

    public static Mesh trunk(long seed) {
        Random random = new Random(seed);
        Builder b = new Builder();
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
        Builder b = new Builder();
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
        Builder b = new Builder();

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

    private static void tube(Builder b, Vertex start, Vertex direction, Vertex bend, float r0, float r1,
                             int sides, int rings, boolean flare) {
        Vertex axis = direction.normalize();
        Vertex helper = Math.abs(axis.y) < 0.9f ? new Vertex(0.0f, 1.0f, 0.0f) : new Vertex(1.0f, 0.0f, 0.0f);
        Vertex u = axis.cross(helper).normalize();
        Vertex v = axis.cross(u).normalize();
        float length = direction.length();
        int base = b.floats / 8;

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
