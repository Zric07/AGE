package com.example.engine.model;

import com.example.engine.math.Matrix;
import com.example.engine.math.Rotation;
import com.example.engine.math.Vertex;

final class Ik {
    static final class Leg {
        int hip;
        int knee;
        int foot;
        float ankle;
        float offset;
        float plant;
    }

    Leg left;
    Leg right;
    int pelvis = -1;
    int neck = -1;
    int head = -1;
    Ground ground;
    float footWeight = 1.0f;
    float pelvisOffset;
    Vertex lookTarget;
    float lookWeight;
    float lookWanted = 1.0f;
    float lookLimit = 70.0f;
    Vertex headForward;

    private final Model model;

    Ik(Model model) {
        this.model = model;
        float[] rest = Actor.restWorld(model);
        pelvis = Bones.find(model, "hips");
        left = leg(".l", rest);
        right = leg(".r", rest);
        neck = Bones.find(model, "neck");
        head = Bones.find(model, "head");

        if (head >= 0) {
            headForward = Bones.rotation(rest, head * 16).inverse().rotate(new Vertex(0, 0, 1));
        }
    }

    private Leg leg(String side, float[] rest) {
        int hip = Bones.find(model, "thigh" + side);
        int knee = Bones.find(model, "shin" + side);
        int foot = Bones.find(model, "foot" + side);

        if (hip < 0 || knee < 0 || foot < 0) {
            return null;
        }
        Leg leg = new Leg();
        leg.hip = hip;
        leg.knee = knee;
        leg.foot = foot;
        leg.ankle = rest[foot * 16 + 13];
        return leg;
    }

    boolean feet() {
        return ground != null && left != null && right != null && pelvis >= 0;
    }

    boolean looking() {
        return head >= 0 && (lookTarget != null || lookWeight > 0.001f);
    }

    void apply(Actor actor, float[] local, float[] world, Matrix root, float dt) {
        if (feet()) {
            feet(actor, local, world, root, dt);
        }
        if (looking()) {
            look(actor, local, world, root, dt);
        }
    }

    private void feet(Actor actor, float[] local, float[] world, Matrix root, float dt) {
        Matrix back = Matrix.inverse(root);
        float floor = root.m[13];
        float scale = (float) Math.sqrt(root.m[4] * root.m[4] + root.m[5] * root.m[5] + root.m[6] * root.m[6]);
        float blend = 1.0f - (float) Math.exp(-dt * 12.0f);
        float lowest = 0.0f;

        for (Leg leg : new Leg[] { left, right }) {
            Vertex foot = apply(root, Bones.position(world, leg.foot * 16));
            float height = ground.height(foot.x, foot.y + 0.6f * scale, foot.z);
            float wanted = Float.isNaN(height) ? 0.0f : height - floor;
            float reach = 0.45f * scale;
            wanted = Math.max(-reach, Math.min(wanted, reach));
            leg.offset += (wanted - leg.offset) * blend;
            float lifted = (foot.y - floor) / scale - leg.ankle;
            leg.plant = Math.max(0.0f, Math.min(1.0f, 1.0f - lifted / 0.12f));
            lowest = Math.min(lowest, leg.offset);
        }

        pelvisOffset += (lowest - pelvisOffset) * blend;
        float drop = pelvisOffset * footWeight;

        if (Math.abs(drop) > 1e-5f) {
            int parent = model.nodes.get(pelvis).parent;
            Vertex down = new Vertex(0, drop, 0);
            Vertex inModel = new Vertex(back.m[4] * down.y, back.m[5] * down.y, back.m[6] * down.y);

            if (parent >= 0) {
                Rotation p = Bones.rotation(world, parent * 16);
                float ps = (float) Math.sqrt(world[parent * 16] * world[parent * 16] + world[parent * 16 + 1] * world[parent * 16 + 1]
                        + world[parent * 16 + 2] * world[parent * 16 + 2]);
                inModel = p.unrotate(inModel).mul(1.0f / ps);
            }
            local[pelvis * 10] += inModel.x;
            local[pelvis * 10 + 1] += inModel.y;
            local[pelvis * 10 + 2] += inModel.z;
            Actor.compose(model, local, world);
        }

        for (Leg leg : new Leg[] { left, right }) {
            Vertex foot = apply(root, Bones.position(world, leg.foot * 16));
            float lift = (leg.offset - pelvisOffset) * footWeight;
            Vertex target = apply(back, new Vertex(foot.x, foot.y + lift, foot.z));
            Vertex ground = normal(foot, scale);
            reach(local, world, leg, target, apply(back, ground).subtract(apply(back, new Vertex())).normalize(),
                    leg.plant * footWeight);
        }
        Actor.compose(model, local, world);
    }

    private Vertex normal(Vertex at, float scale) {
        float step = 0.15f * scale;
        float h = ground.height(at.x, at.y + 0.6f * scale, at.z);
        float hx = ground.height(at.x + step, at.y + 0.6f * scale, at.z);
        float hz = ground.height(at.x, at.y + 0.6f * scale, at.z + step);

        if (Float.isNaN(h) || Float.isNaN(hx) || Float.isNaN(hz)) {
            return new Vertex(0, 1, 0);
        }
        Vertex n = new Vertex(-(hx - h), step, -(hz - h)).normalize();
        return n.y < 0.5f ? new Vertex(0, 1, 0) : n;
    }

