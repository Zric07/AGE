package com.example;

import com.example.engine.math.Vertex;
import com.example.engine.render.Cascades;
import com.example.engine.render.Bitmap;
import com.example.engine.render.ShadowMap;
import com.example.engine.scene.Material;
import com.example.engine.scene.TextureFolder;

import static com.example.Check.*;

public class RenderTest {
    public static void run() {
        splits();
        rasterung();
        takt();
        texturen();
    }

    static void texturen() {
        check("Textur: Farbe erkannt", "farbe".equals(TextureFolder.kind("Wood_2K_Color.jpg")), "");
        check("Textur: Poly-Haven-Namen", "farbe".equals(TextureFolder.kind("wood_floor_diff_1k.jpg"))
              && "orm".equals(TextureFolder.kind("wood_floor_arm_1k.jpg"))
              && "normal".equals(TextureFolder.kind("wood_floor_nor_gl_1k.png")), "");
        check("Textur: Ordnername stoert nicht", "farbe".equals(TextureFolder.kind("Metal032_1K-JPG_Color.jpg")),
              TextureFolder.kind("Metal032_1K-JPG_Color.jpg"));
        check("Textur: Hoehenkarte wird uebergangen", TextureFolder.kind("Rock_Displacement.png") == null, "");
        check("Textur: fremde Dateien bleiben weg", TextureFolder.kind("readme.txt") == null, "");

        Material m = Material.textured("probe");

        check("Textur: Ordner findet die Farbe", m.albedoMap != null && m.albedoMap.endsWith("Probe_1K_Color.png"),
              m.albedoMap + "");
        check("Textur: OpenGL-Normalen bevorzugt", m.normalMap != null && m.normalMap.endsWith("NormalGL.png")
              && !m.normalFlipGreen, m.normalMap + "");
        check("Textur: Rauheit wirkt voll", m.roughnessMap != null && near(m.roughness, 1.0f), m.roughness + "");
        check("Textur: Hoehe nicht genutzt", m.textured() && m.occlusionMap == null, "");

        Bitmap color = Bitmap.read(m.albedoMap);
        check("Textur: Bild gelesen", color.width == 2 && color.height == 2, color.width + "x" + color.height);
        check("Textur: unten zuerst wie OpenGL", color.channel(0, 0, 0) == 10 && color.channel(0, 1, 0) == 200,
              color.channel(0, 0, 0) + "");

        Bitmap packed = Bitmap.pack(null, Bitmap.read(m.roughnessMap), null);
        check("Textur: Rauheit landet in Gruen", packed.channel(0, 0, 1) == 77, packed.channel(0, 0, 1) + "");
        check("Textur: fehlendes AO ist voll hell", packed.channel(0, 0, 0) == 255, "");

        check("Textur: Normale umdrehen fuer DirectX",
              Bitmap.solid(128, 100, 255, 255).flipGreen().channel(0, 0, 1) == 155, "");

        Material leer = new Material(new com.example.engine.math.Vertex(1, 1, 1), 0, 1).textures("gibtesnicht");
        check("Textur: fehlender Ordner laesst die Farbe", !leer.textured(), "");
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
