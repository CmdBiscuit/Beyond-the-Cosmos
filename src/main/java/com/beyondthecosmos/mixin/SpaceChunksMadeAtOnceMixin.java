package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceChunks;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
abstract class SpaceChunksMadeAtOnceMixin {
    @Shadow @Final private ServerLevel level;
    @Shadow private void markPositionReplaceable(ChunkPos pos) {}

    @Inject(method = "createEmptyChunk", at = @At("HEAD"), cancellable = true)
    private void cosmos$madeAtOnce(ChunkPos pos, CallbackInfoReturnable<ChunkAccess> callback) {
        if (!level.dimension().equals(CelestialBodies.SPACE)) return;
        markPositionReplaceable(pos);
        callback.setReturnValue(SpaceChunks.madeAtOnce(level, pos));
    }
}
