package com.example.engine.terrain;

import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

public final class TerrainBrush {
    public enum Mode { RAISE, LOWER, SMOOTH, FLATTEN, NOISE, PAINT }

    private static final int TILE = 32;
    private static final int SHADE_REACH = 24;

    public Mode mode = Mode.RAISE;
    public float radius = 6.0f;
    public float strength = 0.5f;
    public float hardness = 0.4f;
    public int layer = 1;

    public final class Stroke {
        private final Map<Integer, float[]> heightsBefore = new HashMap<>();
        private final Map<Integer, byte[]> paintBefore = new HashMap<>();
        private final Map<Integer, float[]> heightsAfter = new HashMap<>();
        private final Map<Integer, byte[]> paintAfter = new HashMap<>();
        private final int size;
        private int i0 = Integer.MAX_VALUE;
        private int j0 = Integer.MAX_VALUE;
        private int i1 = -1;
        private int j1 = -1;

        private Stroke(int size) {
            this.size = size;
        }

        public void undo() {
            restore(heightsBefore, paintBefore);
        }

        public void redo() {
            restore(heightsAfter, paintAfter);
        }

        public boolean empty() {
            return i1 < 0;
        }

        private void restore(Map<Integer, float[]> heightTiles, Map<Integer, byte[]> paintTiles) {
            if (terrain == null || terrain.map.size != size) {
                return;
            }
            for (Map.Entry<Integer, float[]> tile : heightTiles.entrySet()) {
                copyHeights(tile.getKey(), tile.getValue(), false);
            }
            for (Map.Entry<Integer, byte[]> tile : paintTiles.entrySet()) {
                copyPaint(tile.getKey(), tile.getValue(), false);
            }

            edited = true;
            terrain.changed(i0, j0, i1, j1);

            if (!heightTiles.isEmpty()) {
                terrain.light(i0 - SHADE_REACH, j0 - SHADE_REACH, i1 + SHADE_REACH, j1 + SHADE_REACH);
            }
        }
    }

    private Terrain terrain;
    private float[] heights;
    private byte[] splat;
    private boolean edited;
    private Stroke stroke;
    private float flatHeight;
    private float[] scratch = new float[0];
    private Noise noise;

    public Terrain terrain() {
        return terrain;
    }

    public boolean edited() {
        return edited;
    }

    public void saved() {
        edited = false;
    }

    public void adopt(Terrain wanted) {
        stroke = null;

        if (wanted == null) {
            terrain = null;
            return;
        }

        boolean keep = edited && heights != null && heights.length == wanted.map.heights.length;

        if (keep) {
            System.arraycopy(heights, 0, wanted.map.heights, 0, heights.length);
            wanted.splat = splat;
            if (terrain != null && terrain.shade != null && terrain.shade.length == wanted.map.size * wanted.map.size) {
                wanted.shade = terrain.shade;
                wanted.changedAll();
            } else {
                wanted.light();
            }
        } else {
            edited = false;
        }

        if (wanted.splat == null) {
            wanted.splat = new byte[wanted.map.size * wanted.map.size * 4];

            for (int k = 0; k < wanted.splat.length; k += 4) {
                wanted.splat[k] = (byte) 255;
            }
        }

        terrain = wanted;
        heights = wanted.map.heights;
        splat = wanted.splat;
    }

    public boolean begin(float x, float z) {
        if (terrain == null) {
            return false;
        }

        stroke = new Stroke(terrain.map.size);
        flatHeight = terrain.height(x, z);
        return true;
    }

    public void apply(float x, float z, float dt) {
        if (stroke == null || terrain == null) {
            return;
        }

        Heightmap map = terrain.map;
        float reach = radius / map.spacing;
        float ci = (x - map.originX) / map.spacing;
        float cj = (z - map.originZ) / map.spacing;
        int a = Math.max((int) Math.floor(ci - reach), 0);
        int b = Math.max((int) Math.floor(cj - reach), 0);
        int c = Math.min((int) Math.ceil(ci + reach), map.size - 1);
        int d = Math.min((int) Math.ceil(cj + reach), map.size - 1);

        if (a > c || b > d) {
            return;
        }

        remember(a, b, c, d);

        if (mode == Mode.PAINT) {
            paint(a, b, c, d, ci, cj, reach, dt);
        } else {
            sculpt(a, b, c, d, ci, cj, reach, dt);
        }

        stroke.i0 = Math.min(stroke.i0, a);
        stroke.j0 = Math.min(stroke.j0, b);
        stroke.i1 = Math.max(stroke.i1, c);
        stroke.j1 = Math.max(stroke.j1, d);
        edited = true;
        terrain.changed(a, b, c, d);
    }

