package com.example.engine.render;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.List;

import org.lwjgl.BufferUtils;

import com.example.engine.math.Matrix;
import com.example.engine.mesh.Mesh;

import static org.lwjgl.opengl.GL33.*;

public final class GpuCulling {
    public static final int COMMAND_INTS = 5;
    static final int COMMAND_BYTES = COMMAND_INTS * Integer.BYTES;
    private static final float EVERYWHERE = 1.0e7f;

    private int pyramidProgram;
    private int cullProgram;
    private int pyramid;
    private int width;
    private int height;
    private int levels;

    private int target;
    private int owners;
    private int spheres;
    private int firsts;
    private int commands;
    private long targetBytes;

    private int[] ownerData = new int[1024];
    private float[] sphereData = new float[256 * 4];
    private int[] firstData = new int[256];
    private int[] commandData = new int[256 * COMMAND_INTS];

    private IntBuffer ints;
    private FloatBuffer floats;
    private Batches culled;
    private int batchCount;
    private int instanceCount;

    void init(Shader shader) {
        pyramidProgram = shader.compute("hiz");
        cullProgram = shader.compute("cull");
        target = glGenBuffers();
        owners = glGenBuffers();
        spheres = glGenBuffers();
        firsts = glGenBuffers();
        commands = glGenBuffers();

        glUseProgram(pyramidProgram);
        glUniform1i(glGetUniformLocation(pyramidProgram, "uSource"), 0);
        glUseProgram(cullProgram);
        glUniform1i(glGetUniformLocation(cullProgram, "uHiZ"), 0);
        glUseProgram(0);
    }

    public static int levels(int width, int height) {
        return 32 - Integer.numberOfLeadingZeros(Math.max(Math.max(width, height), 1));
    }

    public static int level(float span, int levels) {
        int level = (int) Math.ceil(Math.log(Math.max(span, 1.0f)) / Math.log(2.0));
        return Math.min(Math.max(level, 0), levels - 1);
    }

    public static int[] commands(List<Batches.Batch> list, int[] into) {
        int[] data = into.length >= list.size() * COMMAND_INTS ? into : new int[list.size() * COMMAND_INTS * 2];

        for (int i = 0; i < list.size(); i++) {
            Batches.Batch batch = list.get(i);
            int at = i * COMMAND_INTS;
            data[at] = batch.mesh.triangles(batch.level) * 3;
            data[at + 1] = 0;
            data[at + 2] = batch.mesh.firstIndex(batch.level);
            data[at + 3] = 0;
            data[at + 4] = 0;
        }
        return data;
    }

    void pyramid(int depthTexture, int w, int h) {
        if (w != width || h != height || pyramid == 0) {
            if (pyramid != 0) {
                glDeleteTextures(pyramid);
            }
            width = w;
            height = h;
            levels = levels(w, h);
            pyramid = Modern.floatPyramid(w, h, levels);
        }

        glUseProgram(pyramidProgram);
        glActiveTexture(GL_TEXTURE0);

        for (int level = 0; level < levels; level++) {
            int tw = Math.max(width >> level, 1);
            int th = Math.max(height >> level, 1);
            int sw = level == 0 ? width : Math.max(width >> (level - 1), 1);
            int sh = level == 0 ? height : Math.max(height >> (level - 1), 1);

            glBindTexture(GL_TEXTURE_2D, level == 0 ? depthTexture : pyramid);
            glUniform1i(glGetUniformLocation(pyramidProgram, "uFirst"), level == 0 ? 1 : 0);
            glUniform1i(glGetUniformLocation(pyramidProgram, "uLevel"), level == 0 ? 0 : level - 1);
            glUniform2i(glGetUniformLocation(pyramidProgram, "uSourceSize"), sw, sh);
            glUniform2i(glGetUniformLocation(pyramidProgram, "uTargetSize"), tw, th);
            Modern.bindImage(0, pyramid, level, true);
            Modern.dispatch((tw + 7) / 8, (th + 7) / 8);
            Modern.imagesWritten();
        }

        glBindTexture(GL_TEXTURE_2D, 0);
    }

