package com.example.anim;

import com.example.math.Matrix;
import com.example.math.Vertex;

public class Bone {
    public final String name;
    public final int parent;

    public Vertex position = new Vertex(0, 0, 0);
    public Vertex rotation = new Vertex(0, 0, 0);

    public Matrix inverseBind = Matrix.identity();

    public Bone(String name, int parent) {
        this.name = name;
        this.parent = parent;
    }

    public Matrix local() {
        return Matrix.translate(position.x, position.y, position.z)
                .multiply(Matrix.rotateY((float) Math.toRadians(rotation.y)))
                .multiply(Matrix.rotateX((float) Math.toRadians(rotation.x)))
                .multiply(Matrix.rotateZ((float) Math.toRadians(rotation.z)));
    }
}
