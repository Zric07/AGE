package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;
import com.example.engine.scene.Scene;

import static org.lwjgl.opengl.GL33.*;

public final class DepthOfField {
    public static final float MAX_COC = 0.014f;
    public static final int TAPS = 22;

    private int focusProgram;
    private int prefilterProgram;
    private int blurProgram;
    private int combineProgram;

    private final int[] focus = new int[2];
    private final int[] focusFbo = new int[2];
    private int latest;

    private int half;
    private int halfFbo;
    private int blur;
    private int blurFbo;
    private int result;
    private int resultFbo;

    private int width;
    private int height;
    private int halfWidth;
    private int halfHeight;

    private final float[] kernel = kernel();
    private final FullScreen quad = new FullScreen();

    void init(Shader shader) {
        focusProgram = shader.load("post", "focus");
        prefilterProgram = shader.load("post", "dofPrefilter");
        blurProgram = shader.load("post", "dofBlur");
        combineProgram = shader.load("post", "dofCombine");

        for (int i = 0; i < 2; i++) {
            focus[i] = texture(1, 1, GL_R32F, GL_RED, GL_NEAREST);
            focusFbo[i] = FullScreen.target(focus[i], "Schaerfe");
            glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
            glClear(GL_COLOR_BUFFER_BIT);
        }
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    static boolean wanted(Scene scene) {
        return scene.dof > 0.0f;
    }

    public static float[] kernel() {
        float[] points = new float[TAPS * 2];
        int at = 0;

        for (int ring = 0; ring < 3; ring++) {
            int count = Math.max(ring * 7, 1);
            float radius = ring / 2.0f;

            for (int i = 0; i < count; i++) {
                double angle = 2.0 * Math.PI * i / count + ring * 0.35;
                points[at++] = radius * (float) Math.cos(angle);
                points[at++] = radius * (float) Math.sin(angle);
            }
        }
        return points;
    }

    public static float circle(float distance, float focus, float strength) {
        float size = (distance - focus) / Math.max(distance, 0.0001f) * strength * MAX_COC;
        return Math.max(-MAX_COC, Math.min(size, MAX_COC));
    }

    void resize(int width, int height) {
        if (width == this.width && height == this.height) {
            return;
        }

        destroyTargets();

        this.width = width;
        this.height = height;
        halfWidth = Math.max(width / 2, 1);
        halfHeight = Math.max(height / 2, 1);

        half = texture(halfWidth, halfHeight, GL_RGBA16F, GL_RGBA, GL_LINEAR);
        halfFbo = FullScreen.target(half, "Unschaerfe halb");
        blur = texture(halfWidth, halfHeight, GL_RGBA16F, GL_RGBA, GL_LINEAR);
        blurFbo = FullScreen.target(blur, "Unschaerfe");
        result = texture(width, height, GL_RGBA16F, GL_RGBA, GL_LINEAR);
        resultFbo = FullScreen.target(result, "Unschaerfe fertig");

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    int apply(Scene scene, int source, int depth, Matrix projection, float dt) {
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);

        int next = 1 - latest;
        glBindFramebuffer(GL_FRAMEBUFFER, focusFbo[next]);
        glViewport(0, 0, 1, 1);
        glUseProgram(focusProgram);
        bind(focusProgram, 0, "uDepth", depth);
        bind(focusProgram, 1, "uBefore", focus[latest]);
        glUniform2f(glGetUniformLocation(focusProgram, "uDepthParams"), projection.m[10], projection.m[14]);
        glUniform1f(glGetUniformLocation(focusProgram, "uFocus"), scene.focus);
        glUniform1f(glGetUniformLocation(focusProgram, "uAdapt"), 1.0f - (float) Math.exp(-dt * 6.0f));
        quad.draw();
        latest = next;

        glBindFramebuffer(GL_FRAMEBUFFER, halfFbo);
        glViewport(0, 0, halfWidth, halfHeight);
        glUseProgram(prefilterProgram);
        bind(prefilterProgram, 0, "uSource", source);
        bind(prefilterProgram, 1, "uDepth", depth);
        bind(prefilterProgram, 2, "uFocus", focus[latest]);
        glUniform2f(glGetUniformLocation(prefilterProgram, "uTexel"), 1.0f / width, 1.0f / height);
        glUniform2f(glGetUniformLocation(prefilterProgram, "uDepthParams"), projection.m[10], projection.m[14]);
        glUniform1f(glGetUniformLocation(prefilterProgram, "uStrength"), Math.min(scene.dof, 1.0f));
        glUniform1f(glGetUniformLocation(prefilterProgram, "uMaxCoC"), MAX_COC);
        glUniform1f(glGetUniformLocation(prefilterProgram, "uHalfTexelY"), 1.0f / halfHeight);
        quad.draw();

        glBindFramebuffer(GL_FRAMEBUFFER, blurFbo);
        glUseProgram(blurProgram);
        bind(blurProgram, 0, "uSource", half);
        glUniform2fv(glGetUniformLocation(blurProgram, "uKernel"), kernel);
        glUniform1f(glGetUniformLocation(blurProgram, "uMaxCoC"), MAX_COC);
        glUniform1f(glGetUniformLocation(blurProgram, "uAspect"), (float) width / height);
        glUniform1f(glGetUniformLocation(blurProgram, "uTexelY"), 1.0f / halfHeight);
        quad.draw();

        glBindFramebuffer(GL_FRAMEBUFFER, resultFbo);
        glViewport(0, 0, width, height);
        glUseProgram(combineProgram);
        bind(combineProgram, 0, "uSource", source);
        bind(combineProgram, 1, "uBlur", blur);
        bind(combineProgram, 2, "uDepth", depth);
        bind(combineProgram, 3, "uFocus", focus[latest]);
        glUniform2f(glGetUniformLocation(combineProgram, "uBlurTexel"), 1.0f / halfWidth, 1.0f / halfHeight);
        glUniform2f(glGetUniformLocation(combineProgram, "uDepthParams"), projection.m[10], projection.m[14]);
        glUniform1f(glGetUniformLocation(combineProgram, "uStrength"), Math.min(scene.dof, 1.0f));
        glUniform1f(glGetUniformLocation(combineProgram, "uMaxCoC"), MAX_COC);
        glUniform1f(glGetUniformLocation(combineProgram, "uTexelY"), 1.0f / height);
        quad.draw();

        glActiveTexture(GL_TEXTURE0);
        return result;
    }

    void destroy() {
        destroyTargets();
        quad.destroy();

        for (int i = 0; i < 2; i++) {
            glDeleteFramebuffers(focusFbo[i]);
            glDeleteTextures(focus[i]);
        }

        glDeleteProgram(focusProgram);
        glDeleteProgram(prefilterProgram);
        glDeleteProgram(blurProgram);
        glDeleteProgram(combineProgram);
    }

    private static void bind(int program, int unit, String name, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glUniform1i(glGetUniformLocation(program, name), unit);
    }

    private static int texture(int w, int h, int format, int layout, int filter) {
        int texture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, format, w, h, 0, layout, GL_FLOAT, (ByteBuffer) null);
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

        glDeleteFramebuffers(halfFbo);
        glDeleteFramebuffers(blurFbo);
        glDeleteFramebuffers(resultFbo);
        glDeleteTextures(half);
        glDeleteTextures(blur);
        glDeleteTextures(result);
    }
}
