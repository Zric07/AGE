package com.example.engine.physics;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

public class Vehicle implements Controller {
    public static final class Wheel {
        public final Vertex mount;
        public float radius = 0.36f;
        public float travel = 0.3f;
        public float stiffness = 38000.0f;
        public float damping = 3500.0f;
        public float grip = 1.3f;
        public boolean steers;
        public boolean driven;
        public boolean rear;
        public Node node;

        public boolean touching;
        public float compression;
        public float angle;
        public float turn;
        public final Vertex contact = new Vertex();
        public final Vertex normal = new Vertex(0, 1, 0);
        public float slip;

        public Wheel(Vertex mount) {
            this.mount = mount;
        }
    }

    public final RigidBody chassis;
    public final List<Wheel> wheels = new ArrayList<>();

    public float throttle;
    public float steer;
    public float brake;
    public boolean handbrake;

    public float engineForce = 7000.0f;
    public float brakeForce = 12000.0f;
    public float maxSteer = 32.0f;
    public float topSpeed = 42.0f;
    public float downforce = 2.0f;

    public Vehicle(RigidBody chassis) {
        this.chassis = chassis;
        chassis.canSleep = false;
    }

    public Wheel wheel(Vertex mount, boolean steers, boolean driven) {
        Wheel wheel = new Wheel(mount);
        wheel.steers = steers;
        wheel.driven = driven;
        wheel.rear = !steers;
        wheels.add(wheel);
        return wheel;
    }

    public float speed() {
        return chassis.velocity.dot(forward());
    }

    public Vertex forward() {
        return chassis.rotation.rotate(new Vertex(0, 0, -1));
    }

    public Vertex up() {
        return chassis.rotation.rotate(new Vertex(0, 1, 0));
    }

    @Override
    public void update(PhysicsWorld world, float dt) {
        if (chassis.world != world) {
            return;
        }

        Vertex up = up();
        Vertex ahead = forward();
        int touching = 0;
        int drivers = 0;

        for (Wheel wheel : wheels) {
            if (wheel.driven) {
                drivers++;
            }
        }

        float speed = speed();
        float steerLimit = maxSteer / (1.0f + Math.abs(speed) * 0.04f);
        float wanted = Math.max(-1.0f, Math.min(steer, 1.0f)) * steerLimit;

        for (Wheel wheel : wheels) {
            if (wheel.steers) {
                wheel.turn += (wanted - wheel.turn) * Math.min(dt * 8.0f, 1.0f);
            }

            Vertex origin = chassis.toWorld(wheel.mount);
            float reach = wheel.travel + wheel.radius;
            PhysicsHit hit = world.raycast(origin, up.negate(), reach, chassis);
            float before = wheel.compression;
            wheel.touching = hit.hit;

            if (!wheel.touching) {
                wheel.compression = 0.0f;
                wheel.angle += (wheel.driven ? throttle * 20.0f : 0.0f) * dt;
                wheel.slip = 0.0f;
                continue;
            }

            touching++;
            wheel.compression = reach - hit.distance;
            wheel.contact.set(hit.point);
            wheel.normal.set(hit.normal);
            float squeeze = (wheel.compression - before) / dt;
            float load = Math.max(wheel.stiffness * wheel.compression + wheel.damping * squeeze, 0.0f);
            chassis.force(up.mul(load), origin);

            if (hit.body.dynamic()) {
                hit.body.force(up.mul(-load), hit.point);
            }

            Vertex n = hit.normal;
            Vertex heading = Rotation.axis(up, wheel.turn).rotate(ahead);
            heading = heading.subtract(n.mul(heading.dot(n))).normalize();
            Vertex side = n.cross(heading).normalize();
            Vertex ground = hit.body.velocityAt(hit.point);
            Vertex velocity = chassis.velocityAt(hit.point).subtract(ground);
            float along = velocity.dot(heading);
            float across = velocity.dot(side);
            float share = chassis.mass() / Math.max(wheels.size(), 1);

            float lateral = -across * share / dt;
            float grip = wheel.grip * (handbrake && wheel.rear ? 0.35f : 1.0f);
            float longitudinal = 0.0f;

            if (wheel.driven && drivers > 0) {
                float room = Math.max(0.0f, 1.0f - Math.abs(speed) / topSpeed);
                float push = throttle * engineForce / drivers;

                if (throttle * speed < 0.0f) {
                    push = throttle * engineForce / drivers;
                } else {
                    push *= room;
                }
                longitudinal += push;
            }

            float braking = (brake + (handbrake && wheel.rear ? 1.0f : 0.0f)) * brakeForce / wheels.size();

            if (braking > 0.0f) {
                float stop = Math.min(braking, Math.abs(along) * share / dt);
                longitudinal -= Math.signum(along) * stop;
            }
            longitudinal -= along * 25.0f;

            float limit = grip * load;
            float total = (float) Math.sqrt(lateral * lateral + longitudinal * longitudinal);
            wheel.slip = limit > 0.0f ? Math.min(total / limit, 3.0f) : 0.0f;

            if (total > limit && total > 0.0f) {
                lateral *= limit / total;
                longitudinal *= limit / total;
            }

            float lift = chassis.position.subtract(hit.point).dot(up) * 0.7f;
            Vertex at = hit.point.add(up.mul(lift));
            chassis.force(heading.mul(longitudinal).add(side.mul(lateral)), at);
            wheel.angle += along / wheel.radius * dt;
        }

        if (touching > 0) {
            chassis.force(up.mul(-downforce * speed * speed));
        }
    }

