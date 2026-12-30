package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.EvenFrameCap;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The even frame cap's hold on the swap. */
@Mixin(Minecraft.class)
abstract class EvenFrameCapSwapMixin {
    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay()V"))
    private void cosmos$holdTheSwap(boolean renderLevel, CallbackInfo ci) {
        EvenFrameCap.beforeSwap();
    }
}
