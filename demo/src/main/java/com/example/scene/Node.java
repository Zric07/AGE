package com.example.scene;

import com.example.math.Matrix;
import com.example.math.Vertex;
import com.example.anim.Skeleton;
import com.example.mesh.Mesh;

public class Node {
    public final Mesh mesh;
    public final Material material;

    public String name = "";

    public final Vertex position = new Vertex(0, 0, 0);
    public final Vertex rotation = new Vertex(0, 0, 0);
    public final Vertex size = new Vertex(1, 1, 1);

    public Skeleton skeleton;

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

    public Node move(float x, float y, float z) {
        return position(position.x + x, position.y + y, position.z + z);
    }

    public Node turn(float x, float y, float z) {
        return rotation(rotation.x + x, rotation.y + y, rotation.z + z);
    }

    public float boundingRadius() {
        float longest = Math.max(Math.abs(size.x), Math.max(Math.abs(size.y), Math.abs(size.z)));
        return mesh.radius() * longest;
    }

    public Node skeleton(Skeleton skeleton) {
        this.skeleton = skeleton;
        return this;
    }

    public boolean skinned() {
        return skeleton != null && mesh != null && mesh.skinned();
    }

    public Matrix model() {
        return Matrix.translate(position.x, position.y, position.z)
                .multiply(Matrix.rotateY((float) Math.toRadians(rotation.y)))
                .multiply(Matrix.rotateX((float) Math.toRadians(rotation.x)))
                .multiply(Matrix.rotateZ((float) Math.toRadians(rotation.z)))
                .multiply(Matrix.scale(size.x, size.y, size.z));
    }
}
