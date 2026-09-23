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
    private static final class Pose implements Skin {
        final Model.SkinData data;
        final float[] palette;
        long version;

        Pose(Model.SkinData data) {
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
    private final List<Pose> poses = new ArrayList<>();
    private final List<Attachment> attachments = new ArrayList<>();
    private final float[] local;
    private final float[] blend;
    private final float[] world;
    private final float[] placed = new float[9];

    private String name = "";
    private Playing current;
    private Playing previous;
    private float fade;
    private float fadeTime;
    private boolean dirty = true;
    private boolean attached = true;

    Actor(Model model, Scene scene) {
        this.model = model;
        this.scene = scene;

        int count = model.nodes.size();
        local = new float[count * 10];
        blend = new float[count * 10];
        world = new float[count * 16];

        for (Model.SkinData data : model.skins) {
            poses.add(new Pose(data));
        }

        for (Model.Part part : model.parts) {
            Node node = scene.add(part.mesh, part.material);

            if (part.skin >= 0) {
                node.skeleton = poses.get(part.skin);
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
            rest(local);

            if (current != null) {
                sample(current, local);
            }
            if (previous != null && fadeTime > 0.0f) {
                rest(blend);
                sample(previous, blend);
                mix(blend, local, smooth(fade / fadeTime), local);
            }

            compose(model, local, world);

            for (Pose pose : poses) {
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
        float[] now = { position.x, position.y, position.z, rotation.x, rotation.y, rotation.z, size.x, size.y, size.z };
        boolean changed = false;

        for (int i = 0; i < 9; i++) {
            changed |= now[i] != placed[i];
            placed[i] = now[i];
        }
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

    private void rest(float[] target) {
        for (int i = 0; i < model.nodes.size(); i++) {
            Model.Joint joint = model.nodes.get(i);
            System.arraycopy(joint.t, 0, target, i * 10, 3);
            System.arraycopy(joint.r, 0, target, i * 10 + 3, 4);
            System.arraycopy(joint.s, 0, target, i * 10 + 7, 3);
        }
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

    private static void compose(Model model, float[] pose, float[] out) {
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

    private static void mix(float[] from, float[] to, float weight, float[] out) {
        for (int i = 0; i < from.length; i += 10) {
            for (int k = 0; k < 3; k++) {
                out[i + k] = from[i + k] + (to[i + k] - from[i + k]) * weight;
                out[i + 7 + k] = from[i + 7 + k] + (to[i + 7 + k] - from[i + 7 + k]) * weight;
            }
            Quat.slerp(from, i + 3, to, i + 3, weight, out, i + 3);
        }
    }

    private static float smooth(float t) {
        t = Math.min(Math.max(t, 0.0f), 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    static void sample(Model.Motion motion, float time, float[] target) {
        for (Model.Channel channel : motion.channels) {
            int width = channel.path == Model.ROTATION ? 4 : 3;
            int offset = channel.node * 10 + (channel.path == Model.TRANSLATION ? 0 : channel.path == Model.ROTATION ? 3 : 7);

            value(channel, width, time, target, offset);

            if (width == 4) {
                Quat.normalize(target, offset);
            }
        }
    }

    private void sample(Playing playing, float[] target) {
        sample(playing.motion, playing.time, target);
    }

    private static void value(Model.Channel channel, int width, float time, float[] out, int at) {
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
