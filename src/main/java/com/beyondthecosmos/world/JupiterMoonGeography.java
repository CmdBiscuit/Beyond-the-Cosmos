package com.beyondthecosmos.world;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.world.JupiterMoonLandforms.Moon;
import com.beyondthecosmos.world.JupiterMoonLandforms.Region;
import net.minecraft.world.phys.Vec3;

/** The ground of Jupiter's four big moons, column by column. */
public final class JupiterMoonGeography {
    public record Column(double height, Region region, double lava, double iceBottom, double seafloor) {}

    private static final class Slot { Moon moon; long x = Long.MIN_VALUE, z; Column column; }
    private static final ThreadLocal<Slot[]> CACHE = ThreadLocal.withInitial(() -> {
        Slot[] slots = new Slot[256];
        for (int i = 0; i < slots.length; i++) slots[i] = new Slot();
        return slots;
    });

    public static CelestialBody body(Moon moon) {
        return moon == JupiterMoonLandforms.IO ? CelestialBodies.IO : moon == JupiterMoonLandforms.EUROPA ? CelestialBodies.EUROPA
                : moon == JupiterMoonLandforms.GANYMEDE ? CelestialBodies.GANYMEDE : CelestialBodies.CALLISTO;
    }
    public static Moon moon(CelestialBody body) {
        return body == CelestialBodies.IO ? JupiterMoonLandforms.IO : body == CelestialBodies.EUROPA ? JupiterMoonLandforms.EUROPA
                : body == CelestialBodies.GANYMEDE ? JupiterMoonLandforms.GANYMEDE : body == CelestialBodies.CALLISTO ? JupiterMoonLandforms.CALLISTO : null;
    }

    public static Vec3 groundOf(Moon moon, double lat, double lon) {
        CelestialBody body = body(moon);
        double[] d = JupiterMoonLandforms.direction(lat, lon);
        double toFace = body.halfSize() / Math.max(Math.abs(d[0]), Math.max(Math.abs(d[1]), Math.abs(d[2])));
        Vec3 space = body.center(0).add(body.toSpaceDirection(new Vec3(d[0], d[1], d[2]).scale(toFace), 0));
        return body.surfacePosition(space, 0, 0, 0);
    }

    public static Column at(Moon moon, double blockX, double blockZ) {
        long x = (long) Math.floor(blockX), z = (long) Math.floor(blockZ);
        Slot slot = CACHE.get()[(int) ((x & 15) << 4 | (z & 15))];
        if (slot.moon == moon && slot.x == x && slot.z == z) return slot.column;
        Column column = compute(moon, x + 0.5, z + 0.5);
        slot.moon = moon; slot.x = x; slot.z = z; slot.column = column;
        return column;
    }

    private static Column compute(Moon moon, double blockX, double blockZ) {
        Vec3 direction = body(moon).bodyDirectionAt(blockX, blockZ);
        var field = JupiterMoonLandforms.ground(moon, direction.x, direction.y, direction.z);
        double height = field.height();
        Region region = field.region();
        double lava = field.lava();
        if (moon == JupiterMoonLandforms.IO) {
            if (region != Region.LAVA_LAKE) {
                height += (noise(moon, blockX / 40, blockZ / 40, 3) - 0.5) * 3 + (noise(moon, blockX / 9, blockZ / 9, 5) - 0.5) * 1.6;
                if (region == Region.LAVA_FLOWS) height += Math.floor((noise(moon, blockX / 6, blockZ / 6, 7) - 0.5) * 3);
                if (field.crags() > 0.05) height += Math.floor(field.crags() * crags(moon, blockX, blockZ));
            }
            height = Math.clamp(height, -40, 300);
            if (!Double.isNaN(lava) && height >= lava) lava = Double.NaN;
            return new Column(height, region, lava, Double.NaN, Double.NaN);
        }
        if (moon == JupiterMoonLandforms.EUROPA) {
            if (field.crags() > 0.25) height += rafts(moon, blockX, blockZ, field.crags());
            height += (noise(moon, blockX / 30, blockZ / 30, 3) - 0.5) * 1.6 + (noise(moon, blockX / 8, blockZ / 8, 5) - 0.5) * 1.2;
            height = Math.clamp(height, JupiterMoonLandforms.OCEAN_TOP + 30, 300);
            return new Column(height, region, Double.NaN, field.iceBottom(), field.seafloor());
        }
        boolean callisto = moon == JupiterMoonLandforms.CALLISTO;
        if (!callisto && field.crags() > 0.2) height += grooves(moon, blockX, blockZ, field);
        double density = callisto ? 1.2 : switch (region) {
            case DARK_TERRAIN -> 1.0;
            case POLAR_FROST -> 0.6;
            case GANYMEDE_FRESH_ICE -> 0.4;
            default -> 0.45;
        };
        height += craters(moon, blockX, blockZ, density);
        if (callisto) height += knobs(moon, blockX, blockZ);
        height += (noise(moon, blockX / 56, blockZ / 56, 3) - 0.5) * 4 + (noise(moon, blockX / 14, blockZ / 14, 5) - 0.5) * 2;
        return new Column(Math.clamp(height, -48, 300), region, Double.NaN, Double.NaN, Double.NaN);
    }

