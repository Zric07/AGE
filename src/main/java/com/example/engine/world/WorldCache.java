package com.example.engine.world;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.example.engine.mesh.Mesh;

public final class WorldCache {
    private static final int KEEP = 3;

    private final Map<String, Mesh> meshes = new HashMap<>();
    private final Map<String, Mesh> pinned = new HashMap<>();
    private final Set<String> used = new HashSet<>();
    private final Map<String, float[]> heights = recent();
    private final Map<String, byte[]> shades = recent();
    private final Map<String, byte[]> paints = recent();
    private int hits;

    private static <T> Map<String, T> recent() {
        return new LinkedHashMap<>(8, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, T> eldest) {
                return size() > KEEP;
            }
        };
    }

    void begin() {
        used.clear();
    }

    void end() {
        Iterator<Map.Entry<String, Mesh>> all = meshes.entrySet().iterator();

        while (all.hasNext()) {
            Map.Entry<String, Mesh> entry = all.next();

            if (!used.contains(entry.getKey())) {
                entry.getValue().shared = false;
                entry.getValue().destroy();
                all.remove();
            }
        }
    }

    Mesh mesh(String key) {
        Mesh pin = pinned.get(key);

        if (pin != null) {
            hits++;
            return pin;
        }

        Mesh known = meshes.get(key);

        if (known != null) {
            used.add(key);
            hits++;
        }
        return known;
    }

    void mesh(String key, Mesh mesh) {
        mesh.shared = true;
        meshes.put(key, mesh);
        used.add(key);
    }

    float[] heights(String key) {
        float[] known = heights.get(key);
        return known == null ? null : known.clone();
    }

    void heights(String key, float[] values) {
        heights.put(key, values.clone());
    }

    byte[] shade(String key) {
        byte[] known = shades.get(key);
        return known == null ? null : known.clone();
    }

    void shade(String key, byte[] values) {
        shades.put(key, values.clone());
    }

    byte[] paint(String key) {
        byte[] known = paints.get(key);
        return known == null ? null : known.clone();
    }

    void paint(String key, byte[] values) {
        paints.put(key, values.clone());
    }

    public void pin(String key, Mesh mesh) {
        mesh.shared = true;
        Mesh before = pinned.put(key, mesh);

        if (before != null && before != mesh) {
            before.shared = false;
            before.destroy();
        }
    }

    public Mesh pinned(String key) {
        return pinned.get(key);
    }

    public int meshes() {
        return meshes.size();
    }

    public int hits() {
        return hits;
    }

    public void forgetTerrain() {
        heights.clear();
        shades.clear();
        paints.clear();
    }

    public void clear() {
        for (Mesh mesh : meshes.values()) {
            mesh.shared = false;
            mesh.destroy();
        }
        for (Mesh mesh : pinned.values()) {
            mesh.shared = false;
            mesh.destroy();
        }
        meshes.clear();
        pinned.clear();
        used.clear();
        forgetTerrain();
    }
}
