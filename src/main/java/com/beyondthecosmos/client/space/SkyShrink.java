package com.beyondthecosmos.client.space;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/** The projection for something drawn in the sky shrunk toward the eye. */
public final class SkyShrink {
    public static Matrix4f projection(Matrix4f projection, float k) {
        Matrix4f shrunk = new Matrix4f(projection);
        if (projection.m30() == 0 && projection.m31() == 0 && projection.m33() == 0) return shrunk;
        double r2x = projection.m02(), r2y = projection.m12(), r2z = projection.m22();
        double r3x = projection.m03(), r3y = projection.m13(), r3z = projection.m23();
        double r3 = r3x * r3x + r3y * r3y + r3z * r3z;
        if (r3 < 1e-12) return shrunk;
        double c = -(r2x * r3x + r2y * r3y + r2z * r3z) / r3, d = projection.m32() + c * projection.m33();
        return shrunk.setColumn(3, new Vector4f(projection.m30() * k, projection.m31() * k,
                (float) (projection.m32() * k + (1 - k) * d), projection.m33() * k));
    }

    private SkyShrink() {}
}
