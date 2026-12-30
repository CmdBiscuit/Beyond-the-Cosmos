package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.sable.LoginSpots;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player saved aboard a ship has their spot on it kept, a deck's in space too. */
@Mixin(value = ServerPlayer.class, priority = 1500)
abstract class LoginSpotSavedMixin {
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void cosmos$keepSpot(CompoundTag tag, CallbackInfo ci) {
        LoginSpots.saved((ServerPlayer) (Object) this, tag);
    }
}