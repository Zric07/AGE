package com.example.engine.editor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.example.engine.addon.AddonType;
import com.example.engine.addon.Addons;
import com.example.engine.addon.Setting;
import com.example.engine.addon.Values;
import com.example.engine.math.Vertex;
import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Dropdown;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Slider;
import com.example.engine.ui.TextField;
import com.example.engine.ui.ValueField;
import com.example.engine.world.WorldSyntax;

final class AddonPanel {
    private static final Set<String> OPEN = new HashSet<>();
    private static final float[][] SWATCHES = {
            { 0.30f, 0.46f, 0.16f }, { 0.16f, 0.28f, 0.10f }, { 0.62f, 0.58f, 0.28f }, { 0.85f, 0.25f, 0.35f },
            { 0.95f, 0.80f, 0.20f }, { 0.92f, 0.92f, 0.95f }, { 0.46f, 0.44f, 0.41f }, { 0.40f, 0.28f, 0.16f },
            { 0.35f, 0.34f, 0.33f }, { 1.00f, 0.55f, 0.20f } };

    private final Editor editor;
    private final WorldDocument.Entry entry;
    private final Panel body;
    private final Runnable keep;
    private final List<Slider> sliders = new ArrayList<>();

    AddonPanel(Editor editor, WorldDocument.Entry entry, Panel body, Runnable keep) {
        this.editor = editor;
        this.entry = entry;
        this.body = body;
        this.keep = keep;
        fill();
    }

    boolean dragging() {
        for (Slider slider : sliders) {
            if (slider.dragging()) {
                return true;
            }
        }
        return false;
    }

    private void fill() {
        WorldDocument doc = editor.document();
        Label title = body.add(new Label(Language.text("editor.addon.titel")));
        title.tip(Language.text("editor.addon.titel.tipp"));
        List<Integer> lines = editor.addonLines(entry);

        if (lines.isEmpty()) {
            body.add(new Label(Language.text("editor.addon.leer")).tint(editor.gui().theme.textOff).wrap());
        }

        for (int index = 0; index < lines.size(); index++) {
            card(doc, lines.get(index), index, lines.size());
        }

        Panel add = body.add(Panel.even(2));
        add.spacing = 3.0f;

        for (AddonType type : Addons.all()) {
            Button button = add.add(new Button("+ " + type.title()).onPress(() -> {
                int index = editor.addonLines(entry).size();
                editor.addAddon(entry, type.name);
                OPEN.add(key(index));
            }));
            button.tip(type.tip());
        }
    }

    private String key(int index) {
        return editor.worldName() + ":" + editor.document().name(entry) + ":" + index;
    }

    private void card(WorldDocument doc, int line, int index, int count) {
        String[] word = WorldSyntax.words(doc.line(line));
        AddonType type = word.length > 1 ? Addons.find(word[1]) : null;
        Values values;

        try {
            values = type == null ? null : Values.parse(type, word, 2);
        } catch (IllegalArgumentException broken) {
            values = null;
        }

        Panel head = body.add(Panel.row());
        head.spacing = 3.0f;
        boolean open = OPEN.contains(key(index));
        String caption = type == null ? word.length > 1 ? word[1] : "?" : type.title();
        Button toggle = head.add(new Button((open ? "▼ " : "► ") + caption).leftAligned());
        toggle.grow = 1.0f;
        toggle.tint = editor.gui().theme.section;
        toggle.onPress(() -> {
            if (!OPEN.remove(key(index))) {
                OPEN.add(key(index));
            }
            editor.shell().inspector().refill();
        });

        if (values != null) {
            Values current = values;
            Checkbox on = head.add(new Checkbox("").checked(values.enabled()));
            on.tip(Language.text("editor.addon.an.tipp"));
            on.onChange(checked -> {
                if (checked) {
                    current.remove("an");
                } else {
                    current.set("an", "0");
                }
                write(index, type, current, null);
            });
        }

        Button up = head.add(new Button("▲").onPress(() -> editor.moveAddon(entry, index, -1)));
        up.enabled = index > 0;
        up.tip(Language.text("editor.addon.hoch"));
        Button down = head.add(new Button("▼").onPress(() -> editor.moveAddon(entry, index, 1)));
        down.enabled = index < count - 1;
        down.tip(Language.text("editor.addon.runter"));
        head.add(new Button("×").onPress(() -> editor.removeAddon(entry, index))).tip(Language.text("editor.addon.weg"));

        if (type == null || values == null) {
            body.add(new Label(Language.text("editor.addon.kaputt")).tint(editor.gui().theme.accent).wrap());
            return;
        }
        if (!open) {
            return;
        }

        Panel settings = body.add(Panel.column());
        settings.padding = 6.0f;
        settings.spacing = 3.0f;
        settings.background = editor.gui().theme.section;

        for (Setting setting : type.settings) {
            if (hidden(type, setting, values)) {
                continue;
            }
            widget(settings, index, type, values, setting);
        }
    }

