import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/** The Workbench's two halves as model boxes, and pictures of them. */
public final class WorkbenchPreview {
    record Face(String texture, double u1, double v1, double u2, double v2) {}
    record Box(String name, double x1, double y1, double z1, double x2, double y2, double z2, Map<String, Face> faces) {}

    static List<Box> vise() {
        var boxes = new ArrayList<Box>();
        boxes.add(new Box("top", 0, 12, 0, 16, 16, 16, faces(
                "up", f("top", 16, 0, 0, 16), "down", f("bottom", 16, 0, 0, 16),
                "north", f("edge", 0, 0, 16, 4), "south", f("edge", 16, 0, 0, 4), "east", f("edge", 0, 4, 16, 8))));
        boxes.addAll(leg(12, 1));
        boxes.addAll(leg(12, 12));
        boxes.add(shelf(0, 15, true));
        boxes.addAll(rack("rack_vise", true));
        boxes.add(new Box("vise_base", 8, 16, 1, 14, 17, 7, faces("up", f("edge", 2, 10, 8, 16), "north", f("edge", 2, 11, 8, 12),
                "south", f("edge", 2, 11, 8, 12), "west", f("edge", 1, 11, 7, 12), "east", f("edge", 1, 11, 7, 12))));
        boxes.add(new Box("vise_slide", 9, 17, 1.5, 13, 19, 7, faces("up", f("vise", 2, 7, 6, 12), "north", f("vise", 6, 9, 10, 11),
                "west", f("vise", 1, 7, 6.5, 9), "east", f("vise", 1, 7, 6.5, 9))));
        boxes.add(new Box("vise_fixed_jaw", 8, 19, 5, 14, 22, 7, faces("up", f("vise", 5, 6, 11, 8), "north", f("vise", 5, 0, 11, 3),
                "south", f("vise", 5, 7, 11, 10), "west", f("vise", 0, 7, 2, 10), "east", f("vise", 0, 7, 2, 10))));
        boxes.add(new Box("vise_moving_jaw", 8, 19, 1.5, 14, 22, 3.5, faces("up", f("vise", 5, 6, 11, 8), "north", f("vise", 5, 7, 11, 10),
                "south", f("vise", 5, 0, 11, 3), "west", f("vise", 0, 7, 2, 10), "east", f("vise", 0, 7, 2, 10), "down", f("vise", 5, 10, 11, 12))));
        boxes.add(new Box("vise_screw", 10.5, 20, -1, 11.5, 21, 1.5, faces("up", f("vise", 0, 12, 2.5, 13), "down", f("vise", 0, 13, 2.5, 14),
                "west", f("vise", 0, 12, 2.5, 13), "east", f("vise", 0, 12, 2.5, 13))));
        boxes.add(new Box("vise_bar", 8, 20, -2, 14, 21, -1, faces("up", f("vise", 1, 14, 7, 15), "down", f("vise", 1, 15, 7, 16),
                "north", f("vise", 1, 14, 7, 15), "south", f("vise", 1, 15, 7, 16), "west", f("vise", 0, 14, 1, 15), "east", f("vise", 15, 14, 16, 15))));
        return boxes;
    }
    static List<Box> print() {
        var boxes = new ArrayList<Box>();
        boxes.add(new Box("top", 0, 12, 0, 16, 16, 16, faces(
                "up", f("top", 0, 0, 16, 16), "down", f("bottom", 0, 0, 16, 16),
                "north", f("edge", 16, 0, 0, 4), "south", f("edge", 0, 0, 16, 4), "west", f("edge", 0, 4, 16, 8))));
        boxes.addAll(leg(1, 1));
        boxes.addAll(leg(1, 12));
        boxes.add(shelf(1, 16, false));
        boxes.addAll(rack("rack_print", false));
        boxes.add(new Box("blueprint", 2, 16, 1.5, 14, 16.1, 11.5, faces("up", f("blueprint", 14, 13, 2, 3),
                "north", f("blueprint", 2, 14, 14, 15), "south", f("blueprint", 2, 14, 14, 15),
                "west", f("blueprint", 0, 14, 10, 15), "east", f("blueprint", 0, 14, 10, 15))));
        return boxes;
    }
    static List<Box> leg(double x, double z) {
        Face side = f("leg", 0, 4, 3, 16);
        return List.of(new Box("leg", x, 0, z, x + 3, 12, z + 3, faces("north", side, "south", side, "west", side, "east", side,
                "down", f("leg", 0, 13, 3, 16))));
    }
    static Box shelf(double x1, double x2, boolean outerEast) {
        Face edge = f("edge", 0, 8, x2 - x1, 9);
        return new Box("shelf", x1, 3, 2, x2, 4, 14, faces("up", f("shelf", 0, 2, x2 - x1, 14), "down", f("bottom", 0, 2, x2 - x1, 14),
                "north", edge, "south", edge, outerEast ? "east" : "west", f("edge", 0, 8, 12, 9)));
    }
    static List<Box> rack(String texture, boolean outerEast) {
        double postX = outerEast ? 15 : 0;
        return List.of(
                new Box("rack", 0, 16, 14, 16, 24, 15, faces("north", f(texture, outerEast ? 0 : 16, 0, outerEast ? 16 : 0, 8),
                        "south", f(texture, 0, 8, 16, 15), "up", f(texture, 0, 8, 16, 9))),
                new Box("rack_rail", 0, 24, 13, 16, 25, 16, faces("up", f("edge", 0, 10, 16, 13), "north", f("edge", 0, 0, 16, 1),
                        "south", f("edge", 0, 0, 16, 1), "down", f("edge", 0, 3, 16, 4), outerEast ? "east" : "west", f("edge", 0, 0, 3, 1))),
                new Box("rack_post", postX, 16, 13, postX + 1, 24, 16, faces("north", f("leg", 0, 4, 1, 12), "south", f("leg", 0, 4, 1, 12),
                        "west", f("leg", 0, 4, 3, 12), "east", f("leg", 0, 4, 3, 12))));
    }
    static Face f(String texture, double u1, double v1, double u2, double v2) { return new Face(texture, u1, v1, u2, v2); }
    static Map<String, Face> faces(Object... pairs) {
        var map = new HashMap<String, Face>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], (Face) pairs[i + 1]);
        return map;
    }

    public static void main(String[] args) throws Exception {
        File textures = new File(args[0]);
        var cache = new HashMap<String, BufferedImage>();
        for (String name : new String[] {"top", "edge", "bottom", "leg", "shelf", "rack_vise", "rack_print", "blueprint", "vise"})
            cache.put(name, ImageIO.read(new File(textures, "workbench_" + name + ".png")));
        var scene = new ArrayList<Box>();
        for (Box b : print()) scene.add(b);
        for (Box b : vise()) scene.add(new Box(b.name, b.x1 + 16, b.y1, b.z1, b.x2 + 16, b.y2, b.z2, b.faces));
        BufferedImage left = render(scene, cache, 35, 28, 14), right = render(scene, cache, -35, 28, 14);
        BufferedImage sheet = sheet(cache);
        int w = Math.max(left.getWidth() + right.getWidth() + 30, sheet.getWidth() + 20), h = Math.max(left.getHeight(), right.getHeight()) + sheet.getHeight() + 50;
        var picture = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = picture.createGraphics();
        g.setColor(new Color(0x9BB7D4));
        g.fillRect(0, 0, w, h);
        g.drawImage(left, 10, 10, null);
        g.drawImage(right, 20 + left.getWidth(), 10, null);
        g.drawImage(sheet, (w - sheet.getWidth()) / 2, Math.max(left.getHeight(), right.getHeight()) + 30, null);
        g.dispose();
        File out = new File(args[1]);
        out.getParentFile().mkdirs();
        ImageIO.write(picture, "png", out);
        System.out.println("Picture written to " + out);
        if (args.length > 2) {
            File models = new File(args[2]);
            models.mkdirs();
            java.nio.file.Files.writeString(new File(models, "workbench_vise.json").toPath(), model(vise(), ""));
            java.nio.file.Files.writeString(new File(models, "workbench_print.json").toPath(), model(print(), ""));
            System.out.println("Models written to " + models);
        }
        if (args.length > 3) {
            File items = new File(args[3]);
            items.mkdirs();
            java.nio.file.Files.writeString(new File(items, "workbench.json").toPath(), model(item(), ITEM_DISPLAY));
            System.out.println("Item model written to " + items);
        }
    }

    static List<Box> item() {
        var boxes = new ArrayList<Box>();
        for (Box b : print()) boxes.add(new Box(b.name, b.x1 - 8, b.y1 - 4, b.z1 + 1, b.x2 - 8, b.y2 - 4, b.z2 + 1, b.faces));
        for (Box b : vise()) boxes.add(new Box(b.name, b.x1 + 8, b.y1 - 4, b.z1 + 1, b.x2 + 8, b.y2 - 4, b.z2 + 1, b.faces));
        return boxes;
    }
    static final String ITEM_DISPLAY = """
            ,
              "display": {
                "gui": {"rotation": [30, 215, 0], "translation": [0, 0, 0], "scale": [0.42, 0.42, 0.42]},
                "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.14, 0.14, 0.14]},
                "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.28, 0.28, 0.28]},
                "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
                "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.22, 0.22, 0.22]},
                "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.22, 0.22, 0.22]}
              }""";

    static BufferedImage render(List<Box> boxes, Map<String, BufferedImage> textures, double yaw, double pitch, double scale) {
        double t = Math.toRadians(yaw), p = Math.toRadians(pitch);
        double[] d = {-Math.sin(t) * Math.cos(p), -Math.sin(p), Math.cos(t) * Math.cos(p)};
        double[] r = {-Math.cos(t), 0, -Math.sin(t)};
        double[] u = {r[1] * d[2] - r[2] * d[1], r[2] * d[0] - r[0] * d[2], r[0] * d[1] - r[1] * d[0]};
        double minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9;
        for (Box b : boxes) for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? b.x1 : b.x2, y = (i & 2) == 0 ? b.y1 : b.y2, z = (i & 4) == 0 ? b.z1 : b.z2;
            double sx = x * r[0] + y * r[1] + z * r[2], sy = x * u[0] + y * u[1] + z * u[2];
            minX = Math.min(minX, sx); maxX = Math.max(maxX, sx); minY = Math.min(minY, sy); maxY = Math.max(maxY, sy);
        }
        int pad = 12, W = (int) Math.ceil((maxX - minX) * scale) + 2 * pad, H = (int) Math.ceil((maxY - minY) * scale) + 2 * pad;
        var image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        double[] depth = new double[W * H];
        java.util.Arrays.fill(depth, Double.MAX_VALUE);
        for (Box b : boxes) for (var e : b.faces.entrySet()) {
            String side = e.getKey();
            Face face = e.getValue();
            BufferedImage tex = textures.get(face.texture);
            double shade = switch (side) { case "up" -> 1.0; case "down" -> 0.5; case "north", "south" -> 0.8; default -> 0.6; };
            double[] n = switch (side) {
                case "up" -> new double[] {0, 1, 0}; case "down" -> new double[] {0, -1, 0};
                case "north" -> new double[] {0, 0, -1}; case "south" -> new double[] {0, 0, 1};
                case "west" -> new double[] {-1, 0, 0}; default -> new double[] {1, 0, 0};
            };
            if (n[0] * d[0] + n[1] * d[1] + n[2] * d[2] >= 0) continue;
            int steps = 24;
            double span = Math.max(Math.max(b.x2 - b.x1, b.y2 - b.y1), b.z2 - b.z1);
            int count = (int) Math.ceil(span * steps);
            for (int i = 0; i <= count; i++) for (int j = 0; j <= count; j++) {
                double a = (i + 0.5) / (count + 1), c = (j + 0.5) / (count + 1);
                double[] at = point(b, side, a, c);
                double tu = face.u1 + a * (face.u2 - face.u1), tv = face.v1 + c * (face.v2 - face.v1);
                int px = Math.floorMod((int) Math.floor(tu), 16), py = Math.floorMod((int) Math.floor(tv), 16);
                int argb = tex.getRGB(px, py);
                if ((argb >>> 24) < 128) continue;
                double sx = at[0] * r[0] + at[1] * r[1] + at[2] * r[2], sy = at[0] * u[0] + at[1] * u[1] + at[2] * u[2];
                double dz = at[0] * d[0] + at[1] * d[1] + at[2] * d[2];
                int X = (int) Math.round((sx - minX) * scale) + pad, Y = (int) Math.round((maxY - sy) * scale) + pad;
                int color = shadeColor(argb, shade);
                for (int oy = -1; oy <= 1; oy++) for (int ox = -1; ox <= 1; ox++) {
                    int xx = X + ox, yy = Y + oy;
                    if (xx < 0 || yy < 0 || xx >= W || yy >= H) continue;
                    if (dz < depth[yy * W + xx] - 1e-6) { depth[yy * W + xx] = dz; image.setRGB(xx, yy, color); }
                }
            }
        }
        return image;
    }
    static double[] point(Box b, String side, double a, double c) {
        return switch (side) {
            case "up" -> new double[] {lerp(b.x1, b.x2, a), b.y2, lerp(b.z1, b.z2, c)};
            case "down" -> new double[] {lerp(b.x1, b.x2, a), b.y1, lerp(b.z2, b.z1, c)};
            case "north" -> new double[] {lerp(b.x2, b.x1, a), lerp(b.y2, b.y1, c), b.z1};
            case "south" -> new double[] {lerp(b.x1, b.x2, a), lerp(b.y2, b.y1, c), b.z2};
            case "west" -> new double[] {b.x1, lerp(b.y2, b.y1, c), lerp(b.z1, b.z2, a)};
            default -> new double[] {b.x2, lerp(b.y2, b.y1, c), lerp(b.z2, b.z1, a)};
        };
    }
    static double lerp(double from, double to, double f) { return from + (to - from) * f; }
    static int shadeColor(int argb, double shade) {
        int r = (int) (((argb >> 16) & 255) * shade), g = (int) (((argb >> 8) & 255) * shade), b = (int) ((argb & 255) * shade);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static BufferedImage sheet(Map<String, BufferedImage> textures) {
        String[] names = {"top", "edge", "bottom", "leg", "shelf", "rack_vise", "rack_print", "blueprint", "vise"};
        int s = 7, cell = 16 * s, gap = 12, label = 16;
        var image = new BufferedImage(names.length * (cell + gap) + gap, cell + label + 2 * gap, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(0x2A2D34));
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        for (int i = 0; i < names.length; i++) {
            int x = gap + i * (cell + gap);
            g.setColor(Color.WHITE);
            g.drawString(names[i], x, gap + 11);
            g.drawImage(textures.get(names[i]).getScaledInstance(cell, cell, java.awt.Image.SCALE_REPLICATE), x, gap + label, null);
        }
        g.dispose();
        return image;
    }

    static String model(List<Box> boxes, String extra) {
        var json = new StringBuilder("{\n  \"parent\": \"block/block\",\n  \"textures\": {\n    \"particle\": \"beyondthecosmos:block/workbench_top\"");
        var used = new java.util.TreeSet<String>();
        for (Box b : boxes) for (Face face : b.faces.values()) used.add(face.texture);
        for (String name : used) json.append(",\n    \"").append(name).append("\": \"beyondthecosmos:block/workbench_").append(name).append('"');
        json.append("\n  },\n  \"elements\": [");
        String[] order = {"down", "up", "north", "south", "west", "east"};
        for (int i = 0; i < boxes.size(); i++) {
            Box b = boxes.get(i);
            json.append(i == 0 ? "\n" : ",\n").append("    {\"name\": \"").append(b.name).append("\", \"from\": [").append(n(b.x1)).append(", ")
                    .append(n(b.y1)).append(", ").append(n(b.z1)).append("], \"to\": [").append(n(b.x2)).append(", ").append(n(b.y2))
                    .append(", ").append(n(b.z2)).append("], \"faces\": {");
            boolean first = true;
            for (String side : order) {
                Face face = b.faces.get(side);
                if (face == null) continue;
                json.append(first ? "\n" : ",\n").append("      \"").append(side).append("\": {\"uv\": [").append(n(face.u1)).append(", ")
                        .append(n(face.v1)).append(", ").append(n(face.u2)).append(", ").append(n(face.v2)).append("], \"texture\": \"#")
                        .append(face.texture).append("\"}");
                first = false;
            }
            json.append("\n    }}");
        }
        return json.append("\n  ]").append(extra).append("\n}\n").toString();
    }
    static String n(double v) { return v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v); }
}
