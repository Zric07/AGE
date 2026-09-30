package com.example.engine.render;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.Random;

import org.lwjgl.BufferUtils;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.ParticleKind;
import com.example.engine.scene.Scene;

import static org.lwjgl.opengl.GL33.*;

public class Particles {
    private static final String[] NAME_CASCADE_CENTRE = Shader.names("uCascadeCentre[", 32);
    private static final String[] NAME_CASCADE_END = Shader.names("uCascadeEnd[", 32);
    private static final String[] NAME_CASCADE_MATRIX = Shader.names("uCascadeMatrix[", 32);
    public static final int MAX = 32768;
    static final int FLOATS = 16;
    private static final int BYTES = FLOATS * Float.BYTES;
    private static final int NOISE_SIZE = 64;
    private static final String[] VARYINGS = { "oPlace", "oMotion", "oLook", "oExtra" };

    private final Random random = new Random(31);
    private final FloatBuffer spawns = BufferUtils.createFloatBuffer(MAX * FLOATS);
    private final float[] expiry = new float[MAX];

    private final int[] buffers = new int[2];
    private final int[] simulate = new int[2];
    private final int[] render = new int[2];
    private int current;
    private int head;
    private int used;
    private int pending;
    private float time;
    private float quiet;

    private int updateProgram;
    private int drawProgram;
    private int noise;
    private Matrix seen;
    private int seenDepth;

    public void init(Shader shader) {
        updateProgram = shader.feedback("particleUpdate", VARYINGS);
        drawProgram = shader.load("particle");
        glUseProgram(drawProgram);
        String[] units = { "uDepth", "uShadowMap", "uLights", "uClusters", "uLocalShadow", "uVolume", "uNoise" };

        for (int i = 0; i < units.length; i++) {
            glUniform1i(glGetUniformLocation(drawProgram, units[i]), i);
        }
        glUseProgram(0);
        ByteBuffer empty = BufferUtils.createByteBuffer(MAX * BYTES);

        for (int i = 0; i < 2; i++) {
            buffers[i] = glGenBuffers();
            glBindBuffer(GL_ARRAY_BUFFER, buffers[i]);
            glBufferData(GL_ARRAY_BUFFER, empty, GL_DYNAMIC_COPY);
            simulate[i] = layout(buffers[i], 0);
            render[i] = layout(buffers[i], 1);
        }
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        noise = noiseTexture();
    }

    private static int layout(int buffer, int divisor) {
        int vao = glGenVertexArrays();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, buffer);

