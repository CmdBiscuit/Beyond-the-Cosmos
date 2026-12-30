package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.SpaceChunkBand;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Space's distance manager, marked as space's, for its tracker of ticket levels. */
@Mixin(DistanceManager.class)
abstract class SpaceChunkBandDistanceMixin implements SpaceChunkBand {
    @Unique private boolean cosmos$space;

    @Override public boolean cosmos$space() { return cosmos$space; }

    @Override public void cosmos$markSpace() { cosmos$space = true; }
}
