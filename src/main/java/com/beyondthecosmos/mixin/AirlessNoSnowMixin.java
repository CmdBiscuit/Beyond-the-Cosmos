package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No snow piles up on the airless worlds. */
@Mixin(Biome.class)
abstract class AirlessNoSnowMixin {
    @Inject(method = "shouldSnow", at = @At("HEAD"), cancellable = true)
    private void cosmos$noSnowWithoutAir(LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> info) {
        if (level instanceof Level world && (CelestialBodies.isCosmos(world.dimension()) || world.dimension().equals(CelestialBodies.TITAN_DIMENSION)
                || world.dimension().equals(CelestialBodies.PANURGE_DIMENSION) || world.dimension().equals(CelestialBodies.THELEME_DIMENSION))) info.setReturnValue(false);
    }
}
