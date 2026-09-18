package com.example.render;

import java.nio.ByteBuffer;
import java.util.List;

import com.example.math.Matrix;
import com.example.math.Vertex;

import static org.lwjgl.opengl.GL33.*;

public class EnvMap {
    private static final int ENV_SIZE = 512;
    private static final int IRRADIANCE_SIZE = 48;
    private static final int PREFILTER_SIZE = 256;
    private static final int PREFILTER_MIPS = 6;
    private static final int BRDF_SIZE = 256;

    private static final float NEAR_PLANE = 0.1f;
    private static final float FAR_PLANE = 100.0f;

    private static final Vertex[] FORWARD = {
        new Vertex(1, 0, 0), new Vertex(-1, 0, 0), new Vertex(0, 1, 0),
        new Vertex(0, -1, 0), new Vertex(0, 0, 1), new Vertex(0, 0, -1)
    };

    private static final Vertex[] UP = {
        new Vertex(0, -1, 0), new Vertex(0, -1, 0), new Vertex(0, 0, 1),
        new Vertex(0, 0, -1), new Vertex(0, -1, 0), new Vertex(0, -1, 0)
    };

    private int fbo;
    private int depthBuffer;

    public static final int MAX_PROBES = 4;

    private int environment;
    private int brdf;

    private final int[] irradiance = new int[MAX_PROBES];
    private final int[] prefiltered = new int[MAX_PROBES];
    private final Vertex[] probes = new Vertex[MAX_PROBES];

    private int probeCount = 1;

    private int irradianceProgram;
    private int prefilterProgram;
    private int brdfProgram;

    private final FullScreen quad = new FullScreen();

