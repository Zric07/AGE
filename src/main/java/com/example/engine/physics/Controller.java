package com.example.engine.physics;

public interface Controller {
    void update(PhysicsWorld world, float dt);

    default void show(float alpha) {
    }
}
