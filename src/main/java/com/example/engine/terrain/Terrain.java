package com.example.engine.terrain;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.jobs.Jobs;
import com.example.engine.math.Vertex;
import com.example.engine.render.Frustum;
import com.example.engine.scene.Material;

public final class Terrain {
    public static final int GRID = 32;
    public static final int MAX_LAYERS = 4;
    public static final int MAX_LEVELS = 10;
    public static final float RANGE = 2.5f;
    public static final float MORPH = 0.7f;

    public static final class Layer {
        public final Material material;
        public float scale = 4.0f;
        public float lowest = -1e9f;
        public float highest = 1e9f;
        public float flattest = 0.0f;
        public float steepest = 90.0f;

        Layer(Material material) {
            this.material = material;
        }

        public Layer size(float meters) {
            scale = meters;
            return this;
        }

        public Layer heights(float lowest, float highest) {
            this.lowest = lowest;
            this.highest = highest;
            return this;
        }

        public Layer slopes(float flattest, float steepest) {
            this.flattest = flattest;
            this.steepest = steepest;
            return this;
        }
    }

    public final Heightmap map;
    private final List<Layer> layers = new ArrayList<>();

    public byte[] splat;
    public byte[] shade;
    public int version;

    public int grassLayer = -1;
    public int grassAlso = -1;
    public float grassAlsoShare;
    public float grassDensity = 0.0f;
    public float grassHeight = 0.45f;
    public Vertex grassColor = new Vertex(0.25f, 0.34f, 0.11f);
    public float grassReach = 60.0f;
    public boolean endless = true;

    private final int levels;
    private final float[][] lows;
    private final float[][] highs;
    private final float[] ranges;
    private float detail = 1.0f;
    private final int[] dirty = { Integer.MAX_VALUE, Integer.MAX_VALUE, -1, -1 };
    private boolean whole = true;

    public Terrain(Heightmap map) {
        if ((map.size - 1) % GRID != 0 || Integer.bitCount((map.size - 1) / GRID) != 1) {
            throw new IllegalArgumentException("Gelaende braucht 32*2^n+1 Punkte je Seite, nicht " + map.size);
        }

        this.map = map;
        this.levels = Math.min(Integer.numberOfTrailingZeros((map.size - 1) / GRID) + 1, MAX_LEVELS);
        this.lows = new float[levels][];
        this.highs = new float[levels][];
        this.ranges = new float[levels];

        bounds(0, 0, map.size - 1, map.size - 1);
        detail(1.0f);
    }

    public Layer layer(Material material) {
        if (layers.size() == MAX_LAYERS) {
            throw new IllegalStateException("Hoechstens " + MAX_LAYERS + " Bodenarten");
        }

        Layer layer = new Layer(material);
        layers.add(layer);
        return layer;
    }

    public List<Layer> layers() {
        return layers;
    }

    public Terrain grass(int layer, float density) {
        grassLayer = layer;
        grassDensity = density;
        return this;
    }

    public void detail(float factor) {
        detail = Math.max(factor, 0.1f);

        for (int level = 0; level < levels; level++) {
            ranges[level] = RANGE * GRID * map.spacing * (1 << level) * detail;
        }
    }

    public int levels() {
        return levels;
    }

    public float range(int level) {
        return level >= levels - 1 ? Float.MAX_VALUE : ranges[level];
    }

    public float morphStart(int level) {
        return level >= levels - 1 ? Float.MAX_VALUE : ranges[level] * MORPH;
    }

    public float height(float x, float z) {
        return map.height(x, z);
    }

    public Vertex normal(float x, float z) {
        return map.normal(x, z);
    }

    public float slope(float x, float z) {
        return (float) Math.toDegrees(Math.acos(Math.min(normal(x, z).y, 1.0f)));
    }

    public float weight(int layer, float x, float z) {
        if (splat == null || layer < 0 || layer >= MAX_LAYERS) {
            return layer == 0 ? 1.0f : 0.0f;
        }

        int i = Heightmap.mirror(Math.round((x - map.originX) / map.spacing), map.size);
        int j = Heightmap.mirror(Math.round((z - map.originZ) / map.spacing), map.size);
        return (splat[(j * map.size + i) * 4 + layer] & 0xFF) / 255.0f;
    }

    public float skyVisibility(float x, float z) {
        if (shade == null) {
            return 1.0f;
        }

        int i = Heightmap.mirror(Math.round((x - map.originX) / map.spacing), map.size);
        int j = Heightmap.mirror(Math.round((z - map.originZ) / map.spacing), map.size);
        return (shade[j * map.size + i] & 0xFF) / 255.0f;
    }

