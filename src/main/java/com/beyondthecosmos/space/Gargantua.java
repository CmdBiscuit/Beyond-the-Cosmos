package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** Gargantua's system: a supermassive black hole. */
public final class Gargantua {
    public static final double LIGHT = 10_000;
    public static final double HORIZON = 2_000_000 * CelestialBody.KSP_SCALE;
    public static final double MU = LIGHT * LIGHT * HORIZON / 2;
    public static final Vec3 ORIGIN = new Vec3(1.0E11, 0, 0);
    public static final double REGION = 2.0E9 * CelestialBody.KSP_SCALE;
    public static final double DISK_INNER = 3, DISK_OUTER = 12;
    public static final double DISK_TILT = Math.toRadians(8);
    public static final double MOUTH_RADIUS = 30_000 * CelestialBody.KSP_SCALE;
    public static final double NEAR_MOUTH_OUT = 5_000_000 * CelestialBody.KSP_SCALE, NEAR_MOUTH_AHEAD = Math.toRadians(30);
    public static final double FAR_MOUTH_OUT = 25 * HORIZON;

    public static boolean holds(Vec3 truePlace) { return truePlace.distanceToSqr(ORIGIN) < REGION * REGION; }

    public static Vec3 nearMouth(double time) { return nearMouth(CelestialBodies.SATURN.center(time), SaturnOrbit.yearAngle(time), NEAR_MOUTH_OUT); }
    public static Vec3 nearMouth(Vec3 saturn, double yearAngle, double out) {
        double c = Math.cos(NEAR_MOUTH_AHEAD), s = Math.sin(NEAR_MOUTH_AHEAD);
        Vec3 sunward = new Vec3(-Math.cos(yearAngle), 0, -Math.sin(yearAngle)), ahead = new Vec3(-Math.sin(yearAngle), 0, Math.cos(yearAngle));
        return saturn.add(sunward.scale(c * out)).add(ahead.scale(s * out));
    }
    public static Vec3 nearMouthVelocity(double time) { return nearMouth(time + 0.5).subtract(nearMouth(time - 0.5)); }

    public static boolean inMouth(Vec3 mouth, Vec3 place, double margin) {
        double r = MOUTH_RADIUS + margin, x = place.x - mouth.x, y = place.y - mouth.y, z = place.z - mouth.z;
        if (PlanetShape.round()) return x * x + y * y + z * z < r * r;
        return Math.abs(x) < r && Math.abs(y) < r && Math.abs(z) < r;
    }

    public static Vec3 farMouth(double time) { return farMouth(SaturnOrbit.yearAngle(time), FAR_MOUTH_OUT); }
    public static Vec3 farMouth(double yearAngle, double out) {
        double toSaturn = yearAngle - NEAR_MOUTH_AHEAD;
        return ORIGIN.add(-Math.sin(toSaturn) * out, 0, Math.cos(toSaturn) * out);
    }
    public static Vec3 farMouthVelocity(double time) { return farMouth(time + 0.5).subtract(farMouth(time - 0.5)); }
    public static Vec3 through(Vec3 at, boolean intoNear, double time) {
        Vec3 from = intoNear ? nearMouth(time) : farMouth(time), to = intoNear ? farMouth(time) : nearMouth(time);
        return to.subtract(at.subtract(from));
    }

    private Gargantua() {}
}
