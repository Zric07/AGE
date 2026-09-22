package com.example.engine.render;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import org.lwjgl.BufferUtils;

import static org.lwjgl.opengl.GL33.*;

final class LightBuffers {
    private final int lightBuffer;
    private final int lightTexture;
    private final int clusterBuffer;
    private final int clusterTexture;

    private FloatBuffer floats = BufferUtils.createFloatBuffer(4096);
    private IntBuffer ints = BufferUtils.createIntBuffer(16384);

    LightBuffers() {
        lightBuffer = glGenBuffers();
        clusterBuffer = glGenBuffers();
        lightTexture = glGenTextures();
        clusterTexture = glGenTextures();

        glBindBuffer(GL_TEXTURE_BUFFER, lightBuffer);
        glBufferData(GL_TEXTURE_BUFFER, 16L, GL_STREAM_DRAW);
        glBindBuffer(GL_TEXTURE_BUFFER, clusterBuffer);
        glBufferData(GL_TEXTURE_BUFFER, 8L, GL_STREAM_DRAW);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);

        glBindTexture(GL_TEXTURE_BUFFER, lightTexture);
        glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA32F, lightBuffer);
        glBindTexture(GL_TEXTURE_BUFFER, clusterTexture);
        glTexBuffer(GL_TEXTURE_BUFFER, GL_R32UI, clusterBuffer);
        glBindTexture(GL_TEXTURE_BUFFER, 0);
    }

    void upload(LightGrid grid, ShadowAtlas atlas) {
        int floatCount = Math.max(grid.lightTexels(), 1) * 4;
        int intCount = Math.max(grid.clusterTexels(), 2);

        if (floats.capacity() < floatCount) {
            floats = BufferUtils.createFloatBuffer(floatCount * 2);
        }
        if (ints.capacity() < intCount) {
            ints = BufferUtils.createIntBuffer(intCount * 2);
        }

        floats.clear();
        floats.put(grid.lightData, 0, floatCount).flip();
        ints.clear();
        ints.put(grid.clusterData, 0, intCount).flip();

        glBindBuffer(GL_TEXTURE_BUFFER, lightBuffer);
        glBufferData(GL_TEXTURE_BUFFER, floats, GL_STREAM_DRAW);
        glBindBuffer(GL_TEXTURE_BUFFER, clusterBuffer);
        glBufferData(GL_TEXTURE_BUFFER, ints, GL_STREAM_DRAW);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);
    }

    int lights() {
        return lightTexture;
    }

    int clusters() {
        return clusterTexture;
    }

    void destroy() {
        glDeleteTextures(lightTexture);
        glDeleteTextures(clusterTexture);
        glDeleteBuffers(lightBuffer);
        glDeleteBuffers(clusterBuffer);
    }
}
