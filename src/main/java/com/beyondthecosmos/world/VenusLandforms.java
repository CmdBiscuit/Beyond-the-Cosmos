package com.beyondthecosmos.world;

import java.util.Arrays;
import java.util.function.IntFunction;

/** Venus's landforms on its body-space latitude and longitude. */
public final class VenusLandforms {
    public enum Region { PLAINS, HIGHLANDS, MOUNTAINS, LAVA_FIELDS, VOLCANOES, RIFTS }

    public record Field(double height, Region region, double lat, double lon, double tessera, double fold, double foldPhase,
                        double flow, double domes, double rim) {}

    public static final double DATUM = 76;
    public static final double HALF_SIZE = 912, SURFACE_SCALE = 51.2;
    public static final double BLOCKS_PER_DEGREE = 2 * HALF_SIZE * SURFACE_SCALE / 90;
    public static final double LON_OFFSET = 3;

    private static final double[][] RISES = {
            {67, 2, 25, 9, 26, 0.7, 0},
            {70, 40, 14, 6, 44, 1.0, 0},
            {42.6, 76.8, 9, 7, 40, 1.0, 0},
            {-2.8, 85.6, 14, 8, 60, 1.0, 0},
            {-11.4, 129.9, 13, 8, 46, 1.0, 0},
            {-16, 166, 20, 7, 22, 0.35, 0},
            {6, -160.3, 13, 11, 24, 0.0, 0.5},
            {25.3, -77.2, 10, 13, 34, 0.25, 0.3},
            {15, 8, 13, 9, 18, 0.0, 0.3},
            {32.8, 51.3, 7, 6, 20, 0.2, 0.4},
            {-22, 4.5, 6.5, 5.5, 30, 1.0, 0},
            {-64, 20, 34, 9, 24, 0.55, 0},
            {-6, -77, 9, 9, 18, 0.3, 0.2},
            {-37.4, -75.8, 8, 7, 18, 0.2, 0.3},
    };
    private static final Spot[] BASINS = spots(new double[][] {
            {45.8, 165.8, 15, 14},
            {-47.3, 0, 16, 10},
            {22, -35, 15, 8},
            {42.7, -19.3, 10, 9},
            {-40.4, 94.5, 13, 10},
            {21, 112.3, 13, 8},
            {-28, -120, 15, 7},
    }, 1);
    private static final Spot[] VOLCANOES = spots(join(new double[][] {
            {0.5, -165.4, 2.4, 136, 0.16, 8},
            {4.5, -159, 2.6, 92, 0.22, 6},
            {8.5, -171.7, 2.0, 52, 0.25, 4},
            {22.7, -79, 1.6, 82, 0.34, 6},
            {32.4, -77.8, 1.4, 64, 0.18, 5},
            {21.9, -0.9, 1.6, 62, 0.14, 5},
            {22, -7.6, 1.7, 44, 0.16, 4},
            {29.2, 44.6, 1.4, 52, 0.18, 4},
            {-23, 165, 1.1, 34, 0.12, 3},
    }, 30, VenusLandforms::randomVolcano), 2.2);
    private static final int NAMED_VOLCANOES = 9;
    private static final double[][] FLOW_FIELDS = {
            {-56, -6, 9, 6},
            {-47, 13, 6, 4},
            {10, -150, 7, 5},
            {50, -25, 5, 3.5},
    };
    private static final Spot[] DOME_FIELDS = spots(new double[][] {
            {30.5, 11.5, 2.2},
            {-30, 11.8, 1.6},
    }, 1);
    private static final Spot[] CORONAE = spots(join(new double[][] {
            {-35.1, 135, 9.5, 18, 58},
            {2, -5, 4.8, 22, 14},
            {-68.1, -3, 3.6, 20, 12},
            {-58, 163, 1.6, 16, 10},
            {63, 130, 1.9, 16, 10},
            {-13, -170, 1.5, 14, 9},
    }, 22, VenusLandforms::randomCorona), 1.5);
    private static final Spot[] CRATERS = spots(join(new double[][] {
            {12.5, 57.2, 1.3, 32},
            {-29.8, -155.8, 0.85, 26},
            {65.8, 7.1, 0.52, 46},
            {-23.3, -160.7, 0.52, 22},
            {-55.6, -38.4, 0.72, 24},
            {78.1, 104.5, 0.68, 24},
            {62.5, 40.3, 0.53, 22},
            {-26.4, -20, 0.32, 16},
            {-11, 37.2, 0.4, 18},
    }, 64, VenusLandforms::randomCrater), 1.8);
    private static final int NAMED_CRATERS = 9;
    private static final double[][][] RIFTS = {
            {{2, -76.5}, {14, -77.2}, {26, -77.8}, {38, -78.2}},
            {{-13.2, 150}, {-14.6, 155.8}, {-16, 161}},
            {{-15.5, 162}, {-18, 167}, {-22, 172}, {-27, 176}},
            {{14, -128}, {11, -138}, {8, -149}, {6, -156}},
            {{-12, -150}, {-20, -138}, {-27, -125}, {-33, -112}},
    };
    private static final double[] RIFT_WIDTH = {1.25, 1.1, 1.0, 0.9, 0.8}, RIFT_DEPTH = {76, 90, 80, 60, 50};

