package com.beyondthecosmos.mixin;

import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = PlotChunkHolder.class, remap = false)
public interface PlotChunkBoundsAccess {
    @Invoker("buildBoundingBox") void cosmos$buildBoundingBox();
}
