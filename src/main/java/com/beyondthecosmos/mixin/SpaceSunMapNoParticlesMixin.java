package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.SpaceSunShadows;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Particles are left out of the Sun's shadow map in space. */
@Mixin(ParticleEngine.class)
abstract class SpaceSunMapNoParticlesMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void cosmos$notInTheSunsMap(CallbackInfo info) {
        if (SpaceSunShadows.mapping()) info.cancel();
    }
}
