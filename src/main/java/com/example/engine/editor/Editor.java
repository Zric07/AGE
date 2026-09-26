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
import com.example.engine.cinema.Cutscene;
import com.example.engine.math.Vertex;
import com.example.engine.model.Actor;
import com.example.engine.render.Camera;
import com.example.engine.scene.Decal;
import com.example.engine.scene.Light;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.TerrainBrush;
import com.example.engine.ui.Input;
import com.example.engine.ui.Language;
import com.example.engine.ui.Text;
import com.example.engine.world.Emitter;
import com.example.engine.world.Player;
import com.example.engine.world.Prefab;
import com.example.engine.world.WorldFile;
import com.example.engine.world.WorldSyntax;

public class Editor extends Game {
    public enum Tool { NONE, MOVE, TURN, SIZE }

    public enum Mode { SELECT, TERRAIN }

    private static final float[][] AXIS_COLORS = {
            { 0.95f, 0.32f, 0.30f, 1.0f }, { 0.40f, 0.85f, 0.35f, 1.0f }, { 0.35f, 0.55f, 1.0f, 1.0f } };
    private static final float[] SELECTED = { 1.0f, 0.78f, 0.35f, 1.0f };
    private static final float[] ALSO = { 1.0f, 0.9f, 0.6f, 0.75f };
    private static final float[] MARK = { 0.85f, 0.88f, 0.95f, 0.85f };
    private static final float[] LIGHT = { 1.0f, 0.9f, 0.4f, 0.95f };
    private static final float[] SPAWN = { 0.4f, 0.9f, 0.5f, 0.95f };
    private static final float[] ZONE = { 1.0f, 0.6f, 0.2f, 0.8f };
    private static final float[] BOX = { 0.55f, 0.75f, 1.0f, 0.18f };
    private static final float[] BOX_EDGE = { 0.55f, 0.75f, 1.0f, 0.9f };
    private static final float[] BRUSH = { 1.0f, 1.0f, 1.0f, 0.85f };
    private static final float[] BRUSH_INNER = { 1.0f, 0.85f, 0.4f, 0.6f };
    private static final float MARKER = 0.35f;
    private static final float GRID = 0.25f;
    private static final float TURN_STEP = 15.0f;
    private static final float SIZE_STEP = 0.1f;
    private static final float DRAG = 5.0f;

    private static final class Target {
        final int ordinal;
        final String keyword;
        final Vertex position;
        final Vertex turn;
        final Vertex size;
        final List<Object> things;
        final List<Vertex> starts = new ArrayList<>();

        Target(int ordinal, WorldDocument doc, WorldDocument.Entry entry, List<Object> things) {
            this.ordinal = ordinal;
            this.keyword = entry.keyword;
            this.position = doc.position(entry);
            this.turn = doc.rotation(entry);
            this.size = doc.scale(entry);
            this.things = things;

            for (Object thing : things) {
                starts.add(placeOf(thing));
            }
        }
    }

    private record StrokeChange(TerrainBrush.Stroke stroke) implements WorldDocument.Undoable {
        @Override
        public void undo() {
            stroke.undo();
        }

        @Override
        public void redo() {
            stroke.redo();
        }
    }

    private final String worldName;
    private final Map<Integer, List<Object>> made = new HashMap<>();
    private final Lens lens = new Lens();
    private final float[] screen = new float[3];
    private final float[] other = new float[3];
    private final List<Integer> chosen = new ArrayList<>();
    private final List<Target> targets = new ArrayList<>();
    private final TerrainBrush brush = new TerrainBrush();
    private final Thumbnails thumbnails = new Thumbnails();

    private WorldDocument doc;
    private EditorPanels panels;
    private Mode mode = Mode.SELECT;
    private Tool tool = Tool.NONE;
    private int axis = -1;
    private boolean snap = true;
    private boolean dragging;
    private boolean playing;
    private boolean looking;
    private boolean pressing;
    private boolean boxing;
    private boolean sculpting;
    private float pressX;
    private float pressY;
    private WorldDocument.Entry pressed;
    private Player player;
    private int builtVersion = -1;
    private float rebuildIn;
    private float speed = 6.0f;
    private String message = "";
    private String error;
    private Vertex start = new Vertex(0.0f, 1.0f, 5.0f);
    private Vertex brushAt;
    private Cutscene preview;

