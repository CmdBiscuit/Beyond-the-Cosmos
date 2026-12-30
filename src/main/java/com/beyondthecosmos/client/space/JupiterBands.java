package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.PlanetShape;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

final class JupiterBands {
    static final float[] WHITE = {1, 1, 1};
    private static final float[] POLAR_DARK = {0.66f, 0.69f, 0.72f}, POLAR = {0.73f, 0.75f, 0.78f}, BELT_TAN = {0.88f, 0.81f, 0.73f},
            TEMPERATE = {0.91f, 0.87f, 0.81f}, BELT_ORANGE = {0.90f, 0.75f, 0.61f}, BELT_BROWN = {0.83f, 0.69f, 0.58f},
            ZONE_CREAM = {0.96f, 0.94f, 0.90f}, DUSKY = {0.80f, 0.78f, 0.75f};
    private static final double[] EDGES = {90, 64, 52, 46, 31, 25.5, 19.5, 7, -7, -20, -28, -33, -39, -44, -57, -90.01};
    private static final float[][] TINTS = {POLAR_DARK, POLAR, BELT_TAN, TEMPERATE, BELT_ORANGE, WHITE, BELT_BROWN, WHITE, BELT_BROWN, WHITE,
            BELT_ORANGE, ZONE_CREAM, BELT_TAN, DUSKY, POLAR_DARK};
    private static final double[] CUBE_EDGES = {90, 74, 67, 61.6, 57.6, 46.4, 43.6, 31, 26, 19.5, 7.2, -7.2, -20, -28, -33, -39, -44,
            -56.6, -62.4, -68, -74, -90.01};
    private static final float[][] CUBE_TINTS = {POLAR_DARK, POLAR, ZONE_CREAM, BELT_TAN, TEMPERATE, BELT_TAN, TEMPERATE, BELT_ORANGE, WHITE,
            BELT_BROWN, WHITE, BELT_BROWN, WHITE, BELT_ORANGE, ZONE_CREAM, BELT_TAN, TEMPERATE, BELT_TAN, DUSKY, POLAR, POLAR_DARK};
    private static final float[] S_ZONE = {1, 0.98f, 0.92f}, S_BRIGHT = {1, 1, 0.96f}, S_BELT = {0.94f, 0.87f, 0.73f}, S_CAP = {0.80f, 0.85f, 0.90f},
            S_HOOD = {0.82f, 0.76f, 0.68f};
    private static final double[] SATURN_EDGES = {90, 78, 72, 65.6, 61.2, 54.8, 50.6, 44.2, 39.2, 30.6, 19.4, -18.6, -30.2, -38.2, -45.4, -53.2,
            -58, -64.4, -69.5, -74.5, -90.01};
    private static final float[][] SATURN_TINTS = {S_CAP, S_BELT, S_ZONE, S_BELT, S_ZONE, S_BELT, S_ZONE, S_BELT, S_ZONE, S_BELT, S_BRIGHT, S_BELT,
            S_ZONE, S_BELT, S_ZONE, S_BELT, S_ZONE, S_BELT, S_ZONE, S_HOOD};
    private static final double SOFT = 1.5;
    private static final double SIDE = 50, ROUND = 0.3;

    static float[] at(double latitude) {
        double[] edges = GiantLook.saturn() ? SATURN_EDGES : PlanetShape.round() ? EDGES : CUBE_EDGES;
        float[][] tints = GiantLook.saturn() ? SATURN_TINTS : PlanetShape.round() ? TINTS : CUBE_TINTS;
        int band = 0;
        while (band < tints.length - 1 && latitude < edges[band + 1]) band++;
        float[] tint = tints[band].clone();
        double toNorth = edges[band] - latitude, toSouth = latitude - edges[band + 1];
        if (band > 0 && toNorth < SOFT) mix(tint, tints[band - 1], 0.5 * (1 - toNorth / SOFT));
        else if (band < tints.length - 1 && toSouth < SOFT) mix(tint, tints[band + 1], 0.5 * (1 - toSouth / SOFT));
        return tint;
    }
    private static void mix(float[] tint, float[] other, double share) {
        for (int i = 0; i < 3; i++) tint[i] += (other[i] - tint[i]) * (float) share;
    }

    static double latitude(Vec3 direction) {
        if (PlanetShape.round()) return Math.toDegrees(Math.asin(Math.clamp(direction.y, -1, 1)));
        double up = Math.abs(direction.y), across = Math.max(Math.abs(direction.x), Math.abs(direction.z));
        if (up < across) return SIDE * direction.y / across;
        double x = direction.x / up, z = direction.z / up, m = across / up, t = Math.clamp((m - ROUND) / (1 - ROUND), 0, 1), s = t * t * (3 - 2 * t);
        double ring = m <= 0 ? 0 : Math.pow(Math.hypot(x, z), 1 - s) * Math.pow(m, s);
        return Math.signum(direction.y) * (90 - (90 - SIDE) * ring);
    }

    static float[] under(ClientLevel level, Vec3 place) {
        GiantLook.use(level);
        return at(latitude(GiantLook.body().bodyDirectionAt(place.x, place.z)));
    }

    private JupiterBands() {}
}
