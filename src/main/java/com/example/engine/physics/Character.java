package com.example.engine.physics;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;

public class Character {
    public float radius = 0.35f;
    public float height = 1.75f;
    public float stepHeight = 0.35f;
    public float slopeLimit = 50.0f;
    public float push = 1.0f;
    public float weight = 80.0f;

    public boolean onGround;
    public final Vertex groundNormal = new Vertex(0, 1, 0);
    public RigidBody ground;
    public boolean hitWall;

    private final RigidBody probe;
    private final Contacts contacts = new Contacts();
    private final List<RigidBody> owners = new ArrayList<>();
    private float madeRadius;
    private float madeHeight;
    private float wallHeight;
    private boolean landing;

    public Character() {
        probe = new RigidBody(0.0f);
        probe.type = RigidBody.Type.KINEMATIC;
        probe.group = RigidBody.CHARACTER;
    }

    private void shape() {
        if (radius == madeRadius && height == madeHeight) {
            return;
        }
        probe.parts.clear();
        probe.add(Shape.capsule(radius, Math.max(height, radius * 2.0f)), new Vertex(), new com.example.engine.math.Rotation());
        madeRadius = radius;
        madeHeight = height;
    }

    public Vertex move(PhysicsWorld world, Vertex feet, Vertex velocity, float dt) {
        shape();
        boolean wasGround = onGround;
        RigidBody carrier = ground;
        Vertex pos = feet.copy();

        if (wasGround && carrier != null && carrier.type != RigidBody.Type.STATIC && carrier.world == world) {
            Vertex carried = carrier.velocityAt(pos).mul(dt);
            pos = pos.add(carried);
        }

        onGround = false;
        ground = null;
        hitWall = false;
        wallHeight = Float.MAX_VALUE;

        Vertex motion = velocity.mul(dt);
        Vertex flat = new Vertex(motion.x, 0.0f, motion.z);
        Vertex start = pos.copy();
        Vertex saved = velocity.copy();
        pos = slide(world, pos, flat, velocity);
        float wanted = flat.length();

        if (wasGround && hitWall && wallHeight < stepHeight && wanted > 1e-4f) {
            Vertex walked = pos;
            Vertex keep = velocity.copy();
            boolean groundWalked = onGround;
            RigidBody groundBodyWalked = ground;
            velocity.set(saved);
            Vertex stepped = climb(world, start, flat, velocity);

            if (stepped != null && horizontal(stepped, start) > horizontal(walked, start) + 0.002f) {
                pos = stepped;
            } else {
                pos = walked;
                velocity.set(keep);
                onGround = groundWalked;
                ground = groundBodyWalked;
            }
        }

        boolean flatGround = onGround;
        pos = slide(world, pos, new Vertex(0.0f, motion.y, 0.0f), velocity);
        onGround |= flatGround && motion.y <= 0.0f;

        if (!onGround && wasGround && velocity.y <= 0.0f) {
            Vertex before = pos;
            Vertex dropped = slide(world, pos, new Vertex(0.0f, -stepHeight - 0.02f, 0.0f), new Vertex(velocity.x, 0, velocity.z));

            if (onGround) {
                pos = dropped;
                velocity.y = 0.0f;
            } else {
                pos = before;
            }
        }

        float middle = Math.max(height, radius * 2.0f) * 0.5f;
        world.lease(probe);
        probe.velocity.set(0, 0, 0);
        probe.position.set(pos.x, pos.y + middle, pos.z);
        probe.refresh();
        return pos;
    }

    public RigidBody body() {
        return probe;
    }

