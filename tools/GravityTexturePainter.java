import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/** Paints the Gravity Generator's textures. */
public final class GravityTexturePainter {
    record Look(String name, String label, Map<Character, Integer> colours, boolean grid) {}

    private static Map<Character, Integer> palette(int... pairs) {
        Map<Character, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((char) pairs[i], 0xFF000000 | pairs[i + 1]);
        return map;
    }

    static final Look A = new Look("A", "A: gunmetal, violet field", palette(
            'P', 0x5A6068, 'Q', 0x687078, 'p', 0x4E545B, 'K', 0x9AA2A9, 'q', 0x30353A,
            'k', 0x1C1F23, 'W', 0xC3C9CE, 'J', 0x8E959C, 'j', 0x4C5258,
            'g', 0x16121F, 'h', 0x2B2442, 'v', 0x3B2D58, 'c', 0x4B3A72,
            'U', 0x5B3E9E, 'V', 0x9B62FF, 'L', 0xE6D2FF, 'C', 0xF7EEFF,
            's', 0x5A3796, 'S', 0x8F63E0, 'o', 0x24282D), false);
    static final Look B = new Look("B", "B: black and copper, amber field", palette(
            'P', 0x2A2B2E, 'Q', 0x35363A, 'p', 0x222326, 'K', 0xC9844C, 'q', 0x141516,
            'k', 0x0F1011, 'W', 0xF2B985, 'J', 0xC47A42, 'j', 0x7C4120,
            'g', 0x1B1510, 'h', 0x30251A, 'v', 0x4C3017, 'c', 0x5E3B1B,
            'U', 0x8A4E1E, 'V', 0xFF9C33, 'L', 0xFFE3A6, 'C', 0xFFF6DE,
            's', 0x9E5426, 'S', 0xD48A4E, 'o', 0x101112), false);
    static final Look C = new Look("C", "C: white, blue node grid", palette(
            'P', 0xE2E5E8, 'Q', 0xF1F3F4, 'p', 0xCDD1D5, 'K', 0x9AA1A8, 'q', 0xB9BEC3,
            'k', 0x3A424B, 'W', 0xFFFFFF, 'J', 0x8C949C, 'j', 0x5C646C,
            'g', 0x18263A, 'h', 0x2A3E56, 'v', 0x1F4266, 'c', 0x285480,
            'U', 0x2C6AA8, 'V', 0x45AEFF, 'L', 0xCFEEFF, 'C', 0xF0FAFF,
            's', 0x2F6FC4, 'S', 0x5D97E2, 'o', 0x9AA1A8), true);
    static final Look[] LOOKS = {A, B, C};

    static final String[] RING_FRONT = {
            "PPPPQQPPPPPPPPPP",
            "PPPPkkkkkkkkPPPP",
            "PPPkkWWWWWJkkPPP",
            "PPkWWhhggggJJkPP",
            "PkkWhvvvvvvgJkkP",
            "PkWhvvggggvvgJkP",
            "QkWhvggvvggvgjkP",
            "QkWgvgvccvgvgjkP",
            "PkWgvgvccvgvgjkp",
            "PkWgvggvvggvgjkp",
            "PkJgvvggggvvgjkP",
            "PkkJgvvvvvvgjkkP",
            "PPkJJggggggjjkPP",
            "PPPkkJjjjjjkkPPP",
            "PPPPkkkkkkkkPPPP",
            "PPPPPPPPPPppPPPP"};
    static int ring(int x, int y) {
        long r = Math.round(Math.hypot(x - 7.5, y - 7.5));
        return r <= 5 ? (int) r : 0;
    }

