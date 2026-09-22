package com.example.engine.render;

import java.util.Arrays;

import com.example.engine.math.Matrix;
import com.example.engine.mesh.Mesh;

public final class Occlusion {
    public static final int WIDTH = 256;

    private static final float NEAR = Renderer.NEAR_PLANE;

    private final float[] vp = new float[16];
    private final float[] mvp = new float[16];
    private final float[][] corner = new float[3][4];
    private final float[][] polygon = new float[4][4];
    private final float[][] screen = new float[4][3];

    private float[] layer = new float[0];
    private float[] spare = new float[0];
    private float low;
    private float high;
    private int left;
    private int right;
    private int bottom;
    private int top;
    private float[][] levels = new float[0][];
    private int[] widths = new int[0];
    private int[] heights = new int[0];
    private int width;
    private int height;
    private boolean empty = true;

    public void begin(Matrix viewProjection, float aspect) {
        int wantedHeight = Math.max(16, Math.min(WIDTH, Math.round(WIDTH / Math.max(aspect, 0.1f))));

        if (wantedHeight != height || levels.length == 0) {
            allocate(WIDTH, wantedHeight);
        }

        System.arraycopy(viewProjection.m, 0, vp, 0, 16);
        Arrays.fill(levels[0], 0.0f);
        empty = true;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public float depth(int x, int y) {
        return levels[0][y * width + x];
    }

    public int draw(Mesh mesh, int level, Matrix model, boolean bothSides) {
        multiply(vp, model.m, mvp);

        int[] indices = mesh.allIndices();
        int first = mesh.firstIndex(level);
        int end = first + mesh.triangles(level) * 3;
        int drawn = 0;

        left = width;
        bottom = height;
        right = -1;
        top = -1;

        for (int i = first; i < end; i += 3) {
            for (int k = 0; k < 3; k++) {
                transform(mesh.verts, indices[i + k] * Mesh.STRIDE, corner[k]);
            }

            int count = clipNear();

            for (int k = 0; k < count; k++) {
                float w = polygon[k][3];
                screen[k][0] = (polygon[k][0] / w * 0.5f + 0.5f) * width;
                screen[k][1] = (polygon[k][1] / w * 0.5f + 0.5f) * height;
                screen[k][2] = 1.0f / w;
            }

            for (int k = 2; k < count; k++) {
                if (triangle(screen[0], screen[k - 1], screen[k], bothSides)) {
                    drawn++;
                }
            }
        }

        if (drawn > 0) {
            empty = false;
            merge();
        }
        return drawn;
    }

    public void finish() {
        for (int l = 1; l < levels.length; l++) {
            float[] below = levels[l - 1];
            float[] here = levels[l];
            int bw = widths[l - 1], bh = heights[l - 1];

            for (int y = 0; y < heights[l]; y++) {
                for (int x = 0; x < widths[l]; x++) {
                    int x0 = x * 2, y0 = y * 2;
                    int x1 = Math.min(x0 + 1, bw - 1), y1 = Math.min(y0 + 1, bh - 1);

                    here[y * widths[l] + x] = Math.min(
                            Math.min(below[y0 * bw + x0], below[y0 * bw + x1]),
                            Math.min(below[y1 * bw + x0], below[y1 * bw + x1]));
                }
            }
        }
    }

    public boolean visible(float[] box) {
        if (empty) {
            return true;
        }

        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, nearest = 0.0f;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

        for (int c = 0; c < 8; c++) {
            float x = box[(c & 1) == 0 ? 0 : 3];
            float y = box[(c & 2) == 0 ? 1 : 4];
            float z = box[(c & 4) == 0 ? 2 : 5];

            float cx = vp[0] * x + vp[4] * y + vp[8] * z + vp[12];
            float cy = vp[1] * x + vp[5] * y + vp[9] * z + vp[13];
            float cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];

            if (cw < NEAR) {
                return true;
            }

            float sx = (cx / cw * 0.5f + 0.5f) * width;
            float sy = (cy / cw * 0.5f + 0.5f) * height;

            minX = Math.min(minX, sx);
            maxX = Math.max(maxX, sx);
            minY = Math.min(minY, sy);
            maxY = Math.max(maxY, sy);
            nearest = Math.max(nearest, 1.0f / cw);
        }

        int x0 = Math.max((int) Math.floor(minX) - 1, 0);
        int y0 = Math.max((int) Math.floor(minY) - 1, 0);
        int x1 = Math.min((int) Math.floor(maxX) + 1, width - 1);
        int y1 = Math.min((int) Math.floor(maxY) + 1, height - 1);

        if (x0 > x1 || y0 > y1) {
            return false;
        }

        int level = 0;

        while (level < levels.length - 1 && ((x1 >> level) - (x0 >> level) > 3 || (y1 >> level) - (y0 >> level) > 3)) {
            level++;
        }

        float[] depth = levels[level];
        int w = widths[level];

        for (int y = y0 >> level; y <= y1 >> level; y++) {
            for (int x = x0 >> level; x <= x1 >> level; x++) {
                if (depth[y * w + x] < nearest) {
                    return true;
                }
            }
        }
        return false;
    }

