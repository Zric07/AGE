package com.example.engine.editor;

import com.example.engine.math.Vertex;
import com.example.engine.scene.Material;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Slider;
import com.example.engine.ui.Text;
import com.example.engine.ui.Theme;
import com.example.engine.ui.Widget;

final class MaterialPanel {
    private static final Vertex[] MODEL_COLORS = { new Vertex(1.0f, 1.0f, 1.0f), new Vertex(0.9f, 0.35f, 0.25f),
            new Vertex(0.6f, 0.45f, 0.3f), new Vertex(1.0f, 1.0f, 1.0f) };
    private static final float[] WHITE = { 1.0f, 1.0f, 1.0f, 1.0f };

    private final class Preview extends Widget {
        @Override
        protected float naturalWidth(Text text, Theme theme) {
            return 120.0f;
        }

        @Override
        protected float naturalHeight(Text text, Theme theme) {
            return 120.0f;
        }

        @Override
        public void draw(Text text, Theme theme) {
            float side = Math.min(width, height);
            text.rect(x, y, side, side, theme.field);

            if (picture == null) {
                return;
            }

            float[] uv = editor.thumbnails().find(picture);

            if (uv != null) {
                text.image(x, y, side, side, uv[0], uv[1], uv[2], uv[3], WHITE);
                shownKey = picture;
            } else {
                float[] old = shownKey == null ? null : editor.thumbnails().find(shownKey);

                if (old != null) {
                    text.image(x, y, side, side, old[0], old[1], old[2], old[3], WHITE);
                }
                if (!editor.thumbnails().known(picture)) {
                    Material copy = snapshot();
                    editor.thumbnails().request(picture, () -> AssetBrowser.material(copy));
                }
            }
        }
    }

    private final Editor editor;
    private final EditorPanels panels;
    private final WorldDocument.Entry entry;
    private final String name;
    private final Slider red;
    private final Slider green;
    private final Slider blue;
    private final Slider metal;
    private final Slider rough;
    private final Slider glow;
    private final Dropdown kind;
    private final Slider amount;
    private final Label texture;
    private String picture;
    private String shownKey;
    private boolean filling;

    MaterialPanel(Editor editor, WorldDocument.Entry entry, String name, Panel body, EditorPanels panels) {
        this.editor = editor;
        this.panels = panels;
        this.entry = entry;
        this.name = name;

        body.add(new Label(Language.text("editor.material.titel", name)));
        Panel row = body.add(Panel.row());
        row.add(new Preview());
        Panel values = row.add(Panel.column());
        values.grow = 1.0f;
        red = values.add(slider("editor.material.rot", 0.0f, 1.0f));
        green = values.add(slider("editor.material.gruen", 0.0f, 1.0f));
        blue = values.add(slider("editor.material.blau", 0.0f, 1.0f));
        metal = body.add(slider("editor.material.metall", 0.0f, 1.0f));
        rough = body.add(slider("editor.material.rauheit", 0.02f, 1.0f));
        glow = body.add(slider("editor.material.leuchten", 0.0f, 10.0f));

        kind = body.add(new Dropdown(Language.text("editor.material.art")));
        kind.addKey("editor.material.standard").addKey("editor.material.haut").addKey("editor.material.haar")
                .addKey("editor.material.stoff");
        kind.onChange((index, option) -> changed());
        amount = body.add(slider("editor.material.staerke", 0.0f, 1.0f));
        texture = body.add(new Label(""));
        texture.tint(editor.gui().theme.textOff);
        fill();
    }

    private Slider slider(String caption, float low, float high) {
        Slider slider = new Slider(Language.text(caption), low, high);
        slider.onChange(value -> changed());
        return slider;
    }

    private void fill() {
        MaterialBlock block = MaterialBlock.find(editor.document(), name);

        if (block == null) {
            return;
        }

        filling = true;
        Vertex color = block.color();
        Vertex emissive = block.emissive();
        float brightest = Math.max(Math.max(color.x, color.y), Math.max(color.z, 0.001f));
        red.value(color.x);
        green.value(color.y);
        blue.value(color.z);
        metal.value(block.metallic());
        rough.value(block.roughness());
        glow.value(Math.max(Math.max(emissive.x, emissive.y), emissive.z) / brightest);
        kind.choose(block.model());
        amount.value(block.model() == 0 ? 0.5f : block.modelAmount());
        amount.enabled = block.model() != 0;
        texture.caption = block.texture() == null ? Language.text("editor.material.ohne.textur")
                : Language.text("editor.material.textur", block.texture());
        picture = previewKey(block);
        filling = false;
    }

    private void changed() {
        if (filling) {
            return;
        }

        MaterialBlock block = MaterialBlock.find(editor.document(), name);

        if (block == null) {
            return;
        }

        Vertex color = new Vertex(red.value(), green.value(), blue.value());
        block.surface(color, metal.value(), rough.value(), color.mul(glow.value()));

        int model = kind.selected();
        amount.enabled = model != 0;

        if (model != block.model()) {
            block.model(model, MODEL_COLORS[model], amount.value());
        } else if (model != 0) {
            block.model(model, block.modelColor(), amount.value());
        }

        editor.material(entry, block);
        panels.keep();
        picture = previewKey(block);
    }

    private Material snapshot() {
        MaterialBlock block = MaterialBlock.find(editor.document(), name);
        Material live = editor.liveMaterial(entry);
        Material copy = new Material(new Vertex(0.7f, 0.7f, 0.7f), 0.0f, 0.6f);

        if (live != null) {
            copy.albedoMap = live.albedoMap;
        }
        if (block != null) {
            block.apply(copy);
        }
        return copy;
    }

    private static String previewKey(MaterialBlock block) {
        return "material:" + block.name + ":" + String.join("|", block.lines()).hashCode();
    }
}
