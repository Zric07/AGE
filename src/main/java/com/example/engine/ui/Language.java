package com.example.engine.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import com.example.engine.assets.Resources;

public final class Language {
    public static final String FALLBACK = "de";

    private static final Set<String> BUNDLES = new LinkedHashSet<>(List.of("engine"));
    private static final List<Runnable> LISTENERS = new ArrayList<>();
    private static Language current;

    public final String code;

    private final Map<String, String> texts = new HashMap<>();
    private final Map<String, String> fallback = new HashMap<>();

    private Language(String code) {
        this.code = code;
    }

    public static Language current() {
        if (current == null) {
            current = load(FALLBACK);
        }
        return current;
    }

    public static void bundle(String name) {
        if (BUNDLES.add(name) && current != null) {
            current = load(current.code);
        }
    }

    public static Language use(String code) {
        current = load(code);

        for (Runnable listener : LISTENERS) {
            listener.run();
        }
        return current;
    }

    public static void onChange(Runnable listener) {
        LISTENERS.add(listener);
    }

    public static String text(String key) {
        return current().get(key);
    }

    public static String text(String key, Object... values) {
        return current().format(key, values);
    }

    public static List<String[]> available() {
        List<String[]> found = new ArrayList<>();
        Properties list = read("/lang/sprachen.properties");

        for (String code : list.stringPropertyNames()) {
            found.add(new String[] { code, list.getProperty(code) });
        }
        found.sort((a, b) -> a[0].equals(FALLBACK) ? -1 : b[0].equals(FALLBACK) ? 1 : a[1].compareTo(b[1]));

        if (found.isEmpty()) {
            found.add(new String[] { FALLBACK, "Deutsch" });
        }
        return found;
    }

    public static Language load(String code) {
        Language language = new Language(code);

        for (String bundle : BUNDLES) {
            putAll(read("/lang/" + bundle + "_" + FALLBACK + ".properties"), language.fallback);

            if (!code.equals(FALLBACK)) {
                putAll(read("/lang/" + bundle + "_" + code + ".properties"), language.texts);
            }
        }
        return language;
    }

    public boolean has(String key) {
        return texts.containsKey(key) || fallback.containsKey(key);
    }

    public String get(String key) {
        String value = texts.get(key);

        if (value == null) {
            value = fallback.get(key);
        }
        return value == null ? key : value;
    }

    public String format(String key, Object... values) {
        String text = get(key);

        for (int i = 0; i < values.length; i++) {
            text = text.replace("{" + i + "}", String.valueOf(values[i]));
        }
        return text;
    }

    public int size() {
        Set<String> keys = new LinkedHashSet<>(fallback.keySet());
        keys.addAll(texts.keySet());
        return keys.size();
    }

    public List<String> missing() {
        List<String> gaps = new ArrayList<>();

        for (String key : fallback.keySet()) {
            if (!code.equals(FALLBACK) && !texts.containsKey(key)) {
                gaps.add(key);
            }
        }
        gaps.sort(String::compareTo);
        return gaps;
    }

    private static void putAll(Properties from, Map<String, String> into) {
        for (String key : from.stringPropertyNames()) {
            into.put(key, from.getProperty(key));
        }
    }

    private static Properties read(String resource) {
        Properties properties = new Properties();

        try (InputStream in = Resources.open(resource)) {
            if (in != null) {
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException failure) {
            System.err.println("Sprachdatei nicht lesbar: " + resource);
        }
        return properties;
    }
}
