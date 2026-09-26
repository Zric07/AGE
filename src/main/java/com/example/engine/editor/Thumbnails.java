package com.example.engine.editor;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.lwjgl.BufferUtils;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.render.Bitmap;
import com.example.engine.render.Shader;
import com.example.engine.scene.Material;

import static org.lwjgl.opengl.GL33.*;

public final class Thumbnails {
    public static final int CELL = 128;
    public static final int SIZE = 2048;
    private static final int PER_ROW = SIZE / CELL;
    private static final int RENDER = 256;
    private static final int MOST_TEXTURES = 48;

    public record Shot(Mesh mesh, Material material, float[] matrix) {
    }

    public interface Source {
        List<Shot> shots();
    }

    private final Map<String, Integer> cells = new LinkedHashMap<>(64, 0.75f, true);
    private final Map<String, Object> pending = new LinkedHashMap<>();
    private final Set<String> failed = new HashSet<>();
    private final Map<String, Integer> textures = new HashMap<>();
    private final FloatBuffer instance = BufferUtils.createFloatBuffer(Mesh.INSTANCE_FLOATS);
    private int atlas;
    private int atlasTarget;
    private int work;
    private int workColor;
    private int workDepth;
    private int program;
    private int instances;
    private int used;

    public void init(Shader shader) {
        program = shader.load("thumb");

        atlas = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, atlas);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, SIZE, SIZE, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        workColor = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, workColor);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, RENDER, RENDER, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glBindTexture(GL_TEXTURE_2D, 0);

        workDepth = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, workDepth);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, RENDER, RENDER);
        glBindRenderbuffer(GL_RENDERBUFFER, 0);

        work = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, work);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, workColor, 0);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, workDepth);

        atlasTarget = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, atlasTarget);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, atlas, 0);
        glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
        glClear(GL_COLOR_BUFFER_BIT);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);

        instances = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, instances);
        glBufferData(GL_ARRAY_BUFFER, (long) Mesh.INSTANCE_FLOATS * Float.BYTES, GL_DYNAMIC_DRAW);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
    }

    public int texture() {
        return atlas;
    }

    public float[] find(String key) {
        Integer cell = cells.get(key);

        if (cell == null) {
            return null;
        }

        float x = cell % PER_ROW * CELL;
        float y = cell / PER_ROW * CELL;
        return new float[] { x / SIZE, (y + CELL) / SIZE, (x + CELL) / SIZE, y / SIZE };
    }

    public boolean known(String key) {
        return cells.containsKey(key) || pending.containsKey(key) || failed.contains(key);
    }

    public boolean failed(String key) {
        return failed.contains(key);
    }

    public int waiting() {
        return pending.size();
    }

    public void request(String key, Source source) {
        if (!known(key)) {
            pending.put(key, source);
        }
    }

    public void requestImage(String key, String path) {
        if (!known(key)) {
            pending.put(key, path);
        }
    }

    public void forget(String key) {
        failed.remove(key);
        pending.remove(key);
    }

    public int work(int most, int screenWidth, int screenHeight) {
        int done = 0;
        Iterator<Map.Entry<String, Object>> it = pending.entrySet().iterator();

        while (done < most && it.hasNext()) {
            Map.Entry<String, Object> job = it.next();
            it.remove();

            try {
                int cell = cellFor(job.getKey());

                if (job.getValue() instanceof String path) {
                    image(Bitmap.read(path), cell);
                } else {
                    List<Shot> shots = ((Source) job.getValue()).shots();

                    if (shots.isEmpty()) {
                        throw new IllegalStateException("nichts zu zeigen");
                    }
                    render(shots, cell);
                }
                cells.put(job.getKey(), cell);
            } catch (RuntimeException broken) {
                cells.remove(job.getKey());
                failed.add(job.getKey());
            }
            done++;
        }

        if (done > 0) {
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glViewport(0, 0, screenWidth, screenHeight);
        }
        return done;
    }

    public void destroy() {
        for (int texture : textures.values()) {
            glDeleteTextures(texture);
        }
        textures.clear();
        glDeleteFramebuffers(work);
        glDeleteFramebuffers(atlasTarget);
        glDeleteTextures(workColor);
        glDeleteTextures(atlas);
        glDeleteRenderbuffers(workDepth);
        glDeleteBuffers(instances);
        glDeleteProgram(program);
    }

    private int cellFor(String key) {
        Integer known = cells.remove(key);

        if (known != null) {
            return known;
        }
        if (used < PER_ROW * PER_ROW) {
            return used++;
        }

        Iterator<Map.Entry<String, Integer>> eldest = cells.entrySet().iterator();
        int cell = eldest.next().getValue();
        eldest.remove();
        return cell;
    }

    private void render(List<Shot> shots, int cell) {
        List<Mesh> meshes = new ArrayList<>();

        for (Shot shot : shots) {
            meshes.add(shot.mesh());
        }
        Mesh.prepare(meshes);

        float[] low = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] high = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };

        for (Shot shot : shots) {
            Vertex a = shot.mesh().low();
            Vertex b = shot.mesh().high();
            float[] m = shot.matrix();

            for (int corner = 0; corner < 8; corner++) {
                float x = (corner & 1) == 0 ? a.x : b.x;
                float y = (corner & 2) == 0 ? a.y : b.y;
                float z = (corner & 4) == 0 ? a.z : b.z;
                float[] p = { m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13],
                        m[2] * x + m[6] * y + m[10] * z + m[14] };

                for (int k = 0; k < 3; k++) {
                    low[k] = Math.min(low[k], p[k]);
                    high[k] = Math.max(high[k], p[k]);
                }
            }
        }

        Vertex center = new Vertex((low[0] + high[0]) * 0.5f, (low[1] + high[1]) * 0.5f, (low[2] + high[2]) * 0.5f);
        float radius = Math.max(new Vertex(high[0] - low[0], high[1] - low[1], high[2] - low[2]).length() * 0.5f, 0.01f);
        Vertex toward = new Vertex(0.8f, 0.55f, 1.0f).normalize();
        float distance = radius / (float) Math.sin(Math.toRadians(15.0)) * 1.02f;
        Vertex eye = center.add(toward.mul(distance));
        Matrix view = Matrix.lookAt(eye, center, new Vertex(0.0f, 1.0f, 0.0f));
        Matrix projection = Matrix.perspective(30.0f, 1.0f, Math.max(distance - radius * 1.5f, distance * 0.01f),
                distance + radius * 1.5f);

        glBindFramebuffer(GL_FRAMEBUFFER, work);
        glViewport(0, 0, RENDER, RENDER);
        glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
        glClearDepth(1.0);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LESS);
        glDepthMask(true);
        glDisable(GL_BLEND);
        glDisable(GL_CULL_FACE);

        glUseProgram(program);
        glUniformMatrix4fv(glGetUniformLocation(program, "uViewProj"), false, projection.multiply(view).toArray());
        glUniform3f(glGetUniformLocation(program, "uView"), toward.x, toward.y, toward.z);
        glUniform1i(glGetUniformLocation(program, "uAlbedo"), 0);

        for (Shot shot : shots) {
            Material material = shot.material();
            Vertex color = material.albedo;
            int texture = material.albedoMap == null ? 0 : texture(material.albedoMap);

            glUniform3f(glGetUniformLocation(program, "uColor"), color.x, color.y, color.z);
            glUniform3f(glGetUniformLocation(program, "uGlow"), Math.min(material.emissive.x, 1.0f),
                    Math.min(material.emissive.y, 1.0f), Math.min(material.emissive.z, 1.0f));
            glUniform1f(glGetUniformLocation(program, "uRough"), material.roughness);
            glUniform1f(glGetUniformLocation(program, "uMetal"), material.metallic);
            glUniform1i(glGetUniformLocation(program, "uTextured"), texture != 0 ? 1 : 0);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, texture);

            instance.clear();
            instance.put(shot.matrix());

            for (int i = 16; i < Mesh.INSTANCE_FLOATS; i++) {
                instance.put(0.0f);
            }
            instance.flip();
            glBindBuffer(GL_ARRAY_BUFFER, instances);
            glBufferSubData(GL_ARRAY_BUFFER, 0L, instance);
            shot.mesh().draw(0, 1, instances, 0);
        }

        glBindVertexArray(0);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, work);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, atlasTarget);

        int x = cell % PER_ROW * CELL;
        int y = cell / PER_ROW * CELL;
        glBlitFramebuffer(0, 0, RENDER, RENDER, x, y, x + CELL, y + CELL, GL_COLOR_BUFFER_BIT, GL_LINEAR);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glUseProgram(0);
        glEnable(GL_CULL_FACE);
    }

    private void image(Bitmap bitmap, int cell) {
        ByteBuffer pixels = BufferUtils.createByteBuffer(CELL * CELL * 4);
        float scale = Math.max(bitmap.width, bitmap.height) / (float) CELL;
        int shownW = Math.max(1, Math.round(bitmap.width / scale));
        int shownH = Math.max(1, Math.round(bitmap.height / scale));
        int left = (CELL - shownW) / 2;
        int top = (CELL - shownH) / 2;

        for (int row = 0; row < CELL; row++) {
            for (int column = 0; column < CELL; column++) {
                int sx = column - left;
                int sy = row - top;

                if (sx < 0 || sy < 0 || sx >= shownW || sy >= shownH) {
                    pixels.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0);
                    continue;
                }

                int x0 = (int) (sx * scale);
                int y0 = (int) (sy * scale);
                int x1 = Math.max(x0 + 1, Math.min((int) ((sx + 1) * scale), bitmap.width));
                int y1 = Math.max(y0 + 1, Math.min((int) ((sy + 1) * scale), bitmap.height));
                int stepX = Math.max(1, (x1 - x0) / 4);
                int stepY = Math.max(1, (y1 - y0) / 4);
                int[] sum = new int[4];
                int count = 0;

                for (int yy = y0; yy < y1; yy += stepY) {
                    for (int xx = x0; xx < x1; xx += stepX) {
                        int o = (Math.min(yy, bitmap.height - 1) * bitmap.width + Math.min(xx, bitmap.width - 1)) * 4;

                        for (int k = 0; k < 4; k++) {
                            sum[k] += bitmap.rgba[o + k] & 0xFF;
                        }
                        count++;
                    }
                }
                for (int k = 0; k < 4; k++) {
                    pixels.put((byte) (sum[k] / Math.max(count, 1)));
                }
            }
        }
        pixels.flip();

        glBindTexture(GL_TEXTURE_2D, atlas);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexSubImage2D(GL_TEXTURE_2D, 0, cell % PER_ROW * CELL, cell / PER_ROW * CELL, CELL, CELL, GL_RGBA,
                GL_UNSIGNED_BYTE, pixels);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    private int texture(String path) {
        Integer known = textures.get(path);

        if (known != null) {
            return known;
        }
        if (textures.size() >= MOST_TEXTURES) {
            for (int texture : textures.values()) {
                glDeleteTextures(texture);
            }
            textures.clear();
        }

        int texture = 0;

        try {
            Bitmap bitmap = Bitmap.read(path);
            ByteBuffer pixels = BufferUtils.createByteBuffer(bitmap.rgba.length);
            pixels.put(bitmap.rgba).flip();
            texture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, texture);
            glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, bitmap.width, bitmap.height, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            glGenerateMipmap(GL_TEXTURE_2D);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
            glBindTexture(GL_TEXTURE_2D, 0);
        } catch (RuntimeException unreadable) {
            texture = 0;
        }

        textures.put(path, texture);
        return texture;
    }
}
