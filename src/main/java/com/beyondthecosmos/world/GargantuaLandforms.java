package com.beyondthecosmos.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** The ground of Gargantua's three planets. */
public final class GargantuaLandforms {
    public static final int SEA_LEVEL = 63;
    public static final int LAKE_LEVEL = 24;
    public static final int CLOUD_BOTTOM = 240, CLOUD_TOP = 480;
    public static final int PANURGE_HIGHEST = 190;

    public enum Planet {
        PANTAGRUEL("pantagruel", 6371, 7101L), PANURGE("panurge", 5415, 7102L), THELEME("theleme", 6052, 7103L);
        public final String id;
        public final double ground;
        final long seed;
        Planet(String id, double km, long seed) {
            this.id = id;
            this.seed = seed;
            this.ground = km / 6371 * 960 * 25.6;
        }
        public static Planet of(String id) {
            for (Planet planet : values()) if (planet.id.equals(id)) return planet;
            throw new IllegalArgumentException("No planet of Gargantua's named " + id);
        }
        public int waterLevel() { return this == PANTAGRUEL ? SEA_LEVEL : this == THELEME ? LAKE_LEVEL : Integer.MIN_VALUE; }
    }

    public enum Region {
        SILT_FLATS, SANDBARS, SHOALS,
        ICE_SHEET, GLACIER, CREVASSES, RIDGES,
        DESERT, RUST_FLATS, MESAS, CANYONS, FROZEN_LAKE;
        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Field(double height, Region region, double base, double sand, double bars, double rock, double valley,
                        double strain, double line, double mesa, double canyon, double lake) {}

    public record Column(double height, Region region, float[] clouds) {}
    public static final float[] NO_CLOUDS = new float[0];

    public static Field at(Planet planet, double x, double y, double z) { return at(planet, x, y, z, null, null); }
    public static Field at(Planet planet, double x, double y, double z, double[] east, double[] south) {
        return switch (planet) {
            case PANTAGRUEL -> pantagruel(x, y, z, east, south);
            case PANURGE -> panurge(x, y, z, east, south);
            case THELEME -> theleme(x, y, z, east, south);
        };
    }
    static double perBlock(Planet planet, Scalar f, double here, double x, double y, double z, double[] east, double[] south) {
        if (east == null) return slope(f, x, y, z, here) / planet.ground;
        double a = f.at(east[0], east[1], east[2]) - here, b = f.at(south[0], south[1], south[2]) - here;
        double blocks = Math.sqrt(a * a + b * b);
        if (!(blocks < 1.0E-2)) return slope(f, x, y, z, here) / planet.ground;
        return Math.max(blocks, 1.0E-15);
    }
    public static double surface(Planet planet, double x, double y, double z) {
        double height = at(planet, x, y, z).height();
        return planet == Planet.PANURGE ? height : Math.max(height, planet.waterLevel());
    }

