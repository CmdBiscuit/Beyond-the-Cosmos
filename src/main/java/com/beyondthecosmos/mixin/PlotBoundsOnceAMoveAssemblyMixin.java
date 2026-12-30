package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.sable.PlotBounds;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Blocks moved into a new craft as one move. */
@Mixin(value = SubLevelAssemblyHelper.class, remap = false)
abstract class PlotBoundsOnceAMoveAssemblyMixin {
    @WrapOperation(method = "assembleBlocks", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper;moveBlocks(Lnet/minecraft/server/level/ServerLevel;Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper$AssemblyTransform;Ljava/lang/Iterable;)V"),
            require = 0)
    private static void cosmos$oneMove(ServerLevel level, SubLevelAssemblyHelper.AssemblyTransform transform, Iterable<BlockPos> blocks, Operation<Void> move) {
        boolean once = PlotBounds.begin(level);
        try {
            move.call(level, transform, blocks);
        } finally {
            if (once) PlotBounds.end();
        }
    }
}
