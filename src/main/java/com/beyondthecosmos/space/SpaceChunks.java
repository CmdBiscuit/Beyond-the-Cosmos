package com.beyondthecosmos.space;

import com.beyondthecosmos.ores.MissionPiece;
import com.beyondthecosmos.ores.Missions;
import java.util.Arrays;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.ticks.LevelChunkTicks;

/** Space's chunks as Minecraft is given them. */
public final class SpaceChunks {
    public static ImposterProtoChunk madeAtOnce(ServerLevel level, ChunkPos pos) {
        var sections = new LevelChunkSection[level.getSectionsCount()];
        Arrays.fill(sections, SpaceSections.shared(level));
        boolean rock = RockBlocks.fill(level, pos, sections);
        var chunk = new LevelChunk(level, pos, UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0, sections, null, null);
        chunk.setLightCorrect(true);
        if (rock) Heightmap.primeHeightmaps(chunk, ChunkStatus.FULL.heightmapsAfter());
        if (rock) for (var at : RockBlocks.rigChests(pos)) {
            var state = chunk.getBlockState(at);
            if (!(state.getBlock() instanceof ChestBlock)) continue;
            var chest = new ChestBlockEntity(at, state);
            chest.setLootTable(MissionPiece.loot(Missions.Kind.MINING_RIG), level.getSeed() ^ at.asLong());
            chunk.setBlockEntity(chest);
        }
        else for (var type : ChunkStatus.FULL.heightmapsAfter()) chunk.getOrCreateHeightmapUnprimed(type);
        return new ImposterProtoChunk(chunk, false);
    }

    private SpaceChunks() {}
}
