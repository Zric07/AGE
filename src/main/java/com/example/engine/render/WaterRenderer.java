package com.example.engine.render;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.Random;

import org.lwjgl.BufferUtils;

import com.example.engine.math.Vertex;
import com.example.engine.terrain.Noise;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.Water;

import static org.lwjgl.opengl.GL33.*;

final class WaterRenderer {
    private static final String[] NAME_MORPH = Shader.names("uMorph[", 32);
    private static final String[] NAME_WAVES = Shader.names("uWaves[", 32);
    private static final String[] NAME_WAVE_SHAPE = Shader.names("uWaveShape[", 32);
    static final float LEAF = 32.0f;
    static final int MOST_LEVELS = 12;
    static final int MOST_NODES = 2048;
    static final int RIPPLE_SIZE = 256;

    private int program;
    private int vao;
    private int gridBuffer;
    private int indexBuffer;
    private int instanceBuffer;
    private int indexCount;
    private int ripples;

    private final float[] nodes = new float[MOST_NODES * 4];
    private final FloatBuffer staging = BufferUtils.createFloatBuffer(MOST_NODES * 4);
    private final float[] box = new float[6];

    void init(Shader shader) {
        program = shader.load("water", "water");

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
                int c = a + side;
                indices[at++] = a;
                indices[at++] = c;
                indices[at++] = c + 1;
                indices[at++] = a;
                indices[at++] = c + 1;
                indices[at++] = a + 1;
            }
        }
        indexCount = at;

        vao = glGenVertexArrays();
        gridBuffer = glGenBuffers();
        indexBuffer = glGenBuffers();
        instanceBuffer = glGenBuffers();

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

        ripples = uploadRipples(ripples(RIPPLE_SIZE, 11));
    }

    int program() {
        return program;
    }

    int ripples() {
        return ripples;
    }

    static int levels(Water water) {
        float extent = Math.max(water.x2 - water.x1, water.z2 - water.z1);
        int levels = 1;

        while (LEAF * (1 << (levels - 1)) < extent && levels < MOST_LEVELS) {
            levels++;
        }
        return levels;
    }

    static float range(int level) {
        return Terrain.RANGE * LEAF * (1 << level);
    }

    int select(Water water, Vertex eye, Frustum frustum) {
        int top = levels(water) - 1;
        int count = select(water, top, water.x1, water.z1, eye, frustum, 0);

        staging.clear();
        staging.put(nodes, 0, Math.max(count, 1) * 4).flip();
        glBindBuffer(GL_ARRAY_BUFFER, instanceBuffer);
        glBufferData(GL_ARRAY_BUFFER, staging, GL_STREAM_DRAW);
        return count;
    }

    private int select(Water water, int level, float x, float z, Vertex eye, Frustum frustum, int count) {
        float size = LEAF * (1 << level);

        if (x > water.x2 || z > water.z2) {
            return count;
        }

        box[0] = x;
        box[1] = water.height - water.waves * 2.0f - 0.5f;
        box[2] = z;
        box[3] = x + size;
        box[4] = water.height + water.waves * 2.0f + 0.5f;
        box[5] = z + size;

        if (frustum != null && frustum.test(box) == Frustum.OUTSIDE) {
            return count;
        }

        if (level == 0 || Terrain.distance(eye, box) > range(level - 1)) {
            if ((count + 1) * 4 > nodes.length) {
                return count;
            }
            nodes[count * 4] = x;
            nodes[count * 4 + 1] = z;
            nodes[count * 4 + 2] = size;
            nodes[count * 4 + 3] = level;
            return count + 1;
        }

        float half = size * 0.5f;

        for (int k = 0; k < 4; k++) {
            count = select(water, level - 1, x + (k & 1) * half, z + (k >> 1) * half, eye, frustum, count);
        }
        return count;
    }

    void setWaves(Water water, Vertex wind, float time) {
        float heading = (float) Math.atan2(wind.z, wind.x);
        float[] turns = { 0.0f, 0.45f, -0.6f, 1.1f, -1.3f, 0.25f };
        float[] lengths = { 11.3f, 6.7f, 4.1f, 2.9f, 1.9f, 1.3f };
        float[] shares = { 0.45f, 0.3f, 0.2f, 0.13f, 0.09f, 0.06f };
        float scale = Math.max(water.waves / 0.25f, 0.2f);

        for (int i = 0; i < 6; i++) {
            float angle = heading + turns[i];
            float length = lengths[i] * (float) Math.sqrt(scale);
            float amplitude = water.waves * shares[i];
            float k = (float) (2.0 * Math.PI / length);
            float steep = amplitude > 0.0f ? Math.min(0.55f / (k * amplitude * 6.0f), 1.0f) : 0.0f;
            float speed = (float) Math.sqrt(9.81 / k);

            glUniform4f(glGetUniformLocation(program, NAME_WAVES[i]), (float) Math.cos(angle), (float) Math.sin(angle),
                    amplitude, length);
            glUniform4f(glGetUniformLocation(program, NAME_WAVE_SHAPE[i]), steep, speed, 0.0f, 0.0f);
        }

        for (int level = 0; level < MOST_LEVELS; level++) {
            boolean last = level >= levels(water) - 1;
            glUniform2f(glGetUniformLocation(program, NAME_MORPH[level]),
                    last ? 1e9f : range(level) * Terrain.MORPH, last ? 2e9f : range(level));
        }

        glUniform1f(glGetUniformLocation(program, "uHeight"), water.height);
        glUniform1f(glGetUniformLocation(program, "uTime"), time);
        glUniform4f(glGetUniformLocation(program, "uArea"), water.x1, water.z1, water.x2, water.z2);
        glUniform3f(glGetUniformLocation(program, "uColor"), water.color.x, water.color.y, water.color.z);
        glUniform1f(glGetUniformLocation(program, "uClarity"), water.clarity);
        glUniform1f(glGetUniformLocation(program, "uFoam"), water.foam);
        glUniform2f(glGetUniformLocation(program, "uWind"), wind.x * 0.1f, wind.z * 0.1f);
    }

    void draw(int count) {
        if (count == 0) {
            return;
        }

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, instanceBuffer);
        glVertexAttribPointer(1, 4, GL_FLOAT, false, 0, 0L);
        GlCheck.draw("Wasser");
        glDrawElementsInstanced(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0L, count);
        GlCheck.after("Wasser");
        glBindVertexArray(0);
    }

    int triangles(int count) {
        return indexCount / 3 * count;
    }

    void destroy() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(gridBuffer);
        glDeleteBuffers(indexBuffer);
        glDeleteBuffers(instanceBuffer);
        glDeleteTextures(ripples);
        glDeleteProgram(program);
    }

    static byte[] ripples(int size, long seed) {
        Random random = new Random(seed);
        int waves = 28;
        float[] fx = new float[waves];
        float[] fz = new float[waves];
        float[] amp = new float[waves];
        float[] phase = new float[waves];

        for (int w = 0; w < waves; w++) {
            int a = random.nextInt(13) - 6;
            int b = random.nextInt(13) - 6;

            if (a == 0 && b == 0) {
                a = 1;
            }
            fx[w] = a;
            fz[w] = b;
            amp[w] = 1.0f / (float) Math.sqrt(a * a + b * b);
            phase[w] = random.nextFloat() * 6.2831853f;
        }

        Noise noise = new Noise(seed);
        byte[] out = new byte[size * size * 4];

        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                float u = (float) i / size * 6.2831853f;
                float v = (float) j / size * 6.2831853f;
                float dx = 0.0f;
                float dz = 0.0f;

                for (int w = 0; w < waves; w++) {
                    float c = (float) Math.cos(fx[w] * u + fz[w] * v + phase[w]) * amp[w];
                    dx += c * fx[w];
                    dz += c * fz[w];
                }

                float nx = -dx * 0.12f;
                float nz = -dz * 0.12f;
                float length = (float) Math.sqrt(nx * nx + nz * nz + 1.0f);
                float foam = 0.0f;
                float scale = 4.0f;

                for (int o = 0; o < 4; o++, scale *= 2.0f) {
                    float a = u / 6.2831853f * scale;
                    float b = v / 6.2831853f * scale;
                    float s = scale;
                    float wrapped = mix(mix(noise.at(a, b), noise.at(a - s, b), a / s),
                            mix(noise.at(a, b - s), noise.at(a - s, b - s), a / s), b / s);
                    foam += wrapped * 4.0f / scale;
                }

                int at = (j * size + i) * 4;
                out[at] = (byte) Math.round((nx / length * 0.5f + 0.5f) * 255.0f);
                out[at + 1] = (byte) Math.round((nz / length * 0.5f + 0.5f) * 255.0f);
                out[at + 2] = (byte) Math.round(Math.min(Math.max(foam * 0.5f + 0.5f, 0.0f), 1.0f) * 255.0f);
                out[at + 3] = (byte) 255;
            }
        }
        return out;
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static int uploadRipples(byte[] data) {
        ByteBuffer buffer = BufferUtils.createByteBuffer(data.length);
        buffer.put(data).flip();

        int texture = glGenTextures();
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, RIPPLE_SIZE, RIPPLE_SIZE, 0, GL_RGBA, GL_UNSIGNED_BYTE, buffer);
        glGenerateMipmap(GL_TEXTURE_2D);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }
}
