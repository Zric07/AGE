package com.example.engine.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Json {
    private final String text;
    private int at;

    private Json(String text) {
        this.text = text;
    }

    static Object parse(String text) {
        Json json = new Json(text);
        Object value = json.value();

        json.space();

        if (json.at < text.length()) {
            throw json.fail("Zeichen nach dem Ende");
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : Map.of();
    }

    @SuppressWarnings("unchecked")
    static List<Object> list(Object value) {
        return value instanceof List ? (List<Object>) value : List.of();
    }

    static Map<String, Object> object(Map<String, Object> parent, String key) {
        return object(parent.get(key));
    }

    static List<Object> list(Map<String, Object> parent, String key) {
        return list(parent.get(key));
    }

    static int integer(Map<String, Object> parent, String key, int fallback) {
        Object value = parent.get(key);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    static float number(Map<String, Object> parent, String key, float fallback) {
        Object value = parent.get(key);
        return value instanceof Number ? ((Number) value).floatValue() : fallback;
    }

    static String string(Map<String, Object> parent, String key, String fallback) {
        Object value = parent.get(key);
        return value instanceof String ? (String) value : fallback;
    }

    static float[] numbers(Map<String, Object> parent, String key, float[] fallback) {
        List<Object> values = list(parent, key);

        if (values.isEmpty()) {
            return fallback == null ? null : fallback.clone();
        }

        float[] out = new float[values.size()];

        for (int i = 0; i < out.length; i++) {
            out[i] = ((Number) values.get(i)).floatValue();
        }
        return out;
    }

    private Object value() {
        space();

        if (at >= text.length()) {
            throw fail("unerwartetes Ende");
        }

        char c = text.charAt(at);

        switch (c) {
            case '{': return readObject();
            case '[': return readList();
            case '"': return readString();
            case 't': return word("true", Boolean.TRUE);
            case 'f': return word("false", Boolean.FALSE);
            case 'n': return word("null", null);
            default: return readNumber();
        }
    }

    private Map<String, Object> readObject() {
        Map<String, Object> map = new LinkedHashMap<>();
        at++;
        space();

        if (peek('}')) {
            at++;
            return map;
        }

        while (true) {
            space();
            String key = readString();
            space();
            expect(':');
            map.put(key, value());
            space();

            if (peek(',')) {
                at++;
            } else {
                expect('}');
                return map;
            }
        }
    }

    private List<Object> readList() {
        List<Object> list = new ArrayList<>();
        at++;
        space();

        if (peek(']')) {
            at++;
            return list;
        }

        while (true) {
            list.add(value());
            space();

            if (peek(',')) {
                at++;
            } else {
                expect(']');
                return list;
            }
        }
    }

    private String readString() {
        expect('"');
        StringBuilder out = new StringBuilder();

        while (at < text.length()) {
            char c = text.charAt(at++);

            if (c == '"') {
                return out.toString();
            }
            if (c != '\\') {
                out.append(c);
                continue;
            }

            char e = text.charAt(at++);

            switch (e) {
                case 'n' -> out.append('\n');
                case 't' -> out.append('\t');
                case 'r' -> out.append('\r');
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                case 'u' -> {
                    out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
                    at += 4;
                }
                default -> out.append(e);
            }
        }
        throw fail("Text ohne Ende");
    }

    private Double readNumber() {
        int start = at;

        while (at < text.length() && "+-0123456789.eE".indexOf(text.charAt(at)) >= 0) {
            at++;
        }
        if (start == at) {
            throw fail("unerwartetes Zeichen '" + text.charAt(at) + "'");
        }
        return Double.parseDouble(text.substring(start, at));
    }

    private Object word(String word, Object value) {
        if (!text.startsWith(word, at)) {
            throw fail("unerwartetes Wort");
        }
        at += word.length();
        return value;
    }

    private void space() {
        while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
            at++;
        }
    }

    private boolean peek(char c) {
        return at < text.length() && text.charAt(at) == c;
    }

    private void expect(char c) {
        if (!peek(c)) {
            throw fail("'" + c + "' erwartet");
        }
        at++;
    }

    private IllegalArgumentException fail(String what) {
        return new IllegalArgumentException("JSON an Stelle " + at + ": " + what);
    }
}
