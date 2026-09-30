package com.example.engine.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.List;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Material;
import com.example.engine.terrain.Heightmap;
import com.example.engine.terrain.Terrain;

import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.*;
import static org.lwjgl.opengl.GL33.*;

final class TerrainRenderer {
    private static final String[] NAME_LAYER_TINT = Shader.names("uLayerTint[", 32);
    private static final String[] NAME_MORPH = Shader.names("uMorph[", 32);
    static final int MOST_NODES = 4096;
    private static final int LAYER_SIZE = 1024;

    private boolean compress;
    private TextureCache cache;

    private int litProgram;
    private int depthProgram;

    private int vao;
    private int gridBuffer;
    private int indexBuffer;
    private int indexCount;
    private final int[] instanceBuffers = new int[2];

    private int ground;
    private int splat;
    private int colors;
    private int normals;
    private int surfaces;

    private Terrain terrain;
    private int version = -1;
    private float low;
    private float scale = 1.0f;

    private final float[] camera = new float[MOST_NODES * 4];
    private final float[] other = new float[MOST_NODES * 4];
    private int cameraCount;
    private final FloatBuffer staging = BufferUtils.createFloatBuffer(MOST_NODES * 4);

    void init(Shader shader) {
        litProgram = shader.load("terrain", "default", "TERRAIN");
        depthProgram = shader.load("terrain", "depth");

        int side = Terrain.GRID + 1;
        float[] grid = new float[side * side * 2];

        for (int j = 0; j < side; j++) {
            for (int i = 0; i < side; i++) {
                grid[(j * side + i) * 2] = (float) i / Terrain.GRID;
                grid[(j * side + i) * 2 + 1] = (float) j / Terrain.GRID;
            }
        }

        int[] indices = new int[Terrain.GRID * Terrain.GRID * 6];
        int at = 0;

        for (int j = 0; j < Terrain.GRID; j++) {
            for (int i = 0; i < Terrain.GRID; i++) {
                int a = j * side + i;
                int b = a + 1;
                int c = a + side;
                int d = c + 1;
                indices[at++] = a;
                indices[at++] = c;
                indices[at++] = d;
                indices[at++] = a;
                indices[at++] = d;
                indices[at++] = b;
            }
        }
        indexCount = at;

        vao = glGenVertexArrays();
        gridBuffer = glGenBuffers();
        indexBuffer = glGenBuffers();
        instanceBuffers[0] = glGenBuffers();
        instanceBuffers[1] = glGenBuffers();

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, gridBuffer);
        glBufferData(GL_ARRAY_BUFFER, grid, GL_STATIC_DRAW);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0L);
        glEnableVertexAttribArray(0);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, indexBuffer);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, GL_STATIC_DRAW);
        glEnableVertexAttribArray(1);
        glVertexAttribDivisor(1, 1);
        glBindVertexArray(0);
    }

    int litProgram() {
        return litProgram;
    }

    int depthProgram() {
        return depthProgram;
    }

    Terrain terrain() {
        return terrain;
    }

    void compress(TextureCache cache) {
        this.compress = true;
        this.cache = cache;
    }

    void prepare(Terrain wanted) {
        if (wanted == terrain && (wanted == null || wanted.version == version)) {
            return;
        }

        boolean fresh = wanted != terrain;
        terrain = wanted;

        if (wanted == null) {
            destroyTextures();
            return;
        }

        version = wanted.version;
        int[] region = wanted.takeDirty();

        if (fresh || ground == 0 || splat == 0 || region == null || !fits(wanted.map, region)) {
            uploadGround(wanted);
        } else {
            uploadRegion(wanted, region);
        }

        if (fresh || colors == 0) {
            uploadLayers(wanted.layers());
        }
    }

    int selectCamera(Vertex eye, Frustum frustum, float reach) {
        cameraCount = terrain == null ? 0 : terrain.select(eye, frustum, camera, reach);
        upload(0, camera, cameraCount);
        return cameraCount;
    }

    int cameraCount() {
        return cameraCount;
    }

    float[] cameraNodes() {
        return camera;
    }

    int selectOther(Vertex eye, Frustum frustum, float reach) {
        int count = terrain == null ? 0 : terrain.select(eye, frustum, other, reach);
        upload(1, other, count);
        return count;
    }

    void bindGround(int groundUnit, int splatUnit) {
        bind(groundUnit, GL_TEXTURE_2D, ground);
        bind(splatUnit, GL_TEXTURE_2D, splat);
    }

    void bindTextures(int groundUnit, int splatUnit, int colorUnit, int normalUnit, int surfaceUnit) {
        bind(groundUnit, GL_TEXTURE_2D, ground);
        bind(splatUnit, GL_TEXTURE_2D, splat);
        bind(colorUnit, GL_TEXTURE_2D_ARRAY, colors);
        bind(normalUnit, GL_TEXTURE_2D_ARRAY, normals);
        bind(surfaceUnit, GL_TEXTURE_2D_ARRAY, surfaces);
    }

    void setUniforms(int program, Vertex eye, Matrix viewProjection) {
        Heightmap map = terrain.map;

        glUniform4f(glGetUniformLocation(program, "uArea"), map.originX, map.originZ, map.extent(), map.size);
        glUniform2f(glGetUniformLocation(program, "uHeightRange"), low, scale);
        glUniform3f(glGetUniformLocation(program, "uEye"), eye.x, eye.y, eye.z);
        glUniformMatrix4fv(glGetUniformLocation(program, "uViewProj"), false, viewProjection.toArray());

        for (int level = 0; level < Terrain.MAX_LEVELS; level++) {
            boolean last = level >= terrain.levels() - 1;
            float start = last ? 1e9f : terrain.morphStart(level);
            float end = last ? 2e9f : terrain.range(level);
            glUniform2f(glGetUniformLocation(program, NAME_MORPH[level]), start, end);
        }

        if (program == litProgram) {
            List<Terrain.Layer> layers = terrain.layers();
            float[] sizes = { 4, 4, 4, 4 };
            float[] rough = { 1, 1, 1, 1 };

            for (int i = 0; i < layers.size(); i++) {
                Material material = layers.get(i).material;
                sizes[i] = layers.get(i).scale;
                rough[i] = material.roughness;
                glUniform3f(glGetUniformLocation(program, NAME_LAYER_TINT[i]),
                        linear(material.albedo.x), linear(material.albedo.y), linear(material.albedo.z));
            }

            glUniform4f(glGetUniformLocation(program, "uLayerScale"), sizes[0], sizes[1], sizes[2], sizes[3]);
            glUniform4f(glGetUniformLocation(program, "uLayerRoughness"), rough[0], rough[1], rough[2], rough[3]);
            glUniform1i(glGetUniformLocation(program, "uLayers"), Math.max(layers.size(), 1));
        }
    }

    void draw(int which, int count) {
        if (count == 0) {
            return;
        }

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, instanceBuffers[which]);
        glVertexAttribPointer(1, 4, GL_FLOAT, false, 0, 0L);
        GlCheck.draw("Gelaende");
        glDrawElementsInstanced(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0L, count);
        GlCheck.after("Gelaende");
        glBindVertexArray(0);
    }

    int triangles(int count) {
        return indexCount / 3 * count;
    }

    void destroy() {
        destroyTextures();
        glDeleteVertexArrays(vao);
        glDeleteBuffers(gridBuffer);
        glDeleteBuffers(indexBuffer);
        glDeleteBuffers(instanceBuffers[0]);
        glDeleteBuffers(instanceBuffers[1]);
        glDeleteProgram(litProgram);
        glDeleteProgram(depthProgram);
    }

    private void upload(int which, float[] data, int count) {
        staging.clear();
        staging.put(data, 0, Math.max(count, 1) * 4).flip();
        glBindBuffer(GL_ARRAY_BUFFER, instanceBuffers[which]);
        glBufferData(GL_ARRAY_BUFFER, staging, GL_STREAM_DRAW);
    }

    private void uploadGround(Terrain wanted) {
        Heightmap map = wanted.map;
        float spread = map.high() - map.low();
        float pad = spread * 0.1f + 0.5f;
        low = map.low() - pad;
        scale = spread + pad * 2.0f;

        ByteBuffer heights = ByteBuffer.allocateDirect(map.size * map.size * 4).order(ByteOrder.nativeOrder());

        for (int k = 0; k < map.size * map.size; k++) {
            int h = Math.round((map.heights[k] - low) / scale * 65535.0f);
            int open = wanted.shade == null ? 65535 : (wanted.shade[k] & 0xFF) * 257;
            heights.putShort((short) h);
            heights.putShort((short) open);
        }
        heights.flip();

        if (ground == 0) {
            ground = glGenTextures();
        }

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, ground);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RG16, map.size, map.size, 0, GL_RG, GL_UNSIGNED_SHORT, heights);
        mirrorLinear();

        ByteBuffer weights = BufferUtils.createByteBuffer(map.size * map.size * 4);

        if (wanted.splat != null) {
            weights.put(wanted.splat).flip();
        } else {
            for (int k = 0; k < map.size * map.size; k++) {
                weights.put((byte) 255).put((byte) 0).put((byte) 0).put((byte) 0);
            }
            weights.flip();
        }

        if (splat == 0) {
            splat = glGenTextures();
        }

        glBindTexture(GL_TEXTURE_2D, splat);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, map.size, map.size, 0, GL_RGBA, GL_UNSIGNED_BYTE, weights);
        mirrorLinear();
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    private boolean fits(Heightmap map, int[] region) {
        for (int j = region[1]; j <= region[3]; j++) {
            for (int i = region[0]; i <= region[2]; i++) {
                float h = map.heights[j * map.size + i];

                if (h < low || h > low + scale) {
                    return false;
                }
            }
        }
        return true;
    }

    private void uploadRegion(Terrain wanted, int[] region) {
        Heightmap map = wanted.map;
        int width = region[2] - region[0] + 1;
        int rows = region[3] - region[1] + 1;
        ByteBuffer heights = BufferUtils.createByteBuffer(width * rows * 4);
        ByteBuffer weights = BufferUtils.createByteBuffer(width * rows * 4);

        for (int j = region[1]; j <= region[3]; j++) {
            for (int i = region[0]; i <= region[2]; i++) {
                int k = j * map.size + i;
                heights.putShort((short) Math.round((map.heights[k] - low) / scale * 65535.0f));
                heights.putShort((short) (wanted.shade == null ? 65535 : (wanted.shade[k] & 0xFF) * 257));

                if (wanted.splat != null) {
                    weights.put(wanted.splat, k * 4, 4);
                } else {
                    weights.put((byte) 255).put((byte) 0).put((byte) 0).put((byte) 0);
                }
            }
        }
        heights.flip();
        weights.flip();

        glActiveTexture(GL_TEXTURE0);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glBindTexture(GL_TEXTURE_2D, ground);
        glTexSubImage2D(GL_TEXTURE_2D, 0, region[0], region[1], width, rows, GL_RG, GL_UNSIGNED_SHORT, heights);
        glBindTexture(GL_TEXTURE_2D, splat);
        glTexSubImage2D(GL_TEXTURE_2D, 0, region[0], region[1], width, rows, GL_RGBA, GL_UNSIGNED_BYTE, weights);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    static final class Layers {
        final Bitmap[] color;
        final Bitmap[] normal;
        final Bitmap[] surface;
        final String[][] sources;
        final int count;
        int size = 64;

        Layers(int count) {
            this.count = count;
            color = new Bitmap[count];
            normal = new Bitmap[count];
            surface = new Bitmap[count];
            sources = new String[count * 3][];
        }
    }

    static Layers gather(List<Terrain.Layer> layers) {
        int count = Math.max(layers.size(), 1);
        Layers all = new Layers(count);
        Bitmap[] color = all.color;
        Bitmap[] normal = all.normal;
        Bitmap[] surface = all.surface;
        String[][] sources = all.sources;
        int size = 64;

        for (int i = 0; i < layers.size(); i++) {
            Material m = layers.get(i).material;
            color[i] = read(m.albedoMap, Bitmap.solid(255, 255, 255, 255));
            normal[i] = read(m.normalMap, Bitmap.solid(128, 128, 255, 255));

            if (m.normalFlipGreen && m.normalMap != null) {
                normal[i] = normal[i].flipGreen();
            }

            Bitmap orm = m.ormMap != null ? read(m.ormMap, null)
                    : Bitmap.pack(read(m.occlusionMap, null), read(m.roughnessMap, null), read(m.metallicMap, null));
            surface[i] = withHeight(orm == null ? Bitmap.solid(255, 255, 255, 255) : orm,
                    read(m.heightMap, null), color[i]);
            size = Math.max(size, Math.max(color[i].width, surface[i].width));
            sources[i] = new String[] { m.albedoMap };
            sources[count + i] = new String[] { m.normalMap, m.normalFlipGreen ? "dx" : "gl" };
            sources[count * 2 + i] = new String[] { m.ormMap, m.occlusionMap, m.roughnessMap, m.metallicMap,
                    m.heightMap, m.heightMap == null ? m.albedoMap : null };
        }

        if (layers.isEmpty()) {
            color[0] = Bitmap.solid(255, 255, 255, 255);
            normal[0] = Bitmap.solid(128, 128, 255, 255);
            surface[0] = Bitmap.solid(255, 255, 0, 128);
        }

        size = Integer.highestOneBit(Math.min(size, LAYER_SIZE));
        all.size = size;
        return all;
    }

    static void bake(List<Terrain.Layer> layers, TextureCache cache) {
        Layers all = gather(layers);
        compressed(all.color, all.size, TextureData.Kind.COLOR, all.sources, 0, cache);
        compressed(all.normal, all.size, TextureData.Kind.NORMAL, all.sources, all.count, cache);
        compressed(all.surface, all.size, TextureData.Kind.DATA, all.sources, all.count * 2, cache);
    }

    private void uploadLayers(List<Terrain.Layer> layers) {
        Layers all = gather(layers);
        int size = all.size;
        int count = all.count;

        destroyLayers();
        if (compress && !layers.isEmpty()) {
            GlError.check("vor Bodentexturen");
            colors = packed(compressed(all.color, size, TextureData.Kind.COLOR, all.sources, 0, cache));
            normals = packed(compressed(all.normal, size, TextureData.Kind.NORMAL, all.sources, count, cache));
            surfaces = packed(compressed(all.surface, size, TextureData.Kind.DATA, all.sources, count * 2, cache));
            int code = glGetError();

            if (code == GL_NO_ERROR) {
                return;
            }

            GlError.drain();
            String note = "Bodentexturen: komprimierte Texturfelder gehen auf diesem Treiber nicht (" + GlError.name(code)
                    + "), werden unkomprimiert geladen";
            System.err.println(note);
            GpuGuard.log(note);
            compress = false;
            destroyLayers();
        }
        colors = array(all.color, size, GL_SRGB8_ALPHA8);
        normals = array(all.normal, size, GL_RGBA8);
        surfaces = array(all.surface, size, GL_RGBA8);
    }

    static Bitmap withHeight(Bitmap orm, Bitmap height, Bitmap color) {
        int w = Math.max(orm.width, color.width);
        int h = Math.max(orm.height, color.height);
        Bitmap base = orm.scaled(w, h);
        Bitmap lift = height != null ? height.scaled(w, h) : color.scaled(w, h);
        byte[] out = base.rgba.clone();
        float low = 255.0f;
        float high = 0.0f;
        float[] values = new float[w * h];

        for (int k = 0; k < w * h; k++) {
            float value = height != null ? (lift.rgba[k * 4] & 0xFF)
                    : 0.3f * (lift.rgba[k * 4] & 0xFF) + 0.59f * (lift.rgba[k * 4 + 1] & 0xFF) + 0.11f * (lift.rgba[k * 4 + 2] & 0xFF);
            values[k] = value;
            low = Math.min(low, value);
            high = Math.max(high, value);
        }

        for (int k = 0; k < w * h; k++) {
            out[k * 4 + 3] = (byte) Math.round((values[k] - low) / Math.max(high - low, 1.0f) * 255.0f);
        }
        return new Bitmap(w, h, out);
    }

    private static Bitmap read(String path, Bitmap fallback) {
        if (path == null) {
            return fallback;
        }

        try {
            return Bitmap.read(path);
        } catch (RuntimeException failure) {
            System.err.println("Bodentextur nicht ladbar: " + path + " (" + failure.getMessage() + ")");
            return fallback;
        }
    }

    static TextureData[] compressed(Bitmap[] images, int size, TextureData.Kind kind, String[][] sources, int from,
            TextureCache cache) {
        TextureData[] layers = new TextureData[images.length];
        Bitmap[] scaled = new Bitmap[images.length];
        int format = kind == TextureData.Kind.NORMAL ? BlockCompress.BC5 : BlockCompress.BC1;

        for (int i = 0; i < images.length; i++) {
            scaled[i] = images[i].scaled(size, size);

            if (kind != TextureData.Kind.NORMAL && !TextureData.opaque(scaled[i])) {
                format = BlockCompress.BC3;
            }
        }

        for (int i = 0; i < images.length; i++) {
            String key = TextureCache.fingerprint("gelaende|" + size + "|" + format, kind, true, sources[from + i]);
            layers[i] = cache == null ? null : cache.load(key);

            if (layers[i] == null) {
                layers[i] = TextureData.prepare(scaled[i], kind, format);

                if (cache != null) {
                    cache.save(key, layers[i]);
                }
            }
        }
        return layers;
    }

    private int packed(TextureData[] layers) {
        int format = layers[0].format;
        int texture = glGenTextures();
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D_ARRAY, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        int internal = TextureStreamer.internal(format, layers[0].srgb);

        for (int level = 0; level < layers[0].levels.length; level++) {
            int bytes = layers[0].levels[level].length;
            ByteBuffer data = BufferUtils.createByteBuffer(bytes * layers.length);

            for (TextureData layer : layers) {
                data.put(layer.levels[level]);
            }
            data.flip();
            glCompressedTexImage3D(GL_TEXTURE_2D_ARRAY, level, internal, layers[0].levelWidth(level),
                    layers[0].levelHeight(level), layers.length, 0, data);
        }

        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAX_LEVEL, layers[0].levels.length - 1);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_REPEAT);

        if (GL.getCapabilities().GL_EXT_texture_filter_anisotropic) {
            glTexParameterf(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAX_ANISOTROPY_EXT,
                    Math.min(glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT), 8.0f));
        }

        glBindTexture(GL_TEXTURE_2D_ARRAY, 0);
        return texture;
    }

    private static int array(Bitmap[] images, int size, int format) {
        int texture = glGenTextures();
        ByteBuffer data = BufferUtils.createByteBuffer(size * size * 4);

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D_ARRAY, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexImage3D(GL_TEXTURE_2D_ARRAY, 0, format, size, size, images.length, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);

        for (int layer = 0; layer < images.length; layer++) {
            data.clear();
            data.put(images[layer].scaled(size, size).rgba).flip();
            glTexSubImage3D(GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer, size, size, 1, GL_RGBA, GL_UNSIGNED_BYTE, data);
        }

        glGenerateMipmap(GL_TEXTURE_2D_ARRAY);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_REPEAT);

        if (GL.getCapabilities().GL_EXT_texture_filter_anisotropic) {
            glTexParameterf(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAX_ANISOTROPY_EXT,
                    Math.min(glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT), 8.0f));
        }

        glBindTexture(GL_TEXTURE_2D_ARRAY, 0);
        return texture;
    }

    private static void mirrorLinear() {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_MIRRORED_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_MIRRORED_REPEAT);
    }

    private static void bind(int unit, int type, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(type, texture);
    }

    private static float linear(float value) {
        return (float) Math.pow(value, 2.2);
    }

    private void destroyLayers() {
        glDeleteTextures(colors);
        glDeleteTextures(normals);
        glDeleteTextures(surfaces);
        colors = 0;
        normals = 0;
        surfaces = 0;
    }

    private void destroyTextures() {
        destroyLayers();
        glDeleteTextures(ground);
        glDeleteTextures(splat);
        ground = 0;
        splat = 0;
        version = -1;
    }
}
