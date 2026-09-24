package com.example;

import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;
import com.example.engine.nav.NavAgent;
import com.example.engine.nav.NavConfig;
import com.example.engine.nav.NavInput;
import com.example.engine.nav.NavMesh;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Heightmap;
import com.example.engine.world.Collider;
import com.example.engine.world.Mob;
import com.example.engine.world.World;

import static com.example.Check.*;

public class NavTest {
    public static void run() {
        flach();
        umWand();
        abstand();
        ebenen();
        stufen();
        tisch();
        inseln();
        strahl();
        zufall();
        gelaende();
        gegner();
        gedraenge();
        tempo();
    }

    static NavInput boden(float half) {
        return new NavInput().box(new Vertex(0, -0.5f, 0), new Vertex(half, 0.5f, half), null);
    }

    static NavConfig feld(float half) {
        return NavConfig.around(new Vertex(), half);
    }

    static float laenge(List<Vertex> path) {
        float sum = 0.0f;

        for (int i = 1; i < path.size(); i++) {
            sum += path.get(i).distance(path.get(i - 1));
        }
        return sum;
    }

    static boolean kreuzt(List<Vertex> path, float minX, float minZ, float maxX, float maxZ) {
        for (int i = 1; i < path.size(); i++) {
            Vertex a = path.get(i - 1);
            Vertex b = path.get(i);

            for (int k = 0; k <= 50; k++) {
                float t = k / 50.0f;
                float x = a.x + (b.x - a.x) * t;
                float z = a.z + (b.z - a.z) * t;

                if (x > minX && x < maxX && z > minZ && z < maxZ) {
                    return true;
                }
            }
        }
        return false;
    }

    static void flach() {
        NavMesh mesh = NavMesh.bake(boden(10), feld(10));
        List<Vertex> path = mesh.find(new Vertex(-8, 0, -8), new Vertex(8, 0, 8));

        check("Netz: flacher Boden ergibt Flaechen", mesh.polygons() > 0 && mesh.polygons() < 20,
                mesh.polygons() + " Flaechen");
        check("Netz: eine Insel", mesh.islands() == 1, mesh.islands() + "");
        check("Netz: Flaeche ohne Rand (19 m x 19 m)", near(mesh.area(), 361.0f, 12.0f),
                String.format(Locale.ROOT, "%.0f m2", mesh.area()));
        check("Netz: freier Weg ist eine Gerade", path.size() == 2 && near(laenge(path), 22.63f, 0.05f),
                path.size() + " Punkte, " + String.format(Locale.ROOT, "%.2f m", laenge(path)));
        check("Netz: Hoehe auf dem Boden", near(path.get(1).y, 0.0f, 0.01f), path.get(1).y + "");
    }

    static NavMesh wand() {
        NavInput input = boden(10);
        input.box(new Vertex(0, 1.5f, -2), new Vertex(0.25f, 1.5f, 8), null);
        return NavMesh.bake(input, feld(10));
    }

    static void umWand() {
        NavMesh mesh = wand();
        List<Vertex> path = mesh.find(new Vertex(-5, 0, 0), new Vertex(5, 0, 0));
        List<Vertex> back = mesh.find(new Vertex(5, 0, 0), new Vertex(-5, 0, 0));
        boolean crosses = kreuzt(path, -0.6f, -10.0f, 0.6f, 6.0f) || kreuzt(back, -0.6f, -10.0f, 0.6f, 6.0f);

        check("Netz: Weg fuehrt um die Wand", !crosses && path.size() >= 3,
                path.size() + " Punkte " + path);
        check("Netz: Weg ist kurz (Trichter)", laenge(path) < 2.0f * (float) Math.hypot(5, 6.75) + 0.5f
                && laenge(path) > 16.0f, String.format(Locale.ROOT, "%.2f m", laenge(path)));
        check("Netz: Hin- und Rueckweg gleich lang", near(laenge(path), laenge(back), 0.2f),
                String.format(Locale.ROOT, "%.2f / %.2f", laenge(path), laenge(back)));
        check("Netz: Ecke liegt an der Wandspitze", Math.abs(path.get(1).x) < 1.0f
                && path.get(1).z > 6.0f && path.get(1).z < 7.0f, path.get(1) + "");
    }

