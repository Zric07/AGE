package com.example.engine.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.engine.assets.Resources;

public final class UiDocument {
    public static final String[] TYPES = { "rahmen", "text", "knopf", "bild", "haken", "regler", "eingabe", "auswahl" };
    public static final String[] ACROSS = { "links", "rechts", "mitte", "strecken", "skalieren" };
    public static final String[] DOWN = { "oben", "unten", "mitte", "strecken", "skalieren" };

    public static final class Element {
        public String type;
        public String name;
        public String parent = "";
        public float x;
        public float y;
        public float w;
        public float h;
        public int horizontal = Box.START;
        public int vertical = Box.START;
        public final Map<String, String> props = new LinkedHashMap<>();

        public Element(String type, String name, float x, float y, float w, float h) {
            this.type = type;
            this.name = name;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        public String get(String key, String fallback) {
            String value = props.get(key);
            return value == null ? fallback : value;
        }

        public float number(String key, float fallback) {
            String value = props.get(key);

            if (value == null || value.isEmpty()) {
                return fallback;
            }
            try {
                return Float.parseFloat(value);
            } catch (NumberFormatException broken) {
                return fallback;
            }
        }

        public boolean on(String key, boolean fallback) {
            String value = props.get(key);

            if (value == null) {
                return fallback;
            }
            return value.equals("1") || value.equalsIgnoreCase("ja") || value.equalsIgnoreCase("an") || value.equalsIgnoreCase("true");
        }

        public float[] color(String key, float[] fallback) {
            float[] parsed = UiDocument.color(props.get(key));
            return parsed == null ? fallback : parsed;
        }

        public void set(String key, String value) {
            if (value == null || value.isEmpty()) {
                props.remove(key);
            } else {
                props.put(key, value);
            }
        }

        public Element copy() {
            Element made = new Element(type, name, x, y, w, h);
            made.parent = parent;
            made.horizontal = horizontal;
            made.vertical = vertical;
            made.props.putAll(props);
            return made;
        }

        public boolean container() {
            return type.equals("rahmen");
        }
    }

    public final String name;
    public float width = 1920.0f;
    public float height = 1080.0f;
    public final List<Element> elements = new ArrayList<>();

    public UiDocument(String name) {
        this.name = name;
    }

