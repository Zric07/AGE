package com.example.engine.model;

import com.example.engine.math.Vertex;

public final class MotionMatching extends Motion {
    private static final float LN2 = 0.69314718f;

    public float searchInterval = 0.1f;
    public float blendHalfLife = 0.1f;
    public float speedHalfLife = 0.25f;
    public float turnHalfLife = 0.2f;
    public float adjustHalfLife = 0.12f;
    public float maxDrift = 0.4f;

    private final MotionDatabase base;
    private final int joints;
    private final float[] query = new float[MotionDatabase.FEATURES];
    private final float[] trajectory = new float[12];
    private final float[] best = new float[1];
    private final float[] sampled;
    private final float[] ahead;
    private final float[] shown;
    private final float[] before;
    private final float[] offsetPosition;
    private final float[] offsetVelocity;
    private final float[] offsetRotation;
    private final float[] offsetSpin;
    private final float[] spin;
    private final float[] moving;
    private final float[] q1 = new float[4];
    private final float[] q2 = new float[4];
    private final float[] q3 = new float[4];
    private final float[] v3 = new float[3];
    private final float[] spring = new float[3];
    private static final int FUTURE_COUNT = 3;

    private float frame;
    private boolean started;
    private boolean fresh = true;
    private float searchIn;
    private float simX;
    private float simZ;
    private final float[] springX = new float[3];
    private final float[] springZ = new float[3];
    private float simYaw;
    private float simSpin;
    private float charX;
    private float charZ;
    private float charYaw;
    private float wantX;
    private float wantZ;
    private float wantYaw = Float.NaN;
    private String velocityX;
    private String velocityZ;
    private String facing;
    private int searches;
    private int switches;
    private long searchNanos;
    private float lastCost;

    public MotionMatching(MotionDatabase base) {
        this.base = base;
        this.joints = base.joints;
        sampled = new float[joints * 10];
        ahead = new float[joints * 10];
        shown = new float[joints * 10];
        before = new float[joints * 10];
        offsetPosition = new float[joints * 3];
        offsetVelocity = new float[joints * 3];
        offsetRotation = new float[joints * 3];
        offsetSpin = new float[joints * 3];
        spin = new float[joints * 3];
        moving = new float[joints * 3];
    }

    public MotionDatabase base() {
        return base;
    }

    public MotionMatching control(float velocityX, float velocityZ) {
        wantX = velocityX;
        wantZ = velocityZ;
        wantYaw = Float.NaN;
        return this;
    }

    public MotionMatching control(Vertex velocity, float facingDegrees) {
        wantX = velocity.x;
        wantZ = velocity.z;
        wantYaw = (float) Math.toRadians(facingDegrees);
        return this;
    }

    public MotionMatching parameters(String x, String z, String facingDegrees) {
        velocityX = x;
        velocityZ = z;
        facing = facingDegrees;
        return this;
    }

    public MotionMatching stop() {
        return control(0.0f, 0.0f);
    }

    public String clip() {
        return base.rangeAt((int) frame).clip();
    }

    public int frame() {
        return (int) frame;
    }

    public int searches() {
        return searches;
    }

    public int switches() {
        return switches;
    }

    public float searchMicros() {
        return searches == 0 ? 0.0f : searchNanos / 1000.0f / searches;
    }

    public float cost() {
        return lastCost;
    }

    public float speed() {
        return (float) Math.sqrt(springX[1] * springX[1] + springZ[1] * springZ[1]);
    }

    public Vertex planned(int index, Vertex character, float characterYawDegrees) {
        float yaw = (float) Math.toRadians(characterYawDegrees);
        float c = (float) Math.cos(yaw);
        float s = (float) Math.sin(yaw);
        float x = trajectory[index * 2];
        float z = trajectory[index * 2 + 1];
        return new Vertex(character.x + c * x + s * z, character.y, character.z - s * x + c * z);
    }

    @Override
    float duration(Animator animator) {
        return 1.0f;
    }

    @Override
    boolean moves(Animator animator) {
        return false;
    }

