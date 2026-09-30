package com.example.engine.mesh;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.example.engine.math.Vertex;

public final class Trees {
    public enum Kind { BROADLEAF, SPRUCE, BUSH }

    private static final float BARK_TILE = 0.7f;
    private static final float TAU = 6.2831853f;
    private static final Vertex UP = new Vertex(0.0f, 1.0f, 0.0f);

    private final Random random;
    private final float height;
    private final MeshBuffer wood = new MeshBuffer();
    private final MeshBuffer leaves = new MeshBuffer();
    private Vertex centre = new Vertex();
    private Vertex radii = new Vertex(1.0f, 1.0f, 1.0f);
    private boolean cone;
    private float rounding = 0.6f;

    private static final class Limb {
        final List<Vertex> points = new ArrayList<>();
        final List<Float> widths = new ArrayList<>();
        final List<Float> distances = new ArrayList<>();

        void add(Vertex point, float width) {
            float before = points.isEmpty() ? 0.0f : distances.get(distances.size() - 1)
                    + point.distance(points.get(points.size() - 1));
            points.add(point);
            widths.add(width);
            distances.add(before);
        }

        float length() {
            return distances.get(distances.size() - 1);
        }

        int index(float share) {
            float wanted = share * length();
            int i = 0;

            while (i < points.size() - 2 && distances.get(i + 1) < wanted) {
                i++;
            }
            return i;
        }

        Vertex at(float share) {
            int i = index(share);
            float from = distances.get(i);
            float span = Math.max(distances.get(i + 1) - from, 1e-5f);
            float t = Math.min(Math.max((share * length() - from) / span, 0.0f), 1.0f);
            return points.get(i).add(points.get(i + 1).subtract(points.get(i)).mul(t));
        }

        Vertex direction(float share) {
            int i = index(share);
            return points.get(i + 1).subtract(points.get(i)).normalize();
        }

        float width(float share) {
            int i = index(share);
            float from = distances.get(i);
            float span = Math.max(distances.get(i + 1) - from, 1e-5f);
            float t = Math.min(Math.max((share * length() - from) / span, 0.0f), 1.0f);
            return widths.get(i) + (widths.get(i + 1) - widths.get(i)) * t;
        }
    }

    private Trees(long seed, float height) {
        this.random = new Random(seed * 7919L + 17L);
        this.height = height;
    }

    public static float standardHeight(Kind kind) {
        return switch (kind) {
            case BROADLEAF -> 13.0f;
            case SPRUCE -> 18.0f;
            case BUSH -> 1.6f;
        };
    }

    public static Mesh wood(Kind kind, long seed, float height) {
        return grow(kind, seed, height).wood.mesh(false);
    }

    public static Mesh foliage(Kind kind, long seed, float height) {
        return grow(kind, seed, height).leaves.mesh(false);
    }

    private static Trees grow(Kind kind, long seed, float height) {
        Trees tree = new Trees(seed, height > 0.0f ? height : standardHeight(kind));

        switch (kind) {
            case BROADLEAF -> tree.broadleaf();
            case SPRUCE -> tree.spruce();
            default -> tree.bush();
        }
        return tree;
    }

    private void broadleaf() {
        float h = height;
        Vertex lean = new Vertex(random.nextFloat() - 0.5f, 0.0f, random.nextFloat() - 0.5f).mul(0.05f);
        centre = new Vertex(lean.x * h * 0.6f, h * 0.64f, lean.z * h * 0.6f);
        radii = new Vertex(h * 0.33f, h * 0.34f, h * 0.33f);
        rounding = 0.62f;

        Limb trunk = limb(new Vertex(0.0f, -0.4f, 0.0f), UP.add(lean), h * 0.9f + 0.4f, 14, 0.035f, 0.0f,
                h * 0.03f, h * 0.004f);
        tube(trunk, 14, true);

        int mains = 11 + random.nextInt(5);

        for (int i = 0; i < mains; i++) {
            float at = 0.38f + 0.56f * (i + random.nextFloat() * 0.8f) / mains;
            Vertex origin = trunk.at(at);
            float azimuth = i * 2.3999632f + random.nextFloat() * 0.6f;
            float rise = (float) Math.toRadians(22.0f + at * 42.0f + random.nextFloat() * 14.0f);
            Vertex direction = new Vertex((float) (Math.cos(rise) * Math.cos(azimuth)), (float) Math.sin(rise),
                    (float) (Math.cos(rise) * Math.sin(azimuth)));
            float length = Math.max(reach(origin, direction) * (0.88f + random.nextFloat() * 0.12f), h * 0.12f);
            float width = trunk.width(at) * (0.5f + random.nextFloat() * 0.15f);
            Limb main = limb(origin, direction, length, 9, 0.1f, 0.22f, width, 0.012f);
            tube(main, 8, false);
            branches(main, 2);
            cards(main, 0.55f, 1.0f, 1.3f);
        }

        cards(trunk, 0.9f, 1.0f, 0.8f);
    }

