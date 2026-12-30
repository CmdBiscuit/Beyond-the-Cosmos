package com.beyondthecosmos.mixin;

import com.beyondthecosmos.spacecraft.PathfinderEntity;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PathfinderReportsAcrossSlotsMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleMoveVehicle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;getRootVehicle()Lnet/minecraft/world/entity/Entity;"), cancellable = true)
    private void cosmos$fromBeforeAMove(ServerboundMoveVehiclePacket packet, CallbackInfo callback) {
        if (player.getRootVehicle() instanceof PathfinderEntity craft
                && craft.getControllingPassenger() == player && craft.fromBeforeShift(packet.getX(), packet.getY(), packet.getZ()))
            callback.cancel();
    }
}