    @Override
    public void show(float alpha) {
        Vertex p = chassis.shownPosition(alpha);
        Rotation r = chassis.shownRotation(alpha);

        for (Wheel wheel : wheels) {
            if (wheel.node == null) {
                continue;
            }
            float drop = wheel.touching ? wheel.travel - wheel.compression : wheel.travel;
            Vertex centre = p.add(r.rotate(wheel.mount.add(new Vertex(0, -drop, 0))));
            Rotation turn = r.times(Rotation.axis(new Vertex(0, 1, 0), wheel.turn))
                    .times(Rotation.axis(new Vertex(1, 0, 0), (float) Math.toDegrees(-wheel.angle)));
            Vertex e = turn.euler();
            wheel.node.position(centre.x, centre.y, centre.z);
            wheel.node.rotation(e.x, e.y, e.z);
        }
    }

    public static Vehicle car(PhysicsWorld world, Scene scene, Vertex at, float heading, Material paint, Material tyre) {
        RigidBody body = new RigidBody(1200.0f);
        body.type = RigidBody.Type.DYNAMIC;
        body.add(Shape.box(0.9f, 0.3f, 2.1f), new Vertex(0, 0.25f, 0), new Rotation());
        body.add(Shape.box(0.75f, 0.25f, 1.0f), new Vertex(0, 0.75f, 0.2f), new Rotation());
        body.mass(1200.0f);
        body.friction = 0.4f;
        body.at(at.x, at.y, at.z).turned(0, heading, 0);
        body.angularDamping = 0.3f;

        if (scene != null) {
            body.show(scene.add(Mesh.roundedCube(1.0f, 0.12f, 3), paint).scale(1.8f, 0.6f, 4.2f), new Vertex(0, 0.25f, 0));
            body.show(scene.add(Mesh.roundedCube(1.0f, 0.15f, 3), paint).scale(1.5f, 0.5f, 2.0f), new Vertex(0, 0.75f, 0.2f));
        }

        world.add(body);
        Vehicle car = new Vehicle(body);
        float x = 0.82f;
        float front = -1.35f;
        float back = 1.3f;

        car.wheel(new Vertex(-x, 0.1f, front), true, false);
        car.wheel(new Vertex(x, 0.1f, front), true, false);
        car.wheel(new Vertex(-x, 0.1f, back), false, true);
        car.wheel(new Vertex(x, 0.1f, back), false, true);

        if (scene != null) {
            Mesh round = Mesh.sphere(12, 20);

            for (Wheel wheel : car.wheels) {
                wheel.node = scene.add(round, tyre).scale(0.13f, wheel.radius, wheel.radius);
            }
        }
        world.add(car);
        return car;
    }
}
