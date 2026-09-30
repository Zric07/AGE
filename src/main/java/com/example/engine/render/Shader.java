package com.example.engine.render;

import java.io.IOException;
import java.io.InputStream;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryStack;

import com.example.engine.assets.Resources;

import static org.lwjgl.opengl.GL33.*;

public class Shader {
    private static final String FOLDER = "/shaders/";
    public static final String MODERN = "GL430";

    private static final int VERTEX = 0;
    private static final int FEEDBACK = 1;
    private static final int COMPUTE = 2;

    private static final Map<Integer, String> NAMES = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Integer, Recipe> recipes = new LinkedHashMap<>();
    private ShaderCache cache;

    private static final class Recipe {
        final int kind;
        final String vertex;
        final String fragment;
        final String[] defines;
        final String[] varyings;

        Recipe(int kind, String vertex, String fragment, String[] defines, String[] varyings) {
            this.kind = kind;
            this.vertex = vertex;
            this.fragment = fragment;
            this.defines = defines;
            this.varyings = varyings;
        }

        boolean uses(String file) {
            return switch (kind) {
                case VERTEX -> file.equals(vertex + ".vert") || file.equals(fragment + ".frag");
                case FEEDBACK -> file.equals(vertex + ".vert");
                default -> file.equals(vertex + ".comp");
            };
        }
    }

    void cache(ShaderCache cache) {
        this.cache = cache;
    }

    ShaderCache cache() {
        return cache;
    }

    public int load(String name) {
        return load(name, name);
    }

    public int load(String vertexName, String fragmentName, String... defines) {
        String vertexSource = define(read(vertexName + ".vert"), defines);
        String fragmentSource = define(read(fragmentName + ".frag"), defines);
        String key = cache == null ? null : cache.key(vertexSource, fragmentSource);
        int known = key == null ? 0 : cache.load(key);

        if (known != 0) {
            return remember(named(known, vertexName + "/" + fragmentName), VERTEX, vertexName, fragmentName, defines, null);
        }

        int vertex = compile(vertexSource, GL_VERTEX_SHADER, vertexName);
        int fragment = compile(fragmentSource, GL_FRAGMENT_SHADER, fragmentName);

        int program = glCreateProgram();
        glAttachShader(program, vertex);
        glAttachShader(program, fragment);
        link(program, fragmentName, key);
        glDeleteShader(vertex);
        glDeleteShader(fragment);
        return remember(named(program, vertexName + "/" + fragmentName), VERTEX, vertexName, fragmentName, defines, null);
    }

