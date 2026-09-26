package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.ui.Button;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Tabs;
import com.example.engine.ui.TextField;

final class EditorPanels {
    private static final float MARGIN = 8.0f;
    private static final float TOP = 64.0f;
    private static final float BOTTOM = 70.0f;
    private static final float LIST_WIDTH = 290.0f;
    private static final float PROPS_WIDTH = 440.0f;
    private static final float TIMELINE = 350.0f;
    private static final String[] NEW = { "", "wuerfel", "kugel", "licht", "punkt" };

    private final Editor editor;
    private final Gui gui;
    private final Frame toolbar;
    private final Frame contents;
    private final Frame properties;
    private final Frame statusBar;
    private final Button snap;
    private final Button undo;
    private final Button redo;
    private final Button terrain;
    private final Button timelineButton;
    private final Label status;
    private final Label help;
    private final Tabs tabs;
    private final Panel list;
    private final AssetBrowser files;
    private final TimelinePanel timeline;
    private final List<TextField> fields = new ArrayList<>();
    private TextField prefabName;
    private TerrainPanel terrainPanel;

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
        Dropdown insert = row.add(new Dropdown(""));
        insert.addKey("editor.neu").addKey("editor.neu.wuerfel").addKey("editor.neu.kugel").addKey("editor.neu.licht")
                .addKey("editor.neu.punkt");
        insert.prefWidth = 150.0f;
        insert.onChange((index, option) -> {
            insert.choose(0);
            editor.add(NEW[index]);
        });
        terrain = row.add(new Button("").onPress(() -> editor.mode(
                editor.mode() == Editor.Mode.TERRAIN ? Editor.Mode.SELECT : Editor.Mode.TERRAIN)));
        terrain.key("editor.gelaende");
        timelineButton = row.add(new Button("").onPress(this::toggleTimeline));
        timelineButton.key("editor.zeitleiste");

        contents = gui.add(new Frame(""));
        contents.key("editor.inhalt");
        contents.scrollable = true;
        contents.draggable = false;
        tabs = contents.stack(new Tabs());
        list = tabs.page("editor.tab.welt");
        files = new AssetBrowser(editor, tabs.page("editor.tab.dateien"));

        properties = gui.add(new Frame(""));
        properties.key("editor.eigenschaften");
        properties.scrollable = true;
        properties.draggable = false;

        timeline = new TimelinePanel(editor, gui);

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

