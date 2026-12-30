package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.EvenFrameCap;
import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The even frame cap: Minecraft's wait for Max Framerate. */
@Mixin(RenderSystem.class)
abstract class EvenFrameCapMixin {
    @Inject(method = "limitDisplayFPS", at = @At("HEAD"), cancellable = true)
    private static void cosmos$evenFrameCap(int fps, CallbackInfo ci) {
        if (EvenFrameCap.limit(fps)) ci.cancel();
    }

    @Inject(method = "limitDisplayFPS", at = @At("RETURN"))
    private static void cosmos$ownWaitDone(int fps, CallbackInfo ci) {
        EvenFrameCap.ownWaitDone();
    }
}
