package com.example.render;
import java.nio.ByteBuffer;

import org.lwjgl.BufferUtils;

import com.example.math.Vertex;

import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.*;

public class Texture {
    public enum Pattern {
        NOISE(0.65f, 1.00f, 1.0f),
        PLASTER(0.82f, 0.97f, 0.6f),
        STONE(0.70f, 0.95f, 1.5f),
        WOOD(0.38f, 0.66f, 0.8f),
        METAL(0.22f, 0.48f, 0.4f),
        FOLIAGE(0.60f, 0.88f, 1.2f),
        DIRT(0.78f, 1.00f, 1.4f),
        FABRIC(0.72f, 0.92f, 0.7f);

        public final float roughLow;
        public final float roughHigh;
        public final float relief;

        Pattern(float roughLow, float roughHigh, float relief) {
            this.roughLow = roughLow;
            this.roughHigh = roughHigh;
            this.relief = relief;
        }

        public static Pattern of(String name) {
            for (Pattern pattern : values()) {
                if (pattern.name().equalsIgnoreCase(name)) {
                    return pattern;
                }
            }
            return NOISE;
        }
    }

    private static final int OCTAVES = 5;
    private static final int BASE_PERIOD = 4;

    public static int albedo(int size, int seed, Vertex base, float variation, Pattern pattern) {
        ByteBuffer pixels = BufferUtils.createByteBuffer(size * size * 3);

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float u = (float) x / size;
                float v = (float) y / size;
                float h = height(pattern, u, v, seed);

                Vertex shade = shade(pattern, h, u, v, seed, variation);

                pixels.put(toByte(base.x * shade.x));
                pixels.put(toByte(base.y * shade.y));
                pixels.put(toByte(base.z * shade.z));
            }
        }

        return create(pixels.flip(), size, 3, true);
    }

    public static int roughness(int size, int seed, float low, float high, Pattern pattern) {
        ByteBuffer pixels = BufferUtils.createByteBuffer(size * size);

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float u = (float) x / size;
                float v = (float) y / size;

                pixels.put(toByte(rough(pattern, height(pattern, u, v, seed), u, v, seed, low, high)));
            }
        }

        return create(pixels.flip(), size, 1, false);
    }

    public static int normal(int size, int seed, float strength, Pattern pattern) {
        ByteBuffer pixels = BufferUtils.createByteBuffer(size * size * 3);
        float step = 1.0f / size;
        float scaled = strength * pattern.relief;

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float u = (float) x / size;
                float v = (float) y / size;

                float slopeX = height(pattern, u + step, v, seed) - height(pattern, u - step, v, seed);
                float slopeY = height(pattern, u, v + step, seed) - height(pattern, u, v - step, seed);

                float nx = -slopeX * scaled;
                float ny = -slopeY * scaled;
                float nz = 1.0f;
                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

                pixels.put(toByte(nx / length * 0.5f + 0.5f));
                pixels.put(toByte(ny / length * 0.5f + 0.5f));
                pixels.put(toByte(nz / length * 0.5f + 0.5f));
            }
        }

        return create(pixels.flip(), size, 3, false);
    }

    public static int cavity(int size, int seed, float strength, Pattern pattern) {
        ByteBuffer pixels = BufferUtils.createByteBuffer(size * size);

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float h = height(pattern, (float) x / size, (float) y / size, seed);

                pixels.put(toByte(1.0f - (1.0f - h) * strength));
            }
        }

        return create(pixels.flip(), size, 1, false);
    }

    public static void destroy(int texture) {
        glDeleteTextures(texture);
    }

    static float height(Pattern pattern, float u, float v, int seed) {
        switch (pattern) {
            case PLASTER:
                return clamp(0.5f + (fbm(u * 3.0f, v * 3.0f, seed) - 0.5f) * 0.45f);

            case STONE: {
                float gap = cells(u, v, seed, 6);
                float dome = clamp(1.0f - gap * 1.9f);

                return clamp(dome * 0.82f + fbm(u * 4.0f, v * 4.0f, seed + 5) * 0.18f);
            }

            case WOOD: {
                float wobble = (fbm(u * 1.4f, v * 0.5f, seed) - 0.5f) * 0.55f;
                float rings = (float) Math.sin((v * 9.0f + wobble) * 2.0 * Math.PI);
                float grain = fbm(u * 2.0f, v * 40.0f, seed + 11) - 0.5f;

                return clamp(0.62f + rings * 0.20f + grain * 0.16f);
            }

            case METAL: {
                float brush = noise(u * 3.0f, v * 180.0f, 4, seed) - 0.5f;

                return clamp(0.5f + brush * 0.30f + (fbm(u, v, seed + 7) - 0.5f) * 0.10f);
            }

            case FOLIAGE: {
                float clump = fbm(u * 2.0f, v * 2.0f, seed);
                float leaf = fbm(u * 11.0f, v * 11.0f, seed + 3);

                return clamp(clump * 0.60f + leaf * 0.40f);
            }

            case DIRT: {
                float pebble = clamp(1.0f - cells(u, v, seed + 2, 10) * 2.4f);

                return clamp(fbm(u * 3.0f, v * 3.0f, seed) * 0.65f + pebble * 0.35f);
            }

            case FABRIC: {
                float weave = (float) (Math.sin(u * 2.0 * Math.PI * 26.0)
                                     * Math.sin(v * 2.0 * Math.PI * 26.0));

                return clamp(0.55f + weave * 0.18f + (fbm(u * 6.0f, v * 6.0f, seed) - 0.5f) * 0.25f);
            }

            default:
                return fbm(u, v, seed);
        }
    }

    static Vertex shade(Pattern pattern, float h, float u, float v, int seed, float variation) {
        float base = 1.0f + (h - 0.5f) * variation;

        switch (pattern) {
            case STONE: {
                float stone = 0.80f + hash((int) (u * 6.0f), (int) (v * 6.0f), seed) * 0.40f;
                float mortar = h < 0.30f ? 0.62f : 1.0f;
                float level = base * stone * mortar;

                return new Vertex(level, level * 0.99f, level * 0.97f);
            }

            case WOOD: {
                float level = base * (0.72f + h * 0.45f);

                return new Vertex(level * 1.06f, level * 0.94f, level * 0.82f);
            }

            case METAL: {
                float level = 0.88f + h * 0.22f;

                return new Vertex(level, level, level * 1.01f);
            }

            case FOLIAGE: {
                float level = 0.55f + h * 0.75f;

                return new Vertex(level * 0.82f, level * 1.10f, level * 0.70f);
            }

            case DIRT: {
                float level = base * (0.70f + h * 0.55f);

                return new Vertex(level * 1.04f, level * 0.98f, level * 0.88f);
            }

            case FABRIC: {
                float level = base * (0.86f + h * 0.24f);

                return new Vertex(level, level * 0.99f, level * 0.97f);
            }

            default:
                return new Vertex(base, base, base);
        }
    }

    static float rough(Pattern pattern, float h, float u, float v, int seed,
                       float low, float high) {
        switch (pattern) {
            case STONE:
                return h < 0.30f ? high : low + (high - low) * (1.0f - h) * 0.8f;

            case WOOD:
                return low + (high - low) * (1.0f - h);

            case METAL: {
                float streak = noise(u * 3.0f, v * 180.0f, 4, seed + 13);

                return low + (high - low) * streak;
            }

            case FOLIAGE:
                return low + (high - low) * (0.4f + h * 0.6f);

            default:
                return low + (high - low) * h;
        }
    }

    static float cells(float u, float v, int seed, int period) {
        float x = u * period;
        float y = v * period;

        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);

        float nearest = 9.0f;

        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int cx = Math.floorMod(xi + dx, period);
                int cy = Math.floorMod(yi + dy, period);

                float px = xi + dx + 0.15f + hash(cx, cy, seed) * 0.7f;
                float py = yi + dy + 0.15f + hash(cx, cy, seed + 97) * 0.7f;

                float distance = (float) Math.sqrt((x - px) * (x - px) + (y - py) * (y - py));

                nearest = Math.min(nearest, distance);
            }
        }

        return nearest;
    }

    private static int create(ByteBuffer pixels, int size, int channels, boolean srgb) {
        int internalFormat;
        int format;

        if (channels == 1) {
            internalFormat = GL_R8;
            format = GL_RED;
        } else {
            internalFormat = srgb ? GL_SRGB8 : GL_RGB8;
            format = GL_RGB;
        }

        int texture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexImage2D(GL_TEXTURE_2D, 0, internalFormat, size, size, 0,
                format, GL_UNSIGNED_BYTE, pixels);

        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);

        glGenerateMipmap(GL_TEXTURE_2D);

        float maxAnisotropy = glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT);

        if (maxAnisotropy > 1.0f) {
            glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT,
                    Math.min(maxAnisotropy, 8.0f));
        }

        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }

    static float fbm(float u, float v, int seed) {
        float sum = 0.0f;
        float amplitude = 0.5f;
        int period = BASE_PERIOD;

        for (int octave = 0; octave < OCTAVES; octave++) {
            sum += noise(u * period, v * period, period, seed + octave * 7919) * amplitude;
            amplitude *= 0.5f;
            period *= 2;
        }

        return sum;
    }

    private static float noise(float x, float y, int period, int seed) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);

        float fx = curve(x - xi);
        float fy = curve(y - yi);

        int x0 = Math.floorMod(xi, period);
        int y0 = Math.floorMod(yi, period);
        int x1 = (x0 + 1) % period;
        int y1 = (y0 + 1) % period;

        float a = hash(x0, y0, seed);
        float b = hash(x1, y0, seed);
        float c = hash(x0, y1, seed);
        float d = hash(x1, y1, seed);

        float top = a + (b - a) * fx;
        float bottom = c + (d - c) * fx;

        return top + (bottom - top) * fy;
    }

    private static float curve(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    private static float hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 0x85EBCA77;

        h = (h ^ (h >>> 13)) * 1274126177;
        h = h ^ (h >>> 16);

        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    private static float clamp(float value) {
        return Math.min(Math.max(value, 0.0f), 1.0f);
    }

    static byte toByte(float value) {
        return (byte) Math.round(Math.min(Math.max(value, 0.0f), 1.0f) * 255.0f);
    }
}
