package com.example.engine.editor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.example.engine.Game;
import com.example.engine.Key;
import com.example.engine.assets.Resources;
import com.example.engine.math.Vertex;
import com.example.engine.model.Actor;
import com.example.engine.scene.Decal;
import com.example.engine.scene.Light;
import com.example.engine.scene.Node;
import com.example.engine.ui.Input;
import com.example.engine.ui.Language;
import com.example.engine.ui.Text;
import com.example.engine.world.Emitter;
import com.example.engine.world.Player;
import com.example.engine.world.WorldFile;

public class Editor extends Game {
    public enum Tool { NONE, MOVE, TURN, SIZE }

    private static final float[][] AXIS_COLORS = {
            { 0.95f, 0.32f, 0.30f, 1.0f }, { 0.40f, 0.85f, 0.35f, 1.0f }, { 0.35f, 0.55f, 1.0f, 1.0f } };
    private static final float[] SELECTED = { 1.0f, 0.78f, 0.35f, 1.0f };
    private static final float[] MARK = { 0.85f, 0.88f, 0.95f, 0.85f };
    private static final float[] LIGHT = { 1.0f, 0.9f, 0.4f, 0.95f };
    private static final float[] SPAWN = { 0.4f, 0.9f, 0.5f, 0.95f };
    private static final float[] ZONE = { 1.0f, 0.6f, 0.2f, 0.8f };
    private static final float MARKER = 0.35f;
    private static final float GRID = 0.25f;
    private static final float TURN_STEP = 15.0f;
    private static final float SIZE_STEP = 0.1f;

    private final String worldName;
    private final Map<Integer, List<Object>> made = new HashMap<>();
    private final Lens lens = new Lens();
    private final float[] screen = new float[3];
    private final float[] other = new float[3];

    private WorldDocument doc;
    private EditorPanels panels;
    private int selected = -1;
    private Tool tool = Tool.NONE;
    private int axis = -1;
    private boolean snap = true;
    private boolean dragging;
    private boolean playing;
    private boolean looking;
    private Player player;
    private int builtVersion = -1;
    private float rebuildIn;
    private float speed = 6.0f;
    private String message = "";
    private String error;
    private Vertex start = new Vertex(0.0f, 1.0f, 5.0f);

    private float toolMouseX;
    private float toolMouseY;
    private Vertex toolPosition;
    private Vertex toolTurn;
    private Vertex toolSize;
    private Vertex toolHit;
    private int toolLines;
    private final List<Vertex> toolStarts = new ArrayList<>();

    public Editor(String worldName) {
        super("AGEJ Welteneditor - " + worldName, 1600, 900);
        this.worldName = worldName.endsWith(".world") ? worldName.substring(0, worldName.length() - 6) : worldName;
    }

    public WorldDocument document() {
        return doc;
    }

    public String worldName() {
        return worldName;
    }

    public WorldDocument.Entry selection() {
        return selected < 0 ? null : doc.entryAt(selected);
    }

    public Tool tool() {
        return tool;
    }

    public int axis() {
        return axis;
    }

    public boolean snapping() {
        return snap != (key(Key.CONTROL) || key(Key.RIGHT_CONTROL));
    }

    public boolean playing() {
        return playing;
    }

    public String message() {
        return message;
    }

    public String error() {
        return error;
    }

    @Override
    protected void start() {
        Language.bundle("editor");
        doc = WorldDocument.parse(readWorld());
        panels = new EditorPanels(this, gui);
        gui.paintUnder(this::paint);
        rebuild();
        camera.position(start.x, start.y + 3.0f, start.z + 6.0f);
        camera.look(-90.0f, -20.0f);
        input.cursorFree(true);
    }

    @Override
    protected void update(float dt) {
        if (pressed(Key.F5)) {
            play(!playing);
        }

        if (playing) {
            if (pressed(Key.ESCAPE)) {
                play(false);
                return;
            }
            lookAround(player);
            panels.refresh();
            return;
        }

        lens.update(camera, gui.screenWidth(), gui.screenHeight());
        fly(dt);

        shortcuts(gui.typing() == null && !looking);

        if (tool != Tool.NONE) {
            drive();
        } else {
            click();
        }

        if (doc.version() != builtVersion && tool == Tool.NONE) {
            rebuildIn -= dt;

            if (rebuildIn <= 0.0f) {
                rebuild();
            }
        } else {
            rebuildIn = 0.15f;
        }

        panels.refresh();
    }

