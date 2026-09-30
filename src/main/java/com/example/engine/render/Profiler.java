package com.example.engine.render;

import static org.lwjgl.opengl.GL33.*;

public class Profiler {
    private static final int MAX_SECTIONS = 16;

    private final String[] names = new String[MAX_SECTIONS];
    private final int[] queries = new int[MAX_SECTIONS];
    private final float[] milliseconds = new float[MAX_SECTIONS];

    private int count;
    private int active = -1;
    private boolean enabled;

    public void collect() {
        if (!enabled) {
            return;
        }

        for (int i = 0; i < count; i++) {
            if (glGetQueryObjecti(queries[i], GL_QUERY_RESULT_AVAILABLE) == GL_TRUE) {
                milliseconds[i] = glGetQueryObjectui64(queries[i], GL_QUERY_RESULT) / 1000000.0f;
            }
        }
    }

    public void begin(String name) {
        GpuGuard.stage(name);
        Modern.group(name);

        if (!enabled) {
            return;
        }

        int index = indexOf(name);

        if (index < 0) {
            return;
        }

        active = index;
        glBeginQuery(GL_TIME_ELAPSED, queries[index]);
    }

    public void end() {
        Modern.ungroup();

        if (active < 0) {
            return;
        }

        glEndQuery(GL_TIME_ELAPSED);
        active = -1;
    }

    public void enable(boolean on) {
        enabled = on;
    }

    public boolean enabled() {
        return enabled;
    }

    public int count() {
        return count;
    }

    public String name(int section) {
        return names[section];
    }

    public float milliseconds(int section) {
        return milliseconds[section];
    }

    public String report() {
        if (!enabled) {
            enabled = true;
            return "Messung gestartet, gleich noch einmal abfragen.";
        }

        StringBuilder text = new StringBuilder();
        float total = 0.0f;

        for (int i = 0; i < count; i++) {
            text.append(line(names[i], milliseconds[i])).append('\n');
            total += milliseconds[i];
        }

        return text.append(line("gesamt", total)).toString();
    }

    private static String line(String name, float milliseconds) {
        return String.format("%-14s %6.2f ms", name, milliseconds);
    }

    public void destroy() {
        for (int i = 0; i < count; i++) {
            glDeleteQueries(queries[i]);
        }
        count = 0;
    }

    private int indexOf(String name) {
        for (int i = 0; i < count; i++) {
            if (names[i].equals(name)) {
                return i;
            }
        }

        if (count == MAX_SECTIONS) {
            return -1;
        }

        names[count] = name;
        queries[count] = glGenQueries();
        return count++;
    }
}
