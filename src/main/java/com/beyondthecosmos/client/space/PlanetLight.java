package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import net.minecraft.world.phys.Vec3;

/** Sunlight on a cube world. */
final class PlanetLight {
    static final double DISPLAY_GAMMA = 2.2;

    static Vec3 normal(Vec3 offset) {
        return offset.normalize();
    }
    static double sun(Vec3 normal, Vec3 toSun) { return normal.dot(toSun); }
    static double day(double sun) {
        double t = Math.clamp((sun + 0.06) / 0.32, 0, 1);
        return t * t * (3 - 2 * t);
    }
    static double twilight(double sun) { return Math.exp(-(sun - 0.02) * (sun - 0.02) / 0.012); }

    static double surface(CelestialBody body, double sun, double view, double phase, double exposure) {
        double light;
        if (airless(body)) light = sun <= 0 ? 0 : 2 * sun / (sun + Math.max(view, 0)) * opposition(phase);
        else if (deepCloud(body)) light = (sun <= 0 ? 0 : Math.pow(sun, MINNAERT) * Math.pow(Math.max(view, 0.05), MINNAERT - 1))
                + airTwilight(body, sun);
        else light = Math.max(0, sun) + airTwilight(body, sun);
        return Math.pow(Math.min(1, light * exposure), 1 / DISPLAY_GAMMA);
    }
    static final double MINNAERT = 0.75;
    private static double opposition(double phase) {
        double halfAngle = Math.acos(Math.clamp(phase, -1, 1)) / 2;
        return (1 + SURGE / (1 + Math.tan(halfAngle) / SURGE_WIDTH)) / (1 + SURGE);
    }
    private static final double SURGE = 0.45, SURGE_WIDTH = 0.06;
    static double exposure(CelestialBody body, SpaceScene scene) {
        double above = body.distanceToSurface(scene.observerPosition(), scene.gameTime());
        double t = Math.clamp((above - 2 * body.launchClearance()) / (0.3 * body.halfSize()), 0, 1);
        return NEAR_EXPOSURE - (NEAR_EXPOSURE - 1) * t * t * (3 - 2 * t);
    }
    static double sunShare(CelestialBody body, Vec3 toSun, double time) {
        if (!CelestialBodies.planetMoon(body)) return 1;
        var saturn = CelestialBodies.parent(body);
        Vec3 at = body.center(time), toSaturn = saturn.center(time).subtract(at);
        double off = toSaturn.length(), sunOff = CelestialBodies.sunPosition(time).distanceTo(at);
        if (off >= sunOff) return 1;
        double apart = Math.acos(Math.clamp(toSun.normalize().dot(toSaturn) / off, -1, 1));
        double wide = Math.asin(Math.min(1, saturn.halfSize() / off)), sun = Math.asin(Math.min(1, CelestialBodies.sunHalfSize() / sunOff));
        double t = Math.clamp((apart - (wide - sun)) / (2 * sun), 0, 1);
        return t * t * (3 - 2 * t);
    }
    private static final double NEAR_EXPOSURE = 3;
    private static double airTwilight(CelestialBody body, double sun) {
        double t = Math.clamp(1 + sun / twilightReach(body), 0, 1);
        return twilightStrength(body) * t * t * (3 - 2 * t);
    }
    static double twilightStrength(CelestialBody body) {
        return body == CelestialBodies.MARS ? 0.0008 : hazy(body) ? 0.003 : CelestialBodies.giant(body) ? 0.002 : 0.0015;
    }
    private static boolean hazy(CelestialBody body) { return body == CelestialBodies.VENUS || body == CelestialBodies.TITAN; }
    static double twilightReach(CelestialBody body) {
        return body == CelestialBodies.MARS ? 0.12 : hazy(body) ? 0.16 : CelestialBodies.giant(body) ? 0.12 : 0.10;
    }
    static boolean deepCloud(CelestialBody body) { return body == CelestialBodies.VENUS || CelestialBodies.giant(body) || body == CelestialBodies.TITAN; }
    static double warmth(CelestialBody body, double sun) {
        return airless(body) ? 0 : twilight(sun) * 0.35;
    }
    static boolean airless(CelestialBody body) {
        return body == CelestialBodies.MOON || body == CelestialBodies.MERCURY || CelestialBodies.inBelt(body)
                || CelestialBodies.saturnMoon(body) && body != CelestialBodies.TITAN
                || CelestialBodies.jupiterMoon(body);
    }
    static float[] ground(CelestialBody body, double sun, double view, double phase, double exposure) {
        double light = surface(body, sun, view, phase, exposure), warm = warmth(body, sun);
        return new float[] {(float) Math.min(1, light * (1 + warm * 0.4)), (float) (light * (1 - warm * 0.15)), (float) (light * (1 - warm * 0.45))};
    }
    private PlanetLight() {}
}
