package com.example.engine.render;

import static org.lwjgl.opengl.GL33.*;

final class GpuClock {
    private static final int SLOTS = 4;

    private final int[] starts = new int[SLOTS];
    private final int[] ends = new int[SLOTS];
    private final boolean[] waiting = new boolean[SLOTS];
    private int slot;
    private float milliseconds;
    private float smooth;

    void begin() {
        if (starts[0] == 0) {
            glGenQueries(starts);
            glGenQueries(ends);
        }
        collect();
        glQueryCounter(starts[slot], GL_TIMESTAMP);
    }

    void end() {
        glQueryCounter(ends[slot], GL_TIMESTAMP);
        waiting[slot] = true;
        slot = (slot + 1) % SLOTS;
    }

    float milliseconds() {
        return milliseconds;
    }

    float smooth() {
        return smooth;
    }

    private void collect() {
        for (int i = 0; i < SLOTS; i++) {
            if (!waiting[i] || glGetQueryObjecti(ends[i], GL_QUERY_RESULT_AVAILABLE) != GL_TRUE) {
                continue;
            }

            long took = glGetQueryObjecti64(ends[i], GL_QUERY_RESULT) - glGetQueryObjecti64(starts[i], GL_QUERY_RESULT);
            milliseconds = took / 1_000_000.0f;
            smooth = smooth == 0.0f ? milliseconds : smooth + (milliseconds - smooth) * 0.1f;
            waiting[i] = false;
        }
    }

    void destroy() {
        if (starts[0] != 0) {
            glDeleteQueries(starts);
            glDeleteQueries(ends);
            starts[0] = 0;
        }
    }
}
