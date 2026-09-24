package com.example;

import java.util.Locale;

import com.example.engine.ai.Blackboard;
import com.example.engine.ai.Brain;
import com.example.engine.ai.Status;
import com.example.engine.ai.Task;
import com.example.engine.ai.Tree;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Scene;
import com.example.engine.world.Collider;
import com.example.engine.world.Mob;
import com.example.engine.world.MobTasks;
import com.example.engine.world.World;

import static com.example.Check.*;
import static com.example.engine.ai.Tree.*;

public class AiTest {
    static final float DT = 1 / 60f;

    public static void run() {
        folge();
        auswahl();
        vorrang();
        gleichzeitig();
        dekoratoren();
        warten();
        getrennt();
        tafel();
        jaeger();
        suchen();
        feigling();
        tempo();
    }

    static Task counting(int[] counter, Status result) {
        return action((brain, dt) -> {
            counter[0]++;
            return result;
        });
    }

    static Task runningFor(float seconds, int[] stopped) {
        return new Task() {
            @Override
            protected Status update(Brain brain, float dt) {
                return clock(brain) >= seconds ? Status.SUCCESS : Status.RUNNING;
            }

            @Override
            protected void stop(Brain brain, Status result) {
                if (result == Status.FAILURE) {
                    stopped[0]++;
                }
            }
        };
    }

    static void folge() {
        int[] a = { 0 };
        int[] b = { 0 };
        int[] halted = { 0 };
        Brain brain = new Tree(sequence(counting(a, Status.SUCCESS), runningFor(0.1f, halted),
                counting(b, Status.SUCCESS))).brain(null);
        Status first = brain.update(DT);
        brain.update(DT);
        int during = a[0];

        Status result = Status.RUNNING;

        for (int i = 0; i < 30 && result == Status.RUNNING; i++) {
            result = brain.update(DT);
        }

        Brain failing = new Tree(sequence(counting(a, Status.FAILURE), counting(b, Status.SUCCESS))).brain(null);
        int before = b[0];

        check("KI: Folge laeuft der Reihe nach", first == Status.RUNNING && during == 1 && b[0] == 1,
                "a=" + a[0] + " b=" + b[0]);
        check("KI: Folge bricht bei Fehlschlag ab", failing.update(DT) == Status.FAILURE && b[0] == before, "");
    }

    static void auswahl() {
        int[] a = { 0 };
        int[] b = { 0 };
        Brain brain = new Tree(selector(counting(a, Status.FAILURE), counting(b, Status.SUCCESS))).brain(null);

        check("KI: Auswahl nimmt die erste passende", brain.update(DT) == Status.SUCCESS && a[0] == 1 && b[0] == 1, "");
    }

    static void vorrang() {
        boolean[] danger = { false };
        int[] halted = { 0 };
        int[] fled = { 0 };
        Brain brain = new Tree(priority(
                sequence(condition(x -> danger[0]), counting(fled, Status.RUNNING)),
                runningFor(10.0f, halted))).brain(null);

        for (int i = 0; i < 5; i++) {
            brain.update(DT);
        }
        danger[0] = true;
        brain.update(DT);

        check("KI: Vorrang unterbricht die laufende Aufgabe", halted[0] == 1 && fled[0] == 1, "abgebrochen=" + halted[0]);
    }

    static void gleichzeitig() {
        int[] halted = { 0 };
        Brain brain = new Tree(parallel(1, runningFor(0.05f, halted), runningFor(5.0f, halted))).brain(null);
        Status result = Status.RUNNING;

        for (int i = 0; i < 10 && result == Status.RUNNING; i++) {
            result = brain.update(DT);
        }

        check("KI: Gleichzeitig endet mit der ersten Erfolgsmeldung", result == Status.SUCCESS && halted[0] == 1, "");
    }

