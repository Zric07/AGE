package com.example.engine.editor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.engine.Game;
import com.example.engine.Key;
import com.example.engine.assets.Resources;
import com.example.engine.math.Vertex;
import com.example.engine.model.Actor;
import com.example.engine.model.AnimationGraph;
import com.example.engine.model.Animator;
import com.example.engine.model.Model;
import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Input;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Slider;
import com.example.engine.ui.TextField;

final class AnimationWorkspace implements GraphView.Listener {
    private static final int MOST_UNDO = 100;
    private static final String[] KIND_KEYS = { "editor.anim.art.clip", "editor.anim.art.linie", "editor.anim.art.flaeche",
            "editor.anim.art.matching" };

    private final Editor editor;
    private final Gui gui;
    private final Deque<String> undo = new ArrayDeque<>();
    private final Deque<String> redo = new ArrayDeque<>();
    private final Map<String, Float> live = new HashMap<>();
    private final Frame left;
    private final Frame right;
    private final Frame bottom;
    private final Frame properties;
    private final Frame parametersFrame;
    private final GraphView view;
    private final Dropdown graphChoice;
    private final Dropdown layerChoice;
    private final List<String> graphNames = new ArrayList<>();
    private String name = "";
    private AnimationGraph graph;
    private Actor actor;
    private boolean preview;
    private WorldDocument.Entry figure;
    private int layerIndex;
    private Label liveInfo;
    private Button linkInfo;
    private Checkbox steer;
    private String propsShown = "";
    private String paramsShown = "";
    private String mergeKey;
    private long mergeTime;
    private boolean unsaved;
    private boolean steering = true;
    private String message = "";
    private String error;
    private float orbitYaw = -90.0f;
    private float orbitPitch = -15.0f;
    private float orbitDistance = 3.4f;
    private boolean active;

    AnimationWorkspace(Editor editor) {
        this.editor = editor;
        this.gui = editor.gui();

        left = gui.add(new Frame(""));
        left.key("editor.anim.figur");
        left.draggable = false;
        left.scrollable = true;
        parametersFrame = left;

        right = gui.add(new Frame(""));
        right.key("editor.eigenschaften");
        right.draggable = false;
        right.scrollable = true;
        properties = right;

        bottom = gui.add(new Frame(""));
        bottom.key("editor.anim.graph");
        bottom.draggable = false;
        view = new GraphView(this);
        Panel row = bottom.stack(Panel.row());
        graphChoice = row.add(new Dropdown(Language.text("editor.anim.datei")));
        graphChoice.prefWidth = 230.0f;
        graphChoice.tip(Language.text("editor.anim.datei.tipp"));
        graphChoice.onChange((index, option) -> {
            if (index == graphNames.size()) {
                editor.ask("editor.anim.neu.titel", "editor.anim.neu.name", this::create);
                graphChoice.choose(Math.max(0, graphNames.indexOf(name)));
            } else if (index < graphNames.size() && !graphNames.get(index).equals(name)) {
                open(graphNames.get(index), actor != null && !preview ? actor : null, figure);
            }
        });
        row.add(new Button(Language.text("editor.anim.plus.zustand")).onPress(this::addState))
                .tip(Language.text("editor.anim.plus.zustand.tipp"));
        row.add(new Button(Language.text("editor.anim.plus.ebene")).onPress(this::addLayer))
                .tip(Language.text("editor.anim.plus.ebene.tipp"));
        layerChoice = row.add(new Dropdown(Language.text("editor.anim.ebene.wahl")));
        layerChoice.prefWidth = 200.0f;
        layerChoice.tip(Language.text("editor.anim.ebene.tipp"));
        layerChoice.onChange((index, option) -> {
            layerIndex = index;
            view.select(null);
            propsShown = "";
            view.layer(layer());
        });
        row.add(new Button(Language.text("editor.anim.zuruecksetzen")).onPress(this::respawn))
                .tip(Language.text("editor.anim.zuruecksetzen.tipp"));
        bottom.stack(view);
        visible(false);
    }

    boolean active() {
        return active;
    }

    String name() {
        return name;
    }

    AnimationGraph graph() {
        return graph;
    }

    Actor actor() {
        return actor;
    }

    GraphView view() {
        return view;
    }

    boolean unsaved() {
        return unsaved;
    }

    boolean canUndo() {
        return !undo.isEmpty();
    }

    boolean canRedo() {
        return !redo.isEmpty();
    }

    String status() {
        String text = Language.text("editor.anim.status", name.isEmpty() ? "-" : name) + (unsaved ? " *" : "");
        String note = error != null ? error : message;
        return note.isEmpty() ? text : text + "   |   " + note;
    }

