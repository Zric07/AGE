package com.example.engine.addon;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.mesh.Plants;
import com.example.engine.mesh.Trees;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;

public final class Scatter implements Addon {
    public static final int MOST = 8000;
    private static final int BLADES = 7;
    private static final int STEMS = 3;

    public static final AddonType TYPE = new AddonType("streuen", Scatter::make,
            Setting.choice("art", "gras", "gras", "blumen", "steine", "buesche", "eigene"),
            Setting.number("dichte", 0.05f, 300.0f, 30.0f),
            Setting.number("groesse", 0.05f, 4.0f, 0.35f),
            Setting.number("zufall", 0.0f, 1.0f, 0.35f),
            Setting.number("neigung", 0.0f, 90.0f, 35.0f),
            Setting.color("farbe", 0.30f, 0.46f, 0.16f),
            Setting.number("wind", 0.0f, 1.0f, 0.5f),
            Setting.whole("samen", 1, 999, 1),
            Setting.mesh("form"),
            Setting.material("material"));

    private static final java.util.Map<String, String[]> PRESETS = java.util.Map.of(
            "gras", new String[] { "dichte=80", "groesse=0.35", "farbe=0.3,0.46,0.16" },
            "blumen", new String[] { "dichte=4", "groesse=0.3", "farbe=0.85,0.25,0.35" },
            "steine", new String[] { "dichte=0.6", "groesse=0.35", "neigung=60", "farbe=0.46,0.44,0.41", "wind=0" },
            "buesche", new String[] { "dichte=0.15", "groesse=1.2", "farbe=0.22,0.36,0.13", "wind=0.3" },
            "eigene", new String[] { "dichte=1", "groesse=1", "wind=0" });

    static {
        TYPE.presets((setting, current) -> {
            String[] preset = PRESETS.get(current.text("art"));

            if (preset == null) {
                return null;
            }
            for (String pair : preset) {
                if (pair.startsWith(setting + "=")) {
                    return pair.substring(setting.length() + 1);
                }
            }
            return null;
        });
    }

    private final List<Node> nodes;

    private Scatter(List<Node> nodes) {
        this.nodes = nodes;
    }

    public List<Node> nodes() {
        return nodes;
    }

