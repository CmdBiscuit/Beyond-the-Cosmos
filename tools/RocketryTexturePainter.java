import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import javax.imageio.ImageIO;

/** Paints the rocketry's textures. */
public final class RocketryTexturePainter {
    private static final Map<Character, Integer> PALETTE = Map.ofEntries(
            Map.entry('.', 0x00000000),
            Map.entry('K', 0xFF2B1A0C), Map.entry('b', 0xFF7C5222), Map.entry('B', 0xFFB8822F), Map.entry('L', 0xFFDDAE4E), Map.entry('H', 0xFFF7DB86),
            Map.entry('d', 0xFF261C15), Map.entry('e', 0xFF33271E), Map.entry('f', 0xFF443427),
            Map.entry('i', 0xFF3E4349), Map.entry('I', 0xFF6E767E), Map.entry('J', 0xFFA3ABB2), Map.entry('W', 0xFFD3D8DC),
            Map.entry('a', 0xFF575B57), Map.entry('A', 0xFF7F847E), Map.entry('S', 0xFFA4A9A2),
            Map.entry('c', 0xFF6B3A1E), Map.entry('C', 0xFFB5683A), Map.entry('D', 0xFFDE9561),
            Map.entry('r', 0xFF7A1712), Map.entry('R', 0xFFC8302A), Map.entry('P', 0xFFF06A55),
            Map.entry('g', 0xFFE9E3CF), Map.entry('G', 0xFFB7AE96), Map.entry('n', 0xFF120D0A),
            Map.entry('y', 0xFFFFD24A), Map.entry('o', 0xFFFF8A1F),
            Map.entry('v', 0xFF2A6F8F), Map.entry('V', 0xFF5FC8E8), Map.entry('X', 0xFFBDF2FF));

    private static final String[] PANEL_FRONT = {
            "bLLLLLLLLLLLLLLb",
            "LHHHHHHHHHHHHHBb",
            "LHeeeeeeeeeeeeBb",
            "LHennnnnnnnnneBb",
            "LHeddddddddddeBb",
            "LHennnnnnnnnneBb",
            "LHeeeeLLLLeeeeBb",
            "LBBBBBbBBbBBBBBb",
            "bbbbbbbbbbbbbbbK",
            "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd",
            "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd"};
    private static final String[] PANEL_SIDE = {
            "bLLLLLLLLLLLLLLb",
            "LHHHHHHHHHHHHHBb",
            "LHJfffffffffJeBb",
            "LHeeeeeeeeeeeeBb",
            "LHddddddddddddBb",
            "LHffffffffffffBb",
            "LHeeeeeeeeeeeeBb",
            "LBBBBBBBBBBBBBBb",
            "bbbbbbbbbbbbbbbK",
            "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd",
            "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd"};
    private static final String[] RISER_SIDE = {
            "bLLLLLLLLLLLLLLb",
            "LHHHHHHHHHHHHHBb",
            "LHeeeeeeeeeeeeBb",
            "LHffffffffffffBb",
            "LHeeeeeeeeeeeeBb",
            "LBBBBBBBBBBBBBBb",
            "bbbbbbbbbbbbbbbK",
            "dddddddddddddddd",
            "bLLLLbdddddddddd",
            "LHHHBbdddddddddd",
            "LHeeBbdddddddddd",
            "LHffBbdddddddddd",
            "LHeeBbdddddddddd",
            "LBBBBbdddddddddd",
            "bbbbbKdddddddddd",
            "dddddddddddddddd"};
    private static final String[] PANEL_DESK = {
            "BLLLLLLLLLLLLLLb",
            "LSSSSSSSSSSSSSAb",
            "LSnynnoSSSnnASAb",
            "LSnnnnnSSAnnASAb",
            "LSAAAAAAAAnnAAAb",
            "LSAAAAAAAAnnASAb",
            "LSAAAAAAAAnnAAAb",
            "LSAAAAAAAAnnASAb",
            "LSAAAAAAAAnnAAAb",
            "LAaaaaaaaaaaaaab",
            "bbbbbbbbbbbbbbbK",
            "AAAAAAAAAAAAAAAA", "AAAAAAAAAAAAAAAA", "AAAAAAAAAAAAAAAA", "AAAAAAAAAAAAAAAA", "AAAAAAAAAAAAAAAA"};
    private static final String[] RISER_TOP = {
            "bLLLLLLLLLLLLLLb",
            "LHHHHHHHHHHHHHBb",
            "LHBBBBBBBBBBBBBb",
            "LHBBJBBBBBBJBBBb",
            "LBBBBBBBBBBBBBBb",
            "bbbbbbbbbbbbbbbK",
            "BBBBBBBBBBBBBBBB", "BBBBBBBBBBBBBBBB", "BBBBBBBBBBBBBBBB", "BBBBBBBBBBBBBBBB", "BBBBBBBBBBBBBBBB",
            "BBBBBBBBBBBBBBBB", "BBBBBBBBBBBBBBBB", "BBBBBBBBBBBBBBBB", "BBBBBBBBBBBBBBBB", "BBBBBBBBBBBBBBBB"};
    private static final String[] BUTTON = {
            "PRRrrrrrrrrrrrrr",
            "RRrrrrrrrrrrrrrr",
            "Rrrrrrrrrrrrrrrr",
            "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr",
            "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr",
            "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr", "rrrrrrrrrrrrrrrr"};
    private static final String[] LEVER = {
            "JWJIIIIIPPRRRRrr",
            "JWJIIIIIPRRRRRrr",
            "IJIIiiiiRRRRRrrr",
            "IJIiiiiiRRRRrrrr",
            "IJIiiiiiRRRrrrrr",
            "IJIiiiiiRRrrrrrr",
            "IIIiiiiirrrrrrrr",
            "iiiiiiiirrrrrrrr",
            "iiiiiiiirrrrrrrr", "iiiiiiiirrrrrrrr", "iiiiiiiirrrrrrrr", "iiiiiiiirrrrrrrr",
            "iiiiiiiirrrrrrrr", "iiiiiiiirrrrrrrr", "iiiiiiiirrrrrrrr", "iiiiiiiirrrrrrrr"};
    private static final String[] LINKER = {
            "...........KKK..",
            "..........KVXVK.",
            "..........KVVvK.",
            "..........KvVvK.",
            "...........KLK..",
            "..........KLBK..",
            ".........KLBK...",
            "........KLBK....",
            ".......KLBK.....",
            "......KHBK......",
            ".....KHBbK......",
            "....KDCbK.......",
            "...KDCcK........",
            "..KDCcK.........",
            "..KCcK..........",
            "...KK..........."};

