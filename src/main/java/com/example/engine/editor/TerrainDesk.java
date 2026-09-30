package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.example.engine.math.Vertex;
import com.example.engine.terrain.Heightmap;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.Water;
import com.example.engine.ui.Language;
import com.example.engine.world.WorldSyntax;

final class TerrainDesk {
    static final String[] SIZE_KEYS = { "editor.gelaende.klein", "editor.gelaende.mittel", "editor.gelaende.gross",
            "editor.gelaende.riesig", "editor.gelaende.weit" };
    static final Heightmap.Shape[] SHAPES = { Heightmap.Shape.EMPTY, Heightmap.Shape.HILLS, Heightmap.Shape.MOUNTAINS,
            Heightmap.Shape.ISLAND, Heightmap.Shape.VALLEY, Heightmap.Shape.FLAT, Heightmap.Shape.MIXED };
    private static final int[] POINTS = { 257, 257, 513, 513, 1025 };
    private static final float[] SPACING = { 0.5f, 1.0f, 1.0f, 2.0f, 2.0f };
    private static final Set<String> BLOCK = Set.of("terrain", "terrainlayer", "terrainpaint", "grass", "grasscolor",
            "grassalso");
    private static final Set<String> WATER = Set.of("water", "watercolor", "waterfoam");
    private static final Set<String> NEEDS_GROUND = Set.of("plant", "with", "solid", "stream");

    private final Editor editor;
    private final Random random = new Random();

    TerrainDesk(Editor editor) {
        this.editor = editor;
    }

    static float standardHeight(Heightmap.Shape shape) {
        return switch (shape) {
            case EMPTY -> 20.0f;
            case FLAT -> 6.0f;
            case HILLS -> 24.0f;
            case MOUNTAINS -> 140.0f;
            case ISLAND -> 45.0f;
            case VALLEY -> 70.0f;
            default -> 60.0f;
        };
    }

    static boolean standardWater(Heightmap.Shape shape) {
        return shape == Heightmap.Shape.ISLAND || shape == Heightmap.Shape.VALLEY;
    }

    static float extent(int size) {
        return (POINTS[size] - 1) * SPACING[size];
    }

    static String shapeKey(Heightmap.Shape shape) {
        return "editor.gelaende.form." + shape.word();
    }

    long newSeed() {
        return 1 + random.nextInt(99_999);
    }

    boolean hasTerrain() {
        return editor.brush().terrain() != null;
    }

    void create(Heightmap.Shape shape, int size, float height, long seed, boolean water, boolean grass) {
        write(editor.document(), shape, size, height, seed, water, grass);
        editor.overview(extent(size), height);
        editor.say(Language.text("editor.gelaende.erzeugt"));
    }

    static void write(WorldDocument doc, Heightmap.Shape shape, int size, float height, long seed, boolean water,
                      boolean grass) {
        int points = POINTS[size];
        float spacing = SPACING[size];
        float half = (points - 1) * spacing * 0.5f;
        float level = height * shape.waterLevel();
        List<String> block = new ArrayList<>();

        material(doc, block, "gelaende_wiese", "1 1 1   0.0 0.9", "gelaende/wiese");
        material(doc, block, "gelaende_kies", "0.8 0.76 0.7   0.0 0.85", "gelaende/kies");
        material(doc, block, "gelaende_fels", "1 1 1   0.0 0.85", "gelaende/fels");

        if (shape == Heightmap.Shape.MOUNTAINS) {
            material(doc, block, "gelaende_schnee", "1 1 1   0.0 0.6", "gelaende/schnee");
        } else {
            material(doc, block, "gelaende_boden", "0.7 0.7 0.66   0.0 0.92", "gelaende/waldboden");
        }

        block.add("terrain " + points + " " + WorldDocument.format(spacing) + " " + WorldDocument.format(height) + " " + seed
                + " " + shape.word());
        block.add("terrainlayer gelaende_wiese 4");

        if (shape == Heightmap.Shape.MOUNTAINS) {
            block.add("terrainlayer gelaende_schnee 5   " + WorldDocument.format(height * 0.7f) + " 100000   0 40");
        } else {
            block.add("terrainlayer gelaende_boden 3   -1000 100000   24 34");
        }

        float gravelTop = water ? level + 1.2f : shape == Heightmap.Shape.EMPTY ? -0.5f : height * 0.06f;
        block.add("terrainlayer gelaende_kies 2   -1000 " + WorldDocument.format(gravelTop) + "   0 26");
        block.add("terrainlayer gelaende_fels 6   -1000 100000   30 90");

        if (grass) {
            block.add("grass 0 100 0.45 60");
        }
        if (water) {
            String edge = WorldDocument.format(half);
            String other = WorldDocument.format(-half);
            block.add("water " + WorldDocument.format(level) + "   " + other + " " + other + " " + edge + " " + edge + "   3 0.2");
        }

        doc.begin();
        int at = -1;

        for (int i = doc.size() - 1; i >= 0; i--) {
            String keyword = WorldSyntax.keyword(doc.line(i));

            if (BLOCK.contains(keyword) || water && WATER.contains(keyword)) {
                doc.delete(i);
                at = i;
            }
        }

        int insert = at >= 0 ? at : doc.size();

        for (int i = 0; i < doc.size(); i++) {
            if (NEEDS_GROUND.contains(WorldSyntax.keyword(doc.line(i)))) {
                insert = Math.min(insert, i);
                break;
            }
        }

        for (int i = 0; i < block.size(); i++) {
            doc.insert(insert + i, block.get(i));
        }
        doc.commit();
    }

