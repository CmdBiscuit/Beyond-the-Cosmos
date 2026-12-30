package com.beyondthecosmos.world;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.world.MoonLandforms.Region;
import net.minecraft.world.phys.Vec3;

/** The Moon's ground, column by column. */
public final class MoonGeography {
    public record Column(double height, Region region) {}

    private static final int CACHE_BITS = 5, CACHE_MASK = (1 << CACHE_BITS) - 1;
    private static final class Cache {
        final long[] keys = new long[1 << 2 * CACHE_BITS];
        final Column[] columns = new Column[1 << 2 * CACHE_BITS];
    }
    private static final ThreadLocal<Cache> CACHE = ThreadLocal.withInitial(Cache::new);

    public static Column at(double blockX, double blockZ) {
        long x = (long) Math.floor(blockX), z = (long) Math.floor(blockZ), key = (x << 32) ^ (z & 0xffffffffL);
        Cache cache = CACHE.get();
        int slot = (int) ((x & CACHE_MASK) | (z & CACHE_MASK) << CACHE_BITS);
        Column column = cache.columns[slot];
        if (column != null && cache.keys[slot] == key) return column;
        column = compute(x + 0.5, z + 0.5);
        cache.keys[slot] = key;
        cache.columns[slot] = column;
        return column;
    }

    private static Column compute(double blockX, double blockZ) {
        Vec3 direction = CelestialBodies.MOON.bodyDirectionAt(blockX, blockZ);
        var field = MoonLandforms.at(direction.x, direction.y, direction.z);
        double height = MoonLandforms.DATUM + field.height();
        Region region = field.region();
        double[] craters = craters(blockX, blockZ, field.craters(), Math.abs(field.lat()));
        height += craters[0];
        if (craters[1] > 0 && region != Region.MOUNTAINS) region = Region.POLAR_ICE;
        if (craters[2] > 0) {
            if (region == Region.HIGHLANDS) region = Region.RAYED_HIGHLANDS;
            else if (region == Region.MARIA) region = Region.RAYED_MARIA;
        }
        if (field.ridges() > 0.05) height += Math.floor(field.ridges() * ridges(blockX, blockZ));
        if (field.domes() > 0.05) height += field.domes() * domes(blockX, blockZ);
        if (region == Region.MOUNTAINS) height += Math.floor(Math.max(field.rim(), 0.4) * crags(blockX, blockZ));
        boolean mare = region == Region.MARIA || region == Region.RAYED_MARIA;
        double relief = region == Region.MOUNTAINS ? 4 : mare || region == Region.POLAR_ICE ? 1 : 2.5;
        height += (noise(blockX / 64, blockZ / 64, 3) - 0.5) * relief * 2 + (noise(blockX / 16, blockZ / 16, 5) - 0.5) * (mare ? 1 : 2)
                + (noise(blockX / 5, blockZ / 5, 7) - 0.5) * (mare ? 0.7 : 1.4);
        return new Column(Math.clamp(height, -50, 184), region);
    }

    private static double[] craters(double x, double z, double density, double latitude) {
        double change = 0, cold = 0, bright = 0;
        for (int size = 0; size < 4; size++) {
            double cell = CELL[size], chance = CHANCE[size] * density;
            int seed = 1811 + size * 17, gx = (int) Math.floor(x / cell), gz = (int) Math.floor(z / cell);
            for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
                if (hash(cx, cz, 1, seed) > chance) continue;
                double s = hash(cx, cz, 2, seed);
                double radius = size == 0 ? 18 + s * s * 37 : size == 1 ? 6 + s * 12 : size == 2 ? 2.5 + s * 3.5 : 1.5 + s * 1.5;
                double centerX = (cx + 0.15 + 0.7 * hash(cx, cz, 3, seed)) * cell, centerZ = (cz + 0.15 + 0.7 * hash(cx, cz, 4, seed)) * cell;
                double d = Math.hypot(x - centerX, z - centerZ) / radius;
                if (d >= 1.8) continue;
                double fresh = hash(cx, cz, 5, seed), depth = radius * 0.45 * (0.45 + 0.55 * fresh), rim = radius * 0.1 * (0.4 + 0.6 * fresh);
                if (d < 1) change -= depth * (1 - d * d);
                change += rim * (bump(d, 1.0, 0.3) + (d > 1 ? 0.5 * smooth((1.8 - d) / 0.8) : 0));
                if (fresh > 0.95 && d < 1.5 && size < 2) bright = 1;
                if (latitude > 84 && d < 0.6 && depth > 2.5) cold = 1;
            }
        }
        return new double[] {Math.floor(change), cold, bright};
    }
    private static final double[] CELL = {200, 64, 24, 12}, CHANCE = {0.5, 0.6, 0.85, 0.7};

    private static double ridges(double x, double z) {
        double most = 0;
        for (int set = 0; set < 2; set++) {
            double warp = (noise(x / 300, z / 300, 95 + set) - 0.5) * 220;
            double n = set == 0 ? noise((x + warp) / 640, (z - warp) / 640, 97) : noise((x * 0.6 - z * 0.8 + warp) / 520, (x * 0.8 + z * 0.6) / 520, 98);
            double ridge = smooth(1 - Math.abs(n - 0.5) / 0.035) * (0.65 + 0.35 * noise(x / 150, z / 150, 99 + set));
            most = Math.max(most, ridge * 6);
        }
        return most;
    }
    private static double domes(double x, double z) {
        return smooth((noise(x / 34, z / 34, 91) - 0.55) / 0.15) * 8;
    }
    private static double crags(double x, double z) {
        double n = noise(x / 40, z / 40, 101) * 0.6 + noise(x / 11, z / 11, 102) * 0.4;
        return Math.floor(Math.max(0, n - 0.33) * 60 / 2) * 2;
    }

    private static double bump(double value, double center, double halfWidth) { return MoonLandforms.bump(value, center, halfWidth); }
    private static double smooth(double t) { return MoonLandforms.smooth(t); }
    private static double noise(double x, double z, int seed) { return MoonLandforms.noise(x, 0, z, seed); }
    private static double hash(int x, int y, int z, int seed) { return MoonLandforms.hash(x, y, z, seed); }
    private MoonGeography() {}
}
