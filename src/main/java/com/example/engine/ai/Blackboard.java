package com.example.engine.ai;

import java.util.HashMap;
import java.util.Map;

import com.example.engine.math.Vertex;

public final class Blackboard {
    private final Map<String, Object> values = new HashMap<>();

    public Blackboard set(String key, Object value) {
        values.put(key, value);
        return this;
    }

    public boolean has(String key) {
        return values.get(key) != null;
    }

    public void remove(String key) {
        values.remove(key);
    }

    public void clear() {
        values.clear();
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        return (T) values.get(key);
    }

    public float number(String key, float fallback) {
        Object value = values.get(key);
        return value instanceof Number ? ((Number) value).floatValue() : fallback;
    }

    public boolean flag(String key) {
        return Boolean.TRUE.equals(values.get(key));
    }

    public Vertex vertex(String key) {
        Object value = values.get(key);
        return value instanceof Vertex ? (Vertex) value : null;
    }
}