    private static boolean hidden(AddonType type, Setting setting, Values values) {
        boolean own = type.setting("art") != null && values.text("art").equals("eigene");

        if (setting.kind == Setting.Kind.MESH || setting.kind == Setting.Kind.MATERIAL) {
            return type.setting("art") != null && !own;
        }
        return false;
    }

    private void widget(Panel parent, int index, AddonType type, Values values, Setting setting) {
        String name = setting.name;

        switch (setting.kind) {
            case NUMBER, WHOLE -> {
                Slider slider = parent.add(new Slider(setting.title(), setting.low, setting.high));
                slider.value(clamp(values.number(name), setting.low, setting.high));
                slider.format = setting.kind == Setting.Kind.WHOLE ? "%.0f" : setting.high - setting.low > 50.0f ? "%.1f" : "%.2f";

                if (setting.kind == Setting.Kind.WHOLE) {
                    slider.step(1.0f);
                }
                slider.onChange(value -> {
                    values.set(name, Setting.format(setting.kind == Setting.Kind.WHOLE ? Math.round(value) : value));
                    write(index, type, values, "addon:" + index + ":" + name);
                });
                slider.tip(setting.tip());
                sliders.add(slider);
            }
            case CHOICE -> {
                Dropdown choice = parent.add(new Dropdown(setting.title()));

                for (String option : setting.choices) {
                    choice.add(setting.choiceTitle(option));
                }
                choice.choose(Math.max(setting.choices.indexOf(values.text(name)), 0));
                choice.tip(setting.tip());
                choice.onChange((picked, option) -> {
                    values.set(name, setting.choices.get(picked));

                    for (Setting other : type.settings) {
                        if (other != setting && type.preset(other.name, values) != null) {
                            values.remove(other.name);
                        }
                    }
                    write(index, type, values, null);
                    editor.shell().inspector().refill();
                });
            }
            case SWITCH -> {
                Checkbox box = parent.add(new Checkbox(setting.title()).checked(values.on(name)));
                box.tip(setting.tip());
                box.onChange(on -> {
                    values.set(name, on ? "1" : "0");
                    write(index, type, values, null);
                });
            }
            case COLOR -> color(parent, index, type, values, setting);
            case VECTOR -> vector(parent, index, type, values, setting);
            case MESH, MATERIAL -> {
                List<String> names = setting.kind == Setting.Kind.MESH ? editor.document().meshes() : editor.document().materials();
                Dropdown choice = parent.add(new Dropdown(setting.title()));
                choice.add("–");
                names.forEach(choice::add);
                choice.choose(Math.max(names.indexOf(values.text(name)) + 1, 0));
                choice.onChange((picked, option) -> {
                    if (picked == 0) {
                        values.remove(name);
                    } else {
                        values.set(name, names.get(picked - 1));
                    }
                    write(index, type, values, null);
                });
            }
            default -> {
                Panel row = parent.add(Panel.row());
                row.add(new Label(setting.title())).prefWidth = 110.0f;
                TextField field = row.add(new TextField().text(values.text(name)));
                field.grow = 1.0f;
                field.onDone(text -> {
                    values.set(name, text.trim().replaceAll("\\s+", "_"));
                    write(index, type, values, null);
                });
            }
        }
    }

