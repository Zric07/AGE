package com.example.engine.render;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashSet;
import java.util.Set;

import org.lwjgl.opengl.GL45C;
import org.lwjgl.opengl.GLDebugMessageCallback;

public final class Modern {
    public static final int STORAGE = GL45C.GL_SHADER_STORAGE_BUFFER;
    public static final int COMMANDS = GL45C.GL_DRAW_INDIRECT_BUFFER;

    static final int PROGRAM = GL45C.GL_PROGRAM;
    static final int TEXTURE = GL45C.GL_TEXTURE;
    static final int FRAMEBUFFER = GL45C.GL_FRAMEBUFFER;
    static final int BUFFER = GL45C.GL_BUFFER;

    private static final Set<String> heard = new HashSet<>();
    private static GLDebugMessageCallback listener;
    private static boolean labels;

    private Modern() {
    }

    public static void drawElementsIndirect(long command) {
        GL45C.glDrawElementsIndirect(GL45C.GL_TRIANGLES, GL45C.GL_UNSIGNED_INT, command);
    }

    static int compute(String source, String name, boolean keep) {
        int shader = GL45C.glCreateShader(GL45C.GL_COMPUTE_SHADER);
        GL45C.glShaderSource(shader, source);
        GL45C.glCompileShader(shader);

        if (GL45C.glGetShaderi(shader, GL45C.GL_COMPILE_STATUS) == GL45C.GL_FALSE) {
            throw new RuntimeException("Rechenshader " + name + " nicht uebersetzt:\n" + GL45C.glGetShaderInfoLog(shader));
        }

        int program = GL45C.glCreateProgram();
        GL45C.glAttachShader(program, shader);

        if (keep) {
            ShaderCache.prepare(program);
        }
        GL45C.glLinkProgram(program);
        GL45C.glDeleteShader(shader);

        if (GL45C.glGetProgrami(program, GL45C.GL_LINK_STATUS) == GL45C.GL_FALSE) {
            throw new RuntimeException("Rechenshader " + name + " nicht gelinkt:\n" + GL45C.glGetProgramInfoLog(program));
        }
        return program;
    }

    static void dispatch(int x, int y) {
        GlCheck.draw("Rechenshader");
        GL45C.glDispatchCompute(Math.max(x, 1), Math.max(y, 1), 1);
        GlCheck.after("Rechenshader");
    }

    static void imagesWritten() {
        GL45C.glMemoryBarrier(GL45C.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL45C.GL_TEXTURE_FETCH_BARRIER_BIT);
    }

    static void drawsWritten() {
        GL45C.glMemoryBarrier(GL45C.GL_COMMAND_BARRIER_BIT | GL45C.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT
                | GL45C.GL_BUFFER_UPDATE_BARRIER_BIT);
    }

    static void bindStorage(int index, int buffer) {
        GL45C.glBindBufferBase(STORAGE, index, buffer);
    }

    static void bindStorage(int index, int buffer, long offset, long size) {
        GL45C.glBindBufferRange(STORAGE, index, buffer, offset, size);
    }

    static void bindImage(int unit, int texture, int level, boolean write) {
        GL45C.glBindImageTexture(unit, texture, level, false, 0, write ? GL45C.GL_WRITE_ONLY : GL45C.GL_READ_ONLY,
                GL45C.GL_R32F);
    }

    static int floatPyramid(int width, int height, int levels) {
        int texture = GL45C.glGenTextures();
        GL45C.glBindTexture(GL45C.GL_TEXTURE_2D, texture);
        GL45C.glTexStorage2D(GL45C.GL_TEXTURE_2D, levels, GL45C.GL_R32F, width, height);
        GL45C.glTexParameteri(GL45C.GL_TEXTURE_2D, GL45C.GL_TEXTURE_MIN_FILTER, GL45C.GL_NEAREST_MIPMAP_NEAREST);
        GL45C.glTexParameteri(GL45C.GL_TEXTURE_2D, GL45C.GL_TEXTURE_MAG_FILTER, GL45C.GL_NEAREST);
        GL45C.glTexParameteri(GL45C.GL_TEXTURE_2D, GL45C.GL_TEXTURE_WRAP_S, GL45C.GL_CLAMP_TO_EDGE);
        GL45C.glTexParameteri(GL45C.GL_TEXTURE_2D, GL45C.GL_TEXTURE_WRAP_T, GL45C.GL_CLAMP_TO_EDGE);
        GL45C.glBindTexture(GL45C.GL_TEXTURE_2D, 0);
        return texture;
    }

