package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.mojang.blaze3d.systems.RenderSystem;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** Sky quads that cannot reach the screen. */
public final class SkyCull {
    public static long quadsDrawn, quadsLeftOut;

    private final double x0, x1, x2, x3, y0, y1, y2, y3, w0, w1, w2, w3;

    private SkyCull(Matrix4f m) {
        x0 = m.m00(); x1 = m.m10(); x2 = m.m20(); x3 = m.m30();
        y0 = m.m01(); y1 = m.m11(); y2 = m.m21(); y3 = m.m31();
        w0 = m.m03(); w1 = m.m13(); w2 = m.m23(); w3 = m.m33();
    }

    @Nullable
    static SkyCull now(Matrix4f view) {
        if (SpaceSkyRenderer.leaveNothingOut || ShaderPacks.inUse()) return null;
        return new SkyCull(new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(view));
    }

    int code(double x, double y, double z) {
        double cx = x0 * x + x1 * y + x2 * z + x3;
        double cy = y0 * x + y1 * y + y2 * z + y3;
        double cw = w0 * x + w1 * y + w2 * z + w3;
        double margin = 1.0E-3 * (Math.abs(cw) + 1);
        int code = 0;
        if (cx > cw + margin) code |= 1;
        if (cx < -cw - margin) code |= 2;
        if (cy > cw + margin) code |= 4;
        if (cy < -cw - margin) code |= 8;
        return code;
    }
}
