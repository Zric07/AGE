package com.example.engine.physics;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Matrix;
import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.model.Actor;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

public class Ragdoll implements Controller {
    public final List<RigidBody> bodies = new ArrayList<>();
    public final List<Joint> joints = new ArrayList<>();

    private Actor actor;
    private RigidBody[] owner;
    private Matrix[] offset;
    private float[] pose;

    public void push(Vertex velocity) {
        for (RigidBody body : bodies) {
            body.velocity.set(body.velocity.add(velocity));
            body.wake();
        }
    }

    public void hit(Vertex impulse, Vertex point) {
        RigidBody nearest = null;
        float best = Float.MAX_VALUE;

        for (RigidBody body : bodies) {
            float d = body.position.distance(point);

            if (d < best) {
                best = d;
                nearest = body;
            }
        }
        if (nearest != null) {
            nearest.push(impulse, point);
        }
    }

    public void remove(PhysicsWorld world) {
        for (Joint joint : joints) {
            world.remove(joint);
        }
        for (RigidBody body : bodies) {
            world.remove(body);
        }
        world.remove(this);
    }

    public static Ragdoll human(PhysicsWorld world, Scene scene, Vertex feet, float height, Material material) {
        float s = height / 1.8f;
        Ragdoll doll = new Ragdoll();
        Mesh ball = Mesh.sphere(12, 16);
        Mesh block = Mesh.roundedCube(1.0f, 0.2f, 2);

        RigidBody pelvis = doll.box(world, scene, block, material, feet, s, 0, 1.0f, 0, 0.16f, 0.1f, 0.1f, 12);
        RigidBody chest = doll.box(world, scene, block, material, feet, s, 0, 1.3f, 0, 0.19f, 0.18f, 0.11f, 18);
        RigidBody head = doll.part(world, scene, ball, material, Shape.sphere(0.11f * s), feet.add(new Vertex(0, 1.63f * s, 0)),
                new Rotation(), 5, new Vertex(0.11f * s, 0.12f * s, 0.11f * s));

        RigidBody[] arms = new RigidBody[4];
        RigidBody[] legs = new RigidBody[4];

        for (int side = 0; side < 2; side++) {
            float x = side == 0 ? -1.0f : 1.0f;
            arms[side * 2] = doll.limb(world, scene, material, feet, s, x * 0.26f, 1.43f, x * 0.26f, 1.15f, 0.055f, 2.5f);
            arms[side * 2 + 1] = doll.limb(world, scene, material, feet, s, x * 0.26f, 1.15f, x * 0.26f, 0.86f, 0.048f, 1.8f);
            legs[side * 2] = doll.limb(world, scene, material, feet, s, x * 0.1f, 0.93f, x * 0.1f, 0.5f, 0.08f, 8.0f);
            legs[side * 2 + 1] = doll.limb(world, scene, material, feet, s, x * 0.1f, 0.5f, x * 0.1f, 0.06f, 0.065f, 4.0f);
        }

        Vertex up = new Vertex(0, 1, 0);
        Vertex down = new Vertex(0, -1, 0);
        doll.cone(world, pelvis, chest, feet, s, 0, 1.12f, 0, up, 30, 20);
        doll.cone(world, chest, head, feet, s, 0, 1.51f, 0, up, 40, 50);

        for (int side = 0; side < 2; side++) {
            float x = side == 0 ? -1.0f : 1.0f;
            doll.cone(world, chest, arms[side * 2], feet, s, x * 0.26f, 1.43f, 0, down, 80, 60);
            doll.hinge(world, arms[side * 2], arms[side * 2 + 1], feet, s, x * 0.26f, 1.15f, 0, new Vertex(1, 0, 0), -140, 0);
            doll.cone(world, pelvis, legs[side * 2], feet, s, x * 0.1f, 0.93f, 0, down, 60, 20);
            doll.hinge(world, legs[side * 2], legs[side * 2 + 1], feet, s, x * 0.1f, 0.5f, 0, new Vertex(1, 0, 0), 0, 140);
        }

        world.add(doll);
        return doll;
    }

    private RigidBody box(PhysicsWorld world, Scene scene, Mesh mesh, Material material, Vertex feet, float s,
                          float x, float y, float z, float hx, float hy, float hz, float mass) {
        return part(world, scene, mesh, material, Shape.box(hx * s, hy * s, hz * s), feet.add(new Vertex(x * s, y * s, z * s)),
                new Rotation(), mass, new Vertex(hx * 2 * s, hy * 2 * s, hz * 2 * s));
    }

    private RigidBody limb(PhysicsWorld world, Scene scene, Material material, Vertex feet, float s, float x0, float y0,
                           float x1, float y1, float radius, float mass) {
        Vertex a = feet.add(new Vertex(x0 * s, y0 * s, 0));
        Vertex b = feet.add(new Vertex(x1 * s, y1 * s, 0));
        float length = a.distance(b);
        float r = radius * s;
        Shape shape = Shape.capsule(r, length + 2 * r * 0.5f);
        Rotation turn = Rotation.between(new Vertex(0, 1, 0), b.subtract(a));
        Mesh mesh = Mesh.capsule(shape.halfHeight * 2.0f, r, 12, 12);
        return part(world, scene, mesh, material, shape, a.add(b).mul(0.5f), turn, mass, new Vertex(1, 1, 1));
    }

    private RigidBody part(PhysicsWorld world, Scene scene, Mesh mesh, Material material, Shape shape, Vertex at,
                           Rotation turn, float mass, Vertex size) {
        RigidBody body = new RigidBody(shape, mass);
        body.place(at, turn);
        body.angularDamping = 0.6f;
        body.friction = 0.8f;
        body.bounce = 0.0f;

        if (scene != null) {
            body.show(scene.add(mesh, material).scale(size.x, size.y, size.z));
        }
        world.add(body);
        bodies.add(body);
        return body;
    }

