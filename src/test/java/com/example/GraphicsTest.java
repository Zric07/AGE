package com.example;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.render.AutoExposure;
import com.example.engine.render.Bitmap;
import com.example.engine.render.BlockCompress;
import com.example.engine.render.Cascades;
import com.example.engine.render.ColorGrade;
import com.example.engine.render.IrradianceVolume;
import com.example.engine.render.Ktx2;
import com.example.engine.render.Particles;
import com.example.engine.render.TextureCache;
import com.example.engine.render.TextureData;
import com.example.engine.render.ProbeSchedule;
import com.example.engine.render.SceneWatch;
import com.example.engine.scene.Light;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.ParticleKind;
import com.example.engine.scene.Scene;
import com.example.engine.scene.TextureFolder;
import com.example.engine.world.Emitter;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class GraphicsTest {
    public static void run() {
        lichtplan();
        mitlaufen();
        beobachten();
        schatten();
        kamera();
        kompression();
        mipstufen();
        zwischenspeicher();
        ktx2();
        teilchen();
        weltdatei();
    }

    static void schatten() {
        check("Schatten: kurze Sicht ohne Fernstufe", Cascades.levels(3, 100.0f) == 3, Cascades.levels(3, 100.0f) + "");
        check("Schatten: weite Sicht bekommt Fernstufe", Cascades.levels(3, 600.0f) == 4, Cascades.levels(3, 600.0f) + "");
        check("Schatten: Reichweite folgt der Sicht, gedeckelt", Cascades.reach(600.0f, 100.0f) == 600.0f
              && Cascades.reach(5000.0f, 100.0f) == Cascades.FARTHEST, "");
    }

    static void kamera() {
        float dark = AutoExposure.target(0.01f);
        float bright = AutoExposure.target(0.5f);
        check("Belichtung: dunkle Szene wird aufgehellt, helle abgedunkelt", dark > 1.0f && bright < 1.0f,
              dark + " / " + bright);
        check("Belichtung: Nacht bleibt dunkel", AutoExposure.target(0.0005f) <= 6.0f, "");
        float step = AutoExposure.adapt(1.0f, 4.0f, 0.1f, 3.0f, 1.0f);
        check("Belichtung: passt sich allmaehlich an", step > 1.0f && step < 4.0f, step + "");
        check("Belichtung: nach langer Zeit am Ziel", Math.abs(AutoExposure.adapt(1.0f, 4.0f, 30.0f, 3.0f, 1.0f) - 4.0f) < 0.01f, "");

        float[] same = ColorGrade.grade(0.3f, 0.5f, 0.7f, 1, 1, 0, 0, null);
        check("Farbabstimmung: neutral veraendert nichts", Math.abs(same[0] - 0.3f) < 1e-5f && Math.abs(same[2] - 0.7f) < 1e-5f
              && ColorGrade.neutral(1, 1, 0, 0, null), "");
        float[] grey = ColorGrade.grade(0.3f, 0.5f, 0.7f, 0, 1, 0, 0, null);
        check("Farbabstimmung: Saettigung 0 ergibt Grau", Math.abs(grey[0] - grey[2]) < 1e-5f, "");
        float[] warm = ColorGrade.grade(0.5f, 0.5f, 0.5f, 1, 1, 1, 0, null);
        check("Farbabstimmung: Waerme hebt Rot, senkt Blau", warm[0] > 0.5f && warm[2] < 0.5f, "");
    }

    static Bitmap pattern(int size, boolean alpha) {
        byte[] rgba = new byte[size * size * 4];

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int p = (y * size + x) * 4;
                rgba[p] = (byte) (x * 255 / (size - 1));
                rgba[p + 1] = (byte) (y * 255 / (size - 1));
                rgba[p + 2] = (byte) (128 + 60 * Math.sin(x * 0.2) * Math.cos(y * 0.15));
                rgba[p + 3] = (byte) (alpha ? (x + y) * 255 / (2 * size - 2) : 255);
            }
        }
        return new Bitmap(size, size, rgba);
    }

    static double psnr(byte[] a, byte[] b, int channels) {
        double error = 0;
        long count = 0;

        for (int p = 0; p < a.length; p += 4) {
            for (int c = 0; c < channels; c++) {
                double d = (a[p + c] & 0xFF) - (b[p + c] & 0xFF);
                error += d * d;
                count++;
            }
        }
        return error == 0 ? 99.0 : 10.0 * Math.log10(255.0 * 255.0 / (error / count));
    }

    static void kompression() {
        Bitmap color = pattern(64, false);
        Bitmap faded = pattern(64, true);
        byte[] bc1 = BlockCompress.encode(BlockCompress.BC1, color.rgba, 64, 64);
        byte[] bc3 = BlockCompress.encode(BlockCompress.BC3, faded.rgba, 64, 64);
        byte[] bc5 = BlockCompress.encode(BlockCompress.BC5, color.rgba, 64, 64);

        check("Kompression: BC1 ist ein Achtel so gross", bc1.length == 64 * 64 * 4 / 8
              && bc1.length == BlockCompress.size(BlockCompress.BC1, 64, 64), bc1.length + "");
        check("Kompression: BC3 und BC5 sind ein Viertel so gross", bc3.length == 64 * 64 && bc5.length == 64 * 64, "");

        double p1 = psnr(color.rgba, BlockCompress.decode(BlockCompress.BC1, bc1, 64, 64), 3);
        double p3 = psnr(faded.rgba, BlockCompress.decode(BlockCompress.BC3, bc3, 64, 64), 4);
        double p5 = psnr(color.rgba, BlockCompress.decode(BlockCompress.BC5, bc5, 64, 64), 2);
        check("Kompression: BC1 kaum sichtbar (ueber 35 dB)", p1 > 35.0, String.format("%.1f dB", p1));
        check("Kompression: BC3 mit Deckkraft (ueber 35 dB)", p3 > 35.0, String.format("%.1f dB", p3));
        check("Kompression: BC5 fuer Normalen (ueber 40 dB)", p5 > 40.0, String.format("%.1f dB", p5));

        byte[] odd = BlockCompress.encode(BlockCompress.BC1, pattern(6, false).rgba, 6, 6);
        check("Kompression: krumme Groessen werden aufgefuellt", odd.length == 4 * 8, odd.length + "");
        check("Kompression: Formate nach Art", TextureData.formatFor(TextureData.Kind.NORMAL, color) == BlockCompress.BC5
              && TextureData.formatFor(TextureData.Kind.COLOR, color) == BlockCompress.BC1
              && TextureData.formatFor(TextureData.Kind.COLOR, faded) == BlockCompress.BC3, "");
    }

    static void mipstufen() {
        byte[] rgba = new byte[2 * 1 * 4];
        rgba[3] = (byte) 255;
        rgba[4] = (byte) 255;
        rgba[5] = (byte) 255;
        rgba[6] = (byte) 255;
        rgba[7] = (byte) 255;
        List<Bitmap> chain = TextureData.mips(new Bitmap(2, 1, rgba), true, false);
        int mixed = chain.get(1).rgba[0] & 0xFF;
        check("Mipstufen: bis 1x1", chain.size() == 2 && TextureData.levelCount(1024, 512) == 11, chain.size() + "");
        check("Mipstufen: Mittelung im linearen Farbraum", mixed > 180 && mixed < 195, mixed + " (linear waere 188)");

        byte[] normals = { (byte) 255, (byte) 128, (byte) 128, (byte) 255, (byte) 128, (byte) 255, (byte) 128, (byte) 255 };
        Bitmap half = TextureData.mips(new Bitmap(2, 1, normals), false, true).get(1);
        float nx = (half.rgba[0] & 0xFF) / 127.5f - 1.0f;
        float ny = (half.rgba[1] & 0xFF) / 127.5f - 1.0f;
        float nz = (half.rgba[2] & 0xFF) / 127.5f - 1.0f;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        check("Mipstufen: Normalen bleiben Einheitslaenge", Math.abs(length - 1.0f) < 0.02f, length + "");

        TextureData data = TextureData.prepare(pattern(32, false), TextureData.Kind.COLOR, true);
        check("Mipstufen: komprimiert mit allen Stufen", data.levels.length == 6 && data.format == BlockCompress.BC1
              && data.srgb && data.levels[5].length == 8, data.levels.length + "");
    }

    static void zwischenspeicher() {
        try {
            Path folder = Files.createTempDirectory("agej-texturen");
            TextureCache cache = new TextureCache(folder);
            TextureData data = TextureData.prepare(pattern(16, false), TextureData.Kind.NORMAL, true);
            String key = TextureCache.fingerprint("probe", TextureData.Kind.NORMAL, true, "/textures/decals/pfeil.png");
            cache.save(key, data);
            TextureData back = cache.load(key);

            check("Texturspeicher: Ablage und Wiederladen", back != null && back.format == data.format
                  && back.levels.length == data.levels.length && Arrays.equals(back.levels[0], data.levels[0]), "");
            check("Texturspeicher: Art und Kompression gehoeren zum Schluessel",
                  !key.equals(TextureCache.fingerprint("probe", TextureData.Kind.COLOR, true, "/textures/decals/pfeil.png"))
                  && !key.equals(TextureCache.fingerprint("probe", TextureData.Kind.NORMAL, false, "/textures/decals/pfeil.png")), "");
            check("Texturspeicher: Unbekanntes fehlt einfach", cache.load("0000") == null, "");
        } catch (IOException failure) {
            check("Texturspeicher: Ordner anlegen", false, failure.getMessage());
        }
    }

    static void ktx2() {
        byte[] block = BlockCompress.encode(BlockCompress.BC1, pattern(4, false).rgba, 4, 4);
        ByteBuffer file = ByteBuffer.allocate(80 + 24 + block.length).order(ByteOrder.LITTLE_ENDIAN);
        file.put(new byte[] { (byte) 0xAB, 'K', 'T', 'X', ' ', '2', '0', (byte) 0xBB, '\r', '\n', 0x1A, '\n' });
        file.putInt(12, 132).putInt(16, 1).putInt(20, 4).putInt(24, 4).putInt(28, 0).putInt(32, 0).putInt(36, 1)
            .putInt(40, 1).putInt(44, 0);
        file.putLong(80, 104).putLong(88, block.length).putLong(96, block.length);
        file.position(104);
        file.put(block);

        TextureData data = Ktx2.read(file.array());
        check("KTX2: BC1-sRGB wird gelesen", data.format == BlockCompress.BC1 && data.srgb && data.width == 4
              && data.levels.length == 1 && data.levels[0].length == 8, "");

        byte[] top = BlockCompress.decode(BlockCompress.BC1, block, 4, 4);
        byte[] flipped = BlockCompress.decode(BlockCompress.BC1, data.levels[0], 4, 4);
        check("KTX2: Zeilen werden fuer OpenGL gespiegelt", top[0] == flipped[12 * 4] && top[1] == flipped[12 * 4 + 1], "");

        file.putInt(44, 2);
        boolean refused = false;
        try {
            Ktx2.read(file.array());
        } catch (IllegalArgumentException expected) {
            refused = true;
        }
        check("KTX2: Zstd/Basis wird klar abgelehnt", refused, "");
        check("KTX2: Ordner erkennen .ktx2", "farbe".equals(TextureFolder.kind("ziegel_farbe.ktx2")), "");
    }

    static void teilchen() {
        check("Teilchen: Arten per Namen", ParticleKind.named("rauch") == ParticleKind.SMOKE
              && ParticleKind.named("fire") == ParticleKind.FIRE && ParticleKind.named("funken") == ParticleKind.SPARK
              && ParticleKind.named("kiste") == null, "");

        Emitter glow = new Emitter();
        glow.light = new Light(new Vertex(0, 1, 0), new Vertex(1, 0.5f, 0.2f), 5.0f);
        glow.brightness = 2.0f;
        float low = Float.MAX_VALUE;
        float high = 0.0f;

        for (int i = 0; i < 200; i++) {
            glow.flicker(0.016f);
            low = Math.min(low, glow.light.intensity);
            high = Math.max(high, glow.light.intensity);
        }
        check("Teilchen: Feuerlicht flackert sanft", low >= 1.6f && high <= 2.4f && high - low > 0.1f, low + " .. " + high);
        check("Teilchen: Obergrenze auf der Grafikkarte", Particles.MAX >= 16384, Particles.MAX + "");
    }

    static void weltdatei() {
        Scene scene = new Scene();
        World world = new World(scene);
        new WorldFile().load(world, "grafik");

        check("Weltdatei: Regen und Naesse", scene.wetness == 0.5f && scene.nodes().get(0).material.wetness > 0.5f,
              scene.wetness + "");
        check("Weltdatei: Belichtungsautomatik", scene.autoExposure && scene.adaptBrighter == 2.0f && scene.adaptDarker == 0.5f, "");
        check("Weltdatei: Farbabstimmung", scene.saturation == 1.2f && scene.contrast == 1.1f && scene.warmth == 0.3f
              && scene.tint == -0.1f, "");
        check("Weltdatei: Bewegungsunschaerfe", scene.motionBlur == 0.4f, "");

        int fire = 0;
        int smoke = 0;
        int sparks = 0;
        int lit = 0;

        for (Emitter emitter : world.emitters()) {
            fire += emitter.kind == ParticleKind.FIRE && emitter.rate > 0 ? 1 : 0;
            smoke += emitter.kind == ParticleKind.SMOKE ? 1 : 0;
            sparks += emitter.kind == ParticleKind.SPARK ? 1 : 0;
            lit += emitter.light != null ? 1 : 0;
        }
        check("Weltdatei: Feuer mit Rauch und flackerndem Licht", fire == 1 && lit == 1 && scene.lights().size() == 1,
              fire + " Feuer, " + lit + " Licht");
        check("Weltdatei: Rauch, Funken und Teilchenart", smoke == 3 && sparks == 1, smoke + " Rauch, " + sparks + " Funken");
    }

    static ProbeSchedule grid() {
        ProbeSchedule schedule = new ProbeSchedule();
        schedule.layout(new Vertex(0, 0, 0), new Vertex(2, 2, 2), 6, 3, 6);
        return schedule;
    }

    static void lichtplan() {
        ProbeSchedule schedule = grid();
        int[] picked = new int[4];
        float[] weights = new float[4];

        check("Lichtproben: ohne Aenderung wird reihum nachgerechnet", schedule.pick(new Vertex(), picked, weights, 4) == 1
              && weights[0] == ProbeSchedule.ROUTINE && schedule.pick(new Vertex(), picked, weights, 4) == 1
              && picked[0] == 1, "");

        int marked = schedule.markAround(new Vertex(4, 2, 4), 1.0f);
        check("Lichtproben: Aenderung markiert nur die Umgebung", marked > 0 && marked < schedule.count()
              && schedule.pending() == marked, marked + " von " + schedule.count());

        int n = schedule.pick(new Vertex(4, 2, 4), picked, weights, 1);
        Vertex first = schedule.position(picked[0]);
        check("Lichtproben: naechste zuerst und sofort", n == 1 && weights[0] == ProbeSchedule.URGENT
              && first.subtract(new Vertex(4, 2, 4)).length() < 0.01f, first.toString());
        check("Lichtproben: erledigte sind nicht mehr offen", schedule.pending() == marked - 1, "");

        schedule.markAll();
        schedule.pick(new Vertex(), picked, weights, 1);
        check("Lichtproben: Tageszeit markiert alle, sanft uebergeblendet", weights[0] == ProbeSchedule.URGENT
              || weights[0] == ProbeSchedule.DIRTY, weights[0] + "");
    }

    static void mitlaufen() {
        ProbeSchedule schedule = grid();
        check("Lichtgitter: kleine Bewegung verschiebt nichts", schedule.follow(new Vertex(5.5f, 0, 5.5f), 0.0f) == null
              && schedule.follow(new Vertex(7.5f, 0, 4.0f), 0.0f) == null, "");

        ProbeSchedule moving = grid();
        Vertex before = moving.min();
        int[] shift = moving.follow(new Vertex(40, 0, 5), 0.0f);
        check("Lichtgitter: folgt der Kamera in ganzen Zellen", shift != null
              && near(moving.min().x - before.x, shift[0] * 2.0f, 0.001f), shift == null ? "" : shift[0] + " Zellen");

        int fresh = 0;
        for (int i = 0; i < moving.count(); i++) {
            fresh += moving.fresh(i) ? 1 : 0;
        }
        check("Lichtgitter: neu aufgedeckte Proben werden zuerst gerechnet", fresh > 0, fresh + " neu");

        ProbeSchedule small = grid();
        small.shift(1, 0, 0);
        int uncovered = 0;
        for (int i = 0; i < small.count(); i++) {
            uncovered += small.fresh(i) ? 1 : 0;
        }
        check("Lichtgitter: eine Zelle weiter deckt genau eine Scheibe auf", uncovered == 3 * 6, uncovered + "");

        float[] layout = IrradianceVolume.followLayout(new Vertex(100, 20, -50));
        check("Lichtgitter: Kamera liegt in der Mitte", layout[0] < 100 && layout[0] + layout[3] * (layout[6] - 1) > 100
              && layout[1] <= 20 - IrradianceVolume.FOLLOW_BELOW + 0.01f, layout[0] + " / " + layout[1]);
    }

    static void beobachten() {
        List<Node> nodes = new ArrayList<>();
        List<Light> lights = new ArrayList<>();
        Material stone = Material.matt(0.5f, 0.5f, 0.5f);
        Node wall = new Node(Mesh.cube(), stone).position(0, 1, 0).scale(4, 2, 0.2f);
        Node pebble = new Node(Mesh.cube(), stone).position(3, 0, 0).scale(0.1f);
        nodes.add(wall);
        nodes.add(pebble);
        Light lamp = new Light(new Vertex(0, 2, 2), new Vertex(10, 8, 6), 6);
        lights.add(lamp);

        SceneWatch watch = new SceneWatch();
        List<Vertex> marks = new ArrayList<>();
        SceneWatch.Mark mark = (center, radius) -> marks.add(center);

        check("Beobachter: erster Blick meldet nichts", watch.watch(nodes, lights, mark) == 0 && marks.isEmpty(), "");
        check("Beobachter: ohne Aenderung still", watch.watch(nodes, lights, mark) == 0, "");

        lamp.position = new Vertex(0, 2, 3);
        check("Beobachter: bewegte Lampe", watch.watch(nodes, lights, mark) == 1 && marks.size() == 2, marks.size() + "");

        marks.clear();
        lamp.intensity = 1.02f;
        check("Beobachter: leichtes Flackern loest nichts aus", watch.watch(nodes, lights, mark) == 0, "");

        lamp.enabled = false;
        check("Beobachter: ausgeschaltete Lampe", watch.watch(nodes, lights, mark) == 1, "");

        marks.clear();
        pebble.position(4, 0, 0);
        check("Beobachter: kleine Steine zaehlen nicht", watch.watch(nodes, lights, mark) == 0, "");

        nodes.remove(wall);
        check("Beobachter: abgerissene Wand", watch.watch(nodes, lights, mark) == 1 && marks.size() == 1, "");

        nodes.add(new Node(Mesh.cube(), stone).position(-3, 1, 0).scale(2));
        check("Beobachter: neue Wand", watch.watch(nodes, lights, mark) == 1, "");
    }
}
