import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Writes the parachutes' block models, blockstates and item models. */
public final class ParachuteModelMaker {
    private record Kind(String id, int plate0, int plate1, int can0, int can1, int canFront, int cover0, int cover1, int coverFront,
                        int cap0, int cap1, int capFront, int face, int[] capUv) {}
    private static final Kind DROGUE = new Kind("drogue", 2, 14, 3, 13, 8, 4, 12, 6, 6, 10, 5, 8, new int[] {11, 1, 15, 5});
    private static final Kind MAIN = new Kind("main", 1, 15, 2, 14, 5, 3, 13, 3, 5, 11, 2, 10, new int[] {10, 0, 16, 6});
    private static final String[] STAGES = {"packed", "armed", "open", "cut", "torn"};

    public static void main(String[] args) throws Exception {
        File assets = new File(args.length > 0 ? args[0] : "assets");
        File models = new File(assets, "models/block"), items = new File(assets, "models/item"), states = new File(assets, "blockstates");
        for (File folder : new File[] {models, items, states}) folder.mkdirs();
        for (Kind kind : new Kind[] {DROGUE, MAIN}) {
            write(new File(models, kind.id + "_chute_base_closed.json"), base(kind, true));
            write(new File(models, kind.id + "_chute_base_open.json"), base(kind, false));
            write(new File(models, kind.id + "_chute_packed.json"), child(kind.id + "_chute_base_closed", "cover", kind.id + "_chute_cover"));
            write(new File(models, kind.id + "_chute_armed.json"), child(kind.id + "_chute_base_closed", "cover", kind.id + "_chute_cover_armed"));
            write(new File(models, kind.id + "_chute_open.json"), child(kind.id + "_chute_base_open", "mouth", "parachute_open"));
            write(new File(models, kind.id + "_chute_cut.json"), child(kind.id + "_chute_base_open", "mouth", "parachute_cut"));
            write(new File(models, kind.id + "_chute_torn.json"), child(kind.id + "_chute_base_open", "mouth", "parachute_torn"));
            write(new File(states, kind.id + "_chute.json"), blockstate(kind));
            write(new File(items, kind.id + "_chute.json"), "{\n  \"__comment\": \"In the inventory, packed, its cover toward the eye a little from above and to the side (the block model stands out north).\",\n"
                    + "  \"parent\": \"beyondthecosmos:block/" + kind.id + "_chute_packed\",\n"
                    + "  \"display\": {\n    \"gui\": { \"rotation\": [20, 200, 0], \"translation\": [0, 0, 0], \"scale\": [0.9, 0.9, 0.9] }\n  }\n}\n");
        }
    }

