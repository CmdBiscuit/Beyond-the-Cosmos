package com.beyondthecosmos.world;

import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.world.phys.Vec3;

/** Mars's landforms, shared by its terrain and its regions. */
public final class MarsGeography {
    public enum Region { PLAINS, HIGHLANDS, VOLCANIC, CANYON, POLAR }

    public record Column(double height, Region region) {}

    private static final double BLOCKS_PER_DEGREE = 2 * CelestialBodies.MARS_GROUND_HALF_SIZE * CelestialBodies.MARS_GROUND_SCALE / 90;
    private static final double VALLES_DEPTH = 120;

    private record Cache(long x, long z, Column column) {}
    private static final ThreadLocal<Cache> LAST = new ThreadLocal<>();

    public static Column at(double blockX, double blockZ) {
        long x = (long) Math.floor(blockX), z = (long) Math.floor(blockZ);
        Cache last = LAST.get();
        if (last != null && last.x == x && last.z == z) return last.column;
        Column column = compute(x + 0.5, z + 0.5, true);
        LAST.set(new Cache(x, z, column));
        return column;
    }

    public static double landform(double blockX, double blockZ) { return compute(blockX, blockZ, false).height(); }

    private static Column compute(double blockX, double blockZ, boolean small) {
        Vec3 dir = CelestialBodies.MARS.terrainDirectionAt(blockX, blockZ);
        double x = dir.x, y = dir.y, z = dir.z;
        double lat = Math.toDegrees(Math.asin(Math.clamp(y, -1, 1))), lon = wrap(Math.toDegrees(Math.atan2(z, x)) + 35);
        double broad = noise(x * 5, y * 5, z * 5, 8), medium = noise(x * 22, y * 22, z * 22, 21), fine = noise(x * 95, y * 95, z * 95, 13);
        double steps = Math.floor((broad * .60 + medium * .30 + fine * .10) * 15) / 15;

        double base = 70 + lerp(18, -6, smooth((lat + 10) / 35)) + (steps - 0.5) * 24;
        double height = base;
        Region region = lat < -5 || broad > 0.62 ? Region.HIGHLANDS : Region.PLAINS;

        double hellas = distance(lon, lat, 70, -43), hr = hellas + (medium - .5) * 3;
        if (hr < 16) { height -= 30 * smooth((16 - hr) / 4); region = Region.PLAINS; }
        else if (hr < 20) height += 6 * bump(hr, 17.5, 2.5);

        double olympus = distance(lon, lat, -134, 19), ring = olympus + (medium - .5) * 1.1;
        boolean landmark = false;
        if (ring < 21) {
            landmark = true; region = Region.VOLCANIC;
            if (ring < 19.3) height = base + 45 + 185 * Math.floor(Math.clamp((19.3 - ring) / 19.3, 0, 1) * 9) / 9;
            else height = base + 8 * (21 - ring) / 1.7;
            double caldera = Math.min(distance(lon, lat, -134.5, 19.7), distance(lon, lat, -132.8, 18.5));
            if (caldera < 2.5) height -= 70;
            else if (caldera < 3.4) height -= 35;
            else if (caldera < 3.6) height += 6;
        }
        for (int i = 0; i < 3; i++) {
            double d = distance(lon, lat, -113 + i * 6, 10 - i * 11);
            if (d < 7.6) {
                landmark = true; region = Region.VOLCANIC;
                height = Math.max(height, base + 15 + 110 * Math.floor((1 - d / 7.6) * 6) / 6);
                if (d < 1.5) height -= 30;
            }
        }
        double along = wrap(lon + 70), valleyLat = -11 + 2 * Math.sin(along * .095) + .06 * along;
        double canyon = Math.abs(lat - valleyLat);
        if (along > -31 && along < 37) {
            double width = 3.1 + 1.5 * Math.cos(along * .09) + medium * 1.3;
            double taper = smooth((along + 31) / 9) * smooth((37 - along) / 12);
            double inside = Math.max(.01, width * taper) * 1.6 - canyon;
            for (int k = 0; k < 4; k++) {
                double dx = along - (-23 + k * 13);
                if (dx > -7 && dx < 9) {
                    double branchLat = valleyLat + (k % 2 == 0 ? 1 : -1) * (dx + 7) * .58;
                    inside = Math.max(inside, (1.1 * taper + 0.02) * 1.5 - Math.abs(lat - branchLat));
                }
            }
            double blocks = inside * BLOCKS_PER_DEGREE + (medium - .5) * 40 + (valueNoise(blockX / 40, blockZ / 40, 17) - .5) * 36;
            if (blocks > 0) {
                region = Region.CANYON;
                double depth = Math.min(VALLES_DEPTH, Math.floor(blocks / 26 + 1) * 20);
                if (blocks > 220 && valueNoise(blockX / 56, blockZ / 56, 23) > .74) depth = Math.min(depth, VALLES_DEPTH - 44);
                height = Math.min(height, base - depth);
            } else if (blocks > -60) height += 5 * bump(blocks, -20, 40);
            if (canyon < 12) landmark = true;
        }
        if (!landmark) for (int i = 0; i < 74; i++) {
            double cl = hash(i, 0, 0, 144) * 360 - 180, ct = hash(i, 1, 0, 144) * 135 - 72;
            if (lat > 35 && i % 3 != 0) continue;
            double radius = 1.1 + hash(i, 2, 0, 144) * 4.1;
            double d = distance(lon, lat, cl, ct) / radius;
            if (d < 0.84) height -= (8 + radius * 4) * (1 - Math.pow(d / 0.84, 2));
            else if (d < 1.16) height += 5 * bump(d, 1.0, 0.16);
            if (d < 0.19 && radius > 3) height += 10;
        }
        double boundary = 70 + (medium - .5) * 7 + Math.sin(lon * Math.PI / 42) * 2;
        double polar = lat > 0 ? lat - boundary : -lat - 79 - (medium - .5) * 5;
        if (polar > 0) {
            region = Region.POLAR;
            double radial = 90 - Math.abs(lat), theta = Math.atan2(z, x);
            double layer = Math.floor((noise(x * 60, y * 60, z * 60, 49) * .6 + fine * .4) * 5);
            height = base + 8 + Math.floor(Math.min(polar, 8) * 1.5) * 2 + layer * 2;
            double trough = Math.sin(theta * 5 + radial * .66 + medium * .8);
            if (trough > .92 && radial > 7) height -= 10;
            else if (trough > .75 && radial > 4) height -= 4;
        }

        if (small) {
            if (region == Region.PLAINS || region == Region.HIGHLANDS) height += smallCraters(blockX, blockZ);
            double relief = region == Region.HIGHLANDS ? 8 : region == Region.POLAR ? 2 : region == Region.CANYON ? 3 : 4;
            height += (valueNoise(blockX / 64, blockZ / 64, 3) - 0.5) * relief * 2 + (valueNoise(blockX / 16, blockZ / 16, 5) - 0.5) * 3;
        }
        return new Column(Math.clamp(height, -40, 312), region);
    }

