package com.example.render;

import java.nio.ByteBuffer;

import com.example.math.Matrix;
import com.example.math.Vertex;

import static org.lwjgl.opengl.GL33.*;

public class ShadowMap {
    public static final int SIZE = 4096;

    private static final float NEAR_PLANE = 0.1f;

    private int fbo;
    private int texture;

    public void create() {
        float[] borderColor = { 1.0f, 1.0f, 1.0f, 1.0f };

        fbo = glGenFramebuffers();
        texture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT, SIZE, SIZE, 0,
                GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);

        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_BORDER);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_BORDER);
        glTexParameterfv(GL_TEXTURE_2D, GL_TEXTURE_BORDER_COLOR, borderColor);

        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, texture, 0);
        glDrawBuffer(GL_NONE);
        glReadBuffer(GL_NONE);

        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException("Schattenkarte unvollstaendig.");
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    public void begin() {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(0, 0, SIZE, SIZE);
        glClear(GL_DEPTH_BUFFER_BIT);
    }

    public void end(int windowWidth, int windowHeight) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, windowWidth, windowHeight);
    }

    public void bind(int unit) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
    }

    public void destroy() {
        glDeleteFramebuffers(fbo);
        glDeleteTextures(texture);
    }

    public static float[] splits(int count, float near, float far) {
        float[] ends = new float[count];

        for (int i = 0; i < count; i++) {
            float t = (float) (i + 1) / count;
            float uniform = near + (far - near) * t;
            float logarithmic = (float) (near * Math.pow(far / near, t));

            ends[i] = logarithmic * 0.6f + uniform * 0.4f;
        }

        return ends;
    }

    public static Matrix lightMatrix(Vertex sunFall, float range) {
        return lightMatrix(sunFall, range, new Vertex(0, 0, 0));
    }

    public static Matrix lightMatrix(Vertex sunFall, float range, Vertex around) {
        Vertex center = around;
        Vertex eye = center.subtract(sunFall.normalize().mul(range * 0.5f));
        Matrix view = Matrix.lookAt(eye, center, new Vertex(0, 1, 0));

        Matrix ortho = new Matrix();
        float near = NEAR_PLANE;
        float far = range * 2.0f;

        ortho.m[0] = 1.0f / range;
        ortho.m[5] = 1.0f / range;
        ortho.m[10] = -2.0f / (far - near);
        ortho.m[14] = -(far + near) / (far - near);
        ortho.m[15] = 1.0f;

        return ortho.multiply(view);
    }

    public static float depthRange(float range) {
        return range * 2.0f - NEAR_PLANE;
    }
}
