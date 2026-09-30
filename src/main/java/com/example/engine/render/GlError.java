package com.example.engine.render;

import static org.lwjgl.opengl.GL33.*;

public class GlError {
    private static final boolean ALWAYS = Boolean.getBoolean("agej.debug");
    private static long frame;

    static void frame(long current) {
        frame = current;
    }

    static boolean watching() {
        return ALWAYS || frame < GpuGuard.WATCHED_FRAMES || frame % 240 <= 1;
    }

    public static void check(String where) {
        if (!watching()) {
            return;
        }

        int code;

        while ((code = glGetError()) != GL_NO_ERROR) {
            GpuGuard.fault(where, name(code));
        }
    }

    static void drain() {
        for (int i = 0; i < 64; i++) {
            if (glGetError() == GL_NO_ERROR) {
                return;
            }
        }
    }

    static void requireComplete(String name) {
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException(name + " unvollstaendig.");
        }
    }

    static String name(int code) {
        switch (code) {
            case GL_INVALID_ENUM: return "GL_INVALID_ENUM";
            case GL_INVALID_VALUE: return "GL_INVALID_VALUE";
            case GL_INVALID_OPERATION: return "GL_INVALID_OPERATION";
            case GL_INVALID_FRAMEBUFFER_OPERATION: return "GL_INVALID_FRAMEBUFFER_OPERATION";
            case GL_OUT_OF_MEMORY: return "GL_OUT_OF_MEMORY";
            default: return "0x" + Integer.toHexString(code);
        }
    }
}
