package com.example.engine.physics;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;

public abstract class Joint {
    static final float STIFFNESS = 0.2f;

    static final class Row {
        final Vertex linear = new Vertex();
        final Vertex angularA = new Vertex();
        final Vertex angularB = new Vertex();
        float bias;
        float lower = -Float.MAX_VALUE;
        float upper = Float.MAX_VALUE;
        float mass;
        float impulse;
        final Vertex changeA = new Vertex();
        final Vertex changeB = new Vertex();
    }

    public final RigidBody a;
    public final RigidBody b;
    public boolean collide;
    public float breakForce = Float.MAX_VALUE;
    public boolean broken;

    final List<Row> rows = new ArrayList<>();
    private int used;
    private final List<Float> kept = new ArrayList<>();

    protected Joint(RigidBody a, RigidBody b) {
        this.a = a;
        this.b = b;
    }

    abstract void build(float dt);

    Row row() {
        if (used == rows.size()) {
            rows.add(new Row());
        }
        Row row = rows.get(used++);
        row.lower = -Float.MAX_VALUE;
        row.upper = Float.MAX_VALUE;
        row.bias = 0.0f;
        row.linear.set(0, 0, 0);
        row.angularA.set(0, 0, 0);
        row.angularB.set(0, 0, 0);
        return row;
    }

    void prepare(float dt) {
        kept.clear();

        for (int i = 0; i < used; i++) {
            kept.add(rows.get(i).impulse);
        }

        used = 0;
        build(dt);

        for (int i = 0; i < used; i++) {
            Row row = rows.get(i);
            row.impulse = i < kept.size() ? kept.get(i) * 0.9f : 0.0f;
            row.impulse = Math.max(row.lower, Math.min(row.impulse, row.upper));
            row.changeA.set(a.inverseInertia(row.angularA));
            row.changeB.set(b.inverseInertia(row.angularB));
            float k = (a.inverseMass + b.inverseMass) * row.linear.lengthSquared()
                    + row.angularA.dot(row.changeA) + row.angularB.dot(row.changeB);
            row.mass = k > 1e-9f ? 1.0f / k : 0.0f;
        }
    }

    void warmStart() {
        for (int i = 0; i < used; i++) {
            apply(rows.get(i), rows.get(i).impulse);
        }
    }

    void solve() {
        for (int i = 0; i < used; i++) {
            Row row = rows.get(i);
            float speed = row.linear.dot(b.velocity) - row.linear.dot(a.velocity) + row.angularA.dot(a.spin)
                    + row.angularB.dot(b.spin);
            float change = -(speed + row.bias) * row.mass;
            float old = row.impulse;
            row.impulse = Math.max(row.lower, Math.min(old + change, row.upper));
            apply(row, row.impulse - old);
        }
    }

    float load(float dt) {
        float most = 0.0f;

        for (int i = 0; i < used; i++) {
            most = Math.max(most, Math.abs(rows.get(i).impulse));
        }
        return most / dt;
    }

    private void apply(Row row, float amount) {
        if (amount == 0.0f) {
            return;
        }
        if (a.inverseMass > 0.0f) {
            a.velocity.set(a.velocity.x - row.linear.x * amount * a.inverseMass,
                    a.velocity.y - row.linear.y * amount * a.inverseMass,
                    a.velocity.z - row.linear.z * amount * a.inverseMass);
            a.spin.set(a.spin.x + row.changeA.x * amount, a.spin.y + row.changeA.y * amount,
                    a.spin.z + row.changeA.z * amount);
        }
        if (b.inverseMass > 0.0f) {
            b.velocity.set(b.velocity.x + row.linear.x * amount * b.inverseMass,
                    b.velocity.y + row.linear.y * amount * b.inverseMass,
                    b.velocity.z + row.linear.z * amount * b.inverseMass);
            b.spin.set(b.spin.x + row.changeB.x * amount, b.spin.y + row.changeB.y * amount,
                    b.spin.z + row.changeB.z * amount);
        }
    }

    void point(Vertex anchorA, Vertex anchorB, float dt) {
        Vertex ra = a.rotation.rotate(anchorA);
        Vertex rb = b.rotation.rotate(anchorB);
        Vertex error = b.position.add(rb).subtract(a.position.add(ra));
        Vertex[] axes = { new Vertex(1, 0, 0), new Vertex(0, 1, 0), new Vertex(0, 0, 1) };

        for (int k = 0; k < 3; k++) {
            Row row = row();
            Vertex e = axes[k];
            row.linear.set(e);
            row.angularA.set(ra.cross(e).negate());
            row.angularB.set(rb.cross(e));
            row.bias = STIFFNESS / dt * error.dot(e);
        }
    }

    void angle(Vertex axis, float error, float dt, float lower, float upper) {
        Row row = row();
        row.angularA.set(axis.negate());
        row.angularB.set(axis);
        row.bias = STIFFNESS / dt * error;
        row.lower = lower;
        row.upper = upper;
    }

    void limit(Vertex axis, float value, float low, float high, float dt) {
        if (value < low) {
            Row row = row();
            row.angularA.set(axis.negate());
            row.angularB.set(axis);
            row.bias = STIFFNESS / dt * (value - low);
            row.lower = 0.0f;
        } else if (value > high) {
            Row row = row();
            row.angularA.set(axis.negate());
            row.angularB.set(axis);
            row.bias = STIFFNESS / dt * (value - high);
            row.upper = 0.0f;
        }
    }

    void friction(Vertex axis, float torque, float dt) {
        if (torque <= 0.0f) {
            return;
        }
        Row row = row();
        row.angularA.set(axis.negate());
        row.angularB.set(axis);
        row.lower = -torque * dt;
        row.upper = torque * dt;
    }

    static Vertex perpendicular(Vertex n) {
        Vertex side = Math.abs(n.x) < 0.57735f ? new Vertex(1, 0, 0) : new Vertex(0, 1, 0);
        return n.cross(side).normalize();
    }
}
