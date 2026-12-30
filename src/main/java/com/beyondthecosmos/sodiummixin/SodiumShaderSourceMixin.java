package com.beyondthecosmos.sodiummixin;

import com.beyondthecosmos.client.compat.SodiumSpaceSun;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** As Sodium reads a shader's source, its terrain shader gets the light in space put in. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", remap = false)
abstract class SodiumShaderSourceMixin {
    @Inject(method = "getShaderSource", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void cosmos$spaceSunlight(ResourceLocation name, CallbackInfoReturnable<String> source) {
        source.setReturnValue(SodiumSpaceSun.patch(name, source.getReturnValue()));
    }
}