    private void link(int program, String name, String key) {
        if (key != null) {
            ShaderCache.prepare(program);
        }

        glLinkProgram(program);

        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
            throw new RuntimeException("Shader " + name + " nicht gelinkt:\n" + glGetProgramInfoLog(program));
        }
        if (key != null) {
            cache.save(key, program);
        }
    }

    private static int named(int program, String name) {
        Modern.label(Modern.PROGRAM, program, name);
        return program;
    }

    public int feedback(String name, String... varyings) {
        String source = read(name + ".vert");
        String key = cache == null ? null : cache.key(source, String.join(",", varyings));
        int known = key == null ? 0 : cache.load(key);

        if (known != 0) {
            return remember(named(known, name), FEEDBACK, name, null, new String[0], varyings);
        }

        int vertex = compile(source, GL_VERTEX_SHADER, name);
        int program = glCreateProgram();
        glAttachShader(program, vertex);
        glTransformFeedbackVaryings(program, varyings, GL_INTERLEAVED_ATTRIBS);
        link(program, name, key);
        glDeleteShader(vertex);
        return remember(named(program, name), FEEDBACK, name, null, new String[0], varyings);
    }

    public int compute(String name) {
        String source = read(name + ".comp");
        String key = cache == null ? null : cache.key(source, "compute");
        int known = key == null ? 0 : cache.load(key);

        if (known != 0) {
            return remember(named(known, name), COMPUTE, name, null, new String[0], null);
        }

        int program = Modern.compute(source, name, key != null);

        if (key != null) {
            cache.save(key, program);
        }
        return remember(named(program, name), COMPUTE, name, null, new String[0], null);
    }

    static String nameOf(int program) {
        return NAMES.getOrDefault(program, "Programm " + program);
    }

    private int remember(int program, int kind, String vertex, String fragment, String[] defines, String[] varyings) {
        recipes.put(program, new Recipe(kind, vertex, fragment, defines, varyings));
        NAMES.put(program, (fragment != null && !fragment.equals(vertex) ? vertex + "/" + fragment : vertex)
                + (defines.length > 0 ? " [" + String.join(",", defines) + "]" : ""));
        return program;
    }

    public int reload(String file) {
        int done = 0;

        for (Map.Entry<Integer, Recipe> entry : recipes.entrySet()) {
            if (entry.getValue().uses(file)) {
                try {
                    relink(entry.getKey(), entry.getValue());
                    done++;
                } catch (RuntimeException failure) {
                    System.err.println("Shader bleibt beim alten Stand: " + failure.getMessage());
                }
            }
        }
        return done;
    }

    private void relink(int program, Recipe recipe) {
        int[] fresh = stages(recipe);

        try {
            int test = glCreateProgram();

            try {
                build(test, fresh, recipe);

                if (glGetProgrami(test, GL_LINK_STATUS) == GL_FALSE) {
                    throw new RuntimeException(recipe.vertex + " nicht gelinkt:\n" + glGetProgramInfoLog(test));
                }
            } finally {
                glDeleteProgram(test);
            }

            List<Kept> kept = keep(program);
            int[] attached = new int[8];
            int[] count = new int[1];
            glGetAttachedShaders(program, count, attached);

            for (int i = 0; i < count[0]; i++) {
                glDetachShader(program, attached[i]);
            }

            build(program, fresh, recipe);
            restore(program, kept);
        } finally {
            for (int stage : fresh) {
                glDeleteShader(stage);
            }
        }
    }

    private int[] stages(Recipe recipe) {
        if (recipe.kind == COMPUTE) {
            return new int[] { compile(read(recipe.vertex + ".comp"), GL43C.GL_COMPUTE_SHADER, recipe.vertex) };
        }

        int vertex = compile(define(read(recipe.vertex + ".vert"), recipe.defines), GL_VERTEX_SHADER, recipe.vertex);

        if (recipe.kind == FEEDBACK) {
            return new int[] { vertex };
        }

        try {
            return new int[] { vertex, compile(define(read(recipe.fragment + ".frag"), recipe.defines),
                    GL_FRAGMENT_SHADER, recipe.fragment) };
        } catch (RuntimeException failure) {
            glDeleteShader(vertex);
            throw failure;
        }
    }

    private static void build(int program, int[] stages, Recipe recipe) {
        for (int stage : stages) {
            glAttachShader(program, stage);
        }
        if (recipe.varyings != null) {
            glTransformFeedbackVaryings(program, recipe.varyings, GL_INTERLEAVED_ATTRIBS);
        }
        glLinkProgram(program);

        for (int stage : stages) {
            glDetachShader(program, stage);
        }
    }

    private static final class Kept {
        final String name;
        final int components;
        final float[] value = new float[4];

        Kept(String name, int components) {
            this.name = name;
            this.components = components;
        }
    }

    private static List<Kept> keep(int program) {
        List<Kept> kept = new ArrayList<>();
        int count = glGetProgrami(program, GL_ACTIVE_UNIFORMS);

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer size = stack.mallocInt(1);
            IntBuffer type = stack.mallocInt(1);

            for (int i = 0; i < count; i++) {
                String name = glGetActiveUniform(program, i, size, type);
                int location = glGetUniformLocation(program, name);
                int components = components(type.get(0));

                if (location < 0 || components == 0) {
                    continue;
                }

                Kept one = new Kept(name, components);

                if (components < 0) {
                    one.value[0] = glGetUniformi(program, location);
                } else {
                    glGetUniformfv(program, location, one.value);
                }
                kept.add(one);
            }
        }
        return kept;
    }

    private static void restore(int program, List<Kept> kept) {
        int previous = glGetInteger(GL_CURRENT_PROGRAM);
        glUseProgram(program);

        for (Kept one : kept) {
            int location = glGetUniformLocation(program, one.name);
            float[] v = one.value;

            if (location < 0) {
                continue;
            }

            switch (one.components) {
                case -1 -> glUniform1i(location, (int) v[0]);
                case 1 -> glUniform1f(location, v[0]);
                case 2 -> glUniform2f(location, v[0], v[1]);
                case 3 -> glUniform3f(location, v[0], v[1], v[2]);
                default -> glUniform4f(location, v[0], v[1], v[2], v[3]);
            }
        }
        glUseProgram(previous);
    }

    private static int components(int type) {
        return switch (type) {
            case GL_FLOAT -> 1;
            case GL_FLOAT_VEC2 -> 2;
            case GL_FLOAT_VEC3 -> 3;
            case GL_FLOAT_VEC4 -> 4;
            case GL_INT, GL_BOOL, GL_SAMPLER_2D, GL_SAMPLER_3D, GL_SAMPLER_CUBE, GL_SAMPLER_2D_SHADOW,
                    GL_SAMPLER_2D_ARRAY, GL_SAMPLER_2D_ARRAY_SHADOW, GL_SAMPLER_2D_MULTISAMPLE, GL_SAMPLER_BUFFER,
                    GL_INT_SAMPLER_2D, GL_UNSIGNED_INT_SAMPLER_2D, GL_SAMPLER_CUBE_SHADOW -> -1;
            default -> 0;
        };
    }

    public List<String> samplerConflicts() {
        List<String> found = new ArrayList<>();

        for (Map.Entry<Integer, Recipe> entry : recipes.entrySet()) {
            String problem = samplerConflict(entry.getKey());

            if (problem != null) {
                Recipe recipe = entry.getValue();
                found.add((recipe.fragment != null ? recipe.vertex + "/" + recipe.fragment : recipe.vertex)
                        + (recipe.defines.length > 0 ? " " + String.join(",", recipe.defines) : "") + ": " + problem);
            }
        }
        return found;
    }

    static String samplerConflict(int program) {
        if (!glIsProgram(program)) {
            return null;
        }

        int count = glGetProgrami(program, GL_ACTIVE_UNIFORMS);
        Map<Integer, Integer> kinds = new LinkedHashMap<>();
        Map<Integer, String> names = new LinkedHashMap<>();

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer size = stack.mallocInt(1);
            IntBuffer type = stack.mallocInt(1);

            for (int i = 0; i < count; i++) {
                String name = glGetActiveUniform(program, i, size, type);
                int kind = type.get(0);

                if (!sampler(kind)) {
                    continue;
                }

                String base = name.endsWith("[0]") ? name.substring(0, name.length() - 3) : name;

                for (int k = 0; k < Math.max(size.get(0), 1); k++) {
                    String element = size.get(0) > 1 ? base + "[" + k + "]" : name;
                    int location = glGetUniformLocation(program, element);

                    if (location < 0) {
                        continue;
                    }

                    int unit = glGetUniformi(program, location);
                    Integer before = kinds.putIfAbsent(unit, kind);

                    if (before == null) {
                        names.put(unit, element);
                    } else if (before != kind) {
                        return "Einheit " + unit + " ist " + names.get(unit) + " und " + element;
                    }
                }
            }
        }
        return null;
    }

    private static boolean sampler(int type) {
        return switch (type) {
            case GL_SAMPLER_1D, GL_SAMPLER_2D, GL_SAMPLER_3D, GL_SAMPLER_CUBE, GL_SAMPLER_2D_SHADOW, GL_SAMPLER_2D_ARRAY,
                    GL_SAMPLER_2D_ARRAY_SHADOW, GL_SAMPLER_2D_MULTISAMPLE, GL_SAMPLER_BUFFER, GL_INT_SAMPLER_2D,
                    GL_UNSIGNED_INT_SAMPLER_2D, GL_SAMPLER_CUBE_SHADOW, GL_INT_SAMPLER_BUFFER, GL_UNSIGNED_INT_SAMPLER_BUFFER,
                    GL_INT_SAMPLER_3D, GL_UNSIGNED_INT_SAMPLER_3D, GL_SAMPLER_2D_RECT, GL_INT_SAMPLER_2D_ARRAY,
                    GL_UNSIGNED_INT_SAMPLER_2D_ARRAY -> true;
            default -> false;
        };
    }

    public static String[] names(String prefix, int count) {
        String[] names = new String[count];

        for (int i = 0; i < count; i++) {
            names[i] = prefix + i + "]";
        }
        return names;
    }

    static String define(String source, String... defines) {
        if (defines.length == 0) {
            return source;
        }

        int end = source.indexOf('\n') + 1;
        StringBuilder text = new StringBuilder();
        boolean modern = false;

        for (String name : defines) {
            modern |= name.equals(MODERN);
        }

        text.append(modern ? "#version 430 core\n" : source.substring(0, end));

        for (String name : defines) {
            if (!name.equals(MODERN)) {
                text.append("#define ").append(name).append('\n');
            }
        }
        return text.append(source.substring(end)).toString();
    }

    private String read(String file) {
        try (InputStream in = Resources.open(FOLDER + file)) {
            if (in == null) {
                throw new RuntimeException("Shader nicht gefunden: " + FOLDER + file);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Shader nicht lesbar: " + FOLDER + file, e);
        }
    }

    private int compile(String source, int type, String name) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);

        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            throw new RuntimeException("Shader " + name + " nicht uebersetzt:\n"
                    + glGetShaderInfoLog(shader));
        }

        return shader;
    }
}
