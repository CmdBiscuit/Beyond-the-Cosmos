import com.beyondthecosmos.ores.Missions;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipFile;

/** Pictures of the lost missions before the game has them. */
public final class MissionPreview {
    static ZipFile jar;
    static File modTextures;
    static final Map<String, BufferedImage> TEXTURES = new HashMap<>();
    static final int CUBE = 34;

    public static void main(String[] args) throws Exception {
        File root = new File(args[0]);
        jar = new ZipFile(args[1]);
        modTextures = new File(root, "src/main/resources/assets/beyondthecosmos/textures/block");
        var kinds = Missions.Kind.values();
        var pictures = new BufferedImage[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            pictures[i] = draw(kinds[i]);
            ImageIO.write(pictures[i], "png", new File(root, "art/mission-" + kinds[i].id + ".png"));
        }
        int perRow = 4, cell = 520, label = 30;
        var sheet = new BufferedImage(perRow * cell, ((kinds.length + perRow - 1) / perRow) * (cell + label), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(22, 24, 28));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setFont(new Font("SansSerif", Font.BOLD, 18));
        String[] worlds = {"Moon", "Mars", "Venus", "Mercury", "Rhea, Dione, Iapetus", "Jupiter, Saturn", "asteroid belt rocks", "Earth",
                "Io", "Europa", "Ganymede", "Callisto", "Titan"};
        for (int i = 0; i < kinds.length; i++) {
            int x = (i % perRow) * cell, y = (i / perRow) * (cell + label);
            g.setColor(Color.WHITE);
            g.drawString(kinds[i].id.replace('_', ' ') + "  (" + worlds[i] + ")", x + 10, y + 22);
            BufferedImage p = pictures[i];
            double k = Math.min((cell - 20.0) / p.getWidth(), (cell - 10.0) / p.getHeight());
            int w = (int) (p.getWidth() * k), h = (int) (p.getHeight() * k);
            g.drawImage(p, x + (cell - w) / 2, y + label + (cell - h) / 2, w, h, null);
        }
        g.dispose();
        ImageIO.write(sheet, "png", new File(root, "art/missions-sheet.png"));
        System.out.println("drew " + kinds.length + " lost missions: art/missions-sheet.png");
    }

