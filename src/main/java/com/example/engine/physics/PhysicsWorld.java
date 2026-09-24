package com.example.engine.physics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.example.engine.jobs.Jobs;
import com.example.engine.math.Vertex;

public class PhysicsWorld {
    public static final float STEP = 1.0f / 60.0f;
    private static final int MOST_STEPS = 4;
    private static final float SLEEP_SPEED = 0.1f;
    private static final float SLEEP_SPIN = 0.2f;
    private static final float SLEEP_TIME = 0.6f;

    public final Vertex gravity = new Vertex(0, -9.81f, 0);
    public int iterations = 10;

    private final List<RigidBody> bodies = new ArrayList<>();
    private final List<RigidBody> sorted = new ArrayList<>();
    private final List<RigidBody> grounds = new ArrayList<>();
    private final List<Joint> joints = new ArrayList<>();
    private final List<Controller> controllers = new ArrayList<>();
    private final LongMap<Manifold> manifolds = new LongMap<>();
    private final Set<Long> apart = new HashSet<>();
    private final List<Manifold> active = new ArrayList<>();
    private final Jobs.Range narrow = this::narrow;
    private Part[] firsts = new Part[64];
    private Part[] seconds = new Part[64];
    private Contacts[] found = new Contacts[0];
    private int candidates;
    private float leftover;
    private int stamp;
    private int[] parent = new int[64];
    private float lastTime;
    private int steps;

    public RigidBody add(RigidBody body) {
        if (body.world == this) {
            return body;
        }
        body.world = this;
        body.refresh();
        body.before.set(body.position);
        body.turnedBefore.set(body.rotation);
        body.shownBefore.set(body.position);
        body.shownTurnBefore.set(body.rotation);
        bodies.add(body);

        Shape shape = body.shape();

        if (shape != null && !shape.solid()) {
            grounds.add(body);
        } else {
            sorted.add(body);
        }
        return body;
    }

    public void remove(RigidBody body) {
        if (body.world != this) {
            return;
        }
        body.world = null;
        bodies.remove(body);
        sorted.remove(body);
        grounds.remove(body);
        joints.removeIf(joint -> joint.a == body || joint.b == body);
        manifolds.removeIf(m -> m.a == body || m.b == body);
    }

    public <T extends Joint> T add(T joint) {
        joints.add(joint);
        joint.a.wake();
        joint.b.wake();

        if (!joint.collide) {
            apart.add(pairKey(joint.a, joint.b));
        }
        return joint;
    }

    public void remove(Joint joint) {
        joints.remove(joint);
        apart.remove(pairKey(joint.a, joint.b));
        joint.a.wake();
        joint.b.wake();
    }

    public void add(Controller controller) {
        if (!controllers.contains(controller)) {
            controllers.add(controller);
        }
    }

    public void remove(Controller controller) {
        controllers.remove(controller);
    }

    public List<RigidBody> bodies() {
        return bodies;
    }

    public List<Joint> joints() {
        return joints;
    }

    public void clear() {
        for (RigidBody body : bodies) {
            body.world = null;
        }
        bodies.clear();
        sorted.clear();
        grounds.clear();
        joints.clear();
        controllers.clear();
        manifolds.clear();
        apart.clear();
        leftover = 0.0f;
    }

    public void update(float dt) {
        leftover = Math.min(leftover + dt, STEP * MOST_STEPS);

        while (leftover >= STEP * 0.999f) {
            step(STEP);
            leftover -= STEP;
        }
    }

    public float leftover() {
        return leftover / STEP;
    }

    public void step(float dt) {
        long start = System.nanoTime();
        stamp++;

        for (RigidBody body : bodies) {
            body.shownBefore.set(body.position);
            body.shownTurnBefore.set(body.rotation);
        }
        for (Controller controller : controllers) {
            controller.update(this, dt);
        }

        expire();
        forces(dt);
        collide();
        solve(dt);
        move(dt);
        sleep(dt);
        breakJoints(dt);

        steps++;
        lastTime = (System.nanoTime() - start) / 1_000_000.0f;
    }

    private void expire() {
        for (int i = bodies.size() - 1; i >= 0; i--) {
            RigidBody body = bodies.get(i);

            if (body.lease >= 0 && steps - body.lease > 2) {
                remove(body);
            }
        }
    }

    void lease(RigidBody body) {
        if (body.world != this) {
            if (body.world != null) {
                body.world.remove(body);
            }
            add(body);
        }
        body.lease = steps;
    }

