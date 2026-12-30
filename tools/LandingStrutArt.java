import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The landing legs' models and art. */
public final class LandingStrutArt {
    private record Size(String id, int plate, int plateDepth, int housing, int pad, double itemScale) {
        String sideId() { return (id.equals("landing_strut") ? "medium" : id.substring(0, id.indexOf('_'))) + "_side_landing_strut"; }
        int tube() { return housing - 2; }
        int hingeOut() { return plateDepth + tube() + 1; }
        int hingeUp() { return tube() + 1; }
        int plateLow() { return id.startsWith("small") ? 2 : 1; }
    }
    private static final List<Size> SIZES = List.of(new Size("small_landing_strut", 6, 2, 4, 4, 0.56), new Size("landing_strut", 7, 2, 5, 6, 0.5),
            new Size("large_landing_strut", 8, 3, 6, 8, 0.46));

    static final String[] LEG = {
            "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo",
            "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo",
            "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo",
            "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo", "odsmmlhwhlmmssdo"};
    static final String[] SIDE_PLATE = {
            "aaaaaaaaaaaaaaaa",
            "abbbbbbbbbbbbbca",
            "abdeddcggcddedca",
            "abddddcggcddddca",
            "abddddcggcddddca",
            "abddddcggcddddca",
            "abddddcggcddddca",
            "abddddcggcddddca",
            "abddddcggcddddca",
            "abddddcggcddddca",
            "abddddcggcddddca",
            "abddddcggcddddca",
            "abddddcggcddddca",
            "abdeddcggcddedca",
            "acccccccccccccca",
            "aaaaaaaaaaaaaaaa"};

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        Path assets = root.resolve("src/main/resources/assets/beyondthecosmos");
        paint(LEG, Map.of('o', rgb(54, 58, 66), 'd', rgb(110, 116, 128), 's', rgb(150, 156, 168), 'm', rgb(184, 190, 200), 'l', rgb(208, 214, 222),
                'h', rgb(230, 234, 240), 'w', rgb(250, 252, 255)), assets.resolve("textures/block/landing_strut_leg.png"));
        paint(SIDE_PLATE, Map.of('a', rgb(42, 46, 54), 'b', rgb(222, 228, 236), 'c', rgb(112, 120, 134), 'd', rgb(170, 178, 190), 'e', rgb(90, 96, 108),
                'g', rgb(150, 158, 170)), assets.resolve("textures/block/side_landing_strut_plate.png"));
        for (Size size : SIZES) {
            write(assets.resolve("models/block/" + size.id + ".json"), model(size, false));
            write(assets.resolve("models/item/" + size.id + ".json"), model(size, true));
            var lines = new ArrayList<String>();
            String[][] turns = {{"north", ""}, {"east", ", \"y\": 90"}, {"south", ", \"y\": 180"}, {"west", ", \"y\": 270"}, {"down", ", \"x\": 90"}, {"up", ", \"x\": 270"}};
            for (String[] turn : turns) lines.add("    \"facing=" + turn[0] + "\": { \"model\": \"beyondthecosmos:block/" + size.id + "\"" + turn[1] + " }");
            write(assets.resolve("blockstates/" + size.id + ".json"), "{\n  \"variants\": {\n" + String.join(",\n", lines) + "\n  }\n}\n");
            String side = size.sideId();
            write(assets.resolve("models/block/" + side + ".json"), sideModel(size, false));
            write(assets.resolve("models/item/" + side + ".json"), sideModel(size, true));
            var sideLines = new ArrayList<String>();
            String[][] sideTurns = {{"north", ""}, {"east", ", \"y\": 90"}, {"south", ", \"y\": 180"}, {"west", ", \"y\": 270"}, {"down", ""}, {"up", ""}};
            for (String[] turn : sideTurns) sideLines.add("    \"facing=" + turn[0] + "\": { \"model\": \"beyondthecosmos:block/" + side + "\"" + turn[1] + " }");
            write(assets.resolve("blockstates/" + side + ".json"), "{\n  \"variants\": {\n" + String.join(",\n", sideLines) + "\n  }\n}\n");
        }
        System.out.println("wrote the landing legs' housings (small, medium, large), the side legs' brackets, their items and blockstates, the leg's tube"
                + " and the side legs' plate");
    }

    static int rgb(int r, int g, int b) { return 0xFF000000 | (r << 16) | (g << 8) | b; }

    static void paint(String[] grid, Map<Character, Integer> palette, Path to) throws IOException {
        if (grid.length != 16) throw new IllegalStateException(to + ": " + grid.length + " rows");
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            if (grid[y].length() != 16) throw new IllegalStateException(to + " row " + y + " is " + grid[y].length() + " long");
            for (int x = 0; x < 16; x++) {
                Integer colour = palette.get(grid[y].charAt(x));
                if (colour == null) throw new IllegalStateException(to + ": no colour for '" + grid[y].charAt(x) + "'");
                image.setRGB(x, y, colour);
            }
        }
        Files.createDirectories(to.getParent());
        ImageIO.write(image, "png", to.toFile());
    }

    static String model(Size s, boolean item) {
        var elements = new ArrayList<String>();
        int p = s.plate, d = s.plateDepth, h = s.housing;
        elements.add(element("The mount plate on the hull.", 8 - p, 8 - p, 16 - d, 8 + p, 8 + p, 16,
                sides(8 - p, 8 - p, 16 - d, 8 + p, 8 + p, 16, "side"),
                face("north", "pad", 8 - p, 8 - p, 8 + p, 8 + p, 0, false), face("south", "pad", 8 - p, 8 - p, 8 + p, 8 + p, 0, true)));
        elements.add(element("The housing the leg slides out of; its foot end round the bore.", 8 - h, 8 - h, 2, 8 + h, 8 + h, 16 - d,
                sides(8 - h, 8 - h, 2, 8 + h, 8 + h, 16 - d, "side"), face("north", "pad", 8 - h, 8 - h, 8 + h, 8 + h, 0, false)));
        if (item) {
            int t = h - 2;
            elements.add(element("The leg, six pixels out.", 8 - t, 8 - t, -4, 8 + t, 8 + t, 2, sidesRows(8 - t, 8 - t, 8 + t, 8 + t, 0, 6, "leg")));
            int pad = s.pad;
            List<String> padFaces = new ArrayList<>();
            padFaces.add(sidesRows(8 - pad, 8 - pad, 8 + pad, 8 + pad, 13, 15, "side"));
            padFaces.add(face("north", "pad", 0, 0, 16, 16, 0, false));
            padFaces.add(face("south", "pad", 0, 0, 16, 16, 0, false));
            elements.add(element("The foot pad.", 8 - pad, 8 - pad, -6, 8 + pad, 8 + pad, -4, String.join(",\n", padFaces)));
        }
        var json = new StringBuilder("{\n  \"__comment\": \"Written by tools/LandingStrutArt.java: the " + s.id.replace('_', ' ')
                + (item ? " in the inventory, its leg a little out" : "'s housing, its foot north (the leg and foot pad are drawn by LandingStrutRenderer)") + ".\",\n");
        json.append("  \"parent\": \"minecraft:block/block\",\n  \"textures\": {\n    \"particle\": \"beyondthecosmos:block/landing_strut_side\",\n");
        json.append("    \"side\": \"beyondthecosmos:block/landing_strut_side\",\n    \"pad\": \"beyondthecosmos:block/landing_strut_pad\"");
        if (item) json.append(",\n    \"leg\": \"beyondthecosmos:block/landing_strut_leg\"");
        json.append("\n  },\n");
        if (item) json.append("  \"display\": {\n    \"gui\": { \"rotation\": [-80, 0, 225], \"translation\": [0, 1, 0], \"scale\": [")
                .append(num(s.itemScale)).append(", ").append(num(s.itemScale)).append(", ").append(num(s.itemScale)).append("] }\n  },\n");
        json.append("  \"elements\": [\n").append(String.join(",\n", elements)).append("\n  ]\n}\n");
        return json.toString();
    }

    static String sideModel(Size s, boolean item) {
        var elements = new ArrayList<String>();
        int p = s.plate, d = s.plateDepth, t = s.tube(), out = s.hingeOut(), up = s.hingeUp(), low = s.plateLow();
        elements.add(element("The mount plate on the hull; the groove down its face is where the leg lies folded.", 8 - p, low, 16 - d, 8 + p, 16 - low, 16,
                auto("north", "plate", false), auto("south", "plate", true), auto("up", "side", false), auto("down", "side", false), auto("east", "side", false),
                auto("west", "side", false)));
        for (int x : new int[] {8 - t - 2, 8 + t})
            elements.add(element("A lug of the hinge, beside the leg.", x, up - 2, 16 - out - 2, x + 2, up + 2, 16 - d, auto("north", "side", false), auto("south", "side", false),
                    auto("up", "side", false), auto("down", "side", false), auto("east", "side", false), auto("west", "side", false)));
        int pin = 2 * t + 6;
        elements.add(element("The hinge's pin, polished, through the lugs and the leg's top.", 8 - t - 3, up - 1, 16 - out - 1, 8 + t + 3, up + 1, 16 - out + 1,
                face("north", "leg", 7, 0, 9, pin, 90, false), face("south", "leg", 7, 0, 9, pin, 90, false), face("up", "leg", 7, 0, 9, pin, 90, false),
                face("down", "leg", 7, 0, 9, pin, 90, false), face("east", "leg", 7, 7, 9, 9, 0, false), face("west", "leg", 7, 7, 9, 9, 0, false)));
        if (item) {
            elements.add(element("The leg, folded up flat in front of the plate.", 8 - t, up, 16 - out - t, 8 + t, 14, 16 - out + t,
                    face("north", "leg", 8 - t, 0, 8 + t, 14 - up, 0, false), face("south", "leg", 8 - t, 0, 8 + t, 14 - up, 0, false),
                    face("east", "leg", 8 - t, 0, 8 + t, 14 - up, 0, false), face("west", "leg", 8 - t, 0, 8 + t, 14 - up, 0, false)));
            int pad = s.pad;
            elements.add(element("The foot pad, on top of the folded leg.", 8 - pad, 14, 16 - d - 2 * pad, 8 + pad, 16, 16 - d,
                    face("up", "pad", 0, 0, 16, 16, 0, false), face("down", "pad", 0, 0, 16, 16, 0, false),
                    face("north", "side", 8 - pad, 13, 8 + pad, 15, 0, false), face("south", "side", 8 - pad, 13, 8 + pad, 15, 0, false),
                    face("east", "side", 0, 13, 2 * pad, 15, 0, false), face("west", "side", 0, 13, 2 * pad, 15, 0, false)));
        }
        var json = new StringBuilder("{\n  \"__comment\": \"Written by tools/LandingStrutArt.java: the " + s.sideId().replace('_', ' ')
                + (item ? " in the inventory, its leg folded up" : "'s bracket, its outside north (the leg and foot pad are drawn by LandingStrutRenderer)") + ".\",\n");
        json.append("  \"parent\": \"minecraft:block/block\",\n  \"textures\": {\n    \"particle\": \"beyondthecosmos:block/landing_strut_side\",\n");
        json.append("    \"side\": \"beyondthecosmos:block/landing_strut_side\",\n    \"plate\": \"beyondthecosmos:block/side_landing_strut_plate\",\n");
        json.append("    \"leg\": \"beyondthecosmos:block/landing_strut_leg\"");
        if (item) json.append(",\n    \"pad\": \"beyondthecosmos:block/landing_strut_pad\"");
        json.append("\n  },\n");
        json.append("  \"elements\": [\n").append(String.join(",\n", elements)).append("\n  ]\n}\n");
        return json.toString();
    }
    static String auto(String side, String texture, boolean cull) {
        return "        \"" + side + "\": { \"texture\": \"#" + texture + "\"" + (cull ? ", \"cullface\": \"" + side + "\"" : "") + " }";
    }

    static String sides(double x0, double y0, double z0, double x1, double y1, double z1, String texture) { return sidesRows(x0, y0, x1, y1, z0, z1, texture); }
    static String sidesRows(double x0, double y0, double x1, double y1, double r0, double r1, String texture) {
        return String.join(",\n", face("up", texture, x0, r0, x1, r1, 0, false), face("down", texture, x0, r1, x1, r0, 0, false),
                face("east", texture, 16 - y1, r0, 16 - y0, r1, 90, false), face("west", texture, y0, r0, y1, r1, 270, false));
    }
    static String face(String side, String texture, double u0, double v0, double u1, double v1, int rotation, boolean cull) {
        for (double v : new double[] {u0, v0, u1, v1}) if (v < 0 || v > 16) throw new IllegalStateException("UV out of the texture: " + side + " " + v);
        return "        \"" + side + "\": { \"uv\": [" + num(u0) + ", " + num(v0) + ", " + num(u1) + ", " + num(v1) + "]"
                + (rotation != 0 ? ", \"rotation\": " + rotation : "") + ", \"texture\": \"#" + texture + "\"" + (cull ? ", \"cullface\": \"" + side + "\"" : "") + " }";
    }
    static String element(String comment, double x0, double y0, double z0, double x1, double y1, double z1, String... faces) {
        return "    {\n      \"__comment\": \"" + comment + "\",\n      \"from\": [" + num(x0) + ", " + num(y0) + ", " + num(z0) + "], \"to\": [" + num(x1) + ", "
                + num(y1) + ", " + num(z1) + "],\n      \"faces\": {\n" + String.join(",\n", faces) + "\n      }\n    }";
    }
    static String num(double v) {
        double r = Math.round(v * 1000) / 1000.0;
        return r == Math.rint(r) ? String.valueOf((long) r) : String.format(Locale.ROOT, "%s", r);
    }
    static void write(Path path, String text) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }
}
