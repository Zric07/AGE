package com.example.engine.render;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import org.lwjgl.BufferUtils;

import static org.lwjgl.opengl.GL33.*;

final class TextureStreamer {
    static final int DXT1 = 0x83F0;
    static final int SRGB_DXT1 = 0x8C4C;
    static final int DXT5 = 0x83F3;
    static final int SRGB_DXT5 = 0x8C4F;
    static final int RGTC1 = 0x8DBB;
    static final int RGTC2 = 0x8DBD;
    static final int BPTC = 0x8E8C;
    static final int SRGB_BPTC = 0x8E8D;

    static final long MB = 1024L * 1024L;
    private static final int KEEP_FRAMES = 180;
    static final java.util.Set<Integer> BROKEN = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static boolean zeroBroken;

    static final class Slot {
        final String key;
        final int name;
        final TextureData.Kind kind;
        final Supplier<Bitmap> source;
        final String[] resources;
        volatile TextureData data;
        volatile String error;
        volatile boolean loading;
        int base = -1;
        int wanted;
        long wantedAt = -1000;
        int count;
        int width;
        int height;
        int format;
        boolean srgb;
        long[] sizes = new long[0];
        long resident;
        long lastUsed;
        boolean decoded;

        Slot(String key, int name, TextureData.Kind kind, Supplier<Bitmap> source, String[] resources) {
            this.key = key;
            this.name = name;
            this.kind = kind;
            this.source = source;
            this.resources = resources;
        }
    }

    private final Map<String, Slot> slots = new HashMap<>();
    private final ConcurrentLinkedQueue<Slot> ready = new ConcurrentLinkedQueue<>();
    private final List<Slot> uploading = new ArrayList<>();
    private final TextureCache cache;
    private final boolean compress;
    private final boolean bptc;
    private final float anisotropy;
    private ExecutorService workers;
    private ByteBuffer staging;
    private long budget = 1024L * MB;
    private long perFrame = 24L * MB;
    private long resident;
    private long frame;

    TextureStreamer(TextureCache cache, boolean compress, boolean bptc, float anisotropy) {
        this.cache = cache;
        this.compress = compress;
        this.bptc = bptc;
        this.anisotropy = anisotropy;
    }

    void budget(long bytes) {
        budget = Math.max(bytes, 16L * MB);
    }

    long budget() {
        return budget;
    }

    long resident() {
        return resident;
    }

    int loading() {
        int count = uploading.size();

        for (Slot slot : slots.values()) {
            if (slot.loading) {
                count++;
            }
        }
        return count;
    }

    void settle(long nanos) {
        long end = System.nanoTime() + nanos;
        long saved = perFrame;
        perFrame = Long.MAX_VALUE / 4;

        try {
            update(frame);

            while (loading() > 0 && System.nanoTime() < end) {
                Thread.sleep(1);
                update(frame);
            }
        } catch (InterruptedException stop) {
            Thread.currentThread().interrupt();
        } finally {
            perFrame = saved;
        }
    }

    int size() {
        return slots.size();
    }

    boolean compressing() {
        return compress;
    }

    int request(String key, TextureData.Kind kind, Supplier<Bitmap> source, String... resources) {
        Slot slot = slots.get(key);

        if (slot == null) {
            slot = new Slot(key, placeholder(kind), kind, source, resources);
            slots.put(key, slot);
            schedule(slot);
        }

        slot.lastUsed = frame;
        return slot.name;
    }

    void want(String key, float pixelsPerUv, long now) {
        Slot slot = slots.get(key);

        if (slot == null || slot.width <= 0 || slot.count <= 0) {
            return;
        }

        double exact = Math.log(slot.width / Math.max(pixelsPerUv, 1e-6)) / Math.log(2.0) - 0.5;
        int level = (int) Math.max(0, Math.min(slot.count - 1, Math.floor(exact)));

        if (slot.wantedAt != now) {
            slot.wanted = level;
            slot.wantedAt = now;
        } else {
            slot.wanted = Math.min(slot.wanted, level);
        }
    }

