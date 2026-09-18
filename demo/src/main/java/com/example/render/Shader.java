package com.example.render;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL33.*;

public class Shader {
    private static final String FOLDER = "/com/example/render/shaders/";

    public int load(String name) {
        return load(name, name);
    }

    public int load(String vertexName, String fragmentName) {
        int vertex = compile(read(vertexName + ".vert"), GL_VERTEX_SHADER, vertexName);
        int fragment = compile(read(fragmentName + ".frag"), GL_FRAGMENT_SHADER, fragmentName);

        int program = glCreateProgram();
        glAttachShader(program, vertex);
        glAttachShader(program, fragment);
        glLinkProgram(program);

        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
            throw new RuntimeException("Shader " + fragmentName + " nicht gelinkt:\n"
                    + glGetProgramInfoLog(program));
        }

        glDeleteShader(vertex);
        glDeleteShader(fragment);

        return program;
    }

    public void use(int program) {
        glUseProgram(program);
    }

    public void destroy(int program) {
        glDeleteProgram(program);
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
