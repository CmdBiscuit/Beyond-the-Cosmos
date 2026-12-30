package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.world.MarsDustStorm;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Mars's sky, light and dust, kept in Minecraft's flat-colour style. */
public final class MarsDimensionEffects extends CosmosDimensionEffects {
    private static final float[] DUST = {0.80f, 0.58f, 0.40f}, DUSK = {0.30f, 0.34f, 0.44f}, STORM = {0.55f, 0.33f, 0.19f};
    private static long litTick = Long.MIN_VALUE;
    private static float litPartial = Float.NaN, daylight = 1, twilight, sunlit = 1;

    public static float daylight(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return daylight;
    }
    static float twilight(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return twilight;
    }
    private static void update(ClientLevel level, float partialTick) {
        if (level.getGameTime() == litTick && partialTick == litPartial) return;
        litTick = level.getGameTime(); litPartial = partialTick;
        SpaceScene scene = SpaceScene.from(level, Minecraft.getInstance().gameRenderer.getMainCamera(), partialTick);
        double sun = scene.directionToLocal(scene.sunDirection()).y;
        double t = Math.clamp((sun + 0.10) / 0.28, 0, 1), day = t * t * (3 - 2 * t);
        double after = Math.clamp((sun + 0.26) / 0.20, 0, 1), afterglow = 0.07 * after * after * (3 - 2 * after);
        float storm = storm(level, partialTick);
        daylight = (float) Math.max(0.025, (0.025 + 0.975 * day + afterglow * (1 - day)) * (1 - 0.5 * storm));
        twilight = (float) Math.exp(-(sun - 0.03) * (sun - 0.03) / 0.008);
        double s = Math.clamp((sun + 0.02) / 0.20, 0, 1);
        sunlit = (float) (s * s * (3 - 2 * s) * (1 - storm));
        daylight = CalmSky.light(daylight, (float) (0.5125 * (1 - 0.5 * storm)));
        twilight *= CalmSky.shown();
        sunlit = CalmSky.light(sunlit, 0.5f * (1 - storm));
    }
    static float skylightFill(ClientLevel level, float partialTick, int skyLevel) {
        update(level, partialTick);
        float shade = skyLevel >= 15 ? 0 : 0.6f + 0.4f * (14 - skyLevel) / 14f;
        float fromSky = 1 - sunlit * (1 - shade);
        float glow = Math.clamp((daylight - 0.025f) / 0.06f, 0, 1);
        return glow * (0.1f + 0.55f * fromSky);
    }
    static float[] openGroundTint(ClientLevel level, float partialTick) {
        float fill = skylightFill(level, partialTick, 15);
        return new float[] {1, 1 - 0.25f * fill, 1 - 0.55f * fill};
    }
    public static float storm(ClientLevel level, float partialTick) {
        float storm = MarsDustStorm.seen(level.getGameTime() + (double) partialTick);
        if (storm <= 0) return 0;
        double y = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y;
        return storm * (float) (1 - Math.clamp((y - 220) / 140, 0, 1));
    }

    static float[] dust(ClientLevel level, float partialTick) {
        float day = daylight(level, partialTick), dusk = twilight(level, partialTick) * 0.7f, storm = storm(level, partialTick);
        float lit = Math.max(0, (day - 0.025f) / 0.975f);
        float[] colour = new float[3];
        for (int i = 0; i < 3; i++) {
            colour[i] = (DUST[i] * (1 - dusk) + DUSK[i] * dusk) * lit * 0.97f + 0.004f;
            colour[i] += (STORM[i] * (lit * 1.4f + 0.06f) - colour[i]) * storm * 0.9f;
        }
        return colour;
    }

    @Override public SkyType skyType() {
        return ShaderPacks.inUse() ? SkyType.NORMAL : super.skyType();
    }

    @Override public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f view,
                                       Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        if (ShaderPacks.inUse()) return false;
        SpaceScene scene = SpaceScene.from(level, camera, partialTick);
        float day = daylight(level, partialTick), dusk = twilight(level, partialTick), clear = 1 - storm(level, partialTick);
        SpaceSkyRenderer.begin();
        try {
            SpaceSkyRenderer.renderStars(scene, view, Math.clamp(1 - day * 1.6f, 0, 1) * clear);
            SpaceSkyRenderer.renderSun(scene, view, 0.12f + 0.88f * clear, 1 - 0.35f * dusk * clear, 1 - 0.15f * dusk * clear - 0.35f * (1 - clear), 1 - 0.55f * (1 - clear));
            SpaceSkyRenderer.renderBodies(scene, camera, partialTick, view, projection, Math.clamp(1 - day * 0.8f, 0.15f, 1) * clear);
            AuroraRenderer.renderMars(level, view, partialTick);
        } finally {
            SpaceSkyRenderer.end(setupFog);
        }
        return true;
    }

    @Override public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightLevel,
                                               float skyLightLevel, int pixelX, int pixelY, Vector3f colors) {
        float sky = clearNoon(level, partialTicks, blockLightLevel, pixelX, pixelY, colors);
        float lit = daylight(level, partialTicks);
        if (lit < 0.999f) dimSunlight(level, lit, blockLightLevel, sky, pixelX, colors);
        float fill = skylightFill(level, partialTicks, pixelY);
        tintSkyLight(level, blockLightLevel, pixelX, colors, 1, 1 - 0.25f * fill, 1 - 0.55f * fill);
    }
}
