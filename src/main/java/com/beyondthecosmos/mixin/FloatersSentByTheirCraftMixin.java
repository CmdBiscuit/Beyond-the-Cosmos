package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.sable.SableEva;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LocalPlayer.class, priority = 2000)
abstract class FloatersSentByTheirCraftMixin {
    @Unique private boolean cosmos$lent;

    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void cosmos$lendCraft(CallbackInfo callback) {
        cosmos$lent = SableEva.lendCraft((LocalPlayer) (Object) this);
    }

    @Inject(method = "sendPosition", at = @At("RETURN"))
    private void cosmos$takeBackCraft(CallbackInfo callback) {
        if (cosmos$lent) SableEva.takeBackCraft((LocalPlayer) (Object) this);
        cosmos$lent = false;
    }
}
