package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.terrain.Heightmap;
import com.example.engine.terrain.TerrainBrush;
import com.example.engine.terrain.Water;
import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Slider;

final class TerrainPanel {
    private static final String[] MODES = { "editor.gelaende.heben", "editor.gelaende.senken", "editor.gelaende.glaetten",
            "editor.gelaende.ebnen", "editor.gelaende.rauh", "editor.gelaende.malen" };

    private static Heightmap.Shape shape = Heightmap.Shape.EMPTY;
    private static int size = 1;
    private static float height = TerrainDesk.standardHeight(Heightmap.Shape.EMPTY);
    private static long seed = 7;
    private static boolean water;
    private static boolean grass = true;
    private static boolean creating;

    private final Editor editor;
    private final TerrainDesk desk;
    private final Panel body;
    private final List<Button> modes = new ArrayList<>();
    private final List<Button> layers = new ArrayList<>();
    private Slider brushSize;
    private Slider level;
    private Label target;
    private Label seedLabel;
    private boolean hadTerrain;

    TerrainPanel(Editor editor, Panel body) {
        this.editor = editor;
        this.desk = editor.terrainDesk();
        this.body = body;
        fill();
    }

    private void fill() {
        body.clear();
        modes.clear();
        layers.clear();
        brushSize = null;
        level = null;
        hadTerrain = desk.hasTerrain();

        target = body.add(new Label("").tint(editor.gui().theme.accent));
        tools();
        Checkbox only = body.add(new Checkbox(Language.text("editor.formen.nur.auswahl")).checked(editor.onlySelected()));
        only.onChange(editor::onlySelected);
        only.tip(Language.text("editor.formen.nur.auswahl.tipp"));

        section("editor.formen.objekte");
        body.add(new Label(Language.text("editor.formen.objekte.text")).tint(editor.gui().theme.textOff).wrap());
        Button finer = body.add(new Button(Language.text("editor.formen.feiner")).onPress(editor::refineSelection));
        finer.tip(Language.text("editor.formen.feiner.tipp"));

        if (hadTerrain) {
            section("editor.gelaende");
            paints();
            body.gap(4.0f);
            surroundings();
            body.gap(6.0f);

            Button toggle = body.add(new Button((creating ? "- " : "+ ") + Language.text("editor.gelaende.neu")).leftAligned());
            toggle.tint = editor.gui().theme.section;
            toggle.tip(Language.text("editor.gelaende.neu.tipp"));
            toggle.onPress(() -> {
                creating = !creating;
                fill();
            });

            if (creating) {
                body.add(new Label(Language.text("editor.gelaende.ersetzen")).tint(editor.gui().theme.textOff).wrap());
                creator(Language.text("editor.gelaende.ersetzen.knopf"));
                body.add(new Button(Language.text("editor.gelaende.entfernen")).onPress(() -> {
                    creating = false;
                    desk.remove();
                })).tip(Language.text("editor.gelaende.entfernen.tipp"));
            }
        } else {
            section("editor.gelaende.anlegen");
            body.add(new Label(Language.text("editor.gelaende.fehlt")).tint(editor.gui().theme.textOff).wrap());
            creator(Language.text("editor.gelaende.erzeugen"));
        }

        body.gap(8.0f);
        body.add(new Label(Language.text("editor.gelaende.hilfe")).tint(editor.gui().theme.textOff).wrap());
        body.add(new Button(Language.text("editor.fertig")).onPress(() -> editor.workspace(Editor.Workspace.WORLD)));
    }

    private void section(String key) {
        body.gap(6.0f);
        Label title = body.add(new Label(Language.text(key)));
        title.tint = editor.gui().theme.text;
    }

    private void tools() {
        TerrainBrush brush = editor.brush();
        body.add(new Label(Language.text("editor.gelaende.werkzeug")));
        Panel row = body.add(Panel.even(3));
        row.spacing = 3.0f;

        for (int i = 0; i < MODES.length; i++) {
            TerrainBrush.Mode mode = TerrainBrush.Mode.values()[i];
            Button button = row.add(new Button(Language.text(MODES[i])).onPress(() -> brush.mode = mode));
            button.tip(Language.text(MODES[i] + ".tipp"));
            modes.add(button);
        }

        brushSize = body.add(new Slider(Language.text("editor.gelaende.groesse"), 0.05f, 60.0f)).value(brush.radius);
        brushSize.format = "%.2f m";
        brushSize.onChange(value -> brush.radius = value);
        brushSize.tip(Language.text("editor.gelaende.groesse.tipp"));
        Slider strength = body.add(new Slider(Language.text("editor.gelaende.staerke"), 0.02f, 1.0f)).value(brush.strength);
        strength.onChange(value -> brush.strength = value);
        Slider hardness = body.add(new Slider(Language.text("editor.gelaende.haerte"), 0.0f, 0.95f)).value(brush.hardness);
        hardness.onChange(value -> brush.hardness = value);
        hardness.tip(Language.text("editor.gelaende.haerte.tipp"));
    }

