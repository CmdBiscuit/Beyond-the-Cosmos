import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Original, reproducible pixel artwork for Saturn. */
public final class SaturnTexturePainter {
    private static final int SIZE = 256;
    private static final int COLOURS = Integer.getInteger("colours", 56);
    private static final int POLAR_COLOURS = 14;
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
        int[] indexed = null;
        if (COLOURS > 0) {
            indexed = new int[paint.length];
            for (int part = 0; part < 2; part++) {
                int members = 0;
                for (float[] p : paint) if ((int) p[3] == part) members++;
                float[][] own = new float[members][];
                for (int i = 0, j = 0; i < paint.length; i++) if ((int) paint[i][3] == part) own[j++] = paint[i];
                int[] reduced = Palette.reduce(own, part == 0 ? COLOURS - POLAR_COLOURS : POLAR_COLOURS);
                for (int i = 0, j = 0; i < paint.length; i++) if ((int) paint[i][3] == part) indexed[i] = reduced[j++];
            }
            for (int f = 0; f < 6; f++) tidy(indexed, f * SIZE * SIZE);
        }
        var faces = new BufferedImage[6];
        for (int f = 0; f < 6; f++) {
            faces[f] = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
            for (int row = 0; row < SIZE; row++) for (int col = 0; col < SIZE; col++) {
                int i = (f * SIZE + row) * SIZE + col;
                faces[f].setRGB(col, row, indexed != null ? indexed[i] : rgb(paint[i]));
            }
            ImageIO.write(faces[f], "png", environment.resolve("saturn_" + FACES[f] + ".png").toFile());
            if (f == 5) ImageIO.write(faces[f], "png", environment.resolve("saturn.png").toFile());
        }
        BufferedImage ring = ring();
        ImageIO.write(ring, "png", environment.resolve("saturn_ring.png").toFile());
        sheet(root, faces, ring);
        System.out.println("Built six 256px Saturn faces, its ring strip (" + ring.getWidth() + " px) and a contact sheet.");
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
            {90, 34, 40, 56}, {88.8, 40, 48, 66}, {88.2, 168, 172, 162}, {87.3, 108, 120, 132}, {84, 116, 128, 138}, {81, 126, 138, 142},
            {79.3, 140, 148, 144},
            {78.5, 110, 112, 102}, {77.7, 224, 208, 158}, {76.3, 208, 190, 142}, {75.3, 164, 148, 112}, {72.6, 158, 142, 108},
            {71.6, 200, 184, 140}, {68, 210, 194, 148}, {66.5, 204, 186, 140}, {65.6, 178, 158, 116}, {62, 172, 152, 112},
            {61.2, 204, 188, 144}, {57, 214, 198, 152}, {55.6, 206, 188, 142}, {54.8, 184, 164, 122}, {51.5, 180, 160, 118},
            {50.6, 208, 190, 146}, {47.8, 216, 200, 154}, {45, 214, 198, 150}, {44.2, 192, 170, 124}, {40, 186, 164, 118},
            {39.2, 212, 194, 146}, {35, 224, 206, 156}, {31.5, 222, 204, 154}, {30.6, 200, 176, 124}, {26, 194, 168, 116},
            {22, 200, 174, 120}, {20.4, 190, 162, 110},
            {19.4, 226, 208, 156}, {15, 236, 220, 168}, {6, 240, 224, 172}, {2.2, 236, 218, 164}, {1.2, 220, 198, 142},
            {-1.2, 220, 198, 142}, {-2.2, 236, 218, 164}, {-7, 240, 224, 172}, {-15, 234, 216, 164}, {-18.6, 224, 204, 152},
            {-19.6, 188, 160, 108}, {-24, 196, 170, 118}, {-28, 190, 164, 114}, {-30.2, 198, 174, 124}, {-31, 220, 202, 152},
            {-34, 224, 206, 156}, {-37.4, 218, 198, 148}, {-38.2, 194, 172, 126}, {-42, 186, 164, 120}, {-44.6, 190, 168, 124},
            {-45.4, 212, 194, 148}, {-49, 214, 196, 150}, {-52.4, 208, 190, 144}, {-53.2, 182, 162, 122}, {-57, 176, 156, 118},
            {-58, 200, 182, 140}, {-62, 204, 186, 144}, {-63.6, 198, 180, 138}, {-64.4, 170, 150, 116}, {-68.5, 164, 144, 112},
            {-69.5, 188, 170, 134}, {-73, 184, 166, 132},
            {-74.5, 152, 132, 104}, {-80, 136, 116, 96}, {-85, 122, 104, 90}, {-86.7, 112, 96, 86}, {-87.5, 188, 168, 132},
            {-88.5, 70, 58, 56}, {-90, 38, 32, 36}};
    private static final double HEXAGON = 12.4, HEXAGON_TURN = 0;

    private static final double[] PALE = {246, 236, 200}, WISP = {242, 228, 180}, RIBBON = {168, 146, 104}, CAP_PALE = {156, 166, 164},
            CAP_DARK = {92, 104, 122}, HOOD_PALE = {170, 152, 124}, HOOD_DARK = {104, 92, 86};

    private static float[] cloud(double x, double y, double z) {
        double[] at = band(x, y, z);
        double lon = at[0], lat = at[1];
        boolean pole = Math.abs(y) >= Math.max(Math.abs(x), Math.abs(z));
        double ay = Math.max(Math.abs(y), 1e-9), px = x / ay, pz = z / ay;

        double readLat = lat;
        if (pole && y > 0) {
            double away = 90 - lat, angle = Math.atan2(pz, px) + HEXAGON_TURN, sixth = Math.PI / 3;
            double side = Math.cos(Math.PI / 6) / Math.cos(mod(angle, sixth) - Math.PI / 6);
            double six = away / side * 0.955, how = smooth(2.5, 8, away) * smooth(24, 15, away);
            readLat = 90 - (away + how * (six - away));
        }

        double[] wide = round(lon, readLat, 14, 6), mid = round(lon, readLat, 4.2, 2.6);
        double wander = fbm(wide[0], wide[1], wide[2], 201, 2), ripple = fbm(mid[0], mid[1], mid[2], 203, 2);
        double quiet = 1 - smooth(70, 76, Math.abs(readLat));
        double carried = readLat + quiet * (0.55 * wander + 0.4 * ripple);
        double swell = noise(wide[0] * 0.9, 4.4, wide[2] * 0.9, 207);
        double wave = 46.4 + (0.35 + 0.35 * swell) * Math.sin(Math.toRadians(lon * 360 / 15 + 160 * noise(wide[0] * 0.5, 9.7, wide[2] * 0.5, 209)));
        double[] colour = profile(carried);
        double gold = 1 - smooth(73, 77, Math.abs(readLat));
        colour[1] *= 1 - 0.035 * gold;
        colour[2] *= 1 - 0.13 * gold;
        double belt = clamp((208 - luminance(colour)) / 46, 0, 1);

        double strand = noise(carried * 0.9, 0.5, 0.5, 221) * 0.6 + noise(carried * 0.42, 7.5, 0.5, 222) * 0.4;
        double[] far = round(lon, readLat, 16, 1.2), near = round(lon, readLat, 5.0, 1.05);
        double streak = fbm(far[0], far[1] + wander * 1.2, far[2], 223, 2), shorter = fbm(near[0], near[1] + ripple * 1.1, near[2], 225, 2);
        double plain = 1 - smooth(72, 77, Math.abs(readLat));
        shade(colour, 1 + plain * (0.045 + 0.055 * belt) * (strand * 1.3 + streak * 1.3 + shorter * 1.6));
        double[] wisp = round(lon, readLat, 7, 1.6);
        double drift = fbm(wisp[0] + 7, wisp[1] + 0.9 * ripple, wisp[2], 227, 2);
        mix(colour, WISP, plain * (1 - belt) * 0.42 * smooth(0.12, 0.4, drift));
        shade(colour, 1 - plain * belt * 0.06 * smooth(0.16, 0.42, -drift));
        if (!pole) {
            mix(colour, RIBBON, 0.3 * smooth(0.7, 0.2, Math.abs(lat - wave)));
            ovals(colour, lon, lat, -34.6, 60, 13, 4.2, 1.1, PALE, 251);
        } else if (y > 0) northCap(colour, px, pz, readLat);
        else southHood(colour, px, pz, lat);
        return new float[] {(float) colour[0], (float) colour[1], (float) colour[2], carried > 78.1 || carried < -74.2 ? 1 : 0};
    }

    private static void northCap(double[] colour, double px, double pz, double readLat) {
        double in = smooth(78.6, 80.2, readLat) * smooth(88.3, 87.2, readLat);
        if (in <= 0) return;
        double angle = Math.atan2(pz, px), away = 90 - readLat;
        double wound = angle + 0.16 * away;
        double lane = fbm(Math.cos(wound) * 2.2 + 3.1, away * 0.55, Math.sin(wound) * 2.2 + 1.7, 231, 2);
        double fleck = swirl(px * 9, 0.4, pz * 9, 235, 1.4, 2);
        mix(colour, CAP_PALE, in * 0.5 * smooth(0.05, 0.38, lane + 0.35 * fleck));
        mix(colour, CAP_DARK, in * 0.4 * smooth(0.08, 0.4, -lane - 0.25 * fleck));
    }
    private static void southHood(double[] colour, double px, double pz, double lat) {
        double in = smooth(74, 78, -lat) * smooth(88.2, 86.8, -lat);
        if (in <= 0) return;
        double angle = Math.atan2(pz, px), away = 90 + lat, wound = angle - 0.3 * away;
        double arms = Math.sin(3 * wound + 2.2 * fbm(px * 5 + 8.3, 0.5, pz * 5 + 4.9, 241, 2));
        double fleck = swirl(px * 8 + 40, 1.3, pz * 8, 245, 1.4, 2);
        mix(colour, HOOD_PALE, in * 0.5 * smooth(0.15, 0.85, arms + 0.5 * fleck));
        mix(colour, HOOD_DARK, in * 0.38 * smooth(0.15, 0.85, -arms - 0.4 * fleck));
    }

    private static void ovals(double[] under, double lon, double lat, double atLat, double every, double offset, double wide, double high,
                              double[] colour, int seed) {
        if (Math.abs(lat - atLat) > high * 1.5 + 2) return;
        double cell = Math.floor(mod(lon + offset, 360) / every);
        if (hash(cell, seed + 7) < 0.45) return;
        double middle = cell * every - offset + every / 2 + (hash(cell, seed) - 0.5) * every * 0.5, size = 0.8 + 0.45 * hash(cell, seed + 3);
        double e = Math.hypot(wrap(lon - middle) / (wide * size), (lat - atLat - (hash(cell, seed + 5) - 0.5) * 1.2) / (high * size));
        if (e < 1) mix(under, colour, 0.6 * smooth(1, 0.35, e));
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

    static final int RING_TEXELS = 128, RING_FROM = 156, RING_TO = 300;

    static double[] ringAt(double r) {
        double[] c = {150, 132, 110}, b1 = {214, 192, 154}, b = {236, 220, 188}, gap = {140, 124, 106}, a = {218, 206, 182}, f = {224, 214, 200};
        if (r < 1.239) return new double[] {0, 0, 0, 0};
        if (r < 1.527) {
            double depth = 0.05 + 0.07 * smooth(1.239, 1.527, r) + (r > 1.40 ? 0.10 * Math.max(0, Math.sin((r - 1.40) * 150)) : 0);
            if (r > 1.449 && r < 1.4545) depth = 0;
            return new double[] {c[0], c[1], c[2], depth};
        }
        if (r < 1.951) {
            double core = smooth(1.60, 1.70, r) * smooth(1.945, 1.90, r);
            double depth = 0.9 + 2.6 * core + 0.35 * Math.sin(r * 260) * (0.4 + 0.6 * core) + 0.2 * Math.sin(r * 97 + 1);
            double[] colour = mixed(b1, b, smooth(1.55, 1.68, r));
            shade(colour, 1 - 0.05 * (0.5 + 0.5 * Math.sin(r * 173 + 2)));
            return new double[] {colour[0], colour[1], colour[2], Math.max(0.5, depth)};
        }
        if (r < 2.027) {
            if (r < 1.9585) return new double[] {0, 0, 0, 0};
            double depth = 0.07 + 0.05 * Math.max(0, Math.sin((r - 1.95) * 240)) + 0.22 * smooth(2.008, 2.027, r);
            return new double[] {gap[0], gap[1], gap[2], depth};
        }
        if (r < 2.269) {
            if (r > 2.2105 && r < 2.2185) return new double[] {0, 0, 0, 0};
            double depth = 0.95 - 0.4 * smooth(2.03, 2.12, r) + 0.12 * smooth(2.19, 2.26, r) + 0.06 * Math.sin(r * 210);
            double[] colour = a.clone();
            shade(colour, 1 - 0.04 * (0.5 + 0.5 * Math.sin(r * 140)));
            return new double[] {colour[0], colour[1], colour[2], depth};
        }
        if (r > 2.322 && r < 2.330) return new double[] {f[0], f[1], f[2], 0.35};
        return new double[] {0, 0, 0, 0};
    }

    private static BufferedImage ring() {
        int n = RING_TO - RING_FROM;
        float[][] paint = new float[n][];
        double[] cover = new double[n];
        for (int i = 0; i < n; i++) {
            double red = 0, green = 0, blue = 0, hidden = 0, weight = 0;
            for (int k = 0; k < 8; k++) {
                double[] at = ringAt((RING_FROM + i + (k + 0.5) / 8) / RING_TEXELS);
                double hides = 1 - Math.exp(-at[3]);
                red += at[0] * hides; green += at[1] * hides; blue += at[2] * hides;
                weight += hides; hidden += hides / 8;
            }
            paint[i] = weight > 0 ? new float[] {(float) (red / weight), (float) (green / weight), (float) (blue / weight)} : new float[] {0, 0, 0};
            cover[i] = hidden;
        }
        int held = 0;
        for (double c : cover) if (c > 0.004) held++;
        float[][] solid = new float[held][];
        for (int i = 0, j = 0; i < n; i++) if (cover[i] > 0.004) solid[j++] = paint[i];
        int[] reduced = Palette.reduce(solid, Math.min(12, held));
        var strip = new BufferedImage(n, 1, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0, j = 0; i < n; i++) {
            if (cover[i] <= 0.004) { strip.setRGB(i, 0, 0); continue; }
            int alpha = (int) Math.round(Math.max(1, Math.round(cover[i] * 16)) * 255 / 16.0);
            strip.setRGB(i, 0, (alpha << 24) | (reduced[j++] & 0xFFFFFF));
        }
        return strip;
    }

    private static void shade(double[] c, double by) { for (int i = 0; i < 3; i++) c[i] = clamp(c[i] * by, 0, 255); }
    private static void mix(double[] c, double[] to, double share) { for (int i = 0; i < 3; i++) c[i] += (to[i] - c[i]) * clamp(share, 0, 1); }
    private static double[] mixed(double[] a, double[] b, double share) { double[] c = a.clone(); mix(c, b, share); return c; }
    private static double luminance(double[] c) { return 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]; }
    private static int rgb(float[] c) { return new Color(Math.round(c[0]), Math.round(c[1]), Math.round(c[2])).getRGB(); }
    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
    private static double mod(double v, double by) { return v - by * Math.floor(v / by); }
    private static double wrap(double degrees) { return mod(degrees + 180, 360) - 180; }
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
            double[] even = new double[paint.length];
            java.util.Arrays.fill(even, 1);
            return reduce(paint, even, count);
        }
        static int[] reduce(float[][] paint, double[] counts, int count) {
            int n = paint.length;
            Integer[] order = new Integer[n];
            for (int i = 0; i < n; i++) order[i] = i;
            java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(i -> 0.3 * paint[i][0] + 0.59 * paint[i][1] + 0.11 * paint[i][2] + 0.2 * (paint[i][0] - paint[i][2])));
            double[][] centre = new double[count][3];
            double all = 0, gone = 0;
            for (double w : counts) all += w;
            for (int i = 0, k = 0; i < n && k < count; i++) {
                gone += counts[order[i]];
                while (k < count && gone >= (k + 0.5) * all / count) { for (int c = 0; c < 3; c++) centre[k][c] = paint[order[i]][c]; k++; }
            }
            int[] group = new int[n];
            for (int pass = 0; pass < 24; pass++) {
                double[][] sum = new double[count][3];
                double[] members = new double[count];
                for (int i = 0; i < n; i++) {
                    int best = 0;
                    double least = Double.MAX_VALUE;
                    for (int k = 0; k < count; k++) {
                        double d = apart(paint[i], centre[k]);
                        if (d < least) { least = d; best = k; }
                    }
                    group[i] = best;
                    members[best] += counts[i];
                    for (int c = 0; c < 3; c++) sum[best][c] += paint[i][c] * counts[i];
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

    private static void sheet(Path root, BufferedImage[] faces, BufferedImage ring) throws IOException {
        int foot = 96;
        var sheet = new BufferedImage(SIZE * 4, SIZE * 3 + foot, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(8, 8, 12));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        int[] row = {4, 1, 5, 3};
        for (int i = 0; i < 4; i++) g.drawImage(upright(faces, row[i]), i * SIZE, SIZE, null);
        g.drawImage(upright(faces, 0), 2 * SIZE, 0, null);
        g.drawImage(upright(faces, 2), 2 * SIZE, 2 * SIZE, null);
        g.dispose();
        int n = ring.getWidth(), wide = 6, left = (sheet.getWidth() - n * wide) / 2;
        for (int i = 0; i < n; i++) {
            int argb = ring.getRGB(i, 0), alpha = argb >>> 24;
            for (int y = 0; y < 72; y++) for (int x = 0; x < wide; x++) {
                int px = left + i * wide + x, py = SIZE * 3 + 12 + y;
                int under = y < 36 ? 0x08080C : (((px / 6) + (py / 6)) % 2 == 0 ? 0x3A3A44 : 0x24242C);
                int red = ((argb >> 16 & 255) * alpha + (under >> 16 & 255) * (255 - alpha)) / 255, green = ((argb >> 8 & 255) * alpha + (under >> 8 & 255) * (255 - alpha)) / 255,
                        blue = ((argb & 255) * alpha + (under & 255) * (255 - alpha)) / 255;
                sheet.setRGB(px, py, red << 16 | green << 8 | blue);
            }
        }
        Files.createDirectories(root.resolve("art"));
        ImageIO.write(sheet, "png", root.resolve("art/saturn-face-sheet.png").toFile());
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

    private SaturnTexturePainter() {}
}
