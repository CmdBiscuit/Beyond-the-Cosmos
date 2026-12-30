package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.CalmSky;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The fog's colour under fast on-rails warp. */
@Mixin(FogRenderer.class)
abstract class CalmFogMixin {
    @WrapOperation(method = "setupColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getTimeOfDay(F)F"), require = 0)
    private static float cosmos$steadyFog(ClientLevel level, float partialTick, Operation<Float> timeOfDay) {
        return CalmSky.amount() >= 0.5f ? CalmSky.ANGLE : timeOfDay.call(level, partialTick);
    }

    @ModifyExpressionValue(method = "setupColor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;getSunriseColor(FF)[F"), require = 0)
    private static float[] cosmos$fadedSunrise(float[] sunrise) {
        if (sunrise == null || CalmSky.amount() <= 0) return sunrise;
        float[] faded = sunrise.clone();
        faded[3] *= CalmSky.shown();
        return faded;
    }
}
