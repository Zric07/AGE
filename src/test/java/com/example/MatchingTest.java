package com.example;

import java.util.List;
import java.util.Random;

import com.example.engine.model.Actor;
import com.example.engine.model.AnimationGraph;
import com.example.engine.model.Animator;
import com.example.engine.model.Model;
import com.example.engine.model.MotionDatabase;
import com.example.engine.model.MotionMatching;
import com.example.engine.scene.Scene;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class MatchingTest {
    public static void run() {
        datenbank();
        suche();
        steuern();
        graph();
        graphFehler();
        weltdatei();
    }

    static MotionDatabase base() {
        Model mensch = Model.load("/models/mensch.glb");
        mensch.adopt(Model.load("/models/aufnahme.glb"));
        return AnimationGraph.base(mensch, List.of("Aufnahme"), List.of("Stehen", "Gehen", "Rennen", "SeitLinks", "SeitRechts"));
    }

    static void datenbank() {
        long start = System.nanoTime();
        MotionDatabase base = base();
        float millis = (System.nanoTime() - start) / 1e6f;

        check("Motion Matching: Datenbank gebaut", base.frames() > 2400 && base.ranges().size() == 6, base.frames() + " Bilder");
        check("Motion Matching: Bau geht schnell", millis < 2000.0f, millis + " ms");
        check("Motion Matching: Aufnahme ist die laengste", base.ranges().get(0).clip().equals("Aufnahme")
              && base.ranges().get(0).end() - base.ranges().get(0).start() > 2400, base.ranges().get(0) + "");

        String problem = "";

        try {
            MotionDatabase.of(Model.load("/models/kiste.gltf")).add("Winken").build();
        } catch (IllegalArgumentException expected) {
            problem = expected.getMessage();
        }
        check("Motion Matching: ohne Fuesse eine klare Meldung", problem.contains("Fuesse"), problem);

        try {
            problem = "";
            MotionDatabase.of(Model.load("/models/mensch.glb")).add("Tanzen").build();
        } catch (IllegalArgumentException expected) {
            problem = expected.getMessage();
        }
        check("Motion Matching: fehlende Aufnahme wird genannt", problem.contains("Tanzen"), problem);
    }

    static void suche() {
        MotionDatabase base = base();
        Random random = new Random(3);
        boolean same = true;
        long fast = 0;
        long slow = 0;

        for (int i = 0; i < 60; i++) {
            float[] query = base.feature(random.nextInt(base.frames()));

            for (int k = 0; k < query.length; k++) {
                query[k] += (float) random.nextGaussian() * 0.3f;
            }

            float[] a = { Float.MAX_VALUE };
            float[] b = { Float.MAX_VALUE };
            long t0 = System.nanoTime();
            int quick = base.search(query, a);
            long t1 = System.nanoTime();
            int full = base.searchSlow(query, b);
            long t2 = System.nanoTime();
            fast += t1 - t0;
            slow += t2 - t1;
            same &= quick == full || Math.abs(a[0] - b[0]) < 1e-5f;
        }

        check("Motion Matching: beschleunigte Suche findet dasselbe", same, "");
        check("Motion Matching: Suche unter einer Millisekunde", fast / 60 < 1_000_000, fast / 60 / 1000 + " us, voll "
              + slow / 60 / 1000 + " us");
    }

    static void steuern() {
        MotionDatabase base = base();
        Actor actor = Model.load("/models/mensch.glb").spawn(new Scene());
        MotionMatching matching = new MotionMatching(base);
        actor.animator(true).state("Bewegung", matching);
        actor.rootMotion(true);

        run(actor, 2.0f);
        check("Motion Matching: steht still", actor.position.length() < 0.05f, actor.position + "");

        matching.control(0.0f, 1.4f);
        float before = actor.position.z;
        run(actor, 3.0f);
        float walked = (actor.position.z - before) / 3.0f;
        run(actor, 1.0f);
        float walking = speed(actor, matching, 1.0f);
        check("Motion Matching: geht mit gewuenschtem Tempo", Math.abs(walking - 1.4f) < 0.25f && walked > 0.8f,
              walking + " m/s, im Schnitt " + walked);

        matching.control(0.0f, 3.6f);
        run(actor, 2.0f);
        float running = speed(actor, matching, 1.0f);
        check("Motion Matching: rennt", Math.abs(running - 3.6f) < 0.5f, running + " m/s, Stueck " + matching.clip());

        matching.control(3.6f, 0.0f);
        run(actor, 2.5f);
        float facing = actor.rotation.y;
        check("Motion Matching: dreht sich in die neue Richtung", Math.abs(angle(facing - 90.0f)) < 12.0f, facing + " Grad");

        matching.stop();
        run(actor, 2.5f);
        float resting = speed(actor, matching, 0.5f);
        check("Motion Matching: haelt an", resting < 0.15f, resting + " m/s");

        float worst = jumps(actor, matching);
        check("Motion Matching: keine Spruenge beim Wechsel", worst < 20.0f, worst + " Grad je Bild");
        check("Motion Matching: sucht und wechselt", matching.searches() > 50 && matching.switches() > 3,
              matching.searches() + " Suchen, " + matching.switches() + " Wechsel, " + matching.searchMicros() + " us");
    }

    private static void run(Actor actor, float seconds) {
        for (int i = 0; i < Math.round(seconds * 60); i++) {
            actor.update(1.0f / 60.0f);
        }
    }

    private static float speed(Actor actor, MotionMatching matching, float seconds) {
        float x = actor.position.x;
        float z = actor.position.z;
        run(actor, seconds);
        return (float) Math.hypot(actor.position.x - x, actor.position.z - z) / seconds;
    }

    private static float angle(float degrees) {
        float a = degrees % 360.0f;
        return a > 180.0f ? a - 360.0f : a < -180.0f ? a + 360.0f : a;
    }

    private static float jumps(Actor actor, MotionMatching matching) {
        float worst = 0.0f;
        String[] bones = { "LeftUpLeg", "RightUpLeg", "Spine1", "LeftArm" };
        float[][] last = new float[bones.length][];
        float[][] plan = { { 0.0f, 1.4f }, { 0.0f, 3.6f }, { -3.0f, 0.0f }, { 0.0f, 0.0f }, { 1.1f, 0.0f }, { 0.0f, -1.4f } };

        for (float[] step : plan) {
            matching.control(step[0], step[1]);

            for (int i = 0; i < 90; i++) {
                actor.update(1.0f / 60.0f);

                for (int b = 0; b < bones.length; b++) {
                    com.example.engine.math.Matrix world = actor.jointWorld(jointIndex(actor, bones[b]));
                    float[] now = { world.m[8], world.m[9], world.m[10] };

                    if (last[b] != null) {
                        float dot = now[0] * last[b][0] + now[1] * last[b][1] + now[2] * last[b][2];
                        float lengths = (float) Math.sqrt((now[0] * now[0] + now[1] * now[1] + now[2] * now[2])
                                * (last[b][0] * last[b][0] + last[b][1] * last[b][1] + last[b][2] * last[b][2]));
                        float degrees = (float) Math.toDegrees(Math.acos(Math.max(-1.0f, Math.min(1.0f, dot / lengths))));
                        worst = Math.max(worst, degrees);
                    }
                    last[b] = now;
                }
            }
        }
        return worst;
    }

    private static int jointIndex(Actor actor, String name) {
        for (int i = 0; i < actor.joints(); i++) {
            if (actor.jointName(i).equals(name)) {
                return i;
            }
        }
        return 0;
    }

    static void graph() {
        AnimationGraph graph = AnimationGraph.load("schritte");
        AnimationGraph copy = AnimationGraph.parse(graph.text());

        check("Graph: gelesen", graph.layers.size() == 1 && graph.layers.get(0).states.size() == 4
              && graph.layers.get(0).links.size() == 7 && graph.parameters.size() == 3, graph.layers.get(0).states.size() + "");
        check("Graph: Text hin und zurueck", copy.text().equals(graph.text()), "");

        Actor actor = graph.spawn(new Scene());
        Animator animator = actor.animator();
        run(actor, 0.2f);
        check("Graph: beginnt im Startzustand", "Stehen".equals(animator.state()), animator.state());

        animator.set("tempo", 1.4f);
        run(actor, 0.5f);
        check("Graph: Bedingung schaltet um", "Laufen".equals(animator.state()), animator.state());

        animator.trigger("winken");
        run(actor, 0.1f);
        check("Graph: Ausloeser von ueberall", "Winken".equals(animator.state()), animator.state());

        animator.set("tempo", 0.0f);
        run(actor, 1.5f);
        check("Graph: nach dem Ende zurueck", "Stehen".equals(animator.state()), animator.state());

        animator.set("seite", -1.0f);
        run(actor, 0.3f);
        check("Graph: zweiter Weg zum selben Ziel", "Seitlich".equals(animator.state()), animator.state());

        AnimationGraph held = AnimationGraph.load("held");
        Actor figure = held.spawn(new Scene());
        run(figure, 0.3f);
        figure.animator().set("vz", 1.4f);
        run(figure, 2.0f);
        check("Graph: Motion Matching im Graph bewegt die Figur", figure.position.z > 1.0f && figure.rootMotion(),
              figure.position + "");

        figure.animator().set("sprechen", true);
        run(figure, 0.5f);
        check("Graph: zweite Ebene fuer das Sprechen", "Reden".equals(figure.animator().layer(1).current()),
              figure.animator().layer(1).current());
    }

    static void graphFehler() {
        String problem = "";

        try {
            AnimationGraph.parse("layer Basis\nstate A clip Stehen\nlink A B zwei\n");
        } catch (IllegalArgumentException expected) {
            problem = expected.getMessage();
        }
        check("Graph: Fehler nennt die Zeile", problem.contains("Zeile 3") && problem.contains("zwei"), problem);

        try {
            problem = "";
            AnimationGraph graph = AnimationGraph.parse("model /models/mensch.glb\nlayer Basis\nstate A matching\n");
            graph.spawn(new Scene());
        } catch (IllegalArgumentException expected) {
            problem = expected.getMessage();
        }
        check("Graph: Motion Matching ohne Aufnahmen meldet sich", problem.contains("Aufnahmen"), problem);
    }

    static void weltdatei() {
        World world = new World(new Scene());
        new WorldFile().loadText(world, "model /models/mensch.glb 2 0 3 held\ngraph schritte\n");
        Actor actor = Actor.find(world.scene, "held");
        check("Weltdatei: graph gibt der Figur den Graphen", actor != null && "Stehen".equals(actor.animator().state())
              && actor.playing() != null, actor == null ? "-" : actor.animator().state());
    }
}