    public static Scatter make(Place place, Values values) {
        List<Node> made = new ArrayList<>();

        if (!values.enabled() || place.parts.isEmpty()) {
            return new Scatter(made);
        }

        String kind = values.choice("art");
        float density = Math.max(values.number("dichte"), 0.0f);
        float size = Math.max(values.number("groesse"), 0.01f);
        float spread = Math.min(Math.max(values.number("zufall"), 0.0f), 1.0f);
        float steepest = values.number("neigung");
        int seed = values.whole("samen");
        float wind = values.number("wind");
        float area = place.area(steepest);
        float per = switch (kind) {
            case "gras" -> BLADES;
            case "blumen" -> STEMS;
            default -> 1.0f;
        };
        int count = Math.min(MOST, Math.round(area * density / per));

        if (count <= 0) {
            return new Scatter(made);
        }

        List<float[]> spots = place.surface(count, seed, steepest);
        Random random = new Random(seed * 31L + 7L);

        switch (kind) {
            case "gras" -> {
                Vertex color = values.color("farbe");
                Mesh tuft = place.shape("streuen:gras", () -> tuft(BLADES, 11L, 0.9f));
                Material blades = plantMaterial(color, wind, size);
                put(place, spots, random, tuft, blades, size, spread, made, 0.0f);
            }
            case "blumen" -> {
                Vertex color = values.color("farbe");
                Mesh stems = place.shape("streuen:stiele", () -> tuft(STEMS, 23L, 0.18f));
                Mesh blossoms = place.shape("streuen:blueten", () -> blossoms(STEMS, 23L, 0.18f));
                Material green = plantMaterial(new Vertex(0.24f, 0.40f, 0.14f), wind, size);
                Material petals = plantMaterial(color, wind, size);
                petals.roughness = 0.6f;
                put(place, spots, random, stems, green, size, spread, made, 0.0f);
                put(place, spots, new Random(seed * 31L + 7L), blossoms, petals, size, spread, made, 0.0f);
            }
            case "steine" -> {
                Vertex color = values.color("farbe");
                Material stone = new Material(color, 0.0f, 0.9f);
                List<Mesh> rocks = new ArrayList<>();

                for (int i = 0; i < 4; i++) {
                    long variant = i + 1L;
                    rocks.add(place.shape("streuen:stein" + i, () -> Plants.rock(variant)));
                }
                for (float[] spot : spots) {
                    Mesh rock = rocks.get(random.nextInt(rocks.size()));
                    float s = size * (1.0f + (random.nextFloat() * 2.0f - 1.0f) * spread);
                    Node node = place.world.scene.add(rock, stone);
                    node.position(spot[Place.X], spot[Place.Y] - s * 0.15f, spot[Place.Z])
                            .rotation(random.nextFloat() * 20.0f - 10.0f, random.nextFloat() * 360.0f, random.nextFloat() * 20.0f - 10.0f)
                            .scale(s, s * (0.6f + random.nextFloat() * 0.4f), s);
                    made.add(node);
                }
            }
            case "buesche" -> {
                Vertex color = values.color("farbe");
                Mesh leaves = place.shape("streuen:busch", () -> Trees.foliage(Trees.Kind.BUSH, 5L, 0.0f));
                Mesh wood = place.shape("streuen:buschholz", () -> Trees.wood(Trees.Kind.BUSH, 5L, 0.0f));
                Material leaf = plantMaterial(color, wind * 0.3f, Math.max(size, 1.0f));
                leaf.translucency(0.5f);
                Material bark = new Material(new Vertex(0.25f, 0.19f, 0.13f), 0.0f, 0.9f);
                float unit = 1.0f / Math.max(Trees.standardHeight(Trees.Kind.BUSH), 0.1f);
                put(place, spots, random, leaves, leaf, size * unit, spread, made, 0.0f);
                put(place, spots, new Random(seed * 31L + 7L), wood, bark, size * unit, spread, made, 0.0f);
            }
            default -> {
                Mesh mesh = place.mesh(values.text("form"));
                Material material = place.material(values.text("material"));

                if (mesh == null || material == null) {
                    throw new IllegalArgumentException("eigene Streuung braucht form= und material= aus der Weltdatei");
                }
                put(place, spots, random, mesh, material, size, spread, made, 0.0f);
            }
        }
        return new Scatter(made);
    }

    private static void put(Place place, List<float[]> spots, Random random, Mesh mesh, Material material, float size,
                            float spread, List<Node> made, float sink) {
        for (float[] spot : spots) {
            float s = size * (1.0f + (random.nextFloat() * 2.0f - 1.0f) * spread);
            float turn = random.nextFloat() * 360.0f;
            Node node = place.world.scene.add(mesh, material);
            node.position(spot[Place.X], spot[Place.Y] - sink * s, spot[Place.Z]).rotation(0.0f, turn, 0.0f).scale(s);
            made.add(node);
        }
    }

    private static Material plantMaterial(Vertex color, float wind, float size) {
        Material material = new Material(color, 0.0f, 0.85f);
        material.doubleSided = true;
        material.decals = false;
        material.translucency(0.45f);

        if (wind > 0.0f) {
            material.wind(0.6f * wind / Math.max(size, 0.05f));
        }
        return material;
    }

