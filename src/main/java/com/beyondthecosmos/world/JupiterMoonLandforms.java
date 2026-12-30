package com.beyondthecosmos.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class JupiterMoonLandforms {
    public static final int W = 4096, H = 2048;
    public static final double RELIEF = 0.5;
    public static final double DATUM = 90;
    public static final double KNEE = 50, DEEPEST = 100;
    static final double[] SIN_LAT = new double[H], COS_LAT = new double[H], SIN_LON = new double[W], COS_LON = new double[W];
    static {
        for (int r = 0; r < H; r++) { double lat = Math.toRadians(90 - (r + 0.5) / H * 180); SIN_LAT[r] = Math.sin(lat); COS_LAT[r] = Math.cos(lat); }
        for (int c = 0; c < W; c++) { double lon = Math.toRadians((c + 0.5) / W * 360 - 180); SIN_LON[c] = Math.sin(lon); COS_LON[c] = Math.cos(lon); }
    }

    public record Crater(double lat, double lon, double radius, double depth, double fresh) {}

    public enum Region {
        SULPHUR_PLAINS, RED_SULPHUR, SULPHUR_FROST, LAVA_FLOWS, LAVA_LAKE, MOUNTAINS,
        ICE_PLAINS, LINEAE, CHAOS, EUROPA_FRESH_ICE,
        DARK_TERRAIN, GROOVED_TERRAIN, POLAR_FROST, GANYMEDE_FRESH_ICE,
        DARK_PLAINS, CALLISTO_FRESH_ICE, BASIN
    }

    public static final class Paint {
        public float height, tone, a, b;
        public double line = 1.0E9, lineWhole;
        public int lineKind;
        public double chaos, fresh, rings, cracks;
        void clear() { height = tone = a = b = 0; line = 1.0E9; lineWhole = 0; lineKind = 0; chaos = fresh = rings = cracks = 0; }
    }
    public static final int CRACK = 1, BAND = 2, FLOW = 3;

    interface Base { void at(Paint p, double lat, double lon, double x, double y, double z); }
    interface MarkOp { void at(Paint p, double share, double arc, double bearing); }

    private abstract static class Layer {
        abstract void apply(Paint p, double x, double y, double z, int r, int c);
        abstract boolean near(double[] m);
    }

    private static final class Mark extends Layer {
        final double lat, lon, reach, cosR, cosNear;
        final double[] centre;
        final MarkOp op;
        Mark(double lat, double lon, double reach, MarkOp op) {
            this.lat = lat; this.lon = lon; this.reach = reach; this.op = op;
            centre = direction(lat, lon);
            cosR = Math.cos(Math.toRadians(Math.min(179, reach)));
            cosNear = Math.cos(Math.toRadians(Math.min(180, reach + 3.5)));
        }
        @Override void apply(Paint p, double x, double y, double z, int r, int c) {
            if (!visits(r, c)) return;
            double dot = x * centre[0] + y * centre[1] + z * centre[2];
            if (dot < cosR) return;
            double arc = Math.toDegrees(Math.acos(Math.min(1, dot)));
            op.at(p, arc / reach, arc, bearing(centre, new double[] {x, y, z}));
        }
        boolean visits(int r, int c) {
            int rowFrom = Math.max(0, row(lat + reach)), rowTo = Math.min(H - 1, row(lat - reach));
            if (r < rowFrom || r > rowTo) return false;
            double span = COS_LAT[r] < 1.0E-3 || Math.abs(90 - (r + 0.5) / H * 180) + reach >= 89 ? 180 : Math.min(180, reach / COS_LAT[r] + 1);
            int cFrom = (int) Math.floor((lon - span + 180) / 360 * W), cTo = (int) Math.ceil((lon + span + 180) / 360 * W);
            if (cTo - cFrom >= W) return true;
            return Math.floorMod(c - cFrom, W) <= cTo - cFrom;
        }
        @Override boolean near(double[] m) { return m[0] * centre[0] + m[1] * centre[1] + m[2] * centre[2] > cosNear; }
    }

    private static final class Arc extends Layer {
        final double[] axis, ref, side;
        final double rho, start, length, width, bright, relief, tintA, tintB, waver, sinRho, cosNear, cosFar, sweep, cellNear;
        final boolean broken;
        final long key;
        final int kind;
        Arc(double[] axis, double rho, double start, double length, double width, double bright, double relief, double tintA, double tintB,
            double waver, boolean broken, long key, int kind) {
            this.axis = axis; this.rho = rho; this.start = start; this.length = length; this.width = width; this.bright = bright;
            this.relief = relief; this.tintA = tintA; this.tintB = tintB; this.waver = waver; this.broken = broken; this.key = key; this.kind = kind;
            ref = reference(axis); side = cross(axis, ref);
            double reach = width * 3 + waver + 0.5;
            sinRho = Math.sin(Math.toRadians(rho));
            cosNear = Math.cos(Math.toRadians(Math.max(0, rho - reach)));
            cosFar = Math.cos(Math.toRadians(Math.min(180, rho + reach)));
            sweep = length / Math.max(0.05, sinRho);
            cellNear = reach + 3.5;
        }
        @Override void apply(Paint p, double x, double y, double z, int r, int c) {
            double dot = x * axis[0] + y * axis[1] + z * axis[2];
            if (dot > cosNear || dot < cosFar) return;
            double off = Math.toDegrees(Math.acos(Math.clamp(dot, -1, 1))) - rho;
            double round = Math.toDegrees(Math.atan2(x * side[0] + y * side[1] + z * side[2], x * ref[0] + y * ref[1] + z * ref[2])) - start;
            round -= 360 * Math.floor(round / 360);
            if (round > sweep + 2 && round < 358) return;
            double along = (round > sweep + 2 ? round - 360 : round) * sinRho;
            if (along < -1 || along > length + 1) return;
            double wobble = waver == 0 ? 0 : (fbm(along * 0.22, key % 97, 1.7, key + 31, 3) - 0.5) * 2 * waver;
            double across = (off - wobble) / width;
            double ends = Math.min(1, Math.min(along + 1, length + 1 - along) / 3);
            double gaps = broken ? smooth(0.42, 0.58, fbm(along * 0.5, 7.3, key % 53, key + 5, 2)) : 1;
            double strength = Math.exp(-across * across) * ends * gaps;
            if (kind != 0 && ends * gaps > 0.3 && Math.abs(off - wobble) < Math.abs(p.line)) { p.line = off - wobble; p.lineWhole = ends * gaps; p.lineKind = kind; }
            if (strength < 0.004) return;
            p.tone += (float) (bright * strength);
            p.height += (float) (relief * strength);
            p.a = (float) Math.clamp(p.a + tintA * strength, 0, 1.2);
            p.b = (float) Math.clamp(p.b + tintB * strength, 0, 1.2);
            if (kind == CRACK) p.cracks += relief * strength;
        }
        @Override boolean near(double[] m) {
            double off = Math.toDegrees(Math.acos(Math.clamp(m[0] * axis[0] + m[1] * axis[1] + m[2] * axis[2], -1, 1))) - rho;
            return Math.abs(off) < cellNear;
        }
    }

    public static final class Moon {
        public final String name;
        public final long seed;
        public final double unit;
        double freshGain = 1;
        Base base;
        final List<Layer> layers = new ArrayList<>();
        final List<double[]> volcanoes = new ArrayList<>();
        private int[][] cells;
        Moon(String name, long seed, double unit) { this.name = name; this.seed = seed; this.unit = unit; }

        void mark(double lat, double lon, double reach, MarkOp op) { layers.add(new Mark(lat, lon, reach, op)); }
        void arc(double[] axis, double rho, double start, double length, double width, double bright, double relief, double tintA, double tintB,
                 double waver, boolean broken, long key, int kind) {
            layers.add(new Arc(axis, rho, start, length, width, bright, relief, tintA, tintB, waver, broken, key, kind));
        }
        void stroke(double[] from, double[] to, double width, double bright, double relief, double tintA, double tintB, double waver, boolean broken, int kind) {
            double length = Math.toDegrees(Math.acos(Math.clamp(from[0] * to[0] + from[1] * to[1] + from[2] * to[2], -1, 1)));
            double[] axis = normalize(cross(from, to));
            double[] side = cross(axis, from);
            double[] ref = reference(axis);
            double[] refSide = cross(axis, ref);
            double start = Math.toDegrees(Math.atan2(from[0] * refSide[0] + from[1] * refSide[1] + from[2] * refSide[2], from[0] * ref[0] + from[1] * ref[1] + from[2] * ref[2]));
            arc(axis, 90, start, length, width, bright, relief, tintA, tintB, waver, broken, Double.doubleToLongBits(from[0] * 7 + to[1] * 13 + side[2]), kind);
        }
        void stamp(Crater crater, double rays) {
            double reach = crater.radius() * (crater.fresh() > 0.6 ? 6 * rays : 2.6);
            var chance = new Random(Double.doubleToLongBits(crater.lat() * 31 + crater.lon()));
            int rayCount = 9 + chance.nextInt(8);
            double[] rayAngles = new double[rayCount], rayWidths = new double[rayCount], rayLengths = new double[rayCount];
            for (int k = 0; k < rayCount; k++) {
                rayAngles[k] = chance.nextDouble() * 2 * Math.PI;
                rayWidths[k] = 0.10 + 0.16 * chance.nextDouble();
                rayLengths[k] = (2.5 + 3.5 * chance.nextDouble()) * rays;
            }
            double size = RELIEF * (crater.radius() <= 3 ? crater.radius() : 3 * Math.pow(crater.radius() / 3, 0.5));
            double worn = 1 - 0.6 * (1 - crater.fresh()), flat = Math.min(0.6, crater.radius() / 20);
            double gain = freshGain;
            mark(crater.lat(), crater.lon(), reach, (f, share, arc, angle) -> {
                double x = arc / crater.radius(), h = 0, t = 0;
                if (x < 1) h = -crater.depth() * size * Math.min(1, (1 - x * x) / (1 - flat * flat)) * worn;
                h += crater.depth() * size * 0.35 * worn * Math.exp(-Math.pow((x - 1) / 0.14, 2));
                if (x > 1) h += crater.depth() * size * 0.12 * worn / (x * x * x);
                if (crater.fresh() > 0.3) {
                    double fresh = crater.fresh();
                    t += fresh * 0.30 * Math.exp(-Math.pow((x - 1) / 0.25, 2));
                    if (x < 1) t += fresh * 0.16;
                    if (x > 1 && x < 2.2) t += fresh * 0.18 * (2.2 - x) / 1.2;
                    if (fresh > 0.6 && x > 1) {
                        for (int k = 0; k < rayCount; k++) {
                            double off = Math.abs(Math.atan2(Math.sin(angle - rayAngles[k]), Math.cos(angle - rayAngles[k])));
                            if (off < rayWidths[k] && x < rayLengths[k])
                                t += fresh * 0.16 * Math.pow(1 - off / rayWidths[k], 1.5) * (1 - x / rayLengths[k]) * (0.55 + 0.45 * Math.sin(x * 4.1 + k * 1.7));
                        }
                    }
                }
                f.height += (float) h;
                f.tone += (float) (t * gain);
                if (t > 0) f.a = (float) Math.max(0, f.a - 1.6 * t);
                f.fresh += t;
            });
        }

        synchronized int[][] cells() {
            if (cells == null) {
                int[][] made = new int[6 * CELLS * CELLS][];
                for (int cell = 0; cell < made.length; cell++) {
                    double[] middle = cellMiddle(cell);
                    List<Integer> here = new ArrayList<>();
                    for (int i = 0; i < layers.size(); i++) if (layers.get(i).near(middle)) here.add(i);
                    made[cell] = here.stream().mapToInt(Integer::intValue).toArray();
                }
                cells = made;
            }
            return cells;
        }
    }
    private static final int CELLS = 24;

    public static Moon of(String name) {
        return switch (name) {
            case "io" -> IO;
            case "europa" -> EUROPA;
            case "ganymede" -> GANYMEDE;
            case "callisto" -> CALLISTO;
            default -> throw new IllegalArgumentException("No moon of Jupiter's named " + name);
        };
    }

    public static double west(double degrees) { return -degrees; }

    public static void paintPixel(Moon moon, int r, int c, Paint out) {
        double lat = 90 - (r + 0.5) / H * 180, lon = (c + 0.5) / W * 360 - 180;
        paint(moon, lat, lon, COS_LAT[r] * COS_LON[c], SIN_LAT[r], -COS_LAT[r] * SIN_LON[c], r, c, out);
    }
    public static void paint(Moon moon, double x, double y, double z, Paint out) {
        double lat = Math.toDegrees(Math.asin(Math.clamp(y, -1, 1))), lon = Math.toDegrees(Math.atan2(-z, x));
        int r = Math.clamp(row(lat), 0, H - 1), c = Math.floorMod((int) Math.floor((lon + 180) / 360 * W), W);
        paint(moon, lat, lon, x, y, z, r, c, out);
    }
    private static void paint(Moon moon, double lat, double lon, double x, double y, double z, int r, int c, Paint out) {
        out.clear();
        moon.base.at(out, lat, lon, x, y, z);
        for (int i : moon.cells()[cell(x, y, z)]) moon.layers.get(i).apply(out, x, y, z, r, c);
    }
    private static float aSoFar(Moon moon, double lat, double lon) {
        double[] p = direction(lat, lon);
        double plat = Math.toDegrees(Math.asin(Math.clamp(p[1], -1, 1))), plon = Math.toDegrees(Math.atan2(-p[2], p[0]));
        int r = Math.clamp(row(plat), 0, H - 1), c = Math.floorMod((int) Math.floor((plon + 180) / 360 * W), W);
        var paint = new Paint();
        double gl = 90 - (r + 0.5) / H * 180, gn = (c + 0.5) / W * 360 - 180, x = COS_LAT[r] * COS_LON[c], y = SIN_LAT[r], z = -COS_LAT[r] * SIN_LON[c];
        moon.base.at(paint, gl, gn, x, y, z);
        for (Layer layer : moon.layers) layer.apply(paint, x, y, z, r, c);
        return paint.a;
    }

    private static Moon io() {
        Moon moon = new Moon("io", 1610L, 70);
        moon.base = (f, lat, lon, x, y, z) -> {
            double m = fbm(x * 2.4, y * 2.4, z * 2.4, 1610L, 4) - 0.5, fine = fbm(x * 7, y * 7, z * 7, 1617L, 3) - 0.5;
            double t = 0.56 + m * 0.55 + fine * 0.14;
            double polar = smooth(44, 68, Math.abs(lat) + (fbm(x * 3, y * 3, z * 3, 1620L, 3) - 0.5) * 26);
            double rust = polar * 0.62 + 0.5 * smooth(0.56, 0.68, fbm(x * 2.0 + 11, y * 2.0, z * 2.0, 1621L, 4)) * (1 - polar);
            double frost = smooth(0.56, 0.68, fbm(x * 2.6, y * 2.6 + 5, z * 2.6, 1622L, 4)) * (1 - smooth(20, 44, Math.abs(lat)));
            f.tone = (float) (t + 0.50 * frost - 0.14 * polar);
            f.a = (float) (rust * (1 - 0.85 * frost));
        };
        double[][] named = IO_NAMED;
        List<double[]> all = moon.volcanoes;
        for (double[] v : named) all.add(new double[] {v[0], west(v[1]), v[2], v[3], v[4], v[5]});
        var random = new Random(1610L);
        for (int tries = 0; all.size() < named.length + 30 && tries < 4000; tries++) {
            double lat = Math.toDegrees(Math.asin(random.nextDouble() * 2 - 1)), lon = random.nextDouble() * 360 - 180;
            double[] d = direction(lat, lon);
            boolean clear = true;
            for (double[] other : all) {
                double[] o = direction(other[0], other[1]);
                if (Math.toDegrees(Math.acos(Math.clamp(d[0] * o[0] + d[1] * o[1] + d[2] * o[2], -1, 1))) < 10 + other[2]) { clear = false; break; }
            }
            if (clear) all.add(new double[] {lat, lon, 0.95 + random.nextDouble() * random.nextDouble() * 1.3, random.nextDouble() < 0.15 ? 2 : 0, 2.6 + random.nextDouble(), 1.0});
        }
        for (double[] v : all) {
            if (v[3] == 0 || v[4] == 0) continue;
            long key = Double.doubleToLongBits(v[0] * 31 + v[1]);
            boolean red = v[3] == 1;
            moon.mark(v[0], v[1], v[4] + 3 * v[5], (f, x, arc, bearing) -> {
                double ragged = 1 + (fbm(Math.cos(bearing) * 2.2 + 3, Math.sin(bearing) * 2.2, key % 89, key, 3) - 0.5) * 0.5;
                double ring = Math.exp(-Math.pow((arc - v[4] * ragged) / v[5], 2));
                double within = arc < v[4] * ragged ? 0.22 * (red ? 1 : 0.6) : 0;
                if (red) f.a = (float) Math.max(f.a, Math.max(0.95 * ring, within));
                else { f.tone += (float) (0.55 * ring + within); f.a *= (float) (1 - 0.8 * ring); }
            });
        }
        for (double[] v : all) {
            long key = Double.doubleToLongBits(v[0] * 17 + v[1]);
            moon.mark(v[0], v[1], v[2] * 3.2, (f, x, arc, bearing) -> {
                double lumpy = 1 + (fbm(Math.cos(bearing) * 1.6, Math.sin(bearing) * 1.6 + 7, key % 83, key, 2) - 0.5) * 0.7;
                double r = x * 3.2 / lumpy;
                f.b = (float) Math.max(f.b, Math.max(smooth(1.05, 0.7, r), 0.26 * smooth(2.6, 1.0, r)));
            });
        }
        moon.stroke(direction(24.5, west(114.7)), direction(17.5, west(116.2)), 0.75, 0, 0, 0, 0.85, 0.5, false, FLOW);
        moon.stroke(direction(-1.5, west(153.9)), direction(-1.0, west(157.6)), 0.7, 0, 0, 0, 0.85, 0.4, false, FLOW);
        moon.stroke(direction(18.4, west(173.0)), direction(17.6, west(177.0)), 0.6, 0, 0, 0, 0.8, 0.4, false, FLOW);
        moon.stroke(direction(-19.9, west(160.2)), direction(-23.5, west(162.6)), 0.6, 0, 0, 0.5, 0.6, 0.5, false, FLOW);
        return moon;
    }
    private static final double[][] IO_NAMED = {
            {-18.7, 255.3, 1.5, 1, 17.5, 3.0},
            {-12.3, 242.3, 2.3, 0, 0, 0},
            {13.0, 308.8, 3.1, 0, 0, 0},
            {-1.5, 153.9, 1.2, 2, 3.8, 1.3},
            {24.5, 114.7, 1.1, 2, 3.4, 1.2},
            {-39.5, 272.1, 2.4, 0, 0, 0},
            {-8.6, 325.3, 1.6, 1, 4.6, 1.5},
            {-28.4, 209.7, 1.3, 1, 5.2, 1.6},
            {-19.9, 160.2, 1.3, 1, 4.4, 1.4},
            {62.8, 123.5, 1.6, 1, 12.0, 2.4},
            {55.1, 301.5, 1.8, 1, 9.0, 2.0},
            {45.2, 338.0, 1.5, 0, 0, 0},
            {-45.2, 53.2, 1.2, 2, 5.0, 1.4},
            {18.4, 173.0, 1.2, 0, 0, 0},
            {39.2, 133.1, 1.1, 2, 4.0, 1.2},
            {-15.9, 34.0, 1.3, 2, 3.6, 1.2},
            {40.3, 75.3, 1.6, 1, 4.2, 1.4},
            {29.8, 207.9, 1.4, 0, 0, 0},
            {-3.5, 79.6, 1.5, 0, 0, 0},
            {15.6, 89.1, 1.4, 0, 0, 0},
            {-49.6, 217.9, 1.4, 1, 6.0, 1.8},
            {19.1, 274.3, 1.5, 0, 0, 0},
            {-52.4, 343.2, 2.0, 0, 0, 0},
            {-64.4, 4.6, 1.6, 0, 0, 0},
            {-3.2, 119.1, 1.4, 2, 3.2, 1.1}};
    private static final int[] IO_LAKES = {0, 2, 5, 11, 17, 19, 21, 22, 23};
    public static final int[] IO_PLUMES = {0, 3, 4, 6, 7, 8, 9, 12, 14, 15, 20};
    public static final String[] IO_NAMES = {"Pele", "Pillan", "Loki Patera", "Prometheus", "Amirani", "Babbar Patera", "Ra Patera", "Marduk",
            "Culann", "Tvashtar", "Dazhbog", "Surt", "Masubi", "Zamama", "Thor", "Kanehekili", "Zal Patera", "Isum", "Hi'iaka", "Gish Bar",
            "Kurdalagon", "Daedalus", "Creidne", "Nusku", "Emakong"};
    public static double[] volcano(int k) { return IO.volcanoes.get(k).clone(); }
    public static double blocksPerDegree(Moon moon) { return moon.unit / 0.45; }

    private static Moon europa() {
        Moon moon = new Moon("europa", 1611L, 60);
        moon.base = (f, lat, lon, x, y, z) -> {
            double leading = Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(lon - west(90)));
            double m = fbm(x * 3, y * 3, z * 3, 1611L, 4) - 0.5, fine = fbm(x * 9, y * 9, z * 9, 1618L, 3) - 0.5;
            f.tone = (float) (0.76 + 0.07 * leading + m * 0.16 + fine * 0.05);
            double trailing = smooth(0.0, 0.95, -leading);
            double stain = 0.40 * trailing * (0.45 + 1.1 * fbm(x * 3.5, y * 3.5, z * 3.5, 1630L, 4));
            double chaos = 0.55 * smooth(0.60, 0.70, fbm(x * 6, y * 6, z * 6, 1631L, 4)) * (0.30 + 0.70 * smooth(-0.3, 0.6, -leading));
            double polar = 1 - 0.6 * smooth(55, 80, Math.abs(lat));
            f.a = (float) ((stain + chaos) * polar);
            f.height = (float) (fbm(x * 6, y * 6, z * 6, 1614L, 3) * 0.15);
            f.chaos = chaos / 0.55 * polar;
        };
        var random = new Random(1611L);
        for (int k = 0; k < 58; k++) {
            double[] axis = direction(Math.toDegrees(Math.asin(random.nextDouble() * 2 - 1)), random.nextDouble() * 360 - 180);
            double rho = 90 - random.nextDouble() * random.nextDouble() * 34, from = random.nextDouble() * 360;
            double length = k < 40 ? 45 + random.nextDouble() * 120 : 18 + random.nextDouble() * 30;
            double width = 0.50 + random.nextDouble() * 0.42, tint = 0.50 + random.nextDouble() * 0.40;
            moon.arc(axis, rho, from, length, width, -0.05, 0.12, tint, 0, 0.7, random.nextDouble() < 0.3, 1611L + k, CRACK);
        }
        moon.stroke(direction(-43.6, west(190)), direction(-41.0, west(228)), 0.8, 0.20, 0.1, -0.7, 0, 0.5, false, 0);
        moon.stroke(direction(-36.0, west(120)), direction(-30.0, west(150)), 0.6, 0.14, 0.1, -0.6, 0, 0.5, false, 0);
        double[][] maculae = {{-46.7, 181.2, 1.6}, {-45.9, 172.1, 2.0}, {-1.6, 225.7, 1.3}, {9.7, 272.7, 2.2}, {-23.0, 322.0, 1.8}, {31.0, 20.0, 1.5}, {-12.0, 96.0, 1.4}};
        for (double[] spot : maculae) {
            long key = Double.doubleToLongBits(spot[0] * 13 + spot[1]);
            moon.mark(spot[0], west(spot[1]), spot[2] * 1.6, (f, x, arc, bearing) -> {
                double lumpy = 1 + (fbm(Math.cos(bearing) * 1.8, Math.sin(bearing) * 1.8, key % 71, key, 2) - 0.5) * 0.8;
                double broken = smooth(1.0, 0.55, x * 1.6 / lumpy);
                f.a = (float) Math.max(f.a, 0.9 * broken);
                f.chaos = Math.max(f.chaos, broken);
            });
        }
        moon.stamp(new Crater(-25.2, west(271.4), 1.5, 0.5, 1.0), 2.2);
        moon.stamp(new Crater(3.1, west(240.0), 1.0, 0.5, 0.45), 1);
        moon.stamp(new Crater(33.6, west(146.6), 2.6, 0.3, 0.0), 1);
        moon.stamp(new Crater(-16.7, west(334.5), 1.8, 0.3, 0.0), 1);
        moon.stamp(new Crater(2.6, west(182.0), 0.9, 0.5, 0.3), 1);
        moon.stamp(new Crater(-22.0, west(138.0), 1.2, 0.4, 0.1), 1);
        return moon;
    }

    private static Moon ganymede() {
        Moon moon = new Moon("ganymede", 1612L, 102);
        double[][] lands = {{35.6, 137.6, 36, 30}, {-8.0, 199.0, 30, 26}, {-34.0, 356.7, 34, 24}, {38.5, 30.0, 26, 20}, {2.0, 348.0, 18, 15},
                {-11.8, 245.0, 14, 13}, {-30.0, 80.0, 22, 16}, {12.0, 270.0, 16, 20}, {-48.0, 150.0, 20, 12}, {60.0, 250.0, 26, 12}};
        moon.base = (f, lat, lon, x, y, z) -> {
            double ragged = (fbm(x * 4, y * 4, z * 4, 1640L, 4) - 0.5) * 0.9 + (fbm(x * 13, y * 13, z * 13, 1641L, 3) - 0.5) * 0.35;
            double dark = 0;
            for (double[] land : lands) {
                double across = wrap(lon - west(land[1])) * Math.cos(Math.toRadians(lat)) / land[2], up = (lat - land[0]) / land[3];
                dark = Math.max(dark, smooth(0.10, -0.10, Math.sqrt(across * across + up * up) - 1 + ragged));
            }
            double m = fbm(x * 3, y * 3, z * 3, 1612L, 4) - 0.5, fine = fbm(x * 20, y * 20, z * 20, 1619L, 3) - 0.5;
            double frost = smooth(40, 64, Math.abs(lat) + (fbm(x * 5, y * 5, z * 5, 1642L, 3) - 0.5) * 16);
            f.a = (float) (dark * (1 - 0.55 * frost));
            f.tone = (float) (0.52 + m * 0.24 + fine * 0.08 + 0.34 * frost);
            f.height = (float) (fbm(x * 6, y * 6, z * 6, 1615L, 4) * 0.4);
        };
        double[][] bands = {{22, 176, -22, 150, 2.6}, {28, 214, -30, 204, 2.2}, {-2, 300, -28, 336, 2.4}, {4, 26, -22, 2, 2.0}, {52, 190, 30, 152, 2.0},
                {56, 96, 26, 62, 2.2}, {-12, 232, -44, 262, 1.8}, {40, 330, 8, 318, 2.0}, {-50, 30, -24, 62, 2.0}};
        for (double[] band : bands)
            moon.stroke(direction(band[0], west(band[1])), direction(band[2], west(band[3])), band[4], 0.05, 0, -1.1, 0, 1.6, false, BAND);
        moon.freshGain = 1.5;
        var random = new Random(1612L);
        List<Crater> all = new ArrayList<>();
        for (int k = 0; k < 5200; k++) {
            double u = random.nextDouble(), radius = 0.25 * Math.pow(1 - u * (1 - Math.pow(0.25 / 5.5, 1.8)), -1 / 1.8);
            double lat = Math.toDegrees(Math.asin(random.nextDouble() * 2 - 1)), lon = random.nextDouble() * 360 - 180;
            double fresh = random.nextDouble() < 0.07 ? 0.6 + 0.4 * random.nextDouble() : random.nextDouble() * 0.3;
            double depth = 0.8 + 0.6 * random.nextDouble(), keep = random.nextDouble();
            if (keep > 0.42 + 0.58 * aSoFar(moon, lat, lon)) continue;
            all.add(new Crater(lat, lon, radius, depth, fresh));
        }
        all.add(new Crater(-62.8, west(125.0), 6.4, 0.5, 0.2));
        all.add(new Crater(-38.0, west(166.4), 1.9, 1.1, 1.0));
        all.add(new Crater(11.1, west(31.1), 1.7, 1.1, 1.0));
        all.add(new Crater(-31.7, west(64.2), 1.2, 1.1, 0.85));
        all.add(new Crater(61.8, west(11.7), 1.2, 1.1, 0.7));
        all.add(new Crater(-26.6, west(325.1), 1.4, 1.1, 0.85));
        all.add(new Crater(-9.9, west(186.2), 1.6, 0.9, 0.4));
        all.add(new Crater(22.0, west(195.0), 1.3, 1.0, 0.8));
        all.sort((p, q) -> Double.compare(age(q), age(p)));
        for (Crater crater : all) moon.stamp(crater, crater.fresh() > 0.9 ? 1.5 : 1);
        return moon;
    }

    private static Moon callisto() {
        Moon moon = new Moon("callisto", 1613L, 93);
        moon.base = (f, lat, lon, x, y, z) -> {
            double m = fbm(x * 3, y * 3, z * 3, 1613L, 4) - 0.5, fine = fbm(x * 18, y * 18, z * 18, 1623L, 3) - 0.5;
            f.tone = (float) (0.36 + m * 0.22 + fine * 0.07);
            f.height = (float) (fbm(x * 6, y * 6, z * 6, 1616L, 4) * 0.4);
        };
        for (double[] basin : CALLISTO_BASINS) {
            long key = Double.doubleToLongBits(basin[0] * 19 + basin[1]);
            moon.mark(basin[0], west(basin[1]), basin[3], (f, x, arc, bearing) -> {
                double wavy = arc * (1 + (fbm(Math.cos(bearing) * 1.4, Math.sin(bearing) * 1.4, key % 67, key, 3) - 0.5) * 0.16);
                double middle = smooth(basin[2] * 1.25, basin[2] * 0.5, wavy);
                double rings = wavy > basin[2] ? Math.pow(0.5 + 0.5 * Math.cos(2 * Math.PI * (wavy - basin[2]) / basin[4]), 3) * (1 - x) : 0;
                rings *= smooth(0.38, 0.52, fbm(Math.cos(bearing) * 3 + wavy * 0.2, Math.sin(bearing) * 3, key % 61, key + 1, 2));
                f.tone += (float) (0.46 * middle + 0.20 * rings);
                f.height += (float) (0.5 * rings);
                f.rings += 0.5 * rings;
                f.chaos = Math.max(f.chaos, middle);
            });
        }
        moon.freshGain = 2.3;
        var random = new Random(1613L);
        List<Crater> all = new ArrayList<>();
        for (int k = 0; k < 7200; k++) {
            double u = random.nextDouble(), radius = 0.25 * Math.pow(1 - u * (1 - Math.pow(0.25 / 4.5, 1.8)), -1 / 1.8);
            double lat = Math.toDegrees(Math.asin(random.nextDouble() * 2 - 1)), lon = random.nextDouble() * 360 - 180;
            double fresh = random.nextDouble() < 0.16 ? 0.45 + 0.55 * random.nextDouble() : random.nextDouble() * 0.3;
            all.add(new Crater(lat, lon, radius, 0.8 + 0.6 * random.nextDouble(), fresh));
        }
        all.add(new Crater(-56.5, west(22.3), 3.2, 0.7, 0.9));
        all.add(new Crater(-63.5, west(357.0), 3.4, 0.7, 0.75));
        all.add(new Crater(42.5, west(135.5), 1.4, 1.1, 1.0));
        all.add(new Crater(-25.3, west(207.0), 1.4, 1.1, 0.9));
        all.add(new Crater(-2.3, west(355.5), 1.3, 1.1, 0.8));
        all.add(new Crater(27.0, west(266.0), 1.6, 1.0, 0.9));
        all.sort((p, q) -> Double.compare(age(q), age(p)));
        for (Crater crater : all) moon.stamp(crater, 1);
        return moon;
    }
    static final double[][] CALLISTO_BASINS = {{14.7, 56.0, 7.5, 36, 2.6}, {32.2, 139.9, 3.6, 17, 2.1}, {-48.5, 35.6, 2.6, 11, 1.9}, {45.0, 134.0, 2.0, 8, 1.8}};
    private static double age(Crater crater) { return crater.radius() * (1.2 - crater.fresh()); }

    public record Field(double height, Region region, Paint paint, double lava, double iceBottom, double seafloor, double crags) {}

    private static final double[][] IO_MOUNTAINS = {
            {-5.2, 87.4, 2.8, 86, 0, 0},
            {-45.4, 336.4, 3.6, 66, 2, 35},
            {-70.1, 51.5, 2.4, 50, 0, 0},
            {-28.4, 157.6, 1.8, 28, 1, 0},
            {9.8, 279.6, 3.2, 62, 2, 160},
            {-3.4, 77.8, 2.0, 54, 2, 70},
            {-9.8, 62.7, 1.6, 30, 0, 0},
            {16.2, 90.1, 1.5, 36, 0, 0},
            {25.3, 98.0, 1.6, 34, 1, 0},
            {-38.0, 197.0, 2.2, 40, 2, 120},
            {20.0, 66.0, 1.8, 38, 0, 0},
            {63.5, 127.0, 2.6, 24, 1, 0},
            {41.0, 79.0, 2.0, 32, 2, 10},
            {-51.0, 273.0, 1.9, 36, 0, 0},
            {18.0, 105.0, 1.7, 30, 2, 60},
            {-20.0, 258.0, 3.0, 22, 1, 0},
            {-60.0, 190.0, 2.2, 42, 0, 0},
            {32.0, 20.0, 2.0, 44, 2, 140},
            {-25.0, 15.0, 1.6, 30, 0, 0},
            {50.0, 230.0, 2.4, 48, 1, 0},
            {5.0, 200.0, 1.8, 34, 2, 30},
            {-33.0, 300.0, 1.7, 40, 0, 0}};

    public static Field ground(Moon moon, double x, double y, double z) {
        var paint = new Paint();
        paint(moon, x, y, z, paint);
        double lat = Math.toDegrees(Math.asin(Math.clamp(y, -1, 1))), lon = Math.toDegrees(Math.atan2(-z, x));
        double[] d = {x, y, z};
        if (moon == IO) return io(paint, lat, lon, d);
        if (moon == EUROPA) return europa(paint, lat, d);
        if (moon == GANYMEDE) return ganymede(paint, lat, d);
        return callisto(paint, d);
    }

    private static Field io(Paint p, double lat, double lon, double[] d) {
        double height = DATUM + (fbm(d[0] * 9, d[1] * 9, d[2] * 9, 1650L, 4) - 0.5) * 10 + (fbm(d[0] * 40, d[1] * 40, d[2] * 40, 1651L, 3) - 0.5) * 4;
        double lava = Double.NaN, mountain = 0, floorShare = 0;
        boolean lake = false;
        for (int k = 0; k < IO.volcanoes.size(); k++) {
            double[] v = IO.volcanoes.get(k);
            double[] centre = direction(v[0], v[1]);
            double dot = d[0] * centre[0] + d[1] * centre[1] + d[2] * centre[2];
            if (dot < Math.cos(Math.toRadians(v[2] * 1.5))) continue;
            double arc = Math.toDegrees(Math.acos(Math.min(1, dot)));
            long key = Double.doubleToLongBits(v[0] * 17 + v[1]);
            double bearing = bearing(centre, d);
            double lumpy = 1 + (fbm(Math.cos(bearing) * 1.6, Math.sin(bearing) * 1.6 + 7, key % 83, key, 2) - 0.5) * 0.7;
            double r = arc / v[2] / lumpy;
            double depth = 8 + 6 * v[2], floor = DATUM - depth;
            double rim = 3 * Math.exp(-Math.pow((r - 1.08) / 0.12, 2));
            double wall = smooth(1.04, 0.90, r);
            height = Math.min(height + rim, lerp(wall, height + rim, floor));
            if (r < 0.92) floorShare = Math.max(floorShare, smooth(0.92, 0.86, r));
            boolean hasLake = k < IO_NAMED.length ? contains(IO_LAKES, k) : hash(k, 3, 1, 1655L) < 0.25;
            if (hasLake && r < 0.86) {
                lake = true;
                lava = floor + 3;
                height = floor;
                if (k == 2 && r < 0.30) height = floor + 5 + 3 * smooth(0.30, 0.18, r);
                if (height > lava) { lava = Double.NaN; lake = false; }
            }
        }
        for (double[] m : IO_MOUNTAINS) {
            double[] centre = direction(m[0], west(m[1]));
            double dot = d[0] * centre[0] + d[1] * centre[1] + d[2] * centre[2];
            if (dot < Math.cos(Math.toRadians(m[2] * 1.6))) continue;
            double arc = Math.toDegrees(Math.acos(Math.min(1, dot)));
            double bearing = bearing(centre, d);
            long key = Double.doubleToLongBits(m[0] * 23 + m[1]);
            double outline = 1 + (fbm(Math.cos(bearing) * 2.0, Math.sin(bearing) * 2.0, key % 79, key, 3) - 0.5) * 0.5;
            double r = arc / m[2] / outline;
            if (m[4] == 2) {
                double along = Math.cos(bearing - Math.toRadians(90 - m[5])), across = Math.sin(bearing - Math.toRadians(90 - m[5]));
                r = arc / m[2] / outline * Math.hypot(along / 1.6, across * 1.9);
            }
            if (r >= 1.25) continue;
            double rise = m[4] == 1 ? smooth(1.0, 0.82, r) : smooth(1.1, 0.35, r) * (0.82 + 0.18 * smooth(0.6, 0.0, r));
            double tilt = 1 + 0.25 * Math.sin(bearing + key % 7);
            mountain = Math.max(mountain, m[3] * rise * tilt);
        }
        if (!lake) height += mountain;
        if (p.lineKind == FLOW && p.b > 0.4) height += 1 + Math.floor(2 * smooth(0.4, 0.8, p.b));
        Region region;
        if (lake) region = Region.LAVA_LAKE;
        else if (mountain > 10) region = Region.MOUNTAINS;
        else if (floorShare > 0.5 || p.b > 0.5) region = Region.LAVA_FLOWS;
        else if (p.tone > 0.95 && p.a < 0.30) region = Region.SULPHUR_FROST;
        else if (p.a > 0.45) region = Region.RED_SULPHUR;
        else region = Region.SULPHUR_PLAINS;
        double crags = Math.clamp(mountain / 60, 0, 1);
        return new Field(height, region, p, lava, Double.NaN, Double.NaN, crags);
    }

    public static final double OCEAN_TOP = 0;
    private static Field europa(Paint p, double lat, double[] d) {
        double height = DATUM + EUROPA.unit * (p.height - p.cracks);
        double blocksPerDegree = EUROPA.unit / 0.45;
        double crests = 0;
        if (p.lineKind == CRACK) {
            double from = Math.abs(p.line) * blocksPerDegree;
            crests = (4.5 * Math.exp(-Math.pow((from - 3.5) / 1.6, 2)) + 1.2 * Math.exp(-Math.pow(from / 9, 2))) * Math.min(1, p.lineWhole * 1.4);
        }
        height += crests;
        double chaos = Math.clamp(p.chaos, 0, 1);
        double iceBottom = OCEAN_TOP - 25 + 22 * smooth(0.2, 0.8, chaos) + (fbm(d[0] * 11, d[1] * 11, d[2] * 11, 1660L, 3) - 0.5) * 6;
        iceBottom = Math.min(OCEAN_TOP - 2, iceBottom);
        double seafloor = -340 + (fbm(d[0] * 5, d[1] * 5, d[2] * 5, 1661L, 4) - 0.5) * 40 + 60 * Math.pow(Math.max(0, fbm(d[0] * 17, d[1] * 17, d[2] * 17, 1662L, 3) - 0.62) / 0.38, 1.5);
        Region region;
        if (p.fresh > 0.13) region = Region.EUROPA_FRESH_ICE;
        else if (chaos > 0.45) region = Region.CHAOS;
        else if (p.lineKind == CRACK && (Math.abs(p.line) * blocksPerDegree < 9 || p.a > 0.42)) region = Region.LINEAE;
        else region = Region.ICE_PLAINS;
        return new Field(height, region, p, Double.NaN, iceBottom, seafloor, chaos);
    }

    private static Field ganymede(Paint p, double lat, double[] d) {
        double height = levelled(DATUM + GANYMEDE.unit * p.height);
        double pale = Math.clamp(1 - p.a * 1.6, 0, 1);
        double frost = smooth(40, 64, Math.abs(lat) + (fbm(d[0] * 5, d[1] * 5, d[2] * 5, 1642L, 3) - 0.5) * 16);
        Region region;
        if (p.fresh > 0.14) region = Region.GANYMEDE_FRESH_ICE;
        else if (frost > 0.6) region = Region.POLAR_FROST;
        else if (p.a > 0.45) region = Region.DARK_TERRAIN;
        else region = Region.GROOVED_TERRAIN;
        return new Field(height, region, p, Double.NaN, Double.NaN, Double.NaN, pale);
    }

    private static Field callisto(Paint p, double[] d) {
        double height = levelled(DATUM + CALLISTO.unit * (p.height - p.rings) + 14 * Math.pow(Math.min(1, 2 * p.rings), 3));
        Region region;
        if (p.fresh > 0.12) region = Region.CALLISTO_FRESH_ICE;
        else if (p.chaos > 0.5) region = Region.BASIN;
        else region = Region.DARK_PLAINS;
        return new Field(height, region, p, Double.NaN, Double.NaN, Double.NaN, 0);
    }

    static double levelled(double height) {
        double under = DATUM - height;
        if (under <= KNEE) return height;
        return DATUM - KNEE - (DEEPEST - KNEE) * (1 - Math.exp(-(under - KNEE) / (DEEPEST - KNEE)));
    }

    private static boolean contains(int[] list, int value) { for (int v : list) if (v == value) return true; return false; }
    static int row(double lat) { return (int) Math.floor((90 - lat) / 180 * H); }
    private static int cell(double x, double y, double z) {
        double ax = Math.abs(x), ay = Math.abs(y), az = Math.abs(z);
        int face;
        double u, v;
        if (ax >= ay && ax >= az) { face = x > 0 ? 0 : 1; u = y / ax; v = z / ax; }
        else if (ay >= az) { face = y > 0 ? 2 : 3; u = x / ay; v = z / ay; }
        else { face = z > 0 ? 4 : 5; u = x / az; v = y / az; }
        int cu = Math.min(CELLS - 1, (int) ((u + 1) / 2 * CELLS)), cv = Math.min(CELLS - 1, (int) ((v + 1) / 2 * CELLS));
        return (face * CELLS + cu) * CELLS + cv;
    }
    private static double[] cellMiddle(int cell) {
        int cv = cell % CELLS, cu = cell / CELLS % CELLS, face = cell / CELLS / CELLS;
        double u = (cu + 0.5) / CELLS * 2 - 1, v = (cv + 0.5) / CELLS * 2 - 1;
        double[] p = switch (face) {
            case 0 -> new double[] {1, u, v};
            case 1 -> new double[] {-1, u, v};
            case 2 -> new double[] {u, 1, v};
            case 3 -> new double[] {u, -1, v};
            case 4 -> new double[] {u, v, 1};
            default -> new double[] {u, v, -1};
        };
        return normalize(p);
    }
    private static double[] reference(double[] axis) {
        double[] other = Math.abs(axis[1]) < 0.9 ? new double[] {0, 1, 0} : new double[] {1, 0, 0};
        return normalize(cross(other, axis));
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
    static double[] cross(double[] a, double[] b) { return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    static double[] normalize(double[] a) {
        double length = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        return length < 1.0E-12 ? new double[] {0, 1, 0} : new double[] {a[0] / length, a[1] / length, a[2] / length};
    }
    static double bearing(double[] centre, double[] d) {
        double[] east = {-centre[2], 0, centre[0]};
        double len = Math.hypot(east[0], east[2]);
        if (len < 1.0E-9) east = new double[] {1, 0, 0}; else { east[0] /= len; east[2] /= len; }
        double[] north = {centre[1] * east[2] - centre[2] * east[1], centre[2] * east[0] - centre[0] * east[2], centre[0] * east[1] - centre[1] * east[0]};
        double x = d[0] * east[0] + d[1] * east[1] + d[2] * east[2], y = d[0] * north[0] + d[1] * north[1] + d[2] * north[2];
        return Math.atan2(y, x);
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

    public static final Moon IO = io(), EUROPA = europa(), GANYMEDE = ganymede(), CALLISTO = callisto();
    public static final List<Moon> MOONS = List.of(IO, EUROPA, GANYMEDE, CALLISTO);

    private JupiterMoonLandforms() {}
}
