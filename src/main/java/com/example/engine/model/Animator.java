package com.example.engine.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;

public final class Animator {
    public static final class State {
        public final String name;
        public final Motion motion;
        public float speed = 1.0f;
        public boolean loop = true;
        final List<Transition> transitions = new ArrayList<>();

        State(String name, Motion motion) {
            this.name = name;
            this.motion = motion;
        }

        public Transition to(String target, float fade) {
            Transition transition = new Transition(target, fade);
            transitions.add(transition);
            return transition;
        }

        public State speed(float value) {
            speed = value;
            return this;
        }

        public State once() {
            loop = false;
            return this;
        }
    }

    public static final class Transition {
        final String target;
        final float fade;
        final List<Predicate<Animator>> conditions = new ArrayList<>();
        float exit = -1.0f;
        String trigger;

        Transition(String target, float fade) {
            this.target = target;
            this.fade = fade;
        }

        public Transition when(String parameter, String compare, float value) {
            conditions.add(a -> {
                float v = a.get(parameter);
                switch (compare) {
                    case ">": return v > value;
                    case ">=": return v >= value;
                    case "<": return v < value;
                    case "<=": return v <= value;
                    case "==": return Math.abs(v - value) < 1e-4f;
                    default: return Math.abs(v - value) >= 1e-4f;
                }
            });
            return this;
        }

        public Transition when(String flag) {
            conditions.add(a -> a.get(flag) > 0.5f);
            return this;
        }

        public Transition unless(String flag) {
            conditions.add(a -> a.get(flag) <= 0.5f);
            return this;
        }

        public Transition when(Predicate<Animator> condition) {
            conditions.add(condition);
            return this;
        }

        public Transition after(float normalizedTime) {
            exit = normalizedTime;
            return this;
        }

        public Transition on(String triggerName) {
            trigger = triggerName;
            return this;
        }
    }

    public static final class Layer {
        public final String name;
        public float weight = 1.0f;
        public boolean additive;
        final Map<String, State> states = new HashMap<>();
        final List<Transition> anywhere = new ArrayList<>();
        boolean[] mask;
        State current;
        State previous;
        float phase;
        float previousPhase;
        float fade;
        float fadeTime;
        Pose now;
        Pose before;
        Pose result;
        Pose reference;

        Layer(String name) {
            this.name = name;
        }

        public State state(String stateName, Motion motion) {
            State state = new State(stateName, motion);
            states.put(stateName, state);

            if (current == null) {
                current = state;
            }
            return state;
        }

        public State state(String stateName, String clip) {
            return state(stateName, Motion.clip(clip));
        }

        public Transition any(String target, float fade) {
            Transition transition = new Transition(target, fade);
            anywhere.add(transition);
            return transition;
        }

        public String current() {
            return current == null ? null : current.name;
        }

        public float phase() {
            return phase;
        }

        public boolean fading() {
            return previous != null;
        }

        public String previous() {
            return previous == null ? null : previous.name;
        }

        public float blend() {
            return previous == null ? 1.0f : Math.min(fade / Math.max(fadeTime, 1e-4f), 1.0f);
        }
    }

    final Model model;
    Actor owner;
    float step;
    private float rootTurn;
    private final Map<String, Float> values = new HashMap<>();
    private final List<String> triggers = new ArrayList<>();
    private final List<Layer> layers = new ArrayList<>();
    private final Pose rest;
    private final Pose output;
    private boolean rootMotion;
    private int rootJoint = -1;
    private final float[] rootParent = new float[16];
    private final Vertex rootDelta = new Vertex();
    private final float[] probe = new float[3];
    private final float[] probeAfter = new float[3];

    Animator(Model model) {
        this.model = model;
        rest = pose();
        output = pose();
        rest.rest(model);
        findRoot();
    }

    Pose pose() {
        return new Pose(model);
    }

    public Layer layer(String name) {
        for (Layer layer : layers) {
            if (layer.name.equals(name)) {
                return layer;
            }
        }
        Layer layer = new Layer(name);
        layer.now = pose();
        layer.before = pose();
        layer.result = pose();
        layer.reference = pose();
        layer.reference.copy(rest);
        layers.add(layer);
        return layer;
    }

