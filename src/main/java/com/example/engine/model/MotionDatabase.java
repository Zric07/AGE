package com.example.engine.model;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Matrix;
import com.example.engine.math.Quat;

public final class MotionDatabase {
    public static final int RATE = 30;
    public static final int FEATURES = 27;
    static final int[] FUTURE = { 10, 20, 30 };
    static final int TRAJECTORY = 15;
    private static final int SMALL = 16;
    private static final int LARGE = 64;
    private static final int SMOOTH = 7;
    private static final int[][] GROUPS = { { 0, 6 }, { 6, 12 }, { 12, 15 }, { 15, 21 }, { 21, 27 } };

    public record Range(String clip, int start, int end, boolean loop) {
    }

    public static final class Builder {
        private final Model model;
        private final List<String> clips = new ArrayList<>();
        private final List<Boolean> loops = new ArrayList<>();
        private final float[] weights = { 0.75f, 1.0f, 1.0f, 1.0f, 1.5f };

        private Builder(Model model) {
            this.model = model;
        }

        public Builder add(String clip) {
            clips.add(clip);
            loops.add(false);
            return this;
        }

        public Builder loop(String clip) {
            clips.add(clip);
            loops.add(true);
            return this;
        }

        public Builder weights(float feet, float footSpeed, float hipSpeed, float path, float facing) {
            weights[0] = feet;
            weights[1] = footSpeed;
            weights[2] = hipSpeed;
            weights[3] = path;
            weights[4] = facing;
            return this;
        }

        public MotionDatabase build() {
            return new MotionDatabase(this);
        }
    }

    final Model model;
    final int joints;
    final int hips;
    final int leftFoot;
    final int rightFoot;
    final int frames;
    final float[] poses;
    final float[] velocities;
    final float[] roots;
    final float[] features;
    final boolean[] searchable;
    final int[] rangeOf;
    final float[] mean = new float[FEATURES];
    final float[] scale = new float[FEATURES];
    final float[] weights;
    private final List<Range> ranges = new ArrayList<>();
    private final float[] smallBoxes;
    private final float[] largeBoxes;

    private MotionDatabase(Builder builder) {
        model = builder.model;
        joints = model.nodes.size();
        weights = builder.weights.clone();
        hips = find(model, "hips");
        leftFoot = find(model, "foot.l");
        rightFoot = find(model, "foot.r");

        if (hips < 0 || leftFoot < 0 || rightFoot < 0) {
            throw new IllegalArgumentException("Bewegungsdatenbank braucht Becken und beide Fuesse in " + model.source);
        }

        int total = 0;
        List<float[]> clipPoses = new ArrayList<>();
        List<float[]> clipRoots = new ArrayList<>();
        List<float[]> clipWorlds = new ArrayList<>();

        for (int c = 0; c < builder.clips.size(); c++) {
            String name = builder.clips.get(c);
            Model.Motion motion = model.motions.get(name);

            if (motion == null) {
                throw new IllegalArgumentException("Animation '" + name + "' gibt es nicht in " + model.source + " - vorhanden: "
                        + model.animations());
            }

            boolean loop = builder.loops.get(c);
            int count = loop ? Math.max(2, Math.round(motion.duration * RATE)) * 3 : Math.round(motion.duration * RATE) + 1;
            float[] local = new float[count * joints * 10];
            float[] world = new float[count * joints * 16];
            sampleClip(motion, loop, count, local, world);
            clipPoses.add(local);
            clipWorlds.add(world);
            clipRoots.add(roots(world, count));
            ranges.add(new Range(name, total, total + count, loop));
            total += count;
        }

        frames = total;
        poses = new float[frames * joints * 10];
        velocities = new float[frames * 3];
        roots = new float[frames * 3];
        features = new float[frames * FEATURES];
        searchable = new boolean[frames];
        rangeOf = new int[frames];

        for (int c = 0; c < ranges.size(); c++) {
            Range range = ranges.get(c);
            int count = range.end - range.start;
            float[] local = clipPoses.get(c);
            float[] world = clipWorlds.get(c);
            float[] root = clipRoots.get(c);
            int cycle = range.loop ? count / 3 : count;

            for (int f = 0; f < count; f++) {
                int at = range.start + f;
                rangeOf[at] = c;
                searchable[at] = range.loop ? f < cycle * 2 : f < count - TRAJECTORY;
                System.arraycopy(root, f * 3, roots, at * 3, 3);
                normalize(local, world, root, f, at);
                rootVelocity(root, count, f, at);
                describe(world, root, count, f, at);
            }
        }

        normalizeFeatures();
        smallBoxes = boxes(SMALL);
        largeBoxes = boxes(LARGE);
    }

