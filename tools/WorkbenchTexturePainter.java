import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import javax.imageio.ImageIO;

/** Paints the Workbench's textures. */
public final class WorkbenchTexturePainter {
    private static final Map<Character, Integer> PALETTE = Map.ofEntries(
            Map.entry('.', 0x00000000),
            Map.entry('k', 0xFF22262B), Map.entry('s', 0xFF2A2F35), Map.entry('t', 0xFF30363D), Map.entry('m', 0xFF3E454D),
            Map.entry('n', 0xFF444C55), Map.entry('M', 0xFF4C545D), Map.entry('h', 0xFF59626C), Map.entry('r', 0xFF9EA8B2),
            Map.entry('R', 0xFFC3CBD2),
            Map.entry('d', 0xFF191B1F), Map.entry('e', 0xFF23262B), Map.entry('f', 0xFF2D3137), Map.entry('g', 0xFF3B4047),
            Map.entry('z', 0xFF121316),
            Map.entry('p', 0xFF1C4680), Map.entry('q', 0xFF24579C), Map.entry('Q', 0xFF2F6AB8), Map.entry('w', 0xFF9CC4EA),
            Map.entry('W', 0xFFE6F2FC), Map.entry('x', 0xFFA3221F), Map.entry('X', 0xFFE0574A),
            Map.entry('v', 0xFF1B3442), Map.entry('V', 0xFF27495C), Map.entry('u', 0xFF3A6A82), Map.entry('U', 0xFF5A8EA8),
            Map.entry('o', 0xFF5E3B1E), Map.entry('O', 0xFF85562D), Map.entry('c', 0xFF7E1B17), Map.entry('C', 0xFFB8352A),
            Map.entry('P', 0xFFE06A55), Map.entry('b', 0xFF7C5222), Map.entry('B', 0xFFB8822F), Map.entry('L', 0xFFDDAE4E),
            Map.entry('H', 0xFFF7DB86));