    public Layer layer(int index) {
        return layers.get(index);
    }

    public Layer base() {
        return layers.isEmpty() ? layer("Basis") : layers.get(0);
    }

    public State state(String name, Motion motion) {
        return base().state(name, motion);
    }

    public State state(String name, String clip) {
        return base().state(name, clip);
    }

    public Animator mask(Layer layer, String... fromJoints) {
        boolean[] mask = new boolean[model.nodes.size()];

        for (String name : fromJoints) {
            int top = model.node(name);

            if (top < 0) {
                System.err.println("Knochen '" + name + "' gibt es nicht in " + model.source);
                continue;
            }
            for (int i : model.order) {
                int parent = model.nodes.get(i).parent;
                mask[i] |= i == top || (parent >= 0 && mask[parent]);
            }
        }
        layer.mask = mask;
        return this;
    }

    public Animator set(String name, float value) {
        values.put(name, value);
        return this;
    }

    public Animator set(String name, boolean value) {
        return set(name, value ? 1.0f : 0.0f);
    }

    public boolean has(String name) {
        return values.containsKey(name);
    }

    public int layers() {
        return layers.size();
    }

    public float get(String name) {
        Float value = values.get(name);
        return value == null ? 0.0f : value;
    }

    public Animator trigger(String name) {
        if (!triggers.contains(name)) {
            triggers.add(name);
        }
        return this;
    }

    public Animator play(String state, float fade) {
        return play(base(), state, fade);
    }

    public Animator play(Layer layer, String state, float fade) {
        State target = layer.states.get(state);

        if (target == null) {
            System.err.println("Zustand '" + state + "' gibt es nicht in Ebene " + layer.name);
            return this;
        }
        enter(layer, target, fade);
        return this;
    }

    public String state() {
        return layers.isEmpty() ? null : layers.get(0).current();
    }

    public Animator rootMotion(boolean on) {
        rootMotion = on;
        return this;
    }

    public boolean rootMotion() {
        return rootMotion;
    }

    public Animator root(String joint) {
        rootJoint = model.node(joint);
        findRootParent();
        return this;
    }

    Vertex rootDelta() {
        return rootDelta;
    }

    private void enter(Layer layer, State target, float fade) {
        if (layer.current == target && !target.loop && layer.phase < 1.0f) {
            return;
        }
        if (fade > 0.0f && layer.current != null) {
            layer.previous = layer.current;
            layer.previousPhase = layer.phase;
            layer.fade = 0.0f;
            layer.fadeTime = fade;
        } else {
            layer.previous = null;
        }
        layer.current = target;
        layer.phase = 0.0f;
    }

    float rootTurn() {
        return rootTurn;
    }

    void update(float dt, Pose target) {
        step = dt;
        rootDelta.set(0, 0, 0);
        rootTurn = 0.0f;
        target.copy(rest);

        for (int l = 0; l < layers.size(); l++) {
            Layer layer = layers.get(l);

            if (layer.current == null) {
                continue;
            }

            transitions(layer);
            evaluate(layer, dt);

            if (l == 0) {
                target.copy(layer.result);
                rootDelta.set(layer.result.rootX, layer.result.rootY, layer.result.rootZ);
                rootTurn = layer.result.rootTurn;
            } else if (layer.additive) {
                Pose.add(target, layer.result, layer.reference, layer.weight, layer.mask);
            } else if (layer.weight > 0.0f) {
                Pose.mix(target, layer.result, layer.weight, target, layer.mask);
            }
        }
        triggers.clear();
    }

    private void transitions(Layer layer) {
        for (Transition t : layer.anywhere) {
            if (layer.current.name.equals(t.target)) {
                continue;
            }
            if (fires(layer, t)) {
                enter(layer, layer.states.get(t.target), t.fade);
                return;
            }
        }
        for (Transition t : layer.current.transitions) {
            if (fires(layer, t)) {
                State next = layer.states.get(t.target);

                if (next == null) {
                    System.err.println("Zustand '" + t.target + "' gibt es nicht in Ebene " + layer.name);
                    continue;
                }
                enter(layer, next, t.fade);
                return;
            }
        }
    }

