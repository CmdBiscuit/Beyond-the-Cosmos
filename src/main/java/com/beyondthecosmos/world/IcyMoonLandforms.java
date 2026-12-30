package com.beyondthecosmos.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class IcyMoonLandforms {
    public enum Region { CRATERED_PLAINS, DUSKY_PLAINS, FRESH_ICE, DARK_GROUND, RIDGE }

    public record Crater(double lat, double lon, double radius, double depth, double fresh) {}
    public record Line(double lat1, double lon1, double lat2, double lon2, double width, double bright, double relief, boolean broken) {}

    public record Field(double height, Region region, double lat, double lon, double tone, double ice, double craters, double crags) {}

    public static final double DATUM = 90;
    public static final double RELIEF = 0.5;
    public static final double RIDGE_BLOCKS = 40, CLIFF_BLOCKS = 60;
    private static final int CELLS = 24;

    public static final class Moon {
        public final String name;
        public final int dark, bright, count;
        public final double smallest, largest, mottle, unit;
        public final long seed;
        public final List<Crater> features;
        public final List<Line> lines;
        private List<Crater> all;
        private Stamp[][] cells;
        private Track[] tracks;
        private double[][] peaks;

        Moon(String name, int dark, int bright, int count, double smallest, double largest, long seed, List<Crater> features,
             List<Line> lines, double mottle, double unit) {
            this.name = name; this.dark = dark; this.bright = bright; this.count = count; this.smallest = smallest;
            this.largest = largest; this.seed = seed; this.features = List.copyOf(features); this.lines = List.copyOf(lines);
            this.mottle = mottle; this.unit = unit;
        }

        public synchronized List<Crater> craters() {
            if (all == null) {
                var random = new Random(seed);
                List<Crater> list = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    double u = random.nextDouble();
                    double radius = smallest * Math.pow(1 - u * (1 - Math.pow(smallest / largest, 1.8)), -1 / 1.8);
                    double z = random.nextDouble() * 2 - 1, lon = random.nextDouble() * 360 - 180;
                    double fresh = random.nextDouble() < 0.05 ? 0.6 + 0.4 * random.nextDouble() : random.nextDouble() * 0.3;
                    list.add(new Crater(Math.toDegrees(Math.asin(z)), lon, radius, 0.8 + 0.6 * random.nextDouble(), fresh));
                }
                list.addAll(features);
                list.sort((a, b) -> Double.compare(age(b), age(a)));
                all = List.copyOf(list);
            }
            return all;
        }
        private static double age(Crater crater) { return crater.radius * (1.2 - crater.fresh); }

        public synchronized double[][] peaks() {
            if (peaks == null) {
                if (this != IAPETUS) return peaks = new double[0][];
                var random = new Random(seed + 99);
                double[][] list = new double[7][];
                for (int k = 0; k < 7; k++) {
                    double lat = (random.nextDouble() - 0.5) * 5, lon = west(196 + k * 6 + random.nextDouble() * 3), radius = 1.1 + random.nextDouble() * 0.9;
                    list[k] = new double[] {lat, lon, radius};
                }
                peaks = list;
            }
            return peaks;
        }

        private synchronized Stamp[][] cells() {
            if (cells == null) {
                List<Crater> craters = craters();
                Stamp[] stamps = new Stamp[craters.size()];
                for (int i = 0; i < stamps.length; i++) stamps[i] = new Stamp(craters.get(i));
                List<List<Stamp>> lists = new ArrayList<>();
                for (int cell = 0; cell < 6 * CELLS * CELLS; cell++) {
                    double[] middle = cellMiddle(cell);
                    List<Stamp> here = new ArrayList<>();
                    for (Stamp stamp : stamps) {
                        double dot = middle[0] * stamp.x + middle[1] * stamp.y + middle[2] * stamp.z;
                        if (dot > Math.cos(Math.toRadians(Math.min(180, stamp.reach + 3.5)))) here.add(stamp);
                    }
                    lists.add(here);
                }
                Stamp[][] made = new Stamp[lists.size()][];
                for (int cell = 0; cell < made.length; cell++) made[cell] = lists.get(cell).toArray(new Stamp[0]);
                cells = made;
            }
            return cells;
        }
        private synchronized Track[] tracks() {
            if (tracks == null) {
                Track[] made = new Track[lines.size()];
                for (int i = 0; i < made.length; i++) made[i] = new Track(lines.get(i));
                tracks = made;
            }
            return tracks;
        }
    }

    private static final class Stamp {
        final double x, y, z, radius, reach, cosReach, deep, flat, fresh;
        final double[] rayAngles, rayWidths, rayLengths;
        Stamp(Crater crater) {
            double[] centre = direction(crater.lat, crater.lon);
            x = centre[0]; y = centre[1]; z = centre[2];
            radius = crater.radius; fresh = crater.fresh;
            reach = crater.radius * (crater.fresh > 0.6 ? 6 : 2.6);
            cosReach = Math.cos(Math.toRadians(Math.min(180, reach)));
            double size = RELIEF * (crater.radius <= 3 ? crater.radius : 3 * Math.pow(crater.radius / 3, 0.5));
            deep = crater.depth * size * (1 - 0.6 * (1 - crater.fresh));
            flat = Math.min(0.6, crater.radius / 20);
            var rays = new Random(Double.doubleToLongBits(crater.lat * 31 + crater.lon));
            int rayCount = 9 + rays.nextInt(8);
            double[] angles = new double[rayCount], widths = new double[rayCount], lengths = new double[rayCount];
            for (int k = 0; k < rayCount; k++) {
                angles[k] = rays.nextDouble() * 2 * Math.PI;
                widths[k] = 0.10 + 0.16 * rays.nextDouble();
                lengths[k] = 2.5 + 3.5 * rays.nextDouble();
            }
            boolean rayed = crater.fresh > 0.6;
            rayAngles = rayed ? angles : null; rayWidths = rayed ? widths : null; rayLengths = rayed ? lengths : null;
        }
    }
    private static final class Track {
        final Line line;
        final double[] a, axis, side;
        final double length, reach;
        Track(Line line) {
            this.line = line;
            a = direction(line.lat1, line.lon1);
            double[] b = direction(line.lat2, line.lon2);
            length = Math.toDegrees(Math.acos(clamp(a[0] * b[0] + a[1] * b[1] + a[2] * b[2], -1, 1)));
            axis = normalize(cross(a, b));
            side = cross(axis, a);
            reach = line.width * 6 + 1.3;
        }
    }

    public static final Moon RHEA = rhea(), DIONE = dione(), IAPETUS = iapetus();
    public static Moon of(String name) {
        return switch (name) {
            case "rhea" -> RHEA;
            case "dione" -> DIONE;
            case "iapetus" -> IAPETUS;
            default -> throw new IllegalArgumentException("No icy moon named " + name);
        };
    }

    public static double west(double degrees) { return -degrees; }

    private static Moon rhea() {
        List<Crater> features = new ArrayList<>();
        features.add(new Crater(14.0, west(183.5), 18.0, 0.7, 0.0));
        features.add(new Crater(34.2, west(151.7), 13.5, 1.0, 0.1));
        features.add(new Crater(-8.2, west(280.4), 10.2, 0.8, 0.0));
        features.add(new Crater(-49.4, west(310.0), 8.1, 0.9, 0.05));
        features.add(new Crater(-14.1, west(112.1), 1.8, 1.2, 1.0));
        List<Line> lines = new ArrayList<>();
        lines.add(new Line(42, west(262), -18, west(248), 0.55, 0.20, 0.25, true));
        lines.add(new Line(30, west(292), -42, west(276), 0.50, 0.18, 0.25, true));
        lines.add(new Line(8, west(236), -50, west(226), 0.45, 0.16, 0.2, true));
        lines.add(new Line(55, west(300), 12, west(318), 0.45, 0.14, 0.2, true));
        return new Moon("rhea", 0x7A7976, 0xF3F2ED, 5200, 0.25, 7.0, 1672L, features, lines, 0.07, 29);
    }
    private static Moon dione() {
        List<Crater> features = new ArrayList<>();
        features.add(new Crater(-57.0, west(145.0), 17.9, 0.7, 0.0));
        features.add(new Crater(7.5, west(285.6), 11.8, 0.6, 0.0));
        features.add(new Crater(26.1, west(46.3), 7.9, 1.1, 0.15));
        features.add(new Crater(-23.9, west(17.5), 6.2, 1.1, 0.15));
        features.add(new Crater(-7.1, west(26.8), 4.6, 1.1, 0.2));
        features.add(new Crater(-13.5, west(31.7), 3.4, 1.1, 0.2));
        features.add(new Crater(49.2, west(76.3), 1.8, 1.2, 1.0));
        List<Line> lines = new ArrayList<>();
        lines.add(new Line(32, west(232), -38, west(246), 0.55, 0.42, 0.5, false));
        lines.add(new Line(-6, west(244), -44, west(262), 0.45, 0.36, 0.4, false));
        lines.add(new Line(-38, west(246), -70, west(300), 0.60, 0.42, 0.5, false));
        lines.add(new Line(-52, west(268), -74, west(330), 0.45, 0.34, 0.4, false));
        lines.add(new Line(26, west(262), -16, west(282), 0.50, 0.38, 0.45, false));
        lines.add(new Line(40, west(288), 6, west(304), 0.45, 0.34, 0.4, false));
        lines.add(new Line(52, west(318), 16, west(338), 0.45, 0.30, 0.35, false));
        lines.add(new Line(10, west(300), -22, west(318), 0.40, 0.30, 0.35, true));
        return new Moon("dione", 0x6C6D6F, 0xF1F2F3, 4200, 0.25, 6.0, 1684L, features, lines, 0.07, 22);
    }
    private static Moon iapetus() {
        List<Crater> features = new ArrayList<>();
        features.add(new Crater(16.9, west(28.4), 22.6, 0.8, 0.0));
        features.add(new Crater(33.4, west(82.5), 16.5, 0.8, 0.0));
        features.add(new Crater(-45.6, west(233.0), 17.4, 0.8, 0.0));
        features.add(new Crater(-40.5, west(264.7), 19.7, 1.0, 0.05));
        features.add(new Crater(73.3, west(25.2), 5.6, 1.1, 0.1));
        List<Line> lines = new ArrayList<>();
        lines.add(new Line(0, west(48), 0, west(128), 0.9, 0.0, 2.2, false));
        lines.add(new Line(0, west(128), 0, west(196), 0.8, 0.0, 1.8, true));
        return new Moon("iapetus", 0x8C877E, 0xF0EBE0, 4600, 0.3, 7.5, 1671L, features, lines, 0.08, 28);
    }

    public static double iapetusIce(double lat, double lon, double[] d) {
        double across = Math.abs(wrap(lon - west(90))) / 118, up = lat / 50;
        double out = Math.sqrt(across * across + up * up);
        double ragged = (fbm(d[0] * 5, d[1] * 5, d[2] * 5, 4711L, 4) - 0.5) * 0.55 + (fbm(d[0] * 26, d[1] * 26, d[2] * 26, 4712L, 3) - 0.5) * 0.30;
        return smooth(-0.07, 0.07, out - 1 + ragged);
    }

    public static Field at(Moon moon, double x, double y, double z) {
        double lat = Math.toDegrees(Math.asin(clamp(y, -1, 1))), lon = Math.toDegrees(Math.atan2(-z, x));
        double[] d = {x, y, z};
        boolean iapetus = moon == IAPETUS;
        double units = fbm(x * 6, y * 6, z * 6, moon.seed + 3, 4) * 0.4;
        double leading = Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(lon - west(90)));
        double tone = 0.5 + (fbm(x * 3, y * 3, z * 3, moon.seed, 4) - 0.5) * 2 * moon.mottle;
        if (moon == RHEA) tone += 0.06 * leading;
        if (moon == DIONE) tone += 0.05 * leading - 0.16 * smooth(0.15, 0.85, -leading);
        double ice = iapetus ? iapetusIce(lat, lon, d) : 1, fresh = 0;

        for (Stamp s : moon.cells()[cell(x, y, z)]) {
            double dot = x * s.x + y * s.y + z * s.z;
            if (dot < s.cosReach) continue;
            double r = Math.toDegrees(Math.acos(Math.min(1, dot))) / s.radius;
            if (r < 1) units -= s.deep * Math.min(1, (1 - r * r) / (1 - s.flat * s.flat));
            units += s.deep * 0.35 * Math.exp(-Math.pow((r - 1) / 0.14, 2));
            if (r > 1) units += s.deep * 0.12 / (r * r * r);
            if (s.fresh > 0.3) {
                double t = s.fresh * 0.30 * Math.exp(-Math.pow((r - 1) / 0.25, 2));
                if (r > 1 && r < 2.2) t += s.fresh * 0.18 * (2.2 - r) / 1.2;
                if (s.rayAngles != null && r > 1) {
                    double angle = bearing(new double[] {s.x, s.y, s.z}, d);
                    for (int k = 0; k < s.rayAngles.length; k++) {
                        double off = Math.abs(Math.atan2(Math.sin(angle - s.rayAngles[k]), Math.cos(angle - s.rayAngles[k])));
                        if (off < s.rayWidths[k] && r < s.rayLengths[k])
                            t += s.fresh * 0.16 * Math.pow(1 - off / s.rayWidths[k], 1.5) * (1 - r / s.rayLengths[k])
                                    * (0.55 + 0.45 * Math.sin(r * 4.1 + k * 1.7));
                    }
                }
                fresh += t;
            }
            if (iapetus && s.fresh > 0.85 && s.radius > 0.7 && r < 1.6) ice = Math.max(ice, s.fresh * (1 - r / 1.6));
        }

        double ridge = 0, blocks = 0, face = 0;
        for (Track track : moon.tracks()) {
            double off = Math.toDegrees(Math.asin(clamp(x * track.axis[0] + y * track.axis[1] + z * track.axis[2], -1, 1)));
            if (Math.abs(off) > track.reach) continue;
            double sin = Math.sin(Math.toRadians(off));
            double[] flat = normalize(new double[] {x - track.axis[0] * sin, y - track.axis[1] * sin, z - track.axis[2] * sin});
            double along = Math.toDegrees(Math.atan2(flat[0] * track.side[0] + flat[1] * track.side[1] + flat[2] * track.side[2],
                    flat[0] * track.a[0] + flat[1] * track.a[1] + flat[2] * track.a[2]));
            if (along < -1 || along > track.length + 1) continue;
            Line line = track.line;
            double waver = (fbm(along * 0.22, moon.seed % 97, line.lat1, moon.seed + 31, 3) - 0.5) * 2.4;
            double s = (off - waver) / line.width;
            double ends = Math.min(1, Math.min(along + 1, track.length + 1 - along) / 3);
            double gaps = line.broken ? smooth(0.34, 0.66, fbm(along * 0.5, 7.3, line.lon1 * 0.1, moon.seed + 5, 2)) : 1;
            if (line.relief >= 1) {
                ridge = Math.max(ridge, line.relief * Math.exp(-s * s) * ends * gaps);
            } else {
                double shape = s < 0 ? Math.pow(smooth(-5, 0, s), 1.5) : -0.3 * (1 - smooth(0, 3, s));
                blocks += line.relief * CLIFF_BLOCKS * ends * gaps * shape;
                if (ends * gaps > 0.35 && s > -0.35 && s < 0.5) face = 1;
            }
        }
        double cap = 0;
        for (double[] peak : moon.peaks()) {
            double[] centre = direction(peak[0], peak[1]);
            double r = Math.toDegrees(Math.acos(clamp(x * centre[0] + y * centre[1] + z * centre[2], -1, 1))) / peak[2];
            if (r >= 1.3) continue;
            if (r < 1) ridge += 2.0 * (1 - r * r);
            cap = Math.max(cap, smooth(1.0, 0.45, r));
        }
        ice = Math.max(ice, cap);

        double height = DATUM + moon.unit * units + RIDGE_BLOCKS * ridge + blocks;
        Region region;
        boolean dark = ice < 0.5;
        if (cap > 0.5 || face > 0 || !dark && fresh > 0.13) region = Region.FRESH_ICE;
        else if (ridge > 0.3) region = Region.RIDGE;
        else if (dark) region = Region.DARK_GROUND;
        else if (tone < 0.43) region = Region.DUSKY_PLAINS;
        else region = Region.CRATERED_PLAINS;
        double craters = region == Region.RIDGE ? 0.3 : region == Region.FRESH_ICE ? 0.5 : 1;
        double crags = clamp(Math.max(ridge / 1.5, face * 0.6), 0, 1);
        return new Field(height, region, lat, lon, tone, ice, craters, crags);
    }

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

    public static double[] direction(double lat, double lon) {
        double a = Math.toRadians(lat), b = Math.toRadians(lon);
        return new double[] {Math.cos(a) * Math.cos(b), Math.sin(a), -Math.cos(a) * Math.sin(b)};
    }
    public static double wrap(double degrees) { return degrees - 360 * Math.rint(degrees / 360); }
    public static double smooth(double from, double to, double x) {
        double t = clamp((x - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
    static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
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

    private IcyMoonLandforms() {}
}