    public static Builder of(Model model) {
        return new Builder(model);
    }

    public int frames() {
        return frames;
    }

    public List<Range> ranges() {
        return ranges;
    }

    public Range rangeAt(int frame) {
        return ranges.get(rangeOf[Math.max(0, Math.min(frame, frames - 1))]);
    }

    public float[] feature(int frame) {
        float[] out = new float[FEATURES];
        System.arraycopy(features, frame * FEATURES, out, 0, FEATURES);
        return out;
    }

    public float cost(float[] query, int frame) {
        float sum = 0.0f;
        int o = frame * FEATURES;

        for (int i = 0; i < FEATURES; i++) {
            float d = query[i] - features[o + i];
            sum += d * d;
        }
        return sum;
    }

    public int search(float[] query, float[] best) {
        int found = -1;
        float limit = best[0];

        for (int large = 0; large * LARGE < frames; large++) {
            if (boxCost(largeBoxes, large, query, limit) >= limit) {
                continue;
            }

            int smallStart = large * (LARGE / SMALL);
            int smallEnd = Math.min(smallStart + LARGE / SMALL, (frames + SMALL - 1) / SMALL);

            for (int small = smallStart; small < smallEnd; small++) {
                if (boxCost(smallBoxes, small, query, limit) >= limit) {
                    continue;
                }

                int end = Math.min((small + 1) * SMALL, frames);

                for (int f = small * SMALL; f < end; f++) {
                    if (!searchable[f]) {
                        continue;
                    }

                    float sum = 0.0f;
                    int o = f * FEATURES;

                    for (int i = 0; i < FEATURES && sum < limit; i++) {
                        float d = query[i] - features[o + i];
                        sum += d * d;
                    }
                    if (sum < limit) {
                        limit = sum;
                        found = f;
                    }
                }
            }
        }

        best[0] = limit;
        return found;
    }

    public int searchSlow(float[] query, float[] best) {
        int found = -1;

        for (int f = 0; f < frames; f++) {
            if (searchable[f]) {
                float sum = cost(query, f);

                if (sum < best[0]) {
                    best[0] = sum;
                    found = f;
                }
            }
        }
        return found;
    }

    void query(float[] trajectory, int frame, float[] out) {
        System.arraycopy(features, frame * FEATURES, out, 0, FEATURES);

        for (int i = 0; i < 12; i++) {
            int k = 15 + i;
            out[k] = (trajectory[i] - mean[k]) / scale[k] * weight(k);
        }
    }

    private float weight(int feature) {
        for (int g = 0; g < GROUPS.length; g++) {
            if (feature >= GROUPS[g][0] && feature < GROUPS[g][1]) {
                return weights[g];
            }
        }
        return 1.0f;
    }

    private void sampleClip(Model.Motion motion, boolean loop, int count, float[] local, float[] world) {
        Pose pose = new Pose(model);
        Model.Channel travel = Motions.channel(motion, hips, Model.TRANSLATION);
        float[] start = new float[3];
        float[] end = new float[3];

        if (travel != null) {
            Actor.value(travel, 3, 0.0f, start, 0);
            Actor.value(travel, 3, motion.duration, end, 0);
        }

        float cycle = loop ? motion.duration : Float.MAX_VALUE;
        float[] frame = new float[joints * 16];

        for (int f = 0; f < count; f++) {
            float time = f / (float) RATE;
            int round = loop ? (int) Math.floor(time / cycle) : 0;
            float inside = loop ? time - round * cycle : Math.min(time, motion.duration);

            pose.rest(model);
            Motions.sample(motion, inside, pose);

            if (round > 0) {
                for (int k = 0; k < 3; k += 2) {
                    pose.joints[hips * 10 + k] += round * (end[k] - start[k]);
                }
            }

            System.arraycopy(pose.joints, 0, local, f * joints * 10, joints * 10);
            Actor.compose(model, pose.joints, frame);
            System.arraycopy(frame, 0, world, f * joints * 16, joints * 16);
        }
    }

