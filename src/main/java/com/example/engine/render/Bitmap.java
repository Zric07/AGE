package com.example.engine.render;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import javax.imageio.ImageIO;

import com.example.engine.assets.Resources;

public final class Bitmap {
    public final int width;
    public final int height;
    public final byte[] rgba;

    public Bitmap(int width, int height, byte[] rgba) {
        this.width = width;
        this.height = height;
        this.rgba = rgba;
    }

    private static final Map<String, Supplier<Bitmap>> PROVIDED = new ConcurrentHashMap<>();

    public static void provide(String key, Supplier<Bitmap> source) {
        PROVIDED.put(key, source);
    }

    public static Bitmap read(String resource) {
        Supplier<Bitmap> provided = PROVIDED.get(resource);

        if (provided != null) {
            return provided.get();
        }

        try (InputStream in = Resources.open(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("Bild nicht gefunden: " + resource);
            }
            return read(in);
        } catch (IOException failure) {
            throw new IllegalArgumentException("Bild nicht lesbar: " + resource, failure);
        }
    }

    public static Bitmap read(InputStream in) throws IOException {
        BufferedImage image = ImageIO.read(in);

        if (image == null) {
            throw new IOException("unbekanntes Bildformat");
        }

        int w = image.getWidth();
        int h = image.getHeight();
        int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
        byte[] rgba = new byte[w * h * 4];

        for (int y = 0; y < h; y++) {
            int row = (h - 1 - y) * w;

            for (int x = 0; x < w; x++) {
                int pixel = argb[y * w + x];
                int o = (row + x) * 4;

                rgba[o] = (byte) (pixel >> 16);
                rgba[o + 1] = (byte) (pixel >> 8);
                rgba[o + 2] = (byte) pixel;
                rgba[o + 3] = (byte) (pixel >>> 24);
            }
        }

        return new Bitmap(w, h, rgba);
    }

    public static Bitmap solid(int r, int g, int b, int a) {
        return new Bitmap(1, 1, new byte[] { (byte) r, (byte) g, (byte) b, (byte) a });
    }

    public int channel(int x, int y, int c) {
        return rgba[(y * width + x) * 4 + c] & 0xFF;
    }

    public Bitmap flipGreen() {
        byte[] out = rgba.clone();

        for (int i = 1; i < out.length; i += 4) {
            out[i] = (byte) (255 - (out[i] & 0xFF));
        }
        return new Bitmap(width, height, out);
    }

    public Bitmap scaled(int w, int h) {
        if (width == w && height == h) {
            return this;
        }

        byte[] out = new byte[w * h * 4];

        for (int y = 0; y < h; y++) {
            float sy = Math.max((y + 0.5f) * height / h - 0.5f, 0.0f);
            int y0 = Math.min((int) sy, height - 1);
            int y1 = Math.min(y0 + 1, height - 1);
            float fy = sy - y0;

            for (int x = 0; x < w; x++) {
                float sx = Math.max((x + 0.5f) * width / w - 0.5f, 0.0f);
                int x0 = Math.min((int) sx, width - 1);
                int x1 = Math.min(x0 + 1, width - 1);
                float fx = sx - x0;

                for (int c = 0; c < 4; c++) {
                    float top = channel(x0, y0, c) * (1 - fx) + channel(x1, y0, c) * fx;
                    float bottom = channel(x0, y1, c) * (1 - fx) + channel(x1, y1, c) * fx;
                    out[(y * w + x) * 4 + c] = (byte) Math.round(top * (1 - fy) + bottom * fy);
                }
            }
        }
        return new Bitmap(w, h, out);
    }

    public static Bitmap pack(Bitmap red, Bitmap green, Bitmap blue) {
        int w = 1;
        int h = 1;

        for (Bitmap part : new Bitmap[] { red, green, blue }) {
            if (part != null) {
                w = Math.max(w, part.width);
                h = Math.max(h, part.height);
            }
        }

        byte[] out = new byte[w * h * 4];

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int o = (y * w + x) * 4;

                out[o] = (byte) sample(red, x, y, w, h);
                out[o + 1] = (byte) sample(green, x, y, w, h);
                out[o + 2] = (byte) sample(blue, x, y, w, h);
                out[o + 3] = (byte) 255;
            }
        }

        return new Bitmap(w, h, out);
    }

    private static int sample(Bitmap source, int x, int y, int w, int h) {
        if (source == null) {
            return 255;
        }
        return source.channel(x * source.width / w, y * source.height / h, 0);
    }
}
