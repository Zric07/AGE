package com.example.engine.render;

import java.nio.ByteBuffer;
import java.util.Random;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;

import static org.lwjgl.opengl.GL33.*;

public class Ssao {
    private static final int KERNEL_SIZE = 16;
    private static final float RADIUS = 0.35f;
    private static final float BIAS = 0.025f;
    private static final float STRENGTH = 0.9f;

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
    private float contact = 0.3f;
    private final FullScreen quad = new FullScreen();

    public void init(Shader shader) {
        ssaoProgram = shader.load("post", "ssao");
        blurProgram = shader.load("post", "ssaoBlur");

        buildKernel();
    }

    public void contact(float meters) {
        contact = Math.max(meters, 0.0f);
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

        depthTexture = texture(GL_DEPTH_COMPONENT24, width, height, GL_DEPTH_COMPONENT, GL_FLOAT, GL_NEAREST);
        depthFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, depthFbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depthTexture, 0);
        glDrawBuffer(GL_NONE);
        glReadBuffer(GL_NONE);
        GlError.requireComplete("Tiefenpuffer");

        ssaoTexture = texture(GL_RG8, halfWidth, halfHeight, GL_RG, GL_UNSIGNED_BYTE, GL_LINEAR);
        ssaoFbo = FullScreen.target(ssaoTexture, "Verdeckungspuffer");

        blurTexture = texture(GL_RG8, halfWidth, halfHeight, GL_RG, GL_UNSIGNED_BYTE, GL_LINEAR);
        blurFbo = FullScreen.target(blurTexture, "Glaettungspuffer");

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    public void copyDepth(int sourceFbo) {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, sourceFbo);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, depthFbo);
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height,
                GL_DEPTH_BUFFER_BIT, GL_NEAREST);
    }

    public void drawOcclusion(Matrix projection) {
        drawOcclusion(projection, null, null);
    }

    public void drawOcclusion(Matrix projection, Matrix view, Vertex towardLight) {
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
        glUniform1f(glGetUniformLocation(ssaoProgram, "uRadius"), RADIUS);
        glUniform1f(glGetUniformLocation(ssaoProgram, "uBias"), BIAS);
        glUniform1f(glGetUniformLocation(ssaoProgram, "uStrength"), STRENGTH);
        glUniform2f(glGetUniformLocation(ssaoProgram, "uDepthParams"), projection.m[10], projection.m[14]);

        if (view != null && towardLight != null && contact > 0.0f) {
            float[] m = view.m;
            float x = m[0] * towardLight.x + m[4] * towardLight.y + m[8] * towardLight.z;
            float y = m[1] * towardLight.x + m[5] * towardLight.y + m[9] * towardLight.z;
            float z = m[2] * towardLight.x + m[6] * towardLight.y + m[10] * towardLight.z;
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            glUniform3f(glGetUniformLocation(ssaoProgram, "uLightView"), x / length, y / length, z / length);
            glUniform1f(glGetUniformLocation(ssaoProgram, "uContact"), contact);
        } else {
            glUniform1f(glGetUniformLocation(ssaoProgram, "uContact"), 0.0f);
        }

        quad.draw();

        glBindFramebuffer(GL_FRAMEBUFFER, blurFbo);
        glUseProgram(blurProgram);
        glBindTexture(GL_TEXTURE_2D, ssaoTexture);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, depthTexture);
        glActiveTexture(GL_TEXTURE0);
        glUniform1i(glGetUniformLocation(blurProgram, "uSource"), 0);
        glUniform1i(glGetUniformLocation(blurProgram, "uDepth"), 1);
        glUniform2f(glGetUniformLocation(blurProgram, "uTexel"), 1.0f / halfWidth, 1.0f / halfHeight);
        glUniform2f(glGetUniformLocation(blurProgram, "uDepthParams"), projection.m[10], projection.m[14]);

        quad.draw();

        glEnable(GL_DEPTH_TEST);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, width, height);
    }

    public void blank() {
        glBindFramebuffer(GL_FRAMEBUFFER, blurFbo);
        glViewport(0, 0, halfWidth, halfHeight);
        glClearColor(1.0f, 1.0f, 1.0f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, width, height);
    }

    public void destroy() {
        destroyTargets();
        quad.destroy();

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

    private static int texture(int internalFormat, int w, int h, int format, int type, int filter) {
        int texture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, internalFormat, w, h, 0, format, type, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        return texture;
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
