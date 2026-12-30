package com.beyondthecosmos.world;

/** Mercury's landforms on its body-space latitude and longitude. */
public final class MercuryLandforms {
    public enum Region { CRATERED_TERRAIN, SMOOTH_PLAINS, MASSIFS, CHAOTIC_TERRAIN, BRIGHT_RAYS, HOLLOWS, POLAR_ICE }

    public record Field(double height, Region region, double lat, double lon, double craters, double hollows, double knobs,
                        double ridges, double ice, double tone, double plains, double ray, double rim) {}

    public static final double DATUM = 76;
    private static final double LOWEST = -96;
    public static final double HALF_SIZE = 368, SURFACE_SCALE = 51.2;
    public static final double BLOCKS_PER_DEGREE = 2 * HALF_SIZE * SURFACE_SCALE / 90;
    public static final double LON_OFFSET = 0;

    private static final Spot[] RISES = spots(new double[][] {
            {-5, -64, 15, 56},
            {68, 33, 9, 18},
    }, 1);
    private static final double[][] PLAINS = {
            {67, 70, 34, 17, -22},
            {73.4, -79.5, 11, 9, -24},
            {59.2, -150.8, 9, 6, -14},
            {40.1, -129.8, 8, 6, -12},
            {22, -151, 10, 7, -12},
            {1, -177, 9, 7, -10},
            {23.3, -171.6, 7, 6, -8},
    };
    private static final Spot[] BASINS = spots(new double[][] {
            {27.6, 57.6, 3.4, 96, 28, 0.47, 1, 0.6},
            {-33.2, 87.9, 8.4, 60, 36, 0.5, 1, 0},
            {-20.8, -123.6, 7.4, 52, 32, 0, 1, 0},
            {-16.3, -164.6, 4.6, 44, 24, 0, 1, 0},
            {27.3, -119.1, 3.1, 58, 24, 0.48, 1, 1},
    }, 2.3);
    private static final int REMBRANDT = 1, TOLSTOJ = 3;
    private static final Spot[] CRATERS = spots(new double[][] {
            {57.8, 16.8, 1.12, 64, 1.0, 1.0, 0, 0},
            {-11.3, -31.5, 0.73, 54, 1.0, 0.8, 0, 0},
            {-33.9, -12.5, 0.94, 60, 1.0, 0.85, 0, 0},
            {37.1, -127.0, 0.62, 48, 0.95, 0.5, 0, 0},
            {-32.3, -170.4, 0.88, 58, 0.9, 0, 0, 1},
            {3.9, -148.9, 1.15, 62, 0.65, 0, 1.0, 0},
            {42.6, -154.6, 0.55, 46, 0.7, 0, 0.9, 0},
            {10.6, 114.1, 1.47, 66, 0.85, 0, 0.8, 0},
            {30.6, 163.0, 0.48, 42, 0.9, 0, 0, 0},
            {58.6, 176.2, 1.15, 58, 0.7, 0, 0, 0},
            {7.9, 169.5, 2.64, 66, 0.6, 0, 0, 0},
            {85.7, -62.6, 1.3, 52, 0.6, 0, 0, 0},
            {87.9, -79.3, 0.73, 46, 0.6, 0, 0, 0},
            {88.5, -116.4, 0.43, 34, 0.7, 0, 0, 0},
            {88.8, -158.0, 0.59, 38, 0.6, 0, 0, 0},
            {89.6, -166.0, 0.36, 30, 0.7, 0, 0, 0},
            {82.6, -42.7, 0.32, 28, 0.7, 0, 0, 0},
            {-87.3, -132.1, 1.96, 66, 0.5, 0, 0, 0},
    }, 1.9);
    private static final double[][][] SCARPS = {
            {{-45.5, -31.5}, {-50.5, -35.0}, {-55.5, -39.5}, {-60.5, -45.5}},
            {{-24.5, 73.0}, {-30.5, 78.5}, {-36.5, 83.5}, {-43.0, 88.0}},
            {{-9.5, 104.5}, {-3.5, 101.5}, {2.5, 99.5}, {8.5, 99.0}},
            {{43.0, -28.0}, {48.5, -31.0}, {54.5, -33.5}},
            {{54.0, -50.5}, {58.0, -54.0}, {62.0, -58.5}},
    };
    private static final double[] SCARP_HEIGHT = {32, 54, 24, 28, 22}, SCARP_SIDE = {1, -1, 1, -1, 1};
    private static final double[][] LATTICES = {{0.1, 0.62, 0.62, 2.3, 701}, {0.034, 0.6, 0.16, 0.6, 709}};
    private static final int TRIES = 3;
    private static final double SHELL = 0.15;
    private static final Spot CALORIS = spots(new double[][] {{31.5, 162.7, 18.2}}, 2.1)[0];
    private static final Spot ANTIPODE = spots(new double[][] {{-31.5, -17.3, 13}}, 1.2)[0];
    private static final Spot APOLLODORUS = spots(new double[][] {{30.6, 163.0, 5.4}}, 1)[0];

