package com.example;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.model.Model;
import com.example.engine.render.Batches;
import com.example.engine.render.Camera;
import com.example.engine.render.Cells;
import com.example.engine.render.Frustum;
import com.example.engine.render.Occlusion;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class SpeedTest {
    public static void run() {
        detailstufen();
        flaechen();
        buendeln();
        verdeckung();
        zellen();
        weltdatei();
    }

    static void detailstufen() {
        Mesh sphere = Mesh.sphere(64, 96);
        long start = System.nanoTime();
        int levels = sphere.levels();
        float ms = (System.nanoTime() - start) / 1e6f;

        check("Detailstufen: Kugel bekommt mehrere Stufen", levels >= 4, levels + "");

        boolean halves = true;
        boolean growing = true;
        boolean honest = true;
        float base = deviation(sphere, 0);

        for (int l = 1; l < levels; l++) {
            halves &= sphere.triangles(l) <= sphere.triangles(l - 1) * 0.55f;
            growing &= sphere.error(l) > sphere.error(l - 1);
            honest &= deviation(sphere, l) <= 2.0f * sphere.error(l) + base + 0.001f;
        }

        check("Detailstufen: jede Stufe etwa halb so viele Dreiecke", halves,
              sphere.triangles(0) + " -> " + sphere.triangles(levels - 1));
        check("Detailstufen: Fehler waechst mit der Stufe", growing && sphere.error(0) == 0.0f, "");
        check("Detailstufen: gemeldeter Fehler stimmt", honest, String.format("%.4f", sphere.error(levels - 1)));
        check("Detailstufen: Auswahl nach erlaubtem Fehler", sphere.level(0.0f) == 0
              && sphere.level(sphere.error(2) * 1.01f) == 2 && sphere.level(10.0f) == levels - 1, "");
        check("Detailstufen: kleine Formen bleiben einstufig", Mesh.cube().levels() == 1, "");
        check("Detailstufen: 12000 Dreiecke schnell vereinfacht", ms < 1500.0f, String.format("%.0f ms", ms));

        Mesh figure = Model.load("/models/figur.glb").spawn(new Scene()).parts().get(0).mesh;
        check("Detailstufen: Figur mit Haut geht auch", figure.levels() >= 1, figure.levels() + "");
    }

    static void flaechen() {
        Mesh plane = Mesh.plane(32, 10.0f);
        int last = plane.levels() - 1;

        check("Detailstufen: flacher Boden wird stark vereinfacht", plane.triangles(last) * 4 < plane.triangles(0),
              plane.triangles(0) + " -> " + plane.triangles(last));
        check("Detailstufen: Rand und Flaeche bleiben", near(area(plane, last), area(plane, 0), 0.01f)
              && plane.error(last) < 0.001f, String.format("%.2f", area(plane, last)));
    }

    static void buendeln() {
        Mesh rock = Mesh.sphere(8, 8);
        Mesh crate = Mesh.cube();
        Material grey = Material.matt(0.5f, 0.5f, 0.5f);
        Material brown = Material.matt(0.4f, 0.3f, 0.2f);
        Material leaf = Material.matt(0.2f, 0.5f, 0.2f).cutout(0.5f);
        List<Node> nodes = new ArrayList<>();

        for (int i = 0; i < 300; i++) {
            nodes.add(new Node(i % 2 == 0 ? rock : crate, i % 3 == 0 ? brown : grey).position(i, 0, 0));
        }
        nodes.add(new Node(rock, leaf).position(-1, 0, 0));

        Batches batches = new Batches();

        for (Node node : nodes) {
            batches.add(node, 0, 0);
        }
        List<Batches.Batch> list = batches.build(true, false);

        check("Buendeln: gleiche Form und Material zusammen", list.size() == 5 && batches.instances() == 301,
              list.size() + " Buendel");

        boolean placed = true;

        for (Batches.Batch batch : list) {
            for (int k = 0; k < batch.count; k++) {
                float x = batches.data()[(batch.first + k) * Mesh.INSTANCE_FLOATS + 12];
                Node node = x < 0 ? nodes.get(300) : nodes.get((int) x);
                placed &= node.mesh == batch.mesh && node.material == batch.material;
            }
        }
        check("Buendeln: jede Lage passt zu ihrem Buendel", placed, "");

        check("Buendeln: Schatten mischen Materialien", batches.build(true, true).size() == 3,
              batches.list().size() + " Buendel");

        batches.clear();
        batches.add(nodes.get(0), 0, 0);
        batches.add(nodes.get(1), 0, 0);
        batches.add(nodes.get(2), 0, 0);
        check("Buendeln: Durchsichtiges behaelt die Reihenfolge", batches.build(false, false).size() == 3, "");

        batches.clear();
        batches.add(nodes.get(0), 0, 0);
        batches.add(nodes.get(6), 1, 0);
        batches.add(nodes.get(12), 0, 1);
        check("Buendeln: Stufe und Umgebung trennen", batches.build(true, false).size() == 3, "");

        Scene scene = new Scene();
        Model.load("/models/figur.glb").spawn(scene);
        Model.load("/models/figur.glb").spawn(scene);
        batches.clear();

        for (Node node : scene.nodes()) {
            batches.add(node, 0, 0);
        }
        check("Buendeln: Figuren mit Haut einzeln", batches.build(true, false).size() == 2, "");
    }

    static void verdeckung() {
        Camera camera = new Camera(new Vertex(0, 1.7f, 8));
        Matrix view = camera.viewMatrix();
        Matrix projection = Matrix.perspective(70.0f, 16.0f / 9.0f, 0.1f, 100.0f);
        Matrix viewProjection = projection.multiply(view);

        Occlusion occlusion = new Occlusion();
        occlusion.begin(viewProjection, 16.0f / 9.0f);
        check("Verdeckung: ohne Waende ist alles sichtbar", occlusion.visible(box(0, 1, -5, 0.5f)), "");

        Node wall = new Node(Mesh.cube(), Material.matt(1, 1, 1)).position(0, 2, 0).scale(10, 4, 0.2f);
        occlusion.draw(wall.mesh, 0, wall.model(), false);
        occlusion.finish();

        check("Verdeckung: hinter der Wand versteckt", !occlusion.visible(box(0, 1, -5, 0.5f)), "");
        check("Verdeckung: vor der Wand sichtbar", occlusion.visible(box(0, 1, 3, 0.5f)), "");
        check("Verdeckung: neben der Wand sichtbar", occlusion.visible(box(9, 1, -5, 0.5f)), "");
        check("Verdeckung: ragt ueber die Wand", occlusion.visible(box(0, 4.6f, -3, 0.5f)), "");
        check("Verdeckung: halb hinter der Kante sichtbar", occlusion.visible(box(5.3f, 1, -0.6f, 0.5f)), "");
        check("Verdeckung: Wand selbst sichtbar", occlusion.visible(wall.box()), "");
        check("Verdeckung: um die Kamera immer sichtbar", occlusion.visible(box(0, 1.7f, 8, 0.5f)), "");

        occlusion.begin(viewProjection, 16.0f / 9.0f);
        Node away = new Node(Mesh.plane(1, 10.0f), Material.matt(1, 1, 1)).position(0, 2, 0).rotation(-90, 0, 0);
        occlusion.draw(away.mesh, 0, away.model(), false);
        occlusion.finish();
        check("Verdeckung: Rueckseite verdeckt nichts", occlusion.visible(box(0, 1, -5, 0.5f)), "");

        occlusion.begin(viewProjection, 16.0f / 9.0f);
        occlusion.draw(away.mesh, 0, away.model(), true);
        occlusion.finish();
        check("Verdeckung: beidseitig verdeckt auch hinten", !occlusion.visible(box(0, 1, -5, 0.5f)), "");

        occlusion.begin(viewProjection, 16.0f / 9.0f);
        Mesh sphere = Mesh.sphere(24, 32);
        long start = System.nanoTime();

        for (int i = 0; i < 4; i++) {
            Node ball = new Node(sphere, Material.matt(1, 1, 1)).position(-6 + i * 4, 1, -2).scale(1.5f);
            occlusion.draw(sphere, 0, ball.model(), false);
        }
        occlusion.finish();

        int seen = 0;

        for (int i = 0; i < 20000; i++) {
            if (occlusion.visible(box(-20 + (i % 200) * 0.2f, 1, -4 - (i / 200) * 0.3f, 0.3f))) {
                seen++;
            }
        }
        float ms = (System.nanoTime() - start) / 1e6f;

        check("Verdeckung: 6000 Dreiecke und 20000 Pruefungen", ms < 60.0f, String.format("%.1f ms, %d sichtbar", ms, seen));
    }

    static void zellen() {
        List<Node> nodes = new ArrayList<>();
        Mesh rock = Mesh.sphere(4, 4);
        Material grey = Material.matt(0.5f, 0.5f, 0.5f);

        for (int i = 0; i < 20000; i++) {
            float x = (i % 141) * 3.0f - 210.0f;
            float z = (i / 141) * 3.0f - 210.0f;
            nodes.add(new Node(rock, grey).position(x, (i % 7) * 0.5f, z).scale(0.5f + (i % 5) * 0.3f));
        }
        nodes.add(new Node(Mesh.plane(1, 1), grey).scale(500));

        Camera camera = new Camera(new Vertex(0, 1.7f, 0));
        Matrix viewProjection = Matrix.perspective(70.0f, 16.0f / 9.0f, 0.1f, 300.0f).multiply(camera.viewMatrix());
        Frustum frustum = new Frustum();
        frustum.update(viewProjection);

        Cells cells = new Cells();
        long start = System.nanoTime();
        cells.update(nodes);
        float build = (System.nanoTime() - start) / 1e6f;

        List<Node> found = new ArrayList<>();
        start = System.nanoTime();

        for (int round = 0; round < 10; round++) {
            found.clear();
            cells.inFrustum(frustum, found);
        }
        float query = (System.nanoTime() - start) / 1e7f;

        Set<Node> expected = new HashSet<>();

        for (Node node : nodes) {
            if (frustum.contains(node.center(), node.boundingRadius())) {
                expected.add(node);
            }
        }

        check("Zellen: gleiche Dinge wie einzeln geprueft", expected.equals(new HashSet<>(found))
              && found.size() == expected.size(), found.size() + " von " + nodes.size());
        check("Zellen: Weltgitter bleibt begrenzt", cells.count() <= Cells.MOST * Cells.MOST, cells.count() + " Zellen");

        found.clear();
        Vertex lamp = new Vertex(12, 2, 30);
        cells.inSphere(lamp, 8.0f, found);
        int near = 0;

        for (Node node : nodes) {
            if (node.center().subtract(lamp).length() < 8.0f + node.boundingRadius()) {
                near++;
            }
        }
        check("Zellen: Lampe findet genau ihre Nachbarn", found.size() == near, found.size() + "");
        check("Zellen: 20000 Dinge schnell einsortiert und gefunden", build < 150.0f && query < 10.0f,
              String.format("%.1f ms / %.2f ms", build, query));

        nodes.get(0).position(900, 0, 900);
        cells.update(nodes);
        found.clear();
        cells.inSphere(new Vertex(900, 0, 900), 1.0f, found);
        List<Node> old = new ArrayList<>();
        cells.inSphere(new Vertex(-210, 0, -210), 0.5f, old);
        check("Zellen: bewegte Dinge wandern mit", found.size() == 1 && found.get(0) == nodes.get(0)
              && !old.contains(nodes.get(0)), "");

        nodes.remove(0);
        cells.update(nodes);
        found.clear();
        cells.inSphere(new Vertex(900, 0, 900), 1.0f, found);
        check("Zellen: entfernte Dinge verschwinden", found.isEmpty(), "");
    }

    static void weltdatei() {
        Scene scene = new Scene();
        World world = new World(scene);
        new WorldFile().load(world, "gross");

        List<Node> stones = new ArrayList<>();

        for (Node node : scene.nodes()) {
            if (node.mesh == scene.nodes().get(1).mesh) {
                stones.add(node);
            }
        }

        boolean inside = true;
        boolean sized = true;

        for (Node node : stones) {
            inside &= node.position.x >= -50 && node.position.x <= 50 && node.position.z >= -40 && node.position.z <= 60;
            sized &= node.size.x >= 0.5f && node.size.x <= 2.0f && near(node.position.y, 0.2f);
        }

        check("Weltdatei: scatter verteilt viele Dinge", stones.size() == 400, stones.size() + "");
        check("Weltdatei: scatter bleibt im Feld", inside, "");
        check("Weltdatei: scatter mit Hoehe und Groesse", sized, "");
        check("Weltdatei: view setzt die Sichtweite", near(scene.view, 300.0f), scene.view + "");

        Scene again = new Scene();
        new WorldFile().load(new World(again), "gross");
        check("Weltdatei: scatter jedes Mal gleich", near(again.nodes().get(7).position.x, scene.nodes().get(7).position.x)
              && near(again.nodes().get(7).rotation.y, scene.nodes().get(7).rotation.y), "");
    }

    private static float[] box(float x, float y, float z, float half) {
        return new float[] { x - half, y - half, z - half, x + half, y + half, z + half };
    }

    private static float area(Mesh mesh, int level) {
        int[] all = mesh.allIndices();
        int first = mesh.firstIndex(level);
        float sum = 0.0f;

        for (int i = first; i < first + mesh.triangles(level) * 3; i += 3) {
            Vertex a = point(mesh, all[i]);
            Vertex b = point(mesh, all[i + 1]);
            Vertex c = point(mesh, all[i + 2]);
            sum += b.subtract(a).cross(c.subtract(a)).length() * 0.5f;
        }
        return sum;
    }

    private static float deviation(Mesh mesh, int level) {
        int[] all = mesh.allIndices();
        int first = mesh.firstIndex(level);
        float worst = 0.0f;

        for (int i = first; i < first + mesh.triangles(level) * 3; i += 3) {
            Vertex centre = point(mesh, all[i]).add(point(mesh, all[i + 1])).add(point(mesh, all[i + 2])).mul(1.0f / 3.0f);
            worst = Math.max(worst, 1.0f - centre.length());
        }
        return worst;
    }

    private static Vertex point(Mesh mesh, int index) {
        int at = index * Mesh.STRIDE;
        return new Vertex(mesh.verts[at], mesh.verts[at + 1], mesh.verts[at + 2]);
    }
}
