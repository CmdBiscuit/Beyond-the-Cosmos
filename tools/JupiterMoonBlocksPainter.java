import com.beyondthecosmos.world.JupiterMoonLandforms;
import com.beyondthecosmos.world.JupiterMoonLandforms.Field;
import com.beyondthecosmos.world.JupiterMoonLandforms.Moon;
import com.beyondthecosmos.world.JupiterMoonLandforms.Region;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The ground blocks of Jupiter's four big moons, reproducible. */
public final class JupiterMoonBlocksPainter {
    static final String[] MATERIALS = {"sulphur_regolith", "red_sulphur", "sulphur_frost", "ionian_basalt", "ionian_rock", "stained_ice",
            "seafloor_rock", "dark_regolith", "grooved_ice", "callistan_dust", "dirty_ice"};
    static final String[] LABELS = {"Sulphur Regolith", "Red Sulphur", "Sulphur Frost", "Ionian Basalt", "Ionian Rock", "Stained Ice",
            "Seafloor Rock", "Dark Regolith", "Grooved Ice", "Callistan Dust", "Dirty Ice"};
    private static final int[][][] PALETTES = {
            {{150, 118, 40}, {178, 145, 52}, {204, 172, 70}, {226, 198, 96}, {242, 222, 130}},
            {{98, 40, 22}, {122, 52, 28}, {146, 66, 34}, {170, 84, 44}, {194, 104, 56}},
            {{200, 196, 170}, {214, 210, 186}, {228, 225, 203}, {240, 238, 220}, {250, 249, 236}},
            {{18, 16, 14}, {28, 25, 22}, {40, 36, 31}, {54, 49, 42}, {70, 64, 55}},
            {{104, 92, 70}, {120, 107, 82}, {137, 123, 95}, {154, 139, 108}, {171, 156, 122}},
            {{96, 58, 38}, {116, 74, 50}, {138, 92, 64}, {160, 112, 80}, {182, 134, 98}},
            {{30, 34, 36}, {40, 45, 47}, {52, 58, 60}, {66, 72, 74}, {150, 155, 150}},
            {{44, 38, 34}, {56, 49, 43}, {69, 61, 53}, {83, 74, 64}, {98, 88, 76}},
            {{150, 144, 132}, {166, 160, 148}, {182, 176, 164}, {198, 192, 180}, {214, 209, 198}},
            {{26, 21, 17}, {34, 28, 22}, {43, 36, 29}, {53, 45, 36}, {66, 56, 45}},
            {{70, 70, 72}, {84, 84, 86}, {98, 98, 100}, {114, 113, 114}, {130, 129, 128}}};

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path assets = root.resolve("src/main/resources/assets/beyondthecosmos"), blocks = assets.resolve("textures/block");
        Files.createDirectories(blocks);
        for (String name : MATERIALS) for (int variant = 0; variant < 4; variant++) {
            var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image.setRGB(x, y, pixel(name, x, y, variant));
            ImageIO.write(image, "png", blocks.resolve(textureName(name, variant) + ".png").toFile());
        }
        models(assets);
        Files.createDirectories(root.resolve("art"));
        blockSheet(root.resolve("art/jupiter-moons-blocks-sheet.png"));
        if (args.length < 2 || !args[1].equals("--no-ground")) groundSheet(root.resolve("art/jupiter-moons-ground-sheet.png"));
        System.out.println("Painted eleven 16 px Jupiter-moon materials (four variants each), their models, and the sheets");
    }

    static int pixel(String name, int x, int y, int variant) {
        int material = List.of(MATERIALS).indexOf(name), seed = 8209 + material * 571;
        x = Math.floorMod(x, 16); y = Math.floorMod(y, 16);
        if (x == 0 || x == 15 || y == 0 || y == 15) {
            int along = x == 0 || x == 15 ? y : x;
            along = Math.min(along, 15 - along);
            double edge = hash(along, 7, 0, seed);
            int level = edge < 0.12 ? 0 : edge < 0.32 ? 1 : edge < 0.68 ? 2 : edge < 0.9 ? 3 : 4;
            if (name.equals("seafloor_rock")) level = Math.min(level, 3);
            return tone(material, level);
        }
        double grain = hash(x, y, variant, seed), cluster = hash(x / 2, y / 2, variant, seed + 59), detail = hash((x + 1) / 2, (y + 1) / 2, variant, seed + 83);
        int level;
        switch (name) {
            case "sulphur_regolith", "red_sulphur", "dark_regolith", "callistan_dust" -> {
                double value = grain * 0.65 + cluster * 0.35;
                level = value < 0.2 ? 0 : value < 0.38 ? 1 : value < 0.62 ? 2 : value < 0.82 ? 3 : 4;
                if (hash(x / 3, y / 3, variant, seed + 11) > 0.9 && grain > 0.55) level = 4;
                if (hash(x, y, variant, seed + 13) > 0.965) level = 0;
            }
            case "sulphur_frost" -> {
                double value = cluster * 0.5 + detail * 0.3 + grain * 0.2;
                level = value < 0.2 ? 0 : value < 0.4 ? 1 : value < 0.62 ? 2 : value < 0.82 ? 3 : 4;
                if (hash(x, y, variant, seed + 17) > 0.95) level = 4;
            }
            case "ionian_basalt" -> {
                double value = cluster * 0.45 + grain * 0.4 + detail * 0.15;
                level = value < 0.22 ? 0 : value < 0.42 ? 1 : value < 0.64 ? 2 : value < 0.84 ? 3 : 4;
                if (hash(x, y, variant, seed + 19) > 0.9) level = 0;
                if (hash(x, y, variant, seed + 23) > 0.975) level = 4;
            }
            case "ionian_rock", "seafloor_rock" -> {
                double value = cluster * 0.5 + detail * 0.3 + grain * 0.2;
                level = value < 0.26 ? 0 : value < 0.44 ? 1 : value < 0.62 ? 2 : value < 0.8 ? 3 : 4;
                if (name.equals("seafloor_rock")) level = Math.min(level, 3);
                if (hash(x - y + 16, variant, 3, seed + 7) > 0.86 && hash((x + y) / 5, variant, 5, seed + 9) > 0.55) level = Math.max(0, level - 2);
                if (name.equals("seafloor_rock") && hash(x, y, variant, seed + 29) > 0.985) level = 4;
            }
            case "grooved_ice" -> {
                double value = cluster * 0.45 + detail * 0.3 + grain * 0.25;
                level = value < 0.22 ? 0 : value < 0.42 ? 1 : value < 0.64 ? 2 : value < 0.84 ? 3 : 4;
                if (hash(x, y, variant, seed + 31) > 0.96) level = 4;
            }
            default -> {
                double value = cluster * 0.5 + detail * 0.3 + grain * 0.2;
                level = value < 0.26 ? 0 : value < 0.44 ? 1 : value < 0.62 ? 2 : value < 0.8 ? 3 : 4;
                if (hash(x - y + 16, variant, 3, seed + 7) > 0.86 && hash((x + y) / 5, variant, 5, seed + 9) > 0.55) level = Math.max(0, level - 2);
                if (name.equals("dirty_ice") && hash(x, y, variant, seed + 37) > 0.88) level = 0;
            }
        }
        return tone(material, level);
    }
    private static int tone(int material, int level) {
        int[] c = PALETTES[material][Math.max(0, Math.min(4, level))];
        return (c[0] << 16) | (c[1] << 8) | c[2];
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
    private static void write(Path file, String text) throws IOException { Files.writeString(file, text, StandardCharsets.UTF_8); }

    private static void blockSheet(Path to) throws IOException {
        int scale = 3, across = 8, down = 6, w = across * 16 * scale, h = down * 16 * scale, gap = 14, top = 26, perRow = 4;
        int rows = (MATERIALS.length + perRow - 1) / perRow;
        var sheet = new BufferedImage(gap + perRow * (w + gap), rows * (top + h + gap) + gap, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(12, 12, 14)); g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14)); g.setColor(new Color(225, 225, 225));
        for (int m = 0; m < MATERIALS.length; m++) {
            int left = gap + (m % perRow) * (w + gap), upper = (m / perRow) * (top + h + gap) + top;
            g.drawString(LABELS[m], left, upper - 8);
            for (int by = 0; by < down; by++) for (int bx = 0; bx < across; bx++) {
                int variant = (int) (hash(bx, by, m, 99) * 4), turn = (int) (hash(bx, by, m, 101) * 4);
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    int sx = x, sy = y;
                    for (int t = 0; t < turn; t++) { int k = sx; sx = sy; sy = 15 - k; }
                    int colour = pixel(MATERIALS[m], sx, sy, variant);
                    for (int py = 0; py < scale; py++) for (int px = 0; px < scale; px++)
                        sheet.setRGB(left + (bx * 16 + x) * scale + px, upper + (by * 16 + y) * scale + py, colour);
                }
            }
        }
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }

    private static void groundSheet(Path to) throws IOException {
        Moon[] moons = {JupiterMoonLandforms.IO, JupiterMoonLandforms.EUROPA, JupiterMoonLandforms.GANYMEDE, JupiterMoonLandforms.CALLISTO};
        int w = 1080, h = 540, gap = 14, top = 26;
        double[][] close = {{13.0, JupiterMoonLandforms.west(308.8), 6}, {-46.5, JupiterMoonLandforms.west(178), 5}, {0, JupiterMoonLandforms.west(165), 14}, {14.7, JupiterMoonLandforms.west(56.0), 20}};
        String[] closeNames = {"Loki Patera and its lava lake", "Thera and Thrace Maculae among the cracks", "the pale bands by Uruk Sulcus", "Valhalla and its rings"};
        var sheet = new BufferedImage(gap * 3 + w + h, moons.length * (top + h) + gap, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(12, 12, 14)); g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14)); g.setColor(new Color(225, 225, 225));
        for (int m = 0; m < moons.length; m++) {
            int y0 = m * (top + h) + top;
            g.drawString(moons[m].name.substring(0, 1).toUpperCase() + moons[m].name.substring(1) + ": the ground, by the block on top", gap, y0 - 8);
            g.drawImage(groundMap(moons[m], w, h, -180, 180, 90, -90), gap, y0, null);
            g.drawString(closeNames[m], gap * 2 + w, y0 - 8);
            g.drawImage(groundMap(moons[m], h, h, close[m][1] - close[m][2], close[m][1] + close[m][2], close[m][0] + close[m][2], close[m][0] - close[m][2]), gap * 2 + w, y0, null);
        }
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }

    static BufferedImage groundMap(Moon moon, int w, int h, double lonFrom, double lonTo, double latFrom, double latTo) {
        double[] height = new double[w * h];
        int[] colour = new int[w * h];
        java.util.stream.IntStream.range(0, h).parallel().forEach(py -> {
            for (int px = 0; px < w; px++) {
                double lat = latFrom + (latTo - latFrom) * (py + 0.5) / h, lon = lonFrom + (lonTo - lonFrom) * (px + 0.5) / w;
                double[] d = JupiterMoonLandforms.direction(lat, lon);
                Field field = JupiterMoonLandforms.ground(moon, d[0], d[1], d[2]);
                height[py * w + px] = Double.isNaN(field.lava()) ? field.height() : field.lava();
                colour[py * w + px] = topColour(field.region());
            }
        });
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        double degreesPerPixel = Math.abs(lonTo - lonFrom) / w, blocksPerPixel = degreesPerPixel * moon.unit / 0.45;
        for (int py = 0; py < h; py++) for (int px = 0; px < w; px++) {
            double here = height[py * w + px], east = height[py * w + Math.floorMod(px + 1, w)], south = height[Math.min(h - 1, py + 1) * w + px];
            double slope = ((here - east) * -0.6 + (here - south) * 0.6) / Math.max(1, blocksPerPixel);
            double shade = 1 + Math.max(-0.45, Math.min(0.45, slope * 1.6));
            int c = colour[py * w + px];
            int r = (int) Math.max(0, Math.min(255, ((c >> 16) & 255) * shade)), gr = (int) Math.max(0, Math.min(255, ((c >> 8) & 255) * shade)), b = (int) Math.max(0, Math.min(255, (c & 255) * shade));
            image.setRGB(px, py, (r << 16) | (gr << 8) | b);
        }
        return image;
    }
    static int topColour(Region region) {
        return switch (region) {
            case SULPHUR_PLAINS -> tone(0, 2);
            case RED_SULPHUR -> tone(1, 2);
            case SULPHUR_FROST -> tone(2, 2);
            case LAVA_FLOWS -> tone(3, 2);
            case LAVA_LAKE -> 0xE0581A;
            case MOUNTAINS -> tone(4, 2);
            case LINEAE, CHAOS -> tone(5, 2);
            case DARK_TERRAIN -> tone(7, 2);
            case GROOVED_TERRAIN -> tone(8, 2);
            case DARK_PLAINS -> tone(9, 2);
            case EUROPA_FRESH_ICE, GANYMEDE_FRESH_ICE, CALLISTO_FRESH_ICE -> 0xDDEAF3;
            default -> 0xC7C9CA;
        };
    }

    static double hash(int x, int y, int z, int seed) {
        int h = seed + x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0x7FFFFFFF) / (double) 0x7FFFFFFF;
    }

    private JupiterMoonBlocksPainter() {}
}