    static void abstand() {
        NavMesh mesh = wand();
        Vertex close = new Vertex(0.45f, 0, 0);
        Vertex moved = mesh.nearest(close, 2.0f);

        check("Netz: dicht an der Wand ist kein Netz", !mesh.onMesh(close), "");
        check("Netz: naechster Punkt haelt Abstand", moved != null && moved.x >= 0.25f + 0.39f,
                moved + "");
        check("Netz: Rand der Welt wird gemieden", !mesh.onMesh(new Vertex(9.8f, 0, 0))
                && mesh.onMesh(new Vertex(9.2f, 0, 0)), "");
    }

    static void ebenen() {
        NavInput input = boden(10);
        input.box(new Vertex(5, 1, 0), new Vertex(3, 1, 3), null);
        float angle = (float) Math.toDegrees(Math.atan2(2.0, 4.0));
        float run = (float) Math.hypot(2.0, 4.0) * 0.5f;
        input.box(new Vertex(0, 1.0f - 0.1f / (float) Math.cos(Math.toRadians(angle)), 0),
                new Vertex(run, 0.1f, 1.2f), Rotation.euler(new Vertex(0, 0, angle)));

        NavMesh mesh = NavMesh.bake(input, feld(10));
        List<Vertex> path = mesh.find(new Vertex(-6, 0, 0), new Vertex(6, 2, 0));
        Vertex end = path.get(path.size() - 1);
        List<Vertex> around = mesh.find(new Vertex(5, 0, 5), new Vertex(6, 2, 0));

        check("Netz: Rampe fuehrt nach oben", mesh.reachable(new Vertex(-6, 0, 0), new Vertex(6, 2, 0))
                && near(end.y, 2.0f, 0.02f), end + "");
        check("Netz: Weg nach oben geht ueber die Rampe", path.size() >= 2 && Math.abs(path.get(path.size() - 2).z) < 1.3f,
                path + "");
        check("Netz: von der Seite auch ueber die Rampe", laenge(around) > 8.0f,
                String.format(Locale.ROOT, "%.1f m", laenge(around)));
        check("Netz: unter der Plattform kein Boden", !mesh.onMesh(new Vertex(5, 0, 0)), "");
    }

    static void stufen() {
        NavInput low = boden(10);
        NavInput high = boden(10);

        for (int i = 0; i < 5; i++) {
            low.box(new Vertex(2 + i * 0.5f + 5, 0.15f * (i + 1), 0), new Vertex(5, 0.15f * (i + 1), 2), null);
        }
        high.box(new Vertex(5, 0.3f, 0), new Vertex(3, 0.3f, 3), null);

        NavMesh stairs = NavMesh.bake(low, feld(10));
        NavMesh ledge = NavMesh.bake(high, feld(10));

        check("Netz: niedrige Stufen sind begehbar", stairs.reachable(new Vertex(-5, 0, 0), new Vertex(8, 1.5f, 0)),
                stairs.islands() + " Inseln");
        check("Netz: hohe Kante trennt", !ledge.reachable(new Vertex(-5, 0, 0), new Vertex(5, 0.6f, 0))
                && ledge.onMesh(new Vertex(5, 0.6f, 0)), ledge.islands() + " Inseln");
    }

