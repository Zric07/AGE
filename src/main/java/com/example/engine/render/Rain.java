package com.example.engine.render;

import java.nio.FloatBuffer;
import java.util.Random;

import org.lwjgl.BufferUtils;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Water;

import static org.lwjgl.opengl.GL33.*;

public final class Rain {
    public static final int DROPS = 32000;
    public static final int SPLASHES = 700;
    private static final float WIDE = 28.0f;
    private static final float TALL = 18.0f;
    private static final float SPLASH_LIFE = 0.32f;
    private static final float SPLASH_REACH = 15.0f;

    private final Random random = new Random(5L);
    private final float[] splashes = new float[SPLASHES * 4];
    private final FloatBuffer upload = BufferUtils.createFloatBuffer(SPLASHES * 4);

    private int dropProgram;
    private int splashProgram;
    private int dropVao;
    private int dropBuffer;
    private int splashVao;
    private int splashBuffer;
    private int splashCount;
    private float amount = 1.0f;

    public void init(Shader shader) {
        dropProgram = shader.load("rain");
        splashProgram = shader.load("splash");

        FloatBuffer seeds = BufferUtils.createFloatBuffer(DROPS * 4);

        for (int i = 0; i < DROPS * 4; i++) {
            seeds.put(random.nextFloat());
        }
        seeds.flip();

        dropBuffer = glGenBuffers();
        dropVao = instanced(dropBuffer);
        glBindBuffer(GL_ARRAY_BUFFER, dropBuffer);
        glBufferData(GL_ARRAY_BUFFER, seeds, GL_STATIC_DRAW);

        splashBuffer = glGenBuffers();
        splashVao = instanced(splashBuffer);
        glBindBuffer(GL_ARRAY_BUFFER, splashBuffer);
        glBufferData(GL_ARRAY_BUFFER, (long) SPLASHES * 4 * Float.BYTES, GL_STREAM_DRAW);
        glBindBuffer(GL_ARRAY_BUFFER, 0);

        for (int i = 0; i < SPLASHES; i++) {
            splashes[i * 4 + 3] = -random.nextFloat() * SPLASH_LIFE;
        }
    }

