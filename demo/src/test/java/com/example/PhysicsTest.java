package com.example;

import com.example.game.*;
import com.example.math.Vertex;
import java.util.List;

import com.example.math.Vertex;
import java.util.List;

public class PhysicsTest {
    public static int failures;
    static int passed, failed;

    public static void run() {
        World world = new World(null);
        world.ground(20.0f);
        world.add(Collider.box(new Vertex(3, 0.6f, 0), new Vertex(0.5f, 0.6f, 0.5f)));
        world.add(Collider.box(new Vertex(-3, 0.1f, 0), new Vertex(0.5f, 0.1f, 0.5f)));
        world.add(Collider.sphere(new Vertex(0, 1, -5), 1.0f));
        world.add(Collider.zone(new Vertex(0, 1, 5), new Vertex(1, 1, 1)));

        Player player = world.player(new Player(0, 5, 0));

        for (int i = 0; i < 300; i++) player.update(world, 1f / 60f);
        check("faellt auf den Boden", near(player.body.position.y, 0.0f, 0.02f),
              String.format("y = %.4f", player.body.position.y));
        check("steht auf dem Boden", player.body.onGround, "onGround = " + player.body.onGround);

        player.jump();
        float highest = player.body.position.y;
        for (int i = 0; i < 120; i++) {
            player.update(world, 1f / 60f);
            highest = Math.max(highest, player.body.position.y);
        }
        check("Sprunghoehe ~1.05 m", near(highest, player.jumpHeight, 0.08f),
              String.format("%.3f m", highest));
        check("landet wieder", near(player.body.position.y, 0f, 0.02f),
              String.format("y = %.4f", player.body.position.y));

        player.body.position = new Vertex(0, 0, 0);
        player.body.velocity = new Vertex(0, 0, 0);
        player.right = true;
        for (int i = 0; i < 240; i++) player.update(world, 1f / 60f);
        check("Wand bei x=2.5 blockiert", player.body.position.x < 2.6f,
              String.format("x = %.3f", player.body.position.x));
        player.right = false;

        player.body.position = new Vertex(0, 0, 0);
        player.body.velocity = new Vertex(0, 0, 0);
        player.left = true;
        float onStep = -1.0f;
        for (int i = 0; i < 240; i++) {
            player.update(world, 1f / 60f);
            if (Math.abs(player.body.position.x + 3.0f) < 0.4f) {
                onStep = Math.max(onStep, player.body.position.y);
            }
        }
        check("20-cm-Stufe wird erstiegen", onStep > 0.15f,
              String.format("Hoehe auf der Stufe %.3f m", onStep));
        check("kommt hinter der Stufe weiter", player.body.position.x < -3.5f,
              String.format("x = %.2f", player.body.position.x));
        player.left = false;

        Hit down = world.raycast(new Vertex(0, 1.6f, 0), new Vertex(0, -1, 0), 20f);
        check("Strahl nach unten trifft bei 1.60", down.hit && near(down.distance, 1.6f, 0.001f),
              down.hit ? String.format("%.3f m", down.distance) : "nichts");

        Hit ball = world.raycast(new Vertex(0, 1, 0), new Vertex(0, 0, -1), 20f);
        check("Strahl auf Kugel trifft bei 4.00", ball.hit && near(ball.distance, 4.0f, 0.001f),
              ball.hit ? String.format("%.3f m", ball.distance) : "nichts");

        Hit zone = world.raycast(new Vertex(0, 1, 0), new Vertex(0, 0, 1), 20f);
        check("Trigger wird uebersprungen", !zone.hit, zone.hit ? "getroffen" : "nichts");

        Hit tooShort = world.raycast(new Vertex(0, 1, 0), new Vertex(0, 0, -1), 2f);
        check("Reichweite wird beachtet", !tooShort.hit, tooShort.hit ? "getroffen" : "nichts");

        List<Collider> inside = world.triggersAt(new Vertex(0, 1, 5), 0.4f);
        List<Collider> outside = world.triggersAt(new Vertex(0, 1, 0), 0.4f);
        check("in der Zone: 1 Trigger", inside.size() == 1, inside.size() + " gefunden");
        check("daneben: 0 Trigger", outside.isEmpty(), outside.size() + " gefunden");

        Mob mob = world.spawn(new Mob(6, 3, 6).name("Waechter"));
        mob.behaviour((m, w, dt) -> m.walkTowards(new Vertex(0, 0, 0), dt));
        for (int i = 0; i < 600; i++) world.update(1f / 60f);
        float distance = new Vertex(mob.body.position.x, 0, mob.body.position.z).length();
        check("Mob laeuft zum Ziel", distance < 1.0f, String.format("%.2f m vom Ziel", distance));
        check("Mob faellt nicht durch", near(mob.body.position.y, 0f, 0.02f),
              String.format("y = %.4f", mob.body.position.y));

        mob.hurt(10.0f);
        check("Mob stirbt bei 0 Leben", !mob.alive(), "Leben " + mob.health);

        System.out.printf("%n%d bestanden, %d fehlgeschlagen%n", passed, failed);
        failures = failed;
    }

    static boolean near(float a, float b, float tolerance) {
        return Math.abs(a - b) <= tolerance;
    }

    static void check(String name, boolean ok, String detail) {
        System.out.printf("  %-34s %-9s %s%n", name, ok ? "ok" : "FEHLER", detail);
        if (ok) passed++; else failed++;
    }
}
