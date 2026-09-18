package com.example.render;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

import org.lwjgl.BufferUtils;

import static org.lwjgl.opengl.GL33.*;

public class PostProcess {
    private static final int SAMPLES = 4;
    private static final float THRESHOLD = 1.0f;
    private static final int BLUR_PASSES = 6;

    private int brightProgram;
    private int blurProgram;
    private int compositeProgram;

    private int sceneFbo;
    private int sceneColor;
    private int sceneDepth;

    private int resolveFbo;
    private int resolveColor;

    private int grabFbo;
    private int grabColor;

    private final int[] bloomFbo = new int[2];
    private final int[] bloomColor = new int[2];

    private int width;
    private int height;
    private int bloomWidth;
    private int bloomHeight;

    private final FullScreen quad = new FullScreen();
    private final FloatBuffer average = BufferUtils.createFloatBuffer(4);

    private static final int READBACK_EVERY = 15;

    private int frame;
    private float exposure = 1.0f;

    private int depthTexture;
    private float near = 0.1f;
    private float far = 100.0f;
    private float focusDistance = 5.0f;
    private float focusRange = 6.0f;
    private float bokeh = 0.0f;


    public void init(Shader shader) {
        brightProgram = shader.load("post", "bright");
        blurProgram = shader.load("post", "blur");
        compositeProgram = shader.load("post", "composite");
    }

    public void resize(int width, int height) {
        if (width == this.width && height == this.height) {
            return;
        }

        destroyTargets();

        this.width = width;
        this.height = height;
        this.bloomWidth = Math.max(width / 2, 1);
        this.bloomHeight = Math.max(height / 2, 1);

        sceneColor = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, sceneColor);
        glRenderbufferStorageMultisample(GL_RENDERBUFFER, SAMPLES, GL_RGBA16F, width, height);

