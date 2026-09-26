package com.example.engine.model;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Matrix;
import com.example.engine.math.Quat;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Animated;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.scene.Skin;

public class Actor implements Animated {
    private static final class Palette implements Skin {
        final Model.SkinData data;
        final float[] palette;
        long version;

        Palette(Model.SkinData data) {
            this.data = data;
            this.palette = new float[data.joints.length * 16];
        }

        @Override
        public float[] palette() {
            return palette;
        }

        @Override
        public int bones() {
            return data.joints.length;
        }

        @Override
        public long version() {
            return version;
        }
    }

    private static final class Playing {
        Model.Motion motion;
        float time;
        boolean loop;

        boolean finished() {
            return !loop && time >= motion.duration;
        }
    }

    private static final class Attachment {
        Node node;
        int joint;
    }

    public final Model model;
    public final Vertex position = new Vertex();
    public final Vertex rotation = new Vertex();
    public final Vertex size = new Vertex(1, 1, 1);
    public float speed = 1.0f;

    private final Scene scene;
    private final List<Node> nodes = new ArrayList<>();
    private final List<Palette> poses = new ArrayList<>();
    private final List<Attachment> attachments = new ArrayList<>();
    private final float[] local;
    private final float[] world;
    private final Pose pose;
    private final Pose blendPose;
    private final float[][] morphs;
    private Animator animator;
    private Ik ik;
    private Face face;
    private float lastDt;
    private boolean moveSelf = true;
    private final Vertex motion = new Vertex();
    private float turned;
    private final float[] placed = new float[9];

    private String name = "";
    private Playing current;
    private Playing previous;
    private float fade;
    private float fadeTime;
    private boolean dirty = true;
    private boolean attached = true;
    private float[] driven;

    Actor(Model model, Scene scene) {
        this.model = model;
        this.scene = scene;

        int count = model.nodes.size();
        pose = new Pose(model);
        blendPose = new Pose(model);
        local = pose.joints;
        world = new float[count * 16];
        morphs = new float[model.morphNames.size()][];

        for (int g = 0; g < morphs.length; g++) {
            morphs[g] = model.morphDefaults.get(g).clone();
        }

        for (Model.SkinData data : model.skins) {
            poses.add(new Palette(data));
        }

        for (Model.Part part : model.parts) {
            Node node = scene.add(part.mesh, part.material);

            if (part.skin >= 0) {
                node.skeleton = poses.get(part.skin);
            }
            if (part.morphs >= 0) {
                node.morphWeights = morphs[part.morphs];

                if (part.mesh.morphNames == null) {
                    part.mesh.morphNames = model.morphNames.get(part.morphs);
                }
            }
            nodes.add(node);
        }

        scene.animated().add(this);
        refresh();
    }

    public static Actor find(Scene scene, String name) {
        return scene.findAnimated(name) instanceof Actor actor ? actor : null;
    }

    @Override
    public String name() {
        return name;
    }

    public Actor name(String name) {
        this.name = name;

        for (int i = 0; i < nodes.size(); i++) {
            nodes.get(i).name(name + "/" + model.nodes.get(model.parts.get(i).node).name);
        }
        return this;
    }

    public Actor position(float x, float y, float z) {
        position.x = x;
        position.y = y;
        position.z = z;
        return this;
    }

    public Actor rotation(float x, float y, float z) {
        rotation.x = x;
        rotation.y = y;
        rotation.z = z;
        return this;
    }

    public Actor scale(float s) {
        size.x = s;
        size.y = s;
        size.z = s;
        return this;
    }

    public Actor scale(float x, float y, float z) {
        size.x = x;
        size.y = y;
        size.z = z;
        return this;
    }

    public Actor play(String animation) {
        return play(animation, true, 0.2f);
    }

    public Actor play(String animation, boolean loop) {
        return play(animation, loop, 0.2f);
    }

    public Actor play(String animation, boolean loop, float fadeSeconds) {
        Model.Motion motion = model.motions.get(animation);

        if (motion == null) {
            System.err.println("Animation '" + animation + "' gibt es nicht in " + model.source
                    + " - vorhanden: " + model.animations());
            return this;
        }
        if (current != null && current.motion == motion && current.loop == loop && !current.finished()) {
            return this;
        }

        previous = current != null && fadeSeconds > 0.0f ? current : null;
        fadeTime = fadeSeconds;
        fade = 0.0f;

        current = new Playing();
        current.motion = motion;
        current.loop = loop;
        dirty = true;
        return this;
    }

