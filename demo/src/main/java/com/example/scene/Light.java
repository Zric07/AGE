package com.example.scene;

import com.example.math.Vertex;

public class Light {
    public Vertex position;
    public Vertex color;
    public float range;

    public Light(Vertex position, Vertex color, float range) {
        this.position = position;
        this.color = color;
        this.range = range;
    }
}
