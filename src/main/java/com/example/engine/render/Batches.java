package com.example.engine.render;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.lwjgl.BufferUtils;

import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;

import static org.lwjgl.opengl.GL33.*;

public final class Batches {
    private static final long INDEX = (1L << 26) - 1;

    public static final class Batch {
        public Mesh mesh;
        public Material material;
        public Node node;
        public int level;
        public int probe;
        public int first;
        public int count;
        public int index;
    }

    private final List<Batch> batches = new ArrayList<>();
    private final List<Batch> spare = new ArrayList<>();
    private final List<Node> nodes = new ArrayList<>();

    private int[] levels = new int[256];
    private int[] probes = new int[256];
    private long[] keys = new long[256];
    private float[] data = new float[256 * Mesh.INSTANCE_FLOATS];
    private int instances;

    private FloatBuffer staging;
    private int buffer;
    private int drawBuffer;
    private long offset;
    private StreamRing ring;
    private boolean uploaded;
    private long motion = -1;

    public void motion(long frame) {
        motion = frame;
    }

    public void clear() {
        nodes.clear();
    }

    public void add(Node node, int level, int probe) {
        int n = nodes.size();

        if (n == levels.length) {
            levels = Arrays.copyOf(levels, n * 2);
            probes = Arrays.copyOf(probes, n * 2);
            keys = Arrays.copyOf(keys, n * 2);
        }

        levels[n] = level;
        probes[n] = probe;
        nodes.add(node);
    }

    public List<Batch> build(boolean sort, boolean shadow) {
        spare.addAll(batches);
        batches.clear();

        int n = nodes.size();

        for (int i = 0; i < n; i++) {
            keys[i] = sort ? key(nodes.get(i), levels[i], probes[i], shadow) << 26 | i : i;
        }
        if (sort) {
            Arrays.sort(keys, 0, n);
        }

        if (data.length < n * Mesh.INSTANCE_FLOATS) {
            data = new float[n * 2 * Mesh.INSTANCE_FLOATS];
        }

        Batch current = null;
        instances = 0;
        uploaded = false;

        for (int s = 0; s < n; s++) {
            int i = (int) (keys[s] & INDEX);
            Node node = nodes.get(i);

            if (current == null || !fits(current, node, levels[i], probes[i], shadow)) {
                current = spare.isEmpty() ? new Batch() : spare.remove(spare.size() - 1);
                current.mesh = node.mesh;
                current.material = node.material;
                current.node = node;
                current.level = levels[i];
                current.probe = probes[i];
                current.first = instances;
                current.count = 0;
                current.index = batches.size();
                batches.add(current);
            }

            write(node, instances++);
            current.count++;
        }
        return batches;
    }

    public List<Batch> list() {
        return batches;
    }

    public int instances() {
        return instances;
    }

    public float[] data() {
        return data;
    }

    void stream(StreamRing ring) {
        this.ring = ring;
    }

    int buffer() {
        return drawBuffer;
    }

    long offset(Batch batch) {
        return offset + (long) batch.first * Mesh.INSTANCE_FLOATS * Float.BYTES;
    }

    long offset() {
        return offset;
    }

    void upload() {
        if (uploaded) {
            return;
        }
        uploaded = true;

        if (ring != null) {
            offset = ring.write(data, Math.max(instances, 1) * Mesh.INSTANCE_FLOATS);
            drawBuffer = ring.buffer();
            return;
        }

        offset = 0L;

        if (buffer == 0) {
            buffer = glGenBuffers();
        }

        int floats = Math.max(instances, 1) * Mesh.INSTANCE_FLOATS;

        if (staging == null || staging.capacity() < floats) {
            staging = BufferUtils.createFloatBuffer(floats * 2);
        }

        staging.clear();
        staging.put(data, 0, floats).flip();

        glBindBuffer(GL_ARRAY_BUFFER, buffer);
        glBufferData(GL_ARRAY_BUFFER, staging, GL_STREAM_DRAW);
        drawBuffer = buffer;
    }

    void destroy() {
        if (buffer != 0) {
            glDeleteBuffers(buffer);
            buffer = 0;
        }
    }

    private static long key(Node node, int level, int probe, boolean shadow) {
        Material material = node.material;
        long look = shadow && material.cutout <= 0.0f ? 0 : material.id & 0x3fff;

        return look << 24 | (node.mesh.id & 0x3ffffL) << 6 | (long) level << 3 | (probe & 7);
    }

    private static boolean fits(Batch batch, Node node, int level, int probe, boolean shadow) {
        if (batch.mesh != node.mesh || batch.level != level || batch.probe != probe
                || node.skinned() || batch.node.skinned() || node.morphing() || batch.node.morphing()) {
            return false;
        }
        if (batch.material == node.material) {
            return true;
        }
        return shadow && batch.material.cutout <= 0.0f && node.material.cutout <= 0.0f;
    }

    private void write(Node node, int index) {
        float[] model = node.model().m;
        float[] normal = node.normalMatrix().m;
        int at = index * Mesh.INSTANCE_FLOATS;

        System.arraycopy(model, 0, data, at, 16);

        if (motion >= 0) {
            float[] before = node.previous(motion);

            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 4; column++) {
                    data[at + 16 + row * 4 + column] = before[column * 4 + row];
                }
            }
            return;
        }

        for (int column = 0; column < 3; column++) {
            data[at + 16 + column * 4] = normal[column * 4];
            data[at + 17 + column * 4] = normal[column * 4 + 1];
            data[at + 18 + column * 4] = normal[column * 4 + 2];
            data[at + 19 + column * 4] = 0.0f;
        }
    }
}
