package com.example.engine.editor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.example.engine.Game;
import com.example.engine.Key;
import com.example.engine.assets.Resources;
import com.example.engine.ui.Box;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Input;
import com.example.engine.ui.Language;
import com.example.engine.ui.Layout;
import com.example.engine.ui.Text;
import com.example.engine.ui.Theme;
import com.example.engine.ui.UiDocument;
import com.example.engine.ui.Widget;

final class UiWorkspace {
    static final String[] PALETTE = { "rahmen", "text", "knopf", "bild", "haken", "regler", "eingabe", "auswahl" };
    private static final float HANDLE = 7.0f;
    private static final float SNAP = 6.0f;
    private static final int MOST_UNDO = 200;
    private static final float[] BACK = { 0.075f, 0.078f, 0.086f, 1.0f };
    private static final float[] BOARD = { 0.165f, 0.172f, 0.192f, 1.0f };
    private static final float[] BOARD_EDGE = { 0.30f, 0.32f, 0.36f, 1.0f };
    private static final float[] GRID = { 1.0f, 1.0f, 1.0f, 0.035f };
    private static final float[] PICK = { 0.33f, 0.60f, 0.95f, 1.0f };
    private static final float[] HOVER = { 0.33f, 0.60f, 0.95f, 0.55f };
    private static final float[] GUIDE = { 0.95f, 0.30f, 0.60f, 0.95f };
    private static final float[] WHITE = { 1.0f, 1.0f, 1.0f, 1.0f };
    private static final float[] GHOST = { 0.33f, 0.60f, 0.95f, 0.25f };
    private static final float[] LABEL = { 0.62f, 0.65f, 0.70f, 1.0f };
    private static final float[] TAG = { 0.33f, 0.60f, 0.95f, 1.0f };

    private enum Drag { NONE, MOVE, RESIZE, PAN, DROP }

    private final Editor editor;
    private final Gui gui;
    private final Frame stage;
    private final Canvas canvas;
    private final UiPanels panels;
    private final Theme look = new Theme();
    private final Deque<String> undo = new ArrayDeque<>();
    private final Deque<String> redo = new ArrayDeque<>();
    private final Map<String, Widget> widgets = new LinkedHashMap<>();
    private final List<float[]> guides = new ArrayList<>();

    private UiDocument doc;
    private Box preview;
    private String selected;
    private String hovered;
    private boolean changed;
    private boolean opened;
    private String mergeKey;
    private long mergeAt;
    private int version;

    private float zoom = 0.5f;
    private float viewX;
    private float viewY;
    private boolean fitNext = true;
    private boolean showScene;
    private boolean grid = true;

    private Drag drag = Drag.NONE;
    private int handle = -1;
    private float grabX;
    private float grabY;
    private float[] startRect;
    private String dropping;
    private boolean wasDown;
    private UiDocument.Element clipboard;

    private final class Canvas extends Widget {
        @Override
        public void draw(Text text, Theme theme) {
            drawCanvas(text, theme);
        }

        @Override
        public com.example.engine.ui.Pointer pointer() {
            return shape();
        }
    }

    private com.example.engine.ui.Pointer shape() {
        UiDocument.Element chosen = selection();
        int over = drag == Drag.RESIZE ? handle : chosen == null ? -1 : handleAt(chosen, editor.pointerX(), editor.pointerY());

        if (over >= 0) {
            return over % 3 == 1 ? com.example.engine.ui.Pointer.UPDOWN : over / 3 == 1 ? com.example.engine.ui.Pointer.ACROSS
                    : com.example.engine.ui.Pointer.HAND;
        }
        if (drag == Drag.MOVE || drag == Drag.PAN || hovered != null) {
            return com.example.engine.ui.Pointer.HAND;
        }
        return com.example.engine.ui.Pointer.ARROW;
    }

    UiWorkspace(Editor editor) {
        this.editor = editor;
        this.gui = editor.gui();
        stage = gui.add(new Frame("").bare());
        stage.colour(BACK[0], BACK[1], BACK[2], showScene ? 0.0f : 1.0f);
        stage.draggable = false;
        stage.visible = false;
        canvas = stage.add(new Canvas());
        panels = new UiPanels(this, editor, gui);
    }

