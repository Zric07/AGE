package com.example.engine.render;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;

public class Frustum {
    public static final int OUTSIDE = 0;
    public static final int PARTLY = 1;
    public static final int INSIDE = 2;

    private final float[][] planes = new float[6][4];
    private int used = 6;

    public void update(Matrix viewProjection) {
        update(viewProjection, true);
    }

    public void update(Matrix viewProjection, boolean depth) {
        float[] m = viewProjection.m;

        for (int i = 0; i < 4; i++) {
            float row0 = m[i * 4];
            float row1 = m[i * 4 + 1];
            float row2 = m[i * 4 + 2];
            float row3 = m[i * 4 + 3];

            planes[0][i] = row3 + row0;
            planes[1][i] = row3 - row0;
            planes[2][i] = row3 + row1;
            planes[3][i] = row3 - row1;
            planes[4][i] = row3 + row2;
            planes[5][i] = row3 - row2;
        }

        for (float[] plane : planes) {
            float length = (float) Math.sqrt(plane[0] * plane[0]
                    + plane[1] * plane[1] + plane[2] * plane[2]);

            if (length > 0.0f) {
                for (int i = 0; i < 4; i++) {
                    plane[i] /= length;
                }
            }
        }

        used = depth ? 6 : 4;
    }

    public boolean contains(Vertex center, float radius) {
        for (int p = 0; p < used; p++) {
            float[] plane = planes[p];
            float distance = plane[0] * center.x + plane[1] * center.y
                    + plane[2] * center.z + plane[3];

            if (distance < -radius) {
                return false;
            }
        }
        return true;
    }

    public int test(float[] box) {
        int result = INSIDE;

        for (int p = 0; p < used; p++) {
            float[] plane = planes[p];
            float far = plane[3];
            float near = plane[3];

            for (int i = 0; i < 3; i++) {
                float low = plane[i] * box[i];
                float high = plane[i] * box[i + 3];
                far += Math.max(low, high);
                near += Math.min(low, high);
            }

            if (far < 0.0f) {
                return OUTSIDE;
            }
            if (near < 0.0f) {
                result = PARTLY;
            }
        }
        return result;
    }
}