    private static final String[] TOP = {
            "hhhhhhhhhhhhhhhh",
            "hMMMMMMMMMMMMMMM",
            "hMrmmmmmmmmrmmmm",
            "hMmmmmmmmmmmmmmm",
            "hMmmnnnnmmmmmmnn",
            "hMmmmmmmmmmmmmmm",
            "hMmmmmmmnnnnnmmm",
            "hMmmmmmmmmmmmmmm",
            "hMmnnnmmmmmmmmmm",
            "hMmmmmmmmmmnnnnm",
            "hMmmmmmmmmmmmmmm",
            "hMmmmmnnnmmmmmmm",
            "hMmmmmmmmmmmmmmm",
            "hMrmmmmmmmmrmmmm",
            "httttttttttttttt",
            "ssssssssssssssss"};
    private static final String[] EDGE = {
            "hhhhhhhhhhhhhhhh",
            "MMrMMMMMMMMrMMMM",
            "mmmmmmmmmmmmmmmm",
            "ssssssssssssssss",
            "hhhhhhhhhhhhhhhh",
            "MMrMMMMMMMMMMrMM",
            "mmmmmmmmmmmmmmmm",
            "ssssssssssssssss",
            "hMMMMMMMMMMMMMMM",
            "ssssssssssssssss",
            "hhhhhhhhhhhhhhhh",
            "hMMMMMMMMMMMMMMs",
            "hMmmmmmmmmmmmmMs",
            "hMmmmmmmmmmmmmMs",
            "hMMMMMMMMMMMMMMs",
            "ssssssssssssssss"};
    private static final String[] BOTTOM = {
            "ssssssssssssssss",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "smmmmmmmmmmmmmmm",
            "skkkkkkkkkkkkkkk",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "sttttttttttttttt",
            "ssssssssssssssss"};
    private static final String[] LEG = {
            "gfedgfedgfedgfed",
            "gfedgfedgfedgfed",
            "gfedgfedgfedgfed",
            "gfedgfedgfedgfed",
            "hgfdhgfdhgfdhgfd",
            "eddzeddzeddzeddz",
            "gfedgfedgfedgfed",
            "gfedgfedgfedgfed",
            "gfedgfedgfedgfed",
            "gfedgfedgfedgfed",
            "gfedgfedgfedgfed",
            "gfedgfedgfedgfed",
            "gfedgfedgfedgfed",
            "fedzfedzfedzfedz",
            "zzzdzzzdzzzdzzzd",
            "zzzzzzzzzzzzzzzz"};
    private static final String[] SHELF = {
            "tttttttttttttttt",
            "tmmmmmmmmmmmmmmm",
            "tmkmmkmmkmmkmmkm",
            "tmmmmmmmmmmmmmmm",
            "tmmmmmmmmmmmmmmm",
            "tmkmmkmmkmmkmmkm",
            "tmmmmmmmmmmmmmmm",
            "tmmmmmmmmmmmmmmm",
            "tmkmmkmmkmmkmmkm",
            "tmmmmmmmmmmmmmmm",
            "tmmmmmmmmmmmmmmm",
            "tmkmmkmmkmmkmmkm",
            "tmmmmmmmmmmmmmmm",
            "tmmmmmmmmmmmmmmm",
            "tmkmmkmmkmmkmmkm",
            "tmmmmmmmmmmmmmmm"};
    private static final String[] RACK_VISE = {
            "hhhhhhhhhhhhhhhh",
            "tRrrrstrtrtOoLLb",
            "ktkOktkrRrkOotBt",
            "tttOttttRttRrtBb",
            "ktkOktktRtkRrtBt",
            "tttOttttRttRrLBt",
            "ktkoktkrkrkRsLLt",
            "ssssssssssssssss",
            "hhhhhhhhhhhhhhhh",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "ssssssssssssssss"};
    private static final String[] RACK_PRINT = {
            "hhhhhhhhhhhhhhhh",
            "tPCtrtrtLtttttrt",
            "kCctrRrtLBktkHLB",
            "tCctUtUtLtBttLBb",
            "ktRtUtUtLtkBkBbb",
            "ttRtUtUtLtttBttt",
            "ktstututLBBBbtkt",
            "ssssssssssssssss",
            "hhhhhhhhhhhhhhhh",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "hmmmmmmmmmmmmmms",
            "ssssssssssssssss"};
    private static final String[] BLUEPRINT = {
            "qqqqqqqqqqqqqqqq",
            "qqqqqqqqqqqqqqqq",
            "qqqqqqqqqqqqqqqq",
            "qqXqqqqqqqqqqXqq",
            "qqqqqqqQqqqQqqqq",
            "qqqWWqqqqqqqqqqq",
            "qqqqWWqqqqqqqqqq",
            "qqqqWWWWWWWWqqqq",
            "qqwwWWQWWQWWWWqq",
            "qqqqWWWWWWWWqqqq",
            "qqqqWWqqqqqqqqqq",
            "qqqWWqqqqqqqqqqq",
            "qqXqqqqqqqqqqXqq",
            "qqqqqqqqqqqqqqqq",
            "wwwwwwwwwwwwwwww",
            "qqqqqqqqqqqqqqqq"};
    private static final String[] VISE = {
            "hhhhhhhhhhhhhhhh",
            "MMMMMMMMMMMMMMMM",
            "kkkkkkkkkkkkkkkk",
            "MMMMMMMMMMMMMMMM",
            "kkkkkkkkkkkkkkkk",
            "ssssssssssssssss",
            "UUUUUUUUUUUUUUUU",
            "uVVVVVVVVVVVVVVv",
            "uVVVVVVLLVVVVVVv",
            "uVVVVVVBBVVVVVVv",
            "uVVVVVVVVVVVVVVv",
            "vvvvvvvvvvvvvvvv",
            "rsrsrsrsrsrsrsrs",
            "srsrsrsrsrsrsrsr",
            "kRRRRRRRRRRRRRRk",
            "krrrrrrrrrrrrrrk"};

    public static void main(String[] args) throws Exception {
        File out = new File(args.length > 0 ? args[0] : "art/workbench/textures");
        out.mkdirs();
        write(TOP, new File(out, "workbench_top.png"));
        write(EDGE, new File(out, "workbench_edge.png"));
        write(BOTTOM, new File(out, "workbench_bottom.png"));
        write(LEG, new File(out, "workbench_leg.png"));
        write(SHELF, new File(out, "workbench_shelf.png"));
        write(RACK_VISE, new File(out, "workbench_rack_vise.png"));
        write(RACK_PRINT, new File(out, "workbench_rack_print.png"));
        write(BLUEPRINT, new File(out, "workbench_blueprint.png"));
        write(VISE, new File(out, "workbench_vise.png"));
        System.out.println("Workbench textures written to " + out);
    }

    private static void write(String[] rows, File file) throws Exception {
        if (rows.length != 16) throw new IllegalStateException(file.getName() + ": " + rows.length + " rows");
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            if (rows[y].length() != 16) throw new IllegalStateException(file.getName() + " row " + y + ": " + rows[y].length() + " columns");
            for (int x = 0; x < 16; x++) {
                Integer color = PALETTE.get(rows[y].charAt(x));
                if (color == null) throw new IllegalStateException(file.getName() + ": no colour '" + rows[y].charAt(x) + "'");
                image.setRGB(x, y, color);
            }
        }
        ImageIO.write(image, "png", file);
    }
}
