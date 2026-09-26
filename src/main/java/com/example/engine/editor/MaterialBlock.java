package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.scene.Material;
import com.example.engine.world.WorldSyntax;

public final class MaterialBlock {
    public static final String[] MODELS = { "", "skin", "hair", "sheen" };

    public final String name;
    private final int line;
    private final int count;
    private final List<String> lines = new ArrayList<>();

    private MaterialBlock(String name, int line, List<String> lines) {
        this.name = name;
        this.line = line;
        this.count = lines.size();
        this.lines.addAll(lines);
    }

    public static MaterialBlock find(WorldDocument doc, String name) {
        for (int i = 0; i < doc.size(); i++) {
            String[] word = WorldSyntax.words(doc.line(i));

            if (word.length > 1 && word[0].equals("material") && word[1].equals(name)) {
                List<String> block = new ArrayList<>();
                block.add(doc.line(i).trim());

                for (int k = i + 1; k < doc.size() && WorldSyntax.materialDetail(WorldSyntax.keyword(doc.line(k))); k++) {
                    block.add(doc.line(k).trim());
                }
                return new MaterialBlock(name, i, block);
            }
        }
        return null;
    }

    public List<String> lines() {
        return lines;
    }

    public Vertex color() {
        return new Vertex(value(2, 0.7f), value(3, 0.7f), value(4, 0.7f));
    }

    public float metallic() {
        return value(5, 0.0f);
    }

    public float roughness() {
        return value(6, 0.6f);
    }

    public Vertex emissive() {
        return new Vertex(value(7, 0.0f), value(8, 0.0f), value(9, 0.0f));
    }

    public void surface(Vertex color, float metallic, float roughness, Vertex emissive) {
        StringBuilder text = new StringBuilder("material ").append(name);

        for (float value : new float[] { color.x, color.y, color.z, metallic, roughness }) {
            text.append(' ').append(WorldDocument.format(value));
        }
        if (emissive.x + emissive.y + emissive.z > 0.0f) {
            text.append(' ').append(WorldDocument.format(emissive.x)).append(' ').append(WorldDocument.format(emissive.y))
                    .append(' ').append(WorldDocument.format(emissive.z));
        }
        lines.set(0, text.toString());
    }

    public int model() {
        for (int m = 1; m < MODELS.length; m++) {
            if (detail(MODELS[m]) >= 0) {
                return m;
            }
        }
        return 0;
    }

    public Vertex modelColor() {
        int at = detail(MODELS[model()]);
        String[] word = at < 0 ? new String[0] : WorldSyntax.words(lines.get(at));
        return new Vertex(number(word, 1, 1.0f), number(word, 2, 1.0f), number(word, 3, 1.0f));
    }

    public float modelAmount() {
        int at = detail(MODELS[model()]);
        return at < 0 ? 0.0f : number(WorldSyntax.words(lines.get(at)), 4, 0.5f);
    }

    public void model(int wanted, Vertex color, float amount) {
        for (int m = 1; m < MODELS.length; m++) {
            int at = detail(MODELS[m]);

            if (at >= 0) {
                lines.remove(at);
            }
        }
        if (wanted > 0 && wanted < MODELS.length) {
            lines.add(MODELS[wanted] + " " + WorldDocument.format(color.x) + " " + WorldDocument.format(color.y) + " "
                    + WorldDocument.format(color.z) + " " + WorldDocument.format(amount));
        }
    }

    public String texture() {
        int at = detail("texture");
        return at < 0 ? null : WorldSyntax.words(lines.get(at))[1];
    }

    public void texture(String folder) {
        int at = detail("texture");
        String text = "texture " + folder;

        if (at >= 0) {
            lines.set(at, text);
        } else {
            lines.add(1, text);
        }
    }

    public void write(WorldDocument doc) {
        doc.begin();

        for (int i = 0; i < Math.max(count, lines.size()); i++) {
            if (i < count && i < lines.size()) {
                doc.set(line + i, lines.get(i));
            } else if (i < lines.size()) {
                doc.insert(line + i, lines.get(i));
            }
        }
        for (int i = count - 1; i >= lines.size(); i--) {
            doc.delete(line + i);
        }
        doc.commit();
    }

    public void apply(Material material) {
        if (material.albedoMap == null) {
            material.albedo = color();
        }
        material.metallic = metallic();
        material.roughness = roughness();
        material.emissive = emissive();

        switch (model()) {
            case 1 -> material.skin(modelColor(), modelAmount());
            case 2 -> material.hair(modelColor(), modelAmount());
            case 3 -> material.sheen(modelColor(), modelAmount());
            default -> {
                material.model = Material.STANDARD;
                material.modelAmount = 0.0f;
            }
        }
    }

    private int detail(String keyword) {
        for (int i = 1; i < lines.size(); i++) {
            if (WorldSyntax.keyword(lines.get(i)).equals(keyword)) {
                return i;
            }
        }
        return -1;
    }

    private float value(int index, float fallback) {
        return number(WorldSyntax.words(lines.get(0)), index, fallback);
    }

    private static float number(String[] word, int index, float fallback) {
        if (index >= word.length) {
            return fallback;
        }

        try {
            return Float.parseFloat(word[index]);
        } catch (NumberFormatException broken) {
            return fallback;
        }
    }
}
