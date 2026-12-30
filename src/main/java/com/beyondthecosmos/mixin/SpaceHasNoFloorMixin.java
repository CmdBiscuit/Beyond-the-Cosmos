package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Space has no floor: the worlds. */
@Mixin(Entity.class)
abstract class SpaceHasNoFloorMixin {
    @Inject(method = "checkBelowWorld", at = @At("HEAD"), cancellable = true)
    private void cosmos$noFloorInSpace(CallbackInfo callback) {
        if (((Entity) (Object) this).level().dimension().equals(CelestialBodies.SPACE)) callback.cancel();
    }
}