    Editor editor() {
        return editor;
    }

    UiDocument document() {
        return doc;
    }

    String name() {
        return doc == null ? "" : doc.name;
    }

    boolean unsaved() {
        return changed;
    }

    int version() {
        return version;
    }

    String selected() {
        return selected;
    }

    UiDocument.Element selection() {
        return doc == null || selected == null ? null : doc.find(selected);
    }

    boolean showScene() {
        return showScene;
    }

    void showScene(boolean on) {
        showScene = on;
    }

    boolean grid() {
        return grid;
    }

    void grid(boolean on) {
        grid = on;
    }

    void visible(boolean shown) {
        stage.visible = shown;
        panels.visible(shown);

        if (shown && !opened) {
            opened = true;
            open(Resources.exists(UiDocument.path("hauptmenue")) ? "hauptmenue" : null);
        }
    }

    void layout(float x, float y, float width, float height, float leftWidth, float rightWidth, float margin) {
        panels.layout(x, y, width, height, leftWidth, rightWidth, margin);
        float cx = x + leftWidth + margin;
        float cw = Math.max(width - leftWidth - rightWidth - margin * 2.0f, 100.0f);
        boolean resized = Math.abs(stage.width - cw) > 0.5f || Math.abs(stage.height - height) > 0.5f;
        stage.at(cx, y);
        stage.size(cw, height);
        canvas.at(0.0f, 0.0f);
        canvas.size(cw, height);
        stage.colour(BACK[0], BACK[1], BACK[2], showScene ? 0.0f : 1.0f);

        if (fitNext || resized && drag == Drag.NONE && zoom == fitZoom(stage.width, stage.height)) {
            fit();
        }
    }

    private float fitZoom(float w, float h) {
        if (doc == null) {
            return 1.0f;
        }
        return Math.max(0.05f, Math.min((w - 60.0f) / doc.width, (h - 70.0f) / doc.height));
    }

    void fit() {
        if (doc == null || stage.width < 10.0f) {
            return;
        }
        zoom = fitZoom(stage.width, stage.height);
        viewX = stage.x + (stage.width - doc.width * zoom) * 0.5f;
        viewY = stage.y + 36.0f + (stage.height - 36.0f - doc.height * zoom) * 0.5f;
        fitNext = false;
    }

    void actual() {
        if (doc == null) {
            return;
        }
        float cx = stage.x + stage.width * 0.5f;
        float cy = stage.y + stage.height * 0.5f;
        zoomAround(1.0f / Math.max(gui.scale(), 0.01f), cx, cy);
    }

    private void zoomAround(float wanted, float cx, float cy) {
        float next = Math.max(0.05f, Math.min(wanted, 8.0f));
        viewX = cx - (cx - viewX) * next / zoom;
        viewY = cy - (cy - viewY) * next / zoom;
        zoom = next;
    }

    void open(String wanted) {
        UiDocument loaded;

        if (wanted == null) {
            loaded = new UiDocument("hauptmenue");
        } else {
            try {
                loaded = UiDocument.load(wanted);
            } catch (IllegalArgumentException failure) {
                editor.message(failure.getMessage());
                return;
            }
        }

        doc = loaded;
        undo.clear();
        redo.clear();
        selected = null;
        changed = wanted == null;
        fitNext = true;
        rebuild();
        editor.message(Language.text(wanted == null ? "editor.ui.neu.fertig" : "editor.ui.offen", doc.name));
    }

    void create(String wanted) {
        String clean = wanted.trim().replaceAll("[^A-Za-z0-9_\\-]", "_");

        if (clean.isEmpty()) {
            return;
        }
        doc = new UiDocument(clean);
        undo.clear();
        redo.clear();
        selected = null;
        changed = true;
        fitNext = true;
        rebuild();
        editor.message(Language.text("editor.ui.neu.fertig", clean));
    }

    List<String> files() {
        List<String> names = new ArrayList<>();

        for (String file : Resources.list("/ui")) {
            if (file.endsWith(".ui")) {
                names.add(file.substring(0, file.length() - 3));
            }
        }
        return names;
    }

