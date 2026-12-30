package com.beyondthecosmos.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What a renderer coming back into use takes over from the one it replaces. */
@Mixin(LevelRenderer.class)
public interface HeldWorldRendererAccess {
    @Accessor("ticks") int cosmos$ticks();
    @Accessor("ticks") void cosmos$setTicks(int ticks);
    @Accessor("transparencyChain") @Nullable PostChain cosmos$transparency();
    @Accessor("sectionRenderDispatcher") @Nullable SectionRenderDispatcher cosmos$dispatcher();
    @Accessor("sectionRenderDispatcher") void cosmos$setDispatcher(@Nullable SectionRenderDispatcher dispatcher);
    @Accessor("viewArea") @Nullable ViewArea cosmos$viewArea();
}
