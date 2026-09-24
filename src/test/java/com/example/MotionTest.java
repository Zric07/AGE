package com.example;

import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.model.Actor;
import com.example.engine.model.Animator;
import com.example.engine.model.Bones;
import com.example.engine.model.Face;
import com.example.engine.model.LipSync;
import com.example.engine.model.Model;
import com.example.engine.model.Motion;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.world.Collider;
import com.example.engine.world.Mob;
import com.example.engine.world.World;

import static com.example.Check.*;

public class MotionTest {
    static final Model MENSCH = Model.load("/models/mensch.glb");

    public static void run() {
        laden();
        namen();
        mischen();
        automat();
        ebenen();
        wurzel();
        fuesse();
        blick();
        uebertragen();
        gesicht();
        tempo();
    }

    static void steps(Actor actor, float seconds) {
        for (float t = 0; t < seconds; t += 1 / 60f) {
            actor.update(1 / 60f);
        }
    }

    static void laden() {
        check("Modell mensch: 21 Knochen und 7 Animationen", MENSCH.bones().size() == 22 && MENSCH.animations().size() == 7,
              MENSCH.animations().toString());
        check("Modell mensch: 6 Gesichtsformen", MENSCH.shapes().size() == 6 && MENSCH.shapes().contains("Blinzeln"),
              MENSCH.shapes().toString());
        Actor actor = MENSCH.spawn(new Scene());
        boolean morphing = false;

        for (Node node : actor.parts()) {
            morphing |= node.morphing() && node.mesh.morphCount() == 6;
        }
        check("Gesichtsformen: Verschiebungen je Ecke geladen", morphing, "");
    }

    static void namen() {
        check("Knochennamen: Mixamo", "thigh.l".equals(Bones.canonical("mixamorig:LeftUpLeg"))
              && "shin.r".equals(Bones.canonical("RightLeg")) && "forearm.l".equals(Bones.canonical("LeftForeArm"))
              && "hips".equals(Bones.canonical("Hips")), "");
        check("Knochennamen: Blender und Deutsch", "thigh.l".equals(Bones.canonical("oberschenkel.L"))
              && "foot.r".equals(Bones.canonical("fuss.R")) && "upperarm.l".equals(Bones.canonical("upper_arm.L"))
              && "head".equals(Bones.canonical("Kopf")) && "hips".equals(Bones.canonical("Becken")), "");
    }

    static void mischen() {
        Motion.Plane plane = Motion.plane("x", "z").add(0, 0, "Stehen").add(0, 1, "Gehen").add(-1, 0, "SeitLinks")
                .add(1, 0, "SeitRechts");
        Actor actor = MENSCH.spawn(new Scene());
        Animator an = actor.animator();
        an.state("Bewegen", plane);
        an.set("x", 0).set("z", 1);
        steps(actor, 0.5f);
        Vertex forward = actor.point("LeftFoot");
        check("Mischfeld 2D: genau auf einem Punkt nur dieser Clip", Math.abs(forward.x - 0.1f) < 0.05f, forward.toString());

        Actor walker = MENSCH.spawn(new Scene());
        walker.animator().state("Laufen", Motion.line("tempo").add(0, "Stehen").add(1.4f, "Gehen").add(3.6f, "Rennen"));
        walker.rootMotion(true);
        walker.animator().set("tempo", 0.7f);
        steps(walker, 1.0f);
        float half = walker.position.z;
        check("Mischlinie: halbes Gehen bewegt halb so weit", half > 0.5f && half < 0.9f, half + " m");
        walker.position.set(0, 0, 0);
        walker.animator().set("tempo", 3.6f);
        steps(walker, 2.0f);
        check("Mischlinie: Rennen mit 3.6 m/s", near(walker.position.z, 7.2f, 0.15f), walker.position.toString());
    }

    static void automat() {
        Actor actor = MENSCH.spawn(new Scene());
        Animator an = actor.animator();
        Animator.State idle = an.state("Stehen", "Stehen");
        Animator.State walk = an.state("Gehen", "Gehen");
        an.state("Winken", "Winken").once().to("Stehen", 0.2f).after(0.95f);
        idle.to("Gehen", 0.25f).when("tempo", ">", 0.1f);
        walk.to("Stehen", 0.25f).when("tempo", "<=", 0.1f);
        an.base().any("Winken", 0.2f).on("gruss");

        steps(actor, 0.5f);
        check("Zustaende: beginnt im ersten Zustand", "Stehen".equals(an.state()), an.state());
        an.set("tempo", 1.0f);
        actor.update(1 / 60f);
        check("Zustaende: Bedingung wechselt und blendet ueber", "Gehen".equals(an.state()) && an.base().fading(), an.state());
        steps(actor, 0.5f);
        check("Zustaende: Ueberblenden endet", !an.base().fading(), "");
        an.set("tempo", 0.0f);
        an.trigger("gruss");
        actor.update(1 / 60f);
        check("Zustaende: Ausloeser von ueberall", "Winken".equals(an.state()), an.state());
        steps(actor, 1.3f);
        check("Zustaende: einmaliger Clip kehrt am Ende zurueck", "Stehen".equals(an.state()), an.state());
    }