    private void forces(float dt) {
        for (RigidBody body : bodies) {
            body.before.set(body.position);
            body.turnedBefore.set(body.rotation);

            if (body.type != RigidBody.Type.DYNAMIC || body.sleeping) {
                body.force.set(0, 0, 0);
                body.torque.set(0, 0, 0);
                continue;
            }

            float g = body.gravityScale;
            body.velocity.set(body.velocity.x + (gravity.x * g + body.force.x * body.inverseMass) * dt,
                    body.velocity.y + (gravity.y * g + body.force.y * body.inverseMass) * dt,
                    body.velocity.z + (gravity.z * g + body.force.z * body.inverseMass) * dt);
            Vertex turn = body.inverseInertia(body.torque);
            body.spin.set(body.spin.x + turn.x * dt, body.spin.y + turn.y * dt, body.spin.z + turn.z * dt);

            float linear = 1.0f / (1.0f + dt * body.linearDamping);
            float angular = 1.0f / (1.0f + dt * body.angularDamping);
            body.velocity.set(body.velocity.x * linear, body.velocity.y * linear, body.velocity.z * linear);
            body.spin.set(body.spin.x * angular, body.spin.y * angular, body.spin.z * angular);
            body.force.set(0, 0, 0);
            body.torque.set(0, 0, 0);
        }
    }

    private void collide() {
        sorted.sort(PhysicsWorld::byLeft);
        active.clear();
        candidates = 0;

        for (int i = 0; i < sorted.size(); i++) {
            RigidBody a = sorted.get(i);

            for (int j = i + 1; j < sorted.size(); j++) {
                RigidBody b = sorted.get(j);

                if (b.box[0] > a.box[3] + Collide.MARGIN) {
                    break;
                }
                if (overlaps(a.box, b.box, Collide.MARGIN) && wanted(a, b)) {
                    pair(a, b);
                }
            }
        }

        for (RigidBody body : sorted) {
            if (body.type != RigidBody.Type.DYNAMIC || body.sleeping) {
                continue;
            }
            for (RigidBody ground : grounds) {
                if (overlaps(body.box, ground.box, Collide.MARGIN) && filter(body, ground)) {
                    pair(body, ground);
                }
            }
        }

        Jobs.parallel(candidates, 16, narrow);
        merge();
        manifolds.removeIf(this::stale);
    }

    private boolean stale(Manifold m) {
        return m.touched != stamp && !(m.a.sleeping && m.b.sleeping) && !(m.a.sleeping && !m.b.dynamic())
                && !(m.b.sleeping && !m.a.dynamic());
    }

    private boolean wanted(RigidBody a, RigidBody b) {
        boolean dynamicA = a.type == RigidBody.Type.DYNAMIC;
        boolean dynamicB = b.type == RigidBody.Type.DYNAMIC;

        if (!dynamicA && !dynamicB) {
            return false;
        }
        if (!filter(a, b) || !apart.isEmpty() && apart.contains(pairKey(a, b))) {
            return false;
        }

        boolean awakeA = dynamicA ? !a.sleeping : a.type == RigidBody.Type.KINEMATIC && moving(a);
        boolean awakeB = dynamicB ? !b.sleeping : b.type == RigidBody.Type.KINEMATIC && moving(b);

        if (!awakeA && !awakeB) {
            return false;
        }
        if (dynamicA && a.sleeping) {
            a.wake();
        }
        if (dynamicB && b.sleeping) {
            b.wake();
        }
        return true;
    }

    private static boolean moving(RigidBody body) {
        return body.velocity.lengthSquared() > 1e-8f || body.spin.lengthSquared() > 1e-8f;
    }

    private static boolean filter(RigidBody a, RigidBody b) {
        return (a.group & b.mask) != 0 && (b.group & a.mask) != 0;
    }

    private static long pairKey(RigidBody a, RigidBody b) {
        int x = System.identityHashCode(a);
        int y = System.identityHashCode(b);
        return x < y ? ((long) x << 32) | (y & 0xffffffffL) : ((long) y << 32) | (x & 0xffffffffL);
    }

    static boolean overlaps(float[] a, float[] b, float margin) {
        return a[0] <= b[3] + margin && a[3] + margin >= b[0] && a[1] <= b[4] + margin && a[4] + margin >= b[1]
                && a[2] <= b[5] + margin && a[5] + margin >= b[2];
    }

    private void pair(RigidBody a, RigidBody b) {
        for (Part pa : a.parts) {
            for (Part pb : b.parts) {
                if (a.parts.size() > 1 || b.parts.size() > 1) {
                    if (!overlaps(pa.box, pb.box, Collide.MARGIN)) {
                        continue;
                    }
                }

                Part first = pa.id < pb.id ? pa : pb;
                Part second = first == pa ? pb : pa;

                if (!second.shape.solid()) {
                    first = pa.shape.solid() ? pa : pb;
                    second = first == pa ? pb : pa;
                }

                candidate(first, second);
            }
        }
    }

