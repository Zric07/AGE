package com.example.engine.render;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.example.engine.math.Vertex;
import com.example.engine.scene.Light;
import com.example.engine.scene.Node;

public final class SceneWatch {
    public static final float SMALLEST = 0.5f;

    public interface Mark {
        void around(Vertex center, float radius);
    }

    private static final class Seen {
        float x;
        float y;
        float z;
        float radius;
        int version;
        long stamp;
    }

    private static final class Lit {
        final float[] state = new float[13];
        long stamp;
    }

    private final Map<Node, Seen> nodes = new IdentityHashMap<>();
    private final Map<Light, Lit> lights = new IdentityHashMap<>();
    private final float[] now = new float[13];
    private long stamp;
    private boolean started;

    public void reset() {
        nodes.clear();
        lights.clear();
        started = false;
    }

    public int watch(List<Node> all, List<Light> lamps, Mark mark) {
        int changes = 0;
        int tracked = 0;
        stamp++;

        for (int i = 0; i < all.size(); i++) {
            Node node = all.get(i);

            if (node.mesh == null || node.skinned() || node.material != null && node.material.transparent()) {
                continue;
            }

            Seen before = nodes.get(node);
            int version = node.changes();
            tracked++;

            if (before != null && before.version == version) {
                before.stamp = stamp;
                continue;
            }

            Vertex center = node.center();
            float radius = node.boundingRadius();

            if (radius >= SMALLEST && started) {
                if (before != null) {
                    mark.around(new Vertex(before.x, before.y, before.z), before.radius);
                }
                mark.around(center, radius);
                changes++;
            }

            if (before == null) {
                before = new Seen();
                nodes.put(node, before);
            }
            before.x = center.x;
            before.y = center.y;
            before.z = center.z;
            before.radius = radius;
            before.version = version;
            before.stamp = stamp;
        }

        if (nodes.size() > tracked) {
            Iterator<Seen> gone = nodes.values().iterator();

            while (gone.hasNext()) {
                Seen old = gone.next();

                if (old.stamp != stamp) {
                    if (old.radius >= SMALLEST) {
                        mark.around(new Vertex(old.x, old.y, old.z), old.radius);
                        changes++;
                    }
                    gone.remove();
                }
            }
        }

        for (int i = 0; i < lamps.size(); i++) {
            Light light = lamps.get(i);
            state(light, now);
            Lit before = lights.get(light);

            if (before == null || differs(before.state, now)) {
                if (started) {
                    if (before != null && before.state[7] > 0.0f) {
                        mark.around(new Vertex(before.state[0], before.state[1], before.state[2]), before.state[6]);
                    }
                    if (now[7] > 0.0f) {
                        mark.around(light.position, light.range);
                    }
                    changes++;
                }
                if (before == null) {
                    before = new Lit();
                    lights.put(light, before);
                }
                System.arraycopy(now, 0, before.state, 0, now.length);
            }
            before.stamp = stamp;
        }

        if (lights.size() > lamps.size()) {
            Iterator<Lit> dark = lights.values().iterator();

            while (dark.hasNext()) {
                Lit old = dark.next();

                if (old.stamp != stamp) {
                    if (old.state[7] > 0.0f) {
                        mark.around(new Vertex(old.state[0], old.state[1], old.state[2]), old.state[6]);
                        changes++;
                    }
                    dark.remove();
                }
            }
        }

        started = true;
        return changes;
    }

    private static void state(Light light, float[] into) {
        float on = light.enabled && light.intensity > 0.0f && light.range > 0.0f ? 1.0f : 0.0f;
        into[0] = light.position.x;
        into[1] = light.position.y;
        into[2] = light.position.z;
        into[3] = light.color.x * light.intensity;
        into[4] = light.color.y * light.intensity;
        into[5] = light.color.z * light.intensity;
        into[6] = light.range;
        into[7] = on;
        into[8] = light.direction.x;
        into[9] = light.direction.y;
        into[10] = light.direction.z;
        into[11] = light.angle;
        into[12] = light.spot() ? 1.0f : 0.0f;
    }

    private static boolean differs(float[] a, float[] b) {
        float dx = a[0] - b[0];
        float dy = a[1] - b[1];
        float dz = a[2] - b[2];

        if (dx * dx + dy * dy + dz * dz > 0.01f || a[7] != b[7] || a[12] != b[12]) {
            return true;
        }

        float before = a[3] + a[4] + a[5];
        float after = b[3] + b[4] + b[5];

        if (Math.abs(before - after) > 0.05f * Math.max(before, 0.01f)) {
            return true;
        }
        for (int c = 3; c < 6; c++) {
            if (Math.abs(a[c] - b[c]) > 0.08f * Math.max(Math.max(a[c], b[c]), 0.05f)) {
                return true;
            }
        }
        if (Math.abs(a[6] - b[6]) > 0.05f * Math.max(a[6], 0.1f)) {
            return true;
        }
        return b[12] > 0.0f && (Math.abs(a[8] * b[8] + a[9] * b[9] + a[10] * b[10]) < 0.995f
                || Math.abs(a[11] - b[11]) > 0.5f);
    }
}
