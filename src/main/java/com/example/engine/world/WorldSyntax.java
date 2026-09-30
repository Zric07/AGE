package com.example.engine.world;

import java.util.Map;
import java.util.Set;

public final class WorldSyntax {
    private static final Map<String, Integer> PLACE = Map.ofEntries(
            Map.entry("object", 3), Map.entry("model", 2), Map.entry("light", 1), Map.entry("spot", 1),
            Map.entry("spawn", 1), Map.entry("player", 1), Map.entry("probe", 1), Map.entry("fire", 1),
            Map.entry("smoke", 1), Map.entry("sparks", 1), Map.entry("particles", 1), Map.entry("vehicle", 1),
            Map.entry("ragdoll", 1), Map.entry("zone", 2), Map.entry("sound", 2), Map.entry("decal", 2),
            Map.entry("cloth", 2), Map.entry("prefab", 2));

    private static final Set<String> ATTACHED = Set.of("rotate", "scale", "collider", "item", "body", "play", "feet",
            "look", "face", "adopt", "decalnormal", "graph", "addon");

    private static final Set<String> MATERIAL = Set.of("texture", "tiling", "clearcoat", "skin", "hair", "sheen",
            "specular", "glass", "triplanar", "cutout", "sway", "translucency", "wet");

    private static final Set<String> TURNS = Set.of("object", "model", "prefab");

    private WorldSyntax() {
    }

    public static boolean placeable(String keyword) {
        return PLACE.containsKey(keyword);
    }

    public static int positionIndex(String keyword) {
        Integer index = PLACE.get(keyword);
        return index == null ? -1 : index;
    }

    public static boolean attached(String keyword) {
        return ATTACHED.contains(keyword);
    }

    public static boolean materialDetail(String keyword) {
        return MATERIAL.contains(keyword);
    }

    public static boolean turns(String keyword) {
        return TURNS.contains(keyword);
    }

    public static String keyword(String line) {
        String trimmed = line.trim();

        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return "";
        }

        int space = 0;

        while (space < trimmed.length() && !Character.isWhitespace(trimmed.charAt(space))) {
            space++;
        }
        return trimmed.substring(0, space);
    }

    public static String[] words(String line) {
        String trimmed = line.trim();
        return trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");
    }
}