    private static final double[][] SHOAL_LIST = shoalList();
    private static double[][] shoalList() {
        var random = new Random(7111L);
        List<double[]> list = new ArrayList<>();
        while (list.size() < 28) {
            double lat = Math.toDegrees(Math.asin(random.nextDouble() * 2 - 1)), lon = random.nextDouble() * 360 - 180;
            double radius = list.isEmpty() ? 2.4 : 1.0 + 1.3 * Math.pow(random.nextDouble(), 1.5);
            double[] d = direction(lat, lon);
            boolean clear = true;
            for (double[] other : list) if (d[0] * other[0] + d[1] * other[1] + d[2] * other[2] > Math.cos(Math.toRadians(6 + 1.7 * (radius + other[3])))) clear = false;
            if (!clear) continue;
            int reefs = 3 + random.nextInt(3);
            double[] shoal = new double[6 + 4 * reefs];
            shoal[0] = d[0]; shoal[1] = d[1]; shoal[2] = d[2]; shoal[3] = radius; shoal[4] = Math.cos(Math.toRadians(radius * 1.8)); shoal[5] = reefs;
            for (int k = 0; k < reefs; k++) {
                double out = k == 0 ? 0 : radius * 0.55 * Math.sqrt(random.nextDouble()), bearing = random.nextDouble() * 2 * Math.PI;
                double[] reef = direction(lat + out * Math.sin(bearing), lon + out * Math.cos(bearing) / Math.cos(Math.toRadians(lat)));
                shoal[6 + 4 * k] = reef[0]; shoal[7 + 4 * k] = reef[1]; shoal[8 + 4 * k] = reef[2];
                shoal[9 + 4 * k] = radius * (k == 0 ? 0.6 : 0.38 + 0.25 * random.nextDouble());
            }
            list.add(shoal);
        }
        return list.toArray(new double[0][]);
    }
    public static double[] shoal(int k) {
        double[] s = SHOAL_LIST[k];
        return new double[] {Math.toDegrees(Math.asin(Math.clamp(s[1], -1, 1))), Math.toDegrees(Math.atan2(-s[2], s[0])), s[3]};
    }
    public static int shoals() { return SHOAL_LIST.length; }
    public static double shoalApron(double x, double y, double z) { return shoalAt(x, y, z)[1]; }
    private static double[] shoalAt(double x, double y, double z) {
        double rock = 0, apron = 0, ragged = Double.NaN;
        for (double[] s : SHOAL_LIST) {
            double dot = x * s[0] + y * s[1] + z * s[2];
            if (dot < s[4]) continue;
            if (Double.isNaN(ragged)) ragged = 1 + (fbm(x * 36, y * 36, z * 36, 7112L, 3) - 0.5) * 0.8;
            double arc = Math.toDegrees(Math.acos(Math.min(1, dot)));
            apron = Math.max(apron, smooth(1.75, 1.0, arc / s[3] * ragged));
            for (int k = 0; k < (int) s[5]; k++) {
                int o = 6 + 4 * k;
                double a = Math.toDegrees(Math.acos(Math.min(1, x * s[o] + y * s[o + 1] + z * s[o + 2])));
                rock = Math.max(rock, smooth(1.0, 0.3, a / s[o + 3] * ragged));
            }
        }
        return new double[] {rock, apron};
    }
    private static double currents(double x, double y, double z) {
        long s = Planet.PANTAGRUEL.seed;
        double w = (fbm(x * 6 + 3, y * 6, z * 6, s + 5, 3) - 0.5) * 0.35;
        return fbm(x * 2.8 + w, y * 2.8 - w, z * 2.8 + w, s + 2, 4);
    }

    private static Field pantagruel(double x, double y, double z, double[] east, double[] south) {
        long s = Planet.PANTAGRUEL.seed;
        double roll = fbm(x * 5, y * 5, z * 5, s, 4);
        double floor = 60.55 + 1.1 * Math.clamp((roll - 0.5) * 1.8 + 0.5, 0, 1);
        double fields = smooth(0.38, 0.50, fbm(x * 1.7 + 5, y * 1.7, z * 1.7, s + 3, 3));
        double bars = 0, line = 1.0E9;
        if (fields > 0) {
            double n = currents(x, y, z), contour = Math.rint(n * 5) / 5;
            line = (n - contour) / perBlock(Planet.PANTAGRUEL, GargantuaLandforms::currents, n, x, y, z, east, south);
            double half = 60 + 340 * smooth(0.3, 0.75, fbm(x * 9 + 2, y * 9, z * 9, s + 8, 3));
            double broken = smooth(0.36, 0.52, fbm(x * 7, y * 7 + 4, z * 7, s + 9, 3));
            bars = fields * broken * smooth(half, half * 0.4, Math.abs(line));
        }
        double tracts = smooth(0.52, 0.62, fbm(x * 3.2 + 11, y * 3.2, z * 3.2, s + 1, 4));
        double[] shoal = shoalAt(x, y, z);
        double rock = shoal[0], sand = Math.max(Math.max(bars, tracts), shoal[1]);
        double height = floor;
        if (rock > 0) height = Math.max(height, 58 + rock * (9 + 3 * fbm(x * 30, y * 30, z * 30, s + 4, 3)));
        Region region = rock > 0.4 ? Region.SHOALS : sand > 0.5 ? Region.SANDBARS : Region.SILT_FLATS;
        return new Field(height, region, floor, sand, bars, rock, 0, 0, line, 0, 0, 0);
    }

