package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.SpaceChunkBand;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ChunkGenerationTask;
import net.minecraft.server.level.GeneratingChunkMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkGenerationTask.class)
abstract class SpaceGenerationOneRingMixin {
    @ModifyExpressionValue(method = "create", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/status/ChunkStep;getAccumulatedRadiusOf(Lnet/minecraft/world/level/chunk/status/ChunkStatus;)I"))
    private static int cosmos$oneRingInSpace(int radius, GeneratingChunkMap map, ChunkStatus target, ChunkPos pos) {
        return map instanceof SpaceChunkBand band && band.cosmos$space()
                ? ChunkPyramid.LOADING_PYRAMID.getStepTo(target).getAccumulatedRadiusOf(ChunkStatus.EMPTY) : radius;
    }
}
