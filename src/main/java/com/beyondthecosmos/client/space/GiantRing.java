package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.PlanetShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Jupiter's ring: a thin ring of fine dust in the plane of its equator. */
public final class GiantRing {
    private static ShaderInstance shader;
    static void setShader(ShaderInstance loaded) { shader = loaded; }
    private static final double REACH = 3.2;
    private static double reach() { return PlanetShape.round() ? REACH : REACH * Math.sqrt(2); }
    static boolean drawn;
    public static boolean drawn() { return drawn; }

    static void draw(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha) {
        drawn = false;
        if (shader == null || alpha <= 0.004f) return;
        double time = scene.gameTime();
        Vec3 offset = body.center(time).subtract(scene.observerPosition());
        double distance = offset.length(), radius = body.halfSize();
        if (distance < 1) return;
        Vec3 toSun = scene.sunFrom(body);
        if (distance > 8 * radius && offset.scale(1 / distance).dot(toSun) < 0.5) return;
        double scale = 100 / distance;
        Vec3 center = scene.directionToLocal(offset).scale(scale);
        var turn = new Matrix3f(view);
        var viewCenter = turn.transform(vector(center));
        var viewNormal = turn.transform(vector(scene.directionToLocal(body.spinAxis()))).normalize();
        var viewSun = turn.transform(vector(scene.directionToLocal(toSun))).normalize();
        var frame = new Matrix3f();
        for (int axis = 0; axis < 3; axis++) {
            Vec3 local = new Vec3(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
            Vec3 space = scene.localFrame() == null ? local : scene.localFrame().toSpace(local);
            frame.setColumn(axis, vector(body.toBodyDirection(space, time)));
        }
        frame.mul(new Matrix3f(view).invert());
        shader.safeGetUniform("RingCenter").set(viewCenter.x, viewCenter.y, viewCenter.z);
        shader.safeGetUniform("RingNormal").set(viewNormal.x, viewNormal.y, viewNormal.z);
        shader.safeGetUniform("SunDir").set(viewSun.x, viewSun.y, viewSun.z);
        shader.safeGetUniform("BodyFrame").set(frame);
        shader.safeGetUniform("Radius").set((float) (radius * scale));
        shader.safeGetUniform("Round").set(PlanetShape.round() ? 1f : 0f);
        shader.safeGetUniform("Strength").set(alpha);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        SkyBlend.additive();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(() -> shader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        RoundPlanets.cover(center, reach() * radius * scale, point -> buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z));
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        drawn = true;
    }

    private static Vector3f vector(Vec3 value) { return new Vector3f((float) value.x, (float) value.y, (float) value.z); }
    private GiantRing() {}
}
