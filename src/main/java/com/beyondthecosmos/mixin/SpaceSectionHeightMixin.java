package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.SpaceSectionGrid;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** With space's grid of chunk sections reaching only four chunks out. */
@Mixin(SectionOcclusionGraph.class)
abstract class SpaceSectionHeightMixin {
    @ModifyExpressionValue(method="getRelativeFrom",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/ViewArea;getViewDistance()I"),require=0)
    private int cosmos$wholeHeight(int gridDistance) {
        return SpaceSectionGrid.vertical(gridDistance);
    }
}
