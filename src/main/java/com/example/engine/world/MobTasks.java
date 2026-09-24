package com.example.engine.world;

import java.util.Random;

import com.example.engine.ai.Action;
import com.example.engine.ai.Brain;
import com.example.engine.ai.Condition;
import com.example.engine.ai.Status;
import com.example.engine.ai.Tree;
import com.example.engine.math.Vertex;
import com.example.engine.nav.NavMesh;

import static com.example.engine.ai.Tree.*;

public final class MobTasks {
    public static final String WORLD = "welt";
    public static final String TARGET = "ziel";
    public static final String SEEN = "gesehen";
    public static final String GOAL = "wegziel";
    public static final String SEARCHED = "suche";

    private static final Random DICE = new Random();

    private MobTasks() {
    }

    public static Tree hunter() {
        return new Tree(priority(
                sequence(inReach(), attack()).named("Angreifen"),
                sequence(hunts(), chase()).named("Verfolgen"),
                sequence(remembers(), search(8.0f)).named("Suchen"),
                selector(patrol(), sequence(limit(8.0f, wander(6.0f)), idle(), pause(1.0f, 3.0f))).named("Streifen")));
    }

    public static Tree coward(float safe) {
        return new Tree(priority(
                sequence(near(safe), flee(safe * 1.5f)).named("Fliehen"),
                sequence(limit(8.0f, wander(5.0f)), idle(), pause(0.5f, 2.0f)).named("Grasen")));
    }

    public static Mob mob(Brain brain) {
        return (Mob) brain.owner;
    }

    public static World world(Brain brain) {
        return brain.memory.get(WORLD);
    }

    public static Vertex target(Brain brain) {
        return brain.memory.vertex(TARGET);
    }

    public static Condition sees() {
        return condition(brain -> {
            Vertex target = target(brain);
            return target != null && mob(brain).sees(target);
        }).named("Sieht Ziel");
    }

    public static Condition hunts() {
        return condition(brain -> {
            Mob mob = mob(brain);
            Vertex target = target(brain);

            if (target == null) {
                return false;
            }

            boolean seen = mob.sees(target)
                    || mob.state == Mob.State.CHASE && mob.distanceTo(target) <= mob.sightRange * 1.4f;

            if (seen) {
                brain.memory.set(SEEN, target.copy());
            }
            return seen;
        }).named("Jagt Ziel");
    }

    public static Condition near(float range) {
        return condition(brain -> {
            Vertex target = target(brain);
            return target != null && mob(brain).distanceTo(target) <= range;
        }).named("Nahe");
    }

    public static Condition inReach() {
        return condition(brain -> {
            Mob mob = mob(brain);
            Vertex target = target(brain);
            float reach = mob.state == Mob.State.ATTACK ? mob.attackRange * 1.3f : mob.attackRange;

            return target != null && mob.distanceTo(target) <= reach;
        }).named("In Reichweite");
    }

    public static Condition remembers() {
        return condition(brain -> brain.memory.has(SEEN)).named("Erinnert sich");
    }

    public static Condition hurt(float below) {
        return condition(brain -> mob(brain).health < below).named("Verletzt");
    }

    public static Action chase() {
        return action((brain, dt) -> {
            Mob mob = mob(brain);
            Vertex target = target(brain);

            if (target == null) {
                return Status.FAILURE;
            }

            mob.state = Mob.State.CHASE;

            if (mob.distanceTo(target) <= mob.attackRange) {
                return Status.SUCCESS;
            }

            mob.chase(world(brain), target, dt);
            return Status.RUNNING;
        }).named("Verfolgen");
    }

    public static Action attack() {
        return action((brain, dt) -> {
            Mob mob = mob(brain);
            Vertex target = target(brain);

            if (target == null || mob.distanceTo(target) > mob.attackRange * 1.3f) {
                return Status.FAILURE;
            }

            mob.state = Mob.State.ATTACK;
            mob.face(target);
            mob.attack(dt);
            return Status.RUNNING;
        }).named("Schlagen");
    }

    public static Action search(float patience) {
        return action(brain -> brain.memory.set(SEARCHED, brain.age()), (brain, dt) -> {
            Mob mob = mob(brain);
            Vertex seen = brain.memory.vertex(SEEN);

            if (seen == null) {
                return Status.FAILURE;
            }

            mob.state = Mob.State.SEARCH;

            if (mob.distanceTo(seen) < 0.6f || brain.age() - brain.memory.number(SEARCHED, 0.0f) > patience) {
                brain.memory.remove(SEEN);
                return Status.SUCCESS;
            }

            mob.chase(world(brain), seen, dt);
            return Status.RUNNING;
        }).named("Suchen");
    }

    public static Action patrol() {
        return action((brain, dt) -> {
            Mob mob = mob(brain);

            if (!mob.patrols()) {
                return Status.FAILURE;
            }

            mob.state = Mob.State.PATROL;
            mob.followPath(dt);
            return Status.RUNNING;
        }).named("Streife");
    }

    public static Action wander(float radius) {
        return action(brain -> {
            Mob mob = mob(brain);
            NavMesh mesh = world(brain) == null ? null : world(brain).navMesh();
            Vertex goal = mesh != null ? mesh.random(mob.body.position, radius, DICE) : null;

            if (goal == null) {
                double angle = DICE.nextDouble() * Math.PI * 2.0;
                goal = mob.body.position.add(new Vertex((float) Math.cos(angle) * radius, 0.0f,
                        (float) Math.sin(angle) * radius));
            }
            brain.memory.set(GOAL, goal);
            mob.agent.clear();
        }, (brain, dt) -> {
            Mob mob = mob(brain);
            Vertex goal = brain.memory.vertex(GOAL);

            mob.state = Mob.State.PATROL;

            if (goal == null || mob.distanceTo(goal) < 0.5f) {
                return Status.SUCCESS;
            }
            mob.chase(world(brain), goal, dt);
            return Status.RUNNING;
        }).named("Umherlaufen");
    }

    public static Action flee(float distance) {
        return action((brain, dt) -> {
            Mob mob = mob(brain);
            Vertex target = target(brain);

            if (target == null || mob.distanceTo(target) >= distance) {
                return Status.SUCCESS;
            }

            mob.state = Mob.State.FLEE;

            Vertex away = mob.body.position.subtract(target);
            away.y = 0.0f;

            if (away.length() < 0.01f) {
                away = mob.forward();
            }

            Vertex goal = mob.body.position.add(away.normalize().mul(3.0f));
            NavMesh mesh = world(brain) == null ? null : world(brain).navMesh();

            if (mesh != null) {
                Vertex safe = mesh.nearest(goal, 3.0f);
                goal = safe != null ? safe : goal;
            }

            mob.walkTowards(goal, dt);
            return Status.RUNNING;
        }).named("Fliehen");
    }

    public static Action idle() {
        return once(brain -> mob(brain).state = Mob.State.IDLE).named("Stehen");
    }
}
