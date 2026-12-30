package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.space.Belt;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Rock;
import com.beyondthecosmos.space.SpaceTime;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** The belt's rocks in space's sky. */
public final class BeltSky {
    public static final double SEEN = 3_000_000;
    private static final int MOST = 400;
    private static volatile List<Belt.Near> near = List.of();
    private static volatile Vec3 lookedFrom;
    private static volatile double lookedAt = Double.NEGATIVE_INFINITY;
    private static volatile boolean looking;
    public static volatile int pointsDrawn, shapesDrawn;

    public static List<Belt.Near> near() { return near; }

    static void draw(SpaceScene scene, Matrix4f view, Matrix4f projection) {
        pointsDrawn = shapesDrawn = 0;
        var game = Minecraft.getInstance();
        if (scene.surfaceBody() != null || game.level == null || game.screen instanceof OrbitMapScreen) return;
        Vec3 observer = scene.observerPosition();
        double time = scene.gameTime();
        look(observer, time);
        var list = near;
        if (list.isEmpty()) return;
        double pixel = 2 * Math.atan(1 / Math.max(1.0E-6, projection.m11())) / Math.max(1, game.getWindow().getHeight());
        Vec3 sun = scene.sunPosition();
        List<float[]> points = new ArrayList<>();
        for (var found : list) {
            int rock = found.rock();
            Vec3 at = Belt.center(rock, time), offset = at.subtract(observer);
            double distance = offset.length(), radius = Belt.size(rock) / 2;
            if (distance < 1) continue;
            Vec3 toSun = sun.subtract(at).normalize(), toEye = offset.scale(-1 / distance);
            float[] tone = tone(rock);
            double across = radius / distance;
            if (across < 2.5 * pixel) {
                double phase = (1 + toSun.dot(toEye)) / 2;
                double share = Math.min(1, Math.PI * across * across / (2.25 * pixel * pixel)) * phase;
                if (share < 0.004) continue;
                Vec3 direction = scene.directionToLocal(offset.scale(1 / distance));
                points.add(new float[] {(float) direction.x, (float) direction.y, (float) direction.z, (float) (0.75 * share), tone[0], tone[1], tone[2]});
            } else {
                shape(view, scene, rock, offset, toSun, tone);
                shapesDrawn++;
            }
        }
        if (points.isEmpty()) return;
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (float[] p : points) point(buffer, view, new Vec3(p[0], p[1], p[2]), p[3], new float[] {p[4], p[5], p[6]}, pixel);
        pointsDrawn = points.size();
        RenderSystem.enableBlend();
        SkyBlend.additive();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static float[] tone(int rock) {
        return switch (Belt.kind(rock)) {
            case CARBON -> new float[] {0.30f, 0.29f, 0.28f};
            case STONE -> new float[] {0.55f, 0.53f, 0.50f};
            case METAL -> new float[] {0.50f, 0.47f, 0.43f};
        };
    }

    private static void point(BufferBuilder buffer, Matrix4f view, Vec3 direction, float light, float[] tone, double pixel) {
        Vec3 centre = direction.scale(100);
        Vec3 right = direction.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = direction.cross(right).normalize();
        double size = 100 * Math.tan(0.75 * pixel);
        right = right.scale(size);
        up = up.scale(size);
        float r = Math.min(1, light * tone[0] / 0.55f), g = Math.min(1, light * tone[1] / 0.55f), b = Math.min(1, light * tone[2] / 0.55f);
        vertex(buffer, view, centre.subtract(right).subtract(up), r, g, b);
        vertex(buffer, view, centre.subtract(right).add(up), r, g, b);
        vertex(buffer, view, centre.add(right).add(up), r, g, b);
        vertex(buffer, view, centre.add(right).subtract(up), r, g, b);
    }

    private static void shape(Matrix4f view, SpaceScene scene, int index, Vec3 offset, Vec3 toSun, float[] tone) {
        Rock rock = Rock.of(index);
        double distance = offset.length();
        double scale = 100 / Math.max(distance, 1.2 * rock.farthest);
        int step = distance > 40 * rock.half ? 4 : distance > 10 * rock.half ? 2 : 1;
        int cells = Rock.GRID / step;
        Vec3 eye = Vec3.ZERO.subtract(offset);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int f = 0; f < 6; f++) {
            Vec3[][] grid = new Vec3[cells + 1][cells + 1];
            for (int j = 0; j <= cells; j++) for (int i = 0; i <= cells; i++) {
                double[] d = faceDirection(f, 2.0 * i / cells - 1, 2.0 * j / cells - 1);
                grid[j][i] = new Vec3(d[0], d[1], d[2]).scale(rock.radius(d[0], d[1], d[2]));
            }
            for (int j = 0; j < cells; j++) for (int i = 0; i < cells; i++) {
                Vec3 a = grid[j][i], b = grid[j][i + 1], c = grid[j + 1][i + 1], d = grid[j + 1][i];
                Vec3 normal = c.subtract(a).cross(d.subtract(b));
                if (normal.lengthSqr() < 1.0E-12) continue;
                normal = normal.normalize();
                Vec3 middle = a.add(b).add(c).add(d).scale(0.25);
                if (normal.dot(middle) < 0) normal = normal.scale(-1);
                Vec3 toEye = eye.subtract(middle).normalize();
                double sunlit = normal.dot(toSun), seen = Math.max(0, normal.dot(toEye));
                float light = sunlit <= 0 ? 0 : (float) (1.6 * sunlit / (sunlit + Math.max(0.05, seen)) * Math.min(1, sunlit * 6));
                float r = tone[0] * light, g = tone[1] * light, bl = tone[2] * light;
                boolean outward = b.subtract(a).cross(d.subtract(a)).dot(middle) > 0;
                Vec3[] corners = outward ? new Vec3[] {a, b, c, d} : new Vec3[] {a, d, c, b};
                for (Vec3 corner : corners) {
                    Vec3 local = scene.directionToLocal(offset.add(corner)).scale(scale);
                    vertex(buffer, view, local, r, g, bl);
                }
            }
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }
    private static double[] faceDirection(int f, double u, double v) {
        double x, y, z;
        switch (f) {
            case 0 -> { x = 1; z = -u; y = v; }
            case 1 -> { x = -1; z = u; y = v; }
            case 2 -> { y = 1; x = u; z = -v; }
            case 3 -> { y = -1; x = u; z = v; }
            case 4 -> { z = 1; x = u; y = v; }
            default -> { z = -1; x = -u; y = v; }
        }
        double length = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / length, y / length, z / length};
    }
    private static void vertex(BufferBuilder buffer, Matrix4f view, Vec3 at, float r, float g, float b) {
        buffer.addVertex(view, (float) at.x, (float) at.y, (float) at.z).setColor(r, g, b, 1f);
    }

