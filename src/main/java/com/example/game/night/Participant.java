package com.example.game.night;

import com.example.engine.math.Vertex;

public class Participant {
    public final String id;

    public String name;
    public Role role = Role.SURVIVOR;
    public boolean alive = true;
    public boolean local;

    public Vertex position = new Vertex(0, 0, 0);
    public float yaw = -90.0f;

    public Participant(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public boolean monster() {
        return role == Role.MONSTER;
    }
}
