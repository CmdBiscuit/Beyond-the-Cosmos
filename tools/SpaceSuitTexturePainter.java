import com.beyondthecosmos.suit.SuitShape;
import com.beyondthecosmos.suit.SuitShape.Box;
import com.beyondthecosmos.suit.SuitShape.Face;
import com.beyondthecosmos.suit.SuitShape.Part;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/** Paints the space suit's textures. */
public final class SpaceSuitTexturePainter {
    private static final Map<Character, Integer> SHARED = Map.ofEntries(
            Map.entry('.', 0x00000000),
            Map.entry('g', 0xFF30353B), Map.entry('G', 0xFF505860), Map.entry('L', 0xFF78828A),
            Map.entry('m', 0xFF687078), Map.entry('M', 0xFFA4ADB5), Map.entry('N', 0xFFD9DEE2),
            Map.entry('u', 0xFF1F4E8A), Map.entry('U', 0xFF3F86D9), Map.entry('i', 0xFF9CD0F7),
            Map.entry('y', 0xFFFFC83A), Map.entry('n', 0xFF49D36B),
            Map.entry('o', 0xFFC2561A), Map.entry('O', 0xFFF28A2E), Map.entry('p', 0xFFFFC27A));

    private record Look(String letter, String name, String note, int[] cloth, int[] stripe, int[] visor) {
        Map<Character, Integer> palette() {
            var palette = new HashMap<>(SHARED);
            String c = "HWwsSk", v = "abcdef";
            for (int i = 0; i < 6; i++) { palette.put(c.charAt(i), cloth[i]); palette.put(v.charAt(i), visor[i]); }
            palette.put('r', stripe[0]); palette.put('R', stripe[1]);
            return palette;
        }
    }
    private static final int[] WHITE = {0xFFF8F9F7, 0xFFE6E8E4, 0xFFD2D6D3, 0xFFB4BABA, 0xFF8B9396, 0xFF4E565B};
    private static final int[] ORANGE = {0xFFF7A85C, 0xFFE8792B, 0xFFD0651F, 0xFFB25218, 0xFF8A3D12, 0xFF4A2410};
    private static final int[] GOLD = {0xFF3B2408, 0xFF7B4A12, 0xFFB8791C, 0xFFE9AE34, 0xFFFFD86B, 0xFFFFF3B8};
    private static final int[] SMOKE = {0xFF0B1018, 0xFF152334, 0xFF21405E, 0xFF2F6791, 0xFF62A6CF, 0xFFD7F0FF};
    private static final Look[] LOOKS = {
            new Look("a", "A: white, gold visor", "red stripes, as the Apollo and Shuttle suits", WHITE, new int[] {0xFFA8241C, 0xFFD2392F}, GOLD),
            new Look("b", "B: orange, dark visor", "as a launch and entry suit", ORANGE, new int[] {0xFF2E3A4A, 0xFF465A72}, SMOKE),
            new Look("c", "C: white, orange stripes", "dark visor, nearer KSP's", WHITE, new int[] {0xFFC2561A, 0xFFF28A2E}, SMOKE)};