    private static final int[] BODY = {
            0xC9C3B1, 0xB2A88A,
            0xC99B4B, 0xA36F3A,
            0x874A5D, 0x653C8A,
            0x3D4FA6,
            0x2A3243,
            0x59626C, 0xA9B1B8, 0xA2AAB1, 0x7B848C, 0xA6AEB5, 0x8C959D,
            0x4A525B, 0x2F353C};
    private static final int[] BODY_HOT = {
            0xC9C3B1, 0xB2A88A,
            0xC99B4B, 0xA36F3A,
            0x8E3446, 0xB83A2C,
            0xE25A24,
            0xFF8E3A,
            0x59626C, 0xA9B1B8, 0xA2AAB1, 0x7B848C, 0xA6AEB5, 0x8C959D,
            0x4A525B, 0x2F353C};
    private static final int[] INNER = {0x4C4842, 0x38352F, 0x292724, 0x1D1B19};
    private static final int[] INNER_HOT = {0xC2481C, 0xE2662A, 0xFF9440, 0xFFC064};

    public static void main(String[] args) throws Exception {
        File out = new File(args.length > 0 ? args[0] : "textures");
        File block = new File(out, "block"), item = new File(out, "item"), effect = new File(out, "effect"), gui = new File(out, "gui");
        for (File folder : new File[] {block, item, effect, gui}) folder.mkdirs();
        write(body(BODY), new File(block, "basic_thruster_body.png"));
        write(body(BODY_HOT), new File(block, "basic_thruster_body_lit.png"));
        write(inner(false), new File(block, "basic_thruster_inner.png"));
        write(inner(true), new File(block, "basic_thruster_inner_lit.png"));
        write(throat(false), new File(block, "basic_thruster_throat.png"));
        write(throat(true), new File(block, "basic_thruster_throat_lit.png"));
        write(mountFront(), new File(block, "basic_thruster_plate.png"));
        write(mountBack(), new File(block, "basic_thruster_back.png"));
        write(pump(), new File(block, "basic_thruster_pump.png"));
        write(rcs(), new File(block, "rcs_thruster.png"));
        write(grid(PANEL_FRONT), new File(block, "control_panel_front.png"));
        write(grid(PANEL_SIDE), new File(block, "control_panel_side.png"));
        write(grid(RISER_SIDE), new File(block, "control_panel_riser_side.png"));
        write(grid(PANEL_DESK), new File(block, "control_panel_desk.png"));
        write(grid(RISER_TOP), new File(block, "control_panel_riser_top.png"));
        write(gauge(), new File(block, "control_panel_gauge.png"));
        write(fill('d'), new File(block, "control_panel_bottom.png"));
        write(grid(BUTTON), new File(block, "control_panel_button.png"));
        write(grid(LEVER), new File(block, "control_panel_lever.png"));
        write(needle(), new File(block, "control_panel_needle.png"));
        write(grid(LINKER), new File(item, "thruster_linker.png"));
        write(plumeStreaks(), new File(effect, "plume.png"));
        write(glow(), new File(effect, "glow.png"));
        write(hud(), new File(gui, "rocket_hud.png"));
    }

