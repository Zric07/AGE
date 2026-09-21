package com.example.engine.math;

public class Matrix {
    public float[] m = new float[16];

    public static Matrix identity() {
        Matrix mat = new Matrix();
        mat.m[0] = mat.m[5] = mat.m[10] = mat.m[15] = 1.0f;
        return mat;
    }

    public static Matrix translate(float x, float y, float z) {
        Matrix mat = identity();
        mat.m[12] = x;
        mat.m[13] = y;
        mat.m[14] = z;
        return mat;
    }

    public static Matrix scale(float x, float y, float z) {
        Matrix mat = identity();
        mat.m[0] = x;
        mat.m[5] = y;
        mat.m[10] = z;
        return mat;
    }

    public static Matrix rotateX(float a) {
        Matrix mat = identity();
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        mat.m[5] = c;
        mat.m[9] = -s;
        mat.m[6] = s;
        mat.m[10] = c;
        return mat;
    }

    public static Matrix rotateY(float a) {
        Matrix mat = identity();
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        mat.m[0] = c;
        mat.m[8] = s;
        mat.m[2] = -s;
        mat.m[10] = c;
        return mat;
    }

    public static Matrix rotateZ(float a) {
        Matrix mat = identity();
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        mat.m[0] = c;
        mat.m[4] = -s;
        mat.m[1] = s;
        mat.m[5] = c;
        return mat;
    }

    public static Matrix rotate(Vertex degrees) {
        return rotateY((float) Math.toRadians(degrees.y))
                .multiply(rotateX((float) Math.toRadians(degrees.x)))
                .multiply(rotateZ((float) Math.toRadians(degrees.z)));
    }

    public static Matrix lookAt(Vertex eye, Vertex center, Vertex up) {
        Vertex f = center.subtract(eye).normalize();
        Vertex r = f.cross(up).normalize();
        Vertex u = r.cross(f);

        Matrix mat = identity();
        mat.m[0] = r.x;
        mat.m[4] = r.y;
        mat.m[8] = r.z;
        mat.m[1] = u.x;
        mat.m[5] = u.y;
        mat.m[9] = u.z;
        mat.m[2] = -f.x;
        mat.m[6] = -f.y;
        mat.m[10] = -f.z;
        mat.m[12] = -r.dot(eye);
        mat.m[13] = -u.dot(eye);
        mat.m[14] = f.dot(eye);
        return mat;
    }

    public static Matrix perspective(float fov, float aspect, float near, float far) {
        Matrix mat = new Matrix();
        float f = (float) (1.0 / Math.tan(Math.toRadians(fov) / 2.0));
        mat.m[0] = f / aspect;
        mat.m[5] = f;
        mat.m[10] = -(far + near) / (far - near);
        mat.m[11] = -1.0f;
        mat.m[14] = -(2.0f * far * near) / (far - near);
        return mat;
    }

    public Matrix multiply(Matrix b) {
        Matrix r = new Matrix();
        for (int col = 0; col < 4; col++)
            for (int row = 0; row < 4; row++)
                for (int k = 0; k < 4; k++)
                    r.m[col * 4 + row] += m[k * 4 + row] * b.m[col * 4 + k];
        return r;
    }

    public Matrix normalMatrix() {
        Matrix inv = inverse(this);
        Matrix r = identity();

        r.m[0] = inv.m[0];
        r.m[1] = inv.m[4];
        r.m[2] = inv.m[8];
        r.m[4] = inv.m[1];
        r.m[5] = inv.m[5];
        r.m[6] = inv.m[9];
        r.m[8] = inv.m[2];
        r.m[9] = inv.m[6];
        r.m[10] = inv.m[10];

        return r;
    }

