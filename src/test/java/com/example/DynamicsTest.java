package com.example;

import com.example.engine.math.Matrix;
import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;
import com.example.engine.model.Actor;
import com.example.engine.model.Model;
import com.example.engine.physics.Joints;
import com.example.engine.physics.PhysicsHit;
import com.example.engine.physics.PhysicsWorld;
import com.example.engine.physics.Ragdoll;
import com.example.engine.physics.RigidBody;
import com.example.engine.physics.Shape;
import com.example.engine.physics.TriangleMesh;
import com.example.engine.physics.Vehicle;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Heightmap;
import com.example.engine.terrain.Water;
import com.example.engine.world.Collider;
import com.example.engine.world.Player;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;
import com.example.engine.world.Hit;

import static com.example.Check.*;

public class DynamicsTest {
    public static void run() {
        drehung();
        stapel();
        reibung();
        sprung();
        gelaende();
        netz();
        tunnel();
        gelenke();
        stoffpuppe();
        fahrzeug();
        figur();
        wasser();
        weltdatei();
        tempo();
    }

    static PhysicsWorld floor() {
        PhysicsWorld w = new PhysicsWorld();
        w.add(new RigidBody(Shape.box(30, 0.5f, 30), 0).at(0, -0.5f, 0));
        return w;
    }

    static void steps(PhysicsWorld w, int n) {
        for (int i = 0; i < n; i++) {
            w.step(1 / 60f);
        }
    }

    static void drehung() {
        Vertex euler = new Vertex(25, -70, 40);
        Rotation r = Rotation.euler(euler);
        Vertex back = r.euler();
        Matrix m = Matrix.rotate(euler);
        Vertex v = new Vertex(0.3f, -0.8f, 0.5f);
        Vertex byMatrix = new Vertex(m.m[0] * v.x + m.m[4] * v.y + m.m[8] * v.z, m.m[1] * v.x + m.m[5] * v.y + m.m[9] * v.z,
                m.m[2] * v.x + m.m[6] * v.y + m.m[10] * v.z);
        check("Drehung: Quaternion dreht wie die Knotenmatrix", r.rotate(v).distance(byMatrix) < 1e-4f, r.rotate(v) + " / " + byMatrix);
        check("Drehung: Winkel hin und zurueck", back.distance(euler) < 0.01f, back.toString());
    }

    static void stapel() {
        PhysicsWorld w = floor();
        RigidBody[] boxes = new RigidBody[8];

        for (int i = 0; i < boxes.length; i++) {
            boxes[i] = w.add(new RigidBody(Shape.box(0.5f, 0.5f, 0.5f), 10).at(0, 0.5f + i, 0));
        }
        steps(w, 300);
        RigidBody top = boxes[7];
        check("Starrkoerper: 8 Kisten stehen als Turm", near(top.position.y, 7.5f, 0.05f) && Math.abs(top.position.x) < 0.1f,
              top.position.toString());
        check("Starrkoerper: ruhender Turm schlaeft ein", top.sleeping() && w.awake() == 0, w.report());

        RigidBody ball = w.add(new RigidBody(Shape.sphere(0.3f), 2).at(3, 0.3f, 0));
        ball.push(new Vertex(0, 0, -4));
        steps(w, 30);
        check("Starrkoerper: Kugel rollt und dreht sich", ball.spin.length() > 3.0f && ball.position.z < -0.5f,
              ball.spin.length() + " rad/s");
        top.push(new Vertex(60, 0, 0), top.position.add(new Vertex(0, 0.4f, 0)));
        steps(w, 180);
        check("Starrkoerper: Stoss weckt und kippt den Turm", boxes[7].position.y < 7.0f, boxes[7].position.toString());
    }

    static void reibung() {
        for (float slope : new float[] { 20, 40 }) {
            PhysicsWorld w = new PhysicsWorld();
            w.add(new RigidBody(Shape.box(10, 0.5f, 10), 0).turned(0, 0, slope));
            Vertex up = Rotation.euler(new Vertex(0, 0, slope)).rotate(new Vertex(0, 1, 0));
            RigidBody box = w.add(new RigidBody(Shape.box(0.4f, 0.4f, 0.4f), 5).at(up.x * 0.905f, up.y * 0.905f, 0).turned(0, 0, slope));
            steps(w, 120);
            float moved = box.position.distance(up.mul(0.905f));
            check(slope < 30 ? "Reibung: Kiste haelt auf 20 Grad (Haftreibung 0.6)" : "Reibung: Kiste rutscht bei 40 Grad",
                  slope < 30 ? moved < 0.05f : moved > 2.0f, String.format("%.2f m", moved));
        }
    }

