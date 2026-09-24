package com.example.engine.physics;

import com.example.engine.math.Vertex;
import com.example.engine.terrain.Heightmap;

final class Sweep {
    private Sweep() {
    }

    static float against(PhysicsWorld world, RigidBody mover, Vertex from, Vertex motion, float radius, float[] box) {
        float length = motion.length();
        Vertex d = motion.mul(1.0f / length);
        float best = length;
        Vertex normal = new Vertex();

        for (RigidBody body : world.bodies()) {
            if (body == mover || body.type == RigidBody.Type.DYNAMIC || (body.group & mover.mask) == 0
                    || (mover.group & body.mask) == 0 || !PhysicsWorld.overlaps(box, body.box, 0.0f)) {
                continue;
            }
            for (Part part : body.parts) {
                float t = ray(part, from, d, best, radius, normal);

                if (t >= 0.0f && t < best) {
                    best = t;
                }
            }
        }
        return best / length;
    }

    static float ray(Part part, Vertex o, Vertex d, float reach, float radius, Vertex normal) {
        switch (part.shape.kind) {
            case SPHERE:
                return sphere(part.center, part.shape.radius + radius, o, d, reach, normal);
            case BOX:
                return box(part, o, d, reach, radius, normal);
            case CAPSULE:
                return capsule(part, o, d, reach, radius, normal);
            case MESH:
                return radius <= 0.0f ? part.shape.mesh.raycast(o, d, reach, normal) : triangles(part, o, d, reach, radius, normal);
            default:
                return terrain(part.shape.terrain, o, d, reach, radius, normal);
        }
    }

    static float sphere(Vertex c, float r, Vertex o, Vertex d, float reach, Vertex normal) {
        Vertex m = o.subtract(c);
        float b = m.dot(d);
        float cc = m.dot(m) - r * r;

        if (cc > 0.0f && b > 0.0f) {
            return -1.0f;
        }

        float disc = b * b - cc;

        if (disc < 0.0f) {
            return -1.0f;
        }

        float t = Math.max(-b - (float) Math.sqrt(disc), 0.0f);

        if (t > reach) {
            return -1.0f;
        }
        normal.set(o.add(d.mul(t)).subtract(c).normalize());
        return t;
    }

    private static float box(Part part, Vertex o, Vertex d, float reach, float radius, Vertex normal) {
        Vertex lo = part.toLocal(o);
        Vertex ld = part.toLocal(part.center.add(d));
        float[] origin = { lo.x, lo.y, lo.z };
        float[] dir = { ld.x, ld.y, ld.z };
        float[] half = { part.shape.half.x + radius, part.shape.half.y + radius, part.shape.half.z + radius };
        float near = 0.0f;
        float far = reach;
        int axis = -1;
        float sign = 1.0f;

        for (int a = 0; a < 3; a++) {
            if (Math.abs(dir[a]) < 1e-9f) {
                if (Math.abs(origin[a]) > half[a]) {
                    return -1.0f;
                }
                continue;
            }
            float t1 = (-half[a] - origin[a]) / dir[a];
            float t2 = (half[a] - origin[a]) / dir[a];
            float s = -1.0f;

            if (t1 > t2) {
                float swap = t1;
                t1 = t2;
                t2 = swap;
                s = 1.0f;
            }
            if (t1 > near) {
                near = t1;
                axis = a;
                sign = s;
            }
            far = Math.min(far, t2);

            if (near > far) {
                return -1.0f;
            }
        }

        if (axis < 0) {
            normal.set(d.negate());
        } else {
            normal.set(part.axis(axis).mul(sign));
        }
        return near;
    }

