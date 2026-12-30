package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.space.CelestialBodies;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Crafts made at a rocket control panel, when Create Aeronautics is not installed. */
public final class PanelAssembly {
    public static final int MOST_BLOCKS = 128_000;
    public static final int CONFIRM_TICKS = 100;
    public static final TagKey<Block> LEFT_OUT = TagKey.create(Registries.BLOCK, CelestialBodies.id("left_out_of_crafts"));

    public enum Result { COUNTED, MADE, TOO_MANY, ON_A_CRAFT }

    private record Count(ResourceKey<Level> level, BlockPos panel, long until) {}
    private static final Map<UUID, Count> COUNTS = new HashMap<>();
    private static int lastBlocks;

    public static Result click(Player player, ServerLevel level, ControlPanelBlockEntity panel) {
        BlockPos at = panel.getBlockPos();
        if (SableRocketry.onCraft(panel)) {
            COUNTS.remove(player.getUUID());
            tell(player, "message.beyondthecosmos.assembly_on_a_craft");
            return Result.ON_A_CRAFT;
        }
        var gathered = SubLevelAssemblyHelper.gatherConnectedBlocks(at, level, MOST_BLOCKS,
                (from, fromState, to, state, side) -> joins(level, to, state));
        if (gathered.assemblyState() != SubLevelAssemblyHelper.GatherResult.State.SUCCESS) {
            COUNTS.remove(player.getUUID());
            tell(player, "message.beyondthecosmos.assembly_too_many", MOST_BLOCKS);
            return Result.TOO_MANY;
        }
        int blocks = lastBlocks = gathered.blocks().size();
        long now = level.getGameTime();
        var count = COUNTS.get(player.getUUID());
        if (count == null || !count.level().equals(level.dimension()) || !count.panel().equals(at) || now > count.until()) {
            COUNTS.put(player.getUUID(), new Count(level.dimension(), at.immutable(), now + CONFIRM_TICKS));
            tell(player, "message.beyondthecosmos.assembly_counted", blocks);
            return Result.COUNTED;
        }
        COUNTS.remove(player.getUUID());
        SubLevelAssemblyHelper.assembleBlocks(level, at, gathered.blocks(), gathered.boundingBox());
        tell(player, "message.beyondthecosmos.assembly_made", blocks);
        return Result.MADE;
    }

    public static int lastBlocks() { return lastBlocks; }

    static boolean joins(ServerLevel level, BlockPos at, BlockState state) {
        return !state.is(LEFT_OUT) && !state.liquid() && !state.canBeReplaced() && state.getDestroySpeed(level, at) >= 0;
    }

    private static void tell(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }
    private PanelAssembly() {}
}
