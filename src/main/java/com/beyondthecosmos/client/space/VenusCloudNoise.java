package com.beyondthecosmos.client.space;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.lwjgl.BufferUtils;

/** The noise Venus's volumetric clouds are made of, worked out in code, never an image. */
final class VenusCloudNoise {
    static final int VOLUME = 64, MAP = 1024;

    record Fields(ByteBuffer map, ByteBuffer volume) {}

    static Fields build() {
        return new Fields(map(), volume());
    }

    private static ByteBuffer map() {
        int count = MAP * MAP;
        float[] heaps = new float[count], lumps = new float[count];
        for (int y = 0; y < MAP; y++) for (int x = 0; x < MAP; x++) {
            float u = (x + 0.5f) / MAP, v = (y + 0.5f) / MAP;
            int i = y * MAP + x;
            heaps[i] = heaped(u, v, 1);
            lumps[i] = heaped(u, v, 11);
        }
        normalise(heaps);
        normalise(lumps);
        heaps = blur(heaps, 1);
        lumps = blur(lumps, 1);
        float[] hollows = hollows(heaps), under = hollows(lumps);
        ByteBuffer bytes = BufferUtils.createByteBuffer(count * 4);
        for (int i = 0; i < count; i++)
            bytes.put((byte) byteOf(heaps[i])).put((byte) byteOf(lumps[i])).put((byte) byteOf(hollows[i])).put((byte) byteOf(under[i]));
        return bytes.flip();
    }

    private static float heaped(float u, float v, int seed) {
        float big = domes(u, v, 9, seed, 0.5f, 0.82f, 0.45f);
        float middle = domes(u, v, 22, seed + 1, 0.5f, 0.85f, 0.35f);
        float small = domes(u, v, 52, seed + 2, 0.5f, 0.9f, 0.3f);
        return 0.55f * big + 0.28f * middle * (0.45f + 0.55f * big) + 0.17f * small * (0.35f + 0.65f * Math.max(big, middle));
    }

