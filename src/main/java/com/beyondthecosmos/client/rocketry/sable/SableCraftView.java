package com.beyondthecosmos.client.rocketry.sable;

import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.rocketry.HeatShieldBlock;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniondc;
import org.joml.Quaternionf;

/** What the instruments at a rocket's controls need from Sable, in the game. */
public final class SableCraftView {
    public static Vec3 position(Level level, BlockPos pos) { return SableCompanion.INSTANCE.projectOutOfSubLevel(level, Vec3.atCenterOf(pos)); }
    @Nullable public static Quaternionf orientation(BlockPos pos, float partialTick) {
        var craft = SableCompanion.INSTANCE.getContainingClient(pos);
        if (craft == null) return null;
        Quaterniondc turn = craft.renderPose(partialTick).orientation();
        return new Quaternionf((float) turn.x(), (float) turn.y(), (float) turn.z(), (float) turn.w());
    }
    @Nullable public static Vec3[] inWorld(BlockPos pos, Vec3 place, Vec3 direction) {
        if (!(SableCompanion.INSTANCE.getContainingClient(pos) instanceof ClientSubLevel craft) || craft.isRemoved()) return null;
        var pose = craft.logicalPose();
        return new Vec3[] {pose.transformPosition(place), pose.transformNormal(direction)};
    }
    @Nullable public static UUID craft(BlockPos pos) {
        var craft = SableCompanion.INSTANCE.getContainingClient(pos);
        return craft == null ? null : craft.getUniqueId();
    }
    @Nullable public static double[] shields(Level level, BlockPos pos) {
        if (!(SableCompanion.INSTANCE.getContainingClient(pos) instanceof ClientSubLevel craft)) return null;
        var bounds = craft.getPlot().getBoundingBox();
        int count = 0, left = 0;
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
            var state = level.getBlockState(at.set(x, y, z));
            if (!(state.getBlock() instanceof HeatShieldBlock)) continue;
            count++;
            left += state.getValue(HeatShieldBlock.ABLATOR);
        }
        return count == 0 ? null : new double[] {count, left / (double) (count * HeatShieldBlock.FULL)};
    }
    @Nullable public static Vec3 velocity(Player player) {
        var chord = SableCrew.chord(player);
        if (chord == null || chord.toTick() - chord.fromTick() < 0.25) return null;
        return chord.to().subtract(chord.from()).scale(20 / (chord.toTick() - chord.fromTick()));
    }
    private SableCraftView() {}
}
