package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CubeFace;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Earth's drifting cloud layer as seen from outside. */
final class EarthClouds {
    private static ShaderInstance shader;
    static void setShader(ShaderInstance loaded) { shader = loaded; }
    private static final ResourceLocation TEXTURE = CelestialBodies.id("dynamic/earth_clouds");
    private static final int SIZE = 128, GRID = 8;
    private static final double ALTITUDE = 1.003;
    private static boolean created;

    private record Layer(double scale, double speedU, double speedV, float alpha) {}
    private static final Layer[] LAYERS = {new Layer(1, 1 / 52_000.0, 1 / 140_000.0, 0.92f), new Layer(1.9, -1 / 31_000.0, 1 / 77_000.0, 0.5f)};
    private static final Layer WHOLE = new Layer(1, 0, 0, 1f);

    private static void create() {
        if (created) return;
        created = true;
        var image = new NativeImage(SIZE, SIZE, false);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            double n = 0.55 * noise(x, y, 16, 11) + 0.30 * noise(x, y, 32, 23) + 0.15 * noise(x, y, 64, 37);
            int argb;
            if (n > 0.625) argb = 0xF0FFFFFF;
            else if (n > 0.565) argb = 0xB0E4ECF4;
            else argb = 0;
            int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
            image.setPixelRGBA(x, y, (a << 24) | (b << 16) | (g << 8) | r);
        }
        var texture = new DynamicTexture(image);
        texture.setFilter(false, false);
        Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
        texture.bind();
        GlStateManager._texParameter(3553, 10242, 10497);
        GlStateManager._texParameter(3553, 10243, 10497);
    }

    private static double noise(int x, int y, int period, int seed) {
        double cell = SIZE / (double) period;
        double fx = x / cell, fy = y / cell;
        int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy);
        double tx = fx - x0, ty = fy - y0;
        tx = tx * tx * (3 - 2 * tx); ty = ty * ty * (3 - 2 * ty);
        double a = lattice(x0, y0, period, seed), b = lattice(x0 + 1, y0, period, seed);
        double c = lattice(x0, y0 + 1, period, seed), d = lattice(x0 + 1, y0 + 1, period, seed);
        return (a + (b - a) * tx) + ((c + (d - c) * tx) - (a + (b - a) * tx)) * ty;
    }
    private static double lattice(int x, int y, int period, int seed) {
        int h = Math.floorMod(x, period) * 374761393 + Math.floorMod(y, period) * 668265263 + seed * 2147483647;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0;
    }

    static float shownAt(double aboveCrossing) {
        double ground = aboveCrossing * CelestialBodies.EARTH.surfaceScale();
        double t = Math.clamp((ground - 0.5) / 15, 0, 1);
        return (float) (t * t * (3 - 2 * t));
    }
    static void clouds(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha) {
        draw(body, scene, view, alpha, false);
    }
    static void shadows(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha) {
        draw(body, scene, view, alpha, true);
    }

    private static void draw(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha, boolean shadow) {
        create();
        double time = scene.gameTime();
        Vec3 offset = body.center(time).subtract(scene.observerPosition()), toSun = scene.sunFrom(body);
        double scale = 100 / Math.max(1, offset.length());
        Vec3 center = scene.directionToLocal(offset).scale(scale);
        double halfSize = body.halfSize() * scale * (shadow ? 1.0004 : ALTITUDE);
        RenderSystem.enableBlend();
        SkyBlend.over();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        boolean shaded = shader != null;
        if (shaded) {
            var frame = new Matrix3f();
            for (int axis = 0; axis < 3; axis++) {
                Vec3 local = new Vec3(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
                Vec3 space = scene.localFrame() == null ? local : scene.localFrame().toSpace(local);
                Vec3 bodyAxis = body.toBodyDirection(space, time);
                frame.setColumn(axis, new Vector3f((float) bodyAxis.x, (float) bodyAxis.y, (float) bodyAxis.z));
            }
            Vec3 sun = body.toBodyDirection(toSun, time).scale(0.012);
            frame.mul(new Matrix3f(view).invert());
            var viewCenter = view.transformPosition(new Vector3f((float) center.x, (float) center.y, (float) center.z));
            shader.safeGetUniform("CloudFrame").set(frame);
            shader.safeGetUniform("CloudCenter").set(viewCenter.x, viewCenter.y, viewCenter.z);
            shader.safeGetUniform("CloudHalfSize").set((float) halfSize);
            shader.safeGetUniform("CloudTime").set((float) ((time % 432_000) / 20.0));
            shader.safeGetUniform("CloudShadow").set(shadow ? 1f : 0f);
            shader.safeGetUniform("ShadowShift").set((float) sun.x, (float) sun.y, (float) sun.z);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, TEXTURE);
        }
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any = false;
        double exposure = PlanetLight.exposure(body, scene);
        for (var face : CubeFace.values()) {
            var frame = body.faceFrame(face, time);
            Vec3 normal = scene.directionToLocal(frame.up());
            Vec3 faceCenter = center.add(normal.scale(halfSize));
            if (normal.dot(faceCenter) >= 0) continue;
            Vec3 right = scene.directionToLocal(frame.east()).scale(halfSize), north = scene.directionToLocal(frame.north()).scale(halfSize);
            double up = frame.up().dot(toSun);
            if (shadow && up < 0.08) continue;
            double shiftU = shadow ? Math.clamp(frame.east().dot(toSun) / up, -3, 3) * 0.004 : 0;
            double shiftV = shadow ? Math.clamp(frame.north().dot(toSun) / up, -3, 3) * 0.004 : 0;
            for (int l = 0; l < (shadow || shaded ? 1 : LAYERS.length); l++) {
                Layer layer = shaded ? WHOLE : LAYERS[l];
                double baseU = (face.ordinal() * 0.31 + time * layer.speedU) % 1.0 + shiftU, baseV = (face.ordinal() * 0.17 + time * layer.speedV) % 1.0 + shiftV;
                for (int j = 0; j < GRID; j++) for (int i = 0; i < GRID; i++) {
                    vertex(buffer, view, toSun, frame, faceCenter, right, north, i, j, baseU, baseV, layer, alpha, shadow, exposure);
                    vertex(buffer, view, toSun, frame, faceCenter, right, north, i, j + 1, baseU, baseV, layer, alpha, shadow, exposure);
                    vertex(buffer, view, toSun, frame, faceCenter, right, north, i + 1, j + 1, baseU, baseV, layer, alpha, shadow, exposure);
                    vertex(buffer, view, toSun, frame, faceCenter, right, north, i + 1, j, baseU, baseV, layer, alpha, shadow, exposure);
                }
                any = true;
            }
        }
        if (any) BufferUploader.drawWithShader(buffer.buildOrThrow());
        else buffer.build();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void vertex(BufferBuilder buffer, Matrix4f view, Vec3 toSun, CelestialBody.SurfaceFrame frame, Vec3 faceCenter,
                               Vec3 right, Vec3 north, int i, int j, double baseU, double baseV, Layer layer,
                               float alpha, boolean shadow, double exposure) {
        double u = i * 2.0 / GRID - 1, v = j * 2.0 / GRID - 1;
        Vec3 point = faceCenter.add(right.scale(u)).add(north.scale(v));
        double sun = PlanetLight.sun(PlanetLight.normal(frame.up().add(frame.east().scale(u)).add(frame.north().scale(v))), toSun);
        double day = PlanetLight.day(sun);
        float red, green, blue, a;
        if (shadow) {
            red = green = blue = 0;
            a = (float) (0.38 * day * alpha);
        } else {
            double light = PlanetLight.surface(CelestialBodies.EARTH, sun, 1, 1, exposure), warm = PlanetLight.twilight(sun) * 0.5;
            red = (float) Math.min(1, light * (1 + warm * 0.3));
            green = (float) (light * (1 - warm * 0.2));
            blue = (float) (light * (1 - warm * 0.5));
            a = (float) (layer.alpha * alpha * (0.15 + 0.85 * day));
        }
        float texU = (float) (baseU + (u + 1) / 2 * layer.scale), texV = (float) (baseV + (1 - (v + 1) / 2) * layer.scale);
        buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z).setUv(texU, texV).setColor(red, green, blue, a);
    }
    private EarthClouds() {}
}
