package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Slider;
import com.example.engine.ui.TextField;
import com.example.engine.ui.UiDocument;
import com.example.engine.ui.ValueField;

final class UiPanels {
    private static final String[] SWATCHES = { "#FFFFFF", "#D8DCE4", "#8A909C", "#1B1E26", "#000000", "#2B5C9E", "#3C8DFF",
            "#3FAE5A", "#E0B040", "#E0504A", "#9A5AE0", "#00000000" };

    private final UiWorkspace work;
    private final Editor editor;
    private final Gui gui;
    private final Frame left;
    private final Frame right;
    private final Label fileLabel;
    private final Panel layers;
    private final List<Button> layerButtons = new ArrayList<>();
    private final List<String> layerNames = new ArrayList<>();
    private final ValueField[] rect = new ValueField[4];
    private final List<Slider> sliders = new ArrayList<>();
    private String layerKey = "";
    private String shownKey = "";
    private int revision;

    private final class PaletteButton extends Button {
        private final String type;

        PaletteButton(String type) {
            super(Language.text("editor.ui.art." + type));
            this.type = type;
            onPress(() -> work.add(type, 0.0f, 0.0f, true));
            tip(Language.text("editor.ui.art." + type + ".tipp"));
        }

        @Override
        public void onClick(Gui gui) {
            super.onClick(gui);
            work.beginDrop(type);
        }
    }

    UiPanels(UiWorkspace work, Editor editor, Gui gui) {
        this.work = work;
        this.editor = editor;
        this.gui = gui;

        left = gui.add(new Frame(""));
        left.key("editor.ui.links");
        left.draggable = false;
        left.scrollable = true;
        left.visible = false;
        fileLabel = left.stack(new Label(""));
        Panel files = left.stack(Panel.even(3));
        files.spacing = 3.0f;
        files.add(new Button(Language.text("editor.ui.neu")).onPress(
                () -> editor.ask("editor.ui.neu.titel", "editor.ui.neu.name", work::create))).tip(Language.text("editor.ui.neu.tipp"));
        files.add(new Button(Language.text("editor.ui.oeffnen")).onPress(
                () -> editor.shell().choose("editor.ui.oeffnen.titel", work.files(), work::open)));
        files.add(new Button(Language.text("editor.ui.speichern")).onPress(work::save)).tip(Language.text("editor.ui.speichern.tipp"));

        left.gap(6.0f);
        left.stack(new Label(Language.text("editor.ui.bausteine")));
        left.stack(new Label(Language.text("editor.ui.bausteine.tipp")).tint(gui.theme.textOff).wrap());
        Panel palette = left.stack(Panel.even(2));
        palette.spacing = 3.0f;

        for (String type : UiWorkspace.PALETTE) {
            palette.add(new PaletteButton(type));
        }

        left.gap(6.0f);
        left.stack(new Label(Language.text("editor.ui.ebenen")));
        layers = left.stack(Panel.column());
        layers.spacing = 1.0f;

        right = gui.add(new Frame(""));
        right.key("editor.ui.rechts");
        right.draggable = false;
        right.scrollable = true;
        right.visible = false;
    }

    void visible(boolean shown) {
        left.visible = shown;
        right.visible = shown;
    }

    void layout(float x, float y, float width, float height, float leftWidth, float rightWidth, float margin) {
        left.at(x, y);
        left.size(leftWidth, height);
        right.at(x + width - rightWidth, y);
        right.size(rightWidth, height);
    }

    void changed() {
        layerKey = "";
    }

    void refill() {
        shownKey = "";
        revision++;
    }