    private static float horizontal(Vertex a, Vertex b) {
        float dx = a.x - b.x;
        float dz = a.z - b.z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    private Vertex climb(PhysicsWorld world, Vertex start, Vertex flat, Vertex velocity) {
        Vertex up = slide(world, start, new Vertex(0.0f, stepHeight, 0.0f), new Vertex());
        float lifted = up.y - start.y;

        if (lifted < stepHeight * 0.5f) {
            return null;
        }

        Vertex across = slide(world, up, flat, velocity);
        onGround = false;
        landing = true;
        Vertex down = slide(world, across, new Vertex(0.0f, -lifted - 0.02f, 0.0f), new Vertex());
        landing = false;

        if (down.y - start.y > stepHeight + 0.01f) {
            return null;
        }
        if (onGround) {
            return down;
        }

        Vertex ahead = flat.normalize().mul(radius * 0.9f);
        Vertex from = new Vertex(down.x + ahead.x, start.y + stepHeight + 0.05f, down.z + ahead.z);
        PhysicsHit hit = world.raycast(from, new Vertex(0, -1, 0), stepHeight + 0.1f);
        float walkable = (float) Math.cos(Math.toRadians(slopeLimit));

        if (hit.hit && hit.normal.y >= walkable && hit.point.y - start.y > 0.02f && hit.point.y - start.y <= stepHeight + 0.01f) {
            onGround = true;
            ground = hit.body;
            groundNormal.set(hit.normal);
            return down;
        }
        return null;
    }

    private Vertex slide(PhysicsWorld world, Vertex pos, Vertex motion, Vertex velocity) {
        float length = motion.length();
        int steps = Math.max(1, (int) Math.ceil(length / (radius * 0.4f)));
        Vertex step = motion.mul(1.0f / steps);

        for (int i = 0; i < steps; i++) {
            pos = pos.add(step);
            pos = resolve(world, pos, velocity, step);
        }
        return pos;
    }

    private Vertex resolve(PhysicsWorld world, Vertex pos, Vertex velocity, Vertex step) {
        boolean level = step.y == 0.0f && (step.x != 0.0f || step.z != 0.0f);
        float walkable = (float) Math.cos(Math.toRadians(slopeLimit));
        float middle = Math.max(height, radius * 2.0f) * 0.5f;

        for (int iteration = 0; iteration < 4; iteration++) {
            probe.position.set(pos.x, pos.y + middle, pos.z);
            probe.refresh();
            contacts.clear();
            owners.clear();
            world.touching(probe.parts.get(0), contacts, owners, 0.01f);

            float deepest = 0.0f;
            int pick = -1;

            for (int i = 0; i < contacts.count; i++) {
                Vertex m = contacts.normal(i).negate();
                float depth = contacts.depth(i);

                if (m.y >= walkable && depth > -0.01f) {
                    onGround = true;
                    groundNormal.set(m);
                    ground = owners.get(i);
                }
                if (depth > deepest) {
                    deepest = depth;
                    pick = i;
                }
            }

            if (pick < 0) {
                break;
            }

            Vertex m = contacts.normal(pick).negate();
            float depth = contacts.depth(pick);
            RigidBody other = owners.get(pick);

            if (other.dynamic()) {
                Vertex away = new Vertex(-m.x, 0.0f, -m.z).normalize();
                float speed = new Vertex(velocity.x, 0.0f, velocity.z).dot(away);

                if (speed > 0.0f && away.lengthSquared() > 0.5f) {
                    float share = Math.min(2.0f * weight / (weight + other.mass()), 1.0f) * push;
                    float missing = speed * share - other.velocity.dot(away);

                    if (missing > 0.0f) {
                        other.push(away.mul(missing * other.mass()), contacts.point(pick));
                    }
                }
            }

            if (m.y >= walkable || (landing && m.y > 0.1f)) {
                pos = new Vertex(pos.x, pos.y + Math.min(depth / m.y, depth * 10.0f), pos.z);

                if (velocity.y < 0.0f) {
                    velocity.y = 0.0f;
                }
                continue;
            }

            if (m.y < -0.5f && velocity.y > 0.0f) {
                velocity.y = 0.0f;
            }

            if (Math.abs(m.y) < walkable) {
                hitWall = true;
                wallHeight = Math.min(wallHeight, contacts.point(pick).y - pos.y);
            }

            if (level && m.y > 0.0f) {
                Vertex side = new Vertex(m.x, 0.0f, m.z);
                float length = side.length();

                if (length > 1e-3f) {
                    m = side.mul(1.0f / length);
                    depth = depth / length;
                }
            }

            pos = pos.add(m.mul(depth));
            float into = velocity.dot(m);

            if (into < 0.0f) {
                velocity.set(velocity.subtract(m.mul(into)));
            }
        }
        return pos;
    }
}
