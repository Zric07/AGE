package com.example.game;

import com.example.math.Vertex;

public class Hit {
    public boolean hit;
    public float distance;
    public Vertex point = new Vertex(0, 0, 0);
    public Collider collider;
}