        for (int i = 0; i < 4; i++) {
            glVertexAttribPointer(i, 4, GL_FLOAT, false, BYTES, (long) i * 4 * Float.BYTES);
            glVertexAttribDivisor(i, divisor);
            glEnableVertexAttribArray(i);
        }
        glBindVertexArray(0);
        return vao;
    }

    public void spawn(Vertex at, Vertex direction, float spread, Vertex tint, float radius, float seconds, int count) {
        spawn(ParticleKind.GLOW, at, direction, spread, tint, radius, seconds, count);
    }

    public void spawn(ParticleKind kind, Vertex at, Vertex direction, float spread, Vertex tint,
                      float radius, float seconds, int count) {
        for (int i = 0; i < count && pending < MAX; i++) {
            float life = seconds * (0.7f + random.nextFloat() * 0.6f);
            float jitter = kind == ParticleKind.SMOKE || kind == ParticleKind.FIRE ? radius * 0.6f : 0.0f;

            spawns.put(at.x + (random.nextFloat() - 0.5f) * jitter);
            spawns.put(at.y + (random.nextFloat() - 0.5f) * jitter * 0.3f);
            spawns.put(at.z + (random.nextFloat() - 0.5f) * jitter);
            spawns.put(0.0f);
            spawns.put(direction.x + (random.nextFloat() - 0.5f) * spread);
            spawns.put(direction.y + (random.nextFloat() - 0.5f) * spread);
            spawns.put(direction.z + (random.nextFloat() - 0.5f) * spread);
            spawns.put(life);
            spawns.put(tint.x).put(tint.y).put(tint.z);
            spawns.put(radius * (0.6f + random.nextFloat() * 0.8f));
            spawns.put(kind.ordinal());
            spawns.put(random.nextFloat() * 64.0f);
            spawns.put((random.nextFloat() - 0.5f) * 2.0f);
            spawns.put(0.0f);

            int slot = (head + pending) % MAX;
            expiry[slot] = time + life;
            quiet = Math.max(quiet, time + life);
            pending++;
        }
    }

    public int alive() {
        int count = 0;

        for (int i = 0; i < used; i++) {
            if (expiry[i] > time) {
                count++;
            }
        }
        return count;
    }

    public boolean active() {
        return used > 0 && time < quiet;
    }

    public void update(float dt, Scene scene) {
        time += dt;
        upload();

        if (!active()) {
            return;
        }

        glUseProgram(updateProgram);
        glUniform1f(glGetUniformLocation(updateProgram, "uDelta"), Math.min(dt, 0.1f));
        glUniform1f(glGetUniformLocation(updateProgram, "uTime"), time);
        glUniform3f(glGetUniformLocation(updateProgram, "uWind"), scene.wind.x, scene.wind.y, scene.wind.z);
        glUniform1i(glGetUniformLocation(updateProgram, "uCollide"), seen != null && seenDepth != 0 ? 1 : 0);

        if (seen != null) {
            glUniformMatrix4fv(glGetUniformLocation(updateProgram, "uSeen"), false, seen.toArray());
            glUniformMatrix4fv(glGetUniformLocation(updateProgram, "uSeenInverse"), false, Matrix.inverse(seen).toArray());
            glUniform1i(glGetUniformLocation(updateProgram, "uDepth"), 0);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, seenDepth);
        }

        int target = 1 - current;
        glEnable(GL_RASTERIZER_DISCARD);
        glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, buffers[target]);
        glBindVertexArray(simulate[current]);
        glBeginTransformFeedback(GL_POINTS);
        GlCheck.draw("Teilchen bewegen");
        glDrawArrays(GL_POINTS, 0, used);
        GlCheck.after("Teilchen bewegen");
        glEndTransformFeedback();
        glBindVertexArray(0);
        glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
        glDisable(GL_RASTERIZER_DISCARD);
        current = target;
    }

    private void upload() {
        if (pending == 0) {
            return;
        }

        spawns.flip();
        glBindBuffer(GL_ARRAY_BUFFER, buffers[current]);
        int first = Math.min(pending, MAX - head);
        spawns.limit(first * FLOATS);
        glBufferSubData(GL_ARRAY_BUFFER, (long) head * BYTES, spawns);

        if (pending > first) {
            spawns.limit(pending * FLOATS).position(first * FLOATS);
            glBufferSubData(GL_ARRAY_BUFFER, 0L, spawns);
        }
        glBindBuffer(GL_ARRAY_BUFFER, 0);

        used = Math.min(Math.max(used, head + pending), MAX);
        head = (head + pending) % MAX;
        pending = 0;
        spawns.clear();
    }

    public void draw(Scene scene, Vertex eye, Matrix view, Matrix projection, int depth, int width, int height,
                     Renderer.LightInputs light, IrradianceVolume volume) {
        seen = projection.multiply(view);
        seenDepth = depth;

        if (!active()) {
            return;
        }

        int p = drawProgram;
        glUseProgram(p);
        glUniformMatrix4fv(glGetUniformLocation(p, "uView"), false, view.toArray());
        glUniformMatrix4fv(glGetUniformLocation(p, "uProj"), false, projection.toArray());
        glUniform2f(glGetUniformLocation(p, "uScreenSize"), width, height);
        glUniform2f(glGetUniformLocation(p, "uDepthParams"), projection.m[10], projection.m[14]);
        glUniform1f(glGetUniformLocation(p, "uFog"), scene.fog);
        Vertex fog = linear(scene.fogColor());
        glUniform3f(glGetUniformLocation(p, "uFogColor"), fog.x, fog.y, fog.z);
        glUniform3f(glGetUniformLocation(p, "uEye"), eye.x, eye.y, eye.z);

        Vertex sun = scene.sun.negate().normalize();
        glUniform3f(glGetUniformLocation(p, "uSunDir"), sun.x, sun.y, sun.z);
        glUniform3f(glGetUniformLocation(p, "uSunColor"), scene.sunColor.x, scene.sunColor.y, scene.sunColor.z);
        glUniform1i(glGetUniformLocation(p, "uCascadeCount"), light.cascades.count());

        for (int i = 0; i < light.cascades.count(); i++) {
            glUniformMatrix4fv(glGetUniformLocation(p, NAME_CASCADE_MATRIX[i]), false,
                    light.cascades.matrix(i).toArray());
            Vertex centre = light.cascades.centre(i);
            glUniform3f(glGetUniformLocation(p, NAME_CASCADE_CENTRE[i]), centre.x, centre.y, centre.z);
            glUniform1f(glGetUniformLocation(p, NAME_CASCADE_END[i]), light.cascades.end(i));
        }

        glUniform1i(glGetUniformLocation(p, "uShadowBase"), light.shadowBase);
        glUniform4f(glGetUniformLocation(p, "uClusterParams"), light.cluster[0], light.cluster[1],
                light.cluster[2], light.cluster[3]);

        float[] sky = scene.skyLight;
        boolean hasSky = scene.atmosphere && sky != null;
        Vertex ambient = hasSky ? new Vertex(sky[0], sky[1], sky[2]) : fog.mul(0.35f);
        glUniform3f(glGetUniformLocation(p, "uSkyAmbient"), ambient.x, ambient.y, ambient.z);
        glUniform1i(glGetUniformLocation(p, "uUseVolume"), volume.texture() != 0 ? 1 : 0);
        glUniform3f(glGetUniformLocation(p, "uVolumeMin"), volume.min().x, volume.min().y, volume.min().z);
        glUniform3f(glGetUniformLocation(p, "uVolumeStep"), volume.step().x, volume.step().y, volume.step().z);
        glUniform3f(glGetUniformLocation(p, "uVolumeCount"), volume.count().x, volume.count().y, volume.count().z);

        bind(p, "uDepth", 0, GL_TEXTURE_2D, depth);
        bind(p, "uShadowMap", 1, GL_TEXTURE_2D_ARRAY, light.sunShadows);
        bind(p, "uLights", 2, GL_TEXTURE_BUFFER, light.lights);
        bind(p, "uClusters", 3, GL_TEXTURE_BUFFER, light.clusters);
        bind(p, "uLocalShadow", 4, GL_TEXTURE_2D, light.localShadows);
        bind(p, "uVolume", 5, GL_TEXTURE_3D, volume.texture());
        bind(p, "uNoise", 6, GL_TEXTURE_2D, noise);
        glActiveTexture(GL_TEXTURE0);

        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        glDepthMask(false);
        glDisable(GL_CULL_FACE);

        glBindVertexArray(render[current]);
        GlCheck.draw("Teilchen");
        glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, used);
        GlCheck.after("Teilchen");
        glBindVertexArray(0);

        glEnable(GL_CULL_FACE);
        glDepthMask(true);
        glDisable(GL_BLEND);
    }

    private static void bind(int program, String name, int unit, int target, int texture) {
        glUniform1i(glGetUniformLocation(program, name), unit);
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(target, texture);
    }

    public void clear() {
        used = 0;
        head = 0;
        pending = 0;
        quiet = 0;
        spawns.clear();
    }

    private static int noiseTexture() {
        float[] grid = new float[NOISE_SIZE * NOISE_SIZE];
        ByteBuffer pixels = BufferUtils.createByteBuffer(NOISE_SIZE * NOISE_SIZE);
        Random random = new Random(7);
        float[] sum = new float[NOISE_SIZE * NOISE_SIZE];

        for (int octave = 0; octave < 4; octave++) {
            int cells = 4 << octave;
            float weight = 1.0f / (1 << octave);

            for (int i = 0; i < cells * cells; i++) {
                grid[i] = random.nextFloat();
            }

            for (int y = 0; y < NOISE_SIZE; y++) {
                for (int x = 0; x < NOISE_SIZE; x++) {
                    float fx = x * cells / (float) NOISE_SIZE;
                    float fy = y * cells / (float) NOISE_SIZE;
                    int x0 = (int) fx;
                    int y0 = (int) fy;
                    float tx = smooth(fx - x0);
                    float ty = smooth(fy - y0);
                    int x1 = (x0 + 1) % cells;
                    int y1 = (y0 + 1) % cells;
                    float top = grid[y0 * cells + x0] * (1 - tx) + grid[y0 * cells + x1] * tx;
                    float bottom = grid[y1 * cells + x0] * (1 - tx) + grid[y1 * cells + x1] * tx;
                    sum[y * NOISE_SIZE + x] += (top * (1 - ty) + bottom * ty) * weight;
                }
            }
        }

        for (float value : sum) {
            pixels.put((byte) Math.round(Math.min(value / 1.875f, 1.0f) * 255.0f));
        }
        pixels.flip();

        int texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, NOISE_SIZE, NOISE_SIZE, 0, GL_RED, GL_UNSIGNED_BYTE, pixels);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glGenerateMipmap(GL_TEXTURE_2D);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glBindTexture(GL_TEXTURE_2D, 0);
        return texture;
    }

    private static Vertex linear(Vertex c) {
        return new Vertex((float) Math.pow(c.x, 2.2), (float) Math.pow(c.y, 2.2), (float) Math.pow(c.z, 2.2));
    }

    private static float smooth(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    public void destroy() {
        glDeleteVertexArrays(simulate);
        glDeleteVertexArrays(render);
        glDeleteBuffers(buffers);
        glDeleteTextures(noise);
        glDeleteProgram(updateProgram);
        glDeleteProgram(drawProgram);
    }
}