    static BufferedImage draw(Missions.Kind kind) throws Exception {
        var layout = kind.layout();
        int margin = 3, w = layout.width + 2 * margin, d = layout.depth + 2 * margin, h = layout.height + 4;
        String[][][] cells = new String[h][d][w];
        String ground = groundOf(kind);
        int floor = kind.sink + 3;
        if (ground != null) for (int y = 0; y < floor; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            if (kind == Missions.Kind.MINING_RIG && Math.hypot(x - w / 2.0, z - d / 2.0) > Math.min(w, d) / 2.0 + 1 - Math.max(0, floor - 1 - y) * 0.0) continue;
            cells[y][z][x] = y == floor - 1 ? ground : underOf(kind, ground);
        }
        if (kind == Missions.Kind.METEORITE_CRATER) {
            int mx = w / 2, mz = d / 2;
            for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
                double r = Math.hypot(x - mx, z - mz);
                if (r < Missions.CRATER_RADIUS) {
                    int bottom = floor - 1 - (int) Math.round(Missions.CRATER_DEPTH * (1 - (r / Missions.CRATER_RADIUS) * (r / Missions.CRATER_RADIUS)));
                    for (int y = bottom + 1; y < floor; y++) cells[y][z][x] = null;
                    double hh = Missions.hash(x, 0, z, 43);
                    cells[bottom][z][x] = hh < 0.25 ? "minecraft:tuff" : hh < 0.4 ? "minecraft:blackstone" : ground;
                } else if (r < Missions.CRATER_RADIUS + 1) cells[floor][z][x] = Missions.hash(x, 1, z, 44) < 0.3 ? "minecraft:tuff" : ground;
            }
        }
        int base = floor - kind.sink - (kind == Missions.Kind.METEORITE_CRATER ? Missions.CRATER_DEPTH : 0);
        for (int y = 0; y < layout.height; y++) for (int z = 0; z < layout.depth; z++) for (int x = 0; x < layout.width; x++) {
            char c = layout.at(x, y, z);
            int cy = base + y;
            if (c == ' ' || cy < 0 || cy >= h) continue;
            cells[cy][z + margin][x + margin] = c == '.' ? null : layout.legend.get(c);
        }
        int width = (w + d) * CUBE / 2 + 40, height = (w + d) * CUBE / 4 + h * CUBE / 2 + 60;
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(kind == Missions.Kind.CLOUD_STATION ? new Color(222, 200, 160) : kind == Missions.Kind.MINING_RIG ? new Color(6, 8, 14) : new Color(0, 0, 0, 0));
        g.fillRect(0, 0, width, height);
        int ox = d * CUBE / 2 + 20, oy = h * CUBE / 2 + 20;
        for (int y = 0; y < h; y++) for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            String state = cells[y][z][x];
            if (state == null) continue;
            boolean shown = y + 1 >= h || cells[y + 1][z][x] == null || thin(cells[y + 1][z][x]) > 0
                    || z + 1 >= d || cells[y][z + 1][x] == null || thin(cells[y][z + 1][x]) > 0
                    || x + 1 >= w || cells[y][z][x + 1] == null || thin(cells[y][z][x + 1]) > 0;
            if (!shown) continue;
            cube(g, ox + (x - z) * CUBE / 2, oy + (x + z) * CUBE / 4 - y * CUBE / 2, state);
        }
        g.dispose();
        return image;
    }

    static String groundOf(Missions.Kind kind) {
        return switch (kind) {
            case OLD_LANDER -> "beyondthecosmos:mare_regolith";
            case BURIED_HABITAT -> "beyondthecosmos:martian_sand";
            case CRUSHED_LANDER -> "beyondthecosmos:venusian_regolith";
            case SCORCHED_OBSERVATORY -> "beyondthecosmos:mercurian_regolith";
            case FROZEN_LANDER -> "beyondthecosmos:ice_regolith";
            case CLOUD_STATION -> null;
            case MINING_RIG -> "minecraft:tuff";
            case METEORITE_CRATER -> "minecraft:grass_block";
            case VOLCANO_LANDER -> "beyondthecosmos:sulphur_regolith";
            case CRYOBOT_STATION -> "beyondthecosmos:ice_regolith";
            case FIELD_STATION -> "beyondthecosmos:dark_regolith";
            case VALHALLA_BASE -> "beyondthecosmos:callistan_dust";
            case AIRBAG_LANDER -> "beyondthecosmos:tholin_mud";
        };
    }
    static String underOf(Missions.Kind kind, String ground) {
        return switch (kind) {
            case OLD_LANDER -> "beyondthecosmos:mare_basalt";
            case BURIED_HABITAT -> "beyondthecosmos:martian_stone";
            case CRUSHED_LANDER -> "beyondthecosmos:venusian_basalt";
            case SCORCHED_OBSERVATORY -> "beyondthecosmos:mercurian_rock";
            case FROZEN_LANDER -> "beyondthecosmos:hard_ice";
            case MINING_RIG -> "minecraft:raw_iron_block";
            case METEORITE_CRATER -> "minecraft:dirt";
            case VOLCANO_LANDER -> "beyondthecosmos:ionian_rock";
            case CRYOBOT_STATION -> "beyondthecosmos:hard_ice";
            case FIELD_STATION -> "beyondthecosmos:dirty_ice";
            case VALHALLA_BASE -> "beyondthecosmos:dirty_ice";
            case AIRBAG_LANDER -> "beyondthecosmos:organic_sand";
            default -> ground;
        };
    }

    static int thin(String state) {
        if (state == null) return 0;
        String id = state.replaceAll("\\[.*", "");
        if (id.contains("trapdoor") || id.contains("daylight_detector") || id.endsWith("_slab") || id.contains("_bed") || id.contains("pressure_plate")) return 1;
        if (id.contains("rod") || id.contains("chain") || id.contains("iron_bars")) return 2;
        if (id.contains("lantern")) return 3;
        if (id.contains("pane")) return 4;
        return 0;
    }

    static void cube(Graphics2D g, int sx, int sy, String state) throws Exception {
        int kind = thin(state);
        BufferedImage top = texture(state, "top"), side = texture(state, "side");
        final double hgt = kind == 1 ? (state.contains("_bed") ? 0.56 : 0.2) : 1, inset = kind == 2 ? 0.4 : kind == 3 ? 0.3 : 0;
        final double x0 = inset, x1 = 1 - inset, z0 = kind == 4 ? 0.44 : inset, z1 = kind == 4 ? 0.56 : 1 - inset, y1 = kind == 3 ? 0.6 : hgt;
        face(g, sx, sy, top, 1.0, (u, v) -> new double[] {x0 + (x1 - x0) * u, y1, z0 + (z1 - z0) * v});
        face(g, sx, sy, side, 0.78, (u, v) -> new double[] {x0 + (x1 - x0) * u, y1 * (1 - v), z1});
        face(g, sx, sy, side, 0.6, (u, v) -> new double[] {x1, y1 * (1 - v), z1 - (z1 - z0) * u});
    }
    interface Place { double[] at(double u, double v); }
    static void face(Graphics2D g, int sx, int sy, BufferedImage texture, double light, Place place) {
        int n = 8;
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            int argb = texture.getRGB(Math.min(15, i * 16 / n), Math.min(15, j * 16 / n));
            if ((argb >>> 24) < 40) continue;
            int r = (int) (((argb >> 16) & 255) * light), gr = (int) (((argb >> 8) & 255) * light), b = (int) ((argb & 255) * light);
            g.setColor(new Color(Math.min(255, r), Math.min(255, gr), Math.min(255, b), Math.max(140, argb >>> 24)));
            var poly = new Polygon();
            for (double[] uv : new double[][] {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}}) {
                double[] p = place.at(uv[0] / n, uv[1] / n);
                poly.addPoint((int) Math.round(sx + (p[0] - p[2]) * CUBE / 2.0), (int) Math.round(sy + (p[0] + p[2]) * CUBE / 4.0 - p[1] * CUBE / 2.0 + CUBE / 2.0));
            }
            g.fillPolygon(poly);
        }
    }

    static BufferedImage texture(String state, String which) throws Exception {
        String id = state.replaceAll("\\[.*", "");
        String key = id + "#" + which;
        if (TEXTURES.containsKey(key)) return TEXTURES.get(key);
        String ns = id.substring(0, id.indexOf(':')), path = id.substring(id.indexOf(':') + 1);
        BufferedImage image = null;
        if (ns.equals("beyondthecosmos")) {
            for (String name : new String[] {path, path + "_side", path + "_plate", path + "_body"}) {
                File file = new File(modTextures, name + ".png");
                if (file.exists()) { image = ImageIO.read(file); break; }
            }
        } else {
            String[] tries = switch (path) {
                case "chest" -> new String[] {"oak_planks"};
                case "iron_door" -> new String[] {"iron_door_bottom"};
                case "red_bed" -> new String[] {"red_wool"};
                case "daylight_detector" -> new String[] {which.equals("top") ? "daylight_detector_top" : "daylight_detector_side"};
                case "barrel" -> new String[] {which.equals("top") ? "barrel_top" : "barrel_side"};
                case "furnace" -> new String[] {which.equals("top") ? "furnace_top" : "furnace_front"};
                case "crafting_table" -> new String[] {which.equals("top") ? "crafting_table_top" : "crafting_table_front"};
                case "damaged_anvil", "chipped_anvil" -> new String[] {"anvil"};
                case "hopper" -> new String[] {which.equals("top") ? "hopper_top" : "hopper_outside"};
                case "basalt" -> new String[] {which.equals("top") ? "basalt_top" : "basalt_side"};
                case "smooth_stone_slab" -> new String[] {"smooth_stone"};
                case "polished_blackstone_pressure_plate" -> new String[] {"polished_blackstone"};
                case "glass_pane" -> new String[] {"glass"};
                case "grass_block" -> new String[] {which.equals("top") ? "grass_block_top" : "grass_block_side"};
                default -> new String[] {path, path + "_side", path + "_top"};
            };
            for (String name : tries) {
                var entry = jar.getEntry("assets/minecraft/textures/block/" + name + ".png");
                if (entry == null) continue;
                try (InputStream in = jar.getInputStream(entry)) { image = ImageIO.read(in); }
                break;
            }
            if (image != null && path.equals("grass_block") && which.equals("top")) image = tint(image, 0x7CBD6B);
        }
        if (image == null) {
            image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image.setRGB(x, y, ((x + y) & 1) == 0 ? 0xFFFF00FF : 0xFF000000);
            System.out.println("no texture for " + id);
        }
        if (image.getHeight() > image.getWidth()) image = image.getSubimage(0, 0, image.getWidth(), image.getWidth());
        if (image.getWidth() != 16) {
            var small = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) small.setRGB(x, y, image.getRGB(x * image.getWidth() / 16, y * image.getHeight() / 16));
            image = small;
        }
        TEXTURES.put(key, image);
        return image;
    }
    static BufferedImage tint(BufferedImage image, int rgb) {
        var out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int c = image.getRGB(x, y);
            int r = ((c >> 16) & 255) * ((rgb >> 16) & 255) / 255, g = ((c >> 8) & 255) * ((rgb >> 8) & 255) / 255, b = (c & 255) * (rgb & 255) / 255;
            out.setRGB(x, y, (c & 0xFF000000) | (r << 16) | (g << 8) | b);
        }
        return out;
    }
}
