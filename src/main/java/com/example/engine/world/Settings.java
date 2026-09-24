package com.example.engine.world;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class Settings {
    public interface FloatValue {
        float get();

        void set(float value);
    }

    private static final class Entry {
        String name;
        FloatValue value;
        float initial;
        Supplier<String> text;
        Consumer<String> change;
        String initialText;
    }

    private final List<Entry> entries = new ArrayList<>();

    public Settings register(String name, FloatValue value) {
        Entry entry = new Entry();

        entry.name = name;
        entry.value = value;
        entry.initial = value.get();

        entries.add(entry);
        return this;
    }

    public Settings register(String name, Supplier<Float> get, Consumer<Float> set) {
        return register(name, new FloatValue() {
            public float get() {
                return get.get();
            }

            public void set(float value) {
                set.accept(value);
            }
        });
    }

    public Settings text(String name, Supplier<String> get, Consumer<String> set) {
        Entry entry = new Entry();

        entry.name = name;
        entry.text = get;
        entry.change = set;
        entry.initialText = get.get();

        entries.add(entry);
        return this;
    }

    public String text(String name) {
        Entry entry = find(name);
        return entry == null || entry.text == null ? "" : entry.text.get();
    }

    public boolean has(String name) {
        return find(name) != null;
    }

    public float get(String name) {
        Entry entry = find(name);
        return entry == null || entry.value == null ? 0.0f : entry.value.get();
    }

    public boolean set(String name, float value) {
        Entry entry = find(name);

        if (entry == null || entry.value == null) {
            return false;
        }

        entry.value.set(value);
        return true;
    }

    public void reset() {
        for (Entry entry : entries) {
            if (entry.value != null) {
                entry.value.set(entry.initial);
            } else {
                entry.change.accept(entry.initialText);
            }
        }
    }

    public String write() {
        StringBuilder text = new StringBuilder();

        for (Entry entry : entries) {
            String value = entry.value != null ? String.valueOf(entry.value.get()) : entry.text.get();
            text.append(entry.name).append(' ').append(value).append('\n');
        }
        return text.toString();
    }

    public int read(String text) {
        int applied = 0;

        for (String row : text.split("\\R")) {
            String trimmed = row.trim();

            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            String[] word = trimmed.split("\\s+", 2);

            if (word.length < 2) {
                continue;
            }

            Entry entry = find(word[0]);

            if (entry != null && entry.change != null) {
                entry.change.accept(word[1]);
                applied++;
                continue;
            }

            try {
                if (set(word[0], Float.parseFloat(word[1]))) {
                    applied++;
                }
            } catch (NumberFormatException ignored) {
                continue;
            }
        }

        return applied;
    }

    public boolean save(Path file) {
        try {
            Path folder = file.toAbsolutePath().getParent();

            if (folder != null) {
                Files.createDirectories(folder);
            }
            Files.writeString(file, write(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException failure) {
            System.err.println("Einstellungen nicht gespeichert: " + failure.getMessage());
            return false;
        }
    }

    public boolean load(Path file) {
        if (!Files.exists(file)) {
            return false;
        }

        try {
            read(Files.readString(file, StandardCharsets.UTF_8));
            return true;
        } catch (IOException failure) {
            System.err.println("Einstellungen nicht gelesen: " + failure.getMessage());
            return false;
        }
    }

    private Entry find(String name) {
        for (Entry entry : entries) {
            if (entry.name.equals(name)) {
                return entry;
            }
        }
        return null;
    }
}
