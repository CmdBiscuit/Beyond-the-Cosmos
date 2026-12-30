package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** Heliocentric Earth/Mars tracks expressed relative to the Earth-fixed game map. */
public final class MarsOrbit {
    private static final double CUBE_EARTH_RADIUS = 150_000 * CelestialBodies.DISTANCE_SCALE;
    public static double earthRadius() { return CUBE_EARTH_RADIUS * CelestialBodies.apart(); }
    public static double marsRadius() { return earthRadius() * 1.524; }
    public static final double MARS_ECCENTRICITY = 0.0934;
    public static long earthYear() { return Gravity.periodTicks(earthRadius(), Gravity.sunMu()); }
    public static long marsYear() { return Gravity.periodTicks(marsRadius(), Gravity.sunMu()); }
    public static final double INCLINATION_HEIGHT = 540;
    private static final double PERIHELION = Math.toRadians(336);
    private static final double START = Math.toRadians(84);

    public static Vec3 center(double ticks) {
        double e = angle(ticks, earthYear()), m = yearAngle(ticks), r = sunDistance(ticks);
        return new Vec3(r * Math.cos(m) - earthRadius() * Math.cos(e),
                INCLINATION_HEIGHT * Math.sin(m),
                r * Math.sin(m) - earthRadius() * Math.sin(e));
    }
    public static Vec3 center(double ticks, double earthRadius, double sunMu) {
        double marsRadius = earthRadius * 1.524, ecc = MARS_ECCENTRICITY;
        double mean = angle(ticks, Gravity.periodTicks(marsRadius, sunMu)) + START - PERIHELION, eccentric = mean;
        for (int i = 0; i < 5; i++) eccentric -= (eccentric - ecc * Math.sin(eccentric) - mean) / (1 - ecc * Math.cos(eccentric));
        double e = angle(ticks, Gravity.periodTicks(earthRadius, sunMu)), r = marsRadius * (1 - ecc * Math.cos(eccentric));
        double m = 2 * Math.atan2(Math.sqrt(1 + ecc) * Math.sin(eccentric / 2), Math.sqrt(1 - ecc) * Math.cos(eccentric / 2)) + PERIHELION;
        return new Vec3(r * Math.cos(m) - earthRadius * Math.cos(e), INCLINATION_HEIGHT * Math.sin(m), r * Math.sin(m) - earthRadius * Math.sin(e));
    }
    public static Vec3 velocity(double ticks) {
        return center(ticks + 0.5).subtract(center(ticks - 0.5));
    }
    public static double yearAngle(double ticks) {
        double eccentric = eccentricAnomaly(ticks), e = MARS_ECCENTRICITY;
        double trueAnomaly = 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(eccentric / 2), Math.sqrt(1 - e) * Math.cos(eccentric / 2));
        return trueAnomaly + PERIHELION;
    }
    public static double sunDistance(double ticks) {
        return marsRadius() * (1 - MARS_ECCENTRICITY * Math.cos(eccentricAnomaly(ticks)));
    }
    public static double sunDistanceRatio(double ticks) { return sunDistance(ticks) / earthRadius(); }

    private static double eccentricAnomaly(double ticks) {
        double mean = angle(ticks, marsYear()) + START - PERIHELION, eccentric = mean;
        for (int i = 0; i < 5; i++)
            eccentric -= (eccentric - MARS_ECCENTRICITY * Math.sin(eccentric) - mean) / (1 - MARS_ECCENTRICITY * Math.cos(eccentric));
        return eccentric;
    }
    private static double angle(double ticks, long period) { return SpaceTime.phase(ticks, period); }
    private MarsOrbit() {}
}
