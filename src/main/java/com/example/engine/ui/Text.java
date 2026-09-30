package com.example.engine.ui;

import java.nio.FloatBuffer;

import org.lwjgl.BufferUtils;

import com.example.engine.render.Shader;

import static org.lwjgl.opengl.GL33.*;

public class Text {
    private static final int ATLAS_SIZE = 34;
    private static final int LARGE_SIZE = 84;
    private static final float LARGE_FROM = 1.05f;
    private static final int TINY_SIZE = 20;
    private static final float TINY_BELOW = 0.62f;
    private static final int MAX_QUADS = 16384;
    private static final int FLOATS_PER_VERTEX = 8;
    private static final int FLOATS_PER_QUAD = FLOATS_PER_VERTEX * 6;

    private final FontAtlas font = new FontAtlas();
    private final ImageAtlas pictures = new ImageAtlas();
    private float zoom = 1.0f;
    private float zoomX;
    private float zoomY;
    private final FloatBuffer vertices = BufferUtils.createFloatBuffer(MAX_QUADS * FLOATS_PER_QUAD);

    private int program;
    private int vao;
    private int vbo;
    private int quads;

    private int screenWidth = 1;
    private int screenHeight = 1;
    private float offsetX;
    private float offsetY;
    private final float[] clips = new float[16 * 4];
    private int clipDepth;
    private int clipBase;
    private int clipStash;
    private boolean measuring;
    private float density = 1.0f;
    private int frame;
    private int images;

    public static Text measuring() {
        Text text = new Text();
        text.font.measure(ATLAS_SIZE, LARGE_SIZE, TINY_SIZE);
        text.measuring = true;
        return text;
    }

    public void init(Shader shader) {
        program = shader.load("text");
        font.create(ATLAS_SIZE, LARGE_SIZE, TINY_SIZE);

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
        frame++;
        offsetX = 0.0f;
        offsetY = 0.0f;
        clipDepth = 0;
        clipBase = 0;
        zoom = 1.0f;
        zoomX = 0.0f;
        zoomY = 0.0f;
    }

    public void zoom(float factor, float originX, float originY) {
        zoom = Math.max(factor, 0.01f);
        zoomX = originX;
        zoomY = originY;
    }

    public float zoom() {
        return zoom;
    }

    public void picture(String path, float x, float y, float w, float h, float[] color) {
        float[] region = measuring ? null : pictures.region(path);

        if (region == null) {
            rect(x, y, w, h, new float[] { 0.5f, 0.5f, 0.55f, 0.35f * color[3] });
            return;
        }
        quad(x, y, w, h, region[0] + 4.0f, region[2] + 4.0f, region[1], region[3], color);
    }

    public float[] pictureSize(String path) {
        float[] region = measuring ? null : pictures.region(path);
        return region == null ? null : new float[] { region[4], region[5] };
    }

    public void images(int texture) {
        images = texture;
    }

    public void image(float x, float y, float w, float h, float u0, float v0, float u1, float v1, float[] color) {
        if (images != 0) {
            quad(x, y, w, h, u0 + 2.0f, u1 + 2.0f, v0, v1, color);
        }
    }

    public int frame() {
        return frame;
    }

    public int quads() {
        return quads;
    }

    public void offset(float x, float y) {
        offsetX = x;
        offsetY = y;
    }

    public float offsetX() {
        return offsetX;
    }

    public float offsetY() {
        return offsetY;
    }

    public void clip(float x, float y, float w, float h) {
        float x0 = x + offsetX;
        float y0 = y + offsetY;
        float x1 = x0 + w;
        float y1 = y0 + h;

        if (clipDepth > clipBase) {
            int o = (clipDepth - 1) * 4;
            x0 = Math.max(x0, clips[o]);
            y0 = Math.max(y0, clips[o + 1]);
            x1 = Math.min(x1, clips[o + 2]);
            y1 = Math.min(y1, clips[o + 3]);
        }

        if (clipDepth < clips.length / 4) {
            int o = clipDepth * 4;
            clips[o] = x0;
            clips[o + 1] = y0;
            clips[o + 2] = Math.max(x0, x1);
            clips[o + 3] = Math.max(y0, y1);
            clipDepth++;
        }
    }

    public void unclip() {
        clipDepth = Math.max(clipDepth - 1, clipBase);
    }

    public int clipped() {
        return clipDepth;
    }

    public void noClip(boolean off) {
        if (off) {
            clipStash = clipBase;
            clipBase = clipDepth;
        } else {
            clipBase = clipStash;
        }
    }

