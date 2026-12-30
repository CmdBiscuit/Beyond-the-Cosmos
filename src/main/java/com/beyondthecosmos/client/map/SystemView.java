package com.beyondthecosmos.client.map;

import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CubeFace;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/** The solar system map's 3D view. */
final class SystemView {
    static final float FOV = (float) Math.toRadians(42);
    double yaw, pitch;
    double distance;
    double focusX, focusY, focusZ;
    final Matrix4f view = new Matrix4f(), projection = new Matrix4f();
    private float left, top, width, height, near;

    void frame(float left, float top, float width, float height) { frame(left, top, width, height, distance * 40, true); }
    void frame(float left, float top, float width, float height, double far, boolean shifted) {
        this.left = left; this.top = top; this.width = width; this.height = height;
        near = (float) (distance * 0.002);
        view.identity().translate(0, 0, (float) -distance).rotateX((float) pitch).rotateY((float) yaw);
        float shift = shifted ? (float) (0.16 * Math.sin(2 * pitch) / Math.sin(Math.toRadians(100))) : 0;
        projection.translation(0, shift, 0).mul(new Matrix4f().setPerspective(FOV, width / height, near, (float) far));
    }
    @Nullable float[] project(double x, double y, double z) {
        var p = new Vector4f((float) (x - focusX), (float) (y - focusY), (float) (z - focusZ), 1);
        view.transform(p);
        if (p.z > -near) return null;
        float depth = -p.z;
        projection.transform(p);
        return new float[] {left + (p.x / p.w + 1) / 2 * width, top + (1 - p.y / p.w) / 2 * height, depth};
    }
    @Nullable float[] projectSegment(double ax, double ay, double az, double bx, double by, double bz) {
        var a = new Vector4f((float) (ax - focusX), (float) (ay - focusY), (float) (az - focusZ), 1);
        var b = new Vector4f((float) (bx - focusX), (float) (by - focusY), (float) (bz - focusZ), 1);
        view.transform(a);
        view.transform(b);
        boolean aShown = a.z <= -near, bShown = b.z <= -near;
        if (!aShown && !bShown) return null;
        if (!aShown) a = cut(b, a);
        if (!bShown) b = cut(a, b);
        float[] from = toScreen(a), to = toScreen(b);
        return new float[] {from[0], from[1], to[0], to[1]};
    }
    private Vector4f cut(Vector4f shown, Vector4f behind) {
        float t = (-near - shown.z) / (behind.z - shown.z);
        return new Vector4f(shown.x + (behind.x - shown.x) * t, shown.y + (behind.y - shown.y) * t, -near, 1);
    }
    private float[] toScreen(Vector4f eye) {
        var p = new Vector4f(eye);
        projection.transform(p);
        return new float[] {left + (p.x / p.w + 1) / 2 * width, top + (1 - p.y / p.w) / 2 * height};
    }
    @Nullable float[] projectDirection(double x, double y, double z) {
        var p = new Vector4f((float) x, (float) y, (float) z, 0);
        view.transform(p);
        if (p.z > -1.0E-3f) return null;
        p.w = 1;
        projection.transform(p);
        return new float[] {left + (p.x / p.w + 1) / 2 * width, top + (1 - p.y / p.w) / 2 * height};
    }
    double pixelsPerUnit(double depth) { return projection.m11() * height / 2 / depth; }
    double unitsPerPixel() { return 1 / pixelsPerUnit(distance); }
    Vec3 right() { var r = new Vector4f(1, 0, 0, 0); new Matrix4f(view).invert().transform(r); return new Vec3(r.x, r.y, r.z).normalize(); }
    Vec3 up() { var u = new Vector4f(0, 1, 0, 0); new Matrix4f(view).invert().transform(u); return new Vec3(u.x, u.y, u.z).normalize(); }
    Vec3 back() { var b = new Vector4f(0, 0, 1, 0); new Matrix4f(view).invert().transform(b); return new Vec3(b.x, b.y, b.z).normalize(); }

    void draw3d(Runnable drawing) {
        var game = Minecraft.getInstance();
        var window = game.getWindow();
        double scale = window.getGuiScale();
        int x = (int) Math.round(left * scale), y = (int) Math.round(window.getHeight() - (top + height) * scale);
        int w = (int) Math.round(width * scale), h = (int) Math.round(height * scale);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.viewport(x, y, w, h);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        try {
            drawing.run();
        } finally {
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            RenderSystem.viewport(0, 0, window.getWidth(), window.getHeight());
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
        }
    }

    private static final int GRID = 6;
    private static final Vec3 SUN_SHAPE = new Vec3(0.3, 0.9, 0.3).normalize();

    static void cube(Matrix4f view, MapWorld world, Function<CubeFace, CelestialBody.SurfaceFrame> frames,
                     double x, double y, double z, double half, @Nullable Vec3 toSun) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        for (var face : CubeFace.values()) {
            var frame = frames.apply(face);
            RenderSystem.setShaderTexture(0, MapTextures.face(world, face));
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int j = 0; j < GRID; j++)
                for (int i = 0; i < GRID; i++) {
                    vertex(buffer, view, frame, x, y, z, half, toSun, i, j);
                    vertex(buffer, view, frame, x, y, z, half, toSun, i, j + 1);
                    vertex(buffer, view, frame, x, y, z, half, toSun, i + 1, j + 1);
                    vertex(buffer, view, frame, x, y, z, half, toSun, i + 1, j);
                }
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        }
    }
    private static void vertex(BufferBuilder buffer, Matrix4f view, CelestialBody.SurfaceFrame frame,
                               double x, double y, double z, double half, @Nullable Vec3 toSun, int i, int j) {
        double u = i * 2.0 / GRID - 1, v = j * 2.0 / GRID - 1;
        Vec3 out = frame.up().add(frame.east().scale(u)).add(frame.north().scale(v));
        float light;
        if (toSun != null) {
            double sun = Math.max(0, out.normalize().dot(toSun));
            light = (float) (0.3 + 0.7 * Math.pow(sun, 0.8));
        } else {
            light = (float) (0.8 + 0.2 * Math.max(0, out.normalize().dot(SUN_SHAPE)));
        }
        buffer.addVertex(view, (float) (x + out.x * half), (float) (y + out.y * half), (float) (z + out.z * half))
                .setUv((float) i / GRID, 1 - (float) j / GRID).setColor(light, light, light, 1);
    }
}