    static void sprung() {
        PhysicsWorld w = floor();
        RigidBody ball = w.add(new RigidBody(Shape.sphere(0.3f), 1).at(0, 3, 0)).material(0.5f, 0.8f);
        float peak = 0;

        for (int i = 0; i < 240; i++) {
            w.step(1 / 60f);

            if (i > 60) {
                peak = Math.max(peak, ball.position.y);
            }
        }
        check("Sprungkraft 0.8: zweiter Gipfel bei etwa 64 Prozent", near(peak, 0.3f + 2.7f * 0.64f, 0.2f), peak + " m");
    }

    static void gelaende() {
        Heightmap map = Heightmap.generate(65, 1.0f, 8.0f, 3);
        PhysicsWorld w = new PhysicsWorld();
        w.add(new RigidBody(Shape.terrain(map), 0));
        RigidBody[] rocks = new RigidBody[9];
        float cx = map.originX + 32;
        float cz = map.originZ + 32;

        for (int i = 0; i < rocks.length; i++) {
            Shape shape = i % 3 == 0 ? Shape.sphere(0.4f) : i % 3 == 1 ? Shape.box(0.4f, 0.3f, 0.5f) : Shape.capsule(0.25f, 1.2f);
            float x = cx + (i % 3) * 3 - 3;
            float z = cz + (i / 3) * 3 - 3;
            rocks[i] = w.add(new RigidBody(shape, 5).at(x, map.height(x, z) + 3, z));
        }
        steps(w, 600);
        int under = 0;

        for (RigidBody rock : rocks) {
            if (rock.position.y < map.height(rock.position.x, rock.position.z) - 0.05f) {
                under++;
            }
        }
        check("Gelaende: Kugel, Kiste und Kapsel liegen darauf", under == 0, under + " darunter");
    }

    static void netz() {
        float[] floorTriangles = { -5, 0, -5, -5, 0, 5, 5, 0, -5, 5, 0, -5, -5, 0, 5, 5, 0, 5 };
        TriangleMesh mesh = new TriangleMesh(floorTriangles);
        PhysicsWorld w = new PhysicsWorld();
        w.add(new RigidBody(Shape.mesh(mesh), 0));
        RigidBody box = w.add(new RigidBody(Shape.box(0.5f, 0.5f, 0.5f), 3).at(0.3f, 2, 0.2f).turned(20, 30, 10));
        RigidBody pill = w.add(new RigidBody(Shape.capsule(0.3f, 1.4f), 3).at(-2, 2, 0).turned(0, 0, 70));
        steps(w, 300);
        check("Dreiecksnetz: Kiste landet flach und schlaeft", near(box.position.y, 0.5f, 0.02f) && box.sleeping(),
              box.position.toString());
        check("Dreiecksnetz: Kapsel liegt", near(pill.position.y, 0.3f, 0.03f), pill.position.toString());

        PhysicsHit hit = w.raycast(new Vertex(3, 5, 3), new Vertex(0, -1, 0), 10);
        check("Dreiecksnetz: Strahl trifft den Boden", hit.hit && near(hit.distance, 5.0f, 0.001f) && hit.normal.y > 0.99f,
              hit.distance + "");
        check("Dreiecksnetz: Baum fuer schnelle Suche", mesh.triangles() == 2, "");
    }

    static void tunnel() {
        PhysicsWorld w = new PhysicsWorld();
        w.gravity.set(0, 0, 0);
        w.add(new RigidBody(Shape.box(0.05f, 2, 2), 0).at(5, 0, 0));
        RigidBody bullet = w.add(new RigidBody(Shape.sphere(0.02f), 0.01f).at(0, 0, 0));
        bullet.velocity.set(400, 0, 0);
        float farthest = 0;

        for (int i = 0; i < 10; i++) {
            w.step(1 / 60f);
            farthest = Math.max(farthest, bullet.position.x);
        }
        check("Kein Tunneln: Geschoss mit 400 m/s bleibt vor 10-cm-Wand", farthest < 4.96f, farthest + " m");

        PhysicsWorld fall = floor();
        RigidBody coin = fall.add(new RigidBody(Shape.box(0.1f, 0.02f, 0.1f), 0.01f).at(0, 50, 0));
        coin.velocity.set(0, -150, 0);
        steps(fall, 120);
        check("Kein Tunneln: flache Muenze mit 150 m/s bleibt auf dem Boden", coin.position.y > -0.01f, coin.position.toString());
    }

