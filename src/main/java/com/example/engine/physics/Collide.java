package com.example.engine.physics;

import com.example.engine.math.Vertex;
import com.example.engine.terrain.Heightmap;

final class Collide {
    static final float MARGIN = 0.02f;
    private static final int MOST_CELLS = 4096;

    private Collide() {
    }

    static void pair(Part a, Part b, Contacts out, float margin) {
        if (a.shape.kind.ordinal() > b.shape.kind.ordinal()) {
            boolean flip = out.flip;
            out.flip = !flip;
            ordered(b, a, out, margin);
            out.flip = flip;
            return;
        }
        ordered(a, b, out, margin);
    }

    private static void ordered(Part a, Part b, Contacts out, float margin) {
        Shape.Kind ka = a.shape.kind;
        Shape.Kind kb = b.shape.kind;

        if (kb == Shape.Kind.MESH) {
            b.shape.mesh.query(grown(a.box, margin), (t, at) -> triangle(a, t, at, out, margin));
            return;
        }
        if (kb == Shape.Kind.TERRAIN) {
            terrain(a, b.shape.terrain, out, margin);
            return;
        }

        switch (ka) {
            case SPHERE:
                if (kb == Shape.Kind.SPHERE) {
                    spheres(a.center, a.shape.radius, b.center, b.shape.radius, out, margin);
                } else if (kb == Shape.Kind.BOX) {
                    sphereBox(a.center, a.shape.radius, b, out, margin, 1.0f);
                } else {
                    Vertex q = closestOnSegment(b.segmentEnd(-1), b.segmentEnd(1), a.center);
                    spheres(a.center, a.shape.radius, q, b.shape.radius, out, margin);
                }
                break;
            case BOX:
                if (kb == Shape.Kind.BOX) {
                    BoxBox.collide(a, b, out, margin);
                } else {
                    boolean flip = out.flip;
                    out.flip = !flip;
                    capsuleBox(b, a, out, margin);
                    out.flip = flip;
                }
                break;
            case CAPSULE:
                capsules(a, b, out, margin);
                break;
            default:
                break;
        }
    }

    static float[] grown(float[] box, float margin) {
        return new float[] { box[0] - margin, box[1] - margin, box[2] - margin, box[3] + margin, box[4] + margin,
                box[5] + margin };
    }

    static void spheres(Vertex ca, float ra, Vertex cb, float rb, Contacts out, float margin) {
        Vertex d = cb.subtract(ca);
        float length = d.length();
        float depth = ra + rb - length;

        if (depth < -margin) {
            return;
        }

        Vertex n = length > 1e-6f ? d.mul(1.0f / length) : new Vertex(0, 1, 0);
        Vertex onA = ca.add(n.mul(ra));
        Vertex onB = cb.subtract(n.mul(rb));
        out.add(onA.add(onB).mul(0.5f), n, depth);
    }

    static void sphereBox(Vertex c, float r, Part box, Contacts out, float margin, float unused) {
        Vertex local = box.toLocal(c);
        Vertex h = box.shape.half;
        Vertex q = new Vertex(clamp(local.x, -h.x, h.x), clamp(local.y, -h.y, h.y), clamp(local.z, -h.z, h.z));
        Vertex d = local.subtract(q);
        float length = d.length();

        if (length > 1e-6f) {
            float depth = r - length;

            if (depth < -margin) {
                return;
            }

            Vertex surface = box.toWorld(q.x, q.y, q.z);
            Vertex n = surface.subtract(c).normalize();
            out.add(c.add(n.mul(r)).add(surface).mul(0.5f), n, depth);
            return;
        }

        float[] gaps = { h.x - local.x, h.x + local.x, h.y - local.y, h.y + local.y, h.z - local.z, h.z + local.z };
        int best = 0;

        for (int i = 1; i < 6; i++) {
            if (gaps[i] < gaps[best]) {
                best = i;
            }
        }

        Vertex axis = box.axis(best / 2);
        Vertex outward = (best % 2 == 0) ? axis : axis.negate();
        out.add(c, outward.negate(), gaps[best] + r);
    }

    private static void capsuleBox(Part capsule, Part box, Contacts out, float margin) {
        Vertex p0 = capsule.segmentEnd(-1);
        Vertex p1 = capsule.segmentEnd(1);
        Vertex p = closestOnSegment(p0, p1, box.center);

        for (int i = 0; i < 2; i++) {
            Vertex local = box.toLocal(p);
            Vertex h = box.shape.half;
            Vertex q = box.toWorld(clamp(local.x, -h.x, h.x), clamp(local.y, -h.y, h.y), clamp(local.z, -h.z, h.z));
            p = closestOnSegment(p0, p1, q);
        }

        int start = out.count;
        sphereBox(p0, capsule.shape.radius, box, out, margin, 1.0f);
        sphereBox(p1, capsule.shape.radius, box, out, margin, 1.0f);

        if (p.distance(p0) > 0.05f && p.distance(p1) > 0.05f) {
            sphereBox(p, capsule.shape.radius, box, out, margin, 1.0f);
        }
        dedupe(out, start);
    }