    private void cone(PhysicsWorld world, RigidBody a, RigidBody b, Vertex feet, float s, float x, float y, float z,
                      Vertex axis, float swing, float twist) {
        Joints.Cone joint = Joints.cone(a, b, feet.add(new Vertex(x * s, y * s, z * s)), axis, swing, twist);
        joint.friction = 2.0f * s;
        joints.add(world.add(joint));
    }

    private void hinge(PhysicsWorld world, RigidBody a, RigidBody b, Vertex feet, float s, float x, float y, float z,
                       Vertex axis, float low, float high) {
        Joints.Hinge joint = Joints.hinge(a, b, feet.add(new Vertex(x * s, y * s, z * s)), axis).limits(low, high);
        joint.friction = 1.0f * s;
        joints.add(world.add(joint));
    }

    public static Ragdoll of(Actor actor, PhysicsWorld world) {
        Ragdoll doll = new Ragdoll();
        int count = actor.joints();
        doll.actor = actor;
        doll.owner = new RigidBody[count];
        doll.offset = new Matrix[count];
        doll.pose = new float[count * 16];

        Matrix[] start = new Matrix[count];
        Vertex[] where = new Vertex[count];
        List<List<Integer>> children = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            start[i] = actor.jointWorld(i);
            where[i] = new Vertex(start[i].m[12], start[i].m[13], start[i].m[14]);
            children.add(new ArrayList<>());
        }
        for (int i = 0; i < count; i++) {
            int parent = actor.jointParent(i);

            if (parent >= 0) {
                children.get(parent).add(i);
            }
        }

        float tall = Math.max(actor.size().y, 0.5f);
        float shortest = tall * 0.06f;

        for (int i = 0; i < count; i++) {
            if (!actor.bone(i)) {
                continue;
            }

            Vertex tip = null;

            for (int child : children.get(i)) {
                tip = tip == null ? where[child] : tip.add(where[child]);
            }

            RigidBody body = null;

            if (tip != null) {
                tip = tip.mul(1.0f / children.get(i).size());
                float length = tip.distance(where[i]);

                if (length >= shortest) {
                    float r = Math.max(Math.min(length * 0.22f, tall * 0.09f), tall * 0.02f);
                    Shape shape = Shape.capsule(r, length + r);
                    body = new RigidBody(shape, Math.max(length * r * r * 3000.0f, 0.5f));
                    body.place(where[i].add(tip).mul(0.5f), Rotation.between(new Vertex(0, 1, 0), tip.subtract(where[i])));
                }
            } else {
                int parent = actor.jointParent(i);
                float r = parent >= 0 ? Math.max(where[i].distance(where[parent]) * 0.35f, tall * 0.04f) : tall * 0.08f;
                r = Math.min(r, tall * 0.1f);
                Vertex dir = parent >= 0 ? where[i].subtract(where[parent]).normalize() : new Vertex(0, 1, 0);
                body = new RigidBody(Shape.sphere(r), Math.max(r * r * r * 4000.0f, 0.5f));
                body.place(where[i].add(dir.mul(r)), new Rotation());
            }

            if (body != null) {
                body.angularDamping = 0.6f;
                body.friction = 0.8f;
                body.bounce = 0.0f;
                world.add(body);
                doll.bodies.add(body);
                doll.owner[i] = body;
            }
        }

        for (int i = 0; i < count; i++) {
            int up = actor.jointParent(i);

            while (doll.owner[i] == null && up >= 0) {
                doll.owner[i] = doll.owner[up];
                up = actor.jointParent(up);
            }
            if (doll.owner[i] == null) {
                doll.owner[i] = doll.bodies.isEmpty() ? null : doll.bodies.get(0);
            }
        }

        for (int i = 0; i < count; i++) {
            int parent = actor.jointParent(i);

            if (parent < 0 || doll.owner[i] == null || doll.owner[parent] == null || doll.owner[i] == doll.owner[parent]) {
                continue;
            }
            Vertex axis = where[i].subtract(where[parent]);
            axis = axis.length() > 1e-4f ? axis.normalize() : new Vertex(0, 1, 0);
            Joints.Cone joint = Joints.cone(doll.owner[parent], doll.owner[i], where[i], axis, 50, 35);
            joint.friction = tall * 1.5f;
            doll.joints.add(world.add(joint));
        }

        for (int i = 0; i < count; i++) {
            if (doll.owner[i] != null) {
                RigidBody body = doll.owner[i];
                doll.offset[i] = Matrix.inverse(body.rotation.matrix(body.position)).multiply(start[i]);
            }
        }

        world.add(doll);
        doll.show(1.0f);
        return doll;
    }

    @Override
    public void update(PhysicsWorld world, float dt) {
    }

    @Override
    public void show(float alpha) {
        if (actor == null) {
            return;
        }

        for (int i = 0; i < owner.length; i++) {
            if (owner[i] == null) {
                continue;
            }
            Matrix m = owner[i].shownRotation(alpha).matrix(owner[i].shownPosition(alpha)).multiply(offset[i]);
            System.arraycopy(m.m, 0, pose, i * 16, 16);
        }
        actor.drive(pose);
    }

    public Actor actor() {
        return actor;
    }

    public List<Node> nodes() {
        List<Node> list = new ArrayList<>();

        for (RigidBody body : bodies) {
            if (body.node != null) {
                list.add(body.node);
            }
        }
        return list;
    }
}