    static final String[] GRID_FRONT = {
            "KPPPPPPPKPPPPPPP",
            "PPkkkkPPPPkkkkPP",
            "PkhgggkPPkhgggkP",
            "PkgvvgkPPkgvvgkQ",
            "PkgvvgkPPkgvvgkQ",
            "PkggggkPPkggggkP",
            "PPkkkkPPPPkkkkPP",
            "PPPPPPPPPPPPPPPP",
            "KPPPPPPPKPPPPPPP",
            "PPkkkkPPPPkkkkPP",
            "PkhgggkPPkhgggkP",
            "PkgvvgkPPkgvvgkP",
            "PkgvvgkPPkgvvgkP",
            "PkggggkPPkggggkP",
            "PPkkkkPPPPkkkkPP",
            "PPPQQPPPPPPPPPPP"};
    static int node(int x, int y) {
        int cx = x % 8, cy = y % 8;
        if (cx < 2 || cx > 5 || cy < 2 || cy > 5) return 0;
        return cx >= 3 && cx <= 4 && cy >= 3 && cy <= 4 ? 1 : 3;
    }

    static final String[] SIDE = {
            "PPPPPPPPPPPPPPPP",
            "ssssssssssssssss",
            "SSSSSSSSSSSSSSSS",
            "ssssssssssssssss",
            "pppppppppppppppp",
            "PPPQPPPPPPPQPPPP",
            "PkkkkkkPPkkkkkkP",
            "PkooookPPkooookP",
            "PkkkkkkPPkkkkkkP",
            "PPPPPPPPPPPPPPPP",
            "PPQPPPPPPPQPPPPP",
            "PPPKPPPPPPPKPPPP",
            "PPPqPPPPPPPqPPPP",
            "PPPPPPPPPPPPPPPP",
            "PPPPPPQPPPPPPPQP",
            "pppppppppppppppp"};
    static final String[] BACK = {
            "PPPPPPPPPPPPPPPP",
            "PPPPPPQPPPPPPPQP",
            "PPPPPPPPPPPPPPPP",
            "PPPKPPPPPPPKPPPP",
            "PPPqPPPPPPPqPPPP",
            "PPPPPPPPPPPPPPPP",
            "PQPPPPPPPQPPPPPP",
            "PPPPPPPPPPPPPPPP",
            "PPPPPPPPPPPPPPPP",
            "PPPPPPQPPPPPPPQP",
            "PPPPPPPPPPPPPPPP",
            "PPPKPPPPPPPKPPPP",
            "PPPqPPPPPPPqPPPP",
            "PPPPPPPPPPPPPPPP",
            "PQPPPPPPPQPPPPPP",
            "PPPPPPPPPPPPPPPP"};

