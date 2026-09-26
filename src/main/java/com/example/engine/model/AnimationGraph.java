package com.example.engine.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.engine.assets.Resources;

public final class AnimationGraph {
    public static final String FOLDER = "/animations/";
    public static final String ANY = "*";
    public static final String[] KINDS = { "clip", "line", "plane", "matching" };
    public static final String[] COMPARES = { ">", ">=", "<", "<=", "==", "!=" };
    public static final String[] PARAMETER_KINDS = { "number", "flag", "trigger" };

    public static final class Parameter {
        public String name;
        public String kind = "number";
        public float value;
        public float low = -5.0f;
        public float high = 5.0f;

        public Parameter(String name, String kind) {
            this.name = name;
            this.kind = kind;
        }
    }

    public static final class Point {
        public float x;
        public float y;
        public String clip;

        public Point(float x, float y, String clip) {
            this.x = x;
            this.y = y;
            this.clip = clip;
        }
    }

    public static final class State {
        public String name;
        public String kind = "clip";
        public String clip = "";
        public String parameterX = "";
        public String parameterY = "";
        public String facing = "";
        public float speed = 1.0f;
        public boolean loop = true;
        public float x;
        public float y;
        public final List<Point> points = new ArrayList<>();
        public final List<String> use = new ArrayList<>();
        public final List<String> loops = new ArrayList<>();

        public State(String name) {
            this.name = name;
        }
    }

    public static final class Condition {
        public String parameter;
        public String compare;
        public float value;

        public Condition(String parameter, String compare, float value) {
            this.parameter = parameter;
            this.compare = compare;
            this.value = value;
        }
    }

    public static final class Link {
        public String from;
        public String to;
        public float fade = 0.25f;
        public float exit = -1.0f;
        public String trigger = "";
        public final List<Condition> conditions = new ArrayList<>();

        public Link(String from, String to) {
            this.from = from;
            this.to = to;
        }
    }

    public static final class Layer {
        public String name;
        public float weight = 1.0f;
        public boolean additive;
        public String mask = "";
        public final List<State> states = new ArrayList<>();
        public final List<Link> links = new ArrayList<>();

        public Layer(String name) {
            this.name = name;
        }

        public State state(String name) {
            for (State state : states) {
                if (state.name.equals(name)) {
                    return state;
                }
            }
            return null;
        }
    }

    private static final Map<String, MotionDatabase> BASES = new HashMap<>();

    public String model = "";
    public final List<String> adopt = new ArrayList<>();
    public final List<Parameter> parameters = new ArrayList<>();
    public final List<Layer> layers = new ArrayList<>();

    public static String path(String name) {
        if (name.startsWith("/")) {
            return name;
        }
        return FOLDER + name + (name.endsWith(".anim") ? "" : ".anim");
    }

    public static AnimationGraph load(String name) {
        String path = path(name);

        try {
            return parse(new String(Resources.read(path), StandardCharsets.UTF_8));
        } catch (IOException missing) {
            throw new IllegalArgumentException("Animationsgraph nicht gefunden: " + path, missing);
        }
    }

