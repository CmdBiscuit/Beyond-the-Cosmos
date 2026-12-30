import com.beyondthecosmos.world.GargantuaLandforms;
import com.beyondthecosmos.world.GargantuaLandforms.Column;
import com.beyondthecosmos.world.GargantuaLandforms.Field;
import com.beyondthecosmos.world.GargantuaLandforms.Planet;
import com.beyondthecosmos.world.GargantuaLandforms.Region;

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
import java.util.List;
import java.util.stream.IntStream;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.ImageOutputStream;

/** Artwork for Gargantua's three planets, reproducible: every run paints the same. */
public final class GargantuaPlanetsPainter {
    private static final int FACE = 256, MAP_W = 4096, MAP_H = 2048;
    private static final double[][][] FRAMES = {
            {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{-1, 0, 0}, {0, -1, 0}, {0, 0, 1}}, {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}},
            {{1, 0, 0}, {0, 0, 1}, {0, -1, 0}}, {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}};
    private static final String[] FACES = {"top", "east", "bottom", "west", "south", "north"};
    private static final int PICTURE = 1;

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path sheets = args.length > 1 ? Path.of(args[1]) : root.resolve("art");
        Path assets = root.resolve("src/main/resources/assets/beyondthecosmos");
        Path blocks = assets.resolve("textures/block"), environment = assets.resolve("textures/environment"), realistic = environment.resolve("realistic");
        Files.createDirectories(blocks);
        Files.createDirectories(realistic);
        Files.createDirectories(sheets);
        for (int m = 0; m < MATERIALS.length; m++) for (int variant = 0; variant < 4; variant++)
            ImageIO.write(material(m, variant), "png", blocks.resolve(textureName(MATERIALS[m], variant) + ".png").toFile());
        models(assets);
        seams();
        blockSheet(sheets.resolve("gargantua-blocks-sheet.png"));
        for (Planet planet : Planet.values()) {
            long start = System.nanoTime();
            BufferedImage[] faces = faces(planet);
            for (int f = 0; f < 6; f++) ImageIO.write(faces[f], "png", environment.resolve(planet.id + "_" + FACES[f] + ".png").toFile());
            ImageIO.write(faces[PICTURE], "png", environment.resolve(planet.id + ".png").toFile());
            BufferedImage map = map(planet);
            writeJpeg(map, realistic.resolve(planet.id + ".jpg"));
            planetSheet(sheets.resolve(planet.id + "-sheet.png"), planet, faces, map);
            groundSheet(sheets.resolve(planet.id + "-ground-sheet.png"), planet);
            int[] levels = voxelLevels(planet);
            System.out.println("Painted " + planet.id + ": six 256 px faces (" + colours(faces) + " colours), its 4096 x 2048 map, its sheets; "
                    + "its blocks' levels from space " + levels[0] + " to " + levels[1] + ", in " + (System.nanoTime() - start) / 1_000_000_000 + " s");
        }
        cloudSheet(sheets.resolve("panurge-clouds-sheet.png"));
        System.out.println("Painted Gargantua's planets: nine 16 px materials (four variants each), their models and blockstates, eighteen faces, three maps");
    }

    static final String[] MATERIALS = {"tidal_silt", "shoal_sand", "shoal_rock", "rime_ice", "frost_rock", "cloud_ice", "ochre_sand", "rust_rock", "grey_basalt"};
    static final String[] LABELS = {"Tidal Silt", "Shoal Sand", "Shoal Rock", "Rime Ice", "Frost Rock", "Cloud Ice", "Ochre Sand", "Rust Rock", "Grey Basalt"};
    private static final int[][][] PALETTES = {
            {{63, 79, 79}, {74, 92, 91}, {85, 104, 102}, {96, 115, 112}, {107, 126, 122}, {120, 138, 133}, {152, 164, 154}},
            {{126, 120, 102}, {144, 138, 118}, {160, 154, 133}, {174, 168, 146}, {187, 181, 159}, {200, 195, 174}, {220, 216, 198}},
            {{31, 37, 38}, {41, 48, 49}, {51, 59, 59}, {61, 69, 69}, {72, 80, 79}, {87, 95, 93}, {113, 121, 117}},
            {{168, 188, 205}, {184, 202, 217}, {200, 216, 228}, {214, 226, 236}, {226, 235, 242}, {238, 244, 248}, {250, 252, 254}},
            {{63, 66, 71}, {77, 81, 87}, {91, 95, 101}, {105, 109, 115}, {119, 123, 129}, {166, 176, 188}, {214, 222, 232}},
            {{192, 211, 228}, {205, 222, 236}, {216, 231, 242}, {226, 238, 247}, {235, 243, 250}, {243, 248, 252}, {251, 253, 255}},
            {{138, 85, 42}, {156, 99, 52}, {172, 113, 62}, {186, 127, 72}, {198, 141, 84}, {211, 155, 98}, {227, 177, 122}},
            {{77, 34, 22}, {93, 42, 28}, {109, 50, 33}, {123, 59, 39}, {137, 69, 46}, {153, 82, 56}, {176, 104, 74}},
            {{44, 44, 46}, {56, 56, 58}, {68, 68, 70}, {80, 80, 81}, {93, 92, 92}, {108, 106, 104}, {130, 127, 122}}};
    private static final int[] FIRST = {2, 2, 1, 2, 1, 2, 2, 1, 1};
    private static final double[][] SHARES = {
            {0.18, 0.58, 0.20, 0.04}, {0.18, 0.50, 0.25, 0.07}, {0.08, 0.22, 0.40, 0.22, 0.08},
            {0.12, 0.30, 0.36, 0.17, 0.05}, {0.10, 0.26, 0.34, 0.21, 0.09}, {0.14, 0.36, 0.36, 0.14},
            {0.18, 0.50, 0.25, 0.07}, {0.08, 0.22, 0.40, 0.22, 0.08}, {0.08, 0.24, 0.42, 0.20, 0.06}};
    private static final double[][] MIX = {
            {0.62, 0.25, 0.13}, {0.40, 0.36, 0.24}, {0.55, 0.27, 0.18}, {0.56, 0.30, 0.14}, {0.34, 0.46, 0.20},
            {0.72, 0.22, 0.06}, {0.40, 0.36, 0.24}, {0.55, 0.27, 0.18}, {0.50, 0.28, 0.22}};

    static BufferedImage material(int m, int variant) {
        int[][] level = levels(m, variant);
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image.setRGB(x, y, rgb(PALETTES[m][Math.clamp(level[y][x], 0, 6)]));
        return image;
    }
    private static String textureName(String name, int variant) { return variant == 0 ? name : name + "_" + (variant + 1); }

    static int[][] levels(int m, int variant) {
        double[][][] fields = new double[4][][];
        for (int k = 0; k < 4; k++) fields[k] = field(m, k);
        double[] pooled = new double[4 * 256];
        int n = 0;
        for (double[][] f : fields) for (double[] row : f) for (double v : row) pooled[n++] = v;
        java.util.Arrays.sort(pooled);
        double[] shares = SHARES[m], cut = new double[shares.length - 1];
        double total = 0;
        for (int i = 0; i < cut.length; i++) {
            total += shares[i];
            cut[i] = pooled[(int) Math.min(pooled.length - 1, Math.round(total * pooled.length))];
        }
        int[][] level = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int l = 0;
            while (l < cut.length && fields[variant][y][x] >= cut[l]) l++;
            level[y][x] = FIRST[m] + l;
        }
        tidy(level);
        if (MATERIALS[m].equals("frost_rock")) clustered(level, FIRST[m] + SHARES[m].length - 1);
        sprites(level, m, variant, 7301 + m * 997 + variant * 131);
        return level;
    }
    private static void clustered(int[][] level, int top) {
        for (int pass = 0; pass < 2; pass++) {
            int[][] from = new int[16][];
            for (int y = 0; y < 16; y++) from[y] = level[y].clone();
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (from[y][x] < top) continue;
                int near = 0;
                if (x > 0 && from[y][x - 1] >= top) near++;
                if (x < 15 && from[y][x + 1] >= top) near++;
                if (y > 0 && from[y - 1][x] >= top) near++;
                if (y < 15 && from[y + 1][x] >= top) near++;
                if (near < 2) level[y][x] = top - 1;
            }
        }
    }
    private static double[][] field(int m, int variant) {
        int shared = 7301 + m * 997, own = shared + 131 * (variant + 1);
        double[] mix = MIX[m];
        double[][] field = new double[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            field[y][x] = seamNoise(x, y, 4, shared, own) * mix[0] + seamNoise(x, y, 2, shared + 1, own + 1) * mix[1] + hash(x, y, 0, own + 2) * mix[2];
        return field;
    }
    private static void tidy(int[][] level) {
        int[][] from = new int[16][];
        for (int y = 0; y < 16; y++) from[y] = level[y].clone();
        for (int y = 1; y < 15; y++) for (int x = 1; x < 15; x++) {
            int[] near = {from[y][x - 1], from[y][x + 1], from[y - 1][x], from[y + 1][x]};
            boolean alone = true;
            for (int v : near) if (Math.abs(v - from[y][x]) < 2) { alone = false; break; }
            if (!alone) continue;
            java.util.Arrays.sort(near);
            level[y][x] = near[1];
        }
    }
    private static double seamNoise(int x, int y, int cell, int shared, int own) {
        int n = 16 / cell;
        double fx = (x + 0.5) / cell, fy = (y + 0.5) / cell;
        int a = (int) Math.floor(fx), b = (int) Math.floor(fy);
        double u = smooth(fx - a), v = smooth(fy - b);
        return lerp(lerp(lattice(a, b, n, shared, own), lattice(a + 1, b, n, shared, own), u),
                lerp(lattice(a, b + 1, n, shared, own), lattice(a + 1, b + 1, n, shared, own), u), v);
    }
    private static double lattice(int i, int j, int n, int shared, int own) {
        i = Math.floorMod(i, n); j = Math.floorMod(j, n);
        int along = i == 0 ? Math.min(j, n - j) : j == 0 ? Math.min(i, n - i) : -1;
        if (along == 0) return 0.5;
        if (along > 0) return 0.5 + (hash(along, 0, 0, shared) - 0.5) * 0.6;
        return hash(i, j, 0, own);
    }

    private static final int[][] PEBBLE = {{5, 4, -1}, {4, 3, 1}, {-1, 1, -1}}, GRAIN = {{5, -1}, {-1, 1}},
            FLECK = {{5, 4}, {4, -1}}, PIT = {{0, 1}, {1, 4}}, CRACK = {{0, -1, -1}, {1, 0, -1}, {-1, 1, 0}},
            HIGHLIGHT = {{-1, 6, 6}, {6, 6, 5}, {6, 5, -1}};
    private static void sprites(int[][] level, int m, int variant, int seed) {
        switch (MATERIALS[m]) {
            case "shoal_sand", "ochre_sand" -> {
                if (variant % 2 == 1) stamp(level, PEBBLE, seed, 0);
                for (int k = 1; k <= 3; k++) stamp(level, GRAIN, seed, k);
            }
            case "shoal_rock" -> { stamp(level, FLECK, seed, 0); if (variant < 2) stamp(level, PIT, seed, 1); }
            case "rust_rock" -> { stamp(level, CRACK, seed, 0); stamp(level, FLECK, seed, 1); if (variant % 2 == 0) stamp(level, PIT, seed, 2); }
            case "grey_basalt" -> { for (int k = 0; k < 3; k++) stamp(level, PIT, seed, k); }
            case "cloud_ice" -> { if (variant != 3) stamp(level, HIGHLIGHT, seed, 0); }
            default -> { }
        }
    }
    private static void stamp(int[][] level, int[][] sprite, int seed, int k) {
        int h = sprite.length, w = sprite[0].length;
        int x = 1 + (int) (hash(k, 2, 1, seed) * (15 - w)), y = 1 + (int) (hash(k, 3, 1, seed) * (15 - h));
        for (int dy = 0; dy < h; dy++) for (int dx = 0; dx < w; dx++) if (sprite[dy][dx] >= 0) level[y + dy][x + dx] = sprite[dy][dx];
    }

    private static int[][] turned(int[][] tile, int turns) {
        for (int r = 0; r < turns; r++) {
            int[][] next = new int[16][16];
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) next[x][15 - y] = tile[y][x];
            tile = next;
        }
        return tile;
    }
    private static void seams() {
        for (int m = 0; m < MATERIALS.length; m++) {
            var tiles = new ArrayList<int[][]>();
            for (int k = 0; k < 4; k++) for (int r = 0; r < 4; r++) tiles.add(turned(levels(m, k), r));
            double inside = 0, across = 0;
            int insideCount = 0, acrossCount = 0;
            for (int[][] tile : tiles) for (int y = 0; y < 16; y++) for (int x = 0; x < 15; x++) {
                inside += Math.abs(tile[y][x + 1] - tile[y][x]) + Math.abs(tile[x + 1][y] - tile[x][y]);
                insideCount += 2;
            }
            for (int[][] a : tiles) for (int[][] b : tiles) for (int i = 0; i < 16; i++) {
                across += Math.abs(b[i][0] - a[i][15]) + Math.abs(b[0][i] - a[15][i]);
                acrossCount += 2;
            }
            inside /= insideCount; across /= acrossCount;
            int shared = 7301 + m * 997;
            double worst = 0;
            for (int k = 0; k < 4; k++) for (int j = 0; j < 4; j++) for (int i = 0; i < 16; i++) {
                int own = shared + 131 * (k + 1), other = shared + 131 * (j + 1);
                worst = Math.max(worst, Math.abs(seamNoise(15, i, 4, shared, own) - seamNoise(0, i, 4, shared, other))
                        - Math.abs(seamNoise(15, i, 4, shared, own) - seamNoise(14, i, 4, shared, own)) - 0.05);
            }
            System.out.printf("%s: seamless, mean shade step %.3f across the joins, %.3f inside a tile%n", LABELS[m], across, inside);
            if (across > inside * 1.1 || worst > 0)
                throw new IllegalStateException(LABELS[m] + " shows a seam: " + across + " across the joins against " + inside + ", pattern " + worst);
        }
    }

    private static void models(Path assets) throws IOException {
        Files.createDirectories(assets.resolve("models/block"));
        Files.createDirectories(assets.resolve("models/item"));
        Files.createDirectories(assets.resolve("blockstates"));
        for (String name : MATERIALS) {
            var choices = new ArrayList<String>();
            for (int variant = 0; variant < 4; variant++) {
                String model = textureName(name, variant);
                write(assets.resolve("models/block/" + model + ".json"), "{\n  \"parent\": \"minecraft:block/cube_all\",\n  \"textures\": {\n    \"all\": \"beyondthecosmos:block/" + model + "\"\n  }\n}\n");
                for (int angle = 0; angle < 360; angle += 90)
                    choices.add("      {\n        \"model\": \"beyondthecosmos:block/" + model + "\",\n        \"weight\": 1,\n        \"y\": " + angle + "\n      }");
            }
            write(assets.resolve("blockstates/" + name + ".json"), "{\n  \"variants\": {\n    \"\": [\n" + String.join(",\n", choices) + "\n    ]\n  }\n}\n");
            write(assets.resolve("models/item/" + name + ".json"), "{\n  \"parent\": \"beyondthecosmos:block/" + name + "\"\n}\n");
        }
    }
    private static void write(Path file, String text) throws IOException { Files.writeString(file, text, StandardCharsets.UTF_8); }

    private static double[] paint(Planet planet, Field f, double[] p) {
        return switch (planet) {
            case PANTAGRUEL -> new double[] {f.sand(), 0.45 * f.bars(), smooth(0.0, 0.5, f.rock()), smooth(0.45, 0.8, f.rock()), (f.base() - 60.55) / 1.1,
                    GargantuaLandforms.shoalApron(p[0], p[1], p[2]) * (1 - smooth(0.1, 0.4, f.rock()))};
            case PANURGE -> {
                double rift = smooth(110, 45, f.line());
                double snow = GargantuaLandforms.fbm(p[0] * 14, p[1] * 14, p[2] * 14, 7151L, 3);
                yield new double[] {smooth(0.2, 0.9, f.valley()), 0, smooth(0.2, 0.6, f.rock()) * smooth(0.60, 0.50, snow), rift,
                        (f.base() - 75) / 30, smooth(0.35, 0.7, f.strain())};
            }
            case THELEME -> {
                boolean water = f.height() < GargantuaLandforms.LAKE_LEVEL, shore = !water && f.height() < GargantuaLandforms.LAKE_LEVEL + 3;
                double tone = GargantuaLandforms.fbm(p[0] * 40, p[1] * 40, p[2] * 40, 7152L, 3);
                double canyon = Math.max(smooth(6, 40, f.canyon()), 0.7 * smooth(170, 50, f.line()));
                yield new double[] {smooth(0.42, 0.58, f.sand()), smooth(14, 34, f.mesa()), canyon, water ? 1 : 0, shore ? 1 : 0,
                        f.lake() > 0 && !water && !shore ? smooth(0.05, 0.6, f.lake()) : 0, tone};
            }
        };
    }
    private static final int SILT_WATER = 0x6C8C8A, SAND_WATER = 0x88A6A0, BAR = 0xD6D1B9, REEF_UNDER = 0x4E6263, REEF = 0x30393B;
    private static final int SNOW = 0xEBF0F4, SNOW_SHADE = 0xD2DFE9, GLACIER = 0xB3CDE0, STRAINED = 0xC6D7E4, CREVASSE = 0x6F8DA8, ROCK = 0x767B83, RIFT = 0x2E3F52;
    private static final int OCHRE = 0xC68E55, RUST = 0x98492F, PLAYA = 0xC2A784, MESA = 0x8B8783, CANYON = 0x5A2F21, LAKE_ICE = 0xEEF2F5, SHORE = 0x7C7A78;
    private static int look(Planet planet, double[] a, int steps) {
        switch (planet) {
            case PANTAGRUEL -> {
                int c = mix(SILT_WATER, SAND_WATER, step(a[0], steps));
                c = scale(c, 0.95 + 0.07 * step(Math.clamp(a[4], 0, 1), steps == 0 ? 0 : 3));
                c = mix(c, BAR, 0.4 * step(a[5], steps == 0 ? 0 : 3));
                c = mix(c, BAR, 0.62 * step(Math.clamp(a[1] * 1.15, 0, 1), steps));
                c = mix(c, REEF_UNDER, 0.7 * step(a[2], steps));
                return mix(c, REEF, step(a[3], steps == 0 ? 0 : 4));
            }
            case PANURGE -> {
                int c = mix(SNOW, SNOW_SHADE, step(Math.clamp(1 - a[4], 0, 1) * 0.8, steps == 0 ? 0 : 4));
                c = mix(c, GLACIER, step(a[0], steps));
                c = mix(c, STRAINED, 0.6 * step(a[5], steps == 0 ? 0 : 3));
                c = mix(c, CREVASSE, 0.7 * step(a[1], steps == 0 ? 0 : 3));
                c = mix(c, ROCK, step(a[2], steps));
                return mix(c, RIFT, step(a[3], steps == 0 ? 0 : 4));
            }
            default -> {
                int c = mix(RUST, OCHRE, step(a[0], steps));
                c = scale(c, 0.94 + 0.12 * step(a[6], steps == 0 ? 0 : 4));
                c = mix(c, PLAYA, 0.6 * step(a[5], steps == 0 ? 0 : 3));
                c = mix(c, MESA, step(a[1], steps));
                c = mix(c, CANYON, 0.85 * step(a[2], steps));
                c = mix(c, SHORE, step(a[4], steps == 0 ? 0 : 3));
                return mix(c, LAKE_ICE, step(a[3], steps == 0 ? 0 : 3));
            }
        }
    }
    private static double step(double v, int steps) { return steps == 0 ? v : Math.floor(Math.clamp(v, 0, 1) * steps + 0.5) / steps; }
    private static double relief(Planet planet) { return planet == Planet.PANTAGRUEL ? 1.0 / 6 : planet == Planet.PANURGE ? 1.0 / 24 : 1.0 / 14; }

    private static BufferedImage[] faces(Planet planet) {
        var faces = new BufferedImage[6];
        double step = 2.0 / FACE;
        for (int f = 0; f < 6; f++) {
            int face = f;
            double[][] height = new double[FACE + 2][FACE + 2];
            IntStream.range(0, FACE + 2).parallel().forEach(r -> {
                for (int c = 0; c < FACE + 2; c++) {
                    double[] p = point(face, 2 * (c - 0.5) / FACE - 1, 1 - 2 * (r - 0.5) / FACE);
                    height[r][c] = GargantuaLandforms.surface(planet, p[0], p[1], p[2]);
                }
            });
            int[] pixels = new int[FACE * FACE];
            IntStream.range(0, FACE).parallel().forEach(row -> {
                for (int col = 0; col < FACE; col++) {
                    double u = 2 * (col + 0.5) / FACE - 1, v = 1 - 2 * (row + 0.5) / FACE;
                    double[] sum = null;
                    for (int m = 0; m < 4; m++) for (int n = 0; n < 4; n++) {
                        double[] p = point(face, u + step * ((m + 0.5) / 4 - 0.5), v + step * ((n + 0.5) / 4 - 0.5));
                        double[] a = paint(planet, GargantuaLandforms.at(planet, p[0], p[1], p[2]), p);
                        if (sum == null) sum = new double[a.length];
                        for (int i = 0; i < a.length; i++) sum[i] += a[i] / 16;
                    }
                    double here = height[row + 1][col + 1];
                    double slope = (height[row + 1][col + 2] - here) - (height[row][col + 1] - here);
                    double shade = Math.floor(Math.clamp(slope * relief(planet), -1, 1) * 3) / 3;
                    pixels[row * FACE + col] = scale(look(planet, sum, 6), 1 + shade * 0.18);
                }
            });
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
    private static double[] point(int f, double u, double v) {
        double[][] frame = FRAMES[f];
        double x = frame[1][0] + u * frame[0][0] + v * frame[2][0], y = frame[1][1] + u * frame[0][1] + v * frame[2][1],
                z = frame[1][2] + u * frame[0][2] + v * frame[2][2], length = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / length, y / length, z / length};
    }
    private static int colours(BufferedImage[] faces) {
        java.util.Set<Integer> used = new java.util.HashSet<>();
        for (BufferedImage face : faces) for (int y = 0; y < face.getHeight(); y++) for (int x = 0; x < face.getWidth(); x++) used.add(face.getRGB(x, y));
        return used.size();
    }

    private static BufferedImage map(Planet planet) {
        float[] height = new float[MAP_W * MAP_H];
        int[] base = new int[MAP_W * MAP_H];
        IntStream.range(0, MAP_H).parallel().forEach(r -> {
            double lat = 90 - (r + 0.5) * 180.0 / MAP_H;
            for (int c = 0; c < MAP_W; c++) {
                double[] p = GargantuaLandforms.direction(lat, (c + 0.5) * 360.0 / MAP_W - 180);
                Field f = GargantuaLandforms.at(planet, p[0], p[1], p[2]);
                height[r * MAP_W + c] = (float) (planet == Planet.PANURGE ? f.height() : Math.max(f.height(), planet.waterLevel()));
                base[r * MAP_W + c] = look(planet, paint(planet, f, p), 0);
            }
        });
        var image = new BufferedImage(MAP_W, MAP_H, BufferedImage.TYPE_INT_RGB);
        double blocksPerPixel = planet.ground * 2 * Math.PI / MAP_W;
        IntStream.range(0, MAP_H).parallel().forEach(r -> {
            double lat = 90 - (r + 0.5) * 180.0 / MAP_H, across = Math.max(0.05, Math.cos(Math.toRadians(lat)));
            double fade = smooth(88, 80, Math.abs(lat));
            int[] line = new int[MAP_W];
            for (int c = 0; c < MAP_W; c++) {
                double east = height[r * MAP_W + Math.floorMod(c + 1, MAP_W)] - height[r * MAP_W + Math.floorMod(c - 1, MAP_W)];
                double north = height[Math.max(0, r - 1) * MAP_W + c] - height[Math.min(MAP_H - 1, r + 1) * MAP_W + c];
                double slope = (east / across + -north) * 0.5 / blocksPerPixel * fade * (planet == Planet.PANTAGRUEL ? 6 : 3);
                line[c] = scale(base[r * MAP_W + c], 1 + Math.clamp(slope, -0.4, 0.4));
            }
            synchronized (image) { image.setRGB(0, r, MAP_W, 1, line, 0, MAP_W); }
        });
        return image;
    }

    private static int[] voxelLevels(Planet planet) {
        int n = 224;
        double stepBlocks = planet == Planet.PANTAGRUEL ? 1 : planet == Planet.PANURGE ? 6 : 5;
        int[] lowest = {255}, highest = {0};
        IntStream.range(0, 6 * n).parallel().forEach(row -> {
            int face = row / n, j = row % n, low = 255, high = 0;
            for (int i = 0; i < n; i++) {
                double sum = 0;
                for (int sb = 0; sb < 3; sb++) for (int sa = 0; sa < 3; sa++) {
                    double[] d = voxelDirection(face, n, i + (sa + 0.5) / 3, j + (sb + 0.5) / 3);
                    sum += GargantuaLandforms.surface(planet, d[0], d[1], d[2]);
                }
                int level = (int) Math.clamp(Math.round((sum / 9 - 64) / stepBlocks) + 64, 0, 255);
                low = Math.min(low, level);
                high = Math.max(high, level);
            }
            synchronized (lowest) { lowest[0] = Math.min(lowest[0], low); highest[0] = Math.max(highest[0], high); }
        });
        return new int[] {lowest[0], highest[0]};
    }
    private static double[] voxelDirection(int face, int n, double i, double j) {
        double[][] a = switch (face) {
            case 0 -> new double[][] {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}};
            case 1 -> new double[][] {{-1, 0, 0}, {0, 0, 1}, {0, 1, 0}};
            case 2 -> new double[][] {{0, 1, 0}, {1, 0, 0}, {0, 0, -1}};
            case 3 -> new double[][] {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}};
            case 4 -> new double[][] {{0, 0, 1}, {1, 0, 0}, {0, 1, 0}};
            default -> new double[][] {{0, 0, -1}, {-1, 0, 0}, {0, 1, 0}};
        };
        double u = Math.tan((i * 2 / n - 1) * Math.PI / 4), v = Math.tan((j * 2 / n - 1) * Math.PI / 4);
        double x = a[0][0] + u * a[1][0] + v * a[2][0], y = a[0][1] + u * a[1][1] + v * a[2][1], z = a[0][2] + u * a[1][2] + v * a[2][2];
        double length = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / length, y / length, z / length};
    }

    static double[] groundDirection(Planet planet, double x, double z) {
        double g = planet.ground, lon = x / g, lat = Math.clamp(-Math.atan(Math.sinh(z / g)), Math.toRadians(-89.5), Math.toRadians(89.5));
        double c = Math.cos(lat);
        return new double[] {c * Math.cos(lon), Math.sin(lat), -c * Math.sin(lon)};
    }
    static double[] groundAt(Planet planet, double lat, double lon) {
        double g = planet.ground, t = Math.tan(Math.toRadians(lat));
        return new double[] {Math.toRadians(lon) * g, -g * Math.log(t + Math.sqrt(t * t + 1))};
    }
    static Column columnAt(Planet planet, double x, double z) {
        return GargantuaLandforms.column(planet, groundDirection(planet, x, z), groundDirection(planet, x + 1, z), groundDirection(planet, x, z + 1), x, z);
    }
    private static int topColour(Planet planet, Column column) {
        double h = column.height();
        int top = (int) Math.ceil(h) - 1;
        return switch (column.region()) {
            case SILT_FLATS -> top < 62 ? scale(SILT_WATER, top < 61 ? 0.92 : 1) : rgb(PALETTES[0][4]);
            case SANDBARS -> top < 62 ? scale(SAND_WATER, top < 61 ? 0.92 : 1) : rgb(PALETTES[1][4]);
            case SHOALS -> top < 62 ? mix(SAND_WATER, REEF_UNDER, top < 61 ? 0.8 : 0.6) : rgb(PALETTES[2][4]);
            case ICE_SHEET, CREVASSES -> rgb(PALETTES[3][4]);
            case GLACIER -> 0xB7D0E2;
            case RIDGES -> rgb(PALETTES[4][3]);
            case DESERT -> rgb(PALETTES[6][4]);
            case RUST_FLATS -> rgb(PALETTES[7][4]);
            case MESAS -> rgb(PALETTES[8][4]);
            case CANYONS -> rgb(PALETTES[6][3]);
            case FROZEN_LAKE -> top < GargantuaLandforms.LAKE_LEVEL - 1 ? LAKE_ICE : rgb(PALETTES[8][4]);
        };
    }
    private static BufferedImage groundMap(Planet planet, double lat, double lon, int size) {
        double[] middle = groundAt(planet, lat, lon);
        double[] height = new double[size * size];
        int[] colour = new int[size * size];
        IntStream.range(0, size).parallel().forEach(py -> {
            for (int px = 0; px < size; px++) {
                double x = Math.floor(middle[0]) - size / 2 + px, z = Math.floor(middle[1]) - size / 2 + py;
                Column column = columnAt(planet, x + 0.5, z + 0.5);
                int water = planet.waterLevel();
                height[py * size + px] = Math.max(Math.ceil(column.height()), water == Integer.MIN_VALUE ? -999 : water);
                colour[py * size + px] = topColour(planet, column);
            }
        });
        var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int py = 0; py < size; py++) for (int px = 0; px < size; px++) {
            double here = height[py * size + px], west = height[py * size + Math.max(0, px - 1)], north = height[Math.max(0, py - 1) * size + px];
            double slope = (west - here) + (north - here);
            image.setRGB(px, py, scale(colour[py * size + px], 1 - Math.clamp(slope * 0.06, -0.35, 0.45)));
        }
        return image;
    }

    private static void blockSheet(Path to) throws IOException {
        int scale = 3, tiles = 8, w = tiles * 16 * scale, gap = 16, top = 22;
        int across = 3, down = (MATERIALS.length + across - 1) / across, cellH = top + 100 + w + gap;
        var sheet = new BufferedImage(gap + across * (w + gap), gap + down * cellH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet(sheet);
        for (int m = 0; m < MATERIALS.length; m++) {
            int left = gap + (m % across) * (w + gap), y0 = gap + (m / across) * cellH;
            g.drawString(LABELS[m] + ": its four variants, and tiled with them turned at random", left, y0 + 12);
            for (int variant = 0; variant < 4; variant++) g.drawImage(material(m, variant), left + variant * 98, y0 + top, 96, 96, null);
            for (int by = 0; by < tiles; by++) for (int bx = 0; bx < tiles; bx++) {
                int[][] block = turned(levels(m, (int) (hash(bx, by, m, 99) * 4)), (int) (hash(bx, by, m, 101) * 4));
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    g.setColor(new Color(rgb(PALETTES[m][block[y][x]])));
                    g.fillRect(left + (bx * 16 + x) * scale, y0 + top + 100 + (by * 16 + y) * scale, scale, scale);
                }
            }
        }
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }
    private static void planetSheet(Path to, Planet planet, BufferedImage[] faces, BufferedImage map) throws IOException {
        int cell = 2 * FACE, gap = 16, top = 24;
        var sheet = new BufferedImage(gap * 2 + 4 * cell, top + 3 * cell + gap * 2 + 1024 + 30, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet(sheet);
        g.drawString(planet.id + ": the six 256 px faces unfolded round the top (south above it, north below; the east face is its picture)", gap, 16);
        int[][] at = {{1, 1}, {2, 1}, {3, 1}, {0, 1}, {1, 0}, {1, 2}};
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (int f = 0; f < 6; f++) {
            g.drawImage(faces[f], gap + at[f][0] * cell, top + at[f][1] * cell, cell, cell, null);
            g.drawString(FACES[f], gap + at[f][0] * cell + 4, top + at[f][1] * cell + 14);
        }
        int y = top + 3 * cell + gap;
        g.drawString("its map for the round shape (4096 x 2048, shown at half)", gap, y + 12);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(map, gap, y + 18, 2048, 1024, null);
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }
    private static void groundSheet(Path to, Planet planet) throws IOException {
        List<Object[]> places = new ArrayList<>();
        int size = 640;
        switch (planet) {
            case PANTAGRUEL -> {
                double[] s = GargantuaLandforms.shoal(0);
                places.add(new Object[] {"the biggest rocky shoal", s[0], s[1]});
                double[] bars = find(planet, Region.SANDBARS, 0.8);
                places.add(new Object[] {"a field of sandbars", bars[0], bars[1]});
                double[] silt = find(planet, Region.SILT_FLATS, 0.0);
                places.add(new Object[] {"the silt flats", silt[0], silt[1]});
            }
            case PANURGE -> {
                double[] c = find(planet, Region.CREVASSES, 0.0), r = find(planet, Region.RIDGES, 0.0), gl = find(planet, Region.GLACIER, 0.0);
                places.add(new Object[] {"a field of crevasses", c[0], c[1]});
                places.add(new Object[] {"a rock ridge", r[0], r[1]});
                places.add(new Object[] {"a glacier", gl[0], gl[1]});
                double[] rift = findRift(planet);
                places.add(new Object[] {"a great rift", rift[0], rift[1]});
            }
            default -> {
                double[] m = find(planet, Region.MESAS, 0.0), c = findCanyon(planet), l = GargantuaLandforms.lake(0);
                places.add(new Object[] {"mesa country", m[0], m[1]});
                places.add(new Object[] {"a canyon", c[0], c[1]});
                places.add(new Object[] {"a frozen lake's shore", l[0] + l[2] * 0.5, l[1]});
            }
        }
        int gap = 16, top = 22;
        var sheet = new BufferedImage(gap + places.size() * (size + gap), top + size + gap, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet(sheet);
        for (int k = 0; k < places.size(); k++) {
            Object[] place = places.get(k);
            g.drawString(String.format(java.util.Locale.ROOT, "%s (%.2f, %.2f): %d blocks across", place[0], (double) place[1], (double) place[2], size), gap + k * (size + gap), 16);
            g.drawImage(groundMap(planet, (double) place[1], (double) place[2], size), gap + k * (size + gap), top, null);
        }
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }
    static double[] find(Planet planet, Region region, double bars) {
        for (double lat = 10; lat > -60; lat -= 1) for (double lon = -180; lon < 180; lon += 1) {
            double[] p = GargantuaLandforms.direction(lat, lon);
            Field f = GargantuaLandforms.at(planet, p[0], p[1], p[2]);
            if (f.region() != region || f.bars() < bars) continue;
            boolean deep = true;
            for (int k = 0; k < 8 && deep; k++) {
                double[] q = GargantuaLandforms.direction(lat + 0.2 * Math.sin(k * Math.PI / 4), lon + 0.2 * Math.cos(k * Math.PI / 4));
                deep = GargantuaLandforms.at(planet, q[0], q[1], q[2]).region() == region;
            }
            if (deep) return new double[] {lat, lon};
        }
        return new double[] {0, 0};
    }
    private static double[] findCanyon(Planet planet) {
        for (double lat = 0; lat > -60; lat -= 0.25) for (double lon = -180; lon < 180; lon += 0.25) {
            double[] p = GargantuaLandforms.direction(lat, lon);
            Field f = GargantuaLandforms.at(planet, p[0], p[1], p[2]);
            if (f.line() < 20 && f.canyon() > 30 && f.mesa() < 1) return new double[] {lat, lon};
        }
        return new double[] {0, 0};
    }
    private static double[] findRift(Planet planet) {
        for (double lat = 0; lat > -60; lat -= 0.25) for (double lon = -180; lon < 180; lon += 0.25) {
            double[] p = GargantuaLandforms.direction(lat, lon);
            if (GargantuaLandforms.at(planet, p[0], p[1], p[2]).line() < 40) return new double[] {lat, lon};
        }
        return new double[] {0, 0};
    }
    private static void cloudSheet(Path to) throws IOException {
        Planet planet = Planet.PANURGE;
        int w = 2048, high = 520, gap = 16, top = 22;
        double[] at = groundAt(planet, -20, 30);
        long x0 = (long) Math.floor(at[0]) - w / 2, z0 = (long) Math.floor(at[1]) - 512;
        int[] above = new int[w * 1024];
        double[] thickness = new double[1024];
        IntStream.range(0, 1024).parallel().forEach(py -> {
            double sum = 0;
            for (int px = 0; px < w; px++) {
                float[] clouds = GargantuaLandforms.clouds(x0 + px, z0 + py);
                if (clouds.length > 0) {
                    double t = (clouds[clouds.length - 1] - GargantuaLandforms.CLOUD_BOTTOM) / (double) (GargantuaLandforms.CLOUD_TOP - GargantuaLandforms.CLOUD_BOTTOM);
                    above[py * w + px] = mix(0xA9BACB, 0xF4F8FB, t);
                    for (int i = 0; i < clouds.length; i += 2) sum += clouds[i + 1] - clouds[i];
                } else above[py * w + px] = 0x4A525C;
            }
            thickness[py] = sum;
        });
        int row = 0;
        for (int py = 1; py < 1024; py++) if (thickness[py] > thickness[row]) row = py;
        var sheet = new BufferedImage(gap * 2 + w, top * 2 + high + 1024 + gap * 2, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet(sheet);
        g.drawString("Panurge from the side: a slice 2048 blocks long through the most cloud below (row " + row + "), Y 0 to 520 (the cloud band Y 240 to 480 marked), a pixel a block", gap, 16);
        long z = z0 + row;
        for (int px = 0; px < w; px++) {
            long x = x0 + px;
            Column column = columnAt(planet, x + 0.5, z + 0.5);
            for (int y = 0; y < high; y++) {
                int colour = y < column.height() ? (y >= column.height() - 1 ? 0xE6EDF3 : 0x5D6670)
                        : GargantuaLandforms.inCloud(column.clouds(), y) ? 0xDCE8F2 : (y == GargantuaLandforms.CLOUD_BOTTOM || y == GargantuaLandforms.CLOUD_TOP ? 0x3A4250 : 0x161B24);
                sheet.setRGB(gap + px, top + (high - 1 - y), colour);
            }
        }
        int y0 = top * 2 + high;
        g.drawString("the same place from above, 2048 by 1024 blocks: the clouds (bright) over the ground (grey), their shade by their tops' height; the slice's row marked", gap, y0 - 6);
        for (int py = 0; py < 1024; py++) for (int px = 0; px < w; px++) sheet.setRGB(gap + px, y0 + py, py == row && px % 8 < 4 ? 0xD05050 : above[py * w + px]);
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }
    private static Graphics2D sheet(BufferedImage sheet) {
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(14, 16, 20));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setColor(new Color(222, 226, 232));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        return g;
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
    private static int rgb(int[] c) { return (c[0] << 16) | (c[1] << 8) | c[2]; }
    private static int mix(int a, int b, double t) {
        t = Math.clamp(t, 0, 1);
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
    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static double smooth(double from, double to, double x) { return GargantuaLandforms.smooth(from, to, x); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static double hash(int x, int y, int z, int seed) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffffffffL) / 4294967295.0;
    }
    private GargantuaPlanetsPainter() {}
}