    private void branches(Limb parent, int level) {
        float length = parent.length();
        int count = Math.max(level == 2 ? 3 : 2, Math.min(level == 2 ? 9 : 6, Math.round(length * (level == 2 ? 1.5f : 1.3f))));

        for (int k = 0; k < count; k++) {
            float share = 0.22f + 0.72f * (k + random.nextFloat() * 0.7f) / count;
            Vertex origin = parent.at(share);
            Vertex along = parent.direction(share);
            Vertex side = perpendicular(along, k * 2.3999632f + random.nextFloat());
            float angle = (float) Math.toRadians(35.0f + random.nextFloat() * 25.0f);
            Vertex outward = horizontal(origin.subtract(centre));
            Vertex direction = along.mul((float) Math.cos(angle)).add(side.mul((float) Math.sin(angle)))
                    .add(UP.mul(0.2f)).add(outward.mul(0.2f)).normalize();
            float left = length * (1.0f - share);
            float size = Math.max(Math.min(left * 0.95f, length * 0.55f) * (0.7f + random.nextFloat() * 0.3f), 0.35f);
            float width = parent.width(share) * 0.62f;
            Limb child = limb(origin, direction, size, level == 2 ? 6 : 3, 0.14f, 0.18f, width, 0.006f);
            tube(child, level == 2 ? 5 : 3, false);

            if (level < 3) {
                branches(child, level + 1);
                cards(child, 0.3f, 1.0f, 1.0f);
            } else {
                cards(child, 0.05f, 1.0f, 1.0f);
            }
        }
    }