    static List<String[]> litFrames(Look look) {
        String[] front = look.grid() ? GRID_FRONT : RING_FRONT;
        int first = look.grid() ? 3 : 5;
        List<String[]> frames = new ArrayList<>();
        for (int pulse = first; pulse >= 0; pulse--) {
            String[] frame = new String[16];
            for (int y = 0; y < 16; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < 16; x++) {
                    char at = front[y].charAt(x);
                    int ring = look.grid() ? node(x, y) : ring(x, y);
                    char lit = at;
                    if (at == 'v') lit = 'V';
                    else if (at == 'c') lit = 'C';
                    if (ring > 0 && ring == pulse) lit = at == 'g' || at == 'h' ? 'U' : 'L';
                    row.append(lit);
                }
                frame[y] = row.toString();
            }
            frames.add(frame);
        }
        return frames;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) throw new IllegalArgumentException("Run: java tools/GravityTexturePainter.java <textures folder> <look A|B|C> [preview.png]");
        File root = new File(args[0]);
        Look look = switch (args[1].toUpperCase()) { case "A" -> A; case "B" -> B; case "C" -> C; default -> throw new IllegalArgumentException("No look " + args[1]); };
        for (Look each : LOOKS) seams(each);
        write(grid(look, "front", look.grid() ? GRID_FRONT : RING_FRONT), new File(root, "block/gravity_generator_front.png"));
        List<String[]> frames = litFrames(look);
        BufferedImage strip = new BufferedImage(16, 16 * frames.size(), BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < frames.size(); f++) strip.getGraphics().drawImage(grid(look, "lit " + f, frames.get(f)), 0, 16 * f, null);
        write(strip, new File(root, "block/gravity_generator_front_on.png"));
        java.nio.file.Files.writeString(new File(root, "block/gravity_generator_front_on.png.mcmeta").toPath(),
                "{\n  \"animation\": {\n    \"frametime\": 3\n  }\n}\n");
        write(grid(look, "side", SIDE), new File(root, "block/gravity_generator_side.png"));
        write(grid(look, "back", BACK), new File(root, "block/gravity_generator_back.png"));
        if (args.length > 2) preview(new File(args[2]));
    }

    static BufferedImage grid(Look look, String name, String[] rows) {
        if (rows.length != 16) throw new IllegalArgumentException(name + ": " + rows.length + " rows, not 16");
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            if (rows[y].length() != 16) throw new IllegalArgumentException(name + " row " + y + ": " + rows[y].length() + " pixels, not 16");
            for (int x = 0; x < 16; x++) {
                Integer colour = look.colours().get(rows[y].charAt(x));
                if (colour == null) throw new IllegalArgumentException(look.name() + " " + name + " row " + y + ": no colour '" + rows[y].charAt(x) + "'");
                image.setRGB(x, y, colour);
            }
        }
        return image;
    }

    static void seams(Look look) {
        Map<String, String[]> faces = new LinkedHashMap<>();
        faces.put("front", look.grid() ? GRID_FRONT : RING_FRONT);
        faces.put("side", SIDE);
        faces.put("back", BACK);
        for (var face : faces.entrySet()) {
            String[] rows = face.getValue();
            for (int i = 0; i < 16; i++) {
                char left = rows[i].charAt(0), right = rows[i].charAt(15), top = rows[0].charAt(i), bottom = rows[15].charAt(i);
                if (!meets(left, right) || !meets(top, bottom))
                    throw new IllegalStateException(look.name() + " " + face.getKey() + " has a seam at " + i + ": " + left + "/" + right + ", " + top + "/" + bottom);
            }
        }
        System.out.println(look.label() + ": every face seamless");
    }
    private static boolean meets(char a, char b) {
        return a == b || plate(a) && plate(b);
    }
    private static boolean plate(char c) { return c == 'P' || c == 'Q' || c == 'p' || c == 'K' || c == 'q'; }

    static void write(BufferedImage image, File file) throws Exception {
        file.getParentFile().mkdirs();
        if (!ImageIO.write(image, "png", file)) throw new IllegalStateException("No PNG writer");
        System.out.println("Wrote " + file);
    }

    static void preview(File file) throws Exception {
        int face = 112, gap = 12, small = 48, rowH = 360, isoSize = 60;
        int left = 4 * (face + gap) + gap;
        int width = left + 2 * 340 + 20;
        BufferedImage sheet = new BufferedImage(width, LOOKS.length * rowH + 10, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(0x2B2B2B));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Font title = new Font("SansSerif", Font.BOLD, 16), label = new Font("SansSerif", Font.PLAIN, 12);
        for (int l = 0; l < LOOKS.length; l++) {
            Look look = LOOKS[l];
            int top = 8 + l * rowH;
            if (l > 0) { g.setColor(new Color(0x444444)); g.fillRect(0, top - 6, width, 2); }
            g.setFont(title);
            g.setColor(Color.WHITE);
            g.drawString(look.label(), gap, top + 18);
            String[] front = look.grid() ? GRID_FRONT : RING_FRONT;
            List<String[]> lit = litFrames(look);
            BufferedImage[] shown = {grid(look, "front", front), grid(look, "lit", lit.get(lit.size() - 1)), grid(look, "side", SIDE), grid(look, "back", BACK)};
            String[] names = {"front, at rest", "front, pulling", "side (top: by the front)", "back"};
            g.setFont(label);
            for (int i = 0; i < shown.length; i++) {
                int x = gap + i * (face + gap), y = top + 30;
                g.drawImage(shown[i], x, y, face, face, null);
                g.setColor(Color.LIGHT_GRAY);
                g.drawString(names[i], x, y + face + 15);
            }
            int fy = top + 30 + face + 50;
            g.drawString("pulling, frame by frame (an animation, a sixth of a second each):", gap, fy - 6);
            for (int f = 0; f < lit.size(); f++) g.drawImage(grid(look, "lit " + f, lit.get(f)), gap + f * (small + 8), fy, small, small, null);
            BufferedImage litFront = shown[1], side = shown[2], floor = steel();
            List<int[]> cells = new ArrayList<>();
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) cells.add(new int[] {x, z});
            Iso one = new Iso(g, left + 170, top + 70, isoSize);
            for (int[] c : cells) one.block(c[0], 0, c[1], c[0] == 1 && c[1] == 1 ? litFront : floor, floor, cells);
            Iso nine = new Iso(g, left + 340 + 170, top + 70, isoSize);
            for (int[] c : cells) nine.block(c[0], 0, c[1], litFront, side, cells);
            g.setColor(Color.LIGHT_GRAY);
            g.drawString("one in a steel floor", left + 120, top + 345);
            g.drawString("nine side by side", left + 340 + 125, top + 345);
        }
        g.dispose();
        write(sheet, file);
    }
    static BufferedImage steel() {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int n = (x * 7 + y * 13 + (x * y) % 5) % 9;
            int v = 0x80 + n * 2;
            image.setRGB(x, y, 0xFF000000 | (v << 16) | ((v + 3) << 8) | (v + 7));
        }
        return image;
    }

    static final class Iso {
        final Graphics2D g;
        final double ox, oy, size;
        Iso(Graphics2D g, double ox, double oy, double size) { this.g = g; this.ox = ox; this.oy = oy; this.size = size; }
        double[] at(double x, double y, double z) {
            return new double[] {ox + (x - z) * size * Math.cos(Math.PI / 6), oy + (x + z) * size * Math.sin(Math.PI / 6) - y * size};
        }
        void block(int x, int y, int z, BufferedImage top, BufferedImage side, List<int[]> cells) {
            quad(top, 1.0, (u, v) -> at(x + u, y + 1, z + v));
            if (!has(cells, x, z + 1)) quad(side, 0.8, (u, v) -> at(x + u, y + 1 - v, z + 1));
            if (!has(cells, x + 1, z)) quad(side, 0.6, (u, v) -> at(x + 1, y + 1 - v, z + 1 - u));
        }
        static boolean has(List<int[]> cells, int x, int z) {
            for (int[] c : cells) if (c[0] == x && c[1] == z) return true;
            return false;
        }
        interface Map2 { double[] map(double u, double v); }
        void quad(BufferedImage texture, double light, Map2 map) {
            for (int v = 0; v < 16; v++) for (int u = 0; u < 16; u++) {
                int argb = texture.getRGB(u, v);
                int r = (int) (((argb >> 16) & 255) * light), gr = (int) (((argb >> 8) & 255) * light), b = (int) ((argb & 255) * light);
                g.setColor(new Color(r, gr, b));
                double[] a = map.map(u / 16.0, v / 16.0), bq = map.map((u + 1) / 16.0, v / 16.0), c = map.map((u + 1) / 16.0, (v + 1) / 16.0), d = map.map(u / 16.0, (v + 1) / 16.0);
                Polygon p = new Polygon();
                p.addPoint((int) Math.round(a[0]), (int) Math.round(a[1]));
                p.addPoint((int) Math.round(bq[0]), (int) Math.round(bq[1]));
                p.addPoint((int) Math.round(c[0]), (int) Math.round(c[1]));
                p.addPoint((int) Math.round(d[0]), (int) Math.round(d[1]));
                g.fillPolygon(p);
                g.drawPolygon(p);
            }
        }
    }
}
