package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.SpaceShiftClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The moment Minecraft has moved the player by the server's teleport. */
@Mixin(ClientPacketListener.class)
abstract class ShiftTeleportMixin {
    @Inject(method = "handleMovePlayer", at = @At("TAIL"))
    private void cosmos$shiftWithIt(ClientboundPlayerPositionPacket packet, CallbackInfo callback) {
        SpaceShiftClient.teleported(packet);
    }
}
