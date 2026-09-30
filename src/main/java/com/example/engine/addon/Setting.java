package com.example.engine.addon;

import java.util.List;
import java.util.Locale;

import com.example.engine.ui.Language;

public final class Setting {
    public enum Kind { NUMBER, WHOLE, CHOICE, COLOR, SWITCH, VECTOR, MESH, MATERIAL, TEXT }

    public final String name;
    public final Kind kind;
    public final float low;
    public final float high;
    public final String fallback;
    public final List<String> choices;
    String owner = "";
    private String title;
    private String tip;

    private Setting(String name, Kind kind, float low, float high, String fallback, List<String> choices) {
        this.name = name;
        this.kind = kind;
        this.low = low;
        this.high = high;
        this.fallback = fallback;
        this.choices = choices;
    }

    public static Setting number(String name, float low, float high, float fallback) {
        return new Setting(name, Kind.NUMBER, low, high, format(fallback), List.of());
    }

    public static Setting whole(String name, int low, int high, int fallback) {
        return new Setting(name, Kind.WHOLE, low, high, String.valueOf(fallback), List.of());
    }

    public static Setting choice(String name, String fallback, String... choices) {
        return new Setting(name, Kind.CHOICE, 0.0f, choices.length - 1, fallback, List.of(choices));
    }

    public static Setting color(String name, float r, float g, float b) {
        return new Setting(name, Kind.COLOR, 0.0f, 1.0f, format(r) + "," + format(g) + "," + format(b), List.of());
    }

    public static Setting vector(String name, float x, float y, float z) {
        return new Setting(name, Kind.VECTOR, -1000.0f, 1000.0f, format(x) + "," + format(y) + "," + format(z), List.of());
    }

    public static Setting toggle(String name, boolean on) {
        return new Setting(name, Kind.SWITCH, 0.0f, 1.0f, on ? "1" : "0", List.of());
    }

    public static Setting mesh(String name) {
        return new Setting(name, Kind.MESH, 0.0f, 0.0f, "", List.of());
    }

    public static Setting material(String name) {
        return new Setting(name, Kind.MATERIAL, 0.0f, 0.0f, "", List.of());
    }

    public static Setting text(String name, String fallback) {
        return new Setting(name, Kind.TEXT, 0.0f, 0.0f, fallback, List.of());
    }

    public Setting title(String text) {
        title = text;
        return this;
    }

    public Setting tip(String text) {
        tip = text;
        return this;
    }

    public String title() {
        if (title != null) {
            return title;
        }
        String key = "addon." + owner + "." + name;
        String text = Language.text(key);
        return text.equals(key) ? name : text;
    }

    public String tip() {
        if (tip != null) {
            return tip;
        }
        String key = "addon." + owner + "." + name + ".tipp";
        String text = Language.text(key);
        return text.equals(key) ? "" : text;
    }

    public String choiceTitle(String choice) {
        String key = "addon." + owner + "." + name + "." + choice;
        String text = Language.text(key);
        return text.equals(key) ? choice : text;
    }

    public static String format(float value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e7f) {
            return String.valueOf((long) value);
        }
        String text = String.format(Locale.ROOT, "%.4f", value);

        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }
}