    @Override
    protected void fixedUpdate(float dt) {
        if (playing) {
            walk(player);
            simulate(dt);
        }
    }

    @Override
    protected void stop() {
        if (doc != null && doc.changed()) {
            Path backup = dataFolder().resolve("editor-sicherung").resolve(worldName + ".world");
            write(backup);
            System.out.println("Ungespeicherte Aenderungen gesichert: " + backup.toAbsolutePath());
        }
    }

    @Override
    protected void worldChanged(String name) {
        if (!name.equals(worldName)) {
            return;
        }

        String text = readWorld();

        if (text.equals(doc.text())) {
            return;
        }
        if (doc.changed()) {
            message = Language.text("editor.aussen.konflikt");
            return;
        }

        doc = WorldDocument.parse(text);
        selected = -1;
        builtVersion = -1;
        message = Language.text("editor.aussen.geladen");
    }

    public void select(WorldDocument.Entry entry) {
        cancelTool();
        selected = entry == null ? -1 : entry.line;
    }

    public void save() {
        Path target = target();

        if (write(target)) {
            doc.saved();
            message = Language.text("editor.gespeichert", target.getFileName());
        }
    }

    public void undo() {
        cancelTool();

        if (doc.undo()) {
            keepSelection();
            message = Language.text("editor.zurueck");
        }
    }

    public void redo() {
        cancelTool();

        if (doc.redo()) {
            keepSelection();
            message = Language.text("editor.wieder");
        }
    }

    public void toggleSnap() {
        snap = !snap;
    }

    public void remove() {
        WorldDocument.Entry entry = selection();

        if (entry != null) {
            cancelTool();
            doc.remove(entry);
            selected = -1;
        }
    }

    public void duplicate() {
        WorldDocument.Entry entry = selection();

        if (entry != null) {
            cancelTool();
            selected = doc.duplicate(entry, 1.0f, 0.0f);
        }
    }

    public void apply(WorldDocument.Entry entry, List<String> lines) {
        cancelTool();
        doc.replaceEntry(entry, lines);
        selected = lines.isEmpty() ? -1 : entry.line;
    }

    public void focus() {
        WorldDocument.Entry entry = selection();
        Vertex at = entry == null ? null : doc.position(entry);

        if (at != null) {
            Vertex back = camera.forward().mul(-6.0f);
            camera.position(at.x + back.x, at.y + back.y + 1.0f, at.z + back.z);
        }
    }

    public void add(String kind) {
        cancelTool();
        Vertex at = placeAhead();
        String x = WorldDocument.format(at.x);
        String y = WorldDocument.format(at.y);
        String z = WorldDocument.format(at.z);

        doc.begin();

        switch (kind) {
            case "wuerfel":
                define("mesh editor_wuerfel cube", "material editor_grau 0.7 0.7 0.7 0.0 0.6");
                selected = doc.append("object editor_wuerfel editor_grau " + x + " " + WorldDocument.format(at.y + 0.5f)
                        + " " + z + " wuerfel" + doc.entries().size());
                break;
            case "kugel":
                define("mesh editor_kugel sphere 16 24", "material editor_grau 0.7 0.7 0.7 0.0 0.6");
                selected = doc.append("object editor_kugel editor_grau " + x + " " + WorldDocument.format(at.y + 0.5f)
                        + " " + z + " kugel" + doc.entries().size());
                break;
            case "licht":
                selected = doc.append("light " + x + " " + WorldDocument.format(at.y + 2.0f) + " " + z + " 1.0 0.85 0.6 8.0");
                break;
            default:
                selected = doc.append("spawn " + x + " " + y + " " + z);
                break;
        }
        doc.commit();
    }

    public void play(boolean on) {
        cancelTool();

        if (on == playing) {
            return;
        }

        playing = on;
        rebuild();
        panels.show(!on);

        if (on) {
            player = world.player(new Player(start.x, start.y, start.z));
            input.cursorFree(false);
            message = Language.text("editor.spielt");
        } else {
            player = null;
            input.cursorFree(true);
            message = "";
        }
    }

