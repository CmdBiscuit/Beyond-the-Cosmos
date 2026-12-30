package com.beyondthecosmos.power;

import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.JupiterWorld;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.StarSystem;
import com.beyondthecosmos.space.SunDisc;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Sunlight where a solar panel stands. */
public final class Sunlight {
    public static final double ABOVE_AIR = 1.36;
    static final double TITAN_HAZE_TOP = 520;
    static final double VENUS_GROUND = 0.025;
    static final double TITAN_GROUND = 0.1;

    public record Light(Vec3 toSun, double strength, boolean diffuse, String why) {
        static Light none(Vec3 toSun, String why) { return new Light(toSun, 0, false, why); }
    }

    public static Light at(Level level, Vec3 place) {
        double time = level.getGameTime();
        if (level.dimension().equals(CelestialBodies.SPACE)) return inSpace(place, time);
        var body = CelestialBodies.forSurface(level.dimension()).orElse(null);
        if (body == null) return Light.none(new Vec3(0, 1, 0), "no_sun");
        return onWorld(level, body, place, time);
    }

    private static Light inSpace(Vec3 place, double time) {
        Vec3 observer = SpaceFrame.toTrue(place, time);
        StarSystem system = StarSystem.of(observer);
        Vec3 star = system.star(time), way = star.subtract(observer);
        double distance = way.length();
        Vec3 toSun = way.scale(1 / distance);
        double strength = ABOVE_AIR * reach(system, distance);
        double shadow = eclipse(null, observer, toSun, distance, lightSize(system), time);
        return new Light(toSun, strength * shadow, false, shadow <= 0 ? "eclipse" : "");
    }

    private static Light onWorld(Level level, CelestialBody body, Vec3 place, double time) {
        Vec3 observer = body.spacePosition(place, time);
        Vec3 sun = sunFor(body, place, time);
        double distance = sun.distanceTo(body.center(time));
        Vec3 local = body.frameAt(place.x, place.z, time).toSurface(sun.subtract(observer).normalize()).normalize();
        StarSystem system = StarSystem.of(body.center(time));
        double strength = ABOVE_AIR * reach(system, distance);
        double wide = Math.asin(Math.min(1, lightSize(system) / distance));
        double height = Math.asin(Math.clamp(local.y, -1, 1));
        double over = smooth((height + wide) / (2 * wide));
        Vec3 star = system.star(time), way = star.subtract(observer);
        double away = way.length();
        double shadow = eclipse(body, observer, way.scale(1 / away), away, lightSize(system), time);
        Air air = air(level, body, place.y, local.y);
        double light = air.diffuse()
                ? strength * air.through() * Math.max(0, local.y) * shadow
                : strength * air.through() * over * shadow;
        String why = over <= 0 || air.diffuse() && local.y <= 0 ? "night" : shadow <= 0 ? "eclipse" : "";
        return new Light(local, light, air.diffuse(), why);
    }

    static Vec3 sunFor(CelestialBody body, Vec3 surface, double time) {
        if (body == CelestialBodies.EARTH) return CelestialBodies.earthSurfaceSun(surface.x, surface.z, time);
        if (body == CelestialBodies.MOON) return CelestialBodies.moonSurfaceSun(surface.x, surface.z, time);
        if (body == CelestialBodies.VENUS) return CelestialBodies.venusSurfaceSun(surface.x, surface.z, time);
        if (body == CelestialBodies.MERCURY) return CelestialBodies.mercurySurfaceSun(surface.x, surface.z, time);
        if (body == CelestialBodies.MARS) return CelestialBodies.marsSurfaceSun(surface.x, surface.z, time);
        if (CelestialBodies.giant(body)) return CelestialBodies.giantSurfaceSun(body, surface.x, surface.z, time);
        if (CelestialBodies.moonWorld(body)) return CelestialBodies.moonWorldSurfaceSun(body, surface.x, surface.z, time);
        if (CelestialBodies.gargantuaPlanet(body)) return CelestialBodies.gargantuaPlanetSurfaceSun(body, surface.x, surface.z, time);
        return CelestialBodies.sunPosition(time);
    }

