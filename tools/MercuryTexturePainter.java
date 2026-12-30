import com.beyondthecosmos.world.MercuryLandforms;
import com.beyondthecosmos.world.MercuryLandforms.Region;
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
import javax.imageio.ImageIO;

/** Original, reproducible pixel artwork for Mercury. */
public final class MercuryTexturePainter {
    private static final int SIZE = 256;
    private static final double[][][] FRAMES = {
            {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{-1, 0, 0}, {0, -1, 0}, {0, 0, 1}}, {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}},
            {{1, 0, 0}, {0, 0, 1}, {0, -1, 0}}, {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}};
    private static final String[] FACES = {"top", "east", "bottom", "west", "south", "north"};
    private static final String[] MATERIALS = {"mercurian_regolith", "mercurian_rock", "bright_mercurian_regolith"};

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path assets = root.resolve("src/main/resources/assets/beyondthecosmos");
        Path environment = assets.resolve("textures/environment"), blocks = assets.resolve("textures/block");
        Files.createDirectories(environment);
        Files.createDirectories(blocks);
        var faces = new BufferedImage[6];
        for (int f = 0; f < 6; f++) {
            faces[f] = face(f);
            ImageIO.write(faces[f], "png", environment.resolve("mercury_" + FACES[f] + ".png").toFile());
            if (f == 5) ImageIO.write(faces[f], "png", environment.resolve("mercury.png").toFile());
        }
        for (String name : MATERIALS) for (int variant = 0; variant < 4; variant++) {
            var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image.setRGB(x, y, materialPixel(name, x, y, variant).getRGB());
            ImageIO.write(image, "png", blocks.resolve(textureName(name, variant) + ".png").toFile());
        }
        models(assets);
        blockbench(root, environment, blocks);
        sheets(root, faces);
        System.out.println("Built six 256px Mercury faces, three 16px Mercurian materials (four variants each), their models and "
                + "blockstates, four editable Blockbench models and two contact sheets.");
    }

    private static BufferedImage face(int f) {
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        double step = 2.0 / SIZE;
        for (int row = 0; row < SIZE; row++) for (int col = 0; col < SIZE; col++) {
            double u = 2 * (col + 0.5) / SIZE - 1, v = 1 - 2 * (row + 0.5) / SIZE;
            double[] p = point(f, u, v);
            var field = MercuryLandforms.at(p[0], p[1], p[2]);
            double[] east = point(f, u + step, v), north = point(f, u, v + step);
            double slope = (MercuryLandforms.at(east[0], east[1], east[2]).height() - field.height()) * -0.6
                    + (MercuryLandforms.at(north[0], north[1], north[2]).height() - field.height()) * 0.6;
            image.setRGB(col, row, surface(p, field, Math.floor(clamp(slope / 12, -1, 1) * 3) / 3).getRGB());
        }
        return image;
    }
    private static double[] point(int f, double u, double v) {
        double[][] frame = FRAMES[f];
        double x = frame[1][0] + u * frame[0][0] + v * frame[2][0], y = frame[1][1] + u * frame[0][1] + v * frame[2][1],
                z = frame[1][2] + u * frame[0][2] + v * frame[2][2], length = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / length, y / length, z / length};
    }

    private static final Color DARK = new Color(84, 83, 84), BASE = new Color(122, 115, 106), PALE = new Color(140, 132, 121),
            PLAINS = new Color(150, 137, 118), RIM = new Color(158, 150, 139), MASSIF = new Color(104, 99, 94),
            RAY = new Color(200, 200, 197), HOLLOW = new Color(180, 196, 212), SHADOW = new Color(26, 25, 25);

    private static Color surface(double[] p, MercuryLandforms.Field field, double shade) {
        double x = p[0], y = p[1], z = p[2];
        double mottle = noise(x * 30, y * 30, z * 30, 5), grain = noise(x * 120, y * 120, z * 120, 9);
        double t = Math.floor(clamp(0.5 + field.tone() * 0.55 + (mottle - 0.5) * 0.25, 0, 1) * 8) / 8;
        Color colour = t < 0.5 ? mix(DARK, BASE, t * 2) : mix(BASE, PALE, (t - 0.5) * 2);
        colour = mix(colour, PLAINS, Math.floor(clamp(field.plains(), 0, 1) * 4) / 4 * 0.55);
        if (field.rim() > 0.55) colour = mix(colour, RIM, Math.floor(field.rim() * 3) / 3 * 0.4);
        if (field.region() == Region.MASSIFS) colour = mix(colour, MASSIF, 0.35);
        if (field.ray() > 0.12) colour = mix(colour, RAY, Math.floor(clamp(field.ray(), 0, 1) * 4) / 4 * 0.7);
        if (field.hollows() > 0.25 && noise(x * 70, y * 70, z * 70, 13) > 0.45) colour = mix(colour, HOLLOW, Math.floor(field.hollows() * 3) / 3 * 0.75);
        boolean rugged = field.region() == Region.MASSIFS || field.region() == Region.CHAOTIC_TERRAIN;
        colour = scale(colour, 1 + shade * (rugged ? 0.3 : 0.22));
        if (field.ice() > 0.3) colour = mix(colour, SHADOW, Math.floor(field.ice() * 3) / 3);
        return scale(colour, grain < 0.3 ? 0.96 : grain > 0.72 ? 1.04 : 1);
    }

    private static final int[][][] PALETTES = {
            {{94, 88, 81}, {106, 99, 91}, {118, 110, 101}, {131, 123, 113}, {145, 136, 125}},
            {{50, 50, 52}, {60, 59, 60}, {70, 68, 68}, {82, 79, 77}, {96, 92, 88}},
            {{150, 158, 166}, {163, 171, 179}, {177, 185, 192}, {190, 197, 203}, {205, 210, 215}}};

    static Color materialPixel(String name, int x, int y, int variant) {
        int material = List.of(MATERIALS).indexOf(name), seed = 4409 + material * 977;
        x = Math.floorMod(x, 16); y = Math.floorMod(y, 16);
        if (x == 0 || x == 15 || y == 0 || y == 15) {
            int along = x == 0 || x == 15 ? y : x;
            along = Math.min(along, 15 - along);
            double edge = hash(along, 7, 0, seed);
            return tone(material, edge < 0.12 ? 0 : edge < 0.32 ? 1 : edge < 0.68 ? 2 : edge < 0.9 ? 3 : 4);
        }
        double grain = hash(x, y, variant, seed), cluster = hash(x / 2, y / 2, variant, seed + 59), detail = hash((x + 1) / 2, (y + 1) / 2, variant, seed + 83);
        int level;
        switch (material) {
            case 0 -> {
                double value = grain * 0.7 + cluster * 0.3;
                level = value < 0.2 ? 0 : value < 0.38 ? 1 : value < 0.62 ? 2 : value < 0.82 ? 3 : 4;
                if (hash(x / 3, y / 3, variant, seed + 11) > 0.9 && grain > 0.55) level = 4;
                if (hash(x, y, variant, seed + 13) > 0.96) level = 0;
            }
            case 1 -> {
                double value = cluster * 0.45 + detail * 0.3 + grain * 0.25;
                level = value < 0.28 ? 0 : value < 0.44 ? 1 : value < 0.6 ? 2 : value < 0.78 ? 3 : 4;
                if (hash(x, y, variant, seed + 7) > 0.92) level = 0;
                if ((x * 3 + y + variant * 5) % 11 == 0 && grain < 0.45) level = Math.max(0, level - 2);
            }
            default -> {
                double value = cluster * 0.4 + detail * 0.35 + grain * 0.25;
                level = value < 0.24 ? 0 : value < 0.42 ? 1 : value < 0.6 ? 2 : value < 0.8 ? 3 : 4;
                if ((x + y * 2 + variant * 3) % 7 == 0 && grain > 0.4) level = Math.min(4, level + 1);
            }
        }
        return tone(material, level);
    }
    private static Color tone(int material, int level) {
        int[] c = PALETTES[material][Math.max(0, Math.min(4, level))];
        return new Color(c[0], c[1], c[2]);
    }
    private static String textureName(String name, int variant) { return variant == 0 ? name : name + "_" + (variant + 1); }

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
        bbmodel(folder, "mercury", 256, "environment", environment, List.of(FACES).stream().map(face -> "mercury_" + face + ".png").toList());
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
        g.drawString("MERCURY / 256px per face / original pixel art", 16, 22);
        for (int f = 0; f < 6; f++) {
            int left = 12 + (f % 3) * 350, top = 44 + (f / 3) * 370;
            g.drawImage(faces[f], left, top, 336, 336, null);
            g.drawString(FACES[f], left + 4, top + 352);
        }
        g.dispose();
        ImageIO.write(sheet, "png", root.resolve("art/mercury-face-sheet.png").toFile());
        var tiled = new BufferedImage(3 * 8 * 16 + 40, 8 * 16 + 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D t = tiled.createGraphics();
        t.setColor(new Color(16, 22, 34));
        t.fillRect(0, 0, tiled.getWidth(), tiled.getHeight());
        for (int m = 0; m < 3; m++) for (int by = 0; by < 8; by++) for (int bx = 0; bx < 8; bx++) {
            int variant = (int) (hash(bx, by, m, 99) * 4), turn = (int) (hash(bx, by, m, 101) * 4);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                int sx = x, sy = y;
                for (int r = 0; r < turn; r++) { int keep = sx; sx = 15 - sy; sy = keep; }
                tiled.setRGB(10 + m * (8 * 16 + 10) + bx * 16 + x, 20 + by * 16 + y, materialPixel(MATERIALS[m], sx, sy, variant).getRGB());
            }
        }
        t.dispose();
        ImageIO.write(tiled, "png", root.resolve("art/mercurian-materials-tiled.png").toFile());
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
    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private MercuryTexturePainter() {}
}