    @Override
    void evaluate(Animator animator, float from, float to, Pose out) {
        float dt = Math.max(animator.step, 0.0f);

        if (!started) {
            start(animator);
        }
        if (velocityX != null) {
            wantX = animator.get(velocityX);
            wantZ = animator.get(velocityZ);
            wantYaw = facing != null && animator.has(facing) ? (float) Math.toRadians(animator.get(facing)) : Float.NaN;
        }

        simulate(dt);
        plan();
        int current = (int) frame;
        MotionDatabase.Range range = base.rangeAt(current);
        boolean ending = !base.searchable[current] || frame >= range.end() - 2;
        searchIn -= dt;

        if (searchIn <= 0.0f || ending || fresh) {
            search(current, ending);
            searchIn = searchInterval;
        }

        advance(dt);
        compose(dt);
        root(animator, dt, out);
        System.arraycopy(shown, 0, out.joints, 0, Math.min(shown.length, out.joints.length));
        fresh = false;
    }

    private void start(Animator animator) {
        started = true;
        float yaw = animator.owner == null ? 0.0f : (float) Math.toRadians(animator.owner.rotation.y);
        charYaw = yaw;
        simYaw = yaw;
        frame = firstSearchable();
        sample(frame, sampled);
        System.arraycopy(sampled, 0, shown, 0, shown.length);
        System.arraycopy(sampled, 0, before, 0, before.length);
    }

    private int firstSearchable() {
        for (int f = 0; f < base.frames; f++) {
            if (base.searchable[f]) {
                return f;
            }
        }
        return 0;
    }

    private void simulate(float dt) {
        float goalYaw = wantYaw;

        if (Float.isNaN(goalYaw)) {
            float speed = (float) Math.sqrt(wantX * wantX + wantZ * wantZ);
            goalYaw = speed > 0.1f ? (float) Math.atan2(wantX, wantZ) : simYaw;
        }

        velocitySpring(springX, wantX, speedHalfLife, dt);
        velocitySpring(springZ, wantZ, speedHalfLife, dt);
        simX = springX[0];
        simZ = springZ[0];
        float[] turned = angleSpring(simYaw, simSpin, goalYaw, turnHalfLife, dt);
        simYaw = turned[0];
        simSpin = turned[1];
        wantYawResolved = goalYaw;
    }

    private float wantYawResolved;

    private void plan() {
        float c = (float) Math.cos(charYaw);
        float s = (float) Math.sin(charYaw);

        for (int k = 0; k < FUTURE_COUNT; k++) {
            float time = MotionDatabase.FUTURE[k] / (float) MotionDatabase.RATE;
            float px = predict(springX, wantX, time);
            float pz = predict(springZ, wantZ, time);
            float yaw = angleSpring(simYaw, simSpin, wantYawResolved, turnHalfLife, time)[0];
            float dx = px - charX;
            float dz = pz - charZ;
            trajectory[k * 2] = c * dx - s * dz;
            trajectory[k * 2 + 1] = s * dx + c * dz;
            float turn = MotionDatabase.wrap(yaw - charYaw);
            trajectory[6 + k * 2] = (float) Math.sin(turn);
            trajectory[7 + k * 2] = (float) Math.cos(turn);
        }
    }

    private void search(int current, boolean ending) {
        base.query(trajectory, current, query);
        best[0] = ending || fresh ? Float.MAX_VALUE : base.cost(query, current);
        float stay = best[0];
        long began = System.nanoTime();
        int found = base.search(query, best);
        searchNanos += System.nanoTime() - began;
        searches++;
        lastCost = found >= 0 ? best[0] : stay;

        if (found < 0) {
            if (ending) {
                MotionDatabase.Range range = base.rangeAt(current);
                frame = range.loop() ? range.start() + (range.end() - range.start()) / 3f : firstSearchable();
            }
            return;
        }

        boolean near = base.rangeOf[found] == base.rangeOf[current] && Math.abs(found - current) <= 3;

        if (!near || fresh) {
            transition(found);
        }
    }