    Path target() {
        Path source = Resources.target(UiDocument.path(doc.name));
        return source != null ? source : Game.dataFolder().resolve("oberflaechen").resolve(doc.name + ".ui");
    }

    void backup() {
        if (doc == null) {
            return;
        }
        Path file = Game.dataFolder().resolve("editor-sicherung").resolve(doc.name + ".ui");

        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, doc.text(), StandardCharsets.UTF_8);
            System.out.println("Ungespeicherte Oberfläche gesichert: " + file.toAbsolutePath());
        } catch (IOException ignored) {
            changed = true;
        }
    }

    boolean save() {
        if (doc == null || !changed) {
            return true;
        }

        Path file = target();

        try {
            Path folder = file.toAbsolutePath().getParent();

            if (folder != null) {
                Files.createDirectories(folder);
            }
            Files.writeString(file, doc.text(), StandardCharsets.UTF_8);
            changed = false;
            editor.message(Language.text("editor.ui.gespeichert", file.getFileName()));
            return true;
        } catch (IOException failure) {
            editor.message(Language.text("editor.nicht.gespeichert", failure.getMessage()));
            return false;
        }
    }

    private String pending;

    void edit(String merge, Runnable action) {
        if (doc == null) {
            return;
        }
        long now = System.nanoTime();
        boolean joined = merge != null && merge.equals(mergeKey) && now - mergeAt < 1_500_000_000L;

        if (!joined) {
            undo.push(doc.text());

            while (undo.size() > MOST_UNDO) {
                undo.removeLast();
            }
            redo.clear();
        }
        action.run();
        mergeKey = merge;
        mergeAt = now;
        changed = true;
        version++;
        rebuild();
    }

    boolean canUndo() {
        return !undo.isEmpty();
    }

    boolean canRedo() {
        return !redo.isEmpty();
    }

    void undo() {
        if (undo.isEmpty()) {
            return;
        }
        redo.push(doc.text());
        restore(undo.pop());
        editor.message(Language.text("editor.zurueck"));
    }

    void redo() {
        if (redo.isEmpty()) {
            return;
        }
        undo.push(doc.text());
        restore(redo.pop());
        editor.message(Language.text("editor.wieder"));
    }

    private void restore(String text) {
        doc = UiDocument.parse(doc.name, text);
        mergeKey = null;
        changed = true;
        version++;

        if (selected != null && doc.find(selected) == null) {
            selected = null;
        }
        rebuild();
    }

    void rebuild() {
        widgets.clear();
        preview = Layout.build(doc, widgets, false);
        Text measure = gui.text();
        preview.measure(measure, look);
        preview.arrange(0.0f, 0.0f, doc.width, doc.height);
        panels.changed();
    }

    Widget widget(String name) {
        return widgets.get(name);
    }

    void select(String name) {
        selected = name != null && doc != null && doc.find(name) != null ? name : null;
    }

    void add(String type, float designX, float designY, boolean centred) {
        UiDocument.Element parent = centred ? null : boxAt(designX, designY, null);
        edit(null, () -> {
            UiDocument.Element made = template(type, doc.unique(type));
            float px = 0.0f;
            float py = 0.0f;

            if (parent != null) {
                float[] at = doc.absolute(parent);
                px = at[0];
                py = at[1];
                made.parent = parent.name;
            }

            float x = centred ? (doc.width - made.w) * 0.5f : designX - made.w * 0.5f;
            float y = centred ? (doc.height - made.h) * 0.5f : designY - made.h * 0.5f;
            made.x = snapped(x - px);
            made.y = snapped(y - py);
            insert(made);
            selected = made.name;
        });
        editor.message(Language.text("editor.ui.dazu", Language.text("editor.ui.art." + type)));
    }

    private void insert(UiDocument.Element made) {
        doc.elements.add(made);
        doc.order();
    }

    static UiDocument.Element template(String type, String name) {
        UiDocument.Element e;

        switch (type) {
            case "rahmen" -> {
                e = new UiDocument.Element(type, name, 0, 0, 420, 320);
                e.set("farbe", "#1B1E26E6");
                e.set("rand", "#3A4050");
            }
            case "text" -> {
                e = new UiDocument.Element(type, name, 0, 0, 320, 44);
                e.set("text", "Überschrift");
                e.set("schrift", "28");
                e.set("farbe", "#FFFFFF");
            }
            case "knopf" -> {
                e = new UiDocument.Element(type, name, 0, 0, 260, 52);
                e.set("text", "Knopf");
                e.set("farbe", "#2B5C9E");
                e.set("textfarbe", "#FFFFFF");
                e.set("schrift", "20");
            }
            case "bild" -> e = new UiDocument.Element(type, name, 0, 0, 160, 160);
            case "haken" -> {
                e = new UiDocument.Element(type, name, 0, 0, 260, 36);
                e.set("text", "Haken");
            }
            case "regler" -> {
                e = new UiDocument.Element(type, name, 0, 0, 320, 52);
                e.set("text", "Lautstärke");
                e.set("min", "0");
                e.set("max", "1");
                e.set("wert", "0.5");
            }
            case "eingabe" -> {
                e = new UiDocument.Element(type, name, 0, 0, 320, 42);
                e.set("platzhalter", "Name eingeben");
            }
            default -> {
                e = new UiDocument.Element("auswahl", name, 0, 0, 320, 46);
                e.set("text", "Auswahl");
                e.set("optionen", "Leicht|Mittel|Schwer");
            }
        }
        return e;
    }

    void removeSelected() {
        UiDocument.Element element = selection();

        if (element == null) {
            return;
        }
        edit(null, () -> doc.remove(element));
        selected = null;
    }

    void duplicateSelected() {
        UiDocument.Element element = selection();

        if (element == null) {
            return;
        }
        edit(null, () -> selected = copyInto(element, element.parent, 16.0f).name);
    }

    void copy() {
        clipboard = selection() == null ? null : selection().copy();
    }

    void paste() {
        if (clipboard == null || doc == null) {
            return;
        }
        UiDocument.Element source = doc.find(clipboard.name) != null ? doc.find(clipboard.name) : clipboard;
        String parent = doc.find(clipboard.parent) != null ? clipboard.parent : "";
        edit(null, () -> selected = copyInto(source, parent, 16.0f).name);
    }

    private UiDocument.Element copyInto(UiDocument.Element source, String parent, float offset) {
        UiDocument.Element made = source.copy();
        made.name = doc.unique(source.name);
        made.parent = parent;
        made.x += offset;
        made.y += offset;
        doc.elements.add(made);

        if (doc.find(source.name) != null && source.container()) {
            for (UiDocument.Element child : doc.children(source.name)) {
                copyInto(child, made.name, 0.0f);
            }
        }
        doc.order();
        return made;
    }

    void arrange(int direction) {
        UiDocument.Element element = selection();

        if (element == null) {
            return;
        }
        edit(null, () -> {
            List<UiDocument.Element> siblings = doc.children(element.parent);
            int at = siblings.indexOf(element);
            int to = Math.max(0, Math.min(siblings.size() - 1, direction > 1 ? siblings.size() - 1 : direction < -1 ? 0 : at + direction));

            if (at == to) {
                return;
            }

            UiDocument.Element other = siblings.get(to);
            List<UiDocument.Element> all = doc.elements;
            all.remove(element);
            int target = all.indexOf(other);
            all.add(to > at ? target + 1 : target, element);
            doc.order();
        });
    }

    void reparent(UiDocument.Element element, String parent) {
        if (element == null || element.parent.equals(parent)) {
            return;
        }
        UiDocument.Element box = doc.find(parent);

        if (box != null && (box == element || doc.inside(box, element))) {
            return;
        }
        edit(null, () -> {
            float[] at = doc.absolute(element);
            float[] base = box == null ? new float[] { 0.0f, 0.0f } : doc.absolute(box);
            element.parent = box == null ? "" : box.name;
            element.x = at[0] - base[0];
            element.y = at[1] - base[1];
            doc.order();
        });
    }

    void update(float dt) {
        if (doc == null || !stage.visible) {
            return;
        }

        Input input = editor.input();
        float mx = editor.pointerX();
        float my = editor.pointerY();
        boolean down = input.mouseDown(Input.MOUSE_LEFT);
        boolean overStage = gui.popup() == null && gui.frameAt(mx, my) == stage;
        boolean pressedNow = down && !wasDown;
        float dx = (mx - viewX) / zoom;
        float dy = (my - viewY) / zoom;
        guides.clear();
        hovered = overStage && drag == Drag.NONE ? elementAt(dx, dy) : null;

        if (overStage && input.scroll() != 0.0f && drag != Drag.PAN) {
            zoomAround(zoom * (float) Math.pow(1.15, input.scroll()), mx, my);
        }

        boolean panButton = input.mouseDown(Input.MOUSE_RIGHT) || input.mouseDown(Input.MOUSE_MIDDLE)
                || down && editor.down(Key.SPACE);

        if (drag == Drag.NONE && panButton && overStage && (input.lastButton() == Input.MOUSE_RIGHT
                || input.lastButton() == Input.MOUSE_MIDDLE || pressedNow)) {
            drag = Drag.PAN;
            grabX = mx - viewX;
            grabY = my - viewY;
        }

        switch (drag) {
            case PAN -> {
                if (!panButton) {
                    drag = Drag.NONE;
                } else {
                    viewX = mx - grabX;
                    viewY = my - grabY;
                }
            }
            case MOVE -> {
                if (!down) {
                    finishDrag();
                } else {
                    moveSelected(dx, dy);
                }
            }
            case RESIZE -> {
                if (!down) {
                    finishDrag();
                } else {
                    resizeSelected(dx, dy);
                }
            }
            case DROP -> {
                if (!down) {
                    if (overStage) {
                        add(dropping, snapped(dx), snapped(dy), false);
                    }
                    dropping = null;
                    drag = Drag.NONE;
                }
            }
            default -> {
                if (pressedNow && overStage && input.lastButton() == Input.MOUSE_LEFT) {
                    press(mx, my, dx, dy);
                }
            }
        }

        wasDown = down;
        panels.refresh();
    }

    void beginDrop(String type) {
        dropping = type;
        drag = Drag.DROP;
    }

    boolean dropping() {
        return drag == Drag.DROP;
    }

    private void press(float mx, float my, float dx, float dy) {
        gui.focus(null);
        UiDocument.Element chosen = selection();

        if (chosen != null) {
            handle = handleAt(chosen, mx, my);

            if (handle >= 0) {
                start(chosen, dx, dy, Drag.RESIZE);
                return;
            }
        }

        String hit = elementAt(dx, dy);
        selected = hit;

        if (hit != null) {
            start(doc.find(hit), dx, dy, Drag.MOVE);
        }
    }

    private void start(UiDocument.Element element, float dx, float dy, Drag kind) {
        drag = kind;
        grabX = dx;
        grabY = dy;
        startRect = new float[] { element.x, element.y, element.w, element.h };
        pending = doc.text();
        mergeKey = null;
    }

    private void finishDrag() {
        drag = Drag.NONE;
        handle = -1;

        if (pending != null && !pending.equals(doc.text())) {
            undo.push(pending);

            while (undo.size() > MOST_UNDO) {
                undo.removeLast();
            }
            redo.clear();
            changed = true;
            version++;
        }
        pending = null;
    }

    private void moveSelected(float dx, float dy) {
        UiDocument.Element element = selection();

        if (element == null) {
            return;
        }

        float nx = startRect[0] + dx - grabX;
        float ny = startRect[1] + dy - grabY;
        float[] base = parentOrigin(element);
        float[] snapped = snapMove(element, base[0] + nx, base[1] + ny, element.w, element.h);
        element.x = snapped[0] - base[0];
        element.y = snapped[1] - base[1];
        rebuild();
    }

    private void resizeSelected(float dx, float dy) {
        UiDocument.Element element = selection();

        if (element == null) {
            return;
        }

        float ddx = dx - grabX;
        float ddy = dy - grabY;
        float x = startRect[0];
        float y = startRect[1];
        float w = startRect[2];
        float h = startRect[3];
        int column = handle % 3;
        int row = handle / 3;

        if (column == 0) {
            float right = x + w;
            x = Math.min(snapped(x + ddx), right - 4.0f);
            w = right - x;
        } else if (column == 2) {
            w = Math.max(snapped(x + w + ddx) - x, 4.0f);
        }
        if (row == 0) {
            float bottom = y + h;
            y = Math.min(snapped(y + ddy), bottom - 4.0f);
            h = bottom - y;
        } else if (row == 2) {
            h = Math.max(snapped(y + h + ddy) - y, 4.0f);
        }

        element.x = x;
        element.y = y;
        element.w = w;
        element.h = h;
        rebuild();
    }

    private float[] parentOrigin(UiDocument.Element element) {
        UiDocument.Element parent = doc.find(element.parent);
        return parent == null ? new float[] { 0.0f, 0.0f } : doc.absolute(parent);
    }

    private float[] snapMove(UiDocument.Element moving, float ax, float ay, float w, float h) {
        float reach = SNAP / zoom;
        float bestX = reach;
        float bestY = reach;
        float shiftX = 0.0f;
        float shiftY = 0.0f;
        float[] guideX = null;
        float[] guideY = null;
        List<float[]> targets = new ArrayList<>();
        UiDocument.Element parent = doc.find(moving.parent);
        float[] origin = parent == null ? new float[] { 0.0f, 0.0f } : doc.absolute(parent);
        float pw = parent == null ? doc.width : parent.w;
        float ph = parent == null ? doc.height : parent.h;
        targets.add(new float[] { origin[0], origin[1], pw, ph });

        for (UiDocument.Element other : doc.children(moving.parent)) {
            if (other != moving) {
                float[] at = doc.absolute(other);
                targets.add(new float[] { at[0], at[1], other.w, other.h });
            }
        }

        float[] mine = { ax, ax + w * 0.5f, ax + w };
        float[] mineY = { ay, ay + h * 0.5f, ay + h };

        for (float[] t : targets) {
            float[] lines = { t[0], t[0] + t[2] * 0.5f, t[0] + t[2] };
            float[] linesY = { t[1], t[1] + t[3] * 0.5f, t[1] + t[3] };

            for (float edge : mine) {
                for (float line : lines) {
                    if (Math.abs(line - edge) < bestX) {
                        bestX = Math.abs(line - edge);
                        shiftX = line - edge;
                        guideX = new float[] { line, Math.min(t[1], ay), line, Math.max(t[1] + t[3], ay + h) };
                    }
                }
            }
            for (float edge : mineY) {
                for (float line : linesY) {
                    if (Math.abs(line - edge) < bestY) {
                        bestY = Math.abs(line - edge);
                        shiftY = line - edge;
                        guideY = new float[] { Math.min(t[0], ax), line, Math.max(t[0] + t[2], ax + w), line };
                    }
                }
            }
        }

        float x = guideX != null ? ax + shiftX : snapped(ax - origin[0]) + origin[0];
        float y = guideY != null ? ay + shiftY : snapped(ay - origin[1]) + origin[1];

        if (guideX != null) {
            guides.add(guideX);
        }
        if (guideY != null) {
            guides.add(guideY);
        }
        return new float[] { x, y };
    }

    float snapped(float value) {
        boolean on = grid != (editor.down(Key.CONTROL) || editor.down(Key.RIGHT_CONTROL));
        return on ? Math.round(value / 4.0f) * 4.0f : Math.round(value);
    }

    private String elementAt(float dx, float dy) {
        for (int i = doc.elements.size() - 1; i >= 0; i--) {
            UiDocument.Element e = doc.elements.get(i);
            Widget widget = widgets.get(e.name);

            if (widget != null && shown(e) && dx >= widget.x && dx <= widget.x + widget.width && dy >= widget.y
                    && dy <= widget.y + widget.height) {
                return e.name;
            }
        }
        return null;
    }

    private boolean shown(UiDocument.Element e) {
        UiDocument.Element walk = e;

        while (walk != null) {
            Widget widget = widgets.get(walk.name);

            if (widget == null || !widget.visible && !walk.name.equals(selected)) {
                return false;
            }
            walk = doc.find(walk.parent);
        }
        return true;
    }

    private UiDocument.Element boxAt(float dx, float dy, UiDocument.Element except) {
        for (int i = doc.elements.size() - 1; i >= 0; i--) {
            UiDocument.Element e = doc.elements.get(i);
            Widget widget = widgets.get(e.name);

            if (e.container() && e != except && widget != null && dx >= widget.x && dx <= widget.x + widget.width
                    && dy >= widget.y && dy <= widget.y + widget.height) {
                return e;
            }
        }
        return null;
    }

    private int handleAt(UiDocument.Element element, float mx, float my) {
        Widget widget = widgets.get(element.name);

        if (widget == null) {
            return -1;
        }

        float[] r = screenRect(widget);

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                if (row == 1 && column == 1) {
                    continue;
                }
                float hx = r[0] + r[2] * column * 0.5f;
                float hy = r[1] + r[3] * row * 0.5f;

                if (Math.abs(mx - hx) <= HANDLE && Math.abs(my - hy) <= HANDLE) {
                    return row * 3 + column;
                }
            }
        }
        return -1;
    }

    private float[] screenRect(Widget widget) {
        return new float[] { viewX + widget.x * zoom, viewY + widget.y * zoom, widget.width * zoom, widget.height * zoom };
    }

    void nudge(float dx, float dy) {
        UiDocument.Element element = selection();

        if (element == null) {
            return;
        }
        edit("schieben", () -> {
            element.x += dx;
            element.y += dy;
        });
    }

    void shortcuts(boolean allowed) {
        boolean control = editor.down(Key.CONTROL) || editor.down(Key.RIGHT_CONTROL);
        boolean shift = editor.down(Key.SHIFT) || editor.down(Key.RIGHT_SHIFT);
        float step = shift ? 10.0f : 1.0f;
        boolean left = editor.tapped(Key.LEFT);
        boolean right = editor.tapped(Key.RIGHT);
        boolean up = editor.tapped(Key.UP);
        boolean downKey = editor.tapped(Key.DOWN);
        boolean delete = editor.tapped(Key.DELETE);
        boolean escape = editor.tapped(Key.ESCAPE);
        boolean c = editor.tapped(Key.C);
        boolean v = editor.tapped(Key.V);
        boolean d = editor.tapped(Key.D);
        boolean z = editor.tapped(Key.Z);
        boolean y = editor.tapped(Key.Y);
        boolean s = editor.tapped(Key.S);
        boolean zero = editor.tapped(Key.NUM_0);
        boolean one = editor.tapped(Key.NUM_1);

        if (!allowed) {
            return;
        }
        if (control) {
            if (s) editor.save();
            if (z) undo();
            if (y) redo();
            if (d) duplicateSelected();
            if (c) copy();
            if (v) paste();
            if (zero) fit();
            if (one) actual();
            return;
        }
        if (left) nudge(-step, 0.0f);
        if (right) nudge(step, 0.0f);
        if (up) nudge(0.0f, -step);
        if (downKey) nudge(0.0f, step);
        if (delete) removeSelected();
        if (escape) selected = null;
    }

    String codeFor(UiDocument.Element element) {
        String layout = "ui";

        if (element == null) {
            return "Layout " + layout + " = layout(\"" + name() + "\");";
        }
        return switch (element.type) {
            case "knopf" -> layout + ".onPress(\"" + element.name + "\", () -> ...);";
            case "regler" -> layout + ".onChange(\"" + element.name + "\", wert -> ...);";
            case "haken" -> layout + ".onToggle(\"" + element.name + "\", an -> ...);";
            case "auswahl" -> layout + ".onSelect(\"" + element.name + "\", (nr, text) -> ...);";
            case "eingabe" -> layout + ".onEnter(\"" + element.name + "\", text -> ...);";
            case "text" -> layout + ".text(\"" + element.name + "\", \"Punkte: \" + punkte);";
            default -> layout + ".show(\"" + element.name + "\", true);";
        };
    }

    private void drawCanvas(Text text, Theme theme) {
        if (doc == null) {
            return;
        }

        float ox = text.offsetX();
        float oy = text.offsetY();
        float bx = viewX - ox;
        float by = viewY - oy;
        float bw = doc.width * zoom;
        float bh = doc.height * zoom;

        if (!showScene) {
            text.rect(bx, by, bw, bh, BOARD);

            if (grid && zoom * 40.0f >= 6.0f) {
                float step = 40.0f;

                for (float gx = step; gx < doc.width; gx += step) {
                    text.rect(bx + gx * zoom, by, 1.0f, bh, GRID);
                }
                for (float gy = step; gy < doc.height; gy += step) {
                    text.rect(bx, by + gy * zoom, bw, 1.0f, GRID);
                }
            }
        }

        text.outline(bx - 1.0f, by - 1.0f, bw + 2.0f, bh + 2.0f, BOARD_EDGE, 1.0f);
        String title = doc.name + (changed ? " *" : "") + "   " + UiDocument.format(doc.width) + " × " + UiDocument.format(doc.height);
        text.draw(title, bx, by - text.height(theme.scale) - 4.0f, theme.scale, LABEL);

        if (doc.elements.isEmpty()) {
            String hint = Language.text("editor.ui.leer");
            float hw = text.width(hint, theme.scale);
            text.draw(hint, bx + (bw - hw) * 0.5f, by + bh * 0.5f - 10.0f, theme.scale, LABEL);
        }

        float clipX = stage.x;
        float clipY = stage.y;
        text.noClip(true);
        text.offset(0.0f, 0.0f);
        text.zoom(zoom, viewX, viewY);
        text.clip((clipX - viewX) / zoom, (clipY - viewY) / zoom, stage.width / zoom, stage.height / zoom);
        preview.paint(text, look);
        preview.drawOver(text, look);
        text.unclip();
        text.zoom(1.0f, 0.0f, 0.0f);
        text.offset(ox, oy);
        text.noClip(false);

        if (hovered != null && !hovered.equals(selected) && widgets.get(hovered) != null) {
            float[] r = screenRect(widgets.get(hovered));
            text.outline(r[0] - ox, r[1] - oy, r[2], r[3], HOVER, 1.0f);
        }

        UiDocument.Element chosen = selection();

        if (chosen != null && widgets.get(chosen.name) != null) {
            float[] r = screenRect(widgets.get(chosen.name));
            float x = r[0] - ox;
            float y = r[1] - oy;
            text.outline(x - 1.0f, y - 1.0f, r[2] + 2.0f, r[3] + 2.0f, PICK, 2.0f);

            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 3; column++) {
                    if (row == 1 && column == 1) {
                        continue;
                    }
                    float hx = x + r[2] * column * 0.5f;
                    float hy = y + r[3] * row * 0.5f;
                    text.rect(hx - 4.0f, hy - 4.0f, 8.0f, 8.0f, WHITE);
                    text.outline(hx - 4.0f, hy - 4.0f, 8.0f, 8.0f, PICK, 1.5f);
                }
            }

            String size = UiDocument.format(chosen.w) + " × " + UiDocument.format(chosen.h);
            float tw = text.width(size, theme.scale * 0.9f) + 10.0f;
            float th = text.height(theme.scale * 0.9f) + 2.0f;
            text.rect(x + (r[2] - tw) * 0.5f, y + r[3] + 8.0f, tw, th, TAG);
            text.draw(size, x + (r[2] - tw) * 0.5f + 5.0f, y + r[3] + 9.0f, theme.scale * 0.9f, WHITE);
            text.draw(chosen.name, x, y - text.height(theme.scale * 0.9f) - 3.0f, theme.scale * 0.9f, TAG);
        }

        for (float[] g : guides) {
            text.line(viewX + g[0] * zoom - ox, viewY + g[1] * zoom - oy, viewX + g[2] * zoom - ox, viewY + g[3] * zoom - oy,
                    1.0f, GUIDE);
        }

        if (drag == Drag.DROP && dropping != null) {
            UiDocument.Element ghost = template(dropping, dropping);
            float mx = editor.pointerX();
            float my = editor.pointerY();
            float gw = ghost.w * zoom;
            float gh = ghost.h * zoom;
            text.rect(mx - gw * 0.5f - ox, my - gh * 0.5f - oy, gw, gh, GHOST);
            text.outline(mx - gw * 0.5f - ox, my - gh * 0.5f - oy, gw, gh, PICK, 1.0f);
        }

        String scale = Math.round(zoom * gui.scale() * 100.0f) + " %";
        text.draw(scale, stage.width - text.width(scale, theme.scale) - 10.0f, stage.height - text.height(theme.scale) - 6.0f,
                theme.scale, LABEL);
    }
}
