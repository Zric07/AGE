package com.example.mesh;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.lwjgl.opengl.GL33.*;

public class Mesh {
    public static final int STRIDE = 11;
    public final float[] verts;
    public final int[]   indices;

    private int vao;
    private int vbo;
    private int ebo;
    private int skinBuffer;
    private float radius = -1.0f;

    public float[] boneIndex;
    public float[] boneWeight;

    public Mesh(float[] verts, int[] indices) {
        this.verts   = verts;
        this.indices = indices;
    }

    private void upload() {
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        ebo = glGenBuffers();

        glBindVertexArray(vao);

        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, verts, GL_STATIC_DRAW);

        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, GL_STATIC_DRAW);

        int stride = STRIDE * Float.BYTES;

        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0L);
        glVertexAttribPointer(1, 3, GL_FLOAT, false, stride, 3L * Float.BYTES);
        glVertexAttribPointer(2, 2, GL_FLOAT, false, stride, 6L * Float.BYTES);
        glVertexAttribPointer(3, 3, GL_FLOAT, false, stride, 8L * Float.BYTES);

        for (int i = 0; i < 4; i++) {
            glEnableVertexAttribArray(i);
        }

        if (skinned()) {
            skinBuffer = glGenBuffers();
            glBindBuffer(GL_ARRAY_BUFFER, skinBuffer);

            int count = boneIndex.length / 2;
            float[] skin = new float[count * 4];

            for (int i = 0; i < count; i++) {
                skin[i * 4] = boneIndex[i * 2];
                skin[i * 4 + 1] = boneIndex[i * 2 + 1];
                skin[i * 4 + 2] = boneWeight[i * 2];
                skin[i * 4 + 3] = boneWeight[i * 2 + 1];
            }

            glBufferData(GL_ARRAY_BUFFER, skin, GL_STATIC_DRAW);
            glVertexAttribPointer(4, 4, GL_FLOAT, false, 4 * Float.BYTES, 0L);
            glEnableVertexAttribArray(4);
        }

        glBindVertexArray(0);
    }

    public float radius() {
        if (radius < 0.0f) {
            float longest = 0.0f;

            for (int i = 0; i < verts.length; i += STRIDE) {
                float x = verts[i];
                float y = verts[i + 1];
                float z = verts[i + 2];

                longest = Math.max(longest, x * x + y * y + z * z);
            }

            radius = (float) Math.sqrt(longest);
        }

        return radius;
    }

    public void draw() {
        if (vao == 0) {
            upload();
        }
        glBindVertexArray(vao);
        glDrawElements(GL_TRIANGLES, indices.length, GL_UNSIGNED_INT, 0L);
        glBindVertexArray(0);
    }

    public boolean skinned() {
        return boneIndex != null && boneWeight != null;
    }

    public Mesh skin(float[] boneIndex, float[] boneWeight) {
        this.boneIndex = boneIndex;
        this.boneWeight = boneWeight;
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
            skinBuffer = 0;
        }

        vao = 0;
        vbo = 0;
        ebo = 0;
    }

    private static Mesh pack(List<Float> v, List<Integer> idx) {
        float[] verts = new float[v.size()];
        for (int i = 0; i < verts.length; i++) verts[i] = v.get(i);
        return new Mesh(verts, idx.stream().mapToInt(Integer::intValue).toArray());
    }

    public static Mesh sphere(int stacks, int slices) {
        List<Float> v = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i <= stacks; i++) {
            float phi = (float)(Math.PI * i / stacks);
            float y   = (float)Math.cos(phi), r = (float)Math.sin(phi);
            for (int j = 0; j <= slices; j++) {
                float theta = (float)(2*Math.PI*j/slices);
                float x = r*(float)Math.cos(theta), z = r*(float)Math.sin(theta);
                v.add(x); v.add(y); v.add(z);
                v.add(x); v.add(y); v.add(z);
                v.add((float)j/slices); v.add((float)i/stacks);
                v.add(-(float)Math.sin(theta)); v.add(0f); v.add((float)Math.cos(theta));
            }
        }
        for (int i = 0; i < stacks; i++)
            for (int j = 0; j < slices; j++) {
                int r1=i*(slices+1)+j, r2=r1+(slices+1);
                idx.add(r1); idx.add(r1+1); idx.add(r2);
                idx.add(r1+1); idx.add(r2+1); idx.add(r2);
            }
        return pack(v, idx);
    }

    public static Mesh roundedCube(float size, float radius, int segments) {
        float[][] faceN = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        float[][] faceU = {{0,0,-1},{0,0,1},{1,0,0},{1,0,0},{1,0,0},{-1,0,0}};
        float[][] faceV = {{0,1,0},{0,1,0},{0,0,-1},{0,0,1},{0,1,0},{0,1,0}};

        float half = size * 0.5f;
        float flat = half - radius;
        int side = segments + 1;

        List<Float> v = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();

        for (int f = 0; f < 6; f++) {
            for (int j = 0; j < side; j++) {
                for (int i = 0; i < side; i++) {
                    float u = (float) i / segments * 2.0f - 1.0f;
                    float w = (float) j / segments * 2.0f - 1.0f;

                    float px = faceN[f][0]*half + faceU[f][0]*u*half + faceV[f][0]*w*half;
                    float py = faceN[f][1]*half + faceU[f][1]*u*half + faceV[f][1]*w*half;
                    float pz = faceN[f][2]*half + faceU[f][2]*u*half + faceV[f][2]*w*half;

                    float ix = clamp(px, -flat, flat);
                    float iy = clamp(py, -flat, flat);
                    float iz = clamp(pz, -flat, flat);

                    float nx = px - ix, ny = py - iy, nz = pz - iz;
                    float length = (float) Math.sqrt(nx*nx + ny*ny + nz*nz);
                    if (length < 1e-8f) { nx = faceN[f][0]; ny = faceN[f][1]; nz = faceN[f][2]; length = 1f; }
                    nx /= length; ny /= length; nz /= length;

                    v.add(ix + nx*radius); v.add(iy + ny*radius); v.add(iz + nz*radius);
                    v.add(nx); v.add(ny); v.add(nz);
                    v.add((float) i / segments); v.add((float) j / segments);
                    v.add(0f); v.add(0f); v.add(0f);
                }
            }
        }

        for (int f = 0; f < 6; f++) {
            int base = f * side * side;

            for (int j = 0; j < segments; j++) {
                for (int i = 0; i < segments; i++) {
                    int a = base + j * side + i;
                    int b = a + side;

                    idx.add(a); idx.add(a + 1); idx.add(b);
                    idx.add(a + 1); idx.add(b + 1); idx.add(b);
                }
            }
        }

        Mesh mesh = pack(v, idx);
        computeTangents(mesh);
        return mesh;
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    public static Mesh capsule(float length, float radius, int segments, int rings) {
        List<Float> v = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();

        float half = length * 0.5f;

        for (int i = 0; i <= rings; i++) {
            float t = (float) i / rings;

            float y;
            float r;

            if (t < 0.25f) {
                float k = t / 0.25f;
                y = -half - radius * (float) Math.cos(k * Math.PI * 0.5);
                r = radius * (float) Math.sin(k * Math.PI * 0.5);
            } else if (t > 0.75f) {
                float k = (t - 0.75f) / 0.25f;
                y = half + radius * (float) Math.sin(k * Math.PI * 0.5);
                r = radius * (float) Math.cos(k * Math.PI * 0.5);
            } else {
                y = -half + length * (t - 0.25f) / 0.5f;
                r = radius;
            }

            for (int j = 0; j <= segments; j++) {
                float theta = (float) (2.0 * Math.PI * j / segments);
                float x = r * (float) Math.cos(theta);
                float z = r * (float) Math.sin(theta);

                float nx = (float) Math.cos(theta);
                float nz = (float) Math.sin(theta);
                float ny = t < 0.25f ? -1.0f + t / 0.25f : (t > 0.75f ? (t - 0.75f) / 0.25f : 0.0f);
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

                v.add(x); v.add(y); v.add(z);
                v.add(nx / len); v.add(ny / len); v.add(nz / len);
                v.add((float) j / segments); v.add(t);
                v.add(-nz); v.add(0f); v.add(nx);
            }
        }

        for (int i = 0; i < rings; i++) {
            for (int j = 0; j < segments; j++) {
                int a = i * (segments + 1) + j;
                int b = a + segments + 1;

                idx.add(a); idx.add(a + 1); idx.add(b);
                idx.add(a + 1); idx.add(b + 1); idx.add(b);
            }
        }

        return pack(v, idx);
    }

    public static Mesh cube() {
        float[][] N = {{ 0, 0, 1},{ 0, 0,-1},{ 1, 0, 0},{-1, 0, 0},{ 0, 1, 0},{ 0,-1, 0}};
        float[][] T = {{ 1, 0, 0},{-1, 0, 0},{ 0, 0,-1},{ 0, 0, 1},{ 1, 0, 0},{ 1, 0, 0}};
        float h = 0.5f;
        float[][][] C = {
            {{-h,-h, h},{ h,-h, h},{ h, h, h},{-h, h, h}},
            {{ h,-h,-h},{-h,-h,-h},{-h, h,-h},{ h, h,-h}},
            {{ h,-h, h},{ h,-h,-h},{ h, h,-h},{ h, h, h}},
            {{-h,-h,-h},{-h,-h, h},{-h, h, h},{-h, h,-h}},
            {{-h, h, h},{ h, h, h},{ h, h,-h},{-h, h,-h}},
            {{-h,-h,-h},{ h,-h,-h},{ h,-h, h},{-h,-h, h}},
        };
        float[][] UV = {{0,0},{1,0},{1,1},{0,1}};
        List<Float> v = new ArrayList<>(); List<Integer> idx = new ArrayList<>();
        for (int f = 0; f < 6; f++) {
            int base = f*4;
            for (int i = 0; i < 4; i++) {
                float[] c=C[f][i]; float[] n=N[f]; float[] t=T[f];
                v.add(c[0]);v.add(c[1]);v.add(c[2]);
                v.add(n[0]);v.add(n[1]);v.add(n[2]);
                v.add(UV[i][0]);v.add(UV[i][1]);
                v.add(t[0]);v.add(t[1]);v.add(t[2]);
            }
            idx.add(base);idx.add(base+1);idx.add(base+2);
            idx.add(base);idx.add(base+2);idx.add(base+3);
        }
        return pack(v, idx);
    }

    public static Mesh plane(int divs, float size) {
        List<Float> v = new ArrayList<>(); List<Integer> idx = new ArrayList<>();
        float step = size*2f/divs;
        for (int z=0;z<=divs;z++) for (int x=0;x<=divs;x++) {
            float fx=-size+x*step, fz=-size+z*step;
            v.add(fx);v.add(0f);v.add(fz);
            v.add(0f);v.add(1f);v.add(0f);
            v.add(fx/size*0.5f+0.5f);v.add(fz/size*0.5f+0.5f);
            v.add(1f);v.add(0f);v.add(0f);
        }
        int w=divs+1;
        for (int z=0;z<divs;z++) for (int x=0;x<divs;x++) {
            int tl=z*w+x,tr=tl+1,bl=tl+w,br=bl+1;
            idx.add(tl);idx.add(bl);idx.add(br);
            idx.add(tl);idx.add(br);idx.add(tr);
        }
        return pack(v, idx);
    }

    public static Mesh loadObj(String classpathResource) {
        List<float[]> positions = new ArrayList<>();
        List<float[]> uvs = new ArrayList<>();
        List<float[]> normals = new ArrayList<>();

        List<Float> outVerts = new ArrayList<>();
        List<Integer> outIndices = new ArrayList<>();
        Map<String, Integer> vertexCache = new HashMap<>();

        try (InputStream is = Mesh.class.getResourceAsStream(classpathResource)) {
            if (is == null) {
                throw new RuntimeException("OBJ nicht gefunden im Klassenpfad: " + classpathResource);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;

                String[] parts = line.split("\\s+");
                switch (parts[0]) {
                    case "v" -> positions.add(new float[]{
                            Float.parseFloat(parts[1]), Float.parseFloat(parts[2]), Float.parseFloat(parts[3])});
                    case "vt" -> uvs.add(new float[]{
                            Float.parseFloat(parts[1]), parts.length > 2 ? Float.parseFloat(parts[2]) : 0f});
                    case "vn" -> normals.add(new float[]{
                            Float.parseFloat(parts[1]), Float.parseFloat(parts[2]), Float.parseFloat(parts[3])});
                    case "f" -> {
                        int[] faceIdx = new int[parts.length - 1];
                        for (int i = 1; i < parts.length; i++) {
                            faceIdx[i - 1] = resolveVertex(parts[i], positions, uvs, normals, outVerts, vertexCache);
                        }
                        for (int i = 1; i < faceIdx.length - 1; i++) {
                            outIndices.add(faceIdx[0]);
                            outIndices.add(faceIdx[i]);
                            outIndices.add(faceIdx[i + 1]);
                        }
                    }
                    default -> { }
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Konnte OBJ-Datei nicht laden: " + classpathResource, e);
        }

        boolean hasNormals = !normals.isEmpty();

        float[] va = new float[outVerts.size()];
        for (int i = 0; i < va.length; i++) va[i] = outVerts.get(i);
        int[] ia = outIndices.stream().mapToInt(Integer::intValue).toArray();

        Mesh mesh = new Mesh(va, ia);

        if (!hasNormals) {
            computeSmoothNormals(mesh);
        }
        computeTangents(mesh);
        return mesh;
    }
    private static void computeSmoothNormals(Mesh mesh) {
        int vertCount = mesh.verts.length / STRIDE;
        float[] nx = new float[vertCount], ny = new float[vertCount], nz = new float[vertCount];

        for (int i = 0; i + 2 < mesh.indices.length; i += 3) {
            int i0 = mesh.indices[i], i1 = mesh.indices[i + 1], i2 = mesh.indices[i + 2];
            int b0 = i0 * STRIDE, b1 = i1 * STRIDE, b2 = i2 * STRIDE;

            float x1 = mesh.verts[b1]   - mesh.verts[b0];
            float y1 = mesh.verts[b1+1] - mesh.verts[b0+1];
            float z1 = mesh.verts[b1+2] - mesh.verts[b0+2];
            float x2 = mesh.verts[b2]   - mesh.verts[b0];
            float y2 = mesh.verts[b2+1] - mesh.verts[b0+1];
            float z2 = mesh.verts[b2+2] - mesh.verts[b0+2];

            float fnx = y1 * z2 - z1 * y2;
            float fny = z1 * x2 - x1 * z2;
            float fnz = x1 * y2 - y1 * x2;

            nx[i0] += fnx; ny[i0] += fny; nz[i0] += fnz;
            nx[i1] += fnx; ny[i1] += fny; nz[i1] += fnz;
            nx[i2] += fnx; ny[i2] += fny; nz[i2] += fnz;
        }

        for (int v = 0; v < vertCount; v++) {
            float x = nx[v], y = ny[v], z = nz[v];
            float len = (float) Math.sqrt(x*x + y*y + z*z);
            if (len < 1e-8f) { x = 0f; y = 1f; z = 0f; len = 1f; }
            int base = v * STRIDE;
            mesh.verts[base + 3] = x / len;
            mesh.verts[base + 4] = y / len;
            mesh.verts[base + 5] = z / len;
        }
    }

    private static int resolveVertex(String token, List<float[]> positions, List<float[]> uvs, List<float[]> normals,
                                      List<Float> outVerts, Map<String, Integer> cache) {
        Integer cached = cache.get(token);
        if (cached != null) return cached;

        String[] idx = token.split("/", -1);
        int vi = Integer.parseInt(idx[0]);
        int posIndex = vi > 0 ? vi - 1 : positions.size() + vi;

        int uvIndex = -1;
        if (idx.length > 1 && !idx[1].isEmpty()) {
            int ti = Integer.parseInt(idx[1]);
            uvIndex = ti > 0 ? ti - 1 : uvs.size() + ti;
        }
        int normIndex = -1;
        if (idx.length > 2 && !idx[2].isEmpty()) {
            int ni = Integer.parseInt(idx[2]);
            normIndex = ni > 0 ? ni - 1 : normals.size() + ni;
        }

        float[] pos = positions.get(posIndex);
        float[] uv  = uvIndex   >= 0 ? uvs.get(uvIndex)         : new float[]{0f, 0f};
        float[] nrm = normIndex >= 0 ? normals.get(normIndex)   : new float[]{0f, 1f, 0f};

        int newIndex = outVerts.size() / STRIDE;
        outVerts.add(pos[0]); outVerts.add(pos[1]); outVerts.add(pos[2]);
        outVerts.add(nrm[0]); outVerts.add(nrm[1]); outVerts.add(nrm[2]);
        outVerts.add(uv[0]);  outVerts.add(uv[1]);
        outVerts.add(0f); outVerts.add(0f); outVerts.add(0f);

        cache.put(token, newIndex);
        return newIndex;
    }

    private static void computeTangents(Mesh mesh) {
        int vertCount = mesh.verts.length / STRIDE;
        float[] tanX = new float[vertCount];
        float[] tanY = new float[vertCount];
        float[] tanZ = new float[vertCount];

        for (int i = 0; i + 2 < mesh.indices.length; i += 3) {
            int i0 = mesh.indices[i], i1 = mesh.indices[i + 1], i2 = mesh.indices[i + 2];

            int b0 = i0 * STRIDE, b1 = i1 * STRIDE, b2 = i2 * STRIDE;
            float x1 = mesh.verts[b1]   - mesh.verts[b0];
            float y1 = mesh.verts[b1+1] - mesh.verts[b0+1];
            float z1 = mesh.verts[b1+2] - mesh.verts[b0+2];
            float x2 = mesh.verts[b2]   - mesh.verts[b0];
            float y2 = mesh.verts[b2+1] - mesh.verts[b0+1];
            float z2 = mesh.verts[b2+2] - mesh.verts[b0+2];

            float s1 = mesh.verts[b1+6] - mesh.verts[b0+6];
            float t1 = mesh.verts[b1+7] - mesh.verts[b0+7];
            float s2 = mesh.verts[b2+6] - mesh.verts[b0+6];
            float t2 = mesh.verts[b2+7] - mesh.verts[b0+7];

            float denom = s1 * t2 - s2 * t1;
            float r = Math.abs(denom) < 1e-8f ? 0f : 1f / denom;
            float tx = (x1 * t2 - x2 * t1) * r;
            float ty = (y1 * t2 - y2 * t1) * r;
            float tz = (z1 * t2 - z2 * t1) * r;

            tanX[i0] += tx; tanY[i0] += ty; tanZ[i0] += tz;
            tanX[i1] += tx; tanY[i1] += ty; tanZ[i1] += tz;
            tanX[i2] += tx; tanY[i2] += ty; tanZ[i2] += tz;
        }

        for (int v = 0; v < vertCount; v++) {
            float tx = tanX[v], ty = tanY[v], tz = tanZ[v];
            float len = (float) Math.sqrt(tx*tx + ty*ty + tz*tz);
            if (len < 1e-8f) { tx = 1f; ty = 0f; tz = 0f; len = 1f; }
            int base = v * STRIDE;
            mesh.verts[base + 8]  = tx / len;
            mesh.verts[base + 9]  = ty / len;
            mesh.verts[base + 10] = tz / len;
        }
    }
}