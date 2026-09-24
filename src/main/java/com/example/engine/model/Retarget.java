package com.example.engine.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.example.engine.math.Matrix;
import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;

public final class Retarget {
    private static final float FRAMES_PER_SECOND = 30.0f;

    private Retarget() {
    }

    public static int copy(Model source, Model target) {
        return copy(source, target, Map.of());
    }

    public static int copy(Model source, Model target, Map<String, String> names) {
        int[] map = map(source, target, names);
        int copied = 0;

        for (Model.Motion motion : new ArrayList<>(source.motions.values())) {
            if (target.motions.containsKey(motion.name)) {
                continue;
            }
            target.motions.put(motion.name, bake(source, motion, target, map));
            copied++;
        }
        return copied;
    }

    public static int[] map(Model source, Model target, Map<String, String> names) {
        int[] map = new int[target.nodes.size()];
        java.util.Arrays.fill(map, -1);
        List<Integer> sourceSpine = new ArrayList<>();
        List<Integer> targetSpine = new ArrayList<>();

        for (int i : source.order) {
            if ("spine".equals(Bones.canonical(source.nodes.get(i).name))) {
                sourceSpine.add(i);
            }
        }

        for (int i : target.order) {
            String name = target.nodes.get(i).name;
            String given = names.get(name);

            if (given != null) {
                map[i] = source.node(given);
                continue;
            }

            String part = Bones.canonical(name);

            if (part == null) {
                continue;
            }
            if (part.equals("spine")) {
                targetSpine.add(i);
                continue;
            }
            map[i] = Bones.find(source, part);
        }

        for (int k = 0; k < targetSpine.size() && !sourceSpine.isEmpty(); k++) {
            int pick = targetSpine.size() == 1 ? sourceSpine.size() - 1
                    : Math.round(k * (sourceSpine.size() - 1) / (float) (targetSpine.size() - 1));
            map[targetSpine.get(k)] = sourceSpine.get(pick);
        }
        return map;
    }

    private static Model.Motion bake(Model source, Model.Motion motion, Model target, int[] map) {
        int sourceCount = source.nodes.size();
        int targetCount = target.nodes.size();
        float[] sourceRest = Actor.restWorld(source);
        float[] targetRest = Actor.restWorld(target);
        Rotation[] sourceRestRot = new Rotation[sourceCount];
        Rotation[] targetRestRot = new Rotation[targetCount];

        for (int j = 0; j < sourceCount; j++) {
            sourceRestRot[j] = Bones.rotation(sourceRest, j * 16);
        }
        for (int i = 0; i < targetCount; i++) {
            targetRestRot[i] = Bones.rotation(targetRest, i * 16);
        }

        int sourceHips = Bones.find(source, "hips");
        int targetHips = Bones.find(target, "hips");
        float ratio = 1.0f;

        if (sourceHips >= 0 && targetHips >= 0) {
            float s = sourceRest[sourceHips * 16 + 13];
            float t = targetRest[targetHips * 16 + 13];
            ratio = Math.abs(s) > 1e-4f ? t / s : 1.0f;
        }

        int frames = Math.max(2, (int) Math.ceil(motion.duration * FRAMES_PER_SECOND) + 1);
        float[] times = new float[frames];
        float[][] rotations = new float[targetCount][];
        float[] hips = new float[frames * 3];
        Pose pose = new Pose(source);
        float[] world = new float[sourceCount * 16];
        Rotation[] targetWorld = new Rotation[targetCount];

        for (int i = 0; i < targetCount; i++) {
            if (map[i] >= 0) {
                rotations[i] = new float[frames * 4];
            }
        }

        Matrix hipsParent = Matrix.identity();

        if (targetHips >= 0 && target.nodes.get(targetHips).parent >= 0) {
            Matrix parent = new Matrix();
            System.arraycopy(targetRest, target.nodes.get(targetHips).parent * 16, parent.m, 0, 16);
            hipsParent = Matrix.inverse(parent);
        }

        for (int f = 0; f < frames; f++) {
            float time = motion.duration * f / (frames - 1);
            times[f] = time;
            pose.rest(source);
            Motions.sample(motion, time, pose);
            Actor.compose(source, pose.joints, world);

            for (int i : target.order) {
                Model.Joint joint = target.nodes.get(i);
                Rotation parentWorld = joint.parent >= 0 ? targetWorld[joint.parent] : new Rotation();
                Rotation restLocal = new Rotation(joint.r[0], joint.r[1], joint.r[2], joint.r[3]);

                if (map[i] >= 0) {
                    Rotation delta = Bones.rotation(world, map[i] * 16).times(sourceRestRot[map[i]].inverse());
                    targetWorld[i] = delta.times(targetRestRot[i]).normalize();
                    Rotation local = parentWorld.inverse().times(targetWorld[i]).normalize();
                    System.arraycopy(new float[] { local.x, local.y, local.z, local.w }, 0, rotations[i], f * 4, 4);
                } else {
                    targetWorld[i] = parentWorld.times(restLocal).normalize();
                }
            }

            if (sourceHips >= 0 && targetHips >= 0) {
                Vertex moved = Bones.position(world, sourceHips * 16).subtract(Bones.position(sourceRest, sourceHips * 16));
                Vertex at = Bones.position(targetRest, targetHips * 16).add(moved.mul(ratio));
                Vertex local = Ik.apply(hipsParent, at);
                hips[f * 3] = local.x;
                hips[f * 3 + 1] = local.y;
                hips[f * 3 + 2] = local.z;
            }
        }

        Model.Motion baked = new Model.Motion(motion.name);
        baked.duration = motion.duration;

        for (int i = 0; i < targetCount; i++) {
            if (rotations[i] != null) {
                Model.Channel channel = new Model.Channel();
                channel.node = i;
                channel.path = Model.ROTATION;
                channel.interpolation = Model.LINEAR;
                channel.times = times;
                channel.values = rotations[i];
                baked.channels.add(channel);
            }
        }

        if (targetHips >= 0 && sourceHips >= 0) {
            Model.Channel channel = new Model.Channel();
            channel.node = targetHips;
            channel.path = Model.TRANSLATION;
            channel.interpolation = Model.LINEAR;
            channel.times = times;
            channel.values = hips;
            baked.channels.add(channel);
        }

        for (Model.Channel channel : motion.channels) {
            if (channel.path == Model.WEIGHTS && channel.node < target.morphNames.size()
                    && java.util.Arrays.equals(target.morphNames.get(channel.node), source.morphNames.get(channel.node))) {
                baked.channels.add(channel);
            }
        }
        return baked;
    }
}