    public Actor stop() {
        current = null;
        previous = null;
        dirty = true;
        return this;
    }

    public String playing() {
        if (current == null && animator != null) {
            return animator.state();
        }
        return current == null ? null : current.motion.name;
    }

    public boolean finished() {
        return current == null || current.finished();
    }

    public float time() {
        return current == null ? 0.0f : current.time;
    }

    public List<Node> parts() {
        return nodes;
    }

    public Animator animator(boolean fresh) {
        if (fresh) {
            animator = null;
        }
        return animator();
    }

    public Animator animator() {
        if (animator == null) {
            animator = new Animator(model);
            animator.owner = this;
            current = null;
            previous = null;
        }
        return animator;
    }

    public Face face() {
        if (face == null) {
            face = new Face(this);
        }
        return face;
    }

    public Actor lookAt(Vertex target) {
        rig().lookTarget = target == null ? null : target.copy();
        dirty = true;
        return this;
    }

    public Actor lookAt(Vertex target, float weight) {
        lookAt(target);
        rig().lookWanted = Math.max(0.0f, Math.min(weight, 1.0f));
        return this;
    }

    public Actor lookLimit(float degrees) {
        rig().lookLimit = degrees;
        return this;
    }

    public Actor feet(Ground ground) {
        rig().ground = ground;
        dirty = true;
        return this;
    }

    public Actor feet(float weight) {
        rig().footWeight = Math.max(0.0f, Math.min(weight, 1.0f));
        return this;
    }

    public boolean hasFeet() {
        Ik rig = rig();
        return rig.left != null && rig.right != null;
    }

    private Ik rig() {
        if (ik == null) {
            ik = new Ik(model);
        }
        return ik;
    }

    public Actor rootMotion(boolean on) {
        animator().rootMotion(on);
        return this;
    }

    public Actor rootMotion(boolean on, boolean moveSelf) {
        rootMotion(on);
        this.moveSelf = moveSelf;
        return this;
    }

    public boolean rootMotion() {
        return animator != null && animator.rootMotion();
    }

    public Vertex takeMotion() {
        Vertex out = motion.copy();
        motion.set(0, 0, 0);
        return out;
    }

    public float takeTurn() {
        float out = turned;
        turned = 0.0f;
        return out;
    }

    private void takeRoot(Vertex delta, float turn) {
        if (delta.x != 0.0f || delta.y != 0.0f || delta.z != 0.0f) {
            float[] m = Matrix.rotate(rotation).m;
            Vertex world = new Vertex((m[0] * delta.x + m[4] * delta.y + m[8] * delta.z) * size.x,
                    (m[1] * delta.x + m[5] * delta.y + m[9] * delta.z) * size.y,
                    (m[2] * delta.x + m[6] * delta.y + m[10] * delta.z) * size.z);

            if (moveSelf) {
                position.set(position.x + world.x, position.y + world.y, position.z + world.z);
            } else {
                motion.set(motion.x + world.x, motion.y + world.y, motion.z + world.z);
            }
        }
        if (turn != 0.0f) {
            if (moveSelf) {
                rotation.set(rotation.x, rotation.y + (float) Math.toDegrees(turn), rotation.z);
            } else {
                turned += (float) Math.toDegrees(turn);
            }
        }
    }

    public float morph(String shape) {
        for (int g = 0; g < morphs.length; g++) {
            String[] names = model.morphNames.get(g);

            for (int i = 0; i < names.length; i++) {
                if (names[i].equalsIgnoreCase(shape)) {
                    return morphs[g][i];
                }
            }
        }
        return 0.0f;
    }

    public int joints() {
        return model.nodes.size();
    }

    public String jointName(int joint) {
        return model.nodes.get(joint).name;
    }

    public boolean bone(int joint) {
        for (Model.SkinData data : model.skins) {
            for (int j : data.joints) {
                if (j == joint) {
                    return true;
                }
            }
        }
        return false;
    }

    public int jointParent(int joint) {
        return model.nodes.get(joint).parent;
    }