    void cull(Batches batches, Matrix view, Matrix lens, float near, boolean test) {
        List<Batches.Batch> list = batches.list();
        int instances = batches.instances();
        culled = null;

        if (list.isEmpty() || instances == 0) {
            return;
        }

        batchCount = list.size();
        instanceCount = instances;

        if (ownerData.length < instances) {
            ownerData = new int[instances * 2];
        }
        if (firstData.length < batchCount) {
            firstData = new int[batchCount * 2];
            sphereData = new float[batchCount * 8];
        }

        for (int b = 0; b < batchCount; b++) {
            Batches.Batch batch = list.get(b);
            Mesh mesh = batch.mesh;
            int at = b * 4;
            sphereData[at] = mesh.center().x;
            sphereData[at + 1] = mesh.center().y;
            sphereData[at + 2] = mesh.center().z;
            sphereData[at + 3] = batch.node.skinned() ? EVERYWHERE : mesh.radius() * 1.05f + 0.05f;
            firstData[b] = batch.first;

            for (int k = 0; k < batch.count; k++) {
                ownerData[batch.first + k] = b;
            }
        }

        commandData = commands(list, commandData);

        long bytes = (long) instances * Mesh.INSTANCE_FLOATS * Float.BYTES;

        if (bytes > targetBytes) {
            targetBytes = Math.max(bytes * 2, 1L << 20);
            glBindBuffer(Modern.STORAGE, target);
            glBufferData(Modern.STORAGE, targetBytes, GL_DYNAMIC_COPY);
        }

        upload(Modern.STORAGE, owners, ownerData, instances);
        upload(Modern.STORAGE, firsts, firstData, batchCount);
        upload(Modern.COMMANDS, commands, commandData, batchCount * COMMAND_INTS);
        floats = room(floats, batchCount * 4);
        floats.put(sphereData, 0, batchCount * 4).flip();
        glBindBuffer(Modern.STORAGE, spheres);
        glBufferData(Modern.STORAGE, floats, GL_STREAM_DRAW);

        Modern.bindStorage(0, batches.buffer(), batches.offset(), bytes);
        Modern.bindStorage(1, target);
        Modern.bindStorage(2, owners);
        Modern.bindStorage(3, spheres);
        Modern.bindStorage(4, commands);
        Modern.bindStorage(5, firsts);

        glUseProgram(cullProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, pyramid);
        glUniformMatrix4fv(glGetUniformLocation(cullProgram, "uView"), false, view.toArray());
        glUniformMatrix4fv(glGetUniformLocation(cullProgram, "uViewProj"), false, lens.multiply(view).toArray());
        glUniform2f(glGetUniformLocation(cullProgram, "uDepthParams"), lens.m[10], lens.m[14]);
        glUniform2i(glGetUniformLocation(cullProgram, "uSize"), width, height);
        glUniform1i(glGetUniformLocation(cullProgram, "uLevels"), levels);
        glUniform1ui(glGetUniformLocation(cullProgram, "uCount"), instances);
        glUniform1f(glGetUniformLocation(cullProgram, "uNear"), near);
        glUniform1i(glGetUniformLocation(cullProgram, "uTest"), test && pyramid != 0 ? 1 : 0);
        Modern.dispatch((instances + 63) / 64, 1);
        Modern.drawsWritten();
        glBindTexture(GL_TEXTURE_2D, 0);
        glUseProgram(0);

        culled = batches;
    }

    boolean ready(Batches batches) {
        return culled == batches;
    }

    void forget() {
        culled = null;
    }

    void draw(Batches.Batch batch, int index) {
        glBindBuffer(Modern.COMMANDS, commands);
        batch.mesh.drawIndirect(target, (long) batch.first * Mesh.INSTANCE_FLOATS * Float.BYTES,
                (long) index * COMMAND_BYTES);
    }

    int survivors() {
        if (culled == null) {
            return -1;
        }

        int[] result = new int[batchCount * COMMAND_INTS];
        glBindBuffer(Modern.COMMANDS, commands);
        Modern.read(Modern.COMMANDS, 0L, result);
        int total = 0;

        for (int b = 0; b < batchCount; b++) {
            total += result[b * COMMAND_INTS + 1];
        }
        return total;
    }

    int tested() {
        return culled == null ? 0 : instanceCount;
    }

    void destroy() {
        glDeleteProgram(pyramidProgram);
        glDeleteProgram(cullProgram);
        glDeleteBuffers(new int[] { target, owners, spheres, firsts, commands });

        if (pyramid != 0) {
            glDeleteTextures(pyramid);
        }
    }

    private void upload(int kind, int buffer, int[] data, int count) {
        ints = room(ints, Math.max(count, 1));
        ints.put(data, 0, Math.max(count, 1)).flip();
        glBindBuffer(kind, buffer);
        glBufferData(kind, ints, GL_STREAM_DRAW);
    }

    private static IntBuffer room(IntBuffer buffer, int count) {
        if (buffer == null || buffer.capacity() < count) {
            return BufferUtils.createIntBuffer(count * 2);
        }
        buffer.clear();
        return buffer;
    }

    private static FloatBuffer room(FloatBuffer buffer, int count) {
        if (buffer == null || buffer.capacity() < count) {
            return BufferUtils.createFloatBuffer(count * 2);
        }
        buffer.clear();
        return buffer;
    }
}
