package com.example.engine.ui;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import org.lwjgl.BufferUtils;

import com.example.engine.assets.Resources;

import static org.lwjgl.opengl.GL33.*;

public final class ImageAtlas {
    public static final int SIZE = 2048;
    private static final int LARGEST = 1024;
    private static final int GAP = 2;

    private final Map<String, float[]> known = new HashMap<>();
    private int texture;
    private int shelfX;
    private int shelfY;
    private int shelfHeight;

    public int texture() {
        return texture;
    }

    public int count() {
        return known.size();
    }

    public float[] region(String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        if (known.containsKey(path)) {
            return known.get(path);
        }

        float[] made = null;

        try {
            BufferedImage image = read(path);

            if (image != null) {
                made = put(image);
            }
        } catch (IOException | RuntimeException failure) {
            System.err.println("Bild für Oberfläche nicht lesbar: " + path + " (" + failure.getMessage() + ")");
        }
        known.put(path, made);
        return made;
    }

    public void forget(String path) {
        known.remove(path);
    }

    private static BufferedImage read(String path) throws IOException {
        String full = path.startsWith("/") ? path : "/textures/" + path;

        try (InputStream in = Resources.open(full)) {
            return in == null ? null : ImageIO.read(in);
        }
    }

    private float[] put(BufferedImage source) {
        int w = source.getWidth();
        int h = source.getHeight();
        float shrink = Math.min(1.0f, LARGEST / (float) Math.max(w, h));
        w = Math.max(1, Math.round(w * shrink));
        h = Math.max(1, Math.round(h * shrink));

        if (shelfX + w + GAP > SIZE) {
            shelfX = 0;
            shelfY += shelfHeight + GAP;
            shelfHeight = 0;
        }
        if (shelfY + h > SIZE) {
            return null;
        }

        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D paint = image.createGraphics();
        paint.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        paint.drawImage(source, 0, 0, w, h, null);
        paint.dispose();

        if (texture == 0) {
            texture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, SIZE, SIZE, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        }

        int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
        ByteBuffer pixels = BufferUtils.createByteBuffer(w * h * 4);

        for (int pixel : argb) {
            pixels.put((byte) (pixel >> 16)).put((byte) (pixel >> 8)).put((byte) pixel).put((byte) (pixel >>> 24));
        }
        pixels.flip();
        glBindTexture(GL_TEXTURE_2D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexSubImage2D(GL_TEXTURE_2D, 0, shelfX, shelfY, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glBindTexture(GL_TEXTURE_2D, 0);

        float[] region = { (shelfX + 0.5f) / SIZE, (shelfY + 0.5f) / SIZE, (shelfX + w - 0.5f) / SIZE,
                (shelfY + h - 0.5f) / SIZE, w, h };
        shelfX += w + GAP;
        shelfHeight = Math.max(shelfHeight, h);
        return region;
    }

    public void destroy() {
        if (texture != 0) {
            glDeleteTextures(texture);
            texture = 0;
        }
    }
}