    static void tisch() {
        NavInput input = boden(10);
        input.box(new Vertex(0, 1.0f, 0), new Vertex(2, 0.05f, 2), null);
        NavMesh mesh = NavMesh.bake(input, feld(10));

        check("Netz: unter dem Tisch kein Platz", !mesh.onMesh(new Vertex(0, 0, 0)), "");
        check("Netz: neben dem Tisch Boden", mesh.onMesh(new Vertex(4, 0, 0)), "");
        check("Netz: Tischplatte ist eigene Insel", mesh.onMesh(new Vertex(0, 1.05f, 0))
                && !mesh.reachable(new Vertex(4, 0, 0), new Vertex(0, 1.05f, 0)), mesh.islands() + " Inseln");
    }

    static void inseln() {
        NavInput input = boden(10);
        input.box(new Vertex(5, 1, 2), new Vertex(3, 1, 0.25f), null);
        input.box(new Vertex(5, 1, 8), new Vertex(3, 1, 0.25f), null);
        input.box(new Vertex(2, 1, 5), new Vertex(0.25f, 1, 3), null);
        input.box(new Vertex(8, 1, 5), new Vertex(0.25f, 1, 3), null);
        NavMesh mesh = NavMesh.bake(input, feld(10));
        List<Vertex> path = new java.util.ArrayList<>();
        boolean done = mesh.find(new Vertex(-5, 0, -5), new Vertex(5, 0, 5), path);
        Vertex end = path.get(path.size() - 1);

        check("Netz: geschlossener Raum ist eigene Insel", mesh.islands() >= 2
                && !mesh.reachable(new Vertex(-5, 0, -5), new Vertex(5, 0, 5)), mesh.islands() + " Inseln");
        check("Netz: Teilweg endet nahe am Ziel", !done && end.distance(new Vertex(5, 0, 5)) < 4.5f, end + "");
    }

    static void strahl() {
        NavMesh mesh = wand();
        float free = mesh.trace(new Vertex(-5, 0, 0), new Vertex(5, 0, 0));

        check("Netz: freie Sicht auf dem Boden", mesh.clear(new Vertex(-5, 0, 8), new Vertex(5, 0, 8)), "");
        check("Netz: Wand blockiert den Strahl", free < 1.0f && near(free * 10.0f, 4.25f, 0.4f),
                String.format(Locale.ROOT, "%.2f", free));
    }

    static void zufall() {
        NavMesh mesh = wand();
        Random random = new Random(3);
        int good = 0;

        for (int i = 0; i < 200; i++) {
            Vertex point = mesh.random(random);

            if (point != null && mesh.onMesh(point)) {
                good++;
            }
        }

        Vertex near = mesh.random(new Vertex(-5, 0, 0), 2.0f, random);

        check("Netz: Zufallspunkte liegen auf dem Netz", good == 200, good + "/200");
        check("Netz: Zufallspunkt in der Naehe", near != null && near.distance(new Vertex(-5, 0, 0)) <= 2.01f, near + "");
    }

    static void gelaende() {
        Heightmap map = new Heightmap(65, 0.5f);

        for (int j = 0; j < 65; j++) {
            for (int i = 0; i < 65; i++) {
                map.heights[j * 65 + i] = (float) Math.sin(i * 0.15f) * 0.8f;
            }
        }

        NavConfig config = NavConfig.around(new Vertex(map.originX + 16, 0, map.originZ + 16), 15.0f);
        NavMesh mesh = NavMesh.bake(new NavInput().terrain(map, config), config);
        Vertex a = new Vertex(map.originX + 4, 0, map.originZ + 8);
        Vertex b = new Vertex(map.originX + 28, 0, map.originZ + 24);
        List<Vertex> path = mesh.find(a, b);
        Vertex end = path.get(path.size() - 1);
        float ground = map.height(end.x, end.z);

        check("Netz: Gelaende wird gebacken", mesh.islands() == 1 && mesh.area() > 700.0f,
                String.format(Locale.ROOT, "%.0f m2", mesh.area()));
        check("Netz: Weg folgt der Gelaendehoehe", near(end.y, ground, 0.2f),
                String.format(Locale.ROOT, "%.2f / %.2f", end.y, ground));
    }

