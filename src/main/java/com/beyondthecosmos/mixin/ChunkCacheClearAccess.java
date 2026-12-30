package com.beyondthecosmos.mixin;

import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A world's chunk lookup forgetting the last few chunks it keeps to hand. */
@Mixin(ServerChunkCache.class)
public interface ChunkCacheClearAccess {
    @Invoker("clearCache") void cosmos$clearCache();
}
