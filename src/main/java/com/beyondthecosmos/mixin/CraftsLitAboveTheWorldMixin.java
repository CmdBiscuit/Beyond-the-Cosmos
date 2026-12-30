package com.beyondthecosmos.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A craft high over a world's top is in the open sky, lit by it. */
@Mixin(value = ClientSubLevel.class, remap = false)
abstract class CraftsLitAboveTheWorldMixin {
    @WrapOperation(method = "computeSubLevelSkyLight", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBrightness(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/BlockPos;)I"), require = 0)
    private int cosmos$openSkyOverTheTop(ClientLevel level, LightLayer layer, BlockPos at, Operation<Integer> brightness) {
        if (layer == LightLayer.SKY && at.getY() >= level.getMaxBuildHeight() && level.dimensionType().hasSkyLight()) return level.getMaxLightLevel();
        return brightness.call(level, layer, at);
    }
}
