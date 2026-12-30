package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.SpaceSunlight;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each time one of this mod's copies of Minecraft's terrain and entity shaders is used. */
@Mixin(ShaderInstance.class)
abstract class SpaceSunShaderMixin {
    @Inject(method = "apply", at = @At("HEAD"), require = 0)
    private void cosmos$spaceSunlight(CallbackInfo info) {
        SpaceSunlight.apply((ShaderInstance) (Object) this);
    }
}
