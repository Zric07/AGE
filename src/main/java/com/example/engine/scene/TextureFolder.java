package com.example.engine.scene;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.example.engine.assets.Resources;

public final class TextureFolder {
    private TextureFolder() {
    }

    public static List<String> list(String folder) {
        return Resources.list(folder);
    }

    public static void apply(Material material, String folder, List<String> names) {
        String base = folder.endsWith("/") ? folder : folder + "/";

        for (String name : names) {
            String kind = kind(name);

            if (kind == null) {
                continue;
            }

            if (kind.equals("normal") && material.normalMap != null && !material.normalFlipGreen) {
                continue;
            }

            material.map(kind, base + name);

            if (kind.equals("normal")) {
                material.normalFlipGreen = name.toLowerCase(Locale.ROOT).contains("dx");
            }
        }
    }

    public static String kind(String file) {
        String name = file.toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');

        if (dot < 0 || !Stream.of("png", "jpg", "jpeg", "bmp", "ktx2").anyMatch(name.substring(dot + 1)::equals)) {
            return null;
        }

        String[] token = name.substring(0, dot).split("[_\\-\\s.]+");

        for (int i = token.length - 1; i >= 0; i--) {
            String kind = word(token[i]);

            if (kind != null) {
                return kind.isEmpty() ? null : kind;
            }
        }
        return null;
    }

    private static String word(String token) {
        if (token.matches("\\d+k|jpg|png|ktx2|gl|dx")) {
            return null;
        }

        return switch (token) {
            case "color", "colour", "albedo", "basecolor", "diff", "diffuse", "farbe" -> "farbe";
            case "normal", "normalgl", "normaldx", "nor", "normalmap" -> "normal";
            case "roughness", "rough", "rauheit" -> "rauheit";
            case "metallic", "metalness", "metal", "metall" -> "metall";
            case "ao", "ambientocclusion", "occlusion" -> "ao";
            case "arm", "orm" -> "orm";
            case "emission", "emissive", "emit", "leucht" -> "leucht";
            case "opacity", "alpha", "mask", "deckkraft" -> "deckkraft";
            case "displacement", "disp", "height", "bump", "hoehe" -> "hoehe";
            case "preview", "idmask", "specular", "gloss" -> "";
            default -> null;
        };
    }
}
