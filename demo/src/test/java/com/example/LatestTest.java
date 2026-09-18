package com.example;

import java.util.List;

import com.example.anim.Bone;
import com.example.anim.BoneTrack;
import com.example.anim.Clip;
import com.example.anim.Skeleton;
import com.example.game.Collider;
import com.example.game.Emitter;
import com.example.game.PathFinder;
import com.example.game.World;
import com.example.game.WorldFile;
import com.example.game.WorldLoader;
import com.example.math.Matrix;
import com.example.math.Vertex;
import com.example.mesh.Mesh;
import com.example.mesh.Rig;
import com.example.net.Client;
import com.example.net.Server;
import com.example.render.ShadowMap;
import com.example.scene.Material;
import com.example.scene.Scene;

public class LatestTest {
    public static int failures;
    static int ok, bad;

    public static void run() {
        pathFinder();
        skeleton();
        clip();
        skinning();
        emitter();
        clearing();
        worldFile();
        background();
        network();
        splits();

        System.out.printf("%n%d bestanden, %d fehlgeschlagen%n", ok, bad);
        failures = bad;
    }

    static void pathFinder() {
        PathFinder open = new PathFinder(10.0f, 1.0f);
        open.bake(List.of(), 0.5f);

        List<Vertex> path = open.find(new Vertex(-4, 0, -4), new Vertex(4, 0, 4), 0.5f);

        check("Weg: freies Feld ergibt einen Weg", !path.isEmpty(), path.size() + " Punkte");
        check("Weg: beginnt beim Start",
              !path.isEmpty() && near(path.get(0).x, -3.5f) && near(path.get(0).z, -3.5f),
              path.isEmpty() ? "leer" : path.get(0).x + " / " + path.get(0).z);
        check("Weg: endet beim Ziel",
              !path.isEmpty() && near(path.get(path.size() - 1).x, 4.5f)
                              && near(path.get(path.size() - 1).z, 4.5f),
              path.isEmpty() ? "leer" : path.get(path.size() - 1).x + "");
        check("Weg: diagonal ist kuerzer als ringsherum", path.size() <= 10, path.size() + " Punkte");

        PathFinder wall = new PathFinder(10.0f, 1.0f);
        wall.bake(List.of(Collider.box(new Vertex(0, 0, 0), new Vertex(0.5f, 1.0f, 6.0f))), 0.5f);

        check("Weg: Mauer ist gesperrt", wall.blocked(wall.cellX(0.0f), wall.cellZ(0.0f)), "");
        check("Weg: neben der Mauer ist frei", !wall.blocked(wall.cellX(4.0f), wall.cellZ(4.0f)), "");

        List<Vertex> around = wall.find(new Vertex(-3, 0, 0), new Vertex(3, 0, 0), 0.5f);

        check("Weg: fuehrt um die Mauer herum", around.size() > 7, around.size() + " Punkte");
        check("Weg: kreuzt die Mauer nicht", clearOf(around, wall), "");

        PathFinder box = new PathFinder(10.0f, 1.0f);
        box.bake(List.of(
                Collider.box(new Vertex(6, 0, 5), new Vertex(2.0f, 1.0f, 0.5f)),
                Collider.box(new Vertex(6, 0, 7), new Vertex(2.0f, 1.0f, 0.5f)),
                Collider.box(new Vertex(5, 0, 6), new Vertex(0.5f, 1.0f, 2.0f)),
                Collider.box(new Vertex(7, 0, 6), new Vertex(0.5f, 1.0f, 2.0f))), 0.5f);

        check("Weg: eingemauertes Ziel ergibt keinen Weg",
              box.find(new Vertex(0, 0, 0), new Vertex(6, 0, 6), 0.5f).isEmpty(), "");
        check("Weg: ausserhalb des Feldes ergibt keinen Weg",
              open.find(new Vertex(0, 0, 0), new Vertex(99, 0, 99), 0.5f).isEmpty(), "");
    }

    static boolean clearOf(List<Vertex> path, PathFinder finder) {
        for (Vertex point : path) {
            if (finder.blocked(finder.cellX(point.x), finder.cellZ(point.z))) {
                return false;
            }
        }
        return !path.isEmpty();
    }