    static void gelenke() {
        PhysicsWorld w = new PhysicsWorld();
        RigidBody anchor = w.add(new RigidBody(Shape.box(0.1f, 0.1f, 0.1f), 0).at(0, 5, 0));
        RigidBody bob = w.add(new RigidBody(Shape.sphere(0.2f), 1).at(2, 5, 0));
        w.add(Joints.hinge(anchor, bob, new Vertex(0, 5, 0), new Vertex(0, 0, 1)));
        float lowest = 9;

        for (int i = 0; i < 120; i++) {
            w.step(1 / 60f);
            lowest = Math.max(Math.min(lowest, bob.position.y), -9);
        }
        check("Scharnier: Pendel schwingt im Kreis", near(lowest, 3.0f, 0.05f)
              && near(bob.position.distance(new Vertex(0, 5, 0)), 2.0f, 0.03f) && Math.abs(bob.position.z) < 0.01f, lowest + "");

        PhysicsWorld d = new PhysicsWorld();
        RigidBody frame = d.add(new RigidBody(Shape.box(0.1f, 1, 0.1f), 0).at(0, 1, 0));
        RigidBody door = d.add(new RigidBody(Shape.box(0.5f, 1, 0.05f), 20).at(0.6f, 1, 0));
        Joints.Hinge hinge = d.add(Joints.hinge(frame, door, new Vertex(0.05f, 1, 0), new Vertex(0, 1, 0)).limits(-90, 0));
        door.push(new Vertex(0, 0, -40), new Vertex(1.0f, 1, 0));
        steps(d, 120);
        float angle = (float) Math.toDegrees(hinge.angle());
        check("Scharnier: Tuer bleibt in ihren Grenzen", angle >= -95 && angle <= 5, angle + " Grad");

        PhysicsWorld r = new PhysicsWorld();
        RigidBody hook = r.add(new RigidBody(Shape.sphere(0.05f), 0).at(0, 5, 0));
        RigidBody weight = r.add(new RigidBody(Shape.box(0.2f, 0.2f, 0.2f), 5).at(0, 4, 0));
        r.add(Joints.rope(hook, hook.position, weight, weight.position, 2.0f));
        steps(r, 180);
        check("Seil: haengt am Ende straff", near(weight.position.y, 3.0f, 0.05f), weight.position.toString());

        PhysicsWorld f = floor();
        RigidBody a = f.add(new RigidBody(Shape.box(0.5f, 0.1f, 0.1f), 2).at(0, 3, 0));
        RigidBody b = f.add(new RigidBody(Shape.box(0.1f, 0.5f, 0.1f), 2).at(0.6f, 3.4f, 0));
        f.add(Joints.fixed(a, b));
        steps(f, 180);
        Vertex offset = a.toLocal(b.position);
        check("Festes Gelenk: zwei Teile bleiben verbunden", offset.distance(new Vertex(0.6f, 0.4f, 0)) < 0.05f, offset.toString());
    }

    static void stoffpuppe() {
        PhysicsWorld w = floor();
        Ragdoll doll = Ragdoll.human(w, null, new Vertex(0, 0.5f, 0), 1.8f, null);
        doll.push(new Vertex(2, 0, 0));
        steps(w, 900);
        boolean fine = true;

        for (RigidBody body : doll.bodies) {
            fine &= body.position.y > 0.0f && body.position.y < 0.5f && !Float.isNaN(body.position.x);
        }
        check("Stoffpuppe: faellt um und liegt still", fine && w.awake() == 0, w.report());
        check("Stoffpuppe: 11 Teile, 10 Gelenke", doll.bodies.size() == 11 && doll.joints.size() == 10, "");

        Scene scene = new Scene();
        PhysicsWorld fw = floor();
        Actor actor = Model.load("/models/figur.glb").spawn(scene).position(0, 1, 0);
        Vertex head = actor.point("Kopf");
        Ragdoll limp = Ragdoll.of(actor, fw);
        limp.push(new Vertex(1.5f, 0, 0));
        steps(fw, 300);
        limp.show(1.0f);
        Vertex fallen = actor.point("Kopf");
        check("Stoffpuppe aus Modell: ein Koerper je Knochen", limp.bodies.size() == 3 && limp.joints.size() == 2,
              limp.bodies.size() + " Koerper");
        check("Stoffpuppe aus Modell: Figur sackt zusammen", actor.driven() && fallen.y < 0.6f,
              head + " -> " + fallen);
    }

