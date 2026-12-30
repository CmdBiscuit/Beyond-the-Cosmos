package com.beyondthecosmos.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The landforms of Titan's world, on its body-space latitude and longitude. */
public final class TitanLandforms {
    public static final int SEA_LEVEL = 80;
    public static final double BLOCKS_PER_DEGREE = 220.7;

    public enum Region { SEA, LAKE, SHORE, DUNES, PLAINS, XANADU, MOUNTAINS, PEBBLES }

    public record Field(double height, Region region, double inSea, double dunes, double rugged) {}

    private record Oval(double lat, double lon, double along, double across, double bearing) {
        double r(double lat2, double lon2) {
            double north = lat2 - lat, east = wrap(lon2 - lon) * Math.cos(Math.toRadians(lat));
            double b = Math.toRadians(bearing), u = north * Math.cos(b) + east * Math.sin(b), v = -north * Math.sin(b) + east * Math.cos(b);
            return Math.sqrt((u / along) * (u / along) + (v / across) * (v / across));
        }
    }
    private static final List<Oval> SEAS = List.of(
            new Oval(71, west(302), 6.2, 4.4, 30), new Oval(62, west(318), 5.0, 3.0, 10), new Oval(55.5, west(322), 3.0, 1.8, 0),
            new Oval(67, west(310), 2.2, 1.1, 45),
            new Oval(79, west(248), 4.8, 3.6, 45), new Oval(85, west(339), 4.2, 3.2, 0));
    private static final Oval ONTARIO = new Oval(-72, west(183), 2.7, 0.95, 20);
    private static final List<double[]> LAKES = lakes();
    private static List<double[]> lakes() {
        var random = new Random(2575L);
        List<double[]> list = new ArrayList<>();
        for (int k = 0; k < 170; k++) {
            boolean north = k < 150;
            double lat = north ? 66 + 22 * Math.sqrt(random.nextDouble()) : -(70 + 15 * random.nextDouble());
            double lon = random.nextDouble() * 360 - 180, radius = 0.25 + 1.0 * Math.pow(random.nextDouble(), 2);
            list.add(new double[] {Math.min(89, lat), lon, radius});
        }
        return list;
    }
    private static final List<Oval> DUNE_SEAS = List.of(
            new Oval(-7, west(255), 9, 22, 90), new Oval(-10, west(165), 11, 26, 90), new Oval(10, west(45), 6, 16, 90),
            new Oval(-14, west(15), 7, 15, 90), new Oval(-2, west(320), 5, 12, 90), new Oval(14, west(210), 4, 10, 90));
    private static final List<Oval> XANADU = List.of(new Oval(-8, west(105), 32, 19, 90), new Oval(0, west(135), 11, 10, 45),
            new Oval(-22, west(124), 9, 6, 100), new Oval(-23, west(80), 10, 6, 70));
    private static final double[][] MOUNTAINS = {
            {-6.5, 129.0, 1.6, 34}, {-5.0, 126.0, 1.2, 28}, {-7.5, 132.5, 1.1, 24},
            {-14.7, 40.4, 0.9, 16}, {-5.0, 36.0, 0.8, 12}, {-12, 85, 1.4, 22}, {2, 110, 1.3, 20}, {-22, 118, 1.5, 24}};
    private static final double[] SOTRA = {-14.4, 39.6, 0.4, 18};
    private static final double[][] CRATERS = {{19, 87, 4.4, 12}, {7, 199, 1.0, 10}, {11, 16, 0.9, 10}, {14, 66, 0.33, 6}};
    public static final double HUYGENS_LAT = -10.6, HUYGENS_LON = west(192.3);

    public static double west(double degrees) { return -degrees; }

