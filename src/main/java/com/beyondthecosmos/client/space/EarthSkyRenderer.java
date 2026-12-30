package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Overworld sky: vanilla's sky and fog colours. */
public final class EarthSkyRenderer {
    private static final int SEGMENTS = 48;
    private static final double[] RINGS = {-90, -40, -12, -4, 0, 1.5, 3.5, 6, 9, 13, 18, 24, 31, 40, 52, 66, 80, 90};
    private static final float[] SPACE = {0, 0, 0};

    public static double ascent(double y) {
        double progress = CelestialBodies.atmosphereProgress(y);
        return progress * progress * (3 - 2 * progress);
    }

    public static void render(ClientLevel level, float partialTick, Matrix4f view, Camera camera,
                              Matrix4f projection, Runnable setupFog) {
        double ascent = ascent(camera.getPosition().y);
        SpaceScene scene = SpaceScene.earthSky(level, camera, partialTick, 1 - ascent);
        Vec3 skyColor = level.getSkyColor(camera.getPosition(), partialTick);
        FogRenderer.levelFogColor();
        float[] fog = RenderSystem.getShaderFogColor().clone();
        float timeOfDay = level.getTimeOfDay(partialTick);
        float[] sunrise = level.effects().getSunriseColor(timeOfDay, partialTick);
        if (sunrise != null && CalmSky.amount() > 0) { sunrise = sunrise.clone(); sunrise[3] *= CalmSky.shown(); }
        float clearWeather = 1 - level.getRainLevel(partialTick);
        double daylight = Math.clamp(Math.cos(timeOfDay * 2 * Math.PI) * 2 + 0.5, 0, 1);
        boolean belowHorizon = camera.getPosition().y < level.getLevelData().getHorizonHeight(level);
        Vec3 sun = scene.directionToLocal(scene.sunDirection());
        SpaceSkyRenderer.begin();
        try {
            renderDome(view, scene, ascent, skyColor, fog, sunrise, sun, belowHorizon);
            float stars = (float) Math.max(level.getStarBrightness(partialTick) * 1.4, Math.pow(ascent, 1.5) * 0.95);
            SpaceSkyRenderer.renderStars(scene, view, stars * clearWeather);
            float low = (float) ((1 - Math.clamp(sun.y / 0.25, 0, 1)) * scene.haze());
            SpaceSkyRenderer.renderSun(scene, view, (float) (clearWeather * scene.transmittance(sun)),
                    1, 1 - 0.28f * low, 1 - 0.5f * low);
            double moonVisibility = clearWeather * lerp(lerp(0.5, 1, 1 - daylight), 1, ascent);
            SpaceSkyRenderer.renderBodies(scene, camera, partialTick, view, projection, (float) moonVisibility);
            double ground = Math.min(CelestialBodies.EARTH.exitAltitude() - 60,
                    CelestialBody.SURFACE_DATUM + Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 + 32);
            groundHaze(view, fog, ascent, Math.clamp((camera.getPosition().y - ground) / 40, 0, 1));
            AuroraRenderer.renderEarth(level, camera, view, partialTick);
        } finally {
            SpaceSkyRenderer.end(setupFog);
        }
    }

    private static final int COLUMNS = SEGMENTS + 1;
    private static final float[] DOME_X = new float[RINGS.length * COLUMNS], DOME_Y = new float[RINGS.length * COLUMNS],
            DOME_Z = new float[RINGS.length * COLUMNS];
    private static final double[] LEVEL_X = new double[RINGS.length * COLUMNS], LEVEL_Y = new double[RINGS.length * COLUMNS],
            LEVEL_Z = new double[RINGS.length * COLUMNS], TANGENTS = new double[RINGS.length];
    private static final float[] DOME_RED = new float[RINGS.length * COLUMNS], DOME_GREEN = new float[RINGS.length * COLUMNS],
            DOME_BLUE = new float[RINGS.length * COLUMNS];
    private static final int[] DOME_CODES = new int[RINGS.length * COLUMNS];
    static {
        for (int ring = 0; ring < RINGS.length; ring++) {
            double elevation = Math.toRadians(RINGS[ring]);
            TANGENTS[ring] = Math.max(1.0E-4, Math.tan(elevation));
            for (int segment = 0; segment < COLUMNS; segment++) {
                double azimuth = segment * 2 * Math.PI / SEGMENTS;
                double x = Math.cos(elevation) * Math.cos(azimuth), y = Math.sin(elevation), z = Math.cos(elevation) * Math.sin(azimuth);
                int i = ring * COLUMNS + segment;
                DOME_X[i] = (float) (x * 80);
                DOME_Y[i] = (float) (y * 80);
                DOME_Z[i] = (float) (z * 80);
                double level = Math.sqrt(x * x + 0.0 * 0.0 + z * z);
                if (level >= 1.0E-4) {
                    LEVEL_X[i] = x / level;
                    LEVEL_Y[i] = 0.0 / level;
                    LEVEL_Z[i] = z / level;
                }
            }
        }
    }

