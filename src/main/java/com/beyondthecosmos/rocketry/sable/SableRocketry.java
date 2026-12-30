package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.DeckSpot;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The rocketry's side of Sable, the physics library under Create Aeronautics. */
public final class SableRocketry {
    public static ThrusterBlockEntity thruster(BlockPos pos, BlockState state) { return new SableThrusterBlockEntity(pos, state); }
    public static RcsThrusterBlockEntity rcs(BlockPos pos, BlockState state) { return new SableRcsThrusterBlockEntity(pos, state); }
    public static double distanceSquared(Level level, Vec3 a, Vec3 b) { return SableCompanion.INSTANCE.distanceSquaredWithSubLevels(level, a, b); }
    public static boolean onCraft(BlockEntity entity) { return SableCompanion.INSTANCE.getContaining(entity) != null; }
    public static double craftMass(BlockEntity entity) {
        if (!(SableCompanion.INSTANCE.getContaining(entity) instanceof ServerSubLevel craft)) return Double.NaN;
        var mass = craft.getMassTracker();
        return mass == null || mass.isInvalid() ? Double.NaN : mass.getMass();
    }
    public static double onDeck(ServerPlayer player, BlockEntity entity) {
        var craft = SableCompanion.INSTANCE.getContaining(entity);
        var spot = craft == null ? null : DeckSpot.spot(player, craft.getUniqueId());
        if (spot == null) return -1;
        Vec3 at = entity.getBlockPos().getCenter();
        double dx = spot.x - at.x, dy = spot.y + player.getEyeHeight() - at.y, dz = spot.z - at.z;
        return dx * dx + dy * dy + dz * dz;
    }
    public static boolean leftBehind(BlockEntity entity) {
        return SableCompanion.INSTANCE.isInPlotGrid(entity) && SableCompanion.INSTANCE.getContaining(entity) == null;
    }
    private SableRocketry() {}
}