    long saved() {
        long bytes = 0;

        for (Slot slot : slots.values()) {
            for (int level = 0; level < Math.min(slot.base, slot.count); level++) {
                bytes += full(slot, level);
            }
        }
        return bytes;
    }

    private static long full(Slot slot, int level) {
        int w = Math.max(1, slot.width >> level);
        int h = Math.max(1, slot.height >> level);
        long blocks = (long) ((w + 3) / 4) * ((h + 3) / 4);

        switch (slot.format) {
            case BlockCompress.BC1:
            case BlockCompress.BC4:
                return blocks * 8;
            case TextureData.RAW:
                return (long) w * h * 4;
            default:
                return blocks * 16;
        }
    }

    int find(String key) {
        Slot slot = slots.get(key);

        if (slot == null) {
            return 0;
        }
        slot.lastUsed = frame;
        return slot.name;
    }

    void update(long now) {
        frame = now;
        Slot finished;

        while ((finished = ready.poll()) != null) {
            finished.loading = false;

            if (finished.error != null) {
                System.err.println("Textur nicht ladbar: " + finished.key + " (" + finished.error + ")");
                continue;
            }
            if (slots.get(finished.key) == finished && !uploading.contains(finished)) {
                uploading.add(finished);
            }
        }

        long spent = 0;
        Iterator<Slot> it = uploading.iterator();

        while (it.hasNext() && spent < perFrame) {
            Slot slot = it.next();
            spent += uploadSome(slot, perFrame - spent);

            if (slot.base <= slot.wanted || slot.data == null) {
                slot.data = null;
                it.remove();
            }
        }

        evict();
        trim();
        regrow();
    }

    void keepOnly(Set<String> used) {
        Iterator<Map.Entry<String, Slot>> it = slots.entrySet().iterator();

        while (it.hasNext()) {
            Slot slot = it.next().getValue();

            if (!used.contains(slot.key)) {
                resident -= slot.resident;
                uploading.remove(slot);
                glDeleteTextures(slot.name);
                it.remove();
            }
        }
    }

    int forget(String resource) {
        int count = 0;
        Iterator<Map.Entry<String, Slot>> it = slots.entrySet().iterator();

        while (it.hasNext()) {
            Slot slot = it.next().getValue();

            if (Arrays.asList(slot.resources).contains(resource)) {
                resident -= slot.resident;
                uploading.remove(slot);
                glDeleteTextures(slot.name);
                it.remove();
                count++;
            }
        }
        return count;
    }

    void destroy() {
        if (workers != null) {
            workers.shutdownNow();
            workers = null;
        }
        for (Slot slot : slots.values()) {
            glDeleteTextures(slot.name);
        }
        slots.clear();
        uploading.clear();
        resident = 0;
    }

    private void schedule(Slot slot) {
        if (workers == null) {
            workers = Executors.newFixedThreadPool(2, task -> {
                Thread thread = new Thread(task, "Texturladen");
                thread.setDaemon(true);
                thread.setPriority(Thread.NORM_PRIORITY - 1);
                return thread;
            });
        }

        slot.loading = true;
        workers.submit(() -> {
            try {
                slot.data = prepare(slot);
            } catch (Throwable failure) {
                slot.error = String.valueOf(failure.getMessage());
            }
            ready.add(slot);
        });
    }

    private TextureData prepare(Slot slot) {
        String ktx2 = ktx2(slot.resources);

        if (ktx2 != null) {
            return Ktx2.read(ktx2);
        }

        String fingerprint = TextureCache.fingerprint(slot.key, slot.kind, compress, slot.resources);
        TextureData cached = cache == null ? null : cache.load(fingerprint);

        if (cached != null) {
            return cached;
        }

        TextureData made = TextureData.prepare(slot.source.get(), slot.kind, compress);

        if (cache != null) {
            cache.save(fingerprint, made);
        }
        return made;
    }