    private static final double[][] RIFTS = riftList();
    private static double[][] riftList() {
        var random = new Random(7120L);
        double[][] list = new double[13][];
        for (int k = 0; k < list.length; k++) {
            double[] axis = direction(Math.toDegrees(Math.asin(random.nextDouble() * 2 - 1)), random.nextDouble() * 360 - 180);
            double[] ref = normalize(cross(Math.abs(axis[1]) < 0.9 ? new double[] {0, 1, 0} : new double[] {1, 0, 0}, axis));
            double[] side = cross(axis, ref);
            list[k] = new double[] {axis[0], axis[1], axis[2], ref[0], ref[1], ref[2], side[0], side[1], side[2],
                    random.nextDouble() * 360, 16 + random.nextDouble() * 34};
        }
        return list;
    }
    static double[] rift(double x, double y, double z) {
        double best = 1.0E9, off = 1.0E9, whole = 1;
        for (int k = 0; k < RIFTS.length; k++) {
            double[] r = RIFTS[k];
            double dot = x * r[0] + y * r[1] + z * r[2];
            if (Math.abs(dot) > 0.04) continue;
            double round = Math.toDegrees(Math.atan2(x * r[6] + y * r[7] + z * r[8], x * r[3] + y * r[4] + z * r[5])) - r[9];
            round -= 360 * Math.floor(round / 360);
            if (round > r[10]) continue;
            double ends = Math.max(Math.min(1, Math.min(round, r[10] - round) / 4), 1.0E-3);
            double wobble = (fbm(round * 0.30, k * 7.1, 2.3, 7121L, 3) - 0.5) * 1.6;
            double from = Math.toRadians(Math.abs(Math.toDegrees(Math.asin(dot)) - wobble));
            if (from / ends < best) { best = from / ends; off = from; whole = ends; }
        }
        return new double[] {off, whole};
    }
    static double riftOff(double x, double y, double z) { return rift(x, y, z)[0]; }

    private static Field panurge(double x, double y, double z, double[] east, double[] south) {
        long s = Planet.PANURGE.seed;
        double sheet = 92 + 30 * (fbm(x * 2.0, y * 2.0, z * 2.0, s, 3) - 0.5) + 8 * (fbm(x * 7, y * 7, z * 7, s + 1, 3) - 0.5);
        double w = (fbm(x * 2.6 + 7, y * 2.6, z * 2.6, s + 2, 3) - 0.5) * 0.45;
        double crest = 1 - Math.abs(2 * fbm(x * 3.6 + w, y * 3.6 - w, z * 3.6 + w, s + 3, 4) - 1);
        double ranges = smooth(0.40, 0.54, fbm(x * 1.7, y * 1.7, z * 1.7 + 3, s + 4, 3));
        double rock = smooth(0.84, 0.95, crest) * ranges;
        double peaks = rock * (30 + 40 * fbm(x * 11, y * 11, z * 11, s + 5, 3));
        double trough = 1 - Math.abs(2 * fbm(x * 3.0 - w, y * 3.0 + w, z * 3.0, s + 6, 4) - 1);
        double valley = smooth(0.88, 0.975, trough) * (1 - smooth(0.05, 0.3, rock));
        double flanks = smooth(0.77, 0.85, trough) * smooth(0.975, 0.92, trough);
        double patches = smooth(0.66, 0.74, fbm(x * 5.5, y * 5.5, z * 5.5, s + 7, 3)) * 0.9;
        double strain = Math.max(flanks, patches) * (1 - smooth(0.15, 0.45, rock));
        double height = Math.min(PANURGE_HIGHEST - 12, sheet + peaks - 26 * valley);
        Region region = rock > 0.3 ? Region.RIDGES : valley > 0.5 ? Region.GLACIER : strain > 0.5 ? Region.CREVASSES : Region.ICE_SHEET;
        double[] rift = rift(x, y, z);
        double line = rift[0] / rift[1] < 0.006
                ? rift[0] / perBlock(Planet.PANURGE, GargantuaLandforms::riftOff, rift[0], x, y, z, east, south) / rift[1] : 1.0E9;
        return new Field(height, region, sheet, 0, 0, rock, valley, strain, line, 0, 0, 0);
    }

