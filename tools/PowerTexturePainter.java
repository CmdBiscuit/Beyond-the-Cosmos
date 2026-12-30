import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/** Paints the power blocks: the solar panel. */
public final class PowerTexturePainter {
    private static final String NS = "beyondthecosmos";

    private static final int[] WHITE = {0xFFF8F9F7, 0xFFE6E8E4, 0xFFD2D6D3, 0xFFB4BABA, 0xFF8B9396, 0xFF4E565B};
    private static final int[] BRASS = {0xFFF7DB86, 0xFFC8923A, 0xFFB07C2C, 0xFF8A5E22, 0xFF5E3D16, 0xFF2B1A0C};
    private static final int[] STEEL = {0xFF8A949E, 0xFF59626C, 0xFF4C545D, 0xFF3A4149, 0xFF2A2F35, 0xFF171A1E};
    private static final int[] TITANIUM = {0xFFE2E6EA, 0xFFB4BBC2, 0xFFA0A8B0, 0xFF828A92, 0xFF60676E, 0xFF2E3338};
    private static final int[] GRAPHITE = {0xFF5E646C, 0xFF3C4148, 0xFF353A40, 0xFF2B2F35, 0xFF202328, 0xFF0E1013};
    private static final int[] BLACK = {0xFF4A4E55, 0xFF24272B, 0xFF1E2024, 0xFF17181B, 0xFF101113, 0xFF060607};
    private static final Map<Character, Integer> SHARED = Map.of('m', 0xFF687078, 'M', 0xFFA4ADB5, 'N', 0xFFD9DEE2,
            'g', 0xFF22262B, 'G', 0xFF3A4047, 'L', 0xFF78828A);
    private static final int[] LAMP_DARK = {0xFF3A2A14, 0xFF22180C}, LAMP_GREEN = {0xFF6DF08A, 0xFF1E9A42},
            LAMP_AMBER = {0xFFFFC04A, 0xFFB0761E}, LAMP_BLUE = {0xFF5AB8FF, 0xFF1E5A9A};

    private static Map<Character, Integer> palette(int[] casing, Object... pairs) {
        var palette = new HashMap<Character, Integer>(SHARED);
        if (casing != null) for (int i = 0; i < 6; i++) palette.put("HWwsSk".charAt(i), casing[i]);
        for (int i = 0; i < pairs.length; i += 2) palette.put((Character) pairs[i], (Integer) pairs[i + 1]);
        return palette;
    }
    private static Map<Character, Integer> with(Map<Character, Integer> base, Object... pairs) {
        var palette = new HashMap<>(base);
        for (int i = 0; i < pairs.length; i += 2) palette.put((Character) pairs[i], (Integer) pairs[i + 1]);
        return palette;
    }
    private static int scale(int argb, double k) {
        int r = (int) Math.min(255, ((argb >> 16) & 255) * k), g = (int) Math.min(255, ((argb >> 8) & 255) * k), b = (int) Math.min(255, (argb & 255) * k);
        return (argb & 0xFF000000) | r << 16 | g << 8 | b;
    }

    private record Look(String letter, String name, String note, Map<Character, Integer> palette, Map<String, String[]> grids) {
        String[] grid(String face, String[] fallback) { return grids.getOrDefault(face, fallback); }
    }
    private static Look look(String letter, String name, String note, Map<Character, Integer> palette, Object... grids) {
        var map = new HashMap<String, String[]>();
        for (int i = 0; i < grids.length; i += 2) map.put((String) grids[i], (String[]) grids[i + 1]);
        return new Look(letter, name, note, palette, map);
    }

    private static int[] face(String[] rows, Map<Character, Integer> palette) {
        if (rows.length != 16) throw new IllegalStateException("A face has 16 rows, not " + rows.length);
        int[] image = new int[256];
        for (int y = 0; y < 16; y++) {
            if (rows[y].length() != 16) throw new IllegalStateException("Row " + y + " \"" + rows[y] + "\" is " + rows[y].length() + " wide");
            for (int x = 0; x < 16; x++) {
                char letter = rows[y].charAt(x);
                if (letter == '.') continue;
                Integer colour = palette.get(letter);
                if (colour == null) throw new IllegalStateException("No colour '" + letter + "' in row " + y + " \"" + rows[y] + "\"");
                image[y * 16 + x] = colour;
            }
        }
        return image;
    }
    private static String[] tile(int times, String... rows) {
        String[] out = new String[rows.length * times];
        for (int i = 0; i < out.length; i++) out[i] = rows[i % rows.length];
        return out;
    }

    private static final String[] PANEL_TOP_A = tile(4,
            "hBBlhBBlhBBlhBBl",
            "BbblBbblBbblBbbl",
            "BbblBbblBbblBbbl",
            "lllxlllxlllxlllx");
    private static final String[] PANEL_TOP_B = {
            "FFFFFFFFFFFFFFFf",
            "Fekgekgekgekgekf",
            "Fkkgkkgkkgkkgkkf",
            "FggDggDggDggDggf",
            "Fekgekgekgekgekf",
            "Fkkgkkgkkgkkgkkf",
            "FggDggDggDggDggf",
            "Fekgekgekgekgekf",
            "Fkkgkkgkkgkkgkkf",
            "FggDggDggDggDggf",
            "Fekgekgekgekgekf",
            "Fkkgkkgkkgkkgkkf",
            "FggDggDggDggDggf",
            "Fekgekgekgekgekf",
            "Fkkgkkgkkgkkgkkf",
            "Ffffffffffffffff"};
    private static final String[] PANEL_TOP_C = tile(4,
            "OoonOoonOoonOoon",
            "ooQnooQnooQnooQn",
            "oQQnoQQnoQQnoQQn",
            "nnnNnnnNnnnNnnnN");
    private static final String[] PANEL_BACK = {
            "MMMMMMMMMMMMMMMm",
            "Mssrssssssssrssm",
            "Mssrssssssssrssm",
            "Mssrssssssssrssm",
            "Mssrssssssssrssm",
            "Mssrssjjjjssrssm",
            "MssrssjJJjssrssm",
            "MssrssjJJjssrssm",
            "Mssrssjjjjssrssm",
            "Mssrsssqqsssrssm",
            "Mssrsssqqsssrssm",
            "Mssrssssssssrssm",
            "Mssrssssssssrssm",
            "Mssrssssssssrssm",
            "Mssrssssssssrssm",
            "mmmmmmmmmmmmmmmm"};
    private static final String[] PANEL_EDGE = tile(1,
            "FFFFFFFFFFFFFFFF", "ffffffffffffffff", "dddddddddddddddd", "dddddddddddddddd",
            "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd",
            "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd",
            "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd", "dddddddddddddddd");
    private static final Look[] PANELS = {
            look("a", "A: blue array", "deep-blue cells edge to edge, as a spacecraft's wing",
                    palette(null, 'h', 0xFF4F86D6, 'B', 0xFF27509E, 'b', 0xFF1B387A, 'l', 0xFF9AA6B4, 'x', 0xFFD6DEE6,
                            'M', 0xFFB4BBC2, 'm', 0xFF6C747C, 's', 0xFF3A4048, 'r', 0xFF5C646E, 'j', 0xFF1E2226, 'J', 0xFF3A3F46, 'q', 0xFFC8703E,
                            'F', 0xFFD6DCE2, 'f', 0xFF9AA2AA, 'd', 0xFF5C646C), "top", PANEL_TOP_A),
            look("b", "B: framed black module", "black cells in a silver frame, as panels on Earth",
                    palette(null, 'F', 0xFFC4CBD2, 'f', 0xFF7E8790, 'e', 0xFF2C3A4E, 'k', 0xFF10151C, 'g', 0xFF262A30, 'D', 0xFFAEB6BE,
                            'M', 0xFFC4CBD2, 'm', 0xFF7E8790, 's', 0xFFE4E6E2, 'r', 0xFFB8BEC4, 'j', 0xFF1A1C20, 'J', 0xFF34383E, 'q', 0xFFC8703E,
                            'd', 0xFF4E565E), "top", PANEL_TOP_B),
            look("c", "C: gold array", "amber cells as the space station's long wings",
                    palette(null, 'O', 0xFFF0B460, 'o', 0xFFC8822E, 'Q', 0xFFA0621E, 'n', 0xFF4A2C10, 'N', 0xFFE8C878,
                            'M', 0xFFE8C66A, 'm', 0xFF9C7A3C, 's', 0xFF7A4E1A, 'r', 0xFFA8762C, 'j', 0xFF2A1A0A, 'J', 0xFF4A3214, 'q', 0xFFC8703E,
                            'F', 0xFFF2D27E, 'f', 0xFFC8A04A, 'd', 0xFF7A5A22), "top", PANEL_TOP_C)};

