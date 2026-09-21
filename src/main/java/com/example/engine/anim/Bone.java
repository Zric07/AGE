package com.example.engine.anim;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;

public class Bone {
    public final String name;
    public final int parent;

    public Vertex position = new Vertex();
    public Vertex rotation = new Vertex();

    public Matrix inverseBind = Matrix.identity();

    public Bone(String name, int parent) {
        this.name = name;
        this.parent = parent;
    }

    public Matrix local() {
        return Matrix.translate(position.x, position.y, position.z).multiply(Matrix.rotate(rotation));
    }
}