    static void skeleton() {
        Skeleton skeleton = new Skeleton();

        Bone hip = skeleton.add("huefte", -1);
        Bone knee = skeleton.add("knie", 0);

        knee.position = new Vertex(0.0f, 1.0f, 0.0f);
        skeleton.bindPose();

        float[] palette = skeleton.palette();

        check("Skelett: zwei Knochen", skeleton.count() == 2, skeleton.count() + "");
        check("Skelett: Ruhelage ergibt Einheitsmatrizen",
              identity(palette, 0) && identity(palette, 1), "");

        Vertex kneeRest = position(skeleton.worldOf(1));
        check("Skelett: Kind steht ueber dem Vater", near(kneeRest.y, 1.0f), kneeRest.y + "");

        hip.rotation = new Vertex(0.0f, 0.0f, 90.0f);
        skeleton.pose();

        Vertex bent = position(skeleton.worldOf(1));

        check("Skelett: Drehung bewegt das Kind", Math.abs(bent.y) < 0.01f, bent.y + "");
        check("Skelett: Laenge bleibt gleich", near(length(bent), 1.0f), length(bent) + "");
        check("Skelett: Vater bleibt im Ursprung", near(length(position(skeleton.worldOf(0))), 0.0f), "");

        float[] bentPalette = skeleton.palette();
        check("Skelett: Palette ist jetzt keine Einheitsmatrix", !identity(bentPalette, 1), "");

        check("Skelett: Knochen wird am Namen gefunden", skeleton.find("knie") == knee, "");
        check("Skelett: unbekannter Name ergibt null", skeleton.find("kopf") == null, "");
    }

    static void clip() {
        Skeleton skeleton = new Skeleton();
        skeleton.add("huefte", -1);
        skeleton.bindPose();

        Clip walk = new Clip("gehen");
        walk.track("huefte").key(0.0f, 0, 0, 0).key(1.0f, 0, 90, 0).key(2.0f, 0, 0, 0);

        check("Bewegung: Laenge ist die letzte Zeit", near(walk.length(), 2.0f), walk.length() + "");

        walk.update(skeleton, 0.5f);
        check("Bewegung: Mitte wird weich geblendet",
              near(skeleton.get(0).rotation.y, 45.0f), skeleton.get(0).rotation.y + "");

        walk.update(skeleton, 0.5f);
        check("Bewegung: voller Ausschlag bei 1 s",
              near(skeleton.get(0).rotation.y, 90.0f), skeleton.get(0).rotation.y + "");

        walk.update(skeleton, 1.6f);
        check("Bewegung: Schleife faengt vorne an", walk.time() < 1.0f, walk.time() + "");

        walk.rewind();
        check("Bewegung: zurueckgespult", near(walk.time(), 0.0f), walk.time() + "");

        BoneTrack track = new BoneTrack("huefte").key(1.0f, 0, 10, 0).key(0.0f, 0, 0, 0);
        check("Spur: Schluesselbilder werden sortiert", near(track.at(0.0f).y, 0.0f), track.at(0.0f).y + "");
        check("Spur: vor dem Anfang bleibt der erste Wert", near(track.at(-5.0f).y, 0.0f), "");
        check("Spur: nach dem Ende bleibt der letzte Wert", near(track.at(9.0f).y, 10.0f), track.at(9.0f).y + "");

        Clip once = new Clip("sprung");
        once.loop = false;
        once.track("huefte").key(0.0f, 0, 0, 0).key(1.0f, 0, 30, 0);
        once.update(skeleton, 5.0f);
        check("Bewegung: ohne Schleife bleibt sie am Ende stehen", near(once.time(), 1.0f), once.time() + "");
    }

    static void skinning() {
        Mesh limb = Rig.limb(2.0f, 0.25f, 8, 4);

        check("Haut: Mesh ist gewichtet", limb.skinned(), "");

        int count = limb.verts.length / Mesh.STRIDE;

        check("Haut: ein Indexpaar je Ecke", limb.boneIndex.length == count * 2, limb.boneIndex.length + "");

        boolean sums = true;
        boolean bottom = true;
        boolean top = true;

        for (int i = 0; i < count; i++) {
            float a = limb.boneWeight[i * 2];
            float b = limb.boneWeight[i * 2 + 1];
            float y = limb.verts[i * Mesh.STRIDE + 1];

            sums &= Math.abs(a + b - 1.0f) < 0.001f;

            if (y < -0.9f) bottom &= a > 0.9f;
            if (y > 0.9f) top &= b > 0.9f;
        }

        check("Haut: Gewichte ergeben zusammen 1", sums, "");
        check("Haut: unten haelt der erste Knochen", bottom, "");
        check("Haut: oben haelt der zweite Knochen", top, "");

        Mesh plain = Mesh.cube();
        check("Haut: ein Wuerfel ist ungewichtet", !plain.skinned(), "");
    }