    public static AnimationGraph parse(String text) {
        AnimationGraph graph = new AnimationGraph();
        String[] rows = text.split("\\r?\\n");
        Layer layer = null;
        State state = null;

        for (int i = 0; i < rows.length; i++) {
            String row = rows[i].trim();

            if (row.isEmpty() || row.startsWith("#")) {
                continue;
            }

            String[] word = row.split("\\s+");

            try {
                switch (word[0]) {
                    case "model" -> graph.model = need(word, 2)[1];
                    case "adopt" -> graph.adopt.add(need(word, 2)[1]);
                    case "parameter" -> graph.parameters.add(parameter(need(word, 3)));
                    case "layer" -> {
                        layer = layer(need(word, 2));
                        graph.layers.add(layer);
                        state = null;
                    }
                    case "state" -> {
                        if (layer == null) {
                            layer = new Layer("Basis");
                            graph.layers.add(layer);
                        }
                        state = state(need(word, 3));
                        layer.states.add(state);
                    }
                    case "point" -> {
                        State owner = owner(state);

                        if (owner.kind.equals("plane")) {
                            need(word, 4);
                            owner.points.add(new Point(number(word[1]), number(word[2]), word[3]));
                        } else {
                            need(word, 3);
                            owner.points.add(new Point(number(word[1]), 0.0f, word[2]));
                        }
                    }
                    case "use" -> owner(state).use.add(need(word, 2)[1]);
                    case "loop" -> owner(state).loops.add(need(word, 2)[1]);
                    case "link" -> {
                        if (layer == null) {
                            throw new IllegalArgumentException("link braucht eine Ebene davor");
                        }
                        layer.links.add(link(need(word, 4)));
                    }
                    default -> throw new IllegalArgumentException("unbekanntes Schluesselwort '" + word[0] + "'");
                }
            } catch (RuntimeException broken) {
                throw new IllegalArgumentException("Animationsgraph Zeile " + (i + 1) + ": " + broken.getMessage(), broken);
            }
        }
        return graph;
    }

    public String text() {
        StringBuilder out = new StringBuilder();

        if (!model.isEmpty()) {
            out.append("model ").append(model).append('\n');
        }
        for (String source : adopt) {
            out.append("adopt ").append(source).append('\n');
        }
        for (Parameter p : parameters) {
            out.append("parameter ").append(p.name).append(' ').append(p.kind).append(' ').append(format(p.value));

            if (p.kind.equals("number")) {
                out.append(' ').append(format(p.low)).append(' ').append(format(p.high));
            }
            out.append('\n');
        }

        for (Layer layer : layers) {
            out.append('\n').append("layer ").append(layer.name);

            if (layer.weight != 1.0f) {
                out.append(" weight ").append(format(layer.weight));
            }
            if (layer.additive) {
                out.append(" additive");
            }
            if (!layer.mask.isEmpty()) {
                out.append(" mask ").append(layer.mask.replace(' ', ','));
            }
            out.append('\n');

            for (State state : layer.states) {
                out.append("state ").append(state.name).append(' ').append(state.kind);

                switch (state.kind) {
                    case "clip" -> out.append(' ').append(state.clip.isEmpty() ? "-" : state.clip);
                    case "line" -> out.append(' ').append(state.parameterX);
                    case "plane" -> out.append(' ').append(state.parameterX).append(' ').append(state.parameterY);
                    default -> {
                        if (!state.parameterX.isEmpty()) {
                            out.append(' ').append(state.parameterX).append(' ').append(state.parameterY);

                            if (!state.facing.isEmpty()) {
                                out.append(' ').append(state.facing);
                            }
                        }
                    }
                }
                if (state.speed != 1.0f) {
                    out.append(" speed ").append(format(state.speed));
                }
                if (!state.loop) {
                    out.append(" once");
                }
                out.append(" at ").append(format(state.x)).append(' ').append(format(state.y)).append('\n');

                for (Point point : state.points) {
                    out.append("point ").append(format(point.x));

                    if (state.kind.equals("plane")) {
                        out.append(' ').append(format(point.y));
                    }
                    out.append(' ').append(point.clip).append('\n');
                }
                for (String clip : state.use) {
                    out.append("use ").append(clip).append('\n');
                }
                for (String clip : state.loops) {
                    out.append("loop ").append(clip).append('\n');
                }
            }

            for (Link link : layer.links) {
                out.append("link ").append(link.from).append(' ').append(link.to).append(' ').append(format(link.fade));

                for (Condition c : link.conditions) {
                    if (c.compare.equals("flag")) {
                        out.append(" if ").append(c.parameter);
                    } else if (c.compare.equals("not")) {
                        out.append(" ifnot ").append(c.parameter);
                    } else {
                        out.append(" when ").append(c.parameter).append(' ').append(c.compare).append(' ').append(format(c.value));
                    }
                }
                if (!link.trigger.isEmpty()) {
                    out.append(" on ").append(link.trigger);
                }
                if (link.exit >= 0.0f) {
                    out.append(" after ").append(format(link.exit));
                }
                out.append('\n');
            }
        }
        return out.toString();
    }