    public static void look(Vec3 observer, double time) {
        if (looking) return;
        Vec3 from = lookedFrom;
        boolean far = from == null || from.distanceTo(observer) > 0.05 * SEEN;
        if (!far && Math.abs(time - lookedAt) < 20) return;
        if (!Belt.within(observer, time, SEEN)) {
            near = List.of();
            lookedFrom = observer;
            lookedAt = time;
            return;
        }
        looking = true;
        double clock = SpaceTime.at(time), dayAhead = CelestialBodies.dayTime(time) - clock;
        var thread = new Thread(() -> {
            try {
                var found = SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(clock, clock + dayAhead, () -> Belt.near(observer, clock, SEEN, MOST)));
                for (var rock : found) if (Belt.size(rock.rock()) / 2 / Math.max(1, rock.distance()) > 0.0006) Rock.of(rock.rock());
                near = found;
                lookedFrom = observer;
                lookedAt = time;
            } catch (Throwable failed) {
                BeyondTheCosmos.LOGGER.warn("Belt: the rocks near the camera could not be looked up", failed);
            } finally {
                looking = false;
            }
        }, "Beyond the Cosmos belt sky");
        thread.setDaemon(true);
        thread.start();
    }
    public static void forget() {
        near = List.of();
        lookedFrom = null;
        lookedAt = Double.NEGATIVE_INFINITY;
    }
    private BeltSky() {}
}
