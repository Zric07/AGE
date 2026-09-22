package com.example;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.model.Actor;
import com.example.engine.model.Model;
import com.example.engine.render.Bitmap;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.world.Mob;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

import static com.example.Check.*;

public class ModelTest {
    public static void run() {
        figur();
        bewegung();
        ueberblenden();
        kiste();
        weltdatei();
        gegner();
        fehler();
    }

    static void figur() {
        Model model = Model.load("/models/figur.glb");

        check("glTF: GLB gelesen", model.parts() == 1 && model.joints() == 4, model.parts() + " / " + model.joints());
        check("glTF: Animationen gefunden", model.animations().equals(java.util.List.of("Winken", "Huepfen")),
              model.animations() + "");
        check("glTF: Laenge der Animation", near(model.duration("Winken"), 2.0f), model.duration("Winken") + "");
        check("glTF: Groesse aus der Form", near(model.size().y, 2.0f) && near(model.bottom().y, 0.0f),
              model.size() + "");
        check("glTF: zweimal laden teilt die Daten", Model.load("/models/figur.glb") == model, "");

        Material material = model.materials().get(0);
        check("glTF: Farbbild aus dem GLB", material.albedoMap != null && material.albedoMap.contains("#bild"),
              material.albedoMap + "");

        Bitmap orm = Bitmap.read(material.ormMap);
        check("glTF: Rauheit und Metall umgepackt", orm.channel(0, 0, 0) == 255
              && (orm.channel(0, 0, 1) == 60 || orm.channel(0, 0, 1) == 230), orm.channel(0, 0, 1) + "");

        Bitmap color = Bitmap.read(material.albedoMap);
        check("glTF: Bild oben bleibt oben", color.channel(0, color.height - 1, 2) > 200, color.channel(0, color.height - 1, 2) + "");

        Scene scene = new Scene();
        Actor actor = model.spawn(scene);
        Mesh mesh = actor.parts().get(0).mesh;

        check("glTF: Haut mit vier Gewichten", mesh.skinned() && mesh.boneWeight.length == mesh.verts.length / Mesh.STRIDE * 4, "");
        check("glTF: V-Koordinate gespiegelt", near(mesh.verts[7], 1.0f), mesh.verts[7] + "");

        float[] palette = actor.parts().get(0).skeleton.palette();
        check("glTF: Ruhehaltung ergibt Einheitsmatrizen", identity(palette, 0) && identity(palette, 2), "");
        check("glTF: Figur steht in der Szene", scene.nodes().size() == 1 && scene.animated().size() == 1, "");
    }

    static void bewegung() {
        Scene scene = new Scene();
        Actor actor = Model.load("/models/figur.glb").spawn(scene).position(5, 0, 0);

        actor.play("Winken", true, 0.0f);
        scene.animate(0.5f);

        Vertex head = actor.point("Kopf");
        check("Animation: Knochen dreht sich", near(head.x, 5.0f - 0.35f) && near(head.y, 0.7f + 0.606f),
              head + "");

        float[] palette = actor.parts().get(0).skeleton.palette();
        check("Animation: Haut folgt dem Knochen", !identity(palette, 2), "");

        long version = actor.parts().get(0).skeleton.version();
        scene.animate(0.1f);
        check("Animation: neue Haltung meldet sich", actor.parts().get(0).skeleton.version() > version, "");

        scene.animate(1.4f);
        check("Animation: Schleife beginnt von vorn", near(actor.time(), 0.0f, 0.02f), actor.time() + "");

        actor.play("Huepfen", false, 0.0f);
        scene.animate(0.3f);
        check("Animation: STEP springt", near(actor.point("Huefte").y, 0.3f), actor.point("Huefte") + "");
        scene.animate(1.0f);
        check("Animation: einmal endet", actor.finished() && near(actor.point("Huefte").y, 0.0f), "");

        actor.rotation(0, 90, 0).scale(2);
        scene.animate(0.0f);
        Matrix placed = actor.parts().get(0).model();
        check("Figur: Drehen und Groesse wirken", near(placed.m[12], 5.0f) && near(placed.m[5], 2.0f), placed.m[5] + "");

        Node lamp = scene.add(Mesh.cube(), Material.matt(1, 1, 1));
        actor.stop();
        actor.attach(lamp, "Kopf");
        scene.animate(0.0f);
        check("Figur: Ding haengt am Knochen", near(lamp.model().m[13], 2.8f), lamp.model().m[13] + "");

        actor.detach();
        check("Figur: entfernen raeumt auf", scene.nodes().size() == 1 && scene.animated().isEmpty(), scene.nodes().size() + "");
    }

    static void ueberblenden() {
        Scene scene = new Scene();
        Actor actor = Model.load("/models/figur.glb").spawn(scene);

        actor.play("Huepfen", true, 0.0f);
        scene.animate(0.3f);
        float high = actor.point("Huefte").y;

        actor.play("Winken", true, 0.4f);
        scene.animate(0.1f);
        float middle = actor.point("Huefte").y;

        scene.animate(0.35f);
        float done = actor.point("Huefte").y;

        check("Ueberblenden: beginnt oben", near(high, 0.3f), high + "");
        check("Ueberblenden: dazwischen", middle > 0.05f && middle < 0.29f, middle + "");
        check("Ueberblenden: endet in der neuen Animation", near(done, 0.0f), done + "");
    }

