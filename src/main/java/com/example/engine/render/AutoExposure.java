package com.example.engine.render;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL33.*;

public final class AutoExposure {
    static final int SIZE = 128;
    static final float KEY = 0.18f;
    static final float LOWEST = 0.2f;
    static final float HIGHEST = 6.0f;

    private int measureProgram;
    private int adaptProgram;
    private int luminance;
    private int luminanceFbo;
    private final int[] adapted = new int[2];
    private final int[] adaptedFbo = new int[2];
    private int latest;
    private boolean reset = true;
    private final FullScreen quad = new FullScreen();

    void init(Shader shader) {
        measureProgram = shader.load("post", "luminance");
        adaptProgram = shader.load("post", "adapt");

        luminance = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, luminance);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RG16F, SIZE, SIZE, 0, GL_RG, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glGenerateMipmap(GL_TEXTURE_2D);
        luminanceFbo = FullScreen.target(luminance, "Helligkeitsmessung");

        for (int i = 0; i < 2; i++) {
            adapted[i] = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, adapted[i]);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RG32F, 1, 1, 0, GL_RG, GL_FLOAT, (ByteBuffer) null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            adaptedFbo[i] = FullScreen.target(adapted[i], "Belichtung");
            glClearColor(1.0f, 0.18f, 0.0f, 1.0f);
            glClear(GL_COLOR_BUFFER_BIT);
        }

        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    static int levels() {
        return 32 - Integer.numberOfLeadingZeros(SIZE);
    }

    public static float target(float average) {
        float t = Math.min(Math.max((average - 0.002f) / (0.08f - 0.002f), 0.0f), 1.0f);
        float key = KEY * (0.3f + 0.7f * t * t * (3.0f - 2.0f * t));
        return Math.min(Math.max(key / Math.max(average, 0.0001f), LOWEST), HIGHEST);
    }

    public static float adapt(float before, float target, float dt, float brighter, float darker) {
        float speed = target > before ? darker : brighter;
        float blend = 1.0f - (float) Math.exp(-dt * speed);
        return (float) Math.exp(Math.log(before) + (Math.log(target) - Math.log(before)) * blend);
    }

    void reset() {
        reset = true;
    }

    int texture() {
        return adapted[latest];
    }

    void measure(int source, float dt, float brighter, float darker) {
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glBindFramebuffer(GL_FRAMEBUFFER, luminanceFbo);
        glViewport(0, 0, SIZE, SIZE);
        glUseProgram(measureProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, source);
        glUniform1i(glGetUniformLocation(measureProgram, "uSource"), 0);
        quad.draw();

        glBindTexture(GL_TEXTURE_2D, luminance);
        glGenerateMipmap(GL_TEXTURE_2D);

        int next = 1 - latest;
        glBindFramebuffer(GL_FRAMEBUFFER, adaptedFbo[next]);
        glViewport(0, 0, 1, 1);
        glUseProgram(adaptProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, luminance);
        glUniform1i(glGetUniformLocation(adaptProgram, "uLuminance"), 0);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, adapted[latest]);
        glUniform1i(glGetUniformLocation(adaptProgram, "uPrevious"), 1);
        glUniform1f(glGetUniformLocation(adaptProgram, "uLevel"), levels() - 1);
        glUniform1f(glGetUniformLocation(adaptProgram, "uDelta"), Math.min(Math.max(dt, 0.0f), 0.25f));
        glUniform1f(glGetUniformLocation(adaptProgram, "uBrighter"), brighter);
        glUniform1f(glGetUniformLocation(adaptProgram, "uDarker"), darker);
        glUniform1f(glGetUniformLocation(adaptProgram, "uLowest"), LOWEST);
        glUniform1f(glGetUniformLocation(adaptProgram, "uHighest"), HIGHEST);
        glUniform1f(glGetUniformLocation(adaptProgram, "uKey"), KEY);
        glUniform1i(glGetUniformLocation(adaptProgram, "uReset"), reset ? 1 : 0);
        quad.draw();

        glActiveTexture(GL_TEXTURE0);
        latest = next;
        reset = false;
    }

    void destroy() {
        glDeleteFramebuffers(luminanceFbo);
        glDeleteTextures(luminance);

        for (int i = 0; i < 2; i++) {
            glDeleteFramebuffers(adaptedFbo[i]);
            glDeleteTextures(adapted[i]);
        }
        glDeleteProgram(measureProgram);
        glDeleteProgram(adaptProgram);
        quad.destroy();
    }
}
