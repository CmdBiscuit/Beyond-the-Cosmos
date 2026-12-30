package com.beyondthecosmos.world;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.world.IcyMoonLandforms.Moon;
import com.beyondthecosmos.world.IcyMoonLandforms.Region;
import net.minecraft.world.phys.Vec3;

/** The ground of Saturn's icy moons, column by column. */
public final class IcyMoonGeography {
    public record Column(double height, Region region) {}

    private record Cache(Moon moon, long x, long z, Column column) {}
    private static final ThreadLocal<Cache> LAST = new ThreadLocal<>();

    public static CelestialBody body(Moon moon) {
        return moon == IcyMoonLandforms.RHEA ? CelestialBodies.RHEA : moon == IcyMoonLandforms.DIONE ? CelestialBodies.DIONE : CelestialBodies.IAPETUS;
    }
    public static Moon moon(CelestialBody body) {
        return body == CelestialBodies.RHEA ? IcyMoonLandforms.RHEA : body == CelestialBodies.DIONE ? IcyMoonLandforms.DIONE
                : body == CelestialBodies.IAPETUS ? IcyMoonLandforms.IAPETUS : null;
    }

    public static Column at(Moon moon, double blockX, double blockZ) {
        long x = (long) Math.floor(blockX), z = (long) Math.floor(blockZ);
        Cache last = LAST.get();
        if (last != null && last.moon == moon && last.x == x && last.z == z) return last.column;
        Column column = compute(moon, x + 0.5, z + 0.5);
        LAST.set(new Cache(moon, x, z, column));
        return column;
    }

    private static Column compute(Moon moon, double blockX, double blockZ) {
        Vec3 direction = body(moon).bodyDirectionAt(blockX, blockZ);
        var field = IcyMoonLandforms.at(moon, direction.x, direction.y, direction.z);
        double height = field.height();
        Region region = field.region();
        height += craters(moon, blockX, blockZ, field.craters());
        if (field.crags() > 0.05) height += Math.floor(field.crags() * crags(moon, blockX, blockZ));
        double relief = region == Region.RIDGE ? 4 : region == Region.FRESH_ICE ? 2 : 2.5;
        height += (noise(moon, blockX / 56, blockZ / 56, 3) - 0.5) * relief * 2 + (noise(moon, blockX / 14, blockZ / 14, 5) - 0.5) * 2;
        return new Column(Math.clamp(height, -48, 300), region);
    }

    private static double craters(Moon moon, double x, double z, double density) {
        double change = 0;
        for (int size = 0; size < 2; size++) {
            double cell = size == 0 ? 120 : 44, chance = (size == 0 ? 0.4 : 0.5) * density;
            int seed = 911 + size * 17, gx = (int) Math.floor(x / cell), gz = (int) Math.floor(z / cell);
            for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
                if (hash(moon, cx, cz, 1, seed) > chance) continue;
                double s = hash(moon, cx, cz, 2, seed), radius = size == 0 ? 10 + s * s * 20 : 3 + s * 9;
                double centerX = (cx + 0.15 + 0.7 * hash(moon, cx, cz, 3, seed)) * cell, centerZ = (cz + 0.15 + 0.7 * hash(moon, cx, cz, 4, seed)) * cell;
                double d = Math.hypot(x - centerX, z - centerZ) / radius;
                if (d >= 1.8) continue;
                double fresh = hash(moon, cx, cz, 5, seed), depth = radius * 0.4 * (0.4 + 0.6 * fresh), rim = radius * 0.09 * (0.4 + 0.6 * fresh);
                if (d < 1) change -= depth * (1 - d * d);
                change += rim * (bump(d, 1.0, 0.3) + (d > 1 ? 0.5 * smooth((1.8 - d) / 0.8) : 0));
            }
        }
        return Math.floor(change);
    }

    private static double crags(Moon moon, double x, double z) {
        double n = noise(moon, x / 46, z / 46, 101) * 0.65 + noise(moon, x / 15, z / 15, 102) * 0.35;
        return Math.floor(Math.max(0, n - 0.35) * 40 / 3) * 3;
    }

    private static double bump(double value, double center, double halfWidth) {
        double t = Math.abs(value - center) / halfWidth;
        return t >= 1 ? 0 : (1 - t * t) * (1 - t * t);
    }
    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private static double noise(Moon moon, double x, double z, int seed) { return IcyMoonLandforms.noise(x, 0, z, moon.seed * 31 + seed); }
    private static double hash(Moon moon, int x, int y, int z, int seed) { return IcyMoonLandforms.hash(x, y, z, moon.seed * 31 + seed); }
    private IcyMoonGeography() {}
}