    private VenusLandforms() {}

    public static double[] direction(double lat, double lon) {
        double a = Math.toRadians(lon - LON_OFFSET), phi = Math.toRadians(lat);
        return new double[] {Math.cos(phi) * Math.cos(a), Math.sin(phi), -Math.cos(phi) * Math.sin(a)};
    }

    public static Field at(double x, double y, double z) {
        double lat = Math.toDegrees(Math.asin(clamp(y, -1, 1))), lon = wrap(Math.toDegrees(Math.atan2(-z, x)) + LON_OFFSET);
        double broad = noise(x * 4, y * 4, z * 4, 8), medium = noise(x * 18, y * 18, z * 18, 21), fine = noise(x * 80, y * 80, z * 80, 13);
        double height = (broad - 0.5) * 26 + (medium - 0.5) * 10 + (fine - 0.5) * 3;
        Region region = Region.PLAINS;
        double tessera = 0, fold = 0, foldPhase = 0, flow = 0, rim = 0;
        double domes = smooth((medium - 0.45) / 0.3) * 0.6;

        for (Spot b : BASINS) {
            double d = b.degrees(x, y, z);
            if (d < b.data[2]) height -= b.data[3] * smooth((b.data[2] - d) / (b.data[2] * 0.6));
        }
        for (double[] r : RISES) {
            double e = ellipse(lon, lat, r[0], r[1], r[2], r[3]) + (medium - 0.5) * 0.28;
            if (e >= 1.15) continue;
            height += r[4] * smooth((1.15 - e) / 0.35);
            tessera = Math.max(tessera, r[5] * smooth((1.0 - e) / 0.2));
            flow = Math.max(flow, r[6] * smooth((0.9 - e) / 0.3));
        }
        double inlier = smooth((noise(x * 9, y * 9, z * 9, 77) - 0.72) / 0.06);
        if (inlier > 0) { height += 14 * inlier; tessera = Math.max(tessera, 0.9 * inlier); }
        flow = Math.max(flow, smooth((noise(x * 6, y * 6, z * 6, 61) - 0.66) / 0.08) * (1 - tessera));
        if (tessera > 0.5) region = Region.HIGHLANDS;

        double lakshmi = ellipse(lon, lat, 68, -22, 8.5, 7) + (medium - 0.5) * 0.1;
        if (lakshmi < 1.45) {
            double bearing = Math.toDegrees(Math.atan2(lat - 68, wrap(lon + 22) * Math.cos(Math.toRadians(68))));
            double scarp = peak(angle(bearing, -140), 45);
            double margin = 0.05 - 0.035 * scarp;
            double plateau = Math.floor(64 * smooth((1 + margin - lakshmi) / margin) / 8) * 8;
            if (plateau > 0.5) { region = Region.PLAINS; tessera *= smooth((lakshmi - 0.9) / 0.1); flow *= 0.3; domes *= 0.3; }
            double belt = Math.min(1, 0.6 * peak(angle(bearing, 90), 70) + 0.5 * peak(angle(bearing, 180), 55)
                    + 0.45 * peak(angle(bearing, -85), 55)) * (1 - scarp);
            double ridge = bump(lakshmi, 1.03, 0.22) * smooth(belt / 0.3);
            height += Math.max(plateau, (64 + 56 * belt) * ridge);
            if (ridge > 0.3) { region = Region.MOUNTAINS; tessera = 0; flow = 0; fold = Math.max(fold, smooth((ridge - 0.3) / 0.3)); foldPhase = lakshmi * 7.75; }
        }
        double maxwell = ellipse(lon, lat, 65.2, 4.2, 3.6, 4.6) + (medium - 0.5) * 0.12;
        if (maxwell < 1.3) {
            double rise = smooth((1.3 - maxwell) / 1.3);
            height = Math.max(height, 64 + 150 * (0.4 * rise + 0.6 * rise * rise));
            if (maxwell < 1.05) {
                region = Region.MOUNTAINS;
                tessera = 0;
                fold = Math.max(fold, smooth((1.05 - maxwell) / 0.25));
                foldPhase = (wrap(lon - 4.2) * Math.cos(Math.toRadians(65)) + (lat - 65.2)) * 0.7071;
            }
        }

        boolean ishtar = lakshmi < 1.3 || maxwell < 1.3;
        for (int i = 0; i < VOLCANOES.length; i++) {
            if (i >= NAMED_VOLCANOES && ishtar) continue;
            double[] v = VOLCANOES[i].data;
            double d = VOLCANOES[i].degrees(x, y, z), ring = d + (medium - 0.5) * v[2] * 0.12;
            if (ring < v[2] * 2.1) flow = Math.max(flow, smooth((v[2] * 2.1 - ring) / (v[2] * 0.8)));
            if (ring >= v[2]) continue;
            double t = 1 - ring / v[2], profile = 0.55 * t + 0.45 * t * t * t;
            height += v[3] * Math.floor(profile * v[5] * 2.2) / (v[5] * 2.2);
            region = Region.VOLCANOES;
            tessera = 0;
            double caldera = d / v[4];
            if (caldera < 1) height -= v[3] * (caldera < 0.55 ? 0.16 : 0.09);
            else if (caldera < 1.2) { height += 3; rim = Math.max(rim, 1); }
        }

        for (double[] f : FLOW_FIELDS) {
            double e = ellipse(lon, lat, f[0], f[1], f[2], f[3]) + (medium - 0.5) * 0.35;
            if (e < 1) flow = Math.max(flow, smooth((1 - e) / 0.35));
        }
        for (Spot f : DOME_FIELDS) {
            double d = f.degrees(x, y, z);
            if (d < f.data[2]) domes = Math.max(domes, smooth((f.data[2] - d) / (f.data[2] * 0.4)));
        }

        for (int i = 0; i < CORONAE.length; i++) {
            double[] c = CORONAE[i].data;
            double d = CORONAE[i].degrees(x, y, z);
            if (d > c[2] * 1.5) continue;
            double r = d / c[2] + (medium - 0.5) * 0.08;
            height += c[3] * bump(r, 1.0, 0.16) - c[4] * bump(r, 0.84, 0.1) + c[3] * 0.35 * smooth((0.5 - r) / 0.5)
                    + c[3] * 0.15 * bump(r, 1.28, 0.2);
            rim = Math.max(rim, bump(r, 1.0, 0.1));
            if (i == 0 && r > 0.72 && r < 0.95) region = Region.RIFTS;
            if (r < 0.55) flow = Math.max(flow, 0.6 * smooth((0.55 - r) / 0.25));
        }

        for (int i = 0; i < RIFTS.length; i++) {
            double d = polylineDistance(lon, lat, RIFTS[i]);
            if (d > RIFT_WIDTH[i] * 1.6 + 0.2) continue;
            double halfWidth = RIFT_WIDTH[i] * (0.8 + 0.4 * medium);
            double inside = (halfWidth - d) * BLOCKS_PER_DEGREE + (noise(x * 140, y * 140, z * 140, 37) - 0.5) * 50;
            if (inside > 0) {
                region = Region.RIFTS;
                tessera = 0; flow = 0; domes = 0;
                height -= Math.min(RIFT_DEPTH[i], Math.floor(inside / 30 + 1) * 15);
                if (inside < 60) rim = 1;
            } else if (inside > -150) height += 9 * bump(inside, -50, 100);
        }

        for (int i = 0; i < CRATERS.length; i++) {
            double[] c = CRATERS[i].data;
            if (i >= NAMED_CRATERS && (region == Region.VOLCANOES || region == Region.MOUNTAINS || region == Region.RIFTS)) continue;
            double d = CRATERS[i].degrees(x, y, z);
            if (d > c[2] * 1.8) continue;
            double r = d / c[2];
            if (r < 0.86) height -= c[3] * Math.min(1, (0.86 - r) / 0.12) * (r < 0.6 ? 1 : 0.85);
            else height += 8 * bump(r, 1.0, 0.16);
            if (r < 0.16 && c[2] > 0.45) height += c[3] * 0.5;
            if (c[2] > 1) height += 5 * bump(r, 1.55, 0.2);
            rim = Math.max(rim, bump(r, 1.0, 0.12));
            if (r < 1.1) { tessera *= 0.3; fold *= 0.2; flow *= 0.3; domes = 0; }
        }

        if (flow > 0.5 && (region == Region.PLAINS || region == Region.HIGHLANDS && tessera < 0.6)) region = Region.LAVA_FIELDS;
        if (region == Region.HIGHLANDS || region == Region.MOUNTAINS || region == Region.VOLCANOES || region == Region.RIFTS) domes = 0;
        return new Field(clamp(height, -116, 236), region, lat, lon, tessera, fold, foldPhase, flow, domes, rim);
    }