    private static int[][] body(int[] rows) {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double edge = (x - 7.5) / 7.5, light = 1 - 0.22 * edge * edge;
            if (y <= 7) light *= (x & 1) == 0 ? 1.06 : 0.95;
            else if (y <= 13) light *= 0.97 + 0.06 * hash(x, 3);
            else light = 1;
            light *= 0.98 + 0.04 * hash(x, y);
            int color = shade(rows[y], light);
            if (y == 8 && (x & 3) == 1) color = shade(0x9AA4AE, 1 - 0.18 * edge * edge);
            if (y == 14 && (x & 3) == 2) color = 0x8A949E;
            image[y][x] = 0xFF000000 | color;
        }
        return image;
    }
    private static int[][] inner(boolean hot) {
        int[] rows = hot ? INNER_HOT : INNER;
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int color = y == 8 ? (hot ? 0xE8D2B8 : 0xDAD5C6) : y == 9 ? (hot ? 0xFFA24A : 0x2D2B28)
                    : shade(rows[Math.min(y, 3)], ((x & 1) == 0 ? 1.05 : 0.95) * (0.98 + 0.04 * hash(x, y)));
            image[y][x] = 0xFF000000 | color;
        }
        return image;
    }
    private static int[][] throat(boolean hot) {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double r = Math.hypot(x + 0.5 - 8, y + 0.5 - 8);
            int color = hot ? (r < 1.6 ? 0xFFFFF4 : r < 2.7 ? 0xFFE8A8 : r < 3.8 ? 0xFFB458 : 0xFF8A3A)
                    : (r < 1.6 ? 0x050506 : r < 2.7 ? 0x121214 : r < 3.8 ? 0x1C1B1A : 0x262422);
            image[y][x] = 0xFF000000 | color;
        }
        return image;
    }
    private static int[][] mountFront() {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            boolean rib = x == y || x + y == 15;
            int color = x <= 1 || y <= 1 ? 0x59626C : x >= 14 || y >= 14 ? 0x2A2F35
                    : (x == 3 || x == 12) && y >= 3 && y <= 12 || (y == 3 || y == 12) && x >= 3 && x <= 12 ? 0x30363D
                    : rib ? 0x4C545D : 0x3E454D;
            if ((x == 2 || x == 13) && (y == 2 || y == 13)) color = 0xA0AAB4;
            image[y][x] = 0xFF000000 | shade(color, 0.98 + 0.04 * hash(x, y));
        }
        return image;
    }
    private static int[][] mountBack() {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double dx = x + 0.5 - 8, dy = y + 0.5 - 8, r = Math.hypot(dx, dy);
            int color = x <= 1 || y <= 1 ? 0x59626C : x >= 14 || y >= 14 ? 0x2A2F35
                    : r < 1.9 ? 0x121518 : r < 3.1 ? (dx + dy < 0 ? 0xAEB7C0 : 0x8E98A2) : r < 3.6 ? 0x2C3238 : 0x3A4148;
            if ((x == 4 || x == 11) && (y == 4 || y == 11)) color = 0xA0AAB4;
            image[y][x] = 0xFF000000 | shade(color, 0.98 + 0.04 * hash(x, y));
        }
        return image;
    }
    private static int[][] pump() {
        int[] rows = {0x3B4047, 0xB3261E, 0x3B4047, 0x2B2F35};
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int color;
            if (y < 4) color = shade(rows[y], ((x & 1) == 0 ? 1.06 : 0.95) * (0.98 + 0.04 * hash(x, y)));
            else if (y >= 8 && y < 12 && x < 3) color = x == 1 && (y == 9 || y == 10) ? 0x15181B : 0x4A5058;
            else if (y >= 12 && y < 14) color = y == 12 ? 0x9AA4AE : 0x7A848D;
            else color = 0x3B4047;
            image[y][x] = 0xFF000000 | color;
        }
        return image;
    }

    private static int[][] rcs() {
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image[y][x] = 0xFF000000 | shade(0x3E454D, 0.98 + 0.04 * hash(x, y));
        for (int y = 0; y < 6; y++) for (int x = 0; x < 6; x++) {
            int color = x == 0 || y == 0 ? 0xC4CBD1 : x == 5 || y == 5 ? 0x6E777F : y == 1 || x == 1 ? 0xB0B8BF : 0xA2AAB1;
            image[y][x] = 0xFF000000 | shade(color, (y >= 1 && y <= 4 ? 0.97 + 0.06 * hash(3, y) : 1) * (0.98 + 0.04 * hash(x, y)));
        }
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
            int color = x == 0 || y == 0 ? 0x59626C : x == 7 || y == 7 ? 0x2A2F35 : (x == 1 || x == 6) && (y == 1 || y == 6) ? 0xA0AAB4
                    : x == y || x + y == 7 ? 0x4C545D : 0x3E454D;
            image[y][8 + x] = 0xFF000000 | shade(color, 0.98 + 0.04 * hash(8 + x, y));
        }
        for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) {
            boolean ring = x == 0 || y == 0 || x == 3 || y == 3;
            int color = ring ? (x == 0 || y == 0 ? 0x59626C : 0x2A2F35) : x == 1 && y == 1 ? 0xE0453A : x + y == 3 ? 0xB3261E : 0x7A1712;
            image[8 + y][x] = 0xFF000000 | color;
        }
        int[] rim = {0xC9C3B1, 0xB2A88A, 0xC99B4B, 0xB2A88A, 0x121214, 0xA36F3A, 0xC99B4B, 0xA36F3A, 0x874A5D};
        for (int k = 0; k < 9; k++) image[8 + k / 3][4 + k % 3] = 0xFF000000 | rim[k];
        int[] bands = {0xC9C3B1, 0xC99B4B, 0xA36F3A};
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++)
            image[12 + y][4 + x] = 0xFF000000 | shade(bands[y], (x & 1) == 0 ? 1.05 : 0.93);
        int[] stub = {0x7B848C, 0x6E777F, 0x59626C, 0x4A525B};
        for (int k = 0; k < 4; k++) image[8 + k / 2][8 + k % 2] = 0xFF000000 | stub[k];
        return image;
    }

    private static int[][] plumeStreaks() {
        int width = 32, height = 64;
        var random = new java.util.Random(1977);
        double[] streak = new double[width];
        for (int x = 0; x < width; x++) streak[x] = random.nextDouble();
        double[][] flow = new double[width][8];
        for (double[] column : flow) for (int k = 0; k < 8; k++) column[k] = random.nextDouble();
        int[][] image = new int[height][width];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            double across = 0.5 * streak[x] + 0.25 * streak[(x + 1) % width] + 0.25 * streak[(x + width - 1) % width];
            double t = y / (double) height * 8, f = t - Math.floor(t);
            double[] column = flow[x];
            double along = column[(int) t % 8] + (column[((int) t + 1) % 8] - column[(int) t % 8]) * (f * f * (3 - 2 * f));
            double value = 0.4 + 0.6 * Math.min(1, 0.6 * across + 0.6 * along);
            image[y][x] = (int) Math.round(255 * Math.min(1, value)) << 24 | 0xFFFFFF;
        }
        return image;
    }
    private static int[][] glow() {
        int size = 32;
        int[][] image = new int[size][size];
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            double r = Math.hypot(x + 0.5 - size / 2.0, y + 0.5 - size / 2.0) / (size / 2.0);
            double value = r >= 1 ? 0 : Math.pow(1 - r, 2.2);
            int v = (int) Math.round(255 * value);
            image[y][x] = 0xFF000000 | v << 16 | v << 8 | v;
        }
        return image;
    }

    private static final int HUD_PANEL = 0xFF1E1610;
    private static int[][] hud() {
        int[][] image = new int[64][128];
        for (int y = 0; y < 56; y++) for (int x = 0; x < 56; x++) {
            double dx = x + 0.5 - 28, dy = y + 0.5 - 28, r = Math.hypot(dx, dy);
            int color;
            if (r < 24) color = 0;
            else if (r < 25) color = PALETTE.get('K');
            else if (r < 27.2) {
                double lit = 0.5 - 0.5 * (dx + dy) / (r * Math.sqrt(2));
                color = PALETTE.get(lit > 0.8 ? 'H' : lit > 0.5 ? 'L' : lit > 0.22 ? 'B' : 'b');
            } else if (r < 28) color = PALETTE.get('K');
            else color = HUD_PANEL;
            image[y][x] = color;
        }
        for (int k = 0; k < 8; k++) {
            double a = Math.PI / 4 * k + Math.PI / 8;
            int x = (int) Math.floor(28 + 26 * Math.cos(a)), y = (int) Math.floor(28 + 26 * Math.sin(a));
            image[y][x] = PALETTE.get('H');
            if (Math.hypot(x + 1.5 - 28, y + 1.5 - 28) < 27.2) image[y + 1][x + 1] = PALETTE.get('K');
        }
        for (int lit = 0; lit < 2; lit++) for (int y = 0; y < 14; y++) for (int x = 0; x < 14; x++) {
            double dx = x + 0.5 - 7, dy = y + 0.5 - 7, r = Math.hypot(dx, dy);
            int color;
            if (r < 4.6) color = lit == 1 ? (r < 1.6 && dx + dy < 0 ? 0xFFFFF2D0 : r < 2.6 ? 0xFFFFC060 : 0xFFFF6A2A)
                    : (r < 1.6 && dx + dy < 0 ? 0xFF8A3A30 : 0xFF4A1210);
            else if (r < 5.6) color = PALETTE.get(dx + dy < 0 ? 'L' : 'b');
            else if (r < 6.3) color = PALETTE.get('K');
            else color = lit == 1 && r < 7 ? 0xFF6A3418 : HUD_PANEL;
            image[y][56 + 14 * lit + x] = color;
        }
        int[][] lamps = {{0xFF0E2A12, 0xFF1C4A22}, {0xFF46E06A, 0xFFC8FFD0}, {0xFFE0402A, 0xFFFFB0A0}};
        for (int k = 0; k < 3; k++) for (int y = 0; y < 5; y++) for (int x = 0; x < 5; x++) {
            boolean corner = (x == 0 || x == 4) && (y == 0 || y == 4), rim = x == 0 || x == 4 || y == 0 || y == 4;
            image[y][84 + 5 * k + x] = corner ? HUD_PANEL : rim ? PALETTE.get('K') : x == 1 && y == 1 ? lamps[k][1] : 0xFF000000 | lamps[k][0];
        }
        String[] knob = {"KRRRRRRRK", "RPPRRRRrK", "RPRRRRRrK", "RRrrrrrrK", "KKKKKKKKK"};
        for (int y = 0; y < 5; y++) for (int x = 0; x < 9; x++) image[5 + y][84 + x] = PALETTE.get(knob[y].charAt(x));
        return image;
    }

    private static int[][] gauge() {
        int[][] image = grid(RISER_SIDE);
        for (int y = 1; y < 6; y++) for (int x = 1; x < 15; x++) image[y][x] = PALETTE.get(x == 1 || y == 1 ? 'H' : 'd');
        for (int y = 0; y < 7; y++) for (int x = 3; x < 13; x++) {
            double dx = (x - 7.5) / 3.6, dy = (y - 3.5) / 2.9, r = Math.hypot(dx, dy);
            if (r < 1) image[y][x] = PALETTE.get(r > 0.62 && (x == 5 || x == 10 || y == 1) ? 'G' : 'g');
            else if (r < 1.3) image[y][x] = PALETTE.get(dx + dy < 0 ? 'L' : 'b');
        }
        image[2][2] = PALETTE.get('y');
        image[2][13] = PALETTE.get('o');
        return image;
    }
    private static int[][] needle() {
        int[][] image = fill('R');
        for (int y = 0; y < 16; y++) image[y][0] = PALETTE.get('P');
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
    private static int[][] fill(char c) {
        int[][] image = new int[16][16];
        for (int[] row : image) java.util.Arrays.fill(row, PALETTE.get(c));
        return image;
    }
    private static int[][] grid(String[] rows) {
        if (rows.length != 16) throw new IllegalArgumentException("16 rows, not " + rows.length);
        int[][] image = new int[16][16];
        for (int y = 0; y < 16; y++) {
            if (rows[y].length() != 16) throw new IllegalArgumentException("Row " + y + " is " + rows[y].length() + " wide: " + rows[y]);
            for (int x = 0; x < 16; x++) {
                Integer color = PALETTE.get(rows[y].charAt(x));
                if (color == null) throw new IllegalArgumentException("No colour for '" + rows[y].charAt(x) + "'");
                image[y][x] = color;
            }
        }
        return image;
    }
    private static void write(int[][] pixels, File file) throws Exception {
        int height = pixels.length, width = pixels[0].length;
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setRGB(x, y, pixels[y][x]);
        ImageIO.write(image, "png", file);
        System.out.println("painted " + file);
    }
}
