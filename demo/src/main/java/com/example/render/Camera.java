package com.example.render;

import com.example.math.Matrix;
import com.example.math.Vertex;

public class Camera {
    public Vertex position;
    public float fieldOfView = 60.0f;
    public float sensitivity = 0.10f;
    public float speed = 3.0f;

    private float yaw = -90.0f;
    private float pitch = 0.0f;

    public Camera(Vertex start) {
        position = start;
    }

    public Camera position(float x, float y, float z) {
        position = new Vertex(x, y, z);
        return this;
    }

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    public Camera look(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
        return this;
    }

    public void rotate(float dx, float dy) {
        yaw += dx * sensitivity;
        pitch -= dy * sensitivity;
        pitch = Math.max(-88.0f, Math.min(88.0f, pitch));
    }

    public void move(boolean fwd, boolean back, boolean left, boolean right,
                     boolean up, boolean down, float dt) {
        Vertex velocity = new Vertex();

        if (fwd) velocity = velocity.add(forward());
        if (back) velocity = velocity.subtract(forward());
        if (right) velocity = velocity.add(right());
        if (left) velocity = velocity.subtract(right());
        if (up) velocity = velocity.add(new Vertex(0, 1, 0));
        if (down) velocity = velocity.subtract(new Vertex(0, 1, 0));

        float length = velocity.length();
        if (length > 0) {
            position = position.add(velocity.mul(speed * dt / length));
        }
    }

    public Vertex forward() {
        float y = (float) Math.toRadians(yaw);
        float p = (float) Math.toRadians(pitch);

        return new Vertex(
                (float) (Math.cos(y) * Math.cos(p)),
                (float) Math.sin(p),
                (float) (Math.sin(y) * Math.cos(p))).normalize();
    }

    public Vertex right() {
        return forward().cross(new Vertex(0, 1, 0)).normalize();
    }

    public Matrix viewMatrix() {
        return Matrix.lookAt(position, position.add(forward()), new Vertex(0, 1, 0));
    }
}