    private static final double[][] LAKE_LIST = lakeList();
    private static double[][] lakeList() {
        var random = new Random(7131L);
        List<double[]> list = new ArrayList<>();
        while (list.size() < 11) {
            double lat = Math.toDegrees(Math.asin((random.nextDouble() * 2 - 1) * 0.85)), lon = random.nextDouble() * 360 - 180;
            double radius = 2.2 + 2.4 * random.nextDouble();
            double[] d = direction(lat, lon);
            boolean clear = true;
            for (double[] other : list) if (d[0] * other[0] + d[1] * other[1] + d[2] * other[2] > Math.cos(Math.toRadians(8 + radius + other[3]))) clear = false;
            if (clear) list.add(new double[] {d[0], d[1], d[2], radius, Math.cos(Math.toRadians(radius * 1.4))});
        }
        return list.toArray(new double[0][]);
    }
    public static double[] lake(int k) {
        double[] l = LAKE_LIST[k];
        return new double[] {Math.toDegrees(Math.asin(Math.clamp(l[1], -1, 1))), Math.toDegrees(Math.atan2(-l[2], l[0])), l[3]};
    }
    public static int lakes() { return LAKE_LIST.length; }
    private static double basinAt(double x, double y, double z) {
        double best = 0;
        for (double[] l : LAKE_LIST) {
            double dot = x * l[0] + y * l[1] + z * l[2];
            if (dot < l[4]) continue;
            double arc = Math.toDegrees(Math.acos(Math.min(1, dot)));
            double ragged = 1 + (fbm(x * 16, y * 16, z * 16, 7132L, 3) - 0.5) * 0.45;
            best = Math.max(best, smooth(1.0, 0.0, arc / l[3] * ragged));
        }
        return best;
    }
    private static final double TABLE = 0.59, BUTTE = 0.72;
    private static double tableland(double x, double y, double z) {
        long s = Planet.THELEME.seed;
        return fbm(x * 21, y * 21, z * 21, s + 5, 4) + (fbm(x * 70, y * 70, z * 70, s + 4, 2) - 0.5) * 0.05;
    }
    private static double buttes(double x, double y, double z) {
        long s = Planet.THELEME.seed;
        return fbm(x * 85, y * 85, z * 85, s + 12, 3) + (fbm(x * 240, y * 240, z * 240, s + 14, 2) - 0.5) * 0.04;
    }
    private static double canyonLine(double x, double y, double z) {
        long s = Planet.THELEME.seed;
        double warp = (fbm(x * 9 + 3, y * 9, z * 9, s + 7, 3) - 0.5) * 0.45;
        return fbm(x * 4.5 + warp, y * 4.5 - warp, z * 4.5 + warp, s + 8, 4);
    }
    private static double sideLine(double x, double y, double z) {
        long s = Planet.THELEME.seed;
        double warp = (fbm(x * 20 + 3, y * 20, z * 20, s + 15, 2) - 0.5) * 0.3;
        return fbm(x * 11 - warp, y * 11 + warp, z * 11, s + 10, 3);
    }

    private static Field theleme(double x, double y, double z, double[] east, double[] south) {
        long s = Planet.THELEME.seed;
        Planet planet = Planet.THELEME;
        double plain = 70 + 10 * (fbm(x * 3, y * 3, z * 3, s, 4) - 0.5) + 4 * (fbm(x * 12, y * 12, z * 12, s + 1, 3) - 0.5);
        double sand = fbm(x * 4 + 3, y * 4, z * 4, s + 2, 4);
        double country = smooth(0.47, 0.58, fbm(x * 2.6, y * 2.6, z * 2.6 + 9, s + 3, 3));
        double mesa = 0;
        if (country > 0) {
            double high = 38 + 32 * fbm(x * 7, y * 7, z * 7, s + 6, 2);
            double t = tableland(x, y, z);
            if (t > TABLE - 0.08) mesa = high * mesa((t - TABLE) / perBlock(planet, GargantuaLandforms::tableland, t, x, y, z, east, south), high);
            double b = buttes(x, y, z);
            if (b > BUTTE - 0.05) mesa = Math.max(mesa, 0.7 * high * mesa((b - BUTTE) / perBlock(planet, GargantuaLandforms::buttes, b, x, y, z, east, south), 0.7 * high));
            mesa *= country;
        }
        double canyonLand = smooth(0.36, 0.47, fbm(x * 1.8 + 4, y * 1.8, z * 1.8, s + 9, 3));
        double canyon = 0, line = 1.0E9;
        if (canyonLand > 0) {
            double depth = canyonLand * (30 + 20 * fbm(x * 10, y * 10, z * 10, s + 11, 2));
            double n = canyonLine(x, y, z), off = Math.abs(n - 0.5);
            if (off < 0.06) {
                double from = off / perBlock(planet, GargantuaLandforms::canyonLine, n, x, y, z, east, south);
                double floor = 8 + 16 * fbm(x * 30, y * 30, z * 30, s + 13, 2);
                canyon = depth * smooth(floor + 0.9 * depth, floor, from);
                if (canyonLand > 0.3) line = from;
            }
            if (off < 0.15) {
                double m = sideLine(x, y, z);
                if (Math.abs(m - 0.5) < 0.05) {
                    double from = Math.abs(m - 0.5) / perBlock(planet, GargantuaLandforms::sideLine, m, x, y, z, east, south);
                    double side = 0.6 * depth * smooth(0.15, 0.08, off);
                    canyon = Math.max(canyon, side * smooth(5 + 0.9 * side, 5, from));
                }
            }
        }
        double lake = basinAt(x, y, z);
        double height = basin(cut(plain + mesa, canyon), lake);
        Region region = height < LAKE_LEVEL + 3 ? Region.FROZEN_LAKE : canyon > 10 ? Region.CANYONS : mesa > 8 ? Region.MESAS
                : sand > 0.5 ? Region.DESERT : Region.RUST_FLATS;
        return new Field(height, region, plain, sand, 0, 0, 0, 0, line, mesa, canyon, lake);
    }
    private static double mesa(double from, double high) {
        return 0.88 * smooth(-3, 0.38 * high, from) + 0.12 * smooth(-40, -3, from);
    }
    private static double cut(double ground, double depth) { return depth <= 0 ? ground : Math.max(LAKE_LEVEL + 3, ground - depth); }
    private static double basin(double ground, double lake) { return lake <= 0 ? ground : ground + (LAKE_LEVEL - 6 - ground) * smooth(0, 0.55, lake); }

