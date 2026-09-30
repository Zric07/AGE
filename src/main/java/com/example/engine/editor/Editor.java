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
import com.example.engine.math.Matrix;
import com.example.engine.mesh.Mesh;
import com.example.engine.terrain.MeshBrush;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.TerrainBrush;
import com.example.engine.ui.Input;
import com.example.engine.ui.Language;
import com.example.engine.ui.Text;
import com.example.engine.world.Emitter;
import com.example.engine.world.Player;
import com.example.engine.world.Prefab;
import com.example.engine.world.World;
import com.example.engine.world.WorldCache;
import com.example.engine.world.WorldFile;
import com.example.engine.world.WorldSyntax;

public class Editor extends Game {
    public enum Tool { NONE, MOVE, TURN, SIZE }

    public enum Mode { SELECT, TERRAIN }

    public enum Workspace { WORLD, TERRAIN, ANIMATION, TIMELINE, UI }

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

    private record CarveChange(MeshBrush.Stroke stroke) implements WorldDocument.Undoable {
        @Override
        public void undo() {
            stroke.undo();
        }

        @Override
        public void redo() {
            stroke.redo();
        }
    }

    private String worldName;
    private final Map<Integer, List<Object>> made = new HashMap<>();
    private final Map<String, MeshBrush> carved = new HashMap<>();
    private MeshBrush carving;
    private Node carvingNode;
    private Matrix carvingInverse;
    private float carvingScale = 1.0f;
    private WorldDocument.Entry hoverEntry;
    private Node hoverNode;
    private Vertex brushNormal;
    private boolean onlySelected;
    private final Lens lens = new Lens();
    private final float[] screen = new float[3];
    private final float[] other = new float[3];
    private final List<Integer> chosen = new ArrayList<>();
    private final List<Target> targets = new ArrayList<>();
    private final TerrainBrush brush = new TerrainBrush();
    private final WorldCache cache = new WorldCache();
    private TerrainDesk terrainDesk;
    private boolean smoothPreview = true;
    private boolean baked;
    private final Thumbnails thumbnails = new Thumbnails();

