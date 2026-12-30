package com.beyondthecosmos.mixin;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import dev.ryanhcode.sable.sublevel.plot.heat.SubLevelHeatMapManager;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelHeatMapManager.class, remap = false)
abstract class SplitsCountEveryBlockMixin {
    @Shadow @Final private ServerSubLevel subLevel;
    @Shadow @Final private Long2IntOpenHashMap subLevelSplits;
    @Shadow private int solidCount;

    @Inject(method = "split", at = @At("HEAD"), require = 0)
    private void cosmos$countEveryBlock(CallbackInfo info) {
        if (subLevel.isRemoved()) return;
        var level = subLevel.getLevel();
        var at = new BlockPos.MutableBlockPos();
        for (var marked = subLevelSplits.keySet().iterator(); marked.hasNext(); )
            if (level.getBlockState(at.set(marked.nextLong())).isAir()) marked.remove();
        int count = cosmos$blocks(subLevel);
        if (count >= 0) solidCount = count;
    }

    @Unique
    private static int cosmos$blocks(ServerSubLevel craft) {
        var plot = craft.getPlot();
        if (plot == null) return -1;
        int count = 0;
        for (PlotChunkHolder holder : plot.getLoadedChunks()) {
            LevelChunk chunk = holder.getChunk();
            if (chunk == null) continue;
            for (LevelChunkSection section : chunk.getSections())
                if (section != null && !section.hasOnlyAir()) count += ((ChunkSectionCountAccess) section).cosmos$nonEmptyBlockCount();
        }
        return count;
    }
}
