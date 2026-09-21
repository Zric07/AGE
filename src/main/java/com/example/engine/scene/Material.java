package com.example.engine.scene;

import com.example.engine.math.Vertex;

public class Material {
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

    public Material(Vertex albedo, float metallic, float roughness) {
        this.albedo = albedo;
        this.metallic = metallic;
        this.roughness = roughness;
    }

    public static Material matt(float r, float g, float b) {
        return new Material(new Vertex(r, g, b), 0.0f, 0.9f).specular(0.35f);
    }

    public Material specular(float specular) {
        this.specular = Math.min(Math.max(specular, 0.0f), 1.0f);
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

    public boolean transparent() {
        return alpha < 0.999f;
    }
}
