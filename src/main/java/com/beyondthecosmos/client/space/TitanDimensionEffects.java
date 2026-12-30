package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Titan's sky, light and air. */
public final class TitanDimensionEffects extends CosmosDimensionEffects {
    public static final double HAZE_TOP = 520;
    static final float DIFFUSE = 0.34f, NIGHT = 0.02f;
    static final float[] HAZE = {0.74f, 0.46f, 0.20f}, DUSK = {0.46f, 0.20f, 0.07f};
    private static long litTick = Long.MIN_VALUE;
    private static float litPartial = Float.NaN, daylight = 1, twilight;

    public static float daylight(ClientLevel level, float partialTick) { update(level, partialTick); return daylight; }
    static float twilight(ClientLevel level, float partialTick) { update(level, partialTick); return twilight; }
    private static void update(ClientLevel level, float partialTick) {
        if (level.getGameTime() == litTick && partialTick == litPartial) return;
        litTick = level.getGameTime(); litPartial = partialTick;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        SpaceScene scene = SpaceScene.from(level, camera, partialTick);
        double sun = scene.directionToLocal(scene.sunDirection()).y, y = camera.getPosition().y;
        double shown = PlanetLight.sunShare(CelestialBodies.TITAN, scene.sunFrom(CelestialBodies.TITAN), scene.gameTime());
        double diffuse = VenusDimensionEffects.diffuseShare(sun) * shown, direct = VenusDimensionEffects.directShare(sun) * shown;
        double clear = clearSky(y);
        double below = NIGHT + (DIFFUSE - NIGHT) * diffuse, above = NIGHT + (1 - NIGHT) * direct;
        daylight = (float) (below + (above - below) * clear);
        twilight = (float) VenusDimensionEffects.twilightShare(sun);
        double steadyBelow = NIGHT + (DIFFUSE - NIGHT) * 0.5, steadyAbove = NIGHT + (1 - NIGHT) * 0.5;
        daylight = CalmSky.light(daylight, (float) (steadyBelow + (steadyAbove - steadyBelow) * clear));
        twilight *= CalmSky.shown();
    }
    public static float clearSky(double y) {
        double exit = CelestialBodies.TITAN.exitAltitude();
        return (float) VenusDimensionEffects.smooth((y - HAZE_TOP) / Math.max(1, exit - 4 - HAZE_TOP));
    }
    public static float[] skyColour(ClientLevel level, float partialTick, double y) {
        float day = daylight(level, partialTick), dusk = twilight(level, partialTick);
        float lit = Math.max(0, (day - NIGHT) / (DIFFUSE - NIGHT));
        float open = clearSky(y);
        float[] colour = new float[3];
        for (int i = 0; i < 3; i++) {
            float haze = HAZE[i] + (DUSK[i] - HAZE[i]) * dusk * 0.7f;
            colour[i] = (haze * Math.min(1, lit * 1.1f) * 0.95f + 0.004f) * (1 - 0.92f * open);
        }
        return colour;
    }

    @Override public SkyType skyType() {
        return ShaderPacks.inUse() ? SkyType.NORMAL : super.skyType();
    }

    @Override public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f view,
                                       Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        if (ShaderPacks.inUse()) return false;
        SpaceSkyRenderer.begin();
        try {
            SpaceScene scene = SpaceScene.from(level, camera, partialTick);
            double y = camera.getPosition().y;
            float clear = clearSky(y), day = daylight(level, partialTick);
            var sun = scene.directionToLocal(scene.sunDirection());
            float shown = (float) PlanetLight.sunShare(CelestialBodies.TITAN, scene.sunFrom(CelestialBodies.TITAN), scene.gameTime());
            float glow = (1 - clear) * (float) VenusDimensionEffects.smooth((sun.y + 0.15) / 0.45) * 0.34f * shown;
            if (glow > 0.004f) VenusDimensionEffects.cloudGlow(view, sun, glow);
            sunsDrawn = clear;
            if (clear > 0.004f) {
                VenusDimensionEffects.upperSky(view, clear);
                SpaceSkyRenderer.renderStars(scene, view, clear * Math.clamp(1 - day * 1.4f, 0, 1));
                SpaceSkyRenderer.renderSun(scene, view, clear, 1, 1, 1);
                SpaceSkyRenderer.renderBodies(scene, camera, partialTick, view, projection, clear, true);
            }
        } finally {
            SpaceSkyRenderer.end(setupFog);
        }
        return true;
    }
    public static float sunsDrawn;

    @Override public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightLevel,
                                               float skyLightLevel, int pixelX, int pixelY, Vector3f colors) {
        float block = LightTexture.getBrightness(level.dimensionType(), pixelX) * blockLightLevel;
        float sky = LightTexture.getBrightness(level.dimensionType(), pixelY) * daylight(level, partialTicks);
        double y = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y;
        float warm = 1 - clearSky(y);
        colors.set(block + sky,
                block * ((block * 0.6f + 0.4f) * 0.6f + 0.4f) + sky * (1 - 0.28f * warm),
                block * (block * block * 0.6f + 0.4f) + sky * (1 - 0.62f * warm));
        colors.lerp(new Vector3f(0.75f, 0.75f, 0.75f), 0.04f);
        float darken = Minecraft.getInstance().gameRenderer.getDarkenWorldAmount(partialTicks);
        if (darken > 0) colors.lerp(new Vector3f(colors).mul(0.7f, 0.6f, 0.6f), darken);
    }
}