    public static Field at(double x, double y, double z) {
        double lat = Math.toDegrees(Math.asin(Math.clamp(y, -1, 1))), lon = Math.toDegrees(Math.atan2(-z, x));
        double rough = fbm(x * 4, y * 4, z * 4, 2601L, 4), fine = fbm(x * 15, y * 15, z * 15, 2602L, 3);
        double ragged = (fbm(x * 18, y * 18, z * 18, 2603L, 3) - 0.5) * 0.30 + (fbm(x * 60, y * 60, z * 60, 2604L, 2) - 0.5) * 0.12;
        double sea = 0, near = 0;
        boolean lake = false;
        if (lat > 45 || lat < -60) {
            for (Oval oval : SEAS) {
                double r = oval.r(lat, lon) * (1 + ragged);
                sea = Math.max(sea, smooth(1.0, 0.45, r));
                near = Math.max(near, smooth(1.25, 1.0, r));
            }
            double r = ONTARIO.r(lat, lon) * (1 + ragged);
            sea = Math.max(sea, smooth(1.0, 0.45, r));
            near = Math.max(near, smooth(1.25, 1.0, r));
            for (double[] l : LAKES) {
                if (Math.abs(lat - l[0]) > l[2] * 1.5) continue;
                double north = lat - l[0], east = wrap(lon - l[1]) * Math.cos(Math.toRadians(lat));
                double rr = Math.hypot(north, east) / l[2] * (1 + ragged * 1.4);
                double in = smooth(1.0, 0.4, rr);
                if (in > sea) { sea = in; lake = true; }
                near = Math.max(near, smooth(1.3, 1.0, rr));
            }
        }
        boolean wet = sea > 0;
        double polar = smooth(40, 62, Math.abs(lat));
        double height = SEA_LEVEL + 9 + 4 * (1 - polar) + 14 * (rough - 0.5) * (1 - 0.6 * polar) + 3 * (fine - 0.5);
        double outline = 1 + (fbm(x * 3, y * 3, z * 3, 2605L, 4) - 0.5) * 1.1 + (fbm(x * 11, y * 11, z * 11, 2608L, 3) - 0.5) * 0.45;
        double xanadu = 0;
        for (Oval oval : XANADU) xanadu = Math.max(xanadu, smooth(1.05, 0.75, oval.r(lat, lon) * outline));
        double ridged = 1 - Math.abs(2 * fbm(x * 22, y * 22, z * 22, 2606L, 4) - 1);
        height += xanadu * (10 + 32 * ridged * ridged);
        double mountain = 0;
        for (double[] m : MOUNTAINS) {
            double north = lat - m[0], east = wrap(lon - west(m[1])) * Math.cos(Math.toRadians(lat));
            double r = Math.hypot(north, east) / m[2];
            if (r < 1.4) mountain = Math.max(mountain, m[3] * smooth(1.3, 0.2, r) * (0.75 + 0.5 * ridged));
        }
        height += mountain;
        double rim = 0;
        for (double[] c : CRATERS) {
            double north = lat - c[0], east = wrap(lon - west(c[1])) * Math.cos(Math.toRadians(lat));
            double r = Math.hypot(north, east) / c[2];
            if (r > 2.2) continue;
            if (r < 1) height -= c[3] * (1 - r * r) * 0.8;
            double lip = c[3] * 0.7 * Math.exp(-Math.pow((r - 1) / 0.16, 2));
            height += lip;
            rim = Math.max(rim, lip);
        }
        {
            double north = lat - SOTRA[0], east = wrap(lon - west(SOTRA[1])) * Math.cos(Math.toRadians(lat));
            double r = Math.hypot(north, east) / SOTRA[2];
            if (r < 1.2) height -= SOTRA[3] * smooth(1.2, 0.6, r);
        }
        double duneSea = 0;
        for (Oval oval : DUNE_SEAS) duneSea = Math.max(duneSea, smooth(1.1, 0.75, oval.r(lat, lon) * (1 + (rough - 0.5) * 0.5)));
        double belt = smooth(32, 22, Math.abs(lat)) * smooth(0.55, 0.70, fbm(x * 9, y * 9, z * 9, 2607L, 3));
        double dunes = Math.max(duneSea, belt) * (1 - xanadu) * smooth(0.6, 0.0, mountain / 10 + rim / 6);
        double land = Math.max(height + (SEA_LEVEL + 0.5 - height) * near, SEA_LEVEL + 0.5);
        if (wet) {
            double deep = lake ? 3 + 12 * sea : 4 + 54 * sea * (0.8 + 0.4 * rough);
            height = SEA_LEVEL - deep;
        } else height = land;
        Region region;
        if (wet) region = lake ? Region.LAKE : Region.SEA;
        else if (near > 0.35) region = Region.SHORE;
        else if (mountain > 8 || rim > 4) region = Region.MOUNTAINS;
        else if (xanadu > 0.5) region = Region.XANADU;
        else if (dunes > 0.5) region = Region.DUNES;
        else if (arc(lat, lon, HUYGENS_LAT, HUYGENS_LON) < 2.0 || fine > 0.8 && Math.abs(lat) < 30) region = Region.PEBBLES;
        else region = Region.PLAINS;
        return new Field(height, region, sea, dunes, Math.clamp(xanadu * ridged + mountain / 30, 0, 1));
    }

