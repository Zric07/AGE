package com.example.engine.scene;

import java.util.Arrays;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;

public class Node {
    public final Mesh mesh;
    public final Material material;

    public String name = "";

    public final Vertex position = new Vertex();
    public final Vertex rotation = new Vertex();
    public final Vertex size = new Vertex(1, 1, 1);

    public Skin skeleton;
    public float[] morphWeights;

    private final float[] built = new float[9];
    private Matrix parent;
    private boolean parentChanged;
    private Matrix model;
    private Matrix normal;
    private Vertex center = new Vertex();
    private float reach;
    private final float[] box = new float[6];
    private int changes;
    private final float[] before = new float[16];
    private final float[] last = new float[16];
    private long step = Long.MIN_VALUE;

    public Node(Mesh mesh, Material material) {
        this.mesh = mesh;
        this.material = material;
    }

    public Node name(String name) {
        this.name = name;
        return this;
    }

    public Node position(float x, float y, float z) {
        position.x = x;
        position.y = y;
        position.z = z;
        return this;
    }

    public Node rotation(float x, float y, float z) {
        rotation.x = x;
        rotation.y = y;
        rotation.z = z;
        return this;
    }

    public Node scale(float x, float y, float z) {
        size.x = x;
        size.y = y;
        size.z = z;
        return this;
    }

    public Node scale(float s) {
        return scale(s, s, s);
    }

    public Node reshaped() {
        parentChanged = true;
        return this;
    }

    public Node parent(Matrix parent) {
        this.parent = parent;
        parentChanged = true;
        return this;
    }

    public Matrix parent() {
        return parent;
    }

    public Vertex center() {
        model();
        return center;
    }

    public float boundingRadius() {
        model();
        return reach;
    }

    public float[] box() {
        model();
        return box;
    }

    public float[] previous(long frame) {
        float[] now = model().m;

        if (frame != step) {
            System.arraycopy(frame == step + 1 ? last : now, 0, before, 0, 16);
            System.arraycopy(now, 0, last, 0, 16);
            step = frame;
        }
        return before;
    }

    public boolean moving(long frame) {
        return !Arrays.equals(previous(frame), model().m);
    }

    public int changes() {
        model();
        return changes;
    }

    public boolean morphing() {
        return morphWeights != null && mesh != null && mesh.morphCount() > 0;
    }

    public boolean skinned() {
        return skeleton != null && mesh != null && mesh.skinned();
    }

    public Matrix model() {
        if (moved() || parentChanged || model == null) {
            Matrix own = Matrix.translate(position.x, position.y, position.z)
                    .multiply(Matrix.rotate(rotation))
                    .multiply(Matrix.scale(size.x, size.y, size.z));

            model = parent == null ? own : parent.multiply(own);
            normal = model.normalMatrix();
            parentChanged = false;
            changes++;
            bounds();
        }
        return model;
    }

    private boolean moved() {
        return keep(0, position.x) | keep(1, position.y) | keep(2, position.z)
                | keep(3, rotation.x) | keep(4, rotation.y) | keep(5, rotation.z)
                | keep(6, size.x) | keep(7, size.y) | keep(8, size.z);
    }

    private boolean keep(int at, float value) {
        if (built[at] == value) {
            return false;
        }
        built[at] = value;
        return true;
    }

    private void bounds() {
        if (mesh == null) {
            center = new Vertex(position.x, position.y, position.z);
            reach = 0.0f;
            sphereBox();
            return;
        }

        float[] m = model.m;
        Vertex c = mesh.center();

        center = new Vertex(m[0] * c.x + m[4] * c.y + m[8] * c.z + m[12],
                m[1] * c.x + m[5] * c.y + m[9] * c.z + m[13],
                m[2] * c.x + m[6] * c.y + m[10] * c.z + m[14]);

        float sx = m[0] * m[0] + m[1] * m[1] + m[2] * m[2];
        float sy = m[4] * m[4] + m[5] * m[5] + m[6] * m[6];
        float sz = m[8] * m[8] + m[9] * m[9] + m[10] * m[10];
        float grow = mesh.skinned() ? 1.5f : 1.0f;

        reach = mesh.radius() * (float) Math.sqrt(Math.max(sx, Math.max(sy, sz))) * grow;

        if (mesh.skinned()) {
            sphereBox();
            return;
        }

        Vertex low = mesh.low();
        Vertex high = mesh.high();
        float[] a = { low.x, low.y, low.z };
        float[] b = { high.x, high.y, high.z };

        for (int i = 0; i < 3; i++) {
            float min = m[12 + i];
            float max = m[12 + i];

            for (int j = 0; j < 3; j++) {
                float e = m[j * 4 + i] * a[j];
                float f = m[j * 4 + i] * b[j];
                min += Math.min(e, f);
                max += Math.max(e, f);
            }
            box[i] = min;
            box[i + 3] = max;
        }
    }

    private void sphereBox() {
        box[0] = center.x - reach;
        box[1] = center.y - reach;
        box[2] = center.z - reach;
        box[3] = center.x + reach;
        box[4] = center.y + reach;
        box[5] = center.z + reach;
    }

    public Matrix normalMatrix() {
        model();
        return normal;
    }
}