    private void transition(int target) {
        sample(target, sampled);
        sample(Math.min(target + 1, base.rangeAt(target).end() - 1), ahead);

        for (int j = 0; j < joints; j++) {
            int p = j * 10;
            int v = j * 3;

            for (int k = 0; k < 3; k++) {
                offsetPosition[v + k] = shown[p + k] - sampled[p + k];
                offsetVelocity[v + k] = moving[v + k] - (ahead[p + k] - sampled[p + k]) * MotionDatabase.RATE;
            }

            inverse(sampled, p + 3, q1);
            multiply(shown, p + 3, q1, 0, q2);
            log(q2, offsetRotation, v);

            inverse(sampled, p + 3, q1);
            multiply(ahead, p + 3, q1, 0, q2);
            log(q2, v3, 0);

            for (int k = 0; k < 3; k++) {
                offsetSpin[v + k] = spin[v + k] - v3[k] * MotionDatabase.RATE;
            }
        }

        if (fresh) {
            java.util.Arrays.fill(offsetPosition, 0.0f);
            java.util.Arrays.fill(offsetVelocity, 0.0f);
            java.util.Arrays.fill(offsetRotation, 0.0f);
            java.util.Arrays.fill(offsetSpin, 0.0f);
        }

        frame = target;
        switches++;
    }

    private void advance(float dt) {
        MotionDatabase.Range range = base.rangeAt((int) frame);
        frame += dt * MotionDatabase.RATE;

        if (frame > range.end() - 1) {
            frame = range.end() - 1;
        }
    }

    private void compose(float dt) {
        sample(frame, sampled);
        System.arraycopy(shown, 0, before, 0, shown.length);

        for (int j = 0; j < joints; j++) {
            int p = j * 10;
            int v = j * 3;

            for (int k = 0; k < 3; k++) {
                decay(offsetPosition, offsetVelocity, v + k, blendHalfLife, dt);
                decay(offsetRotation, offsetSpin, v + k, blendHalfLife, dt);
                shown[p + k] = sampled[p + k] + offsetPosition[v + k];
                shown[p + 7 + k] = sampled[p + 7 + k];
            }

            exp(offsetRotation, v, q1);
            multiply(q1, 0, sampled, p + 3, q2);
            normalize(q2);
            System.arraycopy(q2, 0, shown, p + 3, 4);

            if (dt > 0.0f) {
                for (int k = 0; k < 3; k++) {
                    moving[v + k] = (shown[p + k] - before[p + k]) / dt;
                }
                inverse(before, p + 3, q1);
                multiply(shown, p + 3, q1, 0, q3);
                log(q3, v3, 0);

                for (int k = 0; k < 3; k++) {
                    spin[v + k] = v3[k] / dt;
                }
            }
        }
    }

    private void root(Animator animator, float dt, Pose out) {
        int at = Math.max(0, Math.min((int) frame, base.frames - 1));
        float vx = base.velocities[at * 3];
        float vz = base.velocities[at * 3 + 1];
        float turn = base.velocities[at * 3 + 2];
        float c = (float) Math.cos(charYaw);
        float s = (float) Math.sin(charYaw);
        float oldX = charX;
        float oldZ = charZ;
        float oldYaw = charYaw;

        charX += (c * vx + s * vz) * dt;
        charZ += (-s * vx + c * vz) * dt;
        charYaw += turn * dt;

        float pull = 1.0f - (float) Math.exp(-LN2 * dt / Math.max(adjustHalfLife, 1e-4f));
        charX += (simX - charX) * pull;
        charZ += (simZ - charZ) * pull;
        charYaw += MotionDatabase.wrap(simYaw - charYaw) * pull;

        float driftX = charX - simX;
        float driftZ = charZ - simZ;
        float drift = (float) Math.sqrt(driftX * driftX + driftZ * driftZ);

        if (drift > maxDrift) {
            charX = simX + driftX / drift * maxDrift;
            charZ = simZ + driftZ / drift * maxDrift;
        }

        float dx = charX - oldX;
        float dz = charZ - oldZ;
        float oc = (float) Math.cos(oldYaw);
        float os = (float) Math.sin(oldYaw);
        float size = animator.owner == null ? 1.0f : Math.max(Math.abs(animator.owner.size.x), 1e-4f);

        out.rootX = (oc * dx - os * dz) / size;
        out.rootY = 0.0f;
        out.rootZ = (os * dx + oc * dz) / size;
        out.rootTurn = MotionDatabase.wrap(charYaw - oldYaw);
    }

