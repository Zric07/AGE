package com.example.engine.render;

import com.example.engine.math.Matrix;
import com.example.engine.math.Vertex;

public class Frustum {
    private final float[][] planes = new float[6][4];

    public void update(Matrix viewProjection) {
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
    }

    public boolean contains(Vertex center, float radius) {
        for (float[] plane : planes) {
            float distance = plane[0] * center.x + plane[1] * center.y
                    + plane[2] * center.z + plane[3];

            if (distance < -radius) {
                return false;
            }
        }
        return true;
    }
}
