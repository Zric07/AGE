package com.example;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.example.engine.assets.Resources;
import com.example.engine.cinema.Cutscene;
import com.example.engine.cinema.Sequence;
import com.example.engine.editor.EditorCheck;
import com.example.engine.editor.MaterialBlock;
import com.example.engine.editor.WorldDocument;
import com.example.engine.math.Vertex;
import com.example.engine.render.Camera;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Heightmap;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.TerrainBrush;
import com.example.engine.world.Prefab;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class EditingTest {
    public static void run() throws Exception {
        pinsel();
        malen();
        gelaendeDatei();
        rueckgaengig();
        bauteile();
        material();
        dateien();
        sequenz();
        zwischensequenz();
        eigenschaften();
        formen();
        gelaendeAnlegen();
    }

    static void formen() {
        for (Heightmap.Shape shape : Heightmap.Shape.values()) {
            Heightmap a = Heightmap.generate(129, 1.0f, 40.0f, 3, shape);
            Heightmap b = Heightmap.generate(129, 1.0f, 40.0f, 3, shape);
            boolean inside = a.low() >= -0.01f && a.high() <= 40.01f;
            check("Gelaendeform " + shape.word() + ": im Bereich und gleich beim gleichen Samen",
                  inside && a.heights[4000] == b.heights[4000], a.low() + ".." + a.high());
        }

        Heightmap flat = Heightmap.generate(129, 1.0f, 10.0f, 3, Heightmap.Shape.FLAT);
        check("Gelaendeform: flach bleibt flach", flat.high() - flat.low() < 2.0f, (flat.high() - flat.low()) + " m");
        Heightmap island = Heightmap.generate(129, 1.0f, 40.0f, 3, Heightmap.Shape.ISLAND);
        float corner = island.heights[0];
        float middle = island.heights[64 * 129 + 64];
        check("Gelaendeform: Insel hat Meer am Rand und Land in der Mitte", corner < 40.0f * 0.2f && middle > 40.0f * 0.25f,
              corner + " / " + middle);
        check("Gelaendeform: Namen deutsch und englisch", Heightmap.Shape.named("berge") == Heightmap.Shape.MOUNTAINS
              && Heightmap.Shape.named("island") == Heightmap.Shape.ISLAND && Heightmap.Shape.named("vulkan") == null, "");
    }

    static void gelaendeAnlegen() {
        com.example.engine.ui.Language.bundle("editor");
        WorldDocument doc = WorldDocument.parse("time 12\nmaterial holz 0.5 0.3 0.1 0 0.8\nmesh baum tree 1\n"
                + "object baum holz 0 0 0\nplant baum holz 5 -20 -20 20 20\n");
        EditorCheck.terrain(doc, "insel", 0, 30.0f, true);
        String text = doc.text();
        int terrainLine = text.indexOf("\nterrain ");
        int plantLine = text.indexOf("\nplant ");
        check("Gelaende anlegen: Zeilen vor den Pflanzen", terrainLine >= 0 && plantLine > terrainLine, "");
        check("Gelaende anlegen: Bodenarten mit Namen", EditorCheck.layers(doc).equals(List.of("Wiese", "Waldboden", "Kies", "Fels")),
              EditorCheck.layers(doc).toString());
        check("Gelaende anlegen: Wasser und Gras", text.contains("\nwater ") && text.contains("\ngrass 0 "), "");

        Scene scene = new Scene();
        World world = new World(scene);
        new WorldFile().loadText(world, text);
        check("Gelaende anlegen: Welt laedt mit Gelaende, Wasser und Pflanzen", scene.terrain != null
              && scene.terrain.map.size == 257 && scene.waters().size() == 1 && scene.terrain.layers().size() == 4,
              scene.nodes().size() + " Teile");

        EditorCheck.terrain(doc, "berge", 1, 120.0f, false);
        String again = doc.text();
        check("Gelaende anlegen: Ersetzen laesst nur ein Gelaende uebrig", again.split("\nterrain ", -1).length == 2
              && again.contains("gelaende_schnee") && again.contains("\nwater "), "");
        doc.undo();
        check("Gelaende anlegen: Rueckgaengig stellt das alte her", doc.text().equals(text), "");
    }

    static void eigenschaften() {
        WorldDocument doc = WorldDocument.parse("mesh k cube\nmaterial m 1 1 1 0 0.5\nobject k m 1 0 2 kiste\n"
                + "model /models/mensch.glb 0 0 0 wirt\nplay Stehen\n");
        WorldDocument.Entry box = doc.entries().get(0);
        doc.begin();
        doc.rename(box, "grosse kiste");
        doc.commit();
        check("Eigenschaften: Objekt umbenannt, Leerzeichen werden ersetzt", doc.line(2).equals("object k m 1 0 2 grosse_kiste"),
                doc.line(2));

        WorldDocument.Entry figure = doc.entries().get(1);
        doc.begin();
        doc.attach(figure, "graph", "held");
        doc.commit();
        figure = doc.entries().get(1);
        check("Eigenschaften: Graph an Figur gehaengt", "held".equals(doc.attached(figure, "graph")) && figure.end - figure.line == 3,
                doc.text());
        doc.begin();
        doc.attach(figure, "graph", "schritte");
        doc.commit();
        figure = doc.entries().get(1);
        check("Eigenschaften: Graph ersetzt statt verdoppelt", "schritte".equals(doc.attached(figure, "graph"))
                && figure.end - figure.line == 3, doc.text());
        doc.begin();
        doc.detach(figure, "graph");
        doc.commit();
        figure = doc.entries().get(1);
        check("Eigenschaften: Graph entfernt", doc.attached(figure, "graph") == null && figure.end - figure.line == 2, doc.text());

        WorldDocument.Entry named = doc.entries().get(1);
        doc.begin();
        doc.rename(named, "koch");
        doc.commit();
        check("Eigenschaften: Figur umbenannt, Rueckgaengig in einem Schritt", doc.line(3).endsWith(" koch") && doc.undo()
                && doc.line(3).endsWith(" wirt"), doc.line(3));
    }

    static Terrain flat() {
        Terrain terrain = new Terrain(new Heightmap(65, 1.0f));
        terrain.layer(Material.matt(0.3f, 0.5f, 0.2f));
        terrain.layer(Material.matt(0.5f, 0.4f, 0.3f));
        terrain.paint(1L);
        terrain.takeDirty();
        return terrain;
    }

    static void pinsel() {
        Terrain terrain = flat();
        TerrainBrush brush = new TerrainBrush();
        brush.adopt(terrain);
        brush.radius = 5.0f;
        brush.strength = 1.0f;
        brush.hardness = 0.5f;

        brush.begin(0.0f, 0.0f);

        for (int i = 0; i < 10; i++) {
            brush.apply(0.0f, 0.0f, 0.05f);
        }

        int[] region = terrain.takeDirty();
        TerrainBrush.Stroke stroke = brush.end();
        float middle = terrain.height(0.0f, 0.0f);
        float outside = terrain.height(8.0f, 0.0f);

        check("Gelaende: Heben hebt die Mitte", middle > 3.0f && outside == 0.0f, middle + " / " + outside);
        check("Gelaende: nur der Pinselbereich ist neu", region != null && region[0] >= 26 && region[2] <= 38,
              java.util.Arrays.toString(region));

        float[] box = new float[6];
        terrain.box(0, 1, 1, box);
        check("Gelaende: Huellen wachsen mit", box[4] >= middle - 0.001f, box[4] + "");
        check("Gelaende: Himmelslicht in der Senke neu", terrain.shade != null, "");

        stroke.undo();
        check("Gelaende: Rueckgaengig macht flach", terrain.height(0.0f, 0.0f) == 0.0f, terrain.height(0.0f, 0.0f) + "");
        stroke.redo();
        check("Gelaende: Wiederholen hebt wieder", near(terrain.height(0.0f, 0.0f), middle, 0.0001f), "");

        brush.mode = TerrainBrush.Mode.SMOOTH;
        brush.begin(0.0f, 0.0f);

        for (int i = 0; i < 20; i++) {
            brush.apply(0.0f, 0.0f, 0.05f);
        }
        brush.end();
        check("Gelaende: Glaetten senkt die Spitze", terrain.height(0.0f, 0.0f) < middle, terrain.height(0.0f, 0.0f) + "");

        brush.mode = TerrainBrush.Mode.FLATTEN;
        brush.begin(10.0f, 10.0f);

        for (int i = 0; i < 40; i++) {
            brush.apply(2.0f, 0.0f, 0.05f);
        }
        brush.end();
        check("Gelaende: Ebnen zieht auf die Starthoehe", Math.abs(terrain.height(2.0f, 0.0f)) < 0.3f,
              terrain.height(2.0f, 0.0f) + "");
        check("Gelaende: Rand bleibt weich", brush.weight(0.0f) == 1.0f && brush.weight(5.0f) == 0.0f
              && brush.weight(4.0f) > 0.0f && brush.weight(4.0f) < 1.0f, brush.weight(4.0f) + "");
    }

    static void malen() {
        Terrain terrain = flat();
        TerrainBrush brush = new TerrainBrush();
        brush.adopt(terrain);
        brush.mode = TerrainBrush.Mode.PAINT;
        brush.layer = 1;
        brush.radius = 4.0f;
        brush.strength = 1.0f;

        int before = terrain.splat[(32 * 65 + 32) * 4 + 1] & 0xFF;
        brush.begin(0.0f, 0.0f);

        for (int i = 0; i < 20; i++) {
            brush.apply(0.0f, 0.0f, 0.05f);
        }

        TerrainBrush.Stroke stroke = brush.end();
        int after = terrain.splat[(32 * 65 + 32) * 4 + 1] & 0xFF;
        boolean sums = true;

        for (int k = 0; k < terrain.splat.length; k += 4) {
            int sum = (terrain.splat[k] & 0xFF) + (terrain.splat[k + 1] & 0xFF) + (terrain.splat[k + 2] & 0xFF)
                    + (terrain.splat[k + 3] & 0xFF);
            sums &= sum == 255;
        }

        check("Malen: Bodenart deckt die Mitte", after > 240 && after > before, before + " -> " + after);
        check("Malen: Gewichte ergeben immer 255", sums, "");
        stroke.undo();
        check("Malen: Rueckgaengig stellt die Farbe her", (terrain.splat[(32 * 65 + 32) * 4 + 1] & 0xFF) == before, "");
        check("Malen: Hoehen bleiben beim Malen", terrain.height(0.0f, 0.0f) == 0.0f, "");
    }

    static void gelaendeDatei() throws Exception {
        Path folder = Files.createTempDirectory("agej-gelaende");
        Path previous = Resources.source();

        try {
            Terrain terrain = flat();
            TerrainBrush brush = new TerrainBrush();
            brush.adopt(terrain);
            brush.strength = 1.0f;
            brush.begin(0.0f, 0.0f);

            for (int i = 0; i < 10; i++) {
                brush.apply(0.0f, 0.0f, 0.05f);
            }
            brush.end();
            brush.mode = TerrainBrush.Mode.LOWER;
            brush.begin(12.0f, 12.0f);

            for (int i = 0; i < 10; i++) {
                brush.apply(12.0f, 12.0f, 0.05f);
            }
            brush.end();
            brush.mode = TerrainBrush.Mode.PAINT;
            brush.begin(-10.0f, 0.0f);
            brush.apply(-10.0f, 0.0f, 0.2f);
            brush.end();

            Files.createDirectories(folder.resolve("worlds"));
            float[] range = brush.saveHeights(folder.resolve("worlds/probe_hoehe.png"));
            brush.savePaint(folder.resolve("worlds/probe_farbe.png"));
            Files.writeString(folder.resolve("worlds/probe.world"), "terrain probe_hoehe.png 1.0 "
                    + WorldDocument.format(range[1]) + " " + WorldDocument.format(range[0]) + "\n"
                    + "material a 0.3 0.5 0.2 0.0 0.9\nmaterial b 0.5 0.4 0.3 0.0 0.9\n"
                    + "terrainlayer a 4.0\nterrainlayer b 4.0\nterrainpaint probe_farbe.png\n");
            Resources.source(folder);

            World world = new World(new Scene());
            new WorldFile().load(world, "probe");
            Terrain loaded = world.scene.terrain;
            float worst = 0.0f;

            for (int k = 0; k < loaded.map.heights.length; k++) {
                worst = Math.max(worst, Math.abs(loaded.map.heights[k] - terrain.map.heights[k]));
            }

            check("Gelaende: Hoehenbild mit Versatz geladen", worst < 0.01f && range[0] < 0.0f, worst + " / " + range[0]);
            check("Gelaende: Malbild bleibt erhalten", java.util.Arrays.equals(loaded.splat, terrain.splat), "");

            TerrainBrush other = new TerrainBrush();
            other.adopt(loaded);
            check("Gelaende: frisch geladen gilt als gespeichert", !other.edited(), "");
        } finally {
            Resources.source(previous);
        }
    }

    static void rueckgaengig() {
        WorldDocument doc = WorldDocument.parse("material stein 0.5 0.5 0.5 0.0 0.8\n");
        int[] counter = { 0 };

        doc.external(new WorldDocument.Undoable() {
            @Override
            public void undo() {
                counter[0]--;
            }

            @Override
            public void redo() {
                counter[0]++;
            }
        });

        for (int i = 1; i <= 5; i++) {
            MaterialBlock block = MaterialBlock.find(doc, "stein");
            block.surface(new Vertex(0.5f, 0.5f, 0.5f), 0.0f, 0.8f - i * 0.1f, new Vertex());
            doc.merging("material:stein");
            block.write(doc);
        }

        check("Rueckgaengig: Regler-Zuege sind ein Schritt", doc.undo() && doc.line(0).endsWith("0.8"), doc.line(0));
        check("Rueckgaengig: Fremdaktion kommt danach", doc.undo() && counter[0] == -1, counter[0] + "");
        check("Rueckgaengig: und wieder vorwaerts", doc.redo() && counter[0] == 0 && doc.redo()
              && doc.line(0).endsWith("0.3"), doc.line(0));
    }

    static void bauteile() {
        List<String> placed = Prefab.place(List.of("object m k 1.0 0.0 0.0 teil", "light 0.0 2.0 0.0 1 1 1 5"),
                new Vertex(5.0f, 1.0f, 0.0f), 90.0f, 2.0f);
        check("Bauteil: Lage wird gedreht und skaliert", placed.get(0).startsWith("object m k 5.0 1.0 -2.0"), placed.get(0));
        check("Bauteil: Drehung kommt dazu", placed.contains("rotate 0.0 90.0 0.0") && placed.contains("scale 2.0"), placed + "");
        check("Bauteil: Licht bekommt nur die Lage", placed.get(placed.size() - 1).startsWith("light 5.0 5.0 0.0"),
              placed.get(placed.size() - 1));

        World world = new World(new Scene());
        List<Integer> lines = new ArrayList<>();
        new WorldFile().made((line, thing) -> lines.add(line)).loadText(world, "sun -0.4 -1 -0.3 3\nprefab testkiste 5.0 0.0 0.0 90\n");
        Node part = world.scene.find("kistenteil");
        Vertex tip = part == null ? new Vertex() : part.position;

        check("Bauteil: Welt setzt es zusammen", part != null && near(tip.x, 5.0f) && near(tip.z, -1.0f) && near(tip.y, 0.5f),
              tip + "");
        check("Bauteil: gedrehtes Teil zeigt richtig", part != null && near(part.rotation.y, 90.0f), "");
        check("Bauteil: Teile melden die Bauteilzeile", !lines.isEmpty() && lines.stream().allMatch(l -> l == 2), lines + "");

        String problem = "";

        try {
            new WorldFile().loadText(new World(new Scene()), "prefab schleife 0 0 0\n");
        } catch (RuntimeException expected) {
            problem = expected.getMessage();
        }
        check("Bauteil: Endlosschleife wird erkannt", problem.contains("zu tief") && problem.startsWith("Weltdatei Zeile 1"),
              problem);

        try {
            problem = "";
            new WorldFile().loadText(new World(new Scene()), "prefab gibtesnicht 0 0 0\n");
        } catch (RuntimeException expected) {
            problem = expected.getMessage();
        }
        check("Bauteil: fehlende Datei nennt den Pfad", problem.contains("/prefabs/gibtesnicht.prefab"), problem);

        WorldDocument doc = WorldDocument.parse("prefab testkiste 1.0 0.0 2.0\n");
        WorldDocument.Entry entry = doc.entries().get(0);
        doc.rotate(entry, 0.0f, 45.0f, 0.0f);
        doc.scale(entry, 1.5f, 1.5f, 1.5f);
        check("Bauteil: Editor dreht und skaliert in der Zeile", doc.line(0).equals("prefab testkiste 1.0 0.0 2.0 45.0 1.5")
              && doc.entries().get(0).turns(), doc.line(0));
        check("Bauteil: Editor liest Drehung und Groesse zurueck", near(doc.rotation(doc.entries().get(0)).y, 45.0f)
              && near(doc.scale(doc.entries().get(0)).x, 1.5f), "");
    }

    static void material() {
        WorldDocument doc = WorldDocument.parse("material haut 0.8 0.6 0.5 0.0 0.5\ntexture stein\nmesh w cube\n");
        MaterialBlock block = MaterialBlock.find(doc, "haut");

        check("Material: Block mit Zusatzzeilen", block.lines().size() == 2 && block.texture().equals("stein"), block.lines() + "");

        block.surface(new Vertex(0.9f, 0.7f, 0.6f), 0.0f, 0.45f, new Vertex(0.1f, 0.0f, 0.0f));
        block.model(1, new Vertex(0.9f, 0.35f, 0.25f), 0.6f);
        block.texture("holz");
        block.write(doc);

        check("Material: Zeilen im Dokument", doc.line(0).equals("material haut 0.9 0.7 0.6 0.0 0.45 0.1 0.0 0.0")
              && doc.line(1).equals("texture holz") && doc.line(2).startsWith("skin 0.9 0.35 0.25 0.6")
              && doc.line(3).equals("mesh w cube"), doc.text());

        Material live = new Material(new Vertex(1, 1, 1), 0.0f, 0.5f);
        MaterialBlock.find(doc, "haut").apply(live);
        check("Material: Werte gehen ins Material", live.model == Material.SKIN && near(live.roughness, 0.45f)
              && near(live.emissive.x, 0.1f) && near(live.albedo.y, 0.7f), live.model + "");

        MaterialBlock again = MaterialBlock.find(doc, "haut");
        again.model(0, new Vertex(), 0.0f);
        again.write(doc);
        check("Material: Art zurueck auf Standard", MaterialBlock.find(doc, "haut").model() == 0 && doc.size() == 3, doc.text());
    }

    static void dateien() {
        List<String> assets = EditorCheck.assets();

        check("Dateien: Modelle gefunden", assets.stream().anyMatch(name -> name.startsWith("modell:/models/")), assets + "");
        check("Dateien: Bauteile und Filme", assets.contains("bauteil:/prefabs/testkiste.prefab")
              && assets.contains("film:/sequences/probe.seq"), "");
        check("Dateien: Vorschau fuer Bauteil", EditorCheck.prefabShots("testkiste") == 1, "");
        check("Dateien: Vorschau fuer FBX", EditorCheck.modelShots("/models/fbx/szene.fbx") == 2, "");
    }

    static void sequenz() {
        Sequence sequence = Sequence.load("probe");
        Sequence copy = Sequence.parse("kopie", sequence.text());

        check("Sequenz: gelesen", sequence.cues().size() == 9 && near(sequence.length, 4.0f), sequence.cues().size() + "");
        check("Sequenz: Text hin und zurueck", copy.text().equals(sequence.text()), "");
        check("Sequenz: Spuren", sequence.lanes().equals(List.of("camera", "move tuer", "subtitle", "event", "fade")),
              sequence.lanes() + "");

        float[] out = new float[7];
        sequence.camera(2.0f, out);
        boolean key = near(out[0], 10.0f) && near(out[2], 0.0f) && near(out[6], 50.0f);
        sequence.camera(1.0f, out);
        boolean between = out[0] > 0.5f && out[0] < 10.0f && out[2] > 0.0f && out[2] < 10.0f && out[6] > 50.0f && out[6] < 60.0f;
        String middle = java.util.Arrays.toString(out);
        sequence.camera(9.0f, out);
        boolean after = near(out[2], -10.0f);

        check("Sequenz: Kamera trifft die Punkte", key && after, "");
        check("Sequenz: Kamera gleitet dazwischen", between, middle);
        check("Sequenz: Untertitel zur richtigen Zeit", "Die Tuer geht auf.".equals(sequence.subtitle(1.2f))
              && sequence.subtitle(2.6f) == null, "");
        check("Sequenz: Blende", sequence.fade(2.0f) == 0.0f && near(sequence.fade(3.5f), 0.5f) && sequence.fade(4.0f) == 1.0f, "");

        String problem = "";

        try {
            Sequence.parse("kaputt", "camera 0 1 2\n");
        } catch (IllegalArgumentException expected) {
            problem = expected.getMessage();
        }
        check("Sequenz: Fehler nennt die Zeile", problem.contains("Zeile 1"), problem);
    }

    static void zwischensequenz() {
        Scene scene = new Scene();
        Node door = scene.add(com.example.engine.mesh.Mesh.cube(), Material.matt(0.5f, 0.3f, 0.2f)).name("tuer");
        Camera camera = new Camera(new Vertex(7.0f, 7.0f, 7.0f));
        List<String> events = new ArrayList<>();
        Cutscene cutscene = new Cutscene(Sequence.load("probe"), scene, camera, null).onEvent(events::add);

        cutscene.update(0.0f);
        check("Zwischensequenz: Kamera am Start", near(camera.position.z, 10.0f) && near(camera.fieldOfView, 60.0f), camera.position + "");

        for (int i = 0; i < 20; i++) {
            cutscene.update(0.1f);
        }

        check("Zwischensequenz: Objekt bewegt sich", near(door.position.x, 3.0f) && near(door.rotation.y, 90.0f), door.position + "");
        check("Zwischensequenz: Kamera blickt zum Ziel", camera.forward().x < -0.9f, camera.forward() + "");
        check("Zwischensequenz: Ereignis genau einmal", events.equals(List.of("tuer_auf")), events + "");

        cutscene.skip();
        check("Zwischensequenz: Ueberspringen loest den Rest aus", events.equals(List.of("tuer_auf", "ende"))
              && cutscene.finished(), events + "");

        cutscene.restore();
        check("Zwischensequenz: Kamera kommt zurueck", near(camera.position.x, 7.0f) && near(camera.position.z, 7.0f), "");

        Cutscene again = new Cutscene(Sequence.load("probe"), scene, camera, null);
        again.seek(1.2f);
        check("Zwischensequenz: Springen zeigt Untertitel", "Die Tuer geht auf.".equals(again.subtitle()) && !again.finished(), "");
    }
}