    public Matrix jointWorld(int joint) {
        refresh();
        return root().multiply(matrix(joint));
    }

    public Actor drive(float[] worlds) {
        driven = worlds;
        dirty = true;
        refresh();
        return this;
    }

    public boolean driven() {
        return driven != null;
    }

    public Vertex point(String joint) {
        int index = model.node(joint);

        if (index < 0) {
            return new Vertex(position.x, position.y, position.z);
        }

        refresh();
        float[] m = root().multiply(matrix(index)).m;
        return new Vertex(m[12], m[13], m[14]);
    }

    public Actor attach(Node node, String joint) {
        int index = model.node(joint);

        if (index < 0) {
            System.err.println("Knochen '" + joint + "' gibt es nicht in " + model.source);
            return this;
        }

        Attachment attachment = new Attachment();
        attachment.node = node;
        attachment.joint = index;
        attachments.add(attachment);
        dirty = true;
        return this;
    }

    public Actor release(Node node) {
        attachments.removeIf(attachment -> attachment.node == node);
        node.parent(null);
        return this;
    }

    public Vertex size() {
        Vertex extent = model.size();
        return new Vertex(extent.x * Math.abs(size.x), extent.y * Math.abs(size.y), extent.z * Math.abs(size.z));
    }

    @Override
    public void update(float dt) {
        if (!attached) {
            return;
        }

        lastDt = dt;

        if (driven != null) {
            refresh();
            return;
        }

        if (animator != null) {
            animator.update(dt * speed, pose);
            takeRoot(animator.rootDelta(), animator.rootTurn());
            dirty = true;
            refresh();
            return;
        }

        if (ik != null || face != null) {
            dirty = true;
        }

        if (current != null) {
            advance(current, dt);
            dirty = true;
        }
        if (previous != null) {
            advance(previous, dt);
            fade += dt;

            if (fade >= fadeTime) {
                previous = null;
            }
            dirty = true;
        }

        refresh();
    }

    public Actor freeze() {
        refresh();
        scene.animated().remove(this);
        return this;
    }

    @Override
    public boolean parallel() {
        return ik == null;
    }

    @Override
    public void detach() {
        if (!attached) {
            return;
        }

        attached = false;

        for (Node node : nodes) {
            scene.remove(node);
        }
        for (Attachment attachment : attachments) {
            attachment.node.parent(null);
        }
        scene.animated().remove(this);
    }

    private void advance(Playing playing, float dt) {
        playing.time += dt * speed;

        float duration = playing.motion.duration;

        if (duration <= 0.0f) {
            playing.time = 0.0f;
        } else if (playing.loop) {
            playing.time %= duration;

            if (playing.time < 0.0f) {
                playing.time += duration;
            }
        } else {
            playing.time = Math.min(Math.max(playing.time, 0.0f), duration);
        }
    }

    private void refresh() {
        boolean moved = placedChanged();

        if (!dirty && !moved) {
            return;
        }

        if (dirty) {
            if (animator == null) {
                pose.rest(model);

                if (current != null) {
                    Motions.sample(current.motion, current.time, pose);
                }
                if (previous != null && fadeTime > 0.0f) {
                    blendPose.rest(model);
                    Motions.sample(previous.motion, previous.time, blendPose);
                    Pose.mix(blendPose, pose, smooth(fade / fadeTime), pose, null);
                }
            }

            compose(model, local, world);

            if (ik != null && driven == null) {
                ik.apply(this, local, world, root(), lastDt);
            }

            for (int g = 0; g < morphs.length; g++) {
                System.arraycopy(pose.morphs[g], 0, morphs[g], 0, morphs[g].length);
            }
            if (face != null) {
                face.apply(lastDt, morphs);
            }

            if (driven != null) {
                float[] back = Matrix.inverse(root()).m;

                for (int i = 0; i < model.nodes.size(); i++) {
                    Quat.multiply(back, 0, driven, i * 16, world, i * 16);
                }
            }

            for (Palette pose : poses) {
                for (int j = 0; j < pose.data.joints.length; j++) {
                    Quat.multiply(world, pose.data.joints[j] * 16, pose.data.inverseBind, j * 16, pose.palette, j * 16);
                }
                pose.version++;
            }
        }

        Matrix root = root();

        for (int i = 0; i < nodes.size(); i++) {
            Model.Part part = model.parts.get(i);
            nodes.get(i).parent(part.skin >= 0 ? root : root.multiply(matrix(part.node)));
        }
        for (Attachment attachment : attachments) {
            attachment.node.parent(root.multiply(matrix(attachment.joint)));
        }

        dirty = false;
    }