    public Parameter parameter(String name) {
        for (Parameter p : parameters) {
            if (p.name.equals(name)) {
                return p;
            }
        }
        return null;
    }

    public Actor spawn(com.example.engine.scene.Scene scene) {
        return apply(Model.load(model).spawn(scene));
    }

    public Actor apply(Actor actor) {
        Model target = actor.model;

        for (String source : adopt) {
            target.adopt(Model.load(source.startsWith("/") ? source : "/models/" + source));
        }

        Animator animator = actor.animator(true);

        for (Parameter p : parameters) {
            if (!p.kind.equals("trigger")) {
                animator.set(p.name, p.value);
            }
        }

        for (Layer layer : layers) {
            Animator.Layer built = animator.layer(layer.name);
            built.weight = layer.weight;
            built.additive = layer.additive;

            if (!layer.mask.isEmpty()) {
                animator.mask(built, layer.mask.split("[,\\s]+"));
            }
            for (State state : layer.states) {
                Animator.State made = built.state(state.name, motion(target, state));
                made.speed = state.speed;
                made.loop = state.loop;
            }
            for (Link link : layer.links) {
                Animator.Transition made = link.from.equals(ANY) ? built.any(link.to, link.fade)
                        : built.states.containsKey(link.from) ? built.states.get(link.from).to(link.to, link.fade) : null;

                if (made == null) {
                    continue;
                }
                for (Condition c : link.conditions) {
                    switch (c.compare) {
                        case "flag" -> made.when(c.parameter);
                        case "not" -> made.unless(c.parameter);
                        default -> made.when(c.parameter, c.compare, c.value);
                    }
                }
                if (!link.trigger.isEmpty()) {
                    made.on(link.trigger);
                }
                if (link.exit >= 0.0f) {
                    made.after(link.exit);
                }
            }
        }

        if (!animator.rootMotion() && usesMatching()) {
            actor.rootMotion(true);
        }
        return actor;
    }

    public boolean usesMatching() {
        for (Layer layer : layers) {
            for (State state : layer.states) {
                if (state.kind.equals("matching")) {
                    return true;
                }
            }
        }
        return false;
    }

    public static MotionDatabase base(Model model, List<String> use, List<String> loops) {
        String key = model.source + "|" + use + "|" + loops;

        synchronized (BASES) {
            MotionDatabase known = BASES.get(key);

            if (known == null) {
                MotionDatabase.Builder builder = MotionDatabase.of(model);
                use.forEach(builder::add);
                loops.forEach(builder::loop);
                known = builder.build();
                BASES.put(key, known);
            }
            return known;
        }
    }

    public static void forgetBases() {
        synchronized (BASES) {
            BASES.clear();
        }
    }

    private static Motion motion(Model model, State state) {
        switch (state.kind) {
            case "line" -> {
                Motion.Line line = Motion.line(state.parameterX);

                for (Point point : state.points) {
                    line.add(point.x, point.clip);
                }
                return line;
            }
            case "plane" -> {
                Motion.Plane plane = Motion.plane(state.parameterX, state.parameterY);

                for (Point point : state.points) {
                    plane.add(point.x, point.y, point.clip);
                }
                return plane;
            }
            case "matching" -> {
                if (state.use.isEmpty() && state.loops.isEmpty()) {
                    throw new IllegalArgumentException("Zustand " + state.name + ": Motion Matching braucht Aufnahmen (use oder loop)");
                }
                MotionMatching matching = new MotionMatching(base(model, state.use, state.loops));

                if (!state.parameterX.isEmpty()) {
                    matching.parameters(state.parameterX, state.parameterY, state.facing.isEmpty() ? null : state.facing);
                }
                return matching;
            }
            default -> {
                return state.clip.isEmpty() ? new Rest() : Motion.clip(state.clip, 1.0f);
            }
        }
    }

    private static final class Rest extends Motion {
        @Override
        float duration(Animator animator) {
            return 1.0f;
        }

        @Override
        boolean moves(Animator animator) {
            return false;
        }

