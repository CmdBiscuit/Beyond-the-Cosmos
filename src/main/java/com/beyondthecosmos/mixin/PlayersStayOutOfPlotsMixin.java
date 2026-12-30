package com.beyondthecosmos.mixin;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.SpaceSlots;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PlayersStayOutOfPlotsMixin {
    @Shadow public ServerPlayer player;
    @Unique private int cosmos$intoPlots;

    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;updateAwaitingTeleport()Z"), cancellable = true)
    private void cosmos$stayOutOfPlots(ServerboundMovePlayerPacket packet, CallbackInfo callback) {
        double x = packet.getX(player.getX()), z = packet.getZ(player.getZ());
        if (!cosmos$inPlots(x, z) || cosmos$inPlots(player.getX(), player.getZ())) {
            cosmos$intoPlots = 0;
            return;
        }
        if (++cosmos$intoPlots == 1)
            BeyondTheCosmos.LOGGER.warn("{}'s game put them among Sable's plots, at {}, {}, from {}: left out", player.getName().getString(),
                    Math.round(x), Math.round(z), player.position());
        if (cosmos$intoPlots >= 20) {
            cosmos$intoPlots = 0;
            ((ServerGamePacketListenerImpl) (Object) this).teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        }
        callback.cancel();
    }

    @Unique
    private static boolean cosmos$inPlots(double x, double z) {
        return x >= SpaceSlots.PLOT_CORNER && z >= SpaceSlots.PLOT_CORNER;
    }
}