    private static String plateRow(char left, String cell, char right) { return left + cell + 'j' + cell + 'l' + cell + 'j' + cell + right; }
    private static String backRow(char fill, char spine) {
        String four = String.valueOf(fill).repeat(4), three = String.valueOf(fill).repeat(3);
        return "k" + four + "j" + three + String.valueOf(spine).repeat(3) + three + "j" + four + "k";
    }
    private static final String[] PLATE_FRONT = {
            "F".repeat(21),
            plateRow('F', "dVVd", 'f'), plateRow('F', "VhVV", 'f'), plateRow('F', "VVVV", 'f'), plateRow('F', "dVVd", 'f'),
            plateRow('F', "llll", 'f'),
            plateRow('F', "dVVd", 'f'), plateRow('F', "VhVV", 'f'), plateRow('F', "VVVV", 'f'), plateRow('F', "dVVd", 'f'),
            "F" + "f".repeat(20)};
    private static final String[] PLATE_BACK = {
            "k".repeat(21),
            backRow('b', 'y'), backRow('r', 'y'), backRow('b', 'y'), backRow('b', 'Y'), backRow('b', 'Y'), backRow('b', 'Y'),
            backRow('b', 'y'), backRow('r', 'y'), backRow('b', 'y'),
            "k".repeat(21)};
    private static final double PLATE_X0 = -2.5, PLATE_SPLIT = 13.5, PLATE_X1 = 18.5, PLATE_Z0 = 2.5, PLATE_Z1 = 13.5;
    private static String[] plateCut(String which) {
        String[] out = new String[16];
        for (int y = 0; y < 16; y++) {
            if (y > 10) { out[y] = ".".repeat(16); continue; }
            out[y] = switch (which) {
                case "cells" -> PLATE_FRONT[y].substring(0, 16);
                case "back" -> PLATE_BACK[y].substring(0, 16);
                default -> PLATE_FRONT[y].substring(16, 21) + "..." + PLATE_BACK[y].substring(16, 21) + "...";
            };
        }
        return out;
    }
    private static final String[] TRACKER_MOUNT = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWmWWWWWWWWmWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWmWWWWWWWWmWWs",
            "HWWWWWWWWWWWWWWs",
            "HWwwwwwwwwwwwwws",
            "wssssssssssssssS"};
    private static final Look[] TRACKERS = {
            look("a", "A: titanium, violet cells", "space-grade cells on a titanium mount",
                    palette(TITANIUM, 'F', 0xFFE2E6EA, 'f', 0xFF8E969E, 'V', 0xFF3A2E7A, 'h', 0xFF6A5CC0, 'd', 0xFF14102A, 'l', 0xFFB8C2CC, 'j', 0xFF6C747C,
                            'k', 0xFF2E3338, 'b', 0xFF4A5058, 'r', 0xFF6C747C, 'y', 0xFF8A929A, 'Y', 0xFFC4CBD2)),
            look("b", "B: brass, blue cells", "blue cells on a brass mount, as Create's machines",
                    palette(BRASS, 'F', 0xFFF7DB86, 'f', 0xFF8A5E22, 'V', 0xFF1F4E9A, 'h', 0xFF4F86D6, 'd', 0xFF0A1830, 'l', 0xFFC8A04A, 'j', 0xFF5E3D16,
                            'k', 0xFF2B1A0C, 'b', 0xFF5E3D16, 'r', 0xFF8A5E22, 'y', 0xFFB07C2C, 'Y', 0xFFF7DB86)),
            look("c", "C: white, gold cells", "gold cells on a white mount, as the suit",
                    palette(WHITE, 'F', 0xFFF8F9F7, 'f', 0xFF8B9396, 'V', 0xFFC98A2E, 'h', 0xFFF2C25E, 'd', 0xFF3A2408, 'l', 0xFFE6E8E4, 'j', 0xFFB4BABA,
                            'k', 0xFF4E565B, 'b', 0xFFB4BABA, 'r', 0xFFD2D6D3, 'y', 0xFF8B9396, 'Y', 0xFFF8F9F7))};

    private static final String[] CABLE = {
            "aiiiiajjjjjj....",
            "iicciijJJJJj....",
            "icCccijJssJj....",
            "icccCijJssJj....",
            "iicciijJJJJj....",
            "aiiiiajjjjjj....",
            "IIIIIIIIIIIIIIII",
            "iiiiiiiiiiiiiiii",
            "ssssssssssssssss",
            "iiiiiiiiiiiiiiii",
            "iiiiiiiiiiiiiiii",
            "dddddddddddddddd",
            "................",
            "................",
            "................",
            "................"};
    private static final String[] CABLE_BRAID = {
            "aiiiiajjjjjj....",
            "iicciijJJJJj....",
            "icCccijJssJj....",
            "icccCijJssJj....",
            "iicciijJJJJj....",
            "aiiiiajjjjjj....",
            "PpbbPpbbPpbbPpbb",
            "pbbPpbbPpbbPpbbP",
            "bbPpbbPpbbPpbbPp",
            "bPpbbPpbbPpbbPpb",
            "PpbbPpbbPpbbPpbb",
            "dddddddddddddddd",
            "................",
            "................",
            "................",
            "................"};
    private static final String[] SEALED = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWmWWWWWWWWWWmWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWkkkkWWWWWs",
            "HWWWWkrrrrkWWWWs",
            "HWWWkrRkkRrkWWWs",
            "HWWWkrkcCkrkWWWs",
            "HWWWkrkCckrkWWWs",
            "HWWWkrRkkRrkWWWs",
            "HWWWWkrrrrkWWWWs",
            "HWWWWWkkkkWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWmWWWWWWWWWWmWs",
            "HWwwwwwwwwwwwwws",
            "wssssssssssssssS"};
    private static final Look[] CABLES = {
            look("a", "A: black, orange stripe", "rubber-covered, as heavy power lines",
                    palette(null, 'a', 0xFF0A0B0C, 'i', 0xFF1E2023, 'I', 0xFF3A3E43, 'd', 0xFF101113, 's', 0xFFE07A1E,
                            'c', 0xFFC8703E, 'C', 0xFFF2B07E, 'j', 0xFF1A1C1F, 'J', 0xFF33373C)),
            look("b", "B: copper braid", "bare braided copper with brass knots",
                    palette(null, 'a', 0xFF55291A, 'i', 0xFFA85A30, 'I', 0xFFF2B07E, 'd', 0xFF55291A, 's', 0xFFF7DB86,
                            'c', 0xFFF7DB86, 'C', 0xFFFFF2C0, 'j', 0xFF8A5E22, 'J', 0xFFC8923A, 'P', 0xFFF2B07E, 'p', 0xFFC8703E, 'b', 0xFF7E4024),
                    "cable", CABLE_BRAID),
            look("c", "C: white, blue stripe", "as the suit and the Oxygen Supply",
                    palette(null, 'a', 0xFF8B9396, 'i', 0xFFE6E8E4, 'I', 0xFFF8F9F7, 'd', 0xFFB4BABA, 's', 0xFF3F86D9,
                            'c', 0xFFC8703E, 'C', 0xFFF2B07E, 'j', 0xFFD2D6D3, 'J', 0xFFF8F9F7))};
    private static final Look[] SEALS = {
            look("a", "", "", palette(GRAPHITE, 'r', 0xFFE07A1E, 'R', 0xFFFFB060, 'c', 0xFFC8703E, 'C', 0xFFF2B07E)),
            look("b", "", "", palette(BRASS, 'r', 0xFFC8703E, 'R', 0xFFF2B07E, 'c', 0xFFF7DB86, 'C', 0xFFFFF2C0)),
            look("c", "", "", palette(WHITE, 'r', 0xFF1F4E8A, 'R', 0xFF3F86D9, 'c', 0xFFC8703E, 'C', 0xFFF2B07E))};

    private static final String[] BATTERY_SIDE = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWkkkkkkWWWWWWWs",
            "HWk4444kWWWzWWWs",
            "HWk4444kWWzzzWWs",
            "HWkkkkkkWWWzWWWs",
            "HWk3333kWWWWWWWs",
            "HWk3333kWWXXXWWs",
            "HWkkkkkkWWXxXWWs",
            "HWk2222kWWXxXWWs",
            "HWk2222kWWXZXWWs",
            "HWkkkkkkWWWWWWWs",
            "HWk1111kWWzzzWWs",
            "HWk1111kWWWWWWWs",
            "HWkkkkkkwwwwwwws",
            "wssssssssssssssS"};
    private static final String[] BATTERY_TOP = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWmWWWWWWWWWWmWs",
            "HWWkkkkWWkkkkWWs",
            "HWWkpPkWWkqQkWWs",
            "HWWkPPkWWkQQkWWs",
            "HWWkkkkWWkkkkWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWggggggggggWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWggggggggggWWs",
            "HWWWWWWWWWWWWWWs",
            "HWmWWWWWWWWWWmWs",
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
    private record Gauge(int lit, int dark) {}
    private static final Look[] BATTERIES = {
            look("a", "A: white cabinet, blue band", "as the Oxygen Supply",
                    palette(WHITE, 'z', 0xFF1F4E8A, 'X', 0xFF3F86D9, 'x', 0xFF9CD0F7, 'Z', 0xFF1F4E8A,
                            'p', 0xFFFF5A4C, 'P', 0xFFA8241C, 'q', 0xFF3A3F46, 'Q', 0xFF1A1C1F)),
            look("b", "B: brass and copper", "as the rocket controls' instruments",
                    palette(BRASS, 'z', 0xFF2B1A0C, 'X', 0xFFC8703E, 'x', 0xFFEFA676, 'Z', 0xFF8A4A2A,
                            'p', 0xFFFF5A4C, 'P', 0xFFA8241C, 'q', 0xFF3A3F46, 'Q', 0xFF1A1C1F)),
            look("c", "C: steel, hazard band", "dark steel with a yellow and black mark",
                    palette(STEEL, 'z', 0xFFE8C030, 'X', 0xFFE8C030, 'x', 0xFF1A1A1A, 'Z', 0xFF9A7A10,
                            'p', 0xFFFF5A4C, 'P', 0xFFA8241C, 'q', 0xFF8A949E, 'Q', 0xFF3A4149))};
    private static final Gauge[] BATTERY_GAUGES = {new Gauge(0xFF5FC8E8, 0xFF0B1A22), new Gauge(0xFFFFC04A, 0xFF2A1A08), new Gauge(0xFF6DF08A, 0xFF0C1A10)};

    private static final String[] ELECTROLYSER_SIDE = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWkkkkkkkkkkWWWs",
            "HWkaeaaaaeakkkks",
            "HWkaeaaaaeakk**s",
            "HWkvevvvvevkk*+s",
            "HWkvevvvvevkkkks",
            "HWkvevvvvevkWWWs",
            "HWkvevvvvevkWWWs",
            "HWkvevvvvevkWWWs",
            "HWkvvvvvvvvkWWWs",
            "HWkkkkkkkkkkWWWs",
            "HWWWWWWWWWWWWWWs",
            "HXXXXXXXXXXXXXXZ",
            "HXxXxXxXXXXXXXZZ",
            "wssssssssssssssS"};
    private static final String[] ELECTROLYSER_TOP = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWmWWWWWWWWWWmWs",
            "HWWWWWWWWWWWWWWs",
            "HWWkkkkWWkkkkWWs",
            "HWWkUUkWWkiikWWs",
            "HWWkUukWWkiIkWWs",
            "HWWkkkkWWkkkkWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWWkkkkWWWWWs",
            "HWWWWkGLLGkWWWWs",
            "HWWWWkGLLGkWWWWs",
            "HWWWWWkkkkWWWWWs",
            "HWmWWWWWWWWWWmWs",
            "HWwwwwwwwwwwwwws",
            "wssssssssssssssS"};
    private static final Object[] WATER = {'a', 0xFFC8DCE8, 'v', 0xFF2E6FC0, 'o', 0xFFE4F2FF, 'U', 0xFF3F86D9, 'u', 0xFF1F4E8A, 'i', 0xFFF8F9F7, 'I', 0xFFB4BABA};
    private static final Look[] ELECTROLYSERS = {
            look("a", "A: white cabinet, blue band", "as the Oxygen Supply it feeds",
                    with(palette(WHITE, 'X', 0xFF3F86D9, 'x', 0xFF9CD0F7, 'Z', 0xFF1F4E8A, 'e', 0xFF8E969E), WATER)),
            look("b", "B: brass and copper", "copper electrodes in a brass case",
                    with(palette(BRASS, 'X', 0xFFC8703E, 'x', 0xFFEFA676, 'Z', 0xFF8A4A2A, 'e', 0xFFC8703E), WATER)),
            look("c", "C: steel, green band", "a steel case, the band for hydrogen",
                    with(palette(STEEL, 'X', 0xFF3AA860, 'x', 0xFF8EE0A8, 'Z', 0xFF1E6A38, 'e', 0xFFB4BABA), WATER)),
            look("d", "D: black and copper", "B in black: copper electrodes and band",
                    with(palette(BLACK, 'X', 0xFFC8703E, 'x', 0xFFEFA676, 'Z', 0xFF8A4A2A, 'e', 0xFFC8703E), WATER))};
    static final String[] ELECTROLYSER_LAMPS = {"off", "run", "dry", "idle"};

    private static final String[] FUSION_SIDE = {
            "HHHHHHHHHHHHHHHw",
            "HcCcCcCcCcCcCcCs",
            "HcCcCcCcCcCcCcCs",
            "HWWWWkkkkkkWWWWs",
            "HWWWkxxppxxkW**s",
            "HWWkxppPPppxk*+s",
            "HWWkxpPddPpxkWWs",
            "HWWkpPddddPpkWWs",
            "HWWkpPddddPpkWWs",
            "HWWkxpPddPpxkWWs",
            "HWWkxppPPppxkWWs",
            "HWWWkxxppxxkWWWs",
            "HWWWWkkkkkkWWWWs",
            "HcCcCcCcCcCcCcCs",
            "HcCcCcCcCcCcCcCs",
            "wssssssssssssssS"};
    private static final String[] FUSION_TOP = {
            "HHHHHHHHHHHHHHHw",
            "HWWWWWWWWWWWWWWs",
            "HWmWWWWWWWWWWmWs",
            "HWWWWWWWWWWWWWWs",
            "HWWkkkkWWkkkkWWs",
            "HWWkyYkWWkuUkWWs",
            "HWWkYYkWWkUUkWWs",
            "HWWkkkkWWkkkkWWs",
            "HWWWWWWWWWWWWWWs",
            "HWWWWkcCcCkWWWWs",
            "HWWWWkCkkCkWWWWs",
            "HWWWWkcCcCkWWWWs",
            "HWWWWWWWWWWWWWWs",
            "HWmWWWWWWWWWWmWs",
            "HWwwwwwwwwwwwwws",
            "wssssssssssssssS"};
    private static final Object[] PORTS = {'y', 0xFFF0C030, 'Y', 0xFFB08A10, 'u', 0xFF3F86D9, 'U', 0xFF1F4E8A};
    private static final Look[] REACTORS = {
            look("a", "A: white and gold, violet plasma", "as a spacecraft's reactor",
                    with(palette(WHITE, 'c', 0xFFC8923A, 'C', 0xFFF7DB86, 'x', 0xFF1A1426, 'p', 0xFFB070FF, 'P', 0xFFF0D0FF, 'd', 0xFF120C1E), PORTS)),
            look("b", "B: dark, orange core", "as Valhalla Base's reactor, its core still lit",
                    with(palette(GRAPHITE, 'c', 0xFFA85A30, 'C', 0xFFF2B07E, 'x', 0xFF1A0E08, 'p', 0xFFFF8A2A, 'P', 0xFFFFE0A0, 'd', 0xFF1E0E06), PORTS)),
            look("c", "C: brass, blue plasma", "copper coils on a brass case",
                    with(palette(BRASS, 'c', 0xFF7E4024, 'C', 0xFFC8703E, 'x', 0xFF081420, 'p', 0xFF40C8FF, 'P', 0xFFE0F8FF, 'd', 0xFF06101A), PORTS)),
            look("d", "D: black, orange core", "B in black: copper coils, the core's glow",
                    with(palette(BLACK, 'c', 0xFFA85A30, 'C', 0xFFF2B07E, 'x', 0xFF140A04, 'p', 0xFFFF8A2A, 'P', 0xFFFFE0A0, 'd', 0xFF1A0C04), PORTS))};
    static final String[] REACTOR_LAMPS = {"off", "run", "idle"};

    private static int[] batterySide(int look, int level) {
        var gauge = BATTERY_GAUGES[look];
        var palette = with(BATTERIES[look].palette());
        for (char digit = '1'; digit <= '4'; digit++) palette.put(digit, digit - '0' <= level ? gauge.lit() : gauge.dark());
        return face(BATTERY_SIDE, palette);
    }
    private static int[] lampColours(String lamp, int frame) {
        return switch (lamp) {
            case "run" -> LAMP_GREEN;
            case "dry" -> frame % 2 == 0 ? LAMP_BLUE : LAMP_DARK;
            case "idle" -> LAMP_AMBER;
            default -> LAMP_DARK;
        };
    }
    private static final int[][] BUBBLES = {{5, 0}, {5, 2}, {8, 1}, {6, 3}};
    private static int[] electrolyserSide(int look, String lamp, int frame) {
        int[] colours = lampColours(lamp, frame);
        var palette = with(ELECTROLYSERS[look].palette(), '*', colours[0], '+', colours[1]);
        String[] rows = ELECTROLYSER_SIDE.clone();
        if (lamp.equals("dry")) for (int y = 5; y <= 10; y++) rows[y] = rows[y].substring(0, 3) + rows[y].substring(3, 11).replace('v', 'a') + rows[y].substring(11);
        int[] image = face(rows, palette);
        if (lamp.equals("run")) for (int[] stream : BUBBLES) {
            int y = 9 - (frame + stream[1]) % 4;
            image[y * 16 + stream[0]] = palette.get('o');
        }
        return image;
    }
    private static final double[] PULSE = {1.0, 0.86, 0.74, 0.86};
    private static final int[][] SPARK = {{7, 4}, {11, 7}, {8, 11}, {4, 8}};
    private static int[] reactorSide(int look, String lamp, int frame) {
        int[] colours = lampColours(lamp, frame);
        var base = REACTORS[look].palette();
        var palette = with(base, '*', colours[0], '+', colours[1]);
        double k = switch (lamp) { case "run" -> PULSE[frame % 4]; case "idle" -> 0.55; default -> 0; };
        if (k == 0) { palette.put('p', scale(base.get('x'), 1.6)); palette.put('P', scale(base.get('x'), 2.2)); }
        else { palette.put('p', scale(base.get('p'), k)); palette.put('P', scale(base.get('P'), k)); }
        int[] image = face(FUSION_SIDE, palette);
        if (lamp.equals("run")) { int[] at = SPARK[frame % 4]; image[at[1] * 16 + at[0]] = 0xFFFFFFFF; }
        return image;
    }

    private static final String[] BLUEPRINT = {
            "................",
            "..oooooooooooo..",
            ".obbbbbbbbbbbbo.",
            ".obwwbbbbbbbbbo.",
            ".obbbbbbbbbbbbo.",
            ".obb........bbo.",
            ".obb........bbo.",
            ".obb........bbo.",
            ".obb........bbo.",
            ".obb........bbo.",
            ".obb........bbo.",
            ".obbbbbbbbbbbbo.",
            ".obbbbbbbbwwwbo.",
            "..oddddddddddo..",
            "...oooooooooo...",
            "................"};
    private static final Map<String, String[]> DRAWINGS = new LinkedHashMap<>();
    static {
        DRAWINGS.put("tracking_solar_panel", new String[] {"wwwwwwww", "w.w..w.w", "wwwwwwww", "...ww...", "...ww...", ".wwwwww."});
        DRAWINGS.put("fusion_reactor", new String[] {".wwwwww.", "ww....ww", "w.wwww.w", "w.wwww.w", "ww....ww", ".wwwwww."});
    }
    private static final Map<Character, Integer> PAPER = Map.of('o', 0xFF14244E, 'b', 0xFF2E54A8, 'w', 0xFFD6E8FF, 'd', 0xFF1E3878, 'p', 0xFF345EB6);
    private static int[] blueprint(String part) {
        String[] grid = BLUEPRINT.clone(), drawing = DRAWINGS.get(part);
        for (int y = 0; y < 6; y++) {
            char[] row = grid[5 + y].toCharArray();
            for (int x = 0; x < 8; x++) row[4 + x] = drawing[y].charAt(x) == 'w' ? 'w' : 'p';
            grid[5 + y] = new String(row);
        }
        return face(grid, PAPER);
    }

    private static final double COS45 = Math.sqrt(0.5), COS30 = Math.cos(Math.toRadians(30)), SIN30 = 0.5;
    private static final double[] VIEW = {COS45 * COS30, SIN30, COS45 * COS30};

    private record Face(int[] tex, double[] uv, int rotation) {}
    private static Face f(int[] tex) { return new Face(tex, new double[] {0, 0, 16, 16}, 0); }
    private static Face f(int[] tex, double u0, double v0, double u1, double v1) { return new Face(tex, new double[] {u0, v0, u1, v1}, 0); }
    private static Face f(int[] tex, double u0, double v0, double u1, double v1, int rotation) { return new Face(tex, new double[] {u0, v0, u1, v1}, rotation); }
    private interface Turn { double[] apply(double[] p); }

    private static double[] add(double[] a, double[] b) { return new double[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]}; }
    private static double[] sub(double[] a, double[] b) { return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    private static double[] neg(double[] a) { return new double[] {-a[0], -a[1], -a[2]}; }
    private static double[] cross(double[] a, double[] b) { return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static double[] turnY(double[] p, double[] c, double a) {
        double x = p[0] - c[0], z = p[2] - c[2];
        return new double[] {c[0] + x * Math.cos(a) - z * Math.sin(a), p[1], c[2] + x * Math.sin(a) + z * Math.cos(a)};
    }
    private static double[] turnX(double[] p, double[] c, double a) {
        double y = p[1] - c[1], z = p[2] - c[2];
        return new double[] {p[0], c[1] + y * Math.cos(a) - z * Math.sin(a), c[2] + y * Math.sin(a) + z * Math.cos(a)};
    }

    private static final class Scene {
        private record Quad(double[] o, double[] u, double[] v, int[] tex, double[] uv, double shade) {}
        private final List<Quad> quads = new ArrayList<>();

        void quad(double[] o, double[] u, double[] v, int[] tex, double[] uv) {
            double[] n = cross(v, u);
            double length = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
            if (length < 1e-9) return;
            double nx = n[0] / length, ny = n[1] / length, nz = n[2] / length;
            if (nx * VIEW[0] + ny * VIEW[1] + nz * VIEW[2] <= 1e-6) return;
            quads.add(new Quad(o, u, v, tex, uv, nx * nx * 0.6 + nz * nz * 0.8 + ny * ny * (ny > 0 ? 1.0 : 0.5)));
        }
        void box(double[] from, double[] to, double[] at, Turn turn, Face up, Face down, Face north, Face south, Face west, Face east) {
            double x0 = from[0] / 16, y0 = from[1] / 16, z0 = from[2] / 16, x1 = to[0] / 16, y1 = to[1] / 16, z1 = to[2] / 16;
            double[][][] corners = {
                    {{x0, y1, z0}, {x1, y1, z0}, {x0, y1, z1}},
                    {{x0, y0, z1}, {x1, y0, z1}, {x0, y0, z0}},
                    {{x1, y1, z0}, {x0, y1, z0}, {x1, y0, z0}},
                    {{x0, y1, z1}, {x1, y1, z1}, {x0, y0, z1}},
                    {{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z0}},
                    {{x1, y1, z1}, {x1, y1, z0}, {x1, y0, z1}}};
            Face[] faces = {up, down, north, south, west, east};
            for (int i = 0; i < 6; i++) {
                if (faces[i] == null) continue;
                double[] tl = place(corners[i][0], turn, at), tr = place(corners[i][1], turn, at), bl = place(corners[i][2], turn, at);
                double[] o = tl, u = sub(tr, tl), v = sub(bl, tl);
                switch (faces[i].rotation()) {
                    case 90 -> { o = add(tl, u); double[] nu = v, nv = neg(u); u = nu; v = nv; }
                    case 180 -> { o = add(add(tl, u), v); u = neg(u); v = neg(v); }
                    case 270 -> { o = add(tl, v); double[] nu = neg(v), nv = u; u = nu; v = nv; }
                    default -> { }
                }
                quad(o, u, v, faces[i].tex(), faces[i].uv());
            }
        }
        private static double[] place(double[] p, Turn turn, double[] at) { return add(turn == null ? p : turn.apply(p), at); }
        void cube(double x, double y, double z, int[] up, int[] down, int[] side) {
            box(new double[] {0, 0, 0}, new double[] {16, 16, 16}, new double[] {x, y, z}, null, f(up), f(down), f(side), f(side), f(side), f(side));
        }

        void render(BufferedImage out, double cx, double cy, double scale) { render(out, cx, cy, scale, 0, out.getWidth()); }
        void render(BufferedImage out, double cx, double cy, double scale, int left, int right) {
            int width = out.getWidth(), height = out.getHeight();
            double[] depth = new double[width * height];
            Arrays.fill(depth, Double.NEGATIVE_INFINITY);
            for (Quad q : quads) {
                double[] po = point(q.o(), cx, cy, scale), pu = way(q.u(), scale), pv = way(q.v(), scale);
                double det = pu[0] * pv[1] - pu[1] * pv[0];
                if (Math.abs(det) < 1e-9) continue;
                double[] xs = {po[0], po[0] + pu[0], po[0] + pv[0], po[0] + pu[0] + pv[0]}, ys = {po[1], po[1] + pu[1], po[1] + pv[1], po[1] + pu[1] + pv[1]};
                int minX = (int) Math.floor(Math.min(Math.min(xs[0], xs[1]), Math.min(xs[2], xs[3]))), maxX = (int) Math.ceil(Math.max(Math.max(xs[0], xs[1]), Math.max(xs[2], xs[3])));
                int minY = (int) Math.floor(Math.min(Math.min(ys[0], ys[1]), Math.min(ys[2], ys[3]))), maxY = (int) Math.ceil(Math.max(Math.max(ys[0], ys[1]), Math.max(ys[2], ys[3])));
                double u0 = q.uv()[0], v0 = q.uv()[1], u1 = q.uv()[2], v1 = q.uv()[3];
                for (int py = Math.max(0, minY); py <= Math.min(height - 1, maxY); py++) {
                    for (int px = Math.max(left, minX); px <= Math.min(Math.min(width, right) - 1, maxX); px++) {
                        double dx = px + 0.5 - po[0], dy = py + 0.5 - po[1];
                        double s = (dx * pv[1] - dy * pv[0]) / det, t = (pu[0] * dy - pu[1] * dx) / det;
                        if (s < 0 || s >= 1 || t < 0 || t >= 1) continue;
                        double d = po[2] + s * pu[2] + t * pv[2];
                        int index = py * width + px;
                        if (d <= depth[index] + 1e-9) continue;
                        double tu = u0 + s * (u1 - u0) - (u1 < u0 ? 1e-7 : 0), tv = v0 + t * (v1 - v0) - (v1 < v0 ? 1e-7 : 0);
                        int ix = Math.clamp((int) Math.floor(tu), 0, 15), iy = Math.clamp((int) Math.floor(tv), 0, 15);
                        int colour = q.tex()[iy * 16 + ix];
                        if ((colour >>> 24) == 0) continue;
                        depth[index] = d;
                        out.setRGB(px, py, 0xFF000000 | scale(colour, q.shade()) & 0xFFFFFF);
                    }
                }
            }
        }
        private static double[] point(double[] p, double cx, double cy, double scale) {
            double[] w = way(p, scale);
            return new double[] {cx + w[0], cy + w[1], w[2]};
        }
        private static double[] way(double[] p, double scale) {
            double across = (p[0] - p[2]) * COS45, toward = (p[0] + p[2]) * COS45;
            return new double[] {across * scale, -(p[1] * COS30 - toward * SIN30) * scale, toward * COS30 + p[1] * SIN30};
        }
    }

    private static void panel(Scene scene, double x, double y, double z, int[] top, int[] back, int[] edge) {
        Face side = f(edge, 0, 0, 16, 3);
        scene.box(new double[] {0, 0, 0}, new double[] {16, 3, 16}, new double[] {x, y, z}, null, f(top), f(back), side, side, side, side);
    }
    private static void panelSouth(Scene scene, double x, double y, double z, int[] top, int[] back, int[] edge) {
        Face side = f(edge, 0, 0, 16, 3);
        double[] c = {0.5, 0.5, 0.5};
        Turn turn = p -> turnX(p, c, Math.PI / 2);
        scene.box(new double[] {0, 0, 0}, new double[] {16, 3, 16}, new double[] {x, y, z}, turn, f(top), f(back), side, side, side, side);
    }
    private static void tracker(Scene scene, double x, double y, double z, double yaw, double pitch, int[][] faces) {
        int[] cells = faces[0], back = faces[1], mount = faces[2], wing = faces[3];
        double[] at = {x, y, z};
        Face plain = f(mount, 6, 4, 10, 8), postSide = f(mount, 7, 4, 9, 11);
        scene.box(new double[] {3, 0, 3}, new double[] {13, 2, 13}, at, null, f(mount, 3, 3, 13, 13), f(mount, 3, 3, 13, 13),
                f(mount, 3, 13, 13, 15), f(mount, 3, 13, 13, 15), f(mount, 3, 13, 13, 15), f(mount, 3, 13, 13, 15));
        scene.box(new double[] {7, 2, 7}, new double[] {9, 9, 9}, at, null, null, null, postSide, postSide, postSide, postSide);
        double[] pivot = {0.5, 11.0 / 16, 0.5};
        Turn turned = p -> turnY(p, pivot, yaw);
        scene.box(new double[] {7, 9, 7}, new double[] {9, 11, 9}, at, turned, plain, null, plain, plain, plain, plain);
        Turn tipped = p -> turnY(turnX(p, pivot, pitch), pivot, yaw);
        Face end = f(back, 0, 0, 11, 1);
        scene.box(new double[] {PLATE_X0, 12, PLATE_Z0}, new double[] {PLATE_SPLIT, 13, PLATE_Z1}, at, tipped,
                f(cells, 0, 0, 16, 11), f(back, 0, 0, 16, 11), f(back, 0, 0, 16, 1), f(back, 0, 0, 16, 1), end, null);
        scene.box(new double[] {PLATE_SPLIT, 12, PLATE_Z0}, new double[] {PLATE_X1, 13, PLATE_Z1}, at, tipped,
                f(wing, 0, 0, 5, 11), f(wing, 8, 0, 13, 11), f(wing, 8, 0, 13, 1), f(wing, 8, 0, 13, 1), null, end);
    }
    private static void cable(Scene scene, double x, double y, double z, int[] tex, boolean... arms) {
        double[] at = {x, y, z};
        Face knot = f(tex, 6, 0, 12, 6), end = f(tex, 0, 0, 6, 6), along = f(tex, 0, 6, 5, 12), across = f(tex, 0, 6, 5, 12, 90);
        scene.box(new double[] {5, 5, 5}, new double[] {11, 11, 11}, at, null, knot, knot, knot, knot, knot, knot);
        for (int side = 0; side < 6; side++) {
            if (!arms[side]) continue;
            double[][] box = ARM_BOXES[side];
            switch (side) {
                case 0 -> scene.box(box[0], box[1], at, null, across, across, end, null, along, along);
                case 1 -> scene.box(box[0], box[1], at, null, along, along, along, along, null, end);
                case 2 -> scene.box(box[0], box[1], at, null, across, across, null, end, along, along);
                case 3 -> scene.box(box[0], box[1], at, null, along, along, along, along, end, null);
                case 4 -> scene.box(box[0], box[1], at, null, end, null, across, across, across, across);
                default -> scene.box(box[0], box[1], at, null, null, end, across, across, across, across);
            }
        }
    }
    private static final double[][][] ARM_BOXES = {
            {{5, 5, 0}, {11, 11, 5}}, {{11, 5, 5}, {16, 11, 11}}, {{5, 5, 11}, {11, 11, 16}},
            {{0, 5, 5}, {5, 11, 11}}, {{5, 11, 5}, {11, 16, 11}}, {{5, 0, 5}, {11, 5, 11}}};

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
    private static final int[] GROUND = face(new String[] {
            "aaabaaaacaaabaaa", "abaaaacaaaabaaca", "aaaaabaaaacaaaaa", "acaaaaaabaaaabaa", "aaaabaaaaaaaaaaa", "baaaaacaabaaacaa",
            "aaacaaaaaaaabaaa", "aaaaaaabaaaaaaab", "abaaacaaaacaaaaa", "aaaaaaaaaaaaabaa", "acaabaaaaabaaaaa", "aaaaaaacaaaaacaa",
            "aabaaaaaaaaaaaaa", "aaaaacaaabaaaaba", "baaaaaaaaaaacaaa", "aacaabaaaaaaaaaa"},
            Map.of('a', 0xFF7C7C80, 'b', 0xFF6A6A6E, 'c', 0xFF8E8E92));

    private static void heading(Graphics2D pen, Look look, int left) {
        pen.setColor(new Color(0xF2F2F2));
        pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        pen.drawString(look.name(), left + 18, 34);
        pen.setColor(new Color(0xA8B0BC));
        pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        pen.drawString(look.note(), left + 18, 54);
    }
    private static void label(Graphics2D pen, String text, int x, int y) {
        pen.setColor(new Color(0xA8B0BC));
        pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        pen.drawString(text, x, y);
    }
    private static void flat(Graphics2D pen, int[] tex, int x, int y, String name) {
        pen.drawImage(image(tex, 16, 16), x, y, 96, 96, null);
        label(pen, name, x, y + 110);
    }
    private static void strip(Graphics2D pen, int[] tex, int rows, int x, int y, String name) {
        pen.drawImage(image(Arrays.copyOf(tex, 16 * rows), 16, rows), x, y, 96, 6 * rows, null);
        label(pen, name, x, y + 6 * rows + 14);
    }

    private interface Column { void paint(BufferedImage sheet, Graphics2D pen, int look, int left, int width); }
    private static BufferedImage sheet(int looks, int height, Column column) {
        int width = 440;
        var sheet = new BufferedImage(width * looks, height, BufferedImage.TYPE_INT_ARGB);
        background(sheet);
        Graphics2D pen = pen(sheet);
        for (int i = 0; i < looks; i++) {
            column.paint(sheet, pen, i, i * width, width);
            if (i > 0) { pen.setColor(new Color(0x2A3040)); pen.fillRect(i * width - 1, 20, 2, height - 40); }
        }
        pen.dispose();
        return sheet;
    }

    private static int[][] panelFaces(int look) {
        var l = PANELS[look];
        return new int[][] {face(l.grid("top", null), l.palette()), face(PANEL_BACK, l.palette()), face(PANEL_EDGE, l.palette())};
    }
    private static double[] across(double i) { return new double[] {i, 0, -i}; }
    private static int acrossX(double cx, double i, double scale) { return (int) Math.round(cx + 2 * i * COS45 * scale); }
    private static void centred(Graphics2D pen, String text, int x, int y) {
        pen.setColor(new Color(0xA8B0BC));
        pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        pen.drawString(text, x - pen.getFontMetrics().stringWidth(text) / 2, y);
    }
    private static void panelColumn(BufferedImage sheet, Graphics2D pen, int look, int left, int width) {
        heading(pen, PANELS[look], left);
        int[][] p = panelFaces(look);
        int middle = left + width / 2, right = left + width;
        var one = new Scene();
        panel(one, -0.5, 0, -0.5, p[0], p[1], p[2]);
        one.render(sheet, middle, 165, 160, left, right);
        var field = new Scene();
        for (int i = 0; i < 3; i++) for (int j = 0; j < 2; j++) { field.cube(i, -1, j, GROUND, GROUND, GROUND); panel(field, i, 0, j, p[0], p[1], p[2]); }
        field.cube(-1, -1, 0, GROUND, GROUND, GROUND);
        field.cube(-1, 0, 0, GROUND, GROUND, GROUND);
        panelSouth(field, -1, 0, 1, p[0], p[1], p[2]);
        field.render(sheet, middle - 30, 330, 50, left, right);
        label(pen, "six on the ground, one on a wall", left + 18, 482);
        flat(pen, p[0], left + 24, 500, "cells");
        flat(pen, p[1], left + 136, 500, "back");
        strip(pen, p[2], 3, left + 248, 500, "edge (3 pixels)");
    }
    private static int[][] trackerFaces(int look) {
        var palette = TRACKERS[look].palette();
        return new int[][] {face(plateCut("cells"), palette), face(plateCut("back"), palette), face(TRACKER_MOUNT, palette), face(plateCut("wing"), palette)};
    }
    private static void plateFlat(Graphics2D pen, String[] rows, Map<Character, Integer> palette, int x, int y, int size, String name) {
        var image = new BufferedImage(21, 11, BufferedImage.TYPE_INT_ARGB);
        for (int r = 0; r < 11; r++) for (int c = 0; c < 21; c++) image.setRGB(c, r, palette.get(rows[r].charAt(c)));
        pen.drawImage(image, x, y, 21 * size, 11 * size, null);
        label(pen, name, x, y + 11 * size + 14);
    }
    private static void trackerColumn(BufferedImage sheet, Graphics2D pen, int look, int left, int width) {
        heading(pen, TRACKERS[look], left);
        int[][] t = trackerFaces(look);
        int middle = left + width / 2, right = left + width;
        var one = new Scene();
        tracker(one, -0.5, -0.5, -0.5, Math.toRadians(-30), Math.toRadians(40), t);
        one.render(sheet, middle, 190, 165, left, right);
        var row = new Scene();
        double scale = 46, step = 1.6;
        for (int i = 0; i < 3; i++) {
            double[] at = across(i * step);
            row.cube(at[0], -1, at[2], GROUND, GROUND, GROUND);
            if (i < 2) tracker(row, at[0], 0, at[2], Math.toRadians(90), Math.toRadians(-60), t);
            else tracker(row, at[0], 0, at[2], 0, 0, t);
        }
        double cx = middle - 2 * step * COS45 * scale;
        row.render(sheet, cx, 392, scale, left, right);
        centred(pen, "facing a low Sun", acrossX(cx, 0.5 * step, scale), 484);
        centred(pen, "Sun overhead", acrossX(cx, 2 * step, scale), 484);
        var palette = TRACKERS[look].palette();
        plateFlat(pen, PLATE_FRONT, palette, left + 24, 500, 6, "plate (eight cells)");
        plateFlat(pen, PLATE_BACK, palette, left + 166, 500, 6, "its back");
        flat(pen, t[2], left + 312, 500, "mount");
    }
    private static void wiresColumn(BufferedImage sheet, Graphics2D pen, int look, int left, int width) {
        heading(pen, CABLES[look], left);
        var l = CABLES[look];
        int[] tex = face(l.grid("cable", CABLE), l.palette()), seal = face(SEALED, SEALS[look].palette());
        int middle = left + width / 2, right = left + width;
        var one = new Scene();
        one.cube(0, -0.5, -1.2, seal, seal, seal);
        cable(one, 0, -0.5, -0.2, tex, true, false, false, true, false, false);
        cable(one, -1, -0.5, -0.2, tex, false, true, false, true, false, false);
        cable(one, -2, -0.5, -0.2, tex, false, true, true, false, true, false);
        one.render(sheet, middle + 40, 210, 105, left, right);
        centred(pen, "cable", middle - 90, 330);
        centred(pen, "sealed cable (in a wall)", middle + 110, 330);
        var run = new Scene();
        for (int i = 0; i < 4; i++) run.cube(i, -1, 0, GROUND, GROUND, GROUND);
        cable(run, 0, 0, 0, tex, false, true, false, false, false, false);
        cable(run, 1, 0, 0, tex, false, true, false, true, false, false);
        cable(run, 2, 0, 0, tex, false, true, false, true, false, false);
        run.cube(3, 0, 0, seal, seal, seal);
        run.cube(3, 1, 0, seal, seal, seal);
        run.cube(3, 0, -1, seal, seal, seal);
        run.render(sheet, middle - 60, 372, 42, left, right);
        flat(pen, tex, left + 24, 500, "cable");
        flat(pen, seal, left + 136, 500, "sealed cable");
    }
    private static void batteryColumn(BufferedImage sheet, Graphics2D pen, int look, int left, int width) {
        heading(pen, BATTERIES[look], left);
        var palette = BATTERIES[look].palette();
        int[] top = face(BATTERY_TOP, palette), bottom = face(BOTTOM, palette);
        int middle = left + width / 2, right = left + width;
        var one = new Scene();
        one.cube(-0.5, -0.5, -0.5, top, bottom, batterySide(look, 3));
        one.render(sheet, middle, 190, 140, left, right);
        var row = new Scene();
        double scale = 44, cx = middle - 4 * COS45 * scale;
        for (int level = 0; level <= 4; level++) { double[] at = across(level); row.cube(at[0] - 0.5, -0.5, at[2] - 0.5, top, bottom, batterySide(look, level)); }
        row.render(sheet, cx, 400, scale, left, right);
        String[] says = {"empty", "a quarter", "half", "three quarters", "full"};
        for (int level = 0; level <= 4; level++) centred(pen, says[level], acrossX(cx, level, scale), level % 2 == 0 ? 462 : 476);
        flat(pen, batterySide(look, 4), left + 24, 500, "side (full)");
        flat(pen, top, left + 136, 500, "top");
        flat(pen, bottom, left + 248, 500, "underside");
    }
    private static int[] supplySide, supplyTop, supplyBottom;
    private static void electrolyserColumn(BufferedImage sheet, Graphics2D pen, int look, int left, int width) {
        heading(pen, ELECTROLYSERS[look], left);
        var palette = ELECTROLYSERS[look].palette();
        int[] top = face(ELECTROLYSER_TOP, palette), bottom = face(BOTTOM, palette);
        int middle = left + width / 2, right = left + width;
        var one = new Scene();
        one.cube(-1, -0.5, -0.5, top, bottom, electrolyserSide(look, "run", 0));
        if (supplySide != null) one.cube(0, -0.5, -0.5, supplyTop, supplyBottom, supplySide);
        one.render(sheet, middle, 190, 120, left, right);
        centred(pen, "running, beside an Oxygen Supply", middle, 300);
        var row = new Scene();
        double scale = 46, cx = middle - 3 * COS45 * scale;
        for (int i = 0; i < 4; i++) { double[] at = across(i); row.cube(at[0] - 0.5, -0.5, at[2] - 0.5, top, bottom, electrolyserSide(look, ELECTROLYSER_LAMPS[i], 0)); }
        row.render(sheet, cx, 385, scale, left, right);
        String[] says = {"no power", "making oxygen", "out of water", "nowhere to put it"};
        for (int i = 0; i < 4; i++) centred(pen, says[i], acrossX(cx, i, scale), i % 2 == 0 ? 450 : 464);
        for (int frame = 0; frame < 4; frame++) pen.drawImage(image(electrolyserSide(look, "run", frame), 16, 16), left + 24 + frame * 52, 490, 48, 48, null);
        label(pen, "running (four frames)", left + 24, 552);
        flat(pen, electrolyserSide(look, "dry", 0), left + 24, 572, "out of water");
        flat(pen, top, left + 136, 572, "top");
        flat(pen, bottom, left + 248, 572, "underside");
    }
    private static void reactorColumn(BufferedImage sheet, Graphics2D pen, int look, int left, int width) {
        heading(pen, REACTORS[look], left);
        var palette = REACTORS[look].palette();
        int[] top = face(FUSION_TOP, palette), bottom = face(BOTTOM, palette);
        int middle = left + width / 2, right = left + width;
        var one = new Scene();
        one.cube(-0.5, -0.5, -0.5, top, bottom, reactorSide(look, "run", 0));
        one.render(sheet, middle, 190, 140, left, right);
        var row = new Scene();
        double scale = 50, cx = middle - 2 * COS45 * scale;
        for (int i = 0; i < 3; i++) { double[] at = across(i); row.cube(at[0] - 0.5, -0.5, at[2] - 0.5, top, bottom, reactorSide(look, REACTOR_LAMPS[i], 0)); }
        row.render(sheet, cx, 385, scale, left, right);
        String[] says = {"no fuel", "burning", "nowhere to send it"};
        for (int i = 0; i < 3; i++) centred(pen, says[i], acrossX(cx, i, scale), i % 2 == 0 ? 452 : 466);
        for (int frame = 0; frame < 4; frame++) pen.drawImage(image(reactorSide(look, "run", frame), 16, 16), left + 24 + frame * 52, 490, 48, 48, null);
        label(pen, "burning (four frames)", left + 24, 552);
        flat(pen, top, left + 24, 572, "top: helium-3, deuterium");
        flat(pen, bottom, left + 200, 572, "underside");
    }
    private static final int[] SET_MACHINES = {0, 1, 3, 2};
    private static Map<String, Integer> kit = Map.of("panel", 0, "tracker", 0, "wires", 0, "battery", 0);
    private static int chosenMachine = -1;
    private static void setColumn(BufferedImage sheet, Graphics2D pen, int column, int left, int width) {
        int machine = chosenMachine >= 0 ? chosenMachine : SET_MACHINES[column];
        pen.setColor(new Color(0xF2F2F2));
        pen.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        pen.drawString("Electrolyser and reactor " + "ABCD".charAt(machine), left + 18, 34);
        pen.setColor(new Color(0xA8B0BC));
        pen.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        pen.drawString("with the panel, tracker, cables and battery chosen", left + 18, 54);
        int[][] p = panelFaces(kit.get("panel")), t = trackerFaces(kit.get("tracker"));
        var cl = CABLES[kit.get("wires")];
        int[] tex = face(cl.grid("cable", CABLE), cl.palette()), seal = face(SEALED, SEALS[kit.get("wires")].palette());
        int battery = kit.get("battery");
        var bp = BATTERIES[battery].palette();
        var ep = ELECTROLYSERS[machine].palette();
        var rp = REACTORS[machine].palette();
        var base = new Scene();
        for (int i = 0; i < 5; i++) for (int j = 0; j < 4; j++) base.cube(i, -1, j, GROUND, GROUND, GROUND);
        base.cube(0, 0, 0, face(FUSION_TOP, rp), face(BOTTOM, rp), reactorSide(machine, "run", 0));
        base.cube(1, 0, 0, face(BATTERY_TOP, bp), face(BOTTOM, bp), batterySide(battery, 3));
        base.cube(2, 0, 0, face(ELECTROLYSER_TOP, ep), face(BOTTOM, ep), electrolyserSide(machine, "run", 1));
        if (supplySide != null) base.cube(3, 0, 0, supplyTop, supplyBottom, supplySide);
        base.cube(4, 0, 0, seal, seal, seal);
        cable(base, 0, 1, 0, tex, false, true, false, false, false, true);
        cable(base, 1, 1, 0, tex, false, true, false, true, false, true);
        cable(base, 2, 1, 0, tex, false, false, true, true, false, true);
        cable(base, 2, 1, 1, tex, true, false, false, false, false, true);
        cable(base, 2, 0, 1, tex, false, false, true, false, true, false);
        for (int i = 0; i < 3; i++) for (int j = 2; j < 4; j++) panel(base, i, 0, j, p[0], p[1], p[2]);
        tracker(base, 4, 0, 3, Math.toRadians(-30), Math.toRadians(40), t);
        base.render(sheet, left + width / 2 - 20, 260, 62, left, left + width);
    }

    private static void write(File file, String text) throws Exception {
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), text.replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8));
    }
    private static void png(File file, int[] pixels, int height) throws Exception {
        file.getParentFile().mkdirs();
        ImageIO.write(image(pixels, 16, height), "png", file);
    }
    private static int[] frames(int[]... frames) {
        int[] out = new int[256 * frames.length];
        for (int i = 0; i < frames.length; i++) System.arraycopy(frames[i], 0, out, 256 * i, 256);
        return out;
    }
    private static String tex(String name) { return "\"" + NS + ":block/" + name + "\""; }
    private static String cubeBottomTop(String side, String top, String bottom) {
        return "{\n  \"parent\": \"minecraft:block/cube_bottom_top\",\n  \"textures\": {\n    \"side\": " + tex(side) + ",\n    \"top\": " + tex(top)
                + ",\n    \"bottom\": " + tex(bottom) + "\n  }\n}\n";
    }
    private static String faceJson(String texture, double[] uv, String cull, int rotation) {
        StringBuilder s = new StringBuilder("{\"uv\": [" + num(uv[0]) + ", " + num(uv[1]) + ", " + num(uv[2]) + ", " + num(uv[3]) + "], \"texture\": \"#" + texture + "\"");
        if (rotation != 0) s.append(", \"rotation\": ").append(rotation);
        if (cull != null) s.append(", \"cullface\": \"").append(cull).append("\"");
        return s.append("}").toString();
    }
    private static String num(double v) { return v == Math.rint(v) ? Integer.toString((int) v) : Double.toString(v); }
    private static String element(double[] from, double[] to, String rotation, String... faces) {
        StringBuilder s = new StringBuilder("    {\"from\": [" + num(from[0]) + ", " + num(from[1]) + ", " + num(from[2]) + "], \"to\": [" + num(to[0]) + ", " + num(to[1]) + ", " + num(to[2]) + "],");
        if (rotation != null) s.append(" \"rotation\": ").append(rotation).append(",");
        s.append("\n      \"faces\": {");
        String[] names = {"up", "down", "north", "south", "west", "east"};
        boolean first = true;
        for (int i = 0; i < 6; i++) {
            if (faces[i] == null) continue;
            s.append(first ? "\n" : ",\n").append("        \"").append(names[i]).append("\": ").append(faces[i]);
            first = false;
        }
        return s.append("\n      }}").toString();
    }
    private static String model(String parent, Map<String, String> textures, List<String> elements) {
        StringBuilder s = new StringBuilder("{\n");
        if (parent != null) s.append("  \"parent\": \"").append(parent).append("\",\n");
        s.append("  \"textures\": {\n");
        int i = 0;
        for (var entry : textures.entrySet()) s.append("    \"").append(entry.getKey()).append("\": ").append(tex(entry.getValue())).append(++i < textures.size() ? ",\n" : "\n");
        s.append("  }");
        if (elements != null) s.append(",\n  \"elements\": [\n").append(String.join(",\n", elements)).append("\n  ]");
        return s.append("\n}\n").toString();
    }
    private static Map<String, String> textures(String... pairs) {
        var map = new LinkedHashMap<String, String>();
        for (int i = 0; i < pairs.length; i += 2) map.put(pairs[i], pairs[i + 1]);
        return map;
    }
    private static final double[] FULL = {0, 0, 16, 16};
    private static String facingStates(String model) {
        String m = "\"" + NS + ":block/" + model + "\"";
        return "{\n  \"variants\": {\n"
                + "    \"facing=up\": { \"model\": " + m + " },\n"
                + "    \"facing=down\": { \"model\": " + m + ", \"x\": 180 },\n"
                + "    \"facing=north\": { \"model\": " + m + ", \"x\": 90 },\n"
                + "    \"facing=south\": { \"model\": " + m + ", \"x\": 90, \"y\": 180 },\n"
                + "    \"facing=west\": { \"model\": " + m + ", \"x\": 90, \"y\": 270 },\n"
                + "    \"facing=east\": { \"model\": " + m + ", \"x\": 90, \"y\": 90 }\n  }\n}\n";
    }

    private static void writeGame(File project, Map<String, Integer> chosen) throws Exception {
        File assets = new File(project, "src/main/resources/assets/" + NS);
        File blocks = new File(assets, "textures/block"), items = new File(assets, "textures/item"), models = new File(assets, "models/block"),
                itemModels = new File(assets, "models/item"), states = new File(assets, "blockstates");

        int[][] p = panelFaces(chosen.get("panel"));
        png(new File(blocks, "solar_panel_top.png"), p[0], 16);
        png(new File(blocks, "solar_panel_back.png"), p[1], 16);
        png(new File(blocks, "solar_panel_edge.png"), p[2], 16);
        double[] edgeUv = {0, 0, 16, 3};
        write(new File(models, "solar_panel.json"), model("minecraft:block/block", textures("particle", "solar_panel_top", "top", "solar_panel_top", "back", "solar_panel_back", "edge", "solar_panel_edge"),
                List.of(element(new double[] {0, 0, 0}, new double[] {16, 3, 16}, null, faceJson("top", FULL, null, 0), faceJson("back", FULL, "down", 0),
                        faceJson("edge", edgeUv, "north", 0), faceJson("edge", edgeUv, "south", 0), faceJson("edge", edgeUv, "west", 0), faceJson("edge", edgeUv, "east", 0)))));
        write(new File(states, "solar_panel.json"), facingStates("solar_panel"));
        write(new File(itemModels, "solar_panel.json"), "{\n  \"parent\": \"" + NS + ":block/solar_panel\"\n}\n");

        int[][] t = trackerFaces(chosen.get("tracker"));
        png(new File(blocks, "tracking_solar_panel_cells.png"), t[0], 16);
        png(new File(blocks, "tracking_solar_panel_back.png"), t[1], 16);
        png(new File(blocks, "tracking_solar_panel_mount.png"), t[2], 16);
        png(new File(blocks, "tracking_solar_panel_wing.png"), t[3], 16);
        String baseSide = faceJson("mount", new double[] {3, 13, 13, 15}, null, 0), post = faceJson("mount", new double[] {7, 4, 9, 11}, null, 0),
                plain = faceJson("mount", new double[] {6, 4, 10, 8}, null, 0);
        String base = element(new double[] {3, 0, 3}, new double[] {13, 2, 13}, null, faceJson("mount", new double[] {3, 3, 13, 13}, null, 0),
                faceJson("mount", new double[] {3, 3, 13, 13}, "down", 0), baseSide, baseSide, baseSide, baseSide);
        String postElement = element(new double[] {7, 2, 7}, new double[] {9, 9, 9}, null, null, null, post, post, post, post);
        var trackerTextures = textures("particle", "tracking_solar_panel_mount", "mount", "tracking_solar_panel_mount", "cells", "tracking_solar_panel_cells", "back", "tracking_solar_panel_back",
                "wing", "tracking_solar_panel_wing");
        write(new File(models, "tracking_solar_panel.json"), model("minecraft:block/block", trackerTextures, List.of(base, postElement)));
        String hinge = element(new double[] {7, 9, 7}, new double[] {9, 11, 9}, null, plain, null, plain, plain, plain, plain);
        write(new File(models, "tracking_solar_panel_hinge.json"), model(null, trackerTextures, List.of(hinge)));
        String plateEnd = faceJson("back", new double[] {0, 0, 11, 1}, null, 0);
        String[] mainFaces = {faceJson("cells", new double[] {0, 0, 16, 11}, null, 0), faceJson("back", new double[] {0, 0, 16, 11}, null, 0),
                faceJson("back", new double[] {0, 0, 16, 1}, null, 0), faceJson("back", new double[] {0, 0, 16, 1}, null, 0), plateEnd, null};
        String[] sideFaces = {faceJson("wing", new double[] {0, 0, 5, 11}, null, 0), faceJson("wing", new double[] {8, 0, 13, 11}, null, 0),
                faceJson("wing", new double[] {8, 0, 13, 1}, null, 0), faceJson("wing", new double[] {8, 0, 13, 1}, null, 0), null, plateEnd};
        String tip = "{\"origin\": [8, 11, 8], \"axis\": \"x\", \"angle\": -22.5}";
        double[] mainFrom = {PLATE_X0, 12, PLATE_Z0}, mainTo = {PLATE_SPLIT, 13, PLATE_Z1}, sideFrom = {PLATE_SPLIT, 12, PLATE_Z0}, sideTo = {PLATE_X1, 13, PLATE_Z1};
        write(new File(models, "tracking_solar_panel_plate.json"), model(null, trackerTextures,
                List.of(element(mainFrom, mainTo, null, mainFaces), element(sideFrom, sideTo, null, sideFaces))));
        write(new File(itemModels, "tracking_solar_panel.json"), model("minecraft:block/block", trackerTextures,
                List.of(base, postElement, hinge, element(mainFrom, mainTo, tip, mainFaces), element(sideFrom, sideTo, tip, sideFaces))));
        write(new File(states, "tracking_solar_panel.json"), facingStates("tracking_solar_panel"));

        int wires = chosen.get("wires");
        var cl = CABLES[wires];
        png(new File(blocks, "power_cable.png"), face(cl.grid("cable", CABLE), cl.palette()), 16);
        double[] knot = {6, 0, 12, 6}, end = {0, 0, 6, 6}, along = {0, 6, 5, 12};
        String k = faceJson("cable", knot, null, 0);
        var cableTextures = textures("particle", "power_cable", "cable", "power_cable");
        write(new File(models, "power_cable_core.json"), model("minecraft:block/block", cableTextures,
                List.of(element(new double[] {5, 5, 5}, new double[] {11, 11, 11}, null, k, k, k, k, k, k))));
        String[] sides = {"north", "east", "south", "west", "up", "down"};
        String[] arms = new String[6];
        for (int side = 0; side < 6; side++) {
            String a = faceJson("cable", along, null, 0), x = faceJson("cable", along, null, 90), e = faceJson("cable", end, sides[side], 0);
            double[][] box = ARM_BOXES[side];
            arms[side] = switch (side) {
                case 0 -> element(box[0], box[1], null, x, x, e, null, a, a);
                case 1 -> element(box[0], box[1], null, a, a, a, a, null, e);
                case 2 -> element(box[0], box[1], null, x, x, null, e, a, a);
                case 3 -> element(box[0], box[1], null, a, a, a, a, e, null);
                case 4 -> element(box[0], box[1], null, e, null, x, x, x, x);
                default -> element(box[0], box[1], null, null, e, x, x, x, x);
            };
            write(new File(models, "power_cable_" + sides[side] + ".json"), model(null, cableTextures, List.of(arms[side])));
        }
        StringBuilder multipart = new StringBuilder("{\n  \"multipart\": [\n    { \"apply\": { \"model\": \"" + NS + ":block/power_cable_core\" } }");
        for (String side : sides) multipart.append(",\n    { \"when\": { \"").append(side).append("\": \"true\" }, \"apply\": { \"model\": \"").append(NS).append(":block/power_cable_").append(side).append("\" } }");
        write(new File(states, "power_cable.json"), multipart.append("\n  ]\n}\n").toString());
        write(new File(itemModels, "power_cable.json"), model("minecraft:block/block", cableTextures,
                List.of(element(new double[] {5, 5, 5}, new double[] {11, 11, 11}, null, k, k, k, k, k, k), arms[1], arms[3])));
        png(new File(blocks, "sealed_power_cable.png"), face(SEALED, SEALS[wires].palette()), 16);
        write(new File(models, "sealed_power_cable.json"), "{\n  \"parent\": \"minecraft:block/cube_all\",\n  \"textures\": {\n    \"all\": " + tex("sealed_power_cable") + "\n  }\n}\n");
        write(new File(states, "sealed_power_cable.json"), "{\n  \"variants\": {\n    \"\": { \"model\": \"" + NS + ":block/sealed_power_cable\" }\n  }\n}\n");
        write(new File(itemModels, "sealed_power_cable.json"), "{\n  \"parent\": \"" + NS + ":block/sealed_power_cable\"\n}\n");

        int battery = chosen.get("battery");
        var bp = BATTERIES[battery].palette();
        png(new File(blocks, "battery_top.png"), face(BATTERY_TOP, bp), 16);
        png(new File(blocks, "battery_bottom.png"), face(BOTTOM, bp), 16);
        StringBuilder batteryStates = new StringBuilder("{\n  \"variants\": {\n");
        for (int level = 0; level <= 4; level++) {
            png(new File(blocks, "battery_side_" + level + ".png"), batterySide(battery, level), 16);
            write(new File(models, "battery_" + level + ".json"), cubeBottomTop("battery_side_" + level, "battery_top", "battery_bottom"));
            batteryStates.append("    \"level=").append(level).append("\": { \"model\": \"").append(NS).append(":block/battery_").append(level).append("\" }").append(level == 4 ? "\n" : ",\n");
        }
        write(new File(states, "battery.json"), batteryStates.append("  }\n}\n").toString());
        write(new File(itemModels, "battery.json"), "{\n  \"parent\": \"" + NS + ":block/battery_2\"\n}\n");

        int electrolyser = chosen.get("electrolyser");
        var ep = ELECTROLYSERS[electrolyser].palette();
        png(new File(blocks, "electrolyser_top.png"), face(ELECTROLYSER_TOP, ep), 16);
        png(new File(blocks, "electrolyser_bottom.png"), face(BOTTOM, ep), 16);
        StringBuilder electrolyserStates = new StringBuilder("{\n  \"variants\": {\n");
        for (int i = 0; i < ELECTROLYSER_LAMPS.length; i++) {
            String lamp = ELECTROLYSER_LAMPS[i], name = "electrolyser_side_" + lamp;
            File texture = new File(blocks, name + ".png"), meta = new File(blocks, name + ".png.mcmeta");
            if (lamp.equals("run")) {
                png(texture, frames(electrolyserSide(electrolyser, lamp, 0), electrolyserSide(electrolyser, lamp, 1), electrolyserSide(electrolyser, lamp, 2), electrolyserSide(electrolyser, lamp, 3)), 64);
                write(meta, "{ \"animation\": { \"frametime\": 4 } }\n");
            } else if (lamp.equals("dry")) {
                png(texture, frames(electrolyserSide(electrolyser, lamp, 0), electrolyserSide(electrolyser, lamp, 1)), 32);
                write(meta, "{ \"animation\": { \"frametime\": 10 } }\n");
            } else {
                png(texture, electrolyserSide(electrolyser, lamp, 0), 16);
                meta.delete();
            }
            write(new File(models, "electrolyser_" + lamp + ".json"), cubeBottomTop(name, "electrolyser_top", "electrolyser_bottom"));
            electrolyserStates.append("    \"lamp=").append(lamp).append("\": { \"model\": \"").append(NS).append(":block/electrolyser_").append(lamp).append("\" }")
                    .append(i == ELECTROLYSER_LAMPS.length - 1 ? "\n" : ",\n");
        }
        write(new File(states, "electrolyser.json"), electrolyserStates.append("  }\n}\n").toString());
        write(new File(itemModels, "electrolyser.json"), "{\n  \"parent\": \"" + NS + ":block/electrolyser_idle\"\n}\n");

        int reactor = chosen.get("fusion");
        var rp = REACTORS[reactor].palette();
        png(new File(blocks, "fusion_reactor_top.png"), face(FUSION_TOP, rp), 16);
        png(new File(blocks, "fusion_reactor_bottom.png"), face(BOTTOM, rp), 16);
        StringBuilder reactorStates = new StringBuilder("{\n  \"variants\": {\n");
        for (int i = 0; i < REACTOR_LAMPS.length; i++) {
            String lamp = REACTOR_LAMPS[i], name = "fusion_reactor_side_" + lamp;
            File texture = new File(blocks, name + ".png"), meta = new File(blocks, name + ".png.mcmeta");
            if (lamp.equals("run")) {
                png(texture, frames(reactorSide(reactor, lamp, 0), reactorSide(reactor, lamp, 1), reactorSide(reactor, lamp, 2), reactorSide(reactor, lamp, 3)), 64);
                write(meta, "{ \"animation\": { \"frametime\": 3, \"interpolate\": true } }\n");
            } else {
                png(texture, reactorSide(reactor, lamp, 0), 16);
                meta.delete();
            }
            write(new File(models, "fusion_reactor_" + lamp + ".json"), cubeBottomTop(name, "fusion_reactor_top", "fusion_reactor_bottom"));
            reactorStates.append("    \"lamp=").append(lamp).append("\": { \"model\": \"").append(NS).append(":block/fusion_reactor_").append(lamp).append("\" }")
                    .append(i == REACTOR_LAMPS.length - 1 ? "\n" : ",\n");
        }
        write(new File(states, "fusion_reactor.json"), reactorStates.append("  }\n}\n").toString());
        write(new File(itemModels, "fusion_reactor.json"), "{\n  \"parent\": \"" + NS + ":block/fusion_reactor_off\"\n}\n");

        for (String part : DRAWINGS.keySet()) {
            png(new File(items, "blueprint_" + part + ".png"), blueprint(part), 16);
            write(new File(itemModels, "blueprint_" + part + ".json"), "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": {\n    \"layer0\": \"" + NS + ":item/blueprint_" + part + "\"\n  }\n}\n");
        }
        chosenMachine = chosen.get("electrolyser");
        ImageIO.write(sheet(1, 560, PowerTexturePainter::setColumn), "png", new File(project, "art/power-sheet.png"));
        chosenMachine = -1;
    }

    private static int[] read(File file) throws Exception {
        if (!file.isFile()) return null;
        var image = ImageIO.read(file);
        int[] pixels = new int[256];
        image.getRGB(0, 0, 16, 16, pixels, 0, 16);
        return pixels;
    }

    public static void main(String[] args) throws Exception {
        File project = new File(args[0]);
        boolean write = args.length > 1 && args[1].equals("write");
        var chosen = new HashMap<String, Integer>(Map.of("panel", 0, "tracker", 0, "wires", 0, "battery", 0, "electrolyser", 0, "fusion", 0));
        var looks = Map.of("panel", PANELS.length, "tracker", TRACKERS.length, "wires", CABLES.length, "battery", BATTERIES.length,
                "electrolyser", ELECTROLYSERS.length, "fusion", REACTORS.length);
        if (args.length > 2 && !args[2].isBlank()) for (String pair : args[2].split(",")) {
            String[] kv = pair.trim().split("=");
            int index = kv.length == 2 && kv[1].length() == 1 ? "abcd".indexOf(kv[1].charAt(0)) : -1;
            if (!chosen.containsKey(kv[0]) || index < 0 || index >= looks.get(kv[0])) throw new IllegalArgumentException("Not a choice: " + pair);
            chosen.put(kv[0], index);
        }
        kit = Map.of("panel", chosen.get("panel"), "tracker", chosen.get("tracker"), "wires", chosen.get("wires"), "battery", chosen.get("battery"));
        File textures = new File(project, "src/main/resources/assets/" + NS + "/textures/block");
        supplySide = read(new File(textures, "oxygen_supply_sealed_2.png"));
        supplyTop = read(new File(textures, "oxygen_supply_top.png"));
        supplyBottom = read(new File(textures, "oxygen_supply_bottom.png"));
        File preview = new File(project, "preview");
        preview.mkdirs();
        ImageIO.write(sheet(3, 640, PowerTexturePainter::panelColumn), "png", new File(preview, "power-solar-panel.png"));
        ImageIO.write(sheet(3, 640, PowerTexturePainter::trackerColumn), "png", new File(preview, "power-tracking-panel.png"));
        ImageIO.write(sheet(3, 640, PowerTexturePainter::wiresColumn), "png", new File(preview, "power-cables.png"));
        ImageIO.write(sheet(3, 640, PowerTexturePainter::batteryColumn), "png", new File(preview, "power-battery.png"));
        ImageIO.write(sheet(ELECTROLYSERS.length, 720, PowerTexturePainter::electrolyserColumn), "png", new File(preview, "power-electrolyser.png"));
        ImageIO.write(sheet(REACTORS.length, 720, PowerTexturePainter::reactorColumn), "png", new File(preview, "power-fusion-reactor.png"));
        ImageIO.write(sheet(SET_MACHINES.length, 560, PowerTexturePainter::setColumn), "png", new File(preview, "power-sets.png"));
        var prints = new BufferedImage(16 * 2 + 16, 16, BufferedImage.TYPE_INT_ARGB);
        prints.setRGB(0, 0, 16, 16, blueprint("tracking_solar_panel"), 0, 16);
        prints.setRGB(32, 0, 16, 16, blueprint("fusion_reactor"), 0, 16);
        var big = new BufferedImage(48 * 6, 16 * 6, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pen = big.createGraphics();
        pen.drawImage(prints, 0, 0, 48 * 6, 16 * 6, null);
        pen.dispose();
        ImageIO.write(big, "png", new File(preview, "power-blueprints.png"));
        System.out.println("Pictures in " + preview);
        if (!write) return;
        writeGame(project, chosen);
        System.out.println("Looks " + chosen + " written");
    }

    private PowerTexturePainter() {}
}
