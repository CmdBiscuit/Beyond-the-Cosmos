package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.SpaceSectionGrid;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class SpaceSectionGridMixin {
    @Shadow @Nullable private ClientLevel level;

    @ModifyExpressionValue(method="allChanged",at=@At(value="INVOKE",target="Lnet/minecraft/client/Options;getEffectiveRenderDistance()I",ordinal=1),require=0)
    private int cosmos$gridMade(int distance) {
        return SpaceSectionGrid.distance(level, distance);
    }
}
