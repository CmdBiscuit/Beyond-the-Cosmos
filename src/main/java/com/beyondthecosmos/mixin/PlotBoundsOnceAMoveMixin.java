package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.sable.PlotBounds;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A craft's chunk's box round its blocks. */
@Mixin(value = PlotChunkHolder.class, remap = false)
abstract class PlotBoundsOnceAMoveMixin {
    @WrapOperation(method = "handleBlockChange", at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/sublevel/plot/PlotChunkHolder;buildBoundingBox()V"), require = 0)
    private void cosmos$onceAMove(PlotChunkHolder holder, Operation<Void> rebuild) {
        if (!PlotBounds.later(holder)) rebuild.call(holder);
    }
}
