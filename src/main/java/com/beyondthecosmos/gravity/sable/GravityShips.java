package com.beyondthecosmos.gravity.sable;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Ship gravity's side of Sable. */
public final class GravityShips {
    @Nullable public static int[] bounds(Level level, BlockPos pos) {
        if (!(SableCompanion.INSTANCE.getContaining(level, pos) instanceof SubLevel craft) || craft.isRemoved()) return null;
        return bounds(craft);
    }
    @Nullable public static int[] bounds(SubLevel craft) {
        var blocks = craft.getPlot().getBoundingBox();
        return blocks == null ? null : new int[] {blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ()};
    }

    private GravityShips() {}
}