    private void merge() {
        for (int y = bottom; y <= top; y++) {
            for (int x = left; x <= right; x++) {
                int at = y * width + x;
                spare[at] = Math.min(layer[at], Math.min(layer[y * width + Math.max(x - 1, 0)],
                        layer[y * width + Math.min(x + 1, width - 1)]));
            }
        }

        float[] depth = levels[0];

        for (int y = bottom; y <= top; y++) {
            int up = Math.max(y - 1, bottom) * width;
            int down = Math.min(y + 1, top) * width;
            boolean edge = (y == bottom && y > 0) || (y == top && y < height - 1);

            for (int x = left; x <= right; x++) {
                int at = y * width + x;
                float value = edge ? 0.0f : Math.min(spare[at], Math.min(spare[up + x], spare[down + x]));
                depth[at] = Math.max(depth[at], value);
            }
        }

        for (int y = bottom; y <= top; y++) {
            Arrays.fill(layer, y * width + left, y * width + right + 1, 0.0f);
        }
    }

    private void allocate(int w, int h) {
        width = w;
        height = h;
        spare = new float[w * h];
        layer = new float[w * h];

        int count = 1;

        while ((w >> count) > 0 && (h >> count) > 0) {
            count++;
        }

        levels = new float[count][];
        widths = new int[count];
        heights = new int[count];

        for (int l = 0; l < count; l++) {
            widths[l] = Math.max((w + (1 << l) - 1) >> l, 1);
            heights[l] = Math.max((h + (1 << l) - 1) >> l, 1);
            levels[l] = new float[widths[l] * heights[l]];
        }
    }

    private void transform(float[] verts, int at, float[] out) {
        float x = verts[at], y = verts[at + 1], z = verts[at + 2];

        out[0] = mvp[0] * x + mvp[4] * y + mvp[8] * z + mvp[12];
        out[1] = mvp[1] * x + mvp[5] * y + mvp[9] * z + mvp[13];
        out[2] = mvp[2] * x + mvp[6] * y + mvp[10] * z + mvp[14];
        out[3] = mvp[3] * x + mvp[7] * y + mvp[11] * z + mvp[15];
    }

    private int clipNear() {
        int count = 0;

        for (int k = 0; k < 3; k++) {
            float[] a = corner[k];
            float[] b = corner[(k + 1) % 3];
            boolean aIn = a[3] >= NEAR;
            boolean bIn = b[3] >= NEAR;

            if (aIn) {
                System.arraycopy(a, 0, polygon[count++], 0, 4);
            }

            if (aIn != bIn) {
                float t = (NEAR - a[3]) / (b[3] - a[3]);

                for (int i = 0; i < 4; i++) {
                    polygon[count][i] = a[i] + (b[i] - a[i]) * t;
                }
                count++;
            }
        }
        return count;
    }

    private boolean triangle(float[] a, float[] b, float[] c, boolean bothSides) {
        float area = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]);

        if (area < 0.0f) {
            if (!bothSides) {
                return false;
            }
            float[] swap = b;
            b = c;
            c = swap;
            area = -area;
        }

        if (area < 1e-6f) {
            return false;
        }

        int x0 = Math.max((int) Math.floor(Math.min(a[0], Math.min(b[0], c[0]))), 0);
        int y0 = Math.max((int) Math.floor(Math.min(a[1], Math.min(b[1], c[1]))), 0);
        int x1 = Math.min((int) Math.ceil(Math.max(a[0], Math.max(b[0], c[0]))), width - 1);
        int y1 = Math.min((int) Math.ceil(Math.max(a[1], Math.max(b[1], c[1]))), height - 1);

        if (x0 > x1 || y0 > y1) {
            return false;
        }

        float dx = ((b[2] - a[2]) * (c[1] - a[1]) - (c[2] - a[2]) * (b[1] - a[1])) / area;
        float dy = ((c[2] - a[2]) * (b[0] - a[0]) - (b[2] - a[2]) * (c[0] - a[0])) / area;
        boolean any = false;

        for (int y = y0; y <= y1; y++) {
            float py = y + 0.5f;
            low = x0 + 0.5f;
            high = x1 + 0.5f;

            if (!narrow(a, b, py) || !narrow(b, c, py) || !narrow(c, a, py)) {
                continue;
            }

            int from = Math.max((int) Math.ceil(low - 0.5f), x0);
            int to = Math.min((int) Math.floor(high - 0.5f), x1);
            float value = a[2] + dx * (from + 0.5f - a[0]) + dy * (py - a[1]);
            int row = y * width;

            for (int x = from; x <= to; x++, value += dx) {
                if (value > layer[row + x]) {
                    layer[row + x] = value;
                }
            }

            if (from <= to) {
                any = true;
                left = Math.min(left, from);
                right = Math.max(right, to);
                bottom = Math.min(bottom, y);
                top = Math.max(top, y);
            }
        }
        return any;
    }

    private boolean narrow(float[] p, float[] q, float py) {
        float k = p[1] - q[1];
        float m = (q[0] - p[0]) * (py - p[1]) + (q[1] - p[1]) * p[0];

        if (k > 0.0f) {
            low = Math.max(low, -m / k);
        } else if (k < 0.0f) {
            high = Math.min(high, -m / k);
        } else if (m < 0.0f) {
            return false;
        }
        return low <= high;
    }

    private static void multiply(float[] a, float[] b, float[] out) {
        for (int col = 0; col < 4; col++) {
            for (int row = 0; row < 4; row++) {
                float sum = 0.0f;

                for (int k = 0; k < 4; k++) {
                    sum += a[k * 4 + row] * b[col * 4 + k];
                }
                out[col * 4 + row] = sum;
            }
        }
    }
}
