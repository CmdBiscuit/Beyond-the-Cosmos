import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;

/** Lyra long-range scout: an original spacecraft design study for Beyond the Cosmos. */
public final class LyraStudio {
    record Material(String name, BufferedImage image, boolean fit, boolean emissive, boolean glass) {}
    static final Map<String, Material> MATERIALS = new LinkedHashMap<>();

    static void material(String name, BufferedImage image, boolean fit, boolean emissive, boolean glass) {
        MATERIALS.put(name, new Material(name, image, fit, emissive, glass));
    }

    static BufferedImage image(int w, int h) { return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); }
    static void px(BufferedImage im, int x, int y, int rgb) {
        im.setRGB(Math.floorMod(x, im.getWidth()), Math.floorMod(y, im.getHeight()), 0xFF000000 | rgb);
    }
    static void pxa(BufferedImage im, int x, int y, int rgb, int alpha) {
        im.setRGB(Math.floorMod(x, im.getWidth()), Math.floorMod(y, im.getHeight()), (alpha << 24) | (rgb & 0xFFFFFF));
    }
    static double hash(int x, int y, int salt) {
        int h = x * 374761393 + y * 668265263 + salt * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0x7fffffff) / (double) 0x7fffffff;
    }

    static BufferedImage plating(int base, int light, int shade, int seam, int rivet, int wear, int salt) {
        var im = image(32, 32);
        for (int y = 0; y < 32; y++) {
            int row = y / 16, py = y % 16, seamX = row == 0 ? 0 : 16;
            for (int x = 0; x < 32; x++) {
                int rx = Math.floorMod(x - seamX, 32), c = base;
                if (rx == 0 || py == 0) c = seam;
                else if (py == 1 || rx == 1) c = light;
                else if (py == 15 || rx == 31) c = shade;
                else if (hash(x, y, salt) < 0.06) c = wear;
                px(im, x, y, c);
            }
        }
        for (int row = 0; row < 2; row++) {
            int seamX = row == 0 ? 0 : 16;
            for (int[] r : new int[][] {{3, 3}, {28, 3}, {3, 12}, {28, 12}}) {
                int x = seamX + r[0], y = row * 16 + r[1];
                px(im, x, y, rivet);
                px(im, x + 1, y + 1, shade);
            }
        }
        for (int x = 20; x <= 26; x++) { px(im, x, 20, seam); px(im, x, 25, seam); px(im, x, 21, light); }
        for (int y = 20; y <= 25; y++) { px(im, 20, y, seam); px(im, 26, y, seam); }
        px(im, 25, 23, rivet);
        return im;
    }

    static BufferedImage foil() {
        var im = image(32, 32);
        int[] palette = {0x6E4814, 0x9A6720, 0xC28A2E, 0xDFAC48, 0xF6D47E};
        int n = 16;
        double[][] seeds = new double[n][2];
        for (int i = 0; i < n; i++) { seeds[i][0] = hash(i, 1, 91) * 32; seeds[i][1] = hash(i, 2, 91) * 32; }
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double best = 1e9, second = 1e9;
            int facet = 0;
            for (int i = 0; i < n; i++) {
                double dx = Math.abs(x + 0.5 - seeds[i][0]), dy = Math.abs(y + 0.5 - seeds[i][1]);
                dx = Math.min(dx, 32 - dx); dy = Math.min(dy, 32 - dy);
                double d = Math.hypot(dx, dy);
                if (d < best) { second = best; best = d; facet = i; } else if (d < second) second = d;
            }
            int shade = 1 + (int) (hash(facet, 3, 92) * 3);
            if (second - best < 1.1) shade = Math.max(0, shade - 1);
            if (hash(x, y, 93) < 0.025) shade = 4;
            px(im, x, y, palette[shade]);
        }
        return im;
    }

    static BufferedImage graphite() {
        var im = image(32, 32);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int c = 0x262A31;
            if (hash(x, 0, 5) < 0.3 && hash(x, y / 5, 6) < 0.8) c = 0x2C3139;
            if (hash(x, y, 7) < 0.04) c = 0x22252B;
            if (y % 16 == 0) c = 0x1A1D22;
            else if (y % 16 == 1) c = 0x333944;
            px(im, x, y, c);
        }
        for (int[] b : new int[][] {{6, 5}, {22, 5}, {14, 21}, {30, 21}}) { px(im, b[0], b[1], 0x4A515C); px(im, b[0] + 1, b[1] + 1, 0x1A1D22); }
        return im;
    }

    static BufferedImage glass() {
        var im = image(32, 32);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int d = Math.floorMod(x + y, 32);
            if (d == 5) pxa(im, x, y, 0xDDF5FF, 84);
            else if (d == 19 && hash(x, y, 8) < 0.5) pxa(im, x, y, 0xDDF5FF, 70);
            else pxa(im, x, y, 0x86C8E6, 46);
        }
        return im;
    }

    static BufferedImage glow() {
        var im = image(16, 16);
        int[] ramp = {0xFFFFFF, 0xCFF7FF, 0x86E5FF, 0x3BB6EE, 0x1B73BC};
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double d = Math.hypot(x - 7.5, y - 7.5) / 10.6;
            px(im, x, y, ramp[Math.min(4, (int) (d * 5.2))]);
        }
        return im;
    }

    static BufferedImage nozzle() {
        var im = image(16, 16);
        int[] rings = {0x2A2E35, 0x4C525B, 0x363B43, 0x5D5280, 0x3D3663, 0x16181C, 0x101215, 0x101215};
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px(im, x, y, rings[Math.min(Math.min(x, y), Math.min(15 - x, 15 - y))]);
        return im;
    }

    static BufferedImage grille() {
        var im = image(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = switch (y % 4) { case 0, 1 -> 0x121418; case 2 -> 0x3B414A; default -> 0x2B3038; };
            if (x == 0 || x == 15) c = 0x23272E;
            px(im, x, y, c);
        }
        return im;
    }

    static BufferedImage lamp(int rim, int core, int hot) {
        var im = image(8, 8);
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
            int ring = Math.min(Math.min(x, y), Math.min(7 - x, 7 - y));
            px(im, x, y, ring == 0 ? rim : ring == 1 ? core : hot);
        }
        return im;
    }

    static BufferedImage fabric() {
        var im = image(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = 0x6B1E2A;
            boolean seam = Math.floorMod(x + y, 8) == 0 || Math.floorMod(x - y, 8) == 0;
            if (seam) c = (x % 2 == 0) ? 0x4A121B : 0x58172A;
            else if (Math.floorMod(x + y + 1, 8) == 0 || Math.floorMod(x - y + 1, 8) == 0) c = 0x86293B;
            px(im, x, y, c);
        }
        return im;
    }

    static final int PANEL = 0x1D222A, PANEL_EDGE = 0x121519, PANEL_LIT = 0x2A3039, BEZEL = 0x0B0D10;
    static final int AMBER = 0xF0A830, RED = 0xE8483A, GREEN = 0x5EE07A, CYAN = 0x43D1E8, TEXT = 0x3FD3EA;

    static BufferedImage panel(int w, int h) {
        var im = image(w, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
            px(im, x, y, (x == 0 || y == 0 || x == w - 1 || y == h - 1) ? PANEL_EDGE : y == 1 ? PANEL_LIT : PANEL);
        return im;
    }

    static BufferedImage dashPanel() {
        var im = panel(36, 11);
        for (int[] s : new int[][] {{2, 11}, {24, 33}}) for (int y = 2; y <= 8; y++) for (int x = s[0]; x <= s[1]; x++) px(im, x, y, BEZEL);
        int[] rows = {0x17496E, 0x2A6E9E, 0x9FDCF2, 0x6A4426, 0x553620};
        for (int y = 3; y <= 7; y++) for (int x = 3; x <= 10; x++) px(im, x, y, rows[y - 3]);
        for (int x : new int[] {4, 5, 8, 9}) px(im, x, 5, AMBER);
        px(im, 6, 6, AMBER); px(im, 7, 6, AMBER);
        for (int y = 1; y <= 9; y++) for (int x = 13; x <= 22; x++) {
            double d = Math.hypot(x + 0.5 - 18, y + 0.5 - 5.5);
            if (d > 4.75) continue;
            px(im, x, y, d > 3.9 ? BEZEL : Math.abs(d - 2.3) < 0.45 ? 0x14472A : 0x0B2416);
        }
        px(im, 17, 5, 0x3AB86A); px(im, 18, 5, 0x7DF0A6); px(im, 19, 4, 0x7DF0A6); px(im, 20, 3, 0x5BC983);
        px(im, 19, 3, 0x1F6B3E); px(im, 20, 4, 0x1F6B3E);
        px(im, 15, 3, 0xC8FFD8); px(im, 16, 7, 0xC8FFD8); px(im, 20, 7, AMBER);
        for (int y = 3; y <= 7; y++) for (int x = 25; x <= 32; x++) px(im, x, y, 0x0C1A2A);
        for (int x : new int[] {25, 26, 27, 28, 30}) px(im, x, 3, TEXT);
        px(im, 32, 3, AMBER);
        for (int x = 25; x <= 32; x++) px(im, x, 5, x <= 30 ? GREEN : 0x1A3A2A);
        for (int x = 25; x <= 32; x++) px(im, x, 7, x <= 27 ? AMBER : 0x3A2E14);
        int[] lamps = {AMBER, RED, GREEN, CYAN, 0xE9ECEF};
        for (int i = 0; i < 5; i++) { px(im, 3 + i * 2, 9, lamps[i]); px(im, 32 - i * 2, 9, lamps[(i + 3) % 5]); }
        return im;
    }

    static BufferedImage sidePanel() {
        var im = panel(3, 18);
        for (int y = 2; y <= 4; y++) for (int x = 0; x < 3; x++) px(im, x, y, BEZEL);
        px(im, 1, 3, TEXT);
        int[][] lamps = {{7, AMBER, GREEN}, {9, CYAN, RED}, {11, GREEN, AMBER}};
        for (int[] l : lamps) { px(im, 0, l[0], l[1]); px(im, 2, l[0], l[2]); }
        for (int y = 13; y <= 16; y++) px(im, 1, y, BEZEL);
        px(im, 1, 14, RED);
        return im;
    }

    static BufferedImage throttlePanel() {
        var im = panel(6, 14);
        for (int y = 2; y <= 8; y++) { px(im, 1, y, BEZEL); px(im, 4, y, BEZEL); }
        px(im, 1, 4, 0xE9ECEF); px(im, 1, 5, 0x9AA3AE); px(im, 4, 6, 0xE9ECEF); px(im, 4, 7, 0x9AA3AE);
        int[] buttons = {RED, AMBER, GREEN, CYAN};
        for (int i = 0; i < 4; i++) px(im, 1 + i, 10, buttons[i]);
        px(im, 2, 12, TEXT); px(im, 3, 12, TEXT);
        return im;
    }

    static BufferedImage deck() {
        var im = image(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px(im, x, y, 0x33373D);
        for (int[] lens : new int[][] {{3, 4, 1}, {11, 4, -1}, {3, 12, -1}, {11, 12, 1}}) {
            int cx = lens[0], cy = lens[1], dir = lens[2];
            for (int i = -1; i <= 1; i++) {
                px(im, cx + i, cy - i * dir, 0x4C5159);
                px(im, cx + i, cy - i * dir + 1, 0x26292E);
            }
        }
        return im;
    }

    static BufferedImage grip() {
        var im = image(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double n = hash(x, y, 31);
            px(im, x, y, n < 0.16 ? 0x7E8691 : n > 0.95 ? 0xC3C9D0 : 0x9EA6B0);
        }
        return im;
    }

    static BufferedImage locker() {
        var im = image(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            px(im, x, y, (x == 0 || y == 0 || x == 15 || y == 15) ? 0x22262C : (y == 1 || x == 1) ? 0x4A525C : 0x3D444D);
        for (int x = 3; x <= 12; x++) { px(im, x, 3, 0x1A1D22); px(im, x, 5, 0x1A1D22); }
        for (int y = 7; y <= 10; y++) { px(im, 12, y, 0xC9902F); }
        px(im, 12, 7, 0xF0C060);
        for (int x = 3; x <= 8; x++) { px(im, x, 12, (x % 2 == 0) ? 0xE8B422 : 0x1E1E1E); px(im, x, 13, (x % 2 == 1) ? 0xE8B422 : 0x1E1E1E); }
        return im;
    }

    static BufferedImage gear() {
        var im = image(16, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = 0x6E757F;
            if (x % 8 == 0) c = 0x545A62;
            else if (x % 8 == 1) c = 0x8C939D;
            if (y % 16 == 0) c = 0x4A4F57;
            px(im, x, y, c);
        }
        px(im, 4, 4, 0xA9AFB8); px(im, 12, 12, 0xA9AFB8);
        return im;
    }

    static BufferedImage registration() {
        var im = image(24, 8);
        for (int y = 0; y < 8; y++) for (int x = 0; x < 24; x++) px(im, x, y, 0x2B3A57);
        String[][] glyphs = {
            {"1..", "1..", "1..", "1..", "111"},
            {"1.1", "1.1", ".1.", ".1.", ".1."},
            {"...", "...", "111", "...", "..."},
            {"111", "1.1", "1.1", "1.1", "111"},
            {"111", "..1", ".1.", ".1.", ".1."},
        };
        int x0 = 2;
        for (String[] glyph : glyphs) {
            for (int gy = 0; gy < 5; gy++) for (int gx = 0; gx < 3; gx++)
                if (glyph[gy].charAt(gx) == '1') { px(im, x0 + gx, 1 + gy, 0xE9ECEF); if (gy == 4 || glyph[gy + 1].charAt(gx) != '1') px(im, x0 + gx, 2 + gy, 0x1E2A42); }
            x0 += 4;
        }
        for (int x = 1; x <= 22; x++) px(im, x, 7, 0xE0AE4A);
        return im;
    }

    static BufferedImage visor() {
        var im = image(8, 8);
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) px(im, x, y, Math.floorMod(x - y, 8) < 2 ? 0x6FA8D8 : 0x1C3A5A);
        return im;
    }

    static void materials() {
        material("hull_midnight", plating(0x30426A, 0x42567F, 0x27365A, 0x1A2338, 0x5C709A, 0x354871, 1), false, false, false);
        material("hull_pearl", plating(0xD4D9DF, 0xEAEDF0, 0xBAC1CA, 0x8F99A6, 0xA4ADB8, 0xC9CFD6, 2), false, false, false);
        material("foil_gold", foil(), false, false, false);
        material("frame_graphite", graphite(), false, false, false);
        material("canopy_glass", glass(), false, false, true);
        material("engine_glow", glow(), true, true, false);
        material("nozzle", nozzle(), true, false, false);
        material("grille", grille(), false, false, false);
        material("nav_red", lamp(0xA82418, 0xFF5A4A, 0xFFB3A6), true, true, false);
        material("nav_green", lamp(0x168A3E, 0x3CF07A, 0xB6FFD0), true, true, false);
        material("beacon_white", lamp(0x8EA2B8, 0xE4F0FF, 0xFFFFFF), true, true, false);
        material("seat_fabric", fabric(), false, false, false);
        material("dash_panel", dashPanel(), true, false, false);
        material("side_panel", sidePanel(), true, false, false);
        material("throttle_panel", throttlePanel(), true, false, false);
        material("deck_plate", deck(), false, false, false);
        material("walkway_grip", grip(), false, false, false);
        material("locker", locker(), true, false, false);
        material("gear_steel", gear(), false, false, false);
        material("registration", registration(), true, false, false);
        material("visor", visor(), true, false, false);
    }

    static final String[] FACES = {"north", "east", "south", "west", "up", "down"};
    static final int NORTH = 0, EAST = 1, SOUTH = 2, WEST = 3, UP = 4, DOWN = 5;

    record Group(String name, String parent, double[] pivot, double travel) {}
    static final Map<String, Group> GROUPS = new LinkedHashMap<>();
    static void group(String name, String parent, double travel, double... pivot) { GROUPS.put(name, new Group(name, parent, pivot, travel)); }
    static double[] pivot(String group) { return GROUPS.containsKey(group) ? GROUPS.get(group).pivot() : new double[] {0, 0, 0}; }
    static double travel(String group) { return GROUPS.containsKey(group) ? GROUPS.get(group).travel() : 0; }

    static final double CANOPY_OPEN = 55;

    static final class Part {
        final String group, name;
        final double x0, y0, z0, x1, y1, z1;
        final String[] faces = new String[6];
        boolean helper;
        Part(String group, String name, double x0, double y0, double z0, double x1, double y1, double z1, String material) {
            this.group = group; this.name = name;
            this.x0 = Math.min(x0, x1); this.x1 = Math.max(x0, x1);
            this.y0 = Math.min(y0, y1); this.y1 = Math.max(y0, y1);
            this.z0 = Math.min(z0, z1); this.z1 = Math.max(z0, z1);
            java.util.Arrays.fill(faces, material);
        }
        Part face(int face, String material) { faces[face] = material; return this; }
        Part sides(String material) { faces[NORTH] = faces[EAST] = faces[SOUTH] = faces[WEST] = material; return this; }
    }
    static final List<Part> PARTS = new ArrayList<>();

    static Part box(String group, String name, double x0, double y0, double z0, double x1, double y1, double z1, String material) {
        var part = new Part(group, name, x0, y0, z0, x1, y1, z1, material);
        PARTS.add(part);
        return part;
    }
    static Part[] pair(String group, String name, double x0, double y0, double z0, double x1, double y1, double z1, String material) {
        var left = box(group, name + " (port)", x0, y0, z0, x1, y1, z1, material);
        var right = box(group, name + " (starboard)", -x1, y0, z0, -x0, y1, z1, material);
        return new Part[] {left, right};
    }
    static Part[] pairFace(Part[] pair, int face, String material) {
        pair[0].face(face, material);
        pair[1].face(face == EAST ? WEST : face == WEST ? EAST : face, material);
        return pair;
    }
    static void pairSides(Part[] pair, String material) { pair[0].sides(material); pair[1].sides(material); }
    static Part skin(Part part, int... keep) {
        for (int f = 0; f < 6; f++) {
            boolean kept = false;
            for (int k : keep) kept |= k == f;
            if (!kept) part.faces[f] = null;
        }
        return part;
    }
    static Part[] skin(Part[] pair, int... keep) {
        skin(pair[0], keep);
        skin(pair[1], java.util.Arrays.stream(keep).map(f -> f == EAST ? WEST : f == WEST ? EAST : f).toArray());
        return pair;
    }

    static void build() {
        String navy = "hull_midnight", pearl = "hull_pearl", gold = "foil_gold", frame = "frame_graphite", glass = "canopy_glass";
        group("Canopy", null, 0, 0, 49, 4);
        group("Nose gear", "Landing gear", 12, 0, 14, -42.5);
        group("Main gear (port)", "Landing gear", 6, -31, 8, 26);
        group("Main gear (starboard)", "Landing gear", 6, 31, 8, 26);

        box("Hull", "Keel", -18, 10, -38, 18, 12, 40, frame);
        box("Hull", "Nose cap", -4, 17, -63, 4, 23, -57, frame).face(NORTH, gold);
        box("Hull", "Nose section 3", -9, 15, -57, 9, 26, -48, navy).face(UP, pearl).face(DOWN, frame);
        box("Hull", "Nose section 2", -15, 14, -48, 15, 31, -38, navy).face(UP, pearl).face(DOWN, frame);
        box("Hull", "Nose bay front", -15, 12, -48, 15, 14, -46, navy).face(SOUTH, frame).face(DOWN, frame);
        box("Hull", "Nose bay rear", -15, 12, -39, 15, 14, -38, navy).face(NORTH, frame).face(DOWN, frame);
        var noseBay = pair("Hull", "Nose bay side", -15, 12, -46, -5, 14, -39, navy);
        pairFace(noseBay, EAST, frame); pairFace(noseBay, DOWN, frame);
        box("Hull", "Nose shoulder", -24, 12, -38, 24, 28, -24, navy).face(DOWN, frame);
        box("Hull", "Nose shoulder pinstripe", -24, 28, -38, 24, 30, -24, gold);
        box("Hull", "Nose shoulder top", -24, 30, -38, 24, 36, -24, pearl);
        var walls = pair("Hull", "Cabin wall", -24, 12, -24, -21, 28, 10, navy);
        pairFace(walls, EAST, frame); pairFace(walls, DOWN, frame);
        pairFace(pair("Hull", "Cabin wall pinstripe", -24, 28, -24, -21, 30, 10, gold), EAST, frame);
        pairFace(pair("Hull", "Cabin wall top", -24, 30, -24, -21, 36, 10, pearl), EAST, frame);
        box("Hull", "Cabin rear roof", -24, 36, 6, 24, 38, 10, pearl);
        box("Hull", "Engine bay", -22, 12, 10, 22, 28, 40, navy).face(DOWN, frame);
        box("Hull", "Engine bay pinstripe", -22, 28, 10, 22, 30, 40, gold);
        box("Hull", "Engine bay top", -22, 30, 10, 22, 34, 40, pearl);
        box("Hull", "Tail section", -16, 12, 40, 16, 30, 48, navy).face(UP, pearl).face(DOWN, frame);
        box("Hull", "Dorsal fairing", -14, 38, 6, 14, 47, 12, pearl);
        box("Hull", "Dorsal fairing foot", -14, 34, 10, 14, 38, 12, pearl);
        box("Hull", "Dorsal spine", -10, 34, 12, 10, 43, 26, pearl);
        box("Hull", "Dorsal spine aft", -7, 34, 26, 7, 38, 38, pearl);
        box("Hull", "Fin root", -2, 34, 38, 2, 38, 40, navy);
        box("Hull", "Fin root aft", -2, 30, 40, 2, 38, 46, navy);
        box("Hull", "Fin", -2, 38, 26, 2, 46, 50, navy).face(EAST, "registration").face(WEST, "registration");
        box("Hull", "Fin upper", -2, 46, 32, 2, 54, 52, navy);
        box("Hull", "Fin top", -2, 54, 38, 2, 60, 52, navy);
        box("Hull", "Boarding rung", -25, 26, -4, -24, 27, 4, "gear_steel");

        pair("Hull", "Canopy sill", -24, 36, -30, -20, 37, 6, frame);
        box("Hull", "Windscreen sill", -20, 36, -30, 20, 37, -29, frame);
        box("Hull", "Canopy rear frame", -20, 36, 4, 20, 49, 6, pearl).face(NORTH, frame);
        box("Hull", "Cabin rear lintel", -21, 34, 4, 21, 36, 6, frame);

        box("Canopy", "Canopy front rail", -20, 37, -30, 20, 38, -29, pearl);
        pair("Canopy", "Canopy side rail", -20, 37, -29, -19, 38, 3, pearl);
        skin(box("Canopy", "Windscreen lower", -20, 38, -30, 20, 41, -29, glass), NORTH, EAST, WEST);
        skin(pair("Canopy", "Side glass lower", -20, 38, -29, -19, 41, 3, glass), WEST);
        skin(box("Canopy", "Lower ledge", -20, 41, -30, 20, 42, -24, glass), NORTH, UP, EAST, WEST);
        skin(pair("Canopy", "Lower side ledge", -20, 41, -24, -17, 42, 3, glass), UP, WEST);
        skin(box("Canopy", "Windscreen middle", -17, 42, -25, 17, 45, -24, glass), NORTH, EAST, WEST);
        skin(pair("Canopy", "Side glass middle", -17, 42, -24, -16, 45, 3, glass), WEST);
        skin(box("Canopy", "Upper ledge", -17, 45, -25, 17, 46, -18, glass), NORTH, UP, EAST, WEST);
        skin(pair("Canopy", "Upper side ledge", -17, 45, -18, -13, 46, 3, glass), UP, WEST);
        skin(box("Canopy", "Windscreen upper", -13, 46, -19, 13, 48, -18, glass), NORTH, EAST, WEST);
        skin(pair("Canopy", "Side glass upper", -13, 46, -18, -12, 48, 3, glass), WEST);
        skin(box("Canopy", "Canopy roof", -13, 48, -19, 13, 49, 3, glass), NORTH, UP, EAST, WEST);
        pair("Canopy", "Rear arch foot", -20, 37, 3, -19, 41, 4, pearl);
        pair("Canopy", "Rear arch lower step", -20, 41, 3, -17, 42, 4, pearl);
        pair("Canopy", "Rear arch side", -17, 42, 3, -16, 45, 4, pearl);
        pair("Canopy", "Rear arch upper step", -17, 45, 3, -13, 46, 4, pearl);
        pair("Canopy", "Rear arch shoulder", -13, 46, 3, -12, 48, 4, pearl);
        box("Canopy", "Rear arch top", -13, 48, 3, 13, 49, 4, pearl);

        box("Cockpit", "Cabin floor", -21, 12, -24, 21, 15, 6, "deck_plate").sides(frame).face(DOWN, frame);
        box("Cockpit", "Rear bulkhead", -21, 12, 6, 21, 36, 10, frame);
        box("Cockpit", "Knee panel", -18, 15, -24, 18, 22, -20, frame);
        box("Cockpit", "Instrument panel", -18, 22, -24, 18, 33, -18, frame).face(SOUTH, "dash_panel");
        box("Cockpit", "Glare shield", -18, 33, -24, 18, 34, -17, frame);
        var sideConsoles = pair("Cockpit", "Side console", -21, 15, -22, -18, 27, -4, frame);
        pairFace(sideConsoles, UP, "side_panel");
        box("Cockpit", "Centre console", -3, 15, -16, 3, 26, -2, frame).face(UP, "throttle_panel");
        for (int side = -1; side <= 1; side += 2) {
            double c = 9 * side;
            String seat = side < 0 ? "Pilot seat" : "Second seat";
            box("Cockpit", seat + " base", c - 6, 15, -12, c + 6, 26, 2, frame);
            box("Cockpit", seat + " cushion", c - 5, 26, -12, c + 5, 28, -1, "seat_fabric");
            box("Cockpit", seat + " back", c - 5, 26, -1, c + 5, 43, 2, "seat_fabric");
            box("Cockpit", seat + " headrest", c - 3, 43, -1, c + 3, 47, 2, "seat_fabric");
            box("Cockpit", seat + " shell", c - 6, 15, 2, c + 6, 44, 3, frame);
            box("Cockpit", seat + " stick", c - 1, 15, -14, c + 1, 29, -12, frame);
        }
        var lockers = pair("Cockpit", "Locker", -18, 15, 4, -4, 34, 6, frame);
        pairFace(lockers, NORTH, "locker");

        for (Part[] wing : new Part[][] {
                pair("Wings", "Wing root", -36, 16, 10, -22, 20, 38, navy),
                pair("Wings", "Wing middle", -46, 17, 2, -36, 21, 38, navy),
                pair("Wings", "Wing outer", -54, 18, 16, -46, 22, 38, navy)}) {
            pairFace(wing, UP, pearl); pairFace(wing, DOWN, frame);
        }
        box("Wings", "Wing root front (starboard)", 24, 16, -12, 36, 20, 10, navy).face(UP, pearl).face(DOWN, frame);
        box("Wings", "Wing root front (port)", -36, 16, -12, -24, 19, 10, navy).face(DOWN, frame);
        box("Wings", "Walkway", -34, 19, -8, -25, 20, 6, "walkway_grip").sides(frame);
        for (double[] rim : new double[][] {{-36, -12, -24, -8}, {-36, 6, -24, 10}, {-36, -8, -34, 6}, {-25, -8, -24, 6}})
            box("Wings", "Walkway rim " + (int) rim[0] + " " + (int) rim[1], rim[0], 19, rim[1], rim[2], 20, rim[3], navy).face(UP, pearl);
        pair("Wings", "Trailing edge root", -36, 16, 38, -22, 19, 40, frame);
        pair("Wings", "Trailing edge middle", -46, 17, 38, -36, 20, 40, frame);
        pair("Wings", "Trailing edge outer", -54, 18, 38, -46, 21, 40, frame);
        pair("Wings", "Wingtip fin lower", -58, 14, 24, -54, 22, 40, navy);
        pairFace(pair("Wings", "Wingtip fin upper", -58, 22, 28, -54, 34, 40, navy), UP, gold);

        pair("Engines", "Engine pylon front", -26, 10, 4, -24, 16, 10, frame);
        pair("Engines", "Engine pylon", -26, 10, 10, -22, 16, 38, frame);
        double[][] bands = {{4, 16}, {16, 20}, {20, 32}, {32, 36}, {36, 48}};
        for (int i = 0; i < bands.length; i++) {
            var segment = pair("Engines", "Nacelle segment " + (i + 1), -36, i == 2 ? 8 : 6, bands[i][0], -26, 16, bands[i][1], i % 2 == 1 ? gold : navy);
            if (i % 2 == 0) pairFace(segment, DOWN, frame);
        }
        pairFace(pairFace(pair("Engines", "Nacelle bay front", -36, 6, 20, -26, 8, 22, navy), SOUTH, frame), DOWN, frame);
        pairFace(pairFace(pair("Engines", "Nacelle bay rear", -36, 6, 30, -26, 8, 32, navy), NORTH, frame), DOWN, frame);
        pairFace(pairFace(pair("Engines", "Nacelle bay outer wall", -36, 6, 22, -34, 8, 30, navy), EAST, frame), DOWN, frame);
        pairFace(pairFace(pair("Engines", "Nacelle bay inner wall", -28, 6, 22, -26, 8, 30, navy), WEST, frame), DOWN, frame);
        pair("Engines", "Nacelle intake", -35, 7, 3, -27, 15, 4, "grille");
        pairFace(pair("Engines", "Nacelle nozzle", -35, 7, 48, -27, 15, 51, frame), SOUTH, "nozzle");
        pair("Engines", "Nacelle glow", -34, 8, 51, -28, 14, 52, "engine_glow");
        box("Engines", "Main thruster", -12, 15, 48, 12, 29, 51, frame).face(SOUTH, "nozzle");
        box("Engines", "Main thruster glow", -8, 18, 51, 8, 26, 52, "engine_glow");
        box("Engines", "Dorsal vent", -5, 43, 14, 5, 44, 24, frame).face(UP, "grille");

        box("Nose gear", "Nose gear strut", -2, 2, -44, 2, 14, -41, "gear_steel");
        box("Nose gear", "Nose gear foot", -5, 0, -46, 5, 2, -39, frame);
        for (int side = -1; side <= 1; side += 2) {
            String g = side < 0 ? "Main gear (port)" : "Main gear (starboard)", suffix = side < 0 ? " (port)" : " (starboard)";
            box(g, "Main gear strut" + suffix, side * 30, 2, 24, side * 32, 8, 28, "gear_steel");
            box(g, "Main gear foot" + suffix, side * 28, 0, 22, side * 34, 2, 30, frame);
        }

        box("Lights and markings", "Sensor lens", -2, 19, -64, 2, 21, -63, "engine_glow");
        box("Lights and markings", "Fin cap", -2, 60, 40, 2, 61, 52, gold);
        box("Lights and markings", "Beacon", -1, 61, 46, 1, 62, 48, "beacon_white");
        box("Lights and markings", "Nav light (port, red)", -59, 26, 30, -58, 30, 34, "nav_red");
        box("Lights and markings", "Nav light (starboard, green)", 58, 26, 30, 59, 30, 34, "nav_green");

        for (Part p : new Part[] {
                box("Scale figure", "Boot L", -5, 0, -2, -1, 2, 2, frame), box("Scale figure", "Boot R", 0, 0, -2, 4, 2, 2, frame),
                box("Scale figure", "Leg L", -5, 2, -2, -1, 12, 2, pearl), box("Scale figure", "Leg R", 0, 2, -2, 4, 12, 2, pearl),
                box("Scale figure", "Belt", -6, 12, -3, 5, 13, 3, frame), box("Scale figure", "Torso", -6, 13, -3, 5, 22, 3, pearl),
                box("Scale figure", "Arm L", -9, 13, -2, -6, 22, 2, pearl), box("Scale figure", "Arm R", 5, 13, -2, 8, 22, 2, pearl),
                box("Scale figure", "Pack", -5, 14, 3, 4, 22, 6, gold), box("Scale figure", "Helmet", -5, 22, -3, 4, 29, 4, pearl),
                box("Scale figure", "Visor", -4, 23, -4, 3, 28, -3, "visor")}) p.helper = true;
    }

    static List<String> overlaps = new ArrayList<>(), flickers = new ArrayList<>(), glassOnSolid = new ArrayList<>(), glassOnGlass = new ArrayList<>(),
            stowedClashes = new ArrayList<>(), canopyClashes = new ArrayList<>();
    static final int[] OPPOSITE = {SOUTH, WEST, NORTH, EAST, DOWN, UP};
    static boolean isGlass(String material) { return material != null && MATERIALS.get(material).glass(); }
    static boolean facesMeet(Part a, int fa, Part b, int fb) {
        if (Math.abs(plane(a, fa) - plane(b, fb)) > 1e-9) return false;
        double[] ra = rect(a, fa), rb = rect(b, fb);
        return Math.min(ra[2], rb[2]) - Math.max(ra[0], rb[0]) > 1e-9 && Math.min(ra[3], rb[3]) - Math.max(ra[1], rb[1]) > 1e-9;
    }
    static boolean solidsOverlap(double[] a, double[] b) {
        return Math.min(a[3], b[3]) - Math.max(a[0], b[0]) > 1e-9 && Math.min(a[4], b[4]) - Math.max(a[1], b[1]) > 1e-9
                && Math.min(a[5], b[5]) - Math.max(a[2], b[2]) > 1e-9;
    }
    static double[] bounds(Part p, double lift) { return new double[] {p.x0, p.y0 + lift, p.z0, p.x1, p.y1 + lift, p.z1}; }

    static void check() {
        List<Part> parts = PARTS.stream().filter(p -> !p.helper).toList();
        for (int i = 0; i < parts.size(); i++) for (int j = i + 1; j < parts.size(); j++) {
            Part a = parts.get(i), b = parts.get(j);
            if (solidsOverlap(bounds(a, 0), bounds(b, 0))) overlaps.add(a.name + " / " + b.name);
            for (int f = 0; f < 6; f++) {
                if (a.faces[f] != null && b.faces[f] != null && facesMeet(a, f, b, f)) flickers.add(a.name + " / " + b.name + " (" + FACES[f] + ")");
                for (Part[] gs : new Part[][] {{a, b}, {b, a}}) {
                    Part g = gs[0], s = gs[1];
                    String sf = s.faces[OPPOSITE[f]];
                    if (isGlass(g.faces[f]) && sf != null && !isGlass(sf) && facesMeet(g, f, s, OPPOSITE[f]))
                        glassOnSolid.add(g.name + " / " + s.name + " (" + FACES[f] + ")");
                }
                if (isGlass(a.faces[f]) && isGlass(b.faces[OPPOSITE[f]]) && facesMeet(a, f, b, OPPOSITE[f]))
                    glassOnGlass.add(a.name + " / " + b.name + " (" + FACES[f] + ")");
            }
        }
        for (Part foot : parts) if (travel(foot.group) > 0 && foot.name.contains("foot"))
            for (Part s : parts) if (travel(s.group) == 0 && solidsOverlap(bounds(foot, travel(foot.group)), bounds(s, 0)))
                stowedClashes.add(foot.name + " / " + s.name);
        for (double angle = 0; angle <= CANOPY_OPEN + 1e-9; angle += 2.5) for (Part c : parts) {
            if (!c.group.equals("Canopy")) continue;
            Pose pose = new Pose(angle, 0, 0);
            for (double fx = 0; fx <= 1; fx += 0.5) for (double fy = 0; fy <= 1; fy += 0.5) for (double fz = 0; fz <= 1; fz += 0.5) {
                double[] v = place(c, new double[] {c.x0 + (c.x1 - c.x0) * fx, c.y0 + (c.y1 - c.y0) * fy, c.z0 + (c.z1 - c.z0) * fz}, pose);
                for (Part s : parts) if (!s.group.equals("Canopy") && v[0] > s.x0 + 1e-6 && v[0] < s.x1 - 1e-6 && v[1] > s.y0 + 1e-6
                        && v[1] < s.y1 - 1e-6 && v[2] > s.z0 + 1e-6 && v[2] < s.z1 - 1e-6) {
                    String clash = c.name + " / " + s.name;
                    if (canopyClashes.stream().noneMatch(k -> k.startsWith(clash + " ("))) canopyClashes.add(clash + String.format(Locale.ROOT, " (from %.1f deg)", angle));
                }
            }
        }
    }
    static double plane(Part p, int f) {
        return switch (f) { case NORTH -> p.z0; case SOUTH -> p.z1; case EAST -> p.x1; case WEST -> p.x0; case UP -> p.y1; default -> p.y0; };
    }
    static double[] rect(Part p, int f) {
        return switch (f) {
            case NORTH, SOUTH -> new double[] {p.x0, p.y0, p.x1, p.y1};
            case EAST, WEST -> new double[] {p.z0, p.y0, p.z1, p.y1};
            default -> new double[] {p.x0, p.z0, p.x1, p.z1};
        };
    }

    static double[] uv(Part p, int f, Material m) {
        int tw = m.image().getWidth(), th = m.image().getHeight();
        if (m.fit()) return new double[] {0, 0, tw, th};
        double w, h, u, v;
        switch (f) {
            case NORTH -> { w = p.x1 - p.x0; h = p.y1 - p.y0; u = -p.x1; v = -p.y1; }
            case SOUTH -> { w = p.x1 - p.x0; h = p.y1 - p.y0; u = p.x0; v = -p.y1; }
            case EAST -> { w = p.z1 - p.z0; h = p.y1 - p.y0; u = -p.z1; v = -p.y1; }
            case WEST -> { w = p.z1 - p.z0; h = p.y1 - p.y0; u = p.z0; v = -p.y1; }
            case UP -> { w = p.x1 - p.x0; h = p.z1 - p.z0; u = p.x0; v = p.z0; }
            default -> { w = p.x1 - p.x0; h = p.z1 - p.z0; u = p.x0; v = -p.z1; }
        }
        double u0 = Math.floorMod((long) Math.floor(u), tw), v0 = Math.floorMod((long) Math.floor(v), th);
        return new double[] {u0, v0, u0 + w, v0 + h};
    }

    static double[][] corners(Part p, int f) {
        double a = p.x0, b = p.x1, c = p.y0, d = p.y1, e = p.z0, g = p.z1;
        return switch (f) {
            case NORTH -> new double[][] {{b, d, e}, {a, d, e}, {a, c, e}, {b, c, e}};
            case SOUTH -> new double[][] {{a, d, g}, {b, d, g}, {b, c, g}, {a, c, g}};
            case EAST -> new double[][] {{b, d, g}, {b, d, e}, {b, c, e}, {b, c, g}};
            case WEST -> new double[][] {{a, d, e}, {a, d, g}, {a, c, g}, {a, c, e}};
            case UP -> new double[][] {{a, d, e}, {b, d, e}, {b, d, g}, {a, d, g}};
            default -> new double[][] {{a, c, g}, {b, c, g}, {b, c, e}, {a, c, e}};
        };
    }
    static final double[][] NORMALS = {{0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};

    static String num(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9) return Long.toString(Math.round(v));
        return String.format(Locale.ROOT, "%.4f", v).replaceAll("0+$", "");
    }
    static String uuid(String seed) { return UUID.nameUUIDFromBytes(("lyra-scout/" + seed).getBytes(StandardCharsets.UTF_8)).toString(); }
    static String json(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
    static String png64(BufferedImage im) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(im, "png", out);
        return Base64.getEncoder().encodeToString(out.toByteArray());
    }

    static String bbmodel() throws IOException {
        List<String> names = new ArrayList<>(MATERIALS.keySet());
        names.remove("visor");
        var sb = new StringBuilder();
        sb.append("{\"meta\":{\"format_version\":\"4.10\",\"model_format\":\"free\",\"box_uv\":false},");
        sb.append("\"name\":\"lyra-scout\",\"model_identifier\":\"lyra_scout\",\"visible_box\":[8,5,2],");
        sb.append("\"credit\":\"Lyra long-range scout, an original design for Beyond the Cosmos (2026-10-29)\",");
        sb.append("\"animation_variable_placeholders\":\"\",\"resolution\":{\"width\":32,\"height\":32},\"elements\":[");
        List<Part> parts = new ArrayList<>(PARTS.stream().filter(p -> !p.helper && !p.group.equals("Canopy")).toList());
        parts.addAll(PARTS.stream().filter(p -> !p.helper && p.group.equals("Canopy")).toList());
        for (int i = 0; i < parts.size(); i++) {
            Part p = parts.get(i);
            if (i > 0) sb.append(',');
            sb.append("{\"name\":").append(json(p.name)).append(",\"uuid\":\"").append(uuid("part/" + p.name)).append("\",\"type\":\"cube\"");
            sb.append(",\"from\":[").append(num(p.x0)).append(',').append(num(p.y0)).append(',').append(num(p.z0)).append(']');
            sb.append(",\"to\":[").append(num(p.x1)).append(',').append(num(p.y1)).append(',').append(num(p.z1)).append(']');
            sb.append(",\"origin\":[0,0,0],\"rotation\":[0,0,0],\"autouv\":0,\"box_uv\":false,\"color\":").append(groupIndex(p.group) % 8).append(",\"faces\":{");
            for (int f = 0; f < 6; f++) {
                Material m = p.faces[f] == null ? null : MATERIALS.get(p.faces[f]);
                double[] r = m == null ? new double[] {0, 0, 0, 0} : uv(p, f, m);
                if (f > 0) sb.append(',');
                sb.append(json(FACES[f])).append(":{\"uv\":[").append(num(r[0])).append(',').append(num(r[1])).append(',').append(num(r[2])).append(',').append(num(r[3]))
                        .append("],\"texture\":").append(m == null ? "null" : Integer.toString(names.indexOf(p.faces[f]))).append(",\"rotation\":0}");
            }
            sb.append("}}");
        }
        sb.append("],\"outliner\":[");
        List<String> groups = groups();
        for (int g = 0; g < groups.size(); g++) {
            if (g > 0) sb.append(',');
            outliner(sb, groups.get(g), parts);
        }
        sb.append("],\"textures\":[");
        for (int t = 0; t < names.size(); t++) {
            Material m = MATERIALS.get(names.get(t));
            int w = m.image().getWidth(), h = m.image().getHeight();
            if (t > 0) sb.append(',');
            sb.append("{\"path\":\"textures/").append(m.name()).append(".png\",\"name\":\"").append(m.name()).append(".png\",\"id\":\"").append(t)
                    .append("\",\"uuid\":\"").append(uuid("texture/" + m.name())).append("\",\"width\":").append(w).append(",\"height\":").append(h)
                    .append(",\"uv_width\":").append(w).append(",\"uv_height\":").append(h).append(",\"render_mode\":\"default\",\"render_sides\":\"")
                    .append(m.glass() ? "double" : "front").append("\",\"wrap_mode\":\"repeat\",\"saved\":true,\"source\":\"data:image/png;base64,")
                    .append(png64(m.image())).append("\"}");
        }
        sb.append("],\"animations\":[");
        double[] shut = {0, 0, 0}, opened = {-CANOPY_OPEN, 0, 0}, down = {0, 0, 0};
        String nose = "Nose gear", port = "Main gear (port)", starboard = "Main gear (starboard)";
        double[] noseUp = {0, travel(nose), 0}, mainUp = {0, travel(port), 0};
        sb.append(animation("canopy_open", 1.5, new Track("Canopy", "rotation", shut, opened, 0, 1.5))).append(',');
        sb.append(animation("canopy_close", 1.5, new Track("Canopy", "rotation", opened, shut, 0, 1.5))).append(',');
        sb.append(animation("gear_retract", 2.0, new Track(nose, "position", down, noseUp, 0, 1.5),
                new Track(port, "position", down, mainUp, 0.5, 2.0), new Track(starboard, "position", down, mainUp, 0.5, 2.0))).append(',');
        sb.append(animation("gear_extend", 2.0, new Track(port, "position", mainUp, down, 0, 1.5),
                new Track(starboard, "position", mainUp, down, 0, 1.5), new Track(nose, "position", noseUp, down, 0.5, 2.0)));
        sb.append("]}");
        return sb.toString();
    }

    static void outliner(StringBuilder sb, String group, List<Part> parts) {
        double[] o = pivot(group);
        sb.append("{\"name\":").append(json(group)).append(",\"uuid\":\"").append(uuid("group/" + group)).append("\",\"origin\":[")
                .append(num(o[0])).append(',').append(num(o[1])).append(',').append(num(o[2]))
                .append("],\"rotation\":[0,0,0],\"color\":").append(groupIndex(group) % 8)
                .append(",\"export\":true,\"isOpen\":false,\"locked\":false,\"visibility\":true,\"autouv\":0,\"children\":[");
        boolean first = true;
        for (Part p : parts) if (p.group.equals(group)) { sb.append(first ? "" : ",").append('"').append(uuid("part/" + p.name)).append('"'); first = false; }
        for (Group sub : GROUPS.values()) if (group.equals(sub.parent())) { sb.append(first ? "" : ","); outliner(sb, sub.name(), parts); first = false; }
        sb.append("]}");
    }

    record Track(String group, String channel, double[] from, double[] to, double start, double end) {}

    static String animation(String name, double length, Track... tracks) {
        var sb = new StringBuilder();
        sb.append("{\"uuid\":\"").append(uuid("animation/" + name)).append("\",\"name\":").append(json(name))
                .append(",\"loop\":\"hold\",\"override\":false,\"length\":").append(num(length))
                .append(",\"snapping\":24,\"selected\":false,\"anim_time_update\":\"\",\"blend_weight\":\"\",\"start_delay\":\"\",\"loop_delay\":\"\",\"animators\":{");
        List<String> groups = new ArrayList<>();
        for (Track t : tracks) if (!groups.contains(t.group())) groups.add(t.group());
        for (int g = 0; g < groups.size(); g++) {
            String group = groups.get(g);
            if (g > 0) sb.append(',');
            sb.append('"').append(uuid("group/" + group)).append("\":{\"name\":").append(json(group)).append(",\"type\":\"bone\",\"keyframes\":[");
            boolean first = true;
            for (Track t : tracks) {
                if (!t.group().equals(group)) continue;
                double handle = 0.4 * (t.end() - t.start());
                for (int k = 0; k < 2; k++) {
                    double[] v = k == 0 ? t.from() : t.to();
                    sb.append(first ? "" : ",");
                    first = false;
                    sb.append("{\"channel\":\"").append(t.channel()).append("\",\"data_points\":[{\"x\":").append(num(v[0])).append(",\"y\":").append(num(v[1]))
                            .append(",\"z\":").append(num(v[2])).append("}],\"uuid\":\"").append(uuid("keyframe/" + name + "/" + group + "/" + t.channel() + "/" + k))
                            .append("\",\"time\":").append(num(k == 0 ? t.start() : t.end())).append(",\"color\":-1,\"interpolation\":\"bezier\",\"bezier_linked\":true")
                            .append(",\"bezier_left_time\":[").append(num(-handle)).append(',').append(num(-handle)).append(',').append(num(-handle))
                            .append("],\"bezier_left_value\":[0,0,0],\"bezier_right_time\":[").append(num(handle)).append(',').append(num(handle)).append(',').append(num(handle))
                            .append("],\"bezier_right_value\":[0,0,0]}");
                }
            }
            sb.append("]}");
        }
        sb.append("}}");
        return sb.toString();
    }

    static List<String> groups() {
        List<String> groups = new ArrayList<>();
        for (Part p : PARTS) if (!p.helper && !groups.contains(topGroup(p.group))) groups.add(topGroup(p.group));
        if (groups.remove("Canopy")) groups.add("Canopy");
        return groups;
    }
    static String topGroup(String group) {
        while (GROUPS.containsKey(group) && GROUPS.get(group).parent() != null) group = GROUPS.get(group).parent();
        return group;
    }
    static int groupIndex(String group) { return Math.max(0, groups().indexOf(topGroup(group))); }

    record Pose(double canopy, double gearUp, double lift) {}
    static final Pose PARKED = new Pose(0, 0, 0);

    static double[] turnX(double[] v, double degrees) {
        double a = Math.toRadians(degrees), c = Math.cos(a), s = Math.sin(a);
        return new double[] {v[0], v[1] * c - v[2] * s, v[1] * s + v[2] * c};
    }
    static double[] place(Part p, double[] v, Pose pose) {
        if (p.helper) return v.clone();
        double[] out = v.clone();
        if (p.group.equals("Canopy") && pose.canopy() != 0) out = add(turnX(sub(v, pivot("Canopy")), pose.canopy()), pivot("Canopy"));
        out[1] += pose.gearUp() * travel(p.group) + pose.lift();
        return out;
    }
    static double[] normal(Part p, int face, Pose pose) {
        return !p.helper && p.group.equals("Canopy") ? turnX(NORMALS[face], pose.canopy()) : NORMALS[face];
    }

    record View(String file, String label, double[] eye, double[] target, double fov, double[] figure, boolean cutaway, Pose pose) {}

    static final int W = 1600, H = 1100, SS = 2;

    static double[] sub(double[] a, double[] b) { return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    static double[] cross(double[] a, double[] b) { return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    static double[] norm(double[] a) { double l = Math.sqrt(dot(a, a)); return new double[] {a[0] / l, a[1] / l, a[2] / l}; }
    static double[] scale(double[] a, double s) { return new double[] {a[0] * s, a[1] * s, a[2] * s}; }
    static double[] add(double[] a, double[] b) { return new double[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]}; }

    static BufferedImage render(View view) {
        int w = W * SS, h = H * SS;
        double[] f = norm(sub(view.target(), view.eye())), r = norm(cross(f, new double[] {0, 1, 0})), u = cross(r, f);
        double focal = (h / 2.0) / Math.tan(Math.toRadians(view.fov() / 2));
        double[] light = norm(add(add(scale(r, -0.55), new double[] {0, 0.85, 0}), scale(f, -0.45)));
        double[] fill = norm(add(scale(r, 0.6), new double[] {0, 0.2, 0}));
        float[] cr = new float[w * h], cg = new float[w * h], cb = new float[w * h], er = new float[w * h], eg = new float[w * h], eb = new float[w * h];
        double[] depth = new double[w * h];

        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            double[] d = norm(add(f, add(scale(r, (x + 0.5 - w / 2.0) / focal), scale(u, -(y + 0.5 - h / 2.0) / focal))));
            double t = d[1] < -1e-4 ? -view.eye()[1] / d[1] : -1;
            double[] col;
            if (t > 0 && t < 4000) {
                double hx = view.eye()[0] + d[0] * t, hz = view.eye()[2] + d[2] * t;
                double fade = Math.exp(-t / 900);
                double gx = Math.abs(hx / 16 - Math.rint(hx / 16)) * 16, gz = Math.abs(hz / 16 - Math.rint(hz / 16)) * 16;
                double widthPx = 0.9 * t / focal * 1.6;
                double line = Math.max(1 - gx / widthPx, 1 - gz / widthPx);
                line = Math.clamp(line, 0, 1) * fade;
                col = mix(new double[] {0.075, 0.098, 0.145}, new double[] {0.16, 0.22, 0.31}, line);
                double lift = view.pose().lift(), shadow = 0.6 * (1 - lift / 120) * (1 - smooth(0, 26 + lift * 0.6, footprint(hx, hz)));
                col = scale(col, 1 - shadow);
                col = mix(new double[] {0.07, 0.09, 0.13}, col, fade * 0.9 + 0.1);
            } else {
                double k = Math.clamp(0.5 - d[1], 0, 1);
                col = mix(new double[] {0.04, 0.055, 0.09}, new double[] {0.10, 0.13, 0.19}, k);
                if (hash(x / SS, y / SS, 51) < 0.0015) col = new double[] {0.55, 0.62, 0.75};
            }
            cr[i] = (float) col[0]; cg[i] = (float) col[1]; cb[i] = (float) col[2];
        }

        List<double[]> glassTris = new ArrayList<>();
        List<Material> glassMats = new ArrayList<>();
        List<Double> glassShade = new ArrayList<>();
        for (Part p : PARTS) {
            if (p.helper && view.figure() == null) continue;
            if (view.cutaway() && (p.group.equals("Canopy") || p.name.equals("Canopy rear frame"))) continue;
            for (int fc = 0; fc < 6; fc++) {
                if (p.faces[fc] == null) continue;
                Material m = MATERIALS.get(p.faces[fc]);
                double[][] cs = corners(p, fc);
                for (int k = 0; k < 4; k++) cs[k] = place(p, cs[k], view.pose());
                if (p.helper) for (double[] c : cs) { c[0] += view.figure()[0]; c[2] += view.figure()[1]; }
                double[] n = normal(p, fc, view.pose());
                double[] centre = scale(add(cs[0], cs[2]), 0.5);
                boolean facing = dot(n, sub(centre, view.eye())) < 0;
                if (!m.glass() && !facing) continue;
                double shade = m.emissive() ? 1 : 0.40 + 0.55 * Math.max(0, dot(n, light)) + 0.16 * Math.max(0, dot(n, fill));
                double[] uvr = uv(p, fc, m);
                double[][] uvs = {{uvr[0], uvr[1]}, {uvr[2], uvr[1]}, {uvr[2], uvr[3]}, {uvr[0], uvr[3]}};
                List<double[]> poly = new ArrayList<>();
                for (int k = 0; k < 4; k++) {
                    double[] dd = sub(cs[k], view.eye());
                    poly.add(new double[] {dot(dd, r), dot(dd, u), dot(dd, f), uvs[k][0], uvs[k][1]});
                }
                poly = clipNear(poly, 2);
                if (poly.size() < 3) continue;
                List<double[]> scr = new ArrayList<>();
                for (double[] q : poly) scr.add(new double[] {w / 2.0 + q[0] * focal / q[2], h / 2.0 - q[1] * focal / q[2], q[2], q[3], q[4]});
                for (int k = 1; k + 1 < scr.size(); k++) {
                    double[] t = new double[15];
                    System.arraycopy(scr.get(0), 0, t, 0, 5);
                    System.arraycopy(scr.get(k), 0, t, 5, 5);
                    System.arraycopy(scr.get(k + 1), 0, t, 10, 5);
                    if (m.glass()) { glassTris.add(t); glassMats.add(m); glassShade.add(shade); }
                    else raster(t, m, shade, w, h, depth, cr, cg, cb, er, eg, eb, false);
                }
            }
        }
        Integer[] order = new Integer[glassTris.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Double.compare(avgZ(glassTris.get(b)), avgZ(glassTris.get(a))));
        for (int i : order) raster(glassTris.get(i), glassMats.get(i), glassShade.get(i), w, h, depth, cr, cg, cb, er, eg, eb, true);

        for (float[] ch : new float[][] {er, eg, eb}) for (int pass = 0; pass < 3; pass++) blur(ch, w, h, 9 * SS);
        for (int i = 0; i < w * h; i++) { cr[i] += 1.1f * er[i]; cg[i] += 1.1f * eg[i]; cb[i] += 1.1f * eb[i]; }

        var out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            double sr = 0, sg = 0, sbl = 0;
            for (int dy = 0; dy < SS; dy++) for (int dx = 0; dx < SS; dx++) {
                int i = (y * SS + dy) * w + (x * SS + dx);
                sr += cr[i]; sg += cg[i]; sbl += cb[i];
            }
            int n = SS * SS;
            out.setRGB(x, y, (to8(sr / n) << 16) | (to8(sg / n) << 8) | to8(sbl / n));
        }
        return out;
    }
    static List<double[]> clipNear(List<double[]> poly, double near) {
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < poly.size(); i++) {
            double[] a = poly.get(i), b = poly.get((i + 1) % poly.size());
            boolean ina = a[2] >= near, inb = b[2] >= near;
            if (ina) out.add(a);
            if (ina != inb) {
                double t = (near - a[2]) / (b[2] - a[2]);
                double[] c = new double[5];
                for (int k = 0; k < 5; k++) c[k] = a[k] + (b[k] - a[k]) * t;
                out.add(c);
            }
        }
        return out;
    }
    static double avgZ(double[] t) { return (t[2] + t[7] + t[12]) / 3; }
    static int to8(double v) { return (int) Math.round(Math.clamp(v, 0, 1) * 255); }
    static double[] mix(double[] a, double[] b, double t) { return new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t}; }
    static double smooth(double e0, double e1, double x) { double t = Math.clamp((x - e0) / (e1 - e0), 0, 1); return t * t * (3 - 2 * t); }
    static double footprint(double x, double z) {
        return Math.min(rectDistance(x, z, -22, -62, 22, 52), rectDistance(x, z, -56, -10, 56, 40));
    }
    static double rectDistance(double x, double z, double x0, double z0, double x1, double z1) {
        double dx = Math.max(Math.max(x0 - x, 0), x - x1), dz = Math.max(Math.max(z0 - z, 0), z - z1);
        return Math.hypot(dx, dz);
    }

    static void raster(double[] t, Material m, double shade, int w, int h, double[] depth, float[] cr, float[] cg, float[] cb,
                       float[] er, float[] eg, float[] eb, boolean glass) {
        double x0 = t[0], y0 = t[1], x1 = t[5], y1 = t[6], x2 = t[10], y2 = t[11];
        double area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (Math.abs(area) < 1e-9) return;
        double iz0 = 1 / t[2], iz1 = 1 / t[7], iz2 = 1 / t[12];
        int minX = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2)))), maxX = Math.min(w - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2)))), maxY = Math.min(h - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));
        BufferedImage tex = m.image();
        int tw = tex.getWidth(), th = tex.getHeight();
        for (int py = minY; py <= maxY; py++) for (int pxl = minX; pxl <= maxX; pxl++) {
            double sx = pxl + 0.5, sy = py + 0.5;
            double b0 = ((x1 - sx) * (y2 - sy) - (x2 - sx) * (y1 - sy)) / area;
            double b1 = ((x2 - sx) * (y0 - sy) - (x0 - sx) * (y2 - sy)) / area;
            double b2 = 1 - b0 - b1;
            if (b0 < -1e-9 || b1 < -1e-9 || b2 < -1e-9) continue;
            double iz = b0 * iz0 + b1 * iz1 + b2 * iz2;
            int i = py * w + pxl;
            if (iz <= depth[i] * (1 + 1e-7)) continue;
            double tu = (b0 * t[3] * iz0 + b1 * t[8] * iz1 + b2 * t[13] * iz2) / iz;
            double tv = (b0 * t[4] * iz0 + b1 * t[9] * iz1 + b2 * t[14] * iz2) / iz;
            int ix = m.fit() ? Math.clamp((int) Math.floor(tu), 0, tw - 1) : Math.floorMod((int) Math.floor(tu), tw);
            int iy = m.fit() ? Math.clamp((int) Math.floor(tv), 0, th - 1) : Math.floorMod((int) Math.floor(tv), th);
            int argb = tex.getRGB(ix, iy);
            double a = ((argb >>> 24) & 0xFF) / 255.0;
            double rr = ((argb >> 16) & 0xFF) / 255.0, gg = ((argb >> 8) & 0xFF) / 255.0, bb = (argb & 0xFF) / 255.0;
            rr = Math.pow(rr, 1.0) * shade; gg = gg * shade; bb = bb * shade;
            if (glass) {
                cr[i] = (float) (cr[i] * (1 - a) + rr * a + 0.03 * a);
                cg[i] = (float) (cg[i] * (1 - a) + gg * a + 0.04 * a);
                cb[i] = (float) (cb[i] * (1 - a) + bb * a + 0.05 * a);
                continue;
            }
            if (a < 0.5) continue;
            depth[i] = iz;
            cr[i] = (float) rr; cg[i] = (float) gg; cb[i] = (float) bb;
            if (m.emissive()) { er[i] = (float) (rr * 0.55); eg[i] = (float) (gg * 0.55); eb[i] = (float) (bb * 0.55); }
            else { er[i] = 0; eg[i] = 0; eb[i] = 0; }
        }
    }

    static void blur(float[] ch, int w, int h, int radius) {
        float[] tmp = new float[ch.length];
        for (int y = 0; y < h; y++) {
            double sum = 0;
            for (int x = -radius; x <= radius; x++) sum += ch[y * w + Math.clamp(x, 0, w - 1)];
            for (int x = 0; x < w; x++) {
                tmp[y * w + x] = (float) (sum / (2 * radius + 1));
                sum += ch[y * w + Math.min(w - 1, x + radius + 1)] - ch[y * w + Math.max(0, x - radius)];
            }
        }
        for (int x = 0; x < w; x++) {
            double sum = 0;
            for (int y = -radius; y <= radius; y++) sum += tmp[Math.clamp(y, 0, h - 1) * w + x];
            for (int y = 0; y < h; y++) {
                ch[y * w + x] = (float) (sum / (2 * radius + 1));
                sum += tmp[Math.min(h - 1, y + radius + 1) * w + x] - tmp[Math.max(0, y - radius) * w + x];
            }
        }
    }

    static void caption(BufferedImage im, View view, double[] size) {
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xEEF2F6));
        g.setFont(new Font("Segoe UI", Font.BOLD, 54));
        g.drawString("LYRA", 64, 104);
        g.setFont(new Font("Segoe UI", Font.PLAIN, 19));
        g.setColor(new Color(0x86D6EA));
        g.drawString("LONG-RANGE SCOUT   /   BEYOND THE COSMOS   /   DESIGN STUDY", 66, 138);
        g.setColor(new Color(0xE0AE4A));
        g.drawString(view.label(), W - 64 - g.getFontMetrics().stringWidth(view.label()), 104);
        g.setStroke(new BasicStroke(1.5f));
        g.setColor(new Color(0x2A3550));
        g.drawLine(64, 160, W - 64, 160);
        g.setColor(new Color(0xE0AE4A));
        g.drawLine(64, 160, 210, 160);
        g.setColor(new Color(0x2A3550));
        g.drawLine(64, H - 112, W - 64, H - 112);
        g.setColor(new Color(0xEEF2F6));
        g.setFont(new Font("Segoe UI", Font.BOLD, 22));
        g.drawString(String.format(Locale.ROOT, "%.1f BLOCKS LONG   /   %.1f WIDE   /   %.1f TALL", size[2], size[0], size[1]), 64, H - 70);
        g.setFont(new Font("Segoe UI", Font.PLAIN, 17));
        g.setColor(new Color(0x9AA6B8));
        g.drawString("Blockbench cuboid model  ·  original pixel-art materials  ·  not in the game yet", 64, H - 40);
        if (view.figure() != null) {
            String s = "Scale figure: 1.8 blocks tall";
            g.drawString(s, W - 64 - g.getFontMetrics().stringWidth(s), H - 40);
        }
        g.dispose();
    }

    static BufferedImage textureSheet() {
        List<Material> list = MATERIALS.values().stream().filter(m -> !m.name().equals("visor")).toList();
        int cell = 200, cols = 6, rows = (list.size() + cols - 1) / cols;
        var im = new BufferedImage(cols * cell + 40, rows * (cell + 30) + 60, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        g.setColor(new Color(0x111722));
        g.fillRect(0, 0, im.getWidth(), im.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xEEF2F6));
        g.setFont(new Font("Segoe UI", Font.BOLD, 22));
        g.drawString("LYRA  -  pixel-art materials (actual texels, enlarged)", 20, 38);
        g.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        for (int k = 0; k < list.size(); k++) {
            Material m = list.get(k);
            int cx = 20 + (k % cols) * cell, cy = 60 + (k / cols) * (cell + 30);
            BufferedImage t = m.image();
            int s = Math.max(1, Math.min((cell - 30) / t.getWidth(), (cell - 30) / t.getHeight()));
            for (int y = 0; y < t.getHeight(); y++) for (int x = 0; x < t.getWidth(); x++) {
                int argb = t.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                int bg = ((x + y) % 2 == 0) ? 0x2A3040 : 0x222838;
                int rr = (((argb >> 16) & 0xFF) * a + ((bg >> 16) & 0xFF) * (255 - a)) / 255;
                int gg = (((argb >> 8) & 0xFF) * a + ((bg >> 8) & 0xFF) * (255 - a)) / 255;
                int bb = ((argb & 0xFF) * a + (bg & 0xFF) * (255 - a)) / 255;
                g.setColor(new Color(rr, gg, bb));
                g.fillRect(cx + x * s, cy + y * s, s, s);
            }
            g.setColor(new Color(0xB8C2D2));
            g.drawString(m.name() + "  " + t.getWidth() + "x" + t.getHeight(), cx, cy + t.getHeight() * s + 18);
        }
        g.dispose();
        return im;
    }

    static final double GAME_Z_SHIFT = 6;

    static void bake(Path assets) throws IOException {
        Path textures = assets.resolve("textures/entity/lyra");
        Files.createDirectories(textures);
        for (Material m : MATERIALS.values()) if (!m.name().equals("visor")) ImageIO.write(m.image(), "png", textures.resolve(m.name() + ".png").toFile());
        List<Part> parts = PARTS.stream().filter(p -> !p.helper).toList();
        var sb = new StringBuilder("{\"format\":2,\"units\":\"blocks\",\"source\":\"art/spacecraft/lyra-scout (LyraStudio)\",");
        double[] min = {1e9, 1e9, 1e9}, max = {-1e9, -1e9, -1e9};
        for (Part p : parts) {
            double[][] box = {{p.x0, p.y0, p.z0 + GAME_Z_SHIFT}, {p.x1, p.y1, p.z1 + GAME_Z_SHIFT}};
            for (int i = 0; i < 3; i++) { min[i] = Math.min(min[i], box[0][i] / 16); max[i] = Math.max(max[i], box[1][i] / 16); }
        }
        sb.append("\"bounds\":{\"minimum\":").append(vec(min)).append(",\"maximum\":").append(vec(max)).append("},\"groups\":[");
        boolean first = true;
        for (String g : new String[] {"Canopy", "Nose gear", "Main gear (port)", "Main gear (starboard)"}) {
            double[] pivot = pivot(g);
            sb.append(first ? "" : ",").append("{\"name\":").append(json(g)).append(",\"pivot\":")
                    .append(vec(new double[] {pivot[0] / 16, pivot[1] / 16, (pivot[2] + GAME_Z_SHIFT) / 16}));
            if (g.equals("Canopy")) sb.append(",\"open_degrees\":").append(num(CANOPY_OPEN));
            else sb.append(",\"travel\":").append(num(travel(g) / 16));
            sb.append('}');
            first = false;
        }
        sb.append("],\"parts\":[");
        for (int i = 0; i < parts.size(); i++) {
            Part p = parts.get(i);
            sb.append(i > 0 ? "," : "").append("{\"name\":").append(json(p.name)).append(",\"group\":").append(json(p.group))
                    .append(",\"minimum\":").append(vec(new double[] {p.x0 / 16, p.y0 / 16, (p.z0 + GAME_Z_SHIFT) / 16}))
                    .append(",\"maximum\":").append(vec(new double[] {p.x1 / 16, p.y1 / 16, (p.z1 + GAME_Z_SHIFT) / 16})).append('}');
        }
        Map<String, List<String>> batches = new LinkedHashMap<>();
        List<Part> ordered = new ArrayList<>(parts.stream().filter(p -> !p.group.equals("Canopy")).toList());
        ordered.addAll(parts.stream().filter(p -> p.group.equals("Canopy")).toList());
        for (Part p : ordered) for (int f = 0; f < 6; f++) {
            if (p.faces[f] == null) continue;
            Material m = MATERIALS.get(p.faces[f]);
            String key = p.group + "\u0000" + m.name();
            batches.computeIfAbsent(key, k -> new ArrayList<>()).addAll(quads(p, f, m));
        }
        List<String> keys = new ArrayList<>(batches.keySet());
        keys.sort((a, b) -> Boolean.compare(MATERIALS.get(a.split("\u0000")[1]).glass(), MATERIALS.get(b.split("\u0000")[1]).glass()));
        sb.append("],\"batches\":[");
        for (int i = 0; i < keys.size(); i++) {
            String[] key = keys.get(i).split("\u0000");
            Material m = MATERIALS.get(key[1]);
            sb.append(i > 0 ? "," : "").append("{\"group\":").append(json(key[0])).append(",\"material\":").append(json(m.name()))
                    .append(",\"translucent\":").append(m.glass()).append(",\"emissive\":").append(m.emissive()).append(",\"quads\":[")
                    .append(String.join(",", batches.get(keys.get(i)))).append("]}");
        }
        sb.append("]}\n");
        Path model = assets.resolve("models/entity/lyra_scout.json");
        Files.createDirectories(model.getParent());
        Files.writeString(model, sb.toString(), StandardCharsets.UTF_8);
        Path icon = assets.resolve("textures/item/pathfinder_shuttle.png");
        Files.createDirectories(icon.getParent());
        ImageIO.write(icon(), "png", icon.toFile());
        System.out.println("baked " + parts.size() + " parts, " + keys.size() + " batches, "
                + batches.values().stream().mapToInt(List::size).sum() + " quads into " + assets);
    }
    static String vec(double[] v) { return "[" + num6(v[0]) + "," + num6(v[1]) + "," + num6(v[2]) + "]"; }
    static String num6(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9) return Long.toString(Math.round(v));
        return String.format(Locale.ROOT, "%.6f", v).replaceAll("0+$", "");
    }

    static List<String> quads(Part p, int f, Material m) {
        int tw = m.image().getWidth(), th = m.image().getHeight();
        double[] r = uv(p, f, m);
        double[][] c = corners(p, f);
        for (double[] v : c) v[2] += GAME_Z_SHIFT;
        List<Double> us = cuts(r[0], r[2], tw), vs = cuts(r[1], r[3], th);
        List<String> out = new ArrayList<>();
        double[] n = NORMALS[f];
        for (int i = 0; i + 1 < us.size(); i++) for (int j = 0; j + 1 < vs.size(); j++) {
            double a = us.get(i), b = us.get(i + 1), top = vs.get(j), bottom = vs.get(j + 1);
            double tileU = Math.floor(((a + b) / 2) / tw), tileV = Math.floor(((top + bottom) / 2) / th);
            var q = new StringBuilder("{\"normal\":[").append(num6(n[0])).append(',').append(num6(n[1])).append(',').append(num6(n[2])).append("],\"vertices\":[");
            double[][] corners = {{a, bottom}, {b, bottom}, {b, top}, {a, top}};
            for (int k = 0; k < 4; k++) {
                double s = (corners[k][0] - r[0]) / (r[2] - r[0]), t = (corners[k][1] - r[1]) / (r[3] - r[1]);
                double[] pos = new double[3];
                for (int d = 0; d < 3; d++) {
                    double topEdge = c[0][d] + (c[1][d] - c[0][d]) * s, bottomEdge = c[3][d] + (c[2][d] - c[3][d]) * s;
                    pos[d] = (topEdge + (bottomEdge - topEdge) * t) / 16;
                }
                double u = corners[k][0] / tw - tileU, v = corners[k][1] / th - tileV;
                q.append(k > 0 ? "," : "").append('[').append(num6(pos[0])).append(',').append(num6(pos[1])).append(',').append(num6(pos[2]))
                        .append(',').append(num6(u)).append(',').append(num6(v)).append(']');
            }
            out.add(q.append("]}").toString());
        }
        return out;
    }
    static List<Double> cuts(double from, double to, int size) {
        List<Double> out = new ArrayList<>(List.of(from));
        for (double edge = (Math.floor(from / size) + 1) * size; edge < to - 1e-9; edge += size) out.add(edge);
        out.add(to);
        return out;
    }

    static BufferedImage icon() {
        var im = image(32, 32);
        int[][] colour = new int[32][32];
        double[][] height = new double[32][32];
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double mx = (x - 15.5) * 4, mz = (y - 15.5) * 4 - GAME_Z_SHIFT;
            height[y][x] = -1;
            for (Part p : PARTS) {
                if (p.helper || mx < p.x0 || mx >= p.x1 || mz < p.z0 || mz >= p.z1 || p.y1 <= height[y][x]) continue;
                height[y][x] = p.y1;
                colour[y][x] = iconColour(p.faces[UP] != null ? p.faces[UP] : p.faces[NORTH]);
            }
        }
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            if (height[y][x] < 0) {
                boolean edge = false;
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int nx = x + d[0], ny = y + d[1];
                    edge |= nx >= 0 && ny >= 0 && nx < 32 && ny < 32 && height[ny][nx] >= 0;
                }
                if (edge) px(im, x, y, 0x10141C);
                continue;
            }
            int c = colour[y][x];
            double up = y > 0 ? height[y - 1][x] : -1, left = x > 0 ? height[y][x - 1] : -1;
            if (up < height[y][x] - 1e-9 || left < height[y][x] - 1e-9) c = shadeRgb(c, 1.18);
            else if ((y < 31 && height[y + 1][x] > height[y][x]) || (x < 31 && height[y][x + 1] > height[y][x])) c = shadeRgb(c, 0.8);
            px(im, x, y, c);
        }
        return im;
    }
    static int iconColour(String material) {
        return switch (material == null ? "" : material) {
            case "hull_pearl" -> 0xD4D9DF;
            case "hull_midnight", "registration" -> 0x30426A;
            case "foil_gold" -> 0xC28A2E;
            case "canopy_glass" -> 0x86C8E6;
            case "engine_glow", "beacon_white" -> 0xCFF7FF;
            case "nav_red" -> 0xFF5A4A;
            case "nav_green" -> 0x3CF07A;
            case "walkway_grip" -> 0x9EA6B0;
            default -> 0x2C3139;
        };
    }
    static int shadeRgb(int rgb, double k) {
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * k)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * k)), b = Math.min(255, (int) ((rgb & 0xFF) * k));
        return (r << 16) | (g << 8) | b;
    }

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args.length > 0 ? args[0] : ".");
        materials();
        build();
        check();
        if (args.length > 2 && args[1].equals("--bake")) {
            if (!overlaps.isEmpty() || !flickers.isEmpty() || !glassOnSolid.isEmpty() || !glassOnGlass.isEmpty())
                throw new IllegalStateException("The geometry checks failed; not baking");
            bake(Path.of(args[2]));
        }
        List<Part> parts = PARTS.stream().filter(p -> !p.helper).toList();
        double[] min = {1e9, 1e9, 1e9}, max = {-1e9, -1e9, -1e9};
        for (Part p : parts) {
            min[0] = Math.min(min[0], p.x0); min[1] = Math.min(min[1], p.y0); min[2] = Math.min(min[2], p.z0);
            max[0] = Math.max(max[0], p.x1); max[1] = Math.max(max[1], p.y1); max[2] = Math.max(max[2], p.z1);
        }
        double[] size = {(max[0] - min[0]) / 16, (max[1] - min[1]) / 16, (max[2] - min[2]) / 16};
        System.out.println("parts " + parts.size() + ", groups " + groups() + ", overlaps " + overlaps.size() + ", flickering faces " + flickers.size()
                + ", glass on solids " + glassOnSolid.size() + ", glass on glass " + glassOnGlass.size() + ", stowed-gear clashes " + stowedClashes.size() + ", canopy clashes " + canopyClashes.size());
        overlaps.forEach(o -> System.out.println("  overlap: " + o));
        flickers.forEach(o -> System.out.println("  flicker: " + o));
        glassOnSolid.forEach(o -> System.out.println("  glass on solid: " + o));
        glassOnGlass.forEach(o -> System.out.println("  glass on glass: " + o));
        stowedClashes.forEach(o -> System.out.println("  stowed gear clash: " + o));
        canopyClashes.forEach(o -> System.out.println("  canopy clash: " + o));
        System.out.println(String.format(Locale.ROOT, "size %.2f x %.2f x %.2f blocks (wide, tall, long); bounds %s .. %s units",
                size[0], size[1], size[2], java.util.Arrays.toString(min), java.util.Arrays.toString(max)));

        Files.createDirectories(out.resolve("textures"));
        Files.writeString(out.resolve("lyra-scout.bbmodel"), bbmodel(), StandardCharsets.UTF_8);
        for (Material m : MATERIALS.values()) if (!m.name().equals("visor")) ImageIO.write(m.image(), "png", out.resolve("textures/" + m.name() + ".png").toFile());
        ImageIO.write(textureSheet(), "png", out.resolve("texture-sheet.png").toFile());

        var check = new StringBuilder("{\n");
        check.append("  \"parts\": ").append(parts.size()).append(",\n  \"groups\": ").append(groups().size()).append(",\n");
        check.append("  \"materials\": ").append(MATERIALS.size() - 1).append(",\n");
        check.append(String.format(Locale.ROOT, "  \"size_blocks\": {\"wide\": %.3f, \"tall\": %.3f, \"long\": %.3f},%n", size[0], size[1], size[2]));
        check.append("  \"bounds_units\": {\"min\": [").append(num(min[0])).append(", ").append(num(min[1])).append(", ").append(num(min[2]))
                .append("], \"max\": [").append(num(max[0])).append(", ").append(num(max[1])).append(", ").append(num(max[2])).append("]},\n");
        check.append("  \"overlapping_solids\": ").append(overlaps.size()).append(",\n  \"flickering_faces\": ").append(flickers.size()).append(",\n");
        check.append("  \"glass_faces_against_solids\": ").append(glassOnSolid.size()).append(",\n");
        check.append("  \"glass_faces_back_to_back\": ").append(glassOnGlass.size()).append(",\n");
        check.append("  \"stowed_gear_clashes\": ").append(stowedClashes.size()).append(",\n");
        check.append("  \"canopy_swing_clashes\": ").append(canopyClashes.size()).append(",\n");
        check.append("  \"seat_cushions_units\": {\"pilot\": [-9, 28, -6.5], \"second\": [9, 28, -6.5]},\n");
        check.append(String.format(Locale.ROOT, "  \"canopy\": {\"pivot_units\": [0, 49, 4], \"axis\": \"X\", \"open_degrees\": %s, \"seconds\": 1.5},%n", num(CANOPY_OPEN)));
        check.append("  \"gear\": {\"nose_travel_units\": ").append(num(travel("Nose gear"))).append(", \"main_travel_units\": ").append(num(travel("Main gear (port)")))
                .append(", \"seconds\": 2.0},\n");
        check.append("  \"animations\": [\"canopy_open\", \"canopy_close\", \"gear_retract\", \"gear_extend\"],\n");
        check.append("  \"front\": \"-Z\", \"up\": \"+Y\", \"units_per_block\": 16, \"ground_contact_y\": 0\n}\n");
        Files.writeString(out.resolve("MODEL-CHECK.json"), check.toString(), StandardCharsets.UTF_8);

        Pose open = new Pose(CANOPY_OPEN, 0, 0), flying = new Pose(0, 1, 40);
        View[] views = {
            new View("preview-front.png", "FRONT QUARTER", new double[] {-200, 118, -235}, new double[] {-8, 22, -4}, 32, new double[] {-84, -34}, false, PARKED),
            new View("preview-rear.png", "REAR QUARTER", new double[] {215, 110, 235}, new double[] {2, 24, 2}, 32, new double[] {118, 26}, false, PARKED),
            new View("preview-side.png", "PORT SIDE", new double[] {-470, 40, -6}, new double[] {0, 28, -6}, 22, new double[] {-10, -88}, false, PARKED),
            new View("preview-top.png", "FROM ABOVE", new double[] {0.01, 540, 0.5}, new double[] {0, 0, 0}, 22, null, false, PARKED),
            new View("preview-cockpit.png", "COCKPIT (CANOPY HIDDEN)", new double[] {-60, 300, 100}, new double[] {0, 16, -2}, 31, null, true, PARKED),
            new View("preview-pilot.png", "PILOT'S SEAT", new double[] {-9, 44.3, -5}, new double[] {-8, 32, -40}, 75, null, false, PARKED),
            new View("preview-open.png", "CANOPY OPEN", new double[] {-215, 135, -200}, new double[] {-6, 30, -8}, 32, new double[] {-74, -44}, false, open),
            new View("preview-gear-up.png", "GEAR UP, IN FLIGHT", new double[] {-215, 34, -215}, new double[] {-4, 58, -4}, 32, null, false, flying),
        };
        for (View view : views) {
            BufferedImage im = render(view);
            caption(im, view, size);
            ImageIO.write(im, "png", out.resolve(view.file()).toFile());
            System.out.println("rendered " + view.file());
        }
    }
}
