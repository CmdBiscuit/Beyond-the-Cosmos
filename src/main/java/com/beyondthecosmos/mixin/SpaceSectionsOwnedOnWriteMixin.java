package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.SpaceSections;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class SpaceSectionsOwnedOnWriteMixin {
    @Inject(method = "setBlockState", at = @At("HEAD"))
    private void cosmos$ownSection(BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> callback) {
        if (state.isAir()) return;
        var chunk = (LevelChunk) (Object) this;
        LevelChunkSection[] sections = chunk.getSections();
        int index = chunk.getSectionIndex(pos.getY());
        if (index >= 0 && index < sections.length && sections[index] instanceof SpaceSections.Shared shared) sections[index] = shared.fresh();
    }
}
