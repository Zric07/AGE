package com.example.engine.anim;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;

public class BoneTrack {
    private static final class Key {
        float time;
        Vertex rotation;
    }

    public final String bone;

    private final List<Key> keys = new ArrayList<>();

    public BoneTrack(String bone) {
        this.bone = bone;
    }

    public BoneTrack key(float at, float x, float y, float z) {
        Key key = new Key();

        key.time = at;
        key.rotation = new Vertex(x, y, z);

        keys.add(key);
        keys.sort((a, b) -> Float.compare(a.time, b.time));

        return this;
    }

    public float length() {
        return keys.isEmpty() ? 0.0f : keys.get(keys.size() - 1).time;
    }

    public Vertex at(float time) {
        if (keys.isEmpty()) {
            return new Vertex(0, 0, 0);
        }
        if (keys.size() == 1) {
            Vertex only = keys.get(0).rotation;

            return new Vertex(only.x, only.y, only.z);
        }

        int next = 1;
        while (next < keys.size() && keys.get(next).time < time) {
            next++;
        }
        next = Math.min(next, keys.size() - 1);

        Key from = keys.get(next - 1);
        Key to = keys.get(next);
        float span = to.time - from.time;
        float blend = span > 0.0f ? (time - from.time) / span : 0.0f;

        blend = Math.min(Math.max(blend, 0.0f), 1.0f);
        blend = blend * blend * (3.0f - 2.0f * blend);

        return new Vertex(turn(from.rotation.x, to.rotation.x, blend),
                turn(from.rotation.y, to.rotation.y, blend),
                turn(from.rotation.z, to.rotation.z, blend));
    }

    private static float turn(float from, float to, float blend) {
        float step = (to - from) % 360.0f;

        if (step > 180.0f) {
            step -= 360.0f;
        } else if (step < -180.0f) {
            step += 360.0f;
        }

        return from + step * blend;
    }
}
