import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Writes the basic thruster's block models. */
public final class ThrusterModelMaker {
    private record Face(String side, String texture, double[] uv, int rotation, boolean glows, boolean cull) {}
    private record Element(String comment, double[] from, double[] to, List<Face> faces) {}

    private final List<Element> elements = new ArrayList<>();
    private List<Face> faces;
    private double[] from, to;

    public static void main(String[] args) throws Exception {
        File out = new File(args.length > 0 ? args[0] : "models/block");
        out.mkdirs();
        var engine = new ThrusterModelMaker().basicThruster();
        Files.writeString(new File(out, "basic_thruster.json").toPath(), engine.json(false));
        Files.writeString(new File(out, "basic_thruster_lit.json").toPath(), engine.json(true));
        System.out.println("wrote basic_thruster.json and basic_thruster_lit.json in " + out);
    }

    private ThrusterModelMaker basicThruster() {
        element("The mount, against the craft.", 1, 1, 14, 15, 15, 16);
        flat("north", "plate", 1, 1, 15, 15, false);
        faces.add(new Face("south", "back", new double[] {1, 1, 15, 15}, 0, false, true));
        sides("body", 0, false);

        element("The combustion chamber.", 4, 4, 8, 12, 12, 14);
        texel("north", "body", 7, 8, false);
        sides("body", 0, false);

        element("The turbopump, on the chamber's side: graphite with a red band.", 11, 9, 9, 14, 13, 13);
        along("east", "pump", 9, false);
        along("up", "pump", 9, false);
        along("down", "pump", 9, false);
        flat("north", "pump", 0, 8, 3, 12, false);
        flat("south", "pump", 0, 8, 3, 12, false);

        element("Its pipe back into the mount.", 12, 10, 13, 14, 12, 14);
        for (String side : new String[] {"east", "up", "down"}) texel(side, "pump", 0, 12, false);

        element("Its pipe down to the bell's cooling.", 12, 11, 6, 13, 12, 9);
        for (String side : new String[] {"east", "west", "up", "down"}) texel(side, "pump", 0, 12, false);

        element("The throat.", 5, 5, 7, 11, 11, 8);
        sides("body", 0, true);

        element("The bell's first step.", 4, 4, 6, 12, 12, 7);
        texel("south", "body", 7, 6, true);
        sides("body", 0, true);

        element("The bell's second step; its north face is the floor inside, round the throat's opening.", 3, 3, 4, 13, 13, 6);
        texel("south", "body", 7, 5, true);
        flat("north", "throat", 3, 3, 13, 13, true);
        sides("body", 0, true);

        hollow("The bell's third step, hollow", 2, 14, 2, 4, 3, 9, false);
        hollow("The bell's rim, hollow", 1, 15, 0, 2, 1, 8, true);
        return this;
    }

    private void hollow(String name, int low, int high, int z0, int z1, int stepRow, int innerRow, boolean rim) {
        int in0 = low + 1, in1 = high - 1;
        element(name + ": its west wall.", low, low, z0, in0, high, z1);
        along("west", "body", 0, false);
        along("east", "inner", 0, true);
        along("up", "body", 0, false);
        along("down", "body", 0, false);
        ends(stepRow, innerRow, rim);
        element(name + ": its east wall.", in1, low, z0, high, high, z1);
        along("east", "body", 0, false);
        along("west", "inner", 0, true);
        along("up", "body", 0, false);
        along("down", "body", 0, false);
        ends(stepRow, innerRow, rim);
        element(name + ": its bottom wall.", in0, low, z0, in1, in0, z1);
        along("down", "body", 0, false);
        along("up", "inner", 0, true);
        ends(stepRow, innerRow, rim);
        element(name + ": its top wall.", in0, in1, z0, in1, high, z1);
        along("up", "body", 0, false);
        along("down", "inner", 0, true);
        ends(stepRow, innerRow, rim);
    }
    private void ends(int stepRow, int innerRow, boolean rim) {
        texel("south", "body", 7, stepRow, false);
        if (rim) faces.add(new Face("north", "inner", new double[] {0, innerRow, 1, innerRow + 1}, 0, false, true));
        else texel("north", "inner", 0, innerRow, true);
    }