    private record Spot(double x, double y, double z, double cosReach, double[] data) {
        double degrees(double px, double py, double pz) {
            double dot = px * x + py * y + pz * z;
            return dot < cosReach ? 180 : Math.toDegrees(Math.acos(Math.min(1, dot)));
        }
    }
    private static Spot[] spots(double[][] list, double reach) {
        var spots = new Spot[list.length];
        for (int i = 0; i < list.length; i++) {
            double[] d = direction(list[i][0], list[i][1]);
            spots[i] = new Spot(d[0], d[1], d[2], Math.cos(Math.toRadians(Math.min(180, list[i][2] * reach + 0.5))), list[i]);
        }
        return spots;
    }
    private static double[][] join(double[][] named, int extra, IntFunction<double[]> make) {
        var all = Arrays.copyOf(named, named.length + extra);
        for (int i = 0; i < extra; i++) all[named.length + i] = make.apply(i);
        return all;
    }
    private static double[] randomCrater(int i) {
        double lat = Math.toDegrees(Math.asin(hash(i, 1, 0, 571) * 2 - 1)), lon = hash(i, 0, 0, 571) * 360 - 180;
        double size = hash(i, 2, 0, 571), radius = 0.16 + size * size * 0.62;
        return new double[] {lat, lon, radius, 10 + radius * 26};
    }
    private static double[] randomVolcano(int i) {
        double lat = Math.toDegrees(Math.asin((hash(i, 1, 0, 857) * 2 - 1) * 0.9)), lon = hash(i, 0, 0, 857) * 360 - 180;
        double radius = 0.5 + hash(i, 2, 0, 857) * 0.9;
        return new double[] {lat, lon, radius, 16 + radius * 22, 0.05 + radius * 0.05, 3};
    }
    private static double[] randomCorona(int i) {
        double lat = Math.toDegrees(Math.asin((hash(i, 1, 0, 733) * 2 - 1) * 0.85)), lon = hash(i, 0, 0, 733) * 360 - 180;
        double radius = 0.9 + hash(i, 2, 0, 733) * 2.2;
        return new double[] {lat, lon, radius, 10 + radius * 3, 6 + radius * 2};
    }

