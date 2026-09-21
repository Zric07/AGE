package com.example.engine.world;

public enum GameState {
    MENU,
    PLAYING,
    PAUSED;

    public boolean showsCursor() {
        return this != PLAYING;
    }

    public boolean runsWorld() {
        return this == PLAYING;
    }
}