    private static float domes(float u, float v, int period, int seed, float least, float most, float lowest) {
        float x = u * period, y = v * period;
        int cx = (int) Math.floor(x), cy = (int) Math.floor(y);
        float best = 0;
        for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
            int nx = cx + dx, ny = cy + dy;
            int h = hash(Math.floorMod(nx, period), Math.floorMod(ny, period), 0, seed);
            float px = nx + (h & 1023) / 1023f, py = ny + (h >>> 10 & 1023) / 1023f;
            int g = hash(h, seed, 7, 3);
            float radius = least + (most - least) * (g & 1023) / 1023f, height = lowest + (1 - lowest) * (g >>> 10 & 1023) / 1023f;
            float ddx = (px - x) / radius, ddy = (py - y) / radius, r2 = ddx * ddx + ddy * ddy;
            if (r2 < 1) best = Math.max(best, height * (float) Math.pow(1 - r2, 0.6));
        }
        return best;
    }

    private static float[] hollows(float[] heights) {
        float[] around = blur(blur(heights, 12), 12);
        float[] hollow = new float[heights.length];
        for (int i = 0; i < heights.length; i++) hollow[i] = clamp((around[i] - heights[i]) * 3.5f + 0.1f);
        return hollow;
    }

    private static float[] blur(float[] values, int radius) {
        float[] across = new float[values.length], down = new float[values.length];
        float scale = 1f / (2 * radius + 1);
        for (int y = 0; y < MAP; y++) for (int x = 0; x < MAP; x++) {
            float sum = 0;
            for (int k = -radius; k <= radius; k++) sum += values[y * MAP + Math.floorMod(x + k, MAP)];
            across[y * MAP + x] = sum * scale;
        }
        for (int y = 0; y < MAP; y++) for (int x = 0; x < MAP; x++) {
            float sum = 0;
            for (int k = -radius; k <= radius; k++) sum += across[Math.floorMod(y + k, MAP) * MAP + x];
            down[y * MAP + x] = sum * scale;
        }
        return down;
    }

    private static void normalise(float[] values) {
        double sum = 0;
        float high = 0;
        for (float value : values) { sum += value; high = Math.max(high, value); }
        float mean = (float) (sum / values.length), scale = Math.min(0.5f / Math.max(mean, 1.0e-4f), 1 / Math.max(high, 1.0e-4f));
        for (int i = 0; i < values.length; i++) values[i] = clamp(values[i] * scale);
    }

    private static ByteBuffer volume() {
        int count = VOLUME * VOLUME * VOLUME;
        float[] cells = new float[count], masses = new float[count], fine = new float[count];
        float[] creased = new float[count], creasedFine = new float[count];
        for (int z = 0; z < VOLUME; z++) for (int y = 0; y < VOLUME; y++) for (int x = 0; x < VOLUME; x++) {
            float u = (x + 0.5f) / VOLUME, v = (y + 0.5f) / VOLUME, w = (z + 0.5f) / VOLUME;
            int i = (z * VOLUME + y) * VOLUME + x;
            Cells big = cells(u, v, w, 4, 4), middle = cells(u, v, w, 8, 5), small = cells(u, v, w, 16, 6);
            cells[i] = big.rounded() * 0.55f + middle.rounded() * 0.3f + small.rounded() * 0.15f;
            creased[i] = big.creased() * 0.55f + middle.creased() * 0.3f + small.creased() * 0.15f;
            float perlin = 0.5f + 0.5f * (perlin(u, v, w, 2, 1) * 0.57f + perlin(u, v, w, 4, 2) * 0.29f + perlin(u, v, w, 8, 3) * 0.14f);
            masses[i] = clamp(perlin * 0.65f + worley(u, v, w, 4, 7) * 0.5f - 0.2f);
            Cells finer = cells(u, v, w, 8, 12), finest = cells(u, v, w, 16, 13);
            fine[i] = finer.rounded() * 0.6f + finest.rounded() * 0.4f;
            creasedFine[i] = finer.creased() * 0.6f + finest.creased() * 0.4f;
        }
        stretch(creased);
        stretch(masses);
        stretch(creasedFine);
        spreadLike(cells, creased);
        spreadLike(fine, creasedFine);
        ByteBuffer bytes = BufferUtils.createByteBuffer(count * 4);
        for (int i = 0; i < count; i++)
            bytes.put((byte) byteOf(cells[i])).put((byte) byteOf(masses[i])).put((byte) 0).put((byte) byteOf(fine[i]));
        return bytes.flip();
    }

    private static void stretch(float[] values) {
        float[] sorted = values.clone();
        Arrays.sort(sorted);
        float low = sorted[sorted.length / 100], high = sorted[sorted.length - 1 - sorted.length / 100];
        for (int i = 0; i < values.length; i++) values[i] = clamp((values[i] - low) / Math.max(1.0e-4f, high - low));
    }

    private static void spreadLike(float[] values, float[] target) {
        long[] ranked = new long[values.length];
        for (int i = 0; i < values.length; i++) ranked[i] = (long) Float.floatToIntBits(values[i]) << 32 | i;
        Arrays.sort(ranked);
        float[] sorted = target.clone();
        Arrays.sort(sorted);
        for (int rank = 0; rank < values.length; rank++) values[(int) ranked[rank]] = sorted[rank];
    }

    private static float perlin(float u, float v, float w, int period, int seed) {
        float x = u * period, y = v * period, z = w * period;
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
        float fx = x - x0, fy = y - y0, fz = z - z0;
        float sx = fade(fx), sy = fade(fy), sz = fade(fz);
        float total = 0;
        for (int k = 0; k < 2; k++) for (int j = 0; j < 2; j++) for (int i = 0; i < 2; i++) {
            int h = hash(Math.floorMod(x0 + i, period), Math.floorMod(y0 + j, period), Math.floorMod(z0 + k, period), seed);
            float dot = gradient(h, fx - i, fy - j, fz - k);
            total += dot * (i == 0 ? 1 - sx : sx) * (j == 0 ? 1 - sy : sy) * (k == 0 ? 1 - sz : sz);
        }
        return total;
    }

    private static float worley(float u, float v, float w, int period, int seed) {
        float x = u * period, y = v * period, z = w * period;
        int cx = (int) Math.floor(x), cy = (int) Math.floor(y), cz = (int) Math.floor(z);
        float best = 9;
        for (int dz = -1; dz <= 1; dz++) for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
            int nx = cx + dx, ny = cy + dy, nz = cz + dz;
            int h = hash(Math.floorMod(nx, period), Math.floorMod(ny, period), Math.floorMod(nz, period), seed);
            float px = nx + (h & 1023) / 1023f, py = ny + (h >>> 10 & 1023) / 1023f, pz = nz + (h >>> 20 & 1023) / 1023f;
            float ddx = px - x, ddy = py - y, ddz = pz - z;
            best = Math.min(best, ddx * ddx + ddy * ddy + ddz * ddz);
        }
        return clamp(1 - (float) Math.sqrt(best));
    }

    private record Cells(float creased, float rounded) {}

    private static Cells cells(float u, float v, float w, int period, int seed) {
        float x = u * period, y = v * period, z = w * period;
        int cx = (int) Math.floor(x), cy = (int) Math.floor(y), cz = (int) Math.floor(z);
        double nearest = 9, sum = 0;
        for (int dz = -1; dz <= 1; dz++) for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
            int nx = cx + dx, ny = cy + dy, nz = cz + dz;
            int h = hash(Math.floorMod(nx, period), Math.floorMod(ny, period), Math.floorMod(nz, period), seed);
            float px = nx + (h & 1023) / 1023f, py = ny + (h >>> 10 & 1023) / 1023f, pz = nz + (h >>> 20 & 1023) / 1023f;
            float ddx = px - x, ddy = py - y, ddz = pz - z;
            double distance = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
            nearest = Math.min(nearest, distance);
            sum += Math.exp(-8 * distance);
        }
        return new Cells(clamp(1 - (float) nearest), clamp(1 - (float) (-Math.log(sum) / 8)));
    }

    private static float fade(float t) { return t * t * t * (t * (t * 6 - 15) + 10); }
    private static float gradient(int h, float x, float y, float z) {
        return switch (Math.floorMod(h, 12)) {
            case 0 -> x + y; case 1 -> -x + y; case 2 -> x - y; case 3 -> -x - y;
            case 4 -> x + z; case 5 -> -x + z; case 6 -> x - z; case 7 -> -x - z;
            case 8 -> y + z; case 9 -> -y + z; case 10 -> y - z; default -> -y - z;
        };
    }
    private static int hash(int x, int y, int z, int seed) {
        int h = x * 0x27D4EB2D ^ y * 0x165667B1 ^ z * 0x61C88647 ^ seed * 0x9E3779B9;
        h ^= h >>> 15; h *= 0x85EBCA6B; h ^= h >>> 13; h *= 0xC2B2AE35; h ^= h >>> 16;
        return h & 0x7FFFFFFF;
    }
    private static float clamp(float value) { return Math.clamp(value, 0, 1); }
    private static int byteOf(float value) { return Math.round(clamp(value) * 255); }

    private VenusCloudNoise() {}
}
