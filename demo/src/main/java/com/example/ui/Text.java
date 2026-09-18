package com.example.ui;

import java.nio.FloatBuffer;

import org.lwjgl.BufferUtils;

import com.example.render.Shader;

import static org.lwjgl.opengl.GL33.*;

public class Text {
    public static final int ATLAS_SIZE = 34;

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

    public FontAtlas font() {
        return font;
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

    public void rect(float x, float y, float w, float h, float r, float g, float b, float a) {
        quad(x, y, w, h, font.solidLeft(), font.solidRight(), 0.35f, 0.65f, r, g, b, a);
    }

    public void draw(String text, float x, float y, float scale,
                     float r, float g, float b, float a) {
        float cursor = x;

        for (int i = 0; i < text.length(); i++) {
            int index = font.index(text.charAt(i));
            float step = font.advance(text.charAt(i)) * scale;

            if (index >= 0) {
                quad(cursor, y, step, font.lineHeight() * scale,
                        font.left(index), font.right(index), 0.0f, 1.0f, r, g, b, a);
            }

            cursor += step;
        }
    }

    public void drawCentred(String text, float x, float width, float y, float scale,
                            float r, float g, float b, float a) {
        draw(text, x + (width - width(text, scale)) * 0.5f, y, scale, r, g, b, a);
    }

    public float width(String text, float scale) {
        return font.width(text) * scale;
    }

    public float height(float scale) {
        return font.lineHeight() * scale;
    }

    public int fits(String text, float scale, float room) {
        float used = 0.0f;

        for (int i = 0; i < text.length(); i++) {
            used += font.advance(text.charAt(i)) * scale;

            if (used > room) {
                return i;
            }
        }

        return text.length();
    }

    public void destroy() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);

        font.destroy();
        glDeleteProgram(program);
    }

    private void quad(float x, float y, float w, float h,
                      float u0, float u1, float v0, float v1,
                      float r, float g, float b, float a) {
        if (quads >= MAX_QUADS) {
            return;
        }

        vertex(x, y, u0, v0, r, g, b, a);
        vertex(x, y + h, u0, v1, r, g, b, a);
        vertex(x + w, y + h, u1, v1, r, g, b, a);

        vertex(x, y, u0, v0, r, g, b, a);
        vertex(x + w, y + h, u1, v1, r, g, b, a);
        vertex(x + w, y, u1, v0, r, g, b, a);

        quads++;
    }

    private void vertex(float x, float y, float u, float v,
                        float r, float g, float b, float a) {
        vertices.put(x).put(y).put(u).put(v).put(r).put(g).put(b).put(a);
    }
}