    private static void capsules(Part a, Part b, Contacts out, float margin) {
        Vertex a0 = a.segmentEnd(-1);
        Vertex a1 = a.segmentEnd(1);
        Vertex b0 = b.segmentEnd(-1);
        Vertex b1 = b.segmentEnd(1);
        Vertex[] closest = closestSegments(a0, a1, b0, b1);
        spheres(closest[0], a.shape.radius, closest[1], b.shape.radius, out, margin);

        Vertex da = a1.subtract(a0);
        Vertex db = b1.subtract(b0);

        if (da.length() > 1e-4f && db.length() > 1e-4f && da.normalize().cross(db.normalize()).length() < 0.05f) {
            int start = out.count;
            spheres(a0, a.shape.radius, closestOnSegment(b0, b1, a0), b.shape.radius, out, margin);
            spheres(a1, a.shape.radius, closestOnSegment(b0, b1, a1), b.shape.radius, out, margin);
            dedupe(out, start - 1);
        }
    }

    private static void dedupe(Contacts out, int start) {
        start = Math.max(start, 0);

        for (int i = start; i < out.count; i++) {
            for (int j = i + 1; j < out.count; j++) {
                if (out.point(i).distance(out.point(j)) < 0.02f) {
                    System.arraycopy(out.data, (out.count - 1) * 7, out.data, j * 7, 7);
                    out.count--;
                    j--;
                }
            }
        }
    }

    static void triangle(Part a, float[] t, int at, Contacts out, float margin) {
        Vertex normal = triangleNormal(t, at);

        if (normal.lengthSquared() < 0.5f) {
            return;
        }

        switch (a.shape.kind) {
            case SPHERE:
                sphereTriangle(a.center, a.shape.radius, t, at, normal, out, margin);
                break;
            case CAPSULE:
                capsuleTriangle(a, t, at, normal, out, margin);
                break;
            case BOX:
                boxTriangle(a, t, at, normal, out, margin);
                break;
            default:
                break;
        }
    }

    static void sphereTriangle(Vertex c, float r, float[] t, int at, Vertex normal, Contacts out, float margin) {
        float side = (c.x - t[at]) * normal.x + (c.y - t[at + 1]) * normal.y + (c.z - t[at + 2]) * normal.z;

        if (side < 0.0f || side > r + margin) {
            return;
        }

        Vertex q = closestOnTriangle(c, t, at);
        Vertex d = q.subtract(c);
        float length = d.length();
        float depth = r - length;

        if (depth < -margin) {
            return;
        }

        Vertex n = length > 1e-6f ? d.mul(1.0f / length) : normal.negate();

        if (n.dot(normal) > -0.2f) {
            return;
        }
        out.add(c.add(n.mul(r)).add(q).mul(0.5f), n, depth);
    }

    private static void capsuleTriangle(Part a, float[] t, int at, Vertex normal, Contacts out, float margin) {
        Vertex p0 = a.segmentEnd(-1);
        Vertex p1 = a.segmentEnd(1);
        Vertex p = p0.add(p1).mul(0.5f);

        for (int i = 0; i < 2; i++) {
            p = closestOnSegment(p0, p1, closestOnTriangle(p, t, at));
        }

        int start = out.count;
        float r = a.shape.radius;
        sphereTriangle(p0, r, t, at, normal, out, margin);
        sphereTriangle(p1, r, t, at, normal, out, margin);

        if (p.distance(p0) > 0.05f && p.distance(p1) > 0.05f) {
            sphereTriangle(p, r, t, at, normal, out, margin);
        }
        dedupe(out, start);
    }

