package com.example.engine.physics;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Node;

public final class RigidBody {
    public enum Type { DYNAMIC, STATIC, KINEMATIC }

    public static final int CHARACTER = 2;

    private static int nextPart;

    public Type type;
    public final Vertex position = new Vertex();
    public final Rotation rotation = new Rotation();
    public final Vertex velocity = new Vertex();
    public final Vertex spin = new Vertex();

    public float friction = 0.6f;
    public float bounce = 0.1f;
    public float rolling = 0.02f;
    public float linearDamping = 0.02f;
    public float angularDamping = 0.08f;
    public float gravityScale = 1.0f;
    public boolean bullet;
    public boolean canSleep = true;
    public int group = 1;
    public int mask = -1;
    public String name = "";
    public Object owner;

    public Node node;
    public final Vertex nodeOffset = new Vertex();
    private final List<Node> extraNodes = new ArrayList<>();
    private final List<Vertex> extraOffsets = new ArrayList<>();

    final List<Part> parts = new ArrayList<>();
    final float[] box = new float[6];
    final float[] turn = new float[9];
    final float[] inverseInertia = new float[9];
    final Vertex inverseInertiaLocal = new Vertex();
    final Vertex force = new Vertex();
    final Vertex torque = new Vertex();
    final Vertex before = new Vertex();
    final Rotation turnedBefore = new Rotation();
    final Vertex shownBefore = new Vertex();
    final Rotation shownTurnBefore = new Rotation();
    float mass;
    float inverseMass;
    float inner = Float.MAX_VALUE;
    boolean sleeping;
    float resting;
    int island;
    int index = -1;
    PhysicsWorld world;
    boolean moved;
    int lease = -1;

    public RigidBody(Shape shape, float mass) {
        this.type = mass > 0.0f ? Type.DYNAMIC : Type.STATIC;
        add(shape, new Vertex(), new Rotation());
        this.mass = mass;
        updateMass();
    }

    public RigidBody(float mass) {
        this.type = mass > 0.0f ? Type.DYNAMIC : Type.STATIC;
        this.mass = mass;
    }

    public final RigidBody add(Shape shape, Vertex offset, Rotation turn) {
        parts.add(new Part(this, shape, offset.copy(), turn.copy(), nextPart++));
        inner = Math.min(inner, shape.inner());
        updateMass();
        return this;
    }

    public List<Part> parts() {
        return parts;
    }

    public Shape shape() {
        return parts.isEmpty() ? null : parts.get(0).shape;
    }

    public float volume() {
        float total = 0.0f;

        for (Part part : parts) {
            total += part.shape.volume();
        }
        return total;
    }

    public float mass() {
        return type == Type.DYNAMIC ? mass : 0.0f;
    }

    public RigidBody mass(float mass) {
        this.mass = mass;
        updateMass();
        return this;
    }

    public RigidBody at(float x, float y, float z) {
        position.set(x, y, z);
        before.set(position);
        shownBefore.set(position);
        refresh();
        wake();
        return this;
    }

    public RigidBody turned(float x, float y, float z) {
        rotation.set(Rotation.euler(new Vertex(x, y, z)));
        turnedBefore.set(rotation);
        shownTurnBefore.set(rotation);
        refresh();
        wake();
        return this;
    }

    public RigidBody material(float friction, float bounce) {
        this.friction = friction;
        this.bounce = bounce;
        return this;
    }

    public RigidBody place(Vertex where, Rotation turn) {
        position.set(where);
        rotation.set(turn);
        refresh();
        wake();
        return this;
    }

    public RigidBody show(Node node) {
        this.node = node;
        return this;
    }

    public RigidBody show(Node node, Vertex offset) {
        if (this.node == null) {
            this.node = node;
            nodeOffset.set(offset);
        } else {
            extraNodes.add(node);
            extraOffsets.add(offset.copy());
        }
        return this;
    }

    public Vertex shownPosition(float alpha) {
        return shownBefore.add(position.subtract(shownBefore).mul(alpha));
    }

    public Rotation shownRotation(float alpha) {
        return alpha >= 1.0f ? rotation.copy() : Rotation.slerp(shownTurnBefore, rotation, alpha);
    }

    public boolean dynamic() {
        return type == Type.DYNAMIC;
    }

    public boolean sleeping() {
        return sleeping;
    }

    public void wake() {
        sleeping = false;
        resting = 0.0f;
    }

