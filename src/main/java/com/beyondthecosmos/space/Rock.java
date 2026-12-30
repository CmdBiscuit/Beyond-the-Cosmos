package com.beyondthecosmos.space;

import com.beyondthecosmos.ores.MissionPiece;
import com.beyondthecosmos.ores.Missions;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.world.CosmosContent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** One rock of the belt as blocks: its shape, and what each block of it is. */
public final class Rock {
    public static final int GRID = 48;
    public final int index;
    public final double half, nearest, farthest;
    public final Belt.Kind kind;
    private final long seed;
    private final float[] radii = new float[6 * (GRID + 1) * (GRID + 1)];

    private Rock(int index) {
        this.index = index;
        this.half = Belt.size(index) / 2;
        this.kind = Belt.kind(index);
        this.seed = Belt.seed(index);
        var random = new SplittableRandom(seed);
        double b = 0.6 + 0.35 * random.nextDouble(), c = 0.45 + (b - 0.45) * random.nextDouble();
        double[] axes = {half, half * b, half * c};
        double[][] turn = rotation(random);
        int bigCraters = 2 + random.nextInt(4), small = 6 + random.nextInt(10);
        double[][] craters = new double[bigCraters + small][];
        for (int k = 0; k < craters.length; k++) {
            double z = random.nextDouble() * 2 - 1, phi = random.nextDouble() * 2 * Math.PI, s = Math.sqrt(1 - z * z);
            boolean big = k < bigCraters;
            double radius = big ? 0.35 + 0.35 * random.nextDouble() : 0.08 + 0.14 * random.nextDouble();
            craters[k] = new double[] {s * Math.cos(phi), z, s * Math.sin(phi), radius, (big ? 0.10 : 0.06) * (0.6 + 0.8 * random.nextDouble())};
        }
        long noise = random.nextLong();
        double low = Double.MAX_VALUE, high = 0;
        for (int f = 0; f < 6; f++) for (int j = 0; j <= GRID; j++) for (int i = 0; i <= GRID; i++) {
            double[] d = cubeDirection(f, 2.0 * i / GRID - 1, 2.0 * j / GRID - 1);
            double x = d[0] * turn[0][0] + d[1] * turn[0][1] + d[2] * turn[0][2];
            double y = d[0] * turn[1][0] + d[1] * turn[1][1] + d[2] * turn[1][2];
            double z = d[0] * turn[2][0] + d[1] * turn[2][1] + d[2] * turn[2][2];
            double r = 1 / Math.sqrt(x * x / (axes[0] * axes[0]) + y * y / (axes[1] * axes[1]) + z * z / (axes[2] * axes[2]));
            double lump = (fbm(d[0] * 1.6, d[1] * 1.6, d[2] * 1.6, noise, 3) - 0.5) * 0.34 + (fbm(d[0] * 5, d[1] * 5, d[2] * 5, noise + 11, 2) - 0.5) * 0.08;
            double dent = 0;
            for (double[] crater : craters) {
                double dot = d[0] * crater[0] + d[1] * crater[1] + d[2] * crater[2];
                double angle = Math.acos(Math.clamp(dot, -1, 1)), u = angle / crater[3];
                if (u < 1) dent -= crater[4] * (1 - u * u);
                else if (u < 1.4) dent += crater[4] * 0.25 * (1.4 - u) / 0.4;
            }
            double radius = Math.max(0.35 * half, r * (1 + lump + dent));
            radii[(f * (GRID + 1) + j) * (GRID + 1) + i] = (float) radius;
            low = Math.min(low, radius);
            high = Math.max(high, radius);
        }
        nearest = low;
        farthest = high + 2;
        rig = rigCorner();
    }