    private static void boxTriangle(Part box, float[] t, int at, Vertex normal, Contacts out, float margin) {
        Vertex v0 = new Vertex(t[at], t[at + 1], t[at + 2]);
        float plane = normal.dot(v0);
        float centre = normal.dot(box.center) - plane;
        Vertex h = box.shape.half;
        float extent = Math.abs(normal.dot(box.axis(0))) * h.x + Math.abs(normal.dot(box.axis(1))) * h.y
                + Math.abs(normal.dot(box.axis(2))) * h.z;

        if (centre < -0.25f * extent || centre - extent > margin) {
            return;
        }

        Vertex n = normal.negate();

        for (int i = 0; i < 8; i++) {
            Vertex c = box.toWorld((i & 1) == 0 ? -h.x : h.x, (i & 2) == 0 ? -h.y : h.y, (i & 4) == 0 ? -h.z : h.z);
            float s = normal.dot(c) - plane;

            if (s < margin && s > -2.0f * extent && insideTriangle(c, t, at, normal)) {
                out.add(c.subtract(normal.mul(s * 0.5f)), n, -s);
            }
        }

        for (int k = 0; k < 3; k++) {
            Vertex v = new Vertex(t[at + k * 3], t[at + k * 3 + 1], t[at + k * 3 + 2]);
            Vertex local = box.toLocal(v);

            if (Math.abs(local.x) < h.x && Math.abs(local.y) < h.y && Math.abs(local.z) < h.z) {
                float depth = normal.dot(v) - (normal.dot(box.center) - extent);
                out.add(v, n, depth);
            }
        }
    }

    private static void terrain(Part a, Heightmap map, Contacts out, float margin) {
        float[] box = grown(a.box, margin);
        int i0 = (int) Math.floor((box[0] - map.originX) / map.spacing);
        int i1 = (int) Math.floor((box[3] - map.originX) / map.spacing);
        int j0 = (int) Math.floor((box[2] - map.originZ) / map.spacing);
        int j1 = (int) Math.floor((box[5] - map.originZ) / map.spacing);

        if ((long) (i1 - i0 + 1) * (j1 - j0 + 1) > MOST_CELLS) {
            return;
        }

        float[] t = new float[18];

        for (int i = i0; i <= i1; i++) {
            for (int j = j0; j <= j1; j++) {
                if (cell(map, i, j, t, box[1], box[4])) {
                    triangle(a, t, 0, out, margin);
                    triangle(a, t, 9, out, margin);
                }
            }
        }
    }

    static boolean cell(Heightmap map, int i, int j, float[] t, float low, float high) {
        float x0 = map.originX + i * map.spacing;
        float z0 = map.originZ + j * map.spacing;
        float x1 = x0 + map.spacing;
        float z1 = z0 + map.spacing;
        float h00 = map.sample(i, j);
        float h10 = map.sample(i + 1, j);
        float h01 = map.sample(i, j + 1);
        float h11 = map.sample(i + 1, j + 1);

        if (Math.max(Math.max(h00, h10), Math.max(h01, h11)) < low || Math.min(Math.min(h00, h10), Math.min(h01, h11)) > high) {
            return false;
        }

        set(t, 0, x0, h00, z0);
        set(t, 3, x0, h01, z1);
        set(t, 6, x1, h10, z0);
        set(t, 9, x1, h10, z0);
        set(t, 12, x0, h01, z1);
        set(t, 15, x1, h11, z1);
        return true;
    }

    private static void set(float[] t, int at, float x, float y, float z) {
        t[at] = x;
        t[at + 1] = y;
        t[at + 2] = z;
    }

    static Vertex triangleNormal(float[] t, int at) {
        float ux = t[at + 3] - t[at], uy = t[at + 4] - t[at + 1], uz = t[at + 5] - t[at + 2];
        float vx = t[at + 6] - t[at], vy = t[at + 7] - t[at + 1], vz = t[at + 8] - t[at + 2];
        return new Vertex(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx).normalize();
    }

    static boolean insideTriangle(Vertex p, float[] t, int at, Vertex normal) {
        for (int k = 0; k < 3; k++) {
            int a = at + k * 3;
            int b = at + ((k + 1) % 3) * 3;
            float ex = t[b] - t[a], ey = t[b + 1] - t[a + 1], ez = t[b + 2] - t[a + 2];
            float px = p.x - t[a], py = p.y - t[a + 1], pz = p.z - t[a + 2];
            float cx = ey * pz - ez * py, cy = ez * px - ex * pz, cz = ex * py - ey * px;

            if (cx * normal.x + cy * normal.y + cz * normal.z < 0.0f) {
                return false;
            }
        }
        return true;
    }