    private void reach(float[] local, float[] world, Leg leg, Vertex target, Vertex up, float plant) {
        Vertex a = Bones.position(world, leg.hip * 16);
        Vertex b = Bones.position(world, leg.knee * 16);
        Vertex c = Bones.position(world, leg.foot * 16);
        Rotation hipW = Bones.rotation(world, leg.hip * 16);
        Rotation kneeW = Bones.rotation(world, leg.knee * 16);
        Rotation footW = Bones.rotation(world, leg.foot * 16);

        float lab = b.distance(a);
        float lcb = c.distance(b);
        float lat = Math.max(0.01f, Math.min(target.distance(a), (lab + lcb) * 0.999f));

        Vertex ac = c.subtract(a).normalize();
        Vertex ab = b.subtract(a).normalize();
        Vertex ba = a.subtract(b).normalize();
        Vertex bc = c.subtract(b).normalize();
        Vertex at = target.subtract(a).normalize();

        float acab0 = angle(ac, ab);
        float babc0 = angle(ba, bc);
        float acat0 = angle(ac, at);
        float acab1 = (float) Math.acos(clamp((lcb * lcb - lab * lab - lat * lat) / (-2.0f * lab * lat)));
        float babc1 = (float) Math.acos(clamp((lat * lat - lab * lab - lcb * lcb) / (-2.0f * lab * lcb)));

        Vertex bend = ac.cross(b.subtract(a));

        if (bend.length() < 1e-4f) {
            bend = ac.cross(new Vertex(0, 0, 1));
        }
        Vertex axis0 = bend.normalize();
        Vertex axis1 = ac.cross(at);
        Rotation r0 = Rotation.axis(axis0, (float) Math.toDegrees(acab1 - acab0));
        Rotation r1 = Rotation.axis(axis0, (float) Math.toDegrees(babc1 - babc0));
        Rotation r2 = axis1.length() > 1e-6f ? Rotation.axis(axis1.normalize(), (float) Math.toDegrees(acat0)) : new Rotation();

        Rotation hipNew = r2.times(r0).times(hipW);
        Rotation kneeNew = r2.times(r0).times(r1).times(kneeW);
        Rotation footNew = Bones.scaled(Rotation.between(new Vertex(0, 1, 0), up), plant).times(footW);

        int parent = model.nodes.get(leg.hip).parent;
        Rotation parentW = parent >= 0 ? Bones.rotation(world, parent * 16) : new Rotation();
        Bones.local(local, leg.hip, parentW.inverse().times(hipNew).normalize());
        Bones.local(local, leg.knee, hipNew.inverse().times(kneeNew).normalize());
        Bones.local(local, leg.foot, kneeNew.inverse().times(footNew).normalize());
    }

    private void look(Actor actor, float[] local, float[] world, Matrix root, float dt) {
        float wanted = lookTarget != null ? lookWanted : 0.0f;
        lookWeight += (wanted - lookWeight) * (1.0f - (float) Math.exp(-dt * 5.0f));

        if (lookTarget == null && lookWeight < 0.001f) {
            return;
        }

        Matrix back = Matrix.inverse(root);
        Vertex target = lookTarget != null ? apply(back, lookTarget) : null;
        Vertex headAt = Bones.position(world, head * 16);
        Rotation headW = Bones.rotation(world, head * 16);
        Vertex facing = headW.rotate(headForward);

        if (target == null) {
            return;
        }

        Vertex wantedDir = target.subtract(headAt).normalize();
        Vertex ahead = new Vertex(0, 0, 1);
        float angle = (float) Math.toDegrees(Math.acos(clamp(ahead.dot(wantedDir))));

        if (angle > lookLimit) {
            Rotation limit = Bones.scaled(Rotation.between(ahead, wantedDir), lookLimit / angle);
            wantedDir = limit.rotate(ahead);
        }

        Rotation turn = Bones.scaled(Rotation.between(facing, wantedDir), lookWeight);

        if (neck >= 0 && model.nodes.get(head).parent == neck) {
            Rotation neckW = Bones.rotation(world, neck * 16);
            Rotation neckNew = Bones.scaled(turn, 0.4f).times(neckW);
            int parent = model.nodes.get(neck).parent;
            Rotation parentW = parent >= 0 ? Bones.rotation(world, parent * 16) : new Rotation();
            Bones.local(local, neck, parentW.inverse().times(neckNew).normalize());
            Bones.local(local, head, neckNew.inverse().times(turn.times(headW)).normalize());
        } else {
            int parent = model.nodes.get(head).parent;
            Rotation parentW = parent >= 0 ? Bones.rotation(world, parent * 16) : new Rotation();
            Bones.local(local, head, parentW.inverse().times(turn.times(headW)).normalize());
        }
        Actor.compose(model, local, world);
    }

    static Vertex apply(Matrix m, Vertex v) {
        float[] a = m.m;
        return new Vertex(a[0] * v.x + a[4] * v.y + a[8] * v.z + a[12], a[1] * v.x + a[5] * v.y + a[9] * v.z + a[13],
                a[2] * v.x + a[6] * v.y + a[10] * v.z + a[14]);
    }

    private static float angle(Vertex a, Vertex b) {
        return (float) Math.acos(clamp(a.dot(b)));
    }

    private static float clamp(float v) {
        return Math.max(-1.0f, Math.min(1.0f, v));
    }
}