    static void dekoratoren() {
        int[] count = { 0 };
        int[] tries = { 0 };
        int[] halted = { 0 };
        boolean[] allowed = { true };

        Brain repeat = new Tree(repeat(3, counting(count, Status.SUCCESS))).brain(null);
        Status r = Status.RUNNING;

        while (r == Status.RUNNING) {
            r = repeat.update(DT);
        }

        Brain retry = new Tree(retry(5, action((b, dt) -> ++tries[0] >= 2 ? Status.SUCCESS : Status.FAILURE))).brain(null);
        Status t = Status.RUNNING;

        while (t == Status.RUNNING) {
            t = retry.update(DT);
        }

        int[] shots = { 0 };
        Brain cool = new Tree(cooldown(0.5f, counting(shots, Status.SUCCESS))).brain(null);

        for (int i = 0; i < 60; i++) {
            cool.update(DT);
        }

        Brain limited = new Tree(limit(0.1f, runningFor(5.0f, halted))).brain(null);
        Status l = Status.RUNNING;

        for (int i = 0; i < 20 && l == Status.RUNNING; i++) {
            l = limited.update(DT);
        }

        Brain guarded = new Tree(guard(b -> allowed[0], runningFor(5.0f, halted))).brain(null);
        guarded.update(DT);
        allowed[0] = false;
        Status g = guarded.update(DT);

        Brain inverted = new Tree(invert(counting(count, Status.SUCCESS))).brain(null);
        Brain forced = new Tree(succeed(counting(count, Status.FAILURE))).brain(null);

        check("KI: Wiederholen dreimal", r == Status.SUCCESS && count[0] == 3, count[0] + "");
        check("KI: Erneut versuchen bis Erfolg", t == Status.SUCCESS && tries[0] == 2, tries[0] + "");
        check("KI: Abklingzeit bremst", shots[0] == 2, shots[0] + " in 1 s");
        check("KI: Zeitgrenze bricht ab", l == Status.FAILURE && halted[0] >= 1, "");
        check("KI: Waechter bricht ab", g == Status.FAILURE && halted[0] == 2, "");
        check("KI: Umkehren und Erfolg erzwingen", inverted.update(DT) == Status.FAILURE
                && forced.update(DT) == Status.SUCCESS, "");
    }

    static void warten() {
        Brain brain = new Tree(sequence(pause(0.25f), once(b -> b.memory.set("fertig", true)))).brain(null);
        int frames = 0;

        while (brain.update(DT) == Status.RUNNING) {
            frames++;
        }

        check("KI: Warten dauert die Zeit", frames >= 14 && frames <= 16 && brain.memory.flag("fertig"), frames + " Bilder");
    }

    static void getrennt() {
        Tree tree = new Tree(sequence(pause(0.1f), once(b -> b.memory.set("fertig", true))));
        Brain early = tree.brain(null);
        Brain late = tree.brain(null);

        for (int i = 0; i < 8; i++) {
            early.update(DT);
        }
        late.update(DT);

        boolean twice = false;

        try {
            Task shared = pause(1.0f);
            new Tree(sequence(shared, shared));
        } catch (IllegalArgumentException expected) {
            twice = true;
        }

        check("KI: Ein Baum, getrennte Gehirne", early.memory.flag("fertig") && !late.memory.flag("fertig"), "");
        check("KI: Doppelte Aufgabe wird erkannt", twice, "");
        check("KI: Baum zeigt seinen Aufbau", tree.outline().contains("Wait"), tree.outline().trim().replace('\n', '/'));
    }

    static void tafel() {
        Blackboard memory = new Blackboard();
        memory.set("zahl", 3).set("an", true).set("ort", new Vertex(1, 2, 3));

        check("KI: Merkzettel", memory.number("zahl", 0) == 3.0f && memory.flag("an")
                && memory.vertex("ort").y == 2.0f && memory.number("fehlt", 7) == 7.0f, "");
    }

    static World welt() {
        World world = new World(new Scene());
        world.ground(15.0f);
        world.add(Collider.box(new Vertex(0, 1.5f, -2), new Vertex(0.25f, 1.5f, 8)));
        world.bakeNav(15.0f);
        return world;
    }

