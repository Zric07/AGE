package com.example.engine.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.Water;

import static org.lwjgl.opengl.GL33.*;

public final class GrassRenderer {
    public static final float CELL = 16.0f;
    public static final float SIMPLE = 0.35f;

    public float density = 1.0f;

    static final class Cell {
        final int x;
        final int z;
        final float[] box = new float[6];
        int draw;
        boolean simple;

        Cell(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }

    private int litProgram;
    private int depthProgram;
    private int vao;
    private int bladeBuffer;
    private int simpleVao;
    private int simpleBuffer;

    private final Map<Long, Cell> cells = new HashMap<>();
    private int filledX;
    private int filledZ;
    private int filledAround = -1;
    private int filledCount = -1;
    private final List<Cell> visible = new ArrayList<>();
    private Terrain terrain;
    private Water water;
    private int version = -1;
    private int blades;
    private int triangles;

    void init(Shader shader) {
        litProgram = shader.load("grass", "default");
        depthProgram = shader.load("grass", "depth");

        float[] blade = { -0.5f, 0.0f, 0.5f, 0.0f, -0.5f, 0.33f, 0.5f, 0.33f, -0.5f, 0.66f, 0.5f, 0.66f, 0.0f, 1.0f };

        vao = glGenVertexArrays();
        bladeBuffer = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, bladeBuffer);
        glBufferData(GL_ARRAY_BUFFER, blade, GL_STATIC_DRAW);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0L);
        glEnableVertexAttribArray(0);

        float[] simple = { -0.5f, 0.0f, 0.5f, 0.0f, 0.0f, 1.0f };

