package com.example.engine.mesh;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.example.engine.assets.Baked;
import com.example.engine.assets.Resources;
import com.example.engine.jobs.Jobs;
import com.example.engine.math.Vertex;
import com.example.engine.render.Modern;

import static org.lwjgl.opengl.GL33.*;

public class Mesh {
    public static final int STRIDE = 12;
    public static final int INSTANCE_FLOATS = 28;
    public static final int MAX_LEVELS = 5;
    private static final int PLAIN = 8;
    private static final int LOD_TRIANGLES = 96;
    private static final int CACHE_TRIANGLES = 4096;
    private static final int LOD_VERSION = 1;
    private static final AtomicInteger NEXT = new AtomicInteger();

    public final int id = NEXT.incrementAndGet();
    public boolean shared;
    public final float[] verts;
    public final int[] indices;

    public float[] boneIndex;
    public float[] boneWeight;
    public float[][] morphs;
    public float[][] morphNormals;
    public String[] morphNames;
    private int morphBuffer;
    private int morphTexture;

    private int vao;
    private int vbo;
    private int ebo;
    private int skinBuffer;
    private float radius = -1.0f;
    private Vertex center;
    private Vertex low;
    private Vertex high;

    private boolean dynamic;
    private int[] all;
    private int[] levelStart;
    private int[] levelCount;
    private float[] levelError;

    public Mesh(float[] verts, int[] indices) {
        this.verts = verts;
        this.indices = indices;
    }

    public static Mesh build(float[] plain, int[] indices, boolean smoothNormals) {
        int count = plain.length / PLAIN;
        float[] verts = new float[count * STRIDE];

        for (int i = 0; i < count; i++) {
            System.arraycopy(plain, i * PLAIN, verts, i * STRIDE, PLAIN);
        }

        Mesh mesh = new Mesh(verts, indices);

        if (smoothNormals) {
            mesh.smoothNormals();
        }
        mesh.tangents();
        return mesh;
    }

    public Vertex center() {
        bounds();
        return center;
    }

    public float radius() {
        bounds();
        return radius;
    }

    public Vertex low() {
        bounds();
        return low;
    }

    public Vertex high() {
        bounds();
        return high;
    }

    public int levels() {
        detail();
        return levelStart.length;
    }

    public float error(int level) {
        detail();
        return levelError[level];
    }

    public int triangles(int level) {
        detail();
        return levelCount[level] / 3;
    }

    public int level(float allowed) {
        detail();

        for (int level = levelStart.length - 1; level > 0; level--) {
            if (levelError[level] <= allowed) {
                return level;
            }
        }
        return 0;
    }

    public int[] allIndices() {
        detail();
        return all;
    }

    public int firstIndex(int level) {
        detail();
        return levelStart[level];
    }

    public static void prepare(List<Mesh> meshes) {
        Jobs.parallel(meshes.size(), 1, (from, to) -> {
            for (int i = from; i < to; i++) {
                meshes.get(i).detail();
            }
        });
    }

    private void detail() {
        if (all != null) {
            return;
        }

        String name = indices.length / 3 >= CACHE_TRIANGLES ? lodName() : null;

        if (name != null && readLevels(Baked.find("lod", name))) {
            return;
        }

        simplify();

        if (name != null) {
            Baked.keep("lod", name, writeLevels());
        }
    }

