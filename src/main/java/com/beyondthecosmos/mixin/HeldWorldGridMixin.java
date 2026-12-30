package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.HeldWorlds;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class HeldWorldGridMixin {
    @WrapOperation(method="allChanged",at=@At(value="NEW",target="(Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;Lnet/minecraft/world/level/Level;ILnet/minecraft/client/renderer/LevelRenderer;)Lnet/minecraft/client/renderer/ViewArea;"),require=0)
    private ViewArea cosmos$builtAlready(SectionRenderDispatcher dispatcher, Level level, int distance, LevelRenderer renderer, Operation<ViewArea> make) {
        ViewArea built = HeldWorlds.builtGrid(renderer, level, distance);
        return built != null ? built : make.call(dispatcher, level, distance, renderer);
    }
}