    private static void renderDome(Matrix4f view, SpaceScene scene, double ascent, Vec3 skyColor, float[] fog,
                                   float[] sunrise, Vec3 sun, boolean belowHorizon) {
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        float renderDistance = Math.max(32, Minecraft.getInstance().gameRenderer.getRenderDistance());
        float[] zenith = {
                (float) lerp(skyColor.x, SPACE[0], ascent),
                (float) lerp(skyColor.y, SPACE[1], ascent),
                (float) lerp(skyColor.z, SPACE[2], ascent)};
        Vec3 sunHorizon = new Vec3(sun.x, 0, sun.z);
        sunHorizon = sunHorizon.lengthSqr() < 1.0E-6 ? Vec3.ZERO : sunHorizon.normalize();
        boolean glowing = sunrise != null && sunHorizon != Vec3.ZERO;
        for (int ring = 0; ring < RINGS.length; ring++) {
            double elevationDegrees = RINGS[ring];
            int first = ring * COLUMNS;
            if (elevationDegrees < 0) {
                float dark = belowHorizon && elevationDegrees < -3 ? 0 : 1;
                float red = fog[0] * dark, green = fog[1] * dark, blue = fog[2] * dark;
                for (int segment = 0; segment < COLUMNS; segment++) {
                    DOME_RED[first + segment] = red;
                    DOME_GREEN[first + segment] = green;
                    DOME_BLUE[first + segment] = blue;
                }
                continue;
            }
            double horizon = Math.clamp(16 / (renderDistance * TANGENTS[ring]) * (1 - 0.6 * ascent), 0, 1);
            horizon = horizon * horizon * (3 - 2 * horizon);
            float ringRed = (float) lerp(zenith[0], fog[0], horizon);
            float ringGreen = (float) lerp(zenith[1], fog[1], horizon);
            float ringBlue = (float) lerp(zenith[2], fog[2], horizon);
            for (int segment = 0; segment < COLUMNS; segment++) {
                int i = first + segment;
                float red = ringRed, green = ringGreen, blue = ringBlue;
                if (glowing) {
                    double facing = Math.max(0, LEVEL_X[i] * sunHorizon.x + LEVEL_Y[i] * sunHorizon.y + LEVEL_Z[i] * sunHorizon.z);
                    double weight = sunrise[3] * facing * facing * Math.max(0, 1 - elevationDegrees / 38) * (1 - 0.6 * ascent);
                    red = (float) lerp(red, sunrise[0], weight);
                    green = (float) lerp(green, sunrise[1], weight);
                    blue = (float) lerp(blue, sunrise[2], weight);
                }
                DOME_RED[i] = red;
                DOME_GREEN[i] = green;
                DOME_BLUE[i] = blue;
            }
        }
        SkyCull cull = SkyCull.now(view);
        if (cull != null) for (int i = 0; i < DOME_CODES.length; i++) DOME_CODES[i] = cull.code(DOME_X[i], DOME_Y[i], DOME_Z[i]);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int ring = 0; ring < RINGS.length - 1; ring++) {
            for (int segment = 0; segment < SEGMENTS; segment++) {
                int a = ring * COLUMNS + segment, b = a + COLUMNS, c = b + 1, d = a + 1;
                if (cull != null && (DOME_CODES[a] & DOME_CODES[b] & DOME_CODES[c] & DOME_CODES[d]) != 0) { SkyCull.quadsLeftOut++; continue; }
                SkyCull.quadsDrawn++;
                domeCorner(buffer, view, a);
                domeCorner(buffer, view, b);
                domeCorner(buffer, view, c);
                domeCorner(buffer, view, d);
            }
        }
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static void domeCorner(BufferBuilder buffer, Matrix4f view, int i) {
        buffer.addVertex(view, DOME_X[i], DOME_Y[i], DOME_Z[i]).setColor(DOME_RED[i], DOME_GREEN[i], DOME_BLUE[i], 1);
    }

    private static void groundHaze(Matrix4f view, float[] fog, double ascent, double shown) {
        double thick = 0.85 * (1 - ascent) * shown;
        if (thick < 0.004) return;
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int ring = 0; ring < HAZE_RINGS.length - 1; ring++) {
            for (int segment = 0; segment < SEGMENTS; segment++) {
                hazeVertex(buffer, view, HAZE_RINGS[ring], segment, fog, thick);
                hazeVertex(buffer, view, HAZE_RINGS[ring + 1], segment, fog, thick);
                hazeVertex(buffer, view, HAZE_RINGS[ring + 1], segment + 1, fog, thick);
                hazeVertex(buffer, view, HAZE_RINGS[ring], segment + 1, fog, thick);
            }
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.disableBlend();
    }
    private static final double[] HAZE_RINGS = {0, -1, -2.5, -5, -9, -15, -24, -36, -52, -70, -90};
    private static void hazeVertex(BufferBuilder buffer, Matrix4f view, double elevationDegrees, int segment, float[] fog, double thick) {
        double elevation = Math.toRadians(elevationDegrees), azimuth = segment * 2 * Math.PI / SEGMENTS;
        Vec3 point = new Vec3(Math.cos(elevation) * Math.cos(azimuth), Math.sin(elevation), Math.cos(elevation) * Math.sin(azimuth)).scale(80);
        float alpha = (float) (thick * Math.exp(elevationDegrees / 12));
        buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z).setColor(fog[0], fog[1], fog[2], alpha);
    }

    private static double lerp(double from, double to, double amount) { return from + (to - from) * amount; }
    private EarthSkyRenderer() {}
}
