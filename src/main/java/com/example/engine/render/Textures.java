package com.example.engine.render;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;

import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.*;
import static org.lwjgl.opengl.GL33.*;

public class Textures {
    private static final float MAX_ANISOTROPY = 8.0f;
    private static final int MISSING = -1;
    private static final long SETTLE_NANOS = 20_000_000_000L;

    private static final Map<String, Bitmap> PREFETCHED = new ConcurrentHashMap<>();
    private static final Set<String> SEEN = ConcurrentHashMap.newKeySet();
    private static volatile boolean streaming;

    private final Map<String, Integer> loaded = new HashMap<>();
    private int white;
    private TextureStreamer streamer;

    public int color(Material m) {
        if (m.albedoMap == null && m.opacityMap == null) {
            return white();
        }
        return get(colorKey(m), () -> withOpacity(m), true, TextureData.Kind.COLOR, m.albedoMap, m.opacityMap);
    }

    public int normal(Material m) {
        if (m.normalMap == null) {
            return 0;
        }
        return get(normalKey(m), () -> {
            Bitmap map = Bitmap.read(m.normalMap);
            return m.normalFlipGreen ? map.flipGreen() : map;
        }, false, TextureData.Kind.NORMAL, m.normalMap);
    }

    public int surface(Material m) {
        if (m.ormMap != null) {
            return get(m.ormMap, () -> Bitmap.read(m.ormMap), false, TextureData.Kind.DATA, m.ormMap);
        }
        if (m.occlusionMap == null && m.roughnessMap == null && m.metallicMap == null) {
            return white();
        }
        return get(surfaceKey(m), () -> Bitmap.pack(read(m.occlusionMap), read(m.roughnessMap),
                read(m.metallicMap)), false, TextureData.Kind.DATA, m.occlusionMap, m.roughnessMap, m.metallicMap);
    }

    public int emissive(Material m) {
        return m.emissiveMap == null ? white()
                : get(m.emissiveMap, () -> Bitmap.read(m.emissiveMap), true, TextureData.Kind.GLOW, m.emissiveMap);
    }

    public static void prefetch(Material m) {
        if (streaming) {
            return;
        }
        if (m.albedoMap != null || m.opacityMap != null) {
            early(colorKey(m), () -> withOpacity(m));
        }
        if (m.normalMap != null) {
            early(normalKey(m), () -> {
                Bitmap map = Bitmap.read(m.normalMap);
                return m.normalFlipGreen ? map.flipGreen() : map;
            });
        }
        if (m.ormMap != null) {
            early(m.ormMap, () -> Bitmap.read(m.ormMap));
        } else if (m.occlusionMap != null || m.roughnessMap != null || m.metallicMap != null) {
            early(surfaceKey(m), () -> Bitmap.pack(read(m.occlusionMap), read(m.roughnessMap), read(m.metallicMap)));
        }
        if (m.emissiveMap != null) {
            early(m.emissiveMap, () -> Bitmap.read(m.emissiveMap));
        }
    }

    private static void early(String key, Supplier<Bitmap> source) {
        if (SEEN.add(key)) {
            try {
                PREFETCHED.put(key, source.get());
            } catch (RuntimeException failure) {
                SEEN.remove(key);
            }
        }
    }

    public void keepOnly(Scene scene) {
        Set<String> used = new HashSet<>();

        for (Node node : scene.nodes()) {
            Material m = node.material;

            used.add(colorKey(m));
            used.add(normalKey(m));
            used.add(surfaceKey(m));
            used.add(m.ormMap);
            used.add(m.emissiveMap);
        }

        if (streamer != null) {
            streamer.keepOnly(used);
        }

        loaded.entrySet().removeIf(entry -> {
            if (used.contains(entry.getKey())) {
                return false;
            }
            if (entry.getValue() > 0) {
                glDeleteTextures(entry.getValue());
            }
            SEEN.remove(entry.getKey());
            return true;
        });
    }

    public int count() {
        return streamer != null ? streamer.size() : loaded.size();
    }

    void stream(TextureStreamer streamer) {
        this.streamer = streamer;
        streaming = streamer != null;
        PREFETCHED.clear();
    }

    void request(Scene scene) {
        if (streamer == null) {
            return;
        }
        for (Node node : scene.nodes()) {
            Material m = node.material;
            color(m);
            normal(m);
            surface(m);
            emissive(m);
        }
        streamer.settle(SETTLE_NANOS);
    }

    void update(long now) {
        if (streamer != null) {
            streamer.update(now);
        }
    }

