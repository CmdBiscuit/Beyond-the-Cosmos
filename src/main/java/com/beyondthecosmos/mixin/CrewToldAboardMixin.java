package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.sable.CrewSetDown;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class CrewToldAboardMixin {
    @Shadow public ServerPlayer player;
    @Shadow @Nullable private Vec3 awaitingPositionFromClient;
    @Unique private boolean cosmos$saysItBack;

    @Inject(method = "handleAcceptTeleportPacket", at = @At("TAIL"))
    private void cosmos$tookUp(ServerboundAcceptTeleportationPacket packet, CallbackInfo callback) { cosmos$saysItBack = true; }

    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;updateAwaitingTeleport()Z"))
    private void cosmos$told(ServerboundMovePlayerPacket packet, CallbackInfo callback) {
        if (cosmos$saysItBack) cosmos$saysItBack = false;
        else if (awaitingPositionFromClient == null && packet.hasPosition()) CrewSetDown.told(player);
    }
}
