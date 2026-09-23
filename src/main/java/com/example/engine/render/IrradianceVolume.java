package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

import static org.lwjgl.opengl.GL33.*;

public final class IrradianceVolume {
    public static final int MAX_X = 12;
    public static final int MAX_Y = 4;
    public static final int MAX_Z = 12;
    public static final int BOUNCES = 2;

    private static final int CUBE = 16;
    private static final float SPACING = 2.5f;
    private static final float REACH = 40.0f;

    private static final Matrix PROJECTION = Matrix.perspective(90.0f, 1.0f, 0.05f, Renderer.FAR_PLANE);

    private int projectProgram;
    private int assembleProgram;
    private int cube;
    private int depth;
    private int captureFbo;
    private int staging;
    private int stagingFbo;
    private final int[] volumes = new int[2];
    private int volumeFbo;
    private int current;
    private int cursor;

    private Vertex min = new Vertex(-1, 0, -1);
    private Vertex step = new Vertex(1, 1, 1);
    private int nx = 2;
    private int ny = 2;
    private int nz = 2;

    private final FullScreen quad = new FullScreen();

    public void init(Shader shader) {
        projectProgram = shader.load("post", "shproject");
        assembleProgram = shader.load("post", "volume");

        cube = glGenTextures();
        glBindTexture(GL_TEXTURE_CUBE_MAP, cube);

        for (int face = 0; face < 6; face++) {
            glTexImage2D(GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, 0, GL_RGBA16F, CUBE, CUBE, 0,
                    GL_RGBA, GL_FLOAT, (ByteBuffer) null);
        }
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);