    @Override
    protected void settle() {
    }

    private void rebuild() {
        made.clear();

        try {
            WorldFile file = new WorldFile().made(this::remember);
            file.loadText(world, doc.text());
            start = file.playerStart();
            error = null;
        } catch (RuntimeException failure) {
            error = failure.getMessage();
        }

        builtVersion = doc.version();
        bake();
    }

    private void remember(int line, Object thing) {
        made.computeIfAbsent(line - 1, key -> new ArrayList<>()).add(thing);
    }

    private void keepSelection() {
        if (selected >= doc.size() || selected >= 0 && doc.entryAt(selected) == null) {
            selected = -1;
        }
    }

    private void define(String mesh, String material) {
        String meshName = mesh.split("\\s+")[1];
        String materialName = material.split("\\s+")[1];

        if (!doc.meshes().contains(meshName)) {
            doc.append(mesh);
        }
        if (!doc.materials().contains(materialName)) {
            doc.append(material);
        }
    }

    private Vertex placeAhead() {
        Vertex forward = camera.forward();
        Vertex ground = Lens.onPlane(camera.position, forward, 0.0f);

        if (ground != null && ground.distance(camera.position) < 40.0f) {
            return snapped(ground);
        }
        return snapped(camera.position.add(forward.mul(6.0f)));
    }

    private Vertex snapped(Vertex v) {
        return new Vertex(Math.round(v.x / GRID) * GRID, Math.round(v.y / GRID) * GRID, Math.round(v.z / GRID) * GRID);
    }

    private void fly(float dt) {
        boolean wanted = input.mouseDown(Input.MOUSE_RIGHT) && tool == Tool.NONE && (looking || !gui.overUi());

        if (wanted != looking) {
            looking = wanted;
            input.cursorFree(!wanted);
        }
        if (!looking) {
            if (input.scroll() != 0.0f && !gui.overUi()) {
                camera.position = camera.position.add(camera.forward().mul(input.scroll() * speed * 0.15f));
            }
            return;
        }

        turnCamera();

        if (input.scroll() != 0.0f) {
            speed = Math.max(0.5f, Math.min(80.0f, speed * (input.scroll() > 0.0f ? 1.25f : 0.8f)));
        }

        float fast = key(Key.SHIFT) ? 3.0f : 1.0f;
        Vertex forward = camera.forward();
        Vertex right = camera.right();
        Vertex move = new Vertex();

        if (key(Key.W)) move = move.add(forward);
        if (key(Key.S)) move = move.subtract(forward);
        if (key(Key.D)) move = move.add(right);
        if (key(Key.A)) move = move.subtract(right);
        if (key(Key.E)) move = move.add(new Vertex(0.0f, 1.0f, 0.0f));
        if (key(Key.Q)) move = move.subtract(new Vertex(0.0f, 1.0f, 0.0f));

        if (move.lengthSquared() > 0.0f) {
            camera.position = camera.position.add(move.normalize().mul(speed * fast * dt));
        }
    }

    private void shortcuts(boolean allowed) {
        boolean control = key(Key.CONTROL) || key(Key.RIGHT_CONTROL);
        boolean g = pressed(Key.G);
        boolean r = pressed(Key.R);
        boolean s = pressed(Key.S);
        boolean f = pressed(Key.F);
        boolean d = pressed(Key.D);
        boolean x = pressed(Key.X);
        boolean y = pressed(Key.Y);
        boolean z = pressed(Key.Z);
        boolean enter = pressed(Key.ENTER);
        boolean escape = pressed(Key.ESCAPE);
        boolean delete = pressed(Key.DELETE);

        if (!allowed) {
            return;
        }

        if (control) {
            if (s) save();
            if (z) undo();
            if (y) redo();
            if (d) duplicate();
            return;
        }

        if (tool != Tool.NONE) {
            if (x) setAxis(0);
            if (y) setAxis(1);
            if (z) setAxis(2);
            if (enter) confirmTool();
            if (escape) cancelTool();
            return;
        }

        if (g) beginTool(Tool.MOVE, -1);
        if (r) beginTool(Tool.TURN, 1);
        if (s) beginTool(Tool.SIZE, -1);
        if (f) focus();
        if (delete) remove();
        if (escape) select(null);
    }

