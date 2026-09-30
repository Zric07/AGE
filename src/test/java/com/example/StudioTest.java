package com.example;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.example.engine.addon.AddonType;
import com.example.engine.addon.Addons;
import com.example.engine.addon.Emit;
import com.example.engine.addon.Place;
import com.example.engine.addon.Scatter;
import com.example.engine.addon.Setting;
import com.example.engine.addon.Values;
import com.example.engine.assets.Resources;
import com.example.engine.editor.EditorCheck;
import com.example.engine.editor.WorldDocument;
import com.example.engine.render.GpuGuard;
import com.example.engine.render.GuardCheck;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.ParticleKind;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Heightmap;
import com.example.engine.terrain.MeshBrush;
import com.example.engine.terrain.TerrainBrush;
import com.example.engine.ui.Box;
import com.example.engine.ui.Button;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Layout;
import com.example.engine.ui.Text;
import com.example.engine.ui.UiDocument;
import com.example.engine.ui.Widget;
import com.example.engine.world.Emitter;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class StudioTest {
    public static void run() throws Exception {
        leeresGelaende();
        objektFormen();
        objDatei();
        einstellungen();
        streuen();
        ausstossen();
        weltDatei();
        oberflaecheDatei();
        oberflaecheLaufzeit();
        anker();
        schrift();
        grafikWaechter();
    }

    static void grafikWaechter() throws Exception {
        Path folder = Files.createTempDirectory("agej-grafik");
        String[] keys = { com.example.engine.render.Renderer.FEEDBACK, com.example.engine.render.Renderer.GPU_CULLING,
                com.example.engine.render.Renderer.PERSISTENT, com.example.engine.render.Renderer.COMPRESSION,
                com.example.engine.render.Renderer.SHADER_CACHE, "agej.gl", GpuGuard.PROPERTY };
        String[] before = new String[keys.length];

        for (int i = 0; i < keys.length; i++) {
            before[i] = System.getProperty(keys[i]);
            System.clearProperty(keys[i]);
        }

        try {
            check("Grafikwaechter: Intel unter Windows startet einfach", GuardCheck.weak("Intel", "Intel(R) UHD Graphics 620", "Windows 11")
                    && !GuardCheck.weak("NVIDIA Corporation", "GeForce RTX 3060", "Windows 11")
                    && !GuardCheck.weak("Intel", "Mesa Intel(R) UHD", "Linux"), "");

            GuardCheck.reset(folder);
            check("Grafikwaechter: ohne Vorgeschichte voll", GuardCheck.choose("Linux") == GpuGuard.Step.FULL, "");
            GuardCheck.review();
            check("Grafikwaechter: ohne Fehler bleibt es voll", GuardCheck.review() == null && GpuGuard.step() == GpuGuard.Step.FULL, "");

            GuardCheck.heard("GL_INVALID_OPERATION error generated. State(s) are invalid: program texture usage.", true);
            GpuGuard.Step first = GuardCheck.review();
            check("Grafikwaechter: erster Fehler schaltet sofort auf einfach", first == GpuGuard.Step.SIMPLE, String.valueOf(first));
            String log = Files.readString(folder.resolve(GpuGuard.LOG));
            check("Grafikwaechter: Protokoll nennt Meldung und Stufe", log.contains("program texture usage") && log.contains("SIMPLE"), "");

            GuardCheck.heard("Nur ein Hinweis", false);
            check("Grafikwaechter: Hinweise schalten nicht um", GuardCheck.review() == null, "");

            for (int i = 0; i < 3; i++) {
                GuardCheck.fault("Szene", "GL_INVALID_OPERATION");
                GuardCheck.review();
            }
            GuardCheck.fault("Szene", "GL_INVALID_OPERATION");
            check("Grafikwaechter: weitere Fehler planen den naechsten Start", GuardCheck.review() == null
                    && GpuGuard.step() == GpuGuard.Step.SIMPLE, "");

            GuardCheck.reset(folder);
            check("Grafikwaechter: naechster Start merkt sich die Stufe", GuardCheck.choose("Linux") == GpuGuard.Step.SAFE, "");
            GuardCheck.apply(GpuGuard.Step.SAFE);
            check("Grafikwaechter: sicher schaltet Kompression und Verdeckung ab",
                    "false".equals(System.getProperty(com.example.engine.render.Renderer.COMPRESSION))
                    && "false".equals(System.getProperty(com.example.engine.render.Renderer.GPU_CULLING))
                    && System.getProperty("agej.gl") == null, "");

            System.setProperty(GpuGuard.PROPERTY, "voll");
            GuardCheck.reset(folder);
            check("Grafikwaechter: -Dagej.grafik=voll erzwingt voll", GuardCheck.choose("Windows 10") == GpuGuard.Step.FULL, "");
            GpuGuard.forget();
            System.clearProperty(GpuGuard.PROPERTY);
            GuardCheck.reset(folder);
            check("Grafikwaechter: Vergessen setzt zurueck", GuardCheck.choose("Linux") == GpuGuard.Step.FULL, "");
        } finally {
            for (int i = 0; i < keys.length; i++) {
                if (before[i] == null) {
                    System.clearProperty(keys[i]);
                } else {
                    System.setProperty(keys[i], before[i]);
                }
            }
            GuardCheck.reset(null);
        }
    }

    static void leeresGelaende() {
        Heightmap map = Heightmap.generate(129, 1.0f, 20.0f, 5, Heightmap.Shape.EMPTY);
        boolean flat = map.low() == 0.0f && map.high() == 0.0f;
        check("Leeres Gelände: ganz eben auf Höhe 0", flat, map.low() + ".." + map.high());
        check("Leeres Gelände: Wort leer", Heightmap.Shape.named("leer") == Heightmap.Shape.EMPTY
                && Heightmap.Shape.EMPTY.word().equals("leer"), "");

        WorldDocument doc = WorldDocument.parse("sky 0.5 0.6 0.8  0.3 0.4 0.8  0.3 0.3 0.3\n");
        EditorCheck.terrain(doc, "leer", 1, 20.0f, false);
        String text = doc.text();
        check("Leeres Gelände: Zeile und Kies nur in Senken", text.contains("terrain 257 1.0 20.0 5 leer")
                && text.contains("terrainlayer gelaende_kies 2   -1000 -0.5"), text.replace('\n', '|'));
    }

    static void objektFormen() {
        Mesh fine = MeshBrush.refine(Mesh.cube());
        MeshBrush brush = new MeshBrush(fine);
        int triangles = brush.triangleCount();
        check("Objekt formen: Würfel fein unterteilt", triangles >= MeshBrush.FINE_TRIANGLES && triangles <= MeshBrush.MOST_TRIANGLES,
                triangles + " Dreiecke, " + brush.points() + " Punkte");
        check("Objekt formen: Nähte zusammengefasst", brush.points() < fine.vertexCount(), brush.points() + " < " + fine.vertexCount());

        float t = brush.hit(new Vertex(0.1f, 0.05f, 5.0f), new Vertex(0.0f, 0.0f, -1.0f));
        check("Objekt formen: Strahl trifft die Vorderseite", near(t, 4.5f, 0.02f) && brush.lastNormal().z > 0.9f,
                t + " " + brush.lastNormal());

        TerrainBrush settings = new TerrainBrush();
        settings.mode = TerrainBrush.Mode.RAISE;
        settings.strength = 1.0f;
        settings.hardness = 0.5f;
        Vertex at = new Vertex(0.1f, 0.05f, 0.5f);
        float before = front(fine, 0.1f, 0.05f);
        float far = front(fine, -0.4f, -0.4f);
        brush.begin(at, 0.2f, settings);

        for (int i = 0; i < 10; i++) {
            brush.apply(at, 0.2f, settings, 0.05f);
        }

        MeshBrush.Stroke stroke = brush.end();
        float raised = front(fine, 0.1f, 0.05f);
        check("Objekt formen: Heben beult nach außen", raised > before + 0.02f && near(front(fine, -0.4f, -0.4f), far, 1e-5f),
                before + " -> " + raised);
        stroke.undo();
        check("Objekt formen: Rückgängig stellt genau her", near(front(fine, 0.1f, 0.05f), before, 1e-5f), "");
        stroke.redo();
        check("Objekt formen: Wiederholen", near(front(fine, 0.1f, 0.05f), raised, 1e-5f), "");

        settings.mode = TerrainBrush.Mode.SMOOTH;
        brush.begin(at, 0.3f, settings);

        for (int i = 0; i < 20; i++) {
            brush.apply(at, 0.3f, settings, 0.05f);
        }
        brush.end();
        check("Objekt formen: Glätten zieht die Beule zurück", front(fine, 0.1f, 0.05f) < raised, "");

        MeshBrush sphere = new MeshBrush(MeshBrush.refine(Mesh.sphere(8, 12)));
        float worst = 0.0f;
        float[] v = sphere.mesh().verts;

        for (int i = 0; i < v.length; i += Mesh.STRIDE) {
            float r = (float) Math.sqrt(v[i] * v[i] + v[i + 1] * v[i + 1] + v[i + 2] * v[i + 2]);
            worst = Math.max(worst, Math.abs(r - 1.0f));
        }
        check("Objekt formen: Kugel bleibt rund beim Unterteilen", worst < 0.02f, "Abweichung " + worst);
    }

    private static float front(Mesh mesh, float x, float y) {
        float best = -1.0f;
        float z = 0.0f;
        float[] v = mesh.verts;

        for (int i = 0; i < v.length; i += Mesh.STRIDE) {
            float d = (v[i] - x) * (v[i] - x) + (v[i + 1] - y) * (v[i + 1] - y);

            if (v[i + 2] > 0.3f && (best < 0.0f || d < best)) {
                best = d;
                z = v[i + 2];
            }
        }
        return z;
    }

    static void objDatei() throws Exception {
        Path folder = Files.createTempDirectory("agej-form");
        Mesh fine = MeshBrush.refine(Mesh.sphere(6, 8), 3000);
        new MeshBrush(fine).writeObj(folder.resolve("probe_form.obj"));
        Resources.mount(folder);

        try {
            Mesh loaded = Mesh.loadObj("/probe_form.obj");
            check("Objekt formen: OBJ speichern und laden", loaded.vertexCount() == fine.vertexCount()
                    && loaded.indices.length == fine.indices.length, loaded.vertexCount() + " Punkte");
            MeshBrush again = new MeshBrush(loaded);
            check("Objekt formen: geladene Form wieder formbar", again.points() == new MeshBrush(fine).points(), "");
        } finally {
            Resources.unmount(folder);
        }
    }

    private static Values values(AddonType type, String line) {
        String[] word = line.trim().split("\\s+");
        return Values.parse(type, word, 2);
    }

    static void einstellungen() {
        check("Erweiterungen: Streuen und Ausstoßen vorhanden", Addons.find("streuen") != null && Addons.find("ausstossen") != null,
                Addons.all().size() + " Arten");

        Values fire = values(Emit.TYPE, "addon ausstossen art=feuer");
        check("Erweiterungen: Vorgaben passen zur Art", fire.number("menge") == 60.0f && fire.text("quelle").equals("oben")
                && fire.on("licht"), fire.text("menge"));
        Values own = values(Emit.TYPE, "addon ausstossen art=feuer menge=5");
        check("Erweiterungen: eigene Werte haben Vorrang", own.number("menge") == 5.0f, "");

        String wrong = message(() -> values(Emit.TYPE, "addon ausstossen blubb=1"));
        check("Erweiterungen: falscher Name wird gemeldet", wrong.contains("blubb"), wrong);
        String broken = message(() -> values(Emit.TYPE, "addon ausstossen menge=viel").number("menge"));
        check("Erweiterungen: falsche Zahl wird gemeldet", broken.contains("viel"), broken);
        String choice = message(() -> values(Emit.TYPE, "addon ausstossen art=wasser").choice("art"));
        check("Erweiterungen: falsche Art wird gemeldet", choice.contains("wasser"), choice);

        int[] made = new int[1];
        AddonType custom = new AddonType("wackeln", (place, v) -> {
            made[0]++;
            return new com.example.engine.addon.Addon() {
            };
        }, Setting.number("staerke", 0.0f, 1.0f, 0.5f)).title("Wackeln");
        Addons.register(custom);
        check("Erweiterungen: eigene Art anmelden (wie ein Plugin)", Addons.find("wackeln") == custom
                && custom.title().equals("Wackeln"), "");

        World world = new World(new Scene());
        new WorldFile().loadText(world, "mesh platte plane 2.0 4\nmaterial grau 0.5 0.5 0.5 0.0 0.8\n"
                + "object platte grau 0 0 0 boden\naddon wackeln staerke=0.2\n");
        check("Erweiterungen: eigene Art aus der Weltdatei", made[0] == 1 && world.addons().size() == 1, "");
    }

    private static String message(Runnable action) {
        try {
            action.run();
            return "";
        } catch (IllegalArgumentException failure) {
            return String.valueOf(failure.getMessage());
        }
    }

    private static Place place(World world, Node node) {
        return new Place(world, List.of(node), node.position.copy(), "boden", name -> null, name -> null,
                (key, maker) -> maker.get());
    }

    static void streuen() {
        World world = new World(new Scene());
        Node ground = world.scene.add(Mesh.plane(4, 2.0f), Material.matt(0.5f, 0.5f, 0.5f));
        int before = world.scene.nodes().size();
        Scatter stones = Scatter.make(place(world, ground), values(Scatter.TYPE, "addon streuen art=steine dichte=2"));
        boolean inside = true;

        for (Node node : stones.nodes()) {
            inside &= Math.abs(node.position.x) <= 2.01f && Math.abs(node.position.z) <= 2.01f && node.position.y < 0.05f;
        }
        check("Streuen: Steine auf der Fläche", Math.abs(stones.nodes().size() - 32) <= 1 && inside,
                stones.nodes().size() + " Steine");
        check("Streuen: Teile landen in der Szene", world.scene.nodes().size() == before + stones.nodes().size(), "");

        Scatter grass = Scatter.make(place(world, ground), values(Scatter.TYPE, "addon streuen"));
        check("Streuen: Gras als Büschel mit Wind", grass.nodes().size() == Math.round(16.0f * 80.0f / 7.0f)
                && grass.nodes().get(0).material.wind > 0.0f && grass.nodes().get(0).material.doubleSided,
                grass.nodes().size() + " Büschel");

        Node wall = world.scene.add(Mesh.plane(4, 2.0f), Material.matt(0.5f, 0.5f, 0.5f)).rotation(90.0f, 0.0f, 0.0f);
        Scatter none = Scatter.make(place(world, wall), values(Scatter.TYPE, "addon streuen art=steine dichte=2"));
        check("Streuen: nichts an zu steilen Wänden", none.nodes().isEmpty(), "");
        Scatter off = Scatter.make(place(world, ground), values(Scatter.TYPE, "addon streuen an=0"));
        check("Streuen: ausgeschaltet streut nichts", off.nodes().isEmpty(), "");
    }

    static void ausstossen() {
        World world = new World(new Scene());
        Node box = world.scene.add(Mesh.cube(), Material.matt(0.5f, 0.5f, 0.5f)).position(3.0f, 0.5f, 0.0f);
        int lights = world.scene.lights().size();
        Emit fire = Emit.make(place(world, box), values(Emit.TYPE, "addon ausstossen art=feuer"));
        Emitter e = fire.emitter();
        boolean top = true;

        for (int i = 0; i + 2 < e.points.length; i += 3) {
            top &= e.points[i + 1] > 0.99f && Math.abs(e.points[i] - 3.0f) <= 0.51f;
        }
        check("Ausstoßen: Feuer auf der Oberseite", e.kind == ParticleKind.FIRE && e.points != null && top
                && world.emitters().contains(e), e.points.length / 3 + " Punkte");
        check("Ausstoßen: Feuer wirft Licht", world.scene.lights().size() == lights + 1 && e.light != null, "");

        Emit leaves = Emit.make(place(world, box), values(Emit.TYPE, "addon ausstossen art=blaetter quelle=mitte"));
        check("Ausstoßen: Blätter fallen", leaves.emitter().kind == ParticleKind.LEAF && leaves.emitter().direction.y < 0.0f
                && leaves.emitter().points == null, leaves.emitter().direction.toString());
        check("Ausstoßen: neue Teilchenarten mit Namen", ParticleKind.named("staub") == ParticleKind.DUST
                && ParticleKind.named("blaetter") == ParticleKind.LEAF, "");
    }

    static void weltDatei() {
        String text = "mesh platte plane 2.0 4\nmaterial grau 0.5 0.5 0.5 0.0 0.8\n"
                + "object platte grau 0 0 0 boden\naddon streuen art=steine dichte=1\nscale 2\n"
                + "object platte grau 10 1 0 ofen\naddon ausstossen art=rauch\n";
        World world = new World(new Scene());
        new WorldFile().loadText(world, text);
        int stones = 0;

        for (com.example.engine.addon.Addon addon : world.addons()) {
            if (addon instanceof Scatter scatter) {
                stones += scatter.nodes().size();
            }
        }
        check("Weltdatei: addon nach allen Zeilen des Objekts", world.addons().size() == 2 && Math.abs(stones - 64) <= 1,
                stones + " Steine auf 64 m²");
        check("Weltdatei: Rauch als Teilchenquelle", world.emitters().size() == 1
                && world.emitters().get(0).kind == ParticleKind.SMOKE, "");

        WorldDocument doc = WorldDocument.parse(text);
        check("Editor: addon gehört zum Objekt", doc.entries().get(0).end == 5, doc.entries().get(0).end + "");

        String unknown = load("object platte grau 0 0 0\naddon zaubern\n");
        check("Weltdatei: unbekannte Erweiterung meldet Zeile", unknown.contains("Zeile 4") && unknown.contains("zaubern"), unknown);
        String setting = load("object platte grau 0 0 0\naddon streuen dicht=3\n");
        check("Weltdatei: falsche Einstellung meldet Zeile", setting.contains("Zeile 4") && setting.contains("dicht"), setting);
        String alone = load("addon streuen\n");
        check("Weltdatei: addon ohne Objekt", alone.contains("kein object davor"), alone);
    }

    private static String load(String rest) {
        try {
            new WorldFile().loadText(new World(new Scene()), "mesh platte plane 2.0 4\nmaterial grau 0.5 0.5 0.5 0.0 0.8\n" + rest);
            return "";
        } catch (RuntimeException failure) {
            return String.valueOf(failure.getMessage());
        }
    }

    static void oberflaecheDatei() {
        UiDocument menu = UiDocument.load("hauptmenue");
        check("Oberfläche: Beispiel hauptmenue lesbar", menu.elements.size() == 10 && menu.find("spielen") != null,
                menu.elements.size() + " Teile");
        String text = menu.text();
        check("Oberfläche: Speichern und Lesen ergibt dasselbe", UiDocument.parse("hauptmenue", text).text().equals(text), "");

        UiDocument doc = new UiDocument("probe");
        UiDocument.Element box = new UiDocument.Element("rahmen", "kasten", 10, 20, 300, 200);
        UiDocument.Element label = new UiDocument.Element("text", "titel", 5, 6, 100, 30);
        label.parent = "kasten";
        label.set("text", "Sag \"Hallo\" zur Welt");
        doc.elements.add(label);
        doc.elements.add(box);
        doc.order();
        check("Oberfläche: Eltern stehen vor Kindern", doc.elements.get(0) == box, "");
        UiDocument again = UiDocument.parse("probe", doc.text());
        check("Oberfläche: Text mit Leerzeichen und Anführungszeichen", again.find("titel").get("text", "").equals("Sag \"Hallo\" zur Welt"),
                again.find("titel").get("text", ""));
        float[] at = again.absolute(again.find("titel"));
        check("Oberfläche: Lage im Rahmen", at[0] == 15.0f && at[1] == 26.0f, at[0] + "," + at[1]);

        doc.rename(box, "fenster");
        check("Oberfläche: Umbenennen nimmt Kinder mit", label.parent.equals("fenster"), "");
        doc.remove(box);
        check("Oberfläche: Löschen entfernt Kinder", doc.elements.isEmpty(), "");

        float[] color = UiDocument.color("#FF000080");
        check("Oberfläche: Farben mit Deckkraft", near(color[0], 1.0f) && near(color[3], 0.5f, 0.01f)
                && UiDocument.hex(color).equals("#FF000080"), UiDocument.hex(color));

        String bad = parseError("knoepfchen a 0 0 10 10\n");
        check("Oberfläche: unbekannte Art meldet Zeile", bad.contains("Zeile 1") && bad.contains("knoepfchen"), bad);
        String orphan = parseError("text a 0 0 10 10 in=nix\n");
        check("Oberfläche: fehlender Rahmen wird gemeldet", orphan.contains("nix"), orphan);
        String twice = parseError("text a 0 0 10 10\ntext a 0 0 10 10\n");
        check("Oberfläche: doppelter Name wird gemeldet", twice.contains("Zeile 2"), twice);

        boolean all = true;

        for (String type : EditorCheck.palette()) {
            Widget widget = Layout.widget(EditorCheck.template(type));
            all &= widget != null && EditorCheck.template(type).type.equals(type);
        }
        check("Oberfläche: alle Bausteine erzeugen Teile", all, String.join(", ", EditorCheck.palette()));
    }

    private static String parseError(String text) {
        try {
            UiDocument.parse("probe", text);
            return "";
        } catch (IllegalArgumentException failure) {
            return failure.getMessage();
        }
    }

    static void oberflaecheLaufzeit() {
        Layout menu = Layout.load("hauptmenue");
        int[] pressed = new int[1];
        menu.onPress("spielen", () -> pressed[0]++);
        menu.button("spielen").press();
        check("Laufzeit: Knopf mit Funktion verbinden", pressed[0] == 1, "");
        menu.reload(UiDocument.load("hauptmenue"));
        menu.button("spielen").press();
        check("Laufzeit: Funktion bleibt nach Neuladen", pressed[0] == 2, "");

        float[] volume = new float[1];
        menu.onChange("lautstaerke", value -> volume[0] = value);
        menu.slider("lautstaerke").value(0.25f);
        check("Laufzeit: Regler meldet Werte", near(volume[0], 0.25f), volume[0] + "");

        String missing = message(() -> menu.button("start"));
        check("Laufzeit: falscher Name nennt die vorhandenen", missing.contains("start") && missing.contains("spielen"), missing);
        String type = message(() -> menu.slider("spielen"));
        check("Laufzeit: falsche Art wird gemeldet", type.contains("Slider"), type);

        menu.text("titel", "Anders");
        check("Laufzeit: Text ändern", menu.text("titel").caption.equals("Anders"), "");

        Gui gui = new Gui();
        menu.attach(gui);
        gui.screen(1920, 1080);
        Widget panel = menu.find("menue");
        Widget version = menu.find("version");
        float x1 = panel.x;
        gui.screen(2560, 1080);
        check("Laufzeit: Anker mitte hält das Menü mittig", near(x1, 700.0f) && near(panel.x, 1020.0f), x1 + " -> " + panel.x);
        check("Laufzeit: Anker rechts/unten klebt am Rand", near(version.x, 2200.0f) && near(version.y, 1030.0f),
                version.x + "," + version.y);

        Layout hud = Layout.load("anzeige");
        Gui other = new Gui();
        hud.attach(other);
        other.screen(1920, 1080);
        check("Laufzeit: leere Stellen lassen die Maus durch", !other.wantsMouse(900.0f, 500.0f) && other.wantsMouse(60.0f, 60.0f), "");
        hud.size("leben", 100.0f, 16.0f);
        other.screen(1920, 1080);
        check("Laufzeit: Größe zur Laufzeit ändern", near(hud.find("leben").width, 100.0f), hud.find("leben").width + "");
        hud.hide();
        check("Laufzeit: ausblenden", !hud.visible() && !other.wantsMouse(60.0f, 60.0f), "");

        Button button = menu.button("beenden");
        check("Laufzeit: Knopffarben aus der Datei", button.tint != null && button.textColor != null && button.edge != null, "");
        Map<String, Widget> built = new java.util.HashMap<>();
        Layout.build(UiDocument.load("anzeige"), built, false);
        check("Laufzeit: alle Teile gebaut", built.size() == UiDocument.load("anzeige").elements.size(), built.size() + "");
    }

    static void anker() {
        float[] end = Box.span(Box.END, 100, 50, 400, 600);
        float[] centre = Box.span(Box.CENTER, 100, 50, 400, 600);
        float[] stretch = Box.span(Box.STRETCH, 100, 50, 400, 600);
        float[] scale = Box.span(Box.SCALE, 100, 50, 400, 600);
        check("Anker: rechts, mitte, strecken, skalieren", end[0] == 300 && end[1] == 50 && centre[0] == 200 && stretch[1] == 250
                && scale[0] == 150 && scale[1] == 75, "");

        Box box = new Box();
        box.designWidth = 400;
        box.designHeight = 300;
        Button button = box.place(new Button("x"), 10, 10, 100, 40, Box.END, Box.END);
        box.arrange(50, 60, 500, 400);
        check("Anker: Kinder folgen dem Rahmen", near(button.x, 50 + 110) && near(button.y, 60 + 110), button.x + "," + button.y);
        check("Anker: Rahmen ohne Fläche fängt keine Klicks", box.pick(300, 300) == null && box.pick(button.x + 5, button.y + 5) == button, "");
    }

    static void schrift() {
        Text text = Text.measuring();
        text.density(0.7f);
        float small = text.width("Eigenschaften", 0.56f);
        text.density(1.5f);
        float normal = text.width("Eigenschaften", 0.56f);
        check("Schrift: kleine Schrift hat eigene Stufe mit gleicher Breite", small > 0.0f && Math.abs(small - normal) / normal < 0.12f,
                small + " / " + normal);
    }
}
