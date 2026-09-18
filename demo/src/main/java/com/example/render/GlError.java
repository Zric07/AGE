package com.example.render;

import java.util.HashSet;
import java.util.Set;

import static org.lwjgl.opengl.GL33.*;

public class GlError {
    private static final Set<String> reported = new HashSet<>();

    public static boolean enabled = true;

    public static void check(String where) {
        if (!enabled) {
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
