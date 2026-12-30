package com.beyondthecosmos.spacecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Terrain checks for the automatic pilot. */
public final class PathfinderLandingSite {
    private static final int RADIUS = 3, CLEARANCE = 5;

    public static boolean loaded(ServerLevel level, int x, int z) {
        for (int dx : new int[] {-CLEARANCE, CLEARANCE}) for (int dz : new int[] {-CLEARANCE, CLEARANCE})
            if (level.getChunkSource().getChunkNow((x + dx) >> 4, (z + dz) >> 4) == null) return false;
        return true;
    }

    @Nullable public static BlockPos probe(ServerLevel level, @Nullable PathfinderEntity craft, int x, int z) {
        if (!loaded(level, x, z)) return null;
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int dx = -RADIUS; dx <= RADIUS; dx++) for (int dz = -RADIUS; dz <= RADIUS; dz++) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz);
            if (y <= level.getMinBuildHeight() || y + PathfinderEntity.HEIGHT + 2 >= level.getMaxBuildHeight()) return null;
            BlockPos ground = new BlockPos(x + dx, y - 1, z + dz);
            var state = level.getBlockState(ground);
            if (!state.getFluidState().isEmpty() || state.is(BlockTags.LEAVES) || state.is(Blocks.MAGMA_BLOCK)
                    || state.is(Blocks.CACTUS) || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
                    || state.is(Blocks.POWDER_SNOW) || !state.isFaceSturdy(level, ground, Direction.UP)) return null;
            min = Math.min(min, y); max = Math.max(max, y);
            if (max != min) return null;
        }
        var box = new AABB(x - CLEARANCE, max + 0.02, z - CLEARANCE, x + CLEARANCE + 1, max + PathfinderEntity.HEIGHT + 1, z + CLEARANCE + 1);
        return level.noCollision(craft, box) ? new BlockPos(x, max, z) : null;
    }

    public static boolean nearGround(PathfinderEntity craft) {
        if (!(craft.level() instanceof ServerLevel level)) return false;
        int x = craft.getBlockX(), z = craft.getBlockZ();
        if (!loaded(level, x, z)) return false;
        for (int below = 0; below <= 2; below++) {
            int y = (int) Math.floor(craft.getY() + .1) - below;
            var pos = new BlockPos(x, y - 1, z);
            var state = level.getBlockState(pos);
            if (craft.getY() >= y - .1 && craft.getY() <= y + 1.5 && state.getFluidState().isEmpty()
                    && !state.is(BlockTags.LEAVES) && state.isFaceSturdy(level, pos, Direction.UP)) return true;
        }
        return false;
    }

    public static boolean clearVertical(PathfinderEntity craft, double height) {
        var box = craft.getBoundingBox().deflate(0.02).expandTowards(new Vec3(0, Math.max(0, height), 0));
        return !craft.level().getBlockCollisions(craft, box).iterator().hasNext();
    }
    private PathfinderLandingSite() {}
}
