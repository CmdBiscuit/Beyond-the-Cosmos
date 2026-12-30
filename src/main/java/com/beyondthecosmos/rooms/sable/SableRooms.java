package com.beyondthecosmos.rooms.sable;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The rooms' side of Sable, the physics library under Create Aeronautics. */
public final class SableRooms {
    @Nullable public static UUID craft(ServerLevel level, BlockPos pos) {
        var craft = SableCompanion.INSTANCE.getContaining(level, pos);
        return craft == null ? null : craft.getUniqueId();
    }
    @Nullable public static int[] bounds(ServerLevel level, BlockPos pos) {
        if (!(SableCompanion.INSTANCE.getContaining(level, pos) instanceof ServerSubLevel craft) || craft.isRemoved()) return null;
        var blocks = craft.getPlot().getBoundingBox();
        return blocks == null ? null : new int[] {blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ()};
    }
    public static boolean leftBehind(BlockEntity entity) {
        return SableCompanion.INSTANCE.isInPlotGrid(entity) && SableCompanion.INSTANCE.getContaining(entity) == null;
    }

    @Nullable private static ServerSubLevel find(ServerLevel level, UUID id) {
        var crafts = SubLevelContainer.getContainer(level);
        return crafts != null && crafts.getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved() ? craft : null;
    }

    public static long cell(ServerLevel level, UUID id, Vec3 point) {
        ServerSubLevel craft = find(level, id);
        if (craft == null || !craft.boundingBox().toMojang().inflate(1).contains(point)) return Long.MIN_VALUE;
        return BlockPos.containing(craft.logicalPose().transformPositionInverse(point)).asLong();
    }

    @Nullable public static Vec3[] inWorld(ServerLevel level, UUID id, Vec3 point, Vec3 way) {
        ServerSubLevel craft = find(level, id);
        if (craft == null || craft.latestLinearVelocity.length() > STILL) return null;
        var pose = craft.logicalPose();
        return new Vec3[] {pose.transformPosition(point), pose.transformNormal(way)};
    }
    private static final double STILL = 3;

    private SableRooms() {}
}