    public static Column column(Planet planet, double[] d, double[] east, double[] south, double bx, double bz) {
        Field field = at(planet, d[0], d[1], d[2], east, south);
        return switch (planet) {
            case PANTAGRUEL -> new Column(pantagruelColumn(field, d, bx, bz), field.region(), NO_CLOUDS);
            case PANURGE -> new Column(panurgeColumn(field, bx, bz), field.region(), clouds((long) Math.floor(bx), (long) Math.floor(bz)));
            case THELEME -> thelemeColumn(field, bx, bz);
        };
    }

    private static double pantagruelColumn(Field f, double[] d, double bx, double bz) {
        long s = Planet.PANTAGRUEL.seed * 31;
        double height = Math.clamp(f.base() + (noise(bx / 23, 0, bz / 23, s) - 0.5) * 0.7, 60.05, 61.95);
        if (f.bars() > 0.5) height = Math.max(height, 60.4 + bar(d, f.line()) * smooth(0.5, 0.8, f.bars()));
        if (f.rock() > 0.03) height = Math.max(height, reef(bx, bz, f.rock()));
        return height;
    }
    static double bar(double[] d, double line) {
        double k = Planet.PANTAGRUEL.ground, wx = d[0] * k, wy = d[1] * k, wz = d[2] * k;
        double phase = line / 44 + 1.1 * (noise(wx / 240, wy / 240, wz / 240, 7114L) - 0.5) + 0.35 * (noise(wx / 70, wy / 70, wz / 70, 7117L) - 0.5);
        double t = 1 - Math.abs(2 * (phase - Math.floor(phase)) - 1);
        double crest = smooth(0.5, 1.0, t);
        long ridge = (long) Math.floor(phase);
        double tall = 2.2 + 3.3 * noise(wx / 300 + ridge * 0.37, wy / 300, wz / 300, 7115L);
        double whole = smooth(0.36, 0.54, noise(wx / 380 + ridge * 0.53, wy / 380, wz / 380, 7116L));
        return crest * tall * whole;
    }
    private static double reef(double x, double z, double strength) {
        long s = Planet.PANTAGRUEL.seed * 37;
        double crag = (1 - Math.abs(2 * noise(x / 30, 0, z / 30, s) - 1)) * 0.65 + noise(x / 8, 0, z / 8, s + 1) * 0.35;
        double top = 57 + strength * 5 + strength * (crag - 0.5) * 18;
        double stack = noise(x / 44, 0, z / 44, s + 2);
        if (stack > 0.76) top += (stack - 0.76) / 0.24 * 13 * smooth(0.6, 0.9, strength);
        return Math.floor(top);
    }