    private MercuryLandforms() {}

    public static double[] direction(double lat, double lon) {
        double a = Math.toRadians(lon - LON_OFFSET), phi = Math.toRadians(lat);
        return new double[] {Math.cos(phi) * Math.cos(a), Math.sin(phi), -Math.cos(phi) * Math.sin(a)};
    }

    private static final class Ground {
        double height, plains, knobs, ice, tone, ray, rim, hollows, chaotic;
        boolean massif;
    }

    public static Field at(double x, double y, double z) {
        double lat = Math.toDegrees(Math.asin(clamp(y, -1, 1))), lon = wrap(Math.toDegrees(Math.atan2(-z, x)) + LON_OFFSET);
        double broad = noise(x * 3, y * 3, z * 3, 11), medium = noise(x * 12, y * 12, z * 12, 23), fine = noise(x * 60, y * 60, z * 60, 17);
        var g = new Ground();
        g.height = (broad - 0.5) * 34 + (medium - 0.5) * 12 + (fine - 0.5) * 4;
        g.tone = (noise(x * 5, y * 5, z * 5, 31) - 0.5) * 0.7 + (medium - 0.5) * 0.2;

        for (Spot r : RISES) {
            double d = r.degrees(x, y, z);
            if (d < r.data[2]) g.height += r.data[3] * smooth((r.data[2] - d) / (r.data[2] * 0.7));
        }
        for (double[] p : PLAINS) {
            double e = ellipse(lon, lat, p[0], p[1], p[2], p[3]) + (medium - 0.5) * 0.3;
            if (e >= 1.25) continue;
            double flood = smooth((1.25 - e) / 0.35);
            g.height += (p[4] + (fine - 0.5) * 3 - g.height) * flood * 0.9;
            g.plains = Math.max(g.plains, flood);
        }
        caloris(x, y, z, medium, g);
        for (int i = 0; i < BASINS.length; i++) basin(i, x, y, z, medium, g);
        craters(x, y, z, lat, g);
        rays(x, y, z, g);
        scarps(lon, lat, g);

        Region region = Region.CRATERED_TERRAIN;
        if (g.plains > 0.5) region = Region.SMOOTH_PLAINS;
        if (g.chaotic > 0.5) region = Region.CHAOTIC_TERRAIN;
        if (g.massif) region = Region.MASSIFS;
        else if (g.ray > 0.45) region = Region.BRIGHT_RAYS;
        if (g.ice > 0.5) region = Region.POLAR_ICE;
        double craters = clamp(1 - 0.45 * g.plains + 0.1 * g.chaotic, 0, 1);
        return new Field(clamp(g.height, -110, 150), region, lat, lon, craters, clamp(g.hollows, 0, 1), clamp(g.knobs, 0, 1),
                g.plains, g.ice, clamp(g.tone, -1, 1), g.plains, clamp(g.ray, 0, 1), clamp(g.rim, 0, 1));
    }

