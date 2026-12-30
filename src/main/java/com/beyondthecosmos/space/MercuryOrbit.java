package com.beyondthecosmos.space;

import com.beyondthecosmos.world.MercuryLandforms;
import net.minecraft.world.phys.Vec3;

/** Mercury's track round the Sun. */
public final class MercuryOrbit {
    public static double mercuryRadius() { return MarsOrbit.earthRadius() * 0.3871; }
    public static final double MERCURY_ECCENTRICITY = 0.2056;
    public static long mercuryYear() { return Gravity.periodTicks(mercuryRadius(), Gravity.sunMu()); }
    public static final double INCLINATION_HEIGHT = 500;
    private static final double PERIHELION = Math.toRadians(77.46), NODE = Math.toRadians(48.33);
    private static final double START = Math.toRadians(40);
    private static final double SEMI_MAJOR_AU = 0.3871;

    public static Vec3 center(double ticks) {
        long year = MarsOrbit.earthYear();
        double e = SpaceTime.phase(ticks, year), v = yearAngle(ticks), r = sunDistance(ticks);
        return new Vec3(r * Math.cos(v) - MarsOrbit.earthRadius() * Math.cos(e),
                INCLINATION_HEIGHT * Math.sin(v - NODE),
                r * Math.sin(v) - MarsOrbit.earthRadius() * Math.sin(e));
    }
    public static Vec3 center(double ticks, double earthRadius, double sunMu) {
        double mercuryRadius = earthRadius * 0.3871;
        long year = Gravity.periodTicks(earthRadius, sunMu), own = Gravity.periodTicks(mercuryRadius, sunMu);
        double eccentric = eccentricAnomaly(SpaceTime.phase(ticks, own) + START - PERIHELION);
        double e = SpaceTime.phase(ticks, year), v = trueAnomaly(eccentric) + PERIHELION;
        double r = mercuryRadius * (1 - MERCURY_ECCENTRICITY * Math.cos(eccentric));
        return new Vec3(r * Math.cos(v) - earthRadius * Math.cos(e), INCLINATION_HEIGHT * Math.sin(v - NODE), r * Math.sin(v) - earthRadius * Math.sin(e));
    }
    public static Vec3 velocity(double ticks) {
        return center(ticks + 0.5).subtract(center(ticks - 0.5));
    }
    public static double yearAngle(double ticks) {
        return trueAnomaly(eccentricAnomaly(meanAnomaly(ticks))) + PERIHELION;
    }
    public static double aheadOfEven(double ticks) {
        double mean = meanAnomaly(ticks), ahead = trueAnomaly(eccentricAnomaly(mean)) - mean;
        return ahead - 2 * Math.PI * Math.rint(ahead / (2 * Math.PI));
    }
    public static double sunDistance(double ticks) {
        return mercuryRadius() * (1 - MERCURY_ECCENTRICITY * Math.cos(eccentricAnomaly(meanAnomaly(ticks))));
    }
    private static double meanAnomaly(double ticks) {
        long year = mercuryYear();
        return SpaceTime.phase(ticks, year) + START - PERIHELION;
    }
    public static double sunDistanceRatio(double ticks) { return sunDistance(ticks) / MarsOrbit.earthRadius(); }

    public static volatile double clockShift;

    private static double meanSubsolar(double ticks) {
        double v = yearAngle(ticks);
        Vec3 body = CelestialBodies.MERCURY.toBodyDirection(new Vec3(-Math.cos(v), 0, -Math.sin(v)), ticks);
        return Math.atan2(-body.z, body.x) + Math.toRadians(MercuryLandforms.LON_OFFSET);
    }
    private static double surfaceAnomaly(double ticks) { return -2 * meanSubsolar(ticks + clockShift); }
    public static double subsolarLongitude(double ticks) {
        double mean = meanSubsolar(ticks + clockShift), anomaly = -2 * mean;
        double ahead = trueAnomaly(eccentricAnomaly(anomaly)) - anomaly;
        ahead -= 2 * Math.PI * Math.rint(ahead / (2 * Math.PI));
        double longitude = Math.toDegrees(mean + ahead) % 360;
        return longitude > 180 ? longitude - 360 : longitude <= -180 ? longitude + 360 : longitude;
    }
    public static double surfaceSunDistanceRatio(double ticks) {
        return SEMI_MAJOR_AU * (1 - MERCURY_ECCENTRICITY * Math.cos(eccentricAnomaly(surfaceAnomaly(ticks))));
    }

    private static double trueAnomaly(double eccentric) {
        double e = MERCURY_ECCENTRICITY;
        return 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(eccentric / 2), Math.sqrt(1 - e) * Math.cos(eccentric / 2));
    }
    private static double eccentricAnomaly(double mean) {
        double e = MERCURY_ECCENTRICITY, eccentric = mean + e * Math.sin(mean);
        for (int i = 0; i < 6; i++) eccentric -= (eccentric - e * Math.sin(eccentric) - mean) / (1 - e * Math.cos(eccentric));
        return eccentric;
    }
    private MercuryOrbit() {}
}