    public void push(Vertex impulse) {
        if (type != Type.DYNAMIC) {
            return;
        }
        wake();
        velocity.set(velocity.x + impulse.x * inverseMass, velocity.y + impulse.y * inverseMass,
                velocity.z + impulse.z * inverseMass);
    }

    public void push(Vertex impulse, Vertex point) {
        if (type != Type.DYNAMIC) {
            return;
        }
        push(impulse);
        Vertex r = point.subtract(position);
        Vertex change = inverseInertia(r.cross(impulse));
        spin.set(spin.x + change.x, spin.y + change.y, spin.z + change.z);
    }

    public void force(Vertex f) {
        wake();
        force.set(force.x + f.x, force.y + f.y, force.z + f.z);
    }

    public void force(Vertex f, Vertex point) {
        force(f);
        Vertex t = point.subtract(position).cross(f);
        torque.set(torque.x + t.x, torque.y + t.y, torque.z + t.z);
    }

    public Vertex velocityAt(Vertex point) {
        Vertex r = point.subtract(position);
        return velocity.add(spin.cross(r));
    }

    public Vertex toWorld(Vertex local) {
        return position.add(rotation.rotate(local));
    }

    public Vertex toLocal(Vertex world) {
        return rotation.unrotate(world.subtract(position));
    }

    public float[] bounds() {
        return box;
    }

    Vertex inverseInertia(Vertex v) {
        float[] m = inverseInertia;
        return new Vertex(m[0] * v.x + m[1] * v.y + m[2] * v.z,
                m[3] * v.x + m[4] * v.y + m[5] * v.z,
                m[6] * v.x + m[7] * v.y + m[8] * v.z);
    }

    void updateMass() {
        if (type != Type.DYNAMIC || mass <= 0.0f || parts.isEmpty()) {
            inverseMass = 0.0f;
            inverseInertiaLocal.set(0, 0, 0);
            refresh();
            return;
        }

        float total = 0.0f;

        for (Part part : parts) {
            total += Math.max(part.shape.volume(), 1e-6f);
        }

        Vertex sum = new Vertex();

        for (Part part : parts) {
            float share = mass * Math.max(part.shape.volume(), 1e-6f) / total;
            Vertex local = part.turn.rotate(part.shape.inertia(share));
            Vertex i = new Vertex(Math.abs(local.x), Math.abs(local.y), Math.abs(local.z));
            Vertex d = part.offset;
            sum = sum.add(i).add(new Vertex(share * (d.y * d.y + d.z * d.z), share * (d.x * d.x + d.z * d.z),
                    share * (d.x * d.x + d.y * d.y)));
        }

        inverseMass = 1.0f / mass;
        inverseInertiaLocal.set(sum.x > 0 ? 1 / sum.x : 0, sum.y > 0 ? 1 / sum.y : 0, sum.z > 0 ? 1 / sum.z : 0);
        refresh();
    }

    void refresh() {
        rotation.matrix(turn);
        float[] r = turn;
        Vertex d = inverseInertiaLocal;

        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                inverseInertia[i * 3 + j] = r[i * 3] * d.x * r[j * 3] + r[i * 3 + 1] * d.y * r[j * 3 + 1]
                        + r[i * 3 + 2] * d.z * r[j * 3 + 2];
            }
        }

        box[0] = box[1] = box[2] = Float.MAX_VALUE;
        box[3] = box[4] = box[5] = -Float.MAX_VALUE;

        for (Part part : parts) {
            part.place();

            for (int i = 0; i < 3; i++) {
                box[i] = Math.min(box[i], part.box[i]);
                box[i + 3] = Math.max(box[i + 3], part.box[i + 3]);
            }
        }
    }

    void showAt(float alpha) {
        if (node == null) {
            return;
        }

        Vertex p = shownPosition(alpha);
        Rotation r = shownRotation(alpha);
        Vertex e = r.euler();
        place(node, p, r, nodeOffset, e);

        for (int i = 0; i < extraNodes.size(); i++) {
            place(extraNodes.get(i), p, r, extraOffsets.get(i), e);
        }
    }

    private static void place(Node node, Vertex p, Rotation r, Vertex offset, Vertex e) {
        Vertex o = r.rotate(offset);
        node.position(p.x + o.x, p.y + o.y, p.z + o.z);
        node.rotation(e.x, e.y, e.z);
    }
}
