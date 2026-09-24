package com.example.engine.physics;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;

final class BoxBox {
    private BoxBox() {
    }

    static void collide(Part a, Part b, Contacts out, float margin) {
        Vertex[] axesA = { a.axis(0), a.axis(1), a.axis(2) };
        Vertex[] axesB = { b.axis(0), b.axis(1), b.axis(2) };
        float[] ea = { a.shape.half.x, a.shape.half.y, a.shape.half.z };
        float[] eb = { b.shape.half.x, b.shape.half.y, b.shape.half.z };
        Vertex d = b.center.subtract(a.center);

        float bestFace = -Float.MAX_VALUE;
        int faceAxis = -1;

        for (int i = 0; i < 6; i++) {
            Vertex axis = i < 3 ? axesA[i] : axesB[i - 3];
            float s = Math.abs(d.dot(axis)) - project(axesA, ea, axis) - project(axesB, eb, axis);

            if (s > margin) {
                return;
            }
            if (s > bestFace) {
                bestFace = s;
                faceAxis = i;
            }
        }

        float bestEdge = -Float.MAX_VALUE;
        int edgeA = -1;
        int edgeB = -1;
        Vertex edgeAxis = null;

        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                Vertex axis = axesA[i].cross(axesB[j]);
                float length = axis.length();

                if (length < 1e-3f) {
                    continue;
                }
                axis = axis.mul(1.0f / length);
                float s = Math.abs(d.dot(axis)) - project(axesA, ea, axis) - project(axesB, eb, axis);

                if (s > margin) {
                    return;
                }
                if (s > bestEdge) {
                    bestEdge = s;
                    edgeA = i;
                    edgeB = j;
                    edgeAxis = axis;
                }
            }
        }

        if (edgeAxis != null && bestEdge > 0.95f * bestFace + 0.01f) {
            edge(a, b, axesA, axesB, ea, eb, edgeA, edgeB, d.dot(edgeAxis) < 0 ? edgeAxis.negate() : edgeAxis,
                    bestEdge, out);
            return;
        }

        if (faceAxis < 3) {
            face(a, b, axesA[faceAxis], ea, faceAxis, axesA, axesB, eb, false, out, margin);
        } else {
            face(b, a, axesB[faceAxis - 3], eb, faceAxis - 3, axesB, axesA, ea, true, out, margin);
        }
    }

    private static float project(Vertex[] axes, float[] e, Vertex axis) {
        return Math.abs(axes[0].dot(axis)) * e[0] + Math.abs(axes[1].dot(axis)) * e[1] + Math.abs(axes[2].dot(axis)) * e[2];
    }

    private static void face(Part reference, Part incident, Vertex axis, float[] er, int index, Vertex[] axesR,
                             Vertex[] axesI, float[] ei, boolean swapped, Contacts out, float margin) {
        Vertex n = incident.center.subtract(reference.center).dot(axis) < 0 ? axis.negate() : axis;

        int k = 0;
        float most = -1.0f;

        for (int j = 0; j < 3; j++) {
            float along = Math.abs(axesI[j].dot(n));

            if (along > most) {
                most = along;
                k = j;
            }
        }

        Vertex f = axesI[k].dot(n) > 0 ? axesI[k].negate() : axesI[k];
        Vertex faceCentre = incident.center.add(f.mul(ei[k]));
        int k1 = (k + 1) % 3;
        int k2 = (k + 2) % 3;
        Vertex s1 = axesI[k1].mul(ei[k1]);
        Vertex s2 = axesI[k2].mul(ei[k2]);

        List<Vertex> polygon = new ArrayList<>(8);
        polygon.add(faceCentre.add(s1).add(s2));
        polygon.add(faceCentre.subtract(s1).add(s2));
        polygon.add(faceCentre.subtract(s1).subtract(s2));
        polygon.add(faceCentre.add(s1).subtract(s2));

        int u = (index + 1) % 3;
        int v = (index + 2) % 3;
        polygon = clip(polygon, axesR[u], reference.center.dot(axesR[u]) + er[u]);
        polygon = clip(polygon, axesR[u].negate(), -reference.center.dot(axesR[u]) + er[u]);
        polygon = clip(polygon, axesR[v], reference.center.dot(axesR[v]) + er[v]);
        polygon = clip(polygon, axesR[v].negate(), -reference.center.dot(axesR[v]) + er[v]);

        float plane = reference.center.dot(n) + er[index];
        Vertex normal = swapped ? n.negate() : n;

        for (Vertex p : polygon) {
            float s = p.dot(n) - plane;

            if (s <= margin) {
                out.add(p.subtract(n.mul(s * 0.5f)), normal, -s);
            }
        }
    }

    private static List<Vertex> clip(List<Vertex> polygon, Vertex normal, float limit) {
        List<Vertex> result = new ArrayList<>(polygon.size() + 2);

        for (int i = 0; i < polygon.size(); i++) {
            Vertex p = polygon.get(i);
            Vertex q = polygon.get((i + 1) % polygon.size());
            float dp = p.dot(normal) - limit;
            float dq = q.dot(normal) - limit;

            if (dp <= 0) {
                result.add(p);
            }
            if ((dp <= 0) != (dq <= 0)) {
                float t = dp / (dp - dq);
                result.add(p.add(q.subtract(p).mul(t)));
            }
        }
        return result;
    }

    private static void edge(Part a, Part b, Vertex[] axesA, Vertex[] axesB, float[] ea, float[] eb, int i, int j,
                             Vertex n, float separation, Contacts out) {
        Vertex pa = a.center;
        Vertex pb = b.center;

        for (int k = 0; k < 3; k++) {
            if (k != i) {
                pa = pa.add(axesA[k].mul(axesA[k].dot(n) > 0 ? ea[k] : -ea[k]));
            }
            if (k != j) {
                pb = pb.add(axesB[k].mul(axesB[k].dot(n) < 0 ? eb[k] : -eb[k]));
            }
        }

        Vertex[] closest = Collide.closestSegments(pa.subtract(axesA[i].mul(ea[i])), pa.add(axesA[i].mul(ea[i])),
                pb.subtract(axesB[j].mul(eb[j])), pb.add(axesB[j].mul(eb[j])));
        out.add(closest[0].add(closest[1]).mul(0.5f), n, -separation);
    }
}
