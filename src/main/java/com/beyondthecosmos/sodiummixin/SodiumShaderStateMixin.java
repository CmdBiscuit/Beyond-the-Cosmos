package com.beyondthecosmos.sodiummixin;

import com.beyondthecosmos.client.compat.SodiumSpaceSun;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each time Sodium starts drawing terrain. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.shader.DefaultShaderInterface", remap = false)
abstract class SodiumShaderStateMixin {
    @Inject(method = "setupState", at = @At("TAIL"), require = 0, remap = false)
    private void cosmos$spaceSunlight(CallbackInfo info) {
        SodiumSpaceSun.setUniforms();
    }
}
