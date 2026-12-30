package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.suit.SuitFlight;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The mouse turns the space suit. */
@Mixin(Entity.class)
public abstract class SuitFreeLookMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void cosmos$suitTurns(double yaw, double pitch, CallbackInfo info) {
        if (SuitFlight.turn((Entity) (Object) this, yaw * 0.15, pitch * 0.15)) info.cancel();
    }
}