    private void color(Panel parent, int index, AddonType type, Values values, Setting setting) {
        Vertex now = values.color(setting.name);
        Panel row = parent.add(Panel.row());
        row.spacing = 4.0f;
        row.add(new Label(setting.title())).prefWidth = 90.0f;
        Button swatch = row.add(new Button(""));
        swatch.prefWidth = 34.0f;
        swatch.tint = new float[] { now.x, now.y, now.z, 1.0f };
        TextField hex = row.add(new TextField().text(hex(now)));
        hex.grow = 1.0f;
        hex.maxLength = 7;
        hex.tip(Language.text("editor.addon.farbe.tipp"));
        hex.onDone(text -> {
            float[] parsed = parse(text);

            if (parsed != null) {
                values.set(setting.name, Setting.format(parsed[0]) + "," + Setting.format(parsed[1]) + "," + Setting.format(parsed[2]));
                write(index, type, values, null);
                editor.shell().inspector().refill();
            }
        });

        Panel swatches = parent.add(Panel.even(SWATCHES.length));
        swatches.spacing = 2.0f;

        for (float[] one : SWATCHES) {
            Button pick = swatches.add(new Button(""));
            pick.prefHeight = 16.0f;
            pick.tint = new float[] { one[0], one[1], one[2], 1.0f };
            pick.onPress(() -> {
                values.set(setting.name, Setting.format(one[0]) + "," + Setting.format(one[1]) + "," + Setting.format(one[2]));
                write(index, type, values, null);
                editor.shell().inspector().refill();
            });
        }
    }

    private void vector(Panel parent, int index, AddonType type, Values values, Setting setting) {
        Vertex now = values.vector(setting.name);
        Panel row = parent.add(Panel.row());
        row.spacing = 3.0f;
        row.add(new Label(setting.title())).prefWidth = 90.0f;
        ValueField[] fields = new ValueField[3];
        float[] start = { now.x, now.y, now.z };

        for (int i = 0; i < 3; i++) {
            ValueField field = row.add(new ValueField(start[i]));
            field.grow = 1.0f;
            fields[i] = field;
            field.onCommit(v -> {
                values.set(setting.name, Setting.format(fields[0].value()) + "," + Setting.format(fields[1].value()) + ","
                        + Setting.format(fields[2].value()));
                write(index, type, values, null);
            });
        }
    }

    private void write(int index, AddonType type, Values values, String merge) {
        StringBuilder line = new StringBuilder("addon ").append(type.name);

        for (Setting setting : type.settings) {
            String given = values.given(setting.name);

            if (given != null && !given.isEmpty()) {
                line.append(' ').append(setting.name).append('=').append(given);
            }
        }
        if (!values.enabled()) {
            line.append(" an=0");
        }
        editor.setAddon(entry, index, line.toString(), merge);
        keep.run();
    }

    private static float clamp(float value, float low, float high) {
        return Math.max(low, Math.min(high, value));
    }

    private static String hex(Vertex c) {
        return String.format(Locale.ROOT, "#%02X%02X%02X", channel(c.x), channel(c.y), channel(c.z));
    }

    private static int channel(float value) {
        return Math.round(clamp(value, 0.0f, 1.0f) * 255.0f);
    }

    private static float[] parse(String text) {
        String clean = text.trim().replace("#", "");

        if (clean.length() != 6) {
            return null;
        }
        try {
            int value = Integer.parseInt(clean, 16);
            return new float[] { ((value >> 16) & 255) / 255.0f, ((value >> 8) & 255) / 255.0f, (value & 255) / 255.0f };
        } catch (NumberFormatException broken) {
            return null;
        }
    }
}
