package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
abstract class SpaceChunkSendingMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method="getChunkToSend",at=@At("HEAD"),cancellable=true)
    private void cosmos$sendFullSpaceChunk(long key, CallbackInfoReturnable<LevelChunk> callback) {
        if (!level.dimension().equals(CelestialBodies.SPACE)) return;
        LevelChunk chunk=level.getChunkSource().getChunkNow(ChunkPos.getX(key),ChunkPos.getZ(key));
        if (chunk!=null && chunk.isLightCorrect()) callback.setReturnValue(chunk);
    }
}
