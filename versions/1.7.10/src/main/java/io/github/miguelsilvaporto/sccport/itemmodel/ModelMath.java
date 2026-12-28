/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Small 4x4 matrix helpers for the item model loader and the 1.7.10 renderers.
 * The model format and the display transform semantics follow Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), x/assets/scc/models/item.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

/** Column-major 4x4 matrices, the layout OpenGL expects. */
public final class ModelMath {

    private ModelMath() {}

    public static float[] identity() {
        return new float[] { 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F,
            1.0F };
    }

    public static float[] translation(float x, float y, float z) {
        float[] m = identity();
        m[12] = x;
        m[13] = y;
        m[14] = z;
        return m;
    }

    public static float[] scale(float x, float y, float z) {
        float[] m = identity();
        m[0] = x;
        m[5] = y;
        m[10] = z;
        return m;
    }

    public static float[] rotationX(float degrees) {
        double radians = Math.toRadians(degrees);
        float c = (float) Math.cos(radians);
        float s = (float) Math.sin(radians);
        float[] m = identity();
        m[5] = c;
        m[6] = s;
        m[9] = -s;
        m[10] = c;
        return m;
    }

    public static float[] rotationY(float degrees) {
        double radians = Math.toRadians(degrees);
        float c = (float) Math.cos(radians);
        float s = (float) Math.sin(radians);
        float[] m = identity();
        m[0] = c;
        m[2] = -s;
        m[8] = s;
        m[10] = c;
        return m;
    }

    public static float[] rotationZ(float degrees) {
        double radians = Math.toRadians(degrees);
        float c = (float) Math.cos(radians);
        float s = (float) Math.sin(radians);
        float[] m = identity();
        m[0] = c;
        m[1] = s;
        m[4] = -s;
        m[5] = c;
        return m;
    }

    public static float[] rotationAxis(int axis, float degrees) {
        switch (axis) {
            case 0:
                return rotationX(degrees);
            case 1:
                return rotationY(degrees);
            case 2:
                return rotationZ(degrees);
            default:
                return identity();
        }
    }

    /**
     * Same as JOML Quaternionf.rotationXYZ, which is rotationX(x).rotateY(y).rotateZ(z): the matrix is
     * Rx * Ry * Rz, so a point is turned by Z first.
     */
    public static float[] rotationXYZ(float x, float y, float z) {
        return multiply(rotationX(x), multiply(rotationY(y), rotationZ(z)));
    }

    /** Returns a * b: b is applied to the point first. */
    public static float[] multiply(float[] a, float[] b) {
        float[] out = new float[16];
        for (int col = 0; col < 4; col++) {
            for (int row = 0; row < 4; row++) {
                float sum = 0.0F;
                for (int k = 0; k < 4; k++) {
                    sum += a[k * 4 + row] * b[col * 4 + k];
                }
                out[col * 4 + row] = sum;
            }
        }
        return out;
    }

    public static float[] inverse(float[] m) {
        double m00 = m[0], m01 = m[4], m02 = m[8];
        double m10 = m[1], m11 = m[5], m12 = m[9];
        double m20 = m[2], m21 = m[6], m22 = m[10];
        double det = m00 * (m11 * m22 - m12 * m21) - m01 * (m10 * m22 - m12 * m20) + m02 * (m10 * m21 - m11 * m20);
        if (Math.abs(det) < 1.0E-12D) {
            return identity();
        }
        float invDet = (float) (1.0D / det);
        float[] out = identity();
        out[0] = (float) (m11 * m22 - m12 * m21) * invDet;
        out[1] = (float) (m12 * m20 - m10 * m22) * invDet;
        out[2] = (float) (m10 * m21 - m11 * m20) * invDet;
        out[4] = (float) (m02 * m21 - m01 * m22) * invDet;
        out[5] = (float) (m00 * m22 - m02 * m20) * invDet;
        out[6] = (float) (m01 * m20 - m00 * m21) * invDet;
        out[8] = (float) (m01 * m12 - m02 * m11) * invDet;
        out[9] = (float) (m02 * m10 - m00 * m12) * invDet;
        out[10] = (float) (m00 * m11 - m01 * m10) * invDet;
        double tx = m[12], ty = m[13], tz = m[14];
        out[12] = (float) (-(out[0] * tx + out[4] * ty + out[8] * tz));
        out[13] = (float) (-(out[1] * tx + out[5] * ty + out[9] * tz));
        out[14] = (float) (-(out[2] * tx + out[6] * ty + out[10] * tz));
        return out;
    }

    public static void transformPoint(float[] m, float x, float y, float z, float[] out) {
        out[0] = m[0] * x + m[4] * y + m[8] * z + m[12];
        out[1] = m[1] * x + m[5] * y + m[9] * z + m[13];
        out[2] = m[2] * x + m[6] * y + m[10] * z + m[14];
    }

    public static void transformDirection(float[] m, float x, float y, float z, float[] out) {
        out[0] = m[0] * x + m[4] * y + m[8] * z;
        out[1] = m[1] * x + m[5] * y + m[9] * z;
        out[2] = m[2] * x + m[6] * y + m[10] * z;
        normalize(out);
    }

    public static void normalize(float[] v) {
        float length = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (length > 1.0E-7F) {
            v[0] /= length;
            v[1] /= length;
            v[2] /= length;
        }
    }
}