    private void candidate(Part first, Part second) {
        if (candidates == firsts.length) {
            firsts = Arrays.copyOf(firsts, candidates * 2);
            seconds = Arrays.copyOf(seconds, candidates * 2);
        }
        if (candidates == found.length) {
            found = Arrays.copyOf(found, Math.max(64, candidates * 2));

            for (int i = candidates; i < found.length; i++) {
                found[i] = new Contacts();
            }
        }

        firsts[candidates] = first;
        seconds[candidates] = second;
        candidates++;
    }

    private void narrow(int from, int to) {
        for (int i = from; i < to; i++) {
            found[i].clear();
            Collide.pair(firsts[i], seconds[i], found[i], Collide.MARGIN);
        }
    }

    private void merge() {
        for (int i = 0; i < candidates; i++) {
            Part first = firsts[i];
            Part second = seconds[i];
            Contacts contacts = found[i];
            long key = ((long) first.id << 32) | (second.id & 0xffffffffL);
            Manifold m = manifolds.get(key);

            firsts[i] = null;
            seconds[i] = null;

            if (contacts.count == 0) {
                if (m != null) {
                    m.count = 0;
                    m.touched = stamp;
                }
                continue;
            }

            if (m == null) {
                m = new Manifold(first, second);
                manifolds.put(key, m);
            }
            m.update(contacts);
            m.touched = stamp;
            active.add(m);
        }
    }

    private static int byLeft(RigidBody x, RigidBody y) {
        return Float.compare(x.box[0], y.box[0]);
    }

    private void solve(float dt) {
        for (Manifold m : active) {
            m.prepare(dt);
        }
        for (Joint joint : joints) {
            if (awake(joint)) {
                joint.prepare(dt);
            }
        }
        for (Manifold m : active) {
            m.warmStart();
        }
        for (Joint joint : joints) {
            if (awake(joint)) {
                joint.warmStart();
            }
        }
        for (int k = 0; k < iterations; k++) {
            for (Joint joint : joints) {
                if (awake(joint)) {
                    joint.solve();
                }
            }
            for (Manifold m : active) {
                m.solve();
            }
        }
    }

    private static boolean awake(Joint joint) {
        return !joint.broken && !(joint.a.sleeping && joint.b.sleeping)
                && (joint.a.dynamic() || joint.b.dynamic());
    }

    private void move(float dt) {
        for (RigidBody body : bodies) {
            if (body.type == RigidBody.Type.STATIC || body.sleeping) {
                continue;
            }

            body.position.set(body.position.x + body.velocity.x * dt, body.position.y + body.velocity.y * dt,
                    body.position.z + body.velocity.z * dt);
            body.rotation.spin(body.spin, dt);
            body.refresh();

            if (body.type == RigidBody.Type.DYNAMIC && (body.bullet
                    || body.position.distance(body.before) > body.inner * 0.5f)) {
                sweep(body);
            }
        }
    }

    private void sweep(RigidBody body) {
        Vertex from = body.before;
        Vertex motion = body.position.subtract(from);
        float length = motion.length();

        if (length < 1e-5f) {
            return;
        }

        float radius = Math.max(body.inner * 0.9f, 0.005f);
        float[] box = {
            Math.min(from.x, body.position.x) - radius, Math.min(from.y, body.position.y) - radius,
            Math.min(from.z, body.position.z) - radius, Math.max(from.x, body.position.x) + radius,
            Math.max(from.y, body.position.y) + radius, Math.max(from.z, body.position.z) + radius
        };
        float first = Sweep.against(this, body, from, motion, radius, box);

        if (first < 1.0f) {
            float back = Math.max(first - 0.01f / length, 0.0f);
            body.position.set(from.add(motion.mul(back)));
            body.refresh();
        }
    }

    List<RigidBody> grounds() {
        return grounds;
    }

    List<RigidBody> solids() {
        return sorted;
    }

    private void sleep(float dt) {
        int count = bodies.size();

        if (parent.length < count) {
            parent = new int[count * 2];
        }
        for (int i = 0; i < count; i++) {
            RigidBody body = bodies.get(i);
            body.index = i;
            parent[i] = i;

            if (body.type != RigidBody.Type.DYNAMIC || body.sleeping) {
                continue;
            }

            boolean still = body.velocity.length() < SLEEP_SPEED && body.spin.length() < SLEEP_SPIN;
            body.resting = still && body.canSleep ? body.resting + dt : 0.0f;
        }

        for (Manifold m : active) {
            if (m.a.dynamic() && m.b.dynamic() && m.count > 0) {
                join(m.a.index, m.b.index);
            }
        }
        for (Joint joint : joints) {
            if (joint.a.dynamic() && joint.b.dynamic() && !joint.broken) {
                join(joint.a.index, joint.b.index);
            }
        }

        float[] least = new float[count];
        Arrays.fill(least, Float.MAX_VALUE);

        for (int i = 0; i < count; i++) {
            RigidBody body = bodies.get(i);

            if (body.dynamic() && !body.sleeping) {
                int root = find(i);
                least[root] = Math.min(least[root], body.resting);
            }
        }

        for (int i = 0; i < count; i++) {
            RigidBody body = bodies.get(i);

            if (body.dynamic() && !body.sleeping && least[find(i)] >= SLEEP_TIME) {
                body.sleeping = true;
                body.velocity.set(0, 0, 0);
                body.spin.set(0, 0, 0);
            }
        }
    }

