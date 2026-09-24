package com.example.engine.world;

import com.example.engine.math.Vertex;
import com.example.engine.netcode.Solids;
import com.example.engine.terrain.Terrain;

public final class WorldSolids implements Solids {
    public float stepClear = 0.36f;

    private final World world;

    public WorldSolids(World world) {
        this.world = world;
    }

    @Override
    public float floor(float x, float y, float z, float reach) {
        float top = y + reach;
        float best = Float.NaN;
        Terrain terrain = world.scene == null ? null : world.scene.terrain;

        if (terrain != null && (terrain.endless || terrain.map.inside(x, z))) {
            float h = terrain.height(x, z);

            if (h <= top) {
                best = h;
            }
        }

        for (Collider collider : world.colliders()) {
            if (!collider.solid || collider.trigger) {
                continue;
            }

            float surface = Float.NaN;
            Vertex c = collider.center;

            if (collider.shape == Collider.Shape.BOX) {
                if (Math.abs(x - c.x) <= collider.halfSize.x && Math.abs(z - c.z) <= collider.halfSize.z) {
                    surface = c.y + collider.halfSize.y;
                }
            } else {
                float dx = x - c.x;
                float dz = z - c.z;
                float squared = dx * dx + dz * dz;

                if (squared <= collider.radius * collider.radius) {
                    surface = c.y + (float) Math.sqrt(collider.radius * collider.radius - squared);
                }
            }

            if (!Float.isNaN(surface) && surface <= top && (Float.isNaN(best) || surface > best)) {
                best = surface;
            }
        }
        return best;
    }

    @Override
    public void push(float[] position, float radius, float height) {
        float low = position[1] + stepClear + radius;
        float high = position[1] + Math.max(height - radius, stepClear + radius);

        for (int pass = 0; pass < 2; pass++) {
            for (Collider collider : world.colliders()) {
                if (!collider.solid || collider.trigger) {
                    continue;
                }

                for (int k = 0; k < 2; k++) {
                    Vertex centre = new Vertex(position[0], k == 0 ? low : high, position[2]);
                    Vertex out = collider.resolve(centre, radius);

                    position[0] += out.x;
                    position[2] += out.z;
                }
            }
        }
    }

    @Override
    public float ray(float ox, float oy, float oz, float dx, float dy, float dz, float range) {
        Hit hit = world.raycast(new Vertex(ox, oy, oz), new Vertex(dx, dy, dz), range);
        return hit.hit ? hit.distance : -1.0f;
    }
}
