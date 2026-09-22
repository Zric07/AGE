package com.example.engine.scene;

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

    private final float[] built = new float[9];
    private Matrix parent;
    private boolean parentChanged;
    private Matrix model;
    private Matrix normal;
    private Vertex center = new Vertex();
    private float reach;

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
            bounds();
        }
        return model;
    }

    private boolean moved() {
        float[] now = { position.x, position.y, position.z, rotation.x, rotation.y, rotation.z,
                        size.x, size.y, size.z };
        boolean changed = false;

        for (int i = 0; i < 9; i++) {
            changed |= now[i] != built[i];
            built[i] = now[i];
        }
        return changed;
    }

    private void bounds() {
        if (mesh == null) {
            center = new Vertex(position.x, position.y, position.z);
            reach = 0.0f;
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
    }

    public Matrix normalMatrix() {
        model();
        return normal;
    }
}
