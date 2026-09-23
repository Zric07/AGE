package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;

import static org.lwjgl.opengl.GL33.*;

public final class Temporal {
    public static final int PHASES = 8;
    private static final float MIDDLE_X = middle(2);
    private static final float MIDDLE_Y = middle(3);

    private int program;
    private final int[] history = new int[2];
    private final int[] historyFbo = new int[2];
    private int velocity;
    private int velocityFbo;
    private int depth;

    private int width;
    private int height;
    private int latest;
    private boolean reset = true;

    private final FullScreen quad = new FullScreen();

    void init(Shader shader) {
        program = shader.load("post", "taa");
    }

    void resize(int width, int height, int depthTexture) {
        if (width == this.width && height == this.height && depthTexture == depth) {
            return;
        }

        destroyTargets();

        this.width = width;
        this.height = height;
        this.depth = depthTexture;

        for (int i = 0; i < 2; i++) {
            history[i] = target(GL_RGBA16F, GL_RGBA, GL_LINEAR);
            historyFbo[i] = FullScreen.target(history[i], "Verlauf");
        }

        velocity = target(GL_RG16F, GL_RG, GL_NEAREST);
        velocityFbo = FullScreen.target(velocity, "Bewegung");
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depthTexture, 0);
        GlError.requireComplete("Bewegungspuffer");

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        reset = true;
    }

    public static float halton(int index, int base) {
        float result = 0.0f;
        float fraction = 1.0f;

        for (int i = index; i > 0; i /= base) {
            fraction /= base;
            result += fraction * (i % base);
        }
        return result;
    }

    public static float jitterX(long frame) {
        return halton((int) (frame % PHASES) + 1, 2) - MIDDLE_X;
    }

    public static float jitterY(long frame) {
        return halton((int) (frame % PHASES) + 1, 3) - MIDDLE_Y;
    }

    private static float middle(int base) {
        float sum = 0.0f;

        for (int i = 1; i <= PHASES; i++) {
            sum += halton(i, base);
        }
        return sum / PHASES;
    }

    public static Matrix jittered(Matrix projection, long frame, int width, int height) {
        Matrix result = new Matrix();
        System.arraycopy(projection.m, 0, result.m, 0, 16);
        result.m[8] += 2.0f * jitterX(frame) / width;
        result.m[9] += 2.0f * jitterY(frame) / height;
        return result;
    }

    void reset() {
        reset = true;
    }

    int velocityTexture() {
        return velocity;
    }

    void beginVelocity() {
        glBindFramebuffer(GL_FRAMEBUFFER, velocityFbo);
        glViewport(0, 0, width, height);
        glClearColor(1000.0f, 1000.0f, 0.0f, 0.0f);
        glClear(GL_COLOR_BUFFER_BIT);
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);

        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LEQUAL);
        glDepthMask(false);
        glDisable(GL_BLEND);
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(-1.0f, -1.0f);
    }

    void endVelocity() {
        glDisable(GL_POLYGON_OFFSET_FILL);
        glDepthMask(true);
        glDepthFunc(GL_LESS);
    }

    int resolve(int source, Matrix reproject, boolean motion) {
        int next = 1 - latest;

        glBindFramebuffer(GL_FRAMEBUFFER, historyFbo[next]);
        glViewport(0, 0, width, height);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);

        glUseProgram(program);
        bind(0, "uCurrent", source);
        bind(1, "uHistory", history[latest]);
        bind(2, "uDepth", depth);
        bind(3, "uVelocity", velocity);
        glUniformMatrix4fv(glGetUniformLocation(program, "uReproject"), false, reproject.toArray());
        glUniform2f(glGetUniformLocation(program, "uTexel"), 1.0f / width, 1.0f / height);
        glUniform1i(glGetUniformLocation(program, "uMotion"), motion ? 1 : 0);
        glUniform1i(glGetUniformLocation(program, "uReset"), reset ? 1 : 0);
        quad.draw();

        glActiveTexture(GL_TEXTURE0);
        latest = next;
        reset = false;
        return history[next];
    }

    void destroy() {
        destroyTargets();
        quad.destroy();
        glDeleteProgram(program);
    }

    private void bind(int unit, String name, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glUniform1i(glGetUniformLocation(program, name), unit);
    }

    private int target(int format, int layout, int filter) {
        int texture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, format, width, height, 0, layout, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }

    private void destroyTargets() {
        if (width == 0) {
            return;
        }

        for (int i = 0; i < 2; i++) {
            glDeleteFramebuffers(historyFbo[i]);
            glDeleteTextures(history[i]);
        }
        glDeleteFramebuffers(velocityFbo);
        glDeleteTextures(velocity);
    }
}
