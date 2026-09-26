package com.example.engine.render;

import java.util.HashSet;
import java.util.Set;

import static org.lwjgl.opengl.GL33.*;

public class GlError {
    private static final Set<String> reported = new HashSet<>();
    private static final boolean ALWAYS = Boolean.getBoolean("agej.debug");
    private static final long WATCHED = 300;
    private static long frame;

    static void frame(long current) {
        frame = current;
    }

    static boolean watching() {
        return ALWAYS || frame < WATCHED || frame % 240 == 0;
    }

    public static void check(String where) {
        if (!watching()) {
            return;
        }

        int code;

        while ((code = glGetError()) != GL_NO_ERROR) {
            String message = where + ": " + name(code);

            if (reported.add(message)) {
                System.err.println("OpenGL-Fehler in " + message);
            }
        }
    }

    static void requireComplete(String name) {
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException(name + " unvollstaendig.");
        }
    }

    private static String name(int code) {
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
