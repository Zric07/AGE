package com.example.engine.netcode;

public final class Shot {
    public int entity = -1;
    public boolean wall;
    public float distance = -1.0f;
    public float x;
    public float y;
    public float z;
    public float rewound;

    public boolean hit() {
        return entity >= 0;
    }
}