    private static double panurgeColumn(Field f, double bx, double bz) {
        long s = Planet.PANURGE.seed * 31;
        double height = f.height() + (noise(bx / 52, 0, bz / 52, s) - 0.5) * 4 + (noise(bx / 13, 0, bz / 6, s + 1) - 0.5) * 1.4;
        if (f.rock() > 0.08) height += Math.floor(f.rock() * crags(bx, bz) / 3) * 3;
        if (f.strain() > 0.3) height -= crevasse(bx, bz, f.strain());
        if (f.line() < 80) height -= riftCut(f.line(), bx, bz);
        return Math.clamp(height, 20, PANURGE_HIGHEST);
    }
    private static double crags(double x, double z) {
        long s = Planet.PANURGE.seed * 41;
        double n = noise(x / 34, 0, z / 34, s) * 0.65 + noise(x / 11, 0, z / 11, s + 1) * 0.35;
        return Math.max(0, n - 0.3) * 44;
    }
    private static double crevasse(double x, double z, double strain) {
        long s = Planet.PANURGE.seed * 43;
        double cell = 200, best = Double.MAX_VALUE, second = Double.MAX_VALUE, mx = 0, mz = 0;
        int gx = (int) Math.floor(x / cell), gz = (int) Math.floor(z / cell), bx = 0, bz = 0;
        for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
            double centerX = (cx + 0.15 + 0.7 * hash(cx, cz, 1, s)) * cell, centerZ = (cz + 0.15 + 0.7 * hash(cx, cz, 2, s)) * cell;
            double d = Math.hypot(x - centerX, z - centerZ);
            if (d < best) { second = best; best = d; bx = cx; bz = cz; mx = centerX; mz = centerZ; } else if (d < second) second = d;
        }
        double edge = (second - best) / 2;
        if (edge < 5) return 0;
        double angle = hash(bx, bz, 3, s) * Math.PI, spacing = 13 + 12 * hash(bx, bz, 4, s);
        double lx = x - mx, lz = z - mz;
        double across = lx * Math.cos(angle) + lz * Math.sin(angle), along = -lx * Math.sin(angle) + lz * Math.cos(angle);
        double phase = (across + (noise(along / 34, bx * 0.71, bz * 0.37, s + 5) - 0.5) * 4) / spacing;
        long crack = (long) Math.floor(phase);
        double from = Math.abs(phase - crack - 0.5) * spacing;
        double half = 1.0 + 1.5 * hash((int) crack, bx * 31 + bz, 6, s);
        if (from > half) return 0;
        double run = noise((along + crack * 57) / 42, crack * 0.31, bx * 0.13 + bz, s + 7);
        if (run < 0.42) return 0;
        double depth = (16 + 26 * hash((int) crack, bx * 17 + bz, 8, s)) * smooth(0.3, 0.65, strain) * smooth(5, 14, edge) * smooth(0.42, 0.52, run);
        return Math.floor(depth * (1 - Math.pow(from / half, 4)));
    }
    private static double riftCut(double from, double x, double z) {
        long s = Planet.PANURGE.seed * 47;
        double chasm = from < 5.5 ? 52 * (1 - Math.pow(from / 5.5, 6)) : 0;
        double phase = (from - 5.5) / 12, p = phase - Math.floor(phase);
        double run = noise(x / 90, phase * 0.37, z / 90, s);
        double crack = from > 8 && Math.abs(p - 0.5) * 12 < 1.2 && run > 0.32 ? (32 - from * 0.32) * smooth(0.32, 0.42, run) : 0;
        return Math.floor(Math.max(chasm, crack));
    }

    private static Column thelemeColumn(Field f, double bx, double bz) {
        long s = Planet.THELEME.seed * 31;
        double ground = f.base() + (noise(bx / 60, 0, bz / 60, s) - 0.5) * 4 + (noise(bx / 17, 0, bz / 17, s + 1) - 0.5) * 1.5;
        if (f.sand() > 0.5) ground += (noise(bx / 11, 0, bz / 26, s + 2) - 0.5) * 2.2 * smooth(0.5, 0.6, f.sand());
        else ground += Math.max(0, noise(bx / 9, 0, bz / 9, s + 3) - 0.66) * 9;
        if (f.mesa() > 0.5) ground += stepped(f.mesa(), 6);
        if (f.canyon() > 0.5) ground = cut(ground, stepped(f.canyon(), 5));
        if (f.lake() > 0) {
            ground = basin(ground, f.lake());
            if (ground < LAKE_LEVEL) ground = Math.min(ground + (noise(bx / 15, 0, bz / 15, s + 4) - 0.5) * 1.6, LAKE_LEVEL - 1.2);
        }
        double height = Math.clamp(ground, LAKE_LEVEL - 9, 230);
        Region region = height < LAKE_LEVEL + 3 ? Region.FROZEN_LAKE : f.region() == Region.FROZEN_LAKE ? Region.DESERT : f.region();
        return new Column(height, region, NO_CLOUDS);
    }
    static double stepped(double rise, double step) {
        double q = rise / step, whole = Math.floor(q);
        return (whole + smooth(0.68, 1.0, q - whole)) * step;
    }