    static World welt() {
        World world = new World(new Scene());
        world.ground(12.0f);
        world.add(Collider.box(new Vertex(0, 1.5f, -2), new Vertex(0.25f, 1.5f, 8)));
        world.bakeNav(12.0f);
        return world;
    }

    static void gegner() {
        World world = welt();
        Mob mob = world.spawn(new Mob(-5, 0.1f, 0));
        Vertex target = new Vertex(5, 0, 0);
        float time = 0.0f;
        float passed = Float.NaN;

        mob.speed = 3.0f;

        for (; time < 20.0f; time += 1 / 60f) {
            mob.chase(world, target, 1 / 60f);
            world.update(1 / 60f);

            if (Float.isNaN(passed) && Math.abs(mob.body.position.x) < 0.5f) {
                passed = mob.body.position.z;
            }
            if (mob.distanceTo(target) < 0.5f) {
                break;
            }
        }

        check("Netz: Gegner laeuft um die Wand zum Ziel", mob.distanceTo(target) < 0.5f && passed > 5.9f,
                String.format(Locale.ROOT, "%.1f s, Wand bei z=%.1f", time, passed));
        check("Netz: Welt meldet das Netz", world.navMesh().report().startsWith("Navigationsnetz"),
                world.navMesh().report());
    }

    static void gedraenge() {
        World world = welt();
        Mob a = world.spawn(new Mob(3, 0.1f, 0.1f));
        Mob b = world.spawn(new Mob(3, 0.1f, -0.1f));
        Vertex target = new Vertex(6, 0, 0);
        float closest = Float.MAX_VALUE;

        for (float t = 0; t < 4.0f; t += 1 / 60f) {
            a.chase(world, target, 1 / 60f);
            b.chase(world, target, 1 / 60f);
            world.update(1 / 60f);

            if (t > 1.0f) {
                closest = Math.min(closest, a.body.position.distance(b.body.position));
            }
        }

        check("Netz: Gegner halten Abstand zueinander", closest > 0.75f,
                String.format(Locale.ROOT, "%.2f m", closest));

        NavAgent agent = new NavAgent();
        Vertex first = agent.steer(world.navMesh(), new Vertex(-5, 0, 0), new Vertex(5, 0, 0), 1 / 60f);
        check("Netz: Agent steuert zuerst die Wandecke an", first.z > 5.9f && Math.abs(first.x) < 1.0f, first + "");
    }

    static void tempo() {
        NavInput input = boden(30);
        Random random = new Random(7);

        for (int i = 0; i < 200; i++) {
            input.box(new Vertex(random.nextFloat() * 56 - 28, 1, random.nextFloat() * 56 - 28),
                    new Vertex(0.3f + random.nextFloat() * 1.5f, 1, 0.3f + random.nextFloat() * 1.5f),
                    Rotation.euler(new Vertex(0, random.nextFloat() * 90, 0)));
        }

        NavMesh mesh = NavMesh.bake(input, feld(30));
        Vertex[] points = new Vertex[400];

        for (int i = 0; i < points.length; i++) {
            do {
                points[i] = mesh.random(random);
            } while (points[i].y > 1.0f);
        }

        List<Vertex> path = new java.util.ArrayList<>();
        int found = 0;

        for (int i = 0; i < 200; i++) {
            mesh.find(points[i], points[i + 200], path);
        }

        long began = System.nanoTime();

        for (int i = 0; i < 1000; i++) {
            if (mesh.find(points[i % 200], points[(i * 7 + 13) % 200 + 200], path)) {
                found++;
            }
        }

        float each = (System.nanoTime() - began) / 1000.0f / 1_000_000.0f;

        check("Netz: 60 m x 60 m mit 200 Kisten schnell gebacken", mesh.bakeTime < 1500.0f,
                mesh.report());
        check("Netz: Wegsuche unter 0,2 ms", each < 0.2f && found > 700,
                String.format(Locale.ROOT, "%.3f ms je Weg, %d gefunden", each, found));
    }
}
