package com.example;

import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.model.Actor;
import com.example.engine.model.Model;
import com.example.engine.render.Bitmap;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

import static com.example.Check.*;

public class FbxTest {
    public static void run() {
        binaer();
        bewegung();
        text();
        achsen();
        vieleck();
        fehler();
    }

    static void binaer() {
        Model fbx = Model.load("/models/fbx/szene.fbx");
        Model glb = Model.load("/models/fbx/szene.glb");

        check("FBX: Binaerdatei gelesen", fbx.parts() == 2 && fbx.bones().containsAll(java.util.List.of("Wurzel", "Mitte", "Spitze")),
              fbx.parts() + " " + fbx.bones());
        check("FBX: Groesse wie beim glTF", same(fbx.size(), glb.size(), 0.01f) && same(fbx.bottom(), glb.bottom(), 0.01f),
              fbx.size() + " / " + glb.size());
        check("FBX: zweimal laden teilt die Daten", Model.load("/models/fbx/szene.fbx") == fbx, "");

        Actor actor = fbx.spawn(new Scene());
        check("FBX: Achsen und Zentimeter umgerechnet", same(actor.point("Kiste"), new Vertex(2.0f, 0.0f, -0.5f), 0.001f),
              actor.point("Kiste") + "");
        check("FBX: Knochenkette in Ruhe", same(actor.point("Spitze"), new Vertex(0.0f, 2.0f, 0.0f), 0.001f),
              actor.point("Spitze") + "");

        Material material = fbx.materials().get(0);
        check("FBX: eingebettetes Bild", material.albedoMap != null && material.albedoMap.contains("#bild")
              && Bitmap.read(material.albedoMap).width == 16, material.albedoMap + "");
        check("FBX: Farbe kommt aus dem Bild", near(material.albedo.x, 1.0f), material.albedo + "");
        check("FBX: Rauheit aus dem Glanzwert", Math.abs(material.roughness - 0.4f) < 0.01f, material.roughness + "");
        check("FBX: Formziel gefunden", fbx.shapes().equals(java.util.List.of("Hoch")), fbx.shapes() + "");

        Mesh tube = null;

        for (Node part : actor.parts()) {
            if (part.mesh.skinned()) {
                tube = part.mesh;
            }
        }
        check("FBX: Haut mit vier Gewichten", tube != null && tube.boneWeight.length == tube.verts.length / Mesh.STRIDE * 4, "");
    }

    static void bewegung() {
        Model fbx = Model.load("/models/fbx/szene.fbx");
        Model glb = Model.load("/models/fbx/szene.glb");
        Scene scene = new Scene();
        Actor actor = fbx.spawn(scene);
        Actor other = glb.spawn(scene);

        check("FBX: Animation mit Laenge", fbx.animations().equals(java.util.List.of("Scene")) && near(fbx.duration("Scene"), 1.0f),
              fbx.animations() + " " + fbx.duration("Scene"));

        actor.play("Scene", false, 0.0f);
        other.play("Winken", false, 0.0f);
        scene.animate(0.5f);

        check("FBX: Knochen dreht sich", same(actor.point("Spitze"), new Vertex(0.0f, 1.5f, 0.866f), 0.01f),
              actor.point("Spitze") + "");
        check("FBX: Objekt bewegt sich", same(actor.point("Kiste"), new Vertex(2.0f, 0.0f, -1.5f), 0.01f),
              actor.point("Kiste") + "");
        check("FBX: Formziel wird animiert", Math.abs(actor.morph("Hoch") - 0.5f) < 0.01f, actor.morph("Hoch") + "");

        float[] mine = skinned(actor);
        float[] theirs = skinned(other);
        boolean same = true;

        for (int i = 0; i < 6; i++) {
            same &= Math.abs(mine[i] - theirs[i]) < 0.03f;
        }
        check("FBX: Haut folgt den Knochen wie im glTF", same, java.util.Arrays.toString(mine) + " / "
              + java.util.Arrays.toString(theirs));
    }

