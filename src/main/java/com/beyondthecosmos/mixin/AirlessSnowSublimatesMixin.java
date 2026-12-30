package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SnowLayerBlock.class)
abstract class AirlessSnowSublimatesMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void cosmos$sublimates(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
        if (!CelestialBodies.isCosmos(level.dimension())) return;
        level.removeBlock(pos, false);
        info.cancel();
    }
}
