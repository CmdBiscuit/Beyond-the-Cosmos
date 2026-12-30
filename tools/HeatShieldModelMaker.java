import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Writes the heat shield's block models and blockstate. */
public final class HeatShieldModelMaker {
    private static final String NS = "beyondthecosmos";
    private static final String[] FACES = {"fresh", "scorched", "charred", "burnt", "spent"};
    private static final String[] ABLATOR = {"8", "6|7", "4|5", "2|3", "0|1"};
    private static final String[][] FACINGS = {{"north", "0", "0"}, {"south", "0", "180"}, {"east", "0", "90"}, {"west", "0", "270"},
            {"up", "270", "0"}, {"down", "90", "0"}};

    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : ".");
        File models = new File(root, "models/block"), items = new File(root, "models/item"), states = new File(root, "blockstates");
        for (File folder : new File[] {models, items, states}) folder.mkdirs();
        for (String face : FACES) write(new File(models, "heat_shield_" + face + ".json"), base(face));
        write(new File(models, "heat_shield_rim_top.json"), rim(new int[] {2, 14, -1}, new int[] {14, 16, 0}, "north", "up", "down"));
        write(new File(models, "heat_shield_rim_bottom.json"), rim(new int[] {2, 0, -1}, new int[] {14, 2, 0}, "north", "down", "up"));
        write(new File(models, "heat_shield_rim_left.json"), rim(new int[] {14, 2, -1}, new int[] {16, 14, 0}, "north", "east", "west"));
        write(new File(models, "heat_shield_rim_right.json"), rim(new int[] {0, 2, -1}, new int[] {2, 14, 0}, "north", "west", "east"));
        write(new File(models, "heat_shield_rim_top_left.json"), rim(new int[] {14, 14, -1}, new int[] {16, 16, 0}, "north", "up", "down", "east", "west"));
        write(new File(models, "heat_shield_rim_top_right.json"), rim(new int[] {0, 14, -1}, new int[] {2, 16, 0}, "north", "up", "down", "east", "west"));
        write(new File(models, "heat_shield_rim_bottom_left.json"), rim(new int[] {14, 0, -1}, new int[] {16, 2, 0}, "north", "up", "down", "east", "west"));
        write(new File(models, "heat_shield_rim_bottom_right.json"), rim(new int[] {0, 0, -1}, new int[] {2, 2, 0}, "north", "up", "down", "east", "west"));
        write(new File(items, "heat_shield.json"), "{\n  \"parent\": \"" + NS + ":block/heat_shield_fresh\"\n}\n");
        write(new File(states, "heat_shield.json"), blockstate());
    }

    private static String base(String face) {
        String t = NS + ":block/heat_shield_";
        return "{\n"
                + "  \"parent\": \"minecraft:block/block\",\n"
                + "  \"textures\": {\n"
                + "    \"particle\": \"" + t + face + "\",\n"
                + "    \"front\": \"" + t + face + "\",\n"
                + "    \"side\": \"" + t + "side\",\n"
                + "    \"back\": \"" + t + "back\"\n"
                + "  },\n"
                + "  \"elements\": [\n"
                + "    {\n"
                + "      \"from\": [0, 0, 0],\n"
                + "      \"to\": [16, 16, 16],\n"
                + "      \"faces\": {\n"
                + "        \"north\": {\"uv\": [0, 0, 16, 16], \"texture\": \"#front\", \"cullface\": \"north\"},\n"
                + "        \"south\": {\"uv\": [0, 0, 16, 16], \"texture\": \"#back\", \"cullface\": \"south\"},\n"
                + "        \"west\": {\"uv\": [0, 0, 16, 16], \"texture\": \"#side\", \"cullface\": \"west\"},\n"
                + "        \"east\": {\"uv\": [16, 0, 0, 16], \"texture\": \"#side\", \"cullface\": \"east\"},\n"
                + "        \"up\": {\"uv\": [0, 0, 16, 16], \"rotation\": 90, \"texture\": \"#side\", \"cullface\": \"up\"},\n"
                + "        \"down\": {\"uv\": [0, 0, 16, 16], \"rotation\": 270, \"texture\": \"#side\", \"cullface\": \"down\"}\n"
                + "      }\n"
                + "    }\n"
                + "  ]\n"
                + "}\n";
    }

    private static String rim(int[] from, int[] to, String... faces) {
        StringBuilder out = new StringBuilder("{\n  \"textures\": {\n    \"particle\": \"" + NS + ":block/heat_shield_rim\",\n    \"rim\": \"" + NS
                + ":block/heat_shield_rim\"\n  },\n  \"elements\": [\n    {\n      \"from\": [" + from[0] + ", " + from[1] + ", " + from[2]
                + "],\n      \"to\": [" + to[0] + ", " + to[1] + ", " + to[2] + "],\n      \"faces\": {\n");
        for (int k = 0; k < faces.length; k++)
            out.append("        \"").append(faces[k]).append("\": {\"texture\": \"#rim\"}").append(k < faces.length - 1 ? "," : "").append("\n");
        return out.append("      }\n    }\n  ]\n}\n").toString();
    }

    private static String blockstate() {
        List<String> parts = new ArrayList<>();
        for (String[] facing : FACINGS) {
            String turn = (facing[1].equals("0") ? "" : ", \"x\": " + facing[1]) + (facing[2].equals("0") ? "" : ", \"y\": " + facing[2]);
            for (int k = 0; k < FACES.length; k++)
                parts.add("    {\"when\": {\"facing\": \"" + facing[0] + "\", \"ablator\": \"" + ABLATOR[k] + "\"}, \"apply\": {\"model\": \"" + NS
                        + ":block/heat_shield_" + FACES[k] + "\"" + turn + "}}");
            for (String edge : new String[] {"top", "bottom", "left", "right"})
                parts.add("    {\"when\": {\"facing\": \"" + facing[0] + "\", \"" + edge + "\": \"false\"}, \"apply\": {\"model\": \"" + NS
                        + ":block/heat_shield_rim_" + edge + "\"" + turn + "}}");
            for (String[] corner : new String[][] {{"top", "left"}, {"top", "right"}, {"bottom", "left"}, {"bottom", "right"}})
                parts.add("    {\"when\": {\"OR\": [{\"facing\": \"" + facing[0] + "\", \"" + corner[0] + "\": \"false\"}, {\"facing\": \"" + facing[0]
                        + "\", \"" + corner[1] + "\": \"false\"}]}, \"apply\": {\"model\": \"" + NS + ":block/heat_shield_rim_" + corner[0] + "_" + corner[1]
                        + "\"" + turn + "}}");
        }
        return "{\n  \"multipart\": [\n" + String.join(",\n", parts) + "\n  ]\n}\n";
    }

    private static void write(File file, String text) throws Exception { Files.writeString(file.toPath(), text, StandardCharsets.UTF_8); }
}
