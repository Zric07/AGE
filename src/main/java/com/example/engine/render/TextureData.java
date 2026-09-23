package com.example.engine.render;

import java.util.ArrayList;
import java.util.List;

public final class TextureData {
    public enum Kind { COLOR, NORMAL, DATA, GLOW }

    public static final int RAW = 0;
    public static final int BC7 = 7;

    private static final float[] TO_LINEAR = new float[256];
    private static final byte[] TO_SRGB = new byte[4096];

    static {
        for (int i = 0; i < 256; i++) {
            float c = i / 255.0f;
            TO_LINEAR[i] = c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055f) / 1.055f, 2.4f);
        }
        for (int i = 0; i < 4096; i++) {
            float c = i / 4095.0f;
            float s = c <= 0.0031308f ? c * 12.92f : 1.055f * (float) Math.pow(c, 1.0 / 2.4) - 0.055f;
            TO_SRGB[i] = (byte) Math.round(Math.min(Math.max(s, 0.0f), 1.0f) * 255.0f);
        }
    }

    public final int format;
    public final boolean srgb;
    public final int width;
    public final int height;
    public final byte[][] levels;

    public TextureData(int format, boolean srgb, int width, int height, byte[][] levels) {
        this.format = format;
        this.srgb = srgb;
        this.width = width;
        this.height = height;
        this.levels = levels;
    }

    public static int levelCount(int width, int height) {
        return 32 - Integer.numberOfLeadingZeros(Math.max(Math.max(width, height), 1));
    }

    public static int levelWidth(int width, int level) {
        return Math.max(width >> level, 1);
    }

    public int levelWidth(int level) {
        return levelWidth(width, level);
    }

    public int levelHeight(int level) {
        return levelWidth(height, level);
    }

    public long bytes() {
        long total = 0;

        for (byte[] level : levels) {
            total += level.length;
        }
        return total;
    }

    public static boolean opaque(Bitmap bitmap) {
        for (int i = 3; i < bitmap.rgba.length; i += 4) {
            if (bitmap.rgba[i] != (byte) 255) {
                return false;
            }
        }
        return true;
    }

    public static int formatFor(Kind kind, Bitmap bitmap) {
        switch (kind) {
            case NORMAL:
                return BlockCompress.BC5;
            default:
                return opaque(bitmap) ? BlockCompress.BC1 : BlockCompress.BC3;
        }
    }

    public static TextureData prepare(Bitmap bitmap, Kind kind, boolean compress) {
        return prepare(bitmap, kind, compress ? formatFor(kind, bitmap) : RAW);
    }

    public static TextureData prepare(Bitmap bitmap, Kind kind, int format) {
        boolean srgb = kind == Kind.COLOR || kind == Kind.GLOW;
        List<Bitmap> chain = mips(bitmap, srgb, kind == Kind.NORMAL);
        byte[][] levels = new byte[chain.size()][];

        for (int i = 0; i < chain.size(); i++) {
            Bitmap level = chain.get(i);
            levels[i] = format == RAW ? level.rgba : BlockCompress.encode(format, level.rgba, level.width, level.height);
        }
        return new TextureData(format, srgb, bitmap.width, bitmap.height, levels);
    }

    public static List<Bitmap> mips(Bitmap top, boolean srgb, boolean normal) {
        List<Bitmap> chain = new ArrayList<>();
        chain.add(top);
        Bitmap current = top;

        while (current.width > 1 || current.height > 1) {
            current = half(current, srgb, normal);
            chain.add(current);
        }
        return chain;
    }

    static Bitmap half(Bitmap source, boolean srgb, boolean normal) {
        int w = Math.max(source.width / 2, 1);
        int h = Math.max(source.height / 2, 1);
        byte[] out = new byte[w * h * 4];
        int sx = source.width > 1 ? 2 : 1;
        int sy = source.height > 1 ? 2 : 1;
        float[] sum = new float[4];

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                sum[0] = 0.0f;
                sum[1] = 0.0f;
                sum[2] = 0.0f;
                sum[3] = 0.0f;

                for (int dy = 0; dy < sy; dy++) {
                    for (int dx = 0; dx < sx; dx++) {
                        int p = ((y * sy + dy) * source.width + (x * sx + dx)) * 4;

                        for (int c = 0; c < 4; c++) {
                            int v = source.rgba[p + c] & 0xFF;
                            sum[c] += srgb && c < 3 ? TO_LINEAR[v] : v / 255.0f;
                        }
                    }
                }

                int count = sx * sy;
                int o = (y * w + x) * 4;

                if (normal) {
                    float nx = sum[0] / count * 2.0f - 1.0f;
                    float ny = sum[1] / count * 2.0f - 1.0f;
                    float nz = sum[2] / count * 2.0f - 1.0f;
                    float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

                    if (length > 1e-5f) {
                        nx /= length;
                        ny /= length;
                        nz /= length;
                    }
                    out[o] = (byte) Math.round((nx * 0.5f + 0.5f) * 255.0f);
                    out[o + 1] = (byte) Math.round((ny * 0.5f + 0.5f) * 255.0f);
                    out[o + 2] = (byte) Math.round((nz * 0.5f + 0.5f) * 255.0f);
                    out[o + 3] = (byte) Math.round(sum[3] / count * 255.0f);
                    continue;
                }

                for (int c = 0; c < 4; c++) {
                    float v = sum[c] / count;
                    out[o + c] = srgb && c < 3 ? TO_SRGB[Math.min((int) (v * 4095.0f + 0.5f), 4095)]
                            : (byte) Math.round(v * 255.0f);
                }
            }
        }
        return new Bitmap(w, h, out);
    }
}
