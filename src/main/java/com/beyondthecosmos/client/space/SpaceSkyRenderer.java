package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.JupiterWorld;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.StarSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** Textured cube bodies, stars, and the stock-shader glow layers in CelestialGlow. */
public final class SpaceSkyRenderer {
    private static final List<Star> STARS = stars();

    public static void render(ClientLevel level, float partialTick, Matrix4f view, Camera camera,
                              Matrix4f projection, Runnable setupFog) {
        SpaceScene scene = SpaceScene.from(level, camera, partialTick);
        renderScene(scene, partialTick, view, camera, projection, setupFog, daylightStars(level, partialTick));
    }
    public static float daylightStars(ClientLevel level, float partialTick) {
        if (level.dimension().equals(CelestialBodies.MOON_DIMENSION)) return 1 - MoonDimensionEffects.sunlit(level, partialTick);
        if (level.dimension().equals(CelestialBodies.MERCURY_DIMENSION)) return 1 - MercuryDimensionEffects.sunlit(level, partialTick);
        if (CelestialBodies.airlessMoonOf(level.dimension()) != null) return 1 - IcyMoonDimensionEffects.sunlit(level, partialTick);
        var gargantuas = GargantuaWorldEffects.of(level.dimension());
        if (gargantuas != null) return gargantuas.stars(level, partialTick);
        return 1;
    }
    static void renderScene(SpaceScene scene, float partialTick, Matrix4f view, Camera camera,
                            Matrix4f projection, Runnable setupFog) {
        renderScene(scene, partialTick, view, camera, projection, setupFog, 1);
    }
    public static void renderFrom(Vec3 observer, double gameTime, float partialTick, Matrix4f view, Matrix4f projection) {
        var game = Minecraft.getInstance();
        double dayTime = game.level == null ? gameTime : game.level.getDayTime();
        renderScene(new SpaceScene(observer, null, null, gameTime, 0, dayTime), partialTick, view, game.gameRenderer.getMainCamera(),
                projection, () -> {}, 1);
    }
    static void renderScene(SpaceScene scene, float partialTick, Matrix4f view, Camera camera,
                            Matrix4f projection, Runnable setupFog, float stars) {
        begin();
        try {
            if (scene.system() == StarSystem.GARGANTUA) {
                GargantuaSky.daySky = 1 - stars;
                GargantuaSky.background(scene, view, stars, scene.surfaceBody() != null || GargantuaSky.somethingBehind(scene));
                renderBodies(scene, camera, partialTick, view, projection, 1);
                return;
            }
            renderStars(scene, view, stars);
            Runnable sun = () -> renderSun(scene, view, 1, 1, 1, 1);
            if (scene.surfaceBody() == CelestialBodies.MERCURY) renderBodies(scene, camera, partialTick, view, projection, 1, false, sun, null);
            else {
                sun.run();
                renderBodies(scene, camera, partialTick, view, projection, 1);
            }
        } finally {
            end(setupFog);
        }
    }
    static void renderAlone(CelestialBody body, SpaceScene scene, Matrix4f view, Matrix4f projection) {
        begin();
        try {
            renderStars(scene, view, 1);
            renderBodies(scene, Minecraft.getInstance().gameRenderer.getMainCamera(), 0, view, projection, 1, false, null, body);
        } finally {
            end(() -> {});
        }
    }

