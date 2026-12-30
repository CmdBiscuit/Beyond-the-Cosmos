package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.sable.CraftFalls;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A player on a craft falls as far as they come down on it. */
@Mixin(ServerPlayer.class)
abstract class OwnFallOnACraftMixin {
    @ModifyVariable(method = "doCheckFallDamage", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private double cosmos$ownPart(double up) {
        return CraftFalls.own((ServerPlayer) (Object) this, up);
    }
}