    private void setAxis(int wanted) {
        axis = axis == wanted && tool != Tool.TURN ? -1 : wanted;
        toolHit = null;
    }

    private void click() {
        boolean down = input.mouseDown(Input.MOUSE_LEFT);

        if (!down || looking || gui.overUi() || !pressedMouse()) {
            return;
        }

        int handle = handleUnderMouse();

        if (handle >= 0) {
            beginTool(Tool.MOVE, handle);
            dragging = true;
            return;
        }
        select(pick());
    }

    private boolean pressedMouse() {
        return input.lastButton() == Input.MOUSE_LEFT;
    }

    private void beginTool(Tool wanted, int wantedAxis) {
        WorldDocument.Entry entry = selection();

        if (entry == null || doc.position(entry) == null || wanted != Tool.MOVE && !entry.turns()) {
            return;
        }

        if (tool != Tool.NONE) {
            doc.rollback();
        }

        tool = wanted;
        axis = wantedAxis;
        toolMouseX = mouseX();
        toolMouseY = mouseY();
        toolPosition = doc.position(entry);
        toolTurn = doc.rotation(entry);
        toolSize = doc.scale(entry);
        toolHit = null;
        toolLines = doc.size();
        toolStarts.clear();

        for (Object thing : made.getOrDefault(entry.line, List.of())) {
            toolStarts.add(placeOf(thing));
        }
        doc.begin();
    }

    private void drive() {
        WorldDocument.Entry entry = selection();

        if (entry == null) {
            cancelTool();
            return;
        }

        if (dragging && !input.mouseDown(Input.MOUSE_LEFT)) {
            confirmTool();
            return;
        }
        if (!dragging && input.lastButton() == Input.MOUSE_LEFT) {
            confirmTool();
            return;
        }
        if (input.lastButton() == Input.MOUSE_RIGHT) {
            cancelTool();
            return;
        }

        switch (tool) {
            case MOVE -> move(entry);
            case TURN -> turn(entry);
            case SIZE -> size(entry);
            default -> {
            }
        }
    }

    private void move(WorldDocument.Entry entry) {
        Vertex ray = lens.ray(mouseX(), mouseY());
        Vertex target;

        if (axis >= 0) {
            Vertex direction = axisVector(axis);
            Vertex startRay = lens.ray(toolMouseX, toolMouseY);
            float from = Lens.alongAxis(lens.eye, startRay, toolPosition, direction);
            float now = Lens.alongAxis(lens.eye, ray, toolPosition, direction);
            float step = now - from;

            if (snapping()) {
                float base = component(toolPosition, axis);
                step = Math.round((base + step) / GRID) * GRID - base;
            }
            target = toolPosition.add(direction.mul(step));
        } else {
            Vertex hit = Lens.onPlane(lens.eye, ray, toolPosition.y);

            if (toolHit == null) {
                toolHit = Lens.onPlane(lens.eye, lens.ray(toolMouseX, toolMouseY), toolPosition.y);
            }
            if (hit == null || toolHit == null) {
                return;
            }

            target = toolPosition.add(hit.subtract(toolHit));

            if (snapping()) {
                target = new Vertex(Math.round(target.x / GRID) * GRID, target.y, Math.round(target.z / GRID) * GRID);
            }
        }

        doc.move(entry, target.x, target.y, target.z);
        Vertex delta = target.subtract(toolPosition);
        List<Object> things = made.getOrDefault(entry.line, List.of());

        for (int i = 0; i < things.size() && i < toolStarts.size(); i++) {
            place(things.get(i), toolStarts.get(i).add(delta));
        }
    }

    private void turn(WorldDocument.Entry entry) {
        float angle = (mouseX() - toolMouseX) * 0.5f;

        if (snapping()) {
            angle = Math.round(angle / TURN_STEP) * TURN_STEP;
        }

        int around = axis < 0 ? 1 : axis;
        Vertex turned = new Vertex(toolTurn.x + (around == 0 ? angle : 0.0f), toolTurn.y + (around == 1 ? angle : 0.0f),
                toolTurn.z + (around == 2 ? angle : 0.0f));

        doc.rotate(entry, turned.x, turned.y, turned.z);
        entry = selection();

        for (Object thing : made.getOrDefault(entry.line, List.of())) {
            if (thing instanceof Node node) {
                node.rotation(turned.x, turned.y, turned.z);
            } else if (thing instanceof Actor actor) {
                actor.rotation(turned.x, turned.y, turned.z);
            }
        }
    }

