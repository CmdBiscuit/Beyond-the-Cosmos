import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The bigger engines' models and art. */
public final class EngineModelMaker {
    private record Face(String side, String texture, double[] uv, int rotation, boolean glows, boolean cull) {}
    private record Element(String comment, double[] from, double[] to, List<Face> faces) {}

    private final String name;
    private final double zMin, pad;
    private final List<Element> elements = new ArrayList<>();
    private List<Face> faces;
    private double[] from, to;

    private EngineModelMaker(String name, double zMin, double pad) { this.name = name; this.zMin = zMin; this.pad = pad; }

    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : ".");
        File models = new File(root, "src/main/resources/assets/beyondthecosmos/models/block"), items = new File(root, "src/main/resources/assets/beyondthecosmos/models/item"),
                states = new File(root, "src/main/resources/assets/beyondthecosmos/blockstates"), textures = new File(root, "src/main/resources/assets/beyondthecosmos/textures/block");
        for (var engine : List.of(new EngineModelMaker("medium_thruster", -8, 0).medium(), new EngineModelMaker("heavy_thruster", -16, 2).heavy(),
                new EngineModelMaker("fusion_torch", -14, 1).fusion())) {
            Files.writeString(new File(models, engine.name + ".json").toPath(), engine.json(false));
            Files.writeString(new File(models, engine.name + "_lit.json").toPath(), engine.json(true));
            Files.writeString(new File(states, engine.name + ".json").toPath(), engine.blockstate());
            double scale = engine.zMin <= -16 ? 0.42 : 0.5;
            Files.writeString(new File(items, engine.name + ".json").toPath(), "{\n  \"__comment\": \"In the inventory the engine points down, its bell under it, as the basic thruster does; smaller, so its longer bell fits.\",\n"
                    + "  \"parent\": \"beyondthecosmos:block/" + engine.name + "\",\n  \"display\": {\n    \"gui\": { \"rotation\": [-80, 0, 225], \"translation\": [0, 2, 0], \"scale\": ["
                    + scale + ", " + scale + ", " + scale + "] }\n  }\n}\n");
            engine.paint(textures);
        }
        new EngineModelMaker("solid_rocket_booster", 0, 0).booster(models, states, items);
        System.out.println("wrote the medium thruster, heavy thruster, fusion torch and solid rocket booster models and the engines' art");
    }

    private EngineModelMaker medium() {
        mount(1, 15);
        element("The combustion chamber, titanium.", 4, 4, 8, 12, 12, 14);
        texel("north", "body", 7, 8, false);
        sides("body", false);
        pump(11, 9, 9, 14, 13, 13);
        element("The throat.", 5, 5, 6, 11, 11, 8);
        sides("body", true);
        element("The bell's first step.", 4, 4, 4, 12, 12, 6);
        texel("south", "body", 7, 6, true);
        sides("body", true);
        element("The bell's second step; its north face is the floor inside, round the throat's opening.", 3, 3, 0, 13, 13, 4);
        texel("south", "body", 7, 5, true);
        flat("north", "throat", 3, 3, 13, 13, true);
        sides("body", true);
        hollow("The bell's third step, hollow", 2, 14, -4, 0, 4, 9, false);
        hollow("The bell's rim, hollow", 0, 16, -8, -4, 2, 8, true);
        return this;
    }
    private EngineModelMaker heavy() {
        mount(0, 16);
        element("The combustion chamber, superalloy.", 3, 3, 7, 13, 13, 14);
        texel("north", "body", 7, 9, false);
        sides("body", false);
        pump(12, 9, 8, 15, 13, 13);
        pump(1, 3, 8, 4, 7, 13);
        element("The throat.", 5, 5, 5, 11, 11, 7);
        sides("body", true);
        element("The bell's first step.", 4, 4, 2, 12, 12, 5);
        texel("south", "body", 7, 8, true);
        sides("body", true);
        element("The bell's second step; its north face is the floor inside.", 3, 3, -2, 13, 13, 2);
        texel("south", "body", 7, 7, true);
        flat("north", "throat", 3, 3, 13, 13, true);
        sides("body", true);
        hollow("The bell's third step, hollow", 2, 14, -6, -2, 6, 10, false);
        hollow("The bell's fourth step, hollow", 1, 15, -10, -6, 5, 9, false);
        hollow("The bell's fifth step, hollow", 0, 16, -13, -10, 4, 8, false);
        hollow("The bell's rim, wider than the block, hollow", -2, 18, -16, -13, 2, 7, true);
        return this;
    }
    private EngineModelMaker fusion() {
        mount(1, 15);
        element("The reactor: copper coils round its core.", 3, 3, 4, 13, 13, 14);
        texel("north", "body", 7, 9, false);
        sides("body", false);
        element("The core, glowing, out of the reactor's front.", 6, 6, -2, 10, 10, 4);
        flat("north", "throat", 6, 6, 10, 10, true);
        sides("inner", true);
        hollow("The nozzle's first ring", 3, 13, 0, 2, 7, 10, false);
        hollow("The nozzle's second ring", 2, 14, -7, -5, 6, 9, false);
        hollow("The nozzle's third ring", 1, 15, -14, -12, 5, 8, true);
        for (int[] c : new int[][] {{3, 3}, {12, 3}, {3, 12}, {12, 12}}) {
            element("A strut holding the rings.", c[0], c[1], -12, c[0] + 1, c[1] + 1, 0);
            sides("body", false);
        }
        return this;
    }
    private void mount(double low, double high) {
        element("The mount, against the craft.", low, low, 14, high, high, 16);
        flat("north", "plate", 1, 1, 15, 15, false);
        faces.add(new Face("south", "back", new double[] {1, 1, 15, 15}, 0, false, true));
        sides("body", false);
    }
    private void pump(double x0, double y0, double z0, double x1, double y1, double z1) {
        element("A turbopump on the chamber's side.", x0, y0, z0, x1, y1, z1);
        for (String side : new String[] {"east", "west", "up", "down"}) along(side, "pump", false);
        flat("north", "pump", 0, 8, 3, 12, false);
        flat("south", "pump", 0, 8, 3, 12, false);
    }
    private void hollow(String name, double low, double high, double z0, double z1, int stepRow, int innerRow, boolean rim) {
        double in0 = low + 1, in1 = high - 1;
        element(name + ": its west wall.", low, low, z0, in0, high, z1);
        along("west", "body", false); along("east", "inner", true); along("up", "body", false); along("down", "body", false);
        ends(stepRow, innerRow, rim);
        element(name + ": its east wall.", in1, low, z0, high, high, z1);
        along("east", "body", false); along("west", "inner", true); along("up", "body", false); along("down", "body", false);
        ends(stepRow, innerRow, rim);
        element(name + ": its bottom wall.", in0, low, z0, in1, in0, z1);
        along("down", "body", false); along("up", "inner", true);
        ends(stepRow, innerRow, rim);
        element(name + ": its top wall.", in0, in1, z0, in1, high, z1);
        along("up", "body", false); along("down", "inner", true);
        ends(stepRow, innerRow, rim);
    }
    private void ends(int stepRow, int innerRow, boolean rim) {
        texel("south", "body", 7, stepRow, false);
        texel("north", "inner", 0, innerRow, true);
    }

    private void element(String comment, double x0, double y0, double z0, double x1, double y1, double z1) {
        from = new double[] {x0, y0, z0};
        to = new double[] {x1, y1, z1};
        faces = new ArrayList<>();
        elements.add(new Element(comment, from, to, faces));
    }
    private void sides(String texture, boolean glows) { for (String side : new String[] {"east", "west", "up", "down"}) along(side, texture, glows); }
    private double row(double z) { return (z - zMin) * 16 / (16 - zMin); }
    private double column(double v) { return (v + pad) * 16 / (16 + 2 * pad); }
    private void along(String side, String texture, boolean glows) {
        double x0 = column(from[0]), y0 = column(from[1]), z0 = row(from[2]), x1 = column(to[0]), y1 = column(to[1]), z1 = row(to[2]);
        faces.add(switch (side) {
            case "up" -> new Face(side, texture, new double[] {x0, z0, x1, z1}, 0, glows, false);
            case "down" -> new Face(side, texture, new double[] {x0, z1, x1, z0}, 0, glows, false);
            case "east" -> new Face(side, texture, new double[] {16 - y1, z0, 16 - y0, z1}, 90, glows, false);
            case "west" -> new Face(side, texture, new double[] {y0, z0, y1, z1}, 270, glows, false);
            default -> throw new IllegalArgumentException(side);
        });
    }
    private void texel(String side, String texture, int u, int v, boolean glows) { faces.add(new Face(side, texture, new double[] {u, v, u + 1, v + 1}, 0, glows, false)); }
    private void flat(String side, String texture, double u0, double v0, double u1, double v1, boolean glows) {
        faces.add(new Face(side, texture, new double[] {u0, v0, u1, v1}, 0, glows, false));
    }

    private String json(boolean lit) {
        String hot = lit ? "_lit" : "";
        var json = new StringBuilder("{\n");
        json.append("  \"__comment\": \"Written by tools/EngineModelMaker.java").append(lit ? ": firing, its bell and inside glowing" : "").append(".\",\n");
        json.append("  \"parent\": \"minecraft:block/block\",\n  \"textures\": {\n");
        json.append("    \"particle\": \"beyondthecosmos:block/").append(name).append("_plate\",\n");
        json.append("    \"body\": \"beyondthecosmos:block/").append(name).append("_body").append(hot).append("\",\n");
        json.append("    \"inner\": \"beyondthecosmos:block/").append(name).append("_inner").append(hot).append("\",\n");
        json.append("    \"throat\": \"beyondthecosmos:block/").append(name).append("_throat").append(hot).append("\",\n");
        json.append("    \"plate\": \"beyondthecosmos:block/").append(name).append("_plate\",\n");
        json.append("    \"back\": \"beyondthecosmos:block/").append(name).append("_back\",\n");
        json.append("    \"pump\": \"beyondthecosmos:block/").append(name).append("_pump\"\n  },\n  \"elements\": [\n");
        appendElements(json, lit);
        return json.append("  ]\n}\n").toString();
    }
    private void appendElements(StringBuilder json, boolean lit) {
        for (int i = 0; i < elements.size(); i++) {
            Element element = elements.get(i);
            json.append("    {\n      \"__comment\": \"").append(element.comment()).append("\",\n");
            json.append("      \"from\": ").append(numbers(element.from())).append(", \"to\": ").append(numbers(element.to())).append(",\n      \"faces\": {\n");
            for (int f = 0; f < element.faces().size(); f++) {
                Face face = element.faces().get(f);
                json.append("        \"").append(face.side()).append("\": { \"uv\": ").append(numbers(face.uv()));
                if (face.rotation() != 0) json.append(", \"rotation\": ").append(face.rotation());
                json.append(", \"texture\": \"#").append(face.texture()).append("\"");
                if (face.cull()) json.append(", \"cullface\": \"").append(face.side()).append("\"");
                if (lit && face.glows()) json.append(", \"neoforge_data\": { \"block_light\": 15, \"sky_light\": 15, \"ambient_occlusion\": false }");
                json.append(" }").append(f < element.faces().size() - 1 ? "," : "").append("\n");
            }
            json.append("      }\n    }").append(i < elements.size() - 1 ? "," : "").append("\n");
        }
    }
    private static String numbers(double[] values) {
        var text = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            double v = Math.round(values[i] * 1000) / 1000.0;
            text.append(v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%s", v));
            if (i < values.length - 1) text.append(", ");
        }
        return text.append("]").toString();
    }
    private String blockstate() {
        var lines = new ArrayList<String>();
        String[][] turns = {{"north", ""}, {"east", ", \"y\": 90"}, {"south", ", \"y\": 180"}, {"west", ", \"y\": 270"}, {"down", ", \"x\": 90"}, {"up", ", \"x\": 270"}};
        for (String burning : new String[] {"false", "true"}) for (String[] turn : turns)
            lines.add("    \"facing=" + turn[0] + ",burning=" + burning + "\": { \"model\": \"beyondthecosmos:block/" + name + (burning.equals("true") ? "_lit" : "") + "\"" + turn[1] + " }");
        return "{\n  \"variants\": {\n" + String.join(",\n", lines) + "\n  }\n}\n";
    }

    private void paint(File textures) throws Exception {
        int[][] rows = new int[16][], lit = new int[16][];
        int[] inner, innerLit, throat, throatLit, plate, back, pumpBand, pumpBody;
        switch (name) {
            case "medium_thruster" -> {
                int[][] bell = {{200, 204, 212}, {208, 198, 150}, {198, 168, 96}, {164, 120, 74}, {120, 86, 136}, {82, 96, 168}};
                for (int r = 0; r < 16; r++) rows[r] = r < 6 ? bell[r] : r < 14 ? (r % 3 == 0 ? new int[] {120, 126, 136} : new int[] {180, 186, 196}) : new int[] {72, 76, 84};
                inner = new int[] {40, 34, 32}; innerLit = new int[] {255, 170, 70}; throat = new int[] {24, 22, 22}; throatLit = new int[] {255, 230, 160};
                plate = new int[] {86, 90, 98}; back = new int[] {60, 64, 72}; pumpBand = new int[] {200, 60, 46}; pumpBody = new int[] {52, 54, 60};
            }
            case "heavy_thruster" -> {
                int[][] bell = {{214, 178, 96}, {66, 68, 76}, {74, 76, 84}, {84, 80, 90}, {96, 74, 110}, {72, 84, 140}, {60, 60, 70}};
                for (int r = 0; r < 16; r++) rows[r] = r < 7 ? bell[r] : r < 14 ? (r % 2 == 0 ? new int[] {206, 172, 90} : new int[] {112, 100, 86}) : new int[] {42, 42, 48};
                inner = new int[] {34, 30, 30}; innerLit = new int[] {255, 156, 60}; throat = new int[] {20, 18, 18}; throatLit = new int[] {255, 236, 170};
                plate = new int[] {58, 60, 68}; back = new int[] {40, 42, 48}; pumpBand = new int[] {214, 178, 96}; pumpBody = new int[] {44, 44, 50};
            }
            default -> {
                for (int r = 0; r < 16; r++) rows[r] = r < 6 ? (r % 2 == 0 ? new int[] {80, 88, 104} : new int[] {58, 64, 78}) : r < 14 ? (r % 2 == 0 ? new int[] {188, 112, 62} : new int[] {46, 50, 62}) : new int[] {32, 36, 46};
                inner = new int[] {40, 70, 110}; innerLit = new int[] {120, 230, 255}; throat = new int[] {70, 90, 140}; throatLit = new int[] {220, 250, 255};
                plate = new int[] {54, 60, 74}; back = new int[] {36, 40, 50}; pumpBand = new int[] {90, 210, 250}; pumpBody = new int[] {40, 44, 56};
            }
        }
        for (int r = 0; r < 16; r++) {
            int[] c = rows[r];
            boolean bell = name.equals("fusion_torch") ? r < 6 : r < (name.equals("heavy_thruster") ? 7 : 6);
            double glow = bell ? Math.max(0.15, (r + 1) / 7.0) : 0;
            int[] hot = name.equals("fusion_torch") ? (r % 2 == 1 && r < 14 ? new int[] {80, 220, 255} : c) : new int[] {255, 120 + (int) (100 * glow), (int) (60 * glow)};
            lit[r] = bell || name.equals("fusion_torch") ? blend(c, hot, name.equals("fusion_torch") ? (r % 2 == 1 && r < 14 ? 0.85 : 0) : 0.35 + 0.5 * glow) : c;
        }
        write(textures, name + "_body", (x, y) -> shaded(rows[y], x));
        write(textures, name + "_body_lit", (x, y) -> shaded(lit[y], x));
        write(textures, name + "_inner", (x, y) -> shaded(blend(inner, new int[] {0, 0, 0}, y / 30.0), x));
        write(textures, name + "_inner_lit", (x, y) -> shaded(blend(innerLit, inner, y / 18.0), x));
        write(textures, name + "_throat", (x, y) -> ring(throat, inner, x, y));
        write(textures, name + "_throat_lit", (x, y) -> ring(throatLit, innerLit, x, y));
        write(textures, name + "_plate", (x, y) -> (x == 0 || y == 0 || x == 15 || y == 15) ? dark(plate, 0.6) : ((x == 2 || x == 13) && (y == 2 || y == 13)) ? dark(plate, 1.4) : plate);
        write(textures, name + "_back", (x, y) -> (x == 0 || y == 0 || x == 15 || y == 15) ? dark(back, 0.6) : (x + y) % 5 == 0 ? dark(back, 1.15) : back);
        write(textures, name + "_pump", (x, y) -> y >= 9 && y <= 10 ? pumpBand : shaded(pumpBody, x));
    }
    private interface Paint { int[] at(int x, int y); }
    private static void write(File dir, String name, Paint paint) throws Exception {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int[] c = paint.at(x, y);
            image.setRGB(x, y, 0xFF000000 | (clamp(c[0]) << 16) | (clamp(c[1]) << 8) | clamp(c[2]));
        }
        ImageIO.write(image, "png", new File(dir, name + ".png"));
    }
    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
    private static int[] shaded(int[] c, int x) {
        double k = 0.78 + 0.3 * Math.sin(Math.PI * (x + 0.5) / 16);
        return new int[] {(int) (c[0] * k), (int) (c[1] * k), (int) (c[2] * k)};
    }
    private static int[] dark(int[] c, double k) { return new int[] {(int) (c[0] * k), (int) (c[1] * k), (int) (c[2] * k)}; }
    private static int[] blend(int[] a, int[] b, double t) {
        t = Math.max(0, Math.min(1, t));
        return new int[] {(int) (a[0] + (b[0] - a[0]) * t), (int) (a[1] + (b[1] - a[1]) * t), (int) (a[2] + (b[2] - a[2]) * t)};
    }
    private static int[] ring(int[] middle, int[] edge, int x, int y) {
        double d = Math.sqrt((x - 7.5) * (x - 7.5) + (y - 7.5) * (y - 7.5)) / 8;
        return blend(middle, edge, d);
    }

    private void booster(File models, File states, File items) throws Exception {
        element("The casing, white with orange bands, its exhaust north.", 2, 2, 4, 14, 14, 16);
        for (String side : new String[] {"east", "west", "up", "down"}) flat(side, "side", 0, 0, 16, 16, false);
        faces.add(new Face("south", "end", new double[] {0, 0, 16, 16}, 0, false, true));
        flat("north", "end", 0, 0, 16, 16, false);
        element("The nozzle.", 4, 4, 0, 12, 12, 4);
        for (String side : new String[] {"east", "west", "up", "down"}) flat(side, "nozzle", 0, 0, 16, 4, false);
        flat("north", "nozzle", 0, 0, 16, 16, true);
        for (boolean lit : new boolean[] {false, true}) {
            var json = new StringBuilder("{\n  \"__comment\": \"Written by tools/EngineModelMaker.java: the solid rocket booster" + (lit ? ", burning" : "") + ".\",\n");
            json.append("  \"parent\": \"minecraft:block/block\",\n  \"textures\": {\n    \"particle\": \"beyondthecosmos:block/solid_rocket_booster_side\",\n");
            json.append("    \"side\": \"beyondthecosmos:block/solid_rocket_booster_side\",\n    \"end\": \"beyondthecosmos:block/solid_rocket_booster_end\",\n");
            json.append("    \"nozzle\": \"beyondthecosmos:block/solid_rocket_booster_nozzle").append(lit ? "_lit" : "").append("\"\n  },\n  \"elements\": [\n");
            appendElements(json, lit);
            Files.writeString(new File(models, "solid_rocket_booster" + (lit ? "_lit" : "") + ".json").toPath(), json.append("  ]\n}\n").toString());
        }
        Files.writeString(new File(states, "solid_rocket_booster.json").toPath(), blockstate());
        Files.writeString(new File(items, "solid_rocket_booster.json").toPath(), "{\n  \"parent\": \"beyondthecosmos:block/solid_rocket_booster\",\n  \"display\": {\n    \"gui\": { \"rotation\": [-80, 0, 225], \"translation\": [0, 0, 0], \"scale\": [0.625, 0.625, 0.625] }\n  }\n}\n");
    }
}
