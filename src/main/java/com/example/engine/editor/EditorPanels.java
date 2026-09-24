package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.ui.Button;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.TextField;

final class EditorPanels {
    private static final float MARGIN = 8.0f;
    private static final float TOP = 64.0f;
    private static final float BOTTOM = 70.0f;
    private static final float LIST_WIDTH = 270.0f;
    private static final float PROPS_WIDTH = 440.0f;

    private final Editor editor;
    private final Gui gui;
    private final Frame toolbar;
    private final Frame contents;
    private final Frame properties;
    private final Frame statusBar;
    private final Button snap;
    private final Button undo;
    private final Button redo;
    private final Label status;
    private final Label help;
    private final List<TextField> fields = new ArrayList<>();

    private String listShown = "";
    private String propsShown = "";

    EditorPanels(Editor editor, Gui gui) {
        this.editor = editor;
        this.gui = gui;

        toolbar = gui.add(new Frame("").bare().anchor(0.5f, 0.0f).fitContent());
        Panel row = toolbar.stack(Panel.row());
        row.add(new Button("").onPress(editor::save)).key("editor.speichern");
        undo = row.add(new Button("").onPress(editor::undo));
        undo.key("editor.rueckgaengig");
        redo = row.add(new Button("").onPress(editor::redo));
        redo.key("editor.wiederholen");
        snap = row.add(new Button("").onPress(editor::toggleSnap));
        row.add(new Button("").onPress(() -> editor.play(true))).key("editor.spielen");
        row.add(new Button("").onPress(() -> editor.add("wuerfel"))).key("editor.neu.wuerfel");
        row.add(new Button("").onPress(() -> editor.add("kugel"))).key("editor.neu.kugel");
        row.add(new Button("").onPress(() -> editor.add("licht"))).key("editor.neu.licht");
        row.add(new Button("").onPress(() -> editor.add("punkt"))).key("editor.neu.punkt");

        contents = gui.add(new Frame(""));
        contents.key("editor.inhalt");
        contents.scrollable = true;
        contents.draggable = false;

        properties = gui.add(new Frame(""));
        properties.key("editor.eigenschaften");
        properties.scrollable = true;
        properties.draggable = false;

        statusBar = gui.add(new Frame("").bare());
        statusBar.draggable = false;
        status = statusBar.stack(new Label(""));
        help = statusBar.stack(new Label("").tint(gui.theme.textOff));
        help.key("editor.hilfe");
    }

    void show(boolean visible) {
        toolbar.visible = visible;
        contents.visible = visible;
        properties.visible = visible;
        statusBar.visible = true;
    }

    void refresh() {
        float width = gui.screenWidth();
        float height = gui.screenHeight();

        contents.at(MARGIN, TOP);
        contents.size(LIST_WIDTH, Math.max(height - TOP - BOTTOM - MARGIN, 120.0f));
        properties.at(width - PROPS_WIDTH - MARGIN, TOP);
        properties.size(PROPS_WIDTH, Math.max(height - TOP - BOTTOM - MARGIN, 120.0f));
        statusBar.at(MARGIN, height - BOTTOM);
        statusBar.size(width - MARGIN * 2.0f, BOTTOM - MARGIN);

        snap.caption = Language.text(editor.snapping() ? "editor.raster.an" : "editor.raster.aus");
        undo.enabled = editor.document().canUndo();
        redo.enabled = editor.document().canRedo();
        status.caption = statusText();

        if (editor.tool() == Editor.Tool.NONE) {
            fillList();
            fillProperties();
        }
    }

    private String statusText() {
        WorldDocument doc = editor.document();
        WorldDocument.Entry entry = editor.selection();
        StringBuilder text = new StringBuilder();

        text.append(editor.worldName()).append(doc.changed() ? " *" : "");

        if (entry != null) {
            Vertex at = doc.position(entry);
            text.append("   |   ").append(doc.name(entry));

            if (at != null) {
                text.append(String.format("  (%.2f  %.2f  %.2f)", at.x, at.y, at.z));
            }
        }
        if (editor.tool() != Editor.Tool.NONE) {
            text.append("   |   ").append(Language.text("editor.werkzeug." + editor.tool().name().toLowerCase()));

            if (editor.axis() >= 0) {
                text.append(' ').append("XYZ".charAt(editor.axis()));
            }
        }
        if (editor.error() != null) {
            text.append("   |   ").append(editor.error());
        } else if (!editor.message().isEmpty()) {
            text.append("   |   ").append(editor.message());
        }
        return text.toString();
    }

    private void fillList() {
        WorldDocument doc = editor.document();
        WorldDocument.Entry chosen = editor.selection();
        String shown = doc.version() + ":" + (chosen == null ? -1 : chosen.line);

        if (shown.equals(listShown)) {
            return;
        }

        listShown = shown;
        Panel body = contents.body;
        float scroll = body.scroll;
        body.clear();

        for (WorldDocument.Entry entry : doc.entries()) {
            int line = entry.line;
            Button button = body.add(new Button(doc.name(entry) + "  ·" + (line + 1)));
            button.selected = chosen != null && chosen.line == line;
            button.onPress(() -> editor.select(editor.document().entryAt(line)));
        }
        body.scroll = scroll;
    }

    private void fillProperties() {
        WorldDocument doc = editor.document();
        WorldDocument.Entry entry = editor.selection();
        String shown = doc.version() + ":" + (entry == null ? -1 : entry.line);

        if (shown.equals(propsShown) || fields.contains(gui.typing())) {
            return;
        }

        propsShown = shown;
        Panel body = properties.body;
        body.clear();
        fields.clear();

        if (entry == null) {
            body.add(new Label(Language.text("editor.nichts")));
            body.add(new Label(Language.text("editor.tipp")).tint(gui.theme.textOff));
            return;
        }

        body.add(new Label(doc.name(entry) + " - " + entry.keyword + ", " + Language.text("editor.zeile", entry.line + 1)));

        for (int i = entry.line; i < entry.end; i++) {
            TextField field = body.add(new TextField().text(doc.line(i).trim()));
            field.maxLength = 240;
            fields.add(field);
        }

        TextField extra = body.add(new TextField());
        extra.maxLength = 240;
        extra.placeholder(Language.text("editor.zusatz"));
        fields.add(extra);

        Panel buttons = body.add(Panel.even(2));
        buttons.add(new Button(Language.text("editor.uebernehmen")).onPress(this::apply));
        buttons.add(new Button(Language.text("editor.hinsehen")).onPress(editor::focus));
        buttons.add(new Button(Language.text("editor.verdoppeln")).onPress(editor::duplicate));
        buttons.add(new Button(Language.text("editor.loeschen")).onPress(editor::remove));
    }

    private void apply() {
        WorldDocument.Entry entry = editor.selection();

        if (entry == null) {
            return;
        }

        List<String> lines = new ArrayList<>();

        for (TextField field : fields) {
            String text = field.text().trim();

            if (!text.isEmpty()) {
                lines.add(text);
            }
        }

        gui.focus(null);
        editor.apply(entry, lines);
        propsShown = "";
    }
}