    private void element(String comment, double x0, double y0, double z0, double x1, double y1, double z1) {
        from = new double[] {x0, y0, z0};
        to = new double[] {x1, y1, z1};
        faces = new ArrayList<>();
        elements.add(new Element(comment, from, to, faces));
    }
    private void sides(String texture, int rowOffset, boolean glows) {
        for (String side : new String[] {"east", "west", "up", "down"}) along(side, texture, rowOffset, glows);
    }
    private void along(String side, String texture, int rowOffset, boolean glows) {
        double x0 = from[0], y0 = from[1], z0 = from[2] - rowOffset, x1 = to[0], y1 = to[1], z1 = to[2] - rowOffset;
        Face face = switch (side) {
            case "up" -> new Face(side, texture, new double[] {x0, z0, x1, z1}, 0, glows, false);
            case "down" -> new Face(side, texture, new double[] {x0, z1, x1, z0}, 0, glows, false);
            case "east" -> new Face(side, texture, new double[] {16 - y1, z0, 16 - y0, z1}, 90, glows, false);
            case "west" -> new Face(side, texture, new double[] {y0, z0, y1, z1}, 270, glows, false);
            default -> throw new IllegalArgumentException(side);
        };
        faces.add(face);
    }
    private void texel(String side, String texture, int u, int v, boolean glows) {
        faces.add(new Face(side, texture, new double[] {u, v, u + 1, v + 1}, 0, glows, false));
    }
    private void flat(String side, String texture, double u0, double v0, double u1, double v1, boolean glows) {
        faces.add(new Face(side, texture, new double[] {u0, v0, u1, v1}, 0, glows, false));
    }

    private String json(boolean lit) {
        String hot = lit ? "_lit" : "";
        var json = new StringBuilder();
        json.append("{\n");
        json.append("  \"__comment\": \"Written by tools/ThrusterModelMaker.java").append(lit ? ": the thruster firing, its bell and inside glowing" : "").append(".\",\n");
        json.append("  \"parent\": \"minecraft:block/block\",\n");
        json.append("  \"textures\": {\n");
        json.append("    \"particle\": \"beyondthecosmos:block/basic_thruster_plate\",\n");
        json.append("    \"body\": \"beyondthecosmos:block/basic_thruster_body").append(hot).append("\",\n");
        json.append("    \"inner\": \"beyondthecosmos:block/basic_thruster_inner").append(hot).append("\",\n");
        json.append("    \"throat\": \"beyondthecosmos:block/basic_thruster_throat").append(hot).append("\",\n");
        json.append("    \"plate\": \"beyondthecosmos:block/basic_thruster_plate\",\n");
        json.append("    \"back\": \"beyondthecosmos:block/basic_thruster_back\",\n");
        json.append("    \"pump\": \"beyondthecosmos:block/basic_thruster_pump\"\n");
        json.append("  },\n");
        json.append("  \"elements\": [\n");
        for (int i = 0; i < elements.size(); i++) {
            Element element = elements.get(i);
            json.append("    {\n");
            json.append("      \"__comment\": \"").append(element.comment()).append("\",\n");
            json.append("      \"from\": ").append(numbers(element.from())).append(", \"to\": ").append(numbers(element.to())).append(",\n");
            json.append("      \"faces\": {\n");
            for (int f = 0; f < element.faces().size(); f++) {
                Face face = element.faces().get(f);
                json.append("        \"").append(face.side()).append("\": { \"uv\": ").append(numbers(face.uv()));
                if (face.rotation() != 0) json.append(", \"rotation\": ").append(face.rotation());
                json.append(", \"texture\": \"#").append(face.texture()).append("\"");
                if (face.cull()) json.append(", \"cullface\": \"").append(face.side()).append("\"");
                if (lit && face.glows()) json.append(", \"neoforge_data\": { \"block_light\": 15, \"sky_light\": 15, \"ambient_occlusion\": false }");
                json.append(" }").append(f < element.faces().size() - 1 ? "," : "").append("\n");
            }
            json.append("      }\n");
            json.append("    }").append(i < elements.size() - 1 ? "," : "").append("\n");
        }
        json.append("  ]\n");
        json.append("}\n");
        return json.toString();
    }
    private static String numbers(double[] values) {
        var text = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            double v = values[i];
            text.append(v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%s", v));
            if (i < values.length - 1) text.append(", ");
        }
        return text.append("]").toString();
    }
}