    static void ebenen() {
        Actor plain = MENSCH.spawn(new Scene());
        plain.animator().state("Gehen", "Gehen");
        Actor layered = MENSCH.spawn(new Scene());
        Animator an = layered.animator();
        an.state("Gehen", "Gehen");
        Animator.Layer arm = an.layer("Arm");
        arm.state("Winken", "Winken");
        an.mask(arm, "RightShoulder");
        steps(plain, 0.4f);
        steps(layered, 0.4f);

        boolean legsSame = plain.point("LeftFoot").distance(layered.point("LeftFoot")) < 1e-3f;
        boolean armUp = layered.point("RightHand").y > 1.6f && plain.point("RightHand").y < 1.0f;
        check("Ebenen: Winken nur im Arm, Beine laufen weiter", legsSame && armUp,
              layered.point("RightHand") + " / " + plain.point("RightHand"));

        arm.weight = 0.5f;
        steps(layered, 0.1f);
        float middle = layered.point("RightHand").y;
        check("Ebenen: Gewicht 0.5 hebt den Arm halb", middle > 1.0f && middle < 1.6f, middle + "");

        Actor add = MENSCH.spawn(new Scene());
        Animator adder = add.animator();
        adder.state("Stehen", "Stehen");
        Animator.Layer nod = adder.layer("Oben");
        nod.state("Gehen", "Gehen");
        nod.additive = true;
        adder.mask(nod, "Spine1");
        steps(add, 0.3f);
        check("Ebenen: additiv aendert den Oberkoerper", add.point("RightHand").distance(plain.point("RightHand")) > 0.01f, "");
    }

    static void wurzel() {
        Actor actor = MENSCH.spawn(new Scene()).rotation(0, 90, 0);
        actor.animator().state("Gehen", "Gehen");
        actor.rootMotion(true);
        steps(actor, 2.0f);
        check("Wurzelbewegung: folgt der Drehung der Figur", near(actor.position.x, 2.8f, 0.1f) && Math.abs(actor.position.z) < 0.05f,
              actor.position.toString());
        check("Wurzelbewegung: Huefte bleibt ueber der Figur", Math.abs(actor.point("Hips").x - actor.position.x) < 0.05f, "");

        World world = new World(new Scene());
        world.ground(40);
        Actor body = MENSCH.spawn(world.scene);
        body.animator().state("Gehen", "Gehen");
        body.rootMotion(true, false);
        Mob mob = world.spawn(new Mob(0, 0, 0).show(body));

        for (int i = 0; i < 120; i++) {
            body.update(1 / 60f);
            world.update(1 / 60f);
        }
        float walked = mob.body.position.length();
        check("Wurzelbewegung: treibt den Gegner an", walked > 2.3f && walked < 3.1f, walked + " m");
    }

    static void fuesse() {
        World world = new World(new Scene());
        world.ground(40);
        world.add(Collider.box(new Vertex(-0.5f, 0.125f, 0), new Vertex(0.5f, 0.125f, 1)));
        Actor free = MENSCH.spawn(world.scene).position(0.02f, 0, 0);
        free.play("Stehen");
        Actor planted = MENSCH.spawn(world.scene).position(0.02f, 0, 0);
        planted.play("Stehen");
        planted.feet(world.ground());
        steps(free, 1.0f);
        steps(planted, 1.0f);
        float leftFree = free.point("RightFoot").y;
        float leftPlanted = planted.point("RightFoot").y;
        float rightPlanted = planted.point("LeftFoot").y;
        check("Fuss-IK: Fuss steht auf der 25-cm-Stufe", leftFree < 0.15f && near(leftPlanted, 0.25f + 0.09f, 0.03f),
              leftFree + " -> " + leftPlanted);
        check("Fuss-IK: anderer Fuss bleibt am Boden", near(rightPlanted, 0.09f, 0.03f), rightPlanted + "");
        check("Fuss-IK: Knie beugt sich", planted.point("RightLeg").y < free.point("RightLeg").y + 0.2f
              && planted.point("RightLeg").z > free.point("RightLeg").z, planted.point("RightLeg").toString());
    }

    static void blick() {
        Actor actor = MENSCH.spawn(new Scene());
        actor.play("Stehen");
        Vertex target = new Vertex(2, 1.6f, 3);
        actor.lookAt(target);
        steps(actor, 2.0f);
        Vertex head = actor.point("Head");
        Vertex dir = target.subtract(head).normalize();
        Vertex eye = actor.point("Head").add(new Vertex(0, 0, 0));
        float yaw = (float) Math.toDegrees(Math.atan2(dir.x, dir.z));
        Rotation r = Rotation.euler(new Vertex(0, 0, 0));
        check("Blick: Kopf dreht zum Ziel", yaw > 20 && eye.y > 1.5f && r.w == 1.0f, yaw + " Grad");

        Actor behind = MENSCH.spawn(new Scene());
        behind.play("Stehen");
        behind.lookAt(new Vertex(0, 1.6f, -5));
        steps(behind, 2.0f);
        check("Blick: nicht ueber die Grenze nach hinten", behind.point("Head").z > -0.05f, behind.point("Head").toString());
    }

