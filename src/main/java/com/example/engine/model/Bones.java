package com.example.engine.model;

import java.util.Locale;

import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;

public final class Bones {
    private Bones() {
    }

    public static String canonical(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        int colon = n.lastIndexOf(':');

        if (colon >= 0) {
            n = n.substring(colon + 1);
        }
        n = n.replace("mixamorig", "").replace("armature", "").replace("bip01", "").replace("def-", "")
                .replace("ß", "ss").replace("ü", "ue");

        String side = "";

        if (n.contains("left") || n.contains("links") || n.matches(".*[._\\s-]l$") || n.matches("^l[._\\s-].*")) {
            side = ".l";
        } else if (n.contains("right") || n.contains("rechts") || n.matches(".*[._\\s-]r$") || n.matches("^r[._\\s-].*")) {
            side = ".r";
        }

        n = n.replace("left", "").replace("right", "").replace("links", "").replace("rechts", "")
                .replaceAll("[._\\s-]l$", "").replaceAll("[._\\s-]r$", "").replaceAll("^[lr][._\\s-]", "")
                .replaceAll("[._\\s-]", "");

        String part = part(n);
        return part == null ? null : part + side;
    }

    private static String part(String n) {
        if (n.startsWith("hip") && !n.contains("upleg") || n.equals("pelvis") || n.equals("becken") || n.equals("root")) {
            return "hips";
        }
        if (n.contains("forearm") || n.contains("lowerarm") || n.contains("unterarm") || n.equals("elbow")) {
            return "forearm";
        }
        if (n.contains("upleg") || n.contains("thigh") || n.contains("upperleg") || n.contains("oberschenkel")) {
            return "thigh";
        }
        if (n.contains("toe") || n.contains("zeh")) {
            return "toe";
        }
        if (n.contains("foot") || n.contains("fuss") || n.contains("ankle")) {
            return "foot";
        }
        if (n.contains("shin") || n.contains("calf") || n.contains("lowerleg") || n.contains("unterschenkel")
                || n.contains("knee") || n.equals("leg")) {
            return "shin";
        }
        if (n.contains("hand") || n.contains("wrist")) {
            return "hand";
        }
        if (n.contains("shoulder") || n.contains("clavicle") || n.contains("schulter")) {
            return "shoulder";
        }
        if (n.contains("upperarm") || n.contains("oberarm") || n.equals("arm")) {
            return "upperarm";
        }
        if (n.contains("head") || n.contains("kopf")) {
            return "head";
        }
        if (n.contains("neck") || n.contains("hals")) {
            return "neck";
        }
        if (n.contains("chest") || n.contains("brust") || n.contains("spine") || n.contains("bauch")
                || n.contains("torso") || n.contains("wirbel")) {
            return "spine";
        }
        return null;
    }

    static int find(Model model, String part) {
        for (int i : model.order) {
            if (part.equals(canonical(model.nodes.get(i).name))) {
                return i;
            }
        }
        return -1;
    }

    static Rotation rotation(float[] m, int at) {
        float sx = length(m[at], m[at + 1], m[at + 2]);
        float sy = length(m[at + 4], m[at + 5], m[at + 6]);
        float sz = length(m[at + 8], m[at + 9], m[at + 10]);
        float r00 = m[at] / sx, r10 = m[at + 1] / sx, r20 = m[at + 2] / sx;
        float r01 = m[at + 4] / sy, r11 = m[at + 5] / sy, r21 = m[at + 6] / sy;
        float r02 = m[at + 8] / sz, r12 = m[at + 9] / sz, r22 = m[at + 10] / sz;
        float trace = r00 + r11 + r22;
        Rotation q = new Rotation();

        if (trace > 0) {
            float s = (float) Math.sqrt(trace + 1.0) * 2;
            q.set((r21 - r12) / s, (r02 - r20) / s, (r10 - r01) / s, 0.25f * s);
        } else if (r00 > r11 && r00 > r22) {
            float s = (float) Math.sqrt(1.0 + r00 - r11 - r22) * 2;
            q.set(0.25f * s, (r01 + r10) / s, (r02 + r20) / s, (r21 - r12) / s);
        } else if (r11 > r22) {
            float s = (float) Math.sqrt(1.0 + r11 - r00 - r22) * 2;
            q.set((r01 + r10) / s, 0.25f * s, (r12 + r21) / s, (r02 - r20) / s);
        } else {
            float s = (float) Math.sqrt(1.0 + r22 - r00 - r11) * 2;
            q.set((r02 + r20) / s, (r12 + r21) / s, 0.25f * s, (r10 - r01) / s);
        }
        return q.normalize();
    }

    static Vertex position(float[] m, int at) {
        return new Vertex(m[at + 12], m[at + 13], m[at + 14]);
    }

    static Rotation local(float[] pose, int joint) {
        int at = joint * 10 + 3;
        return new Rotation(pose[at], pose[at + 1], pose[at + 2], pose[at + 3]);
    }

    static void local(float[] pose, int joint, Rotation r) {
        int at = joint * 10 + 3;
        pose[at] = r.x;
        pose[at + 1] = r.y;
        pose[at + 2] = r.z;
        pose[at + 3] = r.w;
    }

    static Rotation scaled(Rotation r, float weight) {
        return Rotation.slerp(new Rotation(), r, Math.max(0.0f, Math.min(weight, 1.0f)));
    }

    private static float length(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return l < 1e-8f ? 1.0f : l;
    }
}
