package com.example.engine.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.example.engine.math.Vertex;

public final class Prefab {
    public static final String FOLDER = "/prefabs/";

    private Prefab() {
    }

    public static String path(String name) {
        if (name.startsWith("/")) {
            return name;
        }
        return FOLDER + name + (name.endsWith(".prefab") ? "" : ".prefab");
    }

    public static List<String> place(List<String> lines, Vertex at, float turn, float size) {
        List<String> out = new ArrayList<>();
        double angle = Math.toRadians(turn);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        boolean changes = turn != 0.0f || size != 1.0f;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String keyword = WorldSyntax.keyword(line);
            int index = WorldSyntax.positionIndex(keyword);

            if (index < 0) {
                out.add(line);
                continue;
            }

            String[] word = WorldSyntax.words(line);

            if (word.length >= index + 3) {
                float x = number(word[index]) * size;
                float y = number(word[index + 1]) * size;
                float z = number(word[index + 2]) * size;
                word[index] = format(at.x + x * cos + z * sin);
                word[index + 1] = format(at.y + y);
                word[index + 2] = format(at.z - x * sin + z * cos);

                if (keyword.equals("zone") || keyword.equals("decal")) {
                    for (int k = index + 3; k < Math.min(index + 6, word.length); k++) {
                        word[k] = format(number(word[k]) * size);
                    }
                }
                if (keyword.equals("prefab")) {
                    word = grow(word, 7);
                    word[5] = format(number(word[5]) + turn);
                    word[6] = format((word[6].isEmpty() ? 1.0f : number(word[6])) * size);
                }
            }
            out.add(String.join(" ", word));

            if (!changes || !WorldSyntax.turns(keyword) || keyword.equals("prefab")) {
                continue;
            }

            boolean turned = false;
            boolean sized = false;

            while (i + 1 < lines.size() && WorldSyntax.attached(WorldSyntax.keyword(lines.get(i + 1)))) {
                String next = lines.get(++i);
                String[] extra = WorldSyntax.words(next);

                if (extra[0].equals("rotate") && extra.length >= 4) {
                    extra[2] = format(number(extra[2]) + turn);
                    turned = true;
                } else if (extra[0].equals("scale")) {
                    for (int k = 1; k < extra.length; k++) {
                        extra[k] = format(number(extra[k]) * size);
                    }
                    sized = true;
                }
                out.add(String.join(" ", extra));
            }

            if (!turned && turn != 0.0f) {
                out.add("rotate 0.0 " + format(turn) + " 0.0");
            }
            if (!sized && size != 1.0f) {
                out.add("scale " + format(size));
            }
        }
        return out;
    }

    public static List<String> lines(String text) {
        List<String> out = new ArrayList<>();

        for (String line : text.split("\\r?\\n")) {
            out.add(line);
        }
        return out;
    }

    private static String[] grow(String[] word, int length) {
        if (word.length >= length) {
            return word;
        }

        String[] out = java.util.Arrays.copyOf(word, length);

        for (int i = word.length; i < length; i++) {
            out[i] = i == 6 ? "" : "0.0";
        }
        return out;
    }

    private static float number(String text) {
        try {
            return Float.parseFloat(text);
        } catch (NumberFormatException broken) {
            return 0.0f;
        }
    }

    static String format(float value) {
        if (Math.abs(value) < 0.0005f) {
            return "0.0";
        }

        String text = String.format(Locale.ROOT, "%.3f", value);

        while (text.endsWith("0") && !text.endsWith(".0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }
}
