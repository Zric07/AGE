package com.example.render;

import java.nio.FloatBuffer;
import java.util.Random;

import org.lwjgl.BufferUtils;

import com.example.math.Matrix;
import com.example.math.Vertex;

import static org.lwjgl.opengl.GL33.*;

public class Particles {
    private static final int MAX = 512;
    private static final int FLOATS_PER_VERTEX = 10;
    private static final int FLOATS_PER_QUAD = FLOATS_PER_VERTEX * 6;

    private static final float[][] CORNER = {
        {-1, -1}, {1, -1}, {1, 1},
        {-1, -1}, {1, 1}, {-1, 1}
    };

    private final Vertex[] position = new Vertex[MAX];
    private final Vertex[] velocity = new Vertex[MAX];
    private final Vertex[] color = new Vertex[MAX];
    private final float[] life = new float[MAX];
    private final float[] maxLife = new float[MAX];
    private final float[] size = new float[MAX];

    private final Random random = new Random(31);
    private final FloatBuffer vertices = BufferUtils.createFloatBuffer(MAX * FLOATS_PER_QUAD);

    private int program;
    private int vao;
    private int vbo;
    private int alive;

    public float gravity = -2.0f;
    public float drag = 0.6f;

    public void init(Shader shader) {
        program = shader.load("particle");

        vao = glGenVertexArrays();
        vbo = glGenBuffers();

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, (long) MAX * FLOATS_PER_QUAD * Float.BYTES, GL_DYNAMIC_DRAW);

        int stride = FLOATS_PER_VERTEX * Float.BYTES;
        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0L);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, stride, 3L * Float.BYTES);
        glVertexAttribPointer(2, 4, GL_FLOAT, false, stride, 5L * Float.BYTES);
        glVertexAttribPointer(3, 1, GL_FLOAT, false, stride, 9L * Float.BYTES);

        for (int i = 0; i < 4; i++) {
            glEnableVertexAttribArray(i);
        }

        glBindVertexArray(0);
    }

    public int alive() {
        return alive;
    }

    public void spawn(Vertex at, Vertex direction, float spread, Vertex tint,
                      float radius, float seconds, int count) {
        for (int i = 0; i < count && alive < MAX; i++) {
            position[alive] = at;
            velocity[alive] = direction.add(new Vertex(
                    (random.nextFloat() - 0.5f) * spread,
                    (random.nextFloat() - 0.5f) * spread,
                    (random.nextFloat() - 0.5f) * spread));
            color[alive] = tint;
            size[alive] = radius * (0.6f + random.nextFloat() * 0.8f);
            maxLife[alive] = seconds * (0.7f + random.nextFloat() * 0.6f);
            life[alive] = maxLife[alive];

            alive++;
        }
    }

    public void update(float dt) {
        int i = 0;

        while (i < alive) {
            life[i] -= dt;

            if (life[i] <= 0.0f) {
                alive--;
                position[i] = position[alive];
                velocity[i] = velocity[alive];
                color[i] = color[alive];
                life[i] = life[alive];
                maxLife[i] = maxLife[alive];
                size[i] = size[alive];
                continue;
            }

            velocity[i] = velocity[i].add(new Vertex(0.0f, gravity * dt, 0.0f));
            velocity[i] = velocity[i].mul(Math.max(0.0f, 1.0f - drag * dt));
            position[i] = position[i].add(velocity[i].mul(dt));

            i++;
        }
    }

    public void draw(Matrix view, Matrix projection) {
        if (alive == 0) {
            return;
        }

        vertices.clear();

        for (int i = 0; i < alive; i++) {
            float fade = life[i] / maxLife[i];

            for (float[] corner : CORNER) {
                vertices.put(position[i].x).put(position[i].y).put(position[i].z);
                vertices.put(corner[0]).put(corner[1]);
                vertices.put(color[i].x).put(color[i].y).put(color[i].z).put(fade);
                vertices.put(size[i]);
            }
        }
        vertices.flip();

        glUseProgram(program);
        glUniformMatrix4fv(glGetUniformLocation(program, "uView"), false, view.toArray());
        glUniformMatrix4fv(glGetUniformLocation(program, "uProj"), false, projection.toArray());

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE);
        glDepthMask(false);
        glDisable(GL_CULL_FACE);

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferSubData(GL_ARRAY_BUFFER, 0L, vertices);
        glDrawArrays(GL_TRIANGLES, 0, alive * 6);
        glBindVertexArray(0);

        glEnable(GL_CULL_FACE);
        glDepthMask(true);
        glDisable(GL_BLEND);
    }

    public void destroy() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
        glDeleteProgram(program);
    }
}
