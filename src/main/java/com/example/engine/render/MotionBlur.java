package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;

import static org.lwjgl.opengl.GL33.*;

final class MotionBlur {
    private int program;
    private int target;
    private int targetFbo;
    private int width;
    private int height;
    private int frame;
    private final FullScreen quad = new FullScreen();

    void init(Shader shader) {
        program = shader.load("post", "motionBlur");
    }

    int apply(int source, int depth, int velocity, boolean motion, Matrix reproject, Matrix projection, int w, int h,
              float amount) {
        if (w != width || h != height) {
            resize(w, h);
        }

        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glBindFramebuffer(GL_FRAMEBUFFER, targetFbo);
        glViewport(0, 0, width, height);
        glUseProgram(program);
        bind(0, "uSource", source);
        bind(1, "uDepth", depth);
        bind(2, "uVelocity", velocity);
        glUniformMatrix4fv(glGetUniformLocation(program, "uReproject"), false, reproject.toArray());
        glUniform2f(glGetUniformLocation(program, "uTexel"), 1.0f / width, 1.0f / height);
        glUniform2f(glGetUniformLocation(program, "uDepthParams"), projection.m[10], projection.m[14]);
        glUniform1f(glGetUniformLocation(program, "uAmount"), amount);
        glUniform1f(glGetUniformLocation(program, "uFrame"), frame++ % 64);
        glUniform1i(glGetUniformLocation(program, "uMotion"), motion ? 1 : 0);
        quad.draw();
        glActiveTexture(GL_TEXTURE0);
        return target;
    }

    void destroy() {
        if (target != 0) {
            glDeleteFramebuffers(targetFbo);
            glDeleteTextures(target);
        }
        glDeleteProgram(program);
        quad.destroy();
    }

    private void bind(int unit, String name, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glUniform1i(glGetUniformLocation(program, name), unit);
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
        targetFbo = FullScreen.target(target, "Bewegungsunschaerfe");
        glBindTexture(GL_TEXTURE_2D, 0);
    }
}
