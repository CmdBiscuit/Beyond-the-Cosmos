package com.beyondthecosmos.world;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.world.MercuryLandforms.Region;
import net.minecraft.world.phys.Vec3;

/** Mercury's ground, column by column. */
public final class MercuryGeography {
    public record Column(double height, Region region) {}

    private record Cache(long x, long z, Column column) {}
    private static final ThreadLocal<Cache> LAST = new ThreadLocal<>();

    public static Column at(double blockX, double blockZ) {
        long x = (long) Math.floor(blockX), z = (long) Math.floor(blockZ);
        Cache last = LAST.get();
        if (last != null && last.x == x && last.z == z) return last.column;
        Column column = compute(x + 0.5, z + 0.5);
        LAST.set(new Cache(x, z, column));
        return column;
    }

    private static Column compute(double blockX, double blockZ) {
        Vec3 direction = CelestialBodies.MERCURY.bodyDirectionAt(blockX, blockZ);
        var field = MercuryLandforms.at(direction.x, direction.y, direction.z);
        double height = MercuryLandforms.DATUM + field.height();
        Region region = field.region();
        double[] craters = craters(blockX, blockZ, field.craters(), Math.abs(field.lat()));
        height += craters[0];
        if (craters[1] > 0 && region != Region.MASSIFS) region = Region.POLAR_ICE;
        if (field.hollows() > 0.02) {
            double[] hollow = hollows(blockX, blockZ, field.hollows());
            height += hollow[0];
            if (hollow[1] > 0 && region != Region.POLAR_ICE) region = Region.HOLLOWS;
        }
        if (field.knobs() > 0.05) height += Math.floor(field.knobs() * knobs(blockX, blockZ));
        if (field.ridges() > 0.05) height += Math.floor(field.ridges() * ridges(blockX, blockZ));
        if (field.rim() > 0.1) height += Math.floor(field.rim() * crags(blockX, blockZ));
        double relief = switch (region) {
            case MASSIFS -> 5;
            case SMOOTH_PLAINS, POLAR_ICE -> 1.5;
            default -> 3;
        };
        height += (noise(blockX / 56, blockZ / 56, 3) - 0.5) * relief * 2 + (noise(blockX / 14, blockZ / 14, 5) - 0.5) * 2;
        return new Column(Math.clamp(height, -50, 260), region);
    }

