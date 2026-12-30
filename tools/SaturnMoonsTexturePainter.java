import com.beyondthecosmos.world.IcyMoonLandforms;
import com.beyondthecosmos.world.IcyMoonLandforms.Crater;
import com.beyondthecosmos.world.IcyMoonLandforms.Line;
import com.beyondthecosmos.world.IcyMoonLandforms.Moon;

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

/** Artwork for Saturn's four big moons, reproducible: every run paints the same. */
public final class SaturnMoonsTexturePainter {
    private static final int W = 4096, H = 2048, FACE = 256;
    private static final double RELIEF = 0.5;
    private static final double[][][] FRAMES = {
            {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{-1, 0, 0}, {0, -1, 0}, {0, 0, 1}}, {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}},
            {{1, 0, 0}, {0, 0, 1}, {0, -1, 0}}, {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}};
    private static final String[] FACES = {"top", "east", "bottom", "west", "south", "north"};

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path assets = root.resolve("src/main/resources/assets/beyondthecosmos/textures/environment");
        Path realistic = assets.resolve("realistic"), nasa = root.resolve("art/nasa-cassini");
        Files.createDirectories(realistic);
        List<String> names = new ArrayList<>();
        List<BufferedImage> maps = new ArrayList<>();
        List<BufferedImage[]> faces = new ArrayList<>();

        BufferedImage titanMap = titanMap();
        writeJpeg(titanMap, realistic.resolve("titan.jpg"));
        BufferedImage[] titanFaces = titanFaces();
        write(assets, "titan", titanFaces);
        names.add("titan"); maps.add(titanMap); faces.add(titanFaces);
        System.out.println("Painted titan: a " + titanMap.getWidth() + " x " + titanMap.getHeight() + " map of its haze and six 256 px faces (" + colours(titanFaces) + " colours on the faces)");

        Moon[] icy = {IcyMoonLandforms.RHEA, IcyMoonLandforms.IAPETUS, IcyMoonLandforms.DIONE};
        String[] mosaic = {"PIA14928.jpg", "PIA11116.jpg", "PIA12814.jpg"};
        for (int m = 0; m < icy.length; m++) {
            Moon moon = icy[m];
            var field = new Field(moon);
            BufferedImage[] painted = field.cubeFaces();
            write(assets, moon.name, painted);
            float[] grey = moon.name.equals("iapetus") ? grey(nasa.resolve(mosaic[m]), 240, 203, 5760, 2880) : grey(nasa.resolve(mosaic[m]), 0, 0, -1, -1);
            BufferedImage map = moon.name.equals("iapetus") ? iapetusMap(grey) : icyMap(grey, moon);
            writeJpeg(map, realistic.resolve(moon.name + ".jpg"));
            names.add(moon.name); maps.add(map); faces.add(painted);
            System.out.println("Painted " + moon.name + ": six 256 px faces (" + colours(painted) + " colours), and its 4096 x 2048 map from " + mosaic[m]);
        }
        sheet(root.resolve("art/saturn-moons-sheet.png"), names, maps, faces);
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

    private static final int TITAN_DARK = 0xA06C2C, TITAN_BRIGHT = 0xE9BE6E;
    private static double haze(double lat) {
        double t = 0.66;
        t -= 0.10 * smooth(-6, 12, lat);
        t -= 0.22 * smooth(54, 70, lat);
        t += 0.04 * smooth(-40, -75, lat);
        t += 0.018 * Math.sin(Math.toRadians(lat * 8));
        return t;
    }
    private static BufferedImage titanMap() {
        int w = 2048, h = 1024;
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int r = 0; r < h; r++) {
            double lat = 90 - (r + 0.5) / h * 180;
            for (int c = 0; c < w; c++) {
                double[] d = direction(lat, (c + 0.5) / w * 360 - 180);
                double streak = fbm(d[0] * 2.2, d[1] * 14, d[2] * 2.2, 2005L, 4) - 0.5;
                image.setRGB(c, r, mix(TITAN_DARK, TITAN_BRIGHT, Math.clamp(haze(lat) + streak * 0.035, 0, 1)));
            }
        }
        return image;
    }
    private static BufferedImage[] titanFaces() {
        var faces = new BufferedImage[6];
        for (int f = 0; f < 6; f++) {
            faces[f] = new BufferedImage(FACE, FACE, BufferedImage.TYPE_INT_RGB);
            for (int row = 0; row < FACE; row++) for (int col = 0; col < FACE; col++) {
                double u = 2 * (col + 0.5) / FACE - 1, v = 1 - 2 * (row + 0.5) / FACE;
                double[][] frame = FRAMES[f];
                double x = frame[1][0] + u * frame[0][0] + v * frame[2][0], y = frame[1][1] + u * frame[0][1] + v * frame[2][1],
                        z = frame[1][2] + u * frame[0][2] + v * frame[2][2];
                double out = Math.max(Math.abs(x), Math.abs(z));
                double lat = Math.abs(y) >= out ? Math.signum(y) * (90 - 45 * out) : 45 * y;
                double along = Math.abs(y) >= out ? Math.atan2(z, x) : (Math.abs(x) >= Math.abs(z) ? Math.signum(x) * z : -Math.signum(z) * x);
                double streak = fbm(along * 1.3 + f * 0.0, lat * 0.22, 3.7, 2005L, 3) - 0.5;
                double t = Math.clamp(haze(lat) + streak * 0.03, 0, 1);
                faces[f].setRGB(col, row, mix(TITAN_DARK, TITAN_BRIGHT, Math.floor(t * 22) / 22));
            }
        }
        return faces;
    }

    private static final int IAPETUS_DARK_LOW = 0x120D0A, IAPETUS_DARK_HIGH = 0x4A392B;
    static final class Field {
        final Moon moon;
        final float[] height = new float[W * H], tone = new float[W * H], ice;

        Field(Moon moon) {
            this.moon = moon;
            boolean iapetus = moon.name.equals("iapetus");
            ice = iapetus ? new float[W * H] : null;
            for (int r = 0; r < H; r++) {
                double lat = 90 - (r + 0.5) / H * 180;
                for (int c = 0; c < W; c++) {
                    double lon = (c + 0.5) / W * 360 - 180;
                    double[] d = direction(lat, lon);
                    double m = fbm(d[0] * 3, d[1] * 3, d[2] * 3, moon.seed, 4) - 0.5;
                    double fine = fbm(d[0] * 22, d[1] * 22, d[2] * 22, moon.seed + 7, 3) - 0.5;
                    double t = 0.5 + m * 2 * moon.mottle + fine * 0.08;
                    double leading = Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(lon - IcyMoonLandforms.west(90)));
                    if (moon.name.equals("rhea")) t += 0.06 * leading;
                    if (moon.name.equals("dione")) t += 0.05 * leading - 0.16 * smooth(0.15, 0.85, -leading);
                    tone[r * W + c] = (float) t;
                    height[r * W + c] = (float) (fbm(d[0] * 6, d[1] * 6, d[2] * 6, moon.seed + 3, 4) * 0.4);
                    if (iapetus) ice[r * W + c] = (float) IcyMoonLandforms.iapetusIce(lat, lon, d);
                }
            }
            for (Crater crater : moon.craters()) stamp(crater);
            for (Line line : moon.lines) line(line);
            if (iapetus) peaks();
        }

        private void stamp(Crater crater) {
            double reach = crater.radius() * (crater.fresh() > 0.6 ? 6 : 2.6);
            int rowFrom = Math.max(0, row(crater.lat() + reach)), rowTo = Math.min(H - 1, row(crater.lat() - reach));
            double[] centre = direction(crater.lat(), crater.lon());
            double cosR = Math.cos(Math.toRadians(reach));
            var rays = new Random(Double.doubleToLongBits(crater.lat() * 31 + crater.lon()));
            int rayCount = 9 + rays.nextInt(8);
            double[] rayAngles = new double[rayCount], rayWidths = new double[rayCount], rayLengths = new double[rayCount];
            for (int k = 0; k < rayCount; k++) {
                rayAngles[k] = rays.nextDouble() * 2 * Math.PI;
                rayWidths[k] = 0.10 + 0.16 * rays.nextDouble();
                rayLengths[k] = 2.5 + 3.5 * rays.nextDouble();
            }
            for (int r = rowFrom; r <= rowTo; r++) {
                double lat = 90 - (r + 0.5) / H * 180;
                double cosLat = Math.cos(Math.toRadians(lat));
                double span = cosLat < 1.0E-3 ? 180 : Math.min(180, reach / cosLat + 1);
                int cFrom = (int) Math.floor((crater.lon() - span + 180) / 360 * W), cTo = (int) Math.ceil((crater.lon() + span + 180) / 360 * W);
                if (cTo - cFrom >= W) { cFrom = 0; cTo = W - 1; }
                for (int cc = cFrom; cc <= cTo; cc++) {
                    int c = Math.floorMod(cc, W);
                    double[] d = direction(r, c);
                    double dot = d[0] * centre[0] + d[1] * centre[1] + d[2] * centre[2];
                    if (dot < cosR) continue;
                    double arc = Math.toDegrees(Math.acos(Math.min(1, dot))), x = arc / crater.radius();
                    int i = r * W + c;
                    double size = RELIEF * (crater.radius() <= 3 ? crater.radius() : 3 * Math.pow(crater.radius() / 3, 0.5));
                    double worn = 1 - 0.6 * (1 - crater.fresh()), h = 0, t = 0;
                    double flat = Math.min(0.6, crater.radius() / 20);
                    if (x < 1) h = -crater.depth() * size * Math.min(1, (1 - x * x) / (1 - flat * flat)) * worn;
                    h += crater.depth() * size * 0.35 * worn * Math.exp(-Math.pow((x - 1) / 0.14, 2));
                    if (x > 1) h += crater.depth() * size * 0.12 * worn / (x * x * x);
                    if (crater.fresh() > 0.3) {
                        double fresh = crater.fresh();
                        t += fresh * 0.30 * Math.exp(-Math.pow((x - 1) / 0.25, 2));
                        if (x > 1 && x < 2.2) t += fresh * 0.18 * (2.2 - x) / 1.2;
                        if (fresh > 0.6 && x > 1) {
                            double angle = bearing(centre, d);
                            for (int k = 0; k < rayCount; k++) {
                                double off = Math.abs(Math.atan2(Math.sin(angle - rayAngles[k]), Math.cos(angle - rayAngles[k])));
                                if (off < rayWidths[k] && x < rayLengths[k])
                                    t += fresh * 0.16 * Math.pow(1 - off / rayWidths[k], 1.5) * (1 - x / rayLengths[k])
                                            * (0.55 + 0.45 * Math.sin(x * 4.1 + k * 1.7));
                            }
                        }
                    }
                    height[i] += (float) h;
                    tone[i] += (float) t;
                    if (ice != null && crater.fresh() > 0.85 && crater.radius() > 0.7 && x < 1.6) ice[i] = (float) Math.max(ice[i], crater.fresh() * (1 - x / 1.6));
                }
            }
        }
        private void line(Line line) {
            double[] a = direction(line.lat1(), line.lon1()), b = direction(line.lat2(), line.lon2());
            double length = Math.toDegrees(Math.acos(Math.clamp(a[0] * b[0] + a[1] * b[1] + a[2] * b[2], -1, 1)));
            double[] axis = normalize(cross(a, b));
            double reach = line.width() * 3 + 1.5;
            for (int r = 0; r < H; r++) {
                for (int c = 0; c < W; c++) {
                    double[] d = direction(r, c);
                    double off = Math.toDegrees(Math.asin(Math.clamp(d[0] * axis[0] + d[1] * axis[1] + d[2] * axis[2], -1, 1)));
                    if (Math.abs(off) > reach) continue;
                    double[] flat = normalize(new double[] {d[0] - axis[0] * Math.sin(Math.toRadians(off)), d[1] - axis[1] * Math.sin(Math.toRadians(off)), d[2] - axis[2] * Math.sin(Math.toRadians(off))});
                    double[] side = cross(axis, a);
                    double along = Math.toDegrees(Math.atan2(flat[0] * side[0] + flat[1] * side[1] + flat[2] * side[2], flat[0] * a[0] + flat[1] * a[1] + flat[2] * a[2]));
                    if (along < -1 || along > length + 1) continue;
                    double waver = (fbm(along * 0.22, moon.seed % 97, line.lat1(), moon.seed + 31, 3) - 0.5) * 2.4;
                    double x = (off - waver) / line.width();
                    double ends = Math.min(1, Math.min(along + 1, length + 1 - along) / 3);
                    double gaps = line.broken() ? smooth(0.42, 0.58, fbm(along * 0.5, 7.3, line.lon1() * 0.1, moon.seed + 5, 2)) : 1;
                    double strength = Math.exp(-x * x) * ends * gaps;
                    int i = r * W + c;
                    tone[i] += (float) (line.bright() * strength);
                    height[i] += (float) (line.relief() * strength);
                }
            }
        }
        private void peaks() {
            var random = new Random(moon.seed + 99);
            for (int k = 0; k < 7; k++) {
                double lat = (random.nextDouble() - 0.5) * 5, lon = IcyMoonLandforms.west(196 + k * 6 + random.nextDouble() * 3), radius = 1.1 + random.nextDouble() * 0.9;
                double[] centre = direction(lat, lon);
                for (int r = Math.max(0, row(lat + radius * 1.5)); r <= Math.min(H - 1, row(lat - radius * 1.5)); r++) for (int c = 0; c < W; c++) {
                    double[] d = direction(r, c);
                    double arc = Math.toDegrees(Math.acos(Math.clamp(d[0] * centre[0] + d[1] * centre[1] + d[2] * centre[2], -1, 1))), x = arc / radius;
                    if (x >= 1.3) continue;
                    int i = r * W + c;
                    if (x < 1) height[i] += (float) (2.0 * (1 - x * x));
                    ice[i] = (float) Math.max(ice[i], smooth(1.0, 0.45, x));
                }
            }
        }

        BufferedImage[] cubeFaces() {
            var faces = new BufferedImage[6];
            double step = 2.0 / FACE;
            for (int f = 0; f < 6; f++) {
                faces[f] = new BufferedImage(FACE, FACE, BufferedImage.TYPE_INT_RGB);
                for (int row = 0; row < FACE; row++) for (int col = 0; col < FACE; col++) {
                    double u = 2 * (col + 0.5) / FACE - 1, v = 1 - 2 * (row + 0.5) / FACE;
                    double[] p = point(f, u, v);
                    double t = 0, iced = 0;
                    for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) {
                        int i = index(point(f, u + step * ((a + 0.5) / 4 - 0.5), v + step * ((b + 0.5) / 4 - 0.5)));
                        t += tone[i] / 16;
                        if (ice != null) iced += ice[i] / 16;
                    }
                    double h = heightAt(p), cosLat = Math.max(0.08, Math.hypot(p[0], p[2]));
                    double[] east = {p[2] / cosLat * step, 0, -p[0] / cosLat * step};
                    double[] north = {-p[1] * p[0] / cosLat * step, cosLat * step, -p[1] * p[2] / cosLat * step};
                    double slope = (heightAt(moved(p, east)) - h) * -0.6 + (heightAt(moved(p, north)) - h) * 0.6;
                    double shade = Math.floor(Math.clamp(slope * 9, -1, 1) * 3) / 3;
                    t = Math.floor(Math.clamp(t, 0, 1.4) * 9) / 9;
                    int colour = ramp(moon.dark, moon.bright, Math.min(1, t), Math.max(0, t - 1));
                    if (ice != null) {
                        int dark = mix(IAPETUS_DARK_LOW, IAPETUS_DARK_HIGH, Math.min(1, t));
                        colour = mix(dark, colour, Math.floor(Math.clamp(iced, 0, 1) * 4 + 0.5) / 4);
                    }
                    faces[f].setRGB(col, row, scale(colour, 1 + shade * 0.3));
                }
            }
            return faces;
        }
        private static int index(double[] p) {
            double lat = Math.toDegrees(Math.asin(Math.clamp(p[1], -1, 1))), lon = Math.toDegrees(Math.atan2(-p[2], p[0]));
            int r = Math.clamp(row(lat), 0, H - 1), c = Math.floorMod((int) Math.floor((lon + 180) / 360 * W), W);
            return r * W + c;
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

    private static float[] grey(Path file, int x0, int y0, int w, int h) throws IOException {
        BufferedImage image = ImageIO.read(file.toFile());
        if (image == null) throw new IOException("Not a picture: " + file);
        if (w < 0) { w = image.getWidth(); h = image.getHeight(); }
        Raster raster = image.getRaster();
        int bands = raster.getNumBands();
        double[] sum = new double[W * H];
        int[] count = new int[W * H];
        int[] line = new int[w * bands];
        for (int y = 0; y < h; y++) {
            raster.getPixels(x0, y0 + y, w, 1, line);
            int r = Math.min(H - 1, (int) ((long) y * H / h));
            for (int x = 0; x < w; x++) {
                int c = Math.min(W - 1, (int) ((long) x * W / w));
                double value = 0;
                for (int b = 0; b < Math.min(bands, 3); b++) value += line[x * bands + b];
                sum[r * W + c] += value / Math.min(bands, 3);
                count[r * W + c]++;
            }
        }
        float[] out = new float[W * H];
        for (int i = 0; i < out.length; i++) out[i] = count[i] == 0 ? 0.5f : (float) (sum[i] / count[i] / 255);
        return out;
    }
    private static void poles(float[] grey, double from, double whole, long seed) {
        float[][] ring = new float[2][W];
        for (int cap = 0; cap < 2; cap++) {
            double[] mean = new double[W];
            int r0 = row(cap == 0 ? from - 1 : -(from - 9)), r1 = row(cap == 0 ? from - 9 : -(from - 1));
            for (int c = 0; c < W; c++) {
                double s = 0;
                for (int r = r0; r <= r1; r++) s += grey[r * W + c];
                mean[c] = s / (r1 - r0 + 1);
            }
            int half = W / 12;
            double run = 0;
            for (int k = -half; k <= half; k++) run += mean[Math.floorMod(k, W)];
            for (int c = 0; c < W; c++) {
                ring[cap][c] = (float) (run / (2 * half + 1));
                run += mean[Math.floorMod(c + half + 1, W)] - mean[Math.floorMod(c - half, W)];
            }
        }
        float[] made = new float[W * H];
        boolean[] in = new boolean[W * H];
        for (int r = 0; r < H; r++) {
            double lat = 90 - (r + 0.5) / H * 180;
            if (Math.abs(lat) < from) continue;
            for (int c = 0; c < W; c++) {
                double[] d = direction(r, c);
                made[r * W + c] = (float) (ring[lat > 0 ? 0 : 1][c] + (fbm(d[0] * 9, d[1] * 9, d[2] * 9, seed, 4) - 0.5) * 0.10 + (fbm(d[0] * 40, d[1] * 40, d[2] * 40, seed + 1, 3) - 0.5) * 0.06);
                in[r * W + c] = true;
            }
        }
        var random = new Random(seed);
        for (int k = 0; k < 900; k++) {
            boolean north = random.nextBoolean();
            double fromPole = Math.toDegrees(Math.acos(1 - random.nextDouble() * (1 - Math.cos(Math.toRadians(90 - from + 4)))));
            double lat = (north ? 1 : -1) * (90 - fromPole), lon = random.nextDouble() * 360 - 180;
            double radius = 0.35 * Math.pow(1 - random.nextDouble() * 0.985, -1 / 1.8), strength = 0.10 + 0.08 * random.nextDouble();
            if (radius > 5) radius = 5;
            double[] centre = direction(lat, lon);
            double reach = radius * 1.5;
            for (int r = Math.max(0, row(lat + reach)); r <= Math.min(H - 1, row(lat - reach)); r++) for (int c = 0; c < W; c++) {
                if (!in[r * W + c]) continue;
                double[] d = direction(r, c);
                double dot = d[0] * centre[0] + d[1] * centre[1] + d[2] * centre[2];
                if (dot < Math.cos(Math.toRadians(reach))) continue;
                double x = Math.toDegrees(Math.acos(Math.min(1, dot))) / radius;
                double east = Math.cos(bearing(centre, d));
                double shade = x < 1 ? strength * east * Math.sin(x * Math.PI / 2 * 1.0) * (x < 0.85 ? x / 0.85 : 1) : -strength * 0.7 * east * (1.5 - x) / 0.5;
                made[r * W + c] += (float) shade;
            }
        }
        for (int r = 0; r < H; r++) {
            double lat = Math.abs(90 - (r + 0.5) / H * 180);
            if (lat < from) continue;
            double share = smooth(from, whole, lat);
            for (int c = 0; c < W; c++) grey[r * W + c] = (float) lerp(share, grey[r * W + c], made[r * W + c]);
        }
    }
    private static double level(float[] grey, double share) {
        int[] counts = new int[1024];
        int total = 0;
        for (int r = H / 6; r < H * 5 / 6; r += 2) for (int c = 0; c < W; c += 2) { counts[Math.clamp((int) (grey[r * W + c] * 1023), 0, 1023)]++; total++; }
        int run = 0;
        for (int i = 0; i < 1024; i++) { run += counts[i]; if (run >= share * total) return i / 1023.0; }
        return 1;
    }
    private static BufferedImage icyMap(float[] grey, Moon moon) {
        poles(grey, 76, 84, moon.seed + 500);
        double low = level(grey, 0.01), high = level(grey, 0.995);
        var image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < grey.length; i++) {
            double t = Math.clamp((grey[i] - low) / (high - low), 0, 1);
            image.setRGB(i % W, i / W, mix(scale(moon.dark, 0.82), moon.bright, Math.pow(t, 0.85)));
        }
        return image;
    }
    private static BufferedImage iapetusMap(float[] grey) {
        poles(grey, 70, 80, 1671L + 500);
        float[] near = blurred(grey, 14), wide = blurred(grey, 70);
        double low = level(near, 0.02), high = level(near, 0.98);
        var image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int r = 0; r < H; r++) {
            double lat = 90 - (r + 0.5) / H * 180;
            for (int c = 0; c < W; c++) {
                int i = r * W + c;
                double lon = (c + 0.5) / W * 360 - 180;
                double across = Math.abs(wrap(lon - IcyMoonLandforms.west(90))) / 118, up = lat / 50;
                double out = Math.sqrt(across * across + up * up);
                double tone = (near[i] - low) / (high - low);
                double iced = smooth(0.38, 0.62, tone + 0.55 * Math.clamp(out - 1, -0.6, 0.6));
                double detail = Math.clamp(0.5 + (grey[i] - wide[i]) * 2.4, 0, 1);
                int dark = mix(IAPETUS_DARK_LOW, IAPETUS_DARK_HIGH, detail), bright = mix(0x8C877E, 0xF0EBE0, detail);
                image.setRGB(c, r, mix(dark, bright, iced));
            }
        }
        return image;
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
    private static double[] direction(int r, int c) { return direction(90 - (r + 0.5) / H * 180, (c + 0.5) / W * 360 - 180); }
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
    private static int ramp(int dark, int bright, double t, double over) {
        int colour = mix(dark, bright, t);
        return over > 0 ? mix(colour, 0xFFFFFF, Math.min(1, over * 0.6)) : colour;
    }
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