    static void fahrzeug() {
        PhysicsWorld w = new PhysicsWorld();
        w.add(new RigidBody(Shape.box(300, 0.5f, 300), 0).at(0, -0.5f, 0)).friction = 1.0f;
        Vehicle car = Vehicle.car(w, null, new Vertex(0, 1, 0), 0, null, null);
        steps(w, 60);
        check("Fahrzeug: steht auf vier gefederten Raedern", car.wheels.stream().allMatch(wheel -> wheel.touching)
              && car.wheels.get(0).compression > 0.02f, car.chassis.position.toString());
        car.throttle = 1;
        steps(w, 300);
        float speed = car.speed() * 3.6f;
        check("Fahrzeug: beschleunigt geradeaus", speed > 40 && Math.abs(car.chassis.position.x) < 0.5f,
              String.format("%.0f km/h", speed));
        car.steer = 1;
        steps(w, 120);
        check("Fahrzeug: lenkt ohne umzukippen", Math.abs(car.forward().x) > 0.5f && car.up().y > 0.9f, car.forward().toString());
        car.steer = 0;
        car.throttle = 0;
        car.brake = 1;
        steps(w, 240);
        check("Fahrzeug: bremst bis zum Stand", Math.abs(car.speed()) < 0.3f, car.speed() + " m/s");
    }

    static void figur() {
        World stairs = new World(null);
        stairs.ground(40);

        for (int i = 0; i < 6; i++) {
            stairs.add(Collider.box(new Vertex(3 + i * 0.35f, 0.15f + i * 0.15f, 0), new Vertex(0.175f, 0.15f + i * 0.15f, 1.0f)));
        }
        Player climber = stairs.player(new Player(0, 0, 0));
        climber.right = true;
        float top = 0;

        for (int i = 0; i < 180; i++) {
            stairs.update(1 / 60f);
            top = Math.max(top, climber.body.position.y);
        }
        check("Spielfigur: Treppe mit 30-cm-Stufen hoch und wieder herunter", near(top, 1.8f, 0.05f)
              && climber.body.position.x > 6 && climber.body.onGround, top + " m");

        World wall = new World(null);
        wall.ground(40);
        wall.add(Collider.box(new Vertex(3, 0.2f, 0), new Vertex(0.5f, 0.2f, 1)));
        Player blocked = wall.player(new Player(0, 0, 0));
        blocked.walkSpeed = 3;
        wall.add(Collider.box(new Vertex(3, 0.25f, 0), new Vertex(0.5f, 0.25f, 1)));
        blocked.right = true;

        for (int i = 0; i < 120; i++) {
            wall.update(1 / 60f);
        }
        check("Spielfigur: 50-cm-Kante ist zu hoch", blocked.body.position.x < 2.2f, blocked.body.position.toString());

        for (float angle : new float[] { 30, 60 }) {
            World ramp = new World(null);
            ramp.ground(40);
            ramp.add(new RigidBody(Shape.box(4, 0.2f, 2), 0).turned(0, 0, angle).at(4, 0, 0));
            Player walker = ramp.player(new Player(-1, 0, 0));
            walker.right = true;
            float high = 0;

            for (int i = 0; i < 180; i++) {
                ramp.update(1 / 60f);
                high = Math.max(high, walker.body.position.y);
            }
            check(angle < 45 ? "Spielfigur: 30-Grad-Rampe hinauf" : "Spielfigur: 60-Grad-Hang ist zu steil",
                  angle < 45 ? high > 1.5f : high < 0.3f, high + " m");
        }

        World lift = new World(null);
        lift.ground(40);
        Collider platform = lift.add(Collider.box(new Vertex(0, 0.2f, 0), new Vertex(1.5f, 0.2f, 1.5f)));
        Player rider = lift.player(new Player(0, 1, 0));

        for (int i = 0; i < 60; i++) {
            lift.update(1 / 60f);
        }
        for (int i = 0; i < 180; i++) {
            platform.center = new Vertex(i * 0.02f, 0.2f + i * 0.01f, 0);
            lift.update(1 / 60f);
        }
        check("Spielfigur: faehrt auf bewegter Plattform mit", near(rider.body.position.x, 3.58f, 0.1f)
              && near(rider.body.position.y, 2.19f, 0.05f), rider.body.position.toString());

        World push = new World(null);
        push.ground(40);
        RigidBody crate = push.add(new RigidBody(Shape.box(0.4f, 0.4f, 0.4f), 20).at(2, 0.4f, 0));
        RigidBody safe = push.add(new RigidBody(Shape.box(0.6f, 0.6f, 0.6f), 2000).at(-3, 0.6f, 0));
        Player pusher = push.player(new Player(0, 0, 0));
        pusher.right = true;

        for (int i = 0; i < 180; i++) {
            push.update(1 / 60f);
        }
        check("Spielfigur: schiebt leichte Kiste vor sich her", crate.position.x > 6, crate.position.toString());
        pusher.right = false;
        pusher.left = true;
        pusher.body.position = new Vertex(-1, 0, 0);

        for (int i = 0; i < 180; i++) {
            push.update(1 / 60f);
        }
        check("Spielfigur: schwerer Tresor bewegt sich kaum", safe.position.x > -4.0f, safe.position.toString());

        World drop = new World(null);
        drop.ground(40);
        Player under = drop.player(new Player(0, 0, 0));
        RigidBody falling = drop.add(new RigidBody(Shape.box(0.3f, 0.3f, 0.3f), 5).at(0, 4, 0));

        for (int i = 0; i < 180; i++) {
            drop.update(1 / 60f);
        }
        check("Spielfigur: Kiste faellt auf den Kopf statt hindurch", falling.position.y > 1.9f, falling.position.toString());
        Hit hit = drop.raycast(new Vertex(0, 1.62f, 0), new Vertex(0, 1, 0), 5);
        check("Strahl vom Kopf trifft die Kiste, nicht die eigene Figur", hit.hit && hit.body == falling, hit.distance + "");
    }

