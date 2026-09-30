package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Scene;

import static org.lwjgl.opengl.GL33.*;

final class Volumetric {
    private static final String[] NAME_CASCADE_CENTRE = Shader.names("uCascadeCentre[", 32);
    private static final String[] NAME_CASCADE_END = Shader.names("uCascadeEnd[", 32);
    private static final String[] NAME_CASCADE_MATRIX = Shader.names("uCascadeMatrix[", 32);
    private static final float REACH = 60.0f;

    private int marchProgram;
    private int blurProgram;
    private int addProgram;

    private int marchTexture;
    private int marchFbo;
    private int blurTexture;
    private int blurFbo;

    private int width;
    private int height;
    private int halfWidth;
    private int halfHeight;
    private float frame;

    private final FullScreen quad = new FullScreen();

    void init(Shader shader) {
        marchProgram = shader.load("post", "volumetric");
        glUseProgram(marchProgram);
        String[] units = { "uDepth", "uShadowMap", "uLights", "uClusters", "uLocalShadow" };

        for (int i = 0; i < units.length; i++) {
            glUniform1i(glGetUniformLocation(marchProgram, units[i]), i);
        }
        glUseProgram(0);
        blurProgram = shader.load("post", "volumetricBlur");
        addProgram = shader.load("post", "fogAdd");
    }

    static boolean wanted(Scene scene) {
        return scene.fog > 0.0f && scene.volumetric > 0.0f;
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

        marchTexture = target(halfWidth, halfHeight);
        marchFbo = FullScreen.target(marchTexture, "Lichtstrahlen");
        blurTexture = target(halfWidth, halfHeight);
        blurFbo = FullScreen.target(blurTexture, "Lichtstrahlen geglaettet");

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    void march(Scene scene, Matrix view, Matrix projection, Vertex eye, int depth, Renderer.LightInputs inputs) {
        glBindFramebuffer(GL_FRAMEBUFFER, marchFbo);
        glViewport(0, 0, halfWidth, halfHeight);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);

        glUseProgram(marchProgram);
        texture(marchProgram, "uDepth", 0, GL_TEXTURE_2D, depth);
        texture(marchProgram, "uShadowMap", 1, GL_TEXTURE_2D_ARRAY, inputs.sunShadows);
        texture(marchProgram, "uLights", 2, GL_TEXTURE_BUFFER, inputs.lights);
        texture(marchProgram, "uClusters", 3, GL_TEXTURE_BUFFER, inputs.clusters);
        texture(marchProgram, "uLocalShadow", 4, GL_TEXTURE_2D, inputs.localShadows);

        glUniformMatrix4fv(location(marchProgram, "uInvViewProj"), false, Matrix.inverse(projection.multiply(view)).toArray());
        glUniformMatrix4fv(location(marchProgram, "uView"), false, view.toArray());
        glUniform3f(location(marchProgram, "uEye"), eye.x, eye.y, eye.z);
        glUniform2f(location(marchProgram, "uFullSize"), width, height);

        Vertex sun = scene.sun.negate().normalize();
        glUniform3f(location(marchProgram, "uSunDir"), sun.x, sun.y, sun.z);
        glUniform3f(location(marchProgram, "uSunColor"), scene.sunColor.x, scene.sunColor.y, scene.sunColor.z);

        glUniform1i(location(marchProgram, "uCascadeCount"), inputs.cascades.count());

        for (int i = 0; i < inputs.cascades.count(); i++) {
            glUniformMatrix4fv(location(marchProgram, NAME_CASCADE_MATRIX[i]), false, inputs.cascades.matrix(i).toArray());
            Vertex centre = inputs.cascades.centre(i);
            glUniform3f(location(marchProgram, NAME_CASCADE_CENTRE[i]), centre.x, centre.y, centre.z);
            glUniform1f(location(marchProgram, NAME_CASCADE_END[i]), inputs.cascades.end(i));
        }

        glUniform1i(location(marchProgram, "uShadowBase"), inputs.shadowBase);
        glUniform4f(location(marchProgram, "uClusterParams"), inputs.cluster[0], inputs.cluster[1],
                inputs.cluster[2], inputs.cluster[3]);
        glUniform1f(location(marchProgram, "uDensity"), scene.fog);
        glUniform1f(location(marchProgram, "uStrength"), scene.volumetric * 4.0f);
        glUniform1f(location(marchProgram, "uFrame"), frame = (frame + 1.0f) % 64.0f);
        glUniform1f(location(marchProgram, "uReach"), REACH);

        quad.draw();

        glBindFramebuffer(GL_FRAMEBUFFER, blurFbo);
        glUseProgram(blurProgram);
        texture(blurProgram, "uSource", 0, GL_TEXTURE_2D, marchTexture);
        texture(blurProgram, "uDepth", 1, GL_TEXTURE_2D, depth);
        glUniform2f(location(blurProgram, "uTexel"), 1.0f / halfWidth, 1.0f / halfHeight);
        glUniform2f(location(blurProgram, "uDepthParams"), projection.m[10], projection.m[14]);
        quad.draw();

        glActiveTexture(GL_TEXTURE0);
        glEnable(GL_DEPTH_TEST);
    }

    void addTo(int fbo) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(0, 0, width, height);
        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE);

        glUseProgram(addProgram);
        texture(addProgram, "uSource", 0, GL_TEXTURE_2D, blurTexture);
        quad.draw();

        glDisable(GL_BLEND);
    }

    void destroy() {
        destroyTargets();
        quad.destroy();
        glDeleteProgram(marchProgram);
        glDeleteProgram(blurProgram);
        glDeleteProgram(addProgram);
    }

    private static void texture(int program, String name, int unit, int type, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(type, texture);
        glUniform1i(glGetUniformLocation(program, name), unit);
    }

    private static int location(int program, String name) {
        return glGetUniformLocation(program, name);
    }

    private static int target(int w, int h) {
        int texture = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R11F_G11F_B10F, w, h, 0, GL_RGB, GL_FLOAT, (ByteBuffer) null);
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

        glDeleteFramebuffers(marchFbo);
        glDeleteFramebuffers(blurFbo);
        glDeleteTextures(marchTexture);
        glDeleteTextures(blurTexture);
    }
}
