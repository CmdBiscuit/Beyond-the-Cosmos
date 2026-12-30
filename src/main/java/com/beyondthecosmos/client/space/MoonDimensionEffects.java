package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The Moon's sky plus its daylight. */
public final class MoonDimensionEffects extends CosmosDimensionEffects {
    private static long litTick = Long.MIN_VALUE;
    private static float litPartial = Float.NaN, daylight = 1, sunlit = 1;

    public static float sunlit(ClientLevel level, float partialTick) { daylight(level, partialTick); return sunlit; }

    public static float daylight(ClientLevel level, float partialTick) {
        if (level.getGameTime() == litTick && partialTick == litPartial) return daylight;
        litTick = level.getGameTime(); litPartial = partialTick;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        SpaceScene scene = SpaceScene.from(level, camera, partialTick);
        double time = scene.gameTime();
        double sun = scene.directionToLocal(scene.sunDirection()).y;
        double t = Math.clamp((sun + 0.03) / 0.09, 0, 1);
        double up = t * t * (3 - 2 * t);
        Vec3 toEarth = CelestialBodies.EARTH.center(time).subtract(scene.observerPosition()).normalize();
        double earthUp = Math.max(0, scene.directionToLocal(toEarth).y);
        double earthLit = (1 - scene.sunDirection().dot(toEarth)) / 2;
        double night = 0.03 + 0.12 * earthUp * earthLit;
        daylight = CalmSky.light((float) (night + (1 - night) * up), (float) (night + (1 - night) * 0.5));
        sunlit = CalmSky.light((float) up, 0.5f);
        return daylight;
    }

    @Override public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightLevel,
                                               float skyLightLevel, int pixelX, int pixelY, Vector3f colors) {
        float sky = clearNoon(level, partialTicks, blockLightLevel, pixelX, pixelY, colors);
        float lit = daylight(level, partialTicks);
        if (lit < 0.999f) dimSunlight(level, lit, blockLightLevel, sky, pixelX, colors);
    }
}