        simpleVao = glGenVertexArrays();
        simpleBuffer = glGenBuffers();
        glBindVertexArray(simpleVao);
        glBindBuffer(GL_ARRAY_BUFFER, simpleBuffer);
        glBufferData(GL_ARRAY_BUFFER, simple, GL_STATIC_DRAW);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0L);
        glEnableVertexAttribArray(0);
        glBindVertexArray(0);
    }

    int litProgram() {
        return litProgram;
    }

    int depthProgram() {
        return depthProgram;
    }

    boolean active() {
        return terrain != null && terrain.grassDensity > 0.0f && terrain.grassLayer >= 0;
    }

    int blades() {
        return blades;
    }

    public static int perCell(Terrain terrain) {
        return Math.round(terrain.grassDensity * CELL * CELL);
    }

    void update(Terrain wanted, List<Water> waters, Vertex eye) {
        if (wanted != terrain || wanted != null && wanted.version != version) {
            cells.clear();
            filledAround = -1;
            terrain = wanted;
            version = wanted == null ? -1 : wanted.version;
        }

        water = waters.isEmpty() ? null : waters.get(0);

        if (!active()) {
            return;
        }

        float reach = terrain.grassReach;
        int around = (int) Math.ceil(reach / CELL);
        int cx = (int) Math.floor(eye.x / CELL);
        int cz = (int) Math.floor(eye.z / CELL);

        if (cx != filledX || cz != filledZ || around != filledAround || cells.size() != filledCount) {
            for (int dz = -around; dz <= around; dz++) {
                for (int dx = -around; dx <= around; dx++) {
                    long key = key(cx + dx, cz + dz);

                    if (!cells.containsKey(key)) {
                        Cell cell = new Cell(cx + dx, cz + dz);
                        bounds(terrain, cell.x, cell.z, cell.box);
                        cells.put(key, cell);
                    }
                }
            }
            filledX = cx;
            filledZ = cz;
            filledAround = around;
        }

        Iterator<Cell> it = cells.values().iterator();

        while (it.hasNext()) {
            if (Terrain.distance(eye, it.next().box) > reach * 1.5f) {
                it.remove();
            }
        }
        filledCount = cells.size();
    }

    public static void bounds(Terrain terrain, int cx, int cz, float[] box) {
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;
        float step = Math.max(terrain.map.spacing, CELL / 16.0f);

        for (float z = cz * CELL; z <= (cz + 1) * CELL; z += step) {
            for (float x = cx * CELL; x <= (cx + 1) * CELL; x += step) {
                float h = terrain.height(x, z);
                low = Math.min(low, h);
                high = Math.max(high, h);
            }
        }

        box[0] = cx * CELL - 1.0f;
        box[1] = low - 0.2f;
        box[2] = cz * CELL - 1.0f;
        box[3] = (cx + 1) * CELL + 1.0f;
        box[4] = high + terrain.grassHeight * 1.6f;
        box[5] = (cz + 1) * CELL + 1.0f;
    }

    int select(Vertex eye, Frustum frustum, Occlusion occlusion, boolean occluding) {
        visible.clear();
        blades = 0;
        triangles = 0;

        if (!active()) {
            return 0;
        }

        float reach = terrain.grassReach;
        int count = perCell(terrain);

        for (Cell cell : cells.values()) {
            float distance = Terrain.distance(eye, cell.box);

            if (distance > reach || frustum.test(cell.box) == Frustum.OUTSIDE
                    || occluding && !occlusion.visible(cell.box)) {
                continue;
            }

            cell.draw = (int) (drawn(count, distance, reach) * density);
            cell.simple = distance > reach * SIMPLE;

            if (cell.draw > 0) {
                visible.add(cell);
                blades += cell.draw;
                triangles += cell.draw * (cell.simple ? 1 : 5);
            }
        }
        return visible.size();
    }

    public static int drawn(int count, float distance, float reach) {
        float near = reach * 0.25f;
        float share = distance <= near ? 1.0f : 1.0f - 0.85f * Math.min((distance - near) / (reach - near), 1.0f);
        return (int) Math.ceil(count * share);
    }

    void setUniforms(int program, Vertex eye, Matrix viewProjection, Vertex wind, float time) {
        glUniformMatrix4fv(glGetUniformLocation(program, "uViewProj"), false, viewProjection.toArray());
        glUniform3f(glGetUniformLocation(program, "uEye"), eye.x, eye.y, eye.z);
        glUniform3f(glGetUniformLocation(program, "uWind"), wind.x, wind.y, wind.z);
        glUniform1f(glGetUniformLocation(program, "uTime"), time);
        glUniform4f(glGetUniformLocation(program, "uPush"), eye.x, eye.z, 0.9f, 0.9f);
        glUniform1f(glGetUniformLocation(program, "uReach"), terrain.grassReach);
        glUniform1f(glGetUniformLocation(program, "uBladeHeight"), terrain.grassHeight);
        glUniform1i(glGetUniformLocation(program, "uGrassLayer"), terrain.grassLayer);
        glUniform1i(glGetUniformLocation(program, "uGrassAlso"), terrain.grassAlso);
        glUniform1f(glGetUniformLocation(program, "uGrassAlsoShare"), terrain.grassAlsoShare);
        glUniform1f(glGetUniformLocation(program, "uCellSize"), CELL);
        glUniform1i(glGetUniformLocation(program, "uPerCell"), perCell(terrain));

        if (water != null) {
            glUniform4f(glGetUniformLocation(program, "uWaterArea"), water.x1, water.z1, water.x2, water.z2);
            glUniform1f(glGetUniformLocation(program, "uWaterLevel"), water.height);
        } else {
            glUniform4f(glGetUniformLocation(program, "uWaterArea"), 0.0f, 0.0f, 0.0f, 0.0f);
            glUniform1f(glGetUniformLocation(program, "uWaterLevel"), -1e9f);
        }
    }

    int draw(int program) {
        int cell = glGetUniformLocation(program, "uCell");

        for (int pass = 0; pass < 2; pass++) {
            boolean simple = pass == 1;
            glBindVertexArray(simple ? simpleVao : vao);

            for (Cell c : visible) {
                if (c.simple == simple) {
                    glUniform2i(cell, c.x, c.z);
                    GlCheck.draw("Gras");
                    glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, simple ? 3 : 7, c.draw);
                    GlCheck.after("Gras");
                }
            }
        }

        glBindVertexArray(0);
        return visible.size();
    }

    int triangles() {
        return triangles;
    }

    void destroy() {
        cells.clear();
        filledAround = -1;
        glDeleteVertexArrays(vao);
        glDeleteBuffers(bladeBuffer);
        glDeleteVertexArrays(simpleVao);
        glDeleteBuffers(simpleBuffer);
        glDeleteProgram(litProgram);
        glDeleteProgram(depthProgram);
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | (cz & 0xffffffffL);
    }
}