    private boolean fires(Layer layer, Transition t) {
        if (t.trigger != null && !triggers.contains(t.trigger)) {
            return false;
        }
        if (t.exit >= 0.0f && layer.phase < t.exit) {
            return false;
        }
        for (Predicate<Animator> condition : t.conditions) {
            if (!condition.test(this)) {
                return false;
            }
        }
        return t.trigger != null || t.exit >= 0.0f || !t.conditions.isEmpty();
    }

    private void evaluate(Layer layer, float dt) {
        State state = layer.current;
        float before = layer.phase;
        layer.phase = advance(state, before, dt);
        layer.now.copy(rest);
        state.motion.evaluate(this, before, layer.phase, layer.now);

        if (layer.previous != null) {
            State old = layer.previous;
            float oldBefore = layer.previousPhase;
            layer.previousPhase = advance(old, oldBefore, dt);
            layer.before.copy(rest);
            old.motion.evaluate(this, oldBefore, layer.previousPhase, layer.before);
            layer.fade += dt;
            float t = Math.min(layer.fade / layer.fadeTime, 1.0f);
            Pose.mix(layer.before, layer.now, t * t * (3.0f - 2.0f * t), layer.result, null);

            if (t >= 1.0f) {
                layer.previous = null;
            }
        } else {
            layer.result.copy(layer.now);
        }
    }

    private float advance(State state, float phase, float dt) {
        float duration = state.motion.duration(this);
        float next = phase + dt * state.speed / Math.max(duration, 1e-4f);

        if (state.loop) {
            return next - (float) Math.floor(next);
        }
        return Math.min(next, 1.0f);
    }

    private void findRoot() {
        for (Model.SkinData skin : model.skins) {
            for (int joint : skin.joints) {
                for (Model.Motion motion : model.motions.values()) {
                    if (Motions.channel(motion, joint, Model.TRANSLATION) != null) {
                        rootJoint = joint;
                        findRootParent();
                        return;
                    }
                }
            }
        }
        if (!model.skins.isEmpty() && model.skins.get(0).joints.length > 0) {
            rootJoint = model.skins.get(0).joints[0];
        }
        findRootParent();
    }

    private void findRootParent() {
        float[] world = Actor.restWorld(model);
        int parent = rootJoint >= 0 ? model.nodes.get(rootJoint).parent : -1;

        if (parent < 0) {
            Matrix identity = Matrix.identity();
            System.arraycopy(identity.m, 0, rootParent, 0, 16);
        } else {
            System.arraycopy(world, parent * 16, rootParent, 0, 16);
        }
    }

    float travel(Model.Motion motion) {
        if (rootJoint < 0) {
            return 0.0f;
        }
        Model.Channel channel = Motions.channel(motion, rootJoint, Model.TRANSLATION);

        if (channel == null) {
            return 0.0f;
        }
        float[] start = new float[3];
        float[] end = new float[3];
        Actor.value(channel, 3, 0.0f, start, 0);
        Actor.value(channel, 3, motion.duration, end, 0);
        float dx = end[0] - start[0];
        float dz = end[2] - start[2];
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    void extractRoot(Model.Motion motion, float before, float now, Pose out) {
        if (!rootMotion || rootJoint < 0) {
            return;
        }
        Model.Channel channel = Motions.channel(motion, rootJoint, Model.TRANSLATION);

        if (channel == null) {
            return;
        }

        Actor.value(channel, 3, before, probe, 0);
        Actor.value(channel, 3, now, probeAfter, 0);
        float dx = probeAfter[0] - probe[0];
        float dz = probeAfter[2] - probe[2];

        if (now < before) {
            float[] end = new float[3];
            float[] start = new float[3];
            Actor.value(channel, 3, motion.duration, end, 0);
            Actor.value(channel, 3, 0.0f, start, 0);
            dx += end[0] - start[0];
            dz += end[2] - start[2];
        }

        float[] first = new float[3];
        Actor.value(channel, 3, 0.0f, first, 0);
        out.joints[rootJoint * 10] = first[0];
        out.joints[rootJoint * 10 + 2] = first[2];

        float[] m = rootParent;
        out.rootX = m[0] * dx + m[8] * dz;
        out.rootY = m[1] * dx + m[9] * dz;
        out.rootZ = m[2] * dx + m[10] * dz;
    }
}
