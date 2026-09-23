package com.example.engine.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayDeque;

import static org.lwjgl.opengl.GL33.*;

final class StreamRing {
    private static final long START = 8L << 20;
    private static final int ALIGN = 256;

    private static final class Span {
        final long fence;
        final long start;

        Span(long fence, long start) {
            this.fence = fence;
            this.start = start;
        }
    }

    private final ArrayDeque<Span> flying = new ArrayDeque<>();
    private final ArrayDeque<Integer> retired = new ArrayDeque<>();
    private int buffer;
    private long capacity;
    private FloatBuffer floats;
    private long head;
    private long frameStart;
    private long waited;

    int buffer() {
        return buffer;
    }

    long capacity() {
        return capacity;
    }

    long waits() {
        return waited;
    }

    long write(float[] data, int count) {
        long bytes = (long) count * Float.BYTES;

        if (buffer == 0 || head - frameStart + bytes * 2 + ALIGN > capacity) {
            grow(Math.max(capacity * 2, Math.max(START, (head - frameStart + bytes) * 4)));
        }

        long at = align(head);

        if (at % capacity + bytes > capacity) {
            at = (at / capacity + 1) * capacity;
        }

        long limit = at + bytes - capacity;

        while (!flying.isEmpty() && flying.peekFirst().start < limit) {
            Modern.await(flying.pollFirst().fence);
            waited++;
        }

        int offset = (int) (at % capacity);
        floats.put(offset / Float.BYTES, data, 0, count);
        head = at + bytes;
        return offset;
    }

    void endFrame() {
        while (!retired.isEmpty()) {
            drop(retired.pollFirst());
        }

        if (buffer == 0) {
            return;
        }

        flying.addLast(new Span(Modern.fence(), frameStart));
        frameStart = head;

        while (flying.size() > 4) {
            Modern.await(flying.pollFirst().fence);
        }
    }

    void destroy() {
        release();

        while (!retired.isEmpty()) {
            drop(retired.pollFirst());
        }
    }

    private void grow(long bytes) {
        if (buffer != 0) {
            while (!flying.isEmpty()) {
                Modern.forget(flying.pollFirst().fence);
            }
            retired.addLast(buffer);
            buffer = 0;
        }

        capacity = (bytes + ALIGN - 1) / ALIGN * ALIGN;
        buffer = Modern.storage(GL_ARRAY_BUFFER, capacity, true);
        ByteBuffer mapped = Modern.map(GL_ARRAY_BUFFER, capacity);
        floats = mapped.order(ByteOrder.nativeOrder()).asFloatBuffer();
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        head = 0;
        frameStart = 0;
    }

    private void release() {
        if (buffer == 0) {
            return;
        }

        while (!flying.isEmpty()) {
            Modern.forget(flying.pollFirst().fence);
        }

        drop(buffer);
        buffer = 0;
        floats = null;
    }

    private static void drop(int name) {
        glBindBuffer(GL_ARRAY_BUFFER, name);
        Modern.unmap(GL_ARRAY_BUFFER);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glDeleteBuffers(name);
    }

    private static long align(long value) {
        return (value + ALIGN - 1) / ALIGN * ALIGN;
    }
}
