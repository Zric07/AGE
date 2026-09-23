package com.example;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.render.Camera;
import com.example.engine.render.Frustum;
import com.example.engine.render.IrradianceVolume;
import com.example.engine.render.LightGrid;
import com.example.engine.render.ShadowAtlas;
import com.example.engine.scene.Light;
import com.example.engine.scene.Scene;

import static com.example.Check.*;

public class LightTest {
    private static final float NEAR = 0.1f;
    private static final float FAR = 100.0f;

    public static void run() {
        lampen();
        gitter();
        viele();
        atlas();
        lichtgitter();
    }

    static void lampen() {
        Scene scene = new Scene();
        Light lamp = scene.addLight(0, 3, 0, 5, 4, 3, 8);
        Light torch = scene.addSpot(0, 1.5f, 0, 0, 0, -2, 10, 10, 10, 15, 25);

        check("Licht: Lampe ist Punktlicht", !lamp.spot() && lamp.shadows, "");
        check("Licht: Taschenlampe ist Kegel", torch.spot() && near(torch.direction.length(), 1.0f), "");
        check("Licht: Kegel innen heller als aussen", torch.cosInner() > torch.cosOuter(), torch.cosInner() + "");

        torch.aim(new Vertex(1, 2, 3), new Vertex(0, 0, 5));
        check("Licht: Taschenlampe folgt", near(torch.position.x, 1.0f) && near(torch.direction.z, 1.0f), "");

        torch.intensity(2.0f);
        check("Licht: Staerke wirkt auf die Farbe", near(torch.radiance().x, 20.0f), torch.radiance() + "");

        scene.removeLight(lamp);
        check("Licht: entfernen", scene.lights().size() == 1, "");
    }

    static void gitter() {
        Camera camera = new Camera(new Vertex(0, 1.7f, 5));
        Matrix view = camera.viewMatrix();
        Matrix projection = Matrix.perspective(60.0f, 16.0f / 9.0f, NEAR, FAR);
        Frustum frustum = new Frustum();
        frustum.update(projection.multiply(view));

        List<Light> lights = new ArrayList<>();
        Light ahead = new Light(new Vertex(0, 1.7f, -5), new Vertex(1, 1, 1), 2.0f);
        Light behind = new Light(new Vertex(0, 1.7f, 15), new Vertex(1, 1, 1), 2.0f);
        Light off = new Light(new Vertex(0, 1.7f, -2), new Vertex(1, 1, 1), 2.0f);
        off.enabled = false;
        lights.add(ahead);
        lights.add(behind);
        lights.add(off);

        LightGrid grid = new LightGrid();
        grid.build(lights, camera.position, frustum, view, projection, NEAR, FAR, null, false);

        check("Gitter: nur sichtbare, eingeschaltete Lichter", grid.lightCount() == 1, grid.lightCount() + "");

        int centre = cluster(LightGrid.X / 2, LightGrid.Y / 2, LightGrid.slice(10.0f, NEAR, FAR));
        int corner = cluster(0, 0, LightGrid.slice(10.0f, NEAR, FAR));
        int front = cluster(LightGrid.X / 2, LightGrid.Y / 2, LightGrid.slice(2.0f, NEAR, FAR));

        check("Gitter: Licht steht in seiner Zelle", grid.count(centre) == 1 && grid.light(centre, 0) == 0, grid.count(centre) + "");
        check("Gitter: Ecke bleibt leer", grid.count(corner) == 0, grid.count(corner) + "");
        check("Gitter: davor bleibt leer", grid.count(front) == 0, grid.count(front) + "");

        check("Gitter: Tiefenstufen wachsen", LightGrid.slice(1.0f, NEAR, FAR) < LightGrid.slice(10.0f, NEAR, FAR)
              && LightGrid.slice(1000.0f, NEAR, FAR) == LightGrid.Z - 1, "");

        Light cone = new Light(new Vertex(0, 1.7f, 4.5f), new Vertex(1, 1, 1), 10.0f).spot(0, 0, -1, 20);
        lights.clear();
        lights.add(cone);
        grid.build(lights, camera.position, frustum, view, projection, NEAR, FAR, null, false);

        int inside = cluster(LightGrid.X / 2, LightGrid.Y / 2, LightGrid.slice(6.0f, NEAR, FAR));
        int beside = cluster(0, LightGrid.Y / 2, LightGrid.slice(1.0f, NEAR, FAR));
        check("Gitter: Kegel in Blickrichtung", grid.count(inside) == 1, grid.count(inside) + "");
        check("Gitter: Kegel nicht zur Seite", grid.count(beside) == 0, grid.count(beside) + "");
    }