    public final int[] rig;
    public static final double RIG_SIZE = 30, METAL_RIGS = 0.3, STONE_RIGS = 0.15;
    public static final int RIG_REACH = 14;
    private int[] rigCorner() {
        if (2 * half < RIG_SIZE || kind == Belt.Kind.CARBON) return null;
        double share = new SplittableRandom(seed ^ 0x5157_1C0FL).nextDouble();
        if (share >= (kind == Belt.Kind.METAL ? METAL_RIGS : STONE_RIGS)) return null;
        var layout = Missions.Kind.MINING_RIG.layout();
        for (int y = (int) Math.ceil(farthest); y > 0; y--)
            if (!blockAt(0, y, 0).isAir())
                return new int[] {-layout.width / 2, y + 1 - Missions.Kind.MINING_RIG.sink, -layout.depth / 2};
        return null;
    }
    private int fillRig(LevelChunkSection section, int x0, int y0, int z0) {
        if (rig == null) return 0;
        var layout = Missions.Kind.MINING_RIG.layout();
        int set = 0;
        for (int y = 0; y < layout.height; y++) for (int z = 0; z < layout.depth; z++) for (int x = 0; x < layout.width; x++) {
            int lx = rig[0] + x - x0, ly = rig[1] + y - y0, lz = rig[2] + z - z0;
            if (lx < 0 || ly < 0 || lz < 0 || lx > 15 || ly > 15 || lz > 15) continue;
            char c = layout.at(x, y, z);
            if (c == ' ') continue;
            BlockState state = c == '.' ? AIR : MissionPiece.state(layout.legend.get(c));
            section.setBlockState(lx, ly, lz, state, false);
            set++;
        }
        return set;
    }
    public List<int[]> rigChests() {
        if (rig == null) return List.of();
        var layout = Missions.Kind.MINING_RIG.layout();
        var chests = new ArrayList<int[]>();
        for (int y = 0; y < layout.height; y++) for (int z = 0; z < layout.depth; z++) for (int x = 0; x < layout.width; x++)
            if (layout.at(x, y, z) == 'C') chests.add(new int[] {rig[0] + x, rig[1] + y, rig[2] + z});
        return chests;
    }

