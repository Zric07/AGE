package com.example.engine.scene;

import java.util.concurrent.atomic.AtomicInteger;

import com.example.engine.math.Vertex;

public class Material {
    public static final int STANDARD = 0;
    public static final int SKIN = 1;
    public static final int HAIR = 2;
    public static final int CLOTH = 3;

    private static final AtomicInteger NEXT = new AtomicInteger();

    public final int id = NEXT.incrementAndGet();
    public Vertex albedo;
    public float metallic;
    public float roughness;
    public float specular = 0.5f;
    public Vertex emissive = new Vertex();
    public float alpha = 1.0f;

    public float clearcoat;
    public float clearcoatRoughness = 0.10f;

    public boolean refracting;
    public float ior = 1.45f;
    public float thickness = 0.4f;
    public Vertex absorption = new Vertex(0.2f, 0.1f, 0.05f);

    public String albedoMap;
    public String opacityMap;
    public String normalMap;
    public String ormMap;
    public String occlusionMap;
    public String roughnessMap;
    public String metallicMap;
    public String emissiveMap;
    public String heightMap;
    public boolean normalFlipGreen;
    public float normalStrength = 1.0f;
    public float tilingU = 1.0f;
    public float tilingV = 1.0f;
    public float triplanar;
    public float cutout;
    public boolean doubleSided;
    public boolean decals = true;
    public float wind;
    public float translucency;
    public float wetness;
    public int model = STANDARD;
    public Vertex modelColor = new Vertex(1.0f, 1.0f, 1.0f);
    public float modelAmount;

    public Material(Vertex albedo, float metallic, float roughness) {
        this.albedo = albedo;
        this.metallic = metallic;
        this.roughness = roughness;
    }

    public static Material matt(float r, float g, float b) {
        return new Material(new Vertex(r, g, b), 0.0f, 0.9f).specular(0.35f);
    }

    public static Material textured(String folder) {
        return new Material(new Vertex(1.0f, 1.0f, 1.0f), 0.0f, 1.0f).textures(folder);
    }

    public Material wet(float amount) {
        wetness = Math.min(Math.max(amount, 0.0f), 1.0f);
        return this;
    }

    public Material translucency(float amount) {
        translucency = Math.min(Math.max(amount, 0.0f), 1.0f);
        return this;
    }

    public Material wind(float sway) {
        wind = Math.max(sway, 0.0f);
        return this;
    }

    public Material specular(float specular) {
        this.specular = Math.min(Math.max(specular, 0.0f), 1.0f);
        return this;
    }

    public Material skin(Vertex scatter, float amount) {
        model = SKIN;
        modelColor = scatter;
        modelAmount = Math.min(Math.max(amount, 0.0f), 1.0f);
        return this;
    }

    public Material hair(Vertex tint, float shift) {
        model = HAIR;
        modelColor = tint;
        modelAmount = Math.min(Math.max(shift, -0.5f), 0.5f);
        return this;
    }

    public Material sheen(Vertex color, float amount) {
        model = CLOTH;
        modelColor = color;
        modelAmount = Math.min(Math.max(amount, 0.0f), 1.0f);
        return this;
    }

    public Material clearcoat(float strength, float roughness) {
        clearcoat = strength;
        clearcoatRoughness = roughness;
        return this;
    }

    public Material glass(float ior, float thickness, Vertex absorption) {
        this.refracting = true;
        this.ior = ior;
        this.thickness = thickness;
        this.absorption = absorption;
        this.alpha = Math.min(alpha, 0.98f);
        return this;
    }

    public Material textures(String folder) {
        String path = folder.startsWith("/") ? folder : "/textures/" + folder;

        TextureFolder.apply(this, path, TextureFolder.list(path));

        if (!textured()) {
            System.err.println("Keine Texturen gefunden in " + folder + " - es bleibt die Farbe.");
        }
        return this;
    }

    public Material map(String kind, String path) {
        switch (kind) {
            case "farbe" -> {
                albedoMap = path;
                albedo = new Vertex(1.0f, 1.0f, 1.0f);
            }
            case "deckkraft" -> {
                opacityMap = path;

                if (cutout <= 0.0f) {
                    cutout = 0.5f;
                }
            }
            case "normal" -> normalMap = path;
            case "orm" -> {
                ormMap = path;
                roughness = 1.0f;
                metallic = 1.0f;
            }
            case "ao" -> occlusionMap = path;
            case "rauheit" -> {
                roughnessMap = path;
                roughness = 1.0f;
            }
            case "metall" -> {
                metallicMap = path;
                metallic = 1.0f;
            }
            case "leucht" -> {
                emissiveMap = path;

                if (emissive.x + emissive.y + emissive.z <= 0.0f) {
                    emissive = new Vertex(1.0f, 1.0f, 1.0f);
                }
            }
            case "hoehe" -> heightMap = path;
            default -> throw new IllegalArgumentException("Unbekannte Textur: " + kind
                    + " (farbe, deckkraft, normal, orm, ao, rauheit, metall, leucht)");
        }
        return this;
    }

    public Material tiling(float repeats) {
        return tiling(repeats, repeats);
    }

    public Material tiling(float u, float v) {
        tilingU = u;
        tilingV = v;
        return this;
    }

    public Material triplanar(float metresPerTile) {
        triplanar = Math.max(metresPerTile, 0.0f);
        return this;
    }

    public Material cutout(float threshold) {
        cutout = Math.min(Math.max(threshold, 0.0f), 1.0f);
        return this;
    }

    public boolean textured() {
        return albedoMap != null || normalMap != null || ormMap != null || occlusionMap != null
                || roughnessMap != null || metallicMap != null || emissiveMap != null || opacityMap != null;
    }

    public boolean transparent() {
        return alpha < 0.999f;
    }
}
