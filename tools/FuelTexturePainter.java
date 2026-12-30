import java.awt.image.BufferedImage;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/** Paints rocket fuel's textures. */
public final class FuelTexturePainter {
    private static final Map<Character, Integer> PALETTE = Map.ofEntries(
            Map.entry('.', 0x00000000),
            Map.entry('F', 0xFF9AA2A9), Map.entry('f', 0xFF5E656C),
            Map.entry('1', 0xFF0E1216), Map.entry('2', 0xFF151B21), Map.entry('3', 0xFF1B232B), Map.entry('4', 0xFF222C36),
            Map.entry('*', 0xFF3B4B5B), Map.entry('w', 0xFF0B0E11), Map.entry('v', 0xFF13181D),
            Map.entry('M', 0xFFFFFFFF), Map.entry('m', 0xFF9A9A9A), Map.entry('n', 0xFFF2F2F2), Map.entry('p', 0xFFD2D2D2),
            Map.entry('P', 0xFFC0C0C0),
            Map.entry('k', 0xFF26292D), Map.entry('i', 0xFF3E4349), Map.entry('I', 0xFF6E767E), Map.entry('H', 0xFF8A9299),
            Map.entry('J', 0xFFA3ABB2), Map.entry('W', 0xFFD3D8DC),
            Map.entry('B', 0xFFFFFFFF), Map.entry('C', 0xFFE6E6E6), Map.entry('D', 0xFFC8C8C8), Map.entry('E', 0xFFA8A8A8));

    private static Map<Character, Integer> paint(int b, int d, int h, int s, int r, int q, int t) {
        return Map.of('.', 0x00000000, 'b', b, 'd', d, 'h', h, 's', s, 'r', r, 'q', q, 't', t);
    }
    private static final Map<Character, Integer> FUEL = paint(0xFFE4E8EB, 0xFFD3D9DE, 0xFFF5F7F8, 0xFFA4ADB5, 0xFFF5F7F8, 0xFF89929A, 0xFF3A4048);
    private static final Map<Character, Integer> OXIDIZER = paint(0xFF9DC2E3, 0xFF8AB2D7, 0xFFC2DBF0, 0xFF6890B6, 0xFFD1E4F4, 0xFF56799E, 0xFF24344A);
    private static final Map<Character, Integer> MONOPROPELLANT = paint(0xFFE2C34B, 0xFFD2B13D, 0xFFF1DA78, 0xFFA78826, 0xFFF4E39A, 0xFF876C1B, 0xFF3A2E10);

    private static final String[] SIDE = {
            "hhhhhh....tthhhh",
            "bbbbbb....bbbbbb",
            "bbdbbb....bbbbdb",
            "bbbbbb....bbbbbb",
            "bbbbbb....tbbbbb",
            "bbbbdb....bbbbbb",
            "bbbbbb....bbdbbb",
            "bdbbbb....bbbbbb",
            "bbbbbb....ttbbbb",
            "bbbbbb....bbbbbb",
            "bbbdbb....bbbbbd",
            "bbbbbb....bbbbbb",
            "bbbbbb....tbbbbb",
            "brbbbb....bbbrbb",
            "bqbbbb....bbbqbb",
            "ssssss....ssssss"};
    private static final String[] TOP = {
            "hhhhhhhhhhhhhhhs",
            "hbbbbbbbbbbbbbds",
            "hbrbbbbbbbbbrbbs",
            "hbqbbbdbbbbbqbbs",
            "hbbbbbbbbbbbbbbs",
            "hdbbbbbbbbbbbbbs",
            "hbbbbbbbbbdbbbbs",
            "hbbbbbbbbbbbbbbs",
            "hbbbbdbbbbbbbbbs",
            "hbbbbbbbbbbbbdbs",
            "hbbdbbbbbbbbbbbs",
            "hbbbbbbbbbbbbbbs",
            "hbrbbbbbbbbbrbbs",
            "hbqbbbbbbdbbqbbs",
            "hbbbbbbbbbbbbbbs",
            "ssssssssssssssss"};
    private static final String[] FRAME = {
            "FFFFFFFFFFFFFFFF",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "ffffffffffffffff",
            "FFFFFFFFFFFFFFFF"};
    private static final String[] FRAME_UPRIGHT = {
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF",
            "FffffffffffffffF"};
    private static final String[] WINDOW = {
            "wv22221234222222",
            "wv22221234222222",
            "wv22221234222222",
            "wv22221234222222",
            "wv22221234222222",
            "wv2222123*222222",
            "wv222212*4222222",
            "wv22221*34222222",
            "wv22221234222222",
            "wv22221234222222",
            "wv2222123*222222",
            "wv222212*4222222",
            "wv22221234222222",
            "wv22221234222222",
            "wv22221234222222",
            "wv22221234222222"};
    private static final String[] FLUID = {
            "MMMMMMMMMMMMMMMM",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp",
            "ppppppmnpPpppppp"};
    private static final String[] CANISTER = {
            "................",
            "......kkkk......",
            ".....kWJJIk.....",
            "......kiik......",
            "......kJIk......",
            ".....kkJIkk.....",
            "....kJWJJIIk....",
            "...kJWWJJIIik...",
            "...kJWJJJIIik...",
            "...kJWJJJIIik...",
            "...kJWJJJIIik...",
            "...kJWJJJIIik...",
            "...kJWJJJIIik...",
            "...kJWJJJIIik...",
            "...kIJIIIiiik...",
            "....kkkkkkkk...."};
    private static final String[] BAND = {
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "....CBBCCDDE....",
            "....CBBCCDDE....",
            "....DCCDDEEE....",
            "................",
            "................",
            "................",
            "................"};

    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : "src/main/resources/assets/beyondthecosmos/textures");
        Map<String, BufferedImage> made = new LinkedHashMap<>();
        made.put("block/fuel_tank_side", grid("fuel side", SIDE, FUEL));
        made.put("block/fuel_tank_top", grid("fuel top", TOP, FUEL));
        made.put("block/oxidizer_tank_side", grid("oxidizer side", SIDE, OXIDIZER));
        made.put("block/oxidizer_tank_top", grid("oxidizer top", TOP, OXIDIZER));
        made.put("block/monopropellant_tank_side", grid("monopropellant side", SIDE, MONOPROPELLANT));
        made.put("block/monopropellant_tank_top", grid("monopropellant top", TOP, MONOPROPELLANT));
        made.put("block/rocket_tank_frame", grid("frame", FRAME, PALETTE));
        made.put("block/rocket_tank_frame_upright", grid("frame upright", FRAME_UPRIGHT, PALETTE));
        made.put("block/rocket_tank_window", grid("window", WINDOW, PALETTE));
        made.put("block/rocket_tank_fluid", grid("fluid", FLUID, PALETTE));
        made.put("item/propellant_canister", grid("canister", CANISTER, PALETTE));
        made.put("item/propellant_canister_band", grid("band", BAND, PALETTE));
        for (var entry : made.entrySet()) write(entry.getValue(), new File(root, entry.getKey() + ".png"));
        if (args.length > 1) write(preview(made), new File(args[1]));
    }

    private static BufferedImage grid(String name, String[] rows, Map<Character, Integer> palette) {
        if (rows.length != 16) throw new IllegalArgumentException(name + ": " + rows.length + " rows, not 16");
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            if (rows[y].length() != 16) throw new IllegalArgumentException(name + " row " + y + ": " + rows[y].length() + " pixels, not 16");
            for (int x = 0; x < 16; x++) {
                Integer colour = palette.get(rows[y].charAt(x));
                if (colour == null) throw new IllegalArgumentException(name + " row " + y + ": no colour '" + rows[y].charAt(x) + "'");
                image.setRGB(x, y, colour);
            }
        }
        return image;
    }
    private static void write(BufferedImage image, File file) throws Exception {
        file.getParentFile().mkdirs();
        if (!ImageIO.write(image, "png", file)) throw new IllegalStateException("No PNG writer");
        System.out.println("Wrote " + file);
    }

    private static final int SCALE = 6, GAP = 8, BACKGROUND = 0xFF6F7C88;
    private static final int[] TINTS = {0xFFD6E6F5, 0xFF8DB6EE, 0xFFE3D27A};
    private static final int EMPTY_BAND = 0xFF5A5F66;

    private static int tint(int argb, int tint) {
        int r = ((argb >> 16) & 255) * ((tint >> 16) & 255) / 255, g = ((argb >> 8) & 255) * ((tint >> 8) & 255) / 255,
                b = (argb & 255) * (tint & 255) / 255;
        return (argb & 0xFF000000) | r << 16 | g << 8 | b;
    }
    private static BufferedImage face(Map<String, BufferedImage> made, String kind, int tintColour, int fill, boolean top, boolean bottom, boolean left, boolean right) {
        BufferedImage skin = made.get("block/" + kind + "_side"), glass = made.get("block/rocket_tank_window"),
                fluid = made.get("block/rocket_tank_fluid"), across = made.get("block/rocket_tank_frame"),
                upright = made.get("block/rocket_tank_frame_upright");
        BufferedImage out = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int level = 16 - 2 * fill;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int colour = skin.getRGB(x, y);
            if ((colour >>> 24) == 0) {
                colour = glass.getRGB(x, y);
                if (fill > 0 && y >= level) colour = tint(fluid.getRGB(x, fill == 8 ? 1 + y * 15 / 16 : y - level), tintColour);
            }
            if (left && x < 2 || right && x >= 14) colour = upright.getRGB(x, y);
            if (top && y < 2 || bottom && y >= 14) colour = across.getRGB(x, y);
            out.setRGB(x, y, colour);
        }
        return out;
    }
    private static void tank(BufferedImage sheet, int atX, int atY, Map<String, BufferedImage> made, String kind, int tintColour, int wide, int... fills) {
        int high = fills.length;
        for (int row = 0; row < high; row++) for (int column = 0; column < wide; column++) {
            int fill = fills[high - 1 - row];
            blit(sheet, face(made, kind, tintColour, fill, row == 0, row == high - 1, column == 0, column == wide - 1), atX + 16 * column, atY + 16 * row);
        }
    }
    private static void top(BufferedImage sheet, int atX, int atY, Map<String, BufferedImage> made, String kind) {
        BufferedImage plate = made.get("block/" + kind + "_top"), across = made.get("block/rocket_tank_frame"),
                upright = made.get("block/rocket_tank_frame_upright");
        for (int row = 0; row < 3; row++) for (int column = 0; column < 3; column++) {
            BufferedImage block = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                int colour = plate.getRGB(x, y);
                if (column == 0 && x < 2 || column == 2 && x >= 14) colour = upright.getRGB(x, y);
                if (row == 0 && y < 2 || row == 2 && y >= 14) colour = across.getRGB(x, y);
                block.setRGB(x, y, colour);
            }
            blit(sheet, block, atX + 16 * column, atY + 16 * row);
        }
    }
    private static void canister(BufferedImage sheet, int atX, int atY, Map<String, BufferedImage> made, int band) {
        BufferedImage body = made.get("item/propellant_canister"), stripe = made.get("item/propellant_canister_band");
        BufferedImage item = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int over = stripe.getRGB(x, y);
            item.setRGB(x, y, (over >>> 24) != 0 ? tint(over, band) : body.getRGB(x, y));
        }
        blit(sheet, item, atX, atY);
    }
    private static void blit(BufferedImage sheet, BufferedImage image, int atX, int atY) {
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int colour = image.getRGB(x, y);
            if ((colour >>> 24) == 0) continue;
            for (int dy = 0; dy < SCALE; dy++) for (int dx = 0; dx < SCALE; dx++) sheet.setRGB((atX + x) * SCALE + dx, (atY + y) * SCALE + dy, colour);
        }
    }
    private static BufferedImage preview(Map<String, BufferedImage> made) {
        String[] kinds = {"fuel_tank", "oxidizer_tank", "monopropellant_tank"};
        int wide = GAP + 16 + GAP + 32 + GAP + 48 + GAP + 48 + GAP + 16 + GAP, rowHigh = 48 + GAP;
        BufferedImage sheet = new BufferedImage(wide * SCALE, (GAP + 3 * rowHigh + 16 + GAP) * SCALE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < sheet.getHeight(); y++) for (int x = 0; x < sheet.getWidth(); x++) sheet.setRGB(x, y, BACKGROUND);
        for (int k = 0; k < 3; k++) {
            int y = GAP + k * rowHigh, x = GAP;
            tank(sheet, x, y + 16, made, kinds[k], TINTS[k], 1, 8, 4);
            x += 16 + GAP;
            tank(sheet, x, y, made, kinds[k], TINTS[k], 2, 8, 8, 3);
            x += 32 + GAP;
            tank(sheet, x, y, made, kinds[k], TINTS[k], 3, 8, 5, 0);
            x += 48 + GAP;
            top(sheet, x, y, made, kinds[k]);
            x += 48 + GAP;
            canister(sheet, x, y + 16, made, TINTS[k]);
        }
        canister(sheet, wide - GAP - 16, GAP + 3 * rowHigh, made, EMPTY_BAND);
        return sheet;
    }
}
