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

    private final Map<Node, float[]> nodes = new IdentityHashMap<>();
    private final Map<Light, float[]> lights = new IdentityHashMap<>();
    private final Map<Node, Boolean> seen = new IdentityHashMap<>();
    private final Map<Light, Boolean> lit = new IdentityHashMap<>();
    private boolean started;

    public void reset() {
        nodes.clear();
        lights.clear();
        started = false;
    }

    public int watch(List<Node> all, List<Light> lamps, Mark mark) {
        int changes = 0;
        seen.clear();
        lit.clear();

        for (Node node : all) {
            if (node.mesh == null || node.skinned() || node.material != null && node.material.transparent()) {
                continue;
            }

            seen.put(node, Boolean.TRUE);
            float[] before = nodes.get(node);
            int version = node.changes();

            if (before != null && (int) before[4] == version) {
                continue;
            }

            Vertex center = node.center();
            float radius = node.boundingRadius();
            float[] now = { center.x, center.y, center.z, radius, version };

            if (radius >= SMALLEST && started) {
                if (before != null) {
                    mark.around(new Vertex(before[0], before[1], before[2]), before[3]);
                }
                mark.around(center, radius);
                changes++;
            }
            nodes.put(node, now);
        }

        Iterator<Map.Entry<Node, float[]>> gone = nodes.entrySet().iterator();

        while (gone.hasNext()) {
            Map.Entry<Node, float[]> entry = gone.next();

            if (!seen.containsKey(entry.getKey())) {
                float[] old = entry.getValue();

                if (old[3] >= SMALLEST) {
                    mark.around(new Vertex(old[0], old[1], old[2]), old[3]);
                    changes++;
                }
                gone.remove();
            }
        }

        for (Light light : lamps) {
            lit.put(light, Boolean.TRUE);
            float[] now = state(light);
            float[] before = lights.get(light);

            if (before == null || differs(before, now)) {
                if (started) {
                    if (before != null && before[7] > 0.0f) {
                        mark.around(new Vertex(before[0], before[1], before[2]), before[6]);
                    }
                    if (now[7] > 0.0f) {
                        mark.around(light.position, light.range);
                    }
                    changes++;
                }
                lights.put(light, now);
            }
        }

        Iterator<Map.Entry<Light, float[]>> dark = lights.entrySet().iterator();

        while (dark.hasNext()) {
            Map.Entry<Light, float[]> entry = dark.next();

            if (!lit.containsKey(entry.getKey())) {
                float[] old = entry.getValue();

                if (old[7] > 0.0f) {
                    mark.around(new Vertex(old[0], old[1], old[2]), old[6]);
                    changes++;
                }
                dark.remove();
            }
        }

        started = true;
        return changes;
    }

    private static float[] state(Light light) {
        float on = light.enabled && light.intensity > 0.0f && light.range > 0.0f ? 1.0f : 0.0f;
        return new float[] { light.position.x, light.position.y, light.position.z,
                light.color.x * light.intensity, light.color.y * light.intensity, light.color.z * light.intensity,
                light.range, on, light.direction.x, light.direction.y, light.direction.z, light.angle,
                light.spot() ? 1.0f : 0.0f };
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