    void remove() {
        WorldDocument doc = editor.document();
        doc.begin();

        for (int i = doc.size() - 1; i >= 0; i--) {
            String keyword = WorldSyntax.keyword(doc.line(i));

            if (BLOCK.contains(keyword) || WATER.contains(keyword)) {
                doc.delete(i);
            }
        }
        doc.commit();
        editor.say(Language.text("editor.gelaende.entfernt"));
    }

    private static void material(WorldDocument doc, List<String> block, String name, String values, String texture) {
        if (!doc.materials().contains(name)) {
            block.add("material " + name + " " + values);
            block.add("texture " + texture);
        }
    }

    List<String> layerNames() {
        return layerNames(editor.document());
    }

    static List<String> layerNames(WorldDocument doc) {
        List<String> names = new ArrayList<>();

        for (int i = 0; i < doc.size(); i++) {
            String[] word = WorldSyntax.words(doc.line(i));

            if (word.length > 1 && word[0].equals("terrainlayer")) {
                names.add(pretty(word[1]));
            }
        }
        return names;
    }

    private static String pretty(String material) {
        String name = material.startsWith("gelaende_") ? material.substring(9) : material;
        String key = "editor.boden." + name;
        String text = Language.text(key);
        return text.equals(key) ? name : text;
    }

    void autoPaint() {
        editor.recordStroke(editor.brush().repaint(7L));
        editor.say(Language.text("editor.gelaende.bemalt"));
    }

    Water water() {
        List<Water> waters = editor.worldNow().scene.waters();
        return waters.isEmpty() ? null : waters.get(0);
    }

    private int waterLine() {
        WorldDocument doc = editor.document();

        for (int i = 0; i < doc.size(); i++) {
            if (WorldSyntax.keyword(doc.line(i)).equals("water")) {
                return i;
            }
        }
        return -1;
    }

    void waterLevel(float level) {
        int line = waterLine();
        Water water = water();

        if (line < 0 || water == null) {
            return;
        }

        String[] word = WorldSyntax.words(editor.document().line(line));
        word[1] = WorldDocument.format(level);
        boolean live = editor.builtNow();
        WorldDocument doc = editor.document();
        doc.begin();
        doc.merging("wasserhoehe");
        doc.set(line, String.join(" ", word));
        doc.commit();

        if (live) {
            water.height = level;
            editor.markBuilt();
        }
    }

    void addWater() {
        Terrain terrain = editor.brush().terrain();

        if (terrain == null || waterLine() >= 0) {
            return;
        }

        float low = terrain.map.low();
        float high = terrain.map.high();
        float level = high - low < 2.0f ? low - 0.5f : low + (high - low) * 0.2f;
        float x1 = terrain.map.originX;
        float z1 = terrain.map.originZ;
        float x2 = x1 + terrain.map.extent();
        float z2 = z1 + terrain.map.extent();
        WorldDocument doc = editor.document();
        int insert = doc.size();

        for (int i = 0; i < doc.size(); i++) {
            String keyword = WorldSyntax.keyword(doc.line(i));

            if (NEEDS_GROUND.contains(keyword)) {
                insert = i;
                break;
            }
        }

        doc.begin();
        doc.insert(insert, "water " + WorldDocument.format(level) + "   " + WorldDocument.format(x1) + " "
                + WorldDocument.format(z1) + " " + WorldDocument.format(x2) + " " + WorldDocument.format(z2) + "   3 0.2");
        doc.commit();
    }

    void removeWater() {
        WorldDocument doc = editor.document();
        doc.begin();

        for (int i = doc.size() - 1; i >= 0; i--) {
            if (WATER.contains(WorldSyntax.keyword(doc.line(i)))) {
                doc.delete(i);
            }
        }
        doc.commit();
    }

    float grass() {
        Terrain terrain = editor.brush().terrain();
        return terrain == null || terrain.grassLayer < 0 ? 0.0f : terrain.grassDensity;
    }

    void grass(float density) {
        Terrain terrain = editor.brush().terrain();
        WorldDocument doc = editor.document();

        if (terrain == null) {
            return;
        }

        int line = -1;

        for (int i = 0; i < doc.size(); i++) {
            if (WorldSyntax.keyword(doc.line(i)).equals("grass")) {
                line = i;
                break;
            }
        }

        boolean live = editor.builtNow() && line >= 0;
        doc.begin();
        doc.merging("grasdichte");

        if (line >= 0) {
            String[] word = WorldSyntax.words(doc.line(line));
            word[2] = WorldDocument.format(density);
            doc.set(line, String.join(" ", word));
        } else {
            int after = 0;

            for (int i = 0; i < doc.size(); i++) {
                String keyword = WorldSyntax.keyword(doc.line(i));

                if (keyword.equals("terrainlayer") || keyword.equals("terrain") || keyword.equals("terrainpaint")) {
                    after = i + 1;
                }
            }
            doc.insert(after, "grass 0 " + WorldDocument.format(density) + " 0.45 60");
        }
        doc.commit();

        if (live) {
            terrain.grassDensity = density;
            editor.markBuilt();
        }
    }

    int ground() {
        Terrain terrain = editor.brush().terrain();
        WorldDocument doc = editor.document();

        if (terrain == null) {
            return 0;
        }

        int moved = 0;
        doc.begin();

        for (WorldDocument.Entry entry : doc.entries()) {
            WorldDocument.Entry now = doc.entryAt(entry.line);
            Vertex at = now == null ? null : doc.position(now);

            if (at == null) {
                continue;
            }

            float floor = terrain.height(at.x, at.z);
            doc.move(now, at.x, floor + Math.max(at.y, 0.0f), at.z);
            moved++;
        }
        doc.commit();
        editor.say(Language.text("editor.gelaende.gesetzt", moved));
        return moved;
    }
}
