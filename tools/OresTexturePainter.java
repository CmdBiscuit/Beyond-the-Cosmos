import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The art of the worlds' ores and what they make, reproducible. */
public final class OresTexturePainter {
    static Path assets, blockTex, itemTex;

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".");
        assets = root.resolve("src/main/resources/assets/beyondthecosmos");
        blockTex = assets.resolve("textures/block");
        itemTex = assets.resolve("textures/item");
        Files.createDirectories(itemTex);
        for (String dir : List.of("models/block", "models/item", "blockstates")) Files.createDirectories(assets.resolve(dir));
        hostedOres();
        ownOres();
        items();
        parts();
        Files.createDirectories(root.resolve("art"));
        sheet(root.resolve("art/ores-sheet.png"));
        System.out.println("Painted the ores (" + ORES.size() + "), the items (" + ITEMS.size() + ") and the parts, their models, and art/ores-sheet.png");
    }

    static int rgb(int r, int g, int b) { return 0xFF000000 | (r << 16) | (g << 8) | b; }
    static int rgba(int r, int g, int b, int a) { return (a << 24) | (r << 16) | (g << 8) | b; }
    static double hash(int x, int y, int z, int seed) {
        long h = x * 73856093L ^ y * 19349663L ^ z * 83492791L ^ seed * 2654435761L;
        h ^= h >>> 13; h *= 0x5bd1e995L; h ^= h >>> 15;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }
    static Map<Character, Integer> pal(Object... pairs) {
        var map = new LinkedHashMap<Character, Integer>();
        for (int i = 0; i < pairs.length; i += 2) map.put((Character) pairs[i], (Integer) pairs[i + 1]);
        return map;
    }

    record Ore(String name, String host, Map<Character, Integer> palette, String[][] grains, int perTile) {}
    static final List<Ore> ORES = new ArrayList<>();

    static final String[][] TABLETS = {
            {"om", "hm", "oo"}, {"omh", "ooo"}, {"oh", "om"}, {"ohm", "omm", "oo."}};
    static final String[][] CUBES = {
            {"hl", "lm"}, {".h.", "hlm", ".m."}, {"hlm", "lmo"}, {"hm", "mo"}};
    static final String[][] FLAKES = {
            {"ohs", "om."}, {"osh"}, {"o", "h", "s"}, {"oh.", ".ms"}};
    static final String[][] SHARDS = {
            {".h", "hl", "m."}, {"hlm"}, {"h.", "lh", ".m"}, {"lh", "ml"}};
    static final String[][] GLITTER = {
            {"xs", ".x"}, {"sx", "xh"}, {"xh.", ".sx"}, {".x.", "xsx", ".h."}};
    static final String[][] BLOBS = {
            {"mh", "dm"}, {"dmh", "ddm"}, {".m.", "dhm", ".d."}, {"mm", "dm", "d."}};
    static final String[][] PRISMS = {
            {"hl", "mo"}, {"hlm", "mmo"}, {".h.", "hlm", "mmo"}, {"hm", "lm", "mo"}};
    static final String[][] OCTAHEDRA = {
            {".h.", "hmo", ".o."}, {"hm", "mo"}, {".hm", "hmo", "mo."}, {"h.", "mo"}};

    static void hostedOres() throws IOException {
        ORES.add(new Ore("ilmenite_ore", "mare_basalt",
                pal('o', rgb(10, 10, 14), 'm', rgb(60, 70, 92), 'h', rgb(162, 182, 214)), TABLETS, 8));
        ORES.add(new Ore("perchlorate_crust", "martian_stone",
                pal('o', rgb(186, 172, 160), 'm', rgb(222, 214, 204), 'l', rgb(240, 236, 228), 'h', rgb(253, 251, 246)), CUBES, 7));
        ORES.add(new Ore("metal_frost", "venusian_tessera",
                pal('o', rgb(64, 66, 76), 'm', rgb(150, 155, 166), 'l', rgb(198, 202, 212), 'h', rgb(236, 240, 246)), CUBES, 8));
        ORES.add(new Ore("graphite_ore", "mercurian_rock",
                pal('o', rgb(8, 8, 10), 'm', rgb(50, 50, 58), 'h', rgb(132, 134, 146), 's', rgb(206, 208, 220)), FLAKES, 9));
        ORES.add(new Ore("oxygen_frost", "hard_ice",
                pal('m', rgb(84, 136, 206), 'l', rgb(132, 180, 236), 'h', rgb(196, 226, 252)), SHARDS, 8));
        ORES.add(new Ore("silica_frost", "ice_regolith",
                pal('h', rgb(214, 230, 255), 's', rgb(255, 255, 255), 'x', rgb(132, 138, 156)), GLITTER, 10));
        ORES.add(new Ore("tholin_crust", "cassini_dust",
                pal('d', rgb(78, 34, 18), 'm', rgb(122, 58, 30), 'h', rgb(168, 92, 50)), BLOBS, 8));
        ORES.add(new Ore("forsterite_ore", "ionian_basalt",
                pal('o', rgb(40, 58, 18), 'm', rgb(104, 142, 38), 'l', rgb(156, 196, 64), 'h', rgb(214, 236, 130)), PRISMS, 8));
        ORES.add(new Ore("salt_crust", "stained_ice",
                pal('o', rgb(196, 186, 170), 'm', rgb(228, 222, 210), 'l', rgb(244, 240, 232), 'h', rgb(255, 255, 252)), CUBES, 8));
        ORES.add(new Ore("magnetite_ore", "dark_regolith",
                pal('o', rgb(10, 10, 14), 'm', rgb(46, 50, 60), 'h', rgb(150, 162, 190)), OCTAHEDRA, 9));
        ORES.add(new Ore("deuterium_ice", "dirty_ice",
                pal('m', rgb(118, 118, 200), 'l', rgb(164, 162, 236), 'h', rgb(218, 214, 255)), SHARDS, 8));
        ORES.add(new Ore("hydrocarbon_crust", "tholin_mud",
                pal('d', rgb(150, 104, 28), 'm', rgb(212, 162, 60), 'h', rgb(246, 214, 128)), BLOBS, 8));
        for (Ore ore : ORES) {
            for (int v = 0; v < 4; v++) {
                BufferedImage stone = ImageIO.read(blockTex.resolve(variantName(ore.host, v) + ".png").toFile());
                BufferedImage image = copy(stone);
                lay(image, ore, v);
                if (ore.name.equals("metal_frost")) glints(image, v);
                ImageIO.write(image, "png", blockTex.resolve(variantName(ore.name, v) + ".png").toFile());
            }
            cubeModels(ore.name);
        }
    }

    static void lay(BufferedImage image, Ore ore, int variant) {
        boolean[][] used = new boolean[16][16];
        int seed = ore.name.hashCode() + variant * 7919, placed = 0;
        for (int attempt = 0; attempt < 220 && placed < ore.perTile; attempt++) {
            String[] grain = ore.grains[(int) (hash(attempt, variant, 1, seed) * ore.grains.length)];
            int gh = grain.length, gw = grain[0].length();
            int x0 = 2 + (int) (hash(attempt, variant, 2, seed) * (13 - gw)), y0 = 2 + (int) (hash(attempt, variant, 3, seed) * (13 - gh));
            boolean clear = true;
            for (int y = -1; y <= gh && clear; y++) for (int x = -1; x <= gw && clear; x++) {
                int px = x0 + x, py = y0 + y;
                if (px < 1 || py < 1 || px > 14 || py > 14) { if (x >= 0 && y >= 0 && x < gw && y < gh) clear = false; continue; }
                if (used[py][px]) clear = false;
            }
            if (!clear) continue;
            for (int y = 0; y < gh; y++) for (int x = 0; x < gw; x++) {
                char c = grain[y].charAt(x);
                if (c == '.') continue;
                Integer colour = ore.palette.get(c);
                if (colour == null) throw new IllegalStateException(ore.name + ": no colour for " + c);
                int px = x0 + x, py = y0 + y;
                if (px < 1 || py < 1 || px > 14 || py > 14) throw new IllegalStateException(ore.name + " grain on the edge");
                image.setRGB(px, py, colour);
                used[py][px] = true;
            }
            placed++;
        }
    }
    static void glints(BufferedImage image, int variant) {
        int[] colours = {rgb(226, 170, 214), rgb(160, 204, 240), rgb(232, 210, 150)};
        for (int k = 0; k < 3; k++) {
            int x = 2 + (int) (hash(k, variant, 5, 77) * 12), y = 2 + (int) (hash(k, variant, 6, 77) * 12);
            int c = image.getRGB(x, y) & 0xFFFFFF;
            if (((c >> 16) & 255) > 180) image.setRGB(x, y, colours[k]);
        }
    }

    record Own(String name, int[][] tones, Map<Character, Integer> grainPalette, String[][] grains, int perTile, String texture) {}
    static final List<Own> OWN = new ArrayList<>();

    static void ownOres() throws IOException {
        OWN.add(new Own("meteoric_iron", new int[][] {{30, 24, 22}, {44, 36, 32}, {58, 48, 42}, {74, 62, 54}, {92, 80, 70}},
                pal('o', rgb(70, 66, 62), 'm', rgb(150, 146, 140), 'h', rgb(206, 202, 196), 's', rgb(240, 238, 232)), FLAKES, 6, "pitted"));
        OWN.add(new Own("iridium_ore", new int[][] {{58, 54, 50}, {74, 70, 64}, {90, 86, 80}, {108, 102, 96}, {126, 120, 112}},
                pal('o', rgb(96, 94, 90), 'm', rgb(196, 196, 190), 'l', rgb(226, 226, 220), 'h', rgb(255, 255, 248)), CUBES, 6, "rock"));
        OWN.add(new Own("ammonia_ice", new int[][] {{196, 202, 206}, {210, 216, 220}, {224, 228, 232}, {236, 240, 242}, {248, 250, 252}},
                pal('m', rgb(132, 160, 186), 'l', rgb(186, 210, 230), 'h', rgb(255, 255, 255)), SHARDS, 7, "ice"));
        OWN.add(new Own("sulphur_crystals", new int[][] {{186, 192, 198}, {202, 208, 212}, {216, 220, 224}, {228, 232, 234}, {240, 242, 244}},
                pal('o', rgb(150, 116, 12), 'm', rgb(222, 190, 34), 'l', rgb(246, 222, 70), 'h', rgb(255, 246, 150)), CUBES, 8, "ice"));
        OWN.add(new Own("helium3_frost", new int[][] {{46, 92, 150}, {58, 108, 168}, {72, 124, 184}, {88, 142, 200}, {106, 160, 214}},
                pal('m', rgb(150, 200, 250), 'l', rgb(196, 232, 255), 'h', rgb(244, 255, 255)), SHARDS, 9, "ice"));
        for (Own own : OWN) {
            for (int v = 0; v < 4; v++) {
                var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image.setRGB(x, y, ownPixel(own, x, y, v));
                lay(image, new Ore(own.name, "", own.grainPalette, own.grains, own.perTile), v);
                ImageIO.write(image, "png", blockTex.resolve(variantName(own.name, v) + ".png").toFile());
            }
            cubeModels(own.name);
        }
    }
    static int ownPixel(Own own, int x, int y, int variant) {
        int seed = own.name.hashCode();
        int level;
        if (x == 0 || x == 15 || y == 0 || y == 15) {
            int along = x == 0 || x == 15 ? y : x;
            along = Math.min(along, 15 - along);
            double edge = hash(along, 7, 0, seed);
            level = edge < 0.12 ? 0 : edge < 0.32 ? 1 : edge < 0.68 ? 2 : edge < 0.9 ? 3 : 4;
        } else {
            double grain = hash(x, y, variant, seed), cluster = hash(x / 2, y / 2, variant, seed + 59), detail = hash((x + 1) / 2, (y + 1) / 2, variant, seed + 83);
            double value = switch (own.texture) {
                case "pitted" -> cluster * 0.4 + grain * 0.45 + detail * 0.15;
                case "ice" -> cluster * 0.5 + detail * 0.3 + grain * 0.2;
                default -> cluster * 0.45 + detail * 0.25 + grain * 0.3;
            };
            level = value < 0.22 ? 0 : value < 0.42 ? 1 : value < 0.62 ? 2 : value < 0.82 ? 3 : 4;
            if (own.texture.equals("pitted") && hash(x, y, variant, seed + 5) > 0.93) level = 0;
        }
        int[] c = own.tones[level];
        return rgb(c[0], c[1], c[2]);
    }

    record Item(String name, String[] grid, Map<Character, Integer> palette) {}
    static final List<Item> ITEMS = new ArrayList<>();

    static final String[] INGOT = {
            "................",
            "................",
            "................",
            "................",
            "......oooooooo..",
            ".....ohhhhhhlo..",
            "....ohllllllldo.",
            "...ohllllllldmo.",
            "..oooooooooodmo.",
            "..ohmmmmmmmodmo.",
            "..ommmmmmmmodo..",
            "..ommmmmmmmoo...",
            "..oddddddddo....",
            "...oooooooo.....",
            "................",
            "................"};
    static final String[] RAW = {
            "................",
            "................",
            "................",
            "......ooo.......",
            "....oolmmoo.....",
            "...olhhmmmdo....",
            "..olhmmmmmddoo..",
            "..ommmsmmmmddo..",
            ".ommmmmmmdmmdo..",
            ".odmmmmmmmmddo..",
            ".oddmmmsmmdddo..",
            "..odddmmmddddo..",
            "...ooddddddoo...",
            ".....oooooo.....",
            "................",
            "................"};
    static final String[] CRYSTALS = {
            "................",
            "................",
            ".........o......",
            "........olo.....",
            "....o...olho....",
            "...olo.olmlo....",
            "...ohlo.ohmlo...",
            "..olhmo.olmmo...",
            "..ohmmlo.ohmdo..",
            "..olmmdoolmmdo..",
            "...ohmdoohmddo..",
            "...olmdolmmdo...",
            "....oddoddddo...",
            "....ooooooooo...",
            "................",
            "................"};
    static final String[] HEAP = {
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            ".......oo.......",
            ".....oohloo.....",
            "....ohlmmmlo....",
            "...ohmmsmmmdo...",
            "..olmmmmmsmmdo..",
            "..ohmsmmmmmmddo.",
            ".ommmmmmsmmmddo.",
            ".oddmmmmmmmdddo.",
            "..ooooooooooooo.",
            "................"};
    static final String[] SPOOL = {
            "................",
            "................",
            "................",
            "................",
            "...oooooooooo...",
            "..oxdxdxdxdxoho.",
            ".oxdxdxdxdxdohlo",
            ".odxdxdxdxdxolmo",
            ".oxdxdxdxdxdolmo",
            ".odxdxdxdxdxohlo",
            "..oxdxdxdxdxoho.",
            "...oooooooooo...",
            "................",
            "................",
            "................",
            "................"};
    static final String[] SLAB = {
            "................",
            "................",
            "................",
            "....oooooooo....",
            "...ohhhhhhhlo...",
            "..ohhhhhhhhllo..",
            "..oooooooooolo..",
            "..ommmmmmmmolo..",
            "..ommsmmmmmolo..",
            "..ommmmmmsmolo..",
            "..ommmmmmmmoo...",
            "..ommmsmmmmo....",
            "..oooooooooo....",
            "................",
            "................",
            "................"};
    static final String[] JAR = {
            "................",
            "......oooo......",
            ".....ollllo.....",
            "......oooo......",
            ".....orrrro.....",
            "....orrhrrro....",
            "....orhhrrro....",
            "....orhrrrro....",
            "....orrrrrro....",
            "....orrrrrdo....",
            "....orrrrddo....",
            ".....oooooo.....",
            "................",
            "................",
            "................",
            "................"};
    static final String[] CANDLE = {
            "................",
            "......oooo......",
            ".....orrcco.....",
            "......oooo......",
            ".....ohmmdo.....",
            ".....ohmmdo.....",
            ".....owwwwo.....",
            ".....obbbbo.....",
            ".....owwwwo.....",
            ".....ohmmdo.....",
            ".....ohmmdo.....",
            ".....ohmmdo.....",
            ".....ohmmdo.....",
            "......oooo......",
            "................",
            "................"};
    static final String[] SCANNER = {
            "............o...",
            "............l...",
            "............o...",
            "...ooooooooooo..",
            "..ommmmmmmmmmmo.",
            "..omkkkkkkkkkmo.",
            "..omkggsggggkmo.",
            "..omkggggsggkmo.",
            "..omkgggggggkmo.",
            "..omkkkkkkkkkmo.",
            "..ommmmmmmmmmmo.",
            "..omrmymmmbbmmo.",
            "..ommmmmmmmmmmo.",
            "..odddddddddddo.",
            "...ooooooooooo..",
            "................"};
    static final String[] TANKS = {
            "................",
            "....oo.....oo...",
            "...ohho...ohho..",
            "...oooo...oooo..",
            "..ohmmdo.ohmmdo.",
            "..ohmmdo.ohmmdo.",
            "..osssso.osssso.",
            "..ohmmdo.ohmmdo.",
            "..ohmmdo.ohmmdo.",
            "..ohmmdo.ohmmdo.",
            "..osssso.osssso.",
            "..ohmmdo.ohmmdo.",
            "..ohmmdo.ohmmdo.",
            "...oooo...oooo..",
            "................",
            "................"};
    static final String[] BLUEPRINT = {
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
    static final String[] CANISTER = {
            "................",
            ".......oo.......",
            "......ovvo......",
            ".......oo.......",
            ".....oooooo.....",
            "....ohmmmmdo....",
            "....ohmmmmdo....",
            "....obbbbbbo....",
            "....ohmmmmdo....",
            "....ohmmmmdo....",
            "....ohmmmmdo....",
            "....obbbbbbo....",
            "....ohmmmmdo....",
            "....ohmmmmdo....",
            ".....oooooo.....",
            "................"};
    static final String[] LINER = {
            "................",
            "................",
            "..oooooooooooo..",
            "..ohhshhshhsho..",
            "..ohhshhshhsho..",
            "..osssssssssso..",
            "..ohhshhshhsho..",
            "..ohhshhshhsho..",
            "..osssssssssso..",
            "..ohhshhshhsho..",
            "..ohhshhshhsho..",
            "..osssssssssso..",
            "..ommsmmsmmsmo..",
            "..oooooooooooo..",
            "................",
            "................"};
    static final String[] KIT = {
            "................",
            ".....o....o.....",
            ".....m....m.....",
            ".....m....m.....",
            "...oomoooomoo...",
            "...ogmggggmgo...",
            "...owmwbbwmwo...",
            "...owmbwwbmwo...",
            "...owmwwwwmwo...",
            "...owwwbwwwwo...",
            "...owwwwwwwwo...",
            "..oooooooooooo..",
            "..odrdddddyddo..",
            "..oooooooooooo..",
            "................",
            "................"};
    static final String[] PACK = {
            "................",
            "....oooooooo....",
            "...ohhhhhhhdo...",
            "...ohmmmmmmdo...",
            "...ohmoooomdo...",
            "...ohmoccomdo...",
            "...ohmoccomdo...",
            "...ohmoooomdo...",
            "...ohmmmmmmdo...",
            "...obbbbbbbbo...",
            "...ohmmmmmmdo...",
            "...ohmmmmmmdo...",
            "...oddddddddo...",
            "....o.o..o.o....",
            "....n.n..n.n....",
            "................"};
    static final String[] BOOTS = {
            "................",
            "................",
            "................",
            "..oooo...oooo...",
            "..ohwo...ohwo...",
            "..ohwo...ohwo...",
            "..ohbo...ohbo...",
            "..ohwo...ohwo...",
            "..ohwwo..ohwwo..",
            "..ohwwwo.ohwwwo.",
            "..ohwwwo.ohwwwo.",
            "..okkkko.okkkko.",
            "..oiiiio.oiiiio.",
            "..oooooo.oooooo.",
            "................",
            "................"};
    static final Map<String, String[]> DRAWINGS = new LinkedHashMap<>();
    static {
        DRAWINGS.put("medium_thruster", new String[] {"..wwww..", "..w..w..", "...ww...", "..w..w..", ".w....w.", "wwwwwwww"});
        DRAWINGS.put("solid_rocket_booster", new String[] {"...ww...", "..w..w..", "..w..w..", "..w..w..", "..wwww..", ".w....w."});
        DRAWINGS.put("pressure_hull", new String[] {"wwwwwwww", "w.w..w.w", "wwwwwwww", "w..w.w.w", "wwwwwwww", "........"});
        DRAWINGS.put("carbon_heat_shield", new String[] {".ww..ww.", "w..ww..w", ".ww..ww.", "w..ww..w", ".ww..ww.", "........"});
        DRAWINGS.put("heavy_thruster", new String[] {".wwwwww.", ".w....w.", "..wwww..", ".w....w.", "w......w", "wwwwwwww"});
        DRAWINGS.put("fusion_torch", new String[] {"..wwww..", ".w.ww.w.", "w..ww..w", ".w.ww.w.", "..wwww..", "...ww..."});
        DRAWINGS.put("heat_liner", new String[] {"..w..w..", ".wwwwww.", "w.w..w.w", "w.w..w.w", "w.wwww.w", ".wwwwww."});
        DRAWINGS.put("electrolysis_kit", new String[] {".w....w.", ".w....w.", "wwwwwwww", "w.w..w.w", "w......w", "wwwwwwww"});
        DRAWINGS.put("magnetic_boots", new String[] {"ww......", "ww...w.w", "ww...w.w", "wwww.w.w", "wwww.www", "........"});
        DRAWINGS.put("fusion_pack", new String[] {"...ww...", "w.wwww.w", ".w.ww.w.", ".w.ww.w.", "w.wwww.w", "...ww..."});
        DRAWINGS.put("landing_airbags", new String[] {".ww..ww.", "w..ww..w", "w..ww..w", ".wwwwww.", "w..ww..w", ".ww..ww."});
    }

    static void items() throws IOException {
        ITEMS.add(new Item("titanium_ingot", INGOT, pal('o', rgb(46, 50, 58), 'd', rgb(98, 106, 118), 'm', rgb(146, 154, 166), 'l', rgb(190, 198, 208), 'h', rgb(232, 238, 244))));
        ITEMS.add(new Item("lead_ingot", INGOT, pal('o', rgb(30, 32, 40), 'd', rgb(70, 74, 88), 'm', rgb(102, 108, 124), 'l', rgb(136, 142, 160), 'h', rgb(176, 182, 198))));
        ITEMS.add(new Item("iridium_ingot", INGOT, pal('o', rgb(66, 66, 60), 'd', rgb(146, 146, 138), 'm', rgb(196, 196, 188), 'l', rgb(228, 228, 220), 'h', rgb(253, 253, 248))));
        ITEMS.add(new Item("superalloy_ingot", INGOT, pal('o', rgb(48, 40, 30), 'd', rgb(112, 96, 74), 'm', rgb(158, 142, 118), 'l', rgb(198, 184, 158), 'h', rgb(236, 226, 204))));
        ITEMS.add(new Item("raw_ilmenite", RAW, pal('o', rgb(12, 12, 16), 'd', rgb(30, 32, 38), 'm', rgb(50, 54, 64), 'l', rgb(82, 90, 104), 'h', rgb(118, 130, 148), 's', rgb(186, 198, 220))));
        ITEMS.add(new Item("raw_galena", RAW, pal('o', rgb(36, 38, 46), 'd', rgb(78, 82, 96), 'm', rgb(116, 120, 134), 'l', rgb(156, 160, 172), 'h', rgb(196, 200, 210), 's', rgb(230, 186, 220))));
        ITEMS.add(new Item("raw_iridium", RAW, pal('o', rgb(60, 58, 52), 'd', rgb(118, 116, 108), 'm', rgb(160, 158, 150), 'l', rgb(198, 196, 188), 'h', rgb(232, 230, 222), 's', rgb(255, 255, 240))));
        ITEMS.add(new Item("graphite", RAW, pal('o', rgb(8, 8, 10), 'd', rgb(26, 26, 30), 'm', rgb(44, 44, 50), 'l', rgb(68, 70, 76), 'h', rgb(104, 106, 114), 's', rgb(168, 170, 180))));
        ITEMS.add(new Item("tholin", RAW, pal('o', rgb(36, 16, 8), 'd', rgb(72, 32, 18), 'm', rgb(104, 50, 28), 'l', rgb(136, 70, 40), 'h', rgb(168, 98, 58), 's', rgb(52, 24, 14))));
        ITEMS.add(new Item("ammonia_crystal", CRYSTALS, pal('o', rgb(140, 152, 164), 'd', rgb(192, 200, 210), 'm', rgb(220, 226, 232), 'l', rgb(238, 242, 246), 'h', rgb(255, 255, 255))));
        ITEMS.add(new Item("sulphur", CRYSTALS, pal('o', rgb(118, 92, 8), 'd', rgb(194, 160, 22), 'm', rgb(230, 204, 44), 'l', rgb(248, 230, 92), 'h', rgb(255, 250, 168))));
        ITEMS.add(new Item("frozen_oxygen", CRYSTALS, pal('o', rgb(46, 84, 144), 'd', rgb(86, 136, 202), 'm', rgb(128, 178, 234), 'l', rgb(174, 210, 248), 'h', rgb(228, 244, 255))));
        ITEMS.add(new Item("helium3", CRYSTALS, pal('o', rgb(56, 64, 136), 'd', rgb(98, 128, 218), 'm', rgb(140, 190, 250), 'l', rgb(190, 230, 255), 'h', rgb(242, 255, 255))));
        ITEMS.add(new Item("perchlorate", HEAP, pal('o', rgb(168, 158, 148), 'd', rgb(208, 202, 194), 'm', rgb(230, 226, 220), 'l', rgb(243, 241, 237), 'h', rgb(255, 255, 252), 's', rgb(200, 186, 176))));
        ITEMS.add(new Item("silica", HEAP, pal('o', rgb(138, 140, 148), 'd', rgb(188, 190, 198), 'm', rgb(212, 214, 222), 'l', rgb(232, 232, 238), 'h', rgb(250, 250, 255), 's', rgb(255, 255, 255))));
        ITEMS.add(new Item("carbon_fibre", SPOOL, pal('o', rgb(6, 6, 8), 'd', rgb(28, 28, 32), 'x', rgb(54, 54, 60), 'h', rgb(122, 122, 130), 'l', rgb(92, 92, 100), 'm', rgb(62, 62, 68))));
        ITEMS.add(new Item("aerogel", SLAB, pal('o', rgba(110, 140, 180, 230), 'm', rgba(168, 198, 234, 150), 'l', rgba(146, 178, 218, 170), 'h', rgba(212, 232, 250, 190), 's', rgba(244, 250, 255, 230))));
        ITEMS.add(new Item("tholin_resin", JAR, pal('o', rgb(40, 24, 14), 'l', rgb(150, 110, 70), 'r', rgb(160, 82, 28), 'h', rgb(232, 150, 62), 'd', rgb(110, 54, 20))));
        ITEMS.add(new Item("oxygen_candle", CANDLE, pal('o', rgb(34, 36, 42), 'r', rgb(206, 64, 44), 'c', rgb(150, 36, 28), 'h', rgb(212, 218, 226), 'm', rgb(160, 166, 176), 'd', rgb(104, 110, 120), 'w', rgb(236, 236, 232), 'b', rgb(58, 120, 200))));
        ITEMS.add(new Item("survey_scanner", SCANNER, pal('o', rgb(30, 30, 34), 'l', rgb(206, 60, 50), 'm', rgb(178, 132, 52), 'd', rgb(120, 86, 30), 'k', rgb(20, 22, 20), 'g', rgb(38, 92, 54), 's', rgb(150, 250, 170), 'r', rgb(220, 60, 50), 'y', rgb(240, 200, 60), 'b', rgb(80, 140, 230))));
        ITEMS.add(new Item("titanium_tanks", TANKS, pal('o', rgb(40, 44, 52), 'h', rgb(226, 232, 240), 'm', rgb(170, 178, 190), 'd', rgb(112, 120, 134), 's', rgb(60, 66, 76))));
        ITEMS.add(new Item("cryogenic_tanks", TANKS, pal('o', rgb(36, 56, 86), 'h', rgb(236, 248, 255), 'm', rgb(176, 214, 244), 'd', rgb(112, 160, 210), 's', rgb(40, 70, 120))));
        ITEMS.add(new Item("raw_forsterite", RAW, pal('o', rgb(30, 40, 12), 'd', rgb(64, 88, 24), 'm', rgb(100, 134, 36), 'l', rgb(140, 176, 56), 'h', rgb(186, 216, 100), 's', rgb(230, 246, 160))));
        ITEMS.add(new Item("forsterite_ceramic", SLAB, pal('o', rgb(90, 96, 80), 'h', rgb(244, 246, 232), 'l', rgb(214, 220, 196), 'm', rgb(226, 232, 212), 's', rgb(156, 186, 110))));
        ITEMS.add(new Item("epsomite", CRYSTALS, pal('o', rgb(150, 146, 138), 'd', rgb(200, 196, 188), 'm', rgb(226, 224, 218), 'l', rgb(242, 240, 236), 'h', rgb(255, 255, 255))));
        ITEMS.add(new Item("magnesium_ingot", INGOT, pal('o', rgb(70, 74, 80), 'd', rgb(150, 156, 164), 'm', rgb(196, 200, 208), 'l', rgb(226, 230, 236), 'h', rgb(250, 252, 255))));
        ITEMS.add(new Item("raw_magnetite", RAW, pal('o', rgb(8, 8, 12), 'd', rgb(24, 26, 32), 'm', rgb(42, 46, 56), 'l', rgb(70, 78, 96), 'h', rgb(112, 124, 150), 's', rgb(176, 190, 220))));
        ITEMS.add(new Item("magnetic_iron_ingot", INGOT, pal('o', rgb(24, 26, 34), 'd', rgb(60, 66, 82), 'm', rgb(92, 100, 122), 'l', rgb(130, 140, 168), 'h', rgb(178, 192, 224))));
        ITEMS.add(new Item("heavy_ice", CRYSTALS, pal('o', rgb(70, 76, 140), 'd', rgb(120, 128, 200), 'm', rgb(164, 170, 232), 'l', rgb(200, 204, 248), 'h', rgb(240, 240, 255))));
        ITEMS.add(new Item("deuterium", CANISTER, pal('o', rgb(36, 34, 50), 'v', rgb(150, 154, 164), 'h', rgb(244, 244, 250), 'm', rgb(206, 206, 220), 'd', rgb(150, 150, 172), 'b', rgb(128, 92, 220))));
        ITEMS.add(new Item("hydrocarbon_wax", HEAP, pal('o', rgb(110, 76, 18), 'd', rgb(170, 122, 36), 'm', rgb(212, 164, 66), 'l', rgb(236, 196, 108), 'h', rgb(252, 228, 160), 's', rgb(190, 138, 48))));
        ITEMS.add(new Item("plastic_sheet", SLAB, pal('o', rgb(120, 116, 104), 'h', rgb(252, 250, 240), 'l', rgb(232, 228, 212), 'm', rgb(242, 238, 224), 's', rgb(222, 214, 192))));
        ITEMS.add(new Item("heat_liner", LINER, pal('o', rgb(60, 50, 36), 'h', rgb(236, 240, 220), 's', rgb(196, 160, 70), 'm', rgb(196, 204, 176))));
        ITEMS.add(new Item("electrolysis_kit", KIT, pal('o', rgb(40, 44, 50), 'm', rgb(210, 214, 222), 'g', rgb(200, 226, 240), 'w', rgb(60, 120, 210), 'b', rgb(220, 240, 255),
                'd', rgb(96, 100, 110), 'r', rgb(220, 60, 50), 'y', rgb(240, 200, 60))));
        ITEMS.add(new Item("fusion_pack", PACK, pal('o', rgb(34, 30, 44), 'h', rgb(226, 224, 236), 'm', rgb(176, 172, 192), 'd', rgb(110, 104, 130), 'c', rgb(222, 180, 255),
                'b', rgb(130, 90, 220), 'n', rgb(170, 120, 255))));
        ITEMS.add(new Item("magnetic_boots", BOOTS, pal('o', rgb(40, 44, 52), 'h', rgb(255, 255, 255), 'w', rgb(214, 220, 228), 'b', rgb(70, 110, 200), 'k', rgb(36, 38, 46), 'i', rgb(140, 150, 176))));
        var paper = pal('o', rgb(20, 36, 78), 'b', rgb(46, 84, 168), 'w', rgb(214, 232, 255), 'd', rgb(30, 56, 120), 'p', rgb(52, 94, 182));
        for (var entry : DRAWINGS.entrySet()) {
            String[] grid = BLUEPRINT.clone();
            String[] drawing = entry.getValue();
            for (int y = 0; y < 6; y++) {
                char[] row = grid[5 + y].toCharArray();
                for (int x = 0; x < 8; x++) row[4 + x] = drawing[y].charAt(x) == 'w' ? 'w' : 'p';
                grid[5 + y] = new String(row);
            }
            ITEMS.add(new Item("blueprint_" + entry.getKey(), grid, paper));
        }
        for (Item item : ITEMS) {
            if (item.grid.length != 16) throw new IllegalStateException(item.name + ": " + item.grid.length + " rows");
            var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 16; y++) {
                if (item.grid[y].length() != 16) throw new IllegalStateException(item.name + " row " + y + " is " + item.grid[y].length() + " long");
                for (int x = 0; x < 16; x++) {
                    char c = item.grid[y].charAt(x);
                    Integer colour = item.palette.get(c);
                    if (colour == null) {
                        if (c != '.') throw new IllegalStateException(item.name + ": no colour for '" + c + "'");
                        continue;
                    }
                    image.setRGB(x, y, colour);
                }
            }
            ImageIO.write(image, "png", itemTex.resolve(item.name + ".png").toFile());
            write(assets.resolve("models/item/" + item.name + ".json"),
                    "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": {\n    \"layer0\": \"beyondthecosmos:item/" + item.name + "\"\n  }\n}\n");
        }
    }

    static final String[] HULL = {
            "oooooooooooooooo",
            "ohmmmmmmmmmmmmdo",
            "omrmmmmmmmmmmrdo",
            "ommmmmmmmmmmmmdo",
            "ommmmllmmmmmmmdo",
            "ommmllmmmmmmmmdo",
            "ommmmmmmmmmmmmdo",
            "odddddddddddddoo",
            "ohmmmmmmmmmmmmdo",
            "ommmmmmmmmmmmmdo",
            "ommmmmmmmllmmmdo",
            "ommmmmmmmmllmmdo",
            "ommmmmmmmmmmmmdo",
            "omrmmmmmmmmmmrdo",
            "omddddddddddddoo",
            "oooooooooooooooo"};
    static final String[] AEROGEL = {
            "ffffffffffffffff",
            "fhhaaaaaaaaaaaaf",
            "fhaaaaasaaaaaaaf",
            "faaaaaaaaaaaaaaf",
            "faaasaaaaaaaaaaf",
            "faaaaaaaaaasaaaf",
            "faaaaaaaaaaaaaaf",
            "faaaaaaasaaaaaaf",
            "faaaaaaaaaaaaaaf",
            "faasaaaaaaaaaaaf",
            "faaaaaaaaaaasaaf",
            "faaaaaaaaaaaaaaf",
            "faaaaaasaaaaaaaf",
            "faaaaaaaaaaaaaaf",
            "faaaaaaaaaaaaaaf",
            "ffffffffffffffff"};
    static final String[] STRUT = {
            "oooooooooooooooo",
            "ohhhhhhhhhhhhhdo",
            "ohmmmmmmmmmmmmdo",
            "ohmmmmmmmmmmmmdo",
            "ohmmmmmmmmmmmmdo",
            "ohmmmmmmmmmmmmdo",
            "odddddddddddddoo",
            "okkkkkkkkkkkkkko",
            "ossssssssssssssss".substring(0, 16),
            "okkkkkkkkkkkkkko",
            "ohmmmmmmmmmmmmdo",
            "ohmmmmmmmmmmmmdo",
            "ohmmmmmmmmmmmmdo",
            "ohmmmmmmmmmmmmdo",
            "odddddddddddddoo",
            "oooooooooooooooo"};
    static final String[] PAD = {
            "oooooooooooooooo",
            "ohhhhhhhhhhhhhdo",
            "ohmmmmmmmmmmmmdo",
            "ohmmrmmmmmmrmmdo",
            "ohmmmmmmmmmmmmdo",
            "ohmmmmkkkkmmmmdo",
            "ohmmmkkkkkkmmmdo",
            "ohmmmkkkkkkmmmdo",
            "ohmmmkkkkkkmmmdo",
            "ohmmmkkkkkkmmmdo",
            "ohmmmmkkkkmmmmdo",
            "ohmmmmmmmmmmmmdo",
            "ohmmrmmmmmmrmmdo",
            "ohmmmmmmmmmmmmdo",
            "oddddddddddddddo",
            "oooooooooooooooo"};
    static final String[] BOOSTER = {
            "owwwwwwwwwwwwwwo",
            "owwwwwwwwwwwwwwo",
            "owwwwwwwwwwwwwgo",
            "owwwwwwwwwwwwwgo",
            "orrrrrrrrrrrrrro",
            "oRRRRRRRRRRRRRRo",
            "owwwwwwwwwwwwwgo",
            "owwwwkwwwwwwwwgo",
            "owwwwkwwwwwwwwgo",
            "owwwwkwwwwwwwwgo",
            "owwwwwwwwwwwwwgo",
            "owwwwwwwwwwwwwgo",
            "orrrrrrrrrrrrrro",
            "oRRRRRRRRRRRRRRo",
            "owwwwwwwwwwwwwgo",
            "oooooooooooooooo"};
    static final String[] BOOSTER_END = {
            "oooooooooooooooo",
            "owwwwwwwwwwwwwwo",
            "owwwgggggggwwwwo",
            "owwgwwwwwwwgwwwo",
            "owgwwwwwwwwwgwwo",
            "owgwwkkkkwwwgwwo",
            "owgwkkkkkkwwgwwo",
            "owgwkkkkkkwwgwwo",
            "owgwkkkkkkwwgwwo",
            "owgwwkkkkwwwgwwo",
            "owgwwwwwwwwwgwwo",
            "owwgwwwwwwwgwwwo",
            "owwwgggggggwwwwo",
            "owwwwwwwwwwwwwwo",
            "owwwwwwwwwwwwwwo",
            "oooooooooooooooo"};
    static final String[] NOZZLE = {
            "oooooooooooooooo",
            "oaaaaaaaaaaaaaao",
            "oabbbbbbbbbbbbao",
            "oabccccccccccbao",
            "oabcddddddddcbao",
            "oabcdeeeeeedcbao",
            "oabcdeffffedcbao",
            "oabcdefggfedcbao",
            "oabcdefggfedcbao",
            "oabcdeffffedcbao",
            "oabcdeeeeeedcbao",
            "oabcddddddddcbao",
            "oabccccccccccbao",
            "oabbbbbbbbbbbbao",
            "oaaaaaaaaaaaaaao",
            "oooooooooooooooo"};

    static final String[] BAG = {
            "ddmmmmddddmmmmdd",
            "dmwwwwmddmwwwwmd",
            "mwhhwwwmmwhhwwwm",
            "mwhwwwwmmwhwwwwm",
            "mwwwwwwmmwwwwwwm",
            "mwwwwwmmmwwwwwmm",
            "dmwwwmmddmwwwmmd",
            "ddmmmmddddmmmmdd",
            "ddmmmmddddmmmmdd",
            "dmwwwwmddmwwwwmd",
            "mwhhwwwmmwhhwwwm",
            "mwhwwwwmmwhwwwwm",
            "mwwwwwwmmwwwwwwm",
            "mwwwwwmmmwwwwwmm",
            "dmwwwmmddmwwwmmd",
            "ddmmmmddddmmmmdd"};

    static void airbagModels() throws IOException {
        write(assets.resolve("models/block/landing_airbags.json"), """
                {
                  "__comment": "Written by tools/OresTexturePainter.java: Titan's landing airbags, the bags north, the mount against the hull south.",
                  "parent": "minecraft:block/block",
                  "textures": {
                    "particle": "beyondthecosmos:block/landing_airbags_bag",
                    "bag": "beyondthecosmos:block/landing_airbags_bag",
                    "side": "beyondthecosmos:block/landing_strut_side",
                    "pad": "beyondthecosmos:block/landing_strut_pad"
                  },
                  "elements": [
                    {
                      "__comment": "The mount on the hull.",
                      "from": [3, 3, 13], "to": [13, 13, 16],
                      "faces": {
                        "east": { "uv": [0, 0, 16, 5], "texture": "#side" },
                        "west": { "uv": [0, 0, 16, 5], "texture": "#side" },
                        "up": { "uv": [0, 0, 16, 5], "texture": "#side" },
                        "down": { "uv": [0, 0, 16, 5], "texture": "#side" },
                        "south": { "uv": [0, 0, 16, 16], "texture": "#pad", "cullface": "south" }
                      }
                    },
                    {
                      "__comment": "The bags.",
                      "from": [1, 1, 1], "to": [15, 15, 13],
                      "faces": {
                        "east": { "uv": [1, 1, 15, 13], "texture": "#bag" },
                        "west": { "uv": [1, 1, 15, 13], "texture": "#bag" },
                        "up": { "uv": [1, 1, 15, 13], "texture": "#bag" },
                        "down": { "uv": [1, 1, 15, 13], "texture": "#bag" },
                        "south": { "uv": [1, 1, 15, 15], "texture": "#bag" },
                        "north": { "uv": [1, 1, 15, 15], "texture": "#bag" }
                      }
                    },
                    {
                      "__comment": "Their front, bulging.",
                      "from": [2, 2, 0], "to": [14, 14, 1],
                      "faces": {
                        "east": { "uv": [0, 2, 1, 14], "texture": "#bag" },
                        "west": { "uv": [0, 2, 1, 14], "texture": "#bag" },
                        "up": { "uv": [2, 0, 14, 1], "texture": "#bag" },
                        "down": { "uv": [2, 0, 14, 1], "texture": "#bag" },
                        "north": { "uv": [2, 2, 14, 14], "texture": "#bag", "cullface": "north" }
                      }
                    }
                  ]
                }
                """);
        write(assets.resolve("blockstates/landing_airbags.json"), """
                {
                  "variants": {
                    "facing=north": { "model": "beyondthecosmos:block/landing_airbags" },
                    "facing=east": { "model": "beyondthecosmos:block/landing_airbags", "y": 90 },
                    "facing=south": { "model": "beyondthecosmos:block/landing_airbags", "y": 180 },
                    "facing=west": { "model": "beyondthecosmos:block/landing_airbags", "y": 270 },
                    "facing=down": { "model": "beyondthecosmos:block/landing_airbags", "x": 90 },
                    "facing=up": { "model": "beyondthecosmos:block/landing_airbags", "x": 270 }
                  }
                }
                """);
        write(assets.resolve("models/item/landing_airbags.json"), """
                {
                  "parent": "beyondthecosmos:block/landing_airbags",
                  "display": {
                    "gui": { "rotation": [-80, 0, 225], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625] }
                  }
                }
                """);
    }

    static void parts() throws IOException {
        paint("landing_airbags_bag", BAG, pal('d', rgb(150, 146, 132), 'm', rgb(200, 196, 182), 'w', rgb(232, 230, 220), 'h', rgb(250, 250, 244)), blockTex);
        airbagModels();
        var metal = pal('o', rgb(30, 32, 38), 'h', rgb(112, 118, 130), 'm', rgb(80, 86, 98), 'l', rgb(96, 102, 116), 'd', rgb(52, 56, 66), 'r', rgb(150, 156, 168));
        paint("pressure_hull", HULL, metal, blockTex);
        paint("aerogel_panel", AEROGEL, pal('f', rgba(186, 214, 240, 200), 'h', rgba(226, 240, 252, 170), 'a', rgba(170, 204, 238, 70), 's', rgba(236, 246, 255, 150)), blockTex);
        var titanium = pal('o', rgb(42, 46, 54), 'h', rgb(222, 228, 236), 'm', rgb(170, 178, 190), 'd', rgb(112, 120, 134), 'k', rgb(34, 36, 42), 's', rgb(150, 158, 170), 'r', rgb(90, 96, 108));
        paint("landing_strut_side", STRUT, titanium, blockTex);
        paint("landing_strut_pad", PAD, titanium, blockTex);
        var booster = pal('o', rgb(40, 40, 44), 'w', rgb(232, 232, 228), 'g', rgb(196, 196, 192), 'r', rgb(226, 104, 34), 'R', rgb(176, 72, 22), 'k', rgb(60, 60, 64));
        paint("solid_rocket_booster_side", BOOSTER, booster, blockTex);
        paint("solid_rocket_booster_end", BOOSTER_END, booster, blockTex);
        paint("solid_rocket_booster_nozzle", NOZZLE, pal('o', rgb(20, 20, 22), 'a', rgb(54, 52, 50), 'b', rgb(70, 66, 62), 'c', rgb(84, 76, 70),
                'd', rgb(96, 84, 74), 'e', rgb(104, 88, 76), 'f', rgb(60, 50, 44), 'g', rgb(30, 26, 24)), blockTex);
        paint("solid_rocket_booster_nozzle_lit", NOZZLE, pal('o', rgb(20, 20, 22), 'a', rgb(64, 56, 50), 'b', rgb(110, 80, 54), 'c', rgb(170, 110, 52),
                'd', rgb(220, 150, 60), 'e', rgb(250, 200, 90), 'f', rgb(255, 236, 150), 'g', rgb(255, 252, 220)), blockTex);
        cubeAll("pressure_hull");
        write(assets.resolve("models/block/aerogel_panel.json"), "{\n  \"parent\": \"minecraft:block/cube_all\",\n  \"render_type\": \"minecraft:translucent\",\n  \"textures\": {\n    \"all\": \"beyondthecosmos:block/aerogel_panel\"\n  }\n}\n");
        write(assets.resolve("blockstates/aerogel_panel.json"), "{\n  \"variants\": {\n    \"\": { \"model\": \"beyondthecosmos:block/aerogel_panel\" }\n  }\n}\n");
        write(assets.resolve("models/item/aerogel_panel.json"), "{\n  \"parent\": \"beyondthecosmos:block/aerogel_panel\"\n}\n");
        recolour("rcs_thruster", "titanium_rcs", OresTexturePainter::titanium);
        for (String face : List.of("back", "burnt", "charred", "fresh", "rim", "scorched", "side", "spent"))
            recolour("heat_shield_" + face, "carbon_heat_shield_" + face, OresTexturePainter::carbon);
        for (String face : List.of("cover", "cover_armed", "side")) {
            recolour("drogue_chute_" + face, "supersonic_drogue_chute_" + face, OresTexturePainter::carbon);
            recolour("main_chute_" + face, "large_main_chute_" + face, OresTexturePainter::titanium);
        }
    }

    static void paint(String name, String[] grid, Map<Character, Integer> palette, Path dir) throws IOException {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            if (grid[y].length() != 16) throw new IllegalStateException(name + " row " + y + " is " + grid[y].length() + " long");
            for (int x = 0; x < 16; x++) {
                Integer colour = palette.get(grid[y].charAt(x));
                if (colour == null) throw new IllegalStateException(name + ": no colour for '" + grid[y].charAt(x) + "'");
                image.setRGB(x, y, colour);
            }
        }
        ImageIO.write(image, "png", dir.resolve(name + ".png").toFile());
    }

    static int titanium(int argb) {
        double l = lightness(argb);
        return (argb & 0xFF000000) | mix(new int[] {40, 44, 52}, new int[] {236, 240, 246}, l);
    }
    static int carbon(int argb) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        double l = lightness(argb);
        if (r > g + 50 && r > b + 60) return (argb & 0xFF000000) | mix(new int[] {90, 34, 12}, new int[] {236, 120, 40}, l);
        return (argb & 0xFF000000) | mix(new int[] {8, 9, 12}, new int[] {120, 126, 140}, l * 0.85);
    }
    static double lightness(int argb) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        return (0.3 * r + 0.59 * g + 0.11 * b) / 255.0;
    }
    static int mix(int[] dark, int[] light, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) Math.round(dark[0] + (light[0] - dark[0]) * t), g = (int) Math.round(dark[1] + (light[1] - dark[1]) * t), b = (int) Math.round(dark[2] + (light[2] - dark[2]) * t);
        return (r << 16) | (g << 8) | b;
    }
    static void recolour(String from, String to, java.util.function.IntUnaryOperator colour) throws IOException {
        BufferedImage source = ImageIO.read(blockTex.resolve(from + ".png").toFile());
        var image = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++) for (int x = 0; x < source.getWidth(); x++) {
            int argb = source.getRGB(x, y);
            image.setRGB(x, y, (argb >>> 24) == 0 ? argb : colour.applyAsInt(argb));
        }
        ImageIO.write(image, "png", blockTex.resolve(to + ".png").toFile());
    }

    static String variantName(String name, int variant) { return variant == 0 ? name : name + "_" + (variant + 1); }
    static void cubeModels(String name) throws IOException {
        var choices = new ArrayList<String>();
        for (int v = 0; v < 4; v++) {
            String model = variantName(name, v);
            write(assets.resolve("models/block/" + model + ".json"), "{\n  \"parent\": \"minecraft:block/cube_all\",\n  \"textures\": {\n    \"all\": \"beyondthecosmos:block/" + model + "\"\n  }\n}\n");
            for (int angle = 0; angle < 360; angle += 90)
                choices.add("      { \"model\": \"beyondthecosmos:block/" + model + "\", \"weight\": 1, \"y\": " + angle + " }");
        }
        write(assets.resolve("blockstates/" + name + ".json"), "{\n  \"variants\": {\n    \"\": [\n" + String.join(",\n", choices) + "\n    ]\n  }\n}\n");
        write(assets.resolve("models/item/" + name + ".json"), "{\n  \"parent\": \"beyondthecosmos:block/" + name + "\"\n}\n");
    }
    static void cubeAll(String name) throws IOException {
        write(assets.resolve("models/block/" + name + ".json"), "{\n  \"parent\": \"minecraft:block/cube_all\",\n  \"textures\": {\n    \"all\": \"beyondthecosmos:block/" + name + "\"\n  }\n}\n");
        write(assets.resolve("blockstates/" + name + ".json"), "{\n  \"variants\": {\n    \"\": { \"model\": \"beyondthecosmos:block/" + name + "\" }\n  }\n}\n");
        write(assets.resolve("models/item/" + name + ".json"), "{\n  \"parent\": \"beyondthecosmos:block/" + name + "\"\n}\n");
    }
    static void write(Path file, String text) throws IOException { Files.writeString(file, text, StandardCharsets.UTF_8); }
    static BufferedImage copy(BufferedImage source) {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image.setRGB(x, y, source.getRGB(x, y));
        return image;
    }

    static void sheet(Path to) throws IOException {
        int scale = 4, patch = 6 * 16 * scale, gap = 16, label = 22, perRow = 4;
        var names = new ArrayList<String[]>();
        for (Ore ore : ORES) names.add(new String[] {ore.name, ore.host});
        for (Own own : OWN) names.add(new String[] {own.name, own.name});
        int rows = (names.size() + perRow - 1) / perRow;
        int itemSize = 16 * 6, itemsPerRow = 8, itemRows = (ITEMS.size() + 13 + itemsPerRow - 1) / itemsPerRow;
        int width = perRow * (patch + gap) + gap, height = rows * (patch + label + gap) + gap + 30 + itemRows * (itemSize + label + gap);
        var sheet = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(24, 26, 30));
        g.fillRect(0, 0, width, height);
        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        for (int i = 0; i < names.size(); i++) {
            String ore = names.get(i)[0], host = names.get(i)[1];
            int px = gap + (i % perRow) * (patch + gap), py = gap + (i / perRow) * (patch + label + gap);
            g.setColor(Color.WHITE);
            g.drawString(ore + (host.equals(ore) ? "" : "  in " + host), px, py + 16);
            for (int by = 0; by < 6; by++) for (int bx = 0; bx < 6; bx++) {
                boolean isOre = host.equals(ore) || hash(bx, by, i, 3) < 0.3 || (bx == 2 && by == 2) || (bx == 3 && by == 3);
                String name = isOre ? ore : host;
                int variant = (int) (hash(bx, by, i, 5) * 4), turn = (int) (hash(bx, by, i, 7) * 4);
                BufferedImage tile = ImageIO.read(blockTex.resolve(variantName(name, variant) + ".png").toFile());
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    int sx = x, sy = y;
                    for (int t = 0; t < turn; t++) { int k = sx; sx = 15 - sy; sy = k; }
                    int c = tile.getRGB(sx, sy);
                    g.setColor(new Color(c, false));
                    g.fillRect(px + (bx * 16 + x) * scale, py + label + (by * 16 + y) * scale, scale, scale);
                }
            }
        }
        int top = gap + rows * (patch + label + gap) + 10;
        g.setColor(Color.WHITE);
        g.drawString("Items and part faces (6x)", gap, top + 14);
        top += 30;
        var all = new ArrayList<String[]>();
        for (Item item : ITEMS) all.add(new String[] {item.name, "item"});
        for (String part : List.of("pressure_hull", "aerogel_panel", "landing_strut_side", "landing_strut_pad", "solid_rocket_booster_side", "solid_rocket_booster_end",
                "solid_rocket_booster_nozzle_lit", "titanium_rcs", "carbon_heat_shield_fresh", "carbon_heat_shield_rim", "supersonic_drogue_chute_cover", "large_main_chute_cover",
                "landing_airbags_bag"))
            all.add(new String[] {part, "block"});
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        for (int i = 0; i < all.size(); i++) {
            int px = gap + (i % itemsPerRow) * (itemSize + 70), py = top + (i / itemsPerRow) * (itemSize + label + gap);
            BufferedImage tile = ImageIO.read((all.get(i)[1].equals("item") ? itemTex : blockTex).resolve(all.get(i)[0] + ".png").toFile());
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                g.setColor(((x + y) & 1) == 0 ? new Color(52, 54, 60) : new Color(64, 66, 72));
                g.fillRect(px + x * 6, py + y * 6, 6, 6);
                int c = tile.getRGB(x, y);
                int a = c >>> 24;
                if (a == 0) continue;
                g.setColor(new Color((c >> 16) & 255, (c >> 8) & 255, c & 255, a));
                g.fillRect(px + x * 6, py + y * 6, 6, 6);
            }
            g.setColor(Color.LIGHT_GRAY);
            g.drawString(all.get(i)[0], px, py + itemSize + 14);
        }
        g.dispose();
        ImageIO.write(sheet, "png", to.toFile());
    }
}
