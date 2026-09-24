package com.example.engine.render;

import java.nio.ByteBuffer;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

import static org.lwjgl.opengl.GL33.*;

public final class IrradianceVolume {
    private static final String[] NAME_FALLBACK = Shader.names("uFallback[", 32);
    public static final int MAX_X = 12;
    public static final int MAX_Y = 4;
    public static final int MAX_Z = 12;
    public static final int BOUNCES = 2;

    public static final Vertex FOLLOW_STEP = new Vertex(3.0f, 2.5f, 3.0f);
    public static final float FOLLOW_BELOW = 2.0f;
    public static final int MOST_PER_FRAME = 24;

    private static final int CUBE = 16;
    private static final float SPACING = 2.5f;
    private static final float REACH = 40.0f;
    private static final float CAPTURE_FAR = 60.0f;

    private static final Matrix PROJECTION = Matrix.perspective(90.0f, 1.0f, 0.05f, CAPTURE_FAR);

    private int projectProgram;
    private int assembleProgram;
    private int shiftProgram;
    private int cube;
    private int depth;
    private int captureFbo;
    private final int[] stagings = new int[2];
    private final int[] stagingFbos = new int[2];
    private int staging;
    private int stagingFbo;
    private int side;
    private final int[] volumes = new int[2];
    private int volumeFbo;
    private int current;

    private final ProbeSchedule schedule = new ProbeSchedule();
    private final int[] picked = new int[1];
    private final float[] weights = new float[1];
    private final float[] fallback = new float[12];
    private boolean follow;
    private int nx = 2;
    private int ny = 2;
    private int nz = 2;
    private int updated;

    private final FullScreen quad = new FullScreen();

