package com.example.engine.world;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.Water;

public class Physics {
    public float gravity = -18.0f;
    public float groundFriction = 10.0f;
    public float airFriction = 0.6f;
    public float terminalSpeed = 55.0f;

    public Terrain terrain;
    public List<Water> waters = new ArrayList<>();
    public float buoyancy = 1.15f;
    public float waterDrag = 2.5f;

    private static final int SPHERES_PER_BODY = 3;
    private static final float GROUND_SLOPE = 0.5f;

    public void step(Body body, List<Collider> colliders, float dt) {
        body.submerged = submerged(body);

        if (body.gravity) {
            body.velocity.y += gravity * (1.0f - buoyancy * body.submerged) * dt;

            if (body.velocity.y < -terminalSpeed) {
                body.velocity.y = -terminalSpeed;
            }
        }

        applyFriction(body, dt);

        if (body.submerged > 0.0f) {
            float damping = Math.max(0.0f, 1.0f - waterDrag * body.submerged * dt);
            body.velocity = body.velocity.mul(damping);
        }

        body.position = body.position.add(body.velocity.mul(dt));
        body.onGround = false;

        resolve(body, colliders);
        ground(body);
    }

    public float submerged(Body body) {
        for (Water water : waters) {
            float depth = water.depth(body.position);

            if (depth > 0.0f) {
                return Math.min(depth / body.height, 1.0f);
            }
        }
        return 0.0f;
    }

    private void ground(Body body) {
        if (terrain == null || !terrain.endless && !terrain.map.inside(body.position.x, body.position.z)) {
            return;
        }

        float floor = terrain.height(body.position.x, body.position.z);

        if (body.position.y >= floor) {
            return;
        }

        Vertex normal = terrain.normal(body.position.x, body.position.z);
        body.position = new Vertex(body.position.x, floor, body.position.z);

        if (normal.y > GROUND_SLOPE) {
            body.onGround = true;

            if (body.velocity.y < 0.0f) {
                body.velocity.y = 0.0f;
            }
            return;
        }

        float into = body.velocity.dot(normal);

        if (into < 0.0f) {
            body.velocity = body.velocity.subtract(normal.mul(into));
        }
    }

    private void applyFriction(Body body, float dt) {
        float friction = body.onGround ? groundFriction : airFriction;
        float damping = Math.max(0.0f, 1.0f - friction * dt);

        body.velocity.x *= damping;
        body.velocity.z *= damping;
    }

    private void resolve(Body body, List<Collider> colliders) {
        for (int pass = 0; pass < 2; pass++) {
            for (Collider collider : colliders) {
                if (!collider.solid) {
                    continue;
                }

                for (int i = 0; i < SPHERES_PER_BODY; i++) {
                    Vertex sample = samplePoint(body, i);
                    Vertex push = collider.resolve(sample, body.radius);

                    if (push.length() == 0.0f) {
                        continue;
                    }

                    body.position = body.position.add(push);
                    absorb(body, push);
                }
            }
        }
    }

    private void absorb(Body body, Vertex push) {
        Vertex direction = push.normalize();

        if (direction.y > GROUND_SLOPE) {
            body.onGround = true;

            if (body.velocity.y < 0.0f) {
                body.velocity.y = 0.0f;
            }
            return;
        }

        if (direction.y < -GROUND_SLOPE && body.velocity.y > 0.0f) {
            body.velocity.y = 0.0f;
            return;
        }

        float into = body.velocity.dot(direction);

        if (into < 0.0f) {
            body.velocity = body.velocity.subtract(direction.mul(into));
        }
    }

    private Vertex samplePoint(Body body, int index) {
        float bottom = body.radius;
        float top = body.height - body.radius;
        float t = (float) index / (SPHERES_PER_BODY - 1);

        return new Vertex(body.position.x,
                body.position.y + bottom + (top - bottom) * t,
                body.position.z);
    }
}