    public void end() {
        if (quads == 0 || measuring) {
            return;
        }

        vertices.flip();

        glUseProgram(program);
        glUniform2f(glGetUniformLocation(program, "uScreenSize"), screenWidth, screenHeight);

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, font.texture());
        glUniform1i(glGetUniformLocation(program, "uAtlas"), 0);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, images != 0 ? images : font.texture());
        glUniform1i(glGetUniformLocation(program, "uImages"), 1);
        glActiveTexture(GL_TEXTURE2);
        glBindTexture(GL_TEXTURE_2D, pictures.texture() != 0 ? pictures.texture() : font.texture());
        glUniform1i(glGetUniformLocation(program, "uPictures"), 2);
        glActiveTexture(GL_TEXTURE0);

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_CULL_FACE);

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferSubData(GL_ARRAY_BUFFER, 0L, vertices);
        com.example.engine.render.GlCheck.draw("Oberflaeche");
        glDrawArrays(GL_TRIANGLES, 0, quads * 6);
        com.example.engine.render.GlCheck.after("Oberflaeche");
        glBindVertexArray(0);

        glEnable(GL_CULL_FACE);
        glEnable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
    }

    public void rect(float x, float y, float w, float h, float[] color) {
        quad(x, y, w, h, font.solidLeft(), font.solidRight(), font.solidTop(), font.solidBottom(), color);
    }

    public void line(float x1, float y1, float x2, float y2, float thickness, float[] color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);

        if (length < 1e-4f || quads >= MAX_QUADS) {
            return;
        }
        if (measuring) {
            quads++;
            return;
        }

        float ax = x1 + offsetX;
        float ay = y1 + offsetY;
        float bx = x2 + offsetX;
        float by = y2 + offsetY;

        if (clipDepth > clipBase) {
            int o = (clipDepth - 1) * 4;
            float t0 = 0.0f;
            float t1 = 1.0f;
            float[] p = { -dx, dx, -dy, dy };
            float[] q = { ax - clips[o], clips[o + 2] - ax, ay - clips[o + 1], clips[o + 3] - ay };

            for (int i = 0; i < 4; i++) {
                if (p[i] == 0.0f) {
                    if (q[i] < 0.0f) {
                        return;
                    }
                } else {
                    float r = q[i] / p[i];

                    if (p[i] < 0.0f) {
                        t0 = Math.max(t0, r);
                    } else {
                        t1 = Math.min(t1, r);
                    }
                }
            }
            if (t0 > t1) {
                return;
            }

            float sx = ax;
            float sy = ay;
            ax = sx + dx * t0;
            ay = sy + dy * t0;
            bx = sx + dx * t1;
            by = sy + dy * t1;
        }

        float nx = -dy / length * thickness * 0.5f;
        float ny = dx / length * thickness * 0.5f;
        float u = (font.solidLeft() + font.solidRight()) * 0.5f;
        float v = (font.solidTop() + font.solidBottom()) * 0.5f;

        vertex(ax + nx, ay + ny, u, v, color);
        vertex(ax - nx, ay - ny, u, v, color);
        vertex(bx - nx, by - ny, u, v, color);

        vertex(ax + nx, ay + ny, u, v, color);
        vertex(bx - nx, by - ny, u, v, color);
        vertex(bx + nx, by + ny, u, v, color);
        quads++;
    }

    public void outline(float x, float y, float w, float h, float[] color, float thickness) {
        rect(x, y, w, thickness, color);
        rect(x, y + h - thickness, w, thickness, color);
        rect(x, y, thickness, h, color);
        rect(x + w - thickness, y, thickness, h, color);
    }

    public void draw(String text, float x, float y, float scale, float[] color) {
        float cursor = x;

        int face = face(scale);
        float real = real(face, scale);
        float tall = font.lineHeight(face) * real;

        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            int index = font.index(character);
            float step = font.advance(face, character) * real;

            if (index > 0) {
                quad(cursor, y, step, tall, font.left(face, index), font.right(face, index),
                        font.top(face, index), font.bottom(face, index), color);
            }

            cursor += step;
        }
    }

    public float width(String text, float scale) {
        int face = face(scale);
        return font.width(face, text) * real(face, scale);
    }

    public float height(float scale) {
        int face = face(scale);
        return font.lineHeight(face) * real(face, scale);
    }

    public void density(float pixelsPerUnit) {
        density = Math.max(pixelsPerUnit, 0.1f);
    }

    private int face(float scale) {
        float pixels = scale * density * zoom;

        if (pixels >= LARGE_FROM) {
            return FontAtlas.LARGE;
        }
        return pixels < TINY_BELOW ? FontAtlas.TINY : FontAtlas.SMALL;
    }

    private float real(int face, float scale) {
        if (face == FontAtlas.LARGE) {
            return scale * ATLAS_SIZE / LARGE_SIZE;
        }
        return face == FontAtlas.TINY ? scale * ATLAS_SIZE / TINY_SIZE : scale;
    }

    public String fit(String text, float room, float scale) {
        if (width(text, scale) <= room) {
            return text;
        }

        String dots = "…";
        int length = text.length();

        while (length > 0 && width(text.substring(0, length), scale) + width(dots, scale) > room) {
            length--;
        }
        return text.substring(0, length) + dots;
    }

    public void destroy() {
        if (measuring) {
            return;
        }
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);

        font.destroy();
        pictures.destroy();
        glDeleteProgram(program);
    }

    private void quad(float x, float y, float w, float h,
                      float u0, float u1, float v0, float v1, float[] color) {
        if (quads >= MAX_QUADS || w <= 0.0f || h <= 0.0f) {
            return;
        }

        x += offsetX;
        y += offsetY;

        if (clipDepth > clipBase) {
            int o = (clipDepth - 1) * 4;
            float x0 = Math.max(x, clips[o]);
            float y0 = Math.max(y, clips[o + 1]);
            float x1 = Math.min(x + w, clips[o + 2]);
            float y1 = Math.min(y + h, clips[o + 3]);

            if (x1 <= x0 || y1 <= y0) {
                return;
            }

            float du = (u1 - u0) / w;
            float dv = (v1 - v0) / h;
            float nu0 = u0 + (x0 - x) * du;
            float nu1 = u0 + (x1 - x) * du;
            float nv0 = v0 + (y0 - y) * dv;
            float nv1 = v0 + (y1 - y) * dv;

            x = x0;
            y = y0;
            w = x1 - x0;
            h = y1 - y0;
            u0 = nu0;
            u1 = nu1;
            v0 = nv0;
            v1 = nv1;
        }

        if (measuring) {
            quads++;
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
        vertices.put(zoomX + x * zoom).put(zoomY + y * zoom).put(u).put(v).put(color[0]).put(color[1]).put(color[2]).put(color[3]);
    }
}
