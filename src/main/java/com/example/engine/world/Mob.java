package com.example.engine.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.example.engine.ai.Brain;
import com.example.engine.ai.Tree;
import com.example.engine.math.Vertex;
import com.example.engine.model.Actor;
import com.example.engine.nav.NavAgent;
import com.example.engine.nav.NavMesh;
import com.example.engine.scene.Node;

public class Mob {
    public enum State { IDLE, PATROL, CHASE, SEARCH, FLEE, ATTACK, DEAD }

    public interface Behaviour {
        void update(Mob mob, World world, float dt);
    }

    public interface Strike {
        void hit(Mob mob, float damage);
    }

    public final Body body = new Body();
    public final NavAgent agent = new NavAgent();

    public String name = "Mob";
    public float speed = 2.0f;
    public float health = 10.0f;
    public Node node;
    public Actor actor;

    public State state = State.IDLE;
    public float sightRange = 12.0f;
    public float sightAngle = 70.0f;
    public float attackRange = 1.6f;
    public float damage = 12.0f;
    public float attackDelay = 1.0f;
    public float facing;
    public float personalSpace = 0.4f;

    private final List<Vertex> path = new ArrayList<>();
    private int waypoint;

    private final List<Vertex> route = new ArrayList<>();
    private int routeStep;
    private float replan;

    private Behaviour behaviour;
    private Brain brain;
    private Strike strike;
    private float attackTimer;

    public Mob(float x, float y, float z) {
        body.position = new Vertex(x, y, z);
        body.radius = 0.4f;
        body.height = 1.4f;
    }

    public Mob name(String name) {
        this.name = name;
        return this;
    }

    public Mob show(Node node) {
        this.node = node;
        return this;
    }

    public Mob show(Actor actor) {
        this.actor = actor;
        return this;
    }

    public Mob behaviour(Behaviour behaviour) {
        this.behaviour = behaviour;
        return this;
    }

    public Mob brain(Tree tree) {
        brain = tree == null ? null : tree.brain(this);
        return this;
    }

    public Brain brain() {
        return brain;
    }

    public Mob onAttack(Strike strike) {
        this.strike = strike;
        return this;
    }

    public Mob patrol(Vertex... points) {
        path.clear();
        Collections.addAll(path, points);
        waypoint = 0;

        state = path.isEmpty() ? State.IDLE : State.PATROL;
        return this;
    }

    public Vertex forward() {
        float radians = (float) Math.toRadians(facing);
        return new Vertex((float) Math.sin(radians), 0.0f, (float) -Math.cos(radians));
    }

    public boolean sees(Vertex target) {
        Vertex toTarget = flat(target);
        float distance = toTarget.length();

        if (distance > sightRange) {
            return false;
        }
        if (distance < 0.001f) {
            return true;
        }

        float angle = (float) Math.toDegrees(Math.acos(
                Math.min(1.0f, Math.max(-1.0f, forward().dot(toTarget.mul(1.0f / distance))))));

        return angle <= sightAngle * 0.5f;
    }

    public float distanceTo(Vertex target) {
        return flat(target).length();
    }

    private Vertex flat(Vertex target) {
        return new Vertex(target.x - body.position.x, 0.0f, target.z - body.position.z);
    }

    public void think(World world, Vertex target, float dt) {
        if (!alive()) {
            state = State.DEAD;
            return;
        }

        if (brain != null) {
            brain.memory.set(MobTasks.WORLD, world);
            brain.memory.set(MobTasks.TARGET, target);
            brain.update(dt);
            return;
        }

        float distance = distanceTo(target);

        switch (state) {
            case IDLE:
            case PATROL:
                if (sees(target)) {
                    state = State.CHASE;
                } else if (!path.isEmpty()) {
                    followPath(dt);
                }
                break;

            case CHASE:
                if (distance <= attackRange) {
                    state = State.ATTACK;
                } else if (distance > sightRange * 1.4f) {
                    state = path.isEmpty() ? State.IDLE : State.PATROL;
                } else {
                    chase(world, target, dt);
                }
                break;

            case ATTACK:
                if (distance > attackRange * 1.3f) {
                    state = State.CHASE;
                } else {
                    attack(dt);
                }
                break;

            default:
                break;
        }
    }

