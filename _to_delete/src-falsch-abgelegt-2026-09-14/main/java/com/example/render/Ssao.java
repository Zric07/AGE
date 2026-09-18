package com.example.render;

import java.nio.ByteBuffer;
import java.util.Random;

import com.example.math.Matrix;
import com.example.scene.Node;

import static org.lwjgl.opengl.GL33.*;

public class Ssao {
    private static final int KERNEL_SIZE = 16;
    private static final float RADIUS = 0.5f;
    private static final float BIAS = 0.035f;
    private static final float STRENGTH = 0.6f;

    private int depthProgram;
    private int ssaoProgram;
    private int blurProgram;

    private int depthFbo;
    private int depthTexture;

    private int ssaoFbo;
    private int ssaoTexture;

    private int blurFbo;
    private int blurTexture;

    private int width;
    private int height;
    private int halfWidth;
    private int halfHeight;

    private final float[] kernel = new float[KERNEL_SIZE * 3];
    private final FullScreen quad = new FullScreen();

    public void init(Shader shader) {
        depthProgram = shader.load("depth");
        ssaoProgram = shader.load("post", "ssao");
        blurProgram = shader.load("post", "ssaoBlur");

        buildKernel();
    }

    public int texture() {
        return blurTexture;
    }

    public int depthTexture() {
        return depthTexture;
    }

    public void resize(int width, int height) {
        if (width == this.width && height == this.height) {
            return;
        }

        destroyTargets();

        this.width = width;
        this.height = height;
        this.halfWidth = Math.max(width / 2, 1);
        this.halfHeight = Math.max(height / 2, 1);

        depthTexture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, depthTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, width, height, 0,
                GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);
        clampNearest();

        depthFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, depthFbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depthTexture, 0);
        glDrawBuffer(GL_NONE);
        glReadBuffer(GL_NONE);
        require("Tiefenpuffer");

        ssaoTexture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, ssaoTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, halfWidth, halfHeight, 0,
                GL_RED, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        clampLinear();

        ssaoFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, ssaoFbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, ssaoTexture, 0);
        require("Verdeckungspuffer");

        blurTexture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, blurTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, halfWidth, halfHeight, 0,
                GL_RED, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        clampLinear();

        blurFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, blurFbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, blurTexture, 0);
        require("Glaettungspuffer");

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    public void drawDepth(Iterable<Node> nodes, Matrix view, Matrix projection) {
        glBindFramebuffer(GL_FRAMEBUFFER, depthFbo);
        glViewport(0, 0, width, height);
        glClear(GL_DEPTH_BUFFER_BIT);

        glUseProgram(depthProgram);
        glUniformMatrix4fv(glGetUniformLocation(depthProgram, "uView"), false, view.toArray());
        glUniformMatrix4fv(glGetUniformLocation(depthProgram, "uProj"), false, projection.toArray());

        for (Node node : nodes) {
            glUniformMatrix4fv(glGetUniformLocation(depthProgram, "uModel"), false,
                    node.model().toArray());
            node.mesh.draw();
        }
    }

    public void drawOcclusion(Matrix projection, float near, float far) {
        float texelX = 1.0f / halfWidth;
        float texelY = 1.0f / halfHeight;

        glBindFramebuffer(GL_FRAMEBUFFER, ssaoFbo);
        glViewport(0, 0, halfWidth, halfHeight);
        glDisable(GL_DEPTH_TEST);

        glUseProgram(ssaoProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, depthTexture);
        glUniform1i(glGetUniformLocation(ssaoProgram, "uDepth"), 0);

        glUniformMatrix4fv(glGetUniformLocation(ssaoProgram, "uProj"), false, projection.toArray());
        glUniformMatrix4fv(glGetUniformLocation(ssaoProgram, "uInvProj"), false,
                Matrix.inverse(projection).toArray());
        glUniform3fv(glGetUniformLocation(ssaoProgram, "uKernel"), kernel);
        glUniform2f(glGetUniformLocation(ssaoProgram, "uTexel"), texelX, texelY);
        glUniform1f(glGetUniformLocation(ssaoProgram, "uRadius"), RADIUS);
        glUniform1f(glGetUniformLocation(ssaoProgram, "uBias"), BIAS);
        glUniform1f(glGetUniformLocation(ssaoProgram, "uStrength"), STRENGTH);

        quad.draw();

        glBindFramebuffer(GL_FRAMEBUFFER, blurFbo);
        glUseProgram(blurProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, ssaoTexture);
        glUniform1i(glGetUniformLocation(blurProgram, "uSource"), 0);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, depthTexture);
        glUniform1i(glGetUniformLocation(blurProgram, "uDepth"), 1);
        glUniform2f(glGetUniformLocation(blurProgram, "uTexel"), texelX, texelY);
        glUniform1f(glGetUniformLocation(blurProgram, "uNear"), near);
        glUniform1f(glGetUniformLocation(blurProgram, "uFar"), far);

        quad.draw();

        glActiveTexture(GL_TEXTURE0);
        glEnable(GL_DEPTH_TEST);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, width, height);
    }

    public void destroy() {
        destroyTargets();
        quad.destroy();

        glDeleteProgram(depthProgram);
        glDeleteProgram(ssaoProgram);
        glDeleteProgram(blurProgram);
    }

    private void buildKernel() {
        Random random = new Random(7);

        for (int i = 0; i < KERNEL_SIZE; i++) {
            float x = random.nextFloat() * 2.0f - 1.0f;
            float y = random.nextFloat() * 2.0f - 1.0f;
            float z = random.nextFloat();

            float length = (float) Math.sqrt(x * x + y * y + z * z);
            float scale = 0.1f + 0.9f * ((float) i / KERNEL_SIZE) * ((float) i / KERNEL_SIZE);

            kernel[i * 3] = x / length * scale;
            kernel[i * 3 + 1] = y / length * scale;
            kernel[i * 3 + 2] = z / length * scale;
        }
    }

    private void clampLinear() {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    private void clampNearest() {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    private void require(String name) {
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException(name + " unvollstaendig.");
        }
    }

    private void destroyTargets() {
        if (width == 0) {
            return;
        }

        glDeleteFramebuffers(depthFbo);
        glDeleteFramebuffers(ssaoFbo);
        glDeleteFramebuffers(blurFbo);

        glDeleteTextures(depthTexture);
        glDeleteTextures(ssaoTexture);
        glDeleteTextures(blurTexture);
    }
}
