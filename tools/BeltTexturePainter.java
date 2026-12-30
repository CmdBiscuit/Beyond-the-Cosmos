import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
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

/** Original, reproducible artwork for the asteroid belt's four worlds. */
public final class BeltTexturePainter {
    private static final int W = 4096, H = 2048, FACE = 256;
    private static final double RELIEF = 0.5;
    private static final double[][][] FRAMES = {
            {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{-1, 0, 0}, {0, -1, 0}, {0, 0, 1}}, {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}},
            {{1, 0, 0}, {0, 0, 1}, {0, -1, 0}}, {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}};
    private static final String[] FACES = {"top", "east", "bottom", "west", "south", "north"};

    record Crater(double lat, double lon, double radius, double depth, double fresh, double floor, int floorColour) {}

    record World(String name, int dark, int bright, double albedo, int craters, double smallest, double largest, long seed,
                 List<Crater> features, double mottle, double grooves) {}

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path assets = root.resolve("src/main/resources/assets/beyondthecosmos/textures/environment");
        Path realistic = assets.resolve("realistic");
        Files.createDirectories(realistic);
        List<World> worlds = List.of(ceres(), vesta(), pallas(), hygiea());
        if (args.length > 1 && args[1].equals("--relief")) {
            for (World world : worlds) {
                var field = new Field(world);
                ImageIO.write(field.reliefMap(1024, 512), "png", realistic.resolve(world.name + "_relief.png").toFile());
                System.out.println("Wrote " + world.name + "'s relief, 1024 x 512");
            }
            return;
        }
        List<BufferedImage> sheetMaps = new ArrayList<>();
        List<BufferedImage[]> sheetFaces = new ArrayList<>();
        for (World world : worlds) {
            var field = new Field(world);
            BufferedImage map = field.roundMap();
            writeJpeg(map, realistic.resolve(world.name + ".jpg"));
            BufferedImage[] faces = field.cubeFaces();
            for (int f = 0; f < 6; f++) {
                ImageIO.write(faces[f], "png", assets.resolve(world.name + "_" + FACES[f] + ".png").toFile());
                if (f == 5) ImageIO.write(faces[f], "png", assets.resolve(world.name + ".png").toFile());
            }
            sheetMaps.add(map);
            sheetFaces.add(faces);
            System.out.println("Painted " + world.name + ": a 4096 x 2048 map and six 256 px faces (" + field.colours + " colours on the faces)");
        }
        sheet(root.resolve("art/belt-worlds-sheet.png"), worlds, sheetMaps, sheetFaces);
        nickel(root.resolve("src/main/resources/assets/beyondthecosmos/textures"));
    }

    private static void nickel(Path textures) throws IOException {
        Path blocks = textures.resolve("block"), items = textures.resolve("item");
        Files.createDirectories(blocks);
        Files.createDirectories(items);
        int[] stone = {0x6B6B6B, 0x777777, 0x828282, 0x8E8E8E}, deepslate = {0x3A3A40, 0x45454B, 0x505056, 0x5C5C62};
        int[] nickel = {0x737A66, 0x9AA289, 0xC3C8B1, 0xE0E3D2};
        ImageIO.write(ore(stone, nickel, 51), "png", blocks.resolve("nickel_ore.png").toFile());
        ImageIO.write(ore(deepslate, nickel, 77), "png", blocks.resolve("deepslate_nickel_ore.png").toFile());
        ImageIO.write(sprite(RAW_NICKEL), "png", items.resolve("raw_nickel.png").toFile());
        ImageIO.write(sprite(NICKEL_INGOT), "png", items.resolve("nickel_ingot.png").toFile());
        System.out.println("Painted nickel ore, deepslate nickel ore, raw nickel and a nickel ingot (16 px)");
    }
    private static final String[] CLUSTER = {
            ".33.",
            "3442",
            "2321",
            ".11."};
    private static final String[] CLUSTER_SMALL = {
            "34",
            "21"};
    private static BufferedImage ore(int[] rock, int[] nickel, long seed) {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double v = 0.65 * ringNoise(x / 4.0, y / 4.0, 4, seed) + 0.35 * ringNoise(x / 2.0, y / 2.0, 8, seed + 9);
            v += (hash(x, y, 0, seed + 3) - 0.5) * 0.18;
            int tone = (int) Math.clamp(Math.floor(v * 4), 0, 3);
            image.setRGB(x, y, 0xFF000000 | rock[tone]);
        }
        int[][] at = {{2, 1}, {9, 6}, {4, 10}, {12, 13}};
        for (int[] place : at) stampCluster(image, CLUSTER, place[0], place[1], nickel);
        stampCluster(image, CLUSTER_SMALL, 13, 2, nickel);
        stampCluster(image, CLUSTER_SMALL, 0, 7, nickel);
        return image;
    }
    private static void stampCluster(BufferedImage image, String[] shape, int x0, int y0, int[] nickel) {
        for (int y = 0; y < shape.length; y++) for (int x = 0; x < shape[y].length(); x++) {
            char c = shape[y].charAt(x);
            if (c == '.') continue;
            image.setRGB(Math.floorMod(x0 + x, 16), Math.floorMod(y0 + y, 16), 0xFF000000 | nickel[c - '1']);
        }
    }
    private static double ringNoise(double x, double y, int period, long seed) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        double xf = x - xi, yf = y - yi, u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf);
        double a = hash(Math.floorMod(xi, period), Math.floorMod(yi, period), 0, seed), b = hash(Math.floorMod(xi + 1, period), Math.floorMod(yi, period), 0, seed);
        double c = hash(Math.floorMod(xi, period), Math.floorMod(yi + 1, period), 0, seed), d = hash(Math.floorMod(xi + 1, period), Math.floorMod(yi + 1, period), 0, seed);
        return lerp(v, lerp(u, a, b), lerp(u, c, d));
    }
    private static final String[] RAW_NICKEL = {
            "................",
            "................",
            "......kkk.......",
            ".....kNNnkk.....",
            "....kNWNnnnk....",
            "...kNNnnnmnk....",
            "...knNnnmmnnk...",
            "..kNnnnmmnNnk...",
            "..knnmmnnNWnmk..",
            "..kmmnnnNnnmmk..",
            "...kmnnnnmmmk...",
            "...kmmmnmmmk....",
            "....kkmmmkk.....",
            "......kkk.......",
            "................",
            "................"};
    private static final String[] NICKEL_INGOT = {
            "................",
            "................",
            "................",
            "................",
            "..........kkk...",
            "........kkNNNk..",
            "......kkNWNNnk..",
            "....kkNNNNnnmk..",
            "...kNNNNnnnnmk..",
            "..kNWNnnnnnmk...",
            "..knNnnnnmmk....",
            "..knnnnmmk......",
            "..kmmmmk........",
            "...kkkk.........",
            "................",
            "................"};
    private static BufferedImage sprite(String[] rows) {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int colour = switch (rows[y].charAt(x)) {
                case 'k' -> 0xFF3F4538;
                case 'm' -> 0xFF7D846C;
                case 'n' -> 0xFFA6AD93;
                case 'N' -> 0xFFCBD0B9;
                case 'W' -> 0xFFEEF0E4;
                default -> 0;
            };
            image.setRGB(x, y, colour);
        }
        return image;
    }

    private static World ceres() {
        List<Crater> features = new ArrayList<>();
        features.add(new Crater(-10.8, 123.9, 9.5, 0.6, 0.0, 0, 0));
        features.add(new Crater(-42.6, -66.5, 9.0, 0.7, 0.05, 0, 0));
        features.add(new Crater(-46.0, -111.0, 5.8, 1.0, 0.1, 0, 0));
        features.add(new Crater(24.3, 138.2, 4.3, 0.8, 0.15, 0, 0));
        features.add(new Crater(19.8, -120.7, 3.2, 1.1, 0.6, 0.85, 0xF4F2EC));
        features.add(new Crater(19.8, -120.7, 0.45, 0.0, 1.0, 1.0, 0xFFFFFF));
        features.add(new Crater(20.3, -119.2, 0.35, 0.0, 0.9, 0.8, 0xF4F4F0));
        features.add(new Crater(19.4, -119.5, 0.25, 0.0, 0.9, 0.7, 0xEFEFEA));
        features.add(new Crater(5.8, 10.8, 1.2, 1.2, 1.0, 0, 0));
        features.add(new Crater(42.2, -0.4, 0.4, 1.0, 1.0, 0, 0));
        features.add(new Crater(-10.5, -43.8, 0.6, -2.4, 0.9, 0.55, 0xD8D6D0));
        return new World("ceres", 0x2A2928, 0x84817C, 0.09, 4200, 0.25, 6.0, 1801L, features, 0.10, 0);
    }
    private static World vesta() {
        List<Crater> features = new ArrayList<>();
        features.add(new Crater(-75.0, 301.0 - 360, 34.0, 1.6, 0.15, 0, 0));
        features.add(new Crater(-75.0, 301.0 - 360, 3.5, -2.2, 0.2, 0, 0));
        features.add(new Crater(-52.0, 170.0, 27.0, 1.0, 0.0, 0, 0));
        features.add(new Crater(9.5, -170.0, 2.2, 1.4, 0.7, 0, 0));
        features.add(new Crater(12.0, -162.0, 1.7, 1.2, 0.5, 0, 0));
        features.add(new Crater(15.5, -157.0, 1.0, 1.1, 0.4, 0, 0));
        features.add(new Crater(-19.0, 2.0, 1.2, 1.2, 0.8, 0.45, 0x5A534C));
        features.add(new Crater(30.0, 90.0, 1.4, 1.2, 0.8, 0, 0));
        return new World("vesta", 0x746C63, 0xE6DDCF, 0.42, 3000, 0.25, 5.0, 1807L, features, 0.22, 1.0);
    }
    private static World pallas() {
        List<Crater> features = new ArrayList<>();
        features.add(new Crater(-40.0, 30.0, 4.0, 0.6, 0.5, 0.35, 0xB8BAB8));
        features.add(new Crater(10.0, -60.0, 14.0, 1.1, 0.0, 0, 0));
        features.add(new Crater(-15.0, 120.0, 11.0, 1.1, 0.0, 0, 0));
        return new World("pallas", 0x3C3E40, 0x9EA2A6, 0.15, 6500, 0.3, 9.0, 1802L, features, 0.12, 0);
    }
    private static World hygiea() {
        List<Crater> features = new ArrayList<>();
        features.add(new Crater(-30.0, 40.0, 24.0, 1.3, 0.05, 0, 0));
        features.add(new Crater(25.0, -100.0, 16.0, 1.4, 0.1, 0, 0));
        return new World("hygiea", 0x262524, 0x76726C, 0.07, 3600, 0.3, 6.0, 1849L, features, 0.08, 0);
    }

    static final class Field {
        final World world;
        final float[] height = new float[W * H], tone = new float[W * H];
        final int[] tint = new int[W * H];
        final float[] tintShare = new float[W * H];
        int colours;

        Field(World world) {
            this.world = world;
            var random = new Random(world.seed);
            for (int r = 0; r < H; r++) for (int c = 0; c < W; c++) {
                double[] d = direction(r, c);
                double m = fbm(d[0] * 3, d[1] * 3, d[2] * 3, world.seed, 4) - 0.5;
                double fine = fbm(d[0] * 22, d[1] * 22, d[2] * 22, world.seed + 7, 3) - 0.5;
                tone[r * W + c] = (float) (0.5 + m * 2 * world.mottle + fine * 0.10);
                height[r * W + c] = (float) (fbm(d[0] * 6, d[1] * 6, d[2] * 6, world.seed + 3, 4) * 0.4);
            }
            List<Crater> craters = new ArrayList<>();
            for (int i = 0; i < world.craters; i++) {
                double u = random.nextDouble();
                double radius = world.smallest * Math.pow(1 - u * (1 - Math.pow(world.smallest / world.largest, 1.8)), -1 / 1.8);
                double z = random.nextDouble() * 2 - 1, lon = random.nextDouble() * 360 - 180;
                double fresh = random.nextDouble() < 0.06 ? 0.6 + 0.4 * random.nextDouble() : random.nextDouble() * 0.3;
                craters.add(new Crater(Math.toDegrees(Math.asin(z)), lon, radius, 0.8 + 0.6 * random.nextDouble(), fresh, 0, 0));
            }
            craters.sort((a, b) -> Double.compare(b.radius, a.radius));
            List<Crater> all = new ArrayList<>(craters);
            all.addAll(world.features);
            all.sort((a, b) -> Double.compare(age(b), age(a)));
            for (Crater crater : all) stamp(crater);
            if (world.grooves > 0) grooves();
        }
        private static double age(Crater crater) { return crater.radius * (1.2 - crater.fresh); }

        private void stamp(Crater crater) {
            double reach = crater.radius * (crater.fresh > 0.6 ? 6 : 2.6);
            int rowFrom = Math.max(0, row(crater.lat + reach)), rowTo = Math.min(H - 1, row(crater.lat - reach));
            double[] centre = direction(crater.lat, crater.lon);
            double cosR = Math.cos(Math.toRadians(reach));
            var rays = new Random(Double.doubleToLongBits(crater.lat * 31 + crater.lon));
            int rayCount = 9 + rays.nextInt(8);
            double[] rayAngles = new double[rayCount], rayWidths = new double[rayCount], rayLengths = new double[rayCount];
            for (int k = 0; k < rayCount; k++) {
                rayAngles[k] = rays.nextDouble() * 2 * Math.PI;
                rayWidths[k] = 0.10 + 0.16 * rays.nextDouble();
                rayLengths[k] = 2.5 + 3.5 * rays.nextDouble();
            }
            boolean mountain = crater.depth < 0;
            for (int r = rowFrom; r <= rowTo; r++) {
                double lat = 90 - (r + 0.5) / H * 180;
                double cosLat = Math.cos(Math.toRadians(lat));
                double span = cosLat < 1.0E-3 ? 180 : Math.min(180, reach / cosLat + 1);
                int cFrom = (int) Math.floor((crater.lon - span + 180) / 360 * W), cTo = (int) Math.ceil((crater.lon + span + 180) / 360 * W);
                if (cTo - cFrom >= W) { cFrom = 0; cTo = W - 1; }
                for (int cc = cFrom; cc <= cTo; cc++) {
                    int c = Math.floorMod(cc, W);
                    double[] d = direction(r, c);
                    double dot = d[0] * centre[0] + d[1] * centre[1] + d[2] * centre[2];
                    if (dot < cosR) continue;
                    double arc = Math.toDegrees(Math.acos(Math.min(1, dot))), x = arc / crater.radius;
                    int i = r * W + c;
                    double h = 0, t = 0;
                    double size = RELIEF * (crater.radius <= 3 ? crater.radius : 3 * Math.pow(crater.radius / 3, 0.5));
                    if (mountain) {
                        if (x < 1) h = -crater.depth * size * (1 - x * x);
                        double streak = 0.5 + 0.5 * Math.sin(bearing(centre, d) * 7 + x * 3);
                        if (x < 1.3) t = crater.fresh * 0.5 * streak * Math.max(0, 1 - x / 1.3);
                        if (crater.floor > 0 && x < 1.1) blend(i, crater.floorColour, crater.floor * streak * Math.max(0, 1 - x / 1.1));
                    } else if (crater.depth == 0) {
                        if (x < 1) blend(i, crater.floorColour, crater.floor * Math.min(1, (1 - x) * 3));
                    } else {
                        double worn = 1 - 0.6 * (1 - crater.fresh);
                        double flat = Math.min(0.6, crater.radius / 20);
                        if (x < 1) h = -crater.depth * size * Math.min(1, (1 - x * x) / (1 - flat * flat)) * worn;
                        h += crater.depth * size * 0.35 * worn * Math.exp(-Math.pow((x - 1) / 0.14, 2));
                        if (x > 1) h += crater.depth * size * 0.12 * worn / (x * x * x);
                        if (crater.fresh > 0.3) {
                            double fresh = crater.fresh;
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
                        if (crater.floor > 0 && x < 0.85) blend(i, crater.floorColour, crater.floor * Math.min(1, (0.85 - x) * 4));
                    }
                    height[i] += (float) h;
                    tone[i] += (float) t;
                }
            }
        }
        private void grooves() {
            for (int r = 0; r < H; r++) {
                double lat = 90 - (r + 0.5) / H * 180;
                for (int c = 0; c < W; c++) {
                    double lon = (c + 0.5) / W * 360 - 180;
                    double south = lat + 10 + 4 * Math.sin(Math.toRadians(lon * 2));
                    double g = 0;
                    if (Math.abs(south) < 14) g += Math.pow(Math.abs(Math.sin(south * Math.PI / 2.6)), 6) * (1 - Math.abs(south) / 14);
                    double north = lat - 28 - 10 * Math.sin(Math.toRadians(lon + 40));
                    if (Math.abs(north) < 7 && lon > -120 && lon < 80) g += 0.6 * Math.pow(Math.abs(Math.sin(north * Math.PI / 2.2)), 6) * (1 - Math.abs(north) / 7);
                    height[r * W + c] -= (float) (g * 0.5 * world.grooves);
                }
            }
        }
        private void blend(int i, int colour, double share) {
            if (share <= tintShare[i]) return;
            tint[i] = colour;
            tintShare[i] = (float) Math.min(1, share);
        }

        BufferedImage roundMap() {
            var image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            for (int r = 0; r < H; r++) for (int c = 0; c < W; c++) image.setRGB(c, r, colour(r, c, 0.55));
            return image;
        }
        BufferedImage reliefMap(int w, int h) {
            double[] small = new double[w * h];
            int sx = W / w, sy = H / h;
            for (int r = 0; r < h; r++) for (int c = 0; c < w; c++) {
                double sum = 0;
                for (int y = 0; y < sy; y++) for (int x = 0; x < sx; x++) sum += height[(r * sy + y) * W + c * sx + x];
                small[r * w + c] = sum / (sx * sy);
            }
            double[] sorted = small.clone();
            java.util.Arrays.sort(sorted);
            double lo = sorted[sorted.length / 500], hi = Math.max(sorted[sorted.length - 1 - sorted.length / 500], lo + 1e-6);
            var image = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
            var raster = image.getRaster();
            for (int r = 0; r < h; r++) for (int c = 0; c < w; c++)
                raster.setSample(c, r, 0, (int) Math.round(Math.clamp((small[r * w + c] - lo) / (hi - lo), 0, 1) * 255));
            return image;
        }
        private int colour(int r, int c, double relief) {
            int i = r * W + c;
            double dx = height[r * W + Math.floorMod(c + 1, W)] - height[r * W + Math.floorMod(c - 1, W)];
            double dy = height[Math.min(H - 1, r + 1) * W + c] - height[Math.max(0, r - 1) * W + c];
            double cosLat = Math.max(0.05, Math.cos(Math.toRadians(90 - (r + 0.5) / H * 180)));
            double shade = 1 + relief * (-dx / cosLat * 0.8 + dy * 0.8) * 5;
            double t = Math.clamp(tone[i], 0, 1.4);
            int base = ramp(world.dark, world.bright, Math.min(1, t), Math.max(0, t - 1));
            int shaded = scale(base, Math.clamp(shade, 0.35, 1.6));
            if (tintShare[i] > 0) shaded = mix(shaded, tint[i], tintShare[i]);
            return shaded;
        }

        BufferedImage[] cubeFaces() {
            var faces = new BufferedImage[6];
            java.util.Set<Integer> used = new java.util.HashSet<>();
            double step = 2.0 / FACE;
            for (int f = 0; f < 6; f++) {
                faces[f] = new BufferedImage(FACE, FACE, BufferedImage.TYPE_INT_RGB);
                for (int row = 0; row < FACE; row++) for (int col = 0; col < FACE; col++) {
                    double u = 2 * (col + 0.5) / FACE - 1, v = 1 - 2 * (row + 0.5) / FACE;
                    double[] p = point(f, u, v);
                    double t = 0, share = 0;
                    int tinted = 0;
                    for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) {
                        int i = index(point(f, u + step * ((a + 0.5) / 4 - 0.5), v + step * ((b + 0.5) / 4 - 0.5)));
                        t += tone[i] / 16;
                        if (tintShare[i] > 0) { share += tintShare[i] / 16; tinted = tint[i]; }
                    }
                    double h = heightAt(p), slope = (heightAt(point(f, u + step, v)) - h) * -0.6 + (heightAt(point(f, u, v + step)) - h) * 0.6;
                    double shade = Math.floor(Math.clamp(slope * 9, -1, 1) * 3) / 3;
                    t = Math.floor(Math.clamp(t, 0, 1.4) * 9) / 9;
                    int colour = scale(ramp(world.dark, world.bright, Math.min(1, t), Math.max(0, t - 1)), 1 + shade * 0.3);
                    if (share > 0.12) colour = mix(colour, tinted, Math.floor(Math.min(1, share * 1.5) * 4) / 4);
                    faces[f].setRGB(col, row, colour);
                    used.add(colour);
                }
            }
            colours = used.size();
            return faces;
        }
        private static int index(double[] p) {
            double lat = Math.toDegrees(Math.asin(Math.clamp(p[1], -1, 1))), lon = Math.toDegrees(Math.atan2(-p[2], p[0]));
            int r = Math.clamp(row(lat), 0, H - 1), c = Math.floorMod((int) Math.floor((lon + 180) / 360 * W), W);
            return r * W + c;
        }
        private double heightAt(double[] p) {
            double lat = Math.toDegrees(Math.asin(Math.clamp(p[1], -1, 1))), lon = Math.toDegrees(Math.atan2(-p[2], p[0]));
            double y = Math.clamp((90 - lat) / 180 * H - 0.5, 0, H - 1.001), x = (lon + 180) / 360 * W - 0.5;
            int r = (int) Math.floor(y), c = (int) Math.floor(x);
            double fy = y - r, fx = x - c;
            int c0 = Math.floorMod(c, W), c1 = Math.floorMod(c + 1, W), r1 = Math.min(H - 1, r + 1);
            return lerp(fy, lerp(fx, height[r * W + c0], height[r * W + c1]), lerp(fx, height[r1 * W + c0], height[r1 * W + c1]));
        }
    }

    private static int row(double lat) { return (int) Math.floor((90 - lat) / 180 * H); }
    private static double[] direction(int r, int c) {
        return direction(90 - (r + 0.5) / H * 180, (c + 0.5) / W * 360 - 180);
    }
    private static double[] direction(double lat, double lon) {
        double a = Math.toRadians(lat), b = Math.toRadians(lon);
        return new double[] {Math.cos(a) * Math.cos(b), Math.sin(a), -Math.cos(a) * Math.sin(b)};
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
    private static void sheet(Path to, List<World> worlds, List<BufferedImage> maps, List<BufferedImage[]> faces) throws IOException {
        Files.createDirectories(to.getParent());
        int cell = 128, rowHeight = 512 + 30;
        var sheet = new BufferedImage(4 * cell + 2 * 512 + 48, worlds.size() * rowHeight + 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(12, 14, 18));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int[][] at = {{1, 1}, {2, 1}, {3, 1}, {0, 1}, {1, 2}, {1, 0}};
        for (int w = 0; w < worlds.size(); w++) {
            int y = 8 + w * rowHeight;
            g.setColor(new Color(220, 224, 230));
            g.drawString(worlds.get(w).name, 8, y + 12);
            g.drawImage(maps.get(w), 8, y + 18, 2 * 512, 512, null);
            for (int f = 0; f < 6; f++) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(faces.get(w)[f], 2 * 512 + 24 + at[f][0] * cell, y + 18 + at[f][1] * cell, cell, cell, null);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            }
        }
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }
}