    private static float capsule(Part part, Vertex o, Vertex d, float reach, float radius, Vertex normal) {
        float r = part.shape.radius + radius;
        float best = -1.0f;
        Vertex n = new Vertex();

        for (float sign = -1.0f; sign <= 1.0f; sign += 2.0f) {
            float t = sphere(part.segmentEnd(sign), r, o, d, reach, n);

            if (t >= 0.0f && (best < 0.0f || t < best)) {
                best = t;
                normal.set(n);
            }
        }

        Vertex lo = part.toLocal(o);
        Vertex ld = part.toLocal(part.center.add(d));
        float a = ld.x * ld.x + ld.z * ld.z;

        if (a > 1e-9f) {
            float b = lo.x * ld.x + lo.z * ld.z;
            float c = lo.x * lo.x + lo.z * lo.z - r * r;
            float disc = b * b - a * c;

            if (disc >= 0.0f) {
                float t = Math.max((-b - (float) Math.sqrt(disc)) / a, 0.0f);
                float y = lo.y + ld.y * t;

                if (t <= reach && Math.abs(y) <= part.shape.halfHeight && (best < 0.0f || t < best)) {
                    best = t;
                    Vertex hit = lo.add(ld.mul(t));
                    Vertex side = new Vertex(hit.x, 0, hit.z).normalize();
                    normal.set(part.toWorld(side.x, side.y, side.z).subtract(part.center));
                }
            }
        }
        return best;
    }

    private static float triangles(Part part, Vertex o, Vertex d, float reach, float radius, Vertex normal) {
        float[] box = swept(o, d, reach, radius);
        float[] best = { reach, -1.0f };

        part.shape.mesh.query(box, (t, at) -> triangle(t, at, o, d, radius, best, normal));
        return best[1] > 0.0f ? best[0] : -1.0f;
    }

    private static float terrain(Heightmap map, Vertex o, Vertex d, float reach, float radius, Vertex normal) {
        if (radius <= 0.0f) {
            float t = map.raycast(o, d, reach);

            if (t >= 0.0f) {
                Vertex p = o.add(d.mul(t));
                normal.set(map.normal(p.x, p.z));
            }
            return t;
        }

        float[] box = swept(o, d, reach, radius);
        int i0 = (int) Math.floor((box[0] - map.originX) / map.spacing);
        int i1 = (int) Math.floor((box[3] - map.originX) / map.spacing);
        int j0 = (int) Math.floor((box[2] - map.originZ) / map.spacing);
        int j1 = (int) Math.floor((box[5] - map.originZ) / map.spacing);

        if ((long) (i1 - i0 + 1) * (j1 - j0 + 1) > 4096) {
            return terrain(map, o.subtract(new Vertex(0, radius, 0)), d, reach, 0.0f, normal);
        }

        float[] t = new float[18];
        float[] best = { reach, -1.0f };

        for (int i = i0; i <= i1; i++) {
            for (int j = j0; j <= j1; j++) {
                if (Collide.cell(map, i, j, t, box[1], box[4])) {
                    triangle(t, 0, o, d, radius, best, normal);
                    triangle(t, 9, o, d, radius, best, normal);
                }
            }
        }
        return best[1] > 0.0f ? best[0] : -1.0f;
    }

    private static float[] swept(Vertex o, Vertex d, float reach, float radius) {
        Vertex e = o.add(d.mul(reach));
        return new float[] {
            Math.min(o.x, e.x) - radius, Math.min(o.y, e.y) - radius, Math.min(o.z, e.z) - radius,
            Math.max(o.x, e.x) + radius, Math.max(o.y, e.y) + radius, Math.max(o.z, e.z) + radius
        };
    }

    private static void triangle(float[] t, int at, Vertex o, Vertex d, float radius, float[] best, Vertex normal) {
        Vertex n = Collide.triangleNormal(t, at);
        float start = (o.x - t[at]) * n.x + (o.y - t[at + 1]) * n.y + (o.z - t[at + 2]) * n.z;
        float along = d.dot(n);

        if (start < 0.0f || along >= 0.0f) {
            return;
        }

        float hit = (radius - start) / along;

        if (hit < 0.0f) {
            hit = 0.0f;
        }
        if (hit < best[0]) {
            Vertex centre = o.add(d.mul(hit));
            Vertex touch = centre.subtract(n.mul(radius));

            if (Collide.insideTriangle(touch, t, at, n)) {
                if (start < radius && Collide.closestOnTriangle(o, t, at).distance(o) > radius) {
                    return;
                }
                best[0] = hit;
                best[1] = 1.0f;
                normal.set(n);
                return;
            }
        }

        float direct = Collide.rayTriangle(o, d, t, at, best[0]);

        if (direct >= 0.0f && direct < best[0]) {
            best[0] = direct;
            best[1] = 1.0f;
            normal.set(n);
        }
    }
}