    static int storage(int target, long bytes, boolean mapped) {
        int buffer = GL45C.glGenBuffers();
        GL45C.glBindBuffer(target, buffer);
        int flags = mapped ? GL45C.GL_MAP_WRITE_BIT | GL45C.GL_MAP_PERSISTENT_BIT | GL45C.GL_MAP_COHERENT_BIT
                : GL45C.GL_DYNAMIC_STORAGE_BIT;
        GL45C.glBufferStorage(target, bytes, flags);
        return buffer;
    }

    static ByteBuffer map(int target, long bytes) {
        return GL45C.glMapBufferRange(target, 0, bytes,
                GL45C.GL_MAP_WRITE_BIT | GL45C.GL_MAP_PERSISTENT_BIT | GL45C.GL_MAP_COHERENT_BIT);
    }

    static void unmap(int target) {
        GL45C.glUnmapBuffer(target);
    }

    static void write(int target, long offset, int[] data) {
        GL45C.glBufferSubData(target, offset, data);
    }

    static void read(int target, long offset, int[] data) {
        GL45C.glGetBufferSubData(target, offset, data);
    }

    static long fence() {
        return GL45C.glFenceSync(GL45C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
    }

    static void await(long fence) {
        if (fence == 0L) {
            return;
        }

        int result = GL45C.glClientWaitSync(fence, 0, 0L);

        while (result == GL45C.GL_TIMEOUT_EXPIRED) {
            result = GL45C.glClientWaitSync(fence, GL45C.GL_SYNC_FLUSH_COMMANDS_BIT, 1_000_000L);
        }
        GL45C.glDeleteSync(fence);
    }

    static void forget(long fence) {
        if (fence != 0L) {
            GL45C.glDeleteSync(fence);
        }
    }

    static int storageAlignment() {
        return Math.max(GL45C.glGetInteger(GL45C.GL_SHADER_STORAGE_BUFFER_OFFSET_ALIGNMENT), 4);
    }

    static void listen(boolean everything) {
        GL45C.glEnable(GL45C.GL_DEBUG_OUTPUT);

        if (everything) {
            GL45C.glEnable(GL45C.GL_DEBUG_OUTPUT_SYNCHRONOUS);
        }

        GL45C.glDebugMessageControl(GL45C.GL_DONT_CARE, GL45C.GL_DONT_CARE, GL45C.GL_DONT_CARE, (IntBuffer) null, false);
        GL45C.glDebugMessageControl(GL45C.GL_DONT_CARE, GL45C.GL_DEBUG_TYPE_ERROR, GL45C.GL_DONT_CARE, (IntBuffer) null, true);
        GL45C.glDebugMessageControl(GL45C.GL_DONT_CARE, GL45C.GL_DONT_CARE, GL45C.GL_DEBUG_SEVERITY_HIGH, (IntBuffer) null, true);

        if (everything) {
            GL45C.glDebugMessageControl(GL45C.GL_DONT_CARE, GL45C.GL_DONT_CARE, GL45C.GL_DEBUG_SEVERITY_MEDIUM,
                    (IntBuffer) null, true);
        }

        listener = GLDebugMessageCallback.create((source, type, id, severity, length, message, user) -> {
            String text = GLDebugMessageCallback.getMessage(length, message);

            boolean problem = type == GL45C.GL_DEBUG_TYPE_ERROR || severity == GL45C.GL_DEBUG_SEVERITY_HIGH;

            if (problem) {
                GpuGuard.heard(text, type == GL45C.GL_DEBUG_TYPE_ERROR);
            } else if (heard.size() < 200 && heard.add(text)) {
                System.err.println("OpenGL meldet: " + text);
            }
            if (everything && problem) {
                new Throwable("Stelle des Aufrufs").printStackTrace();
            }
        });
        GL45C.glDebugMessageCallback(listener, 0L);
    }

    static void quiet() {
        if (listener != null) {
            GL45C.glDisable(GL45C.GL_DEBUG_OUTPUT);
        }
    }

    static void labels(boolean on) {
        labels = on;
    }

    static boolean labels() {
        return labels;
    }

    static void label(int kind, int name, String text) {
        if (labels && name != 0) {
            GL45C.glObjectLabel(kind, name, text);
        }
    }

    static void group(String name) {
        if (labels) {
            GL45C.glPushDebugGroup(GL45C.GL_DEBUG_SOURCE_APPLICATION, 0, name);
        }
    }

    static void ungroup() {
        if (labels) {
            GL45C.glPopDebugGroup();
        }
    }

    static void silence() {
        if (listener != null) {
            GL45C.glDebugMessageCallback(null, 0L);
            listener.free();
            listener = null;
        }
    }
}