        @Override
        void evaluate(Animator animator, float before, float now, Pose out) {
        }
    }

    private static Parameter parameter(String[] word) {
        String kind = word[2];

        if (!List.of(PARAMETER_KINDS).contains(kind)) {
            throw new IllegalArgumentException("Parameterart '" + kind + "' gibt es nicht (number, flag, trigger)");
        }

        Parameter p = new Parameter(word[1], kind);

        if (word.length > 3) {
            p.value = number(word[3]);
        }
        if (word.length > 5) {
            p.low = number(word[4]);
            p.high = number(word[5]);
        }
        return p;
    }

    private static Layer layer(String[] word) {
        Layer layer = new Layer(word[1]);

        for (int i = 2; i < word.length; i++) {
            switch (word[i]) {
                case "weight" -> layer.weight = number(word[++i]);
                case "additive" -> layer.additive = true;
                case "mask" -> layer.mask = word[++i];
                default -> throw new IllegalArgumentException("unbekannte Angabe '" + word[i] + "'");
            }
        }
        return layer;
    }

    private static State state(String[] word) {
        State state = new State(word[1]);
        state.kind = word[2];
        int i = 3;

        switch (state.kind) {
            case "clip" -> {
                state.clip = i < word.length && !word[i].equals("-") ? word[i] : "";
                i++;
            }
            case "line" -> state.parameterX = word[i++];
            case "plane" -> {
                state.parameterX = word[i++];
                state.parameterY = word[i++];
            }
            case "matching" -> {
                if (i < word.length && !keyword(word[i])) {
                    state.parameterX = word[i++];
                    state.parameterY = word[i++];

                    if (i < word.length && !keyword(word[i])) {
                        state.facing = word[i++];
                    }
                }
            }
            default -> throw new IllegalArgumentException("Zustandsart '" + state.kind + "' gibt es nicht (clip, line, plane, matching)");
        }

        for (; i < word.length; i++) {
            switch (word[i]) {
                case "speed" -> state.speed = number(word[++i]);
                case "once" -> state.loop = false;
                case "at" -> {
                    state.x = number(word[++i]);
                    state.y = number(word[++i]);
                }
                default -> throw new IllegalArgumentException("unbekannte Angabe '" + word[i] + "'");
            }
        }
        return state;
    }

    private static boolean keyword(String word) {
        return word.equals("speed") || word.equals("once") || word.equals("at");
    }

    private static Link link(String[] word) {
        Link link = new Link(word[1], word[2]);
        link.fade = number(word[3]);

        for (int i = 4; i < word.length; i++) {
            switch (word[i]) {
                case "when" -> {
                    String compare = word[i + 2];

                    if (!List.of(COMPARES).contains(compare)) {
                        throw new IllegalArgumentException("Vergleich '" + compare + "' gibt es nicht");
                    }
                    link.conditions.add(new Condition(word[i + 1], compare, number(word[i + 3])));
                    i += 3;
                }
                case "if" -> link.conditions.add(new Condition(word[++i], "flag", 0.0f));
                case "ifnot" -> link.conditions.add(new Condition(word[++i], "not", 0.0f));
                case "on" -> link.trigger = word[++i];
                case "after" -> link.exit = number(word[++i]);
                default -> throw new IllegalArgumentException("unbekannte Angabe '" + word[i] + "'");
            }
        }
        return link;
    }

    private static State owner(State state) {
        if (state == null) {
            throw new IllegalArgumentException("kein state davor");
        }
        return state;
    }

    private static String[] need(String[] word, int count) {
        if (word.length < count) {
            throw new IllegalArgumentException("zu wenige Werte");
        }
        return word;
    }

    private static float number(String text) {
        try {
            return Float.parseFloat(text);
        } catch (NumberFormatException broken) {
            throw new IllegalArgumentException("'" + text + "' ist keine Zahl");
        }
    }

    static String format(float value) {
        if (Math.abs(value) < 0.0005f) {
            return "0.0";
        }

        String text = String.format(Locale.ROOT, "%.3f", value);

        while (text.endsWith("0") && !text.endsWith(".0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }
}