    private void size(WorldDocument.Entry entry) {
        if (!lens.project(toolPosition.x, toolPosition.y, toolPosition.z, screen)) {
            return;
        }

        float before = Math.max(distance(toolMouseX, toolMouseY, screen[0], screen[1]), 4.0f);
        float factor = distance(mouseX(), mouseY(), screen[0], screen[1]) / before;

        if (snapping()) {
            factor = Math.max(SIZE_STEP, Math.round(factor / SIZE_STEP) * SIZE_STEP);
        }

        Vertex sized = new Vertex(toolSize.x * (axis < 0 || axis == 0 ? factor : 1.0f),
                toolSize.y * (axis < 0 || axis == 1 ? factor : 1.0f), toolSize.z * (axis < 0 || axis == 2 ? factor : 1.0f));

        doc.scale(entry, sized.x, sized.y, sized.z);
        entry = selection();

        for (Object thing : made.getOrDefault(entry.line, List.of())) {
            if (thing instanceof Node node) {
                node.scale(sized.x, sized.y, sized.z);
            } else if (thing instanceof Actor actor) {
                actor.scale(sized.x, sized.y, sized.z);
            }
        }
    }

    private void confirmTool() {
        if (tool == Tool.NONE) {
            return;
        }

        boolean inserted = doc.size() != toolLines;
        doc.commit();
        tool = Tool.NONE;
        dragging = false;

        if (!inserted) {
            builtVersion = doc.version();
        }
    }

    private void cancelTool() {
        if (tool == Tool.NONE) {
            return;
        }

        doc.rollback();
        WorldDocument.Entry entry = selection();
        List<Object> things = entry == null ? List.of() : made.getOrDefault(entry.line, List.of());

        for (int i = 0; i < things.size() && i < toolStarts.size(); i++) {
            place(things.get(i), toolStarts.get(i));
        }
        if (entry != null && entry.turns()) {
            for (Object thing : things) {
                if (thing instanceof Node node) {
                    node.rotation(toolTurn.x, toolTurn.y, toolTurn.z).scale(toolSize.x, toolSize.y, toolSize.z);
                } else if (thing instanceof Actor actor) {
                    actor.rotation(toolTurn.x, toolTurn.y, toolTurn.z).scale(toolSize.x, toolSize.y, toolSize.z);
                }
            }
        }

        tool = Tool.NONE;
        dragging = false;
        builtVersion = doc.version();
    }

    private WorldDocument.Entry pick() {
        Vertex ray = lens.ray(mouseX(), mouseY());
        WorldDocument.Entry best = null;
        float nearest = Float.MAX_VALUE;

        for (WorldDocument.Entry entry : doc.entries()) {
            float hit = hit(entry, ray);

            if (hit >= 0.0f && hit < nearest) {
                nearest = hit;
                best = entry;
            }
        }
        return best;
    }

    private float hit(WorldDocument.Entry entry, Vertex ray) {
        float best = -1.0f;

        for (Object thing : made.getOrDefault(entry.line, List.of())) {
            List<Node> nodes = thing instanceof Node node ? List.of(node)
                    : thing instanceof Actor actor ? actor.parts() : List.of();

            for (Node node : nodes) {
                float t = Lens.hitBox(lens.eye, ray, node.box());

                if (t >= 0.0f && (best < 0.0f || t < best)) {
                    best = t;
                }
            }
        }

        if (best >= 0.0f) {
            return best;
        }

        Vertex at = doc.position(entry);
        return at == null ? -1.0f : Lens.hitSphere(lens.eye, ray, at, Math.max(MARKER, lens.scaleAt(at) * 0.25f));
    }

    private int handleUnderMouse() {
        WorldDocument.Entry entry = selection();
        Vertex at = entry == null ? null : doc.position(entry);

        if (at == null || !lens.project(at.x, at.y, at.z, screen)) {
            return -1;
        }

        float length = lens.scaleAt(at);

        for (int a = 0; a < 3; a++) {
            Vertex tip = at.add(axisVector(a).mul(length));

            if (lens.project(tip.x, tip.y, tip.z, other)
                    && distanceToSegment(mouseX(), mouseY(), screen[0], screen[1], other[0], other[1]) < 7.0f) {
                return a;
            }
        }
        return -1;
    }

