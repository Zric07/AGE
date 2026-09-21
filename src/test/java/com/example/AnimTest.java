package com.example;

import com.example.engine.anim.Bone;
import com.example.engine.anim.BoneTrack;
import com.example.engine.anim.Clip;
import com.example.engine.anim.Skeleton;
import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.mesh.Rig;

import static com.example.Check.*;

public class AnimTest {
    public static void run() {
        skeleton();
        clip();
        skinning();
    }

    static void skeleton() {
        Skeleton skeleton = new Skeleton();

        Bone hip = skeleton.add("huefte", -1);
        Bone knee = skeleton.add("knie", 0);

        knee.position = new Vertex(0.0f, 1.0f, 0.0f);
        skeleton.bindPose();

        float[] palette = skeleton.palette();

        check("Skelett: zwei Knochen", skeleton.count() == 2, skeleton.count() + "");
        check("Skelett: Ruhelage ergibt Einheitsmatrizen",
              identity(palette, 0) && identity(palette, 1), "");

        Vertex kneeRest = position(skeleton.worldOf(1));
        check("Skelett: Kind steht ueber dem Vater", near(kneeRest.y, 1.0f), kneeRest.y + "");

        hip.rotation = new Vertex(0.0f, 0.0f, 90.0f);
        skeleton.pose();

        Vertex bent = position(skeleton.worldOf(1));

        check("Skelett: Drehung bewegt das Kind", Math.abs(bent.y) < 0.01f, bent.y + "");
        check("Skelett: Laenge bleibt gleich", near(length(bent), 1.0f), length(bent) + "");
        check("Skelett: Vater bleibt im Ursprung", near(length(position(skeleton.worldOf(0))), 0.0f), "");

        float[] bentPalette = skeleton.palette();
        check("Skelett: Palette ist jetzt keine Einheitsmatrix", !identity(bentPalette, 1), "");

        check("Skelett: Knochen wird am Namen gefunden", skeleton.find("knie") == knee, "");
        check("Skelett: unbekannter Name ergibt null", skeleton.find("kopf") == null, "");
    }

    static void clip() {
        Skeleton skeleton = new Skeleton();
        skeleton.add("huefte", -1);
        skeleton.bindPose();

        Clip walk = new Clip("gehen");
        walk.track("huefte").key(0.0f, 0, 0, 0).key(1.0f, 0, 90, 0).key(2.0f, 0, 0, 0);

        check("Bewegung: Laenge ist die letzte Zeit", near(walk.length(), 2.0f), walk.length() + "");

        walk.update(skeleton, 0.5f);
        check("Bewegung: Mitte wird weich geblendet",
              near(skeleton.get(0).rotation.y, 45.0f), skeleton.get(0).rotation.y + "");

        walk.update(skeleton, 0.5f);
        check("Bewegung: voller Ausschlag bei 1 s",
              near(skeleton.get(0).rotation.y, 90.0f), skeleton.get(0).rotation.y + "");

        walk.update(skeleton, 1.6f);
        check("Bewegung: Schleife faengt vorne an", walk.time() < 1.0f, walk.time() + "");

        walk.rewind();
        check("Bewegung: zurueckgespult", near(walk.time(), 0.0f), walk.time() + "");

        BoneTrack track = new BoneTrack("huefte").key(1.0f, 0, 10, 0).key(0.0f, 0, 0, 0);
        check("Spur: Schluesselbilder werden sortiert", near(track.at(0.0f).y, 0.0f), track.at(0.0f).y + "");
        check("Spur: vor dem Anfang bleibt der erste Wert", near(track.at(-5.0f).y, 0.0f), "");
        check("Spur: nach dem Ende bleibt der letzte Wert", near(track.at(9.0f).y, 10.0f), track.at(9.0f).y + "");

        Clip once = new Clip("sprung");
        once.loop = false;
        once.track("huefte").key(0.0f, 0, 0, 0).key(1.0f, 0, 30, 0);
        once.update(skeleton, 5.0f);
        check("Bewegung: ohne Schleife bleibt sie am Ende stehen", near(once.time(), 1.0f), once.time() + "");
    }

    static void skinning() {
        Mesh limb = Rig.limb(2.0f, 0.25f, 8, 4);

        check("Haut: Mesh ist gewichtet", limb.skinned(), "");

        int count = limb.verts.length / Mesh.STRIDE;

        check("Haut: ein Indexpaar je Ecke", limb.boneIndex.length == count * 2, limb.boneIndex.length + "");

        boolean sums = true;
        boolean bottom = true;
        boolean top = true;

        for (int i = 0; i < count; i++) {
            float a = limb.boneWeight[i * 2];
            float b = limb.boneWeight[i * 2 + 1];
            float y = limb.verts[i * Mesh.STRIDE + 1];

            sums &= Math.abs(a + b - 1.0f) < 0.001f;

            if (y < -0.9f) bottom &= a > 0.9f;
            if (y > 0.9f) top &= b > 0.9f;
        }

        check("Haut: Gewichte ergeben zusammen 1", sums, "");
        check("Haut: unten haelt der erste Knochen", bottom, "");
        check("Haut: oben haelt der zweite Knochen", top, "");

        Mesh plain = Mesh.cube();
        check("Haut: ein Wuerfel ist ungewichtet", !plain.skinned(), "");
    }

    static Vertex position(Matrix matrix) {
        return new Vertex(matrix.m[12], matrix.m[13], matrix.m[14]);
    }

    static float length(Vertex v) {
        return (float) Math.sqrt(v.x * v.x + v.y * v.y + v.z * v.z);
    }

    static boolean identity(float[] palette, int bone) {
        for (int i = 0; i < 16; i++) {
            float wanted = i % 5 == 0 ? 1.0f : 0.0f;

            if (Math.abs(palette[bone * 16 + i] - wanted) > 0.001f) {
                return false;
            }
        }
        return true;
    }
}
