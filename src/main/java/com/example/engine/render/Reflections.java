package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;

import static org.lwjgl.opengl.GL33.*;

final class Reflections {
    static final float MAX_ROUGHNESS = 0.6f;
    static final int STEPS = 56;

    private int traceProgram;
    private int compositeProgram;
    private int target;
    private int targetFbo;
    private int width;
    private int height;
    private int frame;
    private final FullScreen quad = new FullScreen();

    void init(Shader shader) {
        traceProgram = shader.load("post", "ssr");
        compositeProgram = shader.load("post", "ssrComposite");

        glUseProgram(traceProgram);
        glUniform1i(glGetUniformLocation(traceProgram, "uDepth"), 0);
        glUniform1i(glGetUniformLocation(traceProgram, "uColor"), 1);
        glUniform1i(glGetUniformLocation(traceProgram, "uMirror"), 2);
        glUniform1i(glGetUniformLocation(traceProgram, "uGloss"), 3);
        glUniform1i(glGetUniformLocation(traceProgram, "uFacing"), 4);
        glUseProgram(compositeProgram);
        glUniform1i(glGetUniformLocation(compositeProgram, "uReflection"), 0);
        glUniform1i(glGetUniformLocation(compositeProgram, "uMirror"), 1);
        glUniform1i(glGetUniformLocation(compositeProgram, "uGloss"), 2);
        glUseProgram(0);
    }

    static int half(int size) {
        return Math.max((size + 1) / 2, 1);
    }

    void apply(PostProcess post, int depth, Matrix projection, Matrix view) {
        int w = half(post.width());
        int h = half(post.height());

        if (w != width || h != height) {
            resize(w, h);
        }

        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glBindFramebuffer(GL_FRAMEBUFFER, targetFbo);
        glViewport(0, 0, width, height);
        glUseProgram(traceProgram);
        bind(0, depth);
        bind(1, post.grabTexture());
        bind(2, post.mirrorTexture());
        bind(3, post.glossTexture());
        bind(4, post.facingTexture());
        glUniformMatrix4fv(glGetUniformLocation(traceProgram, "uProj"), false, projection.toArray());
        glUniformMatrix4fv(glGetUniformLocation(traceProgram, "uInvProj"), false, Matrix.inverse(projection).toArray());
        glUniformMatrix4fv(glGetUniformLocation(traceProgram, "uView"), false, view.toArray());
        glUniform2f(glGetUniformLocation(traceProgram, "uDepthParams"), projection.m[10], projection.m[14]);
        glUniform1f(glGetUniformLocation(traceProgram, "uFrame"), frame++ % 64);
        glUniform1f(glGetUniformLocation(traceProgram, "uMaxRough"), MAX_ROUGHNESS);
        glUniform1f(glGetUniformLocation(traceProgram, "uMaxLod"), levels(post.width(), post.height()) - 1);
        glUniform1i(glGetUniformLocation(traceProgram, "uSteps"), STEPS);
        quad.draw();

        post.begin();
        glViewport(0, 0, post.width(), post.height());
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE);
        glUseProgram(compositeProgram);
        bind(0, target);
        bind(1, post.mirrorTexture());
        bind(2, post.glossTexture());
        quad.draw();
        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
        glActiveTexture(GL_TEXTURE0);
    }

    static int levels(int w, int h) {
        return 32 - Integer.numberOfLeadingZeros(Math.max(Math.max(w, h), 1));
    }

    void destroy() {
        if (target != 0) {
            glDeleteFramebuffers(targetFbo);
            glDeleteTextures(target);
        }
        glDeleteProgram(traceProgram);
        glDeleteProgram(compositeProgram);
        quad.destroy();
    }

    private void resize(int w, int h) {
        if (target != 0) {
            glDeleteFramebuffers(targetFbo);
            glDeleteTextures(target);
        }

        width = w;
        height = h;
        target = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, target);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, w, h, 0, GL_RGBA, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        targetFbo = FullScreen.target(target, "Spiegelpuffer");
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    private static void bind(int unit, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
    }
}
