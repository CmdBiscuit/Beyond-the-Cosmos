package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.world.MarsDustStorm;
import com.mojang.blaze3d.platform.GlStateManager;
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

final class CelestialGlow {
    private static final int SEGMENTS = 40;
    private static final double[] BLOOM_RINGS = {0, 1.2, 2.4, 3.6, 5, 6.6, 8.5, 11, 14, 18, 23, 29, 36, 44, 54};
    private static final int ATMOSPHERE_SHELLS = 24;
    private static final double SHELL_STEP = 0.0045;
    private static final float[] ATMOSPHERE = {0.42f, 0.72f, 1.0f};
    private static final float[] MARS_AIR = {0.95f, 0.64f, 0.44f}, MARS_DUSK = {0.45f, 0.60f, 0.95f};
    private static final double MARS_AIR_SHARE = 0.09;
    private static final float[] VENUS_AIR = {0.98f, 0.86f, 0.60f}, VENUS_DUSK = {1.0f, 0.58f, 0.28f};
    private static final double VENUS_AIR_SHARE = 0.05;
    private static final float[] JUPITER_AIR = {0.86f, 0.80f, 0.70f}, JUPITER_DUSK = {0.95f, 0.60f, 0.36f};
    private static final double JUPITER_AIR_SHARE = 0.02;
    private static final float[] SATURN_AIR = {0.92f, 0.84f, 0.62f}, SATURN_DUSK = {0.96f, 0.62f, 0.34f};
    private static final float[] TITAN_AIR = {0.88f, 0.63f, 0.31f}, TITAN_DUSK = {0.46f, 0.50f, 0.82f};
    private static final double TITAN_AIR_SHARE = 0.10;

    static void sunGlow(SpaceScene scene, Matrix4f view, Vec3 normal, float strength,
                        float red, float green, float blue) {
        double ground = CelestialBodies.MERCURY.distanceToSurface(scene.observerPosition(), scene.gameTime());
        double largest = 1.4 + 2.0 * Math.clamp((600 - ground) / 200, 0, 1);
        double spread = (1 + 0.45 * scene.haze()) * Math.min(sunScale(scene), largest);
        radial(view, normal.scale(100), billboardAxes(normal), spread, strength, red, green, blue, false, scene.gameTime() / 20.0);
    }

    static void sunBloom(SpaceScene scene, Matrix4f view, Vec3 normal, float strength, float red, float green, float blue) {
        radial(view, normal.scale(100), billboardAxes(normal), sunScale(scene), strength, red, green, blue, true, scene.gameTime() / 20.0);
    }
    private static double sunScale(SpaceScene scene) {
        double distance = scene.sunPosition().distanceTo(scene.observerPosition());
        return Math.clamp(CelestialBodies.sunDistance() / Math.max(1, distance), 0.3, 3.4);
    }

    private static final int CORNERS = SEGMENTS + 1;
    private static final double[] ANGLES = new double[CORNERS], COSINES = new double[CORNERS], SINES = new double[CORNERS],
            STREAMS = new double[CORNERS];
    private static final float[] GLOW_X = new float[BLOOM_RINGS.length * CORNERS], GLOW_Y = new float[BLOOM_RINGS.length * CORNERS],
            GLOW_Z = new float[BLOOM_RINGS.length * CORNERS], GLOW_RED = new float[BLOOM_RINGS.length * CORNERS],
            GLOW_GREEN = new float[BLOOM_RINGS.length * CORNERS], GLOW_BLUE = new float[BLOOM_RINGS.length * CORNERS],
            GLOW_ALPHA = new float[BLOOM_RINGS.length * CORNERS];
    private static final int[] GLOW_CODES = new int[BLOOM_RINGS.length * CORNERS];
    static {
        for (int segment = 0; segment < CORNERS; segment++) {
            ANGLES[segment] = segment * 2 * Math.PI / SEGMENTS;
            COSINES[segment] = Math.cos(ANGLES[segment]);
            SINES[segment] = Math.sin(ANGLES[segment]);
        }
    }

