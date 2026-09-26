package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Water;

import static org.lwjgl.opengl.GL33.*;

public class PostProcess {
    static final int MSAA = 4;
    private static final int BLOOM_LEVELS = 5;
    private static final float THRESHOLD = 1.0f;

    private int downProgram;
    private int upProgram;
    private int compositeProgram;
    private int underwaterProgram;
    private int extraFbo;
    private int extraColor;

    private int sceneFbo;
    private int sceneColor;
    private int sceneDepth;
    private static final int[] DRAW_ALL = { GL_COLOR_ATTACHMENT0, GL_COLOR_ATTACHMENT1, GL_COLOR_ATTACHMENT2,
            GL_COLOR_ATTACHMENT3 };

    private final int[] surfaceBuffers = new int[3];
    private boolean attached;
    private final int[] surfaceTextures = new int[3];
    private int surfaceFbo;

    private int resolveFbo;
    private int resolveColor;

    private int grabFbo;
    private int grabColor;

    private final int[] bloomFbo = new int[BLOOM_LEVELS];
    private final int[] bloomColor = new int[BLOOM_LEVELS];
    private final int[] bloomWidth = new int[BLOOM_LEVELS];
    private final int[] bloomHeight = new int[BLOOM_LEVELS];

    private int width;
    private int height;
    private int outputWidth;
    private int sourceWidth;
    private int sourceHeight;
    private int tonemap;
    private int outputHeight;
    private int samples;
    private int frame;
    private int adapted;
    private boolean automatic;
    private int lut;

    private final FullScreen quad = new FullScreen();

    public void init(Shader shader) {
        downProgram = shader.load("post", "bloomDown");
        upProgram = shader.load("post", "bloomUp");
        compositeProgram = shader.load("post", "composite");
        underwaterProgram = shader.load("post", "underwater");
    }

