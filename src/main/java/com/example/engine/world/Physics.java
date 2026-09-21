package com.example.engine.world;

import java.util.List;

import com.example.engine.math.Vertex;

public class Physics {
    public float gravity = -18.0f;
    public float groundFriction = 10.0f;
    public float airFriction = 0.6f;
    public float terminalSpeed = 55.0f;

    private static final int SPHERES_PER_BODY = 3;
    private static final float GROUND_SLOPE = 0.5f;

    public void step(Body body, List<Collider> colliders, float dt) {
        if (body.gravity) {
            body.velocity.y += gravity * dt;

            if (body.velocity.y < -terminalSpeed) {
                body.velocity.y = -terminalSpeed;
            }
        }

        applyFriction(body, dt);

        body.position = body.position.add(body.velocity.mul(dt));
        body.onGround = false;

        resolve(body, colliders);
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
