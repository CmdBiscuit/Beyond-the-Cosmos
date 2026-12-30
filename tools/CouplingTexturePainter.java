import java.awt.image.BufferedImage;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/** Paints the coupling parts' textures. */
public final class CouplingTexturePainter {
    private static final Map<Character, Integer> PALETTE = Map.ofEntries(
            Map.entry('.', 0x00000000),
            Map.entry('k', 0xFF26292D), Map.entry('i', 0xFF3E4349), Map.entry('I', 0xFF6E767E), Map.entry('H', 0xFF7E868E),
            Map.entry('J', 0xFFA3ABB2), Map.entry('W', 0xFFD3D8DC),
            Map.entry('O', 0xFFA9B1B6), Map.entry('o', 0xFF2A2E33),
            Map.entry('y', 0xFFE8B21E), Map.entry('n', 0xFF1A140E),
            Map.entry('s', 0xFF2E2824), Map.entry('S', 0xFF4A403A), Map.entry('e', 0xFF7A3A18), Map.entry('E', 0xFFB0602A),
            Map.entry('C', 0xFF4FB8C4), Map.entry('c', 0xFF2F8794), Map.entry('a', 0xFF5E4A22), Map.entry('A', 0xFF8F6E2C),
            Map.entry('G', 0xFF39C552), Map.entry('Q', 0xFFB6F7BE));