        if (!visible) {
            timeline.visible(false);
        }
    }

    void openSequence(String name) {
        timeline.open(name);
    }

    void close() {
        timeline.close();
    }

    void rebuilt() {
        propsShown = "";
        listShown = "";
    }

    void keep() {
        propsShown = propsKey();
    }

    void refresh(float dt) {
        float width = gui.screenWidth();
        float height = gui.screenHeight();
        float lower = timeline.visible() ? TIMELINE + MARGIN : 0.0f;
        float tall = Math.max(height - TOP - BOTTOM - MARGIN - lower, 120.0f);

        contents.at(MARGIN, TOP);
        contents.size(LIST_WIDTH, tall);
        properties.at(width - PROPS_WIDTH - MARGIN, TOP);
        properties.size(PROPS_WIDTH, tall);
        timeline.frame().at(MARGIN, height - BOTTOM - TIMELINE);
        timeline.frame().size(width - MARGIN * 2.0f, TIMELINE - MARGIN);
        statusBar.at(MARGIN, height - BOTTOM);
        statusBar.size(width - MARGIN * 2.0f, BOTTOM - MARGIN);

        snap.caption = Language.text(editor.snapping() ? "editor.raster.an" : "editor.raster.aus");
        undo.enabled = editor.document().canUndo();
        redo.enabled = editor.document().canRedo();
        terrain.selected = editor.mode() == Editor.Mode.TERRAIN;
        timelineButton.selected = timeline.visible();
        status.caption = statusText();
        timeline.refresh(dt);

        if (tabs.selected() == 1) {
            files.refresh(dt);
        }
        if (editor.tool() == Editor.Tool.NONE) {
            fillList();
            fillProperties();
        }
        if (terrainPanel != null) {
            terrainPanel.refresh();
        }
    }

    private void toggleTimeline() {
        timeline.visible(!timeline.visible());
    }

    private String statusText() {
        WorldDocument doc = editor.document();
        List<WorldDocument.Entry> chosen = editor.selected();
        WorldDocument.Entry entry = editor.selection();
        StringBuilder text = new StringBuilder();

        text.append(editor.worldName()).append(editor.unsaved() ? " *" : "");

        if (editor.mode() == Editor.Mode.TERRAIN) {
            text.append("   |   ").append(Language.text("editor.gelaende"));
        } else if (chosen.size() > 1) {
            text.append("   |   ").append(Language.text("editor.mehrere", chosen.size()));
        } else if (entry != null) {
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
        StringBuilder key = new StringBuilder().append(doc.version());

        for (WorldDocument.Entry entry : editor.selected()) {
            key.append(':').append(entry.line);
        }

        String shown = key.toString();

        if (shown.equals(listShown)) {
            return;
        }

        listShown = shown;
        float scroll = contents.scroll;
        list.clear();

        for (WorldDocument.Entry entry : doc.entries()) {
            int line = entry.line;
            Button button = list.add(new Button(doc.name(entry) + "  ·" + (line + 1)));
            button.selected = editor.isSelected(entry);
            button.onPress(() -> editor.choose(editor.document().entryAt(line), editor.adding()));
        }
        contents.scroll = scroll;
    }

    private String propsKey() {
        StringBuilder key = new StringBuilder(editor.mode().name()).append(':').append(editor.document().version());

        for (WorldDocument.Entry entry : editor.selected()) {
            key.append(':').append(entry.line);
        }
        return key.toString();
    }

    private void fillProperties() {
        String shown = propsKey();

        if (shown.equals(propsShown) || fields.contains(gui.typing()) || prefabName != null && gui.typing() == prefabName) {
            return;
        }
        if (propsShown.startsWith(editor.mode().name()) && editor.mode() == Editor.Mode.TERRAIN) {
            propsShown = shown;
            return;
        }

        propsShown = shown;
        Panel body = properties.body;
        body.clear();
        fields.clear();
        prefabName = null;
        terrainPanel = null;

        if (editor.mode() == Editor.Mode.TERRAIN) {
            terrainPanel = new TerrainPanel(editor, body);
            return;
        }

        WorldDocument doc = editor.document();
        List<WorldDocument.Entry> chosen = editor.selected();
        WorldDocument.Entry entry = editor.selection();

        if (entry == null) {
            body.add(new Label(Language.text("editor.nichts")));
            body.add(new Label(Language.text("editor.tipp")).tint(gui.theme.textOff).wrap());
            return;
        }

        if (chosen.size() > 1) {
            body.add(new Label(Language.text("editor.mehrere", chosen.size())));
            body.add(new Label(Language.text("editor.mehrere.tipp")).tint(gui.theme.textOff).wrap());
            Panel buttons = body.add(Panel.even(3));
            buttons.add(new Button(Language.text("editor.hinsehen")).onPress(editor::focus));
            buttons.add(new Button(Language.text("editor.verdoppeln")).onPress(editor::duplicate));
            buttons.add(new Button(Language.text("editor.loeschen")).onPress(editor::remove));
            prefabRow(body);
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

        String material = editor.materialName(entry);

        if (material != null && MaterialBlock.find(doc, material) != null) {
            body.gap(10.0f);
            new MaterialPanel(editor, entry, material, body, this);
        }

        body.gap(10.0f);
        prefabRow(body);
    }

    private void prefabRow(Panel body) {
        body.add(new Label(Language.text("editor.bauteil")));
        Panel row = body.add(Panel.row());
        prefabName = row.add(new TextField());
        prefabName.placeholder(Language.text("editor.bauteil.name"));
        prefabName.maxLength = 40;
        prefabName.grow = 1.0f;
        TextField field = prefabName;
        row.add(new Button(Language.text("editor.bauteil.speichern")).onPress(() -> {
            gui.focus(null);

            if (editor.savePrefab(field.text())) {
                propsShown = "";
            }
        }));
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
