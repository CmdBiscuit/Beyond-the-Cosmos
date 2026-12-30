import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Paints the heat shield's textures. */
public final class HeatShieldTexturePainter {
    private static final String[] FACES = {"fresh", "scorched", "charred", "burnt", "spent"};

    public static void main(String[] args) throws Exception {
        File out = new File(args.length > 0 ? args[0] : "textures", "block");
        out.mkdirs();
        for (int k = 0; k < FACES.length; k++) write(face(k), new File(out, "heat_shield_" + FACES[k] + ".png"));
        write(side(), new File(out, "heat_shield_side.png"));
        write(back(), new File(out, "heat_shield_back.png"));
        write(rim(), new File(out, "heat_shield_rim.png"));
    }

    private record Cell(int index, double near, double next, double dx, double dy) {}
    private static Cell cell(int x, int y) {
        double px = x + 0.5, py = y + 0.5;
        double best = Double.MAX_VALUE, second = Double.MAX_VALUE, bx = 0, by = 0;
        int index = 0;
        for (int j = -2; j <= 5; j++) for (int i = -4; i <= 5; i++) {
            double cx = 4 * i + 2 * j + 0.5, cy = 4 * j + 0.5;
            double dx = px - cx, dy = (py - cy) * 1.1, d = Math.hypot(dx, dy);
            if (d < best) {
                second = best;
                best = d;
                bx = dx; by = dy;
                index = Math.floorMod(4 * i + 2 * j + 1, 16) + 16 * Math.floorMod(4 * j + 1, 16);
            } else if (d < second) second = d;
        }
        return new Cell(index, best, second, bx, by);
    }

    private static int[][] face(int step) {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            Cell c = cell(x, y);
            boolean wall = c.next - c.near < 0.7;
            double grain = 0.97 + 0.06 * hash(x, y), own = 0.95 + 0.1 * hash(c.index, 7);
            double lit = 1 + 0.07 * Math.clamp((c.dx + c.dy) / 2.2, -1, 1);
            int colour = wall ? 0x8C6844 : shade(0xC8A27A, lit * own);
            colour = shade(colour, grain);
            double char_ = switch (step) {
                case 0 -> 0;
                case 1 -> 0.35 + 0.3 * hash(c.index, 11) + 0.15 * hash(x, y + 40);
                case 2 -> 0.72 + 0.2 * hash(c.index, 12);
                case 3 -> 0.9 + 0.1 * hash(x + 3, y);
                default -> 1;
            };
            int burnt = wall ? (step >= 3 ? 0x130E0B : 0x2A1C12) : (step >= 3 ? 0x2E2620 : step == 2 ? 0x433022 : 0x6A4630);
            colour = mix(colour, shade(burnt, 0.94 + 0.12 * hash(x + 9, y + 5)), Math.min(1, char_));
            if (step >= 3) {
                boolean crack = Math.abs(((x * 5 + y * 3) % 16) - 8) == 0 && hash(x / 4, y / 4) > 0.45 || (x + 2 * y) % 13 == 0 && hash(x, 3) > 0.6;
                if (crack) colour = 0x070504;
                if (hash(x + 17, y + 23) > 0.93) colour = shade(0x6A645C, 0.9 + 0.2 * hash(x, y + 2));
            }
            if (step == 4 && hash(c.index, 31) > 0.62 && !wall) {
                colour = shade(0x3E454D, 1 + 0.12 * Math.clamp(-(c.dx + c.dy) / 2.5, -1, 1));
                if (c.near > 1.6) colour = shade(colour, 0.85);
            }
            image[y][x] = 0xFF000000 | colour;
        }
        return image;
    }

    private static int[][] side() {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int colour;
            if (x < 6) {
                boolean wall = (y & 3) == 1;
                colour = wall ? 0x8C6844 : shade(0xC8A27A, (0.97 - 0.02 * x) * (0.95 + 0.1 * hash(y / 4, 9)));
                if (x == 0) colour = shade(colour, 1.06);
            } else if (x == 6) colour = 0x2A221C;
            else if (x == 15) colour = 0x2A2F35;
            else colour = x == 7 ? 0x59626C : (y & 7) == 3 ? 0x30363D : 0x3E454D;
            image[y][x] = 0xFF000000 | shade(colour, 0.97 + 0.06 * hash(x, y));
        }
        return image;
    }

    private static int[][] back() {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int colour = x == 0 || y == 0 ? 0x59626C : x == 15 || y == 15 ? 0x2A2F35
                    : x == 7 || y == 7 ? 0x4C545D : x == 8 || y == 8 ? 0x30363D : 0x3E454D;
            if ((x == 2 || x == 13) && (y == 2 || y == 13)) colour = 0xA0AAB4;
            if ((x == 3 || x == 14) && (y == 3 || y == 14)) colour = 0x2A2F35;
            image[y][x] = 0xFF000000 | shade(colour, 0.98 + 0.04 * hash(x, y));
        }
        return image;
    }

    private static int[][] rim() {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int colour = shade(0x8A949E, (0.96 + 0.08 * hash(3, y)) * (0.98 + 0.04 * hash(x, y)));
            image[y][x] = 0xFF000000 | colour;
        }
        return image;
    }

    private static double hash(int x, int y) {
        long h = x * 374761393L + y * 668265263L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0;
    }
    private static int shade(int rgb, double factor) {
        int r = (int) Math.round(Math.min(255, ((rgb >> 16) & 255) * factor));
        int g = (int) Math.round(Math.min(255, ((rgb >> 8) & 255) * factor));
        int b = (int) Math.round(Math.min(255, (rgb & 255) * factor));
        return (r << 16) | (g << 8) | b;
    }
    private static int mix(int a, int b, double share) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - share) + ((b >> 16) & 255) * share);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - share) + ((b >> 8) & 255) * share);
        int bl = (int) Math.round((a & 255) * (1 - share) + (b & 255) * share);
        return (r << 16) | (g << 8) | bl;
    }
    private static void write(int[][] pixels, File file) throws Exception {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image.setRGB(x, y, pixels[y][x]);
        ImageIO.write(image, "png", file);
    }
}