    private float[] roots(float[] world, int count) {
        float[] rest = Actor.restWorld(model);
        float[] restInverse = Matrix.inverse(wrapMatrix(matrix(rest, hips * 16))).m;
        float[] raw = new float[count * 4];
        float[] relative = new float[16];

        for (int f = 0; f < count; f++) {
            int o = (f * joints + hips) * 16;
            Quat.multiply(world, o, restInverse, 0, relative, 0);
            float fx = relative[8];
            float fz = relative[10];
            float length = (float) Math.sqrt(fx * fx + fz * fz);

            raw[f * 4] = world[o + 12];
            raw[f * 4 + 1] = world[o + 14];
            raw[f * 4 + 2] = length > 1e-5f ? fx / length : 0.0f;
            raw[f * 4 + 3] = length > 1e-5f ? fz / length : 1.0f;
        }

        float[] out = new float[count * 3];

        for (int f = 0; f < count; f++) {
            float x = 0, z = 0, dx = 0, dz = 0, total = 0;

            for (int k = -SMOOTH; k <= SMOOTH; k++) {
                int g = Math.max(0, Math.min(count - 1, f + k));
                float w = (float) Math.exp(-(k * k) / (2.0 * (SMOOTH / 2.0) * (SMOOTH / 2.0)));
                x += raw[g * 4] * w;
                z += raw[g * 4 + 1] * w;
                dx += raw[g * 4 + 2] * w;
                dz += raw[g * 4 + 3] * w;
                total += w;
            }

            out[f * 3] = x / total;
            out[f * 3 + 1] = z / total;
            out[f * 3 + 2] = (float) Math.atan2(dx, dz);
        }
        return out;
    }

    private void normalize(float[] local, float[] world, float[] root, int f, int at) {
        System.arraycopy(local, f * joints * 10, poses, at * joints * 10, joints * 10);

        int parent = model.nodes.get(hips).parent;
        float[] parentWorld = parent < 0 ? Matrix.identity().m : matrix(world, (f * joints + parent) * 16);
        float yaw = root[f * 3 + 2];
        float c = (float) Math.cos(-yaw);
        float s = (float) Math.sin(-yaw);
        float[] toCharacter = Matrix.identity().m;
        toCharacter[0] = c;
        toCharacter[8] = s;
        toCharacter[2] = -s;
        toCharacter[10] = c;
        toCharacter[12] = -(c * root[f * 3] + s * root[f * 3 + 1]);
        toCharacter[14] = -(-s * root[f * 3] + c * root[f * 3 + 1]);

        float[] hipsWorld = matrix(world, (f * joints + hips) * 16);
        float[] moved = new float[16];
        float[] local16 = new float[16];
        Quat.multiply(toCharacter, 0, hipsWorld, 0, moved, 0);
        Quat.multiply(Matrix.inverse(wrapMatrix(matrix(parentWorld, 0))).m, 0, moved, 0, local16, 0);

        Model.Joint split = new Model.Joint();
        Gltf.split(local16, split);
        int o = (at * joints + hips) * 10;
        System.arraycopy(split.t, 0, poses, o, 3);
        System.arraycopy(split.r, 0, poses, o + 3, 4);
    }

    private void rootVelocity(float[] root, int count, int f, int at) {
        int a = Math.min(f, count - 2);
        float dx = root[(a + 1) * 3] - root[a * 3];
        float dz = root[(a + 1) * 3 + 1] - root[a * 3 + 1];
        float yaw = root[f * 3 + 2];
        float c = (float) Math.cos(yaw);
        float s = (float) Math.sin(yaw);

        velocities[at * 3] = (c * dx - s * dz) * RATE;
        velocities[at * 3 + 1] = (s * dx + c * dz) * RATE;
        velocities[at * 3 + 2] = wrap(root[(a + 1) * 3 + 2] - root[a * 3 + 2]) * RATE;
    }