        sceneDepth = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, sceneDepth);
        glRenderbufferStorageMultisample(GL_RENDERBUFFER, SAMPLES, GL_DEPTH_COMPONENT24, width, height);

        sceneFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, sceneColor);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, sceneDepth);
        require("HDR-Puffer");

        resolveColor = colorTexture(width, height, true);
        resolveFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, resolveFbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, resolveColor, 0);
        require("Aufloesungspuffer");

        grabColor = colorTexture(width, height, true);
        grabFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, grabFbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, grabColor, 0);
        require("Hintergrundpuffer");
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);

        for (int i = 0; i < 2; i++) {
            bloomColor[i] = colorTexture(bloomWidth, bloomHeight, false);
            bloomFbo[i] = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo[i]);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, bloomColor[i], 0);
            require("Ueberstrahlpuffer");
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindRenderbuffer(GL_RENDERBUFFER, 0);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    public void begin() {
        glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo);
        glViewport(0, 0, width, height);
        glEnable(GL_MULTISAMPLE);
    }

    public float exposure() {
        return exposure;
    }

    public int grabTexture() {
        return grabColor;
    }

    public void grab() {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, sceneFbo);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, grabFbo);
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height,
                GL_COLOR_BUFFER_BIT, GL_NEAREST);

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, grabColor);
        glGenerateMipmap(GL_TEXTURE_2D);
        glBindTexture(GL_TEXTURE_2D, 0);

        glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo);
        glViewport(0, 0, width, height);
        GlError.check("Hintergrund einfrieren");
    }

    public void adaptExposure(float dt, float key) {
        if (++frame % READBACK_EVERY != 0) {
            return;
        }

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, resolveColor);
        glGenerateMipmap(GL_TEXTURE_2D);

        int smallest = (int) Math.floor(Math.log(Math.max(width, height)) / Math.log(2.0));
        glGetTexImage(GL_TEXTURE_2D, smallest, GL_RGBA, GL_FLOAT, average);

        float luminance = 0.2126f * average.get(0)
                + 0.7152f * average.get(1)
                + 0.0722f * average.get(2);

        if (!Float.isFinite(luminance)) {
            return;
        }

        float target = Math.min(Math.max(key / Math.max(luminance, 0.0005f), 0.25f), 4.0f);

        exposure += (target - exposure) * Math.min(dt * READBACK_EVERY * 1.5f, 1.0f);
        exposure = Math.min(Math.max(exposure, 0.25f), 4.0f);

        glBindTexture(GL_TEXTURE_2D, 0);
        GlError.check("Belichtungsautomatik");
    }

    public void focus(int depthTexture, float near, float far,
                      float focusDistance, float focusRange, float bokeh) {
        this.depthTexture = depthTexture;
        this.near = near;
        this.far = far;
        this.focusDistance = focusDistance;
        this.focusRange = focusRange;
        this.bokeh = bokeh;
    }

    public void end(float exposure, float bloomStrength) {
        this.exposure = exposure;
        glBindFramebuffer(GL_READ_FRAMEBUFFER, sceneFbo);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, resolveFbo);
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height,
                GL_COLOR_BUFFER_BIT, GL_NEAREST);

        glDisable(GL_MULTISAMPLE);
        glDisable(GL_DEPTH_TEST);

        bloom();

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, width, height);

        glUseProgram(compositeProgram);
        bind(compositeProgram, 0, "uScene", resolveColor);
        bind(compositeProgram, 1, "uBloom", bloomColor[0]);
        bind(compositeProgram, 2, "uDepth", depthTexture);
        glUniform1f(glGetUniformLocation(compositeProgram, "uNear"), near);
        glUniform1f(glGetUniformLocation(compositeProgram, "uFar"), far);
        glUniform1f(glGetUniformLocation(compositeProgram, "uFocusDistance"), focusDistance);
        glUniform1f(glGetUniformLocation(compositeProgram, "uFocusRange"), focusRange);
        glUniform1f(glGetUniformLocation(compositeProgram, "uBokeh"), bokeh);
        glUniform1f(glGetUniformLocation(compositeProgram, "uExposure"), exposure);
        glUniform1f(glGetUniformLocation(compositeProgram, "uBloomStrength"), bloomStrength);
        quad.draw();

        glEnable(GL_DEPTH_TEST);
    }

    private void bloom() {
        glViewport(0, 0, bloomWidth, bloomHeight);

        glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo[0]);
        glUseProgram(brightProgram);
        bind(brightProgram, 0, "uScene", resolveColor);
        glUniform1f(glGetUniformLocation(brightProgram, "uThreshold"), THRESHOLD);
        quad.draw();

        glUseProgram(blurProgram);
        int source = 0;

        for (int pass = 0; pass < BLUR_PASSES; pass++) {
            int target = 1 - source;
            boolean horizontal = pass % 2 == 0;

            glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo[target]);
            bind(blurProgram, 0, "uSource", bloomColor[source]);
            glUniform2f(glGetUniformLocation(blurProgram, "uDirection"),
                    horizontal ? 1.0f / bloomWidth : 0.0f,
                    horizontal ? 0.0f : 1.0f / bloomHeight);
            quad.draw();

            source = target;
        }

        if (source != 0) {
            glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo[0]);
            glUseProgram(blurProgram);
            bind(blurProgram, 0, "uSource", bloomColor[1]);
            glUniform2f(glGetUniformLocation(blurProgram, "uDirection"), 0.0f, 0.0f);
            quad.draw();
        }
    }

    public void destroy() {
        destroyTargets();
        quad.destroy();

        glDeleteProgram(brightProgram);
        glDeleteProgram(blurProgram);
        glDeleteProgram(compositeProgram);
    }

    private int colorTexture(int w, int h, boolean mipmaps) {
        int texture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, w, h, 0, GL_RGBA, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER,
                mipmaps ? GL_LINEAR_MIPMAP_LINEAR : GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        if (mipmaps) {
            glGenerateMipmap(GL_TEXTURE_2D);
        }

        return texture;
    }

    private void bind(int program, int unit, String name, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glUniform1i(glGetUniformLocation(program, name), unit);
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

        glDeleteFramebuffers(sceneFbo);
        glDeleteFramebuffers(resolveFbo);
        glDeleteFramebuffers(grabFbo);
        glDeleteFramebuffers(bloomFbo[0]);
        glDeleteFramebuffers(bloomFbo[1]);

        glDeleteRenderbuffers(sceneColor);
        glDeleteRenderbuffers(sceneDepth);

        glDeleteTextures(resolveColor);
        glDeleteTextures(grabColor);
        glDeleteTextures(bloomColor[0]);
        glDeleteTextures(bloomColor[1]);
    }
}
