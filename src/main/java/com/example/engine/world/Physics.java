package com.example.engine.world;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.example.engine.math.Vertex;
import com.example.engine.physics.Character;
import com.example.engine.physics.Controller;
import com.example.engine.physics.PhysicsWorld;
import com.example.engine.physics.RigidBody;
import com.example.engine.physics.Shape;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.Water;

public class Physics {
    public float gravity = -18.0f;
    public float groundFriction = 10.0f;
    public float airFriction = 0.6f;
    public float terminalSpeed = 55.0f;
    public float stepHeight = 0.35f;
    public float slopeLimit = 50.0f;

    public Terrain terrain;
    public List<Water> waters = new ArrayList<>();
    public float buoyancy = 1.15f;
    public float waterDrag = 2.5f;
    public float waterDensity = 1000.0f;

    public final PhysicsWorld dynamics = new PhysicsWorld();

    private final Map<Collider, RigidBody> proxies = new IdentityHashMap<>();
    private final Map<Collider, Boolean> seen = new IdentityHashMap<>();
    private RigidBody ground;
    private Terrain groundOf;
    private int syncedStep = -1;
    private boolean prepared;

    public Physics() {
        dynamics.add((Controller) (world, dt) -> floating(dt));
    }

    public void prepare(List<Collider> colliders, float dt) {
        sync(colliders, dt);
        prepared = true;
    }

    public void finish() {
        prepared = false;
    }

    public void clear() {
        dynamics.clear();
        dynamics.add((Controller) (world, dt) -> floating(dt));
        proxies.clear();
        ground = null;
        groundOf = null;
    }

    public RigidBody proxy(Collider collider) {
        return proxies.get(collider);
    }

    public void step(Body body, List<Collider> colliders, float dt) {
        if (!prepared) {
            sync(colliders, dt);
        }

        body.submerged = submerged(body);

        if (body.gravity) {
            body.velocity.y += gravity * (1.0f - buoyancy * body.submerged) * dt;

            if (body.velocity.y < -terminalSpeed) {
                body.velocity.y = -terminalSpeed;
            }
        }

        if (!body.driven) {
            float friction = body.onGround ? groundFriction : airFriction;
            float damping = Math.max(0.0f, 1.0f - friction * dt);
            body.velocity.x *= damping;
            body.velocity.z *= damping;
        }

        if (body.submerged > 0.0f) {
            body.velocity = body.velocity.mul(Math.max(0.0f, 1.0f - waterDrag * body.submerged * dt));
        }

        Character character = body.character;
        character.radius = body.radius;
        character.height = body.height;
        character.stepHeight = stepHeight;
        character.slopeLimit = slopeLimit;
        character.onGround = body.onGround;

        body.position = character.move(dynamics, body.position, body.velocity, dt);
        body.onGround = character.onGround;
        floor(body);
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

    private void floor(Body body) {
        if (terrain == null || !terrain.endless && !terrain.map.inside(body.position.x, body.position.z)) {
            return;
        }

        float floor = terrain.height(body.position.x, body.position.z);

        if (body.position.y < floor - 0.05f) {
            body.position = new Vertex(body.position.x, floor, body.position.z);

            if (body.velocity.y < 0.0f) {
                body.velocity.y = 0.0f;
            }
            body.onGround = terrain.normal(body.position.x, body.position.z).y > 0.5f;
        }
    }

    private void sync(List<Collider> colliders, float dt) {
        boolean stepped = dynamics.steps() != syncedStep;
        syncedStep = dynamics.steps();
        seen.clear();

        for (Collider collider : colliders) {
            if (!collider.solid || collider.trigger) {
                continue;
            }
            seen.put(collider, Boolean.TRUE);
            RigidBody proxy = proxies.get(collider);

            if (proxy != null && !fits(proxy, collider)) {
                dynamics.remove(proxy);
                proxy = null;
            }
            if (proxy == null) {
                Shape shape = collider.shape == Collider.Shape.SPHERE ? Shape.sphere(collider.radius)
                        : Shape.box(collider.halfSize.x, collider.halfSize.y, collider.halfSize.z);
                proxy = new RigidBody(shape, 0.0f).at(collider.center.x, collider.center.y, collider.center.z);
                proxy.name = collider.name;
                proxy.owner = collider;
                proxies.put(collider, proxy);
                dynamics.add(proxy);
                continue;
            }

            Vertex delta = collider.center.subtract(proxy.position);

            if (delta.lengthSquared() > 1e-12f) {
                proxy.type = RigidBody.Type.KINEMATIC;

                if (stepped && dt > 0.0f && delta.length() < 5.0f) {
                    proxy.velocity.set(delta.mul(1.0f / dt));
                } else {
                    proxy.velocity.set(0, 0, 0);
                    proxy.at(collider.center.x, collider.center.y, collider.center.z);
                }
            } else if (proxy.type == RigidBody.Type.KINEMATIC) {
                proxy.velocity.set(0, 0, 0);
            }
        }

        Iterator<Map.Entry<Collider, RigidBody>> it = proxies.entrySet().iterator();

        while (it.hasNext()) {
            Map.Entry<Collider, RigidBody> entry = it.next();

            if (!seen.containsKey(entry.getKey())) {
                dynamics.remove(entry.getValue());
                it.remove();
            }
        }

        if (terrain != groundOf) {
            if (ground != null) {
                dynamics.remove(ground);
                ground = null;
            }
            if (terrain != null) {
                ground = dynamics.add(new RigidBody(Shape.terrain(terrain.map), 0.0f));
                ground.name = "Gelaende";
            }
            groundOf = terrain;
        }
    }

    private static boolean fits(RigidBody proxy, Collider collider) {
        Shape shape = proxy.shape();

        if (collider.shape == Collider.Shape.SPHERE) {
            return shape.kind == Shape.Kind.SPHERE && shape.radius == collider.radius;
        }
        return shape.kind == Shape.Kind.BOX && shape.half.x == collider.halfSize.x && shape.half.y == collider.halfSize.y
                && shape.half.z == collider.halfSize.z;
    }

    private void floating(float dt) {
        if (waters.isEmpty()) {
            return;
        }

        for (RigidBody body : dynamics.bodies()) {
            if (!body.dynamic() || body.sleeping()) {
                continue;
            }

            float[] box = body.bounds();

            for (Water water : waters) {
                if (!water.covers(body.position.x, body.position.z)) {
                    continue;
                }

                float tall = Math.max(box[4] - box[1], 1e-3f);
                float share = Math.min(Math.max((water.height - box[1]) / tall, 0.0f), 1.0f);

                if (share <= 0.0f) {
                    break;
                }

                float lift = waterDensity * -dynamics.gravity.y * body.volume() * share;
                body.force(new Vertex(0, lift, 0));
                body.force(body.velocity.mul(-body.mass() * 1.5f * share));
                body.spin.set(body.spin.mul(Math.max(0.0f, 1.0f - 1.5f * share * dt)));
                break;
            }
        }
    }
}
