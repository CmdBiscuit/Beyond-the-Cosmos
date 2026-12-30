package com.beyondthecosmos.client.space;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.stream.IntStream;

/** The blocks of a world built of blocks. */
public final class VoxelAtlas {
    public static final int DATUM = 64;
    public static final int TILE_LEVELS = 3;
    private static final int HEIGHT_SAMPLES = 3, COLOUR_SAMPLES = 4;

    public interface Ground { double y(double x, double y, double z); }
    public enum Kind { GROUND, RELIEF, EARTH }
    public record Spec(Kind kind, Ground ground, double step, int low, int high, float[] relief, int reliefWidth, int reliefHeight) {
        public static Spec ground(Ground ground, double step) { return new Spec(Kind.GROUND, ground, step, 0, 0, null, 0, 0); }
        public static Spec relief(float[] map, int width, int height, int low, int high) { return new Spec(Kind.RELIEF, null, 1, low, high, map, width, height); }
        public static Spec earth() { return new Spec(Kind.EARTH, null, 1, 0, 0, null, 0, 0); }
    }
    public record Result(byte[][] levels, int lowest, int highest) {}

    public static double[][] axes(int face) {
        return switch (face) {
            case 0 -> new double[][] {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}};
            case 1 -> new double[][] {{-1, 0, 0}, {0, 0, 1}, {0, 1, 0}};
            case 2 -> new double[][] {{0, 1, 0}, {1, 0, 0}, {0, 0, -1}};
            case 3 -> new double[][] {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}};
            case 4 -> new double[][] {{0, 0, 1}, {1, 0, 0}, {0, 1, 0}};
            default -> new double[][] {{0, 0, -1}, {-1, 0, 0}, {0, 1, 0}};
        };
    }
    public static double[] direction(int face, int n, double i, double j) {
        double[][] a = axes(face);
        double u = Math.tan((i * 2 / n - 1) * Math.PI / 4), v = Math.tan((j * 2 / n - 1) * Math.PI / 4);
        double x = a[0][0] + u * a[1][0] + v * a[2][0], y = a[0][1] + u * a[1][1] + v * a[2][1], z = a[0][2] + u * a[1][2] + v * a[2][2];
        double length = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / length, y / length, z / length};
    }

    public static Result build(int n, ByteBuffer photo, int width, int height, double lonOffset, Spec spec) {
        int count = 6 * n * n;
        float[] red = new float[count], green = new float[count], blue = new float[count], ground = new float[count];
        IntStream.range(0, 6 * n).parallel().forEach(row -> {
            int face = row / n, j = row % n;
            for (int i = 0; i < n; i++) {
                int at = row * n + i;
                double r = 0, g = 0, b = 0;
                for (int sb = 0; sb < COLOUR_SAMPLES; sb++) for (int sa = 0; sa < COLOUR_SAMPLES; sa++) {
                    double[] d = direction(face, n, i + (sa + 0.5) / COLOUR_SAMPLES, j + (sb + 0.5) / COLOUR_SAMPLES);
                    double[] c = photoAt(photo, width, height, lonOffset, d);
                    r += c[0];
                    g += c[1];
                    b += c[2];
                }
                int samples = COLOUR_SAMPLES * COLOUR_SAMPLES;
                red[at] = (float) (r / samples);
                green[at] = (float) (g / samples);
                blue[at] = (float) (b / samples);
                if (spec.kind == Kind.GROUND) {
                    double sum = 0;
                    for (int sb = 0; sb < HEIGHT_SAMPLES; sb++) for (int sa = 0; sa < HEIGHT_SAMPLES; sa++) {
                        double[] d = direction(face, n, i + (sa + 0.5) / HEIGHT_SAMPLES, j + (sb + 0.5) / HEIGHT_SAMPLES);
                        sum += spec.ground.y(d[0], d[1], d[2]);
                    }
                    ground[at] = (float) (sum / (HEIGHT_SAMPLES * HEIGHT_SAMPLES));
                }
            }
        });
        int[] level = levels(n, spec, photo, width, height, lonOffset, red, green, blue, ground);
        byte[] atlas = new byte[3 * n * 2 * n * 4];
        int lowest = 255, highest = 0;
        for (int face = 0; face < 6; face++) for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            int at = (face * n + j) * n + i, to = (((face / 3) * n + j) * 3 * n + (face % 3) * n + i) * 4;
            atlas[to] = (byte) Math.round(Math.clamp(red[at], 0, 255));
            atlas[to + 1] = (byte) Math.round(Math.clamp(green[at], 0, 255));
            atlas[to + 2] = (byte) Math.round(Math.clamp(blue[at], 0, 255));
            atlas[to + 3] = (byte) level[at];
            lowest = Math.min(lowest, level[at]);
            highest = Math.max(highest, level[at]);
        }
        byte[][] levels = new byte[TILE_LEVELS + 1][];
        levels[0] = atlas;
        for (int k = 1; k <= TILE_LEVELS; k++) levels[k] = halve(levels[k - 1], (3 * n) >> (k - 1), (2 * n) >> (k - 1));
        return new Result(levels, lowest, highest);
    }

    private static int[] levels(int n, Spec spec, ByteBuffer photo, int width, int height, double lonOffset, float[] red, float[] green,
                                float[] blue, float[] ground) {
        int count = 6 * n * n;
        int[] level = new int[count];
        switch (spec.kind) {
            case GROUND -> {
                for (int at = 0; at < count; at++) level[at] = clampLevel(Math.round((ground[at] - 64) / spec.step) + DATUM);
            }
            case RELIEF -> forEachBlock(n, (at, d) -> {
                double t = Math.clamp(mapAt(spec.relief, spec.reliefWidth, spec.reliefHeight, turned(d, lonOffset)), 0, 1);
                level[at] = clampLevel(DATUM + spec.low + Math.round(t * (spec.high - spec.low)));
            });
            case EARTH -> {
                float[][] maps = earthMaps(photo, width, height), rough = roughnessMaps(photo, width, height);
                forEachBlock(n, (at, d) -> {
                    double[] onMap = turned(d, lonOffset);
                    level[at] = earthLevel(red[at], green[at], blue[at], mapAt(maps[0], INLAND_WIDTH, INLAND_HEIGHT, onMap),
                            mapAt(maps[1], INLAND_WIDTH, INLAND_HEIGHT, onMap), mapAt(maps[2], INLAND_WIDTH, INLAND_HEIGHT, onMap),
                            mapAt(maps[3], INLAND_WIDTH, INLAND_HEIGHT, onMap), mapAt(rough[0], ROUGH_WIDTH, ROUGH_HEIGHT, onMap),
                            mapAt(rough[1], ROUGH_WIDTH, ROUGH_HEIGHT, onMap));
                });
            }
        }
        return level;
    }
    private interface BlockWork { void at(int at, double[] middle); }
    private static void forEachBlock(int n, BlockWork work) {
        IntStream.range(0, 6 * n).parallel().forEach(row -> {
            int face = row / n, j = row % n;
            for (int i = 0; i < n; i++) work.at(row * n + i, direction(face, n, i + 0.5, j + 0.5));
        });
    }
    private static int clampLevel(long level) { return (int) Math.clamp(level, 0, 255); }

    static final int INLAND_WIDTH = 512, INLAND_HEIGHT = 256;

    static boolean sea(double red, double green, double blue) { return blue > red * 1.25 + 10 && blue > green * 0.95; }
    static boolean ice(double red, double green, double blue) {
        return Math.min(red, Math.min(green, blue)) > 165 && Math.max(red, Math.max(green, blue)) - Math.min(red, Math.min(green, blue)) < 50;
    }
    static int earthLevel(double red, double green, double blue, double inland, double iceShare, double landShare, double lush,
                          double rough, double roughAround) {
        boolean ice = ice(red, green, blue);
        int raised = (int) Math.round(Math.clamp(iceShare * 1.6, 0, 1) * 4);
        if (sea(red, green, blue) && !ice) {
            if (landShare > 0.8) return DATUM + (int) Math.round(Math.clamp((landShare - 0.5) / 0.45, 0, 1) * 4 * 0.7 + roughAround * 6) + raised;
            return DATUM;
        }
        return DATUM + 1 + (int) Math.round(inland * 4 * (1 - 0.7 * lush) + rough * 6) + raised;
    }
    static final int ROUGH_WIDTH = 1024, ROUGH_HEIGHT = 512;
    static float[][] roughnessMaps(ByteBuffer photo, int width, int height) {
        int w = ROUGH_WIDTH, h = ROUGH_HEIGHT;
        float[] spread = new float[w * h], land = new float[w * h];
        IntStream.range(0, h).parallel().forEach(r -> {
            for (int c = 0; c < w; c++) {
                double sum = 0, squares = 0;
                int count = 0, all = 0;
                for (int y = r * height / h; y < (r + 1) * height / h; y++)
                    for (int x = c * width / w; x < (c + 1) * width / w; x++) {
                        int at = (y * width + x) * 4;
                        double red = photo.get(at) & 0xff, green = photo.get(at + 1) & 0xff, blue = photo.get(at + 2) & 0xff;
                        all++;
                        if (sea(red, green, blue) && !ice(red, green, blue)) continue;
                        double light = 0.3 * red + 0.59 * green + 0.11 * blue;
                        sum += light;
                        squares += light * light;
                        count++;
                    }
                if (all > 0 && count * 2 >= all) {
                    double mean = sum / count;
                    spread[r * w + c] = (float) Math.sqrt(Math.max(squares / count - mean * mean, 0));
                    land[r * w + c] = 1;
                }
            }
        });
        int lands = 0;
        for (float l : land) if (l > 0) lands++;
        float[] sorted = new float[Math.max(lands, 1)];
        for (int k = 0, s = 0; k < w * h; k++) if (land[k] > 0) sorted[s++] = spread[k];
        Arrays.sort(sorted);
        float lo = sorted[sorted.length * 3 / 4], hi = Math.max(sorted[sorted.length - 1 - sorted.length / 100], lo + 1);
        float[] rough = new float[w * h];
        for (int k = 0; k < w * h; k++) rough[k] = land[k] > 0 ? (float) Math.clamp((spread[k] - lo) / (hi - lo), 0, 1) : 0;
        for (int pass = 0; pass < 2; pass++) rough = blur(rough, w, h, 2);
        float[] wide = rough, share = land;
        for (int pass = 0; pass < 2; pass++) {
            wide = blur(wide, w, h, 3);
            share = blur(share, w, h, 3);
        }
        float[] around = new float[w * h];
        for (int k = 0; k < w * h; k++) around[k] = share[k] > 0.05f ? Math.min(wide[k] / share[k], 1) : 0;
        return new float[][] {rough, around};
    }
    static float[][] earthMaps(ByteBuffer photo, int width, int height) {
        int w = INLAND_WIDTH, h = INLAND_HEIGHT;
        float[] land = new float[w * h], snow = new float[w * h], green = new float[w * h];
        int sx = Math.max(1, width / w), sy = Math.max(1, height / h);
        for (int r = 0; r < h; r++) for (int c = 0; c < w; c++) {
            int landSamples = 0, iceSamples = 0, all = 0;
            double lead = 0;
            for (int y = r * height / h; y < (r + 1) * height / h; y += Math.max(1, sy / 3))
                for (int x = c * width / w; x < (c + 1) * width / w; x += Math.max(1, sx / 3)) {
                    int at = (y * width + x) * 4;
                    double red = photo.get(at) & 0xff, g = photo.get(at + 1) & 0xff, blue = photo.get(at + 2) & 0xff;
                    boolean ice = ice(red, g, blue);
                    if (!sea(red, g, blue) || ice) {
                        landSamples++;
                        lead += Math.clamp((g - Math.max(red, blue)) / 30, 0, 1);
                    }
                    if (ice) iceSamples++;
                    all++;
                }
            land[r * w + c] = all == 0 ? 0 : (float) landSamples / all;
            snow[r * w + c] = all == 0 ? 0 : (float) iceSamples / all;
            green[r * w + c] = landSamples == 0 ? 0 : (float) (lead / landSamples);
        }
        float[] lush = green;
        for (int pass = 0; pass < 2; pass++) lush = blur(lush, w, h, 1);
        float[] blurred = land.clone();
        for (int pass = 0; pass < 3; pass++) blurred = blur(blurred, w, h, 6);
        float[] inland = new float[w * h];
        for (int k = 0; k < w * h; k++) inland[k] = land[k] < 0.5f ? 0 : (float) Math.clamp((blurred[k] - 0.5) / 0.45, 0, 1);
        float[] iceShare = snow;
        for (int pass = 0; pass < 2; pass++) iceShare = blur(iceShare, w, h, 2);
        return new float[][] {inland, iceShare, blurred, lush};
    }
    private static float[] blur(float[] in, int w, int h, int radius) {
        float[] across = new float[w * h], out = new float[w * h];
        for (int r = 0; r < h; r++) {
            double lat = (0.5 - (r + 0.5) / h) * Math.PI;
            int reach = (int) Math.min(w / 2 - 1, Math.round(radius / Math.max(Math.cos(lat), 0.15)));
            for (int c = 0; c < w; c++) {
                double sum = 0;
                for (int k = -reach; k <= reach; k++) sum += in[r * w + Math.floorMod(c + k, w)];
                across[r * w + c] = (float) (sum / (2 * reach + 1));
            }
        }
        for (int r = 0; r < h; r++) for (int c = 0; c < w; c++) {
            double sum = 0;
            int count = 0;
            for (int k = -radius; k <= radius; k++) {
                int rr = r + k;
                if (rr < 0 || rr >= h) continue;
                sum += across[rr * w + c];
                count++;
            }
            out[r * w + c] = (float) (sum / count);
        }
        return out;
    }

    private static double[] turned(double[] d, double lonOffset) {
        double c = Math.cos(lonOffset), s = Math.sin(lonOffset);
        return new double[] {d[0] * c + d[2] * s, d[1], -d[0] * s + d[2] * c};
    }
    static double mapAt(float[] map, int w, int h, double[] d) {
        double lon = Math.atan2(-d[2], d[0]), lat = Math.asin(Math.clamp(d[1], -1, 1));
        double x = (lon / (2 * Math.PI) + 0.5) * w - 0.5, y = Math.clamp((0.5 - lat / Math.PI) * h - 0.5, 0, h - 1);
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), y1 = Math.min(y0 + 1, h - 1);
        double fx = x - x0, fy = y - y0;
        int xa = Math.floorMod(x0, w), xb = Math.floorMod(x0 + 1, w);
        double top = map[y0 * w + xa] * (1 - fx) + map[y0 * w + xb] * fx, bottom = map[y1 * w + xa] * (1 - fx) + map[y1 * w + xb] * fx;
        return top * (1 - fy) + bottom * fy;
    }
    static double[] photoAt(ByteBuffer photo, int width, int height, double lonOffset, double[] d) {
        double lon = Math.atan2(-d[2], d[0]) + lonOffset, lat = Math.asin(Math.clamp(d[1], -1, 1));
        double u = lon / (2 * Math.PI) + 0.5;
        u -= Math.floor(u);
        double x = u * width - 0.5, y = Math.clamp((0.5 - lat / Math.PI) * height - 0.5, 0, height - 1);
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        double fx = x - x0, fy = y - y0;
        double[] c = new double[3];
        for (int dy = 0; dy < 2; dy++) for (int dx = 0; dx < 2; dx++) {
            int px = Math.floorMod(x0 + dx, width), py = Math.min(y0 + dy, height - 1);
            double weight = (dx == 0 ? 1 - fx : fx) * (dy == 0 ? 1 - fy : fy);
            int at = (py * width + px) * 4;
            for (int k = 0; k < 3; k++) c[k] += (photo.get(at + k) & 0xff) * weight;
        }
        return c;
    }
    static byte[] halve(byte[] source, int width, int height) {
        int w = width / 2, h = height / 2;
        byte[] out = new byte[w * h * 4];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int red = 0, green = 0, blue = 0, high = 0;
            for (int dy = 0; dy < 2; dy++) for (int dx = 0; dx < 2; dx++) {
                int at = ((2 * y + dy) * width + 2 * x + dx) * 4;
                red += source[at] & 0xff;
                green += source[at + 1] & 0xff;
                blue += source[at + 2] & 0xff;
                high = Math.max(high, source[at + 3] & 0xff);
            }
            int to = (y * w + x) * 4;
            out[to] = (byte) ((red + 2) / 4);
            out[to + 1] = (byte) ((green + 2) / 4);
            out[to + 2] = (byte) ((blue + 2) / 4);
            out[to + 3] = (byte) high;
        }
        return out;
    }

    private VoxelAtlas() {}
}