    private void paint(Text text) {
        if (playing || doc == null) {
            return;
        }

        lens.update(camera, gui.screenWidth(), gui.screenHeight());
        WorldDocument.Entry chosen = selection();

        for (WorldDocument.Entry entry : doc.entries()) {
            Vertex at = doc.position(entry);

            if (at == null || !lens.project(at.x, at.y, at.z, screen) || screen[2] > 120.0f) {
                continue;
            }

            boolean isChosen = chosen != null && chosen.line == entry.line;
            float[] color = isChosen ? SELECTED : colorOf(entry.keyword);
            float size = isChosen ? 9.0f : 6.0f;
            text.rect(screen[0] - size * 0.5f, screen[1] - size * 0.5f, size, size, color);

            if (entry.keyword.equals("zone")) {
                zone(text, entry, isChosen ? SELECTED : ZONE);
            }
        }

        if (chosen != null) {
            outline(text, chosen);
            gizmo(text, chosen);
        }
    }

    private void outline(Text text, WorldDocument.Entry entry) {
        for (Object thing : made.getOrDefault(entry.line, List.of())) {
            List<Node> nodes = thing instanceof Node node ? List.of(node)
                    : thing instanceof Actor actor ? actor.parts() : List.of();

            for (Node node : nodes) {
                box(text, node.box(), SELECTED);
            }
        }
    }

    private void gizmo(Text text, WorldDocument.Entry entry) {
        Vertex at = doc.position(entry);

        if (at == null || !lens.project(at.x, at.y, at.z, screen)) {
            return;
        }

        float length = lens.scaleAt(at);

        for (int a = 0; a < 3; a++) {
            if (tool != Tool.NONE && axis >= 0 && axis != a) {
                continue;
            }

            Vertex direction = axisVector(a);
            float reach = tool != Tool.NONE && axis == a ? 1000.0f : length;
            Vertex from = tool != Tool.NONE && axis == a ? at.subtract(direction.mul(reach)) : at;
            Vertex tip = at.add(direction.mul(reach));
            segment(text, from, tip, AXIS_COLORS[a], 2.5f);

            if (lens.project(tip.x, tip.y, tip.z, other) && reach == length) {
                text.rect(other[0] - 4.0f, other[1] - 4.0f, 8.0f, 8.0f, AXIS_COLORS[a]);
            }
        }
    }

    private void zone(Text text, WorldDocument.Entry entry, float[] color) {
        String[] word = doc.line(entry.line).trim().split("\\s+");

        if (word.length < 8) {
            return;
        }

        try {
            float cx = Float.parseFloat(word[2]), cy = Float.parseFloat(word[3]), cz = Float.parseFloat(word[4]);
            float hx = Float.parseFloat(word[5]), hy = Float.parseFloat(word[6]), hz = Float.parseFloat(word[7]);
            box(text, new float[] { cx - hx, cy - hy, cz - hz, cx + hx, cy + hy, cz + hz }, color);
        } catch (NumberFormatException broken) {
            text.rect(0.0f, 0.0f, 0.0f, 0.0f, color);
        }
    }

    private void box(Text text, float[] b, float[] color) {
        for (int i = 0; i < 12; i++) {
            int[] edge = EDGES[i];
            Vertex p = corner(b, edge[0]);
            Vertex q = corner(b, edge[1]);
            segment(text, p, q, color, 1.5f);
        }
    }

    private static final int[][] EDGES = { { 0, 1 }, { 2, 3 }, { 4, 5 }, { 6, 7 }, { 0, 2 }, { 1, 3 }, { 4, 6 },
            { 5, 7 }, { 0, 4 }, { 1, 5 }, { 2, 6 }, { 3, 7 } };

    private static Vertex corner(float[] b, int c) {
        return new Vertex(b[(c & 1) == 0 ? 0 : 3], b[(c & 2) == 0 ? 1 : 4], b[(c & 4) == 0 ? 2 : 5]);
    }

