package com.example.engine.world;

import com.example.engine.math.Vertex;

public class Ray {
    public static float against(Collider collider, Vertex origin, Vertex direction, float maxDistance) {
        float distance = collider.shape == Collider.Shape.SPHERE
                ? againstSphere(collider, origin, direction)
                : againstBox(collider, origin, direction);

        return (distance >= 0.0f && distance <= maxDistance) ? distance : -1.0f;
    }

    private static float againstSphere(Collider collider, Vertex origin, Vertex direction) {
        Vertex toCentre = origin.subtract(collider.center);

        float b = 2.0f * toCentre.dot(direction);
        float c = toCentre.dot(toCentre) - collider.radius * collider.radius;
        float discriminant = b * b - 4.0f * c;

        if (discriminant < 0.0f) {
            return -1.0f;
        }

        float root = (float) Math.sqrt(discriminant);
        float near = (-b - root) * 0.5f;
        float far = (-b + root) * 0.5f;

        if (near >= 0.0f) {
            return near;
        }
        return far >= 0.0f ? far : -1.0f;
    }

    private static float againstBox(Collider collider, Vertex origin, Vertex direction) {
        float near = -Float.MAX_VALUE;
        float far = Float.MAX_VALUE;

        for (int axis = 0; axis < 3; axis++) {
            float start = component(origin, axis);
            float step = component(direction, axis);
            float min = component(collider.center, axis) - component(collider.halfSize, axis);
            float max = component(collider.center, axis) + component(collider.halfSize, axis);

            if (Math.abs(step) < 1e-8f) {
                if (start < min || start > max) {
                    return -1.0f;
                }
                continue;
            }

            float first = (min - start) / step;
            float second = (max - start) / step;

            if (first > second) {
                float swap = first;
                first = second;
                second = swap;
            }

            near = Math.max(near, first);
            far = Math.min(far, second);

            if (near > far) {
                return -1.0f;
            }
        }

        if (far < 0.0f) {
            return -1.0f;
        }
        return near >= 0.0f ? near : far;
    }

    private static float component(Vertex v, int axis) {
        return axis == 0 ? v.x : (axis == 1 ? v.y : v.z);
    }
}