    void visible(boolean on) {
        left.visible = on;
        right.visible = on;
        bottom.visible = on;
    }

    void layout(float x, float top, float width, float height, float leftSide, float rightSide, float graphHeight,
                float margin) {
        float upper = height - graphHeight - margin;
        left.at(x, top);
        left.size(leftSide, upper);
        right.at(x + width - rightSide, top);
        right.size(rightSide, upper);
        bottom.at(x, top + upper + margin);
        bottom.size(width, graphHeight);
        view.prefer(width - 24.0f, Math.max(graphHeight - bottom.titleHeight() - 76.0f, 80.0f));
    }

    void enter(String wanted, Actor inWorld, WorldDocument.Entry entry) {
        active = true;
        visible(true);
        listGraphs();

        if (graph == null || !wanted.equals(name) || inWorld != actor || entry != figure) {
            open(wanted, inWorld, entry);
        } else {
            applied(false);
        }
    }

    void leave() {
        active = false;
        visible(false);

        if (actor != null && preview) {
            actor.detach();
        }
        actor = null;
        preview = false;
        figure = null;
    }

    void open(String wanted, Actor inWorld, WorldDocument.Entry entry) {
        if (actor != null && preview) {
            actor.detach();
        }

        name = wanted.endsWith(".anim") ? wanted.substring(0, wanted.length() - 5) : wanted;
        graph = read(name);
        undo.clear();
        redo.clear();
        live.clear();
        unsaved = false;
        layerIndex = 0;
        figure = entry;
        actor = inWorld;
        preview = inWorld == null;
        view.select(null);
        view.fit();

        if (preview) {
            respawn();
        } else {
            applied(false);
        }
        listGraphs();
    }

    private void create(String wanted) {
        String clean = wanted.trim().replaceAll("[^A-Za-z0-9_\\-]", "_");

        if (clean.isEmpty()) {
            return;
        }
        open(clean, actor != null && !preview ? actor : null, figure);
        unsaved = true;
    }

    private void listGraphs() {
        graphNames.clear();

        for (String file : Resources.list("/animations")) {
            if (file.endsWith(".anim")) {
                graphNames.add(file.substring(0, file.length() - 5));
            }
        }
        if (!name.isEmpty() && !graphNames.contains(name)) {
            graphNames.add(name);
        }

        graphChoice.clearOptions();
        graphNames.forEach(graphChoice::add);
        graphChoice.add(Language.text("editor.anim.neu.eintrag"));
        graphChoice.choose(Math.max(0, graphNames.indexOf(name)));
    }

    void update(float dt, boolean flying) {
        if (figure != null) {
            figure = editor.document().entryAt(figure.line);
        }

        view.linkKey = editor.down(Key.SHIFT) || editor.down(Key.RIGHT_SHIFT);
        orbit(flying);
        drive(flying);
        showLive();
        fillProperties();
        fillParameters();

        if (linkInfo != null) {
            linkInfo.visible = figure != null && !name.equals(editor.document().attached(figure, "graph"));
        }
    }

    @Override
    public void selected(Object item) {
        propsShown = "";
    }

    @Override
    public void changing() {
        snapshot(null);
    }

    @Override
    public void changed() {
        applied(true);
    }

