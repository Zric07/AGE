package com.example.engine.netcode;

public interface Simulation {
    void step(EntityState state, Command command, float dt);
}
