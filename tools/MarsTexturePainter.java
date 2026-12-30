import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/** Original, reproducible pixel artwork for Mars seen from space. */
public final class MarsTexturePainter {
    private static final int SIZE = 256;
    private static final double[][][] FRAMES = {
            {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{-1, 0, 0}, {0, -1, 0}, {0, 0, 1}}, {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}},
            {{1, 0, 0}, {0, 0, 1}, {0, -1, 0}}, {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}};
    private static final String[] FACES = {"top", "east", "bottom", "west", "south", "north"};
    private static final int ICON_FACE = 5;

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path environment = root.resolve("src/main/resources/assets/beyondthecosmos/textures/environment");
        if (args.length > 2 && args[1].equals("--preview")) {
            Path out = Path.of(args[2]);
            Files.createDirectories(out);
            var faces = paint();
            for (int f = 0; f < 6; f++) ImageIO.write(faces[f], "png", out.resolve("mars_" + FACES[f] + ".png").toFile());
            sheets(out, faces);
            int test = args.length > 3 ? List.of(FACES).indexOf(args[3]) : ICON_FACE;
            ImageIO.write(testSheet(environment, faces, test), "png", out.resolve("test-face-" + FACES[test] + ".png").toFile());
            System.out.println("Painted a preview of the six Mars faces into " + out);
            return;
        }
        if (args.length > 3 && args[1].equals("--compare")) {
            ImageIO.write(compareSheet(Path.of(args[2]), environment), "png", Path.of(args[3]).toFile());
            System.out.println("Drew the before-and-after sheet " + args[3]);
            return;
        }
        Files.createDirectories(environment);
        var faces = paint();
        for (int f = 0; f < 6; f++) {
            ImageIO.write(faces[f], "png", environment.resolve("mars_" + FACES[f] + ".png").toFile());
            if (f == ICON_FACE) ImageIO.write(faces[f], "png", environment.resolve("mars.png").toFile());
        }
        blockbench(root, environment);
        sheets(root.resolve("art"), faces);
        System.out.println("Built six 256px Mars faces, the planet's Blockbench model and two sheets (art/mars-face-sheet.png, art/mars-map.png).");
    }

    private static BufferedImage[] paint() {
        var faces = new BufferedImage[6];
        IntStream.range(0, 6).parallel().forEach(f -> faces[f] = face(f));
        return faces;
    }

    private static BufferedImage face(int f) {
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        double step = 2.0 / SIZE;
        IntStream.range(0, SIZE).parallel().forEach(row -> {
            for (int col = 0; col < SIZE; col++) {
                double u = 2 * (col + 0.5) / SIZE - 1, v = 1 - 2 * (row + 0.5) / SIZE;
                double[] p = point(f, u, v), east = point(f, u + step, v), north = point(f, u, v + step);
                var ground = ground(p[0], p[1], p[2]);
                var art = art(p, ground);
                double here = ground.relief() + art.height;
                double slope = (relief(east) - here) - (relief(north) - here);
                image.setRGB(col, row, surface(p, ground, art, shade(slope)).getRGB());
            }
        });
        return image;
    }
    private static double[] point(int f, double u, double v) {
        double[][] frame = FRAMES[f];
        double x = frame[1][0] + u * frame[0][0] + v * frame[2][0], y = frame[1][1] + u * frame[0][1] + v * frame[2][1],
                z = frame[1][2] + u * frame[0][2] + v * frame[2][2], length = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / length, y / length, z / length};
    }
    private static double relief(double[] p) {
        var ground = ground(p[0], p[1], p[2]);
        return ground.relief() + art(p, ground).height;
    }
    private static double shade(double slope) { return Math.rint(clamp(slope / 7, -1, 1) * 3) / 3; }

    enum Region { PLAINS, HIGHLANDS, VOLCANIC, CANYON, POLAR }

    private static final double HALF_SIZE = 511, SURFACE_SCALE = 51.2;
    private static final double BLOCKS_PER_DEGREE = 2 * HALF_SIZE * SURFACE_SCALE / 90, VALLES_DEPTH = 120;

    record Ground(double lat, double lon, double height, double relief, Region region, double hellas, double olympus, double terrace,
                  double caldera, double shield, double valles, double along, int crater, double craterDistance, double polar,
                  int trough, double layer) {}

    static Ground ground(double x, double y, double z) {
        double lat = Math.toDegrees(Math.asin(clamp(y, -1, 1))), lon = wrap(Math.toDegrees(Math.atan2(z, x)) + 35);
        double broad = noise(x * 5, y * 5, z * 5, 8), medium = noise(x * 22, y * 22, z * 22, 21), fine = noise(x * 95, y * 95, z * 95, 13);
        double steps = Math.floor((broad * .60 + medium * .30 + fine * .10) * 15) / 15;
        double base = 70 + lerp(18, -6, smooth((lat + 10) / 35)) + (steps - 0.5) * 24;
        double height = base, smoothBase = 70 + lerp(18, -6, smooth((lat + 10) / 35)) + (broad * .6 + medium * .3 - .45) * 24, relief = smoothBase;
        Region region = lat < -5 || broad > 0.62 ? Region.HIGHLANDS : Region.PLAINS;

        double hellas = distance(lon, lat, 70, -43), hr = hellas + (medium - .5) * 3;
        if (hr < 16) { height -= 30 * smooth((16 - hr) / 4); relief -= 30 * smooth((16 - hr) / 4); region = Region.PLAINS; }
        else if (hr < 20) { height += 6 * bump(hr, 17.5, 2.5); relief += 18 * bump(hr, 17.5, 2.5); }

        double olympus = distance(lon, lat, -134, 19), ring = olympus + (medium - .5) * 1.1, caldera = 99, terrace = -1;
        boolean landmark = false;
        if (ring < 21) {
            landmark = true; region = Region.VOLCANIC;
            if (ring < 19.3) {
                terrace = Math.floor(clamp((19.3 - ring) / 19.3, 0, 1) * 9);
                height = base + 45 + 185 * terrace / 9;
                relief = smoothBase + 8 + 45 * smooth((19.3 - ring) / 1.2) + 50 * clamp((19.3 - ring) / 19.3, 0, 1);
            } else { height = base + 8 * (21 - ring) / 1.7; relief = smoothBase + 8 * (21 - ring) / 1.7; }
            caldera = Math.min(distance(lon, lat, -134.5, 19.7), distance(lon, lat, -132.8, 18.5));
            double pit = caldera < 2.5 ? -70 : caldera < 3.4 ? -35 : caldera < 3.6 ? 6 : 0;
            height += pit; relief += pit;
        }
        double shield = 99;
        for (int i = 0; i < 3; i++) {
            double d = distance(lon, lat, -113 + i * 6, 10 - i * 11);
            shield = Math.min(shield, d);
            if (d < 7.6) {
                landmark = true; region = Region.VOLCANIC;
                height = Math.max(height, base + 15 + 110 * Math.floor((1 - d / 7.6) * 6) / 6);
                relief = Math.max(relief, smoothBase + 15 + 45 * (1 - d / 7.6));
                if (d < 1.5) { height -= 30; relief -= 30; }
                if (terrace < 0) terrace = Math.floor((1 - d / 7.6) * 6) * 1.5;
            }
        }
        double along = wrap(lon + 70), valleyLat = -11 + 2 * Math.sin(along * .095) + .06 * along;
        double canyon = Math.abs(lat - valleyLat), valles = -1e9;
        if (along > -31 && along < 37) {
            double width = 3.1 + 1.5 * Math.cos(along * .09) + medium * 1.3;
            double taper = smooth((along + 31) / 9) * smooth((37 - along) / 12);
            double inside = Math.max(.01, width * taper) * 1.6 - canyon;
            for (int k = 0; k < 4; k++) {
                double dx = along - (-23 + k * 13);
                if (dx > -7 && dx < 9) {
                    double branchLat = valleyLat + (k % 2 == 0 ? 1 : -1) * (dx + 7) * .58;
                    inside = Math.max(inside, (1.1 * taper + 0.02) * 1.5 - Math.abs(lat - branchLat));
                }
            }
            valles = inside * BLOCKS_PER_DEGREE + (medium - .5) * 40;
            if (valles > 0) {
                region = Region.CANYON;
                height = Math.min(height, base - Math.min(VALLES_DEPTH, Math.floor(valles / 26 + 1) * 20));
                relief = Math.min(relief, smoothBase - VALLES_DEPTH * smooth(0.25 + valles / 450));
            } else if (valles > -60) { height += 5 * bump(valles, -20, 40); relief += 5 * bump(valles, -20, 40); }
            if (canyon < 12) landmark = true;
        }
        int crater = -1;
        double craterDistance = 99;
        if (!landmark) for (int i = 0; i < 74; i++) {
            double cl = hash(i, 0, 0, 144) * 360 - 180, ct = hash(i, 1, 0, 144) * 135 - 72;
            if (lat > 35 && i % 3 != 0) continue;
            double radius = 1.1 + hash(i, 2, 0, 144) * 4.1;
            double d = distance(lon, lat, cl, ct) / radius, rim = d >= 0.84 && d < 1.16 ? 5 * bump(d, 1.0, 0.16) : 0, peak = d < 0.19 && radius > 3 ? 10 : 0;
            if (d < 0.84) height -= (8 + radius * 4) * (1 - Math.pow(d / 0.84, 2));
            height += rim + peak;
            relief += craterRelief(d, radius);
            if (d < craterDistance) { craterDistance = d; crater = i; }
        }
        double boundary = 70 + (medium - .5) * 7 + Math.sin(lon * Math.PI / 42) * 2;
        double polar = lat > 0 ? lat - boundary : -lat - 79 - (medium - .5) * 5, layer = 0;
        int trough = 0;
        if (polar > 0) {
            region = Region.POLAR;
            double radial = 90 - Math.abs(lat), theta = Math.atan2(z, x);
            layer = Math.floor((noise(x * 60, y * 60, z * 60, 49) * .6 + fine * .4) * 5);
            height = base + 8 + Math.floor(Math.min(polar, 8) * 1.5) * 2 + layer * 2;
            relief = smoothBase + 8 + Math.floor(Math.min(polar, 8) * 1.5) * 2 + layer * 2;
            double wave = Math.sin(theta * 5 + radial * .66 + medium * .8);
            if (wave > .92 && radial > 7) { height -= 10; relief -= 10; trough = 2; }
            else if (wave > .75 && radial > 4) { height -= 4; relief -= 4; trough = 1; }
            else if (wave < -.94 && radial > 6) trough = -1;
        }
        return new Ground(lat, lon, clamp(height, -40, 312), relief, region, hr, ring, terrace, caldera, shield, valles, along,
                crater, craterDistance, polar, trough, layer);
    }
    private static double craterRelief(double d, double radius) {
        if (d >= 1.16) return 0;
        if (d >= 0.84) return 15 * bump(d, 1.0, 0.16);
        return -(8 + radius * 4) * 1.3 * smooth((0.84 - d) / 0.32) + (d < 0.19 && radius > 3 ? 20 : 0);
    }
    private static double[] groundCrater(int i) {
        return new double[] {hash(i, 1, 0, 144) * 135 - 72, hash(i, 0, 0, 144) * 360 - 180, 1.1 + hash(i, 2, 0, 144) * 4.1};
    }

    private static final class Art {
        double albedo, height, argyre = 99, elysium = 99, darkFloor, flows, streak;
    }

    private static final Patch[] PATCHES = {
            Patch.of(-1.05, 1.4, 24, 68, 20, 65.5, 15, 63, 10, 60.5, 5, 58.5, 0, 57, -4, 56, -7, 60, -8, 70, -7, 80, -4, 86,
                    0, 84, 4, 80.5, 8, 77.5, 12, 76, 16, 75, 20, 73.5, 23, 71, 25.5, 69.5),
            Patch.of(-0.85, 1.4, -2, 8, -3, 18, -4, 30, -4, 42, -3, 52, -4, 57, -9, 60, -12, 52, -13, 40, -12, 28, -11, 18, -9, 9),
            Patch.of(-0.95, 1.2, -8, -12, -4, -10, -1, -6, 2.5, -4, 0, -1.5, -1, 0, 0, 1.5, 3, 4, 0.5, 7, -2, 10, -6, 12, -9, 8,
                    -10, 0, -10, -6),
            Patch.of(-0.75, 1.4, -2, -30, -4, -22, -6, -16, -10, -12, -15, -16, -16, -24, -12, -30, -6, -33),
            Patch.of(-0.85, 1.4, -9, -58, -8, -50, -11, -43, -16, -42, -19, -48, -17, -56, -13, -60),
            Patch.of(-0.8, 1.6, -15, -62, -14, -50, -17, -40, -17, -28, -20, -18, -24, -10, -30, -8, -36, -14, -38, -24, -37, -34,
                    -36, -44, -33, -56, -27, -63, -20, -66),
            Patch.ellipse(-1.25, 1.2, -27, -87, 4.5, 7),
            Patch.of(-0.85, 1.6, -22, -180, -23, -168, -25, -156, -28, -146, -32, -138, -38, -136, -42, -142, -42, -155, -40, -168,
                    -36, -180),
            Patch.of(-0.85, 1.6, -8, 122, -6, 132, -9, 142, -10, 152, -9, 162, -12, 172, -16, 180, -36, 180, -36, 168, -34, 155,
                    -32, 142, -29, 130, -24, 122, -16, 118),
            Patch.of(-0.8, 1.6, -5, 86, -6, 96, -8, 106, -12, 116, -17, 120, -24, 117, -28, 106, -27, 94, -22, 84, -15, 80, -9, 82),
            Patch.of(-0.45, 1.6, -8, 58, -8, 80, -16, 80, -22, 72, -20, 60, -14, 56),
            Patch.of(-0.65, 1.4, -20, 30, -24, 44, -29, 55, -35, 54, -34, 42, -29, 30, -24, 26),
            Patch.of(-0.6, 1.6, -18, -8, -18, 6, -20, 20, -22, 30, -27, 28, -27, 12, -25, -2, -22, -10),
            Patch.of(-0.65, 1.4, -34, 38, -40, 46, -48, 50, -56, 48, -58, 40, -52, 34, -42, 32),
            Patch.of(-0.65, 1.4, -28, 82, -31, 94, -38, 102, -46, 100, -46, 90, -40, 84, -33, 80),
            Patch.of(-0.6, 1.6, -50, 140, -52, 160, -53, 180, -55, -160, -58, -140, -63, -142, -64, -165, -62, 170, -60, 148, -56, 138),
            Patch.of(-0.95, 1.6, 28, -34, 31, -25, 36, -17, 42, -10, 48, -5, 55, -6, 60, -14, 61, -26, 57, -38, 52, -46, 45, -52,
                    38, -50, 33, -44),
            Patch.of(-0.6, 2, 38, 82, 42, 92, 46, 104, 48, 118, 50, 132, 54, 146, 58, 156, 62, 150, 63, 132, 61, 112, 58, 96,
                    52, 84, 45, 78),
            Patch.of(-0.65, 1.2, 22, 69, 27, 70, 33, 72, 38, 78, 41, 86, 37, 88, 32, 81, 27, 76, 23, 73),
            Patch.of(-0.45, 1.6, 52, 70, 56, 82, 60, 96, 64, 92, 62, 78, 57, 68),
            Patch.ellipse(-0.55, 1.4, 44, -176, 5, 10),
            Patch.of(-0.7, 1.2, 8, 148, 11, 156, 14, 165, 17, 174, 15, 177, 11, 170, 7, 160, 5, 150),
            Patch.ellipse(-0.55, 1.2, 20, 162, 3.5, 4),
            Patch.ellipse(-0.45, 1.2, 10, -10, 4, 5),
            Patch.ellipse(-0.5, 1.2, 8, -19, 3, 4),
            Patch.ellipse(-0.6, 1, -4, -62, 2.5, 2.5),
            Patch.ellipse(-0.4, 1.2, -12, -110, 3.5, 4),
            Patch.of(0.65, 2.2, 2, -8, 6, 8, 8, 22, 9, 40, 9, 54, 16, 59, 24, 63, 32, 66, 42, 58, 48, 38, 46, 16, 40, 2, 33, -8,
                    22, -14, 10, -14),
            Patch.of(0.6, 2.2, -22, -128, -8, -140, 8, -142, 22, -136, 32, -122, 34, -104, 28, -90, 14, -86, 2, -84, -12, -92,
                    -20, -104, -25, -116),
            Patch.of(0.5, 2.2, -2, -172, 8, -178, 24, -174, 34, -165, 34, -150, 26, -140, 14, -142, 2, -150, -4, -160),
            Patch.of(0.4, 1.8, -10, -178, -2, -176, 4, -160, 2, -145, -4, -142, -8, -155, -12, -168),
            Patch.of(0.25, 1.8, -8, -178, -10, -150, -20, -142, -22, -160, -18, -178),
            Patch.ellipse(0.6, 2.2, 25, 148, 12, 14),
            Patch.ellipse(0.35, 1.8, 13, 88, 8, 9),
            Patch.ellipse(0.25, 1.8, 0, 92, 6, 10),
            Patch.of(0.35, 1.8, 10, -52, 18, -56, 28, -52, 32, -40, 28, -30, 20, -26, 12, -32, 8, -42),
            Patch.of(0.25, 1.8, -2, -58, 8, -58, 10, -42, 0, -38, -4, -48),
            Patch.of(0.3, 1.8, 2, -74, 18, -74, 22, -64, 10, -60, 0, -62),
            Patch.of(0.3, 1.8, 32, -84, 44, -84, 50, -70, 44, -60, 34, -64),
            Patch.ellipse(0.25, 2.2, 40, -110, 10, 14),
            Patch.of(0.5, 2.2, -14, -104, -14, -72, -22, -62, -36, -62, -44, -78, -42, -98, -32, -110, -22, -110),
            Patch.of(0.35, 1.8, -14, 108, -17, 116, -22, 124, -30, 126, -31, 116, -25, 108, -19, 104),
            Patch.of(0.25, 1.8, -11, -10, -12, 10, -14, 30, -18, 32, -18, 8, -16, -8),
            Patch.of(0.15, 2.2, -30, -30, -30, 25, -52, 30, -56, 0, -52, -28),
            Patch.of(0.25, 1.8, -30, 100, -34, 120, -46, 124, -50, 108, -44, 100),
            Patch.of(0.2, 1.8, -38, 128, -40, 150, -50, 152, -52, 132),
            Patch.of(0.2, 1.8, -38, 160, -40, 180, -50, 180, -50, 160),
            Patch.of(0.25, 1.8, -42, -178, -42, -140, -52, -138, -55, -165)};

    private static Art art(double[] p, Ground g) {
        double x = p[0], y = p[1], z = p[2], lat = g.lat(), lon = g.lon();
        var art = new Art();
        double cos = Math.max(0.25, Math.cos(Math.toRadians(lat)));
        double wlat = lat + (noise(x * 6 + 3.1, y * 6, z * 6, 301) - .5) * 6 + (noise(x * 19, y * 19, z * 19, 302) - .5) * 2.6;
        double wlon = lon + ((noise(x * 6, y * 6 + 5.3, z * 6, 303) - .5) * 6 + (noise(x * 19, y * 19, z * 19, 304) - .5) * 2.6) / cos;
        double albedo = 0;
        for (var patch : PATCHES) albedo += patch.at(wlat, wlon);
        albedo -= 0.5 * bump(wlat, -64, 8) * (0.45 + 0.55 * smooth((noise(x * 9, y * 9, z * 9, 305) - .35) / .3));
        albedo -= 0.2 * bump(wlat, 62, 9);
        if (lat > 0 && g.polar() > -8 && g.polar() <= 0) {
            double away = Math.max(0, -Math.cos(Math.toRadians(lon)));
            albedo -= (0.7 + 0.4 * away) * bump(g.polar(), -2.5, 3.5 + 3 * away) * (0.6 + 0.4 * noise(x * 30, y * 30, z * 30, 306));
        }

        art.argyre = distance(lon, lat, -43.9, -49.7);
        if (art.argyre < 15) {
            double ring = art.argyre + (noise(x * 22, y * 22, z * 22, 311) - .5) * 2.5;
            if (ring < 6.5) art.height -= 26 * smooth((6.5 - ring) / 2.5);
            double belt = smooth((ring - 6) / 1.5) * smooth((14 - ring) / 3.5);
            art.height += massifs(x, y, z, belt);
            albedo -= 0.2 * belt;
        }
        double fromHellas = Math.atan2(lat + 43, wrap(lon - 70) * Math.cos(Math.toRadians(43)));
        art.height += massifs(x, y, z, smooth((g.hellas() - 15.5) / 1.5) * smooth((22 - g.hellas()) / 2.5) * (0.6 + 0.4 * Math.max(0, -Math.cos(fromHellas))));
        double[][] elysium = {{24.8, 146.9, 3.6, 105}, {32.1, 150.2, 1.7, 45}, {18.8, 150.4, 1.5, 40}};
        for (double[] e : elysium) {
            double d = distance(lon, lat, e[1], e[0]);
            art.elysium = Math.min(art.elysium, d / e[2]);
            if (d < e[2]) {
                art.height += e[3] * (1 - d / e[2]);
                if (d < e[2] * 0.16) art.height -= e[3] * 0.3;
            }
        }
        if (!landmark(g)) {
            for (double[] c : NAMED_CRATERS) {
                crater(art, x, y, z, lat, lon, c[0], c[1], c[2], c[3] > 0, 1);
                streak(art, lat, lon, c[0], c[1], c[2], (int) Math.round(c[0] * 7 + c[1] * 3), albedo);
            }
            craterField(art, p, g);
            for (int i = 0; i < 74; i++) {
                double[] c = groundCrater(i);
                if (c[0] > 35 && i % 3 != 0) continue;
                streak(art, lat, lon, c[0], c[1], c[2], i, albedo);
            }
        }
        if (g.crater() >= 0 && g.craterDistance() < 0.9) {
            double[] c = groundCrater(g.crater());
            if (density(c[0], c[1]) > 0.5) darkFloor(art, x, y, z, lat, lon, c, g.crater(), false);
        }
        art.albedo = clamp(albedo - 0.6 * art.darkFloor + art.streak, -1.2, 1);
        double[] summit = g.olympus() < 34 ? new double[] {19, -134} : g.shield() < 7.6 ? nearestShield(lat, lon) : art.elysium < 1 ? new double[] {24.8, 146.9} : null;
        if (summit != null) {
            double az = Math.atan2(lat - summit[0], wrap(lon - summit[1]) * Math.cos(Math.toRadians(summit[0]))), out = distance(lon, lat, summit[1], summit[0]);
            art.flows = noise(Math.cos(az) * 24 + out * 0.15, Math.sin(az) * 24 + out * 0.15, out * 0.1, 117) * 0.75 + noise(x * 60, y * 60, z * 60, 118) * 0.25;
        }
        if (g.olympus() < 34) {
            double az = Math.atan2(lat - 19, wrap(lon + 134) * Math.cos(Math.toRadians(19)));
            if (g.olympus() > 21) {
                double lobe = Math.pow(Math.abs(Math.cos(az - 2.4)), 1.5) * smooth((33 - g.olympus()) / 6);
                art.albedo -= 0.22 * lobe * (Math.sin(g.olympus() * 2.2 + noise(x * 30, y * 30, z * 30, 118) * 3) > 0 ? 1 : 0.3);
            }
        }
        return art;
    }
    private static double massifs(double x, double y, double z, double amount) {
        if (amount <= 0) return 0;
        return amount * (8 + 34 * Math.max(0, noise(x * 40, y * 40, z * 40, 312) - .35) + 16 * Math.max(0, noise(x * 95, y * 95, z * 95, 313) - .45));
    }
    private static double[] nearestShield(double lat, double lon) {
        double[] best = null;
        for (int i = 0; i < 3; i++) {
            double[] c = {10 - i * 11, -113 + i * 6};
            if (best == null || distance(lon, lat, c[1], c[0]) < distance(lon, lat, best[1], best[0])) best = c;
        }
        return best;
    }
    private static boolean landmark(Ground g) {
        return g.olympus() < 21 || g.shield() < 7.6 || (g.along() > -31 && g.along() < 37 && g.valles() > -700) || g.polar() > -1;
    }

    private static final double[][] NAMED_CRATERS = {
            {-13.9, 55.6, 3.85, 1}, {-2.7, 16.8, 3.87, 0}, {23.8, 32.1, 3.5, 0}, {21.5, 60.8, 3.37, 0}, {13.5, 36, 3.25, 0},
            {-14.5, 129.9, 2.56, 1}, {-40.5, -158.1, 2.51, 0}, {-49.2, -169.2, 2.48, 0}, {50.8, 29.3, 1.99, 0},
            {-46.2, 19, 1.75, 1}, {-52, -81.4, 1.71, 0}, {-52.5, 109.3, 1.46, 1}, {-27.5, 149.7, 1.48, 1}, {-48, 30, 1.42, 1},
            {-14.5, 175.4, 1.4, 0}, {11, 23.6, 1.39, 0}, {-46, -157.6, 1.38, 0}, {-5.4, 137.8, 1.3, 0}, {-35.7, -36.4, 1.26, 0},
            {-23, 15.8, 1.26, 1}, {-43.3, -16.9, 1.31, 1}, {-38, 17, 1.18, 1}, {-53.6, -171.6, 1.14, 0}, {65, -9, 1.1, 0},
            {54.7, -146.7, 1.0, 0}, {-44, 34.7, 0.91, 1}, {48.5, 139.6, 0.88, 0}, {18.4, 77.5, 0.42, 0}};

    private static void crater(Art art, double x, double y, double z, double lat, double lon, double clat, double clon, double radius,
                               boolean dark, double fresh) {
        double d = distance(lon, lat, clon, clat) / radius;
        if (d > 1.2) return;
        art.height += craterRelief(d, radius) * fresh;
        if (dark) darkFloor(art, x, y, z, lat, lon, new double[] {clat, clon, radius}, (int) Math.round(clat * 7 + clon * 3), true);
    }
    private static void darkFloor(Art art, double x, double y, double z, double lat, double lon, double[] c, int seed, boolean always) {
        if (!always && hash(seed, 3, 0, 145) > 0.45) return;
        double angle = hash(seed, 4, 0, 145) * 2 * Math.PI;
        double clat = c[0] + Math.sin(angle) * c[2] * 0.25, clon = c[1] + Math.cos(angle) * c[2] * 0.25 / Math.max(0.3, Math.cos(Math.toRadians(c[0])));
        double d = distance(lon, lat, clon, clat) / (c[2] * 0.42) + (noise(x * 70, y * 70, z * 70, 146) - .5) * 0.5;
        art.darkFloor = Math.max(art.darkFloor, smooth((1 - d) / 0.3));
    }
    private static void streak(Art art, double lat, double lon, double clat, double clon, double radius, int seed, double albedo) {
        if (Math.abs(clat) > 42 || hash(seed, 6, 0, 147) > 0.5) return;
        double dy = lat - clat, dx = wrap(lon - clon) * Math.cos(Math.toRadians(clat));
        double heading = Math.toRadians(205 + (hash(seed, 7, 0, 147) - .5) * 40);
        double along = dx * Math.sin(heading) + dy * Math.cos(heading), across = Math.abs(dx * Math.cos(heading) - dy * Math.sin(heading));
        double length = radius * (2.5 + 2 * hash(seed, 8, 0, 147));
        if (along < radius * 0.6 || along > radius + length) return;
        double t = (along - radius * 0.6) / (length + radius * 0.4), half = radius * 0.75 * (1 - t);
        if (across > half) return;
        double tail = 0.32 * (1 - t) * smooth((half - across) / Math.max(0.2, half * 0.5));
        art.streak = albedo < -0.25 ? Math.min(art.streak, -tail) : Math.max(art.streak, tail);
    }

    private static void craterField(Art art, double[] p, Ground g) {
        for (int layer = 0; layer < 2; layer++) {
            double cell = layer == 0 ? 0.05 : 0.028, rmin = layer == 0 ? 0.55 : 0.28, rmax = layer == 0 ? 1.6 : 0.5;
            int seed = 401 + layer * 17;
            int cx = (int) Math.floor(p[0] / cell), cy = (int) Math.floor(p[1] / cell), cz = (int) Math.floor(p[2] / cell);
            for (int i = cx - 1; i <= cx + 1; i++) for (int j = cy - 1; j <= cy + 1; j++) for (int k = cz - 1; k <= cz + 1; k++) {
                double ox = (i + hash(i, j, k, seed)) * cell, oy = (j + hash(i, j, k, seed + 1)) * cell, oz = (k + hash(i, j, k, seed + 2)) * cell;
                double length = Math.sqrt(ox * ox + oy * oy + oz * oz);
                if (Math.abs(length - 1) > cell / 2) continue;
                double clat = Math.toDegrees(Math.asin(oy / length)), clon = wrap(Math.toDegrees(Math.atan2(oz, ox)) + 35);
                if (hash(i, j, k, seed + 3) > density(clat, clon) * (layer == 0 ? 0.5 : 0.3)) continue;
                double radius = rmin + (rmax - rmin) * Math.pow(hash(i, j, k, seed + 4), 2.5);
                double fresh = hash(i, j, k, seed + 5) > 0.8 ? 1 : 0.35 + 0.3 * hash(i, j, k, seed + 6);
                crater(art, p[0], p[1], p[2], g.lat(), g.lon(), clat, clon, radius, false, fresh);
                if (radius > 0.9 && clat < 10) darkFloor(art, p[0], p[1], p[2], g.lat(), g.lon(), new double[] {clat, clon, radius}, i * 31 + j * 17 + k, false);
            }
        }
    }
    private static double density(double lat, double lon) {
        double line = 8 + 22 * Math.exp(-Math.pow(wrap(lon - 25) / 38, 2)) - 10 * Math.exp(-Math.pow(wrap(lon + 150) / 40, 2))
                - 6 * Math.exp(-Math.pow(wrap(lon - 150) / 25, 2));
        double highland = 0.1 + 0.9 * smooth((line - lat) / 8);
        double young = Math.max(Math.exp(-Math.pow(distance(lon, lat, -112, 2) / 22, 2)), Math.exp(-Math.pow(distance(lon, lat, 148, 24) / 12, 2)));
        double basins = Math.max(smooth((17 - distance(lon, lat, 70, -43)) / 3), smooth((7 - distance(lon, lat, -43.9, -49.7)) / 2));
        double along = wrap(lon + 70), valley = -11 + 2 * Math.sin(along * .095) + .06 * along;
        boolean landmark = distance(lon, lat, -134, 19) < 23 || distance(lon, lat, -113, 10) < 9.5 || distance(lon, lat, -107, -1) < 9.5
                || distance(lon, lat, -101, -12) < 9.5 || (along > -33 && along < 39 && Math.abs(lat - valley) < 12);
        return landmark ? 0 : highland * (1 - 0.85 * young) * (1 - 0.6 * basins) * smooth((66 - Math.abs(lat)) / 6);
    }

    private static final Color[] TONES = {new Color(80, 63, 54), new Color(99, 76, 62), new Color(120, 89, 70), new Color(142, 102, 77),
            new Color(163, 115, 82), new Color(182, 129, 89), new Color(199, 144, 98), new Color(213, 159, 109)};
    private static final Color BASIN = new Color(222, 174, 128), ICE = new Color(238, 235, 227), ICE_SHADE = new Color(207, 207, 205),
            LAYERS = new Color(176, 132, 100), LAYERS_DARK = new Color(128, 96, 78), CALDERA = new Color(108, 79, 64),
            WALL = new Color(158, 113, 84), FLOOR = new Color(120, 89, 70), DEPOSIT = new Color(184, 142, 106);
    private static final double[][] DEPOSITS = {{-6, -74, 2, 3.5}, {-4.5, -70.5, 1.4, 2}, {-9.5, -72, 1.3, 2.6}, {-7.5, -84, 1, 2.2}, {-11, -66, 1, 1.6}};

    private static Color surface(double[] p, Ground g, Art art, double shade) {
        double x = p[0], y = p[1], z = p[2];
        double mottle = (noise(x * 12, y * 12, z * 12, 5) - .5) * 0.15 + (noise(x * 40, y * 40, z * 40, 6) - .5) * 0.08,
                grain = noise(x * 150, y * 150, z * 150, 9);
        double albedo = art.albedo, rugged = 0.24, brighten = 1;
        if (g.region() == Region.VOLCANIC || art.elysium < 1) {
            albedo = Math.max(albedo, 0.2);
            if (art.flows < 0.32) albedo -= 0.16;
            if (g.terrace() >= 0) brighten = 0.96 + g.terrace() * 0.01;
            rugged = 0.28;
        }
        Color colour = scale(TONES[(int) Math.floor(clamp(0.55 + albedo * 0.43 + mottle, 0, 0.999) * 8)], brighten);
        double basin = Math.max(smooth((15.5 - g.hellas()) / 3), smooth((6.2 - art.argyre) / 1.5));
        if (basin > 0) colour = mix(colour, BASIN, Math.floor(clamp(basin + mottle * 0.8, 0, 1) * 3) / 3);
        if (g.caldera() < 2.6 || g.shield() < 1.5 || art.elysium < 0.17) colour = mix(colour, CALDERA, 0.75);
        if (g.valles() > 0) {
            if (g.valles() < 420) colour = WALL;
            else {
                double mesa = hash((int) Math.floor(x * 400), (int) Math.floor(y * 400), (int) Math.floor(z * 400), 10);
                colour = mesa > 0.8 ? scale(FLOOR, 1.12) : mottle > 0.03 ? scale(FLOOR, 1.05) : FLOOR;
                for (double[] d : DEPOSITS) {
                    double e = Math.pow((g.lat() - d[0]) / d[2], 2) + Math.pow(wrap(g.lon() - d[1]) / d[3], 2);
                    if (e + (noise(x * 60, y * 60, z * 60, 7) - .5) * 0.8 < 1) colour = DEPOSIT;
                }
                if (g.along() > 16 && hash((int) Math.floor(x * 60), (int) Math.floor(y * 60), (int) Math.floor(z * 60), 8) > 0.6 + (37 - g.along()) * 0.012)
                    colour = WALL;
            }
            rugged = 0.32;
        }
        if (g.region() == Region.POLAR) {
            colour = mix(ICE_SHADE, ICE, 0.4 + g.layer() * 0.15);
            if (g.trough() == -1) colour = mix(colour, LAYERS, 0.16);
            if (g.trough() == 1) colour = mix(colour, LAYERS, 0.22);
            if (g.trough() == 2) colour = mix(LAYERS, LAYERS_DARK, 0.4);
            if (g.polar() < 1.2) colour = mix(colour, LAYERS, 0.3);
            rugged = 0.18;
        }
        colour = scale(colour, 1 + shade * rugged);
        return scale(colour, grain < 0.3 ? 0.97 : grain > 0.72 ? 1.03 : 1);
    }

    private record Patch(double weight, double soft, double lat0, double lon0, double cos0, double[] xs, double[] ys,
                         double minX, double maxX, double minY, double maxY) {
        static Patch of(double weight, double soft, double... corners) {
            int n = corners.length / 2;
            double lat0 = 0, lon0 = 0, first = corners[1];
            for (int i = 0; i < n; i++) { lat0 += corners[2 * i]; lon0 += first + wrap(corners[2 * i + 1] - first); }
            lat0 /= n; lon0 = wrap(lon0 / n);
            double cos0 = Math.cos(Math.toRadians(lat0));
            double[] xs = new double[n], ys = new double[n];
            double minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9;
            for (int i = 0; i < n; i++) {
                xs[i] = wrap(corners[2 * i + 1] - lon0) * cos0; ys[i] = corners[2 * i] - lat0;
                minX = Math.min(minX, xs[i]); maxX = Math.max(maxX, xs[i]); minY = Math.min(minY, ys[i]); maxY = Math.max(maxY, ys[i]);
            }
            return new Patch(weight, soft, lat0, lon0, cos0, xs, ys, minX - soft, maxX + soft, minY - soft, maxY + soft);
        }
        static Patch ellipse(double weight, double soft, double lat, double lon, double latRadius, double lonRadius) {
            double[] corners = new double[48];
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12;
                corners[2 * i] = lat + Math.sin(a) * latRadius;
                corners[2 * i + 1] = lon + Math.cos(a) * lonRadius;
            }
            return of(weight, soft, corners);
        }
        double at(double lat, double lon) {
            double px = wrap(lon - lon0) * cos0, py = lat - lat0;
            if (px < minX || px > maxX || py < minY || py > maxY) return 0;
            return weight * smooth((soft - signedDistance(px, py)) / (2 * soft));
        }
        private double signedDistance(double px, double py) {
            int n = xs.length;
            double d = (px - xs[0]) * (px - xs[0]) + (py - ys[0]) * (py - ys[0]), s = 1;
            for (int i = 0, j = n - 1; i < n; j = i, i++) {
                double ex = xs[j] - xs[i], ey = ys[j] - ys[i], wx = px - xs[i], wy = py - ys[i];
                double t = clamp((wx * ex + wy * ey) / (ex * ex + ey * ey), 0, 1), bx = wx - ex * t, by = wy - ey * t;
                d = Math.min(d, bx * bx + by * by);
                boolean a = py >= ys[i], b = py < ys[j], c = ex * wy > ey * wx;
                if ((a && b && c) || (!a && !b && !c)) s = -s;
            }
            return s * Math.sqrt(d);
        }
    }

    private static void blockbench(Path root, Path environment) throws IOException {
        Path folder = root.resolve("art/blockbench");
        Files.createDirectories(folder);
        String[] order = {"up", "east", "down", "west", "south", "north"};
        var textures = new ArrayList<String>();
        for (int i = 0; i < 6; i++) {
            String file = "mars_" + FACES[i] + ".png", data = Base64.getEncoder().encodeToString(Files.readAllBytes(environment.resolve(file)));
            textures.add("    {\n      \"name\": \"" + file + "\",\n      \"id\": \"" + i + "\",\n      \"uuid\": \"" + uuid(file)
                    + "\",\n      \"namespace\": \"beyondthecosmos\",\n      \"folder\": \"environment\",\n      \"particle\": " + (i == 0)
                    + ",\n      \"width\": 256,\n      \"height\": 256,\n      \"render_mode\": \"default\",\n      \"source\": \"data:image/png;base64," + data + "\"\n    }");
        }
        var faces = new ArrayList<String>();
        for (int i = 0; i < 6; i++) faces.add("        \"" + order[i] + "\": { \"uv\": [0, 0, 256, 256], \"texture\": " + i + " }");
        String element = uuid("mars-cube");
        Files.writeString(folder.resolve("mars.bbmodel"), "{\n  \"meta\": { \"format_version\": \"4.10\", \"model_format\": \"java_block\", \"box_uv\": false },\n"
                + "  \"name\": \"mars\",\n  \"model_identifier\": \"beyondthecosmos:mars\",\n  \"visible_box\": [1, 1, 0],\n"
                + "  \"resolution\": { \"width\": 256, \"height\": 256 },\n"
                + "  \"elements\": [\n    {\n      \"name\": \"mars\",\n      \"from\": [0, 0, 0],\n      \"to\": [16, 16, 16],\n"
                + "      \"autouv\": 0,\n      \"color\": 0,\n      \"origin\": [8, 8, 8],\n      \"faces\": {\n" + String.join(",\n", faces)
                + "\n      },\n      \"uuid\": \"" + element + "\"\n    }\n  ],\n  \"outliner\": [\"" + element + "\"],\n  \"textures\": [\n"
                + String.join(",\n", textures) + "\n  ]\n}\n", StandardCharsets.UTF_8);
    }
    private static String uuid(String name) { return UUID.nameUUIDFromBytes(("beyondthecosmos:" + name).getBytes(StandardCharsets.UTF_8)).toString(); }

    private static void sheets(Path folder, BufferedImage[] faces) throws IOException {
        Files.createDirectories(folder);
        var sheet = new BufferedImage(1060, 780, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(16, 22, 34));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setColor(new Color(220, 226, 232));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        g.drawString("MARS / 256px per face / original pixel art from the planet's real geography, over the same field as its terrain", 16, 22);
        for (int f = 0; f < 6; f++) {
            int left = 12 + (f % 3) * 350, top = 44 + (f / 3) * 370;
            g.drawImage(faces[f], left, top, 336, 336, null);
            g.drawString(FACES[f], left + 4, top + 352);
        }
        g.dispose();
        ImageIO.write(sheet, "png", folder.resolve("mars-face-sheet.png").toFile());

        int w = 1024, h = 512, disc = 240;
        var map = new BufferedImage(w, h + 2 * disc + 70, BufferedImage.TYPE_INT_RGB);
        IntStream.range(0, h).parallel().forEach(row -> {
            for (int col = 0; col < w; col++) {
                double lat = 90 - (row + 0.5) * 180.0 / h, lon = -180 + (col + 0.5) * 360.0 / w, step = 180.0 / h;
                double[] p = direction(lat, lon), east = direction(lat, lon + step / Math.max(0.05, Math.cos(Math.toRadians(lat)))),
                        north = direction(Math.min(90, lat + step), lon);
                var ground = ground(p[0], p[1], p[2]);
                var art = art(p, ground);
                double here = ground.relief() + art.height;
                map.setRGB(col, row, surface(p, ground, art, shade((relief(east) - here) - (relief(north) - here))).getRGB());
            }
        });
        Graphics2D d = map.createGraphics();
        d.setColor(new Color(16, 22, 34));
        d.fillRect(0, h, w, map.getHeight() - h);
        d.dispose();
        double[] middles = {-55, 70};
        for (int side = 0; side < 2; side++) {
            int cx = w / 4 + side * w / 2, cy = h + 40 + disc;
            double a = Math.toRadians(middles[side] - 35);
            double[] toward = {Math.cos(a), 0, Math.sin(a)}, right = {Math.sin(a), 0, -Math.cos(a)};
            IntStream.range(-disc, disc).parallel().forEach(j -> {
                for (int i = -disc; i < disc; i++) {
                    double sx = (i + 0.5) / disc, sy = -(j + 0.5) / disc, rr = sx * sx + sy * sy;
                    if (rr >= 1) continue;
                    double depth = Math.sqrt(1 - rr);
                    double[] p = {toward[0] * depth + right[0] * sx, sy, toward[2] * depth + right[2] * sx};
                    var ground = ground(p[0], p[1], p[2]);
                    map.setRGB(cx + i, cy + j, surface(p, ground, art(p, ground), 0).getRGB());
                }
            });
        }
        Graphics2D l = map.createGraphics();
        l.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        l.setColor(new Color(220, 226, 232));
        l.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        l.drawString("The field's latitude and longitude, -180 to 180 (as the terrain has them). Below: the hemispheres of Valles Marineris and Syrtis Major as seen from space, north up.", 12, h + 22);
        l.dispose();
        ImageIO.write(map, "png", folder.resolve("mars-map.png").toFile());
    }
    private static double[] direction(double lat, double lon) {
        double a = Math.toRadians(lon - 35), phi = Math.toRadians(lat);
        return new double[] {Math.cos(phi) * Math.cos(a), Math.sin(phi), Math.cos(phi) * Math.sin(a)};
    }

    private static BufferedImage testSheet(Path environment, BufferedImage[] faces, int test) throws IOException {
        var sheet = new BufferedImage(1352, 600, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(16, 22, 34));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setColor(new Color(220, 226, 232));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        g.drawString("The six faces now", 16, 26);
        for (int f = 0; f < 6; f++) {
            int left = 16 + (f % 2) * 136, top = 40 + (f / 2) * 180;
            g.drawImage(ImageIO.read(environment.resolve("mars_" + FACES[f] + ".png").toFile()), left, top, 128, 128, null);
            g.drawString(FACES[f], left + 2, top + 146);
        }
        g.drawString("The " + FACES[test] + " face now (twice size)", 296, 26);
        g.drawImage(ImageIO.read(environment.resolve("mars_" + FACES[test] + ".png").toFile()), 296, 40, 512, 512, null);
        g.drawString("The " + FACES[test] + " face repainted (twice size)", 824, 26);
        g.drawImage(faces[test], 824, 40, 512, 512, null);
        g.drawString("Each face is 256 x 256 pixels. Shown as stored in the texture; seen from space, a face is mirrored left to right.", 296, 580);
        g.dispose();
        return sheet;
    }
    private static BufferedImage compareSheet(Path before, Path environment) throws IOException {
        var sheet = new BufferedImage(1560, 600, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(16, 22, 34));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setColor(new Color(220, 226, 232));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        for (int row = 0; row < 2; row++) {
            Path folder = row == 0 ? before : environment;
            int top = 30 + row * 290;
            g.drawString(row == 0 ? "Before (painted 2026-10-21)" : "After (repainted 2026-10-27 from the real geography)", 12, top - 10);
            for (int f = 0; f < 6; f++) {
                g.drawImage(ImageIO.read(folder.resolve("mars_" + FACES[f] + ".png").toFile()), 12 + f * 258, top, 250, 250, null);
                g.drawString(FACES[f], 14 + f * 258, top + 266);
            }
        }
        g.dispose();
        return sheet;
    }

    private static Color mix(Color a, Color b, double t) {
        t = clamp(t, 0, 1);
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }
    private static Color scale(Color c, double k) {
        return new Color((int) clamp(Math.round(c.getRed() * k), 0, 255), (int) clamp(Math.round(c.getGreen() * k), 0, 255), (int) clamp(Math.round(c.getBlue() * k), 0, 255));
    }
    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
    private static double bump(double value, double center, double halfWidth) {
        double t = Math.max(0, 1 - Math.abs(value - center) / halfWidth);
        return t * t;
    }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static double smooth(double t) { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private static double wrap(double a) { a %= 360; if (a > 180) a -= 360; if (a < -180) a += 360; return a; }
    private static double distance(double lon, double lat, double cx, double cy) {
        double dx = wrap(lon - cx) * Math.cos(Math.toRadians(cy)), dy = lat - cy;
        return Math.sqrt(dx * dx + dy * dy);
    }
    private static double hash(int x, int y, int z, int seed) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffffffffL) / 4294967295.0;
    }
    private static double noise(double x, double y, double z, int seed) {
        int a = (int) Math.floor(x), b = (int) Math.floor(y), c = (int) Math.floor(z);
        double u = smooth(x - a), v = smooth(y - b), w = smooth(z - c);
        return lerp(lerp(lerp(hash(a, b, c, seed), hash(a + 1, b, c, seed), u), lerp(hash(a, b + 1, c, seed), hash(a + 1, b + 1, c, seed), u), v),
                lerp(lerp(hash(a, b, c + 1, seed), hash(a + 1, b, c + 1, seed), u), lerp(hash(a, b + 1, c + 1, seed), hash(a + 1, b + 1, c + 1, seed), u), v), w);
    }
    private MarsTexturePainter() {}
}
