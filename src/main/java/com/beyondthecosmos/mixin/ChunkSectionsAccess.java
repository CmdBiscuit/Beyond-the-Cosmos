package com.beyondthecosmos.mixin;

import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A chunk's list of sections, set. */
@Mixin(ChunkAccess.class)
public interface ChunkSectionsAccess {
    @Mutable @Accessor("sections") void cosmos$setSections(LevelChunkSection[] sections);
}