    static double reach(StarSystem system, double distance) {
        if (!CosmosConfig.get(CosmosConfig.SUNLIGHT_FALLS_OFF)) return 1;
        double one = system == StarSystem.GARGANTUA ? CelestialBodies.THELEME.center(0).distanceTo(Gargantua.ORIGIN) : CelestialBodies.sunDistance();
        double ratio = one / Math.max(distance, 1);
        return ratio * ratio;
    }
    static double lightSize(StarSystem system) {
        return system == StarSystem.GARGANTUA ? Gargantua.DISK_OUTER * Gargantua.HORIZON : CelestialBodies.sunHalfSize();
    }

    public static double eclipse(CelestialBody own, Vec3 observer, Vec3 toSun, double sunAway, double lightSize, double time) {
        double sunWide = Math.asin(Math.min(1, lightSize / sunAway)), share = 1;
        for (CelestialBody body : CelestialBodies.ALL) {
            if (body == own) continue;
            Vec3 way = body.center(time).subtract(observer);
            double away = way.length(), radius = body.halfSize();
            if (away < 1.0E-6 || away >= sunAway) continue;
            double apart = Math.acos(Math.clamp(way.scale(1 / away).dot(toSun), -1, 1));
            double wide = Math.asin(Math.min(1, radius / away));
            share = Math.min(share, SunDisc.shown(apart, wide, sunWide));
            if (share <= 0) return 0;
        }
        return share;
    }

    public record Air(double through, boolean diffuse) {}
    public static Air air(Level level, CelestialBody body, double y, double sine) {
        double rain = CosmosConfig.get(CosmosConfig.RAIN_DIMS_PANELS)
                ? 1 - 0.75 * level.getRainLevel(1) - 0.2 * level.getThunderLevel(1) : 1;
        if (body == CelestialBodies.EARTH) return new Air(clear(0.735, column(Atmosphere.EARTH, y), sine) * rain, false);
        if (body == CelestialBodies.MARS) return new Air(clear(0.90, column(Atmosphere.MARS, y), sine), false);
        if (body == CelestialBodies.PANTAGRUEL) return new Air(clear(0.735, column(Atmosphere.PANTAGRUEL, y), sine) * rain, false);
        if (body == CelestialBodies.PANURGE) return new Air(clear(0.85, column(Atmosphere.PANURGE, y), sine) * rain, false);
        if (body == CelestialBodies.THELEME) return new Air(clear(0.75, column(Atmosphere.THELEME, y), sine) * rain, false);
        if (body == CelestialBodies.VENUS) {
            double s = smooth((y - CelestialBodies.VENUS_CLOUD_BASE) / (CelestialBodies.VENUS_CLOUD_TOPS - CelestialBodies.VENUS_CLOUD_BASE));
            return new Air(VENUS_GROUND + (clear(0.9, 1, sine) - VENUS_GROUND) * s, s < 0.5);
        }
        if (body == CelestialBodies.TITAN) {
            double s = smooth((y - 100) / (TITAN_HAZE_TOP - 100));
            return new Air(TITAN_GROUND + (clear(0.9, 1, sine) - TITAN_GROUND) * s, s < 0.5);
        }
        if (CelestialBodies.giant(body)) {
            double light = JupiterWorld.lightAt(y);
            return new Air(light * light, y < JupiterWorld.DECK_TOPS[0]);
        }
        return new Air(1, false);
    }
    static double clear(double base, double column, double sine) {
        double height = Math.toDegrees(Math.asin(Math.clamp(sine, 0, 1)));
        double mass = 1 / (Math.max(sine, 0) + 0.50572 * Math.pow(height + 6.07995, -1.6364));
        return Math.pow(base, Math.pow(mass * column, 0.678));
    }
    static double column(Atmosphere.Kind kind, double y) {
        return Math.clamp(Atmosphere.groundDensity(kind, y) / Atmosphere.groundDensity(kind, CelestialBody.SURFACE_DATUM), 0, 1);
    }
    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    private Sunlight() {}
}