    public static UiDocument load(String name) {
        String path = path(name);

        try (InputStream in = Resources.open(path)) {
            if (in == null) {
                throw new IllegalArgumentException("Oberfläche nicht gefunden: " + path);
            }
            return parse(name, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new IllegalArgumentException("Oberfläche nicht lesbar: " + path, failure);
        }
    }

    public static String path(String name) {
        String clean = name.endsWith(".ui") ? name.substring(0, name.length() - 3) : name;
        return clean.startsWith("/") ? clean + ".ui" : "/ui/" + clean + ".ui";
    }

    public static UiDocument parse(String name, String text) {
        UiDocument doc = new UiDocument(name);
        String[] rows = text.split("\r?\n");

        for (int number = 0; number < rows.length; number++) {
            String row = rows[number].trim();

            if (row.isEmpty() || row.startsWith("#")) {
                continue;
            }

            List<String> word = words(row);

            try {
                doc.read(word);
            } catch (IllegalArgumentException failure) {
                throw new IllegalArgumentException("Oberfläche " + name + " Zeile " + (number + 1) + ": " + failure.getMessage());
            }
        }
        return doc;
    }

    private void read(List<String> word) {
        String first = word.get(0);

        if (first.equals("oberflaeche") || first.equals("ui")) {
            if (word.size() < 3) {
                throw new IllegalArgumentException("braucht Breite und Höhe");
            }
            width = Math.max(number(word.get(1)), 16.0f);
            height = Math.max(number(word.get(2)), 16.0f);
            return;
        }

        String type = type(first);

        if (type == null) {
            throw new IllegalArgumentException("unbekannte Art '" + first + "' (" + String.join(", ", TYPES) + ")");
        }
        if (word.size() < 6) {
            throw new IllegalArgumentException("braucht Name, x, y, Breite und Höhe");
        }

        String name = word.get(1);

        if (find(name) != null) {
            throw new IllegalArgumentException("Name '" + name + "' gibt es schon");
        }

        Element element = new Element(type, name, number(word.get(2)), number(word.get(3)), number(word.get(4)),
                number(word.get(5)));

        for (int i = 6; i < word.size(); i++) {
            String pair = word.get(i);
            int equals = pair.indexOf('=');

            if (equals <= 0) {
                throw new IllegalArgumentException("'" + pair + "' ist keine Einstellung (name=wert)");
            }

            String key = pair.substring(0, equals);
            String value = pair.substring(equals + 1);

            switch (key) {
                case "in" -> {
                    Element parent = find(value);

                    if (parent == null || !parent.container()) {
                        throw new IllegalArgumentException("Rahmen '" + value + "' gibt es davor nicht");
                    }
                    element.parent = value;
                }
                case "anker" -> {
                    String[] part = value.split(",");
                    element.horizontal = anchor(ACROSS, part[0]);
                    element.vertical = anchor(DOWN, part.length > 1 ? part[1] : "oben");
                }
                default -> element.props.put(key, value);
            }
        }
        elements.add(element);
    }

    private static int anchor(String[] words, String word) {
        String clean = word.trim().toLowerCase(Locale.ROOT);

        for (int i = 0; i < words.length; i++) {
            if (words[i].equals(clean)) {
                return i;
            }
        }
        return switch (clean) {
            case "left", "top" -> Box.START;
            case "right", "bottom" -> Box.END;
            case "center", "centre" -> Box.CENTER;
            case "stretch" -> Box.STRETCH;
            case "scale" -> Box.SCALE;
            default -> throw new IllegalArgumentException("unbekannter Anker '" + word + "'");
        };
    }

    public static String type(String word) {
        return switch (word.toLowerCase(Locale.ROOT)) {
            case "rahmen", "box", "panel" -> "rahmen";
            case "text", "label" -> "text";
            case "knopf", "button" -> "knopf";
            case "bild", "image", "picture" -> "bild";
            case "haken", "checkbox" -> "haken";
            case "regler", "slider" -> "regler";
            case "eingabe", "field", "textfield" -> "eingabe";
            case "auswahl", "dropdown" -> "auswahl";
            default -> null;
        };
    }

    private static float number(String text) {
        try {
            return Float.parseFloat(text);
        } catch (NumberFormatException broken) {
            throw new IllegalArgumentException("'" + text + "' ist keine Zahl");
        }
    }

    public static List<String> words(String row) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        boolean any = false;

        for (int i = 0; i < row.length(); i++) {
            char c = row.charAt(i);

            if (quoted) {
                if (c == '\\' && i + 1 < row.length()) {
                    char next = row.charAt(++i);
                    current.append(next == 'n' ? '\n' : next);
                } else if (c == '"') {
                    quoted = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                quoted = true;
                any = true;
            } else if (Character.isWhitespace(c)) {
                if (current.length() > 0 || any) {
                    out.add(current.toString());
                    current.setLength(0);
                    any = false;
                }
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0 || any) {
            out.add(current.toString());
        }
        return out;
    }

    public String text() {
        StringBuilder out = new StringBuilder();
        out.append("# Oberfläche ").append(name).append('\n');
        out.append("oberflaeche ").append(format(width)).append(' ').append(format(height)).append('\n');

        for (Element e : elements) {
            out.append(e.type).append(' ').append(e.name).append(' ').append(format(e.x)).append(' ').append(format(e.y))
                    .append(' ').append(format(e.w)).append(' ').append(format(e.h));

            if (!e.parent.isEmpty()) {
                out.append(" in=").append(e.parent);
            }
            if (e.horizontal != Box.START || e.vertical != Box.START) {
                out.append(" anker=").append(ACROSS[e.horizontal]).append(',').append(DOWN[e.vertical]);
            }
            for (Map.Entry<String, String> prop : e.props.entrySet()) {
                out.append(' ').append(prop.getKey()).append('=').append(quote(prop.getValue()));
            }
            out.append('\n');
        }
        return out.toString();
    }

    private static String quote(String value) {
        boolean plain = !value.isEmpty();

        for (int i = 0; i < value.length() && plain; i++) {
            char c = value.charAt(i);
            plain = !Character.isWhitespace(c) && c != '"' && c != '\\';
        }
        if (plain) {
            return value;
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    public static String format(float value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        String text = String.format(Locale.ROOT, "%.2f", value);

        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
    }

    public Element find(String wanted) {
        for (Element e : elements) {
            if (e.name.equals(wanted)) {
                return e;
            }
        }
        return null;
    }

    public List<Element> children(String parent) {
        List<Element> out = new ArrayList<>();

        for (Element e : elements) {
            if (e.parent.equals(parent)) {
                out.add(e);
            }
        }
        return out;
    }

    public boolean inside(Element element, Element ancestor) {
        Element walk = element;

        while (walk != null && !walk.parent.isEmpty()) {
            if (walk.parent.equals(ancestor.name)) {
                return true;
            }
            walk = find(walk.parent);
        }
        return false;
    }

    public float[] absolute(Element element) {
        float x = element.x;
        float y = element.y;
        Element walk = find(element.parent);

        while (walk != null) {
            x += walk.x;
            y += walk.y;
            walk = find(walk.parent);
        }
        return new float[] { x, y };
    }

    public String unique(String base) {
        String clean = base.replaceAll("[^A-Za-z0-9_\\-]", "_");

        if (clean.isEmpty()) {
            clean = "teil";
        }
        if (find(clean) == null) {
            return clean;
        }
        for (int i = 2; ; i++) {
            if (find(clean + i) == null) {
                return clean + i;
            }
        }
    }

    public void remove(Element element) {
        for (Element child : children(element.name)) {
            remove(child);
        }
        elements.remove(element);
    }

    public void rename(Element element, String wanted) {
        String clean = wanted.trim().replaceAll("[^A-Za-z0-9_\\-]", "_");

        if (clean.isEmpty() || clean.equals(element.name) || find(clean) != null) {
            return;
        }
        for (Element e : elements) {
            if (e.parent.equals(element.name)) {
                e.parent = clean;
            }
        }
        element.name = clean;
    }

    public void order() {
        List<Element> sorted = new ArrayList<>();
        add(sorted, "");

        for (Element e : elements) {
            if (!sorted.contains(e)) {
                e.parent = "";
                sorted.add(e);
            }
        }
        elements.clear();
        elements.addAll(sorted);
    }

    private void add(List<Element> into, String parent) {
        for (Element e : elements) {
            if (e.parent.equals(parent) && !into.contains(e)) {
                into.add(e);

                if (e.container()) {
                    add(into, e.name);
                }
            }
        }
    }

    public static float[] color(String text) {
        if (text == null) {
            return null;
        }

        String clean = text.trim();

        if (clean.startsWith("#")) {
            clean = clean.substring(1);

            if (clean.length() != 6 && clean.length() != 8) {
                return null;
            }
            try {
                long value = Long.parseLong(clean, 16);
                float a = clean.length() == 8 ? (value & 255) / 255.0f : 1.0f;
                long rgb = clean.length() == 8 ? value >> 8 : value;
                return new float[] { ((rgb >> 16) & 255) / 255.0f, ((rgb >> 8) & 255) / 255.0f, (rgb & 255) / 255.0f, a };
            } catch (NumberFormatException broken) {
                return null;
            }
        }

        String[] part = clean.split(",");

        if (part.length < 3) {
            return null;
        }
        try {
            return new float[] { Float.parseFloat(part[0]), Float.parseFloat(part[1]), Float.parseFloat(part[2]),
                    part.length > 3 ? Float.parseFloat(part[3]) : 1.0f };
        } catch (NumberFormatException broken) {
            return null;
        }
    }

    public static String hex(float[] color) {
        int r = Math.round(Math.max(0.0f, Math.min(1.0f, color[0])) * 255.0f);
        int g = Math.round(Math.max(0.0f, Math.min(1.0f, color[1])) * 255.0f);
        int b = Math.round(Math.max(0.0f, Math.min(1.0f, color[2])) * 255.0f);
        int a = Math.round(Math.max(0.0f, Math.min(1.0f, color.length > 3 ? color[3] : 1.0f)) * 255.0f);
        return a == 255 ? String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b)
                : String.format(Locale.ROOT, "#%02X%02X%02X%02X", r, g, b, a);
    }
}