    private static int[] suit(Map<Character, Integer> palette) {
        int size = SuitShape.TEXTURE;
        int[] image = new int[size * size];
        for (Box box : SuitShape.BOXES) {
            switch (box.name()) {
                case "shell" -> {
                    put(image, palette, box, Face.FRONT,
                            "HHHHHHHHWw",
                            "Hkkkkkkkkw",
                            "Wkaaaaaaks",
                            "Wkaaaaaaks",
                            "Wkaaaaaaks",
                            "Wkaaaaaaks",
                            "Wkkkkkkkks",
                            "WWWWWWWWws",
                            "wWSSggSSws",
                            "MNNMMMMMMm");
                    String[] side = {
                            "sWWWWWWWHH",
                            "sWWWWWWWWH",
                            "sWWWWWWkbc",
                            "sWWLLWWkbc",
                            "sWLGGLWkab",
                            "sWLGGLWkab",
                            "sWWLLWWkkk",
                            "sWWWWWWWWW",
                            "sswWWWWWWw",
                            "mMMMMMMNNM"};
                    put(image, palette, box, Face.RIGHT, side);
                    put(image, palette, box, Face.LEFT, mirrored(side));
                    put(image, palette, box, Face.BACK,
                            "sWWWRRWWWs",
                            "sWWWRRWWWs",
                            "sWWWRRWWWs",
                            "sWWWWWWWWs",
                            "sWkkkkkkWs",
                            "sWkSSSSkWs",
                            "sWkkkkkkWs",
                            "sWWWWWWWWs",
                            "sswwwwwwss",
                            "mMMMMMMMMm");
                    put(image, palette, box, Face.TOP,
                            "swWWRRWWws",
                            "wWWWRRWWWw",
                            "WWWWRRWWWW",
                            "WWHWRRWWWW",
                            "WHHWRRWWWW",
                            "WHHWRRWWWW",
                            "WWHWRRWWWW",
                            "WWWWRRWWWW",
                            "wWWWRRWWWw",
                            "wWWWWWWWWw");
                    put(image, palette, box, Face.BOTTOM,
                            "mMMMMMMMMm",
                            "MmggggggmM",
                            "Mgggggggg" + "M",
                            "MggggggggM",
                            "MggggggggM",
                            "MggggggggM",
                            "MggggggggM",
                            "MggggggggM",
                            "MmggggggmM",
                            "mMMMMMMMMm");
                }
                case "visor" -> {
                    put(image, palette, box, Face.FRONT,
                            "bcddedcb",
                            "cdefedcb",
                            "cdeedccb",
                            "bcddccba",
                            "bccccbba",
                            "abbbbbaa");
                    put(image, palette, box, Face.TOP, "cdddddcb");
                    put(image, palette, box, Face.BOTTOM, "aaaaaaaa");
                    put(image, palette, box, Face.RIGHT, "c", "c", "b", "b", "a", "a");
                    put(image, palette, box, Face.LEFT, "b", "b", "b", "a", "a", "a");
                    put(image, palette, box, Face.BACK, "aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "aaaaaaaa", "aaaaaaaa");
                }
                case "lamp" -> {
                    put(image, palette, box, Face.FRONT, "i", "y");
                    put(image, palette, box, Face.BACK, "m", "m");
                    put(image, palette, box, Face.LEFT, "MN", "mM");
                    put(image, palette, box, Face.RIGHT, "mm", "mm");
                    put(image, palette, box, Face.TOP, "N", "M");
                    put(image, palette, box, Face.BOTTOM, "m", "m");
                }
                case "torso" -> {
                    put(image, palette, box, Face.FRONT,
                            "mMNNNNMm",
                            "WGWWWWGW",
                            "WGkkkkGW",
                            "WGkkkkGW",
                            "HGkkkkGW",
                            "WGkkkkGs",
                            "WWGGGGWs",
                            "WWWWWWWs",
                            "wWWuUWWs",
                            "wWWWWWWs",
                            "MNNMMMMm",
                            "wWWWWWws");
                    String[] side = {
                            "mMMm",
                            "sWWW",
                            "sWWW",
                            "sWWH",
                            "sWWW",
                            "sWWW",
                            "sGGG",
                            "sWWW",
                            "sWWW",
                            "swWW",
                            "mMMM",
                            "swWw"};
                    put(image, palette, box, Face.RIGHT, side);
                    put(image, palette, box, Face.LEFT, mirrored(side));
                    put(image, palette, box, Face.BACK,
                            "mMMMMMMm",
                            "sGggggGs",
                            "sGggggGs",
                            "sGggggGs",
                            "sGggggGs",
                            "sGggggGs",
                            "sGggggGs",
                            "sGggggGs",
                            "sGggggGs",
                            "sGggggGs",
                            "mMMMMMMm",
                            "swWWWWws");
                    put(image, palette, box, Face.TOP,
                            "mMMMMMMm",
                            "MNggggNM",
                            "MNggggNM",
                            "mMMMMMMm");
                    put(image, palette, box, Face.BOTTOM, "ssssssss", "ssssssss", "ssssssss", "ssssssss");
                }
                case "pack" -> {
                    put(image, palette, box, Face.BACK,
                            "sWWWWWWs",
                            "WHWWWWWs",
                            "WWkkkkWs",
                            "WWkSSkWs",
                            "WWkkkkWs",
                            "WWWWWWWs",
                            "WUUUUUUs",
                            "WWWWWWWs",
                            "WWyWWnWs",
                            "sswwwwss");
                    String[] side = {
                            "sWW",
                            "WWW",
                            "WkW",
                            "WWW",
                            "WWW",
                            "WWW",
                            "UUU",
                            "WWW",
                            "WWW",
                            "sww"};
                    put(image, palette, box, Face.RIGHT, side);
                    put(image, palette, box, Face.LEFT, mirrored(side));
                    put(image, palette, box, Face.TOP,
                            "sWWWWWWs",
                            "WHWWWMkW",
                            "WWWWWWWW");
                    put(image, palette, box, Face.BOTTOM,
                            "GGGGGGGG",
                            "GkkGGkkG",
                            "GGGGGGGG");
                    put(image, palette, box, Face.FRONT, rows(8, 10, 'G'));
                }
                case "controls" -> {
                    put(image, palette, box, Face.FRONT,
                            "LUiL",
                            "GnyG",
                            "GGRG");
                    put(image, palette, box, Face.TOP, "LLLL");
                    put(image, palette, box, Face.BOTTOM, "gggg");
                    put(image, palette, box, Face.RIGHT, "L", "G", "g");
                    put(image, palette, box, Face.LEFT, "L", "G", "g");
                    put(image, palette, box, Face.BACK, rows(4, 3, 'g'));
                }
                case "pod_right", "pod_left" -> {
                    for (Face face : new Face[] {Face.FRONT, Face.BACK, Face.RIGHT, Face.LEFT}) put(image, palette, box, face, "NM", "kk", "Mm");
                    put(image, palette, box, Face.TOP, "NM", "Mm");
                    put(image, palette, box, Face.BOTTOM, "mk", "km");
                }
                case "right_arm", "left_arm" -> {
                    String[] sleeve = {
                            "HWWs",
                            "WWWs",
                            "WWWs",
                            "RRRR",
                            "WWWs",
                            "WWWs",
                            "SkkS",
                            "WWWs",
                            "MNMm",
                            "LGGg",
                            "GGGg",
                            "Gggg"};
                    String[] badged = sleeve.clone();
                    badged[1] = "WUUs";
                    badged[2] = "WUis";
                    boolean right = box.name().equals("right_arm");
                    put(image, palette, box, Face.FRONT, sleeve);
                    put(image, palette, box, Face.BACK, mirrored(sleeve));
                    put(image, palette, box, Face.RIGHT, right ? badged : sleeve);
                    put(image, palette, box, Face.LEFT, right ? mirrored(sleeve) : mirrored(badged));
                    put(image, palette, box, Face.TOP, "wWWs", "HWWs", "HWWs", "WWws");
                    put(image, palette, box, Face.BOTTOM, rows(4, 4, 'g'));
                }
                case "right_leg", "left_leg" -> {
                    String[] leg = {
                            "WWWs",
                            "HWWs",
                            "RRRR",
                            "WWWs",
                            "WWWs",
                            "SkkS",
                            "WWWs",
                            "WWWs",
                            "WWWs",
                            "WWWs",
                            "wwws",
                            "ssss"};
                    String[] front = leg.clone();
                    front[4] = "LGGL";
                    front[5] = "GLLG";
                    put(image, palette, box, Face.FRONT, front);
                    put(image, palette, box, Face.BACK, mirrored(leg));
                    put(image, palette, box, Face.RIGHT, leg);
                    put(image, palette, box, Face.LEFT, mirrored(leg));
                    put(image, palette, box, Face.TOP, rows(4, 4, 'W'));
                    put(image, palette, box, Face.BOTTOM, rows(4, 4, 's'));
                }
                case "hips" -> {
                    put(image, palette, box, Face.FRONT,
                            "MNNMMMMm",
                            "WWWGGWWs",
                            "wWWWWWws");
                    put(image, palette, box, Face.BACK,
                            "mMMMMMMm",
                            "sWWWWWWs",
                            "swWWWWws");
                    put(image, palette, box, Face.RIGHT, "mMMM", "sWWW", "swww");
                    put(image, palette, box, Face.LEFT, "MMMm", "WWWs", "wwws");
                    put(image, palette, box, Face.TOP, rows(8, 4, 'M'));
                    put(image, palette, box, Face.BOTTOM, rows(8, 4, 's'));
                }
                case "right_boot", "left_boot" -> {
                    String[] boot = {
                            "MNMm",
                            "WWWs",
                            "WWWs",
                            "LGGg",
                            "gggg"};
                    String[] toe = boot.clone();
                    toe[2] = "WHWs";
                    put(image, palette, box, Face.FRONT, toe);
                    put(image, palette, box, Face.BACK, mirrored(boot));
                    put(image, palette, box, Face.RIGHT, boot);
                    put(image, palette, box, Face.LEFT, mirrored(boot));
                    put(image, palette, box, Face.TOP, rows(4, 4, 'M'));
                    put(image, palette, box, Face.BOTTOM, "gGGg", "gkkg", "gGGg", "gkkg");
                }
                default -> throw new IllegalStateException("No paint for " + box.name());
            }
        }
        return image;
    }

    private static String[] rows(int width, int height, char letter) {
        String[] rows = new String[height];
        Arrays.fill(rows, String.valueOf(letter).repeat(width));
        return rows;
    }
    private static String[] mirrored(String[] rows) {
        String[] out = new String[rows.length];
        for (int i = 0; i < rows.length; i++) out[i] = new StringBuilder(rows[i]).reverse().toString();
        return out;
    }
    private static void put(int[] image, Map<Character, Integer> palette, Box box, Face face, String... rows) {
        int[] at = SuitShape.face(box, face);
        if (rows.length != at[3]) throw new IllegalStateException(box.name() + " " + face + ": " + rows.length + " rows, " + at[3] + " wanted");
        for (int y = 0; y < rows.length; y++) {
            if (rows[y].length() != at[2]) throw new IllegalStateException(box.name() + " " + face + " row " + y + ": " + rows[y].length() + " wide, " + at[2] + " wanted");
            for (int x = 0; x < at[2]; x++) {
                Integer colour = palette.get(rows[y].charAt(x));
                if (colour == null) throw new IllegalStateException(box.name() + " " + face + ": no colour '" + rows[y].charAt(x) + "'");
                int index = (at[1] + y) * SuitShape.TEXTURE + at[0] + x;
                if (image[index] != 0) throw new IllegalStateException(box.name() + " " + face + " lies over another face at " + (at[0] + x) + ", " + (at[1] + y));
                image[index] = colour;
            }
        }
    }

    private static final String[] HELMET = {
            "................",
            "....kkkkkkkk....",
            "...kHHHWWWWsk...",
            "..kHWWWWWWWWsk..",
            ".kHWkkkkkkkkWsk.",
            ".kWkcdeedddbkWk.",
            ".kWkdefedccbkWk.",
            ".kWkdeddccbbkWk.",
            ".kWkddccbbbakWk.",
            ".kWkccbbbaaakWk.",
            ".kwWkkkkkkkkWsk.",
            ".kwWWWSSSSWWssk.",
            "..kMNNMMMMMMmk..",
            "..kmMMMMMMMmmk..",
            "...kkkkkkkkkk...",
            "................"};
    private static final String[] TORSO = {
            "................",
            ".....kkkkkk.....",
            "..kkkkMNNMkkkk..",
            ".kHWWWkMMkWWWsk.",
            ".kWWWWWkkWWWWWk.",
            ".kRRkWWWWWWkRRk.",
            ".kWWkGWWWWGkWsk.",
            ".kWskGkUikGkWsk.",
            ".kMmkGknykGkMmk.",
            ".kGgkWGGGGWkGgk.",
            ".kkkkWWWWWWkkkk.",
            "....kwWWWWsk....",
            "....kMNNMMmk....",
            "....kwWWWWsk....",
            "....kkkkkkkk....",
            "................"};
    private static final String[] LEGS = {
            "................",
            "................",
            "...kkkkkkkkkk...",
            "...kMNNMMMMmk...",
            "...kHWWWWWWsk...",
            "...kWWWkkWWWk...",
            "...kRRRkkRRRk...",
            "...kWWskkWWsk...",
            "...kLGGkkLGGk...",
            "...kWWskkWWsk...",
            "...kWWskkWWsk...",
            "...kWWskkWWsk...",
            "...kwwskkwwsk...",
            "...kkkkkkkkkk...",
            "................",
            "................"};
    private static final String[] BOOTS = {
            "................",
            "................",
            "................",
            "................",
            ".kkkkk...kkkkk..",
            ".kMNMk...kMNMk..",
            ".kHWsk...kHWsk..",
            ".kWWsk...kWWsk..",
            ".kWWskk..kWWskk.",
            ".kWWWWsk.kWWWWsk",
            ".kWWWWWk.kWWWWWk",
            ".kLGGGGk.kLGGGGk",
            ".kgggggk.kgggggk",
            ".kkkkkkk.kkkkkkk",
            "................",
            "................"};
    private static final String[] OXYGEN_TANK = {
            "................",
            "......kkkk......",
            ".....kLMMLk.....",
            "......kmmk......",
            ".....kkMMkk.....",
            "....kHWWWWsk....",
            "....kHWWWWsk....",
            "....kUUUUUuk....",
            "....kUiUiUuk....",
            "....kUUUUUuk....",
            "....kHWWWWsk....",
            "....kHWWWWsk....",
            "....kHWWWWsk....",
            "....kwWWWssk....",
            ".....kkkkkk.....",
            "................"};
    private static final String[] PROPELLANT_TANK = {
            "................",
            "......kkkk......",
            ".....kLMMLk.....",
            "......kmmk......",
            ".....kkMMkk.....",
            "....kNMMMMmk....",
            "....kNMMMMmk....",
            "....kOOOOOok....",
            "....kOpOpOok....",
            "....kOOOOOok....",
            "....kNMMMMmk....",
            "....kNMMMMmk....",
            "....kNMMMMmk....",
            "....kMMMMmmk....",
            ".....kkkkkk.....",
            "................"};
    private static Map<String, int[]> icons(Look look) {
        var worn = look.palette();
        var tanks = LOOKS[0].palette();
        var icons = new java.util.LinkedHashMap<String, int[]>();
        icons.put("space_suit_helmet", icon(HELMET, worn));
        icons.put("space_suit_torso", icon(TORSO, worn));
        icons.put("space_suit_legs", icon(LEGS, worn));
        icons.put("space_suit_boots", icon(BOOTS, worn));
        icons.put("oxygen_tank", icon(OXYGEN_TANK, tanks));
        icons.put("propellant_tank", icon(PROPELLANT_TANK, tanks));
        return icons;
    }
    private static int[] icon(String[] rows, Map<Character, Integer> palette) {
        if (rows.length != 16) throw new IllegalStateException("An icon has 16 rows, not " + rows.length);
        int[] image = new int[256];
        for (int y = 0; y < 16; y++) {
            if (rows[y].length() != 16) throw new IllegalStateException("Icon row " + y + " \"" + rows[y] + "\" is " + rows[y].length() + " wide");
            for (int x = 0; x < 16; x++) {
                Integer colour = palette.get(rows[y].charAt(x));
                if (colour == null) throw new IllegalStateException("No colour '" + rows[y].charAt(x) + "'");
                image[y * 16 + x] = colour;
            }
        }
        return image;
    }

    private static final Map<Part, double[]> POSE = new EnumMap<>(Part.class);
    static {
        POSE.put(Part.HEAD, new double[] {0, 0, 0});
        POSE.put(Part.BODY, new double[] {0, 0, 0});
        POSE.put(Part.RIGHT_ARM, new double[] {-0.10, 0, 0.14});
        POSE.put(Part.LEFT_ARM, new double[] {0.10, 0, -0.14});
        POSE.put(Part.RIGHT_LEG, new double[] {0.06, 0, 0.04});
        POSE.put(Part.LEFT_LEG, new double[] {-0.06, 0, -0.04});
    }
    private static double[] turned(double[] p, double[] by) {
        double x = p[0], y = p[1], z = p[2];
        double c = Math.cos(by[0]), s = Math.sin(by[0]);
        double y1 = y * c - z * s, z1 = y * s + z * c;
        c = Math.cos(by[1]); s = Math.sin(by[1]);
        double x2 = x * c + z1 * s, z2 = -x * s + z1 * c;
        c = Math.cos(by[2]); s = Math.sin(by[2]);
        return new double[] {x2 * c - y1 * s, x2 * s + y1 * c, z2};
    }

    private static final double MIDDLE = 8;
    private static double[] swayed(double[] p, double[] body, boolean point) {
        double x = p[0], y = point ? p[1] - MIDDLE : p[1], z = p[2];
        double c = Math.cos(body[2]), s = Math.sin(body[2]);
        double x1 = x * c - y * s, y1 = x * s + y * c;
        c = Math.cos(-body[0]); s = Math.sin(-body[0]);
        double y2 = y1 * c - z * s, z2 = y1 * s + z * c;
        c = Math.cos(-body[1]); s = Math.sin(-body[1]);
        double x3 = x1 * c + z2 * s, z3 = -x1 * s + z2 * c;
        return point ? new double[] {x3, y2 + MIDDLE - body[3] * 16, z3} : new double[] {x3, y2, z3};
    }

    private static void draw(BufferedImage out, double[] depth, int[] texture, double cx, double cy, double scale, double yaw, double pitch) {
        draw(out, depth, texture, cx, cy, scale, yaw, pitch, POSE, null);
    }
    private static void draw(BufferedImage out, double[] depth, int[] texture, double cx, double cy, double scale, double yaw, double pitch,
            Map<Part, double[]> poses, double[] body) {
        double cy1 = Math.cos(Math.toRadians(yaw)), sy1 = Math.sin(Math.toRadians(yaw));
        double cp = Math.cos(Math.toRadians(pitch)), sp = Math.sin(Math.toRadians(pitch));
        double[] light = {-0.42, -0.72, -0.55};
        for (Box box : SuitShape.BOXES) {
            float[] pivot = SuitShape.pivot(box.part());
            double[] pose = poses.get(box.part());
            double g = box.grow();
            double x0 = box.x() - g, y0 = box.y() - g, z0 = box.z() - g, x1 = box.x() + box.w() + g, y1 = box.y() + box.h() + g, z1 = box.z() + box.d() + g;
            for (Face face : Face.values()) {
                double[] a, b, c, normal;
                switch (face) {
                    case FRONT -> { a = new double[] {x0, y0, z0}; b = new double[] {x1, y0, z0}; c = new double[] {x0, y1, z0}; normal = new double[] {0, 0, -1}; }
                    case BACK -> { a = new double[] {x1, y0, z1}; b = new double[] {x0, y0, z1}; c = new double[] {x1, y1, z1}; normal = new double[] {0, 0, 1}; }
                    case RIGHT -> { a = new double[] {x0, y0, z1}; b = new double[] {x0, y0, z0}; c = new double[] {x0, y1, z1}; normal = new double[] {-1, 0, 0}; }
                    case LEFT -> { a = new double[] {x1, y0, z0}; b = new double[] {x1, y0, z1}; c = new double[] {x1, y1, z0}; normal = new double[] {1, 0, 0}; }
                    case TOP -> { a = new double[] {x0, y0, z1}; b = new double[] {x1, y0, z1}; c = new double[] {x0, y0, z0}; normal = new double[] {0, -1, 0}; }
                    default -> { a = new double[] {x0, y1, z1}; b = new double[] {x1, y1, z1}; c = new double[] {x0, y1, z0}; normal = new double[] {0, 1, 0}; }
                }
                double[][] seen = new double[4][];
                double[][] corners = {a, b, c, normal};
                for (int i = 0; i < 4; i++) {
                    double[] p = turned(corners[i], pose);
                    if (i < 3) { p[0] += pivot[0]; p[1] += pivot[1]; p[2] += pivot[2]; }
                    if (body != null) p = swayed(p, body, i < 3);
                    double x = p[0] * cy1 - p[2] * sy1, z = p[0] * sy1 + p[2] * cy1;
                    seen[i] = new double[] {x, p[1] * cp - z * sp, z * cp + p[1] * sp};
                }
                if (seen[3][2] >= 0) continue;
                double lit = Math.max(0, seen[3][0] * light[0] + seen[3][1] * light[1] + seen[3][2] * light[2]);
                double shade = 0.56 + 0.46 * lit;
                int[] at = SuitShape.face(box, face);
                double ax = cx + seen[0][0] * scale, ay = cy + seen[0][1] * scale;
                double ux = (seen[1][0] - seen[0][0]) * scale, uy = (seen[1][1] - seen[0][1]) * scale;
                double vx = (seen[2][0] - seen[0][0]) * scale, vy = (seen[2][1] - seen[0][1]) * scale;
                double det = ux * vy - uy * vx;
                if (Math.abs(det) < 1.0E-9) continue;
                int minX = (int) Math.floor(Math.min(Math.min(ax, ax + ux), Math.min(ax + vx, ax + ux + vx)));
                int maxX = (int) Math.ceil(Math.max(Math.max(ax, ax + ux), Math.max(ax + vx, ax + ux + vx)));
                int minY = (int) Math.floor(Math.min(Math.min(ay, ay + uy), Math.min(ay + vy, ay + uy + vy)));
                int maxY = (int) Math.ceil(Math.max(Math.max(ay, ay + uy), Math.max(ay + vy, ay + uy + vy)));
                for (int py = Math.max(0, minY); py <= Math.min(out.getHeight() - 1, maxY); py++) {
                    for (int px = Math.max(0, minX); px <= Math.min(out.getWidth() - 1, maxX); px++) {
                        double dx = px + 0.5 - ax, dy = py + 0.5 - ay;
                        double s = (dx * vy - dy * vx) / det, t = (ux * dy - uy * dx) / det;
                        if (s < 0 || s >= 1 || t < 0 || t >= 1) continue;
                        double z = seen[0][2] + s * (seen[1][2] - seen[0][2]) + t * (seen[2][2] - seen[0][2]);
                        int index = py * out.getWidth() + px;
                        if (z >= depth[index]) continue;
                        int colour = texture[(at[1] + (int) (t * at[3])) * SuitShape.TEXTURE + at[0] + (int) (s * at[2])];
                        if ((colour >>> 24) == 0) continue;
                        depth[index] = z;
                        int r = (int) Math.min(255, ((colour >> 16) & 255) * shade), gr = (int) Math.min(255, ((colour >> 8) & 255) * shade), bl = (int) Math.min(255, (colour & 255) * shade);
                        out.setRGB(px, py, 0xFF000000 | r << 16 | gr << 8 | bl);
                    }
                }
            }
        }
    }

    private static BufferedImage image(int[] pixels, int size) {
        var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, size, size, pixels, 0, size);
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

    private static BufferedImage looksSheet() {
        int cell = 250, height = 470, scale = 9;
        var sheet = new BufferedImage(cell * 6 + 20, height, BufferedImage.TYPE_INT_ARGB);
        background(sheet);
        double[] depth = new double[sheet.getWidth() * sheet.getHeight()];
        Arrays.fill(depth, Double.MAX_VALUE);
        Graphics2D pen = pen(sheet);
        for (int i = 0; i < LOOKS.length; i++) {
            int[] texture = suit(LOOKS[i].palette());
            int left = 10 + i * cell * 2;
            draw(sheet, depth, texture, left + cell * 0.5, 175, scale, 28, 14);
            draw(sheet, depth, texture, left + cell * 1.5, 175, scale, 208, 14);
            pen.setColor(new Color(0xF2F2F2));
            pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
            pen.drawString(LOOKS[i].name(), left + 14, height - 34);
            pen.setColor(new Color(0xA8B0BC));
            pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
            pen.drawString(LOOKS[i].note(), left + 14, height - 14);
            if (i > 0) { pen.setColor(new Color(0x2A3040)); pen.fillRect(left - 1, 20, 2, height - 40); }
        }
        pen.dispose();
        return sheet;
    }

    private static BufferedImage lookSheet(Look look) {
        var sheet = new BufferedImage(1180, 640, BufferedImage.TYPE_INT_ARGB);
        background(sheet);
        double[] depth = new double[sheet.getWidth() * sheet.getHeight()];
        Arrays.fill(depth, Double.MAX_VALUE);
        int[] texture = suit(look.palette());
        draw(sheet, depth, texture, 150, 230, 11.5, 28, 14);
        draw(sheet, depth, texture, 420, 230, 11.5, 100, 10);
        draw(sheet, depth, texture, 690, 230, 11.5, 208, 14);
        Graphics2D pen = pen(sheet);
        pen.setColor(new Color(0xF2F2F2));
        pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        pen.drawString("Space suit, look " + look.name(), 20, 30);
        pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        pen.setColor(new Color(0xA8B0BC));
        pen.drawString("worn: helmet, torso with life-support pack and thruster pods, legs, boots", 20, 50);
        int x = 870, y = 40;
        pen.drawString("the six items", x, y - 12);
        int n = 0;
        for (var icon : icons(look).entrySet()) {
            int sx = x + (n % 2) * 150, sy = y + (n / 2) * 150;
            pen.setColor(new Color(0x8B8B8B)); pen.fillRect(sx, sy, 136, 136);
            pen.setColor(new Color(0x373737)); pen.fillRect(sx, sy, 136, 4); pen.fillRect(sx, sy, 4, 136);
            pen.setColor(new Color(0xFFFFFF)); pen.fillRect(sx, sy + 132, 136, 4); pen.fillRect(sx + 132, sy, 4, 136);
            pen.drawImage(image(icon.getValue(), 16), sx + 4, sy + 4, 128, 128, null);
            n++;
        }
        pen.setColor(new Color(0xA8B0BC));
        pen.drawString("the worn texture, 64 x 64", x, 505);
        pen.setColor(new Color(0x30343C)); pen.fillRect(x, 512, 128, 128);
        pen.drawImage(image(texture, SuitShape.TEXTURE), x, 512, 128, 128, null);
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
            Map.entry(':', "000010000010000"), Map.entry(' ', "000000000000000"));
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
        fill(image, x, y, x + to, y + 1, 0xFFFFFFFF & (colour | 0xFF606060));
        fill(image, x, y + 4, x + to, y + 5, dim);
        for (int tick = 1; tick < 4; tick++) fill(image, x + width * tick / 4, y + 3, x + width * tick / 4 + 1, y + 5, 0xFF7C5222);
    }
    private static BufferedImage hudSheet() {
        int w = 330, h = 62;
        var small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        background(small);
        int bar = w / 2 - 91 + 50;
        fill(small, bar, h - 23, bar + 182, h - 1, 0xFF101010);
        for (int slot = 0; slot < 9; slot++) fill(small, bar + 3 + slot * 20, h - 20, bar + 19 + slot * 20, h - 4, 0xFF8B8B8B);
        int x = bar - 104, y = h - 37, pw = 98, ph = 35;
        fill(small, x, y, x + pw, y + ph, 0xFF2B1A0C);
        fill(small, x + 1, y + 1, x + pw - 1, y + ph - 1, 0xFFB8822F);
        fill(small, x + 1, y + 1, x + pw - 1, y + 2, 0xFFF7DB86);
        fill(small, x + 1, y + 1, x + 2, y + ph - 1, 0xFFDDAE4E);
        fill(small, x + 1, y + ph - 2, x + pw - 1, y + ph - 1, 0xFF7C5222);
        fill(small, x + pw - 2, y + 1, x + pw - 1, y + ph - 1, 0xFF7C5222);
        fill(small, x + 3, y + 3, x + pw - 3, y + ph - 3, 0xFF1E1610);
        text(small, x + 6, y + 6, "O2", 0xFFFFB43C);
        tube(small, x + 17, y + 6, 52, 0.81, 0xFF5FC8E8, 0xFF2A6F8F);
        text(small, x + 73, y + 6, "24:18", 0xFFFFB43C);
        text(small, x + 6, y + 15, "N2", 0xFFFFB43C);
        tube(small, x + 17, y + 15, 52, 0.64, 0xFFFFB43C, 0xFF9A6A1E);
        text(small, x + 73, y + 15, " 64%", 0xFFFFB43C);
        int ly = y + 25;
        fill(small, x + 6, ly, x + 9, ly + 3, 0xFF46E06A); text(small, x + 11, ly - 1, "SUIT", 0xFFFFB43C);
        fill(small, x + 34, ly, x + 37, ly + 3, 0xFF46E06A); text(small, x + 39, ly - 1, "PACK", 0xFFFFB43C);
        fill(small, x + 62, ly, x + 65, ly + 3, 0xFF5A3A12); text(small, x + 67, ly - 1, "BRAKE", 0xFF9A6A1E);
        var sheet = new BufferedImage(w * 4, h * 4 + 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pen = pen(sheet);
        pen.setColor(new Color(0x0C0E14)); pen.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        pen.drawImage(small, 0, 40, w * 4, h * 4, null);
        pen.setColor(new Color(0xF2F2F2));
        pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        pen.drawString("The suit's gauges, left of the hotbar: oxygen (time left), propellant, and lamps (suit air-tight, pack on, brake)", 14, 26);
        pen.dispose();
        return sheet;
    }

    private static java.util.List<BufferedImage> floatFrames(int[] texture, double seconds) {
        var frames = new java.util.ArrayList<BufferedImage>();
        var eased = new com.beyondthecosmos.suit.FloatPose.Eased();
        int seed = 4003;
        double step = 0.1;
        for (int frame = 0; frame * step < seconds; frame++) {
            double t = frame * step;
            int pushing = t >= 5.0 && t < 6.4 ? 1 : 0;
            float[] aim = com.beyondthecosmos.suit.FloatPose.limbs(t, seed, pushing, true);
            for (int sub = 0; sub < 6; sub++) eased.step(step / 6, true, frame == 0 && sub == 0 ? aim : com.beyondthecosmos.suit.FloatPose.limbs(t + sub * step / 6, seed, pushing, true));
            Map<Part, double[]> poses = new EnumMap<>(Part.class);
            poses.put(Part.HEAD, new double[] {0, 0, 0});
            poses.put(Part.BODY, new double[] {0, 0, 0});
            float[] l = eased.limbs;
            poses.put(Part.RIGHT_ARM, new double[] {l[0], 0, l[1]});
            poses.put(Part.LEFT_ARM, new double[] {l[2], 0, l[3]});
            poses.put(Part.RIGHT_LEG, new double[] {l[4], 0, l[5]});
            poses.put(Part.LEFT_LEG, new double[] {l[6], 0, l[7]});
            double[] body = com.beyondthecosmos.suit.FloatPose.body(t, seed);
            var image = new BufferedImage(720, 430, BufferedImage.TYPE_INT_RGB);
            background(image);
            double[] depth = new double[image.getWidth() * image.getHeight()];
            Arrays.fill(depth, Double.MAX_VALUE);
            draw(image, depth, texture, 190, 165, 7.5, 28, 10, poses, body);
            draw(image, depth, texture, 530, 165, 7.5, 95, 6, poses, body);
            Graphics2D pen = pen(image);
            pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
            pen.setColor(new Color(0xF2F2F2));
            pen.drawString(pushing != 0 ? "pushed forward by the pack: the limbs trail" : "floating: no weight on the limbs", 18, 400);
            pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
            pen.setColor(new Color(0xA8B0BC));
            pen.drawString(String.format(java.util.Locale.ROOT, "%.1f s", t), image.getWidth() - 58, 400);
            pen.dispose();
            frames.add(image);
        }
        return frames;
    }
    private static void writeGif(java.util.List<BufferedImage> frames, int centis, File file) throws java.io.IOException {
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        file.delete();
        try (var out = ImageIO.createImageOutputStream(file)) {
            writer.setOutput(out);
            writer.prepareWriteSequence(null);
            for (int i = 0; i < frames.size(); i++) {
                BufferedImage frame = frames.get(i);
                var meta = writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(frame), null);
                String format = meta.getNativeMetadataFormatName();
                var root = (javax.imageio.metadata.IIOMetadataNode) meta.getAsTree(format);
                var control = node(root, "GraphicControlExtension");
                control.setAttribute("disposalMethod", "none");
                control.setAttribute("userInputFlag", "FALSE");
                control.setAttribute("transparentColorFlag", "FALSE");
                control.setAttribute("delayTime", Integer.toString(centis));
                control.setAttribute("transparentColorIndex", "0");
                if (i == 0) {
                    var loop = new javax.imageio.metadata.IIOMetadataNode("ApplicationExtension");
                    loop.setAttribute("applicationID", "NETSCAPE");
                    loop.setAttribute("authenticationCode", "2.0");
                    loop.setUserObject(new byte[] {1, 0, 0});
                    node(root, "ApplicationExtensions").appendChild(loop);
                }
                meta.setFromTree(format, root);
                writer.writeToSequence(new javax.imageio.IIOImage(frame, null, meta), null);
            }
            writer.endWriteSequence();
        }
        writer.dispose();
    }
    private static javax.imageio.metadata.IIOMetadataNode node(javax.imageio.metadata.IIOMetadataNode root, String name) {
        for (int i = 0; i < root.getLength(); i++) if (root.item(i).getNodeName().equalsIgnoreCase(name)) return (javax.imageio.metadata.IIOMetadataNode) root.item(i);
        var made = new javax.imageio.metadata.IIOMetadataNode(name);
        root.appendChild(made);
        return made;
    }
    private static void floatPreview(Look look, File preview) throws java.io.IOException {
        var frames = floatFrames(suit(look.palette()), 8);
        writeGif(frames, 10, new File(preview, "space-suit-float.gif"));
        int[] picks = {0, 12, 24, 36, 55, 63};
        int w = frames.get(0).getWidth() * 2 / 3, h = frames.get(0).getHeight() * 2 / 3;
        var sheet = new BufferedImage(w * 3, h * 2, BufferedImage.TYPE_INT_RGB);
        Graphics2D pen = pen(sheet);
        pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        for (int i = 0; i < picks.length; i++) pen.drawImage(frames.get(picks[i]), (i % 3) * w, (i / 3) * h, w, h, null);
        pen.dispose();
        ImageIO.write(sheet, "png", new File(preview, "space-suit-float-frames.png"));
    }

