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
        int previousBuffer;
        int previousTexture;
        int previousCapacity;
        float[] kept;
        long version = Long.MIN_VALUE;
        long frame = -1;
        long moved = -1;
    }

    private final Map<Skin, Entry> entries = new IdentityHashMap<>();
    private FloatBuffer staging = BufferUtils.createFloatBuffer(16 * 64);
    private int empty;

    int texture(Skin skin, long frame) {
        Entry entry = entries.get(skin);

        if (entry == null) {
            entry = create();
            entries.put(skin, entry);
        }
        boolean stale = skin.version() < 0 ? entry.frame != frame : entry.version != skin.version();

        if (stale && entry.frame != frame) {
            float[] palette = skin.palette();
            int floats = Math.max(skin.bones(), 1) * 16;

            if (entry.kept != null) {
                entry.previousCapacity = upload(entry.previousBuffer, entry.previousTexture, entry.previousCapacity,
                        entry.kept, entry.kept.length / 16);
                entry.moved = frame;
            }

            entry.capacity = upload(entry.buffer, entry.texture, entry.capacity, palette, skin.bones());
            entry.kept = java.util.Arrays.copyOf(palette, Math.min(floats, palette.length));
            entry.version = skin.version();
            entry.frame = frame;
        } else if (stale) {
            entry.capacity = upload(entry.buffer, entry.texture, entry.capacity, skin.palette(), skin.bones());
            entry.version = skin.version();
        }
        return entry.texture;
    }

    boolean changing(Skin skin) {
        Entry entry = entries.get(skin);
        return entry == null || skin.version() < 0 || entry.version != skin.version();
    }

    int previous(Skin skin, long frame) {
        Entry entry = entries.get(skin);

        if (entry == null) {
            return empty();
        }
        return entry.moved == frame ? entry.previousTexture : entry.texture;
    }

    int empty() {
        if (empty == 0) {
            Entry entry = create();
            entry.capacity = upload(entry.buffer, entry.texture, entry.capacity,
                    new float[] { 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1 }, 1);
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
        entry.previousBuffer = glGenBuffers();
        entry.previousTexture = glGenTextures();
        return entry;
    }

    private int upload(int buffer, int texture, int capacity, float[] palette, int bones) {
        int floats = Math.max(bones, 1) * 16;

        if (staging.capacity() < floats) {
            staging = BufferUtils.createFloatBuffer(floats);
        }

        staging.clear();
        staging.put(palette, 0, Math.min(floats, palette.length)).flip();

        glBindBuffer(GL_TEXTURE_BUFFER, buffer);

        if (floats > capacity) {
            glBufferData(GL_TEXTURE_BUFFER, (long) floats * Float.BYTES, GL_DYNAMIC_DRAW);
            capacity = floats;

            glBindTexture(GL_TEXTURE_BUFFER, texture);
            glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA32F, buffer);
            glBindTexture(GL_TEXTURE_BUFFER, 0);
        }

        glBufferSubData(GL_TEXTURE_BUFFER, 0L, staging);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);
        return capacity;
    }

    private static void free(Entry entry) {
        glDeleteTextures(entry.texture);
        glDeleteBuffers(entry.buffer);
        glDeleteTextures(entry.previousTexture);
        glDeleteBuffers(entry.previousBuffer);
    }
}
