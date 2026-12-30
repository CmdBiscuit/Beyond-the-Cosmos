package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The sky and daylight of the giants' airless moons' own worlds, one of these for each. */
public final class IcyMoonDimensionEffects extends CosmosDimensionEffects {
    static final float NIGHT = 0.03f;
    static final float SATURNSHINE = 0.12f;
    private static long litTick = Long.MIN_VALUE;
    private static float litPartial = Float.NaN, daylight = 1, sunlit = 1;
    private static ResourceKey<Level> litWorld;

    private final CelestialBody body;

    public IcyMoonDimensionEffects(CelestialBody body) { this.body = body; }
    public CelestialBody body() { return body; }

    public static float sunlit(ClientLevel level, float partialTick) { update(level, partialTick); return sunlit; }

    public static float daylight(ClientLevel level, float partialTick) { update(level, partialTick); return daylight; }

    private static void update(ClientLevel level, float partialTick) {
        ResourceKey<Level> world = level.dimension();
        if (level.getGameTime() == litTick && partialTick == litPartial && world.equals(litWorld)) return;
        litTick = level.getGameTime(); litPartial = partialTick; litWorld = world;
        CelestialBody moon = CelestialBodies.airlessMoonOf(world);
        if (moon == null) { daylight = sunlit = 1; return; }
        CelestialBody planet = CelestialBodies.parent(moon);
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        SpaceScene scene = SpaceScene.from(level, camera, partialTick);
        double sun = scene.directionToLocal(scene.sunDirection()).y;
        double half = CelestialBodies.sunHalfSize() / Math.max(1, scene.sunPosition().distanceTo(scene.observerPosition()));
        double t = Math.clamp((sun + half) / (2.4 * half), 0, 1);
        double up = t * t * (3 - 2 * t) * PlanetLight.sunShare(moon, scene.sunFrom(moon), scene.gameTime());
        Vec3 toSaturn = planet.center(scene.gameTime()).subtract(scene.observerPosition());
        double away = Math.max(1, toSaturn.length());
        double saturnUp = Math.max(0, scene.directionToLocal(toSaturn.scale(1 / away)).y);
        double saturnLit = (1 - scene.sunFrom(planet).dot(toSaturn.scale(1 / away))) / 2;
        double size = 6.26 * planet.halfSize() / away;
        float night = (float) (NIGHT + SATURNSHINE * Math.min(1.5, size * size) * saturnUp * saturnLit);
        daylight = CalmSky.light((float) (night + (1 - night) * up), night + (1 - night) * 0.5f);
        sunlit = CalmSky.light((float) up, 0.5f);
    }

    @Override public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightLevel,
                                               float skyLightLevel, int pixelX, int pixelY, Vector3f colors) {
        float sky = clearNoon(level, partialTicks, blockLightLevel, pixelX, pixelY, colors);
        float lit = daylight(level, partialTicks);
        if (lit < 0.999f) dimSunlight(level, lit, blockLightLevel, sky, pixelX, colors);
    }
}
