package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** A moon's orbit round its planet: Saturn's four. */
public record MoonOrbit(CelestialBody parent, double radius, double eccentricity, double plane, double periapsis, double start) {
    public static final double FLATTEN = 0;

    public static MoonOrbit round(CelestialBody parent, double radii, double eccentricity, double periapsisDegrees, double startDegrees) {
        return new MoonOrbit(parent, radii * parent.halfSize(), eccentricity, Math.atan(Math.tan(parent.axialTilt()) * FLATTEN),
                Math.toRadians(periapsisDegrees), Math.toRadians(startDegrees));
    }

    public long period() { return Gravity.periodTicks(radius, Gravity.mu(parent)); }
    public double meanLongitude(double ticks) { return SpaceTime.phase(ticks, period()) + start; }

    public Vec3 fromParent(double ticks) { return fromParent(ticks, radius, period()); }
    public Vec3 fromParent(double ticks, double radius, long period) {
        double mean = SpaceTime.phase(ticks, period) + start - periapsis;
        double e = eccentricity, eccentric = mean + e * Math.sin(mean);
        for (int i = 0; i < 8; i++) {
            double step = (eccentric - e * Math.sin(eccentric) - mean) / (1 - e * Math.cos(eccentric));
            eccentric -= step;
            if (Math.abs(step) < 1.0E-13) break;
        }
        double distance = radius * (1 - e * Math.cos(eccentric));
        double along = 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(eccentric / 2), Math.sqrt(1 - e) * Math.cos(eccentric / 2)) + periapsis;
        double x = distance * Math.cos(along), z = -distance * Math.sin(along);
        return new Vec3(x, -z * Math.sin(plane), z * Math.cos(plane));
    }
    public Vec3 center(double ticks) { return fromParent(ticks).add(parent.center(ticks)); }
    public Vec3 velocity(double ticks) { return center(ticks + 0.5).subtract(center(ticks - 0.5)); }
    public double facing(double ticks) { return meanLongitude(ticks) + Math.PI; }
    public double nearest() { return radius * (1 - eccentricity); }
    public double farthest() { return radius * (1 + eccentricity); }
    public double reach(CelestialBody moon) { return Gravity.FAR * radius * Math.cbrt(Gravity.mu(moon) / (3 * Gravity.mu(parent))); }
}
