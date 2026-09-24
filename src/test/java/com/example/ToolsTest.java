package com.example;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import com.example.engine.assets.AssetBaker;
import com.example.engine.assets.Baked;
import com.example.engine.assets.Resources;
import com.example.engine.editor.WorldDocument;
import com.example.engine.jobs.Jobs;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.physics.MapCheck;
import com.example.engine.physics.PhysicsWorld;
import com.example.engine.physics.RigidBody;
import com.example.engine.physics.Shape;
import com.example.engine.render.TextureCache;
import com.example.engine.render.TextureData;
import com.example.engine.scene.Light;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.tools.CrashReport;
import com.example.engine.tools.FrameStats;
import com.example.engine.tools.HotReload;
import com.example.engine.tools.Log;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class ToolsTest {
    static final String SAMPLE = "# Beispiel\n"
            + "mesh wuerfel cube\n"
            + "material rot 0.8 0.1 0.1 0.0 0.5\n"
            + "object wuerfel rot    1.0 0.5 -2.0 kiste\n"
            + "rotate 0.0 45.0 0.0\n"
            + "collider box 0.5 0.5 0.5\n"
            + "\n"
            + "light 0.0 3.0 0.0 1.0 0.9 0.8 6.0\n"
            + "spawn 2.0 0.0 2.0\n"
            + "zone Tor 0.0 1.0 0.0 1.0 1.0 1.0\n";

    public static void run() throws Exception {
        dokument();
        verschieben();
        drehenSkalieren();
        rueckgaengig();
        verdoppelnLoeschen();
        weltAusText();
        helfer();
        helferFehler();
        tabelle();
        physikGleich();
        quellen();
        zwischenspeicher();
        stufenSpeicher();
        gebackeneTextur();
        messung();
        absturz();
        neuladen();
        backen();
    }

    static void dokument() {
        WorldDocument doc = WorldDocument.parse(SAMPLE);
        List<WorldDocument.Entry> entries = doc.entries();

        check("Editor: Text bleibt beim Einlesen gleich", doc.text().equals(SAMPLE), doc.size() + " Zeilen");
        check("Editor: vier platzierbare Eintraege", entries.size() == 4, entries.toString());
        check("Editor: Drehung und Koerper gehoeren zum Objekt",
                entries.get(0).line == 3 && entries.get(0).end == 6, entries.get(0).line + ".." + entries.get(0).end);
        check("Editor: Namen", doc.name(entries.get(0)).equals("kiste") && doc.name(entries.get(3)).equals("zone Tor"),
                doc.name(entries.get(0)) + ", " + doc.name(entries.get(3)));
        Vertex zone = doc.position(entries.get(3));
        check("Editor: Position der Zone ist ihre Mitte", near(zone.y, 1.0f) && near(zone.x, 0.0f), zone.toString());
    }

    static void verschieben() {
        WorldDocument doc = WorldDocument.parse(SAMPLE);
        WorldDocument.Entry box = doc.entries().get(0);

        doc.move(box, 3.25f, 0.5f, -1.0f);
        check("Editor: Verschieben aendert nur die Zahlen",
                doc.line(box.line).equals("object wuerfel rot    3.25 0.5 -1.0 kiste"), doc.line(box.line));
        check("Editor: Zahlen kurz geschrieben",
                WorldDocument.format(2.0f).equals("2.0") && WorldDocument.format(0.1234f).equals("0.123")
                        && WorldDocument.format(-0.0001f).equals("0.0"),
                WorldDocument.format(2.0f) + " " + WorldDocument.format(0.1234f));
        check("Editor: Aenderung merkt sich ungespeichert", doc.changed(), "");
        doc.saved();
        check("Editor: nach Speichern unveraendert", !doc.changed(), "");
    }

    static void drehenSkalieren() {
        WorldDocument doc = WorldDocument.parse(SAMPLE);
        WorldDocument.Entry box = doc.entries().get(0);

        doc.rotate(box, 0.0f, 90.0f, 0.0f);
        check("Editor: vorhandene Drehung wird ersetzt", doc.line(4).equals("rotate 0.0 90.0 0.0") && doc.size() == 10,
                doc.line(4));
        doc.scale(box, 2.0f, 2.0f, 2.0f);
        box = doc.entries().get(0);
        check("Editor: Skalierung wird eingefuegt", doc.line(4).equals("scale 2.0") && box.end == 7,
                doc.line(4) + ", Ende " + box.end);
        check("Editor: Skalierung lesen", near(doc.scale(box).y, 2.0f) && near(doc.rotation(box).y, 90.0f),
                doc.scale(box) + " " + doc.rotation(box));

        WorldDocument.Entry light = doc.entries().get(1);
        int size = doc.size();
        doc.rotate(light, 10.0f, 0.0f, 0.0f);
        check("Editor: Licht laesst sich nicht drehen", doc.size() == size, "");
    }

    static void rueckgaengig() {
        WorldDocument doc = WorldDocument.parse(SAMPLE);
        WorldDocument.Entry box = doc.entries().get(0);

        doc.begin();
        doc.move(box, 5.0f, 5.0f, 5.0f);
        doc.scale(box, 3.0f, 1.0f, 1.0f);
        doc.commit();
        doc.move(doc.entries().get(1), 9.0f, 9.0f, 9.0f);

        doc.undo();
        check("Editor: Rueckgaengig nimmt letzten Schritt", doc.line(doc.entries().get(1).line).startsWith("light 0.0 3.0"),
                doc.line(doc.entries().get(1).line));
        doc.undo();
        check("Editor: Gruppe wird ganz zurueckgenommen", doc.text().equals(SAMPLE), doc.size() + " Zeilen");
        doc.redo();
        check("Editor: Wiederholen stellt Gruppe her", doc.line(3).contains("5.0 5.0 5.0") && doc.line(4).startsWith("scale"),
                doc.line(3) + " / " + doc.line(4));

        WorldDocument other = WorldDocument.parse(SAMPLE);
        other.begin();
        other.move(other.entries().get(0), 7.0f, 7.0f, 7.0f);
        other.rollback();
        check("Editor: Abbrechen stellt alles her ohne Schritt", other.text().equals(SAMPLE) && !other.canUndo(), "");
    }

    static void verdoppelnLoeschen() {
        WorldDocument doc = WorldDocument.parse(SAMPLE);
        int at = doc.duplicate(doc.entries().get(0), 1.0f, 0.0f);
        WorldDocument.Entry copy = doc.entryAt(at);

        check("Editor: Verdoppeln kopiert mit Anhaengen", copy != null && copy.end - copy.line == 3 && doc.entries().size() == 5,
                String.valueOf(copy));
        check("Editor: Kopie ist versetzt", near(doc.position(copy).x, 2.0f), doc.position(copy).toString());
        doc.remove(copy);
        check("Editor: Loeschen entfernt Kopf und Anhaenge", doc.text().equals(SAMPLE), "");
        doc.undo();
        check("Editor: Loeschen ist ein Schritt", doc.entries().size() == 5, "");

        WorldDocument.Entry light = doc.entryAt(doc.entries().get(2).line);
        doc.replaceEntry(light, List.of("light 1.0 2.0 3.0 1.0 1.0 1.0 4.0", "# Notiz"));
        check("Editor: Eintrag ersetzen", doc.line(light.line).startsWith("light 1.0 2.0 3.0")
                && doc.line(light.line + 1).equals("# Notiz"), doc.line(light.line));
    }

    static void weltAusText() {
        Scene scene = new Scene();
        World world = new World(scene);
        Map<Integer, List<Object>> made = new HashMap<>();
        WorldFile file = new WorldFile().made((line, thing) -> made.computeIfAbsent(line, k -> new ArrayList<>()).add(thing));

        file.loadText(world, SAMPLE);
        check("Editor: Welt aus Text geladen", scene.nodes().size() == 1 && scene.lights().size() == 1,
                scene.nodes().size() + " Teile, " + scene.lights().size() + " Lichter");
        check("Editor: Zeilen kennen ihre Dinge", made.get(4) != null && made.get(4).get(0) instanceof Node
                && made.get(8) != null && made.get(8).get(0) instanceof Light, made.keySet().toString());
        Node box = (Node) made.get(4).get(0);
        check("Editor: Drehung angewandt", near(box.rotation.y, 45.0f), box.rotation.toString());

        String broken = "object fehlt nichts 0 0 0\n";
        String error = "";

        try {
            new WorldFile().loadText(new World(new Scene()), broken);
        } catch (RuntimeException expected) {
            error = expected.getMessage();
        }
        check("Editor: Fehler nennt die Zeile", error.contains("Zeile 1"), error);
    }

    static void helfer() {
        int count = 200_000;
        long[] squares = new long[count];

        Jobs.parallel(count, 1000, (from, to) -> {
            for (int i = from; i < to; i++) {
                squares[i] = (long) i * i;
            }
        });

        boolean right = true;

        for (int i = 0; i < count; i++) {
            right &= squares[i] == (long) i * i;
        }
        check("Helfer: Arbeit auf Kerne verteilt", right, Jobs.workers() + " Helfer");

        AtomicInteger inner = new AtomicInteger();
        Jobs.parallel(16, 1, (from, to) -> {
            for (int i = from; i < to; i++) {
                Jobs.parallel(100, 10, (a, b) -> inner.addAndGet(b - a));
            }
        });
        check("Helfer: verschachtelt ohne Blockade", inner.get() == 1600, String.valueOf(inner.get()));

        AtomicInteger calls = new AtomicInteger();
        Jobs.parallel(0, 10, (from, to) -> calls.incrementAndGet());
        Jobs.parallel(5, 10, (from, to) -> calls.addAndGet(to - from));
        check("Helfer: kleine Mengen direkt", calls.get() == 5, String.valueOf(calls.get()));
    }

    static void helferFehler() throws Exception {
        String message = "";

        try {
            Jobs.parallel(100, 1, (from, to) -> {
                if (from <= 50 && 50 < to) {
                    throw new IllegalArgumentException("absichtlich");
                }
            });
        } catch (IllegalStateException expected) {
            message = expected.getMessage();
        }
        check("Helfer: Fehler kommt beim Aufrufer an", message.contains("absichtlich"), message);
        check("Helfer: Hintergrundaufgabe", Jobs.later(() -> 6 * 7).get() == 42, "");
    }

    static void tabelle() {
        check("Physik: schnelle Paartabelle wie HashMap", MapCheck.agrees(20000, 7) && MapCheck.agrees(5000, 99), "");
    }

    static void physikGleich() {
        float[] first = pile();
        float[] second = pile();
        boolean same = true;

        for (int i = 0; i < first.length; i++) {
            same &= first[i] == second[i];
        }
        check("Physik: parallele Beruehrungen bleiben gleich", same, first.length / 3 + " Koerper");
    }

    private static float[] pile() {
        PhysicsWorld w = new PhysicsWorld();
        w.add(new RigidBody(Shape.box(30, 0.5f, 30), 0).at(0, -0.5f, 0));
        List<RigidBody> boxes = new ArrayList<>();

        for (int i = 0; i < 120; i++) {
            boxes.add(w.add(new RigidBody(i % 2 == 0 ? Shape.box(0.4f, 0.4f, 0.4f) : Shape.sphere(0.4f), 2)
                    .at((i % 6) * 0.85f - 2.0f, 0.5f + (i / 36) * 0.9f, ((i / 6) % 6) * 0.85f - 2.0f)));
        }
        for (int step = 0; step < 90; step++) {
            w.step(1 / 60f);
        }

        float[] out = new float[boxes.size() * 3];

        for (int i = 0; i < boxes.size(); i++) {
            out[i * 3] = boxes.get(i).position.x;
            out[i * 3 + 1] = boxes.get(i).position.y;
            out[i * 3 + 2] = boxes.get(i).position.z;
        }
        return out;
    }

    static void quellen() throws Exception {
        Path saved = Resources.source();
        Path folder = Files.createTempDirectory("agej-quellen");

        try {
            Files.createDirectories(folder.resolve("worlds"));
            Files.writeString(folder.resolve("worlds/probe.world"), "spawn 1 2 3\n");
            Resources.source(folder);

            check("Quellen: Datei aus dem Quellordner", new String(Resources.read("/worlds/probe.world"),
                    StandardCharsets.UTF_8).startsWith("spawn"), "");
            check("Quellen: sonst aus dem Klassenpfad", Resources.exists("/worlds/default.world"), "");
            check("Quellen: kein Weg nach draussen", Resources.file("/../../etc/passwd") == null, "");
            check("Quellen: Name aus Datei", "/worlds/probe.world".equals(Resources.name(folder.resolve("worlds/probe.world"))),
                    String.valueOf(Resources.name(folder.resolve("worlds/probe.world"))));
            check("Quellen: Ordner auflisten", Resources.list("/worlds").contains("probe.world"), "");
        } finally {
            Resources.source(saved);
        }
    }

    static void zwischenspeicher() throws Exception {
        Path saved = Baked.cache();
        Path folder = Files.createTempDirectory("agej-speicher");

        try {
            Baked.cache(folder);
            check("Speicher: fehlt zuerst", Baked.find("probe", "a.bin") == null, "");
            Baked.keep("probe", "a.bin", new byte[] { 1, 2, 3 });
            byte[] back = Baked.find("probe", "a.bin");
            check("Speicher: wiedergefunden", back != null && back.length == 3 && back[2] == 3, "");
        } finally {
            Baked.cache(saved);
        }
    }

    static void stufenSpeicher() throws Exception {
        Path saved = Baked.cache();
        Path folder = Files.createTempDirectory("agej-stufen");

        try {
            Baked.cache(folder);
            Mesh first = Mesh.sphere(64, 96);
            Mesh second = Mesh.sphere(64, 96);
            Mesh.prepare(List.of(first));
            long files;

            try (Stream<Path> all = Files.list(folder.resolve("lod"))) {
                files = all.count();
            }

            long before = System.nanoTime();
            int levels = second.levels();
            float took = (System.nanoTime() - before) / 1e6f;
            boolean same = levels == first.levels();

            for (int i = 0; same && i < levels; i++) {
                same = second.triangles(i) == first.triangles(i) && second.firstIndex(i) == first.firstIndex(i);
            }
            check("Detailstufen: gespeichert und wieder gelesen", files == 1 && same && levels > 1,
                    levels + " Stufen, " + String.format("%.1f ms", took));
        } finally {
            Baked.cache(saved);
        }
    }

    static void gebackeneTextur() throws Exception {
        Path saved = Resources.source();
        Path folder = Files.createTempDirectory("agej-gebacken");

        try {
            TextureCache writer = new TextureCache(folder.resolve("baked/texturen"));
            byte[] rgba = new byte[16 * 16 * 4];
            java.util.Arrays.fill(rgba, (byte) 200);
            TextureData data = TextureData.prepare(new com.example.engine.render.Bitmap(16, 16, rgba),
                    TextureData.Kind.COLOR, true);
            writer.save("probe", data);
            Resources.source(folder);

            TextureData back = new TextureCache(null).load("probe");
            check("Texturen: vorgebacken gefunden", back != null && back.width == 16 && back.levels.length == data.levels.length,
                    back == null ? "fehlt" : back.levels.length + " Stufen");
        } finally {
            Resources.source(saved);
        }
    }

    static void messung() {
        FrameStats stats = new FrameStats();
        stats.hitchFrom(5.0f);

        for (int i = 0; i < 10; i++) {
            stats.frameStart();
            stats.begin("Spiel");
            sleep(1);
            stats.begin("Grafik");
            sleep(i == 9 ? 8 : 1);
            stats.frameEnd();
        }

        check("Messung: Abschnitte", stats.sections() == 2 && stats.name(1).equals("Grafik"), stats.name(0));
        check("Messung: Bildzeit", stats.filled() == 10 && stats.worst() >= 8.0f, String.format("%.1f ms", stats.worst()));
        check("Messung: Bericht", stats.report().contains("Bereinigung") && stats.report().contains("Grafik"), "");
    }

    static void absturz() throws Exception {
        Path folder = Files.createTempDirectory("agej-absturz");
        CrashReport.folder(folder);
        CrashReport.detail("Probe", () -> "Wert 42");
        Log.add("Meldung vor dem Absturz");

        Path file = CrashReport.write(new IllegalStateException("Probefehler"), "Test");
        String text = file == null ? "" : Files.readString(file);

        check("Absturz: Bericht geschrieben", file != null && text.contains("Probefehler") && text.contains("Wert 42")
                && text.contains("Meldung vor dem Absturz"), file == null ? "fehlt" : file.getFileName().toString());
        CrashReport.folder(Path.of("absturz"));
    }

    static void neuladen() throws Exception {
        Path saved = Resources.source();
        Path folder = Files.createTempDirectory("agej-neuladen");

        try {
            Files.createDirectories(folder.resolve("lang"));
            Path file = folder.resolve("lang/probe_de.properties");
            Files.writeString(file, "a=1\n");
            Resources.source(folder);

            HotReload reload = HotReload.start();
            List<String> seen = new ArrayList<>();
            reload.on("/lang/", seen::add);
            sleep(100);
            Files.writeString(file, "a=2\n");

            long end = System.currentTimeMillis() + 4000;

            while (seen.isEmpty() && System.currentTimeMillis() < end) {
                reload.poll();
                sleep(20);
            }
            reload.close();
            check("Neuladen: Aenderung bemerkt", seen.contains("/lang/probe_de.properties"), seen.toString());
        } finally {
            Resources.source(saved);
        }
    }

    static void backen() throws Exception {
        Path saved = Baked.cache();
        Path folder = Files.createTempDirectory("agej-backen");

        try {
            Baked.cache(null);
            AssetBaker baker = new AssetBaker(folder);
            boolean fine = baker.run();

            check("Backen: alle Welten, Modelle und Sprachen fehlerfrei", fine, baker.problems().toString());
            check("Backen: Texturen und Inhaltsliste", baker.textures() > 0 && Files.isRegularFile(folder.resolve("inhalt.txt")),
                    baker.textures() + " Texturen, " + baker.meshes() + " Netze");
        } finally {
            Baked.cache(saved);
        }
    }
}