    private boolean placedChanged() {
        return swap(0, position.x) | swap(1, position.y) | swap(2, position.z) | swap(3, rotation.x)
                | swap(4, rotation.y) | swap(5, rotation.z) | swap(6, size.x) | swap(7, size.y) | swap(8, size.z);
    }

    private boolean swap(int index, float value) {
        boolean changed = placed[index] != value;
        placed[index] = value;
        return changed;
    }

    private Matrix root() {
        return Matrix.translate(position.x, position.y, position.z)
                .multiply(Matrix.rotate(rotation))
                .multiply(Matrix.scale(size.x, size.y, size.z));
    }

    private Matrix matrix(int node) {
        Matrix m = new Matrix();
        System.arraycopy(world, node * 16, m.m, 0, 16);
        return m;
    }

    static float[] restWorld(Model model) {
        float[] pose = new float[model.nodes.size() * 10];
        float[] out = new float[model.nodes.size() * 16];

        for (int i = 0; i < model.nodes.size(); i++) {
            Model.Joint joint = model.nodes.get(i);
            System.arraycopy(joint.t, 0, pose, i * 10, 3);
            System.arraycopy(joint.r, 0, pose, i * 10 + 3, 4);
            System.arraycopy(joint.s, 0, pose, i * 10 + 7, 3);
        }

        compose(model, pose, out);
        return out;
    }

    static void compose(Model model, float[] pose, float[] out) {
        float[] own = new float[16];

        for (int i : model.order) {
            int parent = model.nodes.get(i).parent;

            if (parent < 0) {
                Quat.compose(pose, i * 10, pose, i * 10 + 3, pose, i * 10 + 7, out, i * 16);
            } else {
                Quat.compose(pose, i * 10, pose, i * 10 + 3, pose, i * 10 + 7, own, 0);
                Quat.multiply(out, parent * 16, own, 0, out, i * 16);
            }
        }
    }

    private static float smooth(float t) {
        t = Math.min(Math.max(t, 0.0f), 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    static void value(Model.Channel channel, int width, float time, float[] out, int at) {
        float[] times = channel.times;
        float[] values = channel.values;
        boolean cubic = channel.interpolation == Model.CUBIC;
        int stride = cubic ? width * 3 : width;
        int valueAt = cubic ? width : 0;
        int last = times.length - 1;

        if (time <= times[0] || last == 0) {
            System.arraycopy(values, valueAt, out, at, width);
            return;
        }
        if (time >= times[last]) {
            System.arraycopy(values, last * stride + valueAt, out, at, width);
            return;
        }

        int low = 0;
        int high = last;

        while (high - low > 1) {
            int middle = (low + high) >>> 1;

            if (times[middle] <= time) {
                low = middle;
            } else {
                high = middle;
            }
        }

        float span = times[high] - times[low];
        float t = span > 0.0f ? (time - times[low]) / span : 0.0f;

        if (channel.interpolation == Model.STEP) {
            System.arraycopy(values, low * stride, out, at, width);
        } else if (cubic) {
            float t2 = t * t;
            float t3 = t2 * t;
            float h00 = 2 * t3 - 3 * t2 + 1;
            float h10 = t3 - 2 * t2 + t;
            float h01 = -2 * t3 + 3 * t2;
            float h11 = t3 - t2;
            int a = low * stride;
            int b = high * stride;

            for (int k = 0; k < width; k++) {
                out[at + k] = h00 * values[a + width + k] + h10 * span * values[a + 2 * width + k]
                        + h01 * values[b + width + k] + h11 * span * values[b + k];
            }
        } else if (width == 4) {
            Quat.slerp(values, low * 4, values, high * 4, t, out, at);
        } else {
            for (int k = 0; k < width; k++) {
                float a = values[low * width + k];
                out[at + k] = a + (values[high * width + k] - a) * t;
            }
        }
    }
}