    public void init(Shader shader) {
        irradianceProgram = shader.load("sky", "irradiance");
        prefilterProgram = shader.load("sky", "prefilter");
        brdfProgram = shader.load("post", "brdf");

        environment = cube(ENV_SIZE, true);

        for (int i = 0; i < MAX_PROBES; i++) {
            irradiance[i] = cube(IRRADIANCE_SIZE, false);
            prefiltered[i] = cube(PREFILTER_SIZE, true);
            probes[i] = new Vertex(0, 0, 0);
        }

        depthBuffer = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, depthBuffer);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, ENV_SIZE, ENV_SIZE);

        fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                GL_TEXTURE_CUBE_MAP_POSITIVE_X, environment, 0);

        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException("Umgebungspuffer unvollstaendig.");
        }

        bakeBrdf();

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindRenderbuffer(GL_RENDERBUFFER, 0);
        glBindTexture(GL_TEXTURE_CUBE_MAP, 0);
    }

    public void capture(EnvDrawer drawer, List<Vertex> positions, int bounces) {
        probeCount = Math.min(Math.max(positions.size(), 1), MAX_PROBES);

        for (int i = 0; i < probeCount; i++) {
            probes[i] = positions.isEmpty() ? new Vertex(0, 1, 0) : positions.get(i);

            for (int round = 0; round < bounces; round++) {
                captureFaces(drawer, probes[i], round > 0);
                convolve(i);
            }
        }
    }

    public int probeCount() {
        return probeCount;
    }

    public int nearest(Vertex position) {
        int best = 0;
        float shortest = Float.MAX_VALUE;

        for (int i = 0; i < probeCount; i++) {
            float distance = probes[i].subtract(position).length();

            if (distance < shortest) {
                shortest = distance;
                best = i;
            }
        }

        return best;
    }

    private void captureFaces(EnvDrawer drawer, Vertex probe, boolean withScene) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(0, 0, ENV_SIZE, ENV_SIZE);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT,
                GL_RENDERBUFFER, withScene ? depthBuffer : 0);

        Matrix projection = faceProjection();

        for (int face = 0; face < 6; face++) {
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                    GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, environment, 0);

            glDisable(GL_DEPTH_TEST);
            drawer.drawSky(faceInverse(face, probe), probe);

            if (withScene) {
                glEnable(GL_DEPTH_TEST);
                glClear(GL_DEPTH_BUFFER_BIT);
                drawer.drawScene(faceView(face, probe), projection, probe);
            }
        }

        glDisable(GL_DEPTH_TEST);

        glBindTexture(GL_TEXTURE_CUBE_MAP, environment);
        glGenerateMipmap(GL_TEXTURE_CUBE_MAP);
    }

    private void convolve(int probe) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, 0);

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_CUBE_MAP, environment);

        glUseProgram(irradianceProgram);
        glUniform1i(glGetUniformLocation(irradianceProgram, "uEnvMap"), 0);
        glViewport(0, 0, IRRADIANCE_SIZE, IRRADIANCE_SIZE);

        for (int face = 0; face < 6; face++) {
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                    GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, irradiance[probe], 0);
            glUniformMatrix4fv(glGetUniformLocation(irradianceProgram, "uInvViewProj"),
                    false, faceInverse(face, new Vertex(0, 0, 0)).toArray());
            quad.draw();
        }

        glUseProgram(prefilterProgram);
        glUniform1i(glGetUniformLocation(prefilterProgram, "uEnvMap"), 0);
        glUniform1f(glGetUniformLocation(prefilterProgram, "uEnvSize"), ENV_SIZE);

        for (int mip = 0; mip < PREFILTER_MIPS; mip++) {
            int size = PREFILTER_SIZE >> mip;
            float roughness = (float) mip / (PREFILTER_MIPS - 1);

            glViewport(0, 0, size, size);
            glUniform1f(glGetUniformLocation(prefilterProgram, "uRoughness"), roughness);

            for (int face = 0; face < 6; face++) {
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                        GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, prefiltered[probe], mip);
                glUniformMatrix4fv(glGetUniformLocation(prefilterProgram, "uInvViewProj"),
                        false, faceInverse(face, new Vertex(0, 0, 0)).toArray());
                quad.draw();
            }
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindTexture(GL_TEXTURE_CUBE_MAP, 0);
    }

    private void bakeBrdf() {
        brdf = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, brdf);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RG16F, BRDF_SIZE, BRDF_SIZE, 0,
                GL_RG, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, brdf, 0);
        glViewport(0, 0, BRDF_SIZE, BRDF_SIZE);
        glDisable(GL_DEPTH_TEST);

        glUseProgram(brdfProgram);
        quad.draw();

        glEnable(GL_DEPTH_TEST);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    public int irradianceMap(int probe) {
        return irradiance[Math.min(probe, MAX_PROBES - 1)];
    }

    public int prefilterMap(int probe) {
        return prefiltered[Math.min(probe, MAX_PROBES - 1)];
    }

    public int brdfLut() {
        return brdf;
    }

    public float maxLod() {
        return PREFILTER_MIPS - 1;
    }

    public void destroy() {
        quad.destroy();

        glDeleteFramebuffers(fbo);
        glDeleteRenderbuffers(depthBuffer);
        glDeleteTextures(environment);
        glDeleteTextures(brdf);

        for (int i = 0; i < MAX_PROBES; i++) {
            glDeleteTextures(irradiance[i]);
            glDeleteTextures(prefiltered[i]);
        }

        glDeleteProgram(irradianceProgram);
        glDeleteProgram(prefilterProgram);
        glDeleteProgram(brdfProgram);
    }

    private static Matrix faceProjection() {
        return Matrix.perspective(90.0f, 1.0f, NEAR_PLANE, FAR_PLANE);
    }

    private static Matrix faceView(int face, Vertex eye) {
        return Matrix.lookAt(eye, eye.add(FORWARD[face]), UP[face]);
    }

    private static Matrix faceInverse(int face, Vertex eye) {
        return Matrix.inverse(faceProjection().multiply(faceView(face, eye)));
    }

    private static int cube(int size, boolean mipmaps) {
        int texture = glGenTextures();

        glBindTexture(GL_TEXTURE_CUBE_MAP, texture);

        for (int face = 0; face < 6; face++) {
            glTexImage2D(GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, 0, GL_RGBA16F,
                    size, size, 0, GL_RGBA, GL_FLOAT, (ByteBuffer) null);
        }

        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MIN_FILTER,
                mipmaps ? GL_LINEAR_MIPMAP_LINEAR : GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);

        if (mipmaps) {
            glGenerateMipmap(GL_TEXTURE_CUBE_MAP);
        }

        return texture;
    }
}
