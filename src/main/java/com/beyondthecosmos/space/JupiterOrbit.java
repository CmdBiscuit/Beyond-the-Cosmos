package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** Jupiter's track round the Sun. */
public final class JupiterOrbit {
    public static double jupiterRadius() { return MarsOrbit.earthRadius() * 5.2028; }
    public static final double JUPITER_ECCENTRICITY = 0.0489;
    public static long jupiterYear() { return Gravity.periodTicks(jupiterRadius(), Gravity.sunMu()); }
    public static final double INCLINATION_HEIGHT = 900;
    private static final double PERIHELION = Math.toRadians(14.75);
    private static final double START = Math.toRadians(-35);

    public static Vec3 center(double ticks) {
        long year = MarsOrbit.earthYear();
        double e = SpaceTime.phase(ticks, year), v = yearAngle(ticks), r = sunDistance(ticks);
        return new Vec3(r * Math.cos(v) - MarsOrbit.earthRadius() * Math.cos(e),
                INCLINATION_HEIGHT * Math.sin(v),
                r * Math.sin(v) - MarsOrbit.earthRadius() * Math.sin(e));
    }
    public static Vec3 center(double ticks, double earthRadius, double sunMu) {
        double radius = earthRadius * 5.2028, ecc = JUPITER_ECCENTRICITY;
        double mean = SpaceTime.phase(ticks, Gravity.periodTicks(radius, sunMu)) + START - PERIHELION, eccentric = mean;
        for (int i = 0; i < 5; i++) eccentric -= (eccentric - ecc * Math.sin(eccentric) - mean) / (1 - ecc * Math.cos(eccentric));
        double e = SpaceTime.phase(ticks, Gravity.periodTicks(earthRadius, sunMu)), r = radius * (1 - ecc * Math.cos(eccentric));
        double v = 2 * Math.atan2(Math.sqrt(1 + ecc) * Math.sin(eccentric / 2), Math.sqrt(1 - ecc) * Math.cos(eccentric / 2)) + PERIHELION;
        return new Vec3(r * Math.cos(v) - earthRadius * Math.cos(e), INCLINATION_HEIGHT * Math.sin(v), r * Math.sin(v) - earthRadius * Math.sin(e));
    }
    public static Vec3 velocity(double ticks) {
        return center(ticks + 0.5).subtract(center(ticks - 0.5));
    }
    public static double yearAngle(double ticks) {
        double eccentric = eccentricAnomaly(ticks), e = JUPITER_ECCENTRICITY;
        return 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(eccentric / 2), Math.sqrt(1 - e) * Math.cos(eccentric / 2)) + PERIHELION;
    }
    public static double sunDistance(double ticks) {
        return jupiterRadius() * (1 - JUPITER_ECCENTRICITY * Math.cos(eccentricAnomaly(ticks)));
    }
    public static double sunDistanceRatio(double ticks) { return sunDistance(ticks) / MarsOrbit.earthRadius(); }

    private static double eccentricAnomaly(double ticks) {
        long year = jupiterYear();
        double mean = SpaceTime.phase(ticks, year) + START - PERIHELION, eccentric = mean;
        for (int i = 0; i < 5; i++)
            eccentric -= (eccentric - JUPITER_ECCENTRICITY * Math.sin(eccentric) - mean) / (1 - JUPITER_ECCENTRICITY * Math.cos(eccentric));
        return eccentric;
    }
    private JupiterOrbit() {}
}