    static void emitter() {
        Emitter emitter = new Emitter();
        emitter.rate = 10.0f;

        check("Quelle: 0.1 s bei Rate 10 ergibt 1 Teilchen", emitter.due(0.1f) == 1, "");

        int total = 0;
        for (int i = 0; i < 20; i++) {
            total += emitter.due(0.05f);
        }

        check("Quelle: 1 s ergibt 10 Teilchen", total == 10, total + "");
        check("Quelle: sehr kleiner Schritt ergibt nichts", emitter.due(0.001f) == 0, "");
    }

    static void clearing() {
        Scene scene = new Scene();
        World world = new World(scene);

        scene.add(Mesh.cube(), Material.matt(1, 1, 1));
        scene.addLight(0, 1, 0, 1, 1, 1, 4.0f);
        scene.addProbe(2, 1, 2);
        world.add(Collider.box(new Vertex(0, 0, 0), new Vertex(1, 1, 1)));
        world.add(new Emitter());
        world.bakePath(8.0f, 1.0f, 0.5f);

        check("Leeren: vorher ist etwas da",
              scene.nodes().size() == 1 && scene.lights().size() == 1
              && world.colliders().size() == 1 && world.emitters().size() == 1, "");

        world.clear();

        check("Leeren: Dinge sind weg", scene.nodes().isEmpty(), scene.nodes().size() + "");
        check("Leeren: Lichter sind weg", scene.lights().isEmpty(), "");
        check("Leeren: Koerper sind weg", world.colliders().isEmpty(), "");
        check("Leeren: Quellen sind weg", world.emitters().isEmpty(), "");
        check("Leeren: Wegnetz ist weg", world.pathFinder() == null, "");
        check("Leeren: Sonden fallen auf die Standardsonde zurueck",
              scene.probes().size() == 1, scene.probes().size() + "");
    }

    static void worldFile() {
        Scene scene = new Scene();
        World world = new World(scene);
        WorldFile file = new WorldFile();

        file.load(world, "default");

        check("Weltdatei: Dinge geladen", scene.nodes().size() == 8, scene.nodes().size() + "");
        check("Weltdatei: zwei Lichter", scene.lights().size() == 2, scene.lights().size() + "");
        check("Weltdatei: eine Teilchenquelle", world.emitters().size() == 1, world.emitters().size() + "");
        check("Weltdatei: drei Sonden", scene.probes().size() == 3, scene.probes().size() + "");
        check("Weltdatei: erste Sonde steht frei ueber dem Boden",
              near(scene.probes().get(0).y, 2.4f) && near(scene.probes().get(0).z, 3.0f),
              scene.probes().get(0).y + " / " + scene.probes().get(0).z);
        check("Weltdatei: keine Sonde steckt in der Kiste", freeOfCrate(scene), "");
        check("Weltdatei: drei Schattenstufen", scene.cascades == 3, scene.cascades + "");
        check("Weltdatei: zwei Punktschatten", scene.pointShadows == 2, scene.pointShadows + "");
        check("Weltdatei: Startpunkt gelesen", near(file.playerStart().z, 4.5f), file.playerStart().z + "");

        Mesh crystal = Mesh.loadObj("/models/kristall.obj");
        check("Modell: OBJ geladen", crystal.verts.length > 0 && crystal.indices.length > 0,
              crystal.indices.length / 3 + " Dreiecke");

        file.load(world, "nacht");

        check("Weltdatei: zweite Welt ersetzt die erste", scene.nodes().size() == 5, scene.nodes().size() + "");
        check("Weltdatei: zwei Schattenstufen in der Nacht", scene.cascades == 2, scene.cascades + "");
        check("Weltdatei: zwei Quellen in der Nacht", world.emitters().size() == 2, world.emitters().size() + "");
    }

    static boolean freeOfCrate(Scene scene) {
        for (Vertex probe : scene.probes()) {
            if (Math.abs(probe.x) < 0.8f && Math.abs(probe.z) < 0.8f && probe.y < 1.4f) {
                return false;
            }
        }
        return true;
    }

