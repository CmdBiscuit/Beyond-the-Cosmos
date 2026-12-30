package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** Saturn's track round the Sun. */
public final class SaturnOrbit {
    public static double saturnRadius() { return MarsOrbit.earthRadius() * 9.5826; }
    public static final double SATURN_ECCENTRICITY = 0.0565;
    public static long saturnYear() { return Gravity.periodTicks(saturnRadius(), Gravity.sunMu()); }
    public static final double INCLINATION_HEIGHT = 1700;
    private static final double PERIHELION = Math.toRadians(92.43);
    private static final double START = Math.toRadians(75);

    public static Vec3 center(double ticks) {
        long year = MarsOrbit.earthYear();
        double e = SpaceTime.phase(ticks, year), v = yearAngle(ticks), r = sunDistance(ticks);
        return new Vec3(r * Math.cos(v) - MarsOrbit.earthRadius() * Math.cos(e),
                INCLINATION_HEIGHT * Math.sin(v),
                r * Math.sin(v) - MarsOrbit.earthRadius() * Math.sin(e));
    }
    public static Vec3 center(double ticks, double earthRadius, double sunMu) {
        double radius = earthRadius * 9.5826, eccentric = eccentricAnomaly(ticks, radius, sunMu);
        double e = SpaceTime.phase(ticks, Gravity.periodTicks(earthRadius, sunMu)), r = radius * (1 - SATURN_ECCENTRICITY * Math.cos(eccentric));
        double v = yearAngle(ticks, earthRadius, sunMu);
        return new Vec3(r * Math.cos(v) - earthRadius * Math.cos(e), INCLINATION_HEIGHT * Math.sin(v), r * Math.sin(v) - earthRadius * Math.sin(e));
    }
    public static double yearAngle(double ticks, double earthRadius, double sunMu) {
        double eccentric = eccentricAnomaly(ticks, earthRadius * 9.5826, sunMu), e = SATURN_ECCENTRICITY;
        return 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(eccentric / 2), Math.sqrt(1 - e) * Math.cos(eccentric / 2)) + PERIHELION;
    }
    private static double eccentricAnomaly(double ticks, double radius, double sunMu) {
        double mean = SpaceTime.phase(ticks, Gravity.periodTicks(radius, sunMu)) + START - PERIHELION, eccentric = mean;
        for (int i = 0; i < 5; i++)
            eccentric -= (eccentric - SATURN_ECCENTRICITY * Math.sin(eccentric) - mean) / (1 - SATURN_ECCENTRICITY * Math.cos(eccentric));
        return eccentric;
    }
    public static Vec3 velocity(double ticks) {
        return center(ticks + 0.5).subtract(center(ticks - 0.5));
    }
    public static double yearAngle(double ticks) {
        double eccentric = eccentricAnomaly(ticks), e = SATURN_ECCENTRICITY;
        return 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(eccentric / 2), Math.sqrt(1 - e) * Math.cos(eccentric / 2)) + PERIHELION;
    }
    public static double sunDistance(double ticks) {
        return saturnRadius() * (1 - SATURN_ECCENTRICITY * Math.cos(eccentricAnomaly(ticks)));
    }
    public static double sunDistanceRatio(double ticks) { return sunDistance(ticks) / MarsOrbit.earthRadius(); }

    private static double eccentricAnomaly(double ticks) {
        long year = saturnYear();
        double mean = SpaceTime.phase(ticks, year) + START - PERIHELION, eccentric = mean;
        for (int i = 0; i < 5; i++)
            eccentric -= (eccentric - SATURN_ECCENTRICITY * Math.sin(eccentric) - mean) / (1 - SATURN_ECCENTRICITY * Math.cos(eccentric));
        return eccentric;
    }
    private SaturnOrbit() {}
}