    private static int instanced(int buffer) {
        int vao = glGenVertexArrays();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, buffer);
        glVertexAttribPointer(0, 4, GL_FLOAT, false, 4 * Float.BYTES, 0L);
        glVertexAttribDivisor(0, 1);
        glEnableVertexAttribArray(0);
        glBindVertexArray(0);
        return vao;
    }

    public void amount(float share) {
        amount = Math.min(Math.max(share, 0.0f), 1.0f);
    }

    public int drops(Scene scene) {
        return Math.round(DROPS * amount * Math.min(scene.rain, 1.0f));
    }

    public void draw(Scene scene, Vertex eye, Matrix view, Matrix projection, int depth, int width, int height,
                     float[] ambient) {
        int count = drops(scene);

        if (count <= 0) {
            return;
        }

        Matrix viewProjection = projection.multiply(view);
        Vertex fall = new Vertex(scene.wind.x * 0.55f, -8.2f, scene.wind.z * 0.55f);
        Vertex sun = scene.sun.negate().normalize();
        float focal = height * projection.m[5] * 0.5f;

        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        glDepthMask(false);
        glDisable(GL_CULL_FACE);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, depth);

        common(dropProgram, scene, eye, viewProjection, projection, width, height, ambient, sun, focal);
        glUniform3f(location(dropProgram, "uFall"), fall.x, fall.y, fall.z);
        glUniform3f(location(dropProgram, "uBox"), WIDE, TALL, WIDE);
        glUniform1f(location(dropProgram, "uStreak"), 0.022f);
        glBindVertexArray(dropVao);
        GlCheck.draw("Regen");
        glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, count);
        GlCheck.after("Regen");

        prepareSplashes(scene, eye);

        if (splashCount > 0) {
            common(splashProgram, scene, eye, viewProjection, projection, width, height, ambient, sun, focal);
            glUniform1f(location(splashProgram, "uLife"), SPLASH_LIFE);
            Vertex right = new Vertex(view.m[0], view.m[4], view.m[8]).normalize();
            glUniform3f(location(splashProgram, "uRight"), right.x, right.y, right.z);
            glBindVertexArray(splashVao);
            GlCheck.draw("Spritzer");
            glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, splashCount);
            GlCheck.after("Spritzer");
        }

        glBindVertexArray(0);
        glEnable(GL_CULL_FACE);
        glDepthMask(true);
        glDisable(GL_BLEND);
    }

    private void common(int program, Scene scene, Vertex eye, Matrix viewProjection, Matrix projection, int width,
                        int height, float[] ambient, Vertex sun, float focal) {
        glUseProgram(program);
        glUniformMatrix4fv(location(program, "uViewProj"), false, viewProjection.toArray());
        glUniform3f(location(program, "uEye"), eye.x, eye.y, eye.z);
        glUniform1f(location(program, "uTime"), scene.clock);
        glUniform2f(location(program, "uScreenSize"), width, height);
        glUniform2f(location(program, "uDepthParams"), projection.m[10], projection.m[14]);
        glUniform1f(location(program, "uFocal"), focal);
        glUniform3f(location(program, "uAmbient"), ambient[0], ambient[1], ambient[2]);
        glUniform3f(location(program, "uSunDir"), sun.x, sun.y, sun.z);
        glUniform3f(location(program, "uSunColor"), scene.sunColor.x, scene.sunColor.y, scene.sunColor.z);
        glUniform1f(location(program, "uFlash"), scene.lightning);
        glUniform1f(location(program, "uStrength"), Math.min(1.0f, 0.4f + scene.rain * 0.6f));
        glUniform1i(location(program, "uDepth"), 0);
    }

    private void prepareSplashes(Scene scene, Vertex eye) {
        splashCount = 0;

        if (scene.terrain == null) {
            return;
        }

        int wanted = Math.round(SPLASHES * amount * Math.min(scene.rain, 1.0f));
        float now = scene.clock;
        upload.clear();

        for (int i = 0; i < wanted; i++) {
            int o = i * 4;

            float age = now - splashes[o + 3];

            if (age > SPLASH_LIFE || age < 0.0f) {
                boolean fresh = age > SPLASH_LIFE * 2.0f || age < 0.0f;
                float angle = random.nextFloat() * 6.2831853f;
                float reach = (float) Math.sqrt(random.nextFloat()) * SPLASH_REACH;
                float x = eye.x + (float) Math.cos(angle) * reach;
                float z = eye.z + (float) Math.sin(angle) * reach;
                splashes[o] = x;
                splashes[o + 1] = scene.terrain.height(x, z);
                splashes[o + 2] = z;
                splashes[o + 3] = fresh ? now - random.nextFloat() * SPLASH_LIFE : now;

                if (underWater(scene, x, splashes[o + 1], z)) {
                    splashes[o + 1] = -10000.0f;
                }
            }

            if (splashes[o + 1] > -9000.0f) {
                upload.put(splashes, o, 4);
                splashCount++;
            }
        }

        upload.flip();
        glBindBuffer(GL_ARRAY_BUFFER, splashBuffer);
        glBufferSubData(GL_ARRAY_BUFFER, 0, upload);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
    }

    private static boolean underWater(Scene scene, float x, float y, float z) {
        for (Water water : scene.waters()) {
            if (water.covers(x, z) && y < water.height) {
                return true;
            }
        }
        return false;
    }

    private static int location(int program, String name) {
        return glGetUniformLocation(program, name);
    }

    public void destroy() {
        glDeleteProgram(dropProgram);
        glDeleteProgram(splashProgram);
        glDeleteBuffers(dropBuffer);
        glDeleteBuffers(splashBuffer);
        glDeleteVertexArrays(dropVao);
        glDeleteVertexArrays(splashVao);
    }
}