    String report() {
        if (streamer == null) {
            return String.valueOf(loaded.size());
        }
        return String.format("%d (%.1f MB von %d MB, %d laden%s)", streamer.size(),
                streamer.resident() / (double) TextureStreamer.MB,
                streamer.budget() / TextureStreamer.MB, streamer.loading(), streamer.compressing() ? ", komprimiert" : "");
    }

    void budget(long bytes) {
        if (streamer != null) {
            streamer.budget(bytes);
        }
    }

    public void destroy() {
        if (streamer != null) {
            streamer.destroy();
            streamer = null;
            streaming = false;
        }

        for (int texture : loaded.values()) {
            if (texture > 0) {
                glDeleteTextures(texture);
            }
        }
        loaded.clear();
        PREFETCHED.clear();
        SEEN.clear();

        if (white != 0) {
            glDeleteTextures(white);
            white = 0;
        }
    }

    private static String colorKey(Material m) {
        return "farbe:" + m.albedoMap + "|" + m.opacityMap;
    }

    private static String normalKey(Material m) {
        return "normal:" + m.normalMap + "|" + m.normalFlipGreen;
    }

    private static String surfaceKey(Material m) {
        return "orm:" + m.occlusionMap + "|" + m.roughnessMap + "|" + m.metallicMap;
    }

    private static Bitmap read(String resource) {
        return resource == null ? null : Bitmap.read(resource);
    }

    private static Bitmap withOpacity(Material m) {
        Bitmap color = m.albedoMap == null ? Bitmap.solid(255, 255, 255, 255) : Bitmap.read(m.albedoMap);

        if (m.opacityMap == null) {
            return color;
        }

        Bitmap mask = Bitmap.read(m.opacityMap);
        byte[] rgba = color.rgba.clone();

        for (int y = 0; y < color.height; y++) {
            for (int x = 0; x < color.width; x++) {
                rgba[(y * color.width + x) * 4 + 3] =
                        (byte) mask.channel(x * mask.width / color.width, y * mask.height / color.height, 0);
            }
        }
        return new Bitmap(color.width, color.height, rgba);
    }

    private int white() {
        if (white == 0) {
            white = upload(Bitmap.solid(255, 255, 255, 255), false);
        }
        return white;
    }

    private int get(String key, Supplier<Bitmap> source, boolean srgb, TextureData.Kind kind, String... resources) {
        if (streamer != null) {
            SEEN.add(key);
            Supplier<Bitmap> early = () -> {
                Bitmap ready = PREFETCHED.remove(key);
                return ready != null ? ready : source.get();
            };
            return streamer.request(key, kind, early, resources);
        }

        Integer known = loaded.get(key);

        if (known == null) {
            try {
                Bitmap ready = PREFETCHED.remove(key);
                SEEN.add(key);

                String ktx2 = TextureStreamer.ktx2(resources);

                if (ktx2 != null) {
                    known = upload(Ktx2.read(ktx2));
                } else {
                    known = upload(ready != null ? ready : source.get(), srgb);
                }
            } catch (RuntimeException failure) {
                System.err.println("Textur nicht ladbar: " + key + " (" + failure.getMessage() + ")");
                known = MISSING;
            }
            loaded.put(key, known);
        }

        return known > 0 ? known : white();
    }

    private static int upload(TextureData data) {
        int texture = glGenTextures();
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);

        for (int level = 0; level < data.levels.length; level++) {
            ByteBuffer buffer = BufferUtils.createByteBuffer(data.levels[level].length);
            buffer.put(data.levels[level]).flip();

            if (data.format == TextureData.RAW) {
                glTexImage2D(GL_TEXTURE_2D, level, data.srgb ? GL_SRGB8_ALPHA8 : GL_RGBA8, data.levelWidth(level),
                        data.levelHeight(level), 0, GL_RGBA, GL_UNSIGNED_BYTE, buffer);
            } else {
                glCompressedTexImage2D(GL_TEXTURE_2D, level, TextureStreamer.internal(data.format, data.srgb),
                        data.levelWidth(level), data.levelHeight(level), 0, buffer);
            }
        }

        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, data.levels.length - 1);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }

    private static int upload(Bitmap bitmap, boolean srgb) {
        ByteBuffer data = BufferUtils.createByteBuffer(bitmap.rgba.length);
        data.put(bitmap.rgba).flip();

        int texture = glGenTextures();

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexImage2D(GL_TEXTURE_2D, 0, srgb ? GL_SRGB8_ALPHA8 : GL_RGBA8, bitmap.width, bitmap.height, 0,
                GL_RGBA, GL_UNSIGNED_BYTE, data);
        glGenerateMipmap(GL_TEXTURE_2D);

        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);

        if (GL.getCapabilities().GL_EXT_texture_filter_anisotropic) {
            float most = glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT);
            glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, Math.min(most, MAX_ANISOTROPY));
        }

        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }
}
