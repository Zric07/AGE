package com.example.game.night;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

class Avatars {
    private final Scene scene;
    private final Map<String, Node> nodes = new HashMap<>();

    Avatars(Scene scene) {
        this.scene = scene;
    }

    void update(Match match) {
        for (Participant other : match.players()) {
            if (shown(match, other)) {
                Node node = nodes.computeIfAbsent(other.id, id -> create(other));

                node.position(other.position.x, other.position.y + 0.9f, other.position.z);
                node.rotation(0.0f, other.yaw, 0.0f);
            }
        }

        Iterator<Map.Entry<String, Node>> walk = nodes.entrySet().iterator();

        while (walk.hasNext()) {
            Map.Entry<String, Node> entry = walk.next();
            Participant other = match.player(entry.getKey());

            if (other == null || !shown(match, other)) {
                entry.getValue().mesh.destroy();
                scene.remove(entry.getValue());
                walk.remove();
            }
        }
    }

    void forget() {
        nodes.clear();
    }

    private static boolean shown(Match match, Participant other) {
        return match.phase() == Match.Phase.HUNT && !other.local && other.alive;
    }

    private Node create(Participant other) {
        Material skin = other.monster()
                ? new Material(new Vertex(0.26f, 0.03f, 0.04f), 0.0f, 0.82f).specular(0.20f)
                : new Material(new Vertex(0.30f, 0.36f, 0.46f), 0.0f, 0.82f).specular(0.16f);

        return scene.add(Mesh.capsule(1.7f, 0.34f, 12, 6), skin).name(other.id);
    }
}