    private static final String[] STACK_SIDE = {
            "WWWWWWWWWWWWWWWW",
            "yyyynnnnyyyynnnn",
            "nyyyynnnnyyyynnn",
            "nnyyyynnnnyyyynn",
            "kkkkkkkkkkkkkkkk",
            "JJJJJJJJJJJJJJJJ",
            "IIHIIIIIIIHIIIII",
            "IOIIIOIIIOIIIOII",
            "IoIIIoIIIoIIIoII",
            "IIIIIIHIIIIIIIHI",
            "iiiiiiiiiiiiiiii",
            "JJJJJJJJJJJJJJJJ",
            "IIHIIIIIIHIIIIII",
            "IIIIIHIIIIIIIHII",
            "iiiiiiiiiiiiiiii",
            "kkkkkkkkkkkkkkkk"};
    private static final String[] STACK_SIDE_FIRED = {
            "SSiSSSSiSSSSSiSS",
            "ssSsseessSsssSes",
            "sesssssEsssessss",
            "SsssSsssssSssssS",
            "kkkkkkkkkkkkkkkk",
            "IIIISIIIIIISIIII",
            "ISHIIIIISIHIIISI",
            "IOIIIOIIIOIIIOII",
            "IoIIIoIIIoIIIoII",
            "IIIIIIHIIIIIIIHI",
            "iiiiiiiiiiiiiiii",
            "JJJJJJJJJJJJJJJJ",
            "IIHIIIIIIHIIIIII",
            "IIIIIHIIIIIIIHII",
            "iiiiiiiiiiiiiiii",
            "kkkkkkkkkkkkkkkk"};
    private static final String[] STACK_FRONT = {
            "kiiiiiiiiiiiiiik",
            "iWJJJJJJJJJJJJIi",
            "iJIIIIIIIIIIIIIi",
            "iJIIIIIOOIIIIIIi",
            "iJIIOIIooIIOIIIi",
            "iJIIoIIIIIIoIIIi",
            "iJIIIIyynnIIIIIi",
            "iJIOIIynnyIIOIIi",
            "iJIoIInnyyIIoIIi",
            "iJIIIInyynIIIIIi",
            "iJIIOIIIIIIOIIIi",
            "iJIIoIIIIIIoIIIi",
            "iJIIIIIOOIIIIIIi",
            "iJIIIIIooIIIIIIi",
            "iIIIIIIIIIIIIIIi",
            "kiiiiiiiiiiiiiik"};
    private static final String[] STACK_FRONT_FIRED = {
            "kiiiiiiiiiiiiiik",
            "iSJJJJJJJJJJJJIi",
            "iJIIISIIIIISIIIi",
            "iJIIIISkkSIIIIIi",
            "iJIIkSSssSSkIIIi",
            "iJISsIssssIsSIIi",
            "iJIISsseesssIIIi",
            "iJIkSseEEesSkIIi",
            "iJISsseEEessSIIi",
            "iJIISssesssSIIIi",
            "iJIIkSSssSSkIIIi",
            "iJIISIISSIISIIIi",
            "iJIIIISkkSIIIIIi",
            "iJIIIIISSIIIIIIi",
            "iIIIIIIIIIIIIIIi",
            "kiiiiiiiiiiiiiik"};
    private static final String[] STACK_BACK = {
            "kiiiiiiiiiiiiiik",
            "iWJJJJJJJJJJJJIi",
            "iJOIIIIIIIIIIOIi",
            "iJoIIIIHIIIIIoIi",
            "iJIIIIIIIIIHIIIi",
            "iJIIHIIIIIIIIIIi",
            "iJIIIIIIIHIIIIIi",
            "iJIIIIIIIIIIIHIi",
            "iJIHIIIIIIIIIIIi",
            "iJIIIIIHIIIIIIIi",
            "iJIIIIIIIIIIHIIi",
            "iJIIIHIIIIIIIIIi",
            "iJOIIIIIIIIIIOIi",
            "iJoIIIIIIHIIIoIi",
            "iIIIIIIIIIIIIIIi",
            "kiiiiiiiiiiiiiik"};
    private static final String[] RADIAL_FRONT = {
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIkJJJJJJJJkIII",
            "IIIJyyyynnnniIII",
            "IIIJnyyyynnniIII",
            "IIIJnnyyyynniIII",
            "IIIJnnnOOyyniIII",
            "IIIJnnnooyyyiIII",
            "IIIJynnnnyyyiIII",
            "IIIJyynnnnyyiIII",
            "IIIJyyynnnnyiIII",
            "IIIkiiiiiiiikIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII"};
    private static final String[] RADIAL_BACK = {
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIkJJJJJJJJJJkII",
            "IIJOIIIIIIIIOiII",
            "IIJoIIIIIIIIoiII",
            "IIJIIIIHIIIIIiII",
            "IIJIIIIIIIHIIiII",
            "IIJIHIIIIIIIIiII",
            "IIJIIIIIHIIIIiII",
            "IIJIIIIIIIIHIiII",
            "IIJIIHIIIIIIIiII",
            "IIJOIIIIIIIIOiII",
            "IIJoIIIIIIIIoiII",
            "IIkiiiiiiiiiikII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII"};
    private static final String[] RADIAL_BODY = {
            "JJJJJJJJJJJJJJJJ",
            "IIIHIIIIIIIHIIII",
            "IIIIIIIHIIIIIIIH",
            "IHIIIIIIIIIIHIII",
            "IIIIIHIIIIIIIIII",
            "IIIIIIIIIHIIIIII",
            "HIIIIIIIIIIIIIHI",
            "IIIHIIIIIIHIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIHIIIIIIIIHI",
            "IIHIIIIIIIHIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIHIIIIIHII",
            "IHIIIIIIIIIIIIII",
            "IIIIIIIIIHIIIIII",
            "iiiiiiiiiiiiiiii"};
    private static final String[] RADIAL_SCORCH = {
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIkSSSSkIIIII",
            "IIIIISsseSSIIIII",
            "IIIIISseEsSIIIII",
            "IIIIISsEesSIIIII",
            "IIIIISSesSSIIIII",
            "IIIIIkSSSSkIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII",
            "IIIIIIIIIIIIIIII"};