    static void background() {
        Scene scene = new Scene();
        World world = new World(scene);
        WorldLoader loader = new WorldLoader();

        loader.begin("default");

        for (int i = 0; i < 400 && !loader.ready(); i++) {
            sleep(10);
        }

        check("Hintergrund: fertig geladen", loader.ready(), "");
        check("Hintergrund: Ziel ist noch leer", scene.nodes().isEmpty(), "");

        boolean done = loader.finish(world);

        check("Hintergrund: uebernommen", done && scene.nodes().size() == 8, scene.nodes().size() + "");
        check("Hintergrund: Lichter uebernommen", scene.lights().size() == 2, "");
        check("Hintergrund: Koerper uebernommen", world.colliders().size() > 0, world.colliders().size() + "");
        check("Hintergrund: Sonden uebernommen", scene.probes().size() == 3, scene.probes().size() + "");
        check("Hintergrund: Startpunkt gelesen", near(loader.playerStart().z, 4.5f), "");
        check("Hintergrund: danach laeuft nichts mehr", !loader.loading() && !loader.ready(), "");

        WorldLoader broken = new WorldLoader();
        broken.begin("gibtesnicht");

        for (int i = 0; i < 400 && !broken.ready(); i++) {
            sleep(10);
        }

        check("Hintergrund: fehlende Welt meldet einen Fehler", broken.error() != null, broken.error() + "");
        check("Hintergrund: fehlende Welt wird nicht uebernommen", !broken.finish(world), "");
        check("Hintergrund: alte Welt bleibt stehen", scene.nodes().size() == 8, scene.nodes().size() + "");
    }

    static void network() {
        Server server = new Server();
        Client client = new Client();

        check("Netz: Server startet", server.start(0), "");

        int port = server.port();

        check("Netz: Server kennt seinen Port", port > 0, port + "");
        check("Netz: Mitspieler verbindet sich", client.connect("127.0.0.1", port), "");

        for (int i = 0; i < 200 && server.clients() == 0; i++) {
            sleep(10);
        }

        check("Netz: Server zaehlt den Mitspieler", server.clients() == 1, server.clients() + "");

        client.send("p 1.0 2.0 3.0");

        List<String> atServer = waitFor(server::take);

        check("Netz: Server hoert den Mitspieler",
              atServer.size() == 1 && atServer.get(0).equals("p 1.0 2.0 3.0"), atServer + "");

        server.send("p 9.0 8.0 7.0");

        List<String> atClient = waitFor(client::take);

        check("Netz: Mitspieler hoert den Server",
              atClient.size() == 1 && atClient.get(0).equals("p 9.0 8.0 7.0"), atClient + "");

        client.close();
        check("Netz: Mitspieler ist getrennt", !client.connected(), "");

        for (int i = 0; i < 200 && server.clients() > 0; i++) {
            sleep(10);
        }

        check("Netz: Server merkt das Trennen", server.clients() == 0, server.clients() + "");

        server.stop();
        check("Netz: Server ist aus", !server.running(), "");
        check("Netz: ohne Server gibt es keine Verbindung", !new Client().connect("127.0.0.1", 1), "");
    }

    static void splits() {
        float[] ends = ShadowMap.splits(3, 0.1f, 100.0f);

        check("Stufen: drei Grenzen", ends.length == 3, ends.length + "");
        check("Stufen: steigen an", ends[0] < ends[1] && ends[1] < ends[2],
              ends[0] + " / " + ends[1] + " / " + ends[2]);
        check("Stufen: letzte Grenze ist die Sichtweite", near(ends[2], 100.0f), ends[2] + "");
        check("Stufen: erste Stufe ist nah", ends[0] < 20.0f, ends[0] + "");
        check("Stufen: eine Stufe geht bis ans Ende", near(ShadowMap.splits(1, 0.1f, 50.0f)[0], 50.0f), "");
    }

    static List<String> waitFor(java.util.function.Supplier<List<String>> source) {
        for (int i = 0; i < 200; i++) {
            List<String> messages = source.get();

            if (!messages.isEmpty()) {
                return messages;
            }
            sleep(10);
        }
        return List.of();
    }

    static void sleep(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    static Vertex position(Matrix matrix) {
        return new Vertex(matrix.m[12], matrix.m[13], matrix.m[14]);
    }

    static float length(Vertex v) {
        return (float) Math.sqrt(v.x * v.x + v.y * v.y + v.z * v.z);
    }

    static boolean identity(float[] palette, int bone) {
        for (int i = 0; i < 16; i++) {
            float wanted = i % 5 == 0 ? 1.0f : 0.0f;

            if (Math.abs(palette[bone * 16 + i] - wanted) > 0.001f) {
                return false;
            }
        }
        return true;
    }

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    static void check(String name, boolean pass, String detail) {
        System.out.printf("  %-46s %-9s %s%n", name, pass ? "ok" : "FEHLER", detail);
        if (pass) ok++; else bad++;
    }
}