    private static final int CLOUD_CELL = 128;
    private record Puff(double x, double y, double z, double across, double up) {}
    private record Cloud(double base, Puff[] puffs) {}
    private static final Cloud[] NONE = new Cloud[0];

    public static float[] clouds(long bx, long bz) {
        int gx = (int) Math.floorDiv(bx, CLOUD_CELL), gz = (int) Math.floorDiv(bz, CLOUD_CELL);
        float[] spans = null;
        int count = 0;
        double x = bx + 0.5, z = bz + 0.5;
        for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
            for (Cloud cloud : cellClouds(cx, cz)) {
                for (Puff puff : cloud.puffs()) {
                    double dx = x - puff.x(), dz = z - puff.z(), q = (dx * dx + dz * dz) / (puff.across() * puff.across());
                    if (q >= 1) continue;
                    double half = puff.up() * Math.sqrt(1 - q);
                    double lumps = (noise(x / 4.5, puff.y() * 0.1, z / 4.5, 7140L) - 0.5) * 2.6 * Math.sqrt(1 - q);
                    double bottom = Math.max(cloud.base() + (noise(x / 23, cloud.base() * 0.01, z / 23, 7141L) - 0.5) * 1.6, puff.y() - half);
                    double top = Math.min(CLOUD_TOP, puff.y() + half + lumps);
                    if (top - bottom < 1) continue;
                    if (spans == null) spans = new float[8];
                    else if (count + 2 > spans.length) spans = Arrays.copyOf(spans, spans.length * 2);
                    spans[count++] = (float) bottom;
                    spans[count++] = (float) top;
                }
            }
        }
        return spans == null ? NO_CLOUDS : merged(spans, count);
    }
    private static float[] merged(float[] spans, int count) {
        int n = count / 2;
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Float.compare(spans[2 * a], spans[2 * b]));
        float[] out = new float[count];
        int m = 0;
        for (int i : order) {
            float bottom = spans[2 * i], top = spans[2 * i + 1];
            if (m > 0 && bottom <= out[m - 1]) out[m - 1] = Math.max(out[m - 1], top);
            else { out[m++] = bottom; out[m++] = top; }
        }
        return Arrays.copyOf(out, m);
    }
    public static boolean inCloud(float[] clouds, double y) {
        for (int i = 0; i < clouds.length; i += 2) if (y >= clouds[i] && y < clouds[i + 1]) return true;
        return false;
    }

    private static final ThreadLocal<Object[]> CLOUD_CELLS = ThreadLocal.withInitial(() -> new Object[64 * 3]);
    private static Cloud[] cellClouds(int cx, int cz) {
        Object[] kept = CLOUD_CELLS.get();
        int slot = 3 * ((cx & 7) << 3 | (cz & 7));
        if (kept[slot + 2] != null && (int) kept[slot] == cx && (int) kept[slot + 1] == cz) return (Cloud[]) kept[slot + 2];
        Cloud[] made = makeClouds(cx, cz);
        kept[slot] = cx; kept[slot + 1] = cz; kept[slot + 2] = made;
        return made;
    }
    private static Cloud[] makeClouds(int cx, int cz) {
        long s = 7142L;
        List<Cloud> list = new ArrayList<>(2);
        double firstBottom = 0, firstTop = 0;
        for (int k = 0; k < 2; k++) {
            if (hash(cx, cz, k * 31 + 1, s) > (k == 0 ? 0.62 : 0.30)) continue;
            double size = hash(cx, cz, k * 31 + 2, s), across = 14 + 44 * size * size * size;
            double mx = (cx + 0.2 + 0.6 * hash(cx, cz, k * 31 + 3, s)) * CLOUD_CELL, mz = (cz + 0.2 + 0.6 * hash(cx, cz, k * 31 + 4, s)) * CLOUD_CELL;
            double tall = 1.2 * across + 2, highest = CLOUD_TOP - tall;
            double base = CLOUD_BOTTOM + (highest - CLOUD_BOTTOM) * hash(cx, cz, k * 31 + 5, s);
            if (!list.isEmpty() && base < firstTop + 30 && base + tall > firstBottom - 30) {
                if (firstTop + 30 <= highest) base = firstTop + 30;
                else if (firstBottom - 30 - tall >= CLOUD_BOTTOM) base = firstBottom - 30 - tall;
                else continue;
            }
            firstBottom = base;
            firstTop = base + tall;
            int n = 4 + (int) (across / 7);
            Puff[] puffs = new Puff[n];
            for (int i = 0; i < n; i++) {
                double angle = 2 * Math.PI * hash(cx, cz, k * 131 + i * 7 + 11, s), out = Math.sqrt(hash(cx, cz, k * 131 + i * 7 + 12, s));
                if (i == 0) out = 0;
                double spread = across * 0.72 * out;
                double r = across * (0.32 + 0.28 * hash(cx, cz, k * 131 + i * 7 + 13, s)) * (1 - 0.4 * out);
                double up = r * (0.78 + 0.2 * hash(cx, cz, k * 131 + i * 7 + 14, s));
                double rise = up * (0.2 + 0.85 * (1 - out) * (0.5 + 0.5 * hash(cx, cz, k * 131 + i * 7 + 15, s)));
                puffs[i] = new Puff(mx + Math.cos(angle) * spread, base + rise, mz + Math.sin(angle) * spread * 0.85, r, up);
            }
            list.add(new Cloud(base, puffs));
        }
        return list.isEmpty() ? NONE : list.toArray(new Cloud[0]);
    }

    @FunctionalInterface
    interface Scalar { double at(double x, double y, double z); }
    static double slope(Scalar f, double x, double y, double z, double here) {
        double ax, ay, az;
        if (Math.abs(y) < 0.9) { ax = z; ay = 0; az = -x; } else { ax = 0; ay = -z; az = y; }
        double length = Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= length; ay /= length; az /= length;
        double bx = y * az - z * ay, by = z * ax - x * az, bz = x * ay - y * ax;
        double e = 1.0E-4;
        double d1 = f.at(x + e * ax, y + e * ay, z + e * az) - here, d2 = f.at(x + e * bx, y + e * by, z + e * bz) - here;
        return Math.max(Math.sqrt(d1 * d1 + d2 * d2) / e, 1.0E-6);
    }
    public static double[] direction(double lat, double lon) {
        double a = Math.toRadians(lat), b = Math.toRadians(lon);
        return new double[] {Math.cos(a) * Math.cos(b), Math.sin(a), -Math.cos(a) * Math.sin(b)};
    }
    public static double smooth(double from, double to, double x) {
        double t = Math.clamp((x - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
    static double[] cross(double[] a, double[] b) { return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    static double[] normalize(double[] a) {
        double length = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        return length < 1.0E-12 ? new double[] {0, 1, 0} : new double[] {a[0] / length, a[1] / length, a[2] / length};
    }
    public static double fbm(double x, double y, double z, long seed, int octaves) {
        double sum = 0, weight = 0.5, total = 0;
        for (int o = 0; o < octaves; o++) {
            sum += weight * noise(x, y, z, seed + o * 1013);
            total += weight;
            x *= 2.03; y *= 2.03; z *= 2.03;
            weight *= 0.5;
        }
        return sum / total;
    }
    public static double noise(double x, double y, double z, long seed) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double xf = x - xi, yf = y - yi, zf = z - zi;
        double u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf), w = zf * zf * (3 - 2 * zf);
        double a = lerp(u, hash(xi, yi, zi, seed), hash(xi + 1, yi, zi, seed)), b = lerp(u, hash(xi, yi + 1, zi, seed), hash(xi + 1, yi + 1, zi, seed));
        double c = lerp(u, hash(xi, yi, zi + 1, seed), hash(xi + 1, yi, zi + 1, seed)), e = lerp(u, hash(xi, yi + 1, zi + 1, seed), hash(xi + 1, yi + 1, zi + 1, seed));
        return lerp(w, lerp(v, a, b), lerp(v, c, e));
    }
    public static double hash(int x, int y, int z, long seed) {
        long h = seed * 0x9E3779B97F4A7C15L + x * 0xBF58476D1CE4E5B9L + y * 0x94D049BB133111EBL + z * 0xD6E8FEB86659FD93L;
        h ^= h >>> 31; h *= 0x9E3779B97F4A7C15L; h ^= h >>> 29;
        return (h >>> 11) / (double) (1L << 53);
    }
    static double lerp(double t, double a, double b) { return a + (b - a) * t; }

    private GargantuaLandforms() {}
}