    public static Matrix inverse(Matrix source) {
        float[] m = source.m;
        float[] inv = new float[16];

        inv[0]  =  m[5]*m[10]*m[15] - m[5]*m[11]*m[14] - m[9]*m[6]*m[15] + m[9]*m[7]*m[14] + m[13]*m[6]*m[11] - m[13]*m[7]*m[10];
        inv[4]  = -m[4]*m[10]*m[15] + m[4]*m[11]*m[14] + m[8]*m[6]*m[15] - m[8]*m[7]*m[14] - m[12]*m[6]*m[11] + m[12]*m[7]*m[10];
        inv[8]  =  m[4]*m[9]*m[15]  - m[4]*m[11]*m[13] - m[8]*m[5]*m[15] + m[8]*m[7]*m[13] + m[12]*m[5]*m[11] - m[12]*m[7]*m[9];
        inv[12] = -m[4]*m[9]*m[14]  + m[4]*m[10]*m[13] + m[8]*m[5]*m[14] - m[8]*m[6]*m[13] - m[12]*m[5]*m[10] + m[12]*m[6]*m[9];
        inv[1]  = -m[1]*m[10]*m[15] + m[1]*m[11]*m[14] + m[9]*m[2]*m[15] - m[9]*m[3]*m[14] - m[13]*m[2]*m[11] + m[13]*m[3]*m[10];
        inv[5]  =  m[0]*m[10]*m[15] - m[0]*m[11]*m[14] - m[8]*m[2]*m[15] + m[8]*m[3]*m[14] + m[12]*m[2]*m[11] - m[12]*m[3]*m[10];
        inv[9]  = -m[0]*m[9]*m[15]  + m[0]*m[11]*m[13] + m[8]*m[1]*m[15] - m[8]*m[3]*m[13] - m[12]*m[1]*m[11] + m[12]*m[3]*m[9];
        inv[13] =  m[0]*m[9]*m[14]  - m[0]*m[10]*m[13] - m[8]*m[1]*m[14] + m[8]*m[2]*m[13] + m[12]*m[1]*m[10] - m[12]*m[2]*m[9];
        inv[2]  =  m[1]*m[6]*m[15]  - m[1]*m[7]*m[14]  - m[5]*m[2]*m[15] + m[5]*m[3]*m[14] + m[13]*m[2]*m[7]  - m[13]*m[3]*m[6];
        inv[6]  = -m[0]*m[6]*m[15]  + m[0]*m[7]*m[14]  + m[4]*m[2]*m[15] - m[4]*m[3]*m[14] - m[12]*m[2]*m[7]  + m[12]*m[3]*m[6];
        inv[10] =  m[0]*m[5]*m[15]  - m[0]*m[7]*m[13]  - m[4]*m[1]*m[15] + m[4]*m[3]*m[13] + m[12]*m[1]*m[7]  - m[12]*m[3]*m[5];
        inv[14] = -m[0]*m[5]*m[14]  + m[0]*m[6]*m[13]  + m[4]*m[1]*m[14] - m[4]*m[2]*m[13] - m[12]*m[1]*m[6]  + m[12]*m[2]*m[5];
        inv[3]  = -m[1]*m[6]*m[11]  + m[1]*m[7]*m[10]  + m[5]*m[2]*m[11] - m[5]*m[3]*m[10] - m[9]*m[2]*m[7]   + m[9]*m[3]*m[6];
        inv[7]  =  m[0]*m[6]*m[11]  - m[0]*m[7]*m[10]  - m[4]*m[2]*m[11] + m[4]*m[3]*m[10] + m[8]*m[2]*m[7]   - m[8]*m[3]*m[6];
        inv[11] = -m[0]*m[5]*m[11]  + m[0]*m[7]*m[9]   + m[4]*m[1]*m[11] - m[4]*m[3]*m[9]  - m[8]*m[1]*m[7]   + m[8]*m[3]*m[5];
        inv[15] =  m[0]*m[5]*m[10]  - m[0]*m[6]*m[9]   - m[4]*m[1]*m[10] + m[4]*m[2]*m[9]  + m[8]*m[1]*m[6]   - m[8]*m[2]*m[5];

        float det = m[0]*inv[0] + m[1]*inv[4] + m[2]*inv[8] + m[3]*inv[12];
        if (det == 0.0f) {
            return identity();
        }

        Matrix result = new Matrix();
        for (int i = 0; i < 16; i++) {
            result.m[i] = inv[i] / det;
        }
        return result;
    }

    public float[] toArray() {
        return m;
    }
}