    public static void main(String[] args) throws Exception {
        File project = new File(args[0]);
        String letter = args.length > 1 ? args[1] : "a";
        boolean previewOnly = args.length > 2 && args[2].equals("preview");
        if (args.length > 2 && args[2].equals("float")) {
            Look look = Arrays.stream(LOOKS).filter(each -> each.letter().equals(letter)).findFirst().orElseThrow();
            File preview = new File(project, "preview");
            preview.mkdirs();
            floatPreview(look, preview);
            System.out.println("The float's preview in " + preview);
            return;
        }
        Look chosen = Arrays.stream(LOOKS).filter(look -> look.letter().equals(letter)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No look '" + letter + "'"));
        for (Look look : LOOKS) { suit(look.palette()); icons(look); }
        File preview = new File(project, "preview");
        preview.mkdirs();
        ImageIO.write(looksSheet(), "png", new File(preview, "space-suit-looks.png"));
        for (Look look : LOOKS) ImageIO.write(lookSheet(look), "png", new File(preview, "space-suit-look-" + look.letter() + ".png"));
        ImageIO.write(hudSheet(), "png", new File(preview, "space-suit-gauges.png"));
        System.out.println("Pictures in " + preview);
        if (previewOnly) return;
        File textures = new File(project, "src/main/resources/assets/beyondthecosmos/textures");
        File armour = new File(textures, "models/armor");
        armour.mkdirs();
        BufferedImage worn = image(suit(chosen.palette()), SuitShape.TEXTURE);
        ImageIO.write(worn, "png", new File(armour, "space_suit_layer_1.png"));
        ImageIO.write(worn, "png", new File(armour, "space_suit_layer_2.png"));
        for (var icon : icons(chosen).entrySet()) ImageIO.write(image(icon.getValue(), 16), "png", new File(textures, "item/" + icon.getKey() + ".png"));
        ImageIO.write(lookSheet(chosen), "png", new File(project, "art/space-suit-sheet.png"));
        System.out.println("Look " + chosen.name() + " written to " + textures);
    }

    private SpaceSuitTexturePainter() {}
}