    private void simplify() {
        List<int[]> chain = new ArrayList<>();
        List<Float> errors = new ArrayList<>();
        int[] current = indices;
        float error = 0.0f;

        chain.add(indices);
        errors.add(0.0f);

        while (chain.size() < MAX_LEVELS && current.length / 3 >= LOD_TRIANGLES) {
            float[] step = new float[1];
            int wanted = current.length / 6 * 3;
            int[] next = Simplify.run(verts, current, wanted, radius() * 0.5f, step);

            if (next.length > current.length * 0.8f) {
                break;
            }

            error += step[0];
            chain.add(next);
            errors.add(error);
            current = next;
        }

        int total = 0;

        for (int[] level : chain) {
            total += level.length;
        }

        int[] joined = new int[total];
        int[] starts = new int[chain.size()];
        int[] counts = new int[chain.size()];
        float[] limits = new float[chain.size()];
        int at = 0;

        for (int i = 0; i < chain.size(); i++) {
            starts[i] = at;
            counts[i] = chain.get(i).length;
            limits[i] = errors.get(i);
            System.arraycopy(chain.get(i), 0, joined, at, counts[i]);
            at += counts[i];
        }

        levelStart = starts;
        levelCount = counts;
        levelError = limits;
        all = joined;
    }

    private String lodName() {
        long hash = 0xcbf29ce484222325L ^ LOD_VERSION;

        for (float value : verts) {
            hash = (hash ^ Float.floatToIntBits(value)) * 0x100000001b3L;
        }
        for (int index : indices) {
            hash = (hash ^ index) * 0x100000001b3L;
        }
        return String.format("%016x-%d-%d.lod", hash, verts.length, indices.length);
    }

    private byte[] writeLevels() {
        ByteBuffer out = ByteBuffer.allocate(8 + levelStart.length * 8 + all.length * 4);
        out.putInt(levelStart.length);
        out.putInt(all.length);

        for (int i = 0; i < levelStart.length; i++) {
            out.putInt(levelCount[i]);
            out.putFloat(levelError[i]);
        }
        out.asIntBuffer().put(all);
        return out.array();
    }

    private boolean readLevels(byte[] data) {
        if (data == null || data.length < 8) {
            return false;
        }

        ByteBuffer in = ByteBuffer.wrap(data);
        int levels = in.getInt();
        int total = in.getInt();

        if (levels < 1 || levels > MAX_LEVELS || total < indices.length || data.length != 8 + levels * 8 + total * 4) {
            return false;
        }

        int[] starts = new int[levels];
        int[] counts = new int[levels];
        float[] limits = new float[levels];
        int at = 0;

        for (int i = 0; i < levels; i++) {
            starts[i] = at;
            counts[i] = in.getInt();
            limits[i] = in.getFloat();
            at += counts[i];
        }

        if (at != total) {
            return false;
        }

        int[] joined = new int[total];
        in.asIntBuffer().get(joined);
        levelStart = starts;
        levelCount = counts;
        levelError = limits;
        all = joined;
        return true;
    }