    private static void radial(Matrix4f view, Vec3 center, Vec3[] axes, double spread, float strength,
                               float red, float green, float blue, boolean core, double seconds) {
        beginAdditive();
        int rings = core ? 6 : BLOOM_RINGS.length;
        if (!core) for (int segment = 0; segment < CORNERS; segment++) {
            double angle = ANGLES[segment];
            double stream = Math.pow(0.5 + 0.5 * Math.sin(angle * 7 + seconds * 0.035), 4);
            STREAMS[segment] = stream * 0.7 + Math.pow(0.5 + 0.5 * Math.cos(angle * 11 - seconds * 0.022), 6) * 0.3;
        }
        Vec3 across = axes[0], up = axes[1];
        float shownRed = (float) Math.min(1, red * 1.0);
        for (int ring = 0; ring < rings; ring++) {
            double ringRadius = BLOOM_RINGS[ring] * spread;
            double r = ringRadius / spread;
            double ringAlpha;
            if (core) {
                ringAlpha = 0.55 * Math.exp(-r / 2.2) - 0.55 * Math.exp(-6.6 / 2.2) * r / 6.6;
            } else {
                ringAlpha = 1.0 * Math.exp(-r / 3.2) + 0.62 * Math.exp(-r / 9) + 0.26 * Math.exp(-r / 22)
                        - 0.26 * Math.exp(-54 / 22.0) * r / 54;
            }
            double warm = Math.min(1, r / 24);
            float ringGreen = (float) (green * (1 - 0.22 * warm)), ringBlue = (float) (blue * (1 - 0.65 * warm));
            for (int segment = 0; segment < CORNERS; segment++) {
                double radius = ringRadius, alpha = ringAlpha;
                if (!core) {
                    radius *= 1 + 0.16 * STREAMS[segment] * Math.min(1, r / 6);
                    alpha *= 0.88 + 0.22 * STREAMS[segment];
                }
                double s = radius * COSINES[segment], t = radius * SINES[segment];
                int i = ring * CORNERS + segment;
                GLOW_X[i] = (float) (center.x + across.x * s + up.x * t);
                GLOW_Y[i] = (float) (center.y + across.y * s + up.y * t);
                GLOW_Z[i] = (float) (center.z + across.z * s + up.z * t);
                GLOW_RED[i] = shownRed;
                GLOW_GREEN[i] = ringGreen;
                GLOW_BLUE[i] = ringBlue;
                GLOW_ALPHA[i] = Math.clamp((float) (Math.max(0, alpha) * strength), 0, 1);
            }
        }
        SkyCull cull = SkyCull.now(view);
        if (cull != null) for (int i = 0; i < rings * CORNERS; i++) GLOW_CODES[i] = cull.code(GLOW_X[i], GLOW_Y[i], GLOW_Z[i]);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int ring = 0; ring < rings - 1; ring++) {
            for (int segment = 0; segment < SEGMENTS; segment++) {
                int a = ring * CORNERS + segment, b = a + CORNERS, c = b + 1, d = a + 1;
                if (cull != null && (GLOW_CODES[a] & GLOW_CODES[b] & GLOW_CODES[c] & GLOW_CODES[d]) != 0) { SkyCull.quadsLeftOut++; continue; }
                SkyCull.quadsDrawn++;
                glowCorner(buffer, view, a);
                glowCorner(buffer, view, b);
                glowCorner(buffer, view, c);
                glowCorner(buffer, view, d);
            }
        }
        draw(buffer);
        endAdditive();
    }

    private static void glowCorner(BufferBuilder buffer, Matrix4f view, int i) {
        buffer.addVertex(view, GLOW_X[i], GLOW_Y[i], GLOW_Z[i]).setColor(GLOW_RED[i], GLOW_GREEN[i], GLOW_BLUE[i], GLOW_ALPHA[i]);
    }

    static void atmosphereBehind(CelestialBody body, SpaceScene scene, Matrix4f view, float strength) {
        if (atmosphereShader == null && body == CelestialBodies.EARTH) drawShells(body, scene, view, strength, false);
    }

    private static ShaderInstance atmosphereShader;
    static void setAtmosphereShader(ShaderInstance loaded) { atmosphereShader = loaded; }

    private static void drawAir(CelestialBody body, SpaceScene scene, Matrix4f view, float strength) {
        double time = scene.gameTime();
        Vec3 offset = body.center(time).subtract(scene.observerPosition());
        double scale = 100 / Math.max(1, offset.length());
        Vec3 center = scene.directionToLocal(offset).scale(scale);
        boolean mars = body == CelestialBodies.MARS, venus = body == CelestialBodies.VENUS;
        boolean saturn = body == CelestialBodies.SATURN, titan = body == CelestialBodies.TITAN;
        boolean jupiter = body == CelestialBodies.JUPITER || saturn;
        double airShare = mars ? MARS_AIR_SHARE : venus ? VENUS_AIR_SHARE : jupiter ? JUPITER_AIR_SHARE : titan ? TITAN_AIR_SHARE : ATMOSPHERE_SHELLS * SHELL_STEP;
        double halfSize = body.halfSize() * scale, thickness = halfSize * airShare, outer = halfSize + thickness;
        if (venus) {
            halfSize *= VenusClouds.altitude(body);
            outer = halfSize + thickness;
            atmosphereShader.safeGetUniform("AirColor").set(VENUS_AIR[0], VENUS_AIR[1], VENUS_AIR[2]);
            atmosphereShader.safeGetUniform("DuskColor").set(VENUS_DUSK[0], VENUS_DUSK[1], VENUS_DUSK[2]);
            atmosphereShader.safeGetUniform("Density").set(0.3f);
        } else if (mars) {
            float storm = MarsDustStorm.seen(time), dim = 1 - 0.45f * storm;
            atmosphereShader.safeGetUniform("AirColor").set(MARS_AIR[0] * dim, MARS_AIR[1] * dim * 0.95f, MARS_AIR[2] * dim * 0.85f);
            atmosphereShader.safeGetUniform("DuskColor").set(MARS_DUSK[0] * dim, MARS_DUSK[1] * dim, MARS_DUSK[2] * dim);
            atmosphereShader.safeGetUniform("Density").set(0.55f + 0.5f * storm);
        } else if (titan) {
            atmosphereShader.safeGetUniform("AirColor").set(TITAN_AIR[0], TITAN_AIR[1], TITAN_AIR[2]);
            atmosphereShader.safeGetUniform("DuskColor").set(TITAN_DUSK[0], TITAN_DUSK[1], TITAN_DUSK[2]);
            atmosphereShader.safeGetUniform("Density").set(0.4f);
        } else if (saturn) {
            atmosphereShader.safeGetUniform("AirColor").set(SATURN_AIR[0], SATURN_AIR[1], SATURN_AIR[2]);
            atmosphereShader.safeGetUniform("DuskColor").set(SATURN_DUSK[0], SATURN_DUSK[1], SATURN_DUSK[2]);
            atmosphereShader.safeGetUniform("Density").set(0.34f);
        } else if (jupiter) {
            atmosphereShader.safeGetUniform("AirColor").set(JUPITER_AIR[0], JUPITER_AIR[1], JUPITER_AIR[2]);
            atmosphereShader.safeGetUniform("DuskColor").set(JUPITER_DUSK[0], JUPITER_DUSK[1], JUPITER_DUSK[2]);
            atmosphereShader.safeGetUniform("Density").set(0.3f);
        } else {
            atmosphereShader.safeGetUniform("AirColor").set(0.42f, 0.72f, 1.0f);
            atmosphereShader.safeGetUniform("DuskColor").set(1.0f, 0.56f, 0.32f);
            atmosphereShader.safeGetUniform("Density").set(0.65f);
        }
        var frame = new Matrix3f();
        for (int axis = 0; axis < 3; axis++) {
            Vec3 local = new Vec3(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
            Vec3 space = scene.localFrame() == null ? local : scene.localFrame().toSpace(local);
            Vec3 bodyAxis = body.toBodyDirection(space, time);
            frame.setColumn(axis, new Vector3f((float) bodyAxis.x, (float) bodyAxis.y, (float) bodyAxis.z));
        }
        frame.mul(new Matrix3f(view).invert());
        var viewCenter = view.transformPosition(new Vector3f((float) center.x, (float) center.y, (float) center.z));
        Vec3 sun = body.toBodyDirection(scene.sunFrom(body), time);
        atmosphereShader.safeGetUniform("AtmoFrame").set(frame);
        atmosphereShader.safeGetUniform("AtmoCenter").set(viewCenter.x, viewCenter.y, viewCenter.z);
        atmosphereShader.safeGetUniform("HalfSize").set((float) halfSize);
        atmosphereShader.safeGetUniform("Thickness").set((float) thickness);
        atmosphereShader.safeGetUniform("SunDir").set((float) sun.x, (float) sun.y, (float) sun.z);
        atmosphereShader.safeGetUniform("Strength").set(strength);
        boolean round = PlanetShape.round();
        atmosphereShader.safeGetUniform("Round").set(round ? 1f : 0f);
        beginAdditive();
        RenderSystem.setShader(() -> atmosphereShader);
        if (body.distanceToSurface(scene.observerPosition(), time) < 0) return;
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        if (round) RoundPlanets.cover(center, outer, point -> vertex(buffer, view, point, 1, 1, 1, 1));
        else {
            double out = Double.NEGATIVE_INFINITY;
            for (var face : CubeFace.values()) out = Math.max(out, -scene.directionToLocal(body.faceFrame(face, time).up()).dot(center) - outer);
            if (out < thickness) RoundPlanets.around(point -> vertex(buffer, view, point, 1, 1, 1, 1));
            else for (var face : CubeFace.values()) {
                var faceFrame = body.faceFrame(face, time);
                Vec3 normal = scene.directionToLocal(faceFrame.up());
                Vec3 faceCenter = center.add(normal.scale(outer));
                if (normal.dot(faceCenter) >= 0) continue;
                Vec3 east = scene.directionToLocal(faceFrame.east()).scale(outer), north = scene.directionToLocal(faceFrame.north()).scale(outer);
                vertex(buffer, view, faceCenter.subtract(east).subtract(north), 1, 1, 1, 1);
                vertex(buffer, view, faceCenter.subtract(east).add(north), 1, 1, 1, 1);
                vertex(buffer, view, faceCenter.add(east).add(north), 1, 1, 1, 1);
                vertex(buffer, view, faceCenter.add(east).subtract(north), 1, 1, 1, 1);
            }
        }
        draw(buffer);
        endAdditive();
    }

    static void atmosphereFront(CelestialBody body, SpaceScene scene, Matrix4f view, float strength) {
        if (atmosphereShader != null) drawAir(body, scene, view, strength);
        else if (body == CelestialBodies.EARTH) drawShells(body, scene, view, strength, true);
    }

    private static void drawShells(CelestialBody body, SpaceScene scene, Matrix4f view, float strength, boolean front) {
        Vec3 offset = body.center(scene.gameTime()).subtract(scene.observerPosition());
        double scale = 100 / Math.max(1, offset.length());
        Vec3 center = scene.directionToLocal(offset).scale(scale), toSun = scene.sunFrom(body);
        beginAdditive();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int shells = front ? 1 : ATMOSPHERE_SHELLS;
        for (int shell = shells; shell >= 1; shell--) {
            double halfSize = body.halfSize() * scale * (front ? 1.0005 : 1 + shell * SHELL_STEP);
            double density = front ? 1 : 0.04 + 0.11 * Math.pow(1 - (shell - 1) / (double) ATMOSPHERE_SHELLS, 1.6);
            for (var face : CubeFace.values()) {
                var frame = body.faceFrame(face, scene.gameTime());
                Vec3 normal = scene.directionToLocal(frame.up());
                Vec3 faceCenter = center.add(normal.scale(halfSize));
                if ((normal.dot(faceCenter) > 0) == front) continue;
                Vec3 east = scene.directionToLocal(frame.east()).scale(halfSize);
                Vec3 north = scene.directionToLocal(frame.north()).scale(halfSize);
                for (int corner = 0; corner < 4; corner++) {
                    double e = corner < 2 ? -1 : 1, n = corner == 1 || corner == 2 ? 1 : -1;
                    double sun = PlanetLight.sun(PlanetLight.normal(frame.up().add(frame.east().scale(e)).add(frame.north().scale(n))), toSun);
                    double light = PlanetLight.day(sun), warm = PlanetLight.twilight(sun);
                    Vec3 point = faceCenter.add(east.scale(e)).add(north.scale(n));
                    double alpha;
                    if (front) {
                        double edgeOn = 1 - Math.abs(normal.dot(point.normalize()));
                        alpha = (0.16 + 0.72 * edgeOn * edgeOn) * light;
                    } else {
                        alpha = density * 0.68 * light;
                    }
                    float red = (float) (ATMOSPHERE[0] + (1.0 - ATMOSPHERE[0]) * warm * 0.75), green = (float) (ATMOSPHERE[1] - 0.18 * warm),
                            blue = (float) (ATMOSPHERE[2] - 0.35 * warm);
                    vertex(buffer, view, point, red, green, blue, (float) (alpha * strength));
                }
            }
        }
        draw(buffer);
        endAdditive();
    }

    private static Vec3[] billboardAxes(Vec3 normal) {
        Vec3 right = normal.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : right.normalize();
        return new Vec3[] {right, normal.cross(right).normalize()};
    }
    private static void vertex(BufferBuilder buffer, Matrix4f view, Vec3 point, float red, float green, float blue, float alpha) {
        buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z)
                .setColor(red, green, blue, Math.clamp(alpha, 0, 1));
    }
    private static void draw(BufferBuilder buffer) {
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }
    private static void beginAdditive() {
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        SkyBlend.additive();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }
    private static void endAdditive() {
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }
    private CelestialGlow() {}
}
