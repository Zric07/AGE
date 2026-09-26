package com.example.engine.model;

import com.example.engine.math.Quat;

public final class Pose {
    final float[] joints;
    final float[][] morphs;
    float rootX;
    float rootY;
    float rootZ;
    float rootTurn;

    Pose(Model model) {
        joints = new float[model.nodes.size() * 10];
        morphs = new float[model.morphNames.size()][];

        for (int g = 0; g < morphs.length; g++) {
            morphs[g] = new float[model.morphNames.get(g).length];
        }
    }

    void rest(Model model) {
        for (int i = 0; i < model.nodes.size(); i++) {
            Model.Joint joint = model.nodes.get(i);
            System.arraycopy(joint.t, 0, joints, i * 10, 3);
            System.arraycopy(joint.r, 0, joints, i * 10 + 3, 4);
            System.arraycopy(joint.s, 0, joints, i * 10 + 7, 3);
        }
        for (int g = 0; g < morphs.length; g++) {
            System.arraycopy(model.morphDefaults.get(g), 0, morphs[g], 0, morphs[g].length);
        }
        rootX = 0.0f;
        rootY = 0.0f;
        rootZ = 0.0f;
        rootTurn = 0.0f;
    }

    void copy(Pose from) {
        System.arraycopy(from.joints, 0, joints, 0, joints.length);

        for (int g = 0; g < morphs.length; g++) {
            System.arraycopy(from.morphs[g], 0, morphs[g], 0, morphs[g].length);
        }
        rootX = from.rootX;
        rootY = from.rootY;
        rootZ = from.rootZ;
        rootTurn = from.rootTurn;
    }

    static void mix(Pose a, Pose b, float t, Pose out, boolean[] mask) {
        for (int i = 0; i < a.joints.length; i += 10) {
            float w = mask == null || mask[i / 10] ? t : 0.0f;

            if (w <= 0.0f) {
                if (out != a) {
                    System.arraycopy(a.joints, i, out.joints, i, 10);
                }
                continue;
            }
            for (int k = 0; k < 3; k++) {
                out.joints[i + k] = a.joints[i + k] + (b.joints[i + k] - a.joints[i + k]) * w;
                out.joints[i + 7 + k] = a.joints[i + 7 + k] + (b.joints[i + 7 + k] - a.joints[i + 7 + k]) * w;
            }
            Quat.slerp(a.joints, i + 3, b.joints, i + 3, w, out.joints, i + 3);
        }
        for (int g = 0; g < a.morphs.length; g++) {
            for (int m = 0; m < a.morphs[g].length; m++) {
                out.morphs[g][m] = a.morphs[g][m] + (b.morphs[g][m] - a.morphs[g][m]) * t;
            }
        }
        out.rootX = a.rootX + (b.rootX - a.rootX) * t;
        out.rootY = a.rootY + (b.rootY - a.rootY) * t;
        out.rootZ = a.rootZ + (b.rootZ - a.rootZ) * t;
        out.rootTurn = a.rootTurn + (b.rootTurn - a.rootTurn) * t;
    }

    static void add(Pose base, Pose delta, Pose reference, float weight, boolean[] mask) {
        float[] q = new float[4];
        float[] r = new float[4];
        float[] identity = { 0, 0, 0, 1 };

        for (int i = 0; i < base.joints.length; i += 10) {
            if (mask != null && !mask[i / 10]) {
                continue;
            }
            for (int k = 0; k < 3; k++) {
                base.joints[i + k] += (delta.joints[i + k] - reference.joints[i + k]) * weight;
            }
            float[] inverse = { -reference.joints[i + 3], -reference.joints[i + 4], -reference.joints[i + 5],
                reference.joints[i + 6] };
            times(inverse, 0, delta.joints, i + 3, q);
            Quat.slerp(identity, 0, q, 0, weight, r, 0);
            times(base.joints, i + 3, r, 0, q);
            System.arraycopy(q, 0, base.joints, i + 3, 4);
        }
        for (int g = 0; g < base.morphs.length; g++) {
            for (int m = 0; m < base.morphs[g].length; m++) {
                base.morphs[g][m] += (delta.morphs[g][m] - reference.morphs[g][m]) * weight;
            }
        }
    }

    static void times(float[] a, int ai, float[] b, int bi, float[] out) {
        float ax = a[ai], ay = a[ai + 1], az = a[ai + 2], aw = a[ai + 3];
        float bx = b[bi], by = b[bi + 1], bz = b[bi + 2], bw = b[bi + 3];
        out[0] = aw * bx + ax * bw + ay * bz - az * by;
        out[1] = aw * by - ax * bz + ay * bw + az * bx;
        out[2] = aw * bz + ax * by - ay * bx + az * bw;
        out[3] = aw * bw - ax * bx - ay * by - az * bz;
    }

    public float[] joint(int index) {
        float[] out = new float[10];
        System.arraycopy(joints, index * 10, out, 0, 10);
        return out;
    }
}
