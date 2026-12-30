package com.beyondthecosmos.spacecraft;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Walkable hull collision, in model coordinates. */
public final class PathfinderHull {
    public static final double WING = 1.25;
    private static final AABB[] SOLIDS = {
            art(-18, 10, -38, 18, 12, 40),
            art(-4, 17, -64, 4, 23, -57),
            art(-9, 15, -57, 9, 26, -48),
            art(-15, 12, -48, 15, 31, -38),
            art(-24, 12, -38, 24, 36, 10),
            art(-24, 36, -30, 24, 37, 6),
            art(-20, 37, -30, 20, 49, 6),
            art(-24, 36, 6, 24, 38, 10),
            art(-14, 34, 6, 14, 47, 12),
            art(-22, 12, 10, 22, 34, 40),
            art(-10, 34, 12, 10, 44, 26),
            art(-7, 34, 26, 7, 38, 38),
            art(-16, 12, 40, 16, 30, 48),
            art(-12, 15, 48, 12, 29, 52),
            art(-2, 30, 26, 2, 62, 52),
            art(-36, 16, -12, -24, 20, 10), art(24, 16, -12, 36, 20, 10),
            art(-36, 16, 10, -22, 20, 40), art(22, 16, 10, 36, 20, 40),
            art(-46, 17, 2, -36, 21, 40), art(36, 17, 2, 46, 21, 40),
            art(-54, 18, 16, -46, 22, 40), art(46, 18, 16, 54, 22, 40),
            art(-59, 14, 24, -54, 34, 40), art(54, 14, 24, 59, 34, 40),
            art(-36, 6, 3, -26, 16, 52), art(26, 6, 3, 36, 16, 52),
            art(-26, 10, 4, -22, 16, 38), art(22, 10, 4, 26, 16, 38),
            art(-5, 0, -46, 5, 14, -39),
            art(-34, 0, 22, -28, 8, 30), art(28, 0, 22, 34, 8, 30)};

    private static AABB art(double x0, double y0, double z0, double x1, double y1, double z1) {
        double shift = 6;
        return new AABB(x0 / 16, y0 / 16, (z0 + shift) / 16, x1 / 16, y1 / 16, (z1 + shift) / 16);
    }

    public static boolean aboard(PathfinderEntity craft, Vec3 feet) {
        Vec3 p = craft.worldToModel(feet);
        return Math.abs(p.x) < PathfinderEntity.WIDTH / 2 + 0.3 && p.y > -0.6 && p.y < PathfinderEntity.HEIGHT + 0.6
                && Math.abs(p.z) < PathfinderEntity.LENGTH / 2 + 0.3;
    }

    public record Push(Vec3 feet, boolean x, boolean y, boolean z, boolean supported) {}

    public static boolean blocks(PathfinderEntity craft, Vec3 feet, double radius, double height) {
        Vec3 local = craft.worldToModel(feet);
        for (AABB solid : SOLIDS) if (inside(solid, local, radius, height)) return true;
        return false;
    }

    private static final double SLACK = 1.0E-4;
    private static boolean inside(AABB solid, Vec3 p, double r, double h) {
        return p.x > solid.minX - r + SLACK && p.x < solid.maxX + r - SLACK && p.y > solid.minY - h + SLACK && p.y < solid.maxY - SLACK
                && p.z > solid.minZ - r + SLACK && p.z < solid.maxZ + r - SLACK;
    }

    public static Push resolve(PathfinderEntity craft, Vec3 feet, double radius, double height, double stepHeight) {
        Vec3 p = craft.worldToModel(feet);
        boolean bx = false, by = false, bz = false, supported = false;
        for (int pass = 0; pass < 3; pass++) {
            boolean moved = false;
            for (AABB solid : SOLIDS) {
                if (!inside(solid, p, radius, height)) continue;
                double up = solid.maxY - p.y, down = p.y - (solid.minY - height);
                double west = p.x - (solid.minX - radius), east = solid.maxX + radius - p.x;
                double north = p.z - (solid.minZ - radius), south = solid.maxZ + radius - p.z;
                double horizontal = Math.min(Math.min(west, east), Math.min(north, south));
                if (up <= stepHeight + 1.0E-6 || up <= Math.min(horizontal, down)) {
                    p = new Vec3(p.x, solid.maxY, p.z); by = true; supported = true;
                } else if (down <= horizontal) {
                    p = new Vec3(p.x, solid.minY - height, p.z); by = true;
                } else if (Math.min(west, east) <= Math.min(north, south)) {
                    p = new Vec3(west < east ? solid.minX - radius : solid.maxX + radius, p.y, p.z); bx = true;
                } else {
                    p = new Vec3(p.x, p.y, north < south ? solid.minZ - radius : solid.maxZ + radius); bz = true;
                }
                moved = true;
            }
            if (!moved) break;
        }
        if (!supported) for (AABB solid : SOLIDS) {
            if (Math.abs(p.y - solid.maxY) < 1.0E-3 && p.x > solid.minX - radius && p.x < solid.maxX + radius
                    && p.z > solid.minZ - radius && p.z < solid.maxZ + radius) { supported = true; break; }
        }
        return new Push(craft.modelToWorld(p), bx, by, bz, supported);
    }

    public static boolean near(PathfinderEntity craft, Entity entity) {
        return craft.getBoundingBox().inflate(1).intersects(entity.getBoundingBox());
    }
    private PathfinderHull() {}
}
