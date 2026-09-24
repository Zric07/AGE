package com.example.engine.physics;

import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;

public final class Joints {
    private Joints() {
    }

    public static Ball ball(RigidBody a, RigidBody b, Vertex anchor) {
        return new Ball(a, b, anchor);
    }

    public static Hinge hinge(RigidBody a, RigidBody b, Vertex anchor, Vertex axis) {
        return new Hinge(a, b, anchor, axis);
    }

    public static Cone cone(RigidBody a, RigidBody b, Vertex anchor, Vertex twist, float swingDegrees, float twistDegrees) {
        return new Cone(a, b, anchor, twist, swingDegrees, twistDegrees);
    }

    public static Fixed fixed(RigidBody a, RigidBody b) {
        return new Fixed(a, b);
    }

    public static Rope rope(RigidBody a, Vertex anchorA, RigidBody b, Vertex anchorB, float length) {
        return new Rope(a, anchorA, b, anchorB, length);
    }

    public static final class Ball extends Joint {
        final Vertex localA;
        final Vertex localB;
        public float friction;

        Ball(RigidBody a, RigidBody b, Vertex anchor) {
            super(a, b);
            localA = a.toLocal(anchor);
            localB = b.toLocal(anchor);
        }

        @Override
        void build(float dt) {
            point(localA, localB, dt);

            Vertex relative = b.spin.subtract(a.spin);

            if (friction > 0.0f && relative.length() > 1e-4f) {
                friction(relative.normalize(), friction, dt);
            }
        }
    }

    public static final class Hinge extends Joint {
        final Vertex localA;
        final Vertex localB;
        final Vertex axisA;
        final Vertex axisB;
        final Vertex referenceA;
        final Vertex referenceB;
        public float lowest = -Float.MAX_VALUE;
        public float highest = Float.MAX_VALUE;
        public float motorSpeed;
        public float motorTorque;
        public float friction;

        Hinge(RigidBody a, RigidBody b, Vertex anchor, Vertex axis) {
            super(a, b);
            Vertex n = axis.normalize();
            localA = a.toLocal(anchor);
            localB = b.toLocal(anchor);
            axisA = a.rotation.unrotate(n);
            axisB = b.rotation.unrotate(n);
            Vertex reference = perpendicular(n);
            referenceA = a.rotation.unrotate(reference);
            referenceB = b.rotation.unrotate(reference);
        }

        public Hinge limits(float lowDegrees, float highDegrees) {
            lowest = (float) Math.toRadians(lowDegrees);
            highest = (float) Math.toRadians(highDegrees);
            return this;
        }

        public Hinge motor(float degreesPerSecond, float torque) {
            motorSpeed = (float) Math.toRadians(degreesPerSecond);
            motorTorque = torque;
            return this;
        }

        public float angle() {
            Vertex axis = a.rotation.rotate(axisA);
            Vertex ra = a.rotation.rotate(referenceA);
            Vertex rb = b.rotation.rotate(referenceB);
            rb = rb.subtract(axis.mul(rb.dot(axis))).normalize();
            return (float) Math.atan2(ra.cross(rb).dot(axis), ra.dot(rb));
        }

        @Override
        void build(float dt) {
            point(localA, localB, dt);
            Vertex axis = a.rotation.rotate(axisA);
            Vertex other = b.rotation.rotate(axisB);
            Vertex p = perpendicular(axis);
            Vertex q = axis.cross(p);
            angle(other.cross(p), other.dot(p), dt, -Float.MAX_VALUE, Float.MAX_VALUE);
            angle(other.cross(q), other.dot(q), dt, -Float.MAX_VALUE, Float.MAX_VALUE);

            if (lowest > -Float.MAX_VALUE || highest < Float.MAX_VALUE) {
                limit(axis, angle(), lowest, highest, dt);
            }
            if (motorTorque > 0.0f) {
                Row row = row();
                row.angularA.set(axis.negate());
                row.angularB.set(axis);
                row.bias = -motorSpeed;
                row.lower = -motorTorque * dt;
                row.upper = motorTorque * dt;
            } else {
                friction(axis, friction, dt);
            }
        }
    }