    public static Mesh tuft(int blades, long seed, float reach) {
        Random random = new Random(seed);
        List<Float> plain = new ArrayList<>();
        List<Integer> index = new ArrayList<>();

        for (int b = 0; b < blades; b++) {
            float angle = random.nextFloat() * 6.2831853f;
            float distance = (float) Math.sqrt(random.nextFloat()) * reach;
            float bx = (float) Math.cos(angle) * distance;
            float bz = (float) Math.sin(angle) * distance;
            float facing = random.nextFloat() * 6.2831853f;
            float sx = (float) Math.cos(facing);
            float sz = (float) Math.sin(facing);
            float lean = 0.15f + random.nextFloat() * 0.25f;
            float lx = -sz * lean;
            float lz = sx * lean;
            float tall = 0.65f + random.nextFloat() * 0.35f;
            float width = 0.035f + random.nextFloat() * 0.02f;
            int base = plain.size() / 8;

            for (int level = 0; level <= 3; level++) {
                float t = level / 3.0f;
                float bend = t * t;
                float cx = bx + lx * bend;
                float cz = bz + lz * bend;
                float y = tall * t;
                float half = level == 3 ? 0.0f : width * (1.0f - t * 0.8f);
                float nx = -lz * 0.4f;
                float nz = lx * 0.4f;

                if (level == 3) {
                    vertex(plain, cx, y, cz, nx, 1.0f, nz, 0.5f, 1.0f);
                } else {
                    vertex(plain, cx - sx * half, y, cz - sz * half, nx, 1.0f, nz, 0.0f, t);
                    vertex(plain, cx + sx * half, y, cz + sz * half, nx, 1.0f, nz, 1.0f, t);
                }
            }

            for (int level = 0; level < 2; level++) {
                int a = base + level * 2;
                index.add(a);
                index.add(a + 1);
                index.add(a + 2);
                index.add(a + 1);
                index.add(a + 3);
                index.add(a + 2);
            }
            index.add(base + 4);
            index.add(base + 5);
            index.add(base + 6);
        }
        return build(plain, index);
    }

    public static Mesh blossoms(int stems, long seed, float reach) {
        Random random = new Random(seed);
        List<Float> plain = new ArrayList<>();
        List<Integer> index = new ArrayList<>();

        for (int b = 0; b < stems; b++) {
            float angle = random.nextFloat() * 6.2831853f;
            float distance = (float) Math.sqrt(random.nextFloat()) * reach;
            float bx = (float) Math.cos(angle) * distance;
            float bz = (float) Math.sin(angle) * distance;
            float facing = random.nextFloat() * 6.2831853f;
            float sx = (float) Math.cos(facing);
            float sz = (float) Math.sin(facing);
            float lean = 0.15f + random.nextFloat() * 0.25f;
            float tall = 0.65f + random.nextFloat() * 0.35f;
            float cx = bx - sz * lean;
            float cz = bz + sx * lean;
            float y = tall;
            float petal = 0.09f;
            int centre = plain.size() / 8;
            vertex(plain, cx, y + 0.01f, cz, 0.0f, 1.0f, 0.0f, 0.5f, 0.5f);

            for (int k = 0; k < 6; k++) {
                float a = k * 6.2831853f / 6.0f + facing;
                float r = k % 2 == 0 ? petal : petal * 0.55f;
                vertex(plain, cx + (float) Math.cos(a) * r, y - r * 0.2f, cz + (float) Math.sin(a) * r, 0.0f, 1.0f, 0.0f,
                        0.5f + (float) Math.cos(a) * 0.5f, 0.5f + (float) Math.sin(a) * 0.5f);
            }
            for (int k = 0; k < 6; k++) {
                index.add(centre);
                index.add(centre + 1 + k);
                index.add(centre + 1 + (k + 1) % 6);
            }
        }
        return build(plain, index);
    }

    private static void vertex(List<Float> plain, float x, float y, float z, float nx, float ny, float nz, float u, float v) {
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        plain.add(x);
        plain.add(y);
        plain.add(z);
        plain.add(nx / length);
        plain.add(ny / length);
        plain.add(nz / length);
        plain.add(u);
        plain.add(v);
    }

    private static Mesh build(List<Float> plain, List<Integer> index) {
        float[] values = new float[plain.size()];

        for (int i = 0; i < values.length; i++) {
            values[i] = plain.get(i);
        }

        int[] indices = new int[index.size()];

        for (int i = 0; i < indices.length; i++) {
            indices[i] = index.get(i);
        }
        return Mesh.build(values, indices, false);
    }
}
