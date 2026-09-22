package com.example.engine.render;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.BufferUtils;

import com.example.engine.scene.Decal;

import static org.lwjgl.opengl.GL33.*;

public final class DecalAtlas {
    public static final int SIZE = 512;

    private final Map<String, Integer> layers = new HashMap<>();
    private final List<Bitmap> colors = new ArrayList<>();
    private final List<Bitmap> normals = new ArrayList<>();

    private int colorArray;
    private int normalArray;

    int layer(String path) {
        Integer layer = layers.get(path);
        return layer == null ? -1 : layer;
    }

    int colors() {
        return colorArray;
    }

    int normals() {
        return normalArray;
    }

    void prepare(List<Decal> decals) {
        boolean changed = colorArray == 0;

        for (Decal decal : decals) {
            changed |= load(decal.image, colors);

            if (decal.normalMap != null) {
                changed |= load(decal.normalMap, normals);
            }
        }

        if (changed) {
            colorArray = upload(colorArray, colors, GL_SRGB8_ALPHA8);
            normalArray = upload(normalArray, normals, GL_RGBA8);
        }
    }

    void destroy() {
        glDeleteTextures(colorArray);
        glDeleteTextures(normalArray);
        colorArray = 0;
        normalArray = 0;
    }

    private boolean load(String path, List<Bitmap> into) {
        if (path == null || layers.containsKey(path)) {
            return false;
        }

        try {
            layers.put(path, into.size());
            into.add(scaled(Bitmap.read(path), SIZE));
        } catch (RuntimeException failure) {
            System.err.println("Aufkleber nicht ladbar: " + path + " (" + failure.getMessage() + ")");
            layers.put(path, -1);
            return false;
        }
        return true;
    }

    public static Bitmap scaled(Bitmap source, int size) {
        if (source.width == size && source.height == size) {
            return source;
        }

        byte[] out = new byte[size * size * 4];

        for (int y = 0; y < size; y++) {
            float sy = Math.max((y + 0.5f) * source.height / size - 0.5f, 0.0f);
            int y0 = Math.min((int) sy, source.height - 1);
            int y1 = Math.min(y0 + 1, source.height - 1);
            float fy = sy - y0;

            for (int x = 0; x < size; x++) {
                float sx = Math.max((x + 0.5f) * source.width / size - 0.5f, 0.0f);
                int x0 = Math.min((int) sx, source.width - 1);
                int x1 = Math.min(x0 + 1, source.width - 1);
                float fx = sx - x0;

                for (int c = 0; c < 4; c++) {
                    float top = source.channel(x0, y0, c) * (1 - fx) + source.channel(x1, y0, c) * fx;
                    float bottom = source.channel(x0, y1, c) * (1 - fx) + source.channel(x1, y1, c) * fx;
                    out[(y * size + x) * 4 + c] = (byte) Math.round(top * (1 - fy) + bottom * fy);
                }
            }
        }
        return new Bitmap(size, size, out);
    }

    private static int upload(int old, List<Bitmap> images, int format) {
        if (old != 0) {
            glDeleteTextures(old);
        }

        int count = Math.max(images.size(), 1);
        int texture = glGenTextures();
        ByteBuffer data = BufferUtils.createByteBuffer(SIZE * SIZE * 4);

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D_ARRAY, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexImage3D(GL_TEXTURE_2D_ARRAY, 0, format, SIZE, SIZE, count, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);

        for (int layer = 0; layer < images.size(); layer++) {
            data.clear();
            data.put(images.get(layer).rgba).flip();
            glTexSubImage3D(GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer, SIZE, SIZE, 1, GL_RGBA, GL_UNSIGNED_BYTE, data);
        }

        glGenerateMipmap(GL_TEXTURE_2D_ARRAY);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_2D_ARRAY, 0);
        return texture;
    }
}
