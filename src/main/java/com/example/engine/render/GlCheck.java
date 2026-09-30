package com.example.engine.render;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.lwjgl.system.MemoryStack;

import static org.lwjgl.opengl.GL33.*;

public final class GlCheck {
    public static final String PROPERTY = "agej.pruefen";

    private static boolean on = Boolean.getBoolean(PROPERTY);
    private static final Set<String> found = new LinkedHashSet<>();

    private GlCheck() {
    }

    public static boolean on() {
        return on;
    }

    public static void on(boolean wanted) {
        on = wanted;
    }

    public static List<String> found() {
        return new ArrayList<>(found);
    }

    public static void clear() {
        found.clear();
    }

    public static void draw(String where) {
        if (!on) {
            return;
        }

        int error = glGetError();

        while (error != GL_NO_ERROR) {
            report("OpenGL-Fehler vor " + where + ": " + GlError.name(error));
            error = glGetError();
        }

        int program = glGetInteger(GL_CURRENT_PROGRAM);

        if (program == 0) {
            report(where + ": kein Shader aktiv");
            return;
        }

        String conflict = Shader.samplerConflict(program);

        if (conflict != null) {
            report(where + " mit " + Shader.nameOf(program) + ": " + conflict);
        }

        String texture = textures(program);

        if (texture != null) {
            report(where + " mit " + Shader.nameOf(program) + ": " + texture);
        }
    }

    private record Slot(String name, int location, int type) {
    }

    private static final Map<Integer, List<Slot>> SLOTS = new HashMap<>();

    static void forget(int program) {
        SLOTS.remove(program);
    }

    private static List<Slot> slots(int program) {
        return SLOTS.computeIfAbsent(program, key -> {
            List<Slot> list = new ArrayList<>();
            int count = glGetProgrami(key, GL_ACTIVE_UNIFORMS);

            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer size = stack.mallocInt(1);
                IntBuffer type = stack.mallocInt(1);

                for (int i = 0; i < count; i++) {
                    String name = glGetActiveUniform(key, i, size, type);
                    int target = target(type.get(0));

                    if (target == 0) {
                        continue;
                    }

                    String base = name.endsWith("[0]") ? name.substring(0, name.length() - 3) : name;

                    for (int k = 0; k < Math.max(size.get(0), 1); k++) {
                        String element = size.get(0) > 1 ? base + "[" + k + "]" : name;
                        int location = glGetUniformLocation(key, element);

                        if (location >= 0) {
                            list.add(new Slot(element, location, type.get(0)));
                        }
                    }
                }
            }
            return list;
        });
    }

    static int target(int type) {
        return switch (type) {
            case GL_SAMPLER_2D, GL_SAMPLER_2D_SHADOW, GL_INT_SAMPLER_2D, GL_UNSIGNED_INT_SAMPLER_2D -> GL_TEXTURE_2D;
            case GL_SAMPLER_2D_ARRAY, GL_SAMPLER_2D_ARRAY_SHADOW, GL_INT_SAMPLER_2D_ARRAY, GL_UNSIGNED_INT_SAMPLER_2D_ARRAY ->
                    GL_TEXTURE_2D_ARRAY;
            case GL_SAMPLER_3D, GL_INT_SAMPLER_3D, GL_UNSIGNED_INT_SAMPLER_3D -> GL_TEXTURE_3D;
            case GL_SAMPLER_CUBE, GL_SAMPLER_CUBE_SHADOW -> GL_TEXTURE_CUBE_MAP;
            case GL_SAMPLER_BUFFER, GL_INT_SAMPLER_BUFFER, GL_UNSIGNED_INT_SAMPLER_BUFFER -> GL_TEXTURE_BUFFER;
            case GL_SAMPLER_2D_MULTISAMPLE -> GL_TEXTURE_2D_MULTISAMPLE;
            default -> 0;
        };
    }

    private static int binding(int target) {
        return switch (target) {
            case GL_TEXTURE_2D -> GL_TEXTURE_BINDING_2D;
            case GL_TEXTURE_2D_ARRAY -> GL_TEXTURE_BINDING_2D_ARRAY;
            case GL_TEXTURE_3D -> GL_TEXTURE_BINDING_3D;
            case GL_TEXTURE_CUBE_MAP -> GL_TEXTURE_BINDING_CUBE_MAP;
            case GL_TEXTURE_BUFFER -> GL_TEXTURE_BINDING_BUFFER;
            default -> GL_TEXTURE_BINDING_2D_MULTISAMPLE;
        };
    }

    private static boolean shadow(int type) {
        return type == GL_SAMPLER_2D_SHADOW || type == GL_SAMPLER_2D_ARRAY_SHADOW || type == GL_SAMPLER_CUBE_SHADOW;
    }

    private static boolean depth(int format) {
        return format == GL_DEPTH_COMPONENT || format == GL_DEPTH_COMPONENT16 || format == GL_DEPTH_COMPONENT24
                || format == GL_DEPTH_COMPONENT32 || format == GL_DEPTH_COMPONENT32F || format == GL_DEPTH24_STENCIL8
                || format == GL_DEPTH32F_STENCIL8;
    }

    private static String textures(int program) {
        int active = glGetInteger(GL_ACTIVE_TEXTURE);

        try {
            for (Slot slot : slots(program)) {
                int unit = glGetUniformi(program, slot.location);
                int target = target(slot.type);
                glActiveTexture(GL_TEXTURE0 + unit);
                int texture = glGetInteger(binding(target));

                if (texture == 0) {
                    if (shadow(slot.type)) {
                        return slot.name + " (Einheit " + unit + ") hat keine Schattentextur";
                    }
                    continue;
                }
                if (target == GL_TEXTURE_BUFFER || target == GL_TEXTURE_2D_MULTISAMPLE) {
                    continue;
                }

                int bindingTarget = target == GL_TEXTURE_CUBE_MAP ? GL_TEXTURE_CUBE_MAP_POSITIVE_X : target;
                int format = glGetTexLevelParameteri(bindingTarget, 0, GL_TEXTURE_INTERNAL_FORMAT);
                int sampler = glGetInteger(GL_SAMPLER_BINDING);
                int compare = sampler != 0 ? glGetSamplerParameteri(sampler, GL_TEXTURE_COMPARE_MODE)
                        : glGetTexParameteri(target, GL_TEXTURE_COMPARE_MODE);

                if (shadow(slot.type) && (!depth(format) || compare != GL_COMPARE_REF_TO_TEXTURE)) {
                    return slot.name + " (Einheit " + unit + ") ist ein Schattenleser, Textur " + texture
                            + (depth(format) ? " ohne Vergleich" : " ist keine Tiefentextur");
                }
                if (!shadow(slot.type) && depth(format) && compare != GL_NONE) {
                    return slot.name + " (Einheit " + unit + ") liest Tiefentextur " + texture + " mit eingeschaltetem Vergleich";
                }
            }
        } finally {
            glActiveTexture(active);
        }
        return null;
    }

    public static void after(String where) {
        if (!on) {
            return;
        }

        int error = glGetError();

        while (error != GL_NO_ERROR) {
            report("OpenGL-Fehler in " + where + " (" + Shader.nameOf(glGetInteger(GL_CURRENT_PROGRAM)) + "): "
                    + GlError.name(error));
            error = glGetError();
        }
    }

    private static void report(String text) {
        if (found.size() < 200 && found.add(text)) {
            System.err.println("Pruefung: " + text);
        }
    }
}
