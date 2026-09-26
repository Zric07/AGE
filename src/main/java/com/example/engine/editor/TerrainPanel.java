package com.example.engine.editor;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.TerrainBrush;
import com.example.engine.ui.Button;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Slider;

final class TerrainPanel {
    private static final String[] MODES = { "editor.gelaende.heben", "editor.gelaende.senken", "editor.gelaende.glaetten",
            "editor.gelaende.ebnen", "editor.gelaende.malen" };

    private final Editor editor;
    private final List<Button> modes = new ArrayList<>();
    private final List<Button> layers = new ArrayList<>();
    private final Slider size;

    TerrainPanel(Editor editor, Panel body) {
        this.editor = editor;
        TerrainBrush brush = editor.brush();

        body.add(new Label(Language.text("editor.gelaende.titel")));

        if (brush.terrain() == null) {
            body.add(new Label(Language.text("editor.gelaende.fehlt")).tint(editor.gui().theme.textOff));
            size = null;
            body.add(new Button(Language.text("editor.fertig")).onPress(() -> editor.mode(Editor.Mode.SELECT)));
            return;
        }

        Panel row = body.add(Panel.even(3));

        for (int i = 0; i < MODES.length; i++) {
            TerrainBrush.Mode mode = TerrainBrush.Mode.values()[i];
            modes.add(row.add(new Button(Language.text(MODES[i])).onPress(() -> brush.mode = mode)));
        }

        size = body.add(new Slider(Language.text("editor.gelaende.groesse"), 0.5f, 40.0f)).value(brush.radius);
        size.onChange(value -> brush.radius = value);
        body.add(new Slider(Language.text("editor.gelaende.staerke"), 0.02f, 1.0f)).value(brush.strength)
                .onChange(value -> brush.strength = value);
        body.add(new Slider(Language.text("editor.gelaende.haerte"), 0.0f, 0.95f)).value(brush.hardness)
                .onChange(value -> brush.hardness = value);

        body.add(new Label(Language.text("editor.gelaende.schicht")));
        Panel paints = body.add(Panel.even(2));
        List<Terrain.Layer> all = brush.terrain().layers();

        for (int i = 0; i < Math.max(all.size(), 1); i++) {
            int layer = i;
            String caption = Language.text("editor.gelaende.schicht.nr", i + 1);
            layers.add(paints.add(new Button(caption).onPress(() -> {
                brush.layer = layer;
                brush.mode = TerrainBrush.Mode.PAINT;
            })));
        }

        body.add(new Label(Language.text("editor.gelaende.hilfe")).tint(editor.gui().theme.textOff).wrap());
        body.add(new Button(Language.text("editor.fertig")).onPress(() -> editor.mode(Editor.Mode.SELECT)));
    }

    void refresh() {
        TerrainBrush brush = editor.brush();

        for (int i = 0; i < modes.size(); i++) {
            modes.get(i).selected = brush.mode.ordinal() == i;
        }
        for (int i = 0; i < layers.size(); i++) {
            layers.get(i).selected = brush.mode == TerrainBrush.Mode.PAINT && brush.layer == i;
        }
        if (size != null && Math.abs(size.value() - brush.radius) > 0.01f) {
            size.value(brush.radius);
        }
    }
}
