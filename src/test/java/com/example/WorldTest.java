package com.example;

import com.example.engine.world.Collider;
import com.example.engine.world.Emitter;
import com.example.engine.world.Item;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;
import com.example.engine.world.WorldLoader;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Scene;

import static com.example.Check.*;

public class WorldTest {
    public static void run() {
        basics();
        probes();
        clearing();
        background();
        settings();
        itemsFromWorld();
        emitter();
    }

    static void basics() {
        Scene scene = new Scene();
        World world = new World(scene);
        WorldFile file = new WorldFile();
        file.load(world, "default");

        check("Welt: 8 Objekte", scene.nodes().size() == 8, scene.nodes().size() + "");
        check("Welt: 4 Koerper + 1 Zone", world.colliders().size() == 5, world.colliders().size() + "");
        check("Welt: 2 Lichter", scene.lights().size() == 2, scene.lights().size() + "");
        check("Welt: Startpunkt", near(file.playerStart().z, 4.5f), file.playerStart().toString());
        check("Welt: Sonne fällt nach unten", scene.sun.y < 0, scene.sun.toString());
        check("Welt: Schwerkraft uebernommen", near(world.physics.gravity, -18.0f), world.physics.gravity + "");
        check("Welt: Zone hat Namen", world.colliders().get(4).name.equals("Torbogen"),
              world.colliders().get(4).name);
        check("Welt: Bodenkoerper versetzt", near(world.colliders().get(0).center.y, -0.5f),
              world.colliders().get(0).center.y + "");
        check("Welt: Kugel skaliert", near(scene.nodes().get(2).size.x, 0.6f),
              scene.nodes().get(2).size.x + "");
        check("Welt: Lampe leuchtet", scene.nodes().get(3).material.emissive.x > 1.0f,
              scene.nodes().get(3).material.emissive.toString());

        try {
            new WorldFile().load(new World(new Scene()), "gibtesnicht");
            check("Welt: fehlende Datei meldet sich", false, "keine Ausnahme");
        } catch (RuntimeException e) {
            check("Welt: fehlende Datei meldet sich", e.getMessage().contains("nicht gefunden"), e.getMessage());
        }
    }

    static void probes() {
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

    static void settings() {
        Scene scene = new Scene();
        World world = new World(scene);

        new WorldFile().load(world, "default");

        check("Welt: Spiegelkasten an", scene.probeBox, "");
        check("Welt: Kasten gelesen",
              near(scene.probeMin.x, -20.0f) && near(scene.probeMax.y, 8.0f),
              scene.probeMin.x + " / " + scene.probeMax.y);
        check("Welt: Spiegelstaerke gelesen", near(scene.reflection, 1.0f), scene.reflection + "");

        check("Welt: tagsueber scheint die Sonne", !scene.moon && scene.sunColor.x > 1.0f, scene.sunColor.x + "");
        check("Welt: tagsueber kein Nebel", near(scene.fog, 0.0f), scene.fog + "");

        Material ground = scene.find("boden").material;
        Material crate = scene.find("kiste").material;
        Material crystal = scene.find("edelstein").material;
        Material pane = scene.find("scheibe").material;

        check("Material: Klarlack auf der Kiste, aber dezent",
              crate.clearcoat > 0.0f && crate.clearcoat < 0.4f, crate.clearcoat + "");
        check("Material: Boden ist rauer als Holz", ground.roughness > crate.roughness,
              ground.roughness + " > " + crate.roughness);
        check("Material: Putz spiegelt schwaecher als Holz",
              ground.specular < crate.specular, ground.specular + " < " + crate.specular);
        check("Material: Metall ist metallisch", near(scene.find("kugel").material.metallic, 1.0f), "");
        check("Material: Kristall bricht das Licht",
              crystal.refracting && near(crystal.ior, 1.62f), crystal.ior + "");
        check("Material: Glas ist durchsichtig", pane.transparent(), pane.alpha + "");
        check("Material: Absorption gelesen", near(pane.absorption.x, 0.06f), pane.absorption.x + "");
        check("Material: Glas ist glatt", pane.roughness < 0.1f, pane.roughness + "");
        check("Material: Leuchten gelesen", scene.find("lampe") == null
              || scene.find("lampe").material.emissive.x > 0.0f, "");
        check("Material: normales Material bricht nichts", !ground.refracting, "");

        new WorldFile().load(world, "nacht");
        check("Welt: Nacht spiegelt staerker", near(scene.reflection, 1.15f), scene.reflection + "");
        check("Welt: Nacht hat eine flache Himmelsfarbe",
              near(scene.skyHorizon.x, scene.skyZenith.x), scene.skyHorizon.x + "");
        check("Welt: nachts scheint der Mond", scene.moon, "");
        check("Welt: Mondlicht ist kuehl", scene.sunColor.z > scene.sunColor.x, scene.sunColor + "");
        check("Welt: Nebel in der Nacht", scene.fog > 0.0f, scene.fog + "");
        check("Welt: Nebel nimmt die Horizontfarbe", scene.fogColor() == scene.skyHorizon, "");

        new WorldFile().load(world, "default");
        check("Welt: Wechsel zurueck bringt die Sonne", !scene.moon && near(scene.fog, 0.0f), scene.fog + "");
    }

    static void itemsFromWorld() {
        Scene scene = new Scene();
        World world = new World(scene);

        new WorldFile().load(world, "default");

        check("Weltdatei: Knoten haben Namen", scene.find("kiste") != null, "");
        check("Weltdatei: ein Gegenstand", world.items().size() == 1, world.items().size() + "");

        Item stone = world.item("Kristall");

        check("Weltdatei: Gegenstand gefunden", stone != null, "");
        check("Weltdatei: Trefferradius gelesen", stone != null && near(stone.radius, 0.7f),
              stone == null ? "-" : stone.radius + "");
        check("Weltdatei: Reichweite gelesen", stone != null && near(stone.range, 4.0f),
              stone == null ? "-" : stone.range + "");
        check("Weltdatei: Gegenstand haengt am Knoten",
              stone != null && stone.node == scene.find("edelstein"), "");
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
}