    private static void caloris(double x, double y, double z, double medium, Ground g) {
        double d = CALORIS.degrees(x, y, z);
        if (d < CALORIS.data[2] * 2.1) {
            double r = d / CALORIS.data[2] + (medium - 0.5) * 0.04;
            if (r < 1) g.height += (-30 + (noise(x * 90, y * 90, z * 90, 43) - 0.5) * 3 - g.height * 0.7) * smooth((1 - r) / 0.07);
            g.plains = Math.max(g.plains, smooth((0.95 - r) / 0.06));
            double massifs = bump(r, 1.02, 0.11) * smooth((noise(x * 34, y * 34, z * 34, 47) - 0.3) / 0.2);
            g.height += 62 * massifs;
            g.rim = Math.max(g.rim, massifs);
            if (massifs > 0.3) g.massif = true;
            if (r > 1) {
                g.knobs = Math.max(g.knobs, smooth((r - 1.03) / 0.08) * smooth((1.75 - r) / 0.35));
                double bearing = bearing(CALORIS, x, y, z);
                double grooves = smooth((noise(Math.cos(bearing) * 40, Math.sin(bearing) * 40, r * 3, 53) - 0.62) / 0.06);
                g.height -= 4 * grooves * smooth((r - 1.1) / 0.15) * smooth((2.1 - r) / 0.4);
            }
            if (r < 0.95) g.tone += 0.12;
            if (bump(r, 1.0, 0.12) > 0.2) g.tone -= 0.35 * smooth((noise(x * 20, y * 20, z * 20, 59) - 0.55) / 0.15);
        }
        double a = APOLLODORUS.degrees(x, y, z);
        if (a > 0.9 && a < APOLLODORUS.data[2]) {
            double phase = bearing(APOLLODORUS, x, y, z) / (2 * Math.PI) * 90;
            int spoke = (int) Math.floor(phase + 0.5);
            double lateral = Math.abs(phase - spoke) * (2 * Math.PI / 90) * a * BLOCKS_PER_DEGREE;
            double reach = 2.6 + 2.6 * hash(Math.floorMod(spoke, 90), 0, 0, 941);
            if (lateral < 7 + a * 1.5 && a < reach) g.height -= 8 * smooth((reach - a) / 0.35) * smooth((a - 0.9) / 0.3);
        }
        double antipode = ANTIPODE.degrees(x, y, z);
        if (antipode < ANTIPODE.data[2]) {
            double c = smooth((ANTIPODE.data[2] - antipode) / (ANTIPODE.data[2] * 0.4));
            g.chaotic = Math.max(g.chaotic, c);
            g.knobs = Math.max(g.knobs, c);
            g.height += c * ((noise(x * 70, y * 70, z * 70, 61) - 0.45) * 30 + (noise(x * 160, y * 160, z * 160, 62) - 0.5) * 10);
        }
    }

    private static void basin(int i, double x, double y, double z, double medium, Ground g) {
        Spot b = BASINS[i];
        double d = b.degrees(x, y, z);
        double[] v = b.data;
        if (d > v[2] * 2.3) return;
        double r = d / v[2] + (medium - 0.5) * 0.05;
        if (r < 1) {
            double wall = r < 0.86 ? 1 : terrace((1 - r) / 0.14, 4);
            g.height += (-v[3] + (noise(x * 120, y * 120, z * 120, 67) - 0.5) * 3 - g.height * 0.6) * wall;
            if (v[6] > 0) g.plains = Math.max(g.plains, smooth((0.92 - r) / 0.12) * (v[5] > 0 ? 1 - bump(r, v[5], 0.12) : 1));
        }
        g.height += v[4] * bump(r, 1.0, 0.16) + (r > 1 ? v[4] * 0.35 * smooth((2.1 - r) / 1.1) : 0);
        g.rim = Math.max(g.rim, bump(r, 1.0, 0.12));
        if (bump(r, 1.0, 0.1) > 0.6) g.massif = true;
        if (v[5] > 0) {
            double ring = bump(r, v[5], 0.07) * (0.55 + 0.45 * smooth((noise(x * 70, y * 70, z * 70, 71 + i) - 0.3) / 0.3));
            g.height += v[3] * 0.42 * ring;
            g.rim = Math.max(g.rim, ring);
            if (ring > 0.35) g.massif = true;
            if (v[7] > 0) g.hollows = Math.max(g.hollows, v[7] * bump(r, v[5], 0.1));
            if (r < v[5] - 0.06) g.height += 8;
        }
        if (i == REMBRANDT && r < 0.62) {
            double phase = bearing(b, x, y, z) / (2 * Math.PI) * 36;
            double lateral = Math.abs(phase - Math.rint(phase)) * (2 * Math.PI / 36) * d * BLOCKS_PER_DEGREE;
            if (lateral < 10 && r > 0.12) g.height -= 6;
            if (Math.abs(r - 0.58) * v[2] * BLOCKS_PER_DEGREE < 14) g.height -= 6;
        }
        if (i == TOLSTOJ) g.tone -= 0.65 * smooth((2.3 - r) / 1.1);
    }

