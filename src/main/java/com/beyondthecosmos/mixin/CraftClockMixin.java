package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CraftClock;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.system.SubLevelTrackingSystem;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** As Sable sends a world's places for crafts for a tick. */
@Mixin(value = SubLevelTrackingSystem.class, remap = false)
abstract class CraftClockMixin {
    @Shadow @Final private ServerLevel level;
    @Shadow private int interpolationTick;

    @Inject(method = "sendMovementUpdates", at = @At("HEAD"), require = 0)
    private void cosmos$tellTheClock(SubLevelContainer crafts, CallbackInfo callback) {
        CraftClock.sending(level, interpolationTick);
    }
}