    private static double smallCraters(double x, double z) {
        double change = 0;
        int gx = (int) Math.floor(x / 256), gz = (int) Math.floor(z / 256);
        for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
            if (hash(cx, cz, 7, 331) > 0.45) continue;
            double centerX = cx * 256 + 64 + hash(cx, cz, 1, 331) * 128, centerZ = cz * 256 + 64 + hash(cx, cz, 2, 331) * 128;
            double radius = 18 + hash(cx, cz, 3, 331) * 34;
            double d = Math.hypot(x - centerX, z - centerZ) / radius;
            if (d < 1) change -= (1 - d * d) * (6 + radius * 0.18);
            else if (d < 1.3) change += 4 * bump(d, 1.08, 0.22);
        }
        return change;
    }

    private static double bump(double value, double center, double halfWidth) {
        double t = Math.max(0, 1 - Math.abs(value - center) / halfWidth);
        return t * t;
    }
    private static double valueNoise(double x, double z, int seed) { return noise(x, 0, z, seed); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private static double wrap(double a) { a %= 360; if (a > 180) a -= 360; if (a < -180) a += 360; return a; }
    private static double distance(double lon, double lat, double cx, double cy) {
        double dx = wrap(lon - cx) * Math.cos(Math.toRadians(cy)), dy = lat - cy;
        return Math.sqrt(dx * dx + dy * dy);
    }
    private static double hash(int x, int y, int z, int seed) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffffffffL) / 4294967295.0;
    }
    private static double noise(double x, double y, double z, int seed) {
        int a = (int) Math.floor(x), b = (int) Math.floor(y), c = (int) Math.floor(z);
        double u = smooth(x - a), v = smooth(y - b), w = smooth(z - c);
        return lerp(lerp(lerp(hash(a, b, c, seed), hash(a + 1, b, c, seed), u), lerp(hash(a, b + 1, c, seed), hash(a + 1, b + 1, c, seed), u), v),
                lerp(lerp(hash(a, b, c + 1, seed), hash(a + 1, b, c + 1, seed), u), lerp(hash(a, b + 1, c + 1, seed), hash(a + 1, b + 1, c + 1, seed), u), v), w);
    }
    private MarsGeography() {}
}