    private void describe(float[] world, float[] root, int count, int f, int at) {
        int o = at * FEATURES;
        float yaw = root[f * 3 + 2];
        float rx = root[f * 3];
        float rz = root[f * 3 + 1];
        int before = Math.max(f - 1, 0);
        int after = Math.min(f + 1, count - 1);
        float span = Math.max(after - before, 1) / (float) RATE;
        int[] tracked = { leftFoot, rightFoot };

        for (int k = 0; k < 2; k++) {
            int j = tracked[k];
            int p = (f * joints + j) * 16;
            local(yaw, world[p + 12] - rx, world[p + 13], world[p + 14] - rz, features, o + k * 3);
            int pa = (after * joints + j) * 16;
            int pb = (before * joints + j) * 16;
            local(yaw, (world[pa + 12] - world[pb + 12]) / span, (world[pa + 13] - world[pb + 13]) / span,
                    (world[pa + 14] - world[pb + 14]) / span, features, o + 6 + k * 3);
        }

        int ha = (after * joints + hips) * 16;
        int hb = (before * joints + hips) * 16;
        local(yaw, (world[ha + 12] - world[hb + 12]) / span, (world[ha + 13] - world[hb + 13]) / span,
                (world[ha + 14] - world[hb + 14]) / span, features, o + 12);

        float[] flat = new float[3];

        for (int k = 0; k < FUTURE.length; k++) {
            int g = Math.min(f + FUTURE[k], count - 1);
            local(yaw, root[g * 3] - rx, 0.0f, root[g * 3 + 1] - rz, flat, 0);
            features[o + 15 + k * 2] = flat[0];
            features[o + 16 + k * 2] = flat[2];
            float turn = root[g * 3 + 2] - yaw;
            features[o + 21 + k * 2] = (float) Math.sin(turn);
            features[o + 22 + k * 2] = (float) Math.cos(turn);
        }
    }

    private void normalizeFeatures() {
        for (int i = 0; i < FEATURES; i++) {
            double sum = 0.0;

            for (int f = 0; f < frames; f++) {
                sum += features[f * FEATURES + i];
            }
            mean[i] = (float) (sum / Math.max(frames, 1));
        }

        for (int[] group : GROUPS) {
            double spread = 0.0;

            for (int i = group[0]; i < group[1]; i++) {
                double sum = 0.0;

                for (int f = 0; f < frames; f++) {
                    double d = features[f * FEATURES + i] - mean[i];
                    sum += d * d;
                }
                spread += Math.sqrt(sum / Math.max(frames, 1));
            }

            float value = (float) Math.max(spread / (group[1] - group[0]), 1e-4);

            for (int i = group[0]; i < group[1]; i++) {
                scale[i] = value;
            }
        }

        for (int f = 0; f < frames; f++) {
            for (int i = 0; i < FEATURES; i++) {
                int k = f * FEATURES + i;
                features[k] = (features[k] - mean[i]) / scale[i] * weight(i);
            }
        }
    }

    private float[] boxes(int size) {
        int count = (frames + size - 1) / size;
        float[] out = new float[count * FEATURES * 2];

        for (int b = 0; b < count; b++) {
            int o = b * FEATURES * 2;

            for (int i = 0; i < FEATURES; i++) {
                out[o + i] = Float.MAX_VALUE;
                out[o + FEATURES + i] = -Float.MAX_VALUE;
            }
            for (int f = b * size; f < Math.min((b + 1) * size, frames); f++) {
                for (int i = 0; i < FEATURES; i++) {
                    float v = features[f * FEATURES + i];
                    out[o + i] = Math.min(out[o + i], v);
                    out[o + FEATURES + i] = Math.max(out[o + FEATURES + i], v);
                }
            }
        }
        return out;
    }

    private static float boxCost(float[] boxes, int box, float[] query, float limit) {
        int o = box * FEATURES * 2;
        float sum = 0.0f;

        for (int i = 0; i < FEATURES && sum < limit; i++) {
            float q = query[i];
            float low = boxes[o + i];
            float high = boxes[o + FEATURES + i];
            float d = q < low ? low - q : q > high ? q - high : 0.0f;
            sum += d * d;
        }
        return sum;
    }

    private static void local(float yaw, float x, float y, float z, float[] out, int at) {
        float c = (float) Math.cos(yaw);
        float s = (float) Math.sin(yaw);
        out[at] = c * x - s * z;
        out[at + 1] = y;
        out[at + 2] = s * x + c * z;
    }

    static float wrap(float angle) {
        double a = angle;

        while (a > Math.PI) {
            a -= Math.PI * 2;
        }
        while (a < -Math.PI) {
            a += Math.PI * 2;
        }
        return (float) a;
    }

    private static float[] matrix(float[] source, int at) {
        float[] out = new float[16];
        System.arraycopy(source, at, out, 0, 16);
        return out;
    }

    private static Matrix wrapMatrix(float[] m) {
        Matrix matrix = new Matrix();
        matrix.m = m;
        return matrix;
    }

    private static int find(Model model, String part) {
        for (int i = 0; i < model.nodes.size(); i++) {
            if (part.equals(Bones.canonical(model.nodes.get(i).name))) {
                return i;
            }
        }
        return -1;
    }
}
