package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Scene;
import com.example.engine.sky.Daylight;

import static org.lwjgl.opengl.GL33.*;

public class Sky {
    static final int VIEW_WIDTH = 192;
    static final int VIEW_HEIGHT = 108;

    private int program;
    private int transmittanceProgram;
    private int viewProgram;
    private int transmittance;
    private int view;
    private int viewFbo;
    private final FullScreen quad = new FullScreen();

    public void init(Shader shader) {
        program = shader.load("sky");
        transmittanceProgram = shader.load("post", "transmittance");
        viewProgram = shader.load("post", "skyview");

        transmittance = target(256, 64);
        int fbo = FullScreen.target(transmittance, "Durchlaessigkeit");
        glViewport(0, 0, 256, 64);
        glDisable(GL_DEPTH_TEST);
        glUseProgram(transmittanceProgram);
        quad.draw();
        glDeleteFramebuffers(fbo);

        view = target(VIEW_WIDTH, VIEW_HEIGHT);
        viewFbo = FullScreen.target(view, "Himmelsansicht");
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glEnable(GL_DEPTH_TEST);
    }

    public void update(Scene scene, Vertex eye) {
        if (!scene.atmosphere) {
            return;
        }

        glBindFramebuffer(GL_FRAMEBUFFER, viewFbo);
        glViewport(0, 0, VIEW_WIDTH, VIEW_HEIGHT);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glUseProgram(viewProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, transmittance);
        glUniform1i(glGetUniformLocation(viewProgram, "uTransmittance"), 0);
        setVertex(viewProgram, "uSunTo", scene.sunDirection);
        glUniform1f(glGetUniformLocation(viewProgram, "uHeight"), Math.max(eye.y, 0.0f) + 2.0f);
        quad.draw();

        glEnable(GL_DEPTH_TEST);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    public void draw(Scene scene, Matrix inverseViewProj, Vertex eye, boolean disc) {
        glUseProgram(program);
        glDepthFunc(GL_LEQUAL);

        glUniformMatrix4fv(location("uInvViewProj"), false, inverseViewProj.toArray());
        setVertex("uViewPos", eye);

        setVertex("uSkyColor", scene.skyHorizon);
        setVertex("uZenithColor", scene.skyZenith);
        setVertex("uGroundColor", scene.skyGround);

        setVertex("uSunDir", scene.sun.negate().normalize());
        setVertex("uSunColor", scene.sunColor);
        glUniform1f(location("uSunSize"), (float) Math.cos(Renderer.SUN_ANGULAR_RADIUS));

        glUniform1i(location("uMoon"), scene.moon ? 1 : 0);
        glUniform1i(location("uDisc"), disc ? 1 : 0);
        glUniform1i(location("uAtmosphere"), scene.atmosphere ? 1 : 0);

        if (scene.atmosphere) {
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, view);
            glUniform1i(location("uSkyView"), 0);
            setVertex("uSunTo", scene.sunDirection);
            setVertex("uMoonTo", scene.moonDirection);
            setVertex("uSunOutside", scene.sunOutside);

            setVertex("uSunLight", scene.sunLight);
            glUniform1f(location("uNight"), night(scene));
            glUniform1f(location("uClouds"), scene.clouds);
            glUniform2f(location("uCloudOffset"), -scene.wind.x * scene.clock, -scene.wind.z * scene.clock);
            setVertex("uLightTo", scene.sun.negate().normalize());
            setVertex("uLightColor", scene.sunColor);
            glUniform1f(location("uOvercast"), scene.overcast);
            setVertex("uCloudLight", scene.cloudLight);
            glUniform1f(location("uFlash"), scene.lightning);
        }

        quad.draw();

        glDepthFunc(GL_LESS);
    }

    static float night(Scene scene) {
        float height = Daylight.elevation(scene.sunDirection);
        float t = Math.min(Math.max((height + 2.0f) / (Daylight.NIGHT + 2.0f), 0.0f), 1.0f);
        return t * t * (3 - 2 * t);
    }

    public void destroy() {
        quad.destroy();
        glDeleteProgram(program);
        glDeleteProgram(transmittanceProgram);
        glDeleteProgram(viewProgram);
        glDeleteFramebuffers(viewFbo);
        glDeleteTextures(transmittance);
        glDeleteTextures(view);
    }

    private static int target(int w, int h) {
        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, w, h, 0, GL_RGBA, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }

    private int location(String name) {
        return glGetUniformLocation(program, name);
    }

    private void setVertex(String name, Vertex value) {
        setVertex(program, name, value);
    }

    private static void setVertex(int target, String name, Vertex value) {
        glUniform3f(glGetUniformLocation(target, name), value.x, value.y, value.z);
    }
}
