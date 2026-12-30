import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/** Paints the oxygen block's textures: the block that fills a closed room with air. */
public final class OxygenBlockTexturePainter {
    private static final String ID = "oxygen_supply";
    private static final String[] LAMPS = {"off", "sealed", "open", "leak"};

    private static final Map<Character, Integer> SHARED = Map.ofEntries(
            Map.entry('g', 0xFF22262B), Map.entry('G', 0xFF3A4047), Map.entry('L', 0xFF78828A),
            Map.entry('m', 0xFF687078), Map.entry('M', 0xFFA4ADB5), Map.entry('N', 0xFFD9DEE2),
            Map.entry('a', 0xFFF8F9F7), Map.entry('b', 0xFFD2D6D3), Map.entry('c', 0xFF8B9396),
            Map.entry('u', 0xFF1F4E8A), Map.entry('U', 0xFF3F86D9), Map.entry('i', 0xFF9CD0F7));

    private record Look(String letter, String name, String note, int[] casing, int[] band, String[] side) {
        Map<Character, Integer> palette() {
            var palette = new HashMap<>(SHARED);
            String c = "HWwsSk", b = "XxZ";
            for (int i = 0; i < 6; i++) palette.put(c.charAt(i), casing[i]);
            for (int i = 0; i < 3; i++) palette.put(b.charAt(i), band[i]);
            return palette;
        }
    }

