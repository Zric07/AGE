package com.example.engine.scene;

import com.example.engine.math.Vertex;

public class Light {
    public enum Type { POINT, SPOT }

    public Type type = Type.POINT;
    public Vertex position;
    public Vertex color;
    public float range;
    public float intensity = 1.0f;
    public boolean enabled = true;
    public boolean shadows = true;
    public boolean volumetric = true;

    public Vertex direction = new Vertex(0, -1, 0);
    public float angle = 30.0f;
    public float softness = 0.25f;

    public Light(Vertex position, Vertex color, float range) {
        this.position = position;
        this.color = color;
        this.range = range;
    }

    public Light spot(float x, float y, float z, float angleDegrees) {
        type = Type.SPOT;
        direction = new Vertex(x, y, z).normalize();
        angle = angleDegrees;
        return this;
    }

    public Light aim(Vertex from, Vertex towards) {
        position = new Vertex(from.x, from.y, from.z);
        direction = towards.normalize();
        return this;
    }

    public Light intensity(float intensity) {
        this.intensity = intensity;
        return this;
    }

    public Light shadows(boolean shadows) {
        this.shadows = shadows;
        return this;
    }

    public boolean spot() {
        return type == Type.SPOT;
    }

    public float cosOuter() {
        return (float) Math.cos(Math.toRadians(Math.min(Math.max(angle, 1.0f), 89.0f)));
    }

    public float cosInner() {
        double outer = Math.toRadians(Math.min(Math.max(angle, 1.0f), 89.0f));
        return (float) Math.cos(outer * (1.0f - Math.min(Math.max(softness, 0.0f), 1.0f)));
    }

    public Vertex radiance() {
        return color.mul(intensity);
    }
}
