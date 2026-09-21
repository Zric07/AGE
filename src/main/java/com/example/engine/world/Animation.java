package com.example.engine.world;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.scene.Node;

public class Animation {
    private static final class Key {
        float time;
        Vertex position;
    }

    public boolean loop = true;
    public float speed = 1.0f;

    private final List<Key> keys = new ArrayList<>();
    private float time;
    private boolean running = true;

    public Animation key(float at, Vertex position) {
        Key key = new Key();

        key.time = at;
        key.position = position;

        keys.add(key);
        keys.sort((a, b) -> Float.compare(a.time, b.time));

        return this;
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

    public void update(Node node, float dt) {
        if (keys.isEmpty() || node == null) {
            return;
        }

        if (running) {
            time += dt * speed;
        }

        float total = length();

        if (keys.size() < 2 || total <= 0.0f) {
            place(node, keys.get(0).position);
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
        while (next < keys.size() - 1 && keys.get(next).time < time) {
            next++;
        }

        Key from = keys.get(next - 1);
        Key to = keys.get(next);
        float span = to.time - from.time;
        float blend = span > 0.0f ? (time - from.time) / span : 0.0f;

        blend = Math.min(Math.max(blend, 0.0f), 1.0f);
        blend = blend * blend * (3.0f - 2.0f * blend);

        place(node, from.position.add(to.position.subtract(from.position).mul(blend)));
    }

    private static void place(Node node, Vertex position) {
        node.position(position.x, position.y, position.z);
    }
}
