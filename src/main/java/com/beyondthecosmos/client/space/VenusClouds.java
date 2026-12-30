package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CubeFace;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Venus's cloud cover seen from outside. */
final class VenusClouds {
    private static ShaderInstance shader;
    static void setShader(ShaderInstance loaded) { shader = loaded; }
    private static final int GRID = 32;
    private static final float[] points = new float[(GRID + 1) * (GRID + 1) * 3], colours = new float[(GRID + 1) * (GRID + 1) * 3];
    private static final double CLOUD_TURN_TICKS = 12_000;
    private static final double BILLOW_BLOCKS = 140;

    static double altitude(CelestialBody body) {
        return 1 + (VenusDimensionEffects.DECK_TOP - CelestialBody.SURFACE_DATUM) / body.surfaceScale() / body.halfSize();
    }

    static void draw(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha) {
        double time = scene.gameTime();
        Vec3 offset = body.center(time).subtract(scene.observerPosition()), toSun = scene.sunFrom(body);
        double scale = 100 / Math.max(1, offset.length());
        Vec3 center = scene.directionToLocal(offset).scale(scale);
        double halfSize = body.halfSize() * scale * altitude(body);
        RenderSystem.enableBlend();
        SkyBlend.over();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        if (shader != null) {
            var frame = new Matrix3f();
            for (int axis = 0; axis < 3; axis++) {
                Vec3 local = new Vec3(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
                Vec3 space = scene.localFrame() == null ? local : scene.localFrame().toSpace(local);
                Vec3 bodyAxis = body.toBodyDirection(space, time);
                frame.setColumn(axis, new Vector3f((float) bodyAxis.x, (float) bodyAxis.y, (float) bodyAxis.z));
            }
            frame.mul(new Matrix3f(view).invert());
            var viewCenter = view.transformPosition(new Vector3f((float) center.x, (float) center.y, (float) center.z));
            shader.safeGetUniform("CloudFrame").set(frame);
            shader.safeGetUniform("CloudCenter").set(viewCenter.x, viewCenter.y, viewCenter.z);
            shader.safeGetUniform("CloudHalfSize").set((float) halfSize);
            shader.safeGetUniform("CloudTurn").set((float) (time % CLOUD_TURN_TICKS / CLOUD_TURN_TICKS * 2 * Math.PI));
            shader.safeGetUniform("CloudTime").set((float) ((time % 1_728_000) / 20.0));
            Vec3 sun = body.toBodyDirection(toSun, time).normalize();
            shader.safeGetUniform("SunDir").set((float) sun.x, (float) sun.y, (float) sun.z);
            double above = (body.distanceToSurface(scene.observerPosition(), time) - (altitude(body) - 1) * body.halfSize()) * body.surfaceScale();
            shader.safeGetUniform("Detail").set((float) (1 - VenusDimensionEffects.smooth((above - 200) / 1800)));
            shader.safeGetUniform("DetailScale").set((float) (body.halfSize() * altitude(body) * body.surfaceScale() / BILLOW_BLOCKS));
            shader.safeGetUniform("Exposure").set((float) PlanetLight.exposure(body, scene));
            shader.safeGetUniform("Minnaert").set((float) PlanetLight.MINNAERT);
            shader.safeGetUniform("TwilightStrength").set((float) PlanetLight.twilightStrength(body));
            shader.safeGetUniform("TwilightReach").set((float) PlanetLight.twilightReach(body));
            shader.safeGetUniform("DisplayGamma").set((float) PlanetLight.DISPLAY_GAMMA);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        }
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;
        double exposure = PlanetLight.exposure(body, scene);
        for (var face : CubeFace.values()) {
            var frame = body.faceFrame(face, time);
            Vec3 normal = scene.directionToLocal(frame.up());
            Vec3 faceCenter = center.add(normal.scale(halfSize));
            if (normal.dot(faceCenter) >= 0) continue;
            Vec3 right = scene.directionToLocal(frame.east()).scale(halfSize), north = scene.directionToLocal(frame.north()).scale(halfSize);
            for (int j = 0; j <= GRID; j++) for (int i = 0; i <= GRID; i++) light(scene, body, toSun, frame, faceCenter, right, north, i, j, exposure);
            for (int j = 0; j < GRID; j++) for (int i = 0; i < GRID; i++) {
                vertex(buffer, view, i, j, alpha);
                vertex(buffer, view, i, j + 1, alpha);
                vertex(buffer, view, i + 1, j + 1, alpha);
                vertex(buffer, view, i + 1, j, alpha);
            }
            any = true;
        }
        if (any) BufferUploader.drawWithShader(buffer.buildOrThrow());
        else buffer.build();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void light(SpaceScene scene, CelestialBody body, Vec3 toSun, CelestialBody.SurfaceFrame frame, Vec3 faceCenter,
                              Vec3 right, Vec3 north, int i, int j, double exposure) {
        double u = i * 2.0 / GRID - 1, v = j * 2.0 / GRID - 1;
        Vec3 point = faceCenter.add(right.scale(u)).add(north.scale(v));
        int k = (j * (GRID + 1) + i) * 3;
        points[k] = (float) point.x; points[k + 1] = (float) point.y; points[k + 2] = (float) point.z;
        if (shader != null) {
            colours[k] = colours[k + 1] = colours[k + 2] = 1;
            return;
        }
        Vec3 normal = PlanetLight.normal(frame.up().add(frame.east().scale(u)).add(frame.north().scale(v)));
        double sun = PlanetLight.sun(normal, toSun), seen = scene.directionToLocal(normal).dot(point.normalize().scale(-1));
        double light = PlanetLight.surface(body, sun, seen, 1, exposure), warm = PlanetLight.twilight(sun) * 0.5;
        colours[k] = (float) Math.min(1, light * (1 + warm * 0.25)) * 0.92f;
        colours[k + 1] = (float) (light * (1 - warm * 0.2)) * 0.92f * 0.88f;
        colours[k + 2] = (float) (light * (1 - warm * 0.55)) * 0.92f * 0.7f;
    }
    private static void vertex(BufferBuilder buffer, Matrix4f view, int i, int j, float alpha) {
        int k = (j * (GRID + 1) + i) * 3;
        buffer.addVertex(view, points[k], points[k + 1], points[k + 2]).setColor(colours[k], colours[k + 1], colours[k + 2], alpha);
    }
    private VenusClouds() {}
}
