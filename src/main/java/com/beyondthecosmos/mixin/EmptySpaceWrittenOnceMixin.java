package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.SpaceSections;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A chunk of space with nothing in it. */
@Mixin(ClientboundLevelChunkPacketData.class)
abstract class EmptySpaceWrittenOnceMixin {
    @Inject(method = "calculateChunkSize", at = @At("HEAD"), cancellable = true)
    private static void cosmos$emptySize(LevelChunk chunk, CallbackInfoReturnable<Integer> callback) {
        var shared = SpaceSections.allShared(chunk.getSections());
        if (shared != null) callback.setReturnValue(shared.packet(chunk.getSections().length).length);
    }

    @Inject(method = "extractChunkData", at = @At("HEAD"), cancellable = true)
    private static void cosmos$emptyData(FriendlyByteBuf buffer, LevelChunk chunk, CallbackInfo callback) {
        var shared = SpaceSections.allShared(chunk.getSections());
        if (shared == null) return;
        buffer.writeBytes(shared.packet(chunk.getSections().length));
        callback.cancel();
    }
}
