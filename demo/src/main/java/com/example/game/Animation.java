package com.example.game;

import java.util.ArrayList;
import java.util.List;

import com.example.math.Vertex;
import com.example.scene.Node;

public class Animation {
    private static final class Key {
        float time;
        Vertex position;
        Vertex rotation;
        Vertex scale;
    }

    public boolean loop = true;
    public float speed = 1.0f;

    private final List<Key> keys = new ArrayList<>();
    private float time;
    private boolean running = true;

    public Animation key(float at, Vertex position, Vertex rotation, Vertex scale) {
        Key key = new Key();

        key.time = at;
        key.position = position;
        key.rotation = rotation;
        key.scale = scale;

        keys.add(key);
        keys.sort((a, b) -> Float.compare(a.time, b.time));

        return this;
    }

    public Animation key(float at, Vertex position) {
        return key(at, position, null, null);
    }

    public float length() {
        return keys.isEmpty() ? 0.0f : keys.get(keys.size() - 1).time;
    }

    public float time() {
        return time;
    }

    public boolean running() {
        return running;
    }

    public Animation play() {
        running = true;
        return this;
    }

    public Animation pause() {
        running = false;
        return this;
    }

    public Animation rewind() {
        time = 0.0f;
        return this;
    }

    public void update(Node node, float dt) {
        if (keys.isEmpty() || node == null) {
            return;
        }

        if (running) {
            time += dt * speed;
        }

        float total = length();

        if (keys.size() < 2 || total <= 0.0f) {
            apply(node, keys.get(0), keys.get(0), 0.0f);
            return;
        }

        if (time > total) {
            if (loop) {
                time = time % total;
            } else {
                time = total;
                running = false;
            }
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

        apply(node, from, to, smooth(blend));
    }

    private void apply(Node node, Key from, Key to, float blend) {
        if (from.position != null && to.position != null) {
            Vertex p = mix(from.position, to.position, blend);
            node.position(p.x, p.y, p.z);
        }
        if (from.rotation != null && to.rotation != null) {
            Vertex r = mix(from.rotation, to.rotation, blend);
            node.rotation(r.x, r.y, r.z);
        }
        if (from.scale != null && to.scale != null) {
            Vertex s = mix(from.scale, to.scale, blend);
            node.scale(s.x, s.y, s.z);
        }
    }

    private static Vertex mix(Vertex a, Vertex b, float t) {
        return a.add(b.subtract(a).mul(t));
    }

    private static float smooth(float t) {
        return t * t * (3.0f - 2.0f * t);
    }
}
