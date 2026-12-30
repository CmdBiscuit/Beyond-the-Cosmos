package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.CosmosTravelView;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ArrivalPlacementMixin {
    @Inject(method="handleRespawn",at=@At("TAIL"),require=0)
    private void cosmos$placeArrival(ClientboundRespawnPacket packet, CallbackInfo ci) {
        CosmosTravelView.placeArrival();
    }
}