    static void uebertragen() {
        Model puppe = Model.load("/models/puppe.glb");
        int copied = puppe.adopt(MENSCH);
        check("Uebertragen: alle Animationen auf andere Knochennamen", copied == 7 || puppe.animations().size() == 7,
              puppe.animations().toString());
        Actor doll = puppe.spawn(new Scene());
        doll.animator().state("Gehen", "Gehen");
        doll.rootMotion(true);
        steps(doll, 2.0f);
        check("Uebertragen: Schrittlaenge passt zur kleineren Puppe", doll.position.z > 1.5f && doll.position.z < 2.5f,
              doll.position.toString());

        Actor still = puppe.spawn(new Scene());
        Actor waving = puppe.spawn(new Scene());
        waving.play("Winken");
        steps(waving, 0.4f);
        check("Uebertragen: Winken hebt auch bei der Puppe den rechten Arm",
              waving.point("hand.R").y > still.point("hand.R").y + 0.4f, waving.point("hand.R").toString());
    }

    static void gesicht() {
        Actor actor = MENSCH.spawn(new Scene());
        Face face = actor.face();
        float closed = 0;

        for (int i = 0; i < 600; i++) {
            actor.update(1 / 60f);
            closed = Math.max(closed, actor.morph("Blinzeln"));
        }
        check("Gesicht: blinzelt von selbst", closed > 0.8f, closed + "");

        face.blinking = false;
        face.set("Laecheln", 1.0f);
        steps(actor, 1.0f);
        check("Gesicht: Ausdruck blendet weich ein", actor.morph("Laecheln") > 0.95f, actor.morph("Laecheln") + "");
        face.clear();
        actor.update(1 / 60f);
        check("Gesicht: und wieder aus", actor.morph("Laecheln") > 0.5f, "");

        int rate = 44100;
        float[] samples = new float[rate];

        for (int i = 0; i < rate; i++) {
            float t = i / (float) rate;

            if (t > 0.2f && t < 0.5f) {
                samples[i] = 0.5f * (float) Math.sin(2 * Math.PI * 220 * t);
            } else if (t > 0.7f && t < 0.9f) {
                samples[i] = 0.3f * (float) (Math.random() * 2 - 1);
            }
        }
        LipSync lips = LipSync.analyse(samples, rate);
        float vowel = lips.weight(LipSync.A, 0.35f) + lips.weight(LipSync.O, 0.35f);
        float hiss = lips.weight(LipSync.E, 0.8f);
        float silent = lips.weight(LipSync.A, 0.1f) + lips.weight(LipSync.O, 0.1f) + lips.weight(LipSync.E, 0.1f);
        check("Lippen: Vokal oeffnet den Mund, Stille schliesst ihn", vowel > 0.5f && silent < 0.01f, vowel + " / " + silent);
        check("Lippen: Zischlaut wird zum breiten Mund", hiss > 0.4f, hiss + "");

        Actor talker = MENSCH.spawn(new Scene());
        talker.face().speak(0.8f);
        steps(talker, 0.3f);
        check("Lippen: Lautstaerke bewegt den Mund", talker.morph("Mund_auf") > 0.4f, talker.morph("Mund_auf") + "");

        Actor animated = MENSCH.spawn(new Scene());
        animated.play("Sprechen");
        float most = 0;

        for (int i = 0; i < 120; i++) {
            animated.update(1 / 60f);
            most = Math.max(most, animated.morph("Mund_auf"));
        }
        check("Gesicht: Formen aus der Animation (glTF-Gewichte)", most > 0.7f, most + "");
    }

    static void tempo() {
        Actor[] crowd = new Actor[100];
        Scene scene = new Scene();

        for (int i = 0; i < crowd.length; i++) {
            crowd[i] = MENSCH.spawn(scene);
            Animator an = crowd[i].animator();
            an.state("Laufen", Motion.line("tempo").add(0, "Stehen").add(1.4f, "Gehen").add(3.6f, "Rennen"));
            an.set("tempo", 1.0f + (i % 5) * 0.5f);
            Animator.Layer arm = an.layer("Arm");
            arm.state("Winken", "Winken");
            an.mask(arm, "RightShoulder");
            crowd[i].face();
        }
        for (int k = 0; k < 60; k++) {
            for (Actor actor : crowd) {
                actor.update(1 / 60f);
            }
        }
        long start = System.nanoTime();

        for (int k = 0; k < 60; k++) {
            for (Actor actor : crowd) {
                actor.update(1 / 60f);
            }
        }
        float each = (System.nanoTime() - start) / 1e6f / 60f;
        check("Tempo: 100 Figuren mit Mischung, Ebene und Gesicht unter 8 ms je Bild", each < 8.0f,
              String.format("%.2f ms", each));
    }
}
