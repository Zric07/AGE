package com.example.engine.render;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL33.*;

public class Shader {
    private static final String FOLDER = "/shaders/";

    private ShaderCache cache;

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
            return named(known, vertexName + "/" + fragmentName);
        }

        int vertex = compile(vertexSource, GL_VERTEX_SHADER, vertexName);
        int fragment = compile(fragmentSource, GL_FRAGMENT_SHADER, fragmentName);

        int program = glCreateProgram();
        glAttachShader(program, vertex);
        glAttachShader(program, fragment);
        link(program, fragmentName, key);
        glDeleteShader(vertex);
        glDeleteShader(fragment);
        return named(program, vertexName + "/" + fragmentName);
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
            return named(known, name);
        }

        int vertex = compile(source, GL_VERTEX_SHADER, name);
        int program = glCreateProgram();
        glAttachShader(program, vertex);
        glTransformFeedbackVaryings(program, varyings, GL_INTERLEAVED_ATTRIBS);
        link(program, name, key);
        glDeleteShader(vertex);
        return named(program, name);
    }

    public int compute(String name) {
        String source = read(name + ".comp");
        String key = cache == null ? null : cache.key(source, "compute");
        int known = key == null ? 0 : cache.load(key);

        if (known != 0) {
            return named(known, name);
        }

        int program = Modern.compute(source, name, key != null);

        if (key != null) {
            cache.save(key, program);
        }
        return named(program, name);
    }

    static String define(String source, String... defines) {
        if (defines.length == 0) {
            return source;
        }

        int end = source.indexOf('\n') + 1;
        StringBuilder text = new StringBuilder(source.substring(0, end));

        for (String name : defines) {
            text.append("#define ").append(name).append('\n');
        }
        return text.append(source.substring(end)).toString();
    }

    private String read(String file) {
        try (InputStream in = Shader.class.getResourceAsStream(FOLDER + file)) {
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
