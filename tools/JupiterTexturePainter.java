import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Original, reproducible pixel artwork for Jupiter: the six 256 px faces of its cube. */
public final class JupiterTexturePainter {
    private static final int SIZE = 256;
    private static final int COLOURS = Integer.getInteger("colours", 48);
    private static final double[][][] FRAMES = {
            {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{-1, 0, 0}, {0, -1, 0}, {0, 0, 1}}, {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}},
            {{1, 0, 0}, {0, 0, 1}, {0, -1, 0}}, {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}};
    private static final String[] FACES = {"top", "east", "bottom", "west", "south", "north"};

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path environment = root.resolve("src/main/resources/assets/beyondthecosmos/textures/environment");
        Files.createDirectories(environment);
        float[][] paint = new float[6 * SIZE * SIZE][];
        for (int f = 0; f < 6; f++) for (int row = 0; row < SIZE; row++) for (int col = 0; col < SIZE; col++) {
            double u = 2 * (col + 0.5) / SIZE - 1, v = 1 - 2 * (row + 0.5) / SIZE;
            double[][] frame = FRAMES[f];
            paint[(f * SIZE + row) * SIZE + col] = cloud(frame[1][0] + u * frame[0][0] + v * frame[2][0],
                    frame[1][1] + u * frame[0][1] + v * frame[2][1], frame[1][2] + u * frame[0][2] + v * frame[2][2]);
        }
        int[] indexed = COLOURS > 0 ? Palette.reduce(paint, COLOURS) : null;
        if (indexed != null) for (int f = 0; f < 6; f++) tidy(indexed, f * SIZE * SIZE);
        var faces = new BufferedImage[6];
        for (int f = 0; f < 6; f++) {
            faces[f] = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
            for (int row = 0; row < SIZE; row++) for (int col = 0; col < SIZE; col++) {
                int i = (f * SIZE + row) * SIZE + col;
                faces[f].setRGB(col, row, indexed != null ? indexed[i] : rgb(paint[i]));
            }
            ImageIO.write(faces[f], "png", environment.resolve("jupiter_" + FACES[f] + ".png").toFile());
            if (f == 5) ImageIO.write(faces[f], "png", environment.resolve("jupiter.png").toFile());
        }
        sheet(root, faces);
        System.out.println("Built six 256px Jupiter faces and a contact sheet.");
    }

    static final double SIDE = 50;
    static final double ROUND = 0.3;

    static double[] band(double x, double y, double z) {
        double ay = Math.abs(y), m = Math.max(Math.abs(x), Math.abs(z));
        if (ay >= m) {
            double px = x / ay, pz = z / ay;
            m /= ay;
            if (m < 1e-9) return new double[] {0, Math.signum(y) * 90};
            return new double[] {around(px / m, pz / m), Math.signum(y) * (90 - (90 - SIDE) * ring(m, Math.hypot(px, pz)))};
        }
        return new double[] {around(x / m, z / m), SIDE * y / m};
    }
    static double ring(double m, double e) {
        double s = smooth(ROUND, 1, m);
        return Math.pow(e, 1 - s) * Math.pow(m, s);
    }
    static double around(double x, double z) {
        if (x >= Math.abs(z)) return mod(-45 * z, 360);
        if (-z >= Math.abs(x)) return 90 - 45 * x;
        if (-x >= Math.abs(z)) return 180 + 45 * z;
        return 270 + 45 * x;
    }

    private static final double[][] PROFILE = {
            {90, 88, 100, 114}, {82, 98, 108, 118}, {76, 112, 117, 121}, {71, 130, 127, 120}, {67.5, 152, 141, 124},
            {65, 178, 160, 136}, {63, 192, 172, 144}, {61.6, 170, 142, 112}, {59, 160, 130, 100}, {57.6, 196, 176, 146},
            {54, 212, 194, 164}, {50, 216, 200, 170}, {47.6, 210, 192, 162}, {46.4, 184, 150, 114}, {43.6, 174, 138, 102}, {42.2, 208, 188, 158}, {38, 224, 208, 180},
            {33, 232, 218, 192}, {31.3, 226, 206, 174}, {30.6, 204, 144, 92}, {28.5, 194, 124, 74}, {26.4, 170, 98, 56},
            {25.6, 228, 206, 172}, {24.4, 240, 230, 210}, {21, 242, 234, 216}, {19.9, 228, 210, 182}, {19.1, 172, 114, 72},
            {16.5, 150, 94, 56}, {13, 166, 108, 66}, {10, 142, 88, 54}, {7.7, 126, 82, 58}, {6.8, 214, 200, 176},
            {5.5, 236, 226, 204}, {1.3, 232, 220, 196}, {0.5, 216, 194, 158}, {-0.6, 216, 194, 158}, {-1.4, 232, 220, 196},
            {-5.8, 238, 228, 206}, {-6.9, 220, 200, 170}, {-7.6, 156, 100, 62}, {-10.5, 140, 88, 54}, {-12.5, 176, 128, 88},
            {-13.8, 198, 158, 118}, {-15, 174, 122, 82}, {-17.5, 150, 94, 58}, {-19.6, 160, 104, 66}, {-20.4, 226, 208, 180},
            {-21.5, 242, 236, 220}, {-26.5, 240, 232, 214}, {-27.6, 222, 202, 172}, {-28.4, 184, 134, 92}, {-30.5, 170, 120, 82},
            {-32.6, 186, 140, 100}, {-33.4, 218, 200, 170}, {-36, 228, 214, 190}, {-38.6, 216, 198, 170}, {-39.4, 186, 152, 116},
            {-41.5, 176, 142, 108}, {-43.6, 190, 160, 126}, {-44.6, 204, 184, 154}, {-47, 210, 192, 162}, {-50, 214, 198, 168},
            {-54, 208, 190, 160}, {-56.6, 192, 170, 142}, {-58, 166, 138, 110}, {-61, 158, 130, 102}, {-62.4, 188, 168, 142},
            {-65, 174, 158, 136}, {-68, 150, 140, 125}, {-72, 128, 125, 120}, {-77, 110, 116, 121}, {-83, 98, 108, 119}, {-90, 86, 98, 113}};
    static final double SPOT_LAT = -22, SPOT_LON = 78, SPOT_WIDE = 11.5, SPOT_HIGH = 7.2;
    private static final double BA_LON = SPOT_LON + 36, BA_LAT = -33.2;

    private static final double[] WHITE = {246, 242, 232},
            BARGE = {98, 58, 38}, RIFT = {236, 222, 196}, COLLAR = {150, 116, 88}, SLATE_PALE = {176, 178, 172}, SLATE_DARK = {64, 76, 92},
            POLAR_TAN = {166, 148, 126}, CYCLONE = {172, 166, 152}, WISP = {214, 196, 164};

    private static float[] cloud(double x, double y, double z) {
        double[] at = band(x, y, z);
        double lon = at[0], lat = at[1];
        boolean pole = Math.abs(y) >= Math.max(Math.abs(x), Math.abs(z));

        double dLon = wrap(lon - SPOT_LON), dLat = lat - SPOT_LAT;
        double spot = Math.hypot(dLon / SPOT_WIDE, dLat / SPOT_HIGH);
        double readLon = lon, readLat = lat;
        if (spot < 2.6) {
            double turn = 0.75 * Math.exp(-(spot - 1.15) * (spot - 1.15) / 0.3) * smooth(2.6, 1.6, spot);
            double c = Math.cos(turn), s = Math.sin(turn), a = dLon / SPOT_WIDE, b = dLat / SPOT_HIGH;
            readLon = SPOT_LON + (c * a - s * b) * SPOT_WIDE;
            readLat = SPOT_LAT + (s * a + c * b) * SPOT_HIGH * (0.1 + 0.9 * smooth(0.95, 2.3, spot));
        }

        double[] wide = round(readLon, readLat, 11, 5), mid = round(readLon, readLat, 3.6, 2.4);
        double stir = 0.45 + 0.55 * bell(readLat, 13, 6.5) + 0.55 * bell(readLat, -13.5, 6.5) + 0.3 * bell(readLat, 28.5, 3) + 0.35 * bell(readLat, -30.5, 3)
                + 0.3 * bell(readLat, 44.5, 4) + 0.3 * bell(readLat, -41.5, 4);
        double wander = fbm(wide[0], wide[1], wide[2], 101, 2), ripple = fbm(mid[0], mid[1], mid[2], 103, 2);
        double waves = 0.5 * Math.sin(Math.toRadians(readLon * 360 / 30 + 50 * noise(wide[0] * 0.5, 3.3, wide[2] * 0.5, 7))) * bell(readLat, 7.2, 2.2)
                + 0.4 * Math.sin(Math.toRadians(readLon * 360 / 20 + 60 * noise(wide[0] * 0.5, 8.1, wide[2] * 0.5, 8))) * bell(readLat, -7.2, 2.0);
        double behind = wrap(SPOT_LON - lon);
        double wake = smooth(SPOT_WIDE * 0.9, SPOT_WIDE * 1.7, behind) * smooth(70, 30, behind) * bell(lat, -13.5, 5.5);
        double[] patch = round(readLon, readLat, 26, 14), fine = round(readLon, readLat, 10, 5.5);
        double torn = Math.min(1, smooth(0.08, 0.34, fbm(patch[0], patch[1], patch[2], 141, 2)) * (bell(readLat, 13.2, 4.6) + bell(readLat, -13.5, 4.6)) + wake);
        double curl = swirl(fine[0], fine[1], fine[2], 111, 1.5, 2);
        double carried = readLat + stir * (1.5 * wander + 1.25 * ripple) + waves + torn * 3.4 * curl;
        double[] colour = profile(carried);
        double belt = clamp((226 - luminance(colour)) / 80, 0, 1);
        double grey = luminance(colour);
        for (int i = 0; i < 3; i++) colour[i] = clamp((grey + (colour[i] - grey) * (1 + 0.22 * belt)) * (1 - 0.09 * belt), 0, 255);

        double strand = noise(carried * 0.85, 0.5, 0.5, 21) * 0.6 + noise(carried * 0.4, 7.5, 0.5, 22) * 0.4;
        double[] far = round(readLon, readLat, 15, 1.15), near = round(readLon, readLat, 4.6, 1.0);
        double streak = fbm(far[0], far[1] + wander * 1.4, far[2], 23, 2), shorter = fbm(near[0], near[1] + ripple * 1.2, near[2], 25, 2);
        double plain = 1 - smooth(54, 66, Math.abs(lat));
        shade(colour, 1 + plain * (0.04 + 0.13 * belt) * (strand * 1.4 + streak * 1.2 + shorter * 1.5));
        double[] wisp = round(readLon, readLat, 6.5, 1.5);
        double drift = fbm(wisp[0] + 7, wisp[1] + 0.9 * ripple, wisp[2], 27, 2);
        mix(colour, WISP, plain * (1 - belt) * 0.5 * smooth(0.1, 0.38, drift));
        shade(colour, 1 - plain * belt * 0.14 * smooth(0.16, 0.4, -drift));
        if (torn > 0.02) {
            double[] along = round(readLon, readLat, 15, 3.6);
            double rift = swirl(along[0] + 31, along[1] + 4 + 0.8 * curl, along[2], 131, 1.3, 2);
            mix(colour, RIFT, smooth(0.08, 0.5, rift) * smooth(0.15, 0.6, torn) * belt * 0.85);
        }

        if (pole) polar(colour, x, y, z, lat);
        else {
            ovals(colour, lon, lat, 17.3, 40, 9, 3.3, 0.95, BARGE, null, 51);
            ovals(colour, lon, lat, 19.7, 33, 21, 1.5, 1.0, WHITE, null, 55);
            ovals(colour, lon, lat, 40.6, 30, 6, 1.8, 1.35, WHITE, COLLAR, 52);
            ovals(colour, lon, lat, -40.6, 19, 17, 2.1, 1.75, WHITE, COLLAR, 53);
            ovals(colour, lon, lat, 35.5, 52, 11, 1.5, 0.8, BARGE, null, 56);
            double ba = Math.hypot(wrap(lon - BA_LON) / 4.6, (lat - BA_LAT) / 3.1);
            if (ba < 1.3) {
                if (ba > 1) mix(colour, COLLAR, 0.75 * smooth(1.3, 1.05, ba));
                else if (ba > 0.62) set(colour, WHITE);
                else set(colour, mixed(new double[] {226, 168, 124}, new double[] {208, 138, 96}, smooth(0.5, 0.1, ba)));
            }
        }
        if (spot < 1.06) {
            double angle = Math.atan2(dLat / SPOT_HIGH, dLon / SPOT_WIDE);
            double wound = spot + 0.05 * Math.sin(2 * angle + 9 * spot) + 0.07 * noise(x * 40, y * 40, z * 40, 62);
            double[] red = wound > 0.9 ? new double[] {176, 92, 60} : wound > 0.66 ? new double[] {208, 122, 80} : wound > 0.4 ? new double[] {196, 100, 64}
                    : wound > 0.17 ? new double[] {178, 80, 52} : new double[] {156, 64, 44};
            double lane = Math.sin(3 * angle - 13 * spot);
            if (wound > 0.2 && wound < 0.9 && lane > 0.72) shade(red, 0.92);
            mix(colour, red, smooth(1.06, 0.97, spot));
        }
        return new float[] {(float) colour[0], (float) colour[1], (float) colour[2]};
    }

    private static void polar(double[] colour, double x, double y, double z, double lat) {
        double in = smooth(60, 71, Math.abs(lat));
        if (in <= 0) return;
        double ay = Math.abs(y), px = x / ay, pz = z / ay, south = y < 0 ? 40 : 0;
        int way = y > 0 ? 1 : -1;
        double fold = swirl(px * 3.4 + south, 0.7, pz * 3.4, 31, 2.6, 3), small = swirl(px * 6.5 + south, 2.2, pz * 6.5, 37, 1.6, 2);
        shade(colour, 1 + in * (0.16 * fold + 0.05 * small));
        mix(colour, POLAR_TAN, in * 0.45 * smooth(0.0, 0.45, fold + 0.3 * small));
        mix(colour, SLATE_DARK, in * 0.2 * smooth(0.1, 0.6, -fold));
        int round = y > 0 ? 8 : 5;
        double out = y > 0 ? 0.235 : 0.25, size = y > 0 ? 0.088 : 0.118, covered = out + size * 1.3;
        cyclone(colour, px, pz, 0.01 * way, -0.008, size * 0.92, way, 80 + (int) south);
        for (int i = 0; i < round; i++) {
            double a = 2 * Math.PI * (i + 0.5) / round + (y > 0 ? 0.2 : 0.5) + 0.12 * (hash(i, 81 + (int) south) - 0.5);
            double far = out * (0.95 + 0.1 * hash(i, 82 + (int) south));
            cyclone(colour, px, pz, far * Math.cos(a), far * Math.sin(a), size * (0.88 + 0.24 * hash(i, 83 + (int) south)), way, 84 + i + (int) south);
        }
        double cell = 0.16, cx = Math.floor(px / cell), cz = Math.floor(pz / cell);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            double gx = cx + i, gz = cz + j;
            if (hash(gx * 31 + gz, 71 + (int) south) < 0.6) continue;
            double ox = (gx + 0.15 + 0.7 * hash(gx * 17 + gz * 3, 72)) * cell, oz = (gz + 0.15 + 0.7 * hash(gx * 5 + gz * 23, 73)) * cell;
            double size2 = 0.011 + 0.017 * hash(gx + gz * 41, 74), d = Math.hypot(px - ox, pz - oz) / size2;
            if (Math.hypot(ox, oz) > covered + size2 && d < 1.5) mix(colour, d < 1 ? SLATE_PALE : SLATE_DARK, in * (d < 1 ? 0.75 : 0.3));
        }
    }
    private static void cyclone(double[] colour, double px, double pz, double cx, double cz, double size, int way, int seed) {
        double d = Math.hypot(px - cx, pz - cz) / size;
        if (d > 1.3) return;
        double angle = Math.atan2(pz - cz, px - cx) + 6.283 * hash(seed, 85);
        double lane = Math.sin(angle * way + 8.5 * d + 1.2 * noise(px * 22, 3.1, pz * 22, seed));
        if (d > 0.92) mix(colour, SLATE_DARK, 0.34 * smooth(1.3, 1.0, d) * smooth(0.92, 1.0, d));
        else if (d < 0.14) mix(colour, SLATE_DARK, 0.6);
        else if (lane < -0.55 && d > 0.22) mix(colour, SLATE_DARK, 0.3);
        else mix(colour, CYCLONE, (0.62 - 0.3 * d) * smooth(0.92, 0.78, d));
    }

    private static void ovals(double[] under, double lon, double lat, double atLat, double every, double offset, double wide, double high,
                              double[] colour, double[] collar, int seed) {
        if (Math.abs(lat - atLat) > high * 1.5 + 2) return;
        double cell = Math.floor(mod(lon + offset, 360) / every);
        if (hash(cell, seed + 7) < 0.22) return;
        double middle = cell * every - offset + every / 2 + (hash(cell, seed) - 0.5) * every * 0.5, size = 0.75 + 0.5 * hash(cell, seed + 3);
        double e = Math.hypot(wrap(lon - middle) / (wide * size), (lat - atLat - (hash(cell, seed + 5) - 0.5) * 1.4) / (high * size));
        if (e < 1) mix(under, colour, 1 - 0.5 * smooth(0.62, 1, e));
        else if (collar != null && e < 1.45) mix(under, collar, 0.6 * smooth(1.45, 1.1, e));
    }

    private static double[] profile(double lat) {
        int i = 0;
        while (i < PROFILE.length - 2 && lat < PROFILE[i + 1][0]) i++;
        double[] a = PROFILE[i], b = PROFILE[i + 1];
        double t = clamp((a[0] - lat) / (a[0] - b[0]), 0, 1);
        return new double[] {a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t};
    }
    private static double[] round(double lon, double lat, double along, double across) {
        double radius = 360 / (2 * Math.PI * along), l = Math.toRadians(lon);
        return new double[] {Math.cos(l) * radius, lat / across, Math.sin(l) * radius};
    }
    private static double swirl(double x, double y, double z, int seed, double by, int detail) {
        double ax = fbm(x + 1.7, y + 9.2, z + 3.1, seed, 2), ay = fbm(x + 8.3, y + 2.8, z + 5.5, seed + 1, 2), az = fbm(x + 4.1, y + 6.6, z + 0.7, seed + 2, 2);
        double bx = fbm(x + by * ax + 2.3, y + by * ay + 5.1, z + by * az + 7.7, seed + 3, 2), bY = fbm(x + by * ax + 6.9, y + by * ay + 1.4, z + by * az + 3.8, seed + 4, 2),
                bz = fbm(x + by * ax + 0.6, y + by * ay + 4.4, z + by * az + 9.1, seed + 5, 2);
        return fbm(x + by * bx, y + by * bY, z + by * bz, seed + 6, detail) * 1.6;
    }

    private static void shade(double[] c, double by) { for (int i = 0; i < 3; i++) c[i] = clamp(c[i] * by, 0, 255); }
    private static void mix(double[] c, double[] to, double share) { for (int i = 0; i < 3; i++) c[i] += (to[i] - c[i]) * clamp(share, 0, 1); }
    private static void set(double[] c, double[] to) { System.arraycopy(to, 0, c, 0, 3); }
    private static double[] mixed(double[] a, double[] b, double share) { double[] c = a.clone(); mix(c, b, share); return c; }
    private static double luminance(double[] c) { return 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]; }
    private static int rgb(float[] c) { return new Color(Math.round(c[0]), Math.round(c[1]), Math.round(c[2])).getRGB(); }
    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
    private static double mod(double v, double by) { return v - by * Math.floor(v / by); }
    private static double wrap(double degrees) { return mod(degrees + 180, 360) - 180; }
    private static double bell(double v, double at, double width) { double x = (v - at) / width; return Math.exp(-x * x); }
    static double smooth(double from, double to, double v) {
        double t = clamp((v - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
    private static double hash(double cell, int seed) {
        long h = Double.doubleToLongBits(cell) * 0x9E3779B97F4A7C15L + seed * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 29; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 32;
        return (h >>> 11) / (double) (1L << 53);
    }
    private static long lattice(int x, int y, int z, int seed) {
        long h = x * 0x9E3779B97F4A7C15L + y * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L + seed * 0x27D4EB2F165667C5L;
        h ^= h >>> 31; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 29; h *= 0x94D049BB133111EBL; h ^= h >>> 32;
        return h;
    }
    private static double slope(int ix, int iy, int iz, int seed, double dx, double dy, double dz) {
        switch ((int) Long.remainderUnsigned(lattice(ix, iy, iz, seed) >>> 8, 12)) {
            case 0: return dx + dy; case 1: return -dx + dy; case 2: return dx - dy; case 3: return -dx - dy;
            case 4: return dx + dz; case 5: return -dx + dz; case 6: return dx - dz; case 7: return -dx - dz;
            case 8: return dy + dz; case 9: return -dy + dz; case 10: return dy - dz; default: return -dy - dz;
        }
    }
    private static double noise(double x, double y, double z, int seed) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double fx = x - ix, fy = y - iy, fz = z - iz;
        double sx = fx * fx * fx * (fx * (fx * 6 - 15) + 10), sy = fy * fy * fy * (fy * (fy * 6 - 15) + 10), sz = fz * fz * fz * (fz * (fz * 6 - 15) + 10);
        double a = lerp(lerp(slope(ix, iy, iz, seed, fx, fy, fz), slope(ix + 1, iy, iz, seed, fx - 1, fy, fz), sx),
                lerp(slope(ix, iy + 1, iz, seed, fx, fy - 1, fz), slope(ix + 1, iy + 1, iz, seed, fx - 1, fy - 1, fz), sx), sy);
        double b = lerp(lerp(slope(ix, iy, iz + 1, seed, fx, fy, fz - 1), slope(ix + 1, iy, iz + 1, seed, fx - 1, fy, fz - 1), sx),
                lerp(slope(ix, iy + 1, iz + 1, seed, fx, fy - 1, fz - 1), slope(ix + 1, iy + 1, iz + 1, seed, fx - 1, fy - 1, fz - 1), sx), sy);
        return lerp(a, b, sz);
    }
    private static double fbm(double x, double y, double z, int seed, int octaves) {
        double sum = 0, size = 1, total = 0;
        for (int i = 0; i < octaves; i++) {
            sum += noise(x / size, y / size, z / size, seed + i * 13) * size;
            total += size;
            size *= 0.5;
        }
        return sum / total;
    }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }

    private static final class Palette {
        static int[] reduce(float[][] paint, int count) {
            int n = paint.length;
            Integer[] order = new Integer[n];
            for (int i = 0; i < n; i++) order[i] = i;
            java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(i -> 0.3 * paint[i][0] + 0.59 * paint[i][1] + 0.11 * paint[i][2] + 0.2 * (paint[i][0] - paint[i][2])));
            double[][] centre = new double[count][3];
            for (int k = 0; k < count; k++) for (int c = 0; c < 3; c++) centre[k][c] = paint[order[(int) ((k + 0.5) * n / count)]][c];
            int[] group = new int[n];
            for (int pass = 0; pass < 24; pass++) {
                double[][] sum = new double[count][3];
                int[] members = new int[count];
                for (int i = 0; i < n; i++) {
                    int best = 0;
                    double least = Double.MAX_VALUE;
                    for (int k = 0; k < count; k++) {
                        double d = apart(paint[i], centre[k]);
                        if (d < least) { least = d; best = k; }
                    }
                    group[i] = best;
                    members[best]++;
                    for (int c = 0; c < 3; c++) sum[best][c] += paint[i][c];
                }
                for (int k = 0; k < count; k++) if (members[k] > 0) for (int c = 0; c < 3; c++) centre[k][c] = sum[k][c] / members[k];
            }
            int[] out = new int[n];
            for (int i = 0; i < n; i++) out[i] = new Color((int) Math.round(centre[group[i]][0]), (int) Math.round(centre[group[i]][1]), (int) Math.round(centre[group[i]][2])).getRGB();
            return out;
        }
        private static double apart(float[] a, double[] b) {
            double r = a[0] - b[0], g = a[1] - b[1], bl = a[2] - b[2], warm = r - bl;
            return 2 * r * r + 4 * g * g + 3 * bl * bl + 2.5 * warm * warm;
        }
    }

    private static void tidy(int[] pixels, int from) {
        int[] before = java.util.Arrays.copyOfRange(pixels, from, from + SIZE * SIZE);
        for (int row = 1; row < SIZE - 1; row++) for (int col = 1; col < SIZE - 1; col++) {
            int mine = before[row * SIZE + col], same = 0, most = mine, mostCount = 0;
            int[] near = new int[8];
            int n = 0;
            for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) if (i != 0 || j != 0) near[n++] = before[(row + j) * SIZE + col + i];
            for (int a : near) {
                if (a == mine) same++;
                int count = 0;
                for (int b : near) if (a == b) count++;
                if (count > mostCount) { mostCount = count; most = a; }
            }
            if (same <= 1 && mostCount >= 4) pixels[from + row * SIZE + col] = most;
        }
    }

    private static void sheet(Path root, BufferedImage[] faces) throws IOException {
        var sheet = new BufferedImage(SIZE * 4, SIZE * 3, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(8, 8, 12));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        int[] row = {4, 1, 5, 3};
        for (int i = 0; i < 4; i++) g.drawImage(upright(faces, row[i]), i * SIZE, SIZE, null);
        g.drawImage(upright(faces, 0), 2 * SIZE, 0, null);
        g.drawImage(upright(faces, 2), 2 * SIZE, 2 * SIZE, null);
        g.dispose();
        Files.createDirectories(root.resolve("art"));
        ImageIO.write(sheet, "png", root.resolve("art/jupiter-face-sheet.png").toFile());
    }
    private static BufferedImage upright(BufferedImage[] faces, int f) {
        double[][] axes = switch (f) {
            case 5 -> new double[][] {{-1, 0, 0}, {0, 0, -1}, {0, 1, 0}};
            case 1 -> new double[][] {{0, 0, -1}, {1, 0, 0}, {0, 1, 0}};
            case 4 -> new double[][] {{1, 0, 0}, {0, 0, 1}, {0, 1, 0}};
            case 3 -> new double[][] {{0, 0, 1}, {-1, 0, 0}, {0, 1, 0}};
            case 0 -> new double[][] {{-1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
            default -> new double[][] {{-1, 0, 0}, {0, -1, 0}, {0, 0, -1}};
        };
        double[][] frame = FRAMES[f];
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        for (int row = 0; row < SIZE; row++) for (int col = 0; col < SIZE; col++) {
            double u = 2 * (col + 0.5) / SIZE - 1, v = 1 - 2 * (row + 0.5) / SIZE;
            double x = axes[1][0] + u * axes[0][0] + v * axes[2][0], y = axes[1][1] + u * axes[0][1] + v * axes[2][1], z = axes[1][2] + u * axes[0][2] + v * axes[2][2];
            double fu = x * frame[0][0] + y * frame[0][1] + z * frame[0][2], fv = x * frame[2][0] + y * frame[2][1] + z * frame[2][2];
            image.setRGB(col, row, faces[f].getRGB((int) clamp((fu + 1) / 2 * SIZE, 0, SIZE - 1), (int) clamp((1 - fv) / 2 * SIZE, 0, SIZE - 1)));
        }
        return image;
    }

    private JupiterTexturePainter() {}
}
