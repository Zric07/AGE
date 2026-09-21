package com.example.engine.scene;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.anim.Skeleton;
import com.example.engine.mesh.Mesh;

public class Node {
    public final Mesh mesh;
    public final Material material;

    public String name = "";

    public final Vertex position = new Vertex();
    public final Vertex rotation = new Vertex();
    public final Vertex size = new Vertex(1, 1, 1);

    public Skeleton skeleton;

    private final float[] built = new float[9];
    private Matrix model;
    private Matrix normal;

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

    public float boundingRadius() {
        if (mesh == null) {
            return 0.0f;
        }
        float longest = Math.max(Math.abs(size.x), Math.max(Math.abs(size.y), Math.abs(size.z)));
        return mesh.radius() * longest;
    }

    public boolean skinned() {
        return skeleton != null && mesh != null && mesh.skinned();
    }

    public Matrix model() {
        if (moved() || model == null) {
            model = Matrix.translate(position.x, position.y, position.z)
                    .multiply(Matrix.rotate(rotation))
                    .multiply(Matrix.scale(size.x, size.y, size.z));
            normal = model.normalMatrix();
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

    public Matrix normalMatrix() {
        model();
        return normal;
    }
}