    private void spruce() {
        float h = height;
        centre = new Vertex(0.0f, h * 0.45f, 0.0f);
        radii = new Vertex(h * 0.24f, h * 0.55f, h * 0.24f);
        cone = true;
        rounding = 0.5f;

        Limb trunk = limb(new Vertex(0.0f, -0.3f, 0.0f), UP, h + 0.3f, 18, 0.008f, 0.0f, h * 0.019f, 0.012f);
        tube(trunk, 12, true);

        float step = 0.45f * h / 18.0f;
        float offset = random.nextFloat() * TAU;

        for (float y = h * 0.06f; y < h * 0.97f; y += step * (0.8f + random.nextFloat() * 0.4f)) {
            float t = y / h;
            Vertex origin = trunk.at((y + 0.3f) / (h + 0.3f));
            int count = 5 + random.nextInt(3);
            offset += 0.7f + random.nextFloat();

            for (int i = 0; i < count; i++) {
                float azimuth = offset + i * TAU / count + (random.nextFloat() - 0.5f) * 0.6f;

                if (t < 0.28f) {
                    float bare = 0.4f + random.nextFloat() * 1.0f;
                    Vertex direction = new Vertex((float) Math.cos(azimuth), -0.3f - random.nextFloat() * 0.3f,
                            (float) Math.sin(azimuth)).normalize();
                    tube(limb(origin, direction, bare, 3, 0.25f, 0.0f, 0.022f, 0.004f), 3, false);
                    continue;
                }

                float length = h * 0.23f * (float) Math.pow(1.0f - t, 0.8f) * (0.85f + random.nextFloat() * 0.25f) + 0.25f;
                float tilt = (float) Math.toRadians(t < 0.55f ? -18.0f + t * 20.0f : -8.0f + (t - 0.55f) * 70.0f);
                Vertex direction = new Vertex((float) (Math.cos(tilt) * Math.cos(azimuth)), (float) Math.sin(tilt),
                        (float) (Math.cos(tilt) * Math.sin(azimuth)));
                Limb branch = limb(origin, direction, length, 6, 0.06f, 0.28f, 0.012f + length * 0.018f, 0.005f);
                tube(branch, 4, false);
                fronds(branch, length);

                int shoots = length > 1.2f ? 2 + random.nextInt(3) : 0;

                for (int k = 0; k < shoots; k++) {
                    float share = 0.25f + 0.6f * (k + random.nextFloat()) / Math.max(shoots, 1);
                    Vertex along = branch.direction(share);
                    Vertex side = horizontal(along.cross(UP)).mul(k % 2 == 0 ? 1.0f : -1.0f);
                    Vertex way = along.add(side.mul(0.9f)).normalize();
                    Limb shoot = limb(branch.at(share), way, length * (1.0f - share) * 0.5f + 0.2f, 3, 0.1f, 0.1f,
                            0.012f, 0.004f);
                    tube(shoot, 3, false);
                    fronds(shoot, shoot.length());
                }
            }
        }

        for (int i = 0; i < 4; i++) {
            Vertex top = trunk.at(0.97f);
            Vertex way = UP.add(perpendicular(UP, i * 1.7f).mul(0.25f)).normalize();
            card(top.subtract(UP.mul(0.4f)), way, 0.9f * h / 18.0f, null);
        }
    }

    private void fronds(Limb branch, float length) {
        float size = Math.min(Math.max(length * 0.55f, 0.6f), 1.3f) * height / 18.0f;
        int count = Math.max(1, Math.round(length / (size * 0.3f)));

        for (int k = 0; k < count; k++) {
            float share = 0.12f + 0.88f * (k + random.nextFloat() * 0.5f) / count;
            Vertex base = branch.at(Math.max(share - 0.1f, 0.0f));
            Vertex along = branch.direction(share);
            Vertex flat = horizontal(along.cross(UP));
            Vertex lying = UP.mul(0.55f).add(horizontal(along).mul(0.35f + random.nextFloat() * 0.5f))
                    .add(flat.mul((random.nextFloat() - 0.5f) * 1.2f)).normalize();
            Vertex way = along.add(new Vertex(random.nextFloat() - 0.5f, 0.0f, random.nextFloat() - 0.5f).mul(0.35f)).normalize();
            card(base, way, size * (0.85f + random.nextFloat() * 0.3f), lying);

            if (share > 0.25f && share < 0.9f && random.nextFloat() < 0.7f) {
                Vertex hanging = UP.mul(-0.9f).add(along.mul(0.35f)).normalize();
                card(branch.at(share), hanging, size * 0.75f, null);
            }
        }
    }

    private void bush() {
        float h = height;
        centre = new Vertex(0.0f, h * 0.4f, 0.0f);
        radii = new Vertex(h * 0.7f, h * 0.55f, h * 0.7f);
        rounding = 0.7f;
        int stems = 5 + random.nextInt(4);

        for (int i = 0; i < stems; i++) {
            float azimuth = i * TAU / stems + random.nextFloat() * 0.8f;
            Vertex direction = new Vertex((float) Math.cos(azimuth) * 0.55f, 1.0f, (float) Math.sin(azimuth) * 0.55f);
            Limb stem = limb(new Vertex(0.0f, -0.1f, 0.0f), direction, h * (0.75f + random.nextFloat() * 0.3f), 5,
                    0.2f, 0.0f, 0.02f * h / 1.6f + 0.01f, 0.004f);
            tube(stem, 4, false);
            cards(stem, 0.35f, 1.0f, 1.0f);
        }

        int extra = Math.round(55 * h / 1.6f);

        for (int i = 0; i < extra; i++) {
            Vertex point = insideCrown();
            point.y = Math.max(point.y, h * 0.08f);
            Vertex out = point.subtract(centre).normalize();
            Vertex way = out.add(UP.mul(0.9f)).add(randomDirection().mul(0.3f)).normalize();
            card(point.subtract(way.mul(0.25f)), way, h * 0.42f * (0.8f + random.nextFloat() * 0.4f), null);
        }
    }

