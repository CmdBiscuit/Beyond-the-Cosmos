package com.beyondthecosmos.client.rocketry.sable;

import com.beyondthecosmos.rocketry.ParachuteBlock;
import com.beyondthecosmos.space.CraftClock;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** What the parachutes' look and instruments need from Sable, in the game. */
public final class SableChuteView {
    public static Vec3 world(Level level, Vec3 at) { return SableCompanion.INSTANCE.projectOutOfSubLevel(level, at); }

    @Nullable public static Vec3 velocity(ClientLevel level, BlockPos pos) {
        if (!(SableCompanion.INSTANCE.getContainingClient(pos) instanceof ClientSubLevel craft) || craft.isRemoved()) return null;
        var container = SubLevelContainer.getContainer(level);
        var state = container == null ? null : container.getInterpolation();
        double ticks = Double.NaN;
        if (state != null) {
            var world = level.dimension();
            ticks = CraftClock.gameTime(world, state.mostRecentInterpolationTick) - CraftClock.gameTime(world, state.lastInterpolationTick);
        }
        double over = Double.isFinite(ticks) && ticks >= 0.25 ? ticks / 20 : 0.05;
        var from = craft.lastPose().position();
        var to = craft.logicalPose().position();
        return new Vec3(to.x() - from.x(), to.y() - from.y(), to.z() - from.z()).scale(1 / over);
    }

    @Nullable public static Vec3 middle(BlockPos pos) {
        if (!(SableCompanion.INSTANCE.getContainingClient(pos) instanceof ClientSubLevel craft)) return null;
        var bounds = craft.getPlot().getBoundingBox();
        return new Vec3((bounds.minX() + bounds.maxX() + 1) / 2.0, (bounds.minY() + bounds.maxY() + 1) / 2.0, (bounds.minZ() + bounds.maxZ() + 1) / 2.0);
    }

    @Nullable public static int[][] chutes(Level level, BlockPos pos) {
        if (!(SableCompanion.INSTANCE.getContainingClient(pos) instanceof ClientSubLevel craft)) return null;
        var bounds = craft.getPlot().getBoundingBox();
        int[][] counts = new int[ParachuteBlock.Kind.values().length][ParachuteBlock.Stage.values().length];
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
            var state = level.getBlockState(at.set(x, y, z));
            if (state.getBlock() instanceof ParachuteBlock chute) counts[chute.kind().ordinal()][state.getValue(ParachuteBlock.STAGE).ordinal()]++;
        }
        return counts;
    }
    private SableChuteView() {}
}
