package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceChunks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A chunk of space the world's files hold only part-made is made anew, finished. */
@Mixin(ChunkSerializer.class)
abstract class SpaceChunksReadWholeMixin {
    @ModifyReturnValue(method = "read", at = @At("RETURN"))
    private static ProtoChunk cosmos$finishedOrMadeAnew(ProtoChunk chunk, ServerLevel level, PoiManager pois, RegionStorageInfo storage, ChunkPos pos, CompoundTag tag) {
        if (chunk instanceof ImposterProtoChunk || !level.dimension().equals(CelestialBodies.SPACE)) return chunk;
        return SpaceChunks.madeAtOnce(level, pos);
    }
}
