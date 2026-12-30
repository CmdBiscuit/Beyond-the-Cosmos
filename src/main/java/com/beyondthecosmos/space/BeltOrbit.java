package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** An orbit round the Sun in the asteroid belt. */
public record BeltOrbit(double radius, double eccentricity, double tilt, double node, double perihelion, double start) {
    public static final double FLATTEN = 1 / 40.0;
    public static double au() { return MarsOrbit.earthRadius(); }

    public static BeltOrbit real(double au, double eccentricity, double tiltDegrees, double nodeDegrees, double perihelionDegrees, double startDegrees) {
        return new BeltOrbit(au * au(), eccentricity, flattened(Math.toRadians(tiltDegrees)), Math.toRadians(nodeDegrees),
                Math.toRadians(perihelionDegrees), Math.toRadians(startDegrees));
    }
    public static double flattened(double tilt) { return Math.atan(Math.tan(tilt) * FLATTEN); }

    public long period() { return Gravity.periodTicks(radius, Gravity.sunMu()); }

    public Vec3 fromSun(double ticks) { return fromSun(ticks, period()); }
    public Vec3 fromSun(double ticks, long period) {
        double mean = SpaceTime.phase(ticks, period) + start - perihelion;
        double e = eccentricity, eccentric = mean + e * Math.sin(mean);
        for (int i = 0; i < 8; i++) {
            double step = (eccentric - e * Math.sin(eccentric) - mean) / (1 - e * Math.cos(eccentric));
            eccentric -= step;
            if (Math.abs(step) < 1.0E-13) break;
        }
        double distance = radius * (1 - e * Math.cos(eccentric));
        double anomaly = 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(eccentric / 2), Math.sqrt(1 - e) * Math.cos(eccentric / 2));
        double along = anomaly + perihelion - node;
        double cosNode = Math.cos(node), sinNode = Math.sin(node), cosAlong = Math.cos(along), sinAlong = Math.sin(along), cosTilt = Math.cos(tilt);
        return new Vec3(distance * (cosNode * cosAlong - sinNode * sinAlong * cosTilt),
                distance * sinAlong * Math.sin(tilt),
                distance * (sinNode * cosAlong + cosNode * sinAlong * cosTilt));
    }
    public Vec3 center(double ticks) { return fromSun(ticks).add(CelestialBodies.sunPosition(ticks)); }
    public Vec3 center(double ticks, long period) { return fromSun(ticks, period).add(CelestialBodies.sunPosition(ticks)); }
    public Vec3 velocity(double ticks) { return center(ticks + 0.5).subtract(center(ticks - 0.5)); }
    public double sunDistance(double ticks) { return fromSun(ticks).length(); }
    public double nearest() { return radius * (1 - eccentricity); }
    public double farthest() { return radius * (1 + eccentricity); }
}
