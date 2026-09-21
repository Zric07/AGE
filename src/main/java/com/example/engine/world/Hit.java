package com.example.engine.world;

import com.example.engine.math.Vertex;

public class Hit {
    public boolean hit;
    public float distance;
    public Vertex point = new Vertex(0, 0, 0);
    public Collider collider;
}