    private static final String[] PORT_FRONT = {
            "kiiiiiiiiiiiiiik",
            "iAaIIWWyyJJIHAai",
            "iaaIWWWWJJJJIaai",
            "iIIWWkkkkkkJJIHi",
            "iIWWkiiiiiikJJIi",
            "iWWkiiiiiiiikJJi",
            "iWWkiiIJJIiikJJi",
            "iWWkiiJWJJiikJHi",
            "iWJkiiJJJHiikHHi",
            "iJJkiiIJHIiikHHi",
            "iJJkiiiiiiiikHHi",
            "iIJJkiiiiiikHHIi",
            "iHIJJkkkkkkHHIIi",
            "iAaIJJJJHHHHIAai",
            "iaaHIJJHHHHIIaai",
            "kiiiiiiiiiiiiiik"};
    private static final String[] PORT_SIDE = {
            "WWWWWWWWWWWWWWWW",
            "JJJJJJJJJJJJJJJJ",
            "IIIHIIIIIIIHIIII",
            "kkkkkkkkkkkkkkkk",
            "CCCCCCCCCCCCCCCC",
            "cccccccccccccccc",
            "kkkkkkkkkkkkkkkk",
            "JJJJJJJJJJJJJJJJ",
            "IIHIIIIIIIHIIIII",
            "IOIIIOIIIOIIIOII",
            "IoIIIoIIIoIIIoII",
            "IIIIIIHIIIIIIIHI",
            "IIHIIIIIIIHIIIII",
            "IIIIIHIIIIIIIHII",
            "iiiiiiiiiiiiiiii",
            "kkkkkkkkkkkkkkkk"};

    private static String[] docked(String[] rows) {
        String[] lit = new String[rows.length];
        for (int k = 0; k < rows.length; k++) lit[k] = rows[k].replace('A', 'Q').replace('a', 'G');
        return lit;
    }
    private static String[] dockedBand(String[] rows) {
        String[] lit = new String[rows.length];
        for (int k = 0; k < rows.length; k++) lit[k] = rows[k].replace('C', 'Q').replace('c', 'G');
        return lit;
    }

    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : "src/main/resources/assets/beyondthecosmos/textures");
        Map<String, String[]> blocks = new LinkedHashMap<>();
        blocks.put("stack_decoupler_side", STACK_SIDE);
        blocks.put("stack_decoupler_side_fired", STACK_SIDE_FIRED);
        blocks.put("stack_decoupler_front", STACK_FRONT);
        blocks.put("stack_decoupler_front_fired", STACK_FRONT_FIRED);
        blocks.put("stack_decoupler_back", STACK_BACK);
        blocks.put("radial_decoupler_front", RADIAL_FRONT);
        blocks.put("radial_decoupler_back", RADIAL_BACK);
        blocks.put("radial_decoupler_body", RADIAL_BODY);
        blocks.put("radial_decoupler_scorch", RADIAL_SCORCH);
        blocks.put("docking_port_front", PORT_FRONT);
        blocks.put("docking_port_front_docked", docked(PORT_FRONT));
        blocks.put("docking_port_side", PORT_SIDE);
        blocks.put("docking_port_side_docked", dockedBand(PORT_SIDE));
        for (var entry : blocks.entrySet()) write(grid(entry.getKey(), entry.getValue()), new File(root, "block/" + entry.getKey() + ".png"));
    }

    private static BufferedImage grid(String name, String[] rows) {
        if (rows.length != 16) throw new IllegalArgumentException(name + ": " + rows.length + " rows, not 16");
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            if (rows[y].length() != 16) throw new IllegalArgumentException(name + " row " + y + ": " + rows[y].length() + " pixels, not 16");
            for (int x = 0; x < 16; x++) {
                Integer colour = PALETTE.get(rows[y].charAt(x));
                if (colour == null) throw new IllegalArgumentException(name + " row " + y + ": no colour '" + rows[y].charAt(x) + "'");
                image.setRGB(x, y, colour);
            }
        }
        return image;
    }
    private static void write(BufferedImage image, File file) throws Exception {
        file.getParentFile().mkdirs();
        if (!ImageIO.write(image, "png", file)) throw new IllegalStateException("No PNG writer");
        System.out.println("Wrote " + file);
    }
}
