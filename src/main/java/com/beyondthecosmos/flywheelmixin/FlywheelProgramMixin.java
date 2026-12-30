package com.beyondthecosmos.flywheelmixin;

import com.beyondthecosmos.client.compat.FlywheelSpaceSun;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each time Flywheel binds one of its programs. */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.backend.gl.shader.GlProgram", remap = false)
abstract class FlywheelProgramMixin {
    @Inject(method = "bind", at = @At("TAIL"), require = 0, remap = false)
    private void cosmos$spaceSunlight(CallbackInfo info) {
        FlywheelSpaceSun.bound(this);
    }
}