    static Vertex closestOnTriangle(Vertex p, float[] t, int at) {
        Vertex a = new Vertex(t[at], t[at + 1], t[at + 2]);
        Vertex b = new Vertex(t[at + 3], t[at + 4], t[at + 5]);
        Vertex c = new Vertex(t[at + 6], t[at + 7], t[at + 8]);
        Vertex ab = b.subtract(a);
        Vertex ac = c.subtract(a);
        Vertex ap = p.subtract(a);
        float d1 = ab.dot(ap);
        float d2 = ac.dot(ap);

        if (d1 <= 0 && d2 <= 0) {
            return a;
        }

        Vertex bp = p.subtract(b);
        float d3 = ab.dot(bp);
        float d4 = ac.dot(bp);

        if (d3 >= 0 && d4 <= d3) {
            return b;
        }

        float vc = d1 * d4 - d3 * d2;

        if (vc <= 0 && d1 >= 0 && d3 <= 0) {
            return a.add(ab.mul(d1 / (d1 - d3)));
        }

        Vertex cp = p.subtract(c);
        float d5 = ab.dot(cp);
        float d6 = ac.dot(cp);

        if (d6 >= 0 && d5 <= d6) {
            return c;
        }

        float vb = d5 * d2 - d1 * d6;

        if (vb <= 0 && d2 >= 0 && d6 <= 0) {
            return a.add(ac.mul(d2 / (d2 - d6)));
        }

        float va = d3 * d6 - d5 * d4;

        if (va <= 0 && (d4 - d3) >= 0 && (d5 - d6) >= 0) {
            return b.add(c.subtract(b).mul((d4 - d3) / ((d4 - d3) + (d5 - d6))));
        }

        float denominator = 1.0f / (va + vb + vc);
        return a.add(ab.mul(vb * denominator)).add(ac.mul(vc * denominator));
    }

    static Vertex closestOnSegment(Vertex a, Vertex b, Vertex p) {
        Vertex ab = b.subtract(a);
        float length = ab.lengthSquared();

        if (length < 1e-10f) {
            return a;
        }
        float t = clamp(p.subtract(a).dot(ab) / length, 0.0f, 1.0f);
        return a.add(ab.mul(t));
    }

    static Vertex[] closestSegments(Vertex p1, Vertex q1, Vertex p2, Vertex q2) {
        Vertex d1 = q1.subtract(p1);
        Vertex d2 = q2.subtract(p2);
        Vertex r = p1.subtract(p2);
        float a = d1.dot(d1);
        float e = d2.dot(d2);
        float f = d2.dot(r);
        float s;
        float t;

        if (a <= 1e-10f && e <= 1e-10f) {
            return new Vertex[] { p1, p2 };
        }
        if (a <= 1e-10f) {
            s = 0.0f;
            t = clamp(f / e, 0.0f, 1.0f);
        } else {
            float c = d1.dot(r);

            if (e <= 1e-10f) {
                t = 0.0f;
                s = clamp(-c / a, 0.0f, 1.0f);
            } else {
                float b = d1.dot(d2);
                float denominator = a * e - b * b;
                s = denominator > 1e-10f ? clamp((b * f - c * e) / denominator, 0.0f, 1.0f) : 0.0f;
                t = (b * s + f) / e;

                if (t < 0.0f) {
                    t = 0.0f;
                    s = clamp(-c / a, 0.0f, 1.0f);
                } else if (t > 1.0f) {
                    t = 1.0f;
                    s = clamp((b - c) / a, 0.0f, 1.0f);
                }
            }
        }
        return new Vertex[] { p1.add(d1.mul(s)), p2.add(d2.mul(t)) };
    }

    static float rayTriangle(Vertex o, Vertex d, float[] t, int at, float reach) {
        float e1x = t[at + 3] - t[at], e1y = t[at + 4] - t[at + 1], e1z = t[at + 5] - t[at + 2];
        float e2x = t[at + 6] - t[at], e2y = t[at + 7] - t[at + 1], e2z = t[at + 8] - t[at + 2];
        float px = d.y * e2z - d.z * e2y, py = d.z * e2x - d.x * e2z, pz = d.x * e2y - d.y * e2x;
        float det = e1x * px + e1y * py + e1z * pz;

        if (Math.abs(det) < 1e-9f) {
            return -1.0f;
        }

        float inv = 1.0f / det;
        float sx = o.x - t[at], sy = o.y - t[at + 1], sz = o.z - t[at + 2];
        float u = (sx * px + sy * py + sz * pz) * inv;

        if (u < 0.0f || u > 1.0f) {
            return -1.0f;
        }

        float qx = sy * e1z - sz * e1y, qy = sz * e1x - sx * e1z, qz = sx * e1y - sy * e1x;
        float v = (d.x * qx + d.y * qy + d.z * qz) * inv;

        if (v < 0.0f || u + v > 1.0f) {
            return -1.0f;
        }

        float distance = (e2x * qx + e2y * qy + e2z * qz) * inv;
        return distance >= 0.0f && distance <= reach ? distance : -1.0f;
    }

    static float clamp(float v, float low, float high) {
        return v < low ? low : (v > high ? high : v);
    }
}