    boolean save() {
        if (graph == null || name.isEmpty()) {
            return true;
        }

        Path file = Resources.target(AnimationGraph.path(name));

        if (file == null) {
            file = Game.dataFolder().resolve("animationen").resolve(name + ".anim");
        }

        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, "# Animationsgraph " + name + "\n" + graph.text(), StandardCharsets.UTF_8);
            unsaved = false;
            message = Language.text("editor.gespeichert", file.getFileName());
            listGraphs();
            return true;
        } catch (IOException failure) {
            error = Language.text("editor.nicht.gespeichert", failure.getMessage());
            return false;
        }
    }

    void undo() {
        if (undo.isEmpty()) {
            return;
        }
        redo.push(graph.text());
        restore(undo.pop());
        message = Language.text("editor.zurueck");
    }

    void redo() {
        if (redo.isEmpty()) {
            return;
        }
        undo.push(graph.text());
        restore(redo.pop());
        message = Language.text("editor.wieder");
    }

    AnimationGraph.State addState() {
        AnimationGraph.Layer layer = layer();
        snapshot(null);
        String base = Language.text("editor.anim.neu.zustand");
        String unique = base;
        int n = 2;

        while (layer.state(unique) != null) {
            unique = base + n++;
        }

        AnimationGraph.State state = new AnimationGraph.State(unique);
        float[] centre = view.centre();
        state.x = Math.round((centre[0] - GraphView.NODE_W * 0.5f) / 10.0f) * 10.0f;
        state.y = Math.round((centre[1] - GraphView.NODE_H * 0.5f) / 10.0f) * 10.0f;
        List<String> clips = animations();
        state.clip = clips.isEmpty() ? "" : clips.get(0);
        layer.states.add(state);
        view.select(state);
        applied(true);
        return state;
    }

    void addLayer() {
        snapshot(null);
        AnimationGraph.Layer layer = new AnimationGraph.Layer(Language.text("editor.anim.neu.ebene") + (graph.layers.size() + 1));
        layer.additive = true;
        AnimationGraph.State rest = new AnimationGraph.State(Language.text("editor.anim.ruhe"));
        rest.x = 260.0f;
        rest.y = 120.0f;
        layer.states.add(rest);
        graph.layers.add(layer);
        layerIndex = graph.layers.size() - 1;
        view.select(null);
        applied(true);
    }

    boolean remove() {
        Object item = view.selection();
        AnimationGraph.Layer layer = layer();

        if (item instanceof AnimationGraph.State state) {
            if (layer.states.size() <= 1) {
                message = Language.text("editor.anim.letzter");
                return true;
            }
            snapshot(null);
            layer.states.remove(state);
            layer.links.removeIf(link -> link.from.equals(state.name) || link.to.equals(state.name));
        } else if (item instanceof AnimationGraph.Link link) {
            snapshot(null);
            layer.links.remove(link);
        } else {
            return false;
        }
        view.select(null);
        applied(true);
        return true;
    }

    void trigger(String parameter) {
        if (actor != null) {
            actor.animator().trigger(parameter);
        }
    }

    void value(String parameter, float value) {
        live.put(parameter, value);

        if (actor != null) {
            actor.animator().set(parameter, value);
        }
    }

    private AnimationGraph read(String wanted) {
        try {
            return AnimationGraph.load(wanted);
        } catch (IllegalArgumentException missing) {
            AnimationGraph fresh = new AnimationGraph();
            fresh.model = "/models/mensch.glb";
            AnimationGraph.Layer layer = new AnimationGraph.Layer("Basis");
            AnimationGraph.State first = new AnimationGraph.State("Stehen");
            first.x = 260.0f;
            first.y = 120.0f;
            layer.states.add(first);
            fresh.layers.add(layer);
            message = Language.text("editor.anim.neu", wanted);
            return fresh;
        }
    }

    private void refreshLayers() {
        layerChoice.clearOptions();

        for (AnimationGraph.Layer layer : graph.layers) {
            layerChoice.add(layer.name);
        }
        layerIndex = Math.max(0, Math.min(layerIndex, graph.layers.size() - 1));
        layerChoice.choose(layerIndex);
        view.layer(layer());
    }

    private AnimationGraph.Layer layer() {
        if (graph.layers.isEmpty()) {
            graph.layers.add(new AnimationGraph.Layer("Basis"));
        }
        return graph.layers.get(Math.max(0, Math.min(layerIndex, graph.layers.size() - 1)));
    }

    private void orbit(boolean flying) {
        float mx = editor.pointerX();

        if (flying) {
            orbitYaw += editor.input().deltaX() * 0.25f;
            orbitPitch = Math.max(-80.0f, Math.min(10.0f, orbitPitch - editor.input().deltaY() * 0.25f));

            if (editor.input().scroll() != 0.0f) {
                orbitDistance = Math.max(1.2f, Math.min(20.0f, orbitDistance * (editor.input().scroll() > 0.0f ? 0.88f : 1.13f)));
            }
        } else {
            if (editor.input().scroll() != 0.0f) {
                if (bottom.visible && view.contains(mx) && gui.overUi() && editor.pointerY() > bottom.y) {
                    view.zoomAt(editor.input().scroll() > 0.0f ? 1.1f : 0.9f);
                } else if (!gui.overUi()) {
                    orbitDistance = Math.max(1.2f, Math.min(20.0f, orbitDistance * (editor.input().scroll() > 0.0f ? 0.88f : 1.13f)));
                }
            }
            if (editor.input().mouseDown(Input.MOUSE_RIGHT) && !gui.overUi()) {
                orbitYaw += editor.input().deltaX() * 0.3f;
                orbitPitch = Math.max(-80.0f, Math.min(10.0f, orbitPitch - editor.input().deltaY() * 0.3f));
            }
        }

        Vertex target = actor == null ? new Vertex(0.0f, 1.0f, 0.0f) : actor.position.add(new Vertex(0.0f, 1.0f, 0.0f));
        double yaw = Math.toRadians(orbitYaw);
        double pitch = Math.toRadians(orbitPitch);
        Vertex forward = new Vertex((float) (Math.cos(yaw) * Math.cos(pitch)), (float) Math.sin(pitch),
                (float) (Math.sin(yaw) * Math.cos(pitch)));
        editor.camera().position = target.subtract(forward.mul(orbitDistance));
        editor.camera().look(orbitYaw, orbitPitch);
    }

    private void drive(boolean flying) {
        if (actor == null || !steering || !flying || gui.typing() != null) {
            return;
        }

        float forward = (editor.down(Key.W) ? 1.0f : 0.0f) - (editor.down(Key.S) ? 1.0f : 0.0f);
        float side = (editor.down(Key.D) ? 1.0f : 0.0f) - (editor.down(Key.A) ? 1.0f : 0.0f);
        float speed = editor.down(Key.SHIFT) ? 3.6f : 1.4f;
        Vertex ahead = editor.camera().forward();
        ahead = new Vertex(ahead.x, 0.0f, ahead.z);
        ahead = ahead.lengthSquared() > 1e-6f ? ahead.normalize() : new Vertex(0.0f, 0.0f, 1.0f);
        Vertex right = new Vertex(-ahead.z, 0.0f, ahead.x);
        Vertex wish = ahead.mul(forward).add(right.mul(side));

        if (wish.lengthSquared() > 1e-6f) {
            wish = wish.normalize().mul(speed);
        }

        String[] names = steeringNames();

        if (names[0] != null) {
            value(names[0], wish.x);
            value(names[1], wish.z);
        }
        if (graph.parameter("tempo") != null) {
            value("tempo", wish.length());
        }
    }

    private String[] steeringNames() {
        for (AnimationGraph.Layer layer : graph.layers) {
            for (AnimationGraph.State state : layer.states) {
                if (state.kind.equals("matching") && !state.parameterX.isEmpty()) {
                    return new String[] { state.parameterX, state.parameterY };
                }
            }
        }
        if (graph.parameter("vx") != null && graph.parameter("vz") != null) {
            return new String[] { "vx", "vz" };
        }
        return new String[2];
    }

    private void showLive() {
        if (actor == null || actor.animator() == null) {
            view.live(null, null, 1.0f);
            return;
        }

        Animator animator = actor.animator();

        if (layerIndex < animator.layers()) {
            Animator.Layer running = animator.layer(layerIndex);
            view.live(running.current(), running.previous(), running.blend());

            if (liveInfo != null) {
                String text = Language.text("editor.anim.jetzt", String.valueOf(running.current()));

                if (running.previous() != null) {
                    text += "  " + Language.text("editor.anim.von", running.previous(), Math.round(running.blend() * 100));
                }
                liveInfo.caption = text;
            }
        }
    }

    private void respawn() {
        if (!preview) {
            editor.rebuildNow();
            actor = editor.actorOf(figure);
            applied(false);
            return;
        }
        if (actor != null) {
            actor.detach();
            actor = null;
        }

        try {
            actor = Model.load(graph.model).spawn(editor.scene());
            Vertex stage = editor.stage();
            actor.position(stage.x, stage.y, stage.z);
            applied(false);
        } catch (RuntimeException failure) {
            error = failure.getMessage();
        }
    }

    private void applied(boolean changed) {
        if (changed) {
            unsaved = true;
        }
        if (actor != null) {
            try {
                graph.apply(actor);

                for (Map.Entry<String, Float> entry : live.entrySet()) {
                    actor.animator().set(entry.getKey(), entry.getValue());
                }
                error = null;
            } catch (RuntimeException failure) {
                error = failure.getMessage();
            }
        }
        propsShown = "";
        paramsShown = "";
        refreshLayers();
    }

    private void snapshot(String key) {
        long now = System.nanoTime();

        if (key != null && key.equals(mergeKey) && now - mergeTime < 1_500_000_000L) {
            mergeTime = now;
            return;
        }

        mergeKey = key;
        mergeTime = now;
        undo.push(graph.text());
        redo.clear();

        while (undo.size() > MOST_UNDO) {
            undo.removeLast();
        }
    }

    private void restore(String text) {
        graph = AnimationGraph.parse(text);
        view.select(null);
        mergeKey = null;
        applied(true);
    }

    private void edit(String key, Runnable change) {
        snapshot(key);
        change.run();
        unsaved = true;

        if (actor != null) {
            try {
                graph.apply(actor);

                for (Map.Entry<String, Float> entry : live.entrySet()) {
                    actor.animator().set(entry.getKey(), entry.getValue());
                }
                error = null;
            } catch (RuntimeException failure) {
                error = failure.getMessage();
            }
        }
    }

    private void change(Runnable change) {
        snapshot(null);
        change.run();
        applied(true);
    }

    private List<String> animations() {
        try {
            return actor == null ? Model.load(graph.model).animations() : actor.model.animations();
        } catch (RuntimeException broken) {
            return List.of();
        }
    }

    private List<String> parameters(String... kinds) {
        List<String> out = new ArrayList<>();

        for (AnimationGraph.Parameter p : graph.parameters) {
            for (String kind : kinds) {
                if (p.kind.equals(kind)) {
                    out.add(p.name);
                }
            }
        }
        return out;
    }

    private void fillProperties() {
        Object item = view.selection();
        String key = item == null ? "ebene" + layerIndex : String.valueOf(System.identityHashCode(item));

        if (key.equals(propsShown) || gui.typing() != null) {
            return;
        }

        propsShown = key;
        Panel body = right.body;
        body.clear();

        if (item instanceof AnimationGraph.State state) {
            stateProperties(body, state);
        } else if (item instanceof AnimationGraph.Link link) {
            linkProperties(body, link);
        } else {
            layerProperties(body);
        }
    }

    private void stateProperties(Panel body, AnimationGraph.State state) {
        AnimationGraph.Layer layer = layer();
        body.add(new Label(Language.text("editor.anim.zustand")));
        Panel naming = body.add(Panel.row());
        TextField field = naming.add(new TextField().text(state.name));
        field.grow = 1.0f;
        field.maxLength = 40;
        naming.add(new Button(Language.text("editor.anim.umbenennen")).onPress(() -> {
            String wanted = field.text().trim().replaceAll("\\s+", "_");
            gui.focus(null);

            if (wanted.isEmpty() || wanted.equals(state.name) || layer.state(wanted) != null || wanted.equals(AnimationGraph.ANY)) {
                return;
            }
            change(() -> {
                for (AnimationGraph.Link link : layer.links) {
                    if (link.from.equals(state.name)) link.from = wanted;
                    if (link.to.equals(state.name)) link.to = wanted;
                }
                state.name = wanted;
            });
        }));

        Dropdown kind = body.add(new Dropdown(Language.text("editor.anim.art")));

        for (String k : KIND_KEYS) {
            kind.addKey(k);
        }
        kind.choose(List.of(AnimationGraph.KINDS).indexOf(state.kind));
        kind.onChange((index, option) -> change(() -> {
            state.kind = AnimationGraph.KINDS[index];

            if (state.kind.equals("matching") && state.use.isEmpty() && state.loops.isEmpty()) {
                state.loops.addAll(animations());
            }
        }));

        List<String> clips = animations();

        switch (state.kind) {
            case "clip" -> {
                Dropdown clip = body.add(new Dropdown(Language.text("editor.anim.clip")));
                clip.add(Language.text("editor.anim.ruhehaltung"));
                clips.forEach(clip::add);
                clip.choose(state.clip.isEmpty() ? 0 : clips.indexOf(state.clip) + 1);
                clip.onChange((index, option) -> change(() -> state.clip = index == 0 ? "" : clips.get(index - 1)));
            }
            case "line", "plane" -> blendProperties(body, state, clips);
            default -> matchingProperties(body, state, clips);
        }

        Slider speed = body.add(new Slider(Language.text("editor.anim.tempo"), 0.1f, 3.0f)).value(state.speed);
        speed.onChange(value -> edit("tempo" + System.identityHashCode(state), () -> state.speed = value));
        body.add(new Checkbox(Language.text("editor.anim.schleife")).checked(state.loop))
                .onChange(on -> change(() -> state.loop = on));

        Panel buttons = body.add(Panel.even(2));
        buttons.add(new Button(Language.text("editor.anim.start")).onPress(() -> change(() -> {
            layer.states.remove(state);
            layer.states.add(0, state);
        })));
        buttons.add(new Button(Language.text("editor.loeschen")).onPress(this::remove));
    }

    private void blendProperties(Panel body, AnimationGraph.State state, List<String> clips) {
        List<String> numbers = parameters("number");
        body.add(new Label(Language.text(state.kind.equals("line") ? "editor.anim.linie.hilfe" : "editor.anim.flaeche.hilfe"))
                .tint(gui.theme.textOff).wrap());
        parameterChoice(body, "editor.anim.parameter.x", numbers, state.parameterX, value -> state.parameterX = value);

        if (state.kind.equals("plane")) {
            parameterChoice(body, "editor.anim.parameter.y", numbers, state.parameterY, value -> state.parameterY = value);
        }

        for (AnimationGraph.Point point : state.points) {
            Panel row = body.add(Panel.row());
            TextField px = row.add(new TextField().text(number(point.x)));
            px.prefWidth = 70.0f;
            TextField py = null;

            if (state.kind.equals("plane")) {
                py = row.add(new TextField().text(number(point.y)));
                py.prefWidth = 70.0f;
            }

            Dropdown clip = row.add(new Dropdown(""));
            clips.forEach(clip::add);
            clip.choose(Math.max(0, clips.indexOf(point.clip)));
            clip.grow = 1.0f;
            TextField yField = py;
            row.add(new Button("OK").onPress(() -> change(() -> {
                point.x = parse(px.text(), point.x);

                if (yField != null) {
                    point.y = parse(yField.text(), point.y);
                }
                point.clip = clips.isEmpty() ? "" : clips.get(clip.selected());
            })));
            row.add(new Button("-").onPress(() -> change(() -> state.points.remove(point))));
        }

        body.add(new Button(Language.text("editor.anim.plus.punkt")).onPress(() -> change(() -> {
            float next = state.points.isEmpty() ? 0.0f : state.points.get(state.points.size() - 1).x + 1.0f;
            state.points.add(new AnimationGraph.Point(next, 0.0f, clips.isEmpty() ? "" : clips.get(0)));
        })));
    }

    private void matchingProperties(Panel body, AnimationGraph.State state, List<String> clips) {
        List<String> numbers = parameters("number");
        body.add(new Label(Language.text("editor.anim.matching.hilfe")).tint(gui.theme.textOff).wrap());
        parameterChoice(body, "editor.anim.geschw.x", numbers, state.parameterX, value -> state.parameterX = value);
        parameterChoice(body, "editor.anim.geschw.z", numbers, state.parameterY, value -> state.parameterY = value);
        parameterChoice(body, "editor.anim.blick", numbers, state.facing, value -> state.facing = value);
        body.add(new Label(Language.text("editor.anim.aufnahmen")));

        for (String clip : clips) {
            Panel row = body.add(Panel.row());
            Label label = row.add(new Label(clip));
            label.grow = 1.0f;
            row.add(new Checkbox(Language.text("editor.anim.aufnahme")).checked(state.use.contains(clip)))
                    .onChange(on -> change(() -> {
                        state.use.remove(clip);
                        state.loops.remove(clip);

                        if (on) {
                            state.use.add(clip);
                        }
                    }));
            row.add(new Checkbox(Language.text("editor.anim.schleife")).checked(state.loops.contains(clip)))
                    .onChange(on -> change(() -> {
                        state.use.remove(clip);
                        state.loops.remove(clip);

                        if (on) {
                            state.loops.add(clip);
                        }
                    }));
        }
    }

    private interface Setter {
        void set(String value);
    }

    private void parameterChoice(Panel body, String caption, List<String> names, String current, Setter setter) {
        Dropdown choice = body.add(new Dropdown(Language.text(caption)));
        choice.add("-");
        names.forEach(choice::add);
        choice.choose(current.isEmpty() ? 0 : names.indexOf(current) + 1);
        choice.onChange((index, option) -> change(() -> setter.set(index == 0 ? "" : names.get(index - 1))));
    }

    private void linkProperties(Panel body, AnimationGraph.Link link) {
        String from = link.from.equals(AnimationGraph.ANY) ? Language.text("editor.anim.ueberall") : link.from;
        body.add(new Label(Language.text("editor.anim.uebergang", from, link.to)));

        Slider fade = body.add(new Slider(Language.text("editor.anim.blende"), 0.0f, 2.0f)).value(link.fade);
        fade.onChange(value -> edit("blende" + System.identityHashCode(link), () -> link.fade = value));

        Checkbox exit = body.add(new Checkbox(Language.text("editor.anim.nach.ende")).checked(link.exit >= 0.0f));
        Slider when = body.add(new Slider(Language.text("editor.anim.ab"), 0.0f, 1.0f)).value(Math.max(link.exit, 0.9f));
        exit.onChange(on -> change(() -> link.exit = on ? when.value() : -1.0f));
        when.onChange(value -> {
            if (exit.checked) {
                edit("ende" + System.identityHashCode(link), () -> link.exit = value);
            }
        });

        List<String> triggers = parameters("trigger");
        Dropdown trigger = body.add(new Dropdown(Language.text("editor.anim.ausloeser")));
        trigger.add("-");
        triggers.forEach(trigger::add);
        trigger.choose(link.trigger.isEmpty() ? 0 : triggers.indexOf(link.trigger) + 1);
        trigger.onChange((index, option) -> change(() -> link.trigger = index == 0 ? "" : triggers.get(index - 1)));

        body.add(new Label(Language.text("editor.anim.bedingungen")));
        List<String> names = parameters("number", "flag");

        for (AnimationGraph.Condition condition : link.conditions) {
            conditionRow(body, link, condition, names);
        }

        body.add(new Button(Language.text("editor.anim.plus.bedingung")).onPress(() -> {
            if (names.isEmpty()) {
                message = Language.text("editor.anim.erst.parameter");
                return;
            }
            change(() -> {
                AnimationGraph.Parameter p = graph.parameter(names.get(0));
                link.conditions.add(new AnimationGraph.Condition(p.name, p.kind.equals("flag") ? "flag" : ">", 0.5f));
            });
        }));

        Panel buttons = body.add(Panel.even(2));
        buttons.add(new Button(Language.text("editor.anim.umkehren")).onPress(() -> {
            if (link.from.equals(AnimationGraph.ANY)) {
                return;
            }
            change(() -> {
                String old = link.from;
                link.from = link.to;
                link.to = old;
            });
        }));
        buttons.add(new Button(Language.text("editor.loeschen")).onPress(this::remove));
    }

    private void conditionRow(Panel body, AnimationGraph.Link link, AnimationGraph.Condition condition, List<String> names) {
        Panel row = body.add(Panel.row());
        Dropdown parameter = row.add(new Dropdown(""));
        names.forEach(parameter::add);
        parameter.choose(Math.max(0, names.indexOf(condition.parameter)));
        parameter.grow = 1.0f;
        AnimationGraph.Parameter known = graph.parameter(condition.parameter);
        boolean flag = known != null && known.kind.equals("flag");
        String[] compares = flag ? new String[] { "flag", "not" } : AnimationGraph.COMPARES;
        Dropdown compare = row.add(new Dropdown(""));

        for (String c : compares) {
            compare.add(c.equals("flag") ? Language.text("editor.anim.an") : c.equals("not") ? Language.text("editor.anim.aus") : c);
        }
        compare.choose(Math.max(0, List.of(compares).indexOf(condition.compare)));
        compare.prefWidth = 80.0f;
        TextField value = null;

        if (!flag) {
            value = row.add(new TextField().text(number(condition.value)));
            value.prefWidth = 70.0f;
        }

        TextField field = value;
        row.add(new Button("OK").onPress(() -> change(() -> {
            condition.parameter = names.get(parameter.selected());
            AnimationGraph.Parameter chosen = graph.parameter(condition.parameter);
            boolean isFlag = chosen != null && chosen.kind.equals("flag");
            String picked = compares[compare.selected()];
            condition.compare = isFlag ? (picked.equals("not") ? "not" : "flag") : (flag ? ">" : picked);

            if (field != null) {
                condition.value = parse(field.text(), condition.value);
            }
        })));
        row.add(new Button("-").onPress(() -> change(() -> link.conditions.remove(condition))));
    }

    private void layerProperties(Panel body) {
        AnimationGraph.Layer layer = layer();
        body.add(new Label(Language.text("editor.anim.ebene", layer.name)));
        body.add(new Label(Language.text("editor.anim.graph.hilfe")).tint(gui.theme.textOff).wrap());

        Slider weight = body.add(new Slider(Language.text("editor.anim.gewicht"), 0.0f, 1.0f)).value(layer.weight);
        weight.onChange(value -> edit("gewicht" + layerIndex, () -> layer.weight = value));
        body.add(new Checkbox(Language.text("editor.anim.additiv")).checked(layer.additive))
                .onChange(on -> change(() -> layer.additive = on));

        Panel maskRow = body.add(Panel.row());
        TextField mask = maskRow.add(new TextField().text(layer.mask));
        mask.placeholder(Language.text("editor.anim.maske"));
        mask.grow = 1.0f;
        maskRow.add(new Button("OK").onPress(() -> change(() -> layer.mask = mask.text().trim())));

        body.gap(8.0f);
        body.add(new Label(Language.text("editor.anim.modell")));
        Panel modelRow = body.add(Panel.row());
        TextField model = modelRow.add(new TextField().text(graph.model));
        model.grow = 1.0f;
        modelRow.add(new Button(Language.text("editor.zl.laden")).onPress(() -> {
            gui.focus(null);
            snapshot(null);
            graph.model = model.text().trim();
            unsaved = true;

            if (preview) {
                respawn();
            } else {
                message = Language.text("editor.anim.modell.welt");
            }
        }));

        Panel adoptRow = body.add(Panel.row());
        TextField adopt = adoptRow.add(new TextField());
        adopt.placeholder(Language.text("editor.anim.aufnahme.datei"));
        adopt.grow = 1.0f;
        adoptRow.add(new Button("+").onPress(() -> {
            String path = adopt.text().trim();

            if (!path.isEmpty()) {
                gui.focus(null);
                change(() -> graph.adopt.add(path));
            }
        }));

        for (String source : graph.adopt) {
            Panel row = body.add(Panel.row());
            Label label = row.add(new Label(source));
            label.grow = 1.0f;
            row.add(new Button("-").onPress(() -> change(() -> graph.adopt.remove(source))));
        }

        if (graph.layers.size() > 1) {
            body.add(new Button(Language.text("editor.anim.ebene.loeschen")).onPress(() -> change(() -> {
                graph.layers.remove(layer);
                layerIndex = 0;
                view.layer(layer());
            })));
        }
    }

    private void fillParameters() {
        StringBuilder key = new StringBuilder();

        for (AnimationGraph.Parameter p : graph.parameters) {
            key.append(p.name).append(':').append(p.kind).append(';');
        }

        key.append(preview);

        if (key.toString().equals(paramsShown) || gui.typing() != null) {
            return;
        }

        paramsShown = key.toString();
        Panel body = left.body;
        body.clear();
        liveInfo = body.add(new Label(""));
        body.add(new Label(Language.text(preview ? "editor.anim.figur.vorschau" : "editor.anim.figur.welt")).tint(gui.theme.textOff).wrap());
        linkInfo = body.add(new Button(Language.text("editor.anim.verbinden")).onPress(() -> editor.attachGraph(figure, name)));
        linkInfo.tip(Language.text("editor.anim.verbinden.tipp"));
        linkInfo.visible = false;
        steer = body.add(new Checkbox(Language.text("editor.anim.steuern")).checked(steering));
        steer.tip(Language.text("editor.anim.steuern.tipp"));
        steer.onChange(on -> steering = on);
        body.add(new Label(Language.text("editor.anim.parameter")));

        for (AnimationGraph.Parameter p : graph.parameters) {
            Panel row = body.add(Panel.row());

            switch (p.kind) {
                case "number" -> {
                    Slider slider = row.add(new Slider(p.name, p.low, p.high));
                    slider.value(live.getOrDefault(p.name, p.value));
                    slider.grow = 1.0f;
                    slider.onChange(value -> value(p.name, value));
                }
                case "flag" -> {
                    Checkbox box = row.add(new Checkbox(p.name).checked(live.getOrDefault(p.name, p.value) > 0.5f));
                    box.grow = 1.0f;
                    box.onChange(on -> value(p.name, on ? 1.0f : 0.0f));
                }
                default -> {
                    Label label = row.add(new Label(p.name));
                    label.grow = 1.0f;
                    row.add(new Button(Language.text("editor.anim.ausloesen")).onPress(() -> trigger(p.name)));
                }
            }
            row.add(new Button("-").onPress(() -> change(() -> {
                graph.parameters.remove(p);
                live.remove(p.name);
            })));
        }

        Panel adding = body.add(Panel.row());
        TextField field = adding.add(new TextField());
        field.placeholder(Language.text("editor.anim.parameter.name"));
        field.grow = 1.0f;
        Dropdown kind = adding.add(new Dropdown(""));
        kind.addKey("editor.anim.zahl").addKey("editor.anim.schalter").addKey("editor.anim.ausloeser.art");
        kind.prefWidth = 120.0f;
        adding.add(new Button("+").onPress(() -> {
            String wanted = field.text().trim().replaceAll("\\s+", "_").toLowerCase(Locale.ROOT);
            gui.focus(null);

            if (wanted.isEmpty() || graph.parameter(wanted) != null) {
                return;
            }
            change(() -> graph.parameters.add(new AnimationGraph.Parameter(wanted, AnimationGraph.PARAMETER_KINDS[kind.selected()])));
        }));
    }

    private static String number(float value) {
        String text = String.format(Locale.ROOT, "%.3f", value);

        while (text.endsWith("0") && !text.endsWith(".0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    private static float parse(String text, float fallback) {
        try {
            return Float.parseFloat(text.trim().replace(',', '.'));
        } catch (NumberFormatException broken) {
            return fallback;
        }
    }
}
