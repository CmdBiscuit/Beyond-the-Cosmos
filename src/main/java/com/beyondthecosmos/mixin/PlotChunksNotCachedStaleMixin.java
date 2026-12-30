package com.beyondthecosmos.mixin;

import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A craft's chunks are the craft's own from the moment they are made. */
@Mixin(value = ServerLevelPlot.class, remap = false)
abstract class PlotChunksNotCachedStaleMixin {
    @Inject(method = "addChunkHolder", at = @At("RETURN"), require = 0)
    private void cosmos$given(ChunkPos pos, PlotChunkHolder holder, boolean light, CallbackInfo callback) {
        cosmos$forget();
    }

    @Inject(method = "onRemoveChunkHolder", at = @At("RETURN"), require = 0)
    private void cosmos$letGo(LevelChunk chunk, CallbackInfo callback) {
        cosmos$forget();
    }

    @Unique
    private void cosmos$forget() {
        var craft = ((ServerLevelPlot) (Object) this).getSubLevel();
        var level = craft == null ? null : craft.getLevel();
        if (level != null && level.getServer() != null && level.getServer().isSameThread()
                && level.getChunkSource() instanceof ChunkCacheClearAccess lookup) lookup.cosmos$clearCache();
    }
}
