package com.example.engine.ui;

import java.nio.FloatBuffer;

import org.lwjgl.BufferUtils;

import com.example.engine.render.Shader;

import static org.lwjgl.opengl.GL33.*;

public class Text {
    private static final int ATLAS_SIZE = 34;
    private static final int MAX_QUADS = 8192;
    private static final int FLOATS_PER_VERTEX = 8;
    private static final int FLOATS_PER_QUAD = FLOATS_PER_VERTEX * 6;

    private final FontAtlas font = new FontAtlas();
    private final FloatBuffer vertices = BufferUtils.createFloatBuffer(MAX_QUADS * FLOATS_PER_QUAD);

    private int program;
    private int vao;
    private int vbo;
    private int quads;

    private int screenWidth = 1;
    private int screenHeight = 1;

    public void init(Shader shader) {
        program = shader.load("text");
        font.create(ATLAS_SIZE);

        vao = glGenVertexArrays();
        vbo = glGenBuffers();

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, (long) MAX_QUADS * FLOATS_PER_QUAD * Float.BYTES, GL_DYNAMIC_DRAW);

        int stride = FLOATS_PER_VERTEX * Float.BYTES;

        glVertexAttribPointer(0, 2, GL_FLOAT, false, stride, 0L);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, stride, 2L * Float.BYTES);
        glVertexAttribPointer(2, 4, GL_FLOAT, false, stride, 4L * Float.BYTES);

        for (int i = 0; i < 3; i++) {
            glEnableVertexAttribArray(i);
        }

        glBindVertexArray(0);
    }

    public void begin(int screenWidth, int screenHeight) {
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;

        vertices.clear();
        quads = 0;
    }

    public void end() {
        if (quads == 0) {
            return;
        }

        vertices.flip();

        glUseProgram(program);
        glUniform2f(glGetUniformLocation(program, "uScreenSize"), screenWidth, screenHeight);

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, font.texture());
        glUniform1i(glGetUniformLocation(program, "uAtlas"), 0);

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_CULL_FACE);

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferSubData(GL_ARRAY_BUFFER, 0L, vertices);
        glDrawArrays(GL_TRIANGLES, 0, quads * 6);
        glBindVertexArray(0);

        glEnable(GL_CULL_FACE);
        glEnable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
    }

    public void rect(float x, float y, float w, float h, float[] color) {
        quad(x, y, w, h, font.solidLeft(), font.solidRight(), 0.35f, 0.65f, color);
    }

    public void outline(float x, float y, float w, float h, float[] color, float thickness) {
        rect(x, y, w, thickness, color);
        rect(x, y + h - thickness, w, thickness, color);
        rect(x, y, thickness, h, color);
        rect(x + w - thickness, y, thickness, h, color);
    }

    public void draw(String text, float x, float y, float scale, float[] color) {
        float cursor = x;

        for (int i = 0; i < text.length(); i++) {
            int index = font.index(text.charAt(i));
            float step = font.advance(text.charAt(i)) * scale;

            if (index >= 0) {
                quad(cursor, y, step, height(scale), font.left(index), font.right(index), 0.0f, 1.0f, color);
            }

            cursor += step;
        }
    }

    public float width(String text, float scale) {
        return font.width(text) * scale;
    }

    public float height(float scale) {
        return font.lineHeight() * scale;
    }

    public void destroy() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);

        font.destroy();
        glDeleteProgram(program);
    }

    private void quad(float x, float y, float w, float h,
                      float u0, float u1, float v0, float v1, float[] color) {
        if (quads >= MAX_QUADS) {
            return;
        }

        vertex(x, y, u0, v0, color);
        vertex(x, y + h, u0, v1, color);
        vertex(x + w, y + h, u1, v1, color);

        vertex(x, y, u0, v0, color);
        vertex(x + w, y + h, u1, v1, color);
        vertex(x + w, y, u1, v0, color);

        quads++;
    }

    private void vertex(float x, float y, float u, float v, float[] color) {
        vertices.put(x).put(y).put(u).put(v).put(color[0]).put(color[1]).put(color[2]).put(color[3]);
    }
}