    void refresh() {
        UiDocument doc = work.document();

        if (doc == null) {
            return;
        }

        fileLabel.caption = Language.text("editor.ui.datei", doc.name + (work.unsaved() ? " *" : ""));
        String structure = structure(doc);

        if (!structure.equals(layerKey)) {
            layerKey = structure;
            fillLayers(doc);
        }
        for (int i = 0; i < layerButtons.size(); i++) {
            layerButtons.get(i).selected = layerNames.get(i).equals(work.selected());
        }

        UiDocument.Element chosen = work.selection();
        String key = revision + ":" + (chosen == null ? "-" : chosen.name + ":" + chosen.type + ":" + chosen.parent) + ":" + structure;

        if (!key.equals(shownKey) && !typing() && !dragging()) {
            shownKey = key;
            fillProperties(doc, chosen);
        } else if (chosen != null && rect[0] != null) {
            rect[0].show(chosen.x);
            rect[1].show(chosen.y);
            rect[2].show(chosen.w);
            rect[3].show(chosen.h);
        }
    }

    private boolean typing() {
        TextField field = gui.typing();
        return field != null && contains(right.body, field);
    }

    private boolean dragging() {
        for (Slider slider : sliders) {
            if (slider.dragging()) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(Panel panel, Object wanted) {
        for (Object child : panel.children()) {
            if (child == wanted || child instanceof Panel inner && contains(inner, wanted)) {
                return true;
            }
        }
        return false;
    }

    private static String structure(UiDocument doc) {
        StringBuilder key = new StringBuilder();

        for (UiDocument.Element e : doc.elements) {
            key.append(e.name).append('/').append(e.parent).append('/').append(e.type).append(e.on("sichtbar", true) ? "" : "~")
                    .append(';');
        }
        return key.toString();
    }

    private void fillLayers(UiDocument doc) {
        layers.clear();
        layerButtons.clear();
        layerNames.clear();

        if (doc.elements.isEmpty()) {
            layers.add(new Label(Language.text("editor.ui.ebenen.leer")).tint(gui.theme.textOff).wrap());
            return;
        }

        for (UiDocument.Element e : doc.elements) {
            int depth = 0;

            for (UiDocument.Element walk = doc.find(e.parent); walk != null; walk = doc.find(walk.parent)) {
                depth++;
            }

            String caption = "   ".repeat(depth) + (e.container() && !doc.children(e.name).isEmpty() ? "▼ " : "") + e.name + "  ·  "
                    + Language.text("editor.ui.art." + e.type) + (e.on("sichtbar", true) ? "" : "  (" + Language.text("editor.ui.versteckt") + ")");
            Button button = layers.add(new Button(caption).leftAligned());
            button.tint = gui.theme.frame;
            button.onPress(() -> work.select(e.name));
            layerButtons.add(button);
            layerNames.add(e.name);
        }
    }

    private void fillProperties(UiDocument doc, UiDocument.Element e) {
        Panel body = right.body;
        body.clear();
        sliders.clear();
        rect[0] = null;

        if (e == null) {
            document(body, doc);
            return;
        }

        body.add(new Label(Language.text("editor.ui.art." + e.type) + ": " + e.name));
        Panel nameRow = row(body, "editor.ui.name");
        TextField name = nameRow.add(new TextField().text(e.name));
        name.grow = 1.0f;
        name.maxLength = 40;
        name.tip(Language.text("editor.ui.name.tipp"));
        name.onDone(text -> {
            work.edit(null, () -> doc.rename(e, text));
            work.select(e.name);
            refill();
        });

        Panel parentRow = row(body, "editor.ui.eltern");
        Dropdown parent = parentRow.add(new Dropdown(""));
        parent.grow = 1.0f;
        List<String> boxes = new ArrayList<>();
        boxes.add("");
        parent.add(Language.text("editor.ui.eltern.keine"));

        for (UiDocument.Element other : doc.elements) {
            if (other.container() && other != e && !doc.inside(other, e)) {
                boxes.add(other.name);
                parent.add(other.name);
            }
        }
        parent.choose(Math.max(boxes.indexOf(e.parent), 0));
        parent.tip(Language.text("editor.ui.eltern.tipp"));
        parent.onChange((index, option) -> {
            work.reparent(e, boxes.get(index));
            refill();
        });

        body.gap(4.0f);
        Panel place = row(body, "editor.ui.lage");
        rect[0] = number(place, "X", e.x, v -> e.x = v);
        rect[1] = number(place, "Y", e.y, v -> e.y = v);
        Panel size = row(body, "editor.ui.groesse");
        rect[2] = number(size, "B", e.w, v -> e.w = Math.max(v, 1.0f));
        rect[3] = number(size, "H", e.h, v -> e.h = Math.max(v, 1.0f));

        Panel anchors = row(body, "editor.ui.anker");
        Dropdown across = anchors.add(new Dropdown(""));
        across.grow = 1.0f;
        Dropdown down = anchors.add(new Dropdown(""));
        down.grow = 1.0f;

        for (String word : UiDocument.ACROSS) {
            across.add(Language.text("editor.ui.anker." + word));
        }
        for (String word : UiDocument.DOWN) {
            down.add(Language.text("editor.ui.anker." + word));
        }
        across.choose(e.horizontal);
        down.choose(e.vertical);
        across.tip(Language.text("editor.ui.anker.tipp"));
        down.tip(Language.text("editor.ui.anker.tipp"));
        across.onChange((index, option) -> work.edit(null, () -> e.horizontal = index));
        down.onChange((index, option) -> work.edit(null, () -> e.vertical = index));

        body.gap(6.0f);

        switch (e.type) {
            case "text" -> {
                text(body, e, "text", "editor.ui.text");
                slider(body, e, "schrift", "editor.ui.schrift", 8.0f, 120.0f, 19.0f, "%.0f");
                color(body, e, "farbe", "editor.ui.textfarbe");
                choice(body, e, "ausrichtung", "editor.ui.ausrichtung", new String[] { "links", "mitte", "rechts" });
                toggle(body, e, "umbruch", "editor.ui.umbruch", false);
            }
            case "knopf" -> {
                text(body, e, "text", "editor.ui.text");
                slider(body, e, "schrift", "editor.ui.schrift", 8.0f, 96.0f, 19.0f, "%.0f");
                color(body, e, "farbe", "editor.ui.flaeche");
                color(body, e, "textfarbe", "editor.ui.textfarbe");
                color(body, e, "rand", "editor.ui.rand");
            }
            case "rahmen" -> {
                color(body, e, "farbe", "editor.ui.flaeche");
                color(body, e, "rand", "editor.ui.rand");
                slider(body, e, "randbreite", "editor.ui.randbreite", 0.0f, 12.0f, 1.0f, "%.0f");
                toggle(body, e, "beschneiden", "editor.ui.beschneiden", false);
            }
            case "bild" -> {
                text(body, e, "bild", "editor.ui.bild");
                body.add(new Label(Language.text("editor.ui.bild.tipp")).tint(gui.theme.textOff).wrap());
                color(body, e, "farbe", "editor.ui.toenung");
                toggle(body, e, "strecken", "editor.ui.strecken", false);
            }
            case "haken" -> {
                text(body, e, "text", "editor.ui.text");
                toggle(body, e, "an", "editor.ui.an", false);
            }
            case "regler" -> {
                text(body, e, "text", "editor.ui.text");
                Panel range = row(body, "editor.ui.bereich");
                prop(range, e, "min", 0.0f);
                prop(range, e, "max", 1.0f);
                Panel value = row(body, "editor.ui.wert");
                prop(value, e, "wert", 0.0f);
                prop(value, e, "schritt", 0.0f);
            }
            case "eingabe" -> {
                text(body, e, "text", "editor.ui.vorgabe");
                text(body, e, "platzhalter", "editor.ui.platzhalter");
            }
            case "auswahl" -> {
                text(body, e, "text", "editor.ui.text");
                text(body, e, "optionen", "editor.ui.optionen");
                body.add(new Label(Language.text("editor.ui.optionen.tipp")).tint(gui.theme.textOff).wrap());
            }
            default -> {
            }
        }

        body.gap(6.0f);
        Panel flags = body.add(Panel.even(2));
        flags.add(new Checkbox(Language.text("editor.ui.sichtbar")).checked(e.on("sichtbar", true)))
                .onChange(on -> work.edit(null, () -> e.set("sichtbar", on ? null : "0")));
        flags.add(new Checkbox(Language.text("editor.ui.aktiv")).checked(e.on("aktiv", true)))
                .onChange(on -> work.edit(null, () -> e.set("aktiv", on ? null : "0")));
        text(body, e, "tipp", "editor.ui.tipp");

        body.gap(6.0f);
        Panel actions = body.add(Panel.even(2));
        actions.spacing = 3.0f;
        actions.add(new Button(Language.text("editor.ui.vorne")).onPress(() -> work.arrange(1))).tip(Language.text("editor.ui.vorne.tipp"));
        actions.add(new Button(Language.text("editor.ui.hinten")).onPress(() -> work.arrange(-1))).tip(Language.text("editor.ui.hinten.tipp"));
        actions.add(new Button(Language.text("editor.verdoppeln")).onPress(work::duplicateSelected)).tip("Strg+D");
        actions.add(new Button(Language.text("editor.loeschen")).onPress(work::removeSelected)).tip("Entf");

        code(body, e);
    }

    private void document(Panel body, UiDocument doc) {
        body.add(new Label(Language.text("editor.ui.dokument")));
        body.add(new Label(Language.text("editor.ui.dokument.tipp")).tint(gui.theme.textOff).wrap());
        Panel size = row(body, "editor.ui.flaeche.groesse");
        ValueField w = size.add(new ValueField(doc.width));
        w.grow = 1.0f;
        w.onCommit(v -> {
            work.edit(null, () -> doc.width = Math.max(v, 64.0f));
            work.fit();
        });
        ValueField h = size.add(new ValueField(doc.height));
        h.grow = 1.0f;
        h.onCommit(v -> {
            work.edit(null, () -> doc.height = Math.max(v, 64.0f));
            work.fit();
        });

        Panel presets = body.add(Panel.even(3));
        presets.spacing = 3.0f;
        float[][] sizes = { { 1920, 1080 }, { 1280, 720 }, { 1280, 800 } };

        for (float[] one : sizes) {
            presets.add(new Button(UiDocument.format(one[0]) + " × " + UiDocument.format(one[1])).onPress(() -> {
                work.edit(null, () -> {
                    doc.width = one[0];
                    doc.height = one[1];
                });
                work.fit();
            }));
        }

        body.gap(6.0f);
        body.add(new Checkbox(Language.text("editor.ui.szene")).checked(work.showScene())).onChange(work::showScene)
                .tip(Language.text("editor.ui.szene.tipp"));
        body.add(new Checkbox(Language.text("editor.ui.raster")).checked(work.grid())).onChange(work::grid)
                .tip(Language.text("editor.ui.raster.tipp"));
        Panel view = body.add(Panel.even(2));
        view.add(new Button(Language.text("editor.ui.einpassen")).onPress(work::fit)).tip("Strg+0");
        view.add(new Button("100 %").onPress(work::actual)).tip("Strg+1");

        body.gap(8.0f);
        body.add(new Label(Language.text("editor.ui.bedienung")));
        body.add(new Label(Language.text("editor.ui.bedienung.text")).tint(gui.theme.textOff).wrap());
        code(body, null);
    }

    private void code(Panel body, UiDocument.Element e) {
        body.gap(8.0f);
        body.add(new Label(Language.text("editor.ui.code")));
        Label code = body.add(new Label(work.codeFor(e)).wrap());
        code.tint = new float[] { 0.62f, 0.80f, 0.55f, 1.0f };

        if (e == null) {
            body.add(new Label(Language.text("editor.ui.code.tipp")).tint(gui.theme.textOff).wrap());
        }
    }

    private Panel row(Panel body, String key) {
        Panel row = body.add(Panel.row());
        row.spacing = 4.0f;
        Label title = row.add(new Label(Language.text(key)));
        title.prefWidth = 86.0f;
        title.tint = gui.theme.textOff;
        return row;
    }

    private interface Setter {
        void set(float value);
    }

    private ValueField number(Panel row, String axis, float value, Setter setter) {
        row.add(new Label(axis)).tint = gui.theme.textOff;
        ValueField field = row.add(new ValueField(value));
        field.grow = 1.0f;
        field.onCommit(v -> work.edit(null, () -> setter.set(v)));
        return field;
    }

    private void prop(Panel row, UiDocument.Element e, String key, float fallback) {
        row.add(new Label(Language.text("editor.ui.feld." + key))).tint = gui.theme.textOff;
        ValueField field = row.add(new ValueField(e.number(key, fallback)));
        field.grow = 1.0f;
        field.onCommit(v -> work.edit(null, () -> e.set(key, UiDocument.format(v))));
    }

    private void text(Panel body, UiDocument.Element e, String key, String title) {
        Panel row = row(body, title);
        TextField field = row.add(new TextField().text(e.get(key, "").replace("\n", "\\n")));
        field.grow = 1.0f;
        field.maxLength = 200;
        field.onDone(text -> work.edit(null, () -> e.set(key, text.replace("\\n", "\n"))));
    }

    private void slider(Panel body, UiDocument.Element e, String key, String title, float low, float high, float fallback,
                        String format) {
        Slider slider = body.add(new Slider(Language.text(title), low, high));
        slider.value(e.number(key, fallback));
        slider.format = format;
        slider.step(1.0f);
        slider.onChange(v -> work.edit("wert:" + e.name + ":" + key, () -> e.set(key, UiDocument.format(Math.round(v)))));
        sliders.add(slider);
    }

    private void toggle(Panel body, UiDocument.Element e, String key, String title, boolean fallback) {
        body.add(new Checkbox(Language.text(title)).checked(e.on(key, fallback)))
                .onChange(on -> work.edit(null, () -> e.set(key, on ? "1" : null)));
    }

    private void choice(Panel body, UiDocument.Element e, String key, String title, String[] options) {
        Panel row = row(body, title);
        Dropdown list = row.add(new Dropdown(""));
        list.grow = 1.0f;

        for (String option : options) {
            list.add(Language.text("editor.ui.anker." + option));
        }
        list.choose(Math.max(java.util.Arrays.asList(options).indexOf(e.get(key, options[0])), 0));
        list.onChange((index, option) -> work.edit(null, () -> e.set(key, index == 0 ? null : options[index])));
    }

    private void color(Panel body, UiDocument.Element e, String key, String title) {
        Panel row = row(body, title);
        float[] now = e.color(key, null);
        Button swatch = row.add(new Button(now == null ? "–" : ""));
        swatch.prefWidth = 30.0f;
        swatch.tint = now;
        swatch.tip(Language.text("editor.ui.farbe.weg"));
        swatch.onPress(() -> {
            work.edit(null, () -> e.set(key, null));
            refill();
        });
        TextField hex = row.add(new TextField().text(now == null ? "" : UiDocument.hex(now)));
        hex.grow = 1.0f;
        hex.maxLength = 9;
        hex.placeholder(Language.text("editor.ui.farbe.standard"));
        hex.tip(Language.text("editor.ui.farbe.tipp"));
        hex.onDone(text -> {
            float[] parsed = UiDocument.color(text.startsWith("#") ? text : "#" + text);

            if (parsed != null) {
                work.edit(null, () -> e.set(key, UiDocument.hex(parsed)));
                refill();
            }
        });

        Panel picks = body.add(Panel.even(SWATCHES.length));
        picks.spacing = 2.0f;

        for (String one : SWATCHES) {
            float[] value = UiDocument.color(one);
            Button pick = picks.add(new Button(value[3] < 0.01f ? "×" : ""));
            pick.prefHeight = 14.0f;
            pick.tint = value[3] < 0.01f ? null : value;
            pick.tip(value[3] < 0.01f ? Language.text("editor.ui.farbe.durchsichtig") : one);
            pick.onPress(() -> {
                work.edit(null, () -> e.set(key, one));
                refill();
            });
        }
    }
}
