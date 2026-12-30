import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Paints the launch smoke's puffs, pixel by pixel by rule as the other painters do. */
public final class LaunchSmokePainter {
    public static void main(String[] args) throws Exception {
        File out = new File(args.length > 0 ? args[0] : "textures", "particle");
        out.mkdirs();
        for (int k = 0; k < 8; k++) ImageIO.write(puff(k), "png", new File(out, "launch_smoke_" + k + ".png"));
    }

    private static BufferedImage puff(int seed) {
        Random random = new Random(0x5EEDL + seed * 7919L);
        int count = 3 + random.nextInt(3);
        double[][] lumps = new double[count][];
        lumps[0] = new double[] {8 + random.nextGaussian() * 0.5, 8 + random.nextGaussian() * 0.5, 4.4 + random.nextDouble() * 1.1};
        for (int i = 1; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2, reach = 2.6 + random.nextDouble() * 1.8, radius = 2.3 + random.nextDouble() * 1.5;
            double cx = Math.clamp(8 + Math.cos(angle) * reach, 0.7 + radius, 15.3 - radius);
            double cy = Math.clamp(8 + Math.sin(angle) * reach, 0.7 + radius, 15.3 - radius);
            lumps[i] = new double[] {cx, cy, radius};
        }
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double px = x + 0.5, py = y + 0.5, inside = -1;
            for (double[] lump : lumps) inside = Math.max(inside, 1 - Math.hypot(px - lump[0], py - lump[1]) / lump[2]);
            if (inside <= 0) continue;
            double grain = hash(x + 16 * seed, y);
            if (inside < 0.14 && grain < 0.25) continue;
            int step = inside < 0.14 ? 0 : inside < 0.36 ? 1 : inside < 0.62 ? 2 : 3;
            if (grain > 0.86 && step < 3) step++;
            else if (grain < 0.1 && step > 1) step--;
            int tone = new int[] {204, 220, 237, 251}[step], alpha = step == 0 ? 120 : step == 1 ? 228 : 255;
            image.setRGB(x, y, alpha << 24 | tone << 16 | tone << 8 | tone);
        }
        return image;
    }

    private static double hash(int x, int y) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) / (double) (1L << 53);
    }
}
