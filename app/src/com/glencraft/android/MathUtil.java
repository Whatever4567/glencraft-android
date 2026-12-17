package com.glencraft.android;

/** Minimal matrix helpers for OpenGL ES 2.0. */
public final class MathUtil {
    private MathUtil() {}

    public static void setIdentity(float[] m) {
        for (int i = 0; i < 16; i++) m[i] = 0f;
        m[0] = m[5] = m[10] = m[15] = 1f;
    }

    public static void perspective(float[] m, float fovyDeg, float aspect, float zNear, float zFar) {
        float f = (float) (1.0 / Math.tan(Math.toRadians(fovyDeg) * 0.5));
        for (int i = 0; i < 16; i++) m[i] = 0f;
        m[0] = f / aspect;
        m[5] = f;
        m[10] = (zFar + zNear) / (zNear - zFar);
        m[11] = -1f;
        m[14] = (2f * zFar * zNear) / (zNear - zFar);
    }

    public static void lookAt(float[] m,
                              float eyeX, float eyeY, float eyeZ,
                              float centerX, float centerY, float centerZ,
                              float upX, float upY, float upZ) {
        float fx = centerX - eyeX;
        float fy = centerY - eyeY;
        float fz = centerZ - eyeZ;
        float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (fl < 1e-6f) fl = 1e-6f;
        fx /= fl; fy /= fl; fz /= fl;

        float sx = fy * upZ - fz * upY;
        float sy = fz * upX - fx * upZ;
        float sz = fx * upY - fy * upX;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-6f) sl = 1e-6f;
        sx /= sl; sy /= sl; sz /= sl;

        float ux = sy * fz - sz * fy;
        float uy = sz * fx - sx * fz;
        float uz = sx * fy - sy * fx;

        m[0] = sx;  m[4] = sy;  m[8] = sz;  m[12] = 0f;
        m[1] = ux;  m[5] = uy;  m[9] = uz;  m[13] = 0f;
        m[2] = -fx; m[6] = -fy; m[10] = -fz; m[14] = 0f;
        m[3] = 0f;  m[7] = 0f;  m[11] = 0f; m[15] = 1f;

        float[] t = new float[16];
        setIdentity(t);
        t[12] = -eyeX; t[13] = -eyeY; t[14] = -eyeZ;
        multiply(m, m, t);
    }

    public static void multiply(float[] result, float[] a, float[] b) {
        float[] r = new float[16];
        for (int c = 0; c < 4; c++) {
            for (int row = 0; row < 4; row++) {
                r[c * 4 + row] =
                    a[0 * 4 + row] * b[c * 4 + 0] +
                    a[1 * 4 + row] * b[c * 4 + 1] +
                    a[2 * 4 + row] * b[c * 4 + 2] +
                    a[3 * 4 + row] * b[c * 4 + 3];
            }
        }
        System.arraycopy(r, 0, result, 0, 16);
    }

    public static void ortho(float[] m, float left, float right, float bottom, float top, float near, float far) {
        for (int i = 0; i < 16; i++) m[i] = 0f;
        m[0] = 2f / (right - left);
        m[5] = 2f / (top - bottom);
        m[10] = -2f / (far - near);
        m[12] = -(right + left) / (right - left);
        m[13] = -(top + bottom) / (top - bottom);
        m[14] = -(far + near) / (far - near);
        m[15] = 1f;
    }
}