    public void paint(long seed) {
        int size = map.size;
        byte[] weights = new byte[size * size * 4];
        Noise noise = new Noise(seed + 7);

        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                float x = map.originX + i * map.spacing;
                float z = map.originZ + j * map.spacing;
                float wobble = noise.fractal(x * 0.05f, z * 0.05f, 3);
                float h = map.sample(i, j) + wobble * 3.0f;
                float s = slopeAt(i, j) + wobble * 6.0f;

                float[] w = { 1.0f, 0.0f, 0.0f, 0.0f };

                for (int l = 1; l < layers.size(); l++) {
                    Layer layer = layers.get(l);
                    float cover = band(h, layer.lowest, layer.highest, 4.0f) * band(s, layer.flattest, layer.steepest, 6.0f);

                    for (int k = 0; k < l; k++) {
                        w[k] *= 1.0f - cover;
                    }
                    w[l] = cover;
                }

                for (int l = 0; l < MAX_LAYERS; l++) {
                    weights[(j * size + i) * 4 + l] = (byte) Math.round(w[l] * 255.0f);
                }
            }
        }

        splat = weights;
        changedAll();
    }

    public void light() {
        shade = null;
        light(0, 0, map.size - 1, map.size - 1);
        changedAll();
    }

    public void light(int i0, int j0, int i1, int j1) {
        int size = map.size;
        int fromI = Math.max(i0, 0);
        int toI = Math.min(i1, size - 1);
        byte[] visibility = shade != null ? shade : new byte[size * size];
        int directions = 8;
        float[] dx = new float[directions];
        float[] dz = new float[directions];

        for (int d = 0; d < directions; d++) {
            dx[d] = (float) Math.cos(d * Math.PI * 2 / directions);
            dz[d] = (float) Math.sin(d * Math.PI * 2 / directions);
        }

        int firstJ = Math.max(j0, 0);
        int rows = Math.min(j1, size - 1) - firstJ + 1;

        Jobs.parallel(Math.max(rows, 0), 16, (from, to) -> {
            for (int j = firstJ + from; j < firstJ + to; j++) {
                for (int i = fromI; i <= toI; i++) {
                    float here = map.sample(i, j);
                    float open = 0.0f;

                    for (int d = 0; d < directions; d++) {
                        float horizon = 0.0f;
                        float step = 1.0f;

                        for (float t = 1.0f; t < 96.0f; t += step, step *= 1.35f) {
                            float rise = map.sample(Math.round(i + dx[d] * t), Math.round(j + dz[d] * t)) - here;
                            horizon = Math.max(horizon, rise / (t * map.spacing));
                        }
                        open += 1.0f - horizon / (float) Math.sqrt(1.0f + horizon * horizon);
                    }

                    visibility[j * size + i] = (byte) Math.round(open / directions * 255.0f);
                }
            }
        });

        shade = visibility;
        mark(fromI, firstJ, toI, firstJ + rows - 1);
    }

    public void changed(int i0, int j0, int i1, int j1) {
        int last = map.size - 1;
        int a = Math.max(i0, 0);
        int b = Math.max(j0, 0);
        int c = Math.min(i1, last);
        int d = Math.min(j1, last);

        if (a > c || b > d) {
            return;
        }

        bounds(a, b, c, d);
        mark(a, b, c, d);
    }

    private void mark(int a, int b, int c, int d) {
        dirty[0] = Math.min(dirty[0], a);
        dirty[1] = Math.min(dirty[1], b);
        dirty[2] = Math.max(dirty[2], c);
        dirty[3] = Math.max(dirty[3], d);
        version++;
    }

    public void changedAll() {
        bounds(0, 0, map.size - 1, map.size - 1);
        whole = true;
        version++;
    }

    public int[] takeDirty() {
        int[] region = whole || dirty[2] < 0 ? null : dirty.clone();
        whole = false;
        dirty[0] = dirty[1] = Integer.MAX_VALUE;
        dirty[2] = dirty[3] = -1;
        return region;
    }

    public int select(Vertex eye, Frustum frustum, float[] out) {
        return select(eye, frustum, out, 0.0f);
    }

    public int select(Vertex eye, Frustum frustum, float[] out, float reach) {
        int top = levels - 1;
        int nodes = (map.size - 1) / (GRID << top);
        float size = GRID * map.spacing * (1 << top);
        int around = endless ? (int) Math.ceil(reach / size) : 0;
        int count = 0;

        for (int j = -around; j < nodes + around; j++) {
            for (int i = -around; i < nodes + around; i++) {
                count = select(top, i, j, eye, frustum, out, count);
            }
        }
        return count;
    }

    public void box(int level, int i, int j, float[] box) {
        int nodes = (map.size - 1) / (GRID << level);
        float size = GRID * map.spacing * (1 << level);
        int at = Heightmap.mirror(j, nodes) * nodes + Heightmap.mirror(i, nodes);

        box[0] = map.originX + i * size;
        box[1] = lows[level][at];
        box[2] = map.originZ + j * size;
        box[3] = box[0] + size;
        box[4] = highs[level][at];
        box[5] = box[2] + size;
    }

    private final float[][] boxes = new float[MAX_LEVELS][6];

    private int select(int level, int i, int j, Vertex eye, Frustum frustum, float[] out, int count) {
        float[] box = boxes[level];
        box(level, i, j, box);

        if (frustum != null && frustum.test(box) == Frustum.OUTSIDE) {
            return count;
        }

        if (level == 0 || distance(eye, box) > ranges[level - 1]) {
            if ((count + 1) * 4 > out.length) {
                return count;
            }

            out[count * 4] = box[0];
            out[count * 4 + 1] = box[2];
            out[count * 4 + 2] = box[3] - box[0];
            out[count * 4 + 3] = level;
            return count + 1;
        }

        for (int k = 0; k < 4; k++) {
            count = select(level - 1, i * 2 + (k & 1), j * 2 + (k >> 1), eye, frustum, out, count);
        }
        return count;
    }

    public static float distance(Vertex p, float[] box) {
        float dx = Math.max(Math.max(box[0] - p.x, p.x - box[3]), 0.0f);
        float dy = Math.max(Math.max(box[1] - p.y, p.y - box[4]), 0.0f);
        float dz = Math.max(Math.max(box[2] - p.z, p.z - box[5]), 0.0f);
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public float lowest(int level, int i, int j) {
        int nodes = (map.size - 1) / (GRID << level);
        return lows[level][Heightmap.mirror(j, nodes) * nodes + Heightmap.mirror(i, nodes)];
    }

    private void bounds(int i0, int j0, int i1, int j1) {
        int cells = map.size - 1;

        for (int level = 0; level < levels; level++) {
            int span = GRID << level;
            int nodes = cells / span;
            int fromI = Math.max((i0 - 1) / span, 0);
            int fromJ = Math.max((j0 - 1) / span, 0);
            int toI = Math.min(i1 / span, nodes - 1);
            int toJ = Math.min(j1 / span, nodes - 1);

            if (lows[level] == null) {
                lows[level] = new float[nodes * nodes];
                highs[level] = new float[nodes * nodes];
            }

            for (int j = fromJ; j <= toJ; j++) {
                for (int i = fromI; i <= toI; i++) {
                    float low = Float.MAX_VALUE;
                    float high = -Float.MAX_VALUE;

                    if (level == 0) {
                        for (int b = 0; b <= span; b++) {
                            for (int a = 0; a <= span; a++) {
                                float h = map.sample(i * span + a, j * span + b);
                                low = Math.min(low, h);
                                high = Math.max(high, h);
                            }
                        }
                    } else {
                        int below = nodes * 2;

                        for (int k = 0; k < 4; k++) {
                            int child = (j * 2 + (k >> 1)) * below + i * 2 + (k & 1);
                            low = Math.min(low, lows[level - 1][child]);
                            high = Math.max(high, highs[level - 1][child]);
                        }
                    }

                    lows[level][j * nodes + i] = low;
                    highs[level][j * nodes + i] = high;
                }
            }
        }
    }

    private float slopeAt(int i, int j) {
        float dx = (map.sample(i + 1, j) - map.sample(i - 1, j)) / (2 * map.spacing);
        float dz = (map.sample(i, j + 1) - map.sample(i, j - 1)) / (2 * map.spacing);
        return (float) Math.toDegrees(Math.atan(Math.sqrt(dx * dx + dz * dz)));
    }

    private static float band(float value, float low, float high, float feather) {
        float rise = Math.min(Math.max((value - low) / feather + 0.5f, 0.0f), 1.0f);
        float fall = Math.min(Math.max((high - value) / feather + 0.5f, 0.0f), 1.0f);
        return rise * fall;
    }
}
