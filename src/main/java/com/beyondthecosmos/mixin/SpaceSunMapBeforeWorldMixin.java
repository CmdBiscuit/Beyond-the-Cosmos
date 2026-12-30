package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.SpaceSunlight;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In space with SpaceSunlight on. */
@Mixin(GameRenderer.class)
abstract class SpaceSunMapBeforeWorldMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"), require = 0)
    private void cosmos$sunMap(DeltaTracker delta, CallbackInfo info) {
        SpaceSunlight.beforeWorld(delta);
    }
}
