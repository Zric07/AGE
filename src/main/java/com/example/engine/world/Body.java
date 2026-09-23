package com.example.engine.world;

import com.example.engine.math.Vertex;

public class Body {
    public Vertex position = new Vertex();
    public Vertex velocity = new Vertex();

    public float radius = 0.35f;
    public float height = 1.75f;

    public boolean onGround;
    public float submerged;
    public boolean gravity = true;

    public Vertex eye(float eyeHeight) {
        return new Vertex(position.x, position.y + eyeHeight, position.z);
    }
}