    private static double ellipse(double lon, double lat, double clat, double clon, double ew, double ns) {
        double dx = wrap(lon - clon) * Math.cos(Math.toRadians(clamp((lat + clat) / 2, -89, 89))) / ew, dy = (lat - clat) / ns;
        return Math.sqrt(dx * dx + dy * dy);
    }
    private static double polylineDistance(double lon, double lat, double[][] line) {
        double best = Double.MAX_VALUE, cos = Math.cos(Math.toRadians(lat));
        for (int k = 0; k + 1 < line.length; k++) {
            double ax = wrap(line[k][1] - lon) * cos, ay = line[k][0] - lat, bx = wrap(line[k + 1][1] - lon) * cos, by = line[k + 1][0] - lat;
            double vx = bx - ax, vy = by - ay, t = clamp(-(ax * vx + ay * vy) / (vx * vx + vy * vy), 0, 1);
            best = Math.min(best, Math.hypot(ax + vx * t, ay + vy * t));
        }
        return best;
    }
    private static double angle(double a, double b) { return Math.abs(wrap(a - b)); }
    private static double peak(double offset, double width) { return smooth(1 - offset / width); }
    static double bump(double value, double center, double halfWidth) {
        double t = Math.max(0, 1 - Math.abs(value - center) / halfWidth);
        return t * t;
    }
    static double smooth(double t) { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
    static double wrap(double a) { a %= 360; if (a > 180) a -= 360; if (a < -180) a += 360; return a; }
    static double hash(int x, int y, int z, int seed) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffffffffL) / 4294967295.0;
    }
    static double noise(double x, double y, double z, int seed) {
        int a = (int) Math.floor(x), b = (int) Math.floor(y), c = (int) Math.floor(z);
        double u = smooth(x - a), v = smooth(y - b), w = smooth(z - c);
        return lerp(lerp(lerp(hash(a, b, c, seed), hash(a + 1, b, c, seed), u), lerp(hash(a, b + 1, c, seed), hash(a + 1, b + 1, c, seed), u), v),
                lerp(lerp(hash(a, b, c + 1, seed), hash(a + 1, b, c + 1, seed), u), lerp(hash(a, b + 1, c + 1, seed), hash(a + 1, b + 1, c + 1, seed), u), v), w);
    }
    static double lerp(double a, double b, double t) { return a + (b - a) * t; }
}