    private void sample(float at, float[] into) {
        int low = (int) Math.floor(at);
        MotionDatabase.Range range = base.rangeAt(low);
        int high = Math.min(low + 1, range.end() - 1);
        float t = at - low;
        int a = low * joints * 10;
        int b = high * joints * 10;
        float[] poses = base.poses;

        for (int j = 0; j < joints; j++) {
            int o = j * 10;

            for (int k = 0; k < 3; k++) {
                into[o + k] = poses[a + o + k] + (poses[b + o + k] - poses[a + o + k]) * t;
                into[o + 7 + k] = poses[a + o + 7 + k] + (poses[b + o + 7 + k] - poses[a + o + 7 + k]) * t;
            }
            com.example.engine.math.Quat.slerp(poses, a + o + 3, poses, b + o + 3, t, into, o + 3);
        }
    }

    private void velocitySpring(float[] state, float goal, float halfLife, float dt) {
        float y = 2.0f * LN2 / Math.max(halfLife, 1e-4f);
        float j0 = state[1] - goal;
        float j1 = state[2] + j0 * y;
        float eydt = (float) Math.exp(-y * dt);
        state[0] = eydt * ((-j1) / (y * y) + (-j0 - j1 * dt) / y) + j1 / (y * y) + j0 / y + goal * dt + state[0];
        state[1] = eydt * (j0 + j1 * dt) + goal;
        state[2] = eydt * (state[2] - j1 * y * dt);
    }

    private float predict(float[] state, float goal, float time) {
        spring[0] = state[0];
        spring[1] = state[1];
        spring[2] = state[2];
        velocitySpring(spring, goal, speedHalfLife, time);
        return spring[0];
    }

    private final float[] angle = new float[2];

    private float[] angleSpring(float value, float velocity, float goal, float halfLife, float dt) {
        float y = 2.0f * LN2 / Math.max(halfLife, 1e-4f);
        float j0 = MotionDatabase.wrap(value - goal);
        float j1 = velocity + j0 * y;
        float eydt = (float) Math.exp(-y * dt);
        angle[0] = goal + eydt * (j0 + j1 * dt);
        angle[1] = eydt * (velocity - j1 * y * dt);
        return angle;
    }

    private static void decay(float[] x, float[] v, int i, float halfLife, float dt) {
        float y = 2.0f * LN2 / Math.max(halfLife, 1e-4f);
        float j1 = v[i] + x[i] * y;
        float eydt = (float) Math.exp(-y * dt);
        x[i] = eydt * (x[i] + j1 * dt);
        v[i] = eydt * (v[i] - j1 * y * dt);
    }

    private static void inverse(float[] q, int at, float[] out) {
        out[0] = -q[at];
        out[1] = -q[at + 1];
        out[2] = -q[at + 2];
        out[3] = q[at + 3];
    }

    private static void multiply(float[] a, int ai, float[] b, int bi, float[] out) {
        Pose.times(a, ai, b, bi, out);
    }

    private static void normalize(float[] q) {
        float length = (float) Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);

        if (length > 1e-8f) {
            q[0] /= length;
            q[1] /= length;
            q[2] /= length;
            q[3] /= length;
        }
    }

    private static void log(float[] q, float[] out, int at) {
        float x = q[0], y = q[1], z = q[2], w = q[3];

        if (w < 0.0f) {
            x = -x;
            y = -y;
            z = -z;
            w = -w;
        }

        float length = (float) Math.sqrt(x * x + y * y + z * z);

        if (length < 1e-8f) {
            out[at] = x * 2.0f;
            out[at + 1] = y * 2.0f;
            out[at + 2] = z * 2.0f;
            return;
        }

        float angle = 2.0f * (float) Math.atan2(length, w);
        out[at] = x / length * angle;
        out[at + 1] = y / length * angle;
        out[at + 2] = z / length * angle;
    }

    private static void exp(float[] v, int at, float[] out) {
        float x = v[at], y = v[at + 1], z = v[at + 2];
        float angle = (float) Math.sqrt(x * x + y * y + z * z);

        if (angle < 1e-8f) {
            out[0] = x * 0.5f;
            out[1] = y * 0.5f;
            out[2] = z * 0.5f;
            out[3] = 1.0f;
            normalize(out);
            return;
        }

        float s = (float) Math.sin(angle * 0.5f) / angle;
        out[0] = x * s;
        out[1] = y * s;
        out[2] = z * s;
        out[3] = (float) Math.cos(angle * 0.5f);
    }
}
