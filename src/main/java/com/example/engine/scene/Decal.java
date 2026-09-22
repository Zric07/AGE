package com.example.engine.scene;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;

public class Decal {
    public String image;
    public String normalMap;
    public boolean enabled = true;

    public final Vertex position = new Vertex();
    public final Vertex rotation = new Vertex();
    public final Vertex size = new Vertex(1.0f, 0.5f, 1.0f);
    public Vertex color = new Vertex(1.0f, 1.0f, 1.0f);
    public float opacity = 1.0f;
    public float roughness = -1.0f;

    public Decal(String image) {
        this.image = image;
    }

    public Decal position(float x, float y, float z) {
        position.x = x;
        position.y = y;
        position.z = z;
        return this;
    }

    public Decal rotation(float x, float y, float z) {
        rotation.x = x;
        rotation.y = y;
        rotation.z = z;
        return this;
    }

    public Decal size(float width, float depth, float length) {
        size.x = width;
        size.y = depth;
        size.z = length;
        return this;
    }

    public Decal normal(String normalMap) {
        this.normalMap = normalMap;
        return this;
    }

    public Decal opacity(float opacity) {
        this.opacity = opacity;
        return this;
    }

    public Decal roughness(float roughness) {
        this.roughness = roughness;
        return this;
    }

    public Decal color(float r, float g, float b) {
        color = new Vertex(r, g, b);
        return this;
    }

    public Decal onWall(float x, float y, float z, float facing) {
        return position(x, y, z).rotation(90.0f, facing, 0.0f);
    }

    public Matrix model() {
        return Matrix.translate(position.x, position.y, position.z)
                .multiply(Matrix.rotate(rotation))
                .multiply(Matrix.scale(size.x, size.y, size.z));
    }

    public float radius() {
        return 0.5f * size.length();
    }
}
