package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceChunkBand;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class SpaceChunkBandMixin implements SpaceChunkBand {
    @Shadow @Final private ServerLevel level;
    @Shadow public abstract DistanceManager getDistanceManager();
    @Unique private boolean cosmos$space;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void cosmos$markSpaceBand(CallbackInfo info) {
        if (!level.dimension().equals(CelestialBodies.SPACE)) return;
        cosmos$markSpace();
        ((SpaceChunkBand) getDistanceManager()).cosmos$markSpace();
    }

    @Override public boolean cosmos$space() { return cosmos$space; }

    @Override public void cosmos$markSpace() { cosmos$space = true; }
}