    private Vertex insideCrown() {
        while (true) {
            Vertex d = new Vertex(random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1);

            if (d.lengthSquared() <= 1.0f && d.lengthSquared() > 0.15f) {
                return new Vertex(centre.x + d.x * radii.x, centre.y + d.y * radii.y, centre.z + d.z * radii.z);
            }
        }
    }

    private void cards(Limb limb, float from, float to, float scale) {
        float size = cardSize() * scale;
        float length = limb.length() * (to - from);
        int count = Math.max(1, Math.round(length / (size * 0.28f)));

        for (int k = 0; k < count; k++) {
            float share = from + (to - from) * (k + random.nextFloat()) / count;
            Vertex along = limb.direction(Math.min(share, 0.999f));
            Vertex way = along.add(UP.mul(0.45f)).add(randomDirection().mul(0.45f)).normalize();
            Vertex base = limb.at(Math.min(share, 0.999f)).add(randomDirection().mul(size * 0.12f));
            card(base.subtract(way.mul(size * 0.2f)), way, size * (0.8f + random.nextFloat() * 0.4f), null);
        }
    }

    private float cardSize() {
        return height < 4.0f ? height * 0.35f : 1.45f * (float) Math.sqrt(height / 13.0f);
    }

    private void card(Vertex base, Vertex up, float size, Vertex wantedFacing) {
        Vertex u = up.normalize();
        Vertex facing;

        if (wantedFacing != null) {
            facing = wantedFacing;
        } else {
            Vertex out = crownNormal(base);
            facing = out.subtract(u.mul(out.dot(u)));

            if (facing.length() < 0.05f) {
                facing = perpendicular(u, random.nextFloat() * TAU);
            }

            facing = facing.normalize();
            float turn = (random.nextFloat() - 0.5f) * 1.8f;
            facing = facing.mul((float) Math.cos(turn)).add(u.cross(facing).mul((float) Math.sin(turn)));
        }

        facing = facing.subtract(u.mul(facing.dot(u))).normalize();
        Vertex across = u.cross(facing).normalize();
        float half = size * 0.5f;
        Vertex[] corners = {
                base.subtract(across.mul(half)),
                base.add(across.mul(half)),
                base.add(across.mul(half)).add(u.mul(size)),
                base.subtract(across.mul(half)).add(u.mul(size)) };
        float[][] uv = { { 0.0f, 0.0f }, { 1.0f, 0.0f }, { 1.0f, 1.0f }, { 0.0f, 1.0f } };
        int first = -1;

        for (int k = 0; k < 4; k++) {
            Vertex normal = crownNormal(corners[k]).mul(rounding).add(facing.mul(1.0f - rounding)).normalize();
            int index = leaves.vertex(corners[k], normal, uv[k][0], uv[k][1]);

            if (k == 0) {
                first = index;
            }
        }
        leaves.triangle(first, first + 1, first + 2);
        leaves.triangle(first, first + 2, first + 3);
    }

    private Vertex crownNormal(Vertex p) {
        if (cone) {
            Vertex side = horizontal(p.subtract(centre));
            return side.add(UP.mul(0.55f)).normalize();
        }

        Vertex d = p.subtract(centre);
        Vertex scaled = new Vertex(d.x / (radii.x * radii.x), d.y / (radii.y * radii.y), d.z / (radii.z * radii.z));
        return scaled.length() < 1e-6f ? UP : scaled.normalize();
    }

