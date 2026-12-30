package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.Registry;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkAccess.class)
abstract class SpaceImposterSectionsMixin {
    @Shadow @Final protected LevelHeightAccessor levelHeightAccessor;

    @WrapWithCondition(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;replaceMissingSections(Lnet/minecraft/core/Registry;[Lnet/minecraft/world/level/chunk/LevelChunkSection;)V"))
    private boolean cosmos$noSectionsOfItsOwn(Registry<Biome> biomes, LevelChunkSection[] sections) {
        return !((Object) this instanceof ImposterProtoChunk && levelHeightAccessor instanceof Level level && level.dimension().equals(CelestialBodies.SPACE));
    }
}