    void resize(int width, int height, int samples) {
        if (width == this.width && height == this.height && samples == this.samples) {
            return;
        }

        destroyTargets();

        this.width = width;
        this.height = height;
        this.samples = samples;

        sceneColor = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, sceneColor);
        glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, GL_RGBA16F, width, height);

        sceneDepth = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, sceneDepth);
        glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, GL_DEPTH_COMPONENT24, width, height);

        sceneFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, sceneColor);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, sceneDepth);

        int[] formats = { GL_RGBA16F, GL_R11F_G11F_B10F, GL_RG16F };

        for (int i = 0; i < 3; i++) {
            surfaceTextures[i] = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, surfaceTextures[i]);
            glTexImage2D(GL_TEXTURE_2D, 0, formats[i], width, height, 0, GL_RGBA, GL_FLOAT, (ByteBuffer) null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        }

        for (int i = 0; i < 3; i++) {
            if (samples > 0) {
                surfaceBuffers[i] = glGenRenderbuffers();
                glBindRenderbuffer(GL_RENDERBUFFER, surfaceBuffers[i]);
                glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, formats[i], width, height);
                glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1 + i, GL_RENDERBUFFER, surfaceBuffers[i]);
            } else {
                surfaceBuffers[i] = 0;
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1 + i, GL_TEXTURE_2D, surfaceTextures[i], 0);
                attached = true;
            }
        }
        glDrawBuffer(GL_COLOR_ATTACHMENT0);
        GlError.requireComplete("HDR-Puffer");

        surfaceFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, surfaceFbo);

        for (int i = 0; i < 3; i++) {
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0 + i, GL_TEXTURE_2D, surfaceTextures[i], 0);
        }
        GlError.requireComplete("Oberflaechenpuffer");

        resolveColor = colorTexture(width, height, GL_RGBA16F, false);
        resolveFbo = FullScreen.target(resolveColor, "Aufloesungspuffer");

        extraColor = colorTexture(width, height, GL_RGBA16F, false);
        extraFbo = FullScreen.target(extraColor, "Unterwasserpuffer");

        grabColor = colorTexture(width, height, GL_RGBA16F, true);
        grabFbo = FullScreen.target(grabColor, "Hintergrundpuffer");
        glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);

        for (int i = 0; i < BLOOM_LEVELS; i++) {
            bloomWidth[i] = Math.max(width >> (i + 1), 1);
            bloomHeight[i] = Math.max(height >> (i + 1), 1);
            bloomColor[i] = colorTexture(bloomWidth[i], bloomHeight[i], GL_R11F_G11F_B10F, false);
            bloomFbo[i] = FullScreen.target(bloomColor[i], "Ueberstrahlpuffer");
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindRenderbuffer(GL_RENDERBUFFER, 0);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    public void begin() {
        glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo);
        glViewport(0, 0, width, height);

        if (samples > 1) {
            glEnable(GL_MULTISAMPLE);
        } else {
            glDisable(GL_MULTISAMPLE);
        }
    }

    public int sceneFbo() {
        return sceneFbo;
    }

    void surfaces(boolean on) {
        glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo);

        if (on) {
            attachSurfaces(true);
            glDrawBuffers(DRAW_ALL);
            float[] zero = { 0.0f, 0.0f, 0.0f, 0.0f };

            for (int i = 1; i <= 3; i++) {
                glClearBufferfv(GL_COLOR, i, zero);
            }
        } else {
            glDrawBuffer(GL_COLOR_ATTACHMENT0);
        }
    }

    private void attachSurfaces(boolean on) {
        if (samples > 0 || attached == on) {
            return;
        }

        for (int i = 0; i < 3; i++) {
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1 + i, GL_TEXTURE_2D, on ? surfaceTextures[i] : 0, 0);
        }
        attached = on;
    }

    void resolveSurfaces() {
        if (samples == 0) {
            glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo);
            attachSurfaces(false);
            return;
        }

        glBindFramebuffer(GL_READ_FRAMEBUFFER, sceneFbo);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, surfaceFbo);

        for (int i = 0; i < 3; i++) {
            glReadBuffer(GL_COLOR_ATTACHMENT1 + i);
            glDrawBuffer(GL_COLOR_ATTACHMENT0 + i);
            glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_NEAREST);
        }

        glReadBuffer(GL_COLOR_ATTACHMENT0);
        glBindFramebuffer(GL_FRAMEBUFFER, sceneFbo);
        glReadBuffer(GL_COLOR_ATTACHMENT0);
    }

    int mirrorTexture() {
        return surfaceTextures[0];
    }

    int glossTexture() {
        return surfaceTextures[1];
    }

    int facingTexture() {
        return surfaceTextures[2];
    }

    int width() {
        return width;
    }

    int height() {
        return height;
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
        GlError.check("Hintergrund einfrieren");
    }

    int resolve(Volumetric shafts) {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, sceneFbo);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, resolveFbo);
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height,
                GL_COLOR_BUFFER_BIT, GL_NEAREST);

        if (shafts != null) {
            shafts.addTo(resolveFbo);
        }

        glDisable(GL_MULTISAMPLE);
        glDisable(GL_DEPTH_TEST);
        return resolveColor;
    }

    int underwater(int source, int depth, Matrix projection,
                   Water water, float below, float[] ambient, float time) {
        glBindFramebuffer(GL_FRAMEBUFFER, extraFbo);
        glViewport(0, 0, width, height);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glUseProgram(underwaterProgram);
        bind(underwaterProgram, 0, "uSource", source);
        bind(underwaterProgram, 1, "uDepth", depth);
        glUniformMatrix4fv(glGetUniformLocation(underwaterProgram, "uInvProj"), false,
                Matrix.inverse(projection).toArray());
        glUniform3f(glGetUniformLocation(underwaterProgram, "uColor"), water.color.x, water.color.y, water.color.z);
        glUniform3f(glGetUniformLocation(underwaterProgram, "uAmbient"), ambient[0], ambient[1], ambient[2]);
        glUniform1f(glGetUniformLocation(underwaterProgram, "uClarity"), water.clarity);
        glUniform1f(glGetUniformLocation(underwaterProgram, "uDepthBelow"), below);
        glUniform1f(glGetUniformLocation(underwaterProgram, "uTime"), time);
        quad.draw();
        glActiveTexture(GL_TEXTURE0);
        return extraColor;
    }

    void camera(int adaptedTexture, boolean auto, int lutTexture) {
        adapted = adaptedTexture;
        automatic = auto && adaptedTexture != 0;
        lut = lutTexture;
    }

    void source(int width, int height) {
        sourceWidth = width;
        sourceHeight = height;
    }

    void tonemap(int curve) {
        tonemap = curve;
    }

    void output(int width, int height) {
        outputWidth = width;
        outputHeight = height;
    }

    void finish(Scene scene, int source, float sharpen) {
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);

        if (scene.bloomStrength > 0.0f) {
            bloom(source);
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, outputWidth > 0 ? outputWidth : width, outputHeight > 0 ? outputHeight : height);

        glUseProgram(compositeProgram);
        bind(compositeProgram, 0, "uScene", source);
        bind(compositeProgram, 1, "uBloom", bloomColor[0]);
        glUniform1f(glGetUniformLocation(compositeProgram, "uExposure"), scene.exposure);
        glUniform1f(glGetUniformLocation(compositeProgram, "uBloomStrength"), scene.bloomStrength);
        glUniform1f(glGetUniformLocation(compositeProgram, "uFrame"), frame++ % 64);
        glUniform1f(glGetUniformLocation(compositeProgram, "uSharpen"), sharpen);
        glUniform2f(glGetUniformLocation(compositeProgram, "uTexel"), 1.0f / (sourceWidth > 0 ? sourceWidth : width),
                1.0f / (sourceHeight > 0 ? sourceHeight : height));
        glUniform1i(glGetUniformLocation(compositeProgram, "uTonemap"), tonemap);
        bind(compositeProgram, 2, "uAdapted", adapted);
        glActiveTexture(GL_TEXTURE3);
        glBindTexture(GL_TEXTURE_3D, lut);
        glUniform1i(glGetUniformLocation(compositeProgram, "uLut"), 3);
        glUniform1i(glGetUniformLocation(compositeProgram, "uAuto"), automatic ? 1 : 0);
        glUniform1i(glGetUniformLocation(compositeProgram, "uGrade"), lut != 0 ? 1 : 0);
        quad.draw();
        glActiveTexture(GL_TEXTURE3);
        glBindTexture(GL_TEXTURE_3D, 0);
        glActiveTexture(GL_TEXTURE0);

        glEnable(GL_DEPTH_TEST);
    }

    private void bloom(int first) {
        glUseProgram(downProgram);

        for (int i = 0; i < BLOOM_LEVELS; i++) {
            int source = i == 0 ? first : bloomColor[i - 1];
            int sourceWidth = i == 0 ? width : bloomWidth[i - 1];
            int sourceHeight = i == 0 ? height : bloomHeight[i - 1];

            glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo[i]);
            glViewport(0, 0, bloomWidth[i], bloomHeight[i]);
            bind(downProgram, 0, "uSource", source);
            glUniform2f(glGetUniformLocation(downProgram, "uTexel"), 1.0f / sourceWidth, 1.0f / sourceHeight);
            glUniform1f(glGetUniformLocation(downProgram, "uThreshold"), i == 0 ? THRESHOLD : 0.0f);
            quad.draw();
        }

        glUseProgram(upProgram);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE);

        for (int i = BLOOM_LEVELS - 1; i > 0; i--) {
            glBindFramebuffer(GL_FRAMEBUFFER, bloomFbo[i - 1]);
            glViewport(0, 0, bloomWidth[i - 1], bloomHeight[i - 1]);
            bind(upProgram, 0, "uSource", bloomColor[i]);
            glUniform2f(glGetUniformLocation(upProgram, "uTexel"), 1.0f / bloomWidth[i], 1.0f / bloomHeight[i]);
            quad.draw();
        }

        glDisable(GL_BLEND);
    }

    public void destroy() {
        destroyTargets();
        quad.destroy();

        glDeleteProgram(downProgram);
        glDeleteProgram(upProgram);
        glDeleteProgram(compositeProgram);
        glDeleteProgram(underwaterProgram);
    }

    private static int colorTexture(int w, int h, int format, boolean mipmaps) {
        int texture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, format, w, h, 0, GL_RGB, GL_FLOAT, (ByteBuffer) null);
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

    private static void bind(int program, int unit, String name, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glUniform1i(glGetUniformLocation(program, name), unit);
    }

    private void destroyTargets() {
        if (width == 0) {
            return;
        }

        glDeleteFramebuffers(sceneFbo);
        glDeleteFramebuffers(resolveFbo);
        glDeleteFramebuffers(grabFbo);
        glDeleteFramebuffers(extraFbo);
        glDeleteTextures(extraColor);
        glDeleteRenderbuffers(sceneColor);
        glDeleteRenderbuffers(sceneDepth);
        glDeleteFramebuffers(surfaceFbo);

        for (int i = 0; i < 3; i++) {
            glDeleteRenderbuffers(surfaceBuffers[i]);
            glDeleteTextures(surfaceTextures[i]);
        }
        glDeleteTextures(resolveColor);
        glDeleteTextures(grabColor);

        for (int i = 0; i < BLOOM_LEVELS; i++) {
            glDeleteFramebuffers(bloomFbo[i]);
            glDeleteTextures(bloomColor[i]);
        }
    }
}