    private long uploadSome(Slot slot, long allowance) {
        TextureData data = slot.data;

        if (data == null) {
            return 0;
        }

        if (data.format == TextureData.BC7 && !bptc) {
            slot.error = "BC7 braucht OpenGL 4.2";
            System.err.println("Textur nicht ladbar: " + slot.key + " (BC7 braucht OpenGL 4.2)");
            slot.data = null;
            return 0;
        }

        if (slot.base < 0 || slot.count != data.levels.length) {
            slot.count = data.levels.length;
            slot.width = data.width;
            slot.height = data.height;
            slot.format = data.format;
            slot.srgb = data.srgb;
            slot.sizes = new long[slot.count];
            slot.base = slot.count;
        }

        long spent = 0;
        GlError.check("vor Texturladen");
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, slot.name);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        int internal = internal(data.format, data.srgb);

        if (data.format != TextureData.RAW && data.format != TextureData.BC7 && BROKEN.contains(internal)) {
            slot.decoded = true;
        }

        while (slot.base > slot.wanted && (spent == 0 || spent + data.levels[slot.base - 1].length <= allowance)) {
            int level = slot.base - 1;
            byte[] bytes = data.levels[level];
            ByteBuffer buffer = staging(bytes);
            int w = data.levelWidth(level);
            int h = data.levelHeight(level);

            if (data.format == TextureData.RAW) {
                glTexImage2D(GL_TEXTURE_2D, level, data.srgb ? GL_SRGB8_ALPHA8 : GL_RGBA8, w, h, 0, GL_RGBA,
                        GL_UNSIGNED_BYTE, buffer);
            } else if (slot.decoded) {
                glTexImage2D(GL_TEXTURE_2D, level, data.srgb ? GL_SRGB8_ALPHA8 : GL_RGBA8, w, h, 0, GL_RGBA,
                        GL_UNSIGNED_BYTE, staging(BlockCompress.decode(data.format, bytes, w, h)));
            } else {
                glCompressedTexImage2D(GL_TEXTURE_2D, level, internal, w, h, 0, buffer);
                int code = glGetError();

                if (code != GL_NO_ERROR && data.format != TextureData.BC7) {
                    if (BROKEN.add(internal)) {
                        String note = "Komprimierte Textur 0x" + Integer.toHexString(internal) + " geht auf diesem Treiber nicht ("
                                + GlError.name(code) + "), wird entpackt geladen";
                        System.err.println(note);
                        GpuGuard.log(note);
                    }
                    slot.decoded = true;
                    glTexImage2D(GL_TEXTURE_2D, level, data.srgb ? GL_SRGB8_ALPHA8 : GL_RGBA8, w, h, 0, GL_RGBA,
                            GL_UNSIGNED_BYTE, staging(BlockCompress.decode(data.format, bytes, w, h)));

                    for (int done = level + 1; done < slot.count; done++) {
                        if (slot.sizes[done] > 0) {
                            int dw = data.levelWidth(done);
                            int dh = data.levelHeight(done);
                            glTexImage2D(GL_TEXTURE_2D, done, data.srgb ? GL_SRGB8_ALPHA8 : GL_RGBA8, dw, dh, 0, GL_RGBA,
                                    GL_UNSIGNED_BYTE, staging(BlockCompress.decode(data.format, data.levels[done], dw, dh)));
                        }
                    }
                } else if (code != GL_NO_ERROR) {
                    GpuGuard.fault("Texturladen " + slot.key, GlError.name(code));
                }
            }

            slot.sizes[level] = bytes.length;
            slot.resident += bytes.length;
            resident += bytes.length;
            spent += bytes.length;
            slot.base = level;
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_BASE_LEVEL, slot.base);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, slot.count - 1);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        }

        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glBindTexture(GL_TEXTURE_2D, 0);
        return spent;
    }

    private ByteBuffer staging(byte[] bytes) {
        if (staging == null || staging.capacity() < bytes.length) {
            staging = BufferUtils.createByteBuffer(Math.max(bytes.length, 1 << 20));
        }
        staging.clear();
        staging.put(bytes).flip();
        return staging;
    }

    private void evict() {
        if (resident <= budget) {
            return;
        }

        List<Slot> order = new ArrayList<>(slots.values());
        order.sort((a, b) -> Long.compare(a.lastUsed, b.lastUsed));

        for (Slot slot : order) {
            if (resident <= budget * 9 / 10) {
                return;
            }
            if (frame - slot.lastUsed < KEEP_FRAMES || slot.base < 0 || slot.loading || uploading.contains(slot)) {
                continue;
            }

            while (slot.base < slot.count - 3 && resident > budget * 9 / 10) {
                drop(slot);
            }
        }
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    private void trim() {
        int dropped = 0;

        for (Slot slot : slots.values()) {
            if (dropped >= 4) {
                return;
            }
            if (slot.base < 0 || slot.loading || slot.base >= slot.wanted - 1 || frame - slot.wantedAt > 30
                    || uploading.contains(slot)) {
                continue;
            }

            while (slot.base < slot.wanted && slot.base < slot.count - 1) {
                drop(slot);
            }
            dropped++;
        }
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    private void drop(Slot slot) {
        int level = slot.base;
        glBindTexture(GL_TEXTURE_2D, slot.name);
        slot.base = level + 1;
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_BASE_LEVEL, slot.base);

        if (slot.format == TextureData.RAW || slot.decoded) {
            glTexImage2D(GL_TEXTURE_2D, level, slot.srgb ? GL_SRGB8_ALPHA8 : GL_RGBA8, 0, 0, 0, GL_RGBA,
                    GL_UNSIGNED_BYTE, (ByteBuffer) null);
        } else if (!zeroBroken) {
            glCompressedTexImage2D(GL_TEXTURE_2D, level, internal(slot.format, slot.srgb), 0, 0, 0, (ByteBuffer) null);

            if (glGetError() != GL_NO_ERROR) {
                zeroBroken = true;
                GpuGuard.log("Leere komprimierte Stufen gehen auf diesem Treiber nicht, Texturen geben ihren Speicher nur ueber die Grundstufe frei");
            }
        }

        resident -= slot.sizes[level];
        slot.resident -= slot.sizes[level];
        slot.sizes[level] = 0;
    }

    private void regrow() {
        for (Slot slot : slots.values()) {
            if (slot.base > slot.wanted && !slot.loading && slot.data == null && frame - slot.lastUsed < 2
                    && resident < budget * 9 / 10) {
                schedule(slot);
                return;
            }
        }
    }

    private int placeholder(TextureData.Kind kind) {
        int texture = glGenTextures();
        ByteBuffer pixel = BufferUtils.createByteBuffer(4);

        switch (kind) {
            case NORMAL: pixel.put((byte) 128).put((byte) 128).put((byte) 255).put((byte) 255); break;
            case DATA: pixel.put((byte) 255).put((byte) 255).put((byte) 0).put((byte) 255); break;
            case GLOW: pixel.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 255); break;
            default: pixel.put((byte) 200).put((byte) 200).put((byte) 200).put((byte) 255);
        }
        pixel.flip();

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);

        if (anisotropy > 1.0f) {
            glTexParameterf(GL_TEXTURE_2D, 0x84FE, anisotropy);
        }
        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }

    static String ktx2(String... resources) {
        if (resources.length == 0 || resources[0] == null || !resources[0].toLowerCase().endsWith(".ktx2")) {
            return null;
        }
        for (int i = 1; i < resources.length; i++) {
            if (resources[i] != null) {
                return null;
            }
        }
        return resources[0];
    }

    static int internal(int format, boolean srgb) {
        switch (format) {
            case BlockCompress.BC1: return srgb ? SRGB_DXT1 : DXT1;
            case BlockCompress.BC3: return srgb ? SRGB_DXT5 : DXT5;
            case BlockCompress.BC4: return RGTC1;
            case BlockCompress.BC5: return RGTC2;
            case TextureData.BC7: return srgb ? SRGB_BPTC : BPTC;
            default: return srgb ? GL_SRGB8_ALPHA8 : GL_RGBA8;
        }
    }
}
