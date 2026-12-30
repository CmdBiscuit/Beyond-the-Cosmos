package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class SpaceEntitiesDrawnUnbuiltMixin {
    @Shadow @Nullable private ClientLevel level;

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private boolean cosmos$drawnInSpace(boolean built) {
        return built || level != null && level.dimension().equals(CelestialBodies.SPACE);
    }
}