        depth = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, depth);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, CUBE, CUBE);

        captureFbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, captureFbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_CUBE_MAP_POSITIVE_X, cube, 0);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
        GlError.requireComplete("Lichtgitter-Aufnahme");

        int probes = MAX_X * MAX_Y * MAX_Z;
        staging = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, staging);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, 64 * 4, (probes + 63) / 64, 0, GL_RGBA, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        stagingFbo = FullScreen.target(staging, "Lichtgitter-Zwischenspeicher");

        for (int i = 0; i < 2; i++) {
            volumes[i] = glGenTextures();
            glBindTexture(GL_TEXTURE_3D, volumes[i]);
            glTexImage3D(GL_TEXTURE_3D, 0, GL_RGBA16F, MAX_X * 4, MAX_Y, MAX_Z, 0, GL_RGBA, GL_FLOAT, (ByteBuffer) null);
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);
        }
        volumeFbo = glGenFramebuffers();

        clear(volumes[0]);
        clear(volumes[1]);

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindTexture(GL_TEXTURE_3D, 0);
    }

    public int texture() {
        return volumes[current];
    }

    public Vertex min() {
        return min;
    }

    public Vertex step() {
        return step;
    }

    public Vertex count() {
        return new Vertex(nx, ny, nz);
    }

    public int probes() {
        return nx * ny * nz;
    }

    public static float[] layout(Scene scene) {
        Vertex low;
        Vertex high;

        if (scene.probeBox) {
            low = scene.probeMin;
            high = scene.probeMax;
        } else {
            float[] a = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
            float[] b = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };

            for (Node node : scene.nodes()) {
                Vertex c = node.center();
                float r = Math.min(node.boundingRadius(), REACH);

                a[0] = Math.min(a[0], c.x - r);
                a[1] = Math.min(a[1], c.y - r);
                a[2] = Math.min(a[2], c.z - r);
                b[0] = Math.max(b[0], c.x + r);
                b[1] = Math.max(b[1], c.y + r);
                b[2] = Math.max(b[2], c.z + r);
            }

            if (a[0] > b[0]) {
                a = new float[] { -5, 0, -5 };
                b = new float[] { 5, 4, 5 };
            }

            low = new Vertex(Math.max(a[0], -REACH), Math.max(a[1], -2.0f), Math.max(a[2], -REACH));
            high = new Vertex(Math.min(b[0], REACH), Math.min(Math.max(b[1], low.y + 3.0f), low.y + 12.0f), Math.min(b[2], REACH));
        }

        float lowY = low.y + 0.5f;
        float highY = Math.max(high.y - 0.5f, lowY + 1.0f);

        int x = count(high.x - low.x, MAX_X);
        int y = count(highY - lowY, MAX_Y);
        int z = count(high.z - low.z, MAX_Z);

        return new float[] { low.x, lowY, low.z,
                span(high.x - low.x, x), span(highY - lowY, y), span(high.z - low.z, z), x, y, z };
    }

    private static int count(float extent, int most) {
        return Math.min(Math.max((int) Math.ceil(extent / SPACING) + 1, 2), most);
    }

    private static float span(float extent, int count) {
        return Math.max(extent, 0.1f) / (count - 1);
    }

    public Vertex position(int x, int y, int z) {
        return new Vertex(min.x + x * step.x, min.y + y * step.y, min.z + z * step.z);
    }

    void bake(Renderer renderer, Scene scene) {
        float[] l = layout(scene);
        min = new Vertex(l[0], l[1], l[2]);
        step = new Vertex(l[3], l[4], l[5]);
        nx = (int) l[6];
        ny = (int) l[7];
        nz = (int) l[8];

        clear(volumes[0]);
        clear(volumes[1]);
        current = 0;
        cursor = 0;

        for (int bounce = 0; bounce < BOUNCES; bounce++) {
            glDisable(GL_BLEND);

            for (int z = 0; z < nz; z++) {
                for (int y = 0; y < ny; y++) {
                    for (int x = 0; x < nx; x++) {
                        capture(renderer, position(x, y, z));
                        project((z * ny + y) * nx + x);
                    }
                }
            }

            int target = 1 - current;
            assemble(volumes[target]);
            current = target;
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    void refresh(Renderer renderer, int count) {
        int total = nx * ny * nz;
        glDisable(GL_BLEND);

        for (int n = 0; n < Math.min(count, total); n++) {
            int index = cursor;
            int x = index % nx;
            int y = (index / nx) % ny;
            int z = index / (nx * ny);

            capture(renderer, position(x, y, z));
            project(index);
            cursor = (cursor + 1) % total;
        }

        int target = 1 - current;
        assemble(volumes[target]);
        current = target;
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    private void capture(Renderer renderer, Vertex at) {
        glBindFramebuffer(GL_FRAMEBUFFER, captureFbo);
        glViewport(0, 0, CUBE, CUBE);

        for (int face = 0; face < 6; face++) {
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, cube, 0);
            glClearColor(0, 0, 0, 1);
            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

            Matrix view = EnvMap.faceView(face, at);

            glDisable(GL_DEPTH_TEST);
            renderer.drawSky(Matrix.inverse(PROJECTION.multiply(view)), at);
            glEnable(GL_DEPTH_TEST);
            glDepthFunc(GL_LESS);
            glDepthMask(true);
            renderer.captureScene(view, PROJECTION, at, CUBE);
        }
    }

    private void project(int probe) {
        glBindFramebuffer(GL_FRAMEBUFFER, stagingFbo);
        glViewport((probe % 64) * 4, probe / 64, 4, 1);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_CULL_FACE);

        glUseProgram(projectProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_CUBE_MAP, cube);
        glUniform1i(glGetUniformLocation(projectProgram, "uCube"), 0);
        glUniform1i(glGetUniformLocation(projectProgram, "uSize"), CUBE);
        quad.draw();

        glEnable(GL_DEPTH_TEST);
        glEnable(GL_CULL_FACE);
    }

    private void assemble(int target) {
        glBindFramebuffer(GL_FRAMEBUFFER, volumeFbo);
        glDisable(GL_DEPTH_TEST);
        glUseProgram(assembleProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, staging);
        glUniform1i(glGetUniformLocation(assembleProgram, "uStaging"), 0);
        glUniform3i(glGetUniformLocation(assembleProgram, "uCount"), nx, ny, nz);

        for (int z = 0; z < nz; z++) {
            glFramebufferTextureLayer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, target, 0, z);
            glViewport(0, 0, nx * 4, ny);
            glUniform1i(glGetUniformLocation(assembleProgram, "uLayer"), z);
            quad.draw();
        }

        glEnable(GL_DEPTH_TEST);
    }

    private void clear(int texture) {
        glBindFramebuffer(GL_FRAMEBUFFER, volumeFbo);
        glClearColor(0, 0, 0, 0);

        for (int z = 0; z < MAX_Z; z++) {
            glFramebufferTextureLayer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, texture, 0, z);
            glClear(GL_COLOR_BUFFER_BIT);
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    public void destroy() {
        quad.destroy();
        glDeleteFramebuffers(captureFbo);
        glDeleteFramebuffers(stagingFbo);
        glDeleteFramebuffers(volumeFbo);
        glDeleteRenderbuffers(depth);
        glDeleteTextures(cube);
        glDeleteTextures(staging);
        glDeleteTextures(volumes[0]);
        glDeleteTextures(volumes[1]);
        glDeleteProgram(projectProgram);
        glDeleteProgram(assembleProgram);
    }
}
