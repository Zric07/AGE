package com.example.engine.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToIntFunction;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Decal;
import com.example.engine.scene.Light;

public final class LightGrid {
    public static final int X = 16;
    public static final int Y = 9;
    public static final int Z = 24;
    public static final int CLUSTERS = X * Y * Z;
    public static final int MAX_LIGHTS = 256;
    public static final int PER_CLUSTER = 32;
    public static final int LIGHT_TEXELS = 4;
    public static final int SHADOW_TEXELS = 5;
    public static final int MAX_DECALS = 128;
    public static final int DECALS_PER_CLUSTER = 16;
    public static final int DECAL_TEXELS = 5;

    final List<Light> lights = new ArrayList<>();
    final List<Decal> decals = new ArrayList<>();
    private final List<Light> sorted = new ArrayList<>();
    private final List<Decal> sortedDecals = new ArrayList<>();
    final float[] lightData = new float[(MAX_LIGHTS * LIGHT_TEXELS + ShadowAtlas.ENTRIES * SHADOW_TEXELS
            + MAX_DECALS * DECAL_TEXELS) * 4];
    final int[] clusterData = new int[CLUSTERS * 4 + CLUSTERS * (PER_CLUSTER + DECALS_PER_CLUSTER)];

    private final int[] counts = new int[CLUSTERS];
    private final int[] lists = new int[CLUSTERS * PER_CLUSTER];
    private final int[] decalCounts = new int[CLUSTERS];
    private final int[] decalLists = new int[CLUSTERS * DECALS_PER_CLUSTER];
    private int used;

    public int lightCount() {
        return lights.size();
    }

    public int shadowBase() {
        return lights.size() * LIGHT_TEXELS;
    }

    public int clusterTexels() {
        return used;
    }

    public int decalBase() {
        return shadowBase() + ShadowAtlas.ENTRIES * SHADOW_TEXELS;
    }

    public int decalCount() {
        return decals.size();
    }

    public int lightTexels() {
        return decalBase() + decals.size() * DECAL_TEXELS;
    }

    public int count(int cluster) {
        return clusterData[cluster * 4 + 1];
    }

    public int light(int cluster, int i) {
        return clusterData[clusterData[cluster * 4] + i];
    }

    public int decalCount(int cluster) {
        return clusterData[cluster * 4 + 3];
    }

    public int decal(int cluster, int i) {
        return clusterData[clusterData[cluster * 4 + 2] + i];
    }

    public static int slice(float depth, float near, float far) {
        if (depth <= near) {
            return 0;
        }
        int slice = (int) Math.floor(Math.log(depth / near) * Z / Math.log(far / near));
        return Math.min(Math.max(slice, 0), Z - 1);
    }

    public void build(List<Light> all, Vertex eye, Frustum frustum, Matrix view, Matrix projection,
                      float near, float far, ShadowAtlas atlas, boolean everywhere) {
        build(all, List.of(), null, eye, frustum, view, projection, near, far, atlas, everywhere);
    }

    public void build(List<Light> all, List<Decal> allDecals, ToIntFunction<String> layers, Vertex eye,
                      Frustum frustum, Matrix view, Matrix projection, float near, float far,
                      ShadowAtlas atlas, boolean everywhere) {
        lights.clear();
        sorted.clear();
        sorted.addAll(all);
        sorted.sort((a, b) -> Float.compare(a.position.subtract(eye).length() - a.range,
                b.position.subtract(eye).length() - b.range));

        for (Light light : sorted) {
            if (light.enabled && light.intensity > 0.0f && light.range > 0.0f
                    && (frustum == null || frustum.contains(center(light), radius(light)))) {
                lights.add(light);

                if (lights.size() == MAX_LIGHTS) {
                    break;
                }
            }
        }

        Arrays.fill(counts, 0);
        Arrays.fill(decalCounts, 0);

        for (int i = 0; i < lights.size(); i++) {
            Light light = lights.get(i);
            pack(i, light, atlas == null ? -1 : atlas.entryOf(light));

            if (everywhere) {
                for (int c = 0; c < CLUSTERS; c++) {
                    add(c, i);
                }
            } else {
                assign(i, center(light), radius(light), light, view, projection, near, far, false);
            }
        }

        if (atlas != null) {
            atlas.pack(lightData, shadowBase() * 4);
        }

        pickDecals(allDecals, layers, eye, frustum);

        for (int i = 0; i < decals.size(); i++) {
            Decal decal = decals.get(i);

            if (everywhere) {
                for (int c = 0; c < CLUSTERS; c++) {
                    addDecal(c, i);
                }
            } else {
                assign(i, decal.position, decal.radius(), null, view, projection, near, far, true);
            }
        }

        used = CLUSTERS * 4;

        for (int c = 0; c < CLUSTERS; c++) {
            clusterData[c * 4] = used;
            clusterData[c * 4 + 1] = counts[c];
            System.arraycopy(lists, c * PER_CLUSTER, clusterData, used, counts[c]);
            used += counts[c];

            clusterData[c * 4 + 2] = used;
            clusterData[c * 4 + 3] = decalCounts[c];
            System.arraycopy(decalLists, c * DECALS_PER_CLUSTER, clusterData, used, decalCounts[c]);
            used += decalCounts[c];
        }
    }

