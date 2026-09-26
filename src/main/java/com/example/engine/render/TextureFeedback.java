package com.example.engine.render;

import java.nio.IntBuffer;
import java.util.IdentityHashMap;
import java.util.Map;

import org.lwjgl.BufferUtils;

import com.example.engine.scene.Material;

import static org.lwjgl.opengl.GL43.*;

final class TextureFeedback {
    static final int BINDING = 6;
    private static final int MOST = 4096;
    private static final int RING = 3;

    private final int[] buffers = new int[RING];
    private final long[] fences = new long[RING];
    private final int[] counts = new int[RING];
    private final Material[][] seen = new Material[RING][];
    private final Map<Material, Integer> indices = new IdentityHashMap<>();
    private final Material[] byIndex = new Material[MOST];
    private final IntBuffer read = BufferUtils.createIntBuffer(MOST);
    private final IntBuffer zero = BufferUtils.createIntBuffer(1);
    private int next;
    private int current;
    private long frame;
    private int reports;

    TextureFeedback() {
        glGenBuffers(buffers);

        for (int i = 0; i < RING; i++) {
            glBindBuffer(GL_SHADER_STORAGE_BUFFER, buffers[i]);
            glBufferData(GL_SHADER_STORAGE_BUFFER, (long) MOST * 4, GL_DYNAMIC_READ);
            seen[i] = new Material[MOST];
        }
        glBindBuffer(GL_SHADER_STORAGE_BUFFER, 0);
    }

    void begin(long frame) {
        this.frame = frame;
        current = (int) (frame % RING);

        if (fences[current] != 0) {
            glDeleteSync(fences[current]);
            fences[current] = 0;
        }

        glBindBuffer(GL_SHADER_STORAGE_BUFFER, buffers[current]);
        glClearBufferData(GL_SHADER_STORAGE_BUFFER, GL_R32UI, GL_RED_INTEGER, GL_UNSIGNED_INT, zero);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, BINDING, buffers[current]);
        glBindBuffer(GL_SHADER_STORAGE_BUFFER, 0);
    }

    int phase() {
        return (int) (frame % 16);
    }

    int index(Material material) {
        Integer known = indices.get(material);

        if (known == null) {
            if (next == MOST) {
                indices.clear();
                next = 0;
            }
            known = next++;
            indices.put(material, known);
            byIndex[known] = material;
        }
        return known;
    }

    void end() {
        fences[current] = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        counts[current] = next;
        System.arraycopy(byIndex, 0, seen[current], 0, next);
    }

    int collect(Textures textures) {
        int older = (int) ((frame + 1) % RING);
        long fence = fences[older];

        if (fence == 0) {
            return 0;
        }

        int state = glClientWaitSync(fence, 0, 0L);

        if (state != GL_ALREADY_SIGNALED && state != GL_CONDITION_SATISFIED) {
            return 0;
        }

        glDeleteSync(fence);
        fences[older] = 0;

        int count = counts[older];
        read.clear().limit(count);
        glBindBuffer(GL_SHADER_STORAGE_BUFFER, buffers[older]);
        glGetBufferSubData(GL_SHADER_STORAGE_BUFFER, 0, read);
        glBindBuffer(GL_SHADER_STORAGE_BUFFER, 0);

        int found = 0;

        for (int i = 0; i < count; i++) {
            int value = read.get(i);

            if (value > 0 && seen[older][i] != null) {
                textures.want(seen[older][i], (float) Math.pow(2.0, value / 16.0 - 16.0));
                found++;
            }
        }
        reports = found;
        return found;
    }

    int reports() {
        return reports;
    }

    void destroy() {
        for (int i = 0; i < RING; i++) {
            if (fences[i] != 0) {
                glDeleteSync(fences[i]);
            }
        }
        glDeleteBuffers(buffers);
    }
}
