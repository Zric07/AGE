package com.example.engine.nav;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;

public final class NavAgent {
    public float replan = 0.5f;
    public float reach = 0.35f;
    public float moved = 0.75f;

    private final List<Vertex> corners = new ArrayList<>();
    private final Vertex goal = new Vertex();
    private int next;
    private float timer;
    private boolean planned;
    private boolean complete;

    public void clear() {
        corners.clear();
        planned = false;
        next = 0;
    }

    public List<Vertex> path() {
        return corners;
    }

    public boolean complete() {
        return complete;
    }

    public boolean arrived(Vertex position) {
        return planned && complete && flat(position, goal) < reach;
    }

    public Vertex steer(NavMesh mesh, Vertex position, Vertex target, float dt) {
        if (mesh == null) {
            return target;
        }

        timer -= dt;

        if (!planned || timer <= 0.0f && (flat(goal, target) > moved || corners.isEmpty())) {
            plan(mesh, position, target);
        }

        if (corners.isEmpty()) {
            return target;
        }

        while (next < corners.size() - 1 && flat(position, corners.get(next)) < reach) {
            next++;
        }

        if (next < corners.size() - 1 && mesh.clear(position, corners.get(next + 1))) {
            next++;
        }

        return corners.get(next);
    }

    private void plan(NavMesh mesh, Vertex position, Vertex target) {
        complete = mesh.find(position, target, corners);
        goal.set(target);
        next = corners.size() > 1 ? 1 : 0;
        timer = replan;
        planned = true;
    }

    private static float flat(Vertex a, Vertex b) {
        float dx = a.x - b.x;
        float dz = a.z - b.z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }
}
