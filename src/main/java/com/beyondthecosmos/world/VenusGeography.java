package com.beyondthecosmos.world;

import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.world.phys.Vec3;

/** Venus's ground, column by column. */
public final class VenusGeography {
    public record Column(double height, VenusLandforms.Region region) {}

    private static final double FOLD_WAVELENGTH = 70 / VenusLandforms.BLOCKS_PER_DEGREE;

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
        Vec3 direction = CelestialBodies.VENUS.bodyDirectionAt(blockX, blockZ);
        var field = VenusLandforms.at(direction.x, direction.y, direction.z);
        double height = VenusLandforms.DATUM + field.height();
        if (field.tessera() > 0.05) height += field.tessera() * tessera(blockX, blockZ);
        if (field.fold() > 0.05) height += field.fold() * folds(field.foldPhase(), blockX, blockZ);
        if (field.flow() > 0.05) height += Math.floor(field.flow() * lobes(blockX, blockZ));
        if (field.domes() > 0.02) height += domes(blockX, blockZ, field.domes());
        double relief = switch (field.region()) {
            case MOUNTAINS -> 6;
            case HIGHLANDS -> 4;
            case LAVA_FIELDS -> 2;
            default -> 3;
        };
        height += (noise(blockX / 64, blockZ / 64, 3) - 0.5) * relief * 2 + (noise(blockX / 16, blockZ / 16, 5) - 0.5) * 2;
        return new Column(Math.clamp(height, -40, 312), field.region());
    }

    private static double tessera(double x, double z) {
        double warp = (noise(x / 90, z / 90, 61) - 0.5) * 40;
        double a = Math.sin((x * 0.8 + z * 0.6 + warp) / 13), b = Math.sin((-x * 0.35 + z * 0.94 - warp) / 9);
        return Math.floor((Math.max(a, 0) * 9 + Math.max(b, 0) * 6 - Math.max(-a, 0) * 4) / 3) * 3;
    }
    private static double folds(double phase, double x, double z) {
        double wave = Math.sin(2 * Math.PI * phase / FOLD_WAVELENGTH + (noise(x / 120, z / 120, 71) - 0.5) * 3);
        double crest = Math.pow(Math.max(0, wave), 1.5) * 26 - 6 + (noise(x / 40, z / 40, 72) - 0.5) * 8;
        return Math.floor(crest / 4) * 4;
    }
    private static double lobes(double x, double z) {
        double warpX = (noise(x / 150, z / 150, 81) - 0.5) * 120, warpZ = (noise(x / 150, z / 150, 82) - 0.5) * 120;
        double n = noise((x + warpX) / 70, (z + warpZ) / 70, 83);
        return Math.floor(Math.clamp((n - 0.42) / 0.12, 0, 3)) * 2;
    }
    private static double domes(double x, double z, double chance) {
        double change = 0;
        int gx = (int) Math.floor(x / 512), gz = (int) Math.floor(z / 512);
        for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
            if (hash(cx, cz, 1, 907) > chance * 0.7) continue;
            int count = 1 + (int) (hash(cx, cz, 2, 907) * 4);
            for (int k = 0; k < count; k++) {
                double centerX = cx * 512 + 96 + hash(cx, cz, 10 + k, 907) * 320, centerZ = cz * 512 + 96 + hash(cx, cz, 20 + k, 907) * 320;
                double radius = 80 + hash(cx, cz, 30 + k, 907) * 60;
                double d = Math.hypot(x - centerX, z - centerZ) / radius;
                if (d >= 1) continue;
                double top = 10 + hash(cx, cz, 40 + k, 907) * 8, dome = top * smooth((1 - d) / 0.14);
                if (d < 0.12) dome -= 5 * (1 - d / 0.12);
                double bearing = Math.atan2(z - centerZ, x - centerX);
                if (d > 0.22 && d < 0.9 && Math.abs(Math.sin(bearing * (5 + k))) < 0.04) dome -= 2;
                change = Math.max(change, dome);
            }
        }
        gx = (int) Math.floor(x / 256); gz = (int) Math.floor(z / 256);
        for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
            if (hash(cx, cz, 3, 911) > chance * 0.5) continue;
            double centerX = cx * 256 + 48 + hash(cx, cz, 4, 911) * 160, centerZ = cz * 256 + 48 + hash(cx, cz, 5, 911) * 160;
            double radius = 40 + hash(cx, cz, 6, 911) * 60, d = Math.hypot(x - centerX, z - centerZ) / radius;
            if (d >= 1) continue;
            double cone = (6 + hash(cx, cz, 7, 911) * 10) * Math.pow(1 - d, 1.5);
            if (d < 0.1) cone -= 3;
            change = Math.max(change, cone);
        }
        return Math.floor(change);
    }

    public static double[] domeNear(double x, double z) {
        double[] best = null;
        double nearest = Double.MAX_VALUE;
        int gx = (int) Math.floor(x / 512), gz = (int) Math.floor(z / 512);
        for (int cx = gx - 3; cx <= gx + 3; cx++) for (int cz = gz - 3; cz <= gz + 3; cz++) {
            int count = 1 + (int) (hash(cx, cz, 2, 907) * 4);
            for (int k = 0; k < count; k++) {
                double centerX = cx * 512 + 96 + hash(cx, cz, 10 + k, 907) * 320, centerZ = cz * 512 + 96 + hash(cx, cz, 20 + k, 907) * 320;
                Vec3 direction = CelestialBodies.VENUS.bodyDirectionAt(centerX, centerZ);
                double chance = VenusLandforms.at(direction.x, direction.y, direction.z).domes();
                if (chance <= 0.02 || hash(cx, cz, 1, 907) > chance * 0.7) continue;
                double distance = Math.hypot(centerX - x, centerZ - z);
                if (distance < nearest) { nearest = distance; best = new double[] {centerX, centerZ, 80 + hash(cx, cz, 30 + k, 907) * 60}; }
            }
        }
        return best;
    }

    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private static double noise(double x, double z, int seed) { return VenusLandforms.noise(x, 0, z, seed); }
    private static double hash(int x, int y, int z, int seed) { return VenusLandforms.hash(x, y, z, seed); }
    private VenusGeography() {}
}