    private void pickDecals(List<Decal> all, ToIntFunction<String> layers, Vertex eye, Frustum frustum) {
        decals.clear();
        sortedDecals.clear();

        for (Decal decal : all) {
            int layer = layers == null ? 0 : layers.applyAsInt(decal.image);

            if (decal.enabled && decal.opacity > 0.0f && layer >= 0
                    && (frustum == null || frustum.contains(decal.position, decal.radius()))) {
                sortedDecals.add(decal);
            }
        }

        sortedDecals.sort((a, b) -> Float.compare(a.position.subtract(eye).length(), b.position.subtract(eye).length()));

        for (Decal decal : sortedDecals) {
            if (decals.size() == MAX_DECALS) {
                break;
            }

            int index = decals.size();
            decals.add(decal);
            packDecal(index, decal, layers == null ? 0 : layers.applyAsInt(decal.image),
                    layers == null || decal.normalMap == null ? -1 : layers.applyAsInt(decal.normalMap));
        }
    }

    private void packDecal(int index, Decal decal, int layer, int normalLayer) {
        float[] inverse = Matrix.inverse(decal.model()).m;
        int o = (decalBase() + index * DECAL_TEXELS) * 4;

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 4; column++) {
                lightData[o + row * 4 + column] = inverse[column * 4 + row];
            }
        }

        lightData[o + 12] = decal.color.x;
        lightData[o + 13] = decal.color.y;
        lightData[o + 14] = decal.color.z;
        lightData[o + 15] = Math.min(decal.opacity, 1.0f);
        lightData[o + 16] = layer;
        lightData[o + 17] = normalLayer;
        lightData[o + 18] = decal.roughness;
        lightData[o + 19] = 0.0f;
    }

    private void addDecal(int cluster, int decal) {
        if (decalCounts[cluster] < DECALS_PER_CLUSTER) {
            decalLists[cluster * DECALS_PER_CLUSTER + decalCounts[cluster]++] = decal;
        }
    }

    private void add(int cluster, int light) {
        if (counts[cluster] < PER_CLUSTER) {
            lists[cluster * PER_CLUSTER + counts[cluster]++] = light;
        }
    }

    private void pack(int index, Light light, int shadow) {
        int o = index * LIGHT_TEXELS * 4;
        Vertex color = light.radiance();

        lightData[o] = light.position.x;
        lightData[o + 1] = light.position.y;
        lightData[o + 2] = light.position.z;
        lightData[o + 3] = light.range;
        lightData[o + 4] = color.x;
        lightData[o + 5] = color.y;
        lightData[o + 6] = color.z;
        lightData[o + 7] = light.spot() ? 1.0f : 0.0f;

        Vertex dir = light.direction.normalize();
        lightData[o + 8] = dir.x;
        lightData[o + 9] = dir.y;
        lightData[o + 10] = dir.z;
        lightData[o + 11] = light.spot() ? light.cosOuter() : -2.0f;
        lightData[o + 12] = light.spot() ? light.cosInner() : -1.0f;
        lightData[o + 13] = shadow;
        lightData[o + 14] = light.volumetric ? 1.0f : 0.0f;
        lightData[o + 15] = 0.0f;
    }

    static Vertex center(Light light) {
        if (!light.spot() || light.angle > 45.0f) {
            return light.position;
        }

        float cos = light.cosOuter();
        float reach = light.range / (2.0f * cos * cos);
        return light.position.add(light.direction.normalize().mul(reach));
    }

    static float radius(Light light) {
        if (!light.spot() || light.angle > 45.0f) {
            return light.range;
        }

        float cos = light.cosOuter();
        return light.range / (2.0f * cos * cos);
    }

    private void assign(int index, Vertex c, float r, Light light, Matrix view, Matrix projection,
                        float near, float far, boolean decal) {
        float[] v = view.m;

        float cx = v[0] * c.x + v[4] * c.y + v[8] * c.z + v[12];
        float cy = v[1] * c.x + v[5] * c.y + v[9] * c.z + v[13];
        float cz = v[2] * c.x + v[6] * c.y + v[10] * c.z + v[14];

        float nearest = -cz - r;
        float furthest = -cz + r;

        if (furthest < near || nearest > far) {
            return;
        }

        int z0 = slice(Math.max(nearest, near), near, far);
        int z1 = slice(Math.min(furthest, far), near, far);

        float px = projection.m[0];
        float py = projection.m[5];
        float minX = 1.0f, maxX = -1.0f, minY = 1.0f, maxY = -1.0f;

        if (nearest <= near) {
            minX = -1.0f;
            maxX = 1.0f;
            minY = -1.0f;
            maxY = 1.0f;
        } else {
            for (int k = 0; k < 8; k++) {
                float x = cx + ((k & 1) == 0 ? -r : r);
                float y = cy + ((k & 2) == 0 ? -r : r);
                float depth = Math.max(-(cz + ((k & 4) == 0 ? -r : r)), near);

                float nx = x * px / depth;
                float ny = y * py / depth;

                minX = Math.min(minX, nx);
                maxX = Math.max(maxX, nx);
                minY = Math.min(minY, ny);
                maxY = Math.max(maxY, ny);
            }
        }

        if (maxX < -1.0f || minX > 1.0f || maxY < -1.0f || minY > 1.0f) {
            return;
        }

        int x0 = tile(minX, X);
        int x1 = tile(maxX, X);
        int y0 = tile(minY, Y);
        int y1 = tile(maxY, Y);

        boolean cone = light != null && light.spot();
        float ax = 0, ay = 0, az = 0, dx = 0, dy = 0, dz = 0, sin = 0, cos = 0;

        if (cone) {
            Vertex p = light.position;
            Vertex d = light.direction.normalize();
            ax = v[0] * p.x + v[4] * p.y + v[8] * p.z + v[12];
            ay = v[1] * p.x + v[5] * p.y + v[9] * p.z + v[13];
            az = v[2] * p.x + v[6] * p.y + v[10] * p.z + v[14];
            dx = v[0] * d.x + v[4] * d.y + v[8] * d.z;
            dy = v[1] * d.x + v[5] * d.y + v[9] * d.z;
            dz = v[2] * d.x + v[6] * d.y + v[10] * d.z;
            cos = light.cosOuter();
            sin = (float) Math.sqrt(Math.max(1.0f - cos * cos, 0.0f));
        }

        for (int z = z0; z <= z1; z++) {
            float zNear = depthOf(z, near, far);
            float zFar = depthOf(z + 1, near, far);

            for (int y = y0; y <= y1; y++) {
                float ny0 = (float) y / Y * 2.0f - 1.0f;
                float ny1 = (float) (y + 1) / Y * 2.0f - 1.0f;

                for (int x = x0; x <= x1; x++) {
                    float nx0 = (float) x / X * 2.0f - 1.0f;
                    float nx1 = (float) (x + 1) / X * 2.0f - 1.0f;

                    float lowX = Math.min(nx0 * zNear, nx0 * zFar) / px;
                    float highX = Math.max(nx1 * zNear, nx1 * zFar) / px;
                    float lowY = Math.min(ny0 * zNear, ny0 * zFar) / py;
                    float highY = Math.max(ny1 * zNear, ny1 * zFar) / py;

                    float qx = Math.max(lowX, Math.min(cx, highX)) - cx;
                    float qy = Math.max(lowY, Math.min(cy, highY)) - cy;
                    float qz = Math.max(-zFar, Math.min(cz, -zNear)) - cz;

                    if (qx * qx + qy * qy + qz * qz > r * r) {
                        continue;
                    }

                    if (cone) {
                        float bx = (lowX + highX) * 0.5f;
                        float by = (lowY + highY) * 0.5f;
                        float bz = -(zNear + zFar) * 0.5f;
                        float br = (float) Math.sqrt((highX - lowX) * (highX - lowX) + (highY - lowY) * (highY - lowY)
                                + (zFar - zNear) * (zFar - zNear)) * 0.5f;

                        float vx = bx - ax, vy = by - ay, vz = bz - az;
                        float lengthSq = vx * vx + vy * vy + vz * vz;
                        float along = vx * dx + vy * dy + vz * dz;
                        float closest = cos * (float) Math.sqrt(Math.max(lengthSq - along * along, 0.0f)) - along * sin;

                        if (closest > br || along > br + light.range || along < -br) {
                            continue;
                        }
                    }

                    if (decal) {
                        addDecal((z * Y + y) * X + x, index);
                    } else {
                        add((z * Y + y) * X + x, index);
                    }
                }
            }
        }
    }

    private static float depthOf(int slice, float near, float far) {
        return near * (float) Math.pow(far / near, (float) slice / Z);
    }

    private static int tile(float ndc, int count) {
        int tile = (int) Math.floor((ndc * 0.5f + 0.5f) * count);
        return Math.min(Math.max(tile, 0), count - 1);
    }
}