    static void viele() {
        Camera camera = new Camera(new Vertex(0, 1.7f, 5));
        Matrix view = camera.viewMatrix();
        Matrix projection = Matrix.perspective(60.0f, 16.0f / 9.0f, NEAR, FAR);
        List<Light> lights = new ArrayList<>();

        for (int i = 0; i < 300; i++) {
            lights.add(new Light(new Vertex((i % 20) - 10, 1, -(i / 20) * 2), new Vertex(1, 1, 1), 3.0f));
        }

        LightGrid grid = new LightGrid();

        for (int round = 0; round < 20; round++) {
            grid.build(lights, camera.position, null, view, projection, NEAR, FAR, null, false);
        }

        long start = System.nanoTime();

        for (int round = 0; round < 20; round++) {
            grid.build(lights, camera.position, null, view, projection, NEAR, FAR, null, false);
        }

        float ms = (System.nanoTime() - start) / 1e6f / 20.0f;
        int most = 0;

        for (int c = 0; c < LightGrid.CLUSTERS; c++) {
            most = Math.max(most, grid.count(c));
        }

        check("Viele Lichter: hoechstens 256 zugleich", grid.lightCount() == LightGrid.MAX_LIGHTS, grid.lightCount() + "");
        check("Viele Lichter: Zelle laeuft nicht ueber", most <= LightGrid.PER_CLUSTER, most + "");
        check("Viele Lichter: Gitter in unter 5 ms", ms < 5.0f, String.format("%.2f ms", ms));
    }

    static void atlas() {
        ShadowAtlas atlas = new ShadowAtlas();
        List<Light> ranked = new ArrayList<>();

        for (int i = 0; i < 6; i++) {
            ranked.add(new Light(new Vertex(i, 2, 0), new Vertex(1, 1, 1), 6.0f));
        }

        Light torch = new Light(new Vertex(0, 1.5f, 0), new Vertex(1, 1, 1), 15.0f).spot(0, 0, -1, 25);
        Light quiet = new Light(new Vertex(3, 2, 3), new Vertex(1, 1, 1), 6.0f).shadows(false);
        ranked.add(0, quiet);
        ranked.add(torch);

        atlas.assign(ranked, 4);

        check("Atlas: Taschenlampe bekommt Schatten", atlas.entryOf(torch) >= ShadowAtlas.POINT_SLOTS * 6, atlas.entryOf(torch) + "");
        check("Atlas: vier naechste Lampen", atlas.entryOf(ranked.get(1)) >= 0 && atlas.entryOf(ranked.get(4)) >= 0
              && atlas.entryOf(ranked.get(5)) < 0, "");
        check("Atlas: ohne Schatten bleibt ohne", atlas.entryOf(quiet) < 0, "");
        check("Atlas: neue Schatten werden sofort gezeichnet", atlas.due(0).size() == 5, atlas.due(0).size() + "");

        int kept = atlas.entryOf(ranked.get(2));
        ranked.remove(1);
        atlas.assign(ranked, 4);
        check("Atlas: Lampe behaelt ihren Platz", atlas.entryOf(ranked.get(1)) == kept, "");
        check("Atlas: Nachruecker bekommt den freien Platz", atlas.entryOf(ranked.get(4)) >= 0, "");

        atlas.assign(ranked, 1);
        check("Atlas: Grenze aus der Welt", atlas.all().size() == 2, atlas.all().size() + "");
    }

    static void lichtgitter() {
        Scene scene = new Scene();
        scene.probeBox(new Vertex(-10, 0, -10), new Vertex(10, 5, 10));
        float[] layout = IrradianceVolume.layout(scene);

        check("Lichtproben: Gitter im Kasten", near(layout[0], -10.0f) && near(layout[1], 0.5f), layout[0] + " / " + layout[1]);
        check("Lichtproben: Abstand etwa 2,5 m", layout[3] <= 2.6f && layout[3] > 1.5f, layout[3] + "");
        check("Lichtproben: Grenzen eingehalten", layout[6] <= IrradianceVolume.MAX_X && layout[7] <= IrradianceVolume.MAX_Y
              && layout[8] <= IrradianceVolume.MAX_Z, layout[6] + "x" + layout[7] + "x" + layout[8]);

        Scene empty = new Scene();
        float[] fallback = IrradianceVolume.layout(empty);
        check("Lichtproben: leere Welt geht auch", fallback[6] >= 2 && fallback[7] >= 2, "");
    }

    private static int cluster(int x, int y, int z) {
        return (z * LightGrid.Y + y) * LightGrid.X + x;
    }
}
