import com.beyondthecosmos.world.MoonLandforms;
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

/** Original, reproducible pixel artwork for the Moon. */
public final class MoonTexturePainter {
    private static final int SIZE = 256;
    private static final double[][][] FRAMES = {
            {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{-1, 0, 0}, {0, -1, 0}, {0, 0, 1}}, {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}},
            {{1, 0, 0}, {0, 0, 1}, {0, -1, 0}}, {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}};
    private static final String[] FACES = {"top", "east", "bottom", "west", "south", "north"};
    private static final int NEAR_SIDE = 3;
    private static final String[] MATERIALS = {"moon_regolith", "mare_regolith", "bright_moon_regolith", "moon_stone", "mare_basalt"};
    private static final String[] MATERIAL_NAMES = {"Moon Regolith", "Mare Regolith", "Bright Moon Regolith", "Moon Stone", "Mare Basalt"};

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path assets = root.resolve("src/main/resources/assets/beyondthecosmos");
        Path environment = assets.resolve("textures/environment"), blocks = assets.resolve("textures/block");
        Files.createDirectories(environment);
        Files.createDirectories(blocks);
        var faces = new BufferedImage[6];
        IntStream.range(0, 6).parallel().forEach(f -> faces[f] = face(f));
        for (int f = 0; f < 6; f++) {
            ImageIO.write(faces[f], "png", environment.resolve("moon_" + FACES[f] + ".png").toFile());
            if (f == NEAR_SIDE) ImageIO.write(faces[f], "png", environment.resolve("moon.png").toFile());
        }
        for (int m = 0; m < MATERIALS.length; m++) for (int variant = 0; variant < 4; variant++)
            ImageIO.write(material(m, variant), "png", blocks.resolve(textureName(MATERIALS[m], variant) + ".png").toFile());
        models(assets);
        blockbench(root, environment, blocks);
        sheets(root, faces);
        seams();
        System.out.println("Built six 256px Moon faces, five 16px lunar materials (four variants each), their models and "
                + "blockstates, six editable Blockbench models and three contact sheets.");
    }

    private static BufferedImage face(int f) {
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        double step = 2.0 / SIZE;
        IntStream.range(0, SIZE).parallel().forEach(row -> {
            for (int col = 0; col < SIZE; col++) {
                double u = 2 * (col + 0.5) / SIZE - 1, v = 1 - 2 * (row + 0.5) / SIZE;
                double[] p = point(f, u, v), east = point(f, u + step, v), north = point(f, u, v + step);
                var field = MoonLandforms.at(p[0], p[1], p[2]);
                double here = field.height();
                double slope = (MoonLandforms.at(east[0], east[1], east[2]).height() - here) - (MoonLandforms.at(north[0], north[1], north[2]).height() - here);
                image.setRGB(col, row, surface(p, field, Math.floor(clamp(slope * 0.6 / 12, -1, 1) * 3) / 3).getRGB());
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

    private static final Color HIGHLAND_DARK = new Color(124, 119, 111), HIGHLAND = new Color(153, 148, 140), HIGHLAND_PALE = new Color(180, 175, 166),
            MAFIC = new Color(116, 106, 96), MARE_BROWN = new Color(104, 98, 90), MARE_BLUE = new Color(83, 88, 97), ASH = new Color(68, 63, 58),
            RAY = new Color(214, 212, 206), SHADOW = new Color(20, 20, 22);

    private static Color surface(double[] p, MoonLandforms.Field f, double shade) {
        double x = p[0], y = p[1], z = p[2];
        double mottle = noise(x * 40, y * 40, z * 40, 5), grain = noise(x * 150, y * 150, z * 150, 9);
        double h = Math.floor(clamp(0.5 + (mottle - 0.5) * 0.4 + f.tone() * 0.9, 0, 1) * 7) / 7;
        Color colour = h < 0.5 ? mix(HIGHLAND_DARK, HIGHLAND, h * 2) : mix(HIGHLAND, HIGHLAND_PALE, (h - 0.5) * 2);
        colour = mix(colour, MAFIC, Math.floor(f.mafic() * 5) / 5 * 0.3);
        Color mare = mix(MARE_BROWN, MARE_BLUE, Math.floor(clamp((f.titanium() + 1) / 2, 0, 1) * 4) / 4);
        mare = scale(mare, 0.88 + Math.floor(clamp(0.5 + (mottle - 0.5) * 0.35 + f.tone() * 0.6, 0, 1) * 5) / 5 * 0.24);
        colour = mix(colour, mare, Math.floor(f.mare() * 4) / 4);
        if (f.tone() < -0.25) colour = mix(colour, ASH, Math.floor(clamp((-0.25 - f.tone()) / 0.4, 0, 1) * 3) / 3 * 0.7);
        if (f.ray() > 0.08) colour = mix(colour, RAY, Math.floor(f.ray() * 5) / 5 * 0.8);
        if (f.rim() > 0.55) colour = scale(colour, 1 + Math.floor(f.rim() * 3) / 3 * 0.06);
        colour = scale(colour, 1 + shade * 0.3);
        if (f.ice() > 0.5) colour = mix(colour, SHADOW, Math.floor(f.ice() * 3) / 3);
        return scale(colour, grain < 0.3 ? 0.965 : grain > 0.72 ? 1.035 : 1);
    }

    private static final int[][][] PALETTES = {
            {{96, 93, 88}, {116, 112, 106}, {133, 129, 122}, {147, 143, 136}, {160, 156, 148}, {174, 170, 162}, {192, 189, 182}},
            {{52, 52, 55}, {66, 66, 69}, {78, 78, 80}, {89, 89, 90}, {101, 100, 100}, {116, 114, 112}, {140, 137, 132}},
            {{108, 108, 106}, {126, 126, 124}, {142, 142, 140}, {155, 155, 153}, {167, 167, 165}, {180, 180, 178}, {197, 197, 195}},
            {{76, 74, 71}, {98, 95, 91}, {116, 113, 108}, {132, 129, 123}, {146, 143, 137}, {162, 159, 153}, {188, 186, 181}},
            {{30, 30, 32}, {44, 44, 46}, {56, 56, 58}, {66, 66, 68}, {78, 77, 77}, {92, 90, 88}, {114, 108, 99}}};

    static BufferedImage material(int m, int variant) {
        int[][] level = levels(m, variant);
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int[] c = PALETTES[m][Math.max(0, Math.min(6, level[y][x]))];
            image.setRGB(x, y, new Color(c[0], c[1], c[2]).getRGB());
        }
        return image;
    }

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
        int seed = 5101 + m * 997 + variant * 131;
        switch (m) {
            case 0, 1, 2 -> dust(level, seed, m, variant);
            case 3 -> anorthosite(level, seed);
            default -> basalt(level, seed);
        }
        return level;
    }
    private static final int[] FIRST = {2, 2, 2, 1, 1};
    private static final double[][] SHARES = {
            {0.17, 0.62, 0.17, 0.04}, {0.17, 0.62, 0.17, 0.04}, {0.2, 0.52, 0.22, 0.06},
            {0.05, 0.17, 0.42, 0.26, 0.1}, {0.08, 0.24, 0.42, 0.2, 0.06}};

    private static double[][] field(int m, int variant) {
        int shared = 5101 + m * 997, own = shared + 131 * (variant + 1);
        double[] mix = m == 3 ? new double[] {0.5, 0.2, 0.3} : m == 4 ? new double[] {0.55, 0.1, 0.35} : new double[] {0.45, 0.2, 0.35};
        double[][] field = new double[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            field[y][x] = seamNoise(x, y, 4, shared, own) * mix[0] + seamNoise(x, y, 2, shared + 1, own + 1) * mix[1] + hash(x, y, 0, own + 2) * mix[2];
        return field;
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

    private static void dust(int[][] level, int seed, int m, int variant) {
        int dark = m == 2 ? 2 : 0;
        if (variant == 0) stamp(level, ROCK, 1 + (int) (hash(1, 1, 1, seed) * 11), 1 + (int) (hash(2, 1, 1, seed) * 11), dark);
        for (int k = 0; k < (m == 2 ? 3 : variant == 0 ? 1 : 2); k++)
            stamp(level, PEBBLE, (int) (hash(k, 2, 1, seed) * 14), (int) (hash(k, 3, 1, seed) * 14), m == 2 && k % 2 == 0 ? 2 : 0);
        for (int k = 0; k < 3; k++) stamp(level, GRAIN, (int) (hash(k, 4, 1, seed) * 15), (int) (hash(k, 5, 1, seed) * 15), dark);
        int specks = m == 1 ? 3 : m == 2 ? 2 : 1;
        for (int k = 0; k < specks; k++) level[(int) (hash(k, 6, 1, seed) * 16)][(int) (hash(k, 7, 1, seed) * 16)] = 6;
    }
    private static final int[][] ROCK = {{-1, 5, 4, -1}, {5, 4, 3, 2}, {4, 3, 2, 1}, {-1, 2, 1, -1}},
            PEBBLE = {{5, 4, -1}, {4, 3, 1}, {-1, 1, -1}}, GRAIN = {{5, -1}, {-1, 2}};
    private static void stamp(int[][] level, int[][] sprite, int x, int y, int dark) {
        for (int dy = 0; dy < sprite.length; dy++) for (int dx = 0; dx < sprite[dy].length; dx++) {
            int l = sprite[dy][dx];
            if (l >= 0 && y + dy < 16 && x + dx < 16) level[y + dy][x + dx] = Math.max(0, l >= 3 ? l - dark : l);
        }
    }

    private static void anorthosite(int[][] level, int seed) {
        for (int k = 0; k < 3; k++) {
            int x = (int) (hash(k, 5, 2, seed) * 15), y = (int) (hash(k, 6, 2, seed) * 15);
            level[y][x] = 6;
            level[y][x + 1] = k == 0 ? 6 : 5;
            if (k == 1) level[y + 1][x] = 5;
        }
        for (int k = 0; k < 3; k++) level[(int) (hash(k, 7, 2, seed) * 16)][(int) (hash(k, 8, 2, seed) * 16)] = 6;
        for (int k = 0; k < 4; k++) level[(int) (hash(k, 9, 2, seed) * 16)][(int) (hash(k, 10, 2, seed) * 16)] = k == 0 ? 0 : 1;
    }

    private static void basalt(int[][] level, int seed) {
        for (int k = 0; k < 4; k++) {
            int x = (int) (hash(k, 2, 3, seed) * 13), y = 1 + (int) (hash(k, 3, 3, seed) * 14);
            boolean wide = k == 0;
            level[y][x] = 0;
            if (wide) level[y][x + 1] = 0;
            level[y + 1][x + (wide ? 2 : 1)] = 4;
            level[y - 1][x] = Math.min(level[y - 1][x], 2);
        }
        for (int k = 0; k < 3; k++) {
            int x = (int) (hash(k, 5, 3, seed) * 16), y = (int) (hash(k, 6, 3, seed) * 16);
            if (level[y][x] != 0) level[y][x] = 6;
        }
    }

    private static String textureName(String name, int variant) { return variant == 0 ? name : name + "_" + (variant + 1); }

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
            int shared = 5101 + m * 997;
            double worst = 0;
            for (int k = 0; k < 4; k++) for (int j = 0; j < 4; j++) for (int i = 0; i < 16; i++) {
                int own = shared + 131 * (k + 1), other = shared + 131 * (j + 1);
                worst = Math.max(worst, Math.abs(seamNoise(15, i, 4, shared, own) - seamNoise(0, i, 4, shared, other))
                        - Math.abs(seamNoise(15, i, 4, shared, own) - seamNoise(14, i, 4, shared, own)) - 0.05);
            }
            System.out.printf("%s: seamless, mean shade step %.3f across the joins, %.3f inside a tile%n", MATERIAL_NAMES[m], across, inside);
            if (across > inside * 1.1 || worst > 0)
                throw new IllegalStateException(MATERIAL_NAMES[m] + " shows a seam: " + across + " across the joins against " + inside + ", pattern " + worst);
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

    private static void blockbench(Path root, Path environment, Path blocks) throws IOException {
        Path folder = root.resolve("art/blockbench");
        Files.createDirectories(folder);
        bbmodel(folder, "moon", 256, "environment", environment, List.of(FACES).stream().map(face -> "moon_" + face + ".png").toList());
        for (String name : MATERIALS) bbmodel(folder, name, 16, "block", blocks, List.of(name + ".png"));
    }
    private static void bbmodel(Path folder, String name, int size, String textureFolder, Path textures, List<String> files) throws IOException {
        String[] order = {"up", "east", "down", "west", "south", "north"};
        var textureJson = new ArrayList<String>();
        for (int i = 0; i < files.size(); i++) {
            String data = Base64.getEncoder().encodeToString(Files.readAllBytes(textures.resolve(files.get(i))));
            textureJson.add("    {\n      \"name\": \"" + files.get(i) + "\",\n      \"id\": \"" + i + "\",\n      \"uuid\": \"" + uuid(files.get(i))
                    + "\",\n      \"namespace\": \"beyondthecosmos\",\n      \"folder\": \"" + textureFolder + "\",\n      \"particle\": " + (i == 0)
                    + ",\n      \"width\": " + size + ",\n      \"height\": " + size + ",\n      \"render_mode\": \"default\",\n      \"source\": \"data:image/png;base64," + data + "\"\n    }");
        }
        var faceJson = new ArrayList<String>();
        for (int i = 0; i < 6; i++)
            faceJson.add("        \"" + order[i] + "\": { \"uv\": [0, 0, " + size + ", " + size + "], \"texture\": " + (files.size() == 6 ? i : 0) + " }");
        String element = uuid(name + "-cube");
        write(folder.resolve(name + ".bbmodel"), "{\n  \"meta\": { \"format_version\": \"4.10\", \"model_format\": \"java_block\", \"box_uv\": false },\n"
                + "  \"name\": \"" + name + "\",\n  \"model_identifier\": \"beyondthecosmos:" + name + "\",\n  \"visible_box\": [1, 1, 0],\n"
                + "  \"resolution\": { \"width\": " + size + ", \"height\": " + size + " },\n"
                + "  \"elements\": [\n    {\n      \"name\": \"" + name + "\",\n      \"from\": [0, 0, 0],\n      \"to\": [16, 16, 16],\n"
                + "      \"autouv\": 0,\n      \"color\": 0,\n      \"origin\": [8, 8, 8],\n      \"faces\": {\n" + String.join(",\n", faceJson)
                + "\n      },\n      \"uuid\": \"" + element + "\"\n    }\n  ],\n  \"outliner\": [\"" + element + "\"],\n  \"textures\": [\n"
                + String.join(",\n", textureJson) + "\n  ]\n}\n");
    }
    private static String uuid(String name) { return UUID.nameUUIDFromBytes(("beyondthecosmos:" + name).getBytes(StandardCharsets.UTF_8)).toString(); }

    private static void sheets(Path root, BufferedImage[] faces) throws IOException {
        var sheet = new BufferedImage(1060, 780, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(16, 22, 34));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setColor(new Color(220, 226, 232));
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        g.drawString("THE MOON / 256px per face / original pixel art (west = the near side, always toward Earth)", 16, 22);
        for (int f = 0; f < 6; f++) {
            int left = 12 + (f % 3) * 350, top = 44 + (f / 3) * 370;
            g.drawImage(faces[f], left, top, 336, 336, null);
            g.drawString(FACES[f], left + 4, top + 352);
        }
        g.dispose();
        ImageIO.write(sheet, "png", root.resolve("art/moon-face-sheet.png").toFile());

        int tile = 8 * 16 * 3;
        var tiled = new BufferedImage(MATERIALS.length * (tile + 12) + 12, 150 + tile + 20, BufferedImage.TYPE_INT_RGB);
        Graphics2D t = tiled.createGraphics();
        t.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        t.setColor(new Color(16, 22, 34));
        t.fillRect(0, 0, tiled.getWidth(), tiled.getHeight());
        t.setColor(new Color(220, 226, 232));
        t.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        for (int m = 0; m < MATERIALS.length; m++) {
            int left = 12 + m * (tile + 12);
            t.drawString(MATERIAL_NAMES[m] + ": its four variants, and tiled with them turned at random", left, 16);
            for (int variant = 0; variant < 4; variant++) t.drawImage(material(m, variant), left + variant * 98, 26, 96, 96, null);
            for (int by = 0; by < 8; by++) for (int bx = 0; bx < 8; bx++) {
                int[][] block = turned(levels(m, (int) (hash(bx, by, m, 99) * 4)), (int) (hash(bx, by, m, 101) * 4));
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    int[] c = PALETTES[m][block[y][x]];
                    t.setColor(new Color(c[0], c[1], c[2]));
                    t.fillRect(left + (bx * 16 + x) * 3, 140 + (by * 16 + y) * 3, 3, 3);
                }
            }
        }
        t.dispose();
        ImageIO.write(tiled, "png", root.resolve("art/lunar-materials-tiled.png").toFile());

        int w = 1024, h = 512, disc = 240;
        var map = new BufferedImage(w, h + 2 * disc + 70, BufferedImage.TYPE_INT_RGB);
        IntStream.range(0, h).parallel().forEach(row -> {
            for (int col = 0; col < w; col++) {
                double lat = 90 - (row + 0.5) * 180.0 / h, lon = -180 + (col + 0.5) * 360.0 / w, step = 180.0 / h;
                double[] p = MoonLandforms.direction(lat, lon), east = MoonLandforms.direction(lat, lon + step / Math.max(0.05, Math.cos(Math.toRadians(lat)))),
                        north = MoonLandforms.direction(Math.min(90, lat + step), lon);
                var field = MoonLandforms.at(p[0], p[1], p[2]);
                double slope = (MoonLandforms.at(east[0], east[1], east[2]).height() - field.height()) - (MoonLandforms.at(north[0], north[1], north[2]).height() - field.height());
                map.setRGB(col, row, surface(p, field, Math.floor(clamp(slope * 0.6 / 12, -1, 1) * 3) / 3).getRGB());
            }
        });
        Graphics2D d = map.createGraphics();
        d.setColor(new Color(16, 22, 34));
        d.fillRect(0, h, w, map.getHeight() - h);
        d.dispose();
        for (int side = 0; side < 2; side++) {
            int cx = w / 4 + side * w / 2, cy = h + 40 + disc;
            int far = side;
            IntStream.range(-disc, disc).parallel().forEach(j -> {
                for (int i = -disc; i < disc; i++) {
                    double sx = (i + 0.5) / disc, sy = -(j + 0.5) / disc, rr = sx * sx + sy * sy;
                    if (rr >= 1) continue;
                    double depth = Math.sqrt(1 - rr);
                    double[] p = far == 0 ? new double[] {-depth, sy, sx} : new double[] {depth, sy, -sx};
                    map.setRGB(cx + i, cy + j, surface(p, MoonLandforms.at(p[0], p[1], p[2]), 0).getRGB());
                }
            });
        }
        Graphics2D l = map.createGraphics();
        l.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        l.setColor(new Color(220, 226, 232));
        l.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        l.drawString("Latitude and east longitude, -180 to 180 (the near side in the middle). Below: the near side as seen from Earth, and the far side, both full.", 12, h + 22);
        l.dispose();
        ImageIO.write(map, "png", root.resolve("art/moon-map.png").toFile());
    }

    private static void write(Path file, String text) throws IOException { Files.writeString(file, text, StandardCharsets.UTF_8); }
    private static Color mix(Color a, Color b, double t) {
        t = clamp(t, 0, 1);
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }
    private static Color scale(Color c, double k) {
        return new Color((int) clamp(Math.round(c.getRed() * k), 0, 255), (int) clamp(Math.round(c.getGreen() * k), 0, 255), (int) clamp(Math.round(c.getBlue() * k), 0, 255));
    }
    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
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
    private static double tileNoise(int x, int y, int cell, int seed) { return tileNoise(x, y, cell, cell, seed); }
    private static double tileNoise(int x, int y, int cellX, int cellY, int seed) {
        int nx = 16 / cellX, ny = 16 / cellY;
        double fx = (double) x / cellX, fy = (double) y / cellY;
        int a = (int) Math.floor(fx), b = (int) Math.floor(fy);
        double u = smooth(fx - a), v = smooth(fy - b);
        return lerp(lerp(hash(Math.floorMod(a, nx), Math.floorMod(b, ny), 0, seed), hash(Math.floorMod(a + 1, nx), Math.floorMod(b, ny), 0, seed), u),
                lerp(hash(Math.floorMod(a, nx), Math.floorMod(b + 1, ny), 0, seed), hash(Math.floorMod(a + 1, nx), Math.floorMod(b + 1, ny), 0, seed), u), v);
    }
    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private MoonTexturePainter() {}
}