    private int find(int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private void join(int a, int b) {
        int x = find(a);
        int y = find(b);

        if (x != y) {
            parent[x] = y;
        }
    }

    private void breakJoints(float dt) {
        for (Joint joint : joints) {
            if (!joint.broken && joint.breakForce < Float.MAX_VALUE && joint.load(dt) > joint.breakForce) {
                joint.broken = true;
                apart.remove(pairKey(joint.a, joint.b));
            }
        }
        joints.removeIf(joint -> joint.broken);
    }

    public void show(float alpha) {
        float a = Math.min(Math.max(alpha, 0.0f), 1.0f);

        for (RigidBody body : bodies) {
            if (body.node != null) {
                body.showAt(a);
            }
        }
        for (Controller controller : controllers) {
            controller.show(a);
        }
    }

    public PhysicsHit raycast(Vertex origin, Vertex direction, float reach) {
        return raycast(origin, direction, reach, null);
    }

    public PhysicsHit raycast(Vertex origin, Vertex direction, float reach, RigidBody ignore) {
        return raycast(origin, direction, reach, ignore, ~RigidBody.CHARACTER);
    }

    public PhysicsHit raycast(Vertex origin, Vertex direction, float reach, RigidBody ignore, int mask) {
        Vertex d = direction.normalize();
        PhysicsHit hit = new PhysicsHit();
        float best = reach;
        Vertex normal = new Vertex();

        for (RigidBody body : bodies) {
            if (body == ignore || (body.group & mask) == 0 || !rayBox(origin, d, body.box, best)) {
                continue;
            }
            for (Part part : body.parts) {
                float t = Sweep.ray(part, origin, d, best, 0.0f, normal);

                if (t >= 0.0f && t < best) {
                    best = t;
                    hit.hit = true;
                    hit.distance = t;
                    hit.body = body;
                    hit.normal.set(normal);
                }
            }
        }

        if (hit.hit) {
            hit.point.set(origin.add(d.mul(hit.distance)));
        }
        return hit;
    }

    static boolean rayBox(Vertex o, Vertex d, float[] box, float reach) {
        float near = 0.0f;
        float far = reach;
        float[] origin = { o.x, o.y, o.z };
        float[] dir = { d.x, d.y, d.z };

        for (int a = 0; a < 3; a++) {
            if (box[a] == -Float.MAX_VALUE) {
                continue;
            }
            if (Math.abs(dir[a]) < 1e-9f) {
                if (origin[a] < box[a] || origin[a] > box[a + 3]) {
                    return false;
                }
                continue;
            }
            float t1 = (box[a] - origin[a]) / dir[a];
            float t2 = (box[a + 3] - origin[a]) / dir[a];
            near = Math.max(near, Math.min(t1, t2));
            far = Math.min(far, Math.max(t1, t2));

            if (near > far) {
                return false;
            }
        }
        return true;
    }

    void touching(Part probe, Contacts out, List<RigidBody> owners, float margin) {
        for (RigidBody body : bodies) {
            if (body == probe.body || (body.group & probe.body.mask) == 0 || !overlaps(probe.box, body.box, margin)) {
                continue;
            }
            for (Part part : body.parts) {
                int before = out.count;
                Collide.pair(probe, part, out, margin);

                for (int i = before; i < out.count; i++) {
                    owners.add(body);
                }
            }
        }
    }

    public int awake() {
        int count = 0;

        for (RigidBody body : bodies) {
            if (body.dynamic() && !body.sleeping) {
                count++;
            }
        }
        return count;
    }

    public int contacts() {
        int count = 0;

        for (Manifold m : active) {
            count += m.count;
        }
        return count;
    }

    public float time() {
        return lastTime;
    }

    public int steps() {
        return steps;
    }

    public String report() {
        return String.format("%d Koerper, %d wach, %d Kontakte, %d Gelenke, %.2f ms", bodies.size(), awake(), contacts(),
                joints.size(), lastTime);
    }
}
