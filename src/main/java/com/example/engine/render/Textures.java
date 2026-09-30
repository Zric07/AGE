package com.example.engine.render;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;

import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Terrain;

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
    private final Map<Material, Keys> keys = new IdentityHashMap<>();
    private int white;
    private long feedbackFrame;
    private TextureStreamer streamer;

    private static final int COLOR = 0;
    private static final int NORMAL = 1;
    private static final int SURFACE = 2;
    private static final int ORM = 3;
    private static final int GLOW = 4;

    public int color(Material m) {
        if (m.albedoMap == null && m.opacityMap == null) {
            return white();
        }
        return get(keys(m).color, m, COLOR);
    }

    public int normal(Material m) {
        if (m.normalMap == null) {
            return 0;
        }
        return get(keys(m).normal, m, NORMAL);
    }

    public int surface(Material m) {
        if (m.ormMap != null) {
            return get(m.ormMap, m, ORM);
        }
        if (m.occlusionMap == null && m.roughnessMap == null && m.metallicMap == null) {
            return white();
        }
        return get(keys(m).surface, m, SURFACE);
    }

    public int emissive(Material m) {
        return m.emissiveMap == null ? white() : get(m.emissiveMap, m, GLOW);
    }

    void want(Material m, float pixelsPerUv) {
        if (streamer == null) {
            return;
        }

        long now = feedbackFrame;

        if (m.albedoMap != null || m.opacityMap != null) {
            streamer.want(keys(m).color, pixelsPerUv, now);
        }
        if (m.normalMap != null) {
            streamer.want(keys(m).normal, pixelsPerUv, now);
        }
        if (m.ormMap != null) {
            streamer.want(m.ormMap, pixelsPerUv, now);
        } else if (m.occlusionMap != null || m.roughnessMap != null || m.metallicMap != null) {
            streamer.want(keys(m).surface, pixelsPerUv, now);
        }
        if (m.emissiveMap != null) {
            streamer.want(m.emissiveMap, pixelsPerUv, now);
        }
    }

    void feedbackFrame(long frame) {
        feedbackFrame = frame;
    }

    long savedBytes() {
        return streamer == null ? 0L : streamer.saved();
    }

    private Keys keys(Material m) {
        Keys known = keys.get(m);

        if (known == null || !known.same(m)) {
            known = new Keys(m);
            keys.put(m, known);
        }
        return known;
    }

    private static final class Keys {
        final String albedo;
        final String opacity;
        final String normalMap;
        final boolean flip;
        final String occlusion;
        final String roughness;
        final String metallic;
        final String color;
        final String normal;
        final String surface;

        Keys(Material m) {
            albedo = m.albedoMap;
            opacity = m.opacityMap;
            normalMap = m.normalMap;
            flip = m.normalFlipGreen;
            occlusion = m.occlusionMap;
            roughness = m.roughnessMap;
            metallic = m.metallicMap;
            color = colorKey(m);
            normal = normalKey(m);
            surface = surfaceKey(m);
        }

        boolean same(Material m) {
            return albedo == m.albedoMap && opacity == m.opacityMap && normalMap == m.normalMap
                    && flip == m.normalFlipGreen && occlusion == m.occlusionMap && roughness == m.roughnessMap
                    && metallic == m.metallicMap;
        }
    }

    public static TextureData.Kind kind(int what) {
        return switch (what) {
            case COLOR -> TextureData.Kind.COLOR;
            case NORMAL -> TextureData.Kind.NORMAL;
            case GLOW -> TextureData.Kind.GLOW;
            default -> TextureData.Kind.DATA;
        };
    }

    private static Supplier<Bitmap> source(Material m, int what) {
        return switch (what) {
            case COLOR -> () -> withOpacity(m);
            case NORMAL -> () -> {
                Bitmap map = Bitmap.read(m.normalMap);
                return m.normalFlipGreen ? map.flipGreen() : map;
            };
            case SURFACE -> () -> Bitmap.pack(read(m.occlusionMap), read(m.roughnessMap), read(m.metallicMap));
            case ORM -> () -> Bitmap.read(m.ormMap);
            default -> () -> Bitmap.read(m.emissiveMap);
        };
    }

    private static String[] resources(Material m, int what) {
        return switch (what) {
            case COLOR -> new String[] { m.albedoMap, m.opacityMap };
            case NORMAL -> new String[] { m.normalMap };
            case SURFACE -> new String[] { m.occlusionMap, m.roughnessMap, m.metallicMap };
            case ORM -> new String[] { m.ormMap };
            default -> new String[] { m.emissiveMap };
        };
    }

    public static void wanted(Material m, Wanted into) {
        if (m.albedoMap != null || m.opacityMap != null) {
            into.texture(colorKey(m), kind(COLOR), source(m, COLOR), resources(m, COLOR));
        }
        if (m.normalMap != null) {
            into.texture(normalKey(m), kind(NORMAL), source(m, NORMAL), resources(m, NORMAL));
        }
        if (m.ormMap != null) {
            into.texture(m.ormMap, kind(ORM), source(m, ORM), resources(m, ORM));
        } else if (m.occlusionMap != null || m.roughnessMap != null || m.metallicMap != null) {
            into.texture(surfaceKey(m), kind(SURFACE), source(m, SURFACE), resources(m, SURFACE));
        }
        if (m.emissiveMap != null) {
            into.texture(m.emissiveMap, kind(GLOW), source(m, GLOW), resources(m, GLOW));
        }
    }

    public static void bakeGround(Terrain terrain, TextureCache cache) {
        if (terrain != null && !terrain.layers().isEmpty()) {
            TerrainRenderer.bake(terrain.layers(), cache);
        }
    }

    public interface Wanted {
        void texture(String key, TextureData.Kind kind, Supplier<Bitmap> source, String[] resources);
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

    public int forget(String resource) {
        int count = streamer != null ? streamer.forget(resource) : 0;
        Iterator<Map.Entry<String, Integer>> it = loaded.entrySet().iterator();

        while (it.hasNext()) {
            Map.Entry<String, Integer> entry = it.next();

            if (entry.getKey().contains(resource)) {
                if (entry.getValue() > 0) {
                    glDeleteTextures(entry.getValue());
                }
                it.remove();
                count++;
            }
        }

        SEEN.removeIf(key -> key.contains(resource));
        PREFETCHED.keySet().removeIf(key -> key.contains(resource));
        return count;
    }

    public void keepOnly(Scene scene) {
        Set<String> used = new HashSet<>();
        keys.clear();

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
        keys.clear();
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

    private int get(String key, Material m, int what) {
        if (streamer != null) {
            int ready = streamer.find(key);

            if (ready != 0) {
                return ready;
            }

            SEEN.add(key);
            Supplier<Bitmap> source = source(m, what);
            Supplier<Bitmap> early = () -> {
                Bitmap prefetched = PREFETCHED.remove(key);
                return prefetched != null ? prefetched : source.get();
            };
            return streamer.request(key, kind(what), early, resources(m, what));
        }

        Integer known = loaded.get(key);

        if (known == null) {
            try {
                Bitmap ready = PREFETCHED.remove(key);
                SEEN.add(key);

                String ktx2 = TextureStreamer.ktx2(resources(m, what));

                if (ktx2 != null) {
                    known = upload(Ktx2.read(ktx2));
                } else {
                    TextureData.Kind kind = kind(what);
                    boolean srgb = kind == TextureData.Kind.COLOR || kind == TextureData.Kind.GLOW;
                    known = upload(ready != null ? ready : source(m, what).get(), srgb);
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
        GlError.check("vor Texturladen");
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        int internal = TextureStreamer.internal(data.format, data.srgb);
        boolean decode = data.format != TextureData.RAW && data.format != TextureData.BC7
                && TextureStreamer.BROKEN.contains(internal);

        for (int level = 0; level < data.levels.length; level++) {
            int w = data.levelWidth(level);
            int h = data.levelHeight(level);
            byte[] bytes = decode ? BlockCompress.decode(data.format, data.levels[level], w, h) : data.levels[level];
            ByteBuffer buffer = BufferUtils.createByteBuffer(bytes.length);
            buffer.put(bytes).flip();

            if (data.format == TextureData.RAW || decode) {
                glTexImage2D(GL_TEXTURE_2D, level, data.srgb ? GL_SRGB8_ALPHA8 : GL_RGBA8, w, h, 0, GL_RGBA,
                        GL_UNSIGNED_BYTE, buffer);
                continue;
            }

            glCompressedTexImage2D(GL_TEXTURE_2D, level, internal, w, h, 0, buffer);
            int code = glGetError();

            if (code != GL_NO_ERROR && data.format != TextureData.BC7) {
                if (TextureStreamer.BROKEN.add(internal)) {
                    String note = "Komprimierte Textur 0x" + Integer.toHexString(internal) + " geht auf diesem Treiber nicht ("
                            + GlError.name(code) + "), wird entpackt geladen";
                    System.err.println(note);
                    GpuGuard.log(note);
                }
                glBindTexture(GL_TEXTURE_2D, 0);
                glDeleteTextures(texture);
                glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
                return upload(data);
            } else if (code != GL_NO_ERROR) {
                GpuGuard.fault("Texturladen", GlError.name(code));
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