    private static final Map<Integer, Rock> KEPT = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, Rock> eldest) { return size() > 48; }
    };
    public static Rock of(int index) {
        synchronized (KEPT) {
            Rock rock = KEPT.get(index);
            if (rock == null) {
                rock = new Rock(index);
                KEPT.put(index, rock);
            }
            return rock;
        }
    }

    public double radius(double x, double y, double z) {
        double ax = Math.abs(x), ay = Math.abs(y), az = Math.abs(z);
        int f;
        double u, v, m;
        if (ax >= ay && ax >= az) { m = ax; f = x > 0 ? 0 : 1; u = (x > 0 ? -z : z) / m; v = y / m; }
        else if (ay >= az) { m = ay; f = y > 0 ? 2 : 3; u = x / m; v = (y > 0 ? -z : z) / m; }
        else { m = az; f = z > 0 ? 4 : 5; u = (z > 0 ? x : -x) / m; v = y / m; }
        double gi = (u + 1) / 2 * GRID, gj = (v + 1) / 2 * GRID;
        int i = Math.min(GRID - 1, (int) gi), j = Math.min(GRID - 1, (int) gj);
        double fi = gi - i, fj = gj - j;
        int row = (f * (GRID + 1) + j) * (GRID + 1) + i, next = row + GRID + 1;
        return (radii[row] * (1 - fi) + radii[row + 1] * fi) * (1 - fj) + (radii[next] * (1 - fi) + radii[next + 1] * fi) * fj;
    }
    private static double[] cubeDirection(int f, double u, double v) {
        double x, y, z;
        switch (f) {
            case 0 -> { x = 1; z = -u; y = v; }
            case 1 -> { x = -1; z = u; y = v; }
            case 2 -> { y = 1; x = u; z = -v; }
            case 3 -> { y = -1; x = u; z = v; }
            case 4 -> { z = 1; x = u; y = v; }
            default -> { z = -1; x = -u; y = v; }
        }
        double length = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / length, y / length, z / length};
    }

    public double depth(double x, double y, double z) {
        double r = Math.sqrt(x * x + y * y + z * z);
        if (r < 1.0E-6) return nearest;
        double surface = radius(x / r, y / r, z / r);
        double rough = (hash((int) Math.floor(x / 2), (int) Math.floor(y / 2), (int) Math.floor(z / 2), seed) - 0.5) * Math.min(2.4, 0.6 + half / 120);
        return surface + rough - r;
    }

    public BlockState blockAt(int x, int y, int z) {
        double cx = x + 0.5, cy = y + 0.5, cz = z + 0.5;
        double r2 = cx * cx + cy * cy + cz * cz;
        if (r2 > farthest * farthest) return AIR;
        double depth = depth(cx, cy, cz);
        if (depth < 0) return AIR;
        return material(x, y, z, depth, fbm(cx / 9, cy / 9, cz / 9, seed + 2, 2), Rock.fbm(cx / 14, cy / 14, cz / 14, seed + 3, 2));
    }

    public int fill(LevelChunkSection section, int x0, int y0, int z0) {
        return fillRock(section, x0, y0, z0) + fillRig(section, x0, y0, z0);
    }
    private int fillRock(LevelChunkSection section, int x0, int y0, int z0) {
        double mx = x0 + 8, my = y0 + 8, mz = z0 + 8, middle = Math.sqrt(mx * mx + my * my + mz * mz), reach = 13.9;
        if (middle - reach > farthest) return 0;
        boolean inside = middle + reach + 3 < nearest;
        if (!inside && middle > reach) {
            inside = true;
            for (int c = 0; c < 8 && inside; c++) {
                double cx = x0 + ((c & 1) == 0 ? 0 : 16), cy = y0 + ((c & 2) == 0 ? 0 : 16), cz = z0 + ((c & 4) == 0 ? 0 : 16);
                inside = depth(cx, cy, cz) > 6;
            }
            if (inside) inside = depth(mx, my, mz) > 6;
        }
        int set = 0;
        if (!inside) {
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState state = blockAt(x0 + x, y0 + y, z0 + z);
                if (state.isAir()) continue;
                section.setBlockState(x, y, z, state, false);
                set++;
            }
            return set;
        }
        double[] veins = new double[125], ice = new double[125];
        for (int i = 0; i < 5; i++) for (int j = 0; j < 5; j++) for (int k = 0; k < 5; k++) {
            double sx = x0 + 4 * i, sy = y0 + 4 * j, sz = z0 + 4 * k;
            veins[(i * 5 + j) * 5 + k] = fbm(sx / 9, sy / 9, sz / 9, seed + 2, 2);
            ice[(i * 5 + j) * 5 + k] = fbm(sx / 14, sy / 14, sz / 14, seed + 3, 2);
        }
        double depth = depth(mx, my, mz);
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            double vein = between(veins, x + 0.5, y + 0.5, z + 0.5), cold = between(ice, x + 0.5, y + 0.5, z + 0.5);
            section.setBlockState(x, y, z, material(x0 + x, y0 + y, z0 + z, depth, vein, cold), false);
            set++;
        }
        return set;
    }
    private static double between(double[] samples, double x, double y, double z) {
        double fx = x / 4, fy = y / 4, fz = z / 4;
        int i = Math.min(3, (int) fx), j = Math.min(3, (int) fy), k = Math.min(3, (int) fz);
        double u = fx - i, v = fy - j, w = fz - k;
        double c00 = samples[(i * 5 + j) * 5 + k] * (1 - u) + samples[((i + 1) * 5 + j) * 5 + k] * u;
        double c10 = samples[(i * 5 + j + 1) * 5 + k] * (1 - u) + samples[((i + 1) * 5 + j + 1) * 5 + k] * u;
        double c01 = samples[(i * 5 + j) * 5 + k + 1] * (1 - u) + samples[((i + 1) * 5 + j) * 5 + k + 1] * u;
        double c11 = samples[(i * 5 + j + 1) * 5 + k + 1] * (1 - u) + samples[((i + 1) * 5 + j + 1) * 5 + k + 1] * u;
        return (c00 * (1 - v) + c10 * v) * (1 - w) + (c01 * (1 - v) + c11 * v) * w;
    }

    private BlockState material(int x, int y, int z, double depth, double vein, double cold) {
        double cx = x + 0.5, cy = y + 0.5, cz = z + 0.5;
        double grain = hash(x, y, z, seed + 1);
        double share = depth / Math.max(1, half);
        return switch (kind) {
            case CARBON -> {
                if (depth < 1.6) yield grain < 0.18 ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : Blocks.TUFF.defaultBlockState();
                if (share > 0.32 && cold > 0.58)
                    yield grain < 0.3 ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState();
                if (vein > 0.62 && grain < 0.45) yield Blocks.DEEPSLATE_COAL_ORE.defaultBlockState();
                yield grain < 0.12 ? Blocks.TUFF.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState();
            }
            case STONE -> {
                if (depth < 1.6) yield grain < 0.25 ? Blocks.TUFF.defaultBlockState() : Blocks.ANDESITE.defaultBlockState();
                if (grain < 0.022) yield Blocks.IRON_ORE.defaultBlockState();
                if (grain > 0.9985) yield OresContent.IRIDIUM_ORE.get().defaultBlockState();
                if (grain > 0.994) yield CosmosContent.NICKEL_ORE.get().defaultBlockState();
                if (vein > 0.64) yield Blocks.ANDESITE.defaultBlockState();
                yield Blocks.STONE.defaultBlockState();
            }
            case METAL -> {
                if (depth < 1.2) yield grain < 0.5 ? Blocks.TUFF.defaultBlockState() : Blocks.RAW_IRON_BLOCK.defaultBlockState();
                if (grain > 0.988 - 0.01 * Math.min(1, share)) yield OresContent.IRIDIUM_ORE.get().defaultBlockState();
                if (grain < 0.10 || vein > 0.66) yield CosmosContent.DEEPSLATE_NICKEL_ORE.get().defaultBlockState();
                if (grain > 0.93) yield Blocks.DEEPSLATE_IRON_ORE.defaultBlockState();
                yield Blocks.RAW_IRON_BLOCK.defaultBlockState();
            }
        };
    }
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private static double[][] rotation(SplittableRandom random) {
        double u1 = random.nextDouble(), u2 = random.nextDouble() * 2 * Math.PI, u3 = random.nextDouble() * 2 * Math.PI;
        double a = Math.sqrt(1 - u1), b = Math.sqrt(u1);
        double qx = a * Math.sin(u2), qy = a * Math.cos(u2), qz = b * Math.sin(u3), qw = b * Math.cos(u3);
        return new double[][] {
                {1 - 2 * (qy * qy + qz * qz), 2 * (qx * qy - qz * qw), 2 * (qx * qz + qy * qw)},
                {2 * (qx * qy + qz * qw), 1 - 2 * (qx * qx + qz * qz), 2 * (qy * qz - qx * qw)},
                {2 * (qx * qz - qy * qw), 2 * (qy * qz + qx * qw), 1 - 2 * (qx * qx + qy * qy)}};
    }
    static double fbm(double x, double y, double z, long seed, int octaves) {
        double sum = 0, weight = 0.5, total = 0;
        for (int o = 0; o < octaves; o++) {
            sum += weight * noise(x, y, z, seed + o * 1013L);
            total += weight;
            x *= 2.03; y *= 2.03; z *= 2.03;
            weight *= 0.5;
        }
        return sum / total;
    }
    private static double noise(double x, double y, double z, long seed) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double xf = x - xi, yf = y - yi, zf = z - zi;
        double u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf), w = zf * zf * (3 - 2 * zf);
        double a = lerp(u, hash(xi, yi, zi, seed), hash(xi + 1, yi, zi, seed)), b = lerp(u, hash(xi, yi + 1, zi, seed), hash(xi + 1, yi + 1, zi, seed));
        double c = lerp(u, hash(xi, yi, zi + 1, seed), hash(xi + 1, yi, zi + 1, seed)), e = lerp(u, hash(xi, yi + 1, zi + 1, seed), hash(xi + 1, yi + 1, zi + 1, seed));
        return lerp(w, lerp(v, a, b), lerp(v, c, e));
    }
    static double hash(int x, int y, int z, long seed) {
        long h = seed * 0x9E3779B97F4A7C15L + x * 0xBF58476D1CE4E5B9L + y * 0x94D049BB133111EBL + z * 0xD6E8FEB86659FD93L;
        h ^= h >>> 31; h *= 0x9E3779B97F4A7C15L; h ^= h >>> 29;
        return (h >>> 11) / (double) (1L << 53);
    }
    private static double lerp(double t, double a, double b) { return a + (b - a) * t; }
}