    private float reach(Vertex origin, Vertex direction) {
        Vertex o = origin.subtract(centre);
        Vertex d = direction.normalize();
        float ox = o.x / radii.x, oy = o.y / radii.y, oz = o.z / radii.z;
        float dx = d.x / radii.x, dy = d.y / radii.y, dz = d.z / radii.z;
        float a = dx * dx + dy * dy + dz * dz;
        float b = 2.0f * (ox * dx + oy * dy + oz * dz);
        float c = ox * ox + oy * oy + oz * oz - 1.0f;
        float root = b * b - 4.0f * a * c;

        if (root < 0.0f) {
            return height * 0.15f;
        }
        return Math.max((-b + (float) Math.sqrt(root)) / (2.0f * a), height * 0.1f);
    }

    private Limb limb(Vertex start, Vertex direction, float length, int segments, float wander, float lift,
                      float startWidth, float endWidth) {
        Limb limb = new Limb();
        Vertex p = start;
        Vertex d = direction.normalize();
        float step = length / segments;

        for (int i = 0; i <= segments; i++) {
            float t = (float) i / segments;
            float width = endWidth + (startWidth - endWidth) * (float) Math.pow(1.0f - t, 1.1f);
            limb.add(p, width);
            d = d.add(randomDirection().mul(wander)).add(UP.mul(lift / segments)).normalize();
            p = p.add(d.mul(step));
        }
        return limb;
    }

    private void tube(Limb limb, int sides, boolean roots) {
        int rings = limb.points.size();
        float first = limb.widths.get(0);
        int repeats = Math.max(1, Math.round(TAU * first / BARK_TILE));
        Vertex tangent = limb.points.get(1).subtract(limb.points.get(0)).normalize();
        Vertex normal = perpendicular(tangent, 0.0f);
        int lobes = 4 + random.nextInt(3);
        float phase = random.nextFloat() * TAU;
        int base = wood.vertices();

        for (int i = 0; i < rings; i++) {
            Vertex before = limb.points.get(Math.max(i - 1, 0));
            Vertex after = limb.points.get(Math.min(i + 1, rings - 1));
            tangent = after.subtract(before).normalize();
            normal = normal.subtract(tangent.mul(normal.dot(tangent))).normalize();
            Vertex binormal = tangent.cross(normal);
            Vertex centreOfRing = limb.points.get(i);
            float width = limb.widths.get(i);
            float v = limb.distances.get(i) / BARK_TILE;

            for (int side = 0; side <= sides; side++) {
                float angle = TAU * side / sides;
                Vertex out = normal.mul((float) Math.cos(angle)).add(binormal.mul((float) Math.sin(angle)));
                float r = width;

                if (roots) {
                    float lift = Math.max(centreOfRing.y, 0.0f);
                    float lobe = (float) Math.pow(Math.max(Math.cos(angle * lobes + phase), 0.0f), 2.0f);
                    r *= 1.0f + (float) Math.exp(-lift / (height * 0.03f)) * (0.35f + 0.9f * lobe);
                }
                wood.vertex(centreOfRing.add(out.mul(r)), out, (float) side / sides * repeats, v);
            }
        }

        for (int ring = 0; ring < rings - 1; ring++) {
            for (int side = 0; side < sides; side++) {
                int a = base + ring * (sides + 1) + side;
                int c = a + sides + 1;
                wood.triangle(a, c + 1, c);
                wood.triangle(a, a + 1, c + 1);
            }
        }
    }

    private Vertex perpendicular(Vertex axis, float angle) {
        Vertex helper = Math.abs(axis.y) < 0.9f ? UP : new Vertex(1.0f, 0.0f, 0.0f);
        Vertex u = axis.cross(helper).normalize();
        Vertex v = axis.cross(u).normalize();
        return u.mul((float) Math.cos(angle)).add(v.mul((float) Math.sin(angle)));
    }

    private static Vertex horizontal(Vertex v) {
        Vertex flat = new Vertex(v.x, 0.0f, v.z);
        return flat.length() < 1e-5f ? new Vertex(1.0f, 0.0f, 0.0f) : flat.normalize();
    }

    private Vertex randomDirection() {
        float y = random.nextFloat() * 2.0f - 1.0f;
        float angle = random.nextFloat() * TAU;
        float ring = (float) Math.sqrt(1.0f - y * y);
        return new Vertex(ring * (float) Math.cos(angle), y, ring * (float) Math.sin(angle));
    }
}
