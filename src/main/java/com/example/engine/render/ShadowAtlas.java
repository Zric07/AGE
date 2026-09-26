package com.example.engine.render;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Light;

import static org.lwjgl.opengl.GL33.*;

public final class ShadowAtlas {
    public static final int WIDTH = 4096;
    public static final int HEIGHT = 2048;
    public static final int TILE = 512;
    public static final int POINT_SLOTS = 4;
    public static final int SPOT_SLOTS = 2;
    public static final int ENTRIES = POINT_SLOTS * 6 + SPOT_SLOTS;

    private static final float NEAR = 0.05f;
    private static final float POINT_FOV = 96.0f;

    private static final Vertex[] AXIS = {
        new Vertex(1, 0, 0), new Vertex(-1, 0, 0), new Vertex(0, 1, 0),
        new Vertex(0, -1, 0), new Vertex(0, 0, 1), new Vertex(0, 0, -1)
    };
    private static final Vertex[] UP = {
        new Vertex(0, 1, 0), new Vertex(0, 1, 0), new Vertex(0, 0, -1),
        new Vertex(0, 0, 1), new Vertex(0, 1, 0), new Vertex(0, 1, 0)
    };

    static final class Slot {
        final boolean spot;
        final int x;
        final int y;
        final int size;
        final int entry;
        Light light;
        Vertex at;
        Vertex facing;
        float range;
        float angle;
        boolean fresh;
        final Matrix[] matrices;

        Slot(boolean spot, int x, int y, int size, int entry) {
            this.spot = spot;
            this.x = x;
            this.y = y;
            this.size = size;
            this.entry = entry;
            this.matrices = new Matrix[spot ? 1 : 6];
        }
    }

    private final List<Slot> points = new ArrayList<>();
    private final List<Slot> spots = new ArrayList<>();
    private final Map<Light, Slot> owner = new IdentityHashMap<>();

    private int texture;
    private int fbo;

    public ShadowAtlas() {
        for (int i = 0; i < POINT_SLOTS; i++) {
            points.add(new Slot(false, 0, i * TILE, TILE, i * 6));
        }
        for (int i = 0; i < SPOT_SLOTS; i++) {
            spots.add(new Slot(true, 6 * TILE, i * 2 * TILE, 2 * TILE, POINT_SLOTS * 6 + i));
        }
    }

    public void create() {
        if (texture != 0) {
            return;
        }

        texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, WIDTH, HEIGHT, 0,
                GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL);

        fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, texture, 0);
        glDrawBuffer(GL_NONE);
        glReadBuffer(GL_NONE);
        GlError.requireComplete("Schattenatlas");

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindTexture(GL_TEXTURE_2D, 0);
    }

    public int texture() {
        return texture;
    }

    public int entries() {
        return ENTRIES;
    }

    public int entryOf(Light light) {
        Slot slot = owner.get(light);
        return slot == null ? -1 : slot.entry;
    }

    public void forget() {
        owner.clear();

        for (Slot slot : points) {
            slot.light = null;
        }
        for (Slot slot : spots) {
            slot.light = null;
        }
    }

    public void assign(List<Light> ranked, int maxPoints) {
        List<Light> wantPoint = new ArrayList<>();
        List<Light> wantSpot = new ArrayList<>();

        for (Light light : ranked) {
            if (!light.enabled || !light.shadows || light.intensity <= 0.0f) {
                continue;
            }
            if (light.spot() && wantSpot.size() < SPOT_SLOTS) {
                wantSpot.add(light);
            } else if (!light.spot() && wantPoint.size() < Math.min(maxPoints, POINT_SLOTS)) {
                wantPoint.add(light);
            }
        }

        give(points, wantPoint);
        give(spots, wantSpot);
    }

    private void give(List<Slot> slots, List<Light> wanted) {
        for (Slot slot : slots) {
            if (slot.light != null && !wanted.contains(slot.light)) {
                owner.remove(slot.light);
                slot.light = null;
            }
        }

        for (Light light : wanted) {
            if (owner.containsKey(light)) {
                continue;
            }
            for (Slot slot : slots) {
                if (slot.light == null) {
                    slot.light = light;
                    slot.fresh = true;
                    owner.put(light, slot);
                    break;
                }
            }
        }
    }

    public List<Slot> due(long frame) {
        List<Slot> due = new ArrayList<>();
        List<Slot> occupied = new ArrayList<>();

        for (Slot slot : points) {
            if (slot.light != null) {
                occupied.add(slot);
            }
        }

        Slot turn = occupied.isEmpty() ? null : occupied.get((int) (frame % occupied.size()));

        for (Slot slot : occupied) {
            if (slot.fresh || slot == turn || moved(slot)) {
                due.add(slot);
            }
        }
        for (Slot slot : spots) {
            if (slot.light != null) {
                due.add(slot);
            }
        }
        return due;
    }

    public List<Slot> all() {
        List<Slot> all = new ArrayList<>();

        for (Slot slot : points) {
            if (slot.light != null) {
                all.add(slot);
            }
        }
        for (Slot slot : spots) {
            if (slot.light != null) {
                all.add(slot);
            }
        }
        return all;
    }

    private static boolean moved(Slot slot) {
        Light light = slot.light;
        return slot.at == null || slot.at.subtract(light.position).length() > 0.001f
                || Math.abs(slot.range - light.range) > 0.001f;
    }

    void prepare(Slot slot) {
        Light light = slot.light;

        slot.at = new Vertex(light.position.x, light.position.y, light.position.z);
        slot.facing = light.direction.normalize();
        slot.range = light.range;
        slot.angle = light.angle;
        slot.fresh = false;

        if (slot.spot) {
            Vertex up = Math.abs(slot.facing.y) > 0.99f ? new Vertex(0, 0, 1) : new Vertex(0, 1, 0);
            Matrix projection = Matrix.perspective(Math.min(light.angle * 2.0f + 4.0f, 170.0f), 1.0f, NEAR, light.range);
            slot.matrices[0] = projection.multiply(Matrix.lookAt(slot.at, slot.at.add(slot.facing), up));
        } else {
            Matrix projection = Matrix.perspective(POINT_FOV, 1.0f, NEAR, light.range);

            for (int face = 0; face < 6; face++) {
                slot.matrices[face] = projection.multiply(Matrix.lookAt(slot.at, slot.at.add(AXIS[face]), UP[face]));
            }
        }
    }

    int faces(Slot slot) {
        return slot.spot ? 1 : 6;
    }

    void begin(Slot slot, int face) {
        int x = slot.x + (slot.spot ? 0 : face * TILE);

        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(x, slot.y, slot.size, slot.size);
        glEnable(GL_SCISSOR_TEST);
        glScissor(x, slot.y, slot.size, slot.size);
        glClear(GL_DEPTH_BUFFER_BIT);
    }

    void end() {
        glDisable(GL_SCISSOR_TEST);
    }

    static Vertex axis(int face) {
        return AXIS[face];
    }

    void pack(float[] data, int offset) {
        for (Slot slot : all()) {
            if (slot.at == null) {
                continue;
            }

            float halfAngle = (float) Math.toRadians(slot.spot ? Math.min(slot.angle + 2.0f, 85.0f) : POINT_FOV * 0.5f);
            float texelWorld = 2.0f * (float) Math.tan(halfAngle) / slot.size;

            for (int face = 0; face < faces(slot); face++) {
                int o = offset + (slot.entry + face) * LightGrid.SHADOW_TEXELS * 4;
                int x = slot.x + (slot.spot ? 0 : face * TILE);

                System.arraycopy(slot.matrices[face].m, 0, data, o, 16);
                data[o + 16] = (float) x / WIDTH;
                data[o + 17] = (float) slot.y / HEIGHT;
                data[o + 18] = (float) slot.size / WIDTH;
                data[o + 19] = texelWorld;
            }
        }
    }

    public void destroy() {
        glDeleteFramebuffers(fbo);
        glDeleteTextures(texture);
        fbo = 0;
        texture = 0;
    }
}