    private void bounds() {
        if (center != null) {
            return;
        }

        float[] low = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] high = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };

        for (int i = 0; i < verts.length; i += STRIDE) {
            for (int d = 0; d < 3; d++) {
                low[d] = Math.min(low[d], verts[i + d]);
                high[d] = Math.max(high[d], verts[i + d]);
            }
        }

        if (verts.length == 0) {
            center = new Vertex();
            this.low = new Vertex();
            this.high = new Vertex();
            radius = 0.0f;
            return;
        }

        this.low = new Vertex(low[0], low[1], low[2]);
        this.high = new Vertex(high[0], high[1], high[2]);
        center = new Vertex((low[0] + high[0]) * 0.5f, (low[1] + high[1]) * 0.5f, (low[2] + high[2]) * 0.5f);
        float longest = 0.0f;

        for (int i = 0; i < verts.length; i += STRIDE) {
            float x = verts[i] - center.x, y = verts[i + 1] - center.y, z = verts[i + 2] - center.z;
            longest = Math.max(longest, x * x + y * y + z * z);
        }
        radius = (float) Math.sqrt(longest);
    }

    public void draw(int level, int instances, int buffer, int first) {
        drawAt(level, instances, buffer, (long) first * INSTANCE_FLOATS * Float.BYTES);
    }

    public void drawAt(int level, int instances, int buffer, long offset) {
        bindInstances(buffer, offset);
        com.example.engine.render.GlCheck.draw("Objekt");
        glDrawElementsInstanced(GL_TRIANGLES, levelCount[level], GL_UNSIGNED_INT,
                (long) levelStart[level] * Integer.BYTES, instances);
        com.example.engine.render.GlCheck.after("Objekt");
    }

    public void drawIndirect(int buffer, long offset, long command) {
        bindInstances(buffer, offset);
        com.example.engine.render.GlCheck.draw("Objekt indirekt");
        Modern.drawElementsIndirect(command);
        com.example.engine.render.GlCheck.after("Objekt indirekt");
    }

    private void bindInstances(int buffer, long offset) {
        if (vao == 0) {
            upload();
        }

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, buffer);

        for (int i = 0; i < 7; i++) {
            glVertexAttribPointer(6 + i, 4, GL_FLOAT, false, INSTANCE_FLOATS * Float.BYTES,
                    offset + i * 4L * Float.BYTES);
        }
    }

    public Mesh morph(String[] names, float[][] positions, float[][] normals) {
        morphNames = names;
        morphs = positions;
        morphNormals = normals;
        return this;
    }

    public int morphCount() {
        return morphs == null ? 0 : morphs.length;
    }

    public int vertexCount() {
        return verts.length / STRIDE;
    }

    public int morphIndex(String name) {
        for (int i = 0; morphNames != null && i < morphNames.length; i++) {
            if (morphNames[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    public int morphTexture() {
        if (morphTexture == 0 && morphs != null) {
            int count = vertexCount();
            float[] data = new float[morphs.length * count * 8];

            for (int t = 0; t < morphs.length; t++) {
                for (int v = 0; v < count; v++) {
                    int o = (t * count + v) * 8;
                    System.arraycopy(morphs[t], v * 3, data, o, 3);

                    if (morphNormals != null && morphNormals[t] != null) {
                        System.arraycopy(morphNormals[t], v * 3, data, o + 4, 3);
                    }
                }
            }

            morphBuffer = glGenBuffers();
            glBindBuffer(GL_TEXTURE_BUFFER, morphBuffer);
            glBufferData(GL_TEXTURE_BUFFER, data, GL_STATIC_DRAW);
            morphTexture = glGenTextures();
            glBindTexture(GL_TEXTURE_BUFFER, morphTexture);
            glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA32F, morphBuffer);
            glBindTexture(GL_TEXTURE_BUFFER, 0);
            glBindBuffer(GL_TEXTURE_BUFFER, 0);
        }
        return morphTexture;
    }

    public boolean skinned() {
        return boneIndex != null && boneWeight != null;
    }

    public Mesh skin(float[] boneIndex, float[] boneWeight) {
        int count = verts.length / STRIDE;
        int per = count == 0 ? 4 : boneIndex.length / count;

        this.boneIndex = new float[count * 4];
        this.boneWeight = new float[count * 4];

        for (int v = 0; v < count; v++) {
            float sum = 0.0f;

            for (int k = 0; k < Math.min(per, 4); k++) {
                this.boneIndex[v * 4 + k] = boneIndex[v * per + k];
                this.boneWeight[v * 4 + k] = boneWeight[v * per + k];
                sum += boneWeight[v * per + k];
            }
            for (int k = 0; k < 4 && sum > 0.0f; k++) {
                this.boneWeight[v * 4 + k] /= sum;
            }
            if (sum <= 0.0f) {
                this.boneWeight[v * 4] = 1.0f;
            }
        }
        return this;
    }

    public void destroy() {
        if (vao == 0) {
            return;
        }

        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
        glDeleteBuffers(ebo);

        if (skinBuffer != 0) {
            glDeleteBuffers(skinBuffer);
        }
        if (morphTexture != 0) {
            glDeleteTextures(morphTexture);
            glDeleteBuffers(morphBuffer);
            morphTexture = 0;
            morphBuffer = 0;
        }

        vao = 0;
        vbo = 0;
        ebo = 0;
        skinBuffer = 0;
    }

    public Mesh dynamic() {
        dynamic = true;
        return this;
    }

    public boolean isDynamic() {
        return dynamic;
    }

    public void reshape() {
        smoothNormals();
        refresh();
    }

    public void refresh() {
        tangents();
        center = null;
        radius = -1.0f;

        if (vbo != 0) {
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferSubData(GL_ARRAY_BUFFER, 0, verts);
            glBindBuffer(GL_ARRAY_BUFFER, 0);
        }
    }

    private void upload() {
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        ebo = glGenBuffers();

        glBindVertexArray(vao);

        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, verts, dynamic ? GL_DYNAMIC_DRAW : GL_STATIC_DRAW);

        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, allIndices(), GL_STATIC_DRAW);

        int stride = STRIDE * Float.BYTES;

        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0L);
        glVertexAttribPointer(1, 3, GL_FLOAT, false, stride, 3L * Float.BYTES);
        glVertexAttribPointer(2, 2, GL_FLOAT, false, stride, 6L * Float.BYTES);
        glVertexAttribPointer(3, 4, GL_FLOAT, false, stride, 8L * Float.BYTES);

        for (int i = 0; i < 4; i++) {
            glEnableVertexAttribArray(i);
        }

        for (int i = 6; i < 13; i++) {
            glEnableVertexAttribArray(i);
            glVertexAttribDivisor(i, 1);
        }

        if (skinned()) {
            int count = verts.length / STRIDE;
            float[] skin = new float[count * 8];

            for (int i = 0; i < count; i++) {
                System.arraycopy(boneIndex, i * 4, skin, i * 8, 4);
                System.arraycopy(boneWeight, i * 4, skin, i * 8 + 4, 4);
            }

            skinBuffer = glGenBuffers();
            glBindBuffer(GL_ARRAY_BUFFER, skinBuffer);
            glBufferData(GL_ARRAY_BUFFER, skin, GL_STATIC_DRAW);
            glVertexAttribPointer(4, 4, GL_FLOAT, false, 8 * Float.BYTES, 0L);
            glVertexAttribPointer(5, 4, GL_FLOAT, false, 8 * Float.BYTES, 4L * Float.BYTES);
            glEnableVertexAttribArray(4);
            glEnableVertexAttribArray(5);
        }

        glBindVertexArray(0);
    }

    public static Mesh sphere(int stacks, int slices) {
        Builder b = new Builder();

        for (int i = 0; i <= stacks; i++) {
            float phi = (float) (Math.PI * i / stacks);
            float y = (float) Math.cos(phi);
            float r = (float) Math.sin(phi);

            for (int j = 0; j <= slices; j++) {
                float theta = (float) (2.0 * Math.PI * j / slices);
                float x = r * (float) Math.cos(theta);
                float z = r * (float) Math.sin(theta);

                b.vertex(x, y, z, x, y, z, 1.0f - (float) j / slices, 1.0f - (float) i / stacks);
            }
        }

        b.grid(stacks, slices, true);
        return b.mesh();
    }

    public static Mesh roundedCube(float size, float radius, int segments) {
        float[][] normal = { {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1} };
        float[][] across = { {0, 0, -1}, {0, 0, 1}, {1, 0, 0}, {1, 0, 0}, {1, 0, 0}, {-1, 0, 0} };
        float[][] up = { {0, 1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {0, 1, 0}, {0, 1, 0} };

        float half = size * 0.5f;
        float flat = half - radius;
        float[] steps = cubeSteps(half, radius, segments);
        int count = steps.length - 1;
        Builder b = new Builder();

        for (int f = 0; f < 6; f++) {
            int base = b.count();

            for (int j = 0; j <= count; j++) {
                for (int i = 0; i <= count; i++) {
                    float u = steps[i];
                    float w = steps[j];

                    float px = normal[f][0] * half + across[f][0] * u + up[f][0] * w;
                    float py = normal[f][1] * half + across[f][1] * u + up[f][1] * w;
                    float pz = normal[f][2] * half + across[f][2] * u + up[f][2] * w;

                    float ix = clamp(px, -flat, flat);
                    float iy = clamp(py, -flat, flat);
                    float iz = clamp(pz, -flat, flat);

                    float nx = px - ix;
                    float ny = py - iy;
                    float nz = pz - iz;
                    float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

                    if (length < 1e-8f) {
                        nx = normal[f][0];
                        ny = normal[f][1];
                        nz = normal[f][2];
                        length = 1.0f;
                    }

                    nx /= length;
                    ny /= length;
                    nz /= length;

                    b.vertex(ix + nx * radius, iy + ny * radius, iz + nz * radius, nx, ny, nz,
                            (u + half) / size, (w + half) / size);
                }
            }

            b.grid(base, count, count, true);
        }

        return b.mesh();
    }

    private static float[] cubeSteps(float half, float radius, int segments) {
        int inner = Math.max(segments, 1);

        if (radius <= 1e-6f) {
            float[] steps = new float[inner + 1];

            for (int i = 0; i <= inner; i++) {
                steps[i] = -half + 2.0f * half * i / inner;
            }
            return steps;
        }

        int bevel = Math.max(segments, 2);
        float flat = half - radius;
        float[] steps = new float[bevel * 2 + inner + 1];
        int k = 0;

        for (int i = 0; i < bevel; i++) {
            steps[k++] = -half + radius * i / bevel;
        }
        for (int i = 0; i <= inner; i++) {
            steps[k++] = -flat + 2.0f * flat * i / inner;
        }
        for (int i = 1; i <= bevel; i++) {
            steps[k++] = flat + radius * i / bevel;
        }
        return steps;
    }

    public static Mesh capsule(float length, float radius, int segments, int rings) {
        Builder b = new Builder();
        float half = length * 0.5f;

        for (int i = 0; i <= rings; i++) {
            float t = (float) i / rings;
            float centre;
            float angle;

            if (t < 0.25f) {
                centre = -half;
                angle = (t / 0.25f - 1.0f) * (float) Math.PI * 0.5f;
            } else if (t > 0.75f) {
                centre = half;
                angle = (t - 0.75f) / 0.25f * (float) Math.PI * 0.5f;
            } else {
                centre = -half + length * (t - 0.25f) / 0.5f;
                angle = 0.0f;
            }

            float ring = (float) Math.cos(angle);
            float ny = (float) Math.sin(angle);

            for (int j = 0; j <= segments; j++) {
                float theta = (float) (2.0 * Math.PI * j / segments);
                float cos = (float) Math.cos(theta);
                float sin = (float) Math.sin(theta);

                b.vertex(radius * ring * cos, centre + radius * ny, radius * ring * sin,
                        ring * cos, ny, ring * sin, 1.0f - (float) j / segments, t);
            }
        }

        b.grid(rings, segments, false);
        return b.mesh();
    }

    public static Mesh cube() {
        return roundedCube(1.0f, 0.0f, 1);
    }

    public static Mesh plane(int divs, float size) {
        Builder b = new Builder();
        float step = size * 2.0f / divs;

        for (int z = 0; z <= divs; z++) {
            for (int x = 0; x <= divs; x++) {
                float fx = -size + x * step;
                float fz = -size + z * step;

                b.vertex(fx, 0.0f, fz, 0.0f, 1.0f, 0.0f, (float) x / divs, 1.0f - (float) z / divs);
            }
        }

        b.grid(divs, divs, false);
        return b.mesh();
    }

    public static Mesh loadObj(String classpathResource) {
        List<float[]> positions = new ArrayList<>();
        List<float[]> uvs = new ArrayList<>();
        List<float[]> normals = new ArrayList<>();
        Map<String, Integer> known = new HashMap<>();
        Builder b = new Builder();

        try (InputStream in = Resources.open(classpathResource)) {
            if (in == null) {
                throw new RuntimeException("OBJ nicht gefunden: " + classpathResource);
            }

            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;

            while ((line = reader.readLine()) != null) {
                String[] part = line.trim().split("\\s+");

                switch (part[0]) {
                    case "v" -> positions.add(floats(part, 3));
                    case "vt" -> uvs.add(floats(part, 2));
                    case "vn" -> normals.add(floats(part, 3));
                    case "f" -> {
                        int[] corner = new int[part.length - 1];

                        for (int i = 1; i < part.length; i++) {
                            corner[i - 1] = known.computeIfAbsent(part[i],
                                    token -> objVertex(token, positions, uvs, normals, b));
                        }
                        for (int i = 1; i < corner.length - 1; i++) {
                            b.triangle(corner[0], corner[i], corner[i + 1]);
                        }
                    }
                    default -> {
                    }
                }
            }
        } catch (IOException | RuntimeException failure) {
            throw new RuntimeException("OBJ nicht lesbar: " + classpathResource + " (" + failure.getMessage() + ")", failure);
        }

        return Mesh.build(b.plain(), b.indices(), normals.isEmpty());
    }

    private static float[] floats(String[] part, int count) {
        float[] values = new float[count];

        for (int i = 0; i < count && i + 1 < part.length; i++) {
            values[i] = Float.parseFloat(part[i + 1]);
        }
        return values;
    }

    private static int objVertex(String token, List<float[]> positions, List<float[]> uvs,
                                 List<float[]> normals, Builder b) {
        String[] index = token.split("/", -1);

        float[] p = positions.get(objIndex(index[0], positions.size()));
        float[] t = index.length > 1 && !index[1].isEmpty() ? uvs.get(objIndex(index[1], uvs.size())) : new float[2];
        float[] n = index.length > 2 && !index[2].isEmpty()
                ? normals.get(objIndex(index[2], normals.size())) : new float[] { 0, 1, 0 };

        b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], t[0], t[1]);
        return b.count() - 1;
    }

    private static int objIndex(String text, int size) {
        int value = Integer.parseInt(text);
        return value > 0 ? value - 1 : size + value;
    }

    private void smoothNormals() {
        int count = verts.length / STRIDE;
        float[] sum = new float[count * 3];

        for (int i = 0; i + 2 < indices.length; i += 3) {
            int a = indices[i] * STRIDE;
            int b = indices[i + 1] * STRIDE;
            int c = indices[i + 2] * STRIDE;

            float x1 = verts[b] - verts[a], y1 = verts[b + 1] - verts[a + 1], z1 = verts[b + 2] - verts[a + 2];
            float x2 = verts[c] - verts[a], y2 = verts[c + 1] - verts[a + 1], z2 = verts[c + 2] - verts[a + 2];

            float nx = y1 * z2 - z1 * y2;
            float ny = z1 * x2 - x1 * z2;
            float nz = x1 * y2 - y1 * x2;

            for (int k = 0; k < 3; k++) {
                int v = indices[i + k] * 3;
                sum[v] += nx;
                sum[v + 1] += ny;
                sum[v + 2] += nz;
            }
        }

        for (int v = 0; v < count; v++) {
            float length = (float) Math.sqrt(sum[v * 3] * sum[v * 3] + sum[v * 3 + 1] * sum[v * 3 + 1]
                    + sum[v * 3 + 2] * sum[v * 3 + 2]);
            boolean valid = length > 1e-8f;

            verts[v * STRIDE + 3] = valid ? sum[v * 3] / length : 0.0f;
            verts[v * STRIDE + 4] = valid ? sum[v * 3 + 1] / length : 1.0f;
            verts[v * STRIDE + 5] = valid ? sum[v * 3 + 2] / length : 0.0f;
        }
    }

    private void tangents() {
        int count = verts.length / STRIDE;
        float[] tan = new float[count * 3];
        float[] bit = new float[count * 3];

        for (int i = 0; i + 2 < indices.length; i += 3) {
            int a = indices[i] * STRIDE;
            int b = indices[i + 1] * STRIDE;
            int c = indices[i + 2] * STRIDE;

            float x1 = verts[b] - verts[a], y1 = verts[b + 1] - verts[a + 1], z1 = verts[b + 2] - verts[a + 2];
            float x2 = verts[c] - verts[a], y2 = verts[c + 1] - verts[a + 1], z2 = verts[c + 2] - verts[a + 2];
            float s1 = verts[b + 6] - verts[a + 6], t1 = verts[b + 7] - verts[a + 7];
            float s2 = verts[c + 6] - verts[a + 6], t2 = verts[c + 7] - verts[a + 7];

            float area = s1 * t2 - s2 * t1;

            if (Math.abs(area) < 1e-12f) {
                continue;
            }

            float r = 1.0f / area;
            float[] t = { (x1 * t2 - x2 * t1) * r, (y1 * t2 - y2 * t1) * r, (z1 * t2 - z2 * t1) * r };
            float[] s = { (x2 * s1 - x1 * s2) * r, (y2 * s1 - y1 * s2) * r, (z2 * s1 - z1 * s2) * r };

            for (int k = 0; k < 3; k++) {
                int v = indices[i + k] * 3;

                for (int d = 0; d < 3; d++) {
                    tan[v + d] += t[d];
                    bit[v + d] += s[d];
                }
            }
        }

        for (int v = 0; v < count; v++) {
            int o = v * STRIDE;
            float nx = verts[o + 3], ny = verts[o + 4], nz = verts[o + 5];
            float tx = tan[v * 3], ty = tan[v * 3 + 1], tz = tan[v * 3 + 2];

            float along = nx * tx + ny * ty + nz * tz;
            tx -= nx * along;
            ty -= ny * along;
            tz -= nz * along;

            float length = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);

            if (length < 1e-8f) {
                float[] any = Math.abs(ny) < 0.99f ? new float[] { 0, 1, 0 } : new float[] { 1, 0, 0 };
                tx = any[1] * nz - any[2] * ny;
                ty = any[2] * nx - any[0] * nz;
                tz = any[0] * ny - any[1] * nx;
                length = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            }

            tx /= length;
            ty /= length;
            tz /= length;

            float cx = ny * tz - nz * ty;
            float cy = nz * tx - nx * tz;
            float cz = nx * ty - ny * tx;
            float hand = cx * bit[v * 3] + cy * bit[v * 3 + 1] + cz * bit[v * 3 + 2] < 0.0f ? -1.0f : 1.0f;

            verts[o + 8] = tx;
            verts[o + 9] = ty;
            verts[o + 10] = tz;
            verts[o + 11] = hand;
        }
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }

    private static final class Builder {
        private final List<Float> plain = new ArrayList<>();
        private final List<Integer> index = new ArrayList<>();

        void vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            float[] values = { x, y, z, nx, ny, nz, u, v };

            for (float value : values) {
                plain.add(value);
            }
        }

        int count() {
            return plain.size() / PLAIN;
        }

        void triangle(int a, int b, int c) {
            index.add(a);
            index.add(b);
            index.add(c);
        }

        void grid(int rows, int columns, boolean clockwise) {
            grid(0, rows, columns, clockwise);
        }

        void grid(int base, int rows, int columns, boolean clockwise) {
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < columns; c++) {
                    int a = base + r * (columns + 1) + c;
                    int b = a + columns + 1;

                    if (clockwise) {
                        triangle(a, a + 1, b);
                        triangle(a + 1, b + 1, b);
                    } else {
                        triangle(a, b, a + 1);
                        triangle(a + 1, b, b + 1);
                    }
                }
            }
        }

        float[] plain() {
            float[] out = new float[plain.size()];

            for (int i = 0; i < out.length; i++) {
                out[i] = plain.get(i);
            }
            return out;
        }

        int[] indices() {
            int[] out = new int[index.size()];

            for (int i = 0; i < out.length; i++) {
                out[i] = index.get(i);
            }
            return out;
        }

        Mesh mesh() {
            return Mesh.build(plain(), indices(), false);
        }
    }
}
