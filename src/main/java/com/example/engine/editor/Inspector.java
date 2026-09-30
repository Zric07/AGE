package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.assets.Resources;
import com.example.engine.math.Vertex;
import com.example.engine.ui.Button;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.TextField;
import com.example.engine.ui.ValueField;

final class Inspector {
    private static final float[] X_COLOR = { 0.95f, 0.45f, 0.42f, 1.0f };
    private static final float[] Y_COLOR = { 0.50f, 0.88f, 0.45f, 1.0f };
    private static final float[] Z_COLOR = { 0.45f, 0.62f, 1.0f, 1.0f };

    private final Editor editor;
    private final Gui gui;
    private final Panel body;
    private final List<TextField> lines = new ArrayList<>();
    private final ValueField[] position = new ValueField[3];
    private final ValueField[] rotation = new ValueField[3];
    private final ValueField[] size = new ValueField[3];
    private TextField prefabName;
    private TextField nameField;
    private boolean advanced;
    private String shown = "";
    private int quietVersion = -1;
    private AddonPanel addons;

    Inspector(Editor editor, Panel body) {
        this.editor = editor;
        this.gui = editor.gui();
        this.body = body;
    }

    void rebuilt() {
        if (quietVersion == editor.document().version()) {
            return;
        }
        shown = "";
    }

    void refill() {
        shown = "";
        quietVersion = -1;
    }

    void keep() {
        shown = key();
        quietVersion = editor.document().version();
    }

    void refresh() {
        String key = key();

        if (key.equals(shown) || addons != null && addons.dragging()) {
            live();
            return;
        }
        if (typing()) {
            return;
        }

        shown = key;
        fill();
    }

    private boolean typing() {
        TextField typing = gui.typing();
        return typing != null && (lines.contains(typing) || typing == prefabName || typing == nameField
                || contains(position, typing) || contains(rotation, typing) || contains(size, typing));
    }

    private static boolean contains(ValueField[] fields, TextField field) {
        for (ValueField f : fields) {
            if (f == field) {
                return true;
            }
        }
        return false;
    }

    private String key() {
        StringBuilder key = new StringBuilder().append(advanced);
        WorldDocument doc = editor.document();

        for (WorldDocument.Entry entry : editor.selected()) {
            key.append(':').append(entry.line).append('-').append(entry.end).append(entry.keyword).append(doc.name(entry));
        }
        return key.toString();
    }

    private void live() {
        WorldDocument.Entry entry = editor.selection();

        if (entry == null || editor.selected().size() != 1) {
            return;
        }

        WorldDocument doc = editor.document();
        show(position, doc.position(entry));

        if (entry.turns()) {
            show(rotation, doc.rotation(entry));
            show(size, doc.scale(entry));
        }
    }

    private static void show(ValueField[] fields, Vertex value) {
        if (value == null || fields[0] == null) {
            return;
        }
        fields[0].show(value.x);
        fields[1].show(value.y);
        fields[2].show(value.z);
    }

    private void fill() {
        body.clear();
        lines.clear();
        prefabName = null;
        nameField = null;
        position[0] = null;
        rotation[0] = null;
        size[0] = null;
        addons = null;

        WorldDocument doc = editor.document();
        List<WorldDocument.Entry> chosen = editor.selected();
        WorldDocument.Entry entry = editor.selection();

        if (entry == null) {
            body.add(new Label(Language.text("editor.nichts")));
            body.add(new Label(Language.text("editor.tipp")).tint(gui.theme.textOff).wrap());
            body.gap(8.0f);
            body.add(new Button(Language.text("editor.hilfe.erste")).onPress(editor::showHelp))
                    .tip(Language.text("editor.hilfe.erste.tipp"));
            return;
        }

        if (chosen.size() > 1) {
            body.add(new Label(Language.text("editor.mehrere", chosen.size())));
            body.add(new Label(Language.text("editor.mehrere.tipp")).tint(gui.theme.textOff).wrap());
            actions(body);
            body.gap(10.0f);
            prefabRow(body);
            return;
        }

        body.add(new Label(Outline.kind(entry.keyword) + ": " + doc.name(entry)));

        if (doc.nameable(entry)) {
            Panel row = body.add(Panel.row());
            row.add(new Label(Language.text("editor.name"))).prefWidth = 90.0f;
            nameField = row.add(new TextField().text(doc.name(entry)));
            nameField.grow = 1.0f;
            nameField.maxLength = 40;
            nameField.tip(Language.text("editor.name.tipp"));
            nameField.onDone(text -> editor.rename(editor.selection(), text));
        }

        Vertex at = doc.position(entry);

        if (at != null) {
            vector(body, "editor.position", position, at, "editor.position.tipp", value -> editor.transform(editor.selection(), value, null, null));
        }
        if (entry.turns()) {
            vector(body, "editor.drehung", rotation, doc.rotation(entry), "editor.drehung.tipp",
                    value -> editor.transform(editor.selection(), null, value, null));
            vector(body, "editor.groesse", size, doc.scale(entry), "editor.groesse.tipp",
                    value -> editor.transform(editor.selection(), null, null, value));
        }

        actions(body);

        if (entry.keyword.equals("model")) {
            figure(body, doc, entry);
        }

        if (entry.keyword.equals("object") || entry.keyword.equals("model")) {
            body.gap(10.0f);
            addons = new AddonPanel(editor, entry, body, this::keep);
        }

        String material = editor.materialName(entry);

        if (material != null && MaterialBlock.find(doc, material) != null) {
            body.gap(10.0f);
            new MaterialPanel(editor, entry, material, body, this::keep);
        }

        body.gap(10.0f);
        prefabRow(body);
        body.gap(10.0f);
        expert(body, doc, entry);
    }

