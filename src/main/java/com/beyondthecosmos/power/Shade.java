package com.beyondthecosmos.power;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What blocks let through between a solar panel and the Sun. */
public final class Shade {
    public static final int REACH = 96;

    public static double toward(Level level, BlockPos own, Vec3 from, Vec3 way) {
        double light = 1;
        int x = Mth.floor(from.x), y = Mth.floor(from.y), z = Mth.floor(from.z);
        int stepX = way.x > 0 ? 1 : -1, stepY = way.y > 0 ? 1 : -1, stepZ = way.z > 0 ? 1 : -1;
        double nextX = next(from.x, x, way.x), nextY = next(from.y, y, way.y), nextZ = next(from.z, z, way.z);
        double eachX = Math.abs(1 / way.x), eachY = Math.abs(1 / way.y), eachZ = Math.abs(1 / way.z);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 3 * REACH; i++) {
            if (nextX < nextY && nextX < nextZ) { x += stepX; nextX += eachX; }
            else if (nextY < nextZ) { y += stepY; nextY += eachY; }
            else { z += stepZ; nextZ += eachZ; }
            if (Math.abs(x - from.x) > REACH || Math.abs(y - from.y) > REACH || Math.abs(z - from.z) > REACH) break;
            if (y > level.getMaxBuildHeight() || y < level.getMinBuildHeight()) break;
            at.set(x, y, z);
            if (at.equals(own)) continue;
            if (!level.isLoaded(at)) break;
            BlockState state = level.getBlockState(at);
            if (state.isAir()) continue;
            int dims = state.getLightBlock(level, at);
            if (dims >= 15) return 0;
            if (state.canOcclude()) {
                if (state.getOcclusionShape(level, at).clip(from, from.add(way.scale(4 * REACH)), at) != null) return 0;
                continue;
            }
            light *= 1 - dims / 15.0;
            if (light < 0.01) return 0;
        }
        return light;
    }
    private static double next(double from, int block, double way) {
        if (way > 0) return (block + 1 - from) / way;
        if (way < 0) return (from - block) / -way;
        return Double.POSITIVE_INFINITY;
    }

    private Shade() {}
}
