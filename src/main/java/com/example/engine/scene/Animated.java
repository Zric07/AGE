package com.example.engine.scene;

public interface Animated {
    String name();

    void update(float dt);

    void detach();

    default boolean parallel() {
        return false;
    }
}
