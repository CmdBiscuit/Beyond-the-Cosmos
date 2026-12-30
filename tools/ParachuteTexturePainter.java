import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Paints the parachutes' textures, pixel by pixel by rule, 16 x 16 each. */
public final class ParachuteTexturePainter {
    private static final int GUN_LIGHT = 0x59626C, GUN = 0x3E454D, GUN_DARK = 0x2A2F35, GUN_RIB = 0x4C545D, BOLT = 0xA0AAB4;
    private static final int ENAMEL = 0xE9E6DD, ENAMEL_SHADE = 0xC9C5BA, SEAM = 0x6E6A62, LIP = 0xBDB9AF, LIP_DARK = 0x8E8A80;
    private static final int ORANGE = 0xE8641E, ORANGE_DARK = 0xB84E17, ORANGE_LIGHT = 0xF58A45;
    private static final int CANVAS = 0xDCD6C6, CANVAS_STITCH = 0xB3AB98, CANVAS_FOLD = 0xC6BFAD;
    private static final int DROGUE_CANVAS = 0xDE6A26, DROGUE_STITCH = 0xA9491A, DROGUE_FOLD = 0xC2581F;
    private static final int RED = 0xB3261E, RED_DARK = 0x6E1410, AMBER_LIT = 0xFFC060, AMBER_HOT = 0xFFF2C8;
    private static final int INSIDE = 0x1A1714, INSIDE_FOLD = 0x2A2622, CORD = 0xD8D0BC, CORD_DARK = 0xA79F8C, KNOT = 0xEDE7D7;

    public static void main(String[] args) throws Exception {
        File out = new File(args.length > 0 ? args[0] : "textures");
        File block = new File(out, "block"), entity = new File(out, "entity");
        block.mkdirs();
        entity.mkdirs();
        write(plate(), new File(block, "parachute_plate.png"));
        write(side(true), new File(block, "main_chute_side.png"));
        write(side(false), new File(block, "drogue_chute_side.png"));
        write(cover(true, false), new File(block, "main_chute_cover.png"));
        write(cover(true, true), new File(block, "main_chute_cover_armed.png"));
        write(cover(false, false), new File(block, "drogue_chute_cover.png"));
        write(cover(false, true), new File(block, "drogue_chute_cover_armed.png"));
        write(mouth(0), new File(block, "parachute_open.png"));
        write(mouth(1), new File(block, "parachute_cut.png"));
        write(mouth(2), new File(block, "parachute_torn.png"));
        write(canopy(), new File(entity, "parachute.png"));
    }

