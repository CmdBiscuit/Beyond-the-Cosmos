package com.beyondthecosmos.client.space;

import java.nio.ByteBuffer;
import org.lwjgl.BufferUtils;

/** Where Jupiter's storms stand over a deck of its cloud. */
final class StormNoise {
    static final int SIZE = 512;
    static final double SPAN = 8192;
    private static final int CELLS = 6;
    static final double CELL = SPAN / CELLS;
    private static float[] towers, storm, hollows, phase;
    private static final float[][][] MAPS = new float[2][][];
    private static int made = -1;

    static synchronized ByteBuffer build(int which) {
        field(which);
        ByteBuffer bytes = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        for (int i = 0; i < SIZE * SIZE; i++)
            bytes.put((byte) byteOf(towers[i])).put((byte) byteOf(storm[i])).put((byte) byteOf(hollows[i])).put((byte) byteOf(phase[i]));
        return bytes.flip();
    }

    static float tower(double x, double z) { field(); return sample(towers, x, z); }
    static float storm(double x, double z) { field(); return sample(storm, x, z); }
    private static void field() { field(GiantLook.storms()); }
    static float phase(double x, double z) {
        field();
        int tx = Math.floorMod((int) Math.floor(x / SPAN * SIZE), SIZE), tz = Math.floorMod((int) Math.floor(z / SPAN * SIZE), SIZE);
        return phase[tz * SIZE + tx];
    }

    private static float sample(float[] values, double x, double z) {
        double u = x / SPAN * SIZE - 0.5, v = z / SPAN * SIZE - 0.5;
        int x0 = (int) Math.floor(u), z0 = (int) Math.floor(v);
        float fx = (float) (u - x0), fz = (float) (v - z0);
        float a = values[Math.floorMod(z0, SIZE) * SIZE + Math.floorMod(x0, SIZE)], b = values[Math.floorMod(z0, SIZE) * SIZE + Math.floorMod(x0 + 1, SIZE)];
        float c = values[Math.floorMod(z0 + 1, SIZE) * SIZE + Math.floorMod(x0, SIZE)], d = values[Math.floorMod(z0 + 1, SIZE) * SIZE + Math.floorMod(x0 + 1, SIZE)];
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    private static synchronized void field(int which) {
        if (made == which) return;
        made = which;
        if (MAPS[which] != null) { towers = MAPS[which][0]; storm = MAPS[which][1]; hollows = MAPS[which][2]; phase = MAPS[which][3]; return; }
        int count = SIZE * SIZE;
        float[] high = new float[count], deep = new float[count], turn = new float[count];
        float cell = (float) (SPAN / CELLS);
        for (int tz = 0; tz < SIZE; tz++) for (int tx = 0; tx < SIZE; tx++) {
            float x = (tx + 0.5f) / SIZE * (float) SPAN, z = (tz + 0.5f) / SIZE * (float) SPAN;
            int cx = (int) Math.floor(x / cell), cz = (int) Math.floor(z / cell);
            float best = 0, inStorm = 0, bestPhase = 0, nearest = Float.MAX_VALUE;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                int nx = cx + dx, nz = cz + dz;
                int h = hash(Math.floorMod(nx, CELLS), Math.floorMod(nz, CELLS), 0, 71);
                if (which == 0 && (h >>> 20 & 1023) < 102) continue;
                if (which == 1 && (h >>> 20 & 1023) >= 146) continue;
                float px = (nx + 0.22f + 0.56f * (h & 1023) / 1023f) * cell, pz = (nz + 0.22f + 0.56f * (h >>> 10 & 1023) / 1023f) * cell;
                int g = hash(h, 5, 9, 13);
                float radius = 420 + 150 * (g & 1023) / 1023f, height = 0.8f + 0.2f * (g >>> 10 & 1023) / 1023f;
                float distance = (float) Math.hypot(px - x, pz - z);
                float own = turret(distance / radius, height);
                int turrets = 2 + (g >>> 20 & 3);
                for (int k = 0; k < turrets; k++) {
                    int t = hash(h, k, 17, 29);
                    double angle = (t & 1023) / 1023.0 * 2 * Math.PI;
                    float out = radius * (0.55f + 0.5f * (t >>> 10 & 1023) / 1023f), r = 230 + 150 * (t >>> 20 & 1023) / 1023f;
                    int s = hash(t, 3, 31, 37);
                    float tall = Math.min(height * (0.4f + 0.45f * (s & 1023) / 1023f), r / 430f);
                    float ox = px + out * (float) Math.cos(angle), oz = pz + out * (float) Math.sin(angle);
                    own = smoothMax(own, turret((float) Math.hypot(ox - x, oz - z) / r, tall));
                }
                best = smoothMax(best, own);
                float reach = distance / radius;
                inStorm = Math.max(inStorm, 1 - smoothstep(0.55f, 1.6f, reach));
                if (reach < nearest) { nearest = reach; bestPhase = (hash(h, 41, 43, 47) & 1023) / 1023f; }
            }
            int i = tz * SIZE + tx;
            high[i] = Math.min(best, 1);
            deep[i] = inStorm;
            turn[i] = bestPhase;
        }
        high = blur(high, 1);
        deep = blur(deep, 2);
        float[] around = blur(blur(high, 10), 10), between = new float[count];
        for (int i = 0; i < count; i++) between[i] = clamp((around[i] - high[i]) * 2.2f + 0.15f);
        towers = high; storm = deep; hollows = between; phase = turn;
        MAPS[which] = new float[][] {high, deep, between, turn};
    }

    private static float turret(float d, float height) {
        if (d >= 1) return 0;
        float crown = d < 0.4f ? 1 + 0.06f * (1 - (d / 0.4f) * (d / 0.4f)) : 1;
        return height * crown * (1 - smoothstep(0.4f, 1, d)) / 1.06f;
    }

    private static float smoothMax(float a, float b) {
        float k = 0.08f, h = Math.clamp(0.5f + 0.5f * (a - b) / k, 0, 1);
        return b + (a - b) * h + k * h * (1 - h);
    }
    private static float smoothstep(float from, float to, float value) {
        float t = Math.clamp((value - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float[] blur(float[] values, int radius) {
        float[] across = new float[values.length], down = new float[values.length];
        float scale = 1f / (2 * radius + 1);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            float sum = 0;
            for (int k = -radius; k <= radius; k++) sum += values[y * SIZE + Math.floorMod(x + k, SIZE)];
            across[y * SIZE + x] = sum * scale;
        }
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            float sum = 0;
            for (int k = -radius; k <= radius; k++) sum += across[Math.floorMod(y + k, SIZE) * SIZE + x];
            down[y * SIZE + x] = sum * scale;
        }
        return down;
    }

    private static int hash(int x, int y, int z, int seed) {
        int h = x * 0x27d4eb2d ^ y * 0x165667b1 ^ z * 0x9e3779b1 ^ seed * 0x85ebca6b;
        h ^= h >>> 15; h *= 0x2c1b3c6d; h ^= h >>> 12; h *= 0x297a2d39; h ^= h >>> 15;
        return h;
    }
    private static float clamp(float value) { return Math.clamp(value, 0, 1); }
    private static int byteOf(float value) { return Math.round(clamp(value) * 255); }

    private StormNoise() {}
}
