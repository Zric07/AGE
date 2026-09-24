package com.example.engine.physics;

import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Node;

public final class Bodies {
    private Bodies() {
    }

    public static RigidBody box(Node node, float mass) {
        return fit(node, Shape.Kind.BOX, mass);
    }

    public static RigidBody sphere(Node node, float mass) {
        return fit(node, Shape.Kind.SPHERE, mass);
    }

    public static RigidBody capsule(Node node, float mass) {
        return fit(node, Shape.Kind.CAPSULE, mass);
    }

    public static RigidBody mesh(Node node) {
        RigidBody body = new RigidBody(Shape.mesh(TriangleMesh.of(node.mesh, node.model())), 0.0f);
        body.name = node.name;
        body.owner = node;
        return body;
    }

    public static RigidBody fit(Node node, Shape.Kind kind, float mass) {
        if (kind == Shape.Kind.MESH) {
            return mesh(node);
        }

        Vertex low = node.mesh.low();
        Vertex high = node.mesh.high();
        Vertex size = node.size;
        Vertex half = new Vertex(Math.abs((high.x - low.x) * 0.5f * size.x), Math.abs((high.y - low.y) * 0.5f * size.y),
                Math.abs((high.z - low.z) * 0.5f * size.z));
        Vertex centre = new Vertex((high.x + low.x) * 0.5f * size.x, (high.y + low.y) * 0.5f * size.y,
                (high.z + low.z) * 0.5f * size.z);

        Shape shape;

        switch (kind) {
            case SPHERE:
                shape = Shape.sphere(Math.max(half.x, Math.max(half.y, half.z)));
                break;
            case CAPSULE:
                shape = Shape.capsule(Math.max(half.x, half.z), half.y * 2.0f);
                break;
            default:
                shape = Shape.box(Math.max(half.x, 0.01f), Math.max(half.y, 0.01f), Math.max(half.z, 0.01f));
        }

        Rotation turn = Rotation.euler(node.rotation);
        Vertex at = new Vertex(node.position.x, node.position.y, node.position.z).add(turn.rotate(centre));
        RigidBody body = new RigidBody(shape, mass);
        body.place(at, turn);
        body.before.set(at);
        body.shownBefore.set(at);
        body.turnedBefore.set(turn);
        body.shownTurnBefore.set(turn);
        body.name = node.name;
        body.owner = node;

        if (mass > 0.0f) {
            body.show(node, centre.negate());
        }
        return body;
    }
}
