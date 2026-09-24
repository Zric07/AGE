package com.example.engine.world;

import com.example.engine.math.Vertex;
import com.example.engine.physics.RigidBody;

public class Hit {
    public boolean hit;
    public float distance;
    public Vertex point = new Vertex(0, 0, 0);
    public Vertex normal = new Vertex(0, 1, 0);
    public Collider collider;
    public RigidBody body;
}
