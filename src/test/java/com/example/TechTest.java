package com.example;

import java.util.HashSet;
import java.util.Set;

import com.example.engine.GraphicsSettings;
import com.example.engine.editor.WorldDocument;
import com.example.engine.math.Vertex;
import com.example.engine.render.Shader;
import com.example.engine.render.Temporal;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.world.Cloth;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class TechTest {
    public static void run() {
        hochskalierung();
        shaderStufe();
        werkstoffe();
        weltWerkstoffe();
        tuchHaengt();
        tuchStoesst();
        einstellungen();
    }

    static void hochskalierung() {
        check("Hochskalieren: mehr Versaetze bei kleiner Aufloesung",
                Temporal.phases(1.0f) == 8 && Temporal.phases(0.67f) == 18 && Temporal.phases(0.5f) == 32,
                Temporal.phases(1.0f) + " / " + Temporal.phases(0.67f) + " / " + Temporal.phases(0.5f));

        Set<String> seen = new HashSet<>();
        float sumX = 0.0f;
        float sumY = 0.0f;
        boolean inside = true;

        for (int f = 0; f < 32; f++) {
            float x = Temporal.jitterX(f, 32);
            float y = Temporal.jitterY(f, 32);
            inside &= Math.abs(x) <= 0.5f && Math.abs(y) <= 0.5f;
            seen.add(Math.round(x * 1000) + ":" + Math.round(y * 1000));
            sumX += x;
            sumY += y;
        }
        check("Hochskalieren: 32 verschiedene Versaetze um die Mitte", inside && seen.size() == 32
                && near(sumX / 32.0f, 0.0f, 0.001f) && near(sumY / 32.0f, 0.0f, 0.001f), seen.size() + "");
    }

    static void shaderStufe() {
        String source = "#version 330 core\nvoid main() {}\n";
        String modern = shaderDefine(source, Shader.MODERN, "FEEDBACK");
        String plain = shaderDefine(source, "TERRAIN");

        check("Shader: moderne Fassung fuer die Rueckmeldung", modern.startsWith("#version 430 core\n#define FEEDBACK\n")
                && !modern.contains("GL430"), modern.split("\n")[0]);
        check("Shader: sonst bleibt die Fassung", plain.startsWith("#version 330 core\n#define TERRAIN\n"), "");
    }

    private static String shaderDefine(String source, String... defines) {
        try {
            java.lang.reflect.Method method = Shader.class.getDeclaredMethod("define", String.class, String[].class);
            method.setAccessible(true);
            return (String) method.invoke(null, source, defines);
        } catch (ReflectiveOperationException failure) {
            return "";
        }
    }

    static void werkstoffe() {
        Material skin = Material.matt(0.8f, 0.6f, 0.5f).skin(new Vertex(1.0f, 0.35f, 0.2f), 3.0f);
        Material hair = Material.matt(0.3f, 0.2f, 0.1f).hair(new Vertex(1.0f, 0.8f, 0.6f), 0.9f);
        Material cloth = Material.matt(0.3f, 0.05f, 0.1f).sheen(new Vertex(1.0f, 0.6f, 0.7f), 0.5f);

        check("Werkstoffe: Haut, Haare, Stoff", skin.model == Material.SKIN && hair.model == Material.HAIR
                && cloth.model == Material.CLOTH, skin.model + " " + hair.model + " " + cloth.model);
        check("Werkstoffe: Werte begrenzt", near(skin.modelAmount, 1.0f) && near(hair.modelAmount, 0.5f)
                && near(cloth.modelAmount, 0.5f), skin.modelAmount + " " + hair.modelAmount);
    }

    static void weltWerkstoffe() {
        Scene scene = new Scene();
        World world = new World(scene);
        new WorldFile().load(world, "werkstoffe");
        int skin = 0;
        int hair = 0;
        int cloth = 0;

        for (Node node : scene.nodes()) {
            skin += node.material.model == Material.SKIN ? 1 : 0;
            hair += node.material.model == Material.HAIR ? 1 : 0;
            cloth += node.material.model == Material.CLOTH ? 1 : 0;
        }

        check("Weltdatei: skin, hair, sheen", skin == 1 && hair == 1 && cloth == 2, skin + " " + hair + " " + cloth);
        check("Weltdatei: Tuch links befestigt", world.cloths().size() == 1 && world.cloths().get(0).pinned(0, 5)
                && !world.cloths().get(0).pinned(3, 5), world.cloths().size() + " Tuch");

        WorldDocument doc = WorldDocument.parse("cloth fahne 1 2 3 2 1\n");
        check("Editor: Tuch ist platzierbar", doc.entries().size() == 1 && near(doc.position(doc.entries().get(0)).z, 3.0f),
                doc.entries().toString());
    }

    static void tuchHaengt() {
        Cloth c = Cloth.hanging(new Scene(), Material.matt(0.8f, 0.1f, 0.1f), new Vertex(0, 3, 0), 2.0f, 1.5f, 12, 9)
                .pinTop();
        Vertex top = c.point(5, 0);

        for (int i = 0; i < 180; i++) {
            c.step(1 / 60f, new Vertex(2.0f, 0.0f, 1.0f), -18.0f);
            c.show();
        }

        float stretch = 0.0f;
        boolean finite = true;

        for (int y = 0; y < c.rows(); y++) {
            for (int x = 0; x < c.columns(); x++) {
                Vertex p = c.point(x, y);
                finite &= Float.isFinite(p.x) && Float.isFinite(p.y) && Float.isFinite(p.z);

                if (x + 1 < c.columns()) {
                    stretch = Math.max(stretch, p.distance(c.point(x + 1, y)) / (2.0f / 11));
                }
            }
        }

        check("Tuch: Befestigung bleibt, Rest haengt", c.point(5, 0).distance(top) < 1e-5f
                && c.point(5, c.rows() - 1).y < 2.0f && finite, String.format("unten %.2f", c.point(5, c.rows() - 1).y));
        check("Tuch: dehnt sich kaum", stretch < 1.1f, String.format("%.3f", stretch));
    }

    static void tuchStoesst() {
        Cloth c = Cloth.hanging(new Scene(), Material.matt(0.8f, 0.1f, 0.1f), new Vertex(-1, 2, 0), 2.0f, 1.0f, 12, 7);
        c.pinCorners();
        c.sphere(new Vertex(0.0f, 1.2f, 0.0f), 0.5f);
        c.floor = 0.0f;

        for (int i = 0; i < 240; i++) {
            c.step(1 / 60f, new Vertex(), -18.0f);
        }

        float closest = Float.MAX_VALUE;
        float lowest = Float.MAX_VALUE;

        for (int y = 0; y < c.rows(); y++) {
            for (int x = 0; x < c.columns(); x++) {
                Vertex p = c.point(x, y);
                closest = Math.min(closest, p.distance(new Vertex(0.0f, 1.2f, 0.0f)));
                lowest = Math.min(lowest, p.y);
            }
        }
        check("Tuch: Kugel und Boden halten es auf", closest >= 0.5f && lowest >= 0.0f,
                String.format("Abstand %.3f, tiefster %.3f", closest, lowest));
    }

    static void einstellungen() {
        GraphicsSettings high = new GraphicsSettings().preset(GraphicsSettings.Quality.HIGH);
        GraphicsSettings low = new GraphicsSettings().preset(GraphicsSettings.Quality.LOW);
        high.frameTarget = 60;
        high.toneMapping = 1;
        high.sharpen = 0.4f;
        GraphicsSettings copy = high.copy();

        check("Grafik: Streulicht ab Hoch", high.globalIllumination && !low.globalIllumination, "");
        check("Grafik: Ziel, Tonwerte und Schaerfe bleiben beim Kopieren", copy.frameTarget == 60
                && copy.toneMapping == 1 && near(copy.sharpen, 0.4f) && copy.quality() == GraphicsSettings.Quality.HIGH,
                copy.quality().toString());
    }
}
