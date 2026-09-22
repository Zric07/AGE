package com.example;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.render.Batches;
import com.example.engine.render.Bitmap;
import com.example.engine.render.Camera;
import com.example.engine.render.DecalAtlas;
import com.example.engine.render.DepthOfField;
import com.example.engine.render.Frustum;
import com.example.engine.render.LightGrid;
import com.example.engine.render.Temporal;
import com.example.engine.scene.Decal;
import com.example.engine.scene.Light;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class ImageTest {
    private static final float NEAR = 0.1f;
    private static final float FAR = 100.0f;

    public static void run() {
        zittern();
        bewegung();
        unschaerfe();
        aufkleber();
        aufkleberGitter();
        weltdatei();
    }

    static void zittern() {
        Set<String> seen = new HashSet<>();
        float sumX = 0.0f;
        float sumY = 0.0f;
        boolean inside = true;

        for (int f = 0; f < Temporal.PHASES; f++) {
            float x = Temporal.jitterX(f);
            float y = Temporal.jitterY(f);
            inside &= Math.abs(x) <= 0.5f && Math.abs(y) <= 0.5f;
            seen.add(Math.round(x * 1000) + "/" + Math.round(y * 1000));
            sumX += x;
            sumY += y;
        }

        check("TAA: acht verschiedene Versaetze im Pixel", inside && seen.size() == Temporal.PHASES, seen.size() + "");
        check("TAA: Versaetze gleichen sich aus", Math.abs(sumX) < 0.001f && Math.abs(sumY) < 0.001f,
              String.format("%.2f / %.2f", sumX, sumY));
        check("TAA: Folge wiederholt sich", near(Temporal.jitterX(3), Temporal.jitterX(3 + Temporal.PHASES)), "");

        Matrix projection = Matrix.perspective(60.0f, 16.0f / 9.0f, NEAR, FAR);
        Matrix shifted = Temporal.jittered(projection, 5, 1920, 1080);
        Vertex point = new Vertex(0.3f, -0.2f, -7.0f);
        float[] a = project(projection, point);
        float[] b = project(shifted, point);

        check("TAA: Bild um Bruchteile eines Pixels verschoben",
              near((a[0] - b[0]) * 960.0f, Temporal.jitterX(5), 0.001f)
              && near((a[1] - b[1]) * 540.0f, Temporal.jitterY(5), 0.001f), "");
        check("TAA: Tiefe bleibt gleich", near(a[2], b[2], 1e-6f), "");
    }

    static void bewegung() {
        Node node = new Node(Mesh.cube(), Material.matt(1, 1, 1)).position(1, 0, 0);

        check("Bewegung: erstes Bild ruht", !node.moving(10), "");

        node.position(2, 0, 0);
        check("Bewegung: verschoben wird erkannt", node.moving(11) && near(node.previous(11)[12], 1.0f), "");
        check("Bewegung: im selben Bild gleich", near(node.previous(11)[12], 1.0f), "");
        check("Bewegung: stillstehen ruht wieder", !node.moving(12), "");

        node.position(5, 0, 0);
        check("Bewegung: nach Pause kein Sprung", !node.moving(20), "");

        node.position(6, 0, 0);
        Batches batches = new Batches();
        batches.motion(21);
        batches.add(node, 0, 0);
        batches.build(true, true);
        float[] data = batches.data();
        check("Bewegung: alte Lage im Puffer", near(data[12], 6.0f) && near(data[16 + 3], 5.0f)
              && near(data[16], 1.0f) && near(data[16 + 5], 1.0f), data[19] + "");
    }

    static void unschaerfe() {
        float[] kernel = DepthOfField.kernel();
        boolean inside = true;
        int rim = 0;

        for (int i = 0; i < DepthOfField.TAPS; i++) {
            float r = (float) Math.hypot(kernel[i * 2], kernel[i * 2 + 1]);
            inside &= r <= 1.0001f;
            rim += r > 0.99f ? 1 : 0;
        }

        check("Unschaerfe: 22 Punkte in der Blende", kernel.length == 44 && inside
              && near(kernel[0], 0.0f) && near(kernel[1], 0.0f) && rim == 14, rim + " am Rand");
        check("Unschaerfe: im Fokus scharf", near(DepthOfField.circle(5.0f, 5.0f, 1.0f), 0.0f), "");
        check("Unschaerfe: hinten waechst sie", DepthOfField.circle(10.0f, 5.0f, 1.0f) > 0.0f
              && DepthOfField.circle(20.0f, 5.0f, 1.0f) > DepthOfField.circle(10.0f, 5.0f, 1.0f), "");
        check("Unschaerfe: vorn mit Vorzeichen", DepthOfField.circle(2.0f, 5.0f, 1.0f) < 0.0f, "");
        check("Unschaerfe: begrenzt", near(DepthOfField.circle(0.2f, 5.0f, 1.0f), -DepthOfField.MAX_COC)
              && DepthOfField.circle(1000.0f, 5.0f, 1.0f) <= DepthOfField.MAX_COC, "");
        check("Unschaerfe: Staerke halbiert", near(DepthOfField.circle(10.0f, 5.0f, 0.5f),
              DepthOfField.circle(10.0f, 5.0f, 1.0f) * 0.5f, 1e-6f), "");
    }

    static void aufkleber() {
        Decal floor = new Decal("/textures/decals/schmutz.png").position(2, 0, 3).size(2, 0.4f, 1);
        float[] inverse = Matrix.inverse(floor.model()).m;

        check("Aufkleber: Mitte liegt bei null", near(local(inverse, 2, 0, 3)[0], 0.0f)
              && near(local(inverse, 2, 0, 3)[2], 0.0f), "");
        check("Aufkleber: Ecke liegt bei einhalb", near(local(inverse, 3, 0.2f, 3.5f)[0], 0.5f)
              && near(local(inverse, 3, 0.2f, 3.5f)[1], 0.5f) && near(local(inverse, 3, 0.2f, 3.5f)[2], 0.5f), "");

        Decal wall = new Decal("x").onWall(0, 1.5f, -2, 0);
        Matrix model = wall.model();
        check("Aufkleber an der Wand: projiziert nach vorn", near(model.m[6], 0.5f) && near(model.m[5], 0.0f), "");
        check("Aufkleber an der Wand: Bild steht aufrecht", model.m[9] < -0.9f, model.m[9] + "");
        check("Aufkleber: Reichweite aus der Groesse", near(floor.radius(), 0.5f * new Vertex(2, 0.4f, 1).length()), "");

        Bitmap red = new Bitmap(2, 2, new byte[] { (byte) 200, 0, 0, (byte) 255, (byte) 200, 0, 0, (byte) 255,
                (byte) 200, 0, 0, (byte) 255, (byte) 200, 0, 0, (byte) 255 });
        Bitmap big = DecalAtlas.scaled(red, 64);
        check("Aufkleber: Bild auf feste Groesse gebracht", big.width == 64 && big.channel(31, 17, 0) == 200
              && big.channel(63, 63, 3) == 255, "");

        Bitmap stripes = new Bitmap(2, 1, new byte[] { 0, 0, 0, (byte) 255, (byte) 255, (byte) 255, (byte) 255, (byte) 255 });
        Bitmap wide = DecalAtlas.scaled(stripes, 8);
        check("Aufkleber: weicher Uebergang beim Vergroessern", wide.channel(0, 0, 0) == 0 && wide.channel(7, 0, 0) == 255
              && wide.channel(4, 0, 0) > 60 && wide.channel(4, 0, 0) < 200, wide.channel(4, 0, 0) + "");

        Scene scene = new Scene();
        Decal one = scene.addDecal("/a.png");
        scene.addDecal("/b.png");
        scene.removeDecal(one);
        check("Aufkleber: anlegen und entfernen", scene.decals().size() == 1, "");
        scene.clear();
        check("Aufkleber: Szene leeren nimmt sie mit", scene.decals().isEmpty(), "");
    }

    static void aufkleberGitter() {
        Camera camera = new Camera(new Vertex(0, 1.7f, 5));
        Matrix view = camera.viewMatrix();
        Matrix projection = Matrix.perspective(60.0f, 16.0f / 9.0f, NEAR, FAR);
        Frustum frustum = new Frustum();
        frustum.update(projection.multiply(view));

        List<Decal> decals = new ArrayList<>();
        Decal ahead = new Decal("/sichtbar.png").position(0, 1.7f, -5).size(1, 1, 1);
        Decal behind = new Decal("/hinten.png").position(0, 1.7f, 15).size(1, 1, 1);
        Decal broken = new Decal("/kaputt.png").position(1, 1.7f, -5).size(1, 1, 1);
        decals.add(ahead);
        decals.add(behind);
        decals.add(broken);

        LightGrid grid = new LightGrid();
        List<Light> lights = new ArrayList<>();
        lights.add(new Light(new Vertex(0, 1.7f, -5), new Vertex(1, 1, 1), 2.0f));
        grid.build(lights, decals, path -> path.equals("/kaputt.png") ? -1 : 3, camera.position, frustum, view,
                projection, NEAR, FAR, null, false);

        int centre = (LightGrid.slice(10.0f, NEAR, FAR) * LightGrid.Y + LightGrid.Y / 2) * LightGrid.X + LightGrid.X / 2;
        int corner = LightGrid.slice(10.0f, NEAR, FAR) * LightGrid.Y * LightGrid.X;

        check("Aufkleber im Gitter: nur sichtbare mit Bild", grid.decalCount() == 1, grid.decalCount() + "");
        check("Aufkleber im Gitter: liegt in seiner Zelle", grid.decalCount(centre) == 1 && grid.decal(centre, 0) == 0
              && grid.count(centre) == 1, grid.decalCount(centre) + "");
        check("Aufkleber im Gitter: Ecke bleibt leer", grid.decalCount(corner) == 0, "");

        decals.clear();

        for (int i = 0; i < 300; i++) {
            decals.add(new Decal("/viele.png").position((i % 20) - 10, 0, -(i / 20) * 2).size(1, 0.4f, 1));
        }

        long start = System.nanoTime();
        grid.build(lights, decals, path -> 0, camera.position, null, view, projection, NEAR, FAR, null, false);
        float ms = (System.nanoTime() - start) / 1e6f;
        int most = 0;

        for (int c = 0; c < LightGrid.CLUSTERS; c++) {
            most = Math.max(most, grid.decalCount(c));
        }

        check("Aufkleber im Gitter: hoechstens 128 zugleich", grid.decalCount() == LightGrid.MAX_DECALS, "");
        check("Aufkleber im Gitter: Zelle laeuft nicht ueber", most <= LightGrid.DECALS_PER_CLUSTER, most + "");
        check("Aufkleber im Gitter: schnell", ms < 20.0f, String.format("%.2f ms", ms));
    }

    static void weltdatei() {
        Scene scene = new Scene();
        new WorldFile().load(new World(scene), "bild");

        check("Weltdatei: dof mit Fokus", near(scene.dof, 0.6f) && near(scene.focus, 4.0f), scene.dof + "");
        check("Weltdatei: decal gelesen", scene.decals().size() == 2
              && scene.decals().get(0).image.endsWith("schmutz.png") && near(scene.decals().get(0).size.x, 2.0f), "");
        check("Weltdatei: decal mit Drehung und Deckkraft", near(scene.decals().get(1).rotation.x, 90.0f)
              && near(scene.decals().get(1).opacity, 0.7f), "");
        check("Weltdatei: decalnormal auf den letzten", scene.decals().get(1).normalMap != null
              && scene.decals().get(0).normalMap == null, "");
    }

    private static float[] project(Matrix m, Vertex p) {
        float x = m.m[0] * p.x + m.m[4] * p.y + m.m[8] * p.z + m.m[12];
        float y = m.m[1] * p.x + m.m[5] * p.y + m.m[9] * p.z + m.m[13];
        float z = m.m[2] * p.x + m.m[6] * p.y + m.m[10] * p.z + m.m[14];
        float w = m.m[3] * p.x + m.m[7] * p.y + m.m[11] * p.z + m.m[15];
        return new float[] { x / w, y / w, z / w };
    }

    private static float[] local(float[] m, float x, float y, float z) {
        return new float[] { m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13],
                             m[2] * x + m[6] * y + m[10] * z + m[14] };
    }
}