    private float toolMouseX;
    private float toolMouseY;
    private Vertex toolPosition;
    private Vertex toolHit;
    private Vertex pivot;
    private int toolLines;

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
        List<WorldDocument.Entry> all = selected();
        return all.isEmpty() ? null : all.get(all.size() - 1);
    }

    public List<WorldDocument.Entry> selected() {
        List<WorldDocument.Entry> entries = doc.entries();
        List<WorldDocument.Entry> out = new ArrayList<>();

        for (int ordinal : chosen) {
            if (ordinal < entries.size()) {
                out.add(entries.get(ordinal));
            }
        }
        return out;
    }

    public boolean isSelected(WorldDocument.Entry entry) {
        return chosen.contains(ordinalOf(entry));
    }

    public Tool tool() {
        return tool;
    }

    public Mode mode() {
        return mode;
    }

    public int axis() {
        return axis;
    }

    public TerrainBrush brush() {
        return brush;
    }

    public Thumbnails thumbnails() {
        return thumbnails;
    }

    public boolean snapping() {
        return snap != (key(Key.CONTROL) || key(Key.RIGHT_CONTROL));
    }

    public boolean adding() {
        return key(Key.SHIFT) || key(Key.RIGHT_SHIFT);
    }

    public boolean playing() {
        return playing;
    }

    public boolean unsaved() {
        return doc.changed() || brush.edited();
    }

    public String message() {
        return message;
    }

    public String error() {
        return error;
    }

    public void message(String text) {
        message = text;
    }

    Scene scene() {
        return scene;
    }

    com.example.engine.ui.Gui gui() {
        return gui;
    }

    Camera camera() {
        return camera;
    }

    void preview(Cutscene shown) {
        preview = shown;
    }

    @Override
    protected void start() {
        Language.bundle("editor");
        doc = WorldDocument.parse(readWorld());
        thumbnails.init(renderer.shader());
        gui.text().images(thumbnails.texture());
        panels = new EditorPanels(this, gui);
        gui.paintUnder(this::paint);
        rebuild();
        camera.position(start.x, start.y + 3.0f, start.z + 6.0f);
        camera.look(-90.0f, -20.0f);
        input.cursorFree(true);
    }

    @Override
    protected void update(float dt) {
        thumbnails.work(2, window.width(), window.height());

        if (pressed(Key.F5)) {
            play(!playing);
        }

        if (playing) {
            if (pressed(Key.ESCAPE)) {
                play(false);
                return;
            }
            lookAround(player);
            panels.refresh(dt);
            return;
        }

        lens.update(camera, gui.screenWidth(), gui.screenHeight());

        if (preview == null) {
            fly(dt);
        }

        shortcuts(gui.typing() == null && !looking);

        if (mode == Mode.TERRAIN) {
            sculpt(dt);
        } else if (tool != Tool.NONE) {
            drive();
        } else {
            click();
        }

        if (doc.version() != builtVersion && tool == Tool.NONE && !sculpting) {
            rebuildIn -= dt;

            if (rebuildIn <= 0.0f) {
                rebuild();
            }
        } else {
            rebuildIn = 0.15f;
        }

        panels.refresh(dt);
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
        panels.close();
        thumbnails.destroy();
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
        chosen.clear();
        builtVersion = -1;
        message = Language.text("editor.aussen.geladen");
    }

    public void select(WorldDocument.Entry entry) {
        cancelTool();
        chosen.clear();

        if (entry != null) {
            chosen.add(ordinalOf(entry));
        }
    }

    public void choose(WorldDocument.Entry entry, boolean add) {
        if (!add) {
            select(entry);
            return;
        }
        if (entry == null) {
            return;
        }

        cancelTool();
        Integer ordinal = ordinalOf(entry);

        if (!chosen.remove(ordinal)) {
            chosen.add(ordinal);
        }
    }

    public void selectAll() {
        cancelTool();
        chosen.clear();

        for (int i = 0; i < doc.entries().size(); i++) {
            chosen.add(i);
        }
    }

    public void mode(Mode wanted) {
        cancelTool();
        endStroke();
        mode = wanted;

        if (wanted == Mode.TERRAIN && brush.terrain() == null) {
            message = Language.text("editor.gelaende.fehlt");
        }
    }

    public void save() {
        Path target = target();

        if (!saveTerrain(target)) {
            return;
        }
        if (write(target)) {
            doc.saved();
            message = Language.text("editor.gespeichert", target.getFileName());
        }
    }

    public void undo() {
        cancelTool();
        endStroke();

        if (doc.undo()) {
            keepSelection();
            message = Language.text("editor.zurueck");
        }
    }

    public void redo() {
        cancelTool();
        endStroke();

        if (doc.redo()) {
            keepSelection();
            message = Language.text("editor.wieder");
        }
    }

    public void toggleSnap() {
        snap = !snap;
    }

    public void remove() {
        List<WorldDocument.Entry> all = selected();

        if (all.isEmpty()) {
            return;
        }

        cancelTool();
        all.sort((a, b) -> Integer.compare(b.line, a.line));
        doc.begin();

        for (WorldDocument.Entry entry : all) {
            doc.remove(doc.entryAt(entry.line));
        }
        doc.commit();
        chosen.clear();
    }

    public void duplicate() {
        List<Integer> ordinals = new ArrayList<>(chosen);

        if (ordinals.isEmpty()) {
            return;
        }

        cancelTool();
        ordinals.sort(Integer::compare);
        doc.begin();

        for (int i = ordinals.size() - 1; i >= 0; i--) {
            List<WorldDocument.Entry> entries = doc.entries();

            if (ordinals.get(i) < entries.size()) {
                doc.duplicate(entries.get(ordinals.get(i)), 1.0f, 0.0f);
            }
        }
        doc.commit();
        chosen.clear();

        for (int i = 0; i < ordinals.size(); i++) {
            chosen.add(ordinals.get(i) + i + 1);
        }
    }

    public void apply(WorldDocument.Entry entry, List<String> lines) {
        cancelTool();
        int ordinal = ordinalOf(entry);
        doc.replaceEntry(entry, lines);
        chosen.clear();

        if (!lines.isEmpty() && doc.entryAt(entry.line) != null) {
            chosen.add(ordinal);
        }
    }

    public void focus() {
        Vertex at = center(selected());

        if (at != null) {
            Vertex back = camera.forward().mul(-6.0f - spread(selected()));
            camera.position(at.x + back.x, at.y + back.y + 1.0f, at.z + back.z);
        }
    }

    public void add(String kind) {
        cancelTool();
        Vertex at = placeAhead();
        String x = WorldDocument.format(at.x);
        String y = WorldDocument.format(at.y);
        String z = WorldDocument.format(at.z);
        int line;

        doc.begin();

        switch (kind) {
            case "wuerfel":
                define("mesh editor_wuerfel cube", "material editor_grau 0.7 0.7 0.7 0.0 0.6");
                line = doc.append("object editor_wuerfel editor_grau " + x + " " + WorldDocument.format(at.y + 0.5f)
                        + " " + z + " wuerfel" + doc.entries().size());
                break;
            case "kugel":
                define("mesh editor_kugel sphere 16 24", "material editor_grau 0.7 0.7 0.7 0.0 0.6");
                line = doc.append("object editor_kugel editor_grau " + x + " " + WorldDocument.format(at.y + 0.5f)
                        + " " + z + " kugel" + doc.entries().size());
                break;
            case "licht":
                line = doc.append("light " + x + " " + WorldDocument.format(at.y + 2.0f) + " " + z + " 1.0 0.85 0.6 8.0");
                break;
            default:
                line = doc.append("spawn " + x + " " + y + " " + z);
                break;
        }
        doc.commit();
        select(doc.entryAt(line));
    }

    public void place(String path) {
        cancelTool();
        String lower = path.toLowerCase(java.util.Locale.ROOT);
        Vertex at = placeAhead();
        String where = WorldDocument.format(at.x) + " " + WorldDocument.format(at.y) + " " + WorldDocument.format(at.z);
        String stem = stem(path);
        int line;

        if (lower.endsWith(".glb") || lower.endsWith(".gltf") || lower.endsWith(".fbx")) {
            line = doc.append("model " + path + " " + where + " " + stem + doc.entries().size());
        } else if (lower.endsWith(".prefab")) {
            line = doc.append("prefab " + stem + " " + where);
        } else if (lower.endsWith(".obj")) {
            doc.begin();
            define("mesh " + stem + " obj " + path, "material editor_grau 0.7 0.7 0.7 0.0 0.6");
            line = doc.append("object " + stem + " editor_grau " + where + " " + stem + doc.entries().size());
            doc.commit();
        } else {
            return;
        }

        select(doc.entryAt(line));
        message = Language.text("editor.eingefuegt", stem);
    }

    public void openSequence(String name) {
        panels.openSequence(name);
    }

    public boolean texture(String folder) {
        String material = materialName(selection());

        if (material == null) {
            message = Language.text("editor.textur.ohne");
            return false;
        }

        MaterialBlock block = MaterialBlock.find(doc, material);

        if (block == null) {
            return false;
        }

        block.texture(folder);
        block.write(doc);
        message = Language.text("editor.textur.gesetzt", folder, material);
        return true;
    }

    public String materialName(WorldDocument.Entry entry) {
        if (entry == null || !entry.keyword.equals("object")) {
            return null;
        }

        String[] word = WorldSyntax.words(doc.line(entry.line));
        return word.length > 2 ? word[2] : null;
    }

    public Material liveMaterial(WorldDocument.Entry entry) {
        if (entry == null) {
            return null;
        }

        for (Object thing : made.getOrDefault(entry.line, List.of())) {
            if (thing instanceof Node node) {
                return node.material;
            }
        }
        return null;
    }

    public void material(WorldDocument.Entry entry, MaterialBlock block) {
        Material live = liveMaterial(entry);
        int version = doc.version();
        doc.merging("material:" + block.name);
        block.write(doc);

        if (live != null && builtVersion == version) {
            block.apply(live);
            builtVersion = doc.version();
        }
    }

    public boolean savePrefab(String name) {
        String clean = name.trim().replaceAll("[^A-Za-z0-9_\\-]", "_");
        List<WorldDocument.Entry> all = selected();

        if (clean.isEmpty() || all.isEmpty()) {
            message = Language.text("editor.bauteil.name");
            return false;
        }

        Vertex middle = center(all);
        float bottom = Float.MAX_VALUE;

        for (WorldDocument.Entry entry : all) {
            Vertex at = doc.position(entry);

            if (at != null) {
                bottom = Math.min(bottom, at.y);
            }
        }

        Vertex origin = new Vertex(middle == null ? 0.0f : middle.x, bottom == Float.MAX_VALUE ? 0.0f : bottom,
                middle == null ? 0.0f : middle.z);
        List<String> body = new ArrayList<>();
        List<String> definitions = new ArrayList<>();
        all.sort((a, b) -> Integer.compare(a.line, b.line));

        for (WorldDocument.Entry entry : all) {
            String[] word = WorldSyntax.words(doc.line(entry.line));

            if (entry.keyword.equals("object") && word.length > 2) {
                definitions(word[1], word[2], definitions);
            }
            for (int i = entry.line; i < entry.end; i++) {
                body.add(doc.line(i).trim());
            }
        }

        List<String> lines = new ArrayList<>(definitions);
        lines.addAll(Prefab.place(body, new Vertex(-origin.x, -origin.y, -origin.z), 0.0f, 1.0f));
        Path file = prefabFile(clean);

        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, "# Bauteil " + clean + "\n" + String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        } catch (IOException failure) {
            error = Language.text("editor.nicht.gespeichert", failure.getMessage());
            return false;
        }

        thumbnails.forget("datei:" + Prefab.path(clean));
        doc.begin();

        for (int i = all.size() - 1; i >= 0; i--) {
            doc.remove(doc.entryAt(all.get(i).line));
        }

        int line = doc.append("prefab " + clean + " " + WorldDocument.format(origin.x) + " " + WorldDocument.format(origin.y)
                + " " + WorldDocument.format(origin.z));
        doc.commit();
        select(doc.entryAt(line));
        message = Language.text("editor.bauteil.gespeichert", file.getFileName());
        return true;
    }

    public void play(boolean on) {
        cancelTool();
        endStroke();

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

    void rebuildNow() {
        rebuild();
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

        brush.adopt(world.scene.terrain);
        builtVersion = doc.version();
        bake();
        panels.rebuilt();
    }

    private void remember(int line, Object thing) {
        made.computeIfAbsent(line - 1, key -> new ArrayList<>()).add(thing);
    }

    private void keepSelection() {
        int count = doc.entries().size();
        chosen.removeIf(ordinal -> ordinal >= count);
    }

    private int ordinalOf(WorldDocument.Entry entry) {
        List<WorldDocument.Entry> entries = doc.entries();

        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).line == entry.line) {
                return i;
            }
        }
        return -1;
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

    private void definitions(String mesh, String material, List<String> into) {
        for (int i = 0; i < doc.size(); i++) {
            String[] word = WorldSyntax.words(doc.line(i));

            if (word.length > 1 && word[0].equals("mesh") && word[1].equals(mesh) && !into.contains(doc.line(i).trim())) {
                into.add(doc.line(i).trim());
            }
        }

        MaterialBlock block = MaterialBlock.find(doc, material);

        if (block != null && !into.contains(block.lines().get(0))) {
            into.addAll(block.lines());
        }
    }

    private Path prefabFile(String name) {
        Path source = Resources.target(Prefab.path(name));
        return source != null ? source : dataFolder().resolve("bauteile").resolve(name + ".prefab");
    }

    private Vertex placeAhead() {
        Vertex forward = camera.forward();
        Terrain terrain = world.scene.terrain;

        if (terrain != null) {
            float t = terrain.map.raycast(camera.position, forward, 200.0f);

            if (t >= 0.0f && t < 60.0f) {
                return snapped(camera.position.add(forward.mul(t)));
            }
        }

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
                if (mode == Mode.TERRAIN && adding()) {
                    brush.radius = Math.max(0.5f, Math.min(80.0f, brush.radius * (input.scroll() > 0.0f ? 1.15f : 0.87f)));
                } else {
                    camera.position = camera.position.add(camera.forward().mul(input.scroll() * speed * 0.15f));
                }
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
        boolean a = pressed(Key.A);
        boolean t = pressed(Key.T);
        boolean enter = pressed(Key.ENTER);
        boolean escape = pressed(Key.ESCAPE);
        boolean delete = pressed(Key.DELETE);

        if (!allowed || looking) {
            return;
        }

        if (control) {
            if (s) save();
            if (z) undo();
            if (y) redo();
            if (d) duplicate();
            if (a && mode == Mode.SELECT) selectAll();
            return;
        }

        if (t) {
            mode(mode == Mode.TERRAIN ? Mode.SELECT : Mode.TERRAIN);
            return;
        }
        if (mode == Mode.TERRAIN) {
            if (escape) mode(Mode.SELECT);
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

        if (!pressing) {
            if (!down || looking || gui.overUi() || input.lastButton() != Input.MOUSE_LEFT) {
                return;
            }

            int handle = handleUnderMouse();

            if (handle >= 0) {
                beginTool(Tool.MOVE, handle);
                dragging = true;
                return;
            }

            pressing = true;
            boxing = false;
            pressX = mouseX();
            pressY = mouseY();
            pressed = pick();
            return;
        }

        float moved = distance(mouseX(), mouseY(), pressX, pressY);

        if (down) {
            if (moved > DRAG && !boxing) {
                if (pressed != null && isSelected(pressed) && !adding()) {
                    pressing = false;
                    toolMouseX = pressX;
                    toolMouseY = pressY;
                    beginTool(Tool.MOVE, -1);
                    toolMouseX = pressX;
                    toolMouseY = pressY;
                    dragging = true;
                } else {
                    boxing = true;
                }
            }
            return;
        }

        pressing = false;

        if (boxing) {
            boxing = false;
            boxSelect();
        } else {
            choose(pressed, adding());
        }
    }

    private void boxSelect() {
        float left = Math.min(pressX, mouseX());
        float right = Math.max(pressX, mouseX());
        float top = Math.min(pressY, mouseY());
        float bottom = Math.max(pressY, mouseY());

        if (!adding()) {
            chosen.clear();
        }

        List<WorldDocument.Entry> entries = doc.entries();

        for (int i = 0; i < entries.size(); i++) {
            Vertex at = doc.position(entries.get(i));

            if (at != null && lens.project(at.x, at.y, at.z, screen) && screen[0] >= left && screen[0] <= right
                    && screen[1] >= top && screen[1] <= bottom && !chosen.contains(i)) {
                chosen.add(i);
            }
        }
    }

    private void sculpt(float dt) {
        brushAt = null;
        Terrain terrain = brush.terrain();

        if (terrain == null || looking || gui.overUi() && !sculpting) {
            endStroke();
            return;
        }

        Vertex ray = lens.ray(mouseX(), mouseY());
        float t = terrain.map.raycast(lens.eye, ray, 2000.0f);

        if (t >= 0.0f) {
            brushAt = lens.eye.add(ray.mul(t));
        }

        boolean down = input.mouseDown(Input.MOUSE_LEFT);

        if (down && !sculpting && brushAt != null && input.lastButton() == Input.MOUSE_LEFT) {
            sculpting = brush.begin(brushAt.x, brushAt.z);
        }
        if (!down) {
            endStroke();
            return;
        }
        if (sculpting && brushAt != null) {
            TerrainBrush.Mode chosenMode = brush.mode;

            if (adding() && brush.mode == TerrainBrush.Mode.RAISE) {
                brush.mode = TerrainBrush.Mode.LOWER;
            } else if (adding() && brush.mode == TerrainBrush.Mode.LOWER) {
                brush.mode = TerrainBrush.Mode.RAISE;
            }
            brush.apply(brushAt.x, brushAt.z, Math.min(dt, 0.05f));
            brush.mode = chosenMode;
        }
    }

    private void endStroke() {
        if (!sculpting) {
            return;
        }

        sculpting = false;
        TerrainBrush.Stroke stroke = brush.end();

        if (stroke != null) {
            doc.external(new StrokeChange(stroke));
        }
    }

    private boolean saveTerrain(Path worldFile) {
        Terrain terrain = brush.terrain();

        if (terrain == null || !brush.edited()) {
            return true;
        }

        int line = -1;
        int after = -1;
        int paintLine = -1;

        for (int i = 0; i < doc.size(); i++) {
            String keyword = WorldSyntax.keyword(doc.line(i));

            if (keyword.equals("terrain")) {
                line = i;
                after = i;
            } else if (keyword.equals("terrainlayer")) {
                after = i;
            } else if (keyword.equals("terrainpaint")) {
                paintLine = i;
            }
        }

        if (line < 0) {
            return true;
        }

        Path folder = worldFile.toAbsolutePath().getParent();
        String heights = worldName + "_hoehe.png";
        String paint = worldName + "_farbe.png";

        try {
            float[] range = brush.saveHeights(folder.resolve(heights));
            brush.savePaint(folder.resolve(paint));
            String[] word = WorldSyntax.words(doc.line(line));
            String spacing = word.length > 2 ? word[2] : WorldDocument.format(terrain.map.spacing);

            doc.begin();
            doc.set(line, "terrain " + heights + " " + spacing + " " + WorldDocument.format(range[1]) + " "
                    + WorldDocument.format(range[0]));

            if (paintLine >= 0) {
                doc.set(paintLine, "terrainpaint " + paint);
            } else {
                doc.insert(after + 1, "terrainpaint " + paint);
            }
            doc.commit();
            brush.saved();
            return true;
        } catch (IOException failure) {
            error = Language.text("editor.nicht.gespeichert", failure.getMessage());
            return false;
        }
    }

    private void beginTool(Tool wanted, int wantedAxis) {
        List<WorldDocument.Entry> all = selected();
        boolean any = false;

        for (WorldDocument.Entry entry : all) {
            any |= doc.position(entry) != null && (wanted == Tool.MOVE || entry.turns() || all.size() > 1);
        }
        if (!any) {
            return;
        }

        if (tool != Tool.NONE) {
            doc.rollback();
        }

        targets.clear();

        for (WorldDocument.Entry entry : all) {
            if (doc.position(entry) != null) {
                targets.add(new Target(ordinalOf(entry), doc, entry, made.getOrDefault(entry.line, List.of())));
            }
        }

        tool = wanted;
        axis = wantedAxis;
        toolMouseX = mouseX();
        toolMouseY = mouseY();
        toolPosition = targets.get(targets.size() - 1).position;
        pivot = center(all);
        toolHit = null;
        toolLines = doc.size();
        doc.begin();
    }

    private void drive() {
        if (targets.isEmpty()) {
            cancelTool();
            return;
        }

        if (dragging && !input.mouseDown(Input.MOUSE_LEFT)) {
            confirmTool();
            return;
        }
        if (!dragging && input.lastButton() == Input.MOUSE_LEFT && !gui.overUi()) {
            confirmTool();
            return;
        }
        if (input.lastButton() == Input.MOUSE_RIGHT) {
            cancelTool();
            return;
        }

        switch (tool) {
            case MOVE -> move();
            case TURN -> turn();
            case SIZE -> size();
            default -> {
            }
        }
    }

    private WorldDocument.Entry entryOf(Target target) {
        List<WorldDocument.Entry> entries = doc.entries();
        return target.ordinal >= 0 && target.ordinal < entries.size() ? entries.get(target.ordinal) : null;
    }

    private void move() {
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

        Vertex delta = target.subtract(toolPosition);

        for (Target one : targets) {
            moveTarget(one, one.position.add(delta));
        }
    }

    private void moveTarget(Target one, Vertex to) {
        WorldDocument.Entry entry = entryOf(one);

        if (entry != null) {
            doc.move(entry, to.x, to.y, to.z);
        }

        Vertex delta = to.subtract(one.position);

        for (int i = 0; i < one.things.size() && i < one.starts.size(); i++) {
            place(one.things.get(i), one.starts.get(i).add(delta));
        }
    }

    private void turn() {
        float angle = (mouseX() - toolMouseX) * 0.5f;

        if (snapping()) {
            angle = Math.round(angle / TURN_STEP) * TURN_STEP;
        }

        int around = axis < 0 ? 1 : axis;

        for (Target one : targets) {
            Vertex turned = new Vertex(one.turn.x + (around == 0 ? angle : 0.0f), one.turn.y + (around == 1 ? angle : 0.0f),
                    one.turn.z + (around == 2 ? angle : 0.0f));
            WorldDocument.Entry entry = entryOf(one);

            if (entry != null && entry.turns()) {
                doc.rotate(entry, turned.x, turned.y, turned.z);

                if (!one.keyword.equals("prefab")) {
                    for (Object thing : one.things) {
                        if (thing instanceof Node node) {
                            node.rotation(turned.x, turned.y, turned.z);
                        } else if (thing instanceof Actor actor) {
                            actor.rotation(turned.x, turned.y, turned.z);
                        }
                    }
                }
            }
            if (targets.size() > 1) {
                moveTarget(one, pivot.add(spin(one.position.subtract(pivot), around, angle)));
            }
        }
    }

    private void size() {
        if (!lens.project(pivot.x, pivot.y, pivot.z, screen)) {
            return;
        }

        float before = Math.max(distance(toolMouseX, toolMouseY, screen[0], screen[1]), 4.0f);
        float factor = distance(mouseX(), mouseY(), screen[0], screen[1]) / before;

        if (snapping()) {
            factor = Math.max(SIZE_STEP, Math.round(factor / SIZE_STEP) * SIZE_STEP);
        }

        float fx = axis < 0 || axis == 0 ? factor : 1.0f;
        float fy = axis < 0 || axis == 1 ? factor : 1.0f;
        float fz = axis < 0 || axis == 2 ? factor : 1.0f;

        for (Target one : targets) {
            Vertex sized = new Vertex(one.size.x * fx, one.size.y * fy, one.size.z * fz);
            WorldDocument.Entry entry = entryOf(one);

            if (entry != null && entry.turns()) {
                doc.scale(entry, sized.x, sized.y, sized.z);

                if (!one.keyword.equals("prefab")) {
                    for (Object thing : one.things) {
                        if (thing instanceof Node node) {
                            node.scale(sized.x, sized.y, sized.z);
                        } else if (thing instanceof Actor actor) {
                            actor.scale(sized.x, sized.y, sized.z);
                        }
                    }
                }
            }
            if (targets.size() > 1) {
                Vertex offset = one.position.subtract(pivot);
                moveTarget(one, pivot.add(new Vertex(offset.x * fx, offset.y * fy, offset.z * fz)));
            }
        }
    }

    private static Vertex spin(Vertex v, int around, float degrees) {
        float c = (float) Math.cos(Math.toRadians(degrees));
        float s = (float) Math.sin(Math.toRadians(degrees));

        return switch (around) {
            case 0 -> new Vertex(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
            case 2 -> new Vertex(v.x * c - v.y * s, v.x * s + v.y * c, v.z);
            default -> new Vertex(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
        };
    }

    private void confirmTool() {
        if (tool == Tool.NONE) {
            return;
        }

        boolean rebuildNeeded = doc.size() != toolLines;

        for (Target one : targets) {
            rebuildNeeded |= one.keyword.equals("prefab") && tool != Tool.MOVE;
        }

        doc.commit();
        tool = Tool.NONE;
        dragging = false;

        if (!rebuildNeeded) {
            builtVersion = doc.version();
        }
    }

    private void cancelTool() {
        if (tool == Tool.NONE) {
            return;
        }

        doc.rollback();

        for (Target one : targets) {
            for (int i = 0; i < one.things.size() && i < one.starts.size(); i++) {
                place(one.things.get(i), one.starts.get(i));
            }
            if (!one.keyword.equals("prefab") && WorldSyntax.turns(one.keyword)) {
                for (Object thing : one.things) {
                    if (thing instanceof Node node) {
                        node.rotation(one.turn.x, one.turn.y, one.turn.z).scale(one.size.x, one.size.y, one.size.z);
                    } else if (thing instanceof Actor actor) {
                        actor.rotation(one.turn.x, one.turn.y, one.turn.z).scale(one.size.x, one.size.y, one.size.z);
                    }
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
            for (Node node : nodes(thing)) {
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

    private static List<Node> nodes(Object thing) {
        return thing instanceof Node node ? List.of(node) : thing instanceof Actor actor ? actor.parts() : List.of();
    }

    private int handleUnderMouse() {
        WorldDocument.Entry entry = selection();
        Vertex at = entry == null ? null : center(selected());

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
        if (preview != null) {
            preview.draw(text, gui.screenWidth(), gui.screenHeight(), gui.theme.scale);
            return;
        }
        if (playing || doc == null) {
            return;
        }

        lens.update(camera, gui.screenWidth(), gui.screenHeight());

        if (mode == Mode.TERRAIN) {
            ring(text);
            return;
        }

        WorldDocument.Entry primary = selection();

        for (WorldDocument.Entry entry : doc.entries()) {
            Vertex at = doc.position(entry);

            if (at == null || !lens.project(at.x, at.y, at.z, screen) || screen[2] > 120.0f) {
                continue;
            }

            boolean isChosen = isSelected(entry);
            boolean isPrimary = primary != null && primary.line == entry.line;
            float[] color = isPrimary ? SELECTED : isChosen ? ALSO : colorOf(entry.keyword);
            float size = isChosen ? 9.0f : 6.0f;
            text.rect(screen[0] - size * 0.5f, screen[1] - size * 0.5f, size, size, color);

            if (entry.keyword.equals("zone")) {
                zone(text, entry, isChosen ? SELECTED : ZONE);
            }
            if (isChosen) {
                outline(text, entry, isPrimary ? SELECTED : ALSO);
            }
        }

        if (primary != null) {
            gizmo(text);
        }

        if (boxing) {
            float left = Math.min(pressX, mouseX());
            float top = Math.min(pressY, mouseY());
            float wide = Math.abs(mouseX() - pressX);
            float tall = Math.abs(mouseY() - pressY);
            text.rect(left, top, wide, tall, BOX);
            text.outline(left, top, wide, tall, BOX_EDGE, 1.5f);
        }
    }

    private void ring(Text text) {
        Terrain terrain = brush.terrain();

        if (terrain == null || brushAt == null) {
            return;
        }

        circle(text, terrain, brush.radius, BRUSH, 2.0f);
        circle(text, terrain, brush.radius * Math.max(1.0f - brush.hardness, 0.05f), BRUSH_INNER, 1.2f);
    }

    private void circle(Text text, Terrain terrain, float radius, float[] color, float thickness) {
        int steps = 48;
        Vertex previous = null;

        for (int i = 0; i <= steps; i++) {
            double a = Math.PI * 2.0 * i / steps;
            float x = brushAt.x + (float) Math.cos(a) * radius;
            float z = brushAt.z + (float) Math.sin(a) * radius;
            Vertex point = new Vertex(x, terrain.height(x, z) + 0.05f, z);

            if (previous != null) {
                segment(text, previous, point, color, thickness);
            }
            previous = point;
        }
    }

    private void outline(Text text, WorldDocument.Entry entry, float[] color) {
        for (Object thing : made.getOrDefault(entry.line, List.of())) {
            for (Node node : nodes(thing)) {
                box(text, node.box(), color);
            }
        }
    }

    private void gizmo(Text text) {
        Vertex at = tool != Tool.NONE && pivot != null && targets.size() > 1 ? pivot : center(selected());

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
        String[] word = WorldSyntax.words(doc.line(entry.line));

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

    private Vertex center(List<WorldDocument.Entry> entries) {
        Vertex sum = new Vertex();
        int count = 0;

        for (WorldDocument.Entry entry : entries) {
            Vertex at = doc.position(entry);

            if (at != null) {
                sum = sum.add(at);
                count++;
            }
        }
        return count == 0 ? null : sum.mul(1.0f / count);
    }

    private float spread(List<WorldDocument.Entry> entries) {
        Vertex middle = center(entries);
        float most = 0.0f;

        for (WorldDocument.Entry entry : entries) {
            Vertex at = doc.position(entry);

            if (at != null && middle != null) {
                most = Math.max(most, at.distance(middle));
            }
        }
        return most;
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

    private static String stem(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return (dot > 0 ? name.substring(0, dot) : name).replaceAll("[^A-Za-z0-9_\\-]", "_");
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
