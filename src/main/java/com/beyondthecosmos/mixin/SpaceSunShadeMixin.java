package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.SpaceSunlight;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In space with SpaceSunlight on. */
@Mixin(ClientLevel.class)
abstract class SpaceSunShadeMixin {
    @Inject(method = "getShade(Lnet/minecraft/core/Direction;Z)F", at = @At("HEAD"), cancellable = true, require = 0)
    private void cosmos$noFixedShade(Direction direction, boolean shade, CallbackInfoReturnable<Float> info) {
        if (shade && SpaceSunlight.flatShade(this)) info.setReturnValue(1.0f);
    }

    @Inject(method = "getShade(FFFZ)F", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void cosmos$noFixedShadeSmooth(float x, float y, float z, boolean shade, CallbackInfoReturnable<Float> info) {
        if (shade && SpaceSunlight.flatShade(this)) info.setReturnValue(1.0f);
    }
}