    private static int[][] plate() {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int color = x <= 0 || y <= 0 ? GUN_LIGHT : x >= 15 || y >= 15 ? GUN_DARK : x == y || x + y == 15 ? GUN_RIB : GUN;
            if ((x == 2 || x == 13) && (y == 2 || y == 13) || (x == 3 || x == 12) && (y == 3 || y == 12)) color = BOLT;
            image[y][x] = 0xFF000000 | shade(color, 0.98 + 0.04 * hash(x, y));
        }
        return image;
    }

    private static int[][] side(boolean main) {
        int[][] image = new int[16][16];
        int left = main ? 2 : 3, right = main ? 13 : 12;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int color;
            if (main) color = switch (Math.min(y, 8)) {
                case 0 -> LIP;
                case 3 -> ORANGE;
                case 4 -> ORANGE_DARK;
                case 8 -> SEAM;
                default -> ENAMEL;
            };
            else color = switch (Math.min(y, 5)) {
                case 0 -> LIP;
                case 2 -> ENAMEL;
                case 5 -> SEAM;
                case 4 -> ORANGE_DARK;
                default -> ORANGE;
            };
            boolean lip = y == 0, seam = main ? y >= 8 : y >= 5;
            double light = 1;
            if (!seam) {
                if (x <= left || x >= right || x == 0 || x == 15) light = 0.8;
                else if (x == left + 1) light = 1.06;
                light *= 0.98 + 0.04 * hash(x, y);
            }
            if (lip && (x <= left || x >= right)) color = LIP_DARK;
            if (main && y == 7 && (x - left) % 4 == 2) color = LIP_DARK;
            if (main && y == 3 && x == left + 1) color = ORANGE_LIGHT;
            if (!main && y == 1 && x == left + 1) color = ORANGE_LIGHT;
            image[y][x] = 0xFF000000 | shade(color, light);
        }
        return image;
    }

    private static int[][] cover(boolean main, boolean armed) {
        int canvas = main ? CANVAS : DROGUE_CANVAS, stitch = main ? CANVAS_STITCH : DROGUE_STITCH, fold = main ? CANVAS_FOLD : DROGUE_FOLD;
        int size = main ? 10 : 8;
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image[y][x] = 0xFF000000 | shade(canvas, 0.97 + 0.06 * hash(x, y));
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            int color = canvas;
            boolean edge = x == 0 || y == 0 || x == size - 1 || y == size - 1;
            if (edge) color = (x + y) % 2 == 0 ? stitch : fold;
            else if (x == y || x + y == size - 1) color = fold;
            double light = edge ? 1 : (x + y < size - 1 ? 1.03 : 0.95) * (0.98 + 0.04 * hash(x, y));
            image[y][x] = 0xFF000000 | shade(color, light);
        }
        for (int x = 0; x < size; x++) {
            image[size][x] = 0xFF000000 | shade(canvas, 0.96 + 0.04 * hash(x, size));
            image[size + 1][x] = 0xFF000000 | ((x & 1) == 0 ? stitch : fold);
        }
        for (int y = 0; y < 6; y++) for (int x = 0; x < 6; x++) {
            double dx = x + 0.5 - 3, dy = y + 0.5 - 3, r = Math.hypot(dx, dy);
            int color;
            if (r > 2.2) color = dx + dy < 0 ? GUN_LIGHT : GUN_DARK;
            else if (armed) color = r < 0.9 ? AMBER_HOT : AMBER_LIT;
            else color = r < 0.9 && dx + dy < 0 ? RED : RED_DARK;
            if (r > 2.9) color = GUN;
            image[y][10 + x] = 0xFF000000 | color;
        }
        for (int x = 0; x < 6; x++) image[6][10 + x] = 0xFF000000 | (x == 0 ? GUN_LIGHT : x == 5 ? GUN_DARK : GUN);
        return image;
    }

    private static int[][] mouth(int which) {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int ring = Math.min(Math.min(x, y), Math.min(15 - x, 15 - y));
            int color;
            if (ring <= 2) color = ring == 2 ? (x + y < 15 ? LIP : LIP_DARK) : ring == 1 ? LIP_DARK : LIP;
            else if (ring == 3) color = x + y < 15 ? LIP : LIP_DARK;
            else color = ((x * 3 + y * 5) % 7 == 0) ? INSIDE_FOLD : INSIDE;
            image[y][x] = 0xFF000000 | shade(color, ring <= 3 ? 1 : 0.95 + 0.1 * hash(x, y));
        }
        int[][] starts = {{4, 4}, {7, 4}, {11, 4}, {11, 7}, {11, 11}, {8, 11}, {4, 11}, {4, 8}};
        for (int k = 0; k < starts.length; k++) {
            double sx = starts[k][0] + 0.5, sy = starts[k][1] + 0.5;
            for (int step = 0; step <= 8; step++) {
                double t = step / 8.0;
                if (which == 1 && t < 0.62) continue;
                if (which == 2 && t < 0.5 && (k & 1) == 0) continue;
                int x = (int) Math.floor(sx + (7.5 - sx) * t), y = (int) Math.floor(sy + (7.5 - sy) * t);
                image[y][x] = 0xFF000000 | (((x + y) & 1) == 0 ? CORD : CORD_DARK);
            }
        }
        for (int y = 7; y <= 8; y++) for (int x = 7; x <= 8; x++) image[y][x] = 0xFF000000 | (which == 0 ? KNOT : x == y ? CORD : CORD_DARK);
        if (which == 2) {
            int[][] scraps = {{5, 6, ORANGE}, {6, 5, ORANGE}, {9, 9, ENAMEL}, {10, 9, ORANGE}, {6, 10, ENAMEL}, {9, 5, ENAMEL}, {4, 9, ORANGE}, {10, 6, ORANGE_DARK}};
            for (int[] scrap : scraps) image[scrap[1]][scrap[0]] = 0xFF000000 | scrap[2];
        }
        return image;
    }

    private static int[][] canopy() {
        int[][] image = new int[16][32];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double v = 0.97 + 0.03 * hash(x, y);
            if (x % 4 == 0 || y % 4 == 0) v -= 0.04;
            if (x == 0 || x == 15) v = 0.80;
            if (y == 0) v = 0.84;
            if (y >= 14) v = y == 15 ? 0.82 : ((x & 1) == 0 ? 0.88 : 0.93);
            int g = (int) Math.round(255 * Math.min(1, v));
            image[y][x] = 0xFF000000 | g << 16 | g << 8 | g;
        }
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            boolean strand = ((x / 2 + y / 2) & 1) == 0;
            double v = (strand ? 0.98 : 0.84) - (x == 0 || x == 15 ? 0.1 : 0);
            int g = (int) Math.round(255 * v);
            image[y][16 + x] = 0xFF000000 | g << 16 | g << 8 | g;
        }
        return image;
    }

    private static int shade(int rgb, double factor) {
        int r = (int) Math.round(Math.min(255, (rgb >> 16 & 0xFF) * factor));
        int g = (int) Math.round(Math.min(255, (rgb >> 8 & 0xFF) * factor));
        int b = (int) Math.round(Math.min(255, (rgb & 0xFF) * factor));
        return r << 16 | g << 8 | b;
    }
    private static double hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
    }
    private static void write(int[][] pixels, File file) throws Exception {
        int height = pixels.length, width = pixels[0].length;
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setRGB(x, y, pixels[y][x]);
        ImageIO.write(image, "png", file);
    }
}