    private void segment(Text text, Vertex from, Vertex to, float[] color, float thickness) {
        Vertex a = from;
        Vertex b = to;
        float da = depth(a);
        float db = depth(b);

        if (da < 0.1f && db < 0.1f) {
            return;
        }
        if (da < 0.1f) {
            a = a.add(b.subtract(a).mul((0.1f - da) / (db - da)));
        } else if (db < 0.1f) {
            b = b.add(a.subtract(b).mul((0.1f - db) / (da - db)));
        }

        if (lens.project(a.x, a.y, a.z, screen) && lens.project(b.x, b.y, b.z, other)) {
            text.line(screen[0], screen[1], other[0], other[1], thickness, color);
        }
    }

    private float depth(Vertex p) {
        return p.subtract(lens.eye).dot(lens.forward);
    }

    private static float[] colorOf(String keyword) {
        return switch (keyword) {
            case "light", "spot", "fire" -> LIGHT;
            case "spawn", "player" -> SPAWN;
            case "zone" -> ZONE;
            default -> MARK;
        };
    }

    private static Vertex placeOf(Object thing) {
        if (thing instanceof Node node) return node.position.copy();
        if (thing instanceof Actor actor) return actor.position.copy();
        if (thing instanceof Light light) return light.position.copy();
        if (thing instanceof Decal decal) return decal.position.copy();
        if (thing instanceof Emitter emitter) return emitter.position.copy();
        return new Vertex();
    }

    private static void place(Object thing, Vertex at) {
        if (thing instanceof Node node) {
            node.position(at.x, at.y, at.z);
        } else if (thing instanceof Actor actor) {
            actor.position(at.x, at.y, at.z);
        } else if (thing instanceof Light light) {
            light.position = at.copy();
        } else if (thing instanceof Decal decal) {
            decal.position(at.x, at.y, at.z);
        } else if (thing instanceof Emitter emitter) {
            emitter.position = at.copy();
        }
    }

    private static Vertex axisVector(int axis) {
        return new Vertex(axis == 0 ? 1.0f : 0.0f, axis == 1 ? 1.0f : 0.0f, axis == 2 ? 1.0f : 0.0f);
    }

    private static float component(Vertex v, int axis) {
        return axis == 0 ? v.x : axis == 1 ? v.y : v.z;
    }

    private float mouseX() {
        return input.mouseX() * window.pixelRatio() / gui.scale();
    }

    private float mouseY() {
        return input.mouseY() * window.pixelRatio() / gui.scale();
    }

    private static float distance(float ax, float ay, float bx, float by) {
        return (float) Math.hypot(ax - bx, ay - by);
    }

    private static float distanceToSegment(float px, float py, float ax, float ay, float bx, float by) {
        float dx = bx - ax;
        float dy = by - ay;
        float length = dx * dx + dy * dy;
        float t = length < 1e-6f ? 0.0f : Math.max(0.0f, Math.min(1.0f, ((px - ax) * dx + (py - ay) * dy) / length));
        return distance(px, py, ax + dx * t, ay + dy * t);
    }

    private String readWorld() {
        String path = "/worlds/" + worldName + ".world";

        try (InputStream in = Resources.open(path)) {
            if (in != null) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException unreadable) {
            message = Language.text("editor.unlesbar", path);
        }
        return "sky 0.62 0.72 0.85  0.25 0.45 0.80  0.30 0.28 0.25\n"
                + "sun -0.4 -1.0 -0.3 3.0\n"
                + "mesh boden plane 40.0 20\n"
                + "material gras 0.35 0.5 0.25 0.0 0.9\n"
                + "object boden gras 0.0 0.0 0.0 boden\n"
                + "collider box 20.0 0.05 20.0\n"
                + "player 0.0 0.0 4.0\n";
    }

    public Path target() {
        Path source = Resources.target("/worlds/" + worldName + ".world");
        return source != null ? source : dataFolder().resolve("welten").resolve(worldName + ".world");
    }

    private boolean write(Path file) {
        try {
            Path folder = file.toAbsolutePath().getParent();

            if (folder != null) {
                Files.createDirectories(folder);
            }
            Files.writeString(file, doc.text(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException failure) {
            error = Language.text("editor.nicht.gespeichert", failure.getMessage());
            return false;
        }
    }
}
