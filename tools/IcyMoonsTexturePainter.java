import com.beyondthecosmos.world.IcyMoonLandforms;
import com.beyondthecosmos.world.IcyMoonLandforms.Field;
import com.beyondthecosmos.world.IcyMoonLandforms.Moon;
import com.beyondthecosmos.world.IcyMoonLandforms.Region;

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

/** The ground blocks of Saturn's icy moons, reproducible. */
public final class IcyMoonsTexturePainter {
    static final String[] MATERIALS = {"ice_regolith", "dusky_ice_regolith", "hard_ice", "bright_ice", "cassini_dust"};
    private static final int[][][] PALETTES = {
            {{170, 173, 176}, {185, 188, 190}, {199, 201, 202}, {213, 214, 214}, {227, 227, 225}},
            {{112, 114, 118}, {125, 127, 130}, {138, 140, 142}, {152, 153, 154}, {167, 167, 166}},
            {{104, 118, 133}, {118, 132, 146}, {132, 146, 159}, {148, 160, 171}, {164, 175, 184}},
            {{192, 212, 228}, {207, 224, 236}, {221, 234, 243}, {235, 243, 249}, {248, 251, 253}},
            {{24, 18, 14}, {33, 25, 19}, {43, 33, 25}, {55, 42, 32}, {69, 54, 41}}};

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
        blockSheet(root.resolve("art/icy-moons-blocks-sheet.png"));
        groundSheet(root.resolve("art/icy-moons-ground-sheet.png"));
        System.out.println("Painted five 16 px icy-moon materials (four variants each), their models, and two sheets");
    }

    static int pixel(String name, int x, int y, int variant) {
        int material = List.of(MATERIALS).indexOf(name), seed = 7103 + material * 613;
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
            case 0, 1 -> {
                double value = grain * 0.65 + cluster * 0.35;
                level = value < 0.2 ? 0 : value < 0.38 ? 1 : value < 0.62 ? 2 : value < 0.82 ? 3 : 4;
                if (hash(x / 3, y / 3, variant, seed + 11) > 0.9 && grain > 0.55) level = 4;
                if (hash(x, y, variant, seed + 13) > 0.965) level = 0;
            }
            case 2 -> {
                double value = cluster * 0.5 + detail * 0.3 + grain * 0.2;
                level = value < 0.26 ? 0 : value < 0.44 ? 1 : value < 0.62 ? 2 : value < 0.8 ? 3 : 4;
                if (hash(x - y + 16, variant, 3, seed + 7) > 0.86 && hash((x + y) / 5, variant, 5, seed + 9) > 0.55) level = Math.max(0, level - 2);
            }
            case 3 -> {
                double value = cluster * 0.5 + detail * 0.3 + grain * 0.2;
                level = value < 0.2 ? 0 : value < 0.4 ? 1 : value < 0.62 ? 2 : value < 0.82 ? 3 : 4;
                if (hash(x, y, variant, seed + 17) > 0.95) level = 4;
            }
            default -> {
                double value = cluster * 0.45 + grain * 0.4 + detail * 0.15;
                level = value < 0.22 ? 0 : value < 0.42 ? 1 : value < 0.64 ? 2 : value < 0.84 ? 3 : 4;
                if (hash(x, y, variant, seed + 19) > 0.975) level = 4;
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
        int scale = 3, across = 10, down = 6, w = across * 16 * scale, h = down * 16 * scale, gap = 14, top = 26;
        var sheet = new BufferedImage(gap + MATERIALS.length * (w + gap), top + h + gap, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(12, 12, 14)); g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14)); g.setColor(new Color(225, 225, 225));
        String[] labels = {"Ice Regolith", "Dusky Ice Regolith", "Hard Ice", "Bright Ice", "Cassini Dust"};
        for (int m = 0; m < MATERIALS.length; m++) {
            int left = gap + m * (w + gap);
            g.drawString(labels[m], left, 18);
            for (int by = 0; by < down; by++) for (int bx = 0; bx < across; bx++) {
                int variant = (int) (hash(bx, by, m, 99) * 4), turn = (int) (hash(bx, by, m, 101) * 4);
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    int sx = x, sy = y;
                    for (int t = 0; t < turn; t++) { int k = sx; sx = sy; sy = 15 - k; }
                    int colour = pixel(MATERIALS[m], sx, sy, variant);
                    for (int py = 0; py < scale; py++) for (int px = 0; px < scale; px++)
                        sheet.setRGB(left + (bx * 16 + x) * scale + px, top + (by * 16 + y) * scale + py, colour);
                }
            }
        }
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }

    private static void groundSheet(Path to) throws IOException {
        Moon[] moons = {IcyMoonLandforms.RHEA, IcyMoonLandforms.DIONE, IcyMoonLandforms.IAPETUS};
        int w = 1080, h = 540, gap = 14, top = 26;
        double[][] close = {{-14.1, -112.1, 12}, {-12, -262, 26}, {0, -207, 24}};
        String[] closeNames = {"Inktomi and its rays", "the ice cliffs of the trailing side", "the ridge, and its white-capped western peaks"};
        var sheet = new BufferedImage(gap * 3 + w + h, moons.length * (top + h) + gap, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(12, 12, 14)); g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14)); g.setColor(new Color(225, 225, 225));
        for (int m = 0; m < moons.length; m++) {
            int y0 = m * (top + h) + top;
            g.drawString(moons[m].name.substring(0, 1).toUpperCase() + moons[m].name.substring(1) + ": the ground, by the block on top", gap, y0 - 8);
            BufferedImage map = groundMap(moons[m], w, h, -180, 180, 90, -90);
            g.drawImage(map, gap, y0, null);
            g.drawString(closeNames[m], gap * 2 + w, y0 - 8);
            g.drawImage(groundMap(moons[m], h, h, close[m][1] - close[m][2], close[m][1] + close[m][2], close[m][0] + close[m][2], close[m][0] - close[m][2]), gap * 2 + w, y0, null);
        }
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }

    static BufferedImage groundMap(Moon moon, int w, int h, double lonFrom, double lonTo, double latFrom, double latTo) {
        double[] height = new double[w * h];
        int[] colour = new int[w * h];
        for (int py = 0; py < h; py++) for (int px = 0; px < w; px++) {
            double lat = latFrom + (latTo - latFrom) * (py + 0.5) / h, lon = lonFrom + (lonTo - lonFrom) * (px + 0.5) / w;
            double[] d = IcyMoonLandforms.direction(lat, lon);
            Field field = IcyMoonLandforms.at(moon, d[0], d[1], d[2]);
            height[py * w + px] = field.height();
            colour[py * w + px] = topColour(field.region(), px, py);
        }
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
    static int topColour(Region region, int px, int py) {
        int material = switch (region) {
            case CRATERED_PLAINS -> 0;
            case DUSKY_PLAINS -> 1;
            case RIDGE -> 4;
            case FRESH_ICE -> 3;
            case DARK_GROUND -> 4;
        };
        return tone(material, 2);
    }

    static double hash(int x, int y, int z, int seed) {
        int h = seed + x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0x7FFFFFFF) / (double) 0x7FFFFFFF;
    }

    private IcyMoonsTexturePainter() {}
}