    static void begin() {
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        FogRenderer.setupNoFog();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    static void end(Runnable setupFog) {
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        setupFog.run();
    }

    static void renderBodies(SpaceScene scene, Camera camera, float partialTick, Matrix4f view, Matrix4f projection,
                             float visibility) {
        renderBodies(scene, camera, partialTick, view, projection, visibility, false);
    }
    static void renderBodies(SpaceScene scene, Camera camera, float partialTick, Matrix4f view, Matrix4f projection,
                             float visibility, boolean overPack) {
        renderBodies(scene, camera, partialTick, view, projection, visibility, overPack, null, null);
    }
    private static void renderBodies(SpaceScene scene, Camera camera, float partialTick, Matrix4f view, Matrix4f projection,
                                     float visibility, boolean overPack, Runnable sunBeforeGround, @Nullable CelestialBody only) {
        if (scene.surfaceBody() != null) visibility *= CalmSky.shown();
        if (only == null) NeoForge.EVENT_BUS.post(new RenderSpaceEffectsEvent(RenderSpaceEffectsEvent.Phase.BEFORE_BODIES,
                scene, camera, partialTick, view, projection));
        FogRenderer.setupNoFog();
        var system = scene.system();
        var bodies = new ArrayList<CelestialBody>();
        for (var body : CelestialBodies.VISIBLE) if (only == null ? system.has(body) : body == only) bodies.add(body);
        var away = new IdentityHashMap<CelestialBody, Double>();
        for (var body : bodies) away.put(body, scene.observerPosition().distanceToSqr(body.center(scene.gameTime())));
        bodies.sort(Comparator.comparingDouble((CelestialBody body) -> away.get(body)).reversed());
        boolean holeApart = system == StarSystem.GARGANTUA && (scene.surfaceBody() != null || GargantuaSky.somethingBehind(scene));
        for (var body : bodies) {
            if (body == CelestialBodies.GARGANTUA) {
                if (holeApart) GargantuaSky.body(scene, view, (float) (visibility * scene.transmittance(scene.directionToLocal(
                        body.center(scene.gameTime()).subtract(scene.observerPosition()).normalize())) * (1 - 0.5 * GargantuaSky.daySky)));
                continue;
            }
            if (CelestialBodies.wormhole(body)) {
                WormholeSky.draw(body, scene, view, (float) (visibility * scene.transmittance(scene.directionToLocal(
                        body.center(scene.gameTime()).subtract(scene.observerPosition()).normalize()))));
                continue;
            }
            float surfaceVisibility = 1;
            boolean standingOn = body == scene.surfaceBody();
            if (standingOn && sunBeforeGround != null) {
                sunBeforeGround.run();
                sunBeforeGround = null;
            }
            if (overPack && standingOn) continue;
            boolean jupiter = CelestialBodies.giant(body);
            if (standingOn) {
                double from = body.exitAltitude() - 60;
                if (body != CelestialBodies.VENUS) from = Math.min(from, CelestialBody.SURFACE_DATUM
                        + Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 + 32);
                surfaceVisibility = (float) Math.clamp((camera.getPosition().y - from) / 40, 0, 1);
                if (jupiter) surfaceVisibility = (float) Math.clamp((camera.getPosition().y - JupiterWorld.DECK_TOPS[0] - 30) / 150, 0, 1);
            }
            Vec3 direction = scene.directionToLocal(body.center(scene.gameTime()).subtract(scene.observerPosition()));
            float alpha = standingOn && body != CelestialBodies.VENUS ? surfaceVisibility
                    : (float) (visibility * surfaceVisibility * scene.transmittance(direction));
            if (jupiter && standingOn) alpha *= JupiterDimensionEffects.farSeaShown();
            double above = body.distanceToSurface(scene.observerPosition(), scene.gameTime());
            boolean venus = body == CelestialBodies.VENUS;
            float air = alpha * (float) (body == CelestialBodies.MARS ? Math.clamp((above - 2) / 30, 0, 1) : Math.clamp((above - 16) / 112, 0, 1));
            if (venus) air = alpha * (float) Math.clamp((above - 8) / 40, 0, 1);
            float clouds = alpha * EarthClouds.shownAt(above - body.launchClearance());
            boolean round = PlanetShape.round();
            if (alpha > 0.004f) {
                if (body == CelestialBodies.EARTH) CelestialGlow.atmosphereBehind(body, scene, view, air);
                Matrix4f bobbed = standingOn ? new Matrix4f(RenderSystem.getProjectionMatrix()) : null;
                if (bobbed != null) RenderSystem.setProjectionMatrix(SkyShrink.projection(bobbed, 0), RenderSystem.getVertexSorting());
                try {
                    renderBody(body, scene, view, alpha);
                } finally {
                    if (bobbed != null) RenderSystem.setProjectionMatrix(bobbed, RenderSystem.getVertexSorting());
                }
                if (body == CelestialBodies.EARTH && !standingOn && clouds > 0.004f && !round) EarthClouds.shadows(body, scene, view, clouds);
            }
            if (standingOn) FarGround.render(body, camera, view, projection, 1 - surfaceVisibility);
            SurfaceTerrainBridge.render(body, scene, view, projection, standingOn ? camera.getPosition() : null);
            if (clouds > 0.004f && body == CelestialBodies.EARTH && !standingOn) {
                if (round) RoundPlanets.earthClouds(body, scene, view, clouds);
                else EarthClouds.clouds(body, scene, view, clouds);
            }
            if (alpha > 0.004f && body == CelestialBodies.EARTH) CelestialGlow.atmosphereFront(body, scene, view, air);
            if (alpha > 0.004f && body == CelestialBodies.MARS && !standingOn) CelestialGlow.atmosphereFront(body, scene, view, air);
            if (alpha > 0.004f && body == CelestialBodies.TITAN)
                CelestialGlow.atmosphereFront(body, scene, view, air * (float) PlanetLight.sunShare(body, scene.sunFrom(body), scene.gameTime()));
            if (alpha > 0.004f && venus && !standingOn) {
                if (!round) VenusClouds.draw(body, scene, view, alpha);
                CelestialGlow.atmosphereFront(body, scene, view, air);
            }
            if (alpha > 0.004f && jupiter && !standingOn) {
                CelestialGlow.atmosphereFront(body, scene, view, air);
                if (body == CelestialBodies.JUPITER) GiantRing.draw(body, scene, view, alpha);
            }
            if (body == CelestialBodies.SATURN) {
                float shown = standingOn ? (float) (visibility * scene.transmittance(new Vec3(0, 1, 0))) : alpha;
                if (shown > 0.004f) SaturnRings.draw(body, scene, view, shown);
            }
        }
        if (only != null) return;
        if (scene.surfaceBody() == null) BeltSky.draw(scene, view, projection);
        if (scene.surfaceBody() == null) GiantHaze.draw(scene, view);
        if (sunBeforeGround != null) sunBeforeGround.run();
        NeoForge.EVENT_BUS.post(new RenderSpaceEffectsEvent(RenderSpaceEffectsEvent.Phase.AFTER_BODIES,
                scene, camera, partialTick, view, projection));
    }

    public static float starGain() {
        return CosmosClientConfig.get(CosmosClientConfig.STAR_BRIGHTNESS).floatValue();
    }

    static void renderStars(SpaceScene scene, Matrix4f view, float alpha) {
        if (scene.surfaceBody() != null) alpha *= CalmSky.shown();
        if (alpha <= 0.004f) return;
        boolean blended = alpha < 1 || scene.haze() > 0;
        RenderSystem.disableCull();
        if (blended) {
            RenderSystem.enableBlend();
            SkyBlend.additive();
        } else {
            RenderSystem.disableBlend();
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float gain = starGain();
        var frame = scene.localFrame();
        SkyCull cull = SkyCull.now(view);
        boolean leaveOutDark = blended && cull != null;
        for (Star star : STARS) {
            Vec3 d = star.direction;
            double nx = d.x, ny = d.y, nz = d.z;
            if (frame != null) {
                Vec3 east = frame.east(), up = frame.up(), north = frame.north();
                nx = d.x * east.x + d.y * east.y + d.z * east.z;
                ny = d.x * up.x + d.y * up.y + d.z * up.z;
                nz = d.x * north.x + d.y * north.y + d.z * north.z;
            }
            int color = blended ? (int) (star.brightness * alpha * scene.transmittance(nx, ny, nz)) : star.brightness;
            if (gain != 1) color = Math.min(255, Math.round(color * gain));
            if (leaveOutDark && color == 0) { SkyCull.quadsLeftOut++; continue; }
            double size = star.size;
            double cx = nx * 110, cy = ny * 110, cz = nz * 110;
            double kx = ny * 0.0 - nz * 1.0, ky = nz * 0.0 - nx * 0.0, kz = nx * 1.0 - ny * 0.0;
            double k = Math.sqrt(kx * kx + ky * ky + kz * kz);
            double rx = 0, ry = 0, rz = 0;
            if (!(k < 1.0E-4)) { rx = kx / k; ry = ky / k; rz = kz / k; }
            rx = rx * size; ry = ry * size; rz = rz * size;
            if (rx * rx + ry * ry + rz * rz < 0.001) { rx = size; ry = 0; rz = 0; }
            double vx = ny * rz - nz * ry, vy = nz * rx - nx * rz, vz = nx * ry - ny * rx;
            double v = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double ux = 0, uy = 0, uz = 0;
            if (!(v < 1.0E-4)) { ux = vx / v; uy = vy / v; uz = vz / v; }
            ux = ux * size; uy = uy * size; uz = uz * size;
            double ax = cx - rx - ux, ay = cy - ry - uy, az = cz - rz - uz;
            double bx = cx - rx + ux, by = cy - ry + uy, bz = cz - rz + uz;
            double ex = cx + rx + ux, ey = cy + ry + uy, ez = cz + rz + uz;
            double fx = cx + rx - ux, fy = cy + ry - uy, fz = cz + rz - uz;
            if (cull != null && (cull.code(ax, ay, az) & cull.code(bx, by, bz) & cull.code(ex, ey, ez) & cull.code(fx, fy, fz)) != 0) { SkyCull.quadsLeftOut++; continue; }
            SkyCull.quadsDrawn++;
            buffer.addVertex(view, (float) ax, (float) ay, (float) az).setColor(color, color, color, 255);
            buffer.addVertex(view, (float) bx, (float) by, (float) bz).setColor(color, color, color, 255);
            buffer.addVertex(view, (float) ex, (float) ey, (float) ez).setColor(color, color, color, 255);
            buffer.addVertex(view, (float) fx, (float) fy, (float) fz).setColor(color, color, color, 255);
        }
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    static void renderSun(SpaceScene scene, Matrix4f view, float alpha, float red, float green, float blue) {
        renderSun(scene, view, alpha, red, green, blue, true);
    }
    static void renderSun(SpaceScene scene, Matrix4f view, float alpha, float red, float green, float blue, boolean glow) {
        if (scene.surfaceBody() != null) alpha *= CalmSky.shown();
        if (alpha <= 0.004f) return;
        Vec3 normal = scene.directionToLocal(scene.sunDirection());
        Vec3 center = normal.scale(100);
        double halfSize = CelestialBodies.sunHalfSize() * 100 / Math.max(1, scene.sunPosition().distanceTo(scene.observerPosition()));
        if (glow) CelestialGlow.sunGlow(scene, view, normal, alpha, red, green, blue);
        if (PlanetShape.round()) {
            RoundPlanets.sun(scene, view, alpha, red, green, blue);
            float bloom = (float) (1 - 0.75 * Math.clamp((halfSize - 7) / 18, 0, 1));
            if (glow) CelestialGlow.sunBloom(scene, view, normal, alpha * bloom, red, green, blue);
            return;
        }
        RenderSystem.enableCull();
        if (alpha < 1) {
            RenderSystem.enableBlend();
            SkyBlend.over();
        } else {
            RenderSystem.disableBlend();
        }
        RenderSystem.setShaderColor(red, green, blue, alpha);
        if (!SolarSurface.bind(scene, center, (float) halfSize)) RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, CelestialBodies.id("textures/environment/sun.png"));
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (var face : CubeFace.values()) cubeFace(buffer, view, scene, center, halfSize, face.frame(), true);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        if (glow) CelestialGlow.sunBloom(scene, view, normal, alpha, red, green, blue);
    }

    static final int GRID = 16;
    private static final float[] CORNER_PLACE = new float[(GRID + 1) * (GRID + 1) * 3], CORNER_LIGHT = new float[(GRID + 1) * (GRID + 1) * 3];
    public static boolean leaveNothingOut;
    public static long facesDrawn, facesLeftOut, worldsLeftOut;

    private static void renderBody(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha) {
        if (PlanetShape.round()) {
            RoundPlanets.planet(body, scene, view, alpha, body == scene.surfaceBody() ? SurfaceTerrainBridge.daylightColour(body) : null,
                    PlanetLight.exposure(body, scene));
            return;
        }
        Vec3 offset = body.center(scene.gameTime()).subtract(scene.observerPosition());
        double distance = Math.max(1, offset.length());
        double scale = 100 / distance;
        Vec3 center = scene.directionToLocal(offset).scale(scale);
        double halfSize = body.halfSize() * scale;
        RenderSystem.enableCull();
        if (alpha < 1) {
            RenderSystem.enableBlend();
            SkyBlend.over();
        } else {
            RenderSystem.disableBlend();
        }
        RenderSystem.setShaderColor(1, 1, 1, alpha);
        boolean drifting = CelestialBodies.giant(body) && GiantCube.ready();
        CardView card = new CardView(view);
        if (!card.mayShow(center, halfSize * CUBE_REACH)) {
            worldsLeftOut++;
            if (drifting) GiantFlow.cycles();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
            return;
        }
        if (drifting) GiantCube.begin(body, scene);
        else RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        float[] underfoot = body == scene.surfaceBody() ? SurfaceTerrainBridge.daylightColour(body) : null;
        Vec3 toSun = scene.sunFrom(body);
        double exposure = PlanetLight.exposure(body, scene) * PlanetLight.sunShare(body, toSun, scene.gameTime());
        for (var face : CubeFace.values()) {
            var frame = body.faceFrame(face, scene.gameTime());
            Vec3 up = scene.directionToLocal(frame.up());
            Vec3 faceCenter = center.add(up.scale(halfSize));
            if (!card.faceMayShow(faceCenter, up, halfSize)) {
                facesLeftOut++;
                continue;
            }
            facesDrawn++;
            if (drifting) GiantCube.face(face);
            else {
                var texture = body.textureForFace(face);
                RenderSystem.setShaderTexture(0, texture);
                Minecraft.getInstance().getTextureManager().getTexture(texture).setFilter(false, false);
            }
            Vec3 right = scene.directionToLocal(frame.east()).scale(halfSize), north = scene.directionToLocal(frame.north()).scale(halfSize);
            for (int j = 0, k = 0; j <= GRID; j++) for (int i = 0; i <= GRID; i++, k += 3) {
                double u = i * 2.0 / GRID - 1, v = j * 2.0 / GRID - 1;
                Vec3 point = faceCenter.add(right.scale(u)).add(north.scale(v));
                float[] light = underfoot != null ? underfoot : lightAt(body, scene, toSun, frame, point, u, v, exposure);
                CORNER_PLACE[k] = (float) point.x;
                CORNER_PLACE[k + 1] = (float) point.y;
                CORNER_PLACE[k + 2] = (float) point.z;
                CORNER_LIGHT[k] = light[0];
                CORNER_LIGHT[k + 1] = light[1];
                CORNER_LIGHT[k + 2] = light[2];
            }
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int j = 0; j < GRID; j++) for (int i = 0; i < GRID; i++) {
                corner(buffer, view, i, j);
                corner(buffer, view, i, j + 1);
                corner(buffer, view, i + 1, j + 1);
                corner(buffer, view, i + 1, j);
            }
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        }
        if (drifting) GiantCube.end();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }
    private static final double CUBE_REACH = Math.sqrt(3);

    private static void corner(BufferBuilder buffer, Matrix4f view, int i, int j) {
        int k = (j * (GRID + 1) + i) * 3;
        buffer.addVertex(view, CORNER_PLACE[k], CORNER_PLACE[k + 1], CORNER_PLACE[k + 2])
                .setUv((float) (i / (double) GRID), (float) (1 - j / (double) GRID)).setColor(CORNER_LIGHT[k], CORNER_LIGHT[k + 1], CORNER_LIGHT[k + 2], 1);
    }

    private static final class CardView {
        private final double[] sides = new double[16];
        private final double eyeX, eyeY, eyeZ;
        private final boolean eyeKnown;
        private final double pixels;

        CardView(Matrix4f view) {
            Matrix4f m = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(view);
            double[] x = {m.m00(), m.m10(), m.m20(), m.m30()}, y = {m.m01(), m.m11(), m.m21(), m.m31()}, w = {m.m03(), m.m13(), m.m23(), m.m33()};
            side(0, w, x, 1);
            side(1, w, x, -1);
            side(2, w, y, 1);
            side(3, w, y, -1);
            double c1x = y[1] * w[2] - y[2] * w[1], c1y = y[2] * w[0] - y[0] * w[2], c1z = y[0] * w[1] - y[1] * w[0];
            double c2x = w[1] * x[2] - w[2] * x[1], c2y = w[2] * x[0] - w[0] * x[2], c2z = w[0] * x[1] - w[1] * x[0];
            double c3x = x[1] * y[2] - x[2] * y[1], c3y = x[2] * y[0] - x[0] * y[2], c3z = x[0] * y[1] - x[1] * y[0];
            double det = x[0] * c1x + x[1] * c1y + x[2] * c1z;
            double scale = length(x) * length(y) * length(w);
            boolean known = scale > 0 && Math.abs(det) > 1e-9 * scale;
            double ex = known ? -(x[3] * c1x + y[3] * c2x + w[3] * c3x) / det : 0;
            double ey = known ? -(x[3] * c1y + y[3] * c2y + w[3] * c3y) / det : 0;
            double ez = known ? -(x[3] * c1z + y[3] * c2z + w[3] * c3z) / det : 0;
            eyeKnown = known && Double.isFinite(ex) && Double.isFinite(ey) && Double.isFinite(ez);
            eyeX = eyeKnown ? ex : 0;
            eyeY = eyeKnown ? ey : 0;
            eyeZ = eyeKnown ? ez : 0;
            int width = GlStateManager.Viewport.width(), height = GlStateManager.Viewport.height();
            pixels = width > 0 && height > 0 ? Math.min(length(x) * width / 2, length(y) * height / 2) : 0;
        }
        private void side(int i, double[] w, double[] along, double sign) {
            double a = w[0] + sign * along[0], b = w[1] + sign * along[1], c = w[2] + sign * along[2], d = w[3] + sign * along[3];
            double size = Math.sqrt(a * a + b * b + c * c);
            if (!(size > 0)) {
                sides[i * 4 + 3] = Double.POSITIVE_INFINITY;
                return;
            }
            sides[i * 4] = a / size;
            sides[i * 4 + 1] = b / size;
            sides[i * 4 + 2] = c / size;
            sides[i * 4 + 3] = d / size;
        }
        private static double length(double[] row) { return Math.sqrt(row[0] * row[0] + row[1] * row[1] + row[2] * row[2]); }

        boolean mayShow(Vec3 center, double radius) {
            if (leaveNothingOut) return true;
            double reach = radius * 1.001 + 1e-4 * (center.length() + radius) + 1e-3;
            for (int i = 0; i < 16; i += 4)
                if (sides[i] * center.x + sides[i + 1] * center.y + sides[i + 2] * center.z + sides[i + 3] < -reach) return false;
            return true;
        }

        boolean faceMayShow(Vec3 faceCenter, Vec3 up, double halfSize) {
            if (leaveNothingOut) return true;
            if (!mayShow(faceCenter, halfSize * Math.sqrt(2))) return false;
            if (!eyeKnown || pixels <= 0) return true;
            double tx = faceCenter.x - eyeX, ty = faceCenter.y - eyeY, tz = faceCenter.z - eyeZ;
            double upLength = up.length();
            if (!(upLength > 0)) return true;
            double behind = (up.x * tx + up.y * ty + up.z * tz) / upLength;
            if (!(behind > 0)) return true;
            double farthest = Math.sqrt(tx * tx + ty * ty + tz * tz) + halfSize * Math.sqrt(2);
            double slant = behind / farthest;
            double square = 2 * halfSize / GRID * pixels / farthest;
            return !(slant > Math.max(0.02, 0.02 / square));
        }
    }
    private static float[] lightAt(CelestialBody body, SpaceScene scene, Vec3 toSun, CelestialBody.SurfaceFrame frame, Vec3 point,
                                   double u, double v, double exposure) {
        Vec3 normal = PlanetLight.normal(frame.up().add(frame.east().scale(u)).add(frame.north().scale(v)));
        Vec3 toCamera = point.normalize().scale(-1);
        double sun = PlanetLight.sun(normal, toSun), seen = scene.directionToLocal(normal).dot(toCamera),
                phase = scene.directionToLocal(toSun).dot(toCamera);
        return PlanetLight.ground(body, sun, seen, phase, exposure);
    }
    public static double sunShare(CelestialBody body, double time) {
        return PlanetLight.sunShare(body, CelestialBodies.sunPosition(time).subtract(body.center(time)), time);
    }
    public static double edgeLightMismatch(CelestialBody body, SpaceScene scene) {
        double time = scene.gameTime();
        Vec3 offset = body.center(time).subtract(scene.observerPosition()), toSun = scene.sunFrom(body);
        double scale = 100 / Math.max(1, offset.length()), exposure = PlanetLight.exposure(body, scene), worst = 0;
        Vec3 center = scene.directionToLocal(offset).scale(scale);
        for (var face : CubeFace.values()) for (var other : CubeFace.values()) {
            var a = body.faceFrame(face, time);
            var b = body.faceFrame(other, time);
            if (Math.abs(a.up().dot(b.up())) > 0.5) continue;
            for (int k = 0; k <= 8; k++) {
                Vec3 edge = a.up().add(b.up()).add(a.up().cross(b.up()).scale(k / 4.0 - 1));
                Vec3 point = center.add(scene.directionToLocal(edge).scale(body.halfSize() * scale));
                float[] fromA = lightAt(body, scene, toSun, a, point, edge.dot(a.east()), edge.dot(a.north()), exposure);
                float[] fromB = lightAt(body, scene, toSun, b, point, edge.dot(b.east()), edge.dot(b.north()), exposure);
                for (int c = 0; c < 3; c++) worst = Math.max(worst, Math.abs(fromA[c] - fromB[c]));
            }
        }
        return worst;
    }
    private static void cubeFace(BufferBuilder buffer, Matrix4f view, SpaceScene scene,
                                 Vec3 center, double halfSize, CelestialBody.SurfaceFrame frame, boolean luminous) {
        Vec3 faceCenter = center.add(scene.directionToLocal(frame.up()).scale(halfSize));
        Vec3 right = scene.directionToLocal(frame.east()).scale(halfSize);
        Vec3 north = scene.directionToLocal(frame.north()).scale(halfSize);
        double shade = luminous ? 0.95 + 0.05 * Math.max(0, frame.up().dot(new Vec3(-0.4, 0.8, -0.4)))
                : 0.24 + 0.76 * Math.max(0, frame.up().dot(scene.sunDirection()));
        int light = (int) (255 * shade);
        texturedVertex(buffer, view, faceCenter.subtract(right).subtract(north), 0, 1, light);
        texturedVertex(buffer, view, faceCenter.subtract(right).add(north), 0, 0, light);
        texturedVertex(buffer, view, faceCenter.add(right).add(north), 1, 0, light);
        texturedVertex(buffer, view, faceCenter.add(right).subtract(north), 1, 1, light);
    }

    private static void texturedVertex(BufferBuilder buffer, Matrix4f view, Vec3 point, float u, float v, int light) {
        buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z).setUv(u, v).setColor(light, light, light, 255);
    }
    private static List<Star> stars() {
        Random random = new Random(64393);
        var stars = new ArrayList<Star>();
        for (int i = 0; i < 1700; i++) {
            Vec3 direction;
            do { direction = new Vec3(random.nextDouble() * 2 - 1, random.nextDouble() * 2 - 1, random.nextDouble() * 2 - 1); }
            while (direction.lengthSqr() > 1 || direction.lengthSqr() < 0.01);
            stars.add(new Star(direction.normalize(), 0.035 + random.nextDouble() * 0.075, 100 + random.nextInt(156)));
        }
        return List.copyOf(stars);
    }
    private record Star(Vec3 direction, double size, int brightness) {}
    private SpaceSkyRenderer() {}
}