    private static final String[] SIDE_VENT = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWkkkkkkkkWkkkks",
            "HWkLLLLLLkWk44ks",
            "HWkggggggkWk33ks",
            "HWkLLLLLLkWk22ks",
            "HWkggggggkWk11ks",
            "HWkLLLLLLkWkkkks",
            "HWkggggggkWWWWws",
            "HWkLLLLLLkWkkkks",
            "HWkggggggkWk**ks",
            "HWkkkkkkkkWk*+ks",
            "HWWWWWWWWWwkkkks",
            "HXXXXXXXXXXXXXXZ",
            "HXxXxXxXXXXXXXZZ",
            "wssssssssssssssS"};
    private static final String[] SIDE_TANKS = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWkkkkkkkkkkkkWs",
            "HWkabcgabcgk44Ws",
            "HWkabcgabcgk33Ws",
            "HWkLLLLLLLLk22Ws",
            "HWkUUugUUugk11Ws",
            "HWkUiugUiugkkkWs",
            "HWkUUugUUugkWWws",
            "HWkabcgabcgkkkWs",
            "HWkLLLLLLLLk**Ws",
            "HWkabcgabcgk*+Ws",
            "HWkabcgabcgkkkWs",
            "HWkkkkkkkkkkWWws",
            "HWwwwwwwwwwwwwws",
            "wssssssssssssssS"};
    private static final String[] TOP = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWmWWkkkkkkWWmWs",
            "HWWkkgGLLGgkkWWs",
            "HWkgGgGLLGgGgkWs",
            "HWkGgGgLLgGgGkWs",
            "HWkgGgMMMMgGgkWs",
            "HWkLLLMNMmLLLkWs",
            "HWkLLLMMmmLLLkWs",
            "HWkgGgMmmmgGgkWs",
            "HWkGgGgLLgGgGkWs",
            "HWkgGgGLLGgGgkWs",
            "HWWkkgGLLGgkkWWs",
            "HWmWWkkkkkkWWmWs",
            "HWwwwwwwwwwwwwws",
            "wssssssssssssssS"};
    private static final String[] BOTTOM = {
            "sssssssssssssssS",
            "sSSSSSSSSSSSSSSk",
            "sSNmSSSSSSSSNmSk",
            "sSmkSSSSSSSSmkSk",
            "sSSSSSSSSSSSSSSk",
            "skkkkkkkkkkkkkkk",
            "sssssssssssssssk",
            "sSSSSSkGGkSSSSSk",
            "sSSSSSkGGkSSSSSk",
            "sSSSSSSSSSSSSSSk",
            "skkkkkkkkkkkkkkk",
            "sssssssssssssssk",
            "sSNmSSSSSSSSNmSk",
            "sSmkSSSSSSSSmkSk",
            "sSSSSSSSSSSSSSSk",
            "Skkkkkkkkkkkkkkk"};

    private static final int[] WHITE = {0xFFF8F9F7, 0xFFE6E8E4, 0xFFD2D6D3, 0xFFB4BABA, 0xFF8B9396, 0xFF4E565B};
    private static final int[] BRASS = {0xFFF7DB86, 0xFFC8923A, 0xFFB07C2C, 0xFF8A5E22, 0xFF5E3D16, 0xFF2B1A0C};
    private static final int[] STEEL = {0xFF8A949E, 0xFF59626C, 0xFF4C545D, 0xFF3A4149, 0xFF2A2F35, 0xFF171A1E};
    private static final int[] BLUE = {0xFF3F86D9, 0xFF9CD0F7, 0xFF1F4E8A};
    private static final int[] COPPER = {0xFFC8703E, 0xFFEFA676, 0xFF8A4A2A};
    private static final Look[] LOOKS = {
            new Look("a", "A: white cabinet, blue band", "as the suit and its oxygen tank", WHITE, BLUE, SIDE_VENT),
            new Look("b", "B: brass and copper", "as the rocket controls' instruments", BRASS, COPPER, SIDE_VENT),
            new Look("c", "C: steel frame, tanks behind bars", "two oxygen tanks seen standing in it", STEEL, BLUE, SIDE_TANKS)};

    private static final int[][] LAMP = {{0xFF3A2A14, 0xFF22180C}, {0xFF6DF08A, 0xFF1E9A42}, {0xFFFFC04A, 0xFFB0761E}, {0xFFFF5A4C, 0xFFA8241C}};
    private static final int[] LAMP_LEAK_DARK = {0xFF5A1512, 0xFF3A0E0C};
    private static final int GAUGE_LIT = 0xFF5FC8E8, GAUGE_DARK = 0xFF0B1A22;

    private static int[] face(String[] rows, Map<Character, Integer> palette, int lamp, int level, boolean blink) {
        if (rows.length != 16) throw new IllegalStateException("A face has 16 rows, not " + rows.length);
        int[] image = new int[256];
        for (int y = 0; y < 16; y++) {
            if (rows[y].length() != 16) throw new IllegalStateException("Row " + y + " \"" + rows[y] + "\" is " + rows[y].length() + " wide");
            for (int x = 0; x < 16; x++) {
                char letter = rows[y].charAt(x);
                Integer colour;
                if (letter == '*' || letter == '+') colour = (blink ? LAMP_LEAK_DARK : LAMP[lamp])[letter == '*' ? 0 : 1];
                else if (letter >= '1' && letter <= '4') colour = letter - '0' <= level ? GAUGE_LIT : GAUGE_DARK;
                else colour = palette.get(letter);
                if (colour == null) throw new IllegalStateException("No colour '" + letter + "'");
                image[y * 16 + x] = colour;
            }
        }
        return image;
    }

    private static void block(BufferedImage out, int[] top, int[] left, int[] right, double cx, double cy, double size) {
        double hx = size * Math.cos(Math.toRadians(45)), rise = Math.sin(Math.toRadians(30)), hy = hx * rise, tall = size * Math.cos(Math.toRadians(30));
        double[] back = {cx, cy - tall / 2 - hy}, leftCorner = {cx - hx, cy - tall / 2}, rightCorner = {cx + hx, cy - tall / 2}, front = {cx, cy - tall / 2 + hy};
        quad(out, top, back, new double[] {rightCorner[0] - back[0], rightCorner[1] - back[1]}, new double[] {leftCorner[0] - back[0], leftCorner[1] - back[1]}, 1.0);
        quad(out, left, leftCorner, new double[] {front[0] - leftCorner[0], front[1] - leftCorner[1]}, new double[] {0, tall}, 0.8);
        quad(out, right, front, new double[] {rightCorner[0] - front[0], rightCorner[1] - front[1]}, new double[] {0, tall}, 0.6);
    }
    private static void quad(BufferedImage out, int[] texture, double[] a, double[] u, double[] v, double shade) {
        double det = u[0] * v[1] - u[1] * v[0];
        int minX = (int) Math.floor(Math.min(Math.min(a[0], a[0] + u[0]), Math.min(a[0] + v[0], a[0] + u[0] + v[0])));
        int maxX = (int) Math.ceil(Math.max(Math.max(a[0], a[0] + u[0]), Math.max(a[0] + v[0], a[0] + u[0] + v[0])));
        int minY = (int) Math.floor(Math.min(Math.min(a[1], a[1] + u[1]), Math.min(a[1] + v[1], a[1] + u[1] + v[1])));
        int maxY = (int) Math.ceil(Math.max(Math.max(a[1], a[1] + u[1]), Math.max(a[1] + v[1], a[1] + u[1] + v[1])));
        for (int py = Math.max(0, minY); py <= Math.min(out.getHeight() - 1, maxY); py++) {
            for (int px = Math.max(0, minX); px <= Math.min(out.getWidth() - 1, maxX); px++) {
                double dx = px + 0.5 - a[0], dy = py + 0.5 - a[1];
                double s = (dx * v[1] - dy * v[0]) / det, t = (u[0] * dy - u[1] * dx) / det;
                if (s < 0 || s >= 1 || t < 0 || t >= 1) continue;
                int colour = texture[(int) (t * 16) * 16 + (int) (s * 16)];
                int r = (int) (((colour >> 16) & 255) * shade), g = (int) (((colour >> 8) & 255) * shade), b = (int) ((colour & 255) * shade);
                out.setRGB(px, py, 0xFF000000 | r << 16 | g << 8 | b);
            }
        }
    }

    private static BufferedImage image(int[] pixels, int width, int height) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        return image;
    }
    private static Graphics2D pen(BufferedImage image) {
        Graphics2D pen = image.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return pen;
    }
    private static void background(BufferedImage sheet) {
        var random = new java.util.Random(11);
        for (int y = 0; y < sheet.getHeight(); y++) {
            int v = 10 + 14 * y / sheet.getHeight();
            for (int x = 0; x < sheet.getWidth(); x++) sheet.setRGB(x, y, 0xFF000000 | v << 16 | (v + 2) << 8 | (v + 8));
        }
        for (int i = 0; i < sheet.getWidth() * sheet.getHeight() / 2600; i++) {
            int v = 90 + random.nextInt(140);
            sheet.setRGB(random.nextInt(sheet.getWidth()), random.nextInt(sheet.getHeight()), 0xFF000000 | v << 16 | v << 8 | v);
        }
    }

    private static void column(BufferedImage sheet, Graphics2D pen, Look look, int left, int width) {
        var palette = look.palette();
        int[] top = face(TOP, palette, 0, 0, false), bottom = face(BOTTOM, palette, 0, 0, false);
        int middle = left + width / 2;
        pen.setColor(new Color(0xF2F2F2));
        pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        pen.drawString(look.name(), left + 18, 34);
        pen.setColor(new Color(0xA8B0BC));
        pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        pen.drawString(look.note(), left + 18, 54);
        int[] side = face(look.side(), palette, 1, 3, false);
        block(sheet, top, side, side, middle, 190, 170);
        String[] says = {"empty", "room closed", "nothing closed", "losing air"};
        int[] levels = {0, 4, 2, 1};
        for (int lamp = 0; lamp < 4; lamp++) {
            int[] small = face(look.side(), palette, lamp, levels[lamp], false);
            int x = left + 18 + lamp * (width - 36) / 4 + (width - 36) / 8;
            block(sheet, top, small, small, x, 380, 64);
            pen.setColor(new Color(0xA8B0BC));
            pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
            pen.drawString(says[lamp], x - pen.getFontMetrics().stringWidth(says[lamp]) / 2, 440);
        }
        double size = 60, hx = size * Math.cos(Math.toRadians(45)), hy = hx * 0.5, tall = size * Math.cos(Math.toRadians(30));
        int[] plain = face(look.side(), palette, 1, 2, false);
        double rowX = left + 62, rowY = 560;
        for (int i = 0; i < 3; i++) block(sheet, top, plain, plain, rowX + i * hx, rowY + i * hy, size);
        block(sheet, top, plain, plain, rowX + hx, rowY + hy - tall, size);
        int flatX = left + width - 228, flatY = 470;
        String[] names = {"side", "top", "underside"};
        int[][] flats = {side, top, bottom};
        for (int i = 0; i < 3; i++) {
            int x = flatX + (i % 2) * 112, y = flatY + (i / 2) * 118;
            pen.drawImage(image(flats[i], 16, 16), x, y, 96, 96, null);
            pen.setColor(new Color(0xA8B0BC));
            pen.drawString(names[i], x, y + 110);
        }
    }

    private static BufferedImage looksSheet() {
        int width = 440;
        var sheet = new BufferedImage(width * LOOKS.length, 720, BufferedImage.TYPE_INT_ARGB);
        background(sheet);
        Graphics2D pen = pen(sheet);
        for (int i = 0; i < LOOKS.length; i++) {
            column(sheet, pen, LOOKS[i], i * width, width);
            if (i > 0) { pen.setColor(new Color(0x2A3040)); pen.fillRect(i * width - 1, 20, 2, 680); }
        }
        pen.dispose();
        return sheet;
    }
    private static BufferedImage lookSheet(Look look) {
        var sheet = new BufferedImage(440, 720, BufferedImage.TYPE_INT_ARGB);
        background(sheet);
        Graphics2D pen = pen(sheet);
        column(sheet, pen, look, 0, 440);
        pen.dispose();
        return sheet;
    }

    private static final Map<Character, String> SMALL = Map.ofEntries(
            Map.entry('0', "111101101101111"), Map.entry('1', "010110010010111"), Map.entry('2', "111001111100111"),
            Map.entry('3', "111001111001111"), Map.entry('4', "101101111001001"), Map.entry('5', "111100111001111"),
            Map.entry('6', "111100111101111"), Map.entry('7', "111001001001001"), Map.entry('8', "111101111101111"),
            Map.entry('9', "111101111001111"), Map.entry('O', "111101101101111"), Map.entry('N', "110101101101101"),
            Map.entry('P', "111101111100100"), Map.entry('A', "111101111101101"), Map.entry('C', "111100100100111"),
            Map.entry('K', "101101110101101"), Map.entry('B', "110101110101110"), Map.entry('R', "110101110101101"),
            Map.entry('E', "111100110100111"), Map.entry('S', "111100111001111"), Map.entry('U', "101101101101111"),
            Map.entry('I', "111010010010111"), Map.entry('T', "111010010010010"), Map.entry('%', "101001010100101"),
            Map.entry('L', "100100100100111"), Map.entry(':', "000010000010000"), Map.entry(' ', "000000000000000"));
    private static void text(BufferedImage image, int x, int y, String text, int colour) {
        for (char letter : text.toCharArray()) {
            String glyph = SMALL.get(letter);
            if (glyph == null) throw new IllegalStateException("No small letter '" + letter + "'");
            for (int i = 0; i < 15; i++) if (glyph.charAt(i) == '1') image.setRGB(x + i % 3, y + i / 3, colour);
            x += 4;
        }
    }
    private static void fill(BufferedImage image, int x0, int y0, int x1, int y1, int colour) {
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) image.setRGB(x, y, colour);
    }
    private static void tube(BufferedImage image, int x, int y, int width, double level, int colour, int dim) {
        fill(image, x - 1, y - 1, x + width + 1, y + 6, 0xFF7C5222);
        fill(image, x - 1, y - 1, x + width + 1, y, 0xFFDDAE4E);
        fill(image, x, y, x + width, y + 5, 0xFF0B0904);
        int to = (int) Math.round(width * level);
        fill(image, x, y, x + to, y + 5, colour);
        fill(image, x, y + 4, x + to, y + 5, dim);
        for (int tick = 1; tick < 4; tick++) fill(image, x + width * tick / 4, y + 3, x + width * tick / 4 + 1, y + 5, 0xFF7C5222);
    }
    private static void plate(BufferedImage image, int x, int y, int w, int h) {
        fill(image, x, y, x + w, y + h, 0xFF2B1A0C);
        fill(image, x + 1, y + 1, x + w - 1, y + h - 1, 0xFFB8822F);
        fill(image, x + 1, y + 1, x + w - 1, y + 2, 0xFFF7DB86);
        fill(image, x + 1, y + 1, x + 2, y + h - 1, 0xFFDDAE4E);
        fill(image, x + 1, y + h - 2, x + w - 1, y + h - 1, 0xFF7C5222);
        fill(image, x + w - 2, y + 1, x + w - 1, y + h - 1, 0xFF7C5222);
        fill(image, x + 3, y + 3, x + w - 3, y + h - 3, 0xFF1E1610);
    }
    private static void hotbar(BufferedImage image, int bar, int h) {
        fill(image, bar, h - 23, bar + 182, h - 1, 0xFF101010);
        for (int slot = 0; slot < 9; slot++) fill(image, bar + 3 + slot * 20, h - 20, bar + 19 + slot * 20, h - 4, 0xFF8B8B8B);
    }
    private static BufferedImage hudSheet() {
        int w = 330, h = 62;
        var sheet = new BufferedImage(w * 4, (h * 4 + 44) * 3, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pen = pen(sheet);
        pen.setColor(new Color(0x0C0E14)); pen.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        String[] titles = {
                "In the suit, in a room with air: the gauges' new lamp AIR is green (the suit's tank is not used, and fills)",
                "In the suit, the room losing air: AIR red and blinking",
                "No suit on, in a room with air: a small plate with only the lamp, where the gauges stand"};
        for (int row = 0; row < 3; row++) {
            var small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            background(small);
            int bar = w / 2 - 91 + 50;
            hotbar(small, bar, h);
            if (row < 2) {
                int pw = 118, ph = 36, x = bar - 6 - pw, y = h - ph - 1;
                plate(small, x, y, pw, ph);
                text(small, x + 6, y + 6, "O2", 0xFFFFB43C);
                tube(small, x + 17, y + 6, 66, 0.81, 0xFF5FC8E8, 0xFF2A6F8F);
                text(small, x + 92, y + 6, "24:18", 0xFFFFB43C);
                text(small, x + 6, y + 15, "N2", 0xFFFFB43C);
                tube(small, x + 17, y + 15, 66, 0.64, 0xFFFFB43C, 0xFF9A6A1E);
                text(small, x + 92, y + 15, " 64%", 0xFFFFB43C);
                int ly = y + 26;
                fill(small, x + 6, ly, x + 9, ly + 3, 0xFF46E06A); text(small, x + 11, ly - 1, "SUIT", 0xFFFFB43C);
                fill(small, x + 32, ly, x + 35, ly + 3, row == 0 ? 0xFF46E06A : 0xFFE8463C); text(small, x + 37, ly - 1, "AIR", 0xFFFFB43C);
                fill(small, x + 54, ly, x + 57, ly + 3, 0xFF46E06A); text(small, x + 59, ly - 1, "PACK", 0xFFFFB43C);
                fill(small, x + 80, ly, x + 83, ly + 3, 0xFF5A3A12); text(small, x + 85, ly - 1, "BRAKE", 0xFF9A6A1E);
            } else {
                int pw = 30, ph = 14, x = bar - 6 - pw, y = h - ph - 1;
                plate(small, x, y, pw, ph);
                fill(small, x + 6, y + 5, x + 9, y + 8, 0xFF46E06A); text(small, x + 12, y + 4, "AIR", 0xFFFFB43C);
            }
            int y = row * (h * 4 + 44);
            pen.drawImage(small, 0, y + 40, w * 4, h * 4, null);
            pen.setColor(new Color(0xF2F2F2));
            pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
            pen.drawString(titles[row], 14, y + 26);
        }
        pen.dispose();
        return sheet;
    }

    private static void write(File file, String text) throws Exception {
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), text.replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8));
    }

    public static void main(String[] args) throws Exception {
        File project = new File(args[0]);
        String letter = args.length > 1 ? args[1] : "a";
        boolean previewOnly = args.length > 2 && args[2].equals("preview");
        Look chosen = Arrays.stream(LOOKS).filter(look -> look.letter().equals(letter)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No look '" + letter + "'"));
        for (Look look : LOOKS) for (int lamp = 0; lamp < 4; lamp++) for (int level = 0; level <= 4; level++) face(look.side(), look.palette(), lamp, level, false);
        File preview = new File(project, "preview");
        preview.mkdirs();
        ImageIO.write(looksSheet(), "png", new File(preview, "oxygen-block-looks.png"));
        ImageIO.write(hudSheet(), "png", new File(preview, "oxygen-block-air-lamp.png"));
        System.out.println("Pictures in " + preview);
        if (previewOnly) return;

        File assets = new File(project, "src/main/resources/assets/beyondthecosmos");
        File textures = new File(assets, "textures/block");
        textures.mkdirs();
        var palette = chosen.palette();
        ImageIO.write(image(face(TOP, palette, 0, 0, false), 16, 16), "png", new File(textures, ID + "_top.png"));
        ImageIO.write(image(face(BOTTOM, palette, 0, 0, false), 16, 16), "png", new File(textures, ID + "_bottom.png"));
        StringBuilder states = new StringBuilder("{\n  \"variants\": {\n");
        for (int lamp = 0; lamp < 4; lamp++) for (int level = 0; level <= 4; level++) {
            String name = ID + "_" + LAMPS[lamp] + "_" + level;
            File texture = new File(textures, name + ".png"), meta = new File(textures, name + ".png.mcmeta");
            if (lamp == 3) {
                int[] frames = new int[512];
                System.arraycopy(face(chosen.side(), palette, lamp, level, false), 0, frames, 0, 256);
                System.arraycopy(face(chosen.side(), palette, lamp, level, true), 0, frames, 256, 256);
                ImageIO.write(image(frames, 16, 32), "png", texture);
                write(meta, "{ \"animation\": { \"frametime\": 10 } }\n");
            } else {
                ImageIO.write(image(face(chosen.side(), palette, lamp, level, false), 16, 16), "png", texture);
                meta.delete();
            }
            write(new File(assets, "models/block/" + name + ".json"), "{\n  \"parent\": \"minecraft:block/cube_bottom_top\",\n  \"textures\": {\n"
                    + "    \"side\": \"beyondthecosmos:block/" + name + "\",\n    \"top\": \"beyondthecosmos:block/" + ID + "_top\",\n"
                    + "    \"bottom\": \"beyondthecosmos:block/" + ID + "_bottom\"\n  }\n}\n");
            states.append("    \"lamp=").append(LAMPS[lamp]).append(",level=").append(level).append("\": { \"model\": \"beyondthecosmos:block/").append(name).append("\" }")
                    .append(lamp == 3 && level == 4 ? "\n" : ",\n");
        }
        states.append("  }\n}\n");
        write(new File(assets, "blockstates/" + ID + ".json"), states.toString());
        write(new File(assets, "models/item/" + ID + ".json"), "{\n  \"parent\": \"beyondthecosmos:block/" + ID + "_sealed_2\"\n}\n");
        ImageIO.write(lookSheet(chosen), "png", new File(project, "art/oxygen-block-sheet.png"));
        System.out.println("Look " + chosen.name() + " written to " + assets);
    }

    private OxygenBlockTexturePainter() {}
}