    private void paints() {
        TerrainBrush brush = editor.brush();
        body.add(new Label(Language.text("editor.gelaende.schicht")).tint(editor.gui().theme.textOff));
        Panel grid = body.add(Panel.even(2));
        grid.spacing = 3.0f;
        List<String> names = desk.layerNames();

        for (int i = 0; i < Math.max(names.size(), 1); i++) {
            int layer = i;
            String caption = i < names.size() ? names.get(i) : Language.text("editor.gelaende.schicht.nr", i + 1);
            layers.add(grid.add(new Button(caption).onPress(() -> {
                brush.layer = layer;
                brush.mode = TerrainBrush.Mode.PAINT;
            })));
        }

        body.add(new Button(Language.text("editor.gelaende.auto")).onPress(desk::autoPaint))
                .tip(Language.text("editor.gelaende.auto.tipp"));
    }

    private void surroundings() {
        Water now = desk.water();

        if (now == null) {
            body.add(new Button(Language.text("editor.gelaende.wasser.dazu")).onPress(desk::addWater))
                    .tip(Language.text("editor.gelaende.wasser.tipp"));
        } else {
            float low = editor.brush().terrain().map.low();
            float high = editor.brush().terrain().map.high();
            level = body.add(new Slider(Language.text("editor.gelaende.wasser.hoehe"), low - 1.0f, Math.max(high, low + 2.0f)))
                    .value(now.height);
            level.format = "%.1f m";
            level.onChange(desk::waterLevel);
            body.add(new Button(Language.text("editor.gelaende.wasser.weg")).onPress(desk::removeWater));
        }

        Slider density = body.add(new Slider(Language.text("editor.gelaende.gras"), 0.0f, 250.0f)).value(desk.grass());
        density.format = "%.0f";
        density.onChange(desk::grass);
        density.tip(Language.text("editor.gelaende.gras.tipp"));

        body.add(new Button(Language.text("editor.gelaende.aufsetzen")).onPress(desk::ground))
                .tip(Language.text("editor.gelaende.aufsetzen.tipp"));
    }

    private void creator(String action) {
        Dropdown form = body.add(new Dropdown(Language.text("editor.gelaende.form")));

        for (Heightmap.Shape one : TerrainDesk.SHAPES) {
            form.addKey(TerrainDesk.shapeKey(one));
        }
        form.choose(indexOf(shape));
        form.tip(Language.text("editor.gelaende.form.tipp"));
        form.onChange((index, option) -> {
            shape = TerrainDesk.SHAPES[index];
            height = TerrainDesk.standardHeight(shape);
            water = TerrainDesk.standardWater(shape);
            fill();
        });

        Dropdown wide = body.add(new Dropdown(Language.text("editor.gelaende.flaeche")));

        for (String key : TerrainDesk.SIZE_KEYS) {
            wide.addKey(key);
        }
        wide.choose(size);
        wide.onChange((index, option) -> size = index);

        if (shape != Heightmap.Shape.EMPTY) {
            Slider heightSlider = body.add(new Slider(Language.text("editor.gelaende.hoehe"), 2.0f, 300.0f)).value(height);
            heightSlider.format = "%.0f m";
            heightSlider.step(1.0f);
            heightSlider.onChange(value -> height = value);

            Panel row = body.add(Panel.row());
            seedLabel = row.add(new Label(Language.text("editor.gelaende.samen", seed)));
            seedLabel.grow = 1.0f;
            row.add(new Button(Language.text("editor.gelaende.wuerfeln")).onPress(() -> {
                seed = desk.newSeed();
                seedLabel.caption = Language.text("editor.gelaende.samen", seed);
            })).tip(Language.text("editor.gelaende.wuerfeln.tipp"));
            body.add(new Checkbox(Language.text("editor.gelaende.mit.wasser")).checked(water)).onChange(on -> water = on);
        }

        body.add(new Checkbox(Language.text("editor.gelaende.mit.gras")).checked(grass)).onChange(on -> grass = on);

        Button create = body.add(new Button(action).onPress(() -> {
            creating = false;
            desk.create(shape, size, height, seed, water && shape != Heightmap.Shape.EMPTY, grass);
        }));
        create.tint = editor.gui().theme.buttonOn;
    }

    private static int indexOf(Heightmap.Shape wanted) {
        for (int i = 0; i < TerrainDesk.SHAPES.length; i++) {
            if (TerrainDesk.SHAPES[i] == wanted) {
                return i;
            }
        }
        return 0;
    }

    void refresh() {
        if (hadTerrain != desk.hasTerrain()) {
            fill();
        }

        TerrainBrush brush = editor.brush();
        target.caption = editor.brushTarget();

        for (int i = 0; i < modes.size(); i++) {
            modes.get(i).selected = brush.mode.ordinal() == i;
        }
        for (int i = 0; i < layers.size(); i++) {
            layers.get(i).selected = brush.mode == TerrainBrush.Mode.PAINT && brush.layer == i;
        }
        if (brushSize != null && !brushSize.dragging() && Math.abs(brushSize.value() - brush.radius) > 0.001f) {
            brushSize.show(brush.radius);
        }

        Water now = desk.water();

        if (level != null && now != null && !level.dragging() && Math.abs(level.value() - now.height) > 0.01f) {
            level.show(now.height);
        }
    }
}
