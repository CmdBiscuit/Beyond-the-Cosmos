package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.sable.LoginSpots;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class LoginSpotLoadedMixin {
    @Inject(method = "load", at = @At("HEAD"))
    private void cosmos$findSpot(CompoundTag tag, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) LoginSpots.loading(player, tag);
    }
}