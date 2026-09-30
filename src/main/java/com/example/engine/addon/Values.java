package com.example.engine.addon;

import java.util.LinkedHashMap;
import java.util.Map;

import com.example.engine.math.Vertex;

public final class Values {
    private final AddonType type;
    private final Map<String, String> given = new LinkedHashMap<>();
    private boolean asking;

    public Values(AddonType type) {
        this.type = type;
    }

    public static Values parse(AddonType type, String[] word, int from) {
        Values values = new Values(type);

        for (int i = from; i < word.length; i++) {
            int equals = word[i].indexOf('=');

            if (equals <= 0) {
                throw new IllegalArgumentException("'" + word[i] + "' ist keine Einstellung (name=wert)");
            }
            String name = word[i].substring(0, equals);

            if (type.setting(name) == null && !name.equals("an")) {
                throw new IllegalArgumentException("Erweiterung " + type.name + " kennt '" + name + "' nicht");
            }
            values.given.put(name, word[i].substring(equals + 1));
        }
        return values;
    }

    public boolean has(String name) {
        return given.containsKey(name);
    }

    public Values set(String name, String value) {
        given.put(name, value);
        return this;
    }

    public String text(String name) {
        String value = given.get(name);

        if (value != null) {
            return value;
        }
        if (!asking) {
            asking = true;

            try {
                String preset = type.preset(name, this);

                if (preset != null) {
                    return preset;
                }
            } finally {
                asking = false;
            }
        }
        Setting setting = type.setting(name);
        return setting == null ? "" : setting.fallback;
    }

    public String given(String name) {
        return given.get(name);
    }

    public Values remove(String name) {
        given.remove(name);
        return this;
    }

    public java.util.Set<String> names() {
        return given.keySet();
    }

    public float number(String name) {
        try {
            return Float.parseFloat(text(name));
        } catch (NumberFormatException broken) {
            throw new IllegalArgumentException("'" + text(name) + "' ist keine Zahl (" + name + ")");
        }
    }

    public int whole(String name) {
        return Math.round(number(name));
    }

    public boolean on(String name) {
        String value = text(name);
        return value.equals("1") || value.equalsIgnoreCase("an") || value.equalsIgnoreCase("ja") || value.equalsIgnoreCase("on");
    }

    public boolean enabled() {
        return !given.containsKey("an") || on("an");
    }

    public Vertex vector(String name) {
        String[] part = text(name).split(",");

        if (part.length != 3) {
            throw new IllegalArgumentException("'" + text(name) + "' braucht drei Werte x,y,z (" + name + ")");
        }
        try {
            return new Vertex(Float.parseFloat(part[0]), Float.parseFloat(part[1]), Float.parseFloat(part[2]));
        } catch (NumberFormatException broken) {
            throw new IllegalArgumentException("'" + text(name) + "' ist keine Farbe oder Richtung (" + name + ")");
        }
    }

    public Vertex color(String name) {
        return vector(name);
    }

    public String choice(String name) {
        String value = text(name);
        Setting setting = type.setting(name);

        if (setting != null && setting.kind == Setting.Kind.CHOICE && !setting.choices.contains(value)) {
            throw new IllegalArgumentException("'" + value + "' gibt es nicht (" + String.join(", ", setting.choices) + ")");
        }
        return value;
    }
}
