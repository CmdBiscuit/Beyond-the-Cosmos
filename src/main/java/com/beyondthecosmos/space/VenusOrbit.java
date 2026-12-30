package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** Venus's track round the Sun. */
public final class VenusOrbit {
    public static double venusRadius() { return MarsOrbit.earthRadius() * 0.7233; }
    public static final double VENUS_ECCENTRICITY = 0.0068;
    public static long venusYear() { return Gravity.periodTicks(venusRadius(), Gravity.sunMu()); }
    public static final double INCLINATION_HEIGHT = 300;
    private static final double PERIHELION = Math.toRadians(131.5);
    private static final double START = Math.toRadians(40);

    public static Vec3 center(double ticks) {
        long year = MarsOrbit.earthYear();
        double e = SpaceTime.phase(ticks, year), v = yearAngle(ticks), r = sunDistance(ticks);
        return new Vec3(r * Math.cos(v) - MarsOrbit.earthRadius() * Math.cos(e),
                INCLINATION_HEIGHT * Math.sin(v),
                r * Math.sin(v) - MarsOrbit.earthRadius() * Math.sin(e));
    }
    public static Vec3 center(double ticks, double earthRadius, double sunMu) {
        double venusRadius = earthRadius * 0.7233, ecc = VENUS_ECCENTRICITY;
        long year = Gravity.periodTicks(earthRadius, sunMu), own = Gravity.periodTicks(venusRadius, sunMu);
        double mean = SpaceTime.phase(ticks, own) + START - PERIHELION, eccentric = mean;
        for (int i = 0; i < 4; i++) eccentric -= (eccentric - ecc * Math.sin(eccentric) - mean) / (1 - ecc * Math.cos(eccentric));
        double e = SpaceTime.phase(ticks, year), r = venusRadius * (1 - ecc * Math.cos(eccentric));
        double v = 2 * Math.atan2(Math.sqrt(1 + ecc) * Math.sin(eccentric / 2), Math.sqrt(1 - ecc) * Math.cos(eccentric / 2)) + PERIHELION;
        return new Vec3(r * Math.cos(v) - earthRadius * Math.cos(e), INCLINATION_HEIGHT * Math.sin(v), r * Math.sin(v) - earthRadius * Math.sin(e));
    }
    public static Vec3 velocity(double ticks) {
        return center(ticks + 0.5).subtract(center(ticks - 0.5));
    }
    public static double yearAngle(double ticks) {
        double eccentric = eccentricAnomaly(ticks), e = VENUS_ECCENTRICITY;
        return 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(eccentric / 2), Math.sqrt(1 - e) * Math.cos(eccentric / 2)) + PERIHELION;
    }
    public static double sunDistance(double ticks) {
        return venusRadius() * (1 - VENUS_ECCENTRICITY * Math.cos(eccentricAnomaly(ticks)));
    }
    public static double sunDistanceRatio(double ticks) { return sunDistance(ticks) / MarsOrbit.earthRadius(); }

    private static double eccentricAnomaly(double ticks) {
        long year = venusYear();
        double mean = SpaceTime.phase(ticks, year) + START - PERIHELION, eccentric = mean;
        for (int i = 0; i < 4; i++)
            eccentric -= (eccentric - VENUS_ECCENTRICITY * Math.sin(eccentric) - mean) / (1 - VENUS_ECCENTRICITY * Math.cos(eccentric));
        return eccentric;
    }
    private VenusOrbit() {}
}
