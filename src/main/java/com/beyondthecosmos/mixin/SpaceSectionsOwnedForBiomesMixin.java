package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.SpaceSections;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkAccess.class)
abstract class SpaceSectionsOwnedForBiomesMixin {
    @Shadow @Final protected LevelChunkSection[] sections;

    @Inject(method = "fillBiomesFromNoise", at = @At("HEAD"))
    private void cosmos$ownSections(BiomeResolver resolver, Climate.Sampler sampler, CallbackInfo callback) {
        SpaceSections.ownAll(sections);
    }
}
