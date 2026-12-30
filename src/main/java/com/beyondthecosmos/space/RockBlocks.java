package com.beyondthecosmos.space;

import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.world.CosmosContent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/** Makes the blocks of a rock of the belt in a new chunk of space. */
public final class RockBlocks {
    public static boolean fill(ServerLevel level, ChunkPos pos, LevelChunkSection[] sections) {
        int minX = pos.getMinBlockX(), minZ = pos.getMinBlockZ();
        int square = RockSlots.square(new Vec3(minX + 8, 0, minZ + 8));
        if (square < 0) return false;
        int index = RockSlots.rockIn(square);
        if (index < 0) return false;
        var middle = RockSlots.middle(square);
        int mx = (int) Math.round(middle.x), mz = (int) Math.round(middle.z);
        double bound = 1.3 * Belt.size(index) / 2 + 4 + Rock.RIG_REACH;
        double nearX = Math.max(Math.max(minX - mx, mx - (minX + 16)), 0), nearZ = Math.max(Math.max(minZ - mz, mz - (minZ + 16)), 0);
        if (nearX * nearX + nearZ * nearZ > bound * bound) return false;
        Rock rock = Rock.of(index);
        double reach = rock.farthest + 1 + (rock.rig != null ? Rock.RIG_REACH : 0);
        boolean any = false;
        int floor = level.getMinBuildHeight();
        for (int s = 0; s < sections.length; s++) {
            int y0 = floor + 16 * s;
            double nearY = Math.max(Math.max(y0, -(y0 + 16)), 0);
            if (nearX * nearX + nearY * nearY + nearZ * nearZ > reach * reach) continue;
            LevelChunkSection section = sections[s] instanceof SpaceSections.Shared shared ? shared.fresh() : sections[s];
            if (rock.fill(section, minX - mx, y0, minZ - mz) > 0) {
                sections[s] = section;
                any = true;
            }
        }
        return any;
    }
    public static boolean rockBlock(BlockState state) {
        return state.is(Blocks.TUFF) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.COBBLED_DEEPSLATE) || state.is(Blocks.STONE)
                || state.is(Blocks.ANDESITE) || state.is(Blocks.RAW_IRON_BLOCK) || state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE)
                || state.is(Blocks.DEEPSLATE_COAL_ORE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)
                || state.is(CosmosContent.NICKEL_ORE.get()) || state.is(CosmosContent.DEEPSLATE_NICKEL_ORE.get())
                || state.is(OresContent.IRIDIUM_ORE.get());
    }
    public static List<BlockPos> rigChests(ChunkPos pos) {
        int minX = pos.getMinBlockX(), minZ = pos.getMinBlockZ();
        int square = RockSlots.square(new Vec3(minX + 8, 0, minZ + 8));
        if (square < 0) return List.of();
        int index = RockSlots.rockIn(square);
        if (index < 0) return List.of();
        var middle = RockSlots.middle(square);
        int mx = (int) Math.round(middle.x), mz = (int) Math.round(middle.z);
        var found = new ArrayList<BlockPos>();
        for (int[] c : Rock.of(index).rigChests()) {
            var at = new BlockPos(mx + c[0], c[1], mz + c[2]);
            if (at.getX() >> 4 == pos.x && at.getZ() >> 4 == pos.z) found.add(at);
        }
        return found;
    }
    private RockBlocks() {}
}
