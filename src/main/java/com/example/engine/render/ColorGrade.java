package com.example.engine.render;

import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;

import static org.lwjgl.opengl.GL33.*;

public final class ColorGrade {
    public static final int SIZE = 32;

    private int texture;
    private String key = "";

    public static float[] grade(float r, float g, float b, float saturation, float contrast, float warmth, float tint,
                                Bitmap lut) {
        if (lut != null) {
            float[] looked = lookup(lut, r, g, b);
            r = looked[0];
            g = looked[1];
            b = looked[2];
        }

        r *= 1.0f + warmth * 0.12f;
        b *= 1.0f - warmth * 0.12f;
        g *= 1.0f + tint * 0.08f;

        float grey = 0.2126f * r + 0.7152f * g + 0.0722f * b;
        r = grey + (r - grey) * saturation;
        g = grey + (g - grey) * saturation;
        b = grey + (b - grey) * saturation;

        r = 0.5f + (r - 0.5f) * contrast;
        g = 0.5f + (g - 0.5f) * contrast;
        b = 0.5f + (b - 0.5f) * contrast;

        return new float[] { clamp(r), clamp(g), clamp(b) };
    }

    public static boolean neutral(float saturation, float contrast, float warmth, float tint, String lut) {
        return Math.abs(saturation - 1.0f) < 1e-4f && Math.abs(contrast - 1.0f) < 1e-4f && Math.abs(warmth) < 1e-4f
                && Math.abs(tint) < 1e-4f && (lut == null || lut.isEmpty());
    }

    static float[] lookup(Bitmap lut, float r, float g, float b) {
        int n = lut.height;
        float x = clamp(r) * (n - 1);
        float y = clamp(g) * (n - 1);
        float z = clamp(b) * (n - 1);
        int z0 = (int) Math.floor(z);
        int z1 = Math.min(z0 + 1, n - 1);
        float fz = z - z0;
        float[] a = bilinear(lut, n, z0, x, y);
        float[] c = bilinear(lut, n, z1, x, y);
        return new float[] { a[0] + (c[0] - a[0]) * fz, a[1] + (c[1] - a[1]) * fz, a[2] + (c[2] - a[2]) * fz };
    }

    private static float[] bilinear(Bitmap lut, int n, int slice, float x, float y) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int x1 = Math.min(x0 + 1, n - 1);
        int y1 = Math.min(y0 + 1, n - 1);
        float fx = x - x0;
        float fy = y - y0;
        float[] out = new float[3];

        for (int c = 0; c < 3; c++) {
            float a = texel(lut, slice * n + x0, y0, c);
            float b = texel(lut, slice * n + x1, y0, c);
            float d = texel(lut, slice * n + x0, y1, c);
            float e = texel(lut, slice * n + x1, y1, c);
            out[c] = (a + (b - a) * fx) * (1 - fy) + (d + (e - d) * fx) * fy;
        }
        return out;
    }

    private static float texel(Bitmap lut, int x, int y, int channel) {
        return (lut.rgba[(y * lut.width + x) * 4 + channel] & 0xFF) / 255.0f;
    }

    int update(float saturation, float contrast, float warmth, float tint, String lutFile) {
        String wanted = saturation + "|" + contrast + "|" + warmth + "|" + tint + "|" + lutFile;

        if (wanted.equals(key) && texture != 0) {
            return texture;
        }
        key = wanted;

        Bitmap lut = null;

        if (lutFile != null && !lutFile.isEmpty()) {
            try {
                lut = Bitmap.read(lutFile);

                if (lut.width != lut.height * lut.height) {
                    System.err.println("Farbtabelle hat das falsche Format (Breite = Hoehe * Hoehe): " + lutFile);
                    lut = null;
                }
            } catch (RuntimeException failure) {
                System.err.println("Farbtabelle nicht ladbar: " + lutFile + " (" + failure.getMessage() + ")");
            }
        }

        ByteBuffer data = BufferUtils.createByteBuffer(SIZE * SIZE * SIZE * 4);

        for (int z = 0; z < SIZE; z++) {
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    float[] c = grade(x / (SIZE - 1.0f), y / (SIZE - 1.0f), z / (SIZE - 1.0f), saturation, contrast,
                            warmth, tint, lut);
                    data.put((byte) Math.round(c[0] * 255)).put((byte) Math.round(c[1] * 255))
                            .put((byte) Math.round(c[2] * 255)).put((byte) 255);
                }
            }
        }
        data.flip();

        if (texture == 0) {
            texture = glGenTextures();
        }

        glBindTexture(GL_TEXTURE_3D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexImage3D(GL_TEXTURE_3D, 0, GL_RGBA8, SIZE, SIZE, SIZE, 0, GL_RGBA, GL_UNSIGNED_BYTE, data);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_3D, 0);
        return texture;
    }

    void destroy() {
        if (texture != 0) {
            glDeleteTextures(texture);
        }
    }

    private static float clamp(float v) {
        return Math.min(Math.max(v, 0.0f), 1.0f);
    }
}
