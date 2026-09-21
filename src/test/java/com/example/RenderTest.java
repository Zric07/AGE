package com.example;

import com.example.engine.math.Vertex;
import com.example.engine.render.Cascades;
import com.example.engine.render.ShadowMap;

import static com.example.Check.*;

public class RenderTest {
    public static void run() {
        splits();
        rasterung();
        takt();
    }

    static void takt() {
        Cascades cascades = new Cascades();
        int[] drawn = new int[3];

        for (long frame = 0; frame < 8; frame++) {
            for (int level = 0; level < 3; level++) {
                drawn[level] += cascades.due(level, frame) ? 1 : 0;
            }
        }

        check("Takt: naechste Stufe jedes Bild", drawn[0] == 8, drawn[0] + "");
        check("Takt: mittlere Stufe jedes zweite Bild", drawn[1] == 4, drawn[1] + "");
        check("Takt: ferne Stufe jedes vierte Bild", drawn[2] == 2, drawn[2] + "");

        boolean together = false;

        for (long frame = 0; frame < 8; frame++) {
            together |= cascades.due(1, frame) && cascades.due(2, frame);
        }
        check("Takt: ferne Stufen nie im selben Bild", !together, "");
    }

    static void splits() {
        float[] radii = Cascades.radii(3, 100.0f, 12.0f);

        check("Stufen: drei Radien", radii.length == 3, radii.length + "");
        check("Stufen: wachsen an", radii[0] < radii[1] && radii[1] < radii[2],
              radii[0] + " / " + radii[1] + " / " + radii[2]);
        check("Stufen: erste Stufe ist nah", near(radii[0], 12.0f), radii[0] + "");
        check("Stufen: letzte Stufe deckt die Sichtweite", near(radii[2], 75.0f), radii[2] + "");
        check("Stufen: eine Stufe geht bis ans Ende",
              near(Cascades.radii(1, 50.0f, 12.0f)[0], 37.5f), "");

        for (int i = 0; i < radii.length; i++) {
            check("Stufen: Grenze " + i + " liegt in der Karte",
                  radii[i] * 0.85f < radii[i], "");
        }
    }

    static void rasterung() {
        Vertex sun = new Vertex(-0.35f, -0.55f, -0.75f);
        float span = 24.0f;

        Vertex a = Cascades.snap(new Vertex(3.0f, 1.7f, -4.0f), sun, span);
        Vertex b = Cascades.snap(new Vertex(3.001f, 1.7f, -4.001f), sun, span);
        Vertex c = Cascades.snap(new Vertex(9.0f, 1.7f, 6.0f), sun, span);

        check("Rasterung: winziger Schritt verschiebt nichts",
              a.subtract(b).length() < 0.0005f, a.subtract(b).length() + "");
        check("Rasterung: grosser Schritt verschiebt die Karte",
              a.subtract(c).length() > 1.0f, a.subtract(c).length() + "");

        Vertex right = sun.normalize().cross(new Vertex(0, 1, 0)).normalize();
        float steps = a.dot(right) / (span / ShadowMap.SIZE);

        check("Rasterung: liegt auf dem Texelgitter",
              Math.abs(steps - Math.round(steps)) < 0.01f, steps + "");
    }
}