    private static double[] craters(double x, double z, double density, double latitude) {
        double change = 0, cold = 0;
        for (int size = 0; size < 2; size++) {
            double cell = size == 0 ? 144 : 44, chance = (size == 0 ? 0.55 : 0.45) * density;
            int seed = 811 + size * 17, gx = (int) Math.floor(x / cell), gz = (int) Math.floor(z / cell);
            for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
                if (hash(cx, cz, 1, seed) > chance) continue;
                double s = hash(cx, cz, 2, seed), radius = size == 0 ? 10 + s * s * 46 : 3 + s * 9;
                double centerX = (cx + 0.15 + 0.7 * hash(cx, cz, 3, seed)) * cell, centerZ = (cz + 0.15 + 0.7 * hash(cx, cz, 4, seed)) * cell;
                double d = Math.hypot(x - centerX, z - centerZ) / radius;
                if (d >= 1.8) continue;
                double fresh = hash(cx, cz, 5, seed), depth = radius * 0.42 * (0.45 + 0.55 * fresh), rim = radius * 0.09 * (0.4 + 0.6 * fresh);
                if (d < 1) change -= depth * (1 - d * d);
                change += rim * (bump(d, 1.0, 0.3) + (d > 1 ? 0.5 * smooth((1.8 - d) / 0.8) : 0));
                if (latitude > 84 && d < 0.6 && depth > 2.5) cold = 1;
            }
        }
        return new double[] {Math.floor(change), cold};
    }

    private static double[] hollows(double x, double z, double chance) {
        double change = 0, bright = 0;
        int gx = (int) Math.floor(x / 90), gz = (int) Math.floor(z / 90);
        for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
            int count = 1 + (int) (hash(cx, cz, 1, 821) * 3);
            for (int k = 0; k < count; k++) {
                if (hash(cx, cz, 10 + k, 821) > chance * 0.9) continue;
                double[] pit = pit(cx, cz, k);
                double angle = Math.atan2(z - pit[1], x - pit[0]);
                double outline = pit[2] * (0.75 + 0.5 * noise(Math.cos(angle) * 1.7 + k * 3.1, Math.sin(angle) * 1.7 + cx * 0.37 + cz * 0.11, 823));
                double d = Math.hypot(x - pit[0], z - pit[1]) / outline;
                if (d < 1.35) bright = 1;
                if (d < 1) change = Math.min(change, d < 0.8 ? -3 : d < 0.92 ? -2 : -1);
            }
        }
        return new double[] {change, bright};
    }
    private static double[] pit(int cx, int cz, int k) {
        return new double[] {cx * 90 + 12 + hash(cx, cz, 20 + k, 821) * 66, cz * 90 + 12 + hash(cx, cz, 30 + k, 821) * 66, 7 + hash(cx, cz, 40 + k, 821) * 23};
    }

    private static double crags(double x, double z) {
        double n = noise(x / 46, z / 46, 101) * 0.65 + noise(x / 15, z / 15, 102) * 0.35;
        return Math.floor(Math.max(0, n - 0.35) * 40 / 3) * 3;
    }
    private static double knobs(double x, double z) {
        double small = smooth((noise(x / 38, z / 38, 91) - 0.52) / 0.14) * 12;
        double big = smooth((noise(x / 150, z / 150, 92) - 0.6) / 0.12) * 22;
        return Math.max(small, big);
    }
    private static double ridges(double x, double z) {
        double most = 0;
        for (int set = 0; set < 2; set++) {
            double warp = (noise(x / 400, z / 400, 95 + set) - 0.5) * 300;
            double n = set == 0 ? noise((x + warp) / 900, (z - warp) / 900, 97) : noise((x * 0.6 - z * 0.8 + warp) / 700, (x * 0.8 + z * 0.6) / 700, 98);
            double ridge = smooth(1 - Math.abs(n - 0.5) / 0.035) * (0.65 + 0.35 * noise(x / 200, z / 200, 99 + set));
            most = Math.max(most, ridge * 9);
        }
        return most;
    }

    public static double[] hollowNear(double x, double z) {
        double[] best = null;
        double nearest = Double.MAX_VALUE;
        int gx = (int) Math.floor(x / 90), gz = (int) Math.floor(z / 90);
        for (int cx = gx - 4; cx <= gx + 4; cx++) for (int cz = gz - 4; cz <= gz + 4; cz++) {
            int count = 1 + (int) (hash(cx, cz, 1, 821) * 3);
            for (int k = 0; k < count; k++) {
                double[] pit = pit(cx, cz, k);
                Vec3 direction = CelestialBodies.MERCURY.bodyDirectionAt(pit[0], pit[1]);
                double chance = MercuryLandforms.at(direction.x, direction.y, direction.z).hollows();
                if (chance <= 0.02 || hash(cx, cz, 10 + k, 821) > chance * 0.9) continue;
                double distance = Math.hypot(pit[0] - x, pit[1] - z);
                if (distance < nearest) { nearest = distance; best = pit; }
            }
        }
        return best;
    }

    private static double bump(double value, double center, double halfWidth) { return MercuryLandforms.bump(value, center, halfWidth); }
    private static double smooth(double t) { return MercuryLandforms.smooth(t); }
    private static double noise(double x, double z, int seed) { return MercuryLandforms.noise(x, 0, z, seed); }
    private static double hash(int x, int y, int z, int seed) { return MercuryLandforms.hash(x, y, z, seed); }
    private MercuryGeography() {}
}
