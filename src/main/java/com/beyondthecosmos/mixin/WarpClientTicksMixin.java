package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.TimeWarpClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Under a time warp of the mod's the player's game ticks as fast as the server. */
@Mixin(Minecraft.class)
abstract class WarpClientTicksMixin {
    @Inject(method = "getTickTargetMillis", at = @At("HEAD"), cancellable = true)
    private void cosmos$tickAsFastAsTheServer(float normal, CallbackInfoReturnable<Float> callback) {
        float millis = TimeWarpClient.tickMillis();
        if (millis > 0) callback.setReturnValue(millis);
    }
}