    private static double craters(Moon moon, double x, double z, double density) {
        double change = 0;
        for (int size = 0; size < 2; size++) {
            double cell = size == 0 ? 120 : 44, chance = (size == 0 ? 0.4 : 0.5) * density;
            int seed = 911 + size * 17, gx = (int) Math.floor(x / cell), gz = (int) Math.floor(z / cell);
            for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
                if (hash(moon, cx, cz, 1, seed) > chance) continue;
                double s = hash(moon, cx, cz, 2, seed), radius = size == 0 ? 10 + s * s * 20 : 3 + s * 9;
                double centerX = (cx + 0.15 + 0.7 * hash(moon, cx, cz, 3, seed)) * cell, centerZ = (cz + 0.15 + 0.7 * hash(moon, cx, cz, 4, seed)) * cell;
                double d = Math.hypot(x - centerX, z - centerZ) / radius;
                if (d >= 1.8) continue;
                double fresh = hash(moon, cx, cz, 5, seed), depth = radius * 0.4 * (0.4 + 0.6 * fresh), rim = radius * 0.09 * (0.4 + 0.6 * fresh);
                if (d < 1) change -= depth * (1 - d * d);
                change += rim * (bump(d, 1.0, 0.3) + (d > 1 ? 0.5 * smooth((1.8 - d) / 0.8) : 0));
            }
        }
        return Math.floor(change);
    }

    private static double grooves(Moon moon, double x, double z, JupiterMoonLandforms.Field field) {
        var paint = field.paint();
        double off, spacing;
        if (paint.lineKind == JupiterMoonLandforms.BAND && paint.lineWhole > 0.3) {
            off = paint.line * moon.unit / 0.45;
            spacing = 24;
        } else {
            double cell = 400, best = Double.MAX_VALUE;
            int gx = (int) Math.floor(x / cell), gz = (int) Math.floor(z / cell), bx = 0, bz = 0;
            for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
                double centerX = (cx + 0.15 + 0.7 * hash(moon, cx, cz, 3, 1501)) * cell, centerZ = (cz + 0.15 + 0.7 * hash(moon, cx, cz, 4, 1501)) * cell;
                double d = Math.hypot(x - centerX, z - centerZ);
                if (d < best) { best = d; bx = cx; bz = cz; }
            }
            double angle = hash(moon, bx, bz, 1, 1501) * Math.PI;
            off = x * Math.cos(angle) + z * Math.sin(angle);
            spacing = 18 + 12 * hash(moon, bx, bz, 2, 1501);
        }
        double wave = Math.sin(off / spacing * 2 * Math.PI);
        return Math.floor(3.5 * Math.clamp((field.crags() - 0.2) / 0.5, 0, 1) * Math.signum(wave) * Math.pow(Math.abs(wave), 0.6));
    }

    private static double knobs(Moon moon, double x, double z) {
        double cell = 70, change = 0;
        int gx = (int) Math.floor(x / cell), gz = (int) Math.floor(z / cell);
        for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
            if (hash(moon, cx, cz, 1, 1301) > 0.35) continue;
            double radius = 6 + 10 * hash(moon, cx, cz, 2, 1301);
            double centerX = (cx + 0.2 + 0.6 * hash(moon, cx, cz, 3, 1301)) * cell, centerZ = (cz + 0.2 + 0.6 * hash(moon, cx, cz, 4, 1301)) * cell;
            double d = Math.hypot(x - centerX, z - centerZ) / radius;
            if (d < 1) change = Math.max(change, (3 + 5 * hash(moon, cx, cz, 5, 1301)) * smooth(1 - d));
        }
        return Math.floor(change);
    }

    private static double crags(Moon moon, double x, double z) {
        double n = noise(moon, x / 46, z / 46, 101) * 0.65 + noise(moon, x / 15, z / 15, 102) * 0.35;
        return Math.floor(Math.max(0, n - 0.3) * 40 / 3) * 3;
    }

    private static double rafts(Moon moon, double x, double z, double chaos) {
        double cell = 30;
        int gx = (int) Math.floor(x / cell), gz = (int) Math.floor(z / cell);
        double best = Double.MAX_VALUE, second = Double.MAX_VALUE;
        int bx = 0, bz = 0;
        for (int cx = gx - 1; cx <= gx + 1; cx++) for (int cz = gz - 1; cz <= gz + 1; cz++) {
            double centerX = (cx + 0.15 + 0.7 * hash(moon, cx, cz, 3, 1401)) * cell, centerZ = (cz + 0.15 + 0.7 * hash(moon, cx, cz, 4, 1401)) * cell;
            double d = Math.hypot(x - centerX, z - centerZ);
            if (d < best) { second = best; best = d; bx = cx; bz = cz; } else if (d < second) second = d;
        }
        double edge = (second - best) / 2;
        boolean raft = hash(moon, bx, bz, 1, 1401) < 0.35 + 0.5 * chaos;
        double strength = smooth((chaos - 0.25) / 0.5);
        if (!raft || edge < 2.5) return Math.floor(-1 - 2 * strength * noise(moon, x / 5, z / 5, 1402));
        double top = 2 + 6 * hash(moon, bx, bz, 2, 1401);
        double tilt = (hash(moon, bx, bz, 5, 1401) - 0.5) * 0.12 * (x - bx * cell) + (hash(moon, bx, bz, 6, 1401) - 0.5) * 0.12 * (z - bz * cell);
        return Math.floor((top + tilt) * strength);
    }

    private static double bump(double value, double center, double halfWidth) {
        double t = Math.abs(value - center) / halfWidth;
        return t >= 1 ? 0 : (1 - t * t) * (1 - t * t);
    }
    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private static double noise(Moon moon, double x, double z, int seed) { return JupiterMoonLandforms.noise(x, 0, z, moon.seed * 31 + seed); }
    private static double hash(Moon moon, int x, int y, int z, int seed) { return JupiterMoonLandforms.hash(x, y, z, moon.seed * 31 + seed); }
    private JupiterMoonGeography() {}
}
