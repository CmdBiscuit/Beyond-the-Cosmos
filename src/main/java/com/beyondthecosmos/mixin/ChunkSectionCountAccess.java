package com.beyondthecosmos.mixin;

import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelChunkSection.class)
public interface ChunkSectionCountAccess {
    @Accessor("nonEmptyBlockCount") short cosmos$nonEmptyBlockCount();
}
