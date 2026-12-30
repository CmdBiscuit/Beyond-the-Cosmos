package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In space, nothing moving waits for a chunk still being made. */
@Mixin(Level.class)
abstract class SpaceCollisionsDontWaitMixin {
    @Inject(method = "getChunkForCollisions", at = @At("HEAD"), cancellable = true)
    private void cosmos$loadedOnly(int chunkX, int chunkZ, CallbackInfoReturnable<BlockGetter> callback) {
        if ((Object) this instanceof ServerLevel level && level.dimension().equals(CelestialBodies.SPACE))
            callback.setReturnValue(level.getChunkSource().getChunkNow(chunkX, chunkZ));
    }
}