    public static final class Cone extends Joint {
        final Vertex localA;
        final Vertex localB;
        final Vertex twistA;
        final Vertex twistB;
        final Vertex referenceA;
        final Vertex referenceB;
        public float swing;
        public float twist;
        public float friction = 0.0f;

        Cone(RigidBody a, RigidBody b, Vertex anchor, Vertex axis, float swingDegrees, float twistDegrees) {
            super(a, b);
            Vertex n = axis.normalize();
            localA = a.toLocal(anchor);
            localB = b.toLocal(anchor);
            twistA = a.rotation.unrotate(n);
            twistB = b.rotation.unrotate(n);
            Vertex reference = perpendicular(n);
            referenceA = a.rotation.unrotate(reference);
            referenceB = b.rotation.unrotate(reference);
            swing = (float) Math.toRadians(swingDegrees);
            twist = (float) Math.toRadians(twistDegrees);
        }

        @Override
        void build(float dt) {
            point(localA, localB, dt);
            Vertex ta = a.rotation.rotate(twistA);
            Vertex tb = b.rotation.rotate(twistB);
            float cos = Math.max(-1.0f, Math.min(1.0f, ta.dot(tb)));
            float bent = (float) Math.acos(cos);

            if (bent > swing) {
                Vertex axis = ta.cross(tb);

                if (axis.length() > 1e-5f) {
                    limit(axis.normalize(), bent, -Float.MAX_VALUE, swing, dt);
                }
            }

            Vertex rotateTo = Rotation.between(ta, tb).rotate(a.rotation.rotate(referenceA));
            Vertex rb = b.rotation.rotate(referenceB);
            float turned = (float) Math.atan2(rotateTo.cross(rb).dot(tb), rotateTo.dot(rb));
            limit(tb, turned, -twist, twist, dt);

            Vertex relative = b.spin.subtract(a.spin);

            if (friction > 0.0f && relative.length() > 1e-4f) {
                friction(relative.normalize(), friction, dt);
            }
        }
    }

    public static final class Fixed extends Joint {
        final Vertex localA;
        final Vertex localB;
        final Rotation relative;

        Fixed(RigidBody a, RigidBody b) {
            super(a, b);
            Vertex middle = a.position.add(b.position).mul(0.5f);
            localA = a.toLocal(middle);
            localB = b.toLocal(middle);
            relative = a.rotation.inverse().times(b.rotation);
        }

        @Override
        void build(float dt) {
            point(localA, localB, dt);
            Rotation wanted = a.rotation.times(relative);
            Rotation error = b.rotation.times(wanted.inverse());
            float sign = error.w < 0 ? -2.0f : 2.0f;
            Vertex e = new Vertex(error.x * sign, error.y * sign, error.z * sign);
            angle(new Vertex(1, 0, 0), e.x, dt, -Float.MAX_VALUE, Float.MAX_VALUE);
            angle(new Vertex(0, 1, 0), e.y, dt, -Float.MAX_VALUE, Float.MAX_VALUE);
            angle(new Vertex(0, 0, 1), e.z, dt, -Float.MAX_VALUE, Float.MAX_VALUE);
        }
    }

    public static final class Rope extends Joint {
        final Vertex localA;
        final Vertex localB;
        public float length;
        public boolean rigid;

        Rope(RigidBody a, Vertex anchorA, RigidBody b, Vertex anchorB, float length) {
            super(a, b);
            localA = a.toLocal(anchorA);
            localB = b.toLocal(anchorB);
            this.length = length;
            collide = true;
        }

        @Override
        void build(float dt) {
            Vertex ra = a.rotation.rotate(localA);
            Vertex rb = b.rotation.rotate(localB);
            Vertex d = b.position.add(rb).subtract(a.position.add(ra));
            float current = d.length();

            if (current < 1e-5f || (!rigid && current < length)) {
                return;
            }

            Vertex n = d.mul(1.0f / current);
            Row row = row();
            row.linear.set(n);
            row.angularA.set(ra.cross(n).negate());
            row.angularB.set(rb.cross(n));
            row.bias = STIFFNESS / dt * (current - length);

            if (!rigid) {
                row.upper = 0.0f;
            }
        }
    }
}