    static void jaeger() {
        World world = welt();
        Mob mob = world.spawn(new Mob(-6, 0.1f, -6)).brain(MobTasks.hunter());
        Vertex target = new Vertex(-6, 0, 8);
        int[] hits = { 0 };
        boolean patrolled = false;
        boolean chased = false;

        mob.speed = 3.0f;
        mob.facing = 0.0f;
        mob.patrol(new Vertex(-6, 0, -6), new Vertex(-10, 0, -6));
        mob.onAttack((m, damage) -> hits[0]++);

        Vertex hidden = new Vertex(100, 0, 100);

        for (int i = 0; i < 60; i++) {
            mob.think(world, hidden, DT);
            world.update(DT);
            patrolled |= mob.state == Mob.State.PATROL;
        }

        mob.facing = 180.0f;
        mob.sightRange = 20.0f;

        for (float t = 0; t < 15.0f && hits[0] == 0; t += DT) {
            mob.think(world, target, DT);
            world.update(DT);
            chased |= mob.state == Mob.State.CHASE;
        }

        check("KI: Jaeger streift ohne Ziel", patrolled, "");
        check("KI: Jaeger sieht, verfolgt und schlaegt", chased && hits[0] > 0 && mob.state == Mob.State.ATTACK,
                mob.state + ", " + mob.brain().trace());
    }

    static void suchen() {
        World world = welt();
        Mob mob = world.spawn(new Mob(-6, 0.1f, 0)).brain(MobTasks.hunter());
        mob.speed = 3.0f;
        mob.sightRange = 8.0f;
        mob.facing = 90.0f;

        Vertex target = new Vertex(-3, 0, 0);

        for (int i = 0; i < 20; i++) {
            mob.think(world, target, DT);
            world.update(DT);
        }

        Vertex gone = new Vertex(5, 0, 10);
        boolean searched = false;
        float t = 0.0f;

        for (; t < 20.0f; t += DT) {
            mob.think(world, gone, DT);
            world.update(DT);
            searched |= mob.state == Mob.State.SEARCH;

            if (searched && mob.state != Mob.State.SEARCH) {
                break;
            }
        }

        check("KI: Jaeger sucht am letzten Ort", searched && mob.distanceTo(target) < 1.2f,
                String.format(Locale.ROOT, "%.1f m vom letzten Ort, jetzt %s", mob.distanceTo(target), mob.state));
    }

    static void feigling() {
        World world = welt();
        Mob mob = world.spawn(new Mob(-8, 0.1f, 8)).brain(MobTasks.coward(4.0f));
        Vertex threat = new Vertex(-9, 0, 8);
        mob.speed = 3.0f;

        for (int i = 0; i < 180; i++) {
            mob.think(world, threat, DT);
            world.update(DT);
        }

        check("KI: Feigling flieht", mob.distanceTo(threat) >= 3.9f,
                String.format(Locale.ROOT, "%.1f m", mob.distanceTo(threat)));
    }

    static void tempo() {
        World world = welt();
        Tree tree = MobTasks.hunter();
        Mob[] mobs = new Mob[500];

        for (int i = 0; i < mobs.length; i++) {
            mobs[i] = new Mob(-12 + (i % 25), 0.1f, -12 + (i / 25)).brain(tree);
            mobs[i].patrol(new Vertex(-12 + (i % 25), 0, -12), new Vertex(-12 + (i % 25), 0, 12));
        }

        Vertex target = new Vertex(50, 0, 50);

        for (int round = 0; round < 30; round++) {
            for (Mob mob : mobs) {
                mob.think(world, target, DT);
            }
        }

        long began = System.nanoTime();

        for (int round = 0; round < 60; round++) {
            for (Mob mob : mobs) {
                mob.think(world, target, DT);
            }
        }

        float each = (System.nanoTime() - began) / 60.0f / 1_000_000.0f;

        check("KI: 500 Gehirne unter 1 ms je Bild", each < 1.0f, String.format(Locale.ROOT, "%.3f ms", each));
    }
}
