import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** Relief maps for Jupiter's four moons, read from their photographs. */
public class PhotoReliefPainter {
    static final int W = 1024, H = 512;

    public static void main(String[] args) throws Exception {
        BufferedImage photo = ImageIO.read(new File(args[0]));
        String moon = args[2];
        int pw = photo.getWidth(), ph = photo.getHeight();
        float[] lum = new float[W * H];
        float[][] colour = new float[3][W * H];
        for (int r = 0; r < H; r++) for (int c = 0; c < W; c++) {
            double sr = 0, sg = 0, sb = 0;
            int n = 0;
            for (int y = r * ph / H; y < (r + 1) * ph / H; y++) for (int x = c * pw / W; x < (c + 1) * pw / W; x++) {
                int p = photo.getRGB(x, y);
                sr += (p >> 16) & 255; sg += (p >> 8) & 255; sb += p & 255; n++;
            }
            int at = r * W + c;
            colour[0][at] = (float) (sr / n); colour[1][at] = (float) (sg / n); colour[2][at] = (float) (sb / n);
            lum[at] = (float) ((0.3 * sr + 0.59 * sg + 0.11 * sb) / n);
        }
        float[] small = blur(lum, 2), mid = blur(blur(lum, 4), 4), regional = blur(blur(lum, 10), 10);
        float[] local = new float[W * H];
        for (int i = 0; i < W * H; i++) local[i] = small[i] - mid[i];
        normalize(local);
        regional = regional.clone();
        normalize(regional);
        double wr, bright, dark;
        switch (moon) {
            case "io" -> { wr = 0.35; bright = 0.25; dark = 0.9; }
            case "europa" -> { wr = -0.6; bright = -0.3; dark = -0.2; }
            case "ganymede" -> { wr = -0.6; bright = -0.7; dark = -0.2; }
            case "callisto" -> { wr = -0.25; bright = -0.9; dark = -0.15; }
            default -> throw new IllegalArgumentException("io, europa, ganymede or callisto: " + moon);
        }
        float[] h = new float[W * H];
        for (int i = 0; i < W * H; i++)
            h[i] = (float) (wr * regional[i] + bright * Math.max(local[i], 0) + dark * Math.min(local[i], 0));
        h = blur(h, 1);
        float[] sorted = h.clone();
        Arrays.sort(sorted);
        float lo = sorted[sorted.length / 100], hi = Math.max(sorted[sorted.length - 1 - sorted.length / 100], lo + 1e-6f);
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_BYTE_GRAY);
        float[] t = new float[W * H];
        for (int i = 0; i < W * H; i++) {
            t[i] = Math.clamp((h[i] - lo) / (hi - lo), 0f, 1f);
            out.getRaster().setSample(i % W, i / W, 0, Math.round(t[i] * 255));
        }
        ImageIO.write(out, "png", new File(args[1]));
        System.out.println(args[1] + ": " + moon + " relief written (" + W + " x " + H + ")");
        if (args.length >= 5) preview(t, colour, Integer.parseInt(args[4]), new File(args[3]));
    }

    static void preview(float[] t, float[][] colour, int levels, File file) throws Exception {
        int[] q = new int[W * H];
        for (int i = 0; i < W * H; i++) q[i] = Math.round(t[i] * levels);
        float[][] block = {blur(colour[0], 2), blur(colour[1], 2), blur(colour[2], 2)};
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int r = 0; r < H; r++) for (int c = 0; c < W; c++) {
            int at = r * W + c, west = r * W + (c + W - 1) % W, north = Math.max(r - 1, 0) * W + c;
            int east = r * W + (c + 1) % W, south = Math.min(r + 1, H - 1) * W + c;
            double shade = 1 + 0.22 * Math.clamp((q[at] - q[west]) + (q[at] - q[north]), -3, 3)
                    - 0.08 * Math.clamp((q[east] - q[at]) + (q[south] - q[at]), 0, 3);
            int rr = (int) Math.clamp(block[0][at] * shade, 0, 255), gg = (int) Math.clamp(block[1][at] * shade, 0, 255), bb = (int) Math.clamp(block[2][at] * shade, 0, 255);
            img.setRGB(c, r, (rr << 16) | (gg << 8) | bb);
        }
        ImageIO.write(img, "png", file);
        System.out.println(file + ": preview with " + levels + " levels");
    }

    static void normalize(float[] v) {
        float[] s = v.clone();
        Arrays.sort(s);
        float median = s[s.length / 2], half = Math.max((s[s.length * 98 / 100] - s[s.length * 2 / 100]) / 2, 1e-6f);
        for (int i = 0; i < v.length; i++) v[i] = (v[i] - median) / half;
    }

    static float[] blur(float[] in, int radius) {
        float[] across = new float[W * H], out = new float[W * H];
        for (int r = 0; r < H; r++) {
            double lat = (0.5 - (r + 0.5) / H) * Math.PI;
            int reach = (int) Math.min(W / 2 - 1, Math.round(radius / Math.max(Math.cos(lat), 0.05)));
            double sum = 0;
            for (int k = -reach; k <= reach; k++) sum += in[r * W + Math.floorMod(k, W)];
            for (int c = 0; c < W; c++) {
                across[r * W + c] = (float) (sum / (2 * reach + 1));
                sum += in[r * W + Math.floorMod(c + reach + 1, W)] - in[r * W + Math.floorMod(c - reach, W)];
            }
        }
        for (int c = 0; c < W; c++) for (int r = 0; r < H; r++) {
            double sum = 0;
            int n = 0;
            for (int k = Math.max(0, r - radius); k <= Math.min(H - 1, r + radius); k++) { sum += across[k * W + c]; n++; }
            out[r * W + c] = (float) (sum / n);
        }
        return out;
    }
}