    public Stroke end() {
        Stroke done = stroke;
        stroke = null;

        if (done == null || done.empty()) {
            return null;
        }

        for (int key : done.heightsBefore.keySet()) {
            done.heightsAfter.put(key, copyHeights(key, null, true));
        }
        for (int key : done.paintBefore.keySet()) {
            done.paintAfter.put(key, copyPaint(key, null, true));
        }
        if (!done.heightsBefore.isEmpty()) {
            terrain.light(done.i0 - SHADE_REACH, done.j0 - SHADE_REACH, done.i1 + SHADE_REACH, done.j1 + SHADE_REACH);
        }
        return done;
    }

    public float weight(float distance) {
        float d = distance / Math.max(radius, 0.001f);

        if (d >= 1.0f) {
            return 0.0f;
        }

        float t = Math.min((1.0f - d) / Math.max(1.0f - hardness, 0.001f), 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    public float[] saveHeights(Path file) throws IOException {
        Heightmap map = terrain.map;
        float low = map.low();
        float range = Math.max(map.high() - low, 0.01f);
        BufferedImage image = new BufferedImage(map.size, map.size, BufferedImage.TYPE_USHORT_GRAY);
        WritableRaster raster = image.getRaster();

        for (int j = 0; j < map.size; j++) {
            for (int i = 0; i < map.size; i++) {
                raster.setSample(i, j, 0, Math.round((heights[j * map.size + i] - low) / range * 65535.0f));
            }
        }

        write(image, file);
        return new float[] { low, range };
    }

    public void savePaint(Path file) throws IOException {
        int size = terrain.map.size;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_4BYTE_ABGR);
        WritableRaster raster = image.getRaster();

        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                int k = (j * size + i) * 4;

                for (int band = 0; band < 4; band++) {
                    raster.setSample(i, j, band, splat[k + band] & 0xFF);
                }
            }
        }
        write(image, file);
    }

    private static void write(BufferedImage image, Path file) throws IOException {
        Path folder = file.toAbsolutePath().getParent();

        if (folder != null) {
            Files.createDirectories(folder);
        }
        if (!ImageIO.write(image, "png", file.toFile())) {
            throw new IOException("PNG nicht schreibbar: " + file);
        }
    }

    private void sculpt(int a, int b, int c, int d, float ci, float cj, float reach, float dt) {
        Heightmap map = terrain.map;
        int width = c - a + 3;
        int rows = d - b + 3;

        if (mode == Mode.SMOOTH) {
            if (scratch.length < width * rows) {
                scratch = new float[width * rows];
            }
            for (int j = 0; j < rows; j++) {
                for (int i = 0; i < width; i++) {
                    scratch[j * width + i] = map.sample(a - 1 + i, b - 1 + j);
                }
            }
        }

        float rise = strength * Math.max(radius, 1.0f) * 1.5f * dt;
        float pull = Math.min(strength * 10.0f * dt, 1.0f);

        for (int j = b; j <= d; j++) {
            for (int i = a; i <= c; i++) {
                float w = weight((float) Math.hypot(i - ci, j - cj) * map.spacing);

                if (w <= 0.0f) {
                    continue;
                }

                int k = j * map.size + i;

                switch (mode) {
                    case RAISE -> heights[k] += rise * w;
                    case LOWER -> heights[k] -= rise * w;
                    case FLATTEN -> heights[k] += (flatHeight - heights[k]) * pull * w;
                    case NOISE -> heights[k] += rise * w * 0.6f * bumps(i * map.spacing, j * map.spacing);
                    default -> {
                        int s = (j - b + 1) * width + (i - a + 1);
                        float average = (scratch[s - width - 1] + scratch[s - width] + scratch[s - width + 1] + scratch[s - 1]
                                + scratch[s] + scratch[s + 1] + scratch[s + width - 1] + scratch[s + width]
                                + scratch[s + width + 1]) / 9.0f;
                        heights[k] += (average - heights[k]) * pull * w;
                    }
                }
            }
        }
    }

    private float bumps(float x, float z) {
        if (noise == null) {
            noise = new Noise(4242L);
        }
        float scale = 1.0f / Math.max(radius * 0.35f, 0.5f);
        return noise.fractal(x * scale, z * scale, 3) * 2.0f;
    }

    public Stroke repaint(long seed) {
        if (terrain == null) {
            return null;
        }

        Mode chosen = mode;
        int last = terrain.map.size - 1;
        mode = Mode.PAINT;
        stroke = new Stroke(terrain.map.size);
        remember(0, 0, last, last);
        byte[] own = splat;
        terrain.paint(seed);
        System.arraycopy(terrain.splat, 0, own, 0, own.length);
        terrain.splat = own;
        stroke.i0 = 0;
        stroke.j0 = 0;
        stroke.i1 = last;
        stroke.j1 = last;
        edited = true;
        terrain.changedAll();
        mode = chosen;
        return end();
    }

    private void paint(int a, int b, int c, int d, float ci, float cj, float reach, float dt) {
        int size = terrain.map.size;
        int target = Math.max(0, Math.min(layer, Terrain.MAX_LAYERS - 1));
        float amount = Math.min(strength * 8.0f * dt, 1.0f);
        float[] values = new float[4];

        for (int j = b; j <= d; j++) {
            for (int i = a; i <= c; i++) {
                float w = weight((float) Math.hypot(i - ci, j - cj) * terrain.map.spacing) * amount;

                if (w <= 0.0f) {
                    continue;
                }

                int k = (j * size + i) * 4;
                float others = 0.0f;

                for (int l = 0; l < 4; l++) {
                    values[l] = splat[k + l] & 0xFF;

                    if (l != target) {
                        others += values[l];
                    }
                }

                float wanted = values[target] + (255.0f - values[target]) * w;
                float left = 255.0f - wanted;
                int total = 0;

                for (int l = 0; l < 4; l++) {
                    float value = l == target ? wanted : others > 0.0f ? values[l] / others * left : 0.0f;
                    int rounded = Math.round(value);
                    splat[k + l] = (byte) rounded;
                    total += rounded;
                }
                splat[k + target] = (byte) ((splat[k + target] & 0xFF) + 255 - total);
            }
        }
    }

    private void remember(int a, int b, int c, int d) {
        int tiles = (terrain.map.size + TILE - 1) / TILE;

        for (int tj = b / TILE; tj <= d / TILE; tj++) {
            for (int ti = a / TILE; ti <= c / TILE; ti++) {
                int key = tj * tiles + ti;

                if (mode == Mode.PAINT) {
                    if (!stroke.paintBefore.containsKey(key)) {
                        stroke.paintBefore.put(key, copyPaint(key, null, true));
                    }
                } else if (!stroke.heightsBefore.containsKey(key)) {
                    stroke.heightsBefore.put(key, copyHeights(key, null, true));
                }
            }
        }
    }

    private float[] copyHeights(int key, float[] tile, boolean read) {
        int size = terrain.map.size;
        int tiles = (size + TILE - 1) / TILE;
        int i0 = key % tiles * TILE;
        int j0 = key / tiles * TILE;
        int width = Math.min(TILE, size - i0);
        int rows = Math.min(TILE, size - j0);
        float[] out = read ? new float[width * rows] : tile;

        for (int j = 0; j < rows; j++) {
            if (read) {
                System.arraycopy(heights, (j0 + j) * size + i0, out, j * width, width);
            } else {
                System.arraycopy(tile, j * width, heights, (j0 + j) * size + i0, width);
            }
        }
        return out;
    }

    private byte[] copyPaint(int key, byte[] tile, boolean read) {
        int size = terrain.map.size;
        int tiles = (size + TILE - 1) / TILE;
        int i0 = key % tiles * TILE;
        int j0 = key / tiles * TILE;
        int width = Math.min(TILE, size - i0);
        int rows = Math.min(TILE, size - j0);
        byte[] out = read ? new byte[width * rows * 4] : tile;

        for (int j = 0; j < rows; j++) {
            if (read) {
                System.arraycopy(splat, ((j0 + j) * size + i0) * 4, out, j * width * 4, width * 4);
            } else {
                System.arraycopy(tile, j * width * 4, splat, ((j0 + j) * size + i0) * 4, width * 4);
            }
        }
        return out;
    }
}
