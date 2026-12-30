package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Space's chunks are made empty. */
@Mixin(ChunkMap.class)
abstract class EmptySpaceUnsavedMixin {
    @Shadow @Final private ServerLevel level;
    @Shadow @Final private Long2ByteMap chunkTypeCache;

    @Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/storage/ChunkSerializer;write(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;)Lnet/minecraft/nbt/CompoundTag;"),
            cancellable = true, require = 0)
    private void cosmos$leaveEmptySpaceUnsaved(ChunkAccess chunk, CallbackInfoReturnable<Boolean> callback) {
        if (level.dimension().equals(CelestialBodies.SPACE) && chunkTypeCache.get(chunk.getPos().toLong()) != 1 && cosmos$empty(chunk))
            callback.setReturnValue(false);
    }

    @Unique
    private static boolean cosmos$empty(ChunkAccess chunk) {
        if (!chunk.getBlockEntitiesPos().isEmpty() || chunk.hasAttachments()) return false;
        if (chunk instanceof ProtoChunk proto && (!proto.getEntities().isEmpty() || !proto.getBlockEntityNbts().isEmpty())) return false;
        for (LevelChunkSection section : chunk.getSections()) if (!section.hasOnlyAir()) return false;
        return true;
    }
}