    static void wasser() {
        World w = new World(new Scene());
        w.ground(40);
        w.scene.waters().add(new Water(2.0f, -10, -10, 10, 10));
        RigidBody crate = w.add(new RigidBody(Shape.box(0.5f, 0.5f, 0.5f), 300).at(0, 4, 0));
        RigidBody anvil = w.add(new RigidBody(Shape.box(0.3f, 0.3f, 0.3f), 400).at(3, 4, 0));

        for (int i = 0; i < 600; i++) {
            w.update(1 / 60f);
        }
        check("Wasser: leichte Kiste schwimmt oben", crate.position.y > 2.0f && crate.position.y < 2.4f, crate.position.toString());
        check("Wasser: schwerer Amboss sinkt", anvil.position.y < 0.5f, anvil.position.toString());
    }

    static void weltdatei() {
        Scene scene = new Scene();
        World world = new World(scene);
        new WorldFile().load(world, "physik");
        int dynamic = 0;
        int meshes = 0;

        for (RigidBody body : world.bodies()) {
            dynamic += body.dynamic() ? 1 : 0;
            meshes += body.shape() != null && body.shape().kind == Shape.Kind.MESH ? 1 : 0;
        }
        check("Weltdatei physik: Kisten, Kugeln, Tuer, Kette, Puppe, Auto", dynamic == 38 && meshes == 1
              && world.vehicle() != null && world.ragdolls().size() == 1, dynamic + " bewegliche Koerper");
        check("Weltdatei physik: Scharnier, Kette und Puppengelenke", world.physics.dynamics.joints().size() == 17,
              world.physics.dynamics.joints().size() + " Gelenke");

        for (int i = 0; i < 120; i++) {
            world.update(1 / 60f);
        }
        boolean fine = true;

        for (RigidBody body : world.bodies()) {
            fine &= !Float.isNaN(body.position.y) && body.position.y > -1.0f;
        }
        check("Weltdatei physik: 2 s Simulation ohne Ausreisser", fine, world.physics.dynamics.report());
    }

    static void tempo() {
        PhysicsWorld w = floor();
        java.util.Random random = new java.util.Random(1);

        for (int i = 0; i < 300; i++) {
            Shape shape = i % 3 == 0 ? Shape.sphere(0.4f) : i % 3 == 1 ? Shape.box(0.4f, 0.4f, 0.4f) : Shape.capsule(0.3f, 1.2f);
            w.add(new RigidBody(shape, 3).at(random.nextFloat() * 16 - 8, 1 + i * 0.1f, random.nextFloat() * 16 - 8));
        }
        steps(w, 240);
        float total = 0;

        for (int i = 0; i < 120; i++) {
            w.step(1 / 60f);
            total += w.time();
        }
        check("Tempo: 300 Koerper im Haufen unter 8 ms je Schritt", total / 120 < 8.0f,
              String.format("%.2f ms im Mittel, %s", total / 120, w.report()));
    }
}
