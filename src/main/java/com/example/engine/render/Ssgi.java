package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;

import static org.lwjgl.opengl.GL33.*;

public final class Ssgi {
    private static final float REACH = 6.0f;

    private final FullScreen quad = new FullScreen();
    private final int[] history = new int[2];
    private final int[] historyDepth = new int[2];
    private final int[] historyFbo = new int[2];

    private int traceProgram;
    private int temporalProgram;
    private int blurProgram;
    private int traceTexture;
    private int traceFbo;
    private int blurTexture;
    private int blurFbo;
    private int resultTexture;
    private int resultFbo;
    private int width;
    private int height;
    private int latest;
    private long frame;
    private boolean reset = true;
    private boolean ready;

    void init(Shader shader) {
        traceProgram = shader.load("post", "ssgi");
        temporalProgram = shader.load("post", "ssgiTemporal");
        blurProgram = shader.load("post", "ssgiBlur");
    }

    void resize(int fullWidth, int fullHeight) {
        int w = Math.max(fullWidth / 2, 1);
        int h = Math.max(fullHeight / 2, 1);

        if (w == width && h == height) {
            return;
        }

        destroyTargets();
        width = w;
        height = h;

        traceTexture = target(GL_RGBA16F, GL_RGBA);
        traceFbo = FullScreen.target(traceTexture, "Streulicht");
        blurTexture = target(GL_RGBA16F, GL_RGBA);
        blurFbo = FullScreen.target(blurTexture, "Streulicht geglaettet");
        resultTexture = target(GL_RGBA16F, GL_RGBA);
        resultFbo = FullScreen.target(resultTexture, "Streulicht fertig");

        for (int i = 0; i < 2; i++) {
            history[i] = target(GL_RGBA16F, GL_RGBA);
            historyDepth[i] = target(GL_R32F, GL_RED);
            historyFbo[i] = FullScreen.target(history[i], "Streulicht Verlauf");
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1, GL_TEXTURE_2D, historyDepth[i], 0);
            glDrawBuffers(new int[] { GL_COLOR_ATTACHMENT0, GL_COLOR_ATTACHMENT1 });
            GlError.requireComplete("Streulicht Verlauf");
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        reset = true;
        ready = false;
    }

    void reset() {
        reset = true;
    }

    boolean ready() {
        return ready;
    }

    int texture() {
        return resultTexture;
    }

    void trace(int depth, int radiance, Matrix projection, Matrix reproject) {
        if (radiance == 0) {
            ready = false;
            return;
        }

        frame++;
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glViewport(0, 0, width, height);
        float[] p = projection.m;

        glBindFramebuffer(GL_FRAMEBUFFER, traceFbo);
        glUseProgram(traceProgram);
        bind(traceProgram, 0, "uDepth", depth);
        bind(traceProgram, 1, "uRadiance", radiance);
        glUniformMatrix4fv(glGetUniformLocation(traceProgram, "uProj"), false, p);
        glUniformMatrix4fv(glGetUniformLocation(traceProgram, "uInvProj"), false, Matrix.inverse(projection).toArray());
        glUniformMatrix4fv(glGetUniformLocation(traceProgram, "uReproject"), false, reproject.toArray());
        glUniform2f(glGetUniformLocation(traceProgram, "uDepthParams"), p[10], p[14]);
        glUniform2f(glGetUniformLocation(traceProgram, "uTexel"), 0.5f / width, 0.5f / height);
        glUniform1f(glGetUniformLocation(traceProgram, "uFrame"), frame % 64);
        glUniform1f(glGetUniformLocation(traceProgram, "uReach"), REACH);
        quad.draw();

        int next = 1 - latest;
        glBindFramebuffer(GL_FRAMEBUFFER, historyFbo[next]);
        glUseProgram(temporalProgram);
        bind(temporalProgram, 0, "uCurrent", traceTexture);
        bind(temporalProgram, 1, "uHistory", history[latest]);
        bind(temporalProgram, 2, "uHistoryDepth", historyDepth[latest]);
        bind(temporalProgram, 3, "uDepth", depth);
        glUniformMatrix4fv(glGetUniformLocation(temporalProgram, "uReproject"), false, reproject.toArray());
        glUniform2f(glGetUniformLocation(temporalProgram, "uDepthParams"), p[10], p[14]);
        glUniform1i(glGetUniformLocation(temporalProgram, "uReset"), reset ? 1 : 0);
        quad.draw();
        latest = next;
        reset = false;

        blur(history[latest], blurFbo, depth, 1.0f, p);
        blur(blurTexture, resultFbo, depth, 2.0f, p);

        glActiveTexture(GL_TEXTURE0);
        glEnable(GL_DEPTH_TEST);
        ready = true;
    }

    private void blur(int source, int target, int depth, float spread, float[] p) {
        glBindFramebuffer(GL_FRAMEBUFFER, target);
        glUseProgram(blurProgram);
        bind(blurProgram, 0, "uSource", source);
        bind(blurProgram, 1, "uDepth", depth);
        glUniform2f(glGetUniformLocation(blurProgram, "uTexel"), 1.0f / width, 1.0f / height);
        glUniform2f(glGetUniformLocation(blurProgram, "uDepthParams"), p[10], p[14]);
        glUniform1f(glGetUniformLocation(blurProgram, "uSpread"), spread);
        quad.draw();
    }

    void destroy() {
        destroyTargets();
        quad.destroy();
        glDeleteProgram(traceProgram);
        glDeleteProgram(temporalProgram);
        glDeleteProgram(blurProgram);
    }

    private static void bind(int program, int unit, String name, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glUniform1i(glGetUniformLocation(program, name), unit);
    }

    private int target(int format, int layout) {
        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, format, width, height, 0, layout, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }

    private void destroyTargets() {
        if (width == 0) {
            return;
        }

        int[] textures = { traceTexture, blurTexture, resultTexture, history[0], history[1], historyDepth[0], historyDepth[1] };
        int[] buffers = { traceFbo, blurFbo, resultFbo, historyFbo[0], historyFbo[1] };

        for (int texture : textures) {
            glDeleteTextures(texture);
        }
        for (int buffer : buffers) {
            glDeleteFramebuffers(buffer);
        }
        width = 0;
        height = 0;
    }
}
