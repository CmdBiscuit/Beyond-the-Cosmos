package com.beyondthecosmos.client.compat;

import com.beyondthecosmos.client.space.MarsDimensionEffects;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.GiantWorld;
import com.beyondthecosmos.space.SpaceFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Mars, the Moon and space under a shader pack. */
public final class ShaderPackMars {
    private static long cachedTick = Long.MIN_VALUE;
    private static float cachedPartial = Float.NaN, cachedAngle;
    private static ResourceKey<Level> cachedWorld;

    public static boolean active(ClientLevel level) {
        return level.dimension().equals(CelestialBodies.MARS_DIMENSION) && ShaderPacks.inUse();
    }
    public static boolean ownSun(ClientLevel level) {
        var world = level.dimension();
        return (world.equals(CelestialBodies.MARS_DIMENSION) || world.equals(CelestialBodies.VENUS_DIMENSION)
                || world.equals(CelestialBodies.MERCURY_DIMENSION) || GiantWorld.is(world)
                || world.equals(CelestialBodies.MOON_DIMENSION) || CelestialBodies.airlessMoonOf(world) != null
                || world.equals(CelestialBodies.SPACE)) && ShaderPacks.inUse();
    }

    public static float timeOfDay(ClientLevel level, float partialTick) {
        if (!ownSun(level)) return Float.NaN;
        long tick = level.getGameTime();
        if (tick == cachedTick && partialTick == cachedPartial && level.dimension().equals(cachedWorld)) return cachedAngle;
        var game = Minecraft.getInstance();
        Vec3 at = game.gameRenderer.getMainCamera().isInitialized() ? game.gameRenderer.getMainCamera().getPosition()
                : game.player != null ? game.player.getEyePosition() : null;
        if (at == null) return Float.NaN;
        double per = CelestialBodies.dayPerTick(level);
        double time = tick + (double) partialTick, day = CelestialBodies.exactDayTime(level) + partialTick * per;
        var world = level.dimension();
        double now = sunHeight(world, at, time, day), soon = sunHeight(world, at, time + 20, day + 20 * per);
        double reach = Math.max(0.05, Math.cos(Math.toRadians(ShaderPacks.sunPathRotation())));
        double turn = Math.acos(Math.clamp(now / reach, -1, 1)) / (2 * Math.PI);
        cachedAngle = (float) (soon > now || world.equals(CelestialBodies.SPACE) ? 1 - turn : turn);
        cachedTick = tick;
        cachedPartial = partialTick;
        cachedWorld = world;
        return cachedAngle;
    }

    public static Vec3 stormSky(ClientLevel level, float partialTick, Vec3 colour) {
        if (!active(level)) return null;
        float storm = MarsDimensionEffects.storm(level, partialTick);
        if (storm <= 0.001f) return null;
        double light = Math.max(colour.x, Math.max(colour.y, colour.z));
        return colour.lerp(new Vec3(0.55, 0.33, 0.19).scale(light * 0.75), storm * 0.85);
    }

    private static double sunHeight(ResourceKey<Level> world, Vec3 at, double gameTime, double dayTime) {
        return CelestialBodies.atDayTime(gameTime, dayTime, () -> {
            if (world.equals(CelestialBodies.MARS_DIMENSION)) {
                var frame = CelestialBodies.MARS.frameAt(at.x, at.z, gameTime);
                Vec3 observer = CelestialBodies.MARS.spacePosition(at, gameTime);
                Vec3 sun = CelestialBodies.marsSurfaceSun(at.x, at.z, gameTime);
                return frame.toSurface(sun.subtract(observer).normalize()).y;
            }
            if (world.equals(CelestialBodies.VENUS_DIMENSION)) {
                var frame = CelestialBodies.VENUS.frameAt(at.x, at.z, gameTime);
                Vec3 observer = CelestialBodies.VENUS.spacePosition(at, gameTime);
                Vec3 sun = CelestialBodies.venusSurfaceSun(at.x, at.z, gameTime);
                return frame.toSurface(sun.subtract(observer).normalize()).y;
            }
            if (world.equals(CelestialBodies.MERCURY_DIMENSION)) {
                var frame = CelestialBodies.MERCURY.frameAt(at.x, at.z, gameTime);
                Vec3 observer = CelestialBodies.MERCURY.spacePosition(at, gameTime);
                Vec3 sun = CelestialBodies.mercurySurfaceSun(at.x, at.z, gameTime);
                return frame.toSurface(sun.subtract(observer).normalize()).y;
            }
            if (GiantWorld.is(world)) {
                var giant = GiantWorld.of(world);
                var frame = giant.frameAt(at.x, at.z, gameTime);
                Vec3 observer = giant.spacePosition(at, gameTime);
                Vec3 sun = CelestialBodies.giantSurfaceSun(giant, at.x, at.z, gameTime);
                return frame.toSurface(sun.subtract(observer).normalize()).y;
            }
            if (world.equals(CelestialBodies.MOON_DIMENSION)) {
                var frame = CelestialBodies.MOON.frameAt(at.x, at.z, gameTime);
                Vec3 observer = CelestialBodies.MOON.spacePosition(at, gameTime);
                return frame.toSurface(CelestialBodies.moonSurfaceSun(at.x, at.z, gameTime).subtract(observer).normalize()).y;
            }
            var airlessMoon = CelestialBodies.airlessMoonOf(world);
            if (airlessMoon != null) {
                var frame = airlessMoon.frameAt(at.x, at.z, gameTime);
                Vec3 observer = airlessMoon.spacePosition(at, gameTime);
                return frame.toSurface(CelestialBodies.moonWorldSurfaceSun(airlessMoon, at.x, at.z, gameTime).subtract(observer).normalize()).y;
            }
            Vec3 sun = CelestialBodies.sunPosition(gameTime);
            return Math.clamp(Math.abs(sun.subtract(SpaceFrame.toTrue(at, gameTime)).normalize().y), 0.26, 0.97);
        });
    }

    private ShaderPackMars() {}
}
