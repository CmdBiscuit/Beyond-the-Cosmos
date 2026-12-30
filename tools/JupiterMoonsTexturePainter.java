import com.beyondthecosmos.world.JupiterMoonLandforms;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.ImageOutputStream;

/** Artwork for Jupiter's four big moons, reproducible: every run paints the same. */
public final class JupiterMoonsTexturePainter {
    private static final int W = JupiterMoonLandforms.W, H = JupiterMoonLandforms.H, FACE = 256;
    private static final double[][][] FRAMES = {
            {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{-1, 0, 0}, {0, -1, 0}, {0, 0, 1}}, {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}},
            {{1, 0, 0}, {0, 0, 1}, {0, -1, 0}}, {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}};
    private static final String[] FACES = {"top", "east", "bottom", "west", "south", "north"};

    interface Look { int colour(double tone, double a, double b); }

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path assets = root.resolve("src/main/resources/assets/beyondthecosmos/textures/environment");
        Path realistic = assets.resolve("realistic"), usgs = root.resolve("art/usgs-galilean");
        Files.createDirectories(realistic);
        List<String> names = new ArrayList<>();
        List<BufferedImage> maps = new ArrayList<>();
        List<BufferedImage[]> faces = new ArrayList<>();
        for (String name : new String[] {"io", "europa", "ganymede", "callisto"}) {
            long start = System.nanoTime();
            Field field = switch (name) {
                case "io" -> io();
                case "europa" -> europa();
                case "ganymede" -> ganymede();
                default -> callisto();
            };
            BufferedImage[] painted = field.cubeFaces();
            write(assets, name, painted);
            Path mosaic = usgs.resolve(name + ".jpg");
            BufferedImage map = Files.exists(mosaic) ? fromMosaic(field, mosaic) : field.map();
            writeJpeg(map, realistic.resolve(name + ".jpg"));
            names.add(name); maps.add(map); faces.add(painted);
            System.out.println("Painted " + name + ": six 256 px faces (" + colours(painted) + " colours), and its 4096 x 2048 map "
                    + (Files.exists(mosaic) ? "from " + root.relativize(mosaic) : "from the painted ground (no mosaic in art/usgs-galilean)")
                    + ", in " + (System.nanoTime() - start) / 1_000_000_000 + " s");
        }
        sheet(root.resolve("art/jupiter-moons-sheet.png"), names, maps, faces);
    }
    private static void write(Path assets, String name, BufferedImage[] faces) throws IOException {
        for (int f = 0; f < 6; f++) {
            ImageIO.write(faces[f], "png", assets.resolve(name + "_" + FACES[f] + ".png").toFile());
            if (f == 5) ImageIO.write(faces[f], "png", assets.resolve(name + ".png").toFile());
        }
    }
    private static int colours(BufferedImage[] faces) {
        java.util.Set<Integer> used = new java.util.HashSet<>();
        for (BufferedImage face : faces) for (int y = 0; y < face.getHeight(); y++) for (int x = 0; x < face.getWidth(); x++) used.add(face.getRGB(x, y));
        return used.size();
    }

    private static double west(double degrees) { return -degrees; }

    private static Field io() {
        return new Field("io", 0.0, 9, (t, a, b) -> {
            int plain = mix(0xB98E2C, 0xF1DF86, Math.min(1, t));
            if (t > 1) plain = mix(plain, 0xFBF6E0, Math.min(1, (t - 1) * 1.6));
            int rust = mix(0x7C3520, 0xC2602C, Math.min(1, t));
            return mix(mix(plain, rust, Math.clamp(a, 0, 1)), 0x1C1611, Math.clamp(b, 0, 1));
        });
    }
    private static Field europa() {
        return new Field("europa", 0.10, 9, (t, a, b) -> {
            int ice = mix(0xBDB199, 0xF6F2E8, Math.min(1, t));
            if (t > 1) ice = mix(ice, 0xFFFFFF, Math.min(1, (t - 1) * 0.8));
            return mix(ice, mix(0x6A3D28, 0xB07C54, Math.min(1, t)), Math.clamp(a, 0, 1));
        });
    }
    private static Field ganymede() {
        return new Field("ganymede", 0.28, 9, (t, a, b) -> {
            int pale = mix(0x6A6258, 0xCDC4B2, Math.min(1, t)), dark = mix(0x2C2622, 0x7C6E5E, Math.min(1, t));
            int ground = mix(pale, dark, Math.clamp(a, 0, 1));
            return t > 1 ? mix(ground, 0xFBFAF6, Math.min(1, (t - 1) * 0.9)) : ground;
        });
    }
    private static Field callisto() {
        return new Field("callisto", 0.26, 9, (t, a, b) -> {
            int ground = mix(0x241D17, 0x8E7C66, Math.min(1, t));
            return t > 1 ? mix(ground, 0xEFE8DA, Math.min(1, (t - 1) * 1.1)) : ground;
        });
    }

    static final class Field {
        final String name;
        final double shade;
        final int steps;
        final Look look;
        final float[] height = new float[W * H], tone = new float[W * H], a = new float[W * H], b = new float[W * H];

        Field(String name, double shade, int steps, Look look) {
            this.name = name; this.shade = shade; this.steps = steps; this.look = look;
            var moon = JupiterMoonLandforms.of(name);
            java.util.stream.IntStream.range(0, H).parallel().forEach(r -> {
                var paint = new JupiterMoonLandforms.Paint();
                for (int c = 0; c < W; c++) {
                    JupiterMoonLandforms.paintPixel(moon, r, c, paint);
                    int i = r * W + c;
                    height[i] = paint.height; tone[i] = paint.tone; a[i] = paint.a; b[i] = paint.b;
                }
            });
        }

        BufferedImage[] cubeFaces() {
            var faces = new BufferedImage[6];
            double step = 2.0 / FACE;
            for (int f = 0; f < 6; f++) {
                int[] pixels = new int[FACE * FACE];
                for (int row = 0; row < FACE; row++) for (int col = 0; col < FACE; col++) {
                    double u = 2 * (col + 0.5) / FACE - 1, v = 1 - 2 * (row + 0.5) / FACE;
                    double[] p = point(f, u, v);
                    double t = 0, second = 0, third = 0;
                    for (int m = 0; m < 4; m++) for (int n = 0; n < 4; n++) {
                        int i = index(point(f, u + step * ((m + 0.5) / 4 - 0.5), v + step * ((n + 0.5) / 4 - 0.5)));
                        t += tone[i] / 16; second += a[i] / 16; third += b[i] / 16;
                    }
                    double shaded = 0;
                    if (shade > 0) {
                        double h = heightAt(p), cosLat = Math.max(0.08, Math.hypot(p[0], p[2]));
                        double[] east = {p[2] / cosLat * step, 0, -p[0] / cosLat * step};
                        double[] north = {-p[1] * p[0] / cosLat * step, cosLat * step, -p[1] * p[2] / cosLat * step};
                        double slope = (heightAt(moved(p, east)) - h) * -0.6 + (heightAt(moved(p, north)) - h) * 0.6;
                        shaded = Math.floor(Math.clamp(slope * 9, -1, 1) * 3) / 3;
                    }
                    t = Math.floor(Math.clamp(t, 0, 1.6) * steps) / steps;
                    second = Math.floor(Math.clamp(second, 0, 1) * 5 + 0.5) / 5;
                    third = Math.floor(Math.clamp(third, 0, 1) * 4 + 0.5) / 4;
                    pixels[row * FACE + col] = scale(look.colour(t, second, third), 1 + shaded * shade);
                }
                tidy(pixels);
                faces[f] = new BufferedImage(FACE, FACE, BufferedImage.TYPE_INT_RGB);
                faces[f].setRGB(0, 0, FACE, FACE, pixels, 0, FACE);
            }
            return faces;
        }
        private static void tidy(int[] pixels) {
            int[] from = pixels.clone();
            for (int row = 0; row < FACE; row++) for (int col = 0; col < FACE; col++) {
                int own = from[row * FACE + col];
                int[] near = {from[row * FACE + Math.max(0, col - 1)], from[row * FACE + Math.min(FACE - 1, col + 1)],
                        from[Math.max(0, row - 1) * FACE + col], from[Math.min(FACE - 1, row + 1) * FACE + col]};
                boolean alone = true;
                for (int colour : near) if (colour == own) { alone = false; break; }
                if (!alone) continue;
                int best = near[0], most = 0;
                for (int colour : near) {
                    int count = 0;
                    for (int other : near) if (other == colour) count++;
                    if (count > most) { most = count; best = colour; }
                }
                pixels[row * FACE + col] = best;
            }
        }
        BufferedImage map() {
            var image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            int[] line = new int[W];
            for (int r = 0; r < H; r++) {
                for (int c = 0; c < W; c++) {
                    int i = r * W + c;
                    double slope = shade == 0 ? 0 : (height[r * W + Math.floorMod(c + 1, W)] - height[r * W + Math.floorMod(c - 1, W)]) * -0.5
                            + (height[Math.max(0, r - 1) * W + c] - height[Math.min(H - 1, r + 1) * W + c]) * 0.5;
                    line[c] = scale(look.colour(tone[i], a[i], b[i]), 1 + Math.clamp(slope * 5, -1, 1) * shade * 1.1);
                }
                image.setRGB(0, r, W, 1, line, 0, W);
            }
            return image;
        }
        private static double[] moved(double[] p, double[] by) { return normalize(new double[] {p[0] + by[0], p[1] + by[1], p[2] + by[2]}); }
        private double heightAt(double[] p) {
            double lat = Math.toDegrees(Math.asin(Math.clamp(p[1], -1, 1))), lon = Math.toDegrees(Math.atan2(-p[2], p[0]));
            double y = Math.clamp((90 - lat) / 180 * H - 0.5, 0, H - 1.001), x = (lon + 180) / 360 * W - 0.5;
            int r = (int) Math.floor(y), c = (int) Math.floor(x);
            double fy = y - r, fx = x - c;
            int c0 = Math.floorMod(c, W), c1 = Math.floorMod(c + 1, W), r1 = Math.min(H - 1, r + 1);
            return lerp(fy, lerp(fx, height[r * W + c0], height[r * W + c1]), lerp(fx, height[r1 * W + c0], height[r1 * W + c1]));
        }
    }
    private static int index(double[] p) {
        double lat = Math.toDegrees(Math.asin(Math.clamp(p[1], -1, 1))), lon = Math.toDegrees(Math.atan2(-p[2], p[0]));
        int r = Math.clamp(row(lat), 0, H - 1), c = Math.floorMod((int) Math.floor((lon + 180) / 360 * W), W);
        return r * W + c;
    }

    private static BufferedImage fromMosaic(Field field, Path file) throws IOException {
        BufferedImage source = ImageIO.read(file.toFile());
        if (source == null) throw new IOException("Not a picture: " + file);
        String name = field.name;
        int sw = source.getWidth(), sh = source.getHeight(), fx = Math.max(1, sw / W), fy = Math.max(1, sh / H);
        int shift = name.equals("io") ? 0 : W / 2;
        float[] red = new float[W * H], green = new float[W * H], blue = new float[W * H], gap = new float[W * H];
        Raster raster = source.getRaster();
        int bands = raster.getNumBands();
        int[] line = new int[sw * bands];
        for (int r = 0; r < H; r++) {
            for (int dy = 0; dy < fy; dy++) {
                raster.getPixels(0, Math.min(sh - 1, r * fy + dy), sw, 1, line);
                for (int c = 0; c < W; c++) {
                    int from = Math.floorMod(c + shift, W) * fx, i = r * W + c;
                    for (int dx = 0; dx < fx; dx++) {
                        int at = Math.clamp(from + dx, 1, sw - 1) * bands;
                        red[i] += line[at]; green[i] += line[at + Math.min(1, bands - 1)]; blue[i] += line[at + Math.min(2, bands - 1)];
                    }
                }
            }
        }
        float per = 1f / (fx * fy * 255);
        for (int i = 0; i < W * H; i++) {
            red[i] *= per; green[i] *= per; blue[i] *= per;
            if (Math.max(red[i], Math.max(green[i], blue[i])) < 0.035f) gap[i] = 1;
        }
        soften(name, red, green, blue, gap);
        double[] caps = switch (name) {
            case "io" -> new double[] {84, 89, 84, 89};
            case "europa" -> new double[] {78, 85, 72, 80};
            case "ganymede" -> new double[] {72, 81, 72, 80};
            default -> new double[] {76, 84, 70, 79};
        };
        gap = blurred(gap, 10);
        for (int i = 0; i < W * H; i++) gap[i] = gap[i] > 0.02f ? 1 : 0;
        gap = blurred(blurred(gap, 16), 16);
        float[] painted = new float[W * H * 3];
        BufferedImage ground = field.map();
        int[] row = new int[W];
        for (int r = 0; r < H; r++) {
            ground.getRGB(0, r, W, 1, row, 0, W);
            for (int c = 0; c < W; c++) {
                painted[(r * W + c) * 3] = ((row[c] >> 16) & 255) / 255f; painted[(r * W + c) * 3 + 1] = ((row[c] >> 8) & 255) / 255f; painted[(r * W + c) * 3 + 2] = (row[c] & 255) / 255f;
            }
        }
        float[] grey = new float[W * H];
        for (int i = 0; i < W * H; i++) grey[i] = (red[i] + green[i] + blue[i]) / 3;
        double low = level(grey, gap, 0.01), high = level(grey, gap, 0.995);
        float[] wide = name.equals("europa") ? blurred(blurred(grey, 36), 36) : null;
        double wideLow = wide == null ? 0 : level(wide, gap, 0.05), wideHigh = wide == null ? 1 : level(wide, gap, 0.95);
        for (int i = 0; i < W * H; i++) {
            double t = Math.clamp((grey[i] - low) / (high - low), 0, 1);
            int colour;
            switch (name) {
                case "europa" -> {
                    double stained = smooth(0.70, 0.25, (wide[i] - wideLow) / (wideHigh - wideLow));
                    int ice = mix(0x9E8E76, 0xF8F5EE, Math.pow(t, 0.8)), brown = mix(0x5E3824, 0xD0A882, t);
                    colour = mix(ice, brown, Math.clamp(0.70 * stained + 0.55 * smooth(0.55, 0.15, t), 0, 1));
                }
                case "callisto" -> colour = t < 0.72 ? mix(0x1E1813, 0x8E7C66, Math.pow(t / 0.72, 0.85)) : mix(0x8E7C66, 0xF2ECDF, (t - 0.72) / 0.28);
                case "ganymede" -> colour = rgb(red[i] * 1.12, green[i] * 1.10, blue[i] * 1.06);
                default -> colour = rgb(red[i] * 1.06, green[i] * 1.04, blue[i] * 0.98);
            }
            red[i] = ((colour >> 16) & 255) / 255f; green[i] = ((colour >> 8) & 255) / 255f; blue[i] = (colour & 255) / 255f;
        }
        double[][] gain = new double[2][3];
        boolean tinted = name.equals("europa") || name.equals("callisto");
        for (int cap = 0; cap < 2; cap++) {
            double from = caps[cap * 2];
            double[] mosaic = new double[3], own = new double[3];
            int r0 = row(cap == 0 ? from : -(from - 12)), r1 = row(cap == 0 ? from - 12 : -from);
            for (int r = r0; r <= r1; r++) for (int c = 0; c < W; c += 2) {
                int i = r * W + c;
                if (gap[i] > 0.01f) continue;
                mosaic[0] += red[i]; mosaic[1] += green[i]; mosaic[2] += blue[i];
                for (int k = 0; k < 3; k++) own[k] += painted[i * 3 + k];
            }
            double all = (own[0] + own[1] + own[2]) > 0 ? Math.clamp((mosaic[0] + mosaic[1] + mosaic[2]) / (own[0] + own[1] + own[2]), 0.5, 2.0) : 1;
            for (int k = 0; k < 3; k++) gain[cap][k] = tinted && own[k] > 0 ? Math.clamp(mosaic[k] / own[k], 0.5, 2.0) : all;
        }
        var image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int r = 0; r < H; r++) {
            double lat = 90 - (r + 0.5) / H * 180;
            int cap = lat > 0 ? 0 : 1;
            double[] g = gain[cap];
            for (int c = 0; c < W; c++) {
                int i = r * W + c;
                double from = caps[cap * 2], whole = caps[cap * 2 + 1];
                if (name.equals("europa") && cap == 1) {
                    double streaked = smooth(2560, 2710, c) * (1 - smooth(3910, 4060, c));
                    from = lerp(streaked, from, 54); whole = lerp(streaked, whole, 64);
                }
                double share = Math.max(smooth(from, whole, Math.abs(lat)), smooth(0.02, 0.5, gap[i]));
                row[c] = rgb(lerp(share, red[i], painted[i * 3] * g[0]), lerp(share, green[i], painted[i * 3 + 1] * g[1]), lerp(share, blue[i], painted[i * 3 + 2] * g[2]));
            }
            image.setRGB(0, r, W, 1, row, 0, W);
        }
        return image;
    }

    private static final java.util.Map<String, int[][]> SEAMS = java.util.Map.of(
            "callisto", new int[][] {
                    {2592, 200, 2592, 1780},
                    {3006, 200, 3006, 1780},
                    {1300, 1532, 1993, 1530, 1993, 1750, 2057, 1821}},
            "europa", new int[][] {
                    {305, 60, 305, 310, 482, 310, 482, 1800},
                    {765, 188, 1050, 186, 1150, 250, 1200, 330, 1218, 420, 1226, 520, 1232, 700, 1240, 900, 1244, 1100, 1243, 1250,
                            1238, 1350, 1225, 1450, 1210, 1540, 1195, 1600, 1150, 1680, 1070, 1750, 980, 1810, 890, 1850, 770, 1880, 670, 1900},
                    {860, 550, 950, 610, 1020, 670, 1040, 760, 1062, 900, 1070, 1100, 1072, 1280, 1050, 1400, 1010, 1510, 960, 1580,
                            900, 1630, 820, 1690, 740, 1725},
                    {2142, 858, 2392, 858, 2392, 1278, 2367, 1286, 2367, 1542, 2142, 1542},
                    {2413, 925, 2558, 925, 2558, 1025, 2413, 1025, 2413, 925},
                    {2562, 700, 2562, 1600, 3330, 1600}});
    private static final int SEAM_REACH = 160;
    private static final int DETAIL_REACH = 90;

    private static void soften(String name, float[] red, float[] green, float[] blue, float[] gap) {
        int[][] seams = SEAMS.get(name);
        if (seams == null) return;
        float[] lum = new float[W * H], shift = new float[W * H];
        for (int i = 0; i < W * H; i++) lum[i] = (float) Math.log(0.02 + 0.299 * red[i] + 0.587 * green[i] + 0.114 * blue[i]);
        float[] sharp = sharpness(lum), detail = new float[W * H];
        java.util.Arrays.fill(detail, 1);
        List<double[]> found = new ArrayList<>(), band = new ArrayList<>();
        for (int[] seam : seams) softenSeam(seam, lum, sharp, gap, shift, detail, found, band);
        for (int i = 0; i < W * H; i++) {
            if (shift[i] == 0) continue;
            float gain = (float) Math.exp(shift[i]);
            red[i] *= gain; green[i] *= gain; blue[i] *= gain;
        }
        float[] softRed = blurred(red, 2), softGreen = blurred(green, 2), softBlue = blurred(blue, 2);
        for (int i = 0; i < W * H; i++) {
            if (detail[i] == 1) continue;
            red[i] = softRed[i] + (red[i] - softRed[i]) * detail[i];
            green[i] = softGreen[i] + (green[i] - softGreen[i]) * detail[i];
            blue[i] = softBlue[i] + (blue[i] - softBlue[i]) * detail[i];
        }
        float[] r0 = red.clone(), g0 = green.clone(), b0 = blue.clone(), gap0 = gap.clone();
        for (double[] p : band) {
            int i = (int) p[0], c = i % W, r = i / W;
            double t = p[1], b = p[2], nx = p[3], ny = p[4];
            int plus = mapIndex(c + (b + 2) * nx, r + (b + 2) * ny), minus = mapIndex(c - (b + 2) * nx, r - (b + 2) * ny);
            if (plus >= 0 && gap0[plus] != 0) plus = -1;
            if (minus >= 0 && gap0[minus] != 0) minus = -1;
            if (plus < 0 && minus < 0) continue;
            if (plus < 0) plus = minus;
            if (minus < 0) minus = plus;
            double w = smooth(-3, 3, t), keep = gap0[i] != 0 ? 0 : smooth(b - 3, b, Math.abs(t));
            red[i] = (float) lerp(keep, lerp(w, r0[minus], r0[plus]), r0[i]);
            green[i] = (float) lerp(keep, lerp(w, g0[minus], g0[plus]), g0[i]);
            blue[i] = (float) lerp(keep, lerp(w, b0[minus], b0[plus]), b0[i]);
            gap[i] = 0;
        }
        String debug = System.getProperty("seams.debug");
        if (debug != null) writeSeamPicture(Path.of(debug, name + "-seams.png"), red, green, blue, found);
    }
    private static float[] sharpness(float[] lum) {
        float[] local = blurred(lum, 2), energy = new float[W * H];
        for (int i = 0; i < W * H; i++) { float d = lum[i] - local[i]; energy[i] = d * d; }
        float[] spread = blurred(energy, 4);
        for (int i = 0; i < W * H; i++) spread[i] = (float) Math.log(1e-5 + spread[i]);
        return spread;
    }
    private static void softenSeam(int[] points, float[] lum, float[] sharp, float[] gap, float[] shift, float[] detail, List<double[]> found, List<double[]> band) {
        List<double[]> along = new ArrayList<>();
        for (int k = 0; k + 3 < points.length; k += 2) {
            double ax = points[k], ay = points[k + 1], bx = points[k + 2], by = points[k + 3];
            double length = Math.hypot(bx - ax, by - ay), tx = (bx - ax) / length, ty = (by - ay) / length;
            for (double d = 0; d < length; d += 4) along.add(new double[] {ax + tx * d, ay + ty * d, tx, ty});
        }
        int n = along.size();
        if (n < 3) return;
        double[] offset = new double[n];
        for (int k = 0; k < n; k++) {
            double[] s = along.get(k);
            double best = 0;
            for (int o = -32; o <= 32; o++) {
                double cx = s[0] - o * s[3], cy = s[1] + o * s[2];
                double light = stepAcross(lum, gap, cx, cy, s[2], s[3], 24, 2, 14), sharper = stepAcross(sharp, gap, cx, cy, s[2], s[3], 24, 2, 14);
                if (Double.isNaN(light) || Double.isNaN(sharper)) continue;
                double score = Math.abs(light) / 0.04 + Math.abs(sharper) / 0.5;
                if (score > best) { best = score; offset[k] = o; }
            }
        }
        offset = runningMean(runningMedian(offset, 4), 2);
        double[] step = new double[n], sharper = new double[n], x = new double[n], y = new double[n], half = new double[n];
        for (int k = 0; k < n; k++) {
            double[] s = along.get(k);
            x[k] = s[0] - offset[k] * s[3];
            y[k] = s[1] + offset[k] * s[2];
            double d = stepAcross(lum, gap, x[k], y[k], s[2], s[3], 40, 3, 40), e = stepAcross(sharp, gap, x[k], y[k], s[2], s[3], 40, 6, 40);
            step[k] = Double.isNaN(d) ? 0 : d;
            sharper[k] = Double.isNaN(e) ? 0 : e;
            half[k] = Math.clamp(ragged(lum, sharp, gap, x[k], y[k], s[2], s[3]) + 3, 4, 24);
        }
        step = runningMean(runningMedian(step, 12), 5);
        sharper = runningMean(runningMedian(sharper, 12), 5);
        half = runningMean(runningMax(half, 3), 2);
        for (int k = 0; k < n; k++) {
            double ends = smooth(0, 10, Math.min(k, n - 1 - k));
            step[k] *= ends;
            sharper[k] *= ends;
            found.add(new double[] {x[k], y[k], step[k]});
        }
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (int k = 0; k < n; k++) { minX = Math.min(minX, x[k]); maxX = Math.max(maxX, x[k]); minY = Math.min(minY, y[k]); maxY = Math.max(maxY, y[k]); }
        int r0 = Math.max(0, (int) (minY - SEAM_REACH)), r1 = Math.min(H - 1, (int) (maxY + SEAM_REACH));
        int c0 = (int) Math.floor(minX - SEAM_REACH), c1 = (int) Math.ceil(maxX + SEAM_REACH);
        for (int r = r0; r <= r1; r++) for (int c = c0; c <= c1; c++) {
            int nearest = -1; double best = Double.MAX_VALUE;
            for (int k = 0; k < n; k++) {
                double dx = c - x[k], dy = r - y[k], d = dx * dx + dy * dy;
                if (d < best) { best = d; nearest = k; }
            }
            if (best >= (double) SEAM_REACH * SEAM_REACH) continue;
            double[] s = along.get(nearest);
            double dx = c - x[nearest], dy = r - y[nearest];
            double across = -dx * s[3] + dy * s[2], lengthwise = dx * s[2] + dy * s[3];
            if ((nearest == 0 || nearest == n - 1) && Math.abs(lengthwise) > 4) continue;
            int i = r * W + Math.floorMod(c, W);
            double fade = 1 - smooth(0, SEAM_REACH, Math.abs(across));
            shift[i] += (float) (-Math.signum(across) * step[nearest] / 2 * fade);
            if (Math.signum(across) == Math.signum(sharper[nearest]) && Math.abs(across) < DETAIL_REACH)
                detail[i] *= (float) Math.exp(-0.5 * Math.abs(sharper[nearest]) * (1 - smooth(0, DETAIL_REACH, Math.abs(across))));
            if (Math.abs(across) < half[nearest] && nearest > 2 && nearest < n - 3) band.add(new double[] {i, across, half[nearest], -s[3], s[2]});
        }
    }
    private static double ragged(float[] lum, float[] sharp, float[] gap, double cx, double cy, double tx, double ty) {
        double nx = -ty, ny = tx;
        float[] all = new float[49 * 5], plusSharp = new float[17 * 5], minusSharp = new float[17 * 5];
        int count = 0, ps = 0, ms = 0;
        for (int t = -24; t <= 24; t++) for (int a = -4; a <= 4; a += 2) {
            int i = mapIndex(cx + a * tx + t * nx, cy + a * ty + t * ny);
            if (i < 0 || gap[i] != 0) continue;
            all[count++] = lum[i];
            if (t >= 8) plusSharp[ps++] = sharp[i];
            if (t <= -8) minusSharp[ms++] = sharp[i];
        }
        if (count < 20 || ps < 10 || ms < 10) return 0;
        double middle = median(all, count), smoothest = Math.min(median(plusSharp, ps), median(minusSharp, ms)), extent = 0;
        for (int side = -1; side <= 1; side += 2) {
            int clean = 0;
            for (int t = 0; t <= 21 && clean < 3; t++) {
                boolean bad = false;
                for (int a = -4; a <= 4 && !bad; a += 2) {
                    int i = mapIndex(cx + a * tx + side * t * nx, cy + a * ty + side * t * ny);
                    bad = i >= 0 && (gap[i] != 0 || lum[i] < middle - 0.5 || sharp[i] < smoothest - 1.2);
                }
                if (bad) { clean = 0; extent = Math.max(extent, t); } else clean++;
            }
        }
        return extent;
    }
    private static double stepAcross(float[] lum, float[] gap, double cx, double cy, double tx, double ty, int reach, int from, int to) {
        double nx = -ty, ny = tx;
        int most = (reach + 1) * ((to - from) / 2 + 1) + 4;
        float[] plus = new float[most], minus = new float[most];
        int p = 0, m = 0;
        for (int a = -reach; a <= reach; a += 2) for (int d = from; d <= to; d += 2) {
            int i = mapIndex(cx + a * tx + d * nx, cy + a * ty + d * ny);
            if (i >= 0 && gap[i] == 0) plus[p++] = lum[i];
            i = mapIndex(cx + a * tx - d * nx, cy + a * ty - d * ny);
            if (i >= 0 && gap[i] == 0) minus[m++] = lum[i];
        }
        int count = (reach + 1) * ((to - from) / 2 + 1);
        if (p < count / 3 || m < count / 3) return Double.NaN;
        return median(plus, p) - median(minus, m);
    }
    private static int mapIndex(double x, double y) {
        int r = (int) Math.round(y);
        return r < 0 || r >= H ? -1 : r * W + Math.floorMod((int) Math.round(x), W);
    }
    private static double median(float[] values, int count) {
        float[] copy = java.util.Arrays.copyOf(values, count);
        java.util.Arrays.sort(copy);
        return count % 2 == 1 ? copy[count / 2] : (copy[count / 2 - 1] + copy[count / 2]) / 2.0;
    }
    private static double[] runningMedian(double[] values, int radius) {
        double[] out = new double[values.length];
        for (int k = 0; k < values.length; k++) {
            int a = Math.max(0, k - radius), b = Math.min(values.length - 1, k + radius);
            double[] part = java.util.Arrays.copyOfRange(values, a, b + 1);
            java.util.Arrays.sort(part);
            out[k] = part[part.length / 2];
        }
        return out;
    }
    private static double[] runningMax(double[] values, int radius) {
        double[] out = new double[values.length];
        for (int k = 0; k < values.length; k++) {
            double most = -Double.MAX_VALUE;
            for (int j = Math.max(0, k - radius); j <= Math.min(values.length - 1, k + radius); j++) most = Math.max(most, values[j]);
            out[k] = most;
        }
        return out;
    }
    private static double[] runningMean(double[] values, int radius) {
        double[] out = new double[values.length];
        for (int k = 0; k < values.length; k++) {
            int a = Math.max(0, k - radius), b = Math.min(values.length - 1, k + radius);
            double sum = 0;
            for (int j = a; j <= b; j++) sum += values[j];
            out[k] = sum / (b - a + 1);
        }
        return out;
    }
    private static void writeSeamPicture(Path file, float[] red, float[] green, float[] blue, List<double[]> found) {
        var picture = new BufferedImage(W / 2, H / 2, BufferedImage.TYPE_INT_RGB);
        for (int r = 0; r < H / 2; r++) for (int c = 0; c < W / 2; c++) {
            int i = (r * 2) * W + c * 2;
            int v = (int) Math.round(Math.clamp(Math.pow(0.299 * red[i] + 0.587 * green[i] + 0.114 * blue[i], 0.6), 0, 1) * 255);
            picture.setRGB(c, r, v * 0x010101);
        }
        for (double[] f : found) {
            int c = Math.floorMod((int) Math.round(f[0] / 2), W / 2), r = (int) Math.round(f[1] / 2);
            if (r < 0 || r >= H / 2) continue;
            picture.setRGB(c, r, f[2] > 0 ? 0xFF3030 : 0x3070FF);
        }
        try { ImageIO.write(picture, "png", file.toFile()); } catch (IOException e) { throw new RuntimeException(e); }
    }
    private static int rgb(double r, double g, double b) {
        return ((int) Math.round(Math.clamp(r, 0, 1) * 255) << 16) | ((int) Math.round(Math.clamp(g, 0, 1) * 255) << 8) | (int) Math.round(Math.clamp(b, 0, 1) * 255);
    }
    private static double level(float[] values, float[] gap, double share) {
        int[] counts = new int[1024];
        int total = 0;
        for (int r = H / 6; r < H * 5 / 6; r += 2) for (int c = 0; c < W; c += 2) {
            if (gap[r * W + c] > 0.01f) continue;
            counts[Math.clamp((int) (values[r * W + c] * 1023), 0, 1023)]++; total++;
        }
        int run = 0;
        for (int i = 0; i < 1024; i++) { run += counts[i]; if (run >= share * total) return i / 1023.0; }
        return 1;
    }
    private static float[] blurred(float[] in, int radius) {
        float[] across = new float[W * H], out = new float[W * H];
        for (int r = 0; r < H; r++) {
            double run = 0;
            for (int k = -radius; k <= radius; k++) run += in[r * W + Math.floorMod(k, W)];
            for (int c = 0; c < W; c++) {
                across[r * W + c] = (float) (run / (2 * radius + 1));
                run += in[r * W + Math.floorMod(c + radius + 1, W)] - in[r * W + Math.floorMod(c - radius, W)];
            }
        }
        for (int c = 0; c < W; c++) {
            double run = 0;
            for (int k = -radius; k <= radius; k++) run += across[Math.clamp(k, 0, H - 1) * W + c];
            for (int r = 0; r < H; r++) {
                out[r * W + c] = (float) (run / (2 * radius + 1));
                run += across[Math.clamp(r + radius + 1, 0, H - 1) * W + c] - across[Math.clamp(r - radius, 0, H - 1) * W + c];
            }
        }
        return out;
    }

    private static int row(double lat) { return (int) Math.floor((90 - lat) / 180 * H); }
    private static double[] direction(double lat, double lon) {
        double a = Math.toRadians(lat), b = Math.toRadians(lon);
        return new double[] {Math.cos(a) * Math.cos(b), Math.sin(a), -Math.cos(a) * Math.sin(b)};
    }
    private static double wrap(double degrees) { return degrees - 360 * Math.rint(degrees / 360); }
    private static double smooth(double from, double to, double x) {
        double t = Math.clamp((x - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
    private static double[] cross(double[] a, double[] b) { return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static double[] normalize(double[] a) {
        double length = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        return length < 1.0E-12 ? new double[] {0, 1, 0} : new double[] {a[0] / length, a[1] / length, a[2] / length};
    }
    private static double bearing(double[] centre, double[] d) {
        double[] east = {-centre[2], 0, centre[0]};
        double len = Math.hypot(east[0], east[2]);
        if (len < 1.0E-9) east = new double[] {1, 0, 0}; else { east[0] /= len; east[2] /= len; }
        double[] north = {centre[1] * east[2] - centre[2] * east[1], centre[2] * east[0] - centre[0] * east[2], centre[0] * east[1] - centre[1] * east[0]};
        double x = d[0] * east[0] + d[1] * east[1] + d[2] * east[2], y = d[0] * north[0] + d[1] * north[1] + d[2] * north[2];
        return Math.atan2(y, x);
    }
    private static double[] point(int f, double u, double v) {
        double[][] frame = FRAMES[f];
        double x = frame[1][0] + u * frame[0][0] + v * frame[2][0], y = frame[1][1] + u * frame[0][1] + v * frame[2][1],
                z = frame[1][2] + u * frame[0][2] + v * frame[2][2], length = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / length, y / length, z / length};
    }
    private static double fbm(double x, double y, double z, long seed, int octaves) {
        double sum = 0, weight = 0.5, total = 0;
        for (int o = 0; o < octaves; o++) {
            sum += weight * noise(x, y, z, seed + o * 1013);
            total += weight;
            x *= 2.03; y *= 2.03; z *= 2.03;
            weight *= 0.5;
        }
        return sum / total;
    }
    private static double noise(double x, double y, double z, long seed) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double xf = x - xi, yf = y - yi, zf = z - zi;
        double u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf), w = zf * zf * (3 - 2 * zf);
        double a = lerp(u, hash(xi, yi, zi, seed), hash(xi + 1, yi, zi, seed)), b = lerp(u, hash(xi, yi + 1, zi, seed), hash(xi + 1, yi + 1, zi, seed));
        double c = lerp(u, hash(xi, yi, zi + 1, seed), hash(xi + 1, yi, zi + 1, seed)), e = lerp(u, hash(xi, yi + 1, zi + 1, seed), hash(xi + 1, yi + 1, zi + 1, seed));
        return lerp(w, lerp(v, a, b), lerp(v, c, e));
    }
    private static double hash(int x, int y, int z, long seed) {
        long h = seed * 0x9E3779B97F4A7C15L + x * 0xBF58476D1CE4E5B9L + y * 0x94D049BB133111EBL + z * 0xD6E8FEB86659FD93L;
        h ^= h >>> 31; h *= 0x9E3779B97F4A7C15L; h ^= h >>> 29;
        return (h >>> 11) / (double) (1L << 53);
    }
    private static double lerp(double t, double a, double b) { return a + (b - a) * t; }
    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }
    private static int scale(int colour, double k) {
        int r = (int) Math.clamp(Math.round(((colour >> 16) & 255) * k), 0, 255);
        int g = (int) Math.clamp(Math.round(((colour >> 8) & 255) * k), 0, 255);
        int b = (int) Math.clamp(Math.round((colour & 255) * k), 0, 255);
        return (r << 16) | (g << 8) | b;
    }
    private static void writeJpeg(BufferedImage image, Path to) throws IOException {
        var writer = ImageIO.getImageWritersByFormatName("jpg").next();
        var param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(0.92f);
        try (ImageOutputStream out = ImageIO.createImageOutputStream(to.toFile())) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
    }
    private static void sheet(Path to, List<String> names, List<BufferedImage> maps, List<BufferedImage[]> faces) throws IOException {
        Files.createDirectories(to.getParent());
        int cell = 128, rowHeight = 512 + 30;
        var sheet = new BufferedImage(4 * cell + 2 * 512 + 48, names.size() * rowHeight + 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(12, 14, 18));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        int[][] at = {{1, 1}, {2, 1}, {3, 1}, {0, 1}, {1, 2}, {1, 0}};
        for (int w = 0; w < names.size(); w++) {
            int y = 8 + w * rowHeight;
            g.setColor(new Color(220, 224, 230));
            g.drawString(names.get(w), 8, y + 12);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(maps.get(w), 8, y + 18, 2 * 512, 512, null);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            for (int f = 0; f < 6; f++) g.drawImage(faces.get(w)[f], 2 * 512 + 24 + at[f][0] * cell, y + 18 + at[f][1] * cell, cell, cell, null);
        }
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }
}