    static void text() {
        Model binary = Model.load("/models/fbx/szene.fbx");
        Model text = Model.load("/models/fbx/szene_text.fbx");

        check("FBX: Textdatei wie Binaerdatei", text.bones().equals(binary.bones()) && same(text.size(), binary.size(), 0.001f)
              && text.animations().equals(binary.animations()) && text.shapes().equals(binary.shapes()),
              text.bones() + " " + text.size());
        check("FBX: Textdatei mit eingebettetem Bild", text.materials().get(0).albedoMap.contains("#bild")
              && Bitmap.read(text.materials().get(0).albedoMap).width == 16, "");
    }

    static void achsen() {
        Model yUp = Model.load("/models/fbx/szene.fbx");
        Model zUp = Model.load("/models/fbx/szene_zoben.fbx");
        Actor actor = zUp.spawn(new Scene());

        check("FBX: Z nach oben wird gedreht", same(zUp.size(), yUp.size(), 0.01f)
              && same(actor.point("Kiste"), new Vertex(2.0f, 0.0f, -0.5f), 0.001f), zUp.size() + " " + actor.point("Kiste"));
        check("FBX: Bild neben der Datei", String.valueOf(zUp.materials().get(0).albedoMap).endsWith("szene_zoben.fbm/karo.png"),
              zUp.materials().get(0).albedoMap + "");
    }

    static void vieleck() {
        Model model = Model.load("/models/fbx/vieleck.fbx");
        Mesh mesh = model.spawn(new Scene()).parts().get(0).mesh;
        float area = 0.0f;
        boolean facing = true;

        for (int i = 0; i < mesh.indices.length; i += 3) {
            int a = mesh.indices[i] * Mesh.STRIDE;
            int b = mesh.indices[i + 1] * Mesh.STRIDE;
            int c = mesh.indices[i + 2] * Mesh.STRIDE;
            float cross = (mesh.verts[b] - mesh.verts[a]) * (mesh.verts[c + 1] - mesh.verts[a + 1])
                    - (mesh.verts[b + 1] - mesh.verts[a + 1]) * (mesh.verts[c] - mesh.verts[a]);
            facing &= cross > 0.0f;
            area += cross * 0.5f;
        }

        check("FBX: hohles Vieleck richtig zerlegt", mesh.indices.length == 12 && facing && near(area, 3.0f),
              mesh.indices.length + " " + area);
        check("FBX: Deckkraft wird Durchsicht", near(model.materials().get(0).alpha, 0.5f), model.materials().get(0).alpha + "");
    }

    static void fehler() {
        String message = "";

        try {
            Model.load("/models/fbx/fehlt.fbx");
        } catch (IllegalArgumentException expected) {
            message = expected.getMessage();
        }
        check("FBX: fehlende Datei meldet sich", message.contains("fehlt.fbx"), message);
    }

    private static float[] skinned(Actor actor) {
        float[] box = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };

        for (Node part : actor.parts()) {
            if (!part.mesh.skinned()) {
                continue;
            }

            float[] palette = part.skeleton.palette();
            float[] v = part.mesh.verts;

            for (int i = 0, n = 0; i < v.length; i += Mesh.STRIDE, n++) {
                float[] p = new float[3];

                for (int k = 0; k < 4; k++) {
                    float w = part.mesh.boneWeight[n * 4 + k];
                    int o = (int) part.mesh.boneIndex[n * 4 + k] * 16;

                    for (int r = 0; r < 3; r++) {
                        p[r] += w * (palette[o + r] * v[i] + palette[o + 4 + r] * v[i + 1] + palette[o + 8 + r] * v[i + 2]
                                + palette[o + 12 + r]);
                    }
                }
                for (int r = 0; r < 3; r++) {
                    box[r] = Math.min(box[r], p[r]);
                    box[r + 3] = Math.max(box[r + 3], p[r]);
                }
            }
        }
        return box;
    }

    private static boolean same(Vertex a, Vertex b, float tolerance) {
        return Math.abs(a.x - b.x) < tolerance && Math.abs(a.y - b.y) < tolerance && Math.abs(a.z - b.z) < tolerance;
    }
}
