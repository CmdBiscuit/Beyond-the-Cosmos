package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.MercuryOrbit;
import com.beyondthecosmos.world.MercuryGeography;
import com.beyondthecosmos.world.MercuryLandforms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Mercury's sky and daylight. */
public final class MercuryDimensionEffects extends CosmosDimensionEffects {
    static final float NIGHT = 0.03f;
    private static long litTick = Long.MIN_VALUE;
    private static float litPartial = Float.NaN, daylight = 1, sunlit = 1;
    private static double sunUp, sunRatio = 1;

    public static float daylight(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return daylight;
    }
    public static float sunlit(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return sunlit;
    }
    public static double sunHeight(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return sunUp;
    }
    public static double sunSize(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return 1 / sunRatio;
    }
    private static void update(ClientLevel level, float partialTick) {
        if (level.getGameTime() == litTick && partialTick == litPartial) return;
        litTick = level.getGameTime(); litPartial = partialTick;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        SpaceScene scene = SpaceScene.from(level, camera, partialTick);
        sunUp = scene.directionToLocal(scene.sunDirection()).y;
        sunRatio = MercuryOrbit.surfaceSunDistanceRatio(scene.gameTime());
        double half = CelestialBodies.sunHalfSize() / CelestialBodies.mercurySunDistance(scene.gameTime());
        double t = Math.clamp((sunUp + half) / (2.4 * half), 0, 1);
        sunlit = CalmSky.light((float) (t * t * (3 - 2 * t)), 0.5f);
        daylight = NIGHT + (1 - NIGHT) * sunlit;
    }

    public static double groundTemperature(ClientLevel level, float partialTick) {
        update(level, partialTick);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (MercuryGeography.at(eye.x, eye.z).region() == MercuryLandforms.Region.POLAR_ICE) return -213;
        double kelvin = 700 * Math.sqrt(0.3075 / sunRatio) * Math.pow(Math.max(0, sunUp), 0.25);
        return Math.max(100, kelvin) - 273.15;
    }

    @Override public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightLevel,
                                               float skyLightLevel, int pixelX, int pixelY, Vector3f colors) {
        float sky = clearNoon(level, partialTicks, blockLightLevel, pixelX, pixelY, colors);
        float lit = daylight(level, partialTicks);
        if (lit < 0.999f) dimSunlight(level, lit, blockLightLevel, sky, pixelX, colors);
    }
}
