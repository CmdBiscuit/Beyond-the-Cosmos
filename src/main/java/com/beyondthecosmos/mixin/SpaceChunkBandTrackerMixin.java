package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.SpaceChunkBand;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkTracker;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.server.level.DistanceManager$ChunkTicketTracker")
abstract class SpaceChunkBandTrackerMixin extends ChunkTracker {
    @Shadow @Final DistanceManager this$0;

    private SpaceChunkBandTrackerMixin(int levels, int expectedUpdates, int expectedLevels) {
        super(levels, expectedUpdates, expectedLevels);
    }

    @Override
    protected int computeLevelFromNeighbor(long from, long to, int level) {
        int passed = super.computeLevelFromNeighbor(from, to, level);
        return from != ChunkPos.INVALID_CHUNK_POS && passed > SpaceChunkBand.RING && ((SpaceChunkBand) this$0).cosmos$space() ? ChunkLevel.MAX_LEVEL + 1 : passed;
    }
}