    static void kiste() {
        Model model = Model.load("/models/kiste.gltf");
        Scene scene = new Scene();
        Actor actor = model.spawn(scene).name("kiste");

        check("glTF: Text-Datei mit externer .bin", model.parts() == 4, model.parts() + "");
        check("glTF: Rest-Groesse", model.size().x > 1.0f, model.size() + "");

        Material wood = model.materials().get(0);
        check("glTF: Farbfaktor linear nach sRGB", near(wood.albedo.x, 0.7297f), wood.albedo.x + "");
        check("glTF: Leuchten", near(wood.emissive.x, 0.1f), wood.emissive + "");
        check("glTF: Metall 0, Rauheit 1", near(wood.metallic, 0.0f) && near(wood.roughness, 1.0f), "");

        Bitmap orm = Bitmap.read(wood.ormMap);
        check("glTF: AO aus eigenem Bild, Leerzeichen im Namen", orm.channel(1, 5, 0) == 90 && orm.channel(20, 5, 0) == 255,
              orm.channel(1, 5, 0) + "");
        check("glTF: Rauheit bleibt in Gruen", orm.channel(20, 5, 1) == 200 && orm.channel(20, 5, 2) == 0, "");

        Material leaf = model.materials().get(1);
        check("glTF: MASK wird Ausschneiden", near(leaf.cutout, 0.4f) && leaf.doubleSided, leaf.cutout + "");
        check("glTF: Bild als data-URI", Bitmap.read(leaf.albedoMap).width == 64, "");

        Node lid = scene.find("kiste/Deckel");
        Node handle = scene.find("kiste/Griff");
        check("glTF: Kindknoten sitzen richtig", near(lid.model().m[14], 0.0f) && near(lid.model().m[13], 0.4f),
              lid.model().m[13] + " / " + lid.model().m[14]);
        check("glTF: Matrix-Knoten zerlegt", near(handle.model().m[12], 0.6f) && near(handle.model().m[5], 1.5f),
              handle.model().m[5] + "");

        actor.play("Deckel", false, 0.0f);
        scene.animate(0.5f);
        float[] m = lid.model().m;
        check("Animation: CUBICSPLINE dreht halb", m[14] > -0.4f && m[13] > 0.45f, m[13] + " / " + m[14]);
        scene.animate(1.0f);
        check("Animation: Deckel steht offen", lid.model().m[13] > 0.6f, lid.model().m[13] + "");
    }

    static void weltdatei() {
        Scene scene = new Scene();
        World world = new World(scene);
        new WorldFile().load(world, "modelle");

        Actor actor = Actor.find(scene, "wache");
        check("Weltdatei: model legt eine Figur an", actor != null && near(actor.position.x, 3.0f), "");
        check("Weltdatei: scale und rotate auf die Figur", actor != null && near(actor.size.x, 1.5f)
              && near(actor.rotation.y, 180.0f), "");
        check("Weltdatei: play startet die Animation", actor != null && "Winken".equals(actor.playing()), "");
        check("Weltdatei: spot legt einen Lichtkegel an", scene.lights().size() == 2 && scene.lights().get(0).spot()
              && near(scene.lights().get(0).angle, 30.0f) && near(scene.lights().get(0).direction.y, -1.0f), "");
        check("Weltdatei: schattenlos wirkt", !scene.lights().get(1).shadows && scene.lights().get(0).shadows, "");
        check("Weltdatei: volumetric gelesen", near(scene.volumetric, 0.5f), scene.volumetric + "");
        check("Weltdatei: collider auto passt zur Figur", world.colliders().size() == 1
              && near(world.colliders().get(0).halfSize.y, 1.5f), world.colliders().size() + "");
    }

    static void gegner() {
        Scene scene = new Scene();
        World world = new World(scene);
        Actor actor = Model.load("/models/figur.glb").spawn(scene);
        Mob mob = world.spawn(new Mob(0, 0, 0).show(actor));

        mob.walkTowards(new Vertex(5, 0, 0), 0.1f);
        mob.update(world, 0.1f);
        scene.animate(0.0f);

        check("Gegner: Figur schaut in Laufrichtung", near(actor.rotation.y, 90.0f), actor.rotation.y + "");
        check("Gegner: Figur folgt dem Koerper", near(actor.position.x, mob.body.position.x), "");

        world.remove(mob);
        check("Gegner: entfernen nimmt die Figur mit", scene.nodes().isEmpty() && scene.animated().isEmpty(), "");
    }

    static void fehler() {
        boolean failed = false;

        try {
            Model.load("/models/gibtesnicht.glb");
        } catch (IllegalArgumentException expected) {
            failed = expected.getMessage().contains("gibtesnicht");
        }
        check("glTF: fehlende Datei meldet sich", failed, "");

        Scene scene = new Scene();
        Actor actor = Model.load("/models/figur.glb").spawn(scene);
        actor.play("Tanzen");
        check("Animation: unbekannter Name aendert nichts", actor.playing() == null, "");
    }

    private static boolean identity(float[] palette, int bone) {
        for (int i = 0; i < 16; i++) {
            float expected = i % 5 == 0 ? 1.0f : 0.0f;

            if (!near(palette[bone * 16 + i], expected, 0.001f)) {
                return false;
            }
        }
        return true;
    }
}
