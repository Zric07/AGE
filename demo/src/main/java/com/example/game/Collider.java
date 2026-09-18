package com.example.game;

import com.example.math.Vertex;

public class Collider {
    public enum Shape { BOX, SPHERE }

    public Shape shape;
    public Vertex center;
    public Vertex halfSize;
    public float radius;
    public String name = "";
    public boolean solid = true;
    public boolean trigger;

    private Collider(Shape shape, Vertex center) {
        this.shape = shape;
        this.center = center;
        this.halfSize = new Vertex(0, 0, 0);
    }

    public static Collider box(Vertex center, Vertex halfSize) {
        Collider collider = new Collider(Shape.BOX, center);
        collider.halfSize = halfSize;
        return collider;
    }

    public static Collider sphere(Vertex center, float radius) {
        Collider collider = new Collider(Shape.SPHERE, center);
        collider.radius = radius;
        return collider;
    }

    public static Collider zone(Vertex center, Vertex halfSize) {
        Collider collider = box(center, halfSize);
        collider.solid = false;
        collider.trigger = true;
        return collider;
    }

    public Vertex closestPoint(Vertex point) {
        if (shape == Shape.SPHERE) {
            Vertex toPoint = point.subtract(center);
            float length = toPoint.length();

            if (length <= radius || length == 0.0f) {
                return point;
            }
            return center.add(toPoint.mul(radius / length));
        }

        return new Vertex(
                clamp(point.x, center.x - halfSize.x, center.x + halfSize.x),
                clamp(point.y, center.y - halfSize.y, center.y + halfSize.y),
                clamp(point.z, center.z - halfSize.z, center.z + halfSize.z));
    }

    public Vertex resolve(Vertex sphereCenter, float sphereRadius) {
        Vertex closest = closestPoint(sphereCenter);
        Vertex away = sphereCenter.subtract(closest);
        float distance = away.length();

        if (shape == Shape.SPHERE) {
            float reach = radius + sphereRadius;
            Vertex toCentre = sphereCenter.subtract(center);
            float length = toCentre.length();

            if (length >= reach) {
                return new Vertex(0, 0, 0);
            }
            if (length < 1e-5f) {
                return new Vertex(0, reach, 0);
            }
            return toCentre.mul((reach - length) / length);
        }

        if (distance >= sphereRadius) {
            return new Vertex(0, 0, 0);
        }

        if (distance < 1e-5f) {
            return shortestWayOut(sphereCenter, sphereRadius);
        }

        return away.mul((sphereRadius - distance) / distance);
    }

    private Vertex shortestWayOut(Vertex point, float sphereRadius) {
        float[] gaps = {
            point.x - (center.x - halfSize.x), (center.x + halfSize.x) - point.x,
            point.y - (center.y - halfSize.y), (center.y + halfSize.y) - point.y,
            point.z - (center.z - halfSize.z), (center.z + halfSize.z) - point.z
        };

        int best = 0;
        for (int i = 1; i < gaps.length; i++) {
            if (gaps[i] < gaps[best]) {
                best = i;
            }
        }

        float push = gaps[best] + sphereRadius;

        switch (best) {
            case 0: return new Vertex(-push, 0, 0);
            case 1: return new Vertex(push, 0, 0);
            case 2: return new Vertex(0, -push, 0);
            case 3: return new Vertex(0, push, 0);
            case 4: return new Vertex(0, 0, -push);
            default: return new Vertex(0, 0, push);
        }
    }

    public boolean contains(Vertex point, float sphereRadius) {
        return point.subtract(closestPoint(point)).length() < sphereRadius;
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }
}
