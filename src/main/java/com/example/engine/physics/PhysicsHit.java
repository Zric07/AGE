package com.example.engine.physics;

import com.example.engine.math.Vertex;

public final class PhysicsHit {
    public boolean hit;
    public float distance;
    public final Vertex point = new Vertex();
    public final Vertex normal = new Vertex();
    public RigidBody body;
}