    private WorldDocument doc;
    private EditorShell shell;
    private AnimationWorkspace animation;
    private UiWorkspace ui;
    private Workspace workspace = Workspace.WORLD;
    private Workspace startWorkspace = Workspace.WORLD;
    private String startGraph = "held";
    private Tool activeTool = Tool.MOVE;
    private boolean flying;
    private boolean escapeUsed;
    private boolean helpAtStart = true;
    private Vertex worldCamera;
    private float worldYaw;
    private float worldPitch;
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
        super("AGEJ Editor", 1600, 900);
        this.worldName = clean(worldName);
        menusControlCursor = false;
        uiDensity = 0.7f;
        backgroundFps = 20;
    }

    public Editor(String worldName, String graphName) {
        this(worldName);
        startWorkspace = Workspace.ANIMATION;
        startGraph = graphName.endsWith(".anim") ? graphName.substring(0, graphName.length() - 5) : graphName;
    }

    private static String clean(String name) {
        return name.endsWith(".world") ? name.substring(0, name.length() - 6) : name;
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

    public Workspace workspace() {
        return workspace;
    }

    public boolean flying() {
        return flying;
    }

    public Tool activeTool() {
        return activeTool;
    }

    public void activeTool(Tool wanted) {
        cancelTool();
        activeTool = wanted == Tool.NONE ? Tool.MOVE : wanted;
    }

    public boolean canUndo() {
        return workspace == Workspace.ANIMATION ? animation.canUndo() : workspace == Workspace.UI ? ui.canUndo() : doc.canUndo();
    }

    public boolean canRedo() {
        return workspace == Workspace.ANIMATION ? animation.canRedo() : workspace == Workspace.UI ? ui.canRedo() : doc.canRedo();
    }

    public boolean helpAtStart() {
        return helpAtStart;
    }

    public void helpAtStart(boolean on) {
        helpAtStart = on;
        Path marker = helpMarker();

        try {
            if (on) {
                Files.deleteIfExists(marker);
            } else {
                Files.createDirectories(marker.toAbsolutePath().getParent());
                Files.writeString(marker, "aus\n", StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {
            message = "";
        }
    }

    private Path helpMarker() {
        return dataFolder().resolve("profil").resolve("editor-hilfe-aus");
    }

    AnimationWorkspace animation() {
        return animation;
    }

    boolean down(int key) {
        return key(key);
    }

    boolean tapped(int key) {
        return pressed(key);
    }

    UiWorkspace ui() {
        return ui;
    }

    Input input() {
        return input;
    }

    TerrainDesk terrainDesk() {
        if (terrainDesk == null) {
            terrainDesk = new TerrainDesk(this);
        }
        return terrainDesk;
    }

    boolean smoothPreview() {
        return smoothPreview;
    }

    void smoothPreview(boolean on) {
        smoothPreview = on;
        applyGraphics();
    }

    @Override
    public void applyGraphics() {
        super.applyGraphics();

        if (smoothPreview) {
            renderer.frameBudget(1000.0f / 60.0f);
            renderer.globalIllumination(false);
            renderer.volumetrics(false);
            renderer.motionBlur(false);
        }
    }

    World worldNow() {
        return world;
    }

    boolean builtNow() {
        return builtVersion == doc.version();
    }

    void markBuilt() {
        builtVersion = doc.version();
    }

    void recordStroke(TerrainBrush.Stroke stroke) {
        if (stroke != null) {
            doc.external(new StrokeChange(stroke));
        }
    }

    void say(String text) {
        message = text;
    }

    void overview(float extent, float height) {
        cancelTool();
        flying(false);
        camera.position(0.0f, height + extent * 0.2f, extent * 0.45f);
        camera.look(-90.0f, -30.0f);
    }

    float pointerX() {
        return mouseX();
    }

    float pointerY() {
        return mouseY();
    }

    void ask(String titleKey, String placeholderKey, java.util.function.Consumer<String> action) {
        flying(false);
        shell.ask(titleKey, placeholderKey, action);
    }

    public void showHelp() {
        flying(false);
        shell.help(true);
    }

    public boolean unsaved() {
        return doc.changed() || brush.edited() || !unsavedCarves().isEmpty();
    }

    public boolean uiUnsaved() {
        return ui != null && ui.unsaved();
    }

    public boolean onlySelected() {
        return onlySelected;
    }

    public void onlySelected(boolean on) {
        onlySelected = on;
    }

    public String brushTarget() {
        WorldDocument.Entry entry = sculpting && carving != null ? null : hoverEntry;

        if (carving != null && carvingNode != null) {
            return Language.text("editor.formen.ziel.objekt", carvingNode.name.isEmpty() ? "?" : carvingNode.name);
        }
        if (entry != null) {
            return Language.text("editor.formen.ziel.objekt", doc.name(entry));
        }
        if (brushAt != null) {
            return Language.text("editor.formen.ziel.gelaende");
        }
        return Language.text("editor.formen.ziel.nichts");
    }

    public MeshBrush carvedUnder() {
        if (hoverEntry == null) {
            return null;
        }
        String mesh = meshNameOf(hoverEntry);
        MeshBrush known = mesh == null ? null : carved.get(mesh);
        return known != null && hoverNode != null && known.mesh() == hoverNode.mesh ? known : null;
    }

    private List<String> unsavedCarves() {
        List<String> names = new ArrayList<>();

        if (doc == null) {
            return names;
        }

        List<String> used = doc.meshes();

        for (Map.Entry<String, MeshBrush> one : carved.entrySet()) {
            if (one.getValue().edited() && used.contains(one.getKey())) {
                names.add(one.getKey());
            }
        }
        return names;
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
        gui.theme.studio();
        shell = new EditorShell(this, gui);
        animation = new AnimationWorkspace(this);
        ui = new UiWorkspace(this);
        settings.register("editor.links", () -> shell.leftWidth, v -> shell.leftWidth = v);
        settings.register("editor.rechts", () -> shell.rightWidth, v -> shell.rightWidth = v);
        settings.register("editor.unten", () -> shell.lowerHeight, v -> shell.lowerHeight = v);
        settings.register("editor.figur.links", () -> shell.figureLeft, v -> shell.figureLeft = v);
        settings.register("editor.figur.rechts", () -> shell.figureRight, v -> shell.figureRight = v);
        settings.register("editor.graph", () -> shell.graphHeight, v -> shell.graphHeight = v);
        settings.register("editor.fluessig", () -> smoothPreview ? 1.0f : 0.0f, v -> smoothPreview = v > 0.5f);
        helpAtStart = !Files.exists(helpMarker());
        shell.finish();
        gui.paintUnder(this::paint);
        rebuild();
        camera.position(start.x, start.y + 3.0f, start.z + 6.0f);
        camera.look(-90.0f, -20.0f);
        input.cursorFree(true);

        if (startWorkspace == Workspace.ANIMATION) {
            workspace(Workspace.ANIMATION);
        } else if (helpAtStart) {
            shell.help(true);
        }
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
            shell.refresh(dt);
            return;
        }

        boolean typing = gui.typing() != null;

        if (!typing && pressed(Key.TAB) && !shell.dialogOpen() && workspace != Workspace.UI) {
            flying(!flying);
        }
        boolean dialog = shell.dialogOpen();
        escapeUsed = false;

        if (shell.asking() && pressed(Key.ENTER)) {
            shell.confirm();
            dialog = true;
        }

        if (flying && pressed(Key.ESCAPE)) {
            flying(false);
            escapeUsed = true;
        } else if (!typing && dialog && pressed(Key.ESCAPE)) {
            shell.cancelDialog();
            escapeUsed = true;
        }
        if (!typing && pressed(Key.F1)) {
            shell.help(!shell.helpShown());
        }

        lens.update(camera, gui.screenWidth(), gui.screenHeight());

        if (shell.resizing()) {
            shell.refresh(dt);
            return;
        }

        if (workspace == Workspace.ANIMATION) {
            animation.update(dt, flying);
            animationShortcuts(!typing);
            shell.refresh(dt);
            return;
        }

        if (workspace == Workspace.UI) {
            ui.update(dt);
            ui.shortcuts(!typing && !dialog);
            shell.refresh(dt);
            return;
        }

        if (preview == null) {
            fly(dt);
        }

        shortcuts(!typing && !looking && !dialog);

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

        shell.refresh(dt);
    }

    @Override
    protected void fixedUpdate(float dt) {
        if (playing) {
            walk(player);
            simulate(dt);
        } else if (workspace != Workspace.ANIMATION) {
            emit(dt);
        }
    }

    @Override
    protected void stop() {
        if (doc != null && doc.changed()) {
            Path backup = dataFolder().resolve("editor-sicherung").resolve(worldName + ".world");
            write(backup);
            System.out.println("Ungespeicherte Aenderungen gesichert: " + backup.toAbsolutePath());
        }
        if (animation != null && animation.unsaved()) {
            animation.save();
        }
        if (ui != null && ui.unsaved()) {
            ui.backup();
        }
        shell.close();
        thumbnails.destroy();
        cache.clear();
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
        hoverEntry = null;
        hoverNode = null;
    }

    public void save() {
        Path target = target();
        message = Language.text("editor.nichts.zu.speichern");

        if (unsaved() || !Files.exists(target)) {
            if (!saveTerrain(target) || !saveCarves(target)) {
                return;
            }
            if (write(target)) {
                doc.saved();
                message = Language.text("editor.gespeichert", target.getFileName());
            }
        }
        if (ui.unsaved() && ui.save()) {
            message = Language.text("editor.ui.gespeichert", ui.name() + ".ui");
        }
        if (animation.unsaved() && animation.save()) {
            String graph = Language.text("editor.anim.gespeichert", animation.name());
            message = message.equals(Language.text("editor.nichts.zu.speichern")) ? graph : message + "  " + graph;
        }
    }

    public void undo() {
        if (workspace == Workspace.ANIMATION) {
            animation.undo();
            return;
        }
        if (workspace == Workspace.UI) {
            ui.undo();
            return;
        }
        cancelTool();
        endStroke();

        if (doc.undo()) {
            keepSelection();
            message = Language.text("editor.zurueck");
        }
    }

    public void redo() {
        if (workspace == Workspace.ANIMATION) {
            animation.redo();
            return;
        }
        if (workspace == Workspace.UI) {
            ui.redo();
            return;
        }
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
        if (workspace == Workspace.ANIMATION) {
            animation.remove();
            return;
        }
        if (workspace == Workspace.UI) {
            ui.removeSelected();
            return;
        }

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
        if (workspace == Workspace.UI) {
            ui.duplicateSelected();
            return;
        }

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
            case "figur":
                line = doc.append("model /models/mensch.glb " + x + " " + y + " " + z + " figur" + doc.entries().size(),
                        "play Stehen");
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
        workspace(Workspace.TIMELINE);
        shell.openSequence(name);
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
        flying = false;
        rebuild();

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

    public void flying(boolean on) {
        if (on == flying || playing) {
            return;
        }

        cancelTool();
        endStroke();
        pressing = false;
        boxing = false;
        flying = on;
        looking = false;
        gui.focus(null);
        input.cursorFree(!on);
    }

    public void workspace(Workspace wanted) {
        if (playing) {
            return;
        }

        cancelTool();
        endStroke();

        if (workspace == Workspace.ANIMATION && wanted != Workspace.ANIMATION) {
            animation.leave();
            rebuild();

            if (worldCamera != null) {
                camera.position = worldCamera;
                camera.look(worldYaw, worldPitch);
            }
        }

        Workspace before = workspace;

        if ((before == Workspace.ANIMATION) != (wanted == Workspace.ANIMATION)) {
            flying(false);
        }
        workspace = wanted;
        mode(wanted == Workspace.TERRAIN ? Mode.TERRAIN : Mode.SELECT);
        ui.visible(wanted == Workspace.UI);

        if (wanted == Workspace.UI) {
            flying(false);
        }

        if (wanted == Workspace.ANIMATION && before != Workspace.ANIMATION) {
            worldCamera = camera.position.copy();
            worldYaw = camera.yaw();
            worldPitch = camera.pitch();
            WorldDocument.Entry entry = selection();

            if (entry != null && entry.keyword.equals("model")) {
                openFigure(entry);
            } else {
                animation.enter(animation.name().isEmpty() ? startGraph : animation.name(), null, null);
            }
        }
    }

    public void editAnimation(WorldDocument.Entry entry) {
        if (entry == null || !entry.keyword.equals("model")) {
            workspace(Workspace.ANIMATION);
            return;
        }
        if (workspace == Workspace.ANIMATION) {
            openFigure(entry);
            return;
        }
        select(entry);
        workspace(Workspace.ANIMATION);
    }

    private void openFigure(WorldDocument.Entry entry) {
        if (doc.version() != builtVersion) {
            rebuild();
        }

        WorldDocument.Entry now = doc.entryAt(entry.line);
        String graph = doc.attached(now, "graph");

        if (graph == null || graph.isBlank()) {
            String[] word = WorldSyntax.words(doc.line(now.line));
            graph = word.length > 1 && word[1].contains("mensch") ? "held" : stem(word.length > 1 ? word[1] : "figur");
        }
        animation.enter(graph, actorOf(now), now);
    }

    Actor actorOf(WorldDocument.Entry entry) {
        if (entry == null) {
            return null;
        }

        for (Object thing : made.getOrDefault(entry.line, List.of())) {
            if (thing instanceof Actor actor) {
                return actor;
            }
        }
        return null;
    }

    Vertex stage() {
        return placeAhead();
    }

    public void rename(WorldDocument.Entry entry, String name) {
        if (entry == null || name == null || name.isBlank() || name.trim().equals(doc.name(entry))) {
            return;
        }

        int version = doc.version();
        WorldDocument.Entry now = doc.entryAt(entry.line);
        boolean live = builtVersion == version && now != null
                && (now.keyword.equals("object") || now.keyword.equals("model"));
        doc.begin();
        doc.rename(now, name);
        doc.commit();

        if (live) {
            for (Object thing : made.getOrDefault(now.line, List.of())) {
                if (thing instanceof Node node) {
                    node.name = name.trim();
                }
            }
            builtVersion = doc.version();
        }
    }

    public void transform(WorldDocument.Entry entry, Vertex position, Vertex rotation, Vertex size) {
        if (entry == null) {
            return;
        }

        cancelTool();
        WorldDocument.Entry now = doc.entryAt(entry.line);
        boolean live = builtVersion == doc.version() && now != null && !now.keyword.equals("prefab")
                && doc.position(now) != null && !hasAddons(now);
        Target before = live ? new Target(ordinalOf(now), doc, now, made.getOrDefault(now.line, List.of())) : null;
        doc.begin();

        if (position != null) {
            doc.move(now, position.x, position.y, position.z);
        }
        if (rotation != null) {
            doc.rotate(doc.entryAt(entry.line), rotation.x, rotation.y, rotation.z);
        }
        if (size != null) {
            doc.scale(doc.entryAt(entry.line), Math.max(size.x, 0.001f), Math.max(size.y, 0.001f), Math.max(size.z, 0.001f));
        }
        doc.commit();

        if (before != null) {
            applyLive(before, position, now.turns() ? rotation : null, now.turns() ? size : null);
            builtVersion = doc.version();
        }
    }

    private void applyLive(Target one, Vertex position, Vertex rotation, Vertex size) {
        Vertex delta = position != null ? position.subtract(one.position) : new Vertex();

        for (int i = 0; i < one.things.size(); i++) {
            Object thing = one.things.get(i);

            if (position != null && i < one.starts.size()) {
                place(thing, one.starts.get(i).add(delta));
            }
            if (thing instanceof Node node) {
                if (rotation != null) {
                    node.rotation(rotation.x, rotation.y, rotation.z);
                }
                if (size != null) {
                    node.scale(Math.max(size.x, 0.001f), Math.max(size.y, 0.001f), Math.max(size.z, 0.001f));
                }
            } else if (thing instanceof Actor actor) {
                if (rotation != null) {
                    actor.rotation(rotation.x, rotation.y, rotation.z);
                }
                if (size != null) {
                    actor.scale(Math.max(size.x, 0.001f), Math.max(size.y, 0.001f), Math.max(size.z, 0.001f));
                }
            }
        }
    }

    EditorShell shell() {
        return shell;
    }

    List<Integer> addonLines(WorldDocument.Entry entry) {
        List<Integer> lines = new ArrayList<>();
        WorldDocument.Entry now = entry == null ? null : doc.entryAt(entry.line);

        if (now == null) {
            return lines;
        }
        for (int i = now.line + 1; i < now.end; i++) {
            if (WorldSyntax.keyword(doc.line(i)).equals("addon")) {
                lines.add(i);
            }
        }
        return lines;
    }

    boolean hasAddons(WorldDocument.Entry entry) {
        return !addonLines(entry).isEmpty();
    }

    public void addAddon(WorldDocument.Entry entry, String type) {
        WorldDocument.Entry now = entry == null ? null : doc.entryAt(entry.line);

        if (now == null || !(now.keyword.equals("object") || now.keyword.equals("model"))) {
            return;
        }

        cancelTool();
        doc.begin();
        doc.insert(now.end, "addon " + type);
        doc.commit();
        message = Language.text("editor.addon.dazu", com.example.engine.addon.Addons.find(type) == null ? type
                : com.example.engine.addon.Addons.find(type).title());
    }

    public void setAddon(WorldDocument.Entry entry, int index, String text, String merge) {
        List<Integer> lines = addonLines(entry);

        if (index < 0 || index >= lines.size() || doc.line(lines.get(index)).trim().equals(text)) {
            return;
        }

        doc.begin();

        if (merge != null) {
            doc.merging(merge);
        }
        doc.set(lines.get(index), text);
        doc.commit();
    }

    public void removeAddon(WorldDocument.Entry entry, int index) {
        List<Integer> lines = addonLines(entry);

        if (index < 0 || index >= lines.size()) {
            return;
        }

        doc.begin();
        doc.delete(lines.get(index));
        doc.commit();
    }

    public void moveAddon(WorldDocument.Entry entry, int index, int direction) {
        List<Integer> lines = addonLines(entry);
        int other = index + direction;

        if (index < 0 || other < 0 || index >= lines.size() || other >= lines.size()) {
            return;
        }

        String a = doc.line(lines.get(index));
        String b = doc.line(lines.get(other));
        doc.begin();
        doc.set(lines.get(index), b);
        doc.set(lines.get(other), a);
        doc.commit();
    }

    public void attachGraph(WorldDocument.Entry entry, String graph) {
        if (entry == null) {
            return;
        }

        WorldDocument.Entry now = doc.entryAt(entry.line);

        if (now == null || !now.keyword.equals("model")) {
            return;
        }

        doc.begin();

        if (graph == null) {
            doc.detach(now, "graph");
        } else {
            doc.attach(now, "graph", graph);
        }
        doc.commit();
        message = graph == null ? Language.text("editor.figur.ohne.gesetzt") : Language.text("editor.figur.verbunden", graph);
    }

    public void newWorld(String name) {
        String clean = name.trim().replaceAll("[^A-Za-z0-9_\\-]", "_");

        if (clean.isEmpty()) {
            return;
        }
        load(clean, null);
    }

    public void openWorld(String name) {
        load(clean(name), readWorld(clean(name)));
    }

    private void load(String name, String text) {
        workspace(Workspace.WORLD);

        if (doc.changed()) {
            Path backup = dataFolder().resolve("editor-sicherung").resolve(worldName + ".world");
            write(backup);
            message = Language.text("editor.gesichert", backup.getFileName());
        }

        worldName = name;
        doc = WorldDocument.parse(text != null ? text : readWorld(name));
        chosen.clear();
        builtVersion = -1;
        carved.clear();
        cache.clear();
        baked = false;
        rebuild();
        camera.position(start.x, start.y + 3.0f, start.z + 6.0f);
        camera.look(-90.0f, -20.0f);
        message = Language.text(text == null ? "editor.neu.fertig" : "editor.oeffnen.fertig", name);
    }

    String statusText() {
        if (workspace == Workspace.UI) {
            StringBuilder line = new StringBuilder(Language.text("editor.ui.status", ui.name())).append(ui.unsaved() ? " *" : "");
            com.example.engine.ui.UiDocument.Element element = ui.selection();

            if (element != null) {
                line.append("   |   ").append(element.name).append("  (").append(com.example.engine.ui.UiDocument.format(element.x))
                        .append(", ").append(com.example.engine.ui.UiDocument.format(element.y)).append("   ")
                        .append(com.example.engine.ui.UiDocument.format(element.w)).append(" × ")
                        .append(com.example.engine.ui.UiDocument.format(element.h)).append(')');
            }
            if (!message.isEmpty()) {
                line.append("   |   ").append(message);
            }
            return line.toString();
        }

        List<WorldDocument.Entry> all = selected();
        WorldDocument.Entry entry = selection();
        StringBuilder text = new StringBuilder();

        text.append(worldName).append(unsaved() ? " *" : "");

        if (mode == Mode.TERRAIN) {
            text.append("   |   ").append(Language.text("editor.gelaende"));
        } else if (all.size() > 1) {
            text.append("   |   ").append(Language.text("editor.mehrere", all.size()));
        } else if (entry != null) {
            Vertex at = doc.position(entry);
            text.append("   |   ").append(Outline.kind(entry.keyword)).append(' ').append(doc.name(entry));

            if (at != null) {
                text.append(String.format(java.util.Locale.ROOT, "  (%.2f  %.2f  %.2f)", at.x, at.y, at.z));
            }
        }
        if (tool != Tool.NONE) {
            text.append("   |   ").append(Language.text("editor.werkzeug." + tool.name().toLowerCase(java.util.Locale.ROOT)));

            if (axis >= 0) {
                text.append(' ').append("XYZ".charAt(axis));
            }
        }
        if (error != null) {
            text.append("   |   ").append(error);
        } else if (!message.isEmpty()) {
            text.append("   |   ").append(message);
        }
        return text.toString();
    }

    private void animationShortcuts(boolean allowed) {
        boolean control = key(Key.CONTROL) || key(Key.RIGHT_CONTROL);
        boolean s = pressed(Key.S);
        boolean z = pressed(Key.Z);
        boolean y = pressed(Key.Y);
        boolean delete = pressed(Key.DELETE);

        if (!allowed || shell.dialogOpen()) {
            return;
        }
        if (control) {
            if (s) save();
            if (z) undo();
            if (y) redo();
            return;
        }
        if (delete) {
            remove();
        }
    }

    void rebuildNow() {
        rebuild();
    }

    private void rebuild() {
        made.clear();

        try {
            WorldFile file = new WorldFile().cache(cache).made(this::remember);
            file.loadText(world, doc.text());
            start = file.playerStart();
            error = null;
        } catch (RuntimeException failure) {
            error = failure.getMessage();
        }

        brush.adopt(world.scene.terrain);
        builtVersion = doc.version();

        if (baked) {
            refreshScene();
        } else {
            bake();
            baked = true;
        }
        shell.rebuilt();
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
        boolean wanted = !flying && input.mouseDown(Input.MOUSE_RIGHT) && tool == Tool.NONE && (looking || !gui.overUi());

        if (wanted != looking) {
            looking = wanted;
            input.cursorFree(!wanted);
        }
        if (!looking && !flying) {
            if (input.scroll() != 0.0f && !gui.overUi()) {
                if (mode == Mode.TERRAIN && adding()) {
                    brush.radius = Math.max(0.05f, Math.min(80.0f, brush.radius * (input.scroll() > 0.0f ? 1.15f : 0.87f)));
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
        boolean escape = pressed(Key.ESCAPE) && !escapeUsed;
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
            workspace(workspace == Workspace.TERRAIN ? Workspace.WORLD : Workspace.TERRAIN);
            return;
        }
        if (mode == Mode.TERRAIN) {
            if (escape) workspace(Workspace.WORLD);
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

        if (flying) {
            if (down && input.lastButton() == Input.MOUSE_LEFT) {
                choose(pick(gui.screenWidth() * 0.5f, gui.screenHeight() * 0.5f), adding());
            }
            return;
        }

        if (!pressing) {
            if (!down || looking || gui.overUi() || input.lastButton() != Input.MOUSE_LEFT) {
                return;
            }

            gui.focus(null);
            int handle = handleUnderMouse();

            if (handle >= 0) {
                beginTool(activeTool, handle);
                dragging = true;
                return;
            }

            pressing = true;
            boxing = false;
            pressX = mouseX();
            pressY = mouseY();
            pressed = pick(pressX, pressY);
            return;
        }

        float moved = distance(mouseX(), mouseY(), pressX, pressY);

        if (down) {
            if (moved > DRAG && !boxing) {
                if (pressed != null && isSelected(pressed) && !adding()) {
                    pressing = false;
                    toolMouseX = pressX;
                    toolMouseY = pressY;
                    beginTool(activeTool, activeTool == Tool.TURN ? 1 : -1);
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
        brushNormal = null;

        if (looking || gui.overUi() && !sculpting) {
            endStroke();
            hoverEntry = null;
            hoverNode = null;
            return;
        }

        Vertex ray = lens.ray(mouseX(), mouseY());
        boolean down = input.mouseDown(Input.MOUSE_LEFT);

        if (!sculpting) {
            aim(ray);
        } else if (carving != null) {
            aimCarving(ray);
        } else {
            aimTerrain(ray);
        }

        if (down && !sculpting && brushAt != null && input.lastButton() == Input.MOUSE_LEFT) {
            if (hoverEntry == null) {
                sculpting = brush.begin(brushAt.x, brushAt.z);
            } else {
                startCarving(hoverEntry);
            }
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

            if (carving != null) {
                carving.apply(MeshBrush.point(carvingInverse, brushAt), brush.radius / carvingScale, brush,
                        Math.min(dt, 0.05f));
                carvingNode.reshaped();
            } else {
                brush.apply(brushAt.x, brushAt.z, Math.min(dt, 0.05f));
            }
            brush.mode = chosenMode;
        }
    }

    private void aimTerrain(Vertex ray) {
        Terrain terrain = brush.terrain();

        if (terrain == null) {
            return;
        }

        float t = terrain.map.raycast(lens.eye, ray, 2000.0f);

        if (t >= 0.0f) {
            brushAt = lens.eye.add(ray.mul(t));
        }
    }

    private void aim(Vertex ray) {
        float best = -1.0f;
        hoverEntry = null;
        hoverNode = null;
        Terrain terrain = brush.terrain();

        if (terrain != null && !onlySelected) {
            best = terrain.map.raycast(lens.eye, ray, 2000.0f);
        }

        Vertex found = new Vertex();

        for (WorldDocument.Entry entry : doc.entries()) {
            if (!entry.keyword.equals("object") || onlySelected && !isSelected(entry)) {
                continue;
            }

            for (Object thing : made.getOrDefault(entry.line, List.of())) {
                if (!(thing instanceof Node node) || node.mesh == null) {
                    continue;
                }

                float box = Lens.hitBox(lens.eye, ray, node.box());

                if (box < 0.0f || best >= 0.0f && box > best) {
                    continue;
                }

                Matrix inverse = Matrix.inverse(node.model());
                Vertex origin = MeshBrush.point(inverse, lens.eye);
                Vertex direction = MeshBrush.direction(inverse, ray);
                String mesh = meshNameOf(entry);
                MeshBrush known = mesh == null ? null : carved.get(mesh);
                Vertex normal = new Vertex(0.0f, 1.0f, 0.0f);
                float t;

                if (known != null && known.mesh() == node.mesh) {
                    t = known.hit(origin, direction);
                    normal.set(known.lastNormal());
                } else {
                    t = MeshBrush.raycast(node.mesh, origin, direction, normal);
                }

                if (t >= 0.0f && (best < 0.0f || t < best)) {
                    best = t;
                    hoverEntry = entry;
                    hoverNode = node;
                    found = MeshBrush.direction(node.normalMatrix(), normal).normalize();
                }
            }
        }

        if (best >= 0.0f) {
            brushAt = lens.eye.add(ray.mul(best));
            brushNormal = hoverEntry != null ? found : null;
        }
    }

    private void aimCarving(Vertex ray) {
        Vertex origin = MeshBrush.point(carvingInverse, lens.eye);
        Vertex direction = MeshBrush.direction(carvingInverse, ray);
        float t = carving.hit(origin, direction);

        if (t >= 0.0f) {
            brushAt = lens.eye.add(ray.mul(t));
            brushNormal = MeshBrush.direction(carvingNode.normalMatrix(), carving.lastNormal()).normalize();
        }
    }

    private String meshNameOf(WorldDocument.Entry entry) {
        String[] word = WorldSyntax.words(doc.line(entry.line));
        return entry.keyword.equals("object") && word.length > 1 ? word[1] : null;
    }

    private Node nodeOf(WorldDocument.Entry entry) {
        if (entry == null) {
            return null;
        }
        for (Object thing : made.getOrDefault(entry.line, List.of())) {
            if (thing instanceof Node node) {
                return node;
            }
        }
        return null;
    }

    private void startCarving(WorldDocument.Entry entry) {
        MeshBrush target = carve(entry);

        if (target == null) {
            return;
        }

        WorldDocument.Entry now = hoverEntry;
        Node node = nodeOf(now);

        if (node == null || node.mesh != target.mesh()) {
            return;
        }

        carving = target;
        carvingNode = node;
        carvingInverse = Matrix.inverse(node.model());
        carvingScale = Math.max((Math.abs(node.size.x) + Math.abs(node.size.y) + Math.abs(node.size.z)) / 3.0f, 0.001f);
        sculpting = carving.begin(MeshBrush.point(carvingInverse, brushAt), brush.radius / carvingScale, brush);
    }

    public void refineSelection() {
        WorldDocument.Entry entry = selection();

        if (entry == null || !entry.keyword.equals("object")) {
            message = Language.text("editor.formen.feiner.ohne");
            return;
        }

        MeshBrush known = carve(entry);
        WorldDocument.Entry now = hoverEntry;

        if (known == null || now == null) {
            return;
        }
        if (known.triangleCount() * 4L > MeshBrush.MOST_TRIANGLES) {
            message = Language.text("editor.formen.feiner.genug", known.triangleCount());
            return;
        }

        String mesh = meshNameOf(now);
        String[] word = WorldSyntax.words(definitionOf(mesh));
        Mesh finer = MeshBrush.refine(known.mesh(), known.triangleCount() * 4);
        MeshBrush fresh = new MeshBrush(finer);
        fresh.changed();
        cache.pin("obj " + word[3], finer);
        carved.put(mesh, fresh);
        rebuild();
        select(doc.entryAt(now.line));
        message = Language.text("editor.formen.feiner.fertig", fresh.triangleCount());
    }

    MeshBrush carve(WorldDocument.Entry entry) {
        String mesh = meshNameOf(entry);
        Node node = nodeOf(entry);

        if (mesh == null || node == null || node.mesh == null) {
            return null;
        }

        MeshBrush known = carved.get(mesh);

        if (known != null && known.mesh() == node.mesh) {
            hoverEntry = entry;
            hoverNode = node;
            return known;
        }

        String definition = definitionOf(mesh);
        String own = "/worlds/" + worldName + "_";
        String[] word = definition == null ? new String[0] : WorldSyntax.words(definition);

        if (word.length > 3 && word[2].equals("obj") && word[3].startsWith(own)) {
            MeshBrush adopted = new MeshBrush(node.mesh);
            cache.pin("obj " + word[3], node.mesh);
            carved.put(mesh, adopted);
            hoverEntry = entry;
            hoverNode = node;
            return adopted;
        }

        String base = doc.name(entry).replaceAll("[^A-Za-z0-9_\\-]", "_");
        String name = (base.isEmpty() ? mesh : base) + "_form";
        List<String> taken = doc.meshes();

        for (int i = 2; taken.contains(name); i++) {
            name = (base.isEmpty() ? mesh : base) + "_form" + i;
        }

        String path = own + name + ".obj";
        Mesh refined = MeshBrush.refine(node.mesh);
        MeshBrush fresh = new MeshBrush(refined);
        fresh.changed();
        cache.pin("obj " + path, refined);
        carved.put(name, fresh);

        String[] line = WorldSyntax.words(doc.line(entry.line));
        line[1] = name;
        doc.begin();
        doc.set(entry.line, String.join(" ", line));
        doc.insert(entry.line, "mesh " + name + " obj " + path);
        doc.commit();
        rebuild();

        WorldDocument.Entry moved = doc.entryAt(entry.line + 1);
        hoverEntry = moved;
        hoverNode = nodeOf(moved);
        message = Language.text("editor.formen.umgewandelt", doc.name(moved), fresh.triangleCount());
        return fresh;
    }

    private String definitionOf(String mesh) {
        for (int i = 0; i < doc.size(); i++) {
            String[] word = WorldSyntax.words(doc.line(i));

            if (word.length > 2 && word[0].equals("mesh") && word[1].equals(mesh)) {
                return doc.line(i);
            }
        }
        return null;
    }

    private void endStroke() {
        if (!sculpting) {
            return;
        }

        sculpting = false;

        if (carving != null) {
            MeshBrush.Stroke done = carving.end();
            carving = null;
            carvingNode = null;

            if (done != null) {
                doc.external(new CarveChange(done));
            }
            return;
        }

        TerrainBrush.Stroke stroke = brush.end();

        if (stroke != null) {
            doc.external(new StrokeChange(stroke));
        }
    }

    private boolean saveCarves(Path worldFile) {
        Path folder = worldFile.toAbsolutePath().getParent();

        for (String name : unsavedCarves()) {
            String[] word = WorldSyntax.words(definitionOf(name));

            if (word.length < 4 || !word[2].equals("obj")) {
                continue;
            }

            try {
                String file = word[3].substring(word[3].lastIndexOf('/') + 1);
                carved.get(name).writeObj(folder.resolve(file));
                carved.get(name).saved();
            } catch (IOException failure) {
                error = Language.text("editor.nicht.gespeichert", failure.getMessage());
                return false;
            }
        }
        return true;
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
            cache.forgetTerrain();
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

        float factor;

        if (dragging) {
            factor = (float) Math.max(0.02, Math.pow(2.0, (toolMouseY - mouseY() + mouseX() - toolMouseX) / 150.0));
        } else {
            float before = Math.max(distance(toolMouseX, toolMouseY, screen[0], screen[1]), 4.0f);
            factor = distance(mouseX(), mouseY(), screen[0], screen[1]) / before;
        }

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
            rebuildNeeded |= hasAddons(entryOf(one));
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

    private WorldDocument.Entry pick(float screenX, float screenY) {
        Vertex ray = lens.ray(screenX, screenY);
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

        if (distance(mouseX(), mouseY(), screen[0], screen[1]) < 14.0f) {
            return -1;
        }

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
        if (playing || doc == null || workspace == Workspace.ANIMATION || workspace == Workspace.UI) {
            return;
        }

        lens.update(camera, gui.screenWidth(), gui.screenHeight());

        if (flying) {
            float cx = gui.screenWidth() * 0.5f;
            float cy = gui.screenHeight() * 0.5f;
            text.rect(cx - 9.0f, cy - 1.0f, 18.0f, 2.0f, MARK);
            text.rect(cx - 1.0f, cy - 9.0f, 2.0f, 18.0f, MARK);
        }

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

        if (brushAt == null) {
            return;
        }
        if (brushNormal != null) {
            disc(text, brush.radius, BRUSH, 2.0f);
            disc(text, brush.radius * Math.max(1.0f - brush.hardness, 0.05f), BRUSH_INNER, 1.2f);
            return;
        }
        if (terrain == null) {
            return;
        }

        circle(text, terrain, brush.radius, BRUSH, 2.0f);
        circle(text, terrain, brush.radius * Math.max(1.0f - brush.hardness, 0.05f), BRUSH_INNER, 1.2f);
    }

    private void disc(Text text, float radius, float[] color, float thickness) {
        Vertex n = brushNormal;
        Vertex other = Math.abs(n.y) < 0.9f ? new Vertex(0.0f, 1.0f, 0.0f) : new Vertex(1.0f, 0.0f, 0.0f);
        Vertex u = n.cross(other).normalize();
        Vertex v = n.cross(u).normalize();
        Vertex lift = n.mul(Math.max(radius * 0.02f, 0.005f));
        Vertex previous = null;

        for (int i = 0; i <= 48; i++) {
            double a = Math.PI * 2.0 * i / 48;
            Vertex point = brushAt.add(lift).add(u.mul((float) Math.cos(a) * radius)).add(v.mul((float) Math.sin(a) * radius));

            if (previous != null) {
                segment(text, previous, point, color, thickness);
            }
            previous = point;
        }
        segment(text, brushAt, brushAt.add(n.mul(radius * 0.35f)), color, thickness);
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
        return readWorld(worldName);
    }

    private String readWorld(String name) {
        String path = "/worlds/" + name + ".world";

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
