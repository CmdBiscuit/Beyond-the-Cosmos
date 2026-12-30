package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.EarthLocalDay;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A daylight detector on round Earth reads its own sky. */
@Mixin(DaylightDetectorBlock.class)
abstract class LocalDayDaylightDetectorMixin {
    @WrapOperation(method = "updateSignalStrength", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getSkyDarken()I"))
    private static int cosmos$ownDarkness(Level level, Operation<Integer> skyDarken, @Local(argsOnly = true) BlockPos pos) {
        return EarthLocalDay.applies(level) ? EarthLocalDay.skyDarken(level, pos) : skyDarken.call(level);
    }

    @WrapOperation(method = "updateSignalStrength", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getSunAngle(F)F"))
    private static float cosmos$ownSun(Level level, float partialTick, Operation<Float> sunAngle, @Local(argsOnly = true) BlockPos pos) {
        return EarthLocalDay.applies(level) ? EarthLocalDay.sunAngle(level, pos) : sunAngle.call(level, partialTick);
    }
}
