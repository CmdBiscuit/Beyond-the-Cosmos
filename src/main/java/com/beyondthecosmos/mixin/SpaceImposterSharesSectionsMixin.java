package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ImposterProtoChunk.class)
abstract class SpaceImposterSharesSectionsMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void cosmos$sharesTheChunks(LevelChunk wrapped, boolean allowWrites, CallbackInfo callback) {
        if (wrapped.getLevel().dimension().equals(CelestialBodies.SPACE)) ((ChunkSectionsAccess) this).cosmos$setSections(wrapped.getSections());
    }
}