    private interface Change {
        void value(Vertex value);
    }

    private void vector(Panel parent, String caption, ValueField[] fields, Vertex value, String tip, Change change) {
        Panel row = parent.add(Panel.row());
        row.spacing = 4.0f;
        row.add(new Label(Language.text(caption))).prefWidth = 90.0f;
        float[][] colors = { X_COLOR, Y_COLOR, Z_COLOR };
        float[] start = { value.x, value.y, value.z };

        for (int i = 0; i < 3; i++) {
            row.add(new Label("XYZ".substring(i, i + 1)).tint(colors[i]));
            ValueField field = row.add(new ValueField(start[i]));
            field.grow = 1.0f;
            field.tip(Language.text(tip));
            fields[i] = field;
            field.onCommit(v -> change.value(new Vertex(fields[0].value(), fields[1].value(), fields[2].value())));
        }
    }

    private void actions(Panel parent) {
        Panel buttons = parent.add(Panel.even(3));
        buttons.add(new Button(Language.text("editor.hinsehen")).onPress(editor::focus)).tip(Language.text("editor.hinsehen.tipp"));
        buttons.add(new Button(Language.text("editor.verdoppeln")).onPress(editor::duplicate)).tip(Language.text("editor.verdoppeln.tipp"));
        buttons.add(new Button(Language.text("editor.loeschen")).onPress(editor::remove)).tip(Language.text("editor.loeschen.tipp"));
    }

    private void figure(Panel parent, WorldDocument doc, WorldDocument.Entry entry) {
        parent.gap(10.0f);
        parent.add(new Label(Language.text("editor.figur.animation")));
        List<String> graphs = new ArrayList<>();

        for (String file : Resources.list("/animations")) {
            if (file.endsWith(".anim")) {
                graphs.add(file.substring(0, file.length() - 5));
            }
        }

        String current = doc.attached(entry, "graph");
        Dropdown choice = parent.add(new Dropdown(Language.text("editor.figur.graph")));
        choice.add(Language.text("editor.figur.ohne"));
        graphs.forEach(choice::add);
        choice.choose(current == null ? 0 : graphs.indexOf(current) + 1);
        choice.tip(Language.text("editor.figur.graph.tipp"));
        choice.onChange((index, option) -> editor.attachGraph(editor.selection(), index == 0 ? null : graphs.get(index - 1)));
        parent.add(new Button(Language.text("editor.figur.bearbeiten")).onPress(() -> editor.editAnimation(editor.selection())))
                .tip(Language.text("editor.figur.bearbeiten.tipp"));
    }

    private void prefabRow(Panel parent) {
        parent.add(new Label(Language.text("editor.bauteil")));
        Panel row = parent.add(Panel.row());
        prefabName = row.add(new TextField());
        prefabName.placeholder(Language.text("editor.bauteil.name"));
        prefabName.maxLength = 40;
        prefabName.grow = 1.0f;
        prefabName.tip(Language.text("editor.bauteil.tipp"));
        TextField field = prefabName;
        row.add(new Button(Language.text("editor.bauteil.speichern")).onPress(() -> {
            gui.focus(null);

            if (editor.savePrefab(field.text())) {
                shown = "";
            }
        }));
    }

    private void expert(Panel parent, WorldDocument doc, WorldDocument.Entry entry) {
        Button toggle = parent.add(new Button((advanced ? "- " : "+ ") + Language.text("editor.erweitert")).leftAligned());
        toggle.tint = gui.theme.section;
        toggle.tip(Language.text("editor.erweitert.tipp"));
        toggle.onPress(() -> advanced = !advanced);

        if (!advanced) {
            return;
        }

        for (int i = entry.line; i < entry.end; i++) {
            TextField field = parent.add(new TextField().text(doc.line(i).trim()));
            field.maxLength = 240;
            lines.add(field);
        }

        TextField extra = parent.add(new TextField());
        extra.maxLength = 240;
        extra.placeholder(Language.text("editor.zusatz"));
        lines.add(extra);
        parent.add(new Button(Language.text("editor.uebernehmen")).onPress(this::apply)).tip(Language.text("editor.uebernehmen.tipp"));
    }

    private void apply() {
        WorldDocument.Entry entry = editor.selection();

        if (entry == null) {
            return;
        }

        List<String> texts = new ArrayList<>();

        for (TextField field : lines) {
            String text = field.text().trim();

            if (!text.isEmpty()) {
                texts.add(text);
            }
        }

        gui.focus(null);
        editor.apply(entry, texts);
        shown = "";
    }
}