    public void init(Shader shader) {
        projectProgram = shader.load("post", "shproject");
        assembleProgram = shader.load("post", "volume");
        shiftProgram = shader.load("post", "shift");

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

        for (int i = 0; i < 2; i++) {
            stagings[i] = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, stagings[i]);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, 64 * 4, (probes + 63) / 64, 0, GL_RGBA, GL_FLOAT,
                    (ByteBuffer) null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            stagingFbos[i] = FullScreen.target(stagings[i], "Lichtgitter-Zwischenspeicher");
        }
        side = 0;
        staging = stagings[0];
        stagingFbo = stagingFbos[0];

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
        return schedule.min();
    }

    public Vertex step() {
        return schedule.step();
    }

    public boolean follows() {
        return follow;
    }

    public int pending() {
        return schedule.pending();
    }

    public int updated() {
        return updated;
    }

    public void markAll() {
        schedule.markAll();
    }

    public void markAround(Vertex center, float radius) {
        schedule.markAround(center, radius);
    }

    public void fallback(float[] sky) {
        if (sky != null && sky.length >= 12) {
            System.arraycopy(sky, 0, fallback, 0, 12);
        }
    }

    public static float[] followLayout(Vertex eye) {
        int x = MAX_X;
        int y = MAX_Y;
        int z = MAX_Z;
        Vertex s = FOLLOW_STEP;
        float minX = (float) Math.floor((eye.x - s.x * (x - 1) * 0.5f) / s.x) * s.x;
        float minY = (float) Math.floor((eye.y - FOLLOW_BELOW) / s.y) * s.y;
        float minZ = (float) Math.floor((eye.z - s.z * (z - 1) * 0.5f) / s.z) * s.z;
        return new float[] { minX, minY, minZ, s.x, s.y, s.z, x, y, z };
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

    void bake(Renderer renderer, Scene scene, Vertex centre) {
        follow = !scene.probeBox;
        float[] l = follow ? followLayout(centre) : layout(scene);
        nx = (int) l[6];
        ny = (int) l[7];
        nz = (int) l[8];
        schedule.layout(new Vertex(l[0], l[1], l[2]), new Vertex(l[3], l[4], l[5]), nx, ny, nz);

        clear(volumes[0]);
        clear(volumes[1]);
        current = 0;

        for (int bounce = 0; bounce < BOUNCES; bounce++) {
            for (int index = 0; index < schedule.count(); index++) {
                capture(renderer, schedule.position(index), 1.0f);
                project(index, 1.0f);
            }

            int target = 1 - current;
            assemble(volumes[target]);
            current = target;
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    boolean follow(Vertex eye) {
        if (!follow) {
            return false;
        }

        int[] moved = schedule.follow(eye, FOLLOW_BELOW);

        if (moved == null) {
            return false;
        }

        int target = 1 - side;
        glBindFramebuffer(GL_FRAMEBUFFER, stagingFbos[target]);
        glViewport(0, 0, 64 * 4, (MAX_X * MAX_Y * MAX_Z + 63) / 64);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glUseProgram(shiftProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, staging);
        glUniform1i(glGetUniformLocation(shiftProgram, "uStaging"), 0);
        glUniform3i(glGetUniformLocation(shiftProgram, "uCount"), nx, ny, nz);
        glUniform3i(glGetUniformLocation(shiftProgram, "uShift"), moved[0], moved[1], moved[2]);
        quad.draw();

        side = target;
        staging = stagings[side];
        stagingFbo = stagingFbos[side];

        int next = 1 - current;
        assemble(volumes[next]);
        current = next;
        glEnable(GL_DEPTH_TEST);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        return true;
    }

    int update(Renderer renderer, Vertex eye, long budgetNanos) {
        long start = System.nanoTime();
        int done = 0;

        while (done < MOST_PER_FRAME) {
            boolean waiting = schedule.pending() > 0;

            if (done > 0 && !waiting) {
                break;
            }
            if (schedule.pick(eye, picked, weights, 1) == 0) {
                break;
            }

            capture(renderer, schedule.position(picked[0]), weights[0] == ProbeSchedule.URGENT ? 0.5f : 1.0f);
            project(picked[0], weights[0]);
            done++;

            if (!waiting || System.nanoTime() - start > budgetNanos) {
                break;
            }
        }

        if (done > 0) {
            int target = 1 - current;
            assemble(volumes[target]);
            current = target;
        }

        glDisable(GL_BLEND);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        updated = done;
        return done;
    }

    private void capture(Renderer renderer, Vertex at, float feedback) {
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
            renderer.captureScene(view, PROJECTION, at, CUBE, feedback);
        }
    }

    private void project(int probe, float weight) {
        glBindFramebuffer(GL_FRAMEBUFFER, stagingFbo);
        glViewport((probe % 64) * 4, probe / 64, 4, 1);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_CULL_FACE);

        if (weight >= 0.999f) {
            glDisable(GL_BLEND);
        } else {
            glEnable(GL_BLEND);
            glBlendColor(0.0f, 0.0f, 0.0f, weight);
            glBlendFunc(GL_CONSTANT_ALPHA, GL_ONE_MINUS_CONSTANT_ALPHA);
        }

        glUseProgram(projectProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_CUBE_MAP, cube);
        glUniform1i(glGetUniformLocation(projectProgram, "uCube"), 0);
        glUniform1i(glGetUniformLocation(projectProgram, "uSize"), CUBE);
        quad.draw();

        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
        glEnable(GL_CULL_FACE);
    }

    private void assemble(int target) {
        glBindFramebuffer(GL_FRAMEBUFFER, volumeFbo);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glUseProgram(assembleProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, staging);
        glUniform1i(glGetUniformLocation(assembleProgram, "uStaging"), 0);
        glUniform3i(glGetUniformLocation(assembleProgram, "uCount"), nx, ny, nz);

        for (int b = 0; b < 4; b++) {
            glUniform3f(glGetUniformLocation(assembleProgram, NAME_FALLBACK[b]), fallback[b * 3],
                    fallback[b * 3 + 1], fallback[b * 3 + 2]);
        }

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
        glDeleteFramebuffers(stagingFbos[0]);
        glDeleteFramebuffers(stagingFbos[1]);
        glDeleteFramebuffers(volumeFbo);
        glDeleteRenderbuffers(depth);
        glDeleteTextures(cube);
        glDeleteTextures(stagings[0]);
        glDeleteTextures(stagings[1]);
        glDeleteTextures(volumes[0]);
        glDeleteTextures(volumes[1]);
        glDeleteProgram(projectProgram);
        glDeleteProgram(assembleProgram);
        glDeleteProgram(shiftProgram);
    }
}
