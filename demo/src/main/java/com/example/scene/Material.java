package com.example.scene;

import com.example.math.Vertex;
import com.example.render.Texture;
import com.example.render.Texture.Pattern;

public class Material {
    private static final int MAP_SIZE = 256;

    public Vertex albedo;
    public float metallic;
    public float roughness;
    public Vertex emissive = new Vertex(0, 0, 0);
    public float alpha = 1.0f;

    public float normalStrength = 1.0f;
    public Pattern pattern = Pattern.NOISE;
    public float specular = 0.5f;
    public float detail = 0.35f;
    public float detailTiles = 7.0f;
    public float roughnessLow = Pattern.NOISE.roughLow;
    public float roughnessHigh = Pattern.NOISE.roughHigh;
    public float parallax;
    public float clearcoat;
    public float clearcoatRoughness = 0.10f;

    public boolean refracting;
    public float ior = 1.45f;
    public float thickness = 0.4f;
    public Vertex absorption = new Vertex(0.2f, 0.1f, 0.05f);

    public float uvScale = 1.0f;
    public float colorVariation = 0.25f;
    public float bumpStrength = 6.0f;
    public float cavityStrength = 0.35f;
    public int seed = 11;

    private int albedoMap;
    private int normalMap;
    private int roughnessMap;
    private int aoMap;
    private boolean ready;

    public Material(Vertex albedo, float metallic, float roughness) {
        this.albedo = albedo;
        this.metallic = metallic;
        this.roughness = roughness;
    }

    public static Material matt(float r, float g, float b) {
        return new Material(new Vertex(r, g, b), 0.0f, 1.0f).pattern(Pattern.PLASTER).specular(0.35f);
    }

    public static Material glossy(float r, float g, float b) {
        Material material = new Material(new Vertex(r, g, b), 0.0f, 0.9f);
        material.colorVariation = 0.12f;
        material.bumpStrength = 3.0f;
        return material.pattern(Pattern.WOOD);
    }

    public static Material metal(float r, float g, float b) {
        Material material = new Material(new Vertex(r, g, b), 1.0f, 1.0f);
        material.colorVariation = 0.06f;
        material.bumpStrength = 1.5f;
        material.cavityStrength = 0.10f;
        return material.pattern(Pattern.METAL);
    }

    public static Material lamp(float r, float g, float b, float strength) {
        Material material = new Material(new Vertex(r, g, b), 0.0f, 0.60f);
        material.emissive = new Vertex(r * strength, g * strength, b * strength);
        material.colorVariation = 0.05f;
        material.bumpStrength = 0.5f;
        return material;
    }

    public static Material glass(float r, float g, float b, float alpha) {
        Material material = new Material(new Vertex(r, g, b), 0.0f, 0.06f);
        material.alpha = alpha;
        material.colorVariation = 0.02f;
        material.bumpStrength = 0.2f;
        material.cavityStrength = 0.0f;
        material.refracting = true;
        material.absorption = new Vertex(1.0f - r, 1.0f - g, 1.0f - b);
        return material.smooth();
    }

    public Material smooth() {
        colorVariation = 0.0f;
        bumpStrength = 0.0f;
        cavityStrength = 0.0f;
        normalStrength = 0.0f;
        detail = 0.0f;
        parallax = 0.0f;
        pattern = Pattern.NOISE;
        roughnessLow = 1.0f;
        roughnessHigh = 1.0f;
        return this;
    }

    public Material pattern(Pattern pattern) {
        this.pattern = pattern;
        this.roughnessLow = pattern.roughLow;
        this.roughnessHigh = pattern.roughHigh;
        return this;
    }

    public Material specular(float specular) {
        this.specular = Math.min(Math.max(specular, 0.0f), 1.0f);
        return this;
    }

    public Material detail(float detail, float tiles) {
        this.detail = detail;
        this.detailTiles = tiles;
        return this;
    }

    public Material clearcoat(float strength, float roughness) {
        clearcoat = strength;
        clearcoatRoughness = roughness;
        return this;
    }

    public Material parallax(float depth) {
        parallax = depth;
        return this;
    }

    public Material glass(float ior, float thickness, Vertex absorption) {
        smooth();

        this.refracting = true;
        this.ior = ior;
        this.thickness = thickness;
        this.absorption = absorption;
        this.alpha = Math.min(alpha, 0.98f);
        return this;
    }

    public boolean transparent() {
        return alpha < 0.999f;
    }

    public Material emissive(float r, float g, float b) {
        emissive = new Vertex(r, g, b);
        return this;
    }

    public Material seed(int seed) {
        this.seed = seed;
        return this;
    }

    public Material uvScale(float uvScale) {
        this.uvScale = uvScale;
        return this;
    }

    public void prepare() {
        if (ready) {
            return;
        }

        albedoMap = Texture.albedo(MAP_SIZE, seed, new Vertex(1, 1, 1), colorVariation, pattern);
        normalMap = Texture.normal(MAP_SIZE, seed, bumpStrength, pattern);
        roughnessMap = Texture.roughness(MAP_SIZE, seed + 101, roughnessLow, roughnessHigh, pattern);
        aoMap = Texture.cavity(MAP_SIZE, seed + 202, cavityStrength, pattern);

        ready = true;
    }

    public void destroy() {
        if (!ready) {
            return;
        }

        Texture.destroy(albedoMap);
        Texture.destroy(normalMap);
        Texture.destroy(roughnessMap);
        Texture.destroy(aoMap);

        ready = false;
    }

    public int albedoMap() {
        return albedoMap;
    }

    public int normalMap() {
        return normalMap;
    }

    public int roughnessMap() {
        return roughnessMap;
    }

    public int aoMap() {
        return aoMap;
    }
}