    private static String base(Kind k, boolean closed) {
        List<String> elements = new ArrayList<>();
        int p0 = k.plate0, p1 = k.plate1, c0 = k.can0, c1 = k.can1, depth = 14 - k.canFront;
        elements.add(box("mount plate", p0, p0, 14, p1, p1, 16,
                face("north", p0, p0, p1, p1, "plate", 0, null) + ",\n" + face("south", p0, p0, p1, p1, "plate", 0, "south") + ",\n"
                        + face("east", 0, p0, 2, p1, "plate", 0, null) + ",\n" + face("west", 0, p0, 2, p1, "plate", 0, null) + ",\n"
                        + face("up", p0, 0, p1, 2, "plate", 0, null) + ",\n" + face("down", p0, 0, p1, 2, "plate", 0, null)));
        elements.add(box("canister", c0, c0, k.canFront, c1, c1, 14,
                face("north", c0, c0, c1, c1, "mouth", 0, null) + ",\n" + sides(c0, c1, depth, "side")));
        if (closed) {
            int v0 = k.cover0, v1 = k.cover1, face = k.face;
            elements.add(box("cover", v0, v0, k.coverFront, v1, v1, k.canFront,
                    face("north", 0, 0, face, face, "cover", 0, null) + ",\n" + sidesAt(0, face, face, face + 2, "cover")));
            int a0 = k.cap0, a1 = k.cap1;
            int[] uv = k.capUv;
            elements.add(box("cap and its lamp", a0, a0, k.capFront, a1, a1, k.coverFront,
                    face("north", uv[0], uv[1], uv[2], uv[3], "cover", 0, null) + ",\n" + sidesAt(uv[0], uv[2], 6, 7, "cover")));
        }
        String textures = "    \"particle\": \"beyondthecosmos:block/" + k.id + "_chute_side\",\n"
                + "    \"plate\": \"beyondthecosmos:block/parachute_plate\",\n"
                + "    \"side\": \"beyondthecosmos:block/" + k.id + "_chute_side\",\n"
                + (closed ? "    \"mouth\": \"beyondthecosmos:block/parachute_open\",\n    \"cover\": \"beyondthecosmos:block/" + k.id + "_chute_cover\"\n"
                          : "    \"mouth\": \"beyondthecosmos:block/parachute_open\"\n");
        return "{\n  \"__comment\": \"The " + k.id + " chute, " + (closed ? "packed (its cover on)" : "opened (its mouth bare)")
                + ", standing out north from a hull to its south (the blockstates turn it). Written by tools/ParachuteModelMaker.java.\",\n"
                + "  \"parent\": \"minecraft:block/block\",\n  \"textures\": {\n" + textures + "  },\n  \"elements\": [\n" + String.join(",\n", elements) + "\n  ]\n}\n";
    }
    private static String sides(int from, int to, int depth, String texture) { return sidesAt(from, to, 0, depth, texture); }
    private static String sidesAt(int u0, int u1, int v0, int v1, String texture) {
        return face("up", u0, v0, u1, v1, texture, 0, null) + ",\n" + face("down", u0, v0, u1, v1, texture, 180, null) + ",\n"
                + face("east", u0, v0, u1, v1, texture, 90, null) + ",\n" + face("west", u0, v0, u1, v1, texture, 270, null);
    }
    private static String face(String side, int u0, int v0, int u1, int v1, String texture, int rotation, String cull) {
        return String.format(Locale.ROOT, "        \"%s\": { \"uv\": [%d, %d, %d, %d], \"texture\": \"#%s\"%s%s }", side, u0, v0, u1, v1, texture,
                rotation == 0 ? "" : ", \"rotation\": " + rotation, cull == null ? "" : ", \"cullface\": \"" + cull + "\"");
    }
    private static String box(String name, int x0, int y0, int z0, int x1, int y1, int z1, String faces) {
        return String.format(Locale.ROOT, "    { \"__comment\": \"%s\", \"from\": [%d, %d, %d], \"to\": [%d, %d, %d],\n      \"faces\": {\n%s\n      } }",
                name, x0, y0, z0, x1, y1, z1, faces);
    }
    private static String child(String parent, String variable, String texture) {
        return "{\n  \"parent\": \"beyondthecosmos:block/" + parent + "\",\n  \"textures\": { \"" + variable + "\": \"beyondthecosmos:block/" + texture + "\" }\n}\n";
    }
    private static String blockstate(Kind k) {
        String[][] turns = {{"north", ""}, {"east", ", \"y\": 90"}, {"south", ", \"y\": 180"}, {"west", ", \"y\": 270"}, {"down", ", \"x\": 90"}, {"up", ", \"x\": 270"}};
        List<String> variants = new ArrayList<>();
        for (String[] turn : turns) for (String stage : STAGES)
            variants.add(String.format(Locale.ROOT, "    \"facing=%s,stage=%s\": { \"model\": \"beyondthecosmos:block/%s_chute_%s\"%s }", turn[0], stage, k.id, stage, turn[1]));
        return "{\n  \"variants\": {\n" + String.join(",\n", variants) + "\n  }\n}\n";
    }
    private static void write(File file, String text) throws Exception { Files.writeString(file.toPath(), text, StandardCharsets.UTF_8); }
}
