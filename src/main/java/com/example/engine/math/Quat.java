package com.example.engine.math;

public final class Quat {
    private Quat() {
    }

    public static void slerp(float[] a, int ai, float[] b, int bi, float t, float[] out, int oi) {
        float bx = b[bi], by = b[bi + 1], bz = b[bi + 2], bw = b[bi + 3];
        float dot = a[ai] * bx + a[ai + 1] * by + a[ai + 2] * bz + a[ai + 3] * bw;

        if (dot < 0.0f) {
            dot = -dot;
            bx = -bx;
            by = -by;
            bz = -bz;
            bw = -bw;
        }

        float wa;
        float wb;

        if (dot > 0.9995f) {
            wa = 1.0f - t;
            wb = t;
        } else {
            float angle = (float) Math.acos(dot);
            float sin = (float) Math.sin(angle);

            wa = (float) Math.sin((1.0f - t) * angle) / sin;
            wb = (float) Math.sin(t * angle) / sin;
        }

        out[oi] = a[ai] * wa + bx * wb;
        out[oi + 1] = a[ai + 1] * wa + by * wb;
        out[oi + 2] = a[ai + 2] * wa + bz * wb;
        out[oi + 3] = a[ai + 3] * wa + bw * wb;
        normalize(out, oi);
    }

    public static void normalize(float[] q, int i) {
        float length = (float) Math.sqrt(q[i] * q[i] + q[i + 1] * q[i + 1] + q[i + 2] * q[i + 2] + q[i + 3] * q[i + 3]);

        if (length < 1e-8f) {
            q[i] = 0.0f;
            q[i + 1] = 0.0f;
            q[i + 2] = 0.0f;
            q[i + 3] = 1.0f;
            return;
        }

        q[i] /= length;
        q[i + 1] /= length;
        q[i + 2] /= length;
        q[i + 3] /= length;
    }

    public static void compose(float[] t, int ti, float[] r, int ri, float[] s, int si, float[] out, int oi) {
        float x = r[ri], y = r[ri + 1], z = r[ri + 2], w = r[ri + 3];
        float sx = s[si], sy = s[si + 1], sz = s[si + 2];

        out[oi] = (1 - 2 * (y * y + z * z)) * sx;
        out[oi + 1] = (2 * (x * y + z * w)) * sx;
        out[oi + 2] = (2 * (x * z - y * w)) * sx;
        out[oi + 3] = 0.0f;
        out[oi + 4] = (2 * (x * y - z * w)) * sy;
        out[oi + 5] = (1 - 2 * (x * x + z * z)) * sy;
        out[oi + 6] = (2 * (y * z + x * w)) * sy;
        out[oi + 7] = 0.0f;
        out[oi + 8] = (2 * (x * z + y * w)) * sz;
        out[oi + 9] = (2 * (y * z - x * w)) * sz;
        out[oi + 10] = (1 - 2 * (x * x + y * y)) * sz;
        out[oi + 11] = 0.0f;
        out[oi + 12] = t[ti];
        out[oi + 13] = t[ti + 1];
        out[oi + 14] = t[ti + 2];
        out[oi + 15] = 1.0f;
    }

    public static void multiply(float[] a, int ai, float[] b, int bi, float[] out, int oi) {
        for (int col = 0; col < 4; col++) {
            float b0 = b[bi + col * 4], b1 = b[bi + col * 4 + 1], b2 = b[bi + col * 4 + 2], b3 = b[bi + col * 4 + 3];

            for (int row = 0; row < 4; row++) {
                out[oi + col * 4 + row] = a[ai + row] * b0 + a[ai + 4 + row] * b1
                        + a[ai + 8 + row] * b2 + a[ai + 12 + row] * b3;
            }
        }
    }
}
