import com.beyondthecosmos.world.TitanLandforms;
import com.beyondthecosmos.world.TitanLandforms.Field;
import com.beyondthecosmos.world.TitanLandforms.Region;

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

/** The ground blocks of Titan's world, reproducible. */
public final class TitanBlocksPainter {
    static final String[] MATERIALS = {"organic_sand", "ice_pebbles", "tholin_mud", "xanadu_ice"};
    static final String[] LABELS = {"Organic Sand", "Ice Pebbles", "Tholin Mud", "Xanadu Ice"};
    private static final int[][][] PALETTES = {
            {{58, 42, 30}, {70, 52, 37}, {84, 63, 45}, {98, 75, 54}, {114, 88, 64}},
            {{92, 74, 58}, {108, 88, 70}, {170, 165, 155}, {196, 192, 184}, {220, 217, 210}},
            {{28, 20, 14}, {36, 26, 18}, {45, 33, 23}, {55, 41, 29}, {74, 58, 42}},
            {{170, 166, 158}, {186, 182, 174}, {201, 197, 190}, {216, 213, 206}, {231, 229, 223}}};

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
        Files.createDirectories(assets.resolve("textures/item"));
        ImageIO.write(bucket(), "png", assets.resolve("textures/item/liquid_methane_bucket.png").toFile());
        Files.createDirectories(root.resolve("art"));
        blockSheet(root.resolve("art/titan-blocks-sheet.png"));
        if (args.length < 2 || !args[1].equals("--no-ground")) groundSheet(root.resolve("art/titan-ground-sheet.png"));
        System.out.println("Painted Titan's four 16 px materials (four variants each), its liquid's bucket, their models, and the sheets");
    }

    static int pixel(String name, int x, int y, int variant) {
        int material = List.of(MATERIALS).indexOf(name), seed = 9311 + material * 607;
        x = Math.floorMod(x, 16); y = Math.floorMod(y, 16);
        if (x == 0 || x == 15 || y == 0 || y == 15) {
            int along = x == 0 || x == 15 ? y : x;
            along = Math.min(along, 15 - along);
            double edge = hash(along, 7, 0, seed);
            int level = edge < 0.12 ? 0 : edge < 0.32 ? 1 : edge < 0.68 ? 2 : edge < 0.9 ? 3 : 4;
            if (name.equals("ice_pebbles")) level = edge > 0.85 ? 4 : edge > 0.7 ? 3 : edge < 0.35 ? 0 : 1;
            if (name.equals("tholin_mud")) level = Math.min(level, 3);
            return tone(material, level);
        }
        double grain = hash(x, y, variant, seed), cluster = hash(x / 2, y / 2, variant, seed + 59), detail = hash((x + 1) / 2, (y + 1) / 2, variant, seed + 83);
        int level;
        switch (name) {
            case "organic_sand" -> {
                double value = grain * 0.6 + cluster * 0.4;
                level = value < 0.2 ? 0 : value < 0.38 ? 1 : value < 0.62 ? 2 : value < 0.82 ? 3 : 4;
                if ((y + variant + (int) (hash(x / 5, variant, 2, seed + 7) * 2)) % 5 == 0 && level > 0) level--;
            }
            case "ice_pebbles" -> {
                level = grain < 0.5 ? 0 : 1;
                for (int k = 0; k < 24; k++) {
                    double cx = 0.5 + hash(k, variant, 1, seed + 11) * 15, cy = 0.5 + hash(k, variant, 2, seed + 11) * 15, r = 0.55 + hash(k, variant, 3, seed + 11) * 0.7;
                    double d = Math.hypot(x - cx, y - cy);
                    if (d < r) level = Math.max(level, d < r * 0.5 ? 4 : 3);
                }
            }
            case "tholin_mud" -> {
                double value = cluster * 0.5 + detail * 0.3 + grain * 0.2;
                level = value < 0.25 ? 0 : value < 0.45 ? 1 : value < 0.65 ? 2 : 3;
                if (hash(x, y, variant, seed + 13) > 0.97) level = 4;
            }
            default -> {
                double value = cluster * 0.5 + detail * 0.3 + grain * 0.2;
                level = value < 0.26 ? 0 : value < 0.44 ? 1 : value < 0.62 ? 2 : value < 0.8 ? 3 : 4;
                if (hash(x - y + 16, variant, 3, seed + 7) > 0.86 && hash((x + y) / 5, variant, 5, seed + 9) > 0.55) level = Math.max(0, level - 2);
            }
        }
        return tone(material, level);
    }
    private static int tone(int material, int level) {
        int[] c = PALETTES[material][Math.max(0, Math.min(4, level))];
        return (c[0] << 16) | (c[1] << 8) | c[2];
    }
    private static String textureName(String name, int variant) { return variant == 0 ? name : name + "_" + (variant + 1); }

    static BufferedImage bucket() {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int dark = 0xFF3A3A3E, mid = 0xFF6C6D72, light = 0xFFA9AAB0, rim = 0xFFC9CACF;
        int liquid = 0xFF5A3816, liquidLight = 0xFF7A4E22;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int colour = 0;
            double hx = x - 7.5, hy = y - 6.5;
            if (y <= 5 && Math.abs(Math.hypot(hx, hy * 1.4) - 6.2) < 0.7) colour = dark;
            if (y >= 5 && y <= 14) {
                double half = 6.5 - (y - 5) * 0.28;
                if (Math.abs(x - 7.5) <= half) {
                    colour = x - 7.5 < -half + 1.2 ? dark : x - 7.5 > half - 1.2 ? dark : mid;
                    if (y == 14) colour = dark;
                    if (Math.abs(x - 7.5 + 2) < 0.6 && y > 7 && y < 13) colour = light;
                }
            }
            if (y == 5 && Math.abs(x - 7.5) <= 6.5) colour = rim;
            if (y == 6 && Math.abs(x - 7.5) <= 5.4) colour = (x + y) % 5 == 0 ? liquidLight : liquid;
            image.setRGB(x, y, colour);
        }
        return image;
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
        write(assets.resolve("blockstates/liquid_methane.json"), "{\n  \"variants\": {\n    \"\": { \"model\": \"beyondthecosmos:block/liquid_methane\" }\n  }\n}\n");
        write(assets.resolve("models/block/liquid_methane.json"), "{\n  \"textures\": {\n    \"particle\": \"minecraft:block/water_still\"\n  }\n}\n");
        write(assets.resolve("models/item/liquid_methane_bucket.json"), "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": {\n    \"layer0\": \"beyondthecosmos:item/liquid_methane_bucket\"\n  }\n}\n");
    }
    private static void write(Path file, String text) throws IOException { Files.writeString(file, text, StandardCharsets.UTF_8); }

    private static void blockSheet(Path to) throws IOException {
        int scale = 3, across = 8, down = 6, w = across * 16 * scale, h = down * 16 * scale, gap = 14, top = 26;
        var sheet = new BufferedImage(gap + MATERIALS.length * (w + gap), top + h + gap, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(12, 12, 14)); g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14)); g.setColor(new Color(225, 225, 225));
        for (int m = 0; m < MATERIALS.length; m++) {
            int left = gap + m * (w + gap);
            g.drawString(LABELS[m], left, 18);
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
        int w = 1080, h = 540, gap = 14, top = 26;
        var sheet = new BufferedImage(gap * 3 + w + h, 2 * (top + h) + gap, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(12, 12, 14)); g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14)); g.setColor(new Color(225, 225, 225));
        g.drawString("Titan: the ground, by the block on top (seas and lakes dark)", gap, top - 8);
        g.drawImage(groundMap(w, h, -180, 180, 90, -90), gap, top, null);
        g.drawString("Kraken Mare and Ligeia Mare, from 50 north to the pole", gap * 2 + w, top - 8);
        g.drawImage(groundMap(h, h, TitanLandforms.west(340), TitanLandforms.west(220), 90, 50), gap * 2 + w, top, null);
        int y1 = 2 * top + h;
        double lonHalf = w / 2.0 / (TitanLandforms.BLOCKS_PER_DEGREE * Math.cos(Math.toRadians(7))), latHalf = h / 2.0 / TitanLandforms.BLOCKS_PER_DEGREE;
        g.drawString("the dune sea of Belet, block by block (" + w + " by " + h + " blocks round 7 south, 255 west)", gap, y1 - 8);
        g.drawImage(groundMap(w, h, TitanLandforms.west(255) - lonHalf, TitanLandforms.west(255) + lonHalf, -7 + latHalf, -7 - latHalf, true), gap, y1, null);
        g.drawString("Xanadu and Mithrim Montes", gap * 2 + w, y1 - 8);
        g.drawImage(groundMap(h, h, TitanLandforms.west(160), TitanLandforms.west(50), 30, -50), gap * 2 + w, y1, null);
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }
    static BufferedImage groundMap(int w, int h, double lonFrom, double lonTo, double latFrom, double latTo) {
        return groundMap(w, h, lonFrom, lonTo, latFrom, latTo, false);
    }
    static BufferedImage groundMap(int w, int h, double lonFrom, double lonTo, double latFrom, double latTo, boolean dunes) {
        double[] height = new double[w * h];
        int[] colour = new int[w * h];
        java.util.stream.IntStream.range(0, h).parallel().forEach(py -> {
            for (int px = 0; px < w; px++) {
                double lat = latFrom + (latTo - latFrom) * (py + 0.5) / h, lon = lonFrom + (lonTo - lonFrom) * (px + 0.5) / w;
                double[] d = TitanLandforms.direction(lat, lon);
                Field field = TitanLandforms.at(d[0], d[1], d[2]);
                boolean wet = field.region() == Region.SEA || field.region() == Region.LAKE;
                height[py * w + px] = wet ? TitanLandforms.SEA_LEVEL : field.height() + (dunes ? TitanLandforms.duneRelief(field, lat, lon) : 0);
                colour[py * w + px] = wet ? (field.region() == Region.SEA ? 0x2A1C10 : 0x3A2614) : topColour(field.region());
            }
        });
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        double degreesPerPixel = Math.abs(lonTo - lonFrom) / w, blocksPerPixel = degreesPerPixel * TitanLandforms.BLOCKS_PER_DEGREE;
        for (int py = 0; py < h; py++) for (int px = 0; px < w; px++) {
            double here = height[py * w + px], east = height[py * w + Math.floorMod(px + 1, w)], south = height[Math.min(h - 1, py + 1) * w + px];
            double slope = ((here - east) * -0.6 + (here - south) * 0.6) / Math.max(1, blocksPerPixel);
            double shade = 1 + Math.max(-0.45, Math.min(0.45, slope * 4));
            int c = colour[py * w + px];
            int r = (int) Math.max(0, Math.min(255, ((c >> 16) & 255) * shade)), gr = (int) Math.max(0, Math.min(255, ((c >> 8) & 255) * shade)), b = (int) Math.max(0, Math.min(255, (c & 255) * shade));
            image.setRGB(px, py, (r << 16) | (gr << 8) | b);
        }
        return image;
    }
    static int topColour(Region region) {
        return switch (region) {
            case DUNES, PLAINS -> tone(0, 2);
            case PEBBLES -> tone(1, 2);
            case SHORE -> tone(2, 3);
            case XANADU, MOUNTAINS -> tone(3, 2);
            default -> 0x2A1C10;
        };
    }

    static double hash(int x, int y, int z, int seed) {
        int h = seed + x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0x7FFFFFFF) / (double) 0x7FFFFFFF;
    }
    private TitanBlocksPainter() {}
}
