package com.example.game;

import com.example.math.Vertex;

public class Body {
    public Vertex position = new Vertex(0, 0, 0);
    public Vertex velocity = new Vertex(0, 0, 0);

    public float radius = 0.35f;
    public float height = 1.75f;

    public boolean onGround;
    public boolean gravity = true;

    public Vertex feet() {
        return position;
    }

    public Vertex eye(float eyeHeight) {
        return new Vertex(position.x, position.y + eyeHeight, position.z);
    }

    public Vertex centre() {
        return new Vertex(position.x, position.y + height * 0.5f, position.z);
    }
}