    public void chase(World world, Vertex target, float dt) {
        NavMesh mesh = world.navMesh();

        if (mesh != null) {
            walkTowards(agent.steer(mesh, body.position, target, dt), dt);
            return;
        }

        PathFinder finder = world.pathFinder();

        if (finder == null) {
            walkTowards(target, dt);
            return;
        }

        replan -= dt;

        if (replan <= 0.0f || route.isEmpty()) {
            replan = 0.5f;
            routeStep = 0;
            route.clear();
            route.addAll(finder.find(body.position, target, body.position.y));
        }

        if (route.isEmpty()) {
            walkTowards(target, dt);
            return;
        }

        while (routeStep < route.size() - 1 && distanceTo(route.get(routeStep)) < 0.6f) {
            routeStep++;
        }

        walkTowards(route.get(routeStep), dt);
    }

    boolean patrols() {
        return !path.isEmpty();
    }

    void followPath(float dt) {
        Vertex goal = path.get(waypoint);

        if (distanceTo(goal) < 0.4f) {
            waypoint = (waypoint + 1) % path.size();
            goal = path.get(waypoint);
        }

        walkTowards(goal, dt);
    }

    public void face(Vertex target) {
        Vertex toTarget = flat(target);

        if (toTarget.length() > 0.001f) {
            facing = (float) Math.toDegrees(Math.atan2(toTarget.x, -toTarget.z));
        }
    }

    public void walkTowards(Vertex target, float dt) {
        Vertex toTarget = flat(target);
        float distance = toTarget.length();

        if (distance < 0.05f) {
            return;
        }

        Vertex wanted = toTarget.mul(speed / distance);

        float blend = Math.min(dt * 8.0f, 1.0f);

        body.velocity.x += (wanted.x - body.velocity.x) * blend;
        body.velocity.z += (wanted.z - body.velocity.z) * blend;

        facing = (float) Math.toDegrees(Math.atan2(toTarget.x, -toTarget.z));
    }

    private void keepApart(World world, float dt) {
        float blend = Math.min(dt * 8.0f, 1.0f);

        for (Mob other : world.mobs()) {
            if (other == this || !other.alive()) {
                continue;
            }

            float dx = body.position.x - other.body.position.x;
            float dz = body.position.z - other.body.position.z;
            float room = body.radius + other.body.radius + personalSpace;
            float squared = dx * dx + dz * dz;

            if (squared >= room * room || squared < 1e-8f) {
                continue;
            }

            float distance = (float) Math.sqrt(squared);
            float push = (room - distance) / room * speed * blend;

            body.velocity.x += dx / distance * push;
            body.velocity.z += dz / distance * push;
        }
    }

    public boolean alive() {
        return health > 0.0f;
    }

    public void hurt(float amount) {
        health -= amount;

        if (!alive()) {
            state = State.DEAD;
        }
    }

    void attack(float dt) {
        attackTimer -= dt;

        if (attackTimer > 0.0f) {
            return;
        }

        attackTimer = attackDelay;

        if (strike != null) {
            strike.hit(this, damage);
        }
    }

    public void update(World world, float dt) {
        if (behaviour != null) {
            behaviour.update(this, world, dt);
        }

        body.driven = actor != null && actor.rootMotion();

        if (alive()) {
            keepApart(world, dt);
        }

        if (body.driven) {
            Vertex moved = actor.takeMotion();
            body.velocity.x = moved.x / dt;
            body.velocity.z = moved.z / dt;
        }

        world.physics.step(body, world.colliders(), dt);

        if (node != null) {
            node.position(body.position.x, body.position.y, body.position.z);
            node.rotation(0.0f, facing, 0.0f);
        }
        if (actor != null) {
            actor.position(body.position.x, body.position.y, body.position.z);
            actor.rotation(0.0f, 180.0f - facing, 0.0f);
        }
    }
}