    private static void craters(double x, double y, double z, double lat, Ground g) {
        for (Spot c : CRATERS) {
            double d = c.degrees(x, y, z);
            if (d > c.data[2] * 1.9) continue;
            double[] v = c.data;
            crater(d, v[2], v[3], v[4], v[6], v[7], v[0], lat, x, y, z, g);
        }
        for (double[] lattice : LATTICES) {
            double cell = lattice[0];
            int seed = (int) lattice[4];
            int ax = (int) Math.floor(x / cell), ay = (int) Math.floor(y / cell), az = (int) Math.floor(z / cell);
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) for (int t = 0; t < TRIES; t++) {
                int a = ax + i, b = ay + j, e = az + k, s = seed + 16 * t;
                if (hash(a, b, e, s) > lattice[1]) continue;
                double qx = (a + hash(a, b, e, s + 1)) * cell, qy = (b + hash(a, b, e, s + 2)) * cell, qz = (e + hash(a, b, e, s + 3)) * cell;
                double length = Math.sqrt(qx * qx + qy * qy + qz * qz);
                if (Math.abs(length - 1) > cell * SHELL) continue;
                qx /= length; qy /= length; qz /= length;
                double size = hash(a, b, e, s + 4), radius = lattice[2] + (lattice[3] - lattice[2]) * size * size * size;
                double dot = x * qx + y * qy + z * qz;
                if (dot < Math.cos(Math.toRadians(radius * 1.9))) continue;
                double d = Math.toDegrees(Math.acos(Math.min(1, dot)));
                double fresh = hash(a, b, e, s + 5), centreLat = Math.toDegrees(Math.asin(clamp(qy, -1, 1)));
                double hollows = hash(a, b, e, s + 6) < 0.05 && radius > 0.3 ? 0.6 : 0;
                crater(d, radius, depthFor(radius), 0.2 + 0.8 * fresh, hollows, 0, centreLat, lat, x, y, z, g);
            }
        }
    }
    private static double depthFor(double radius) {
        double diameter = 2 * radius * 42.58;
        return Math.min(22 * Math.sqrt(diameter / 10), 66);
    }
    private static void crater(double d, double radius, double depth, double fresh, double hollows, double darkHalo,
                               double centreLat, double lat, double x, double y, double z, Ground g) {
        double r = d / radius;
        double bury = fresh > 0.9 ? 0 : g.plains * 0.85;
        double deep = Math.min(depth * (0.35 + 0.65 * fresh) * (1 - bury), Math.max(0, g.height - LOWEST)), rim = depth * 0.36 * (0.4 + 0.6 * fresh);
        if (r < 1) g.height -= deep * (r < 0.78 ? 1 : terrace((1 - r) / 0.22, 4));
        g.height += rim * (bump(r, 1.0, 0.2) * (1 - bury * 0.6) + (r > 1 ? 0.3 * smooth((1.9 - r) / 0.9) : 0));
        g.rim = Math.max(g.rim, bump(r, 1.0, 0.14) * (0.4 + 0.6 * fresh) * (1 - bury));
        if (radius > 0.25 && radius < 1.4 && r < 0.18) {
            g.height += deep * 0.45 * terrace(1 - r / 0.18, 3);
            if (r < 0.12 && deep > 18) g.massif = true;
        }
        if (radius >= 1.4) {
            double ring = bump(r, 0.5, 0.09) * (0.55 + 0.45 * smooth((noise(x * 80, y * 80, z * 80, 73) - 0.3) / 0.3));
            g.height += deep * 0.4 * ring;
            if (ring > 0.4 && deep > 18) g.massif = true;
            g.rim = Math.max(g.rim, ring * (1 - bury));
            if (hollows > 0) g.hollows = Math.max(g.hollows, hollows * bump(r, 0.5, 0.12));
        }
        if (radius > 1.0 && bump(r, 1.0, 0.1) > 0.6 && fresh > 0.5 && bury < 0.4) g.massif = true;
        if (hollows > 0 && r < 1.08) {
            double where = r < 0.2 ? 1 : r > 0.72 ? 0.9 : 0.55;
            g.hollows = Math.max(g.hollows, hollows * where * smooth((1.08 - r) / 0.2));
        }
        if (r < 1.9) {
            double blanket = smooth((1.9 - r) / 0.8) * smooth((fresh - 0.82) / 0.15);
            if (darkHalo > 0) g.tone -= 0.9 * darkHalo * smooth((1.9 - r) / 0.9);
            else g.tone += 0.35 * blanket;
            g.ray = Math.max(g.ray, 0.8 * blanket * (r > 1.02 ? 1 : 0.4));
        }
        double polar = smooth((Math.abs(centreLat) - 78) / 6);
        if (polar > 0 && r < 0.82 && deep > 10) {
            double equatorward = (Math.abs(centreLat) - Math.abs(lat)) / radius;
            double shadowed = smooth((equatorward - (1 - 2 * polar)) / 0.25 + 0.5);
            g.ice = Math.max(g.ice, smooth((0.82 - r) / 0.1) * shadowed);
        }
    }

    private static void rays(double x, double y, double z, Ground g) {
        for (int i = 0; i < CRATERS.length; i++) {
            double[] v = CRATERS[i].data;
            if (v[5] <= 0) continue;
            double r = CRATERS[i].degreesFar(x, y, z) / v[2];
            if (r < 1.3 || r > 24) continue;
            double bearing = bearing(CRATERS[i], x, y, z);
            double streak = Math.max(smooth((noise(Math.cos(bearing) * 11, Math.sin(bearing) * 11, i * 3.7, 79) - 0.6) / 0.08),
                    0.7 * smooth((noise(Math.cos(bearing) * 23, Math.sin(bearing) * 23, i * 5.3, 81) - 0.66) / 0.07));
            double broken = 0.3 + 0.7 * smooth((noise(Math.cos(bearing) * 40, Math.sin(bearing) * 40, r * 0.45, 83) - 0.25) / 0.3);
            double fade = Math.pow(1 - r / 24, 1.6);
            double ray = v[5] * streak * broken * fade * smooth((r - 1.3) / 0.8);
            g.ray = Math.max(g.ray, ray);
            g.tone += 0.6 * ray;
        }
    }

    private static void scarps(double lon, double lat, Ground g) {
        for (int i = 0; i < SCARPS.length; i++) {
            double[] offset = scarpOffset(lon, lat, SCARPS[i]);
            double across = offset[0] * BLOCKS_PER_DEGREE * SCARP_SIDE[i], along = offset[1];
            double height = SCARP_HEIGHT[i] * smooth(Math.min(along, 1 - along) / 0.15);
            if (height <= 0.5) continue;
            double front = 12 + height * 0.6, back = height * 45;
            if (across > 0 && across < back) g.height += height * (1 - smooth(across / back));
            else if (across <= 0 && across > -front) g.height += height * terrace(1 + across / front, Math.max(1, (int) (height / 6)));
            if (across > -front && across < 40) g.rim = Math.max(g.rim, 0.6);
        }
    }

    private static double[] scarpOffset(double lon, double lat, double[][] line) {
        double cos = Math.cos(Math.toRadians(lat)), total = 0;
        double[] lengths = new double[line.length - 1];
        for (int k = 0; k + 1 < line.length; k++) {
            lengths[k] = Math.hypot(wrap(line[k + 1][1] - line[k][1]) * cos, line[k + 1][0] - line[k][0]);
            total += lengths[k];
        }
        double best = Double.MAX_VALUE, side = 1, along = 0, before = 0;
        for (int k = 0; k + 1 < line.length; k++) {
            double vx = wrap(line[k + 1][1] - line[k][1]) * cos, vy = line[k + 1][0] - line[k][0];
            double px = wrap(lon - line[k][1]) * cos, py = lat - line[k][0];
            double t = clamp((px * vx + py * vy) / (vx * vx + vy * vy), 0, 1);
            double distance = Math.hypot(px - vx * t, py - vy * t);
            if (distance < best) {
                best = distance;
                side = vx * py - vy * px >= 0 ? 1 : -1;
                along = (before + lengths[k] * t) / total;
            }
            before += lengths[k];
        }
        return new double[] {best * side, along};
    }

    private static double bearing(Spot s, double x, double y, double z) {
        double ex = s.z, ez = -s.x, length = Math.hypot(ex, ez);
        if (length < 1.0E-9) { ex = 1; ez = 0; length = 1; }
        ex /= length; ez /= length;
        double nx = s.y * ez, ny = s.z * ex - s.x * ez, nz = -s.y * ex;
        double dx = x - s.x, dy = y - s.y, dz = z - s.z;
        return Math.atan2(dx * nx + dy * ny + dz * nz, dx * ex + dz * ez);
    }

    private record Spot(double x, double y, double z, double cosReach, double[] data) {
        double degrees(double px, double py, double pz) {
            double dot = px * x + py * y + pz * z;
            return dot < cosReach ? 180 : Math.toDegrees(Math.acos(Math.min(1, dot)));
        }
        double degreesFar(double px, double py, double pz) {
            return Math.toDegrees(Math.acos(clamp(px * x + py * y + pz * z, -1, 1)));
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

    private static double ellipse(double lon, double lat, double clat, double clon, double ew, double ns) {
        double dx = wrap(lon - clon) * Math.cos(Math.toRadians(clamp((lat + clat) / 2, -89, 89))) / ew, dy = (lat - clat) / ns;
        return Math.sqrt(dx * dx + dy * dy);
    }
    static double terrace(double t, int steps) { return Math.floor(clamp(t, 0, 1) * steps + 1.0E-9) / steps; }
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
