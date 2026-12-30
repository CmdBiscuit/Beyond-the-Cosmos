package com.beyondthecosmos.mixin;

import dev.ryanhcode.sable.companion.SableCompanion;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class FarCarriesUnsweptMixin {
    @Unique private static final double SWEPT_MOST = 65_536;

    @Inject(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true, require = 0)
    private void cosmos$farCarryUnswept(Vec3 motion, CallbackInfoReturnable<Vec3> callback) {
        double x = Math.abs(motion.x), y = Math.abs(motion.y), z = Math.abs(motion.z);
        if (x + y + z > 100 && (x + 0.6) * (y + 1.8) * (z + 0.6) > SWEPT_MOST && (Object) this instanceof LocalPlayer player
                && SableCompanion.INSTANCE.getTrackingSubLevel(player) != null) callback.setReturnValue(motion);
    }
}
