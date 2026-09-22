package com.example.engine.render;

import java.nio.FloatBuffer;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import org.lwjgl.BufferUtils;

import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.scene.Skin;

import static org.lwjgl.opengl.GL33.*;

final class BoneBuffers {
    private static final class Entry {
        int buffer;
        int texture;
        int capacity;
        long version = Long.MIN_VALUE;
        long frame = -1;
    }

    private final Map<Skin, Entry> entries = new IdentityHashMap<>();
    private FloatBuffer staging = BufferUtils.createFloatBuffer(16 * 64);
    private int empty;

    int texture(Skin skin, long frame) {
        Entry entry = entries.computeIfAbsent(skin, key -> create());
        boolean stale = skin.version() < 0 ? entry.frame != frame : entry.version != skin.version();

        if (stale) {
            upload(entry, skin.palette(), skin.bones());
            entry.version = skin.version();
            entry.frame = frame;
        }
        return entry.texture;
    }

    int empty() {
        if (empty == 0) {
            Entry entry = create();
            upload(entry, new float[] { 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1 }, 1);
            empty = entry.texture;
            entries.put(null, entry);
        }
        return empty;
    }

    void keepOnly(Scene scene) {
        Set<Skin> used = new HashSet<>();

        for (Node node : scene.nodes()) {
            if (node.skeleton != null) {
                used.add(node.skeleton);
            }
        }

        entries.entrySet().removeIf(pair -> {
            if (pair.getKey() == null || used.contains(pair.getKey())) {
                return false;
            }
            free(pair.getValue());
            return true;
        });
    }

    void destroy() {
        for (Entry entry : entries.values()) {
            free(entry);
        }
        entries.clear();
        empty = 0;
    }

    private static Entry create() {
        Entry entry = new Entry();
        entry.buffer = glGenBuffers();
        entry.texture = glGenTextures();
        return entry;
    }

    private void upload(Entry entry, float[] palette, int bones) {
        int floats = Math.max(bones, 1) * 16;

        if (staging.capacity() < floats) {
            staging = BufferUtils.createFloatBuffer(floats);
        }

        staging.clear();
        staging.put(palette, 0, Math.min(floats, palette.length)).flip();

        glBindBuffer(GL_TEXTURE_BUFFER, entry.buffer);

        if (floats > entry.capacity) {
            glBufferData(GL_TEXTURE_BUFFER, (long) floats * Float.BYTES, GL_DYNAMIC_DRAW);
            entry.capacity = floats;

            glBindTexture(GL_TEXTURE_BUFFER, entry.texture);
            glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA32F, entry.buffer);
            glBindTexture(GL_TEXTURE_BUFFER, 0);
        }

        glBufferSubData(GL_TEXTURE_BUFFER, 0L, staging);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);
    }

    private static void free(Entry entry) {
        glDeleteTextures(entry.texture);
        glDeleteBuffers(entry.buffer);
    }
}
