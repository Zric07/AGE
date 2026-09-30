package com.example.engine.terrain;

import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import javax.imageio.ImageIO;

import com.example.engine.assets.Resources;
import com.example.engine.math.Vertex;

public final class Heightmap {
    private static final Map<String, float[]> MADE = new LinkedHashMap<>(4, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, float[]> eldest) {
            return size() > 2;
        }
    };

    public final int size;
    public final float spacing;
    public final float[] heights;
    public final float originX;
    public final float originZ;

    public Heightmap(int size, float spacing) {
        this.size = size;
        this.spacing = spacing;
        this.heights = new float[size * size];
        this.originX = -(size - 1) * spacing * 0.5f;
        this.originZ = originX;
    }

    public float extent() {
        return (size - 1) * spacing;
    }

    public float sample(int i, int j) {
        return heights[mirror(j, size) * size + mirror(i, size)];
    }

    public static int mirror(int index, int count) {
        int period = count * 2;
        int k = Math.floorMod(index, period);
        return k < count ? k : period - 1 - k;
    }

    public float height(float x, float z) {
        float fx = (x - originX) / spacing;
        float fz = (z - originZ) / spacing;
        int i = (int) Math.floor(fx);
        int j = (int) Math.floor(fz);
        float u = fx - i;
        float v = fz - j;

        float a = sample(i, j);
        float b = sample(i + 1, j);
        float c = sample(i, j + 1);
        float d = sample(i + 1, j + 1);
        return (a + (b - a) * u) * (1 - v) + (c + (d - c) * u) * v;
    }

    public Vertex normal(float x, float z) {
        float e = spacing;
        float dx = height(x + e, z) - height(x - e, z);
        float dz = height(x, z + e) - height(x, z - e);
        return new Vertex(-dx, 2.0f * e, -dz).normalize();
    }

    public boolean inside(float x, float z) {
        return x >= originX && z >= originZ && x <= originX + extent() && z <= originZ + extent();
    }

    public float low() {
        float low = Float.MAX_VALUE;

        for (float h : heights) {
            low = Math.min(low, h);
        }
        return low;
    }

    public float high() {
        float high = -Float.MAX_VALUE;

        for (float h : heights) {
            high = Math.max(high, h);
        }
        return high;
    }

    public float raycast(Vertex origin, Vertex direction, float reach) {
        Vertex ray = direction.normalize();
        float step = spacing * 0.5f;
        float before = 0.0f;

        if (origin.y - height(origin.x, origin.z) < 0.0f) {
            return 0.0f;
        }

        for (float t = step; t <= reach; t += step) {
            float x = origin.x + ray.x * t;
            float y = origin.y + ray.y * t;
            float z = origin.z + ray.z * t;

            if (y - height(x, z) < 0.0f) {
                float low = before;
                float high = t;

                for (int i = 0; i < 12; i++) {
                    float mid = (low + high) * 0.5f;
                    float my = origin.y + ray.y * mid;

                    if (my - height(origin.x + ray.x * mid, origin.z + ray.z * mid) < 0.0f) {
                        high = mid;
                    } else {
                        low = mid;
                    }
                }
                return high;
            }
            before = t;
        }
        return -1.0f;
    }

    public enum Shape {
        MIXED, FLAT, HILLS, MOUNTAINS, ISLAND, VALLEY, EMPTY;

        public static Shape named(String word) {
            return switch (word.toLowerCase(java.util.Locale.ROOT)) {
                case "gemischt", "mixed" -> MIXED;
                case "flach", "flat", "ebene" -> FLAT;
                case "huegel", "hills" -> HILLS;
                case "berge", "mountains", "gebirge" -> MOUNTAINS;
                case "insel", "island" -> ISLAND;
                case "tal", "valley" -> VALLEY;
                case "leer", "empty", "eben" -> EMPTY;
                default -> null;
            };
        }

        public String word() {
            return switch (this) {
                case MIXED -> "gemischt";
                case FLAT -> "flach";
                case HILLS -> "huegel";
                case MOUNTAINS -> "berge";
                case ISLAND -> "insel";
                case VALLEY -> "tal";
                case EMPTY -> "leer";
            };
        }

        public float waterLevel() {
            return switch (this) {
                case ISLAND -> 0.22f;
                case VALLEY -> 0.12f;
                case FLAT, EMPTY -> 0.0f;
                default -> 0.18f;
            };
        }
    }

    public static Heightmap generate(int size, float spacing, float height, long seed, Shape shape) {
        if (shape == null || shape == Shape.MIXED) {
            return generate(size, spacing, height, seed);
        }

        String key = size + "|" + spacing + "|" + height + "|" + seed + "|" + shape;
        Heightmap map = new Heightmap(size, spacing);

        if (shape == Shape.EMPTY) {
            return map;
        }

        synchronized (MADE) {
            float[] known = MADE.get(key);

            if (known != null) {
                System.arraycopy(known, 0, map.heights, 0, known.length);
                return map;
            }
        }

        Noise noise = new Noise(seed);
        Noise warp = new Noise(seed + 101);
        float extent = Math.max(map.extent(), 1.0f);

        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                float u = (float) i / (size - 1) * 2.0f - 1.0f;
                float v = (float) j / (size - 1) * 2.0f - 1.0f;
                float x = u * 1.5f + warp.fractal(u * 1.2f, v * 1.2f, 3) * 0.25f;
                float z = v * 1.5f + warp.fractal(u * 1.2f + 5.2f, v * 1.2f + 1.3f, 3) * 0.25f;
                float detail = noise.fractal(x * 12.0f * extent / 256.0f + 40.0f, z * 12.0f * extent / 256.0f, 4);
                float hills = noise.fractal(x, z, 5) * 0.5f + 0.5f;
                float ridges = noise.ridged(x * 1.4f + 11.0f, z * 1.4f - 7.0f, 6);
                float value;

                switch (shape) {
                    case FLAT -> value = 0.5f + (hills - 0.5f) * 0.08f + detail * 0.01f;
                    case HILLS -> {
                        float rolling = noise.fractal(x * 0.55f + 3.0f, z * 0.55f - 2.0f, 3) * 0.5f + 0.5f;
                        value = (float) Math.pow(rolling, 1.6f) + hills * 0.03f + detail * 0.004f;
                    }
                    case MOUNTAINS -> value = ridges * ridges * 0.85f + hills * 0.25f + detail * 0.02f;
                    case ISLAND -> {
                        float r = (float) Math.sqrt(u * u + v * v) + noise.fractal(u * 2.0f + 3.0f, v * 2.0f, 3) * 0.2f;
                        float land = 1.0f - smooth(0.35f, 0.9f, r);
                        float peaks = ridges * ridges * smooth(0.4f, 0.8f, land);
                        value = land * (0.35f + hills * 0.35f) + peaks * 0.6f + detail * 0.015f;
                    }
                    default -> {
                        float axis = 0.22f * (float) Math.sin(v * 2.6f + seed % 7);
                        float away = Math.abs(u - axis) + noise.fractal(u * 3.0f, v * 3.0f, 3) * 0.06f;
                        float walls = (float) Math.pow(smooth(0.12f, 0.9f, away), 1.4f);
                        value = walls * (0.75f + ridges * 0.5f) + hills * 0.08f + detail * 0.015f;
                    }
                }
                map.heights[j * size + i] = value;
            }
        }

        if (shape == Shape.FLAT) {
            for (int k = 0; k < map.heights.length; k++) {
                map.heights[k] *= height;
            }
        } else {
            map.stretch(0.0f, height);

            if (shape == Shape.HILLS) {
                map.smooth(0.8f);
                map.smooth(0.8f);
            } else {
                map.erode(size * size / (shape == Shape.MOUNTAINS ? 3 : 6), seed);
                map.smooth(0.3f);
            }
            map.stretch(0.0f, height);
        }

        synchronized (MADE) {
            MADE.put(key, map.heights.clone());
        }
        return map;
    }

    public static Heightmap generate(int size, float spacing, float height, long seed) {
        String key = size + "|" + spacing + "|" + height + "|" + seed;
        Heightmap map = new Heightmap(size, spacing);

        synchronized (MADE) {
            float[] known = MADE.get(key);

            if (known != null) {
                System.arraycopy(known, 0, map.heights, 0, known.length);
                return map;
            }
        }

        Noise noise = new Noise(seed);
        Noise warp = new Noise(seed + 101);
        float scale = 1.0f / 260.0f;

        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                float x = (map.originX + i * spacing) * scale;
                float z = (map.originZ + j * spacing) * scale;
                float wx = x + warp.fractal(x * 0.7f, z * 0.7f, 4) * 0.6f;
                float wz = z + warp.fractal(x * 0.7f + 5.2f, z * 0.7f + 1.3f, 4) * 0.6f;

                float hills = noise.fractal(wx, wz, 5) * 0.5f + 0.5f;
                float mountains = noise.ridged(wx * 0.9f + 11.0f, wz * 0.9f - 7.0f, 6);
                float mask = smooth(0.35f, 0.7f, noise.fractal(wx * 0.3f - 3.0f, wz * 0.3f + 2.0f, 3) * 0.5f + 0.5f);
                float value = hills * hills * 0.55f + mountains * mountains * mask * 1.2f;

                map.heights[j * size + i] = value;
            }
        }

        map.stretch(0.0f, height);
        map.erode(size * size / 4, seed);
        map.smooth(0.35f);
        map.stretch(0.0f, height);

        synchronized (MADE) {
            MADE.put(key, map.heights.clone());
        }
        return map;
    }

    public static Heightmap load(String resource, float spacing, float height) {
        try (InputStream in = Resources.open(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("Hoehenbild nicht gefunden: " + resource);
            }

            BufferedImage image = ImageIO.read(in);

            if (image == null) {
                throw new IllegalArgumentException("Hoehenbild nicht lesbar: " + resource);
            }

            int size = Math.min(image.getWidth(), image.getHeight());
            Heightmap map = new Heightmap(size, spacing);
            Raster raster = image.getRaster();
            int bits = raster.getSampleModel().getSampleSize(0);
            float most = (float) ((1L << Math.min(bits, 16)) - 1);

            for (int j = 0; j < size; j++) {
                for (int i = 0; i < size; i++) {
                    map.heights[j * size + i] = raster.getSample(i, j, 0) / most * height;
                }
            }
            return map;
        } catch (IOException failure) {
            throw new IllegalArgumentException("Hoehenbild nicht lesbar: " + resource, failure);
        }
    }

    public static byte[] loadWeights(String resource, int size) {
        try (InputStream in = Resources.open(resource)) {
            BufferedImage image = in == null ? null : ImageIO.read(in);

            if (image == null) {
                throw new IllegalArgumentException("Malbild nicht lesbar: " + resource);
            }
            if (image.getWidth() != size || image.getHeight() != size) {
                throw new IllegalArgumentException("Malbild " + resource + " muss " + size + "x" + size + " Punkte haben");
            }

            Raster raster = image.getRaster();
            int bands = raster.getNumBands();
            byte[] weights = new byte[size * size * 4];

            for (int j = 0; j < size; j++) {
                for (int i = 0; i < size; i++) {
                    for (int band = 0; band < Math.min(bands, 4); band++) {
                        weights[(j * size + i) * 4 + band] = (byte) raster.getSample(i, j, band);
                    }
                }
            }
            return weights;
        } catch (IOException failure) {
            throw new IllegalArgumentException("Malbild nicht lesbar: " + resource, failure);
        }
    }

    public void erode(int drops, long seed) {
        Random random = new Random(seed);
        float inertia = 0.05f;
        float capacity = 4.0f;
        float deposition = 0.3f;
        float erosion = 0.3f;
        float evaporation = 0.02f;
        float minimum = 0.01f;
        float scale = spacing;

        for (int d = 0; d < drops; d++) {
            float x = random.nextFloat() * (size - 2);
            float z = random.nextFloat() * (size - 2);
            float dx = 0.0f;
            float dz = 0.0f;
            float speed = 1.0f;
            float water = 1.0f;
            float sediment = 0.0f;

            for (int life = 0; life < 48; life++) {
                int i = (int) x;
                int j = (int) z;
                float u = x - i;
                float v = z - j;

                float h00 = heights[j * size + i];
                float h10 = heights[j * size + i + 1];
                float h01 = heights[(j + 1) * size + i];
                float h11 = heights[(j + 1) * size + i + 1];

                float gx = (h10 - h00) * (1 - v) + (h11 - h01) * v;
                float gz = (h01 - h00) * (1 - u) + (h11 - h10) * u;
                float here = h00 * (1 - u) * (1 - v) + h10 * u * (1 - v) + h01 * (1 - u) * v + h11 * u * v;

                dx = dx * inertia - gx * (1 - inertia);
                dz = dz * inertia - gz * (1 - inertia);
                float length = (float) Math.sqrt(dx * dx + dz * dz);

                if (length < 1e-6f) {
                    break;
                }

                dx /= length;
                dz /= length;
                x += dx;
                z += dz;

                if (x < 0 || z < 0 || x >= size - 1 || z >= size - 1) {
                    break;
                }

                float next = sampleAt(x, z);
                float drop = next - here;
                float hold = Math.max(-drop / scale * speed * water * capacity, minimum);

                if (sediment > hold || drop > 0) {
                    float amount = drop > 0 ? Math.min(drop, sediment) : (sediment - hold) * deposition;
                    sediment -= amount;
                    spread(i, j, u, v, amount);
                } else {
                    float amount = Math.min((hold - sediment) * erosion, -drop);
                    sediment += amount;
                    dig(x - dx, z - dz, amount);
                }

                speed = (float) Math.sqrt(Math.max(speed * speed - drop / scale * 4.0f, 0.0f));
                water *= 1 - evaporation;
            }
        }
    }

    private float sampleAt(float x, float z) {
        int i = (int) x;
        int j = (int) z;
        float u = x - i;
        float v = z - j;

        return heights[j * size + i] * (1 - u) * (1 - v) + heights[j * size + i + 1] * u * (1 - v)
                + heights[(j + 1) * size + i] * (1 - u) * v + heights[(j + 1) * size + i + 1] * u * v;
    }

    public void stretch(float low, float high) {
        float a = low();
        float b = high();
        float scale = (high - low) / Math.max(b - a, 1e-6f);

        for (int k = 0; k < heights.length; k++) {
            heights[k] = low + (heights[k] - a) * scale;
        }
    }

    private static final int BRUSH = 3;
    private static final float[] WEIGHTS = brush();

    private static float[] brush() {
        int side = BRUSH * 2 + 1;
        float[] weights = new float[side * side];
        float total = 0.0f;

        for (int b = -BRUSH; b <= BRUSH; b++) {
            for (int a = -BRUSH; a <= BRUSH; a++) {
                float w = Math.max(0.0f, BRUSH - (float) Math.sqrt(a * a + b * b));
                weights[(b + BRUSH) * side + a + BRUSH] = w;
                total += w;
            }
        }

        for (int k = 0; k < weights.length; k++) {
            weights[k] /= total;
        }
        return weights;
    }

    private void dig(float x, float z, float amount) {
        int ci = Math.round(x);
        int cj = Math.round(z);
        int side = BRUSH * 2 + 1;

        if (ci < BRUSH || cj < BRUSH || ci >= size - BRUSH || cj >= size - BRUSH) {
            return;
        }

        for (int b = -BRUSH; b <= BRUSH; b++) {
            int row = (cj + b) * size + ci;

            for (int a = -BRUSH; a <= BRUSH; a++) {
                heights[row + a] -= amount * WEIGHTS[(b + BRUSH) * side + a + BRUSH];
            }
        }
    }

    public void smooth(float amount) {
        float[] copy = heights.clone();

        for (int j = 1; j < size - 1; j++) {
            for (int i = 1; i < size - 1; i++) {
                int k = j * size + i;
                float around = (copy[k - 1] + copy[k + 1] + copy[k - size] + copy[k + size]) * 0.25f;
                heights[k] = copy[k] + (around - copy[k]) * amount;
            }
        }
    }

    private boolean inside(int i, int j) {
        return i >= 0 && j >= 0 && i < size && j < size;
    }

    private void spread(int i, int j, float u, float v, float amount) {
        heights[j * size + i] += amount * (1 - u) * (1 - v);
        heights[j * size + i + 1] += amount * u * (1 - v);
        heights[(j + 1) * size + i] += amount * (1 - u) * v;
        heights[(j + 1) * size + i + 1] += amount * u * v;
    }

    private static float smooth(float edge0, float edge1, float x) {
        float t = Math.min(Math.max((x - edge0) / (edge1 - edge0), 0.0f), 1.0f);
        return t * t * (3 - 2 * t);
    }
}