    public static double duneRelief(Field field, double lat, double lon) {
        if (field.dunes() <= 0.05) return 0;
        double t = Math.clamp((field.dunes() - 0.05) / 0.45, 0, 1);
        return dunes(lat, lon) * t * t * (3 - 2 * t);
    }
    public static double dunes(double lat, double lon) {
        double[] d = direction(lat, lon);
        double k = BLOCKS_PER_DEGREE * 180 / Math.PI;
        double phase = lat * BLOCKS_PER_DEGREE / 26 + 6 * (noise(d[0] * k / 2400, d[1] * k / 2400, d[2] * k / 2400, 2613L) - 0.5)
                + 0.9 * (noise(d[0] * k / 140, d[1] * k / 140, d[2] * k / 140, 2611L) - 0.5);
        double p = phase - Math.floor(phase);
        double t = p < 0.62 ? p / 0.62 : (1 - p) / 0.38;
        double crest = t * t * (3 - 2 * t);
        crest = Math.max(0, (crest - 0.22) / 0.78);
        long ridge = (long) Math.floor(phase);
        double tall = (4 + 5 * noise(d[0] * k / 260 + ridge * 0.37, d[1] * k / 260, d[2] * k / 260, 2612L))
                * smooth(0.22, 0.42, noise(d[0] * k / 520 + ridge * 0.53, d[1] * k / 520, d[2] * k / 520, 2614L));
        return crest * tall;
    }

    public static double arc(double lat1, double lon1, double lat2, double lon2) {
        double[] a = direction(lat1, lon1), b = direction(lat2, lon2);
        return Math.toDegrees(Math.acos(Math.clamp(a[0] * b[0] + a[1] * b[1] + a[2] * b[2], -1, 1)));
    }
    public static double[] direction(double lat, double lon) {
        double a = Math.toRadians(lat), b = Math.toRadians(lon);
        return new double[] {Math.cos(a) * Math.cos(b), Math.sin(a), -Math.cos(a) * Math.sin(b)};
    }
    public static double wrap(double degrees) { return degrees - 360 * Math.rint(degrees / 360); }
    public static double smooth(double from, double to, double x) {
        double t = Math.clamp((x - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
    public static double fbm(double x, double y, double z, long seed, int octaves) { return JupiterMoonLandforms.fbm(x, y, z, seed, octaves); }
    public static double noise(double x, double y, double z, long seed) { return JupiterMoonLandforms.noise(x, y, z, seed); }
    public static double hash(int x, int y, int z, long seed) { return JupiterMoonLandforms.hash(x, y, z, seed); }

    private TitanLandforms() {}
}
