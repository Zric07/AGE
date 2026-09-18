package com.example.net;

import com.example.math.Vertex;

public class Peer {
    public final String id;

    public String name = "";
    public String room = "Lobby";
    public Vertex position = new Vertex(0, 0, 0);
    public float yaw;
    public float silence;

    private Vertex from = new Vertex(0, 0, 0);
    private Vertex to = new Vertex(0, 0, 0);
    private float fromYaw;
    private float toYaw;
    private float elapsed;
    private boolean started;

    public Peer(String id) {
        this.id = id;
    }

    public Vertex target() {
        return to;
    }

    public void arrive(Vertex where, float yaw) {
        if (!started) {
            started = true;
            position = where;
            this.yaw = yaw;
            from = where;
            to = where;
            fromYaw = yaw;
            toYaw = yaw;
            return;
        }

        from = position;
        fromYaw = this.yaw;
        to = where;
        toYaw = fromYaw + shortest(fromYaw, yaw);
        elapsed = 0.0f;
    }

    public void advance(float dt, float span) {
        if (!started) {
            return;
        }

        elapsed += dt;

        float blend = span <= 0.0f ? 1.0f : Math.min(elapsed / span, 1.0f);

        position = from.add(to.subtract(from).mul(blend));
        yaw = fromYaw + (toYaw - fromYaw) * blend;
    }

    private static float shortest(float from, float to) {
        float step = (to - from) % 360.0f;

        if (step > 180.0f) {
            step -= 360.0f;
        }
        if (step < -180.0f) {
            step += 360.0f;
        }

        return step;
    }

    @Override
    public String toString() {
        return name.isEmpty() ? id : name;
    }
}
