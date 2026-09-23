package com.example.engine.audio;

import com.example.engine.math.Vertex;

public final class SoundSpot {
    public final String sound;
    public final Vertex position;
    public float volume;
    public float range;

    public SoundSpot(String sound, Vertex position, float volume, float range) {
        this.sound = sound;
        this.position = position;
        this.volume = volume;
        this.range = range;
    }

    public boolean everywhere() {
        return position == null;
    }
}
