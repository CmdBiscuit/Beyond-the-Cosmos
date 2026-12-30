package com.beyondthecosmos.mixin;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.heat.SubLevelHeatMapManager;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A craft already taken away never breaks into pieces. */
@Mixin(value = SubLevelHeatMapManager.class, remap = false)
abstract class GoneCraftsNeverSplitMixin {
    @Shadow @Final private ServerSubLevel subLevel;
    @Shadow @Final private Long2IntOpenHashMap subLevelSplits;
    @Shadow @Final private IntArrayList splitIndexMap;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
    private void cosmos$nothingOnceGone(CallbackInfo info) {
        if (subLevel.isRemoved()) info.cancel();
    }

    @Inject(method = "split", at = @At("HEAD"), cancellable = true, require = 0)
    private void cosmos$noPiecesOnceGone(CallbackInfo info) {
        if (!subLevel.isRemoved()) return;
        subLevelSplits.clear();
        splitIndexMap.clear();
        splitIndexMap.add(0);
        info.cancel();
    }

    @Inject(method = "split", at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper;assembleBlocks(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Ljava/lang/Iterable;Ldev/ryanhcode/sable/companion/math/BoundingBox3ic;)Ldev/ryanhcode/sable/sublevel/ServerSubLevel;"),
            cancellable = true, require = 0)
    private void cosmos$noMorePiecesOnceGone(CallbackInfo info) {
        if (subLevel.isRemoved()) info.cancel();
    }
}
