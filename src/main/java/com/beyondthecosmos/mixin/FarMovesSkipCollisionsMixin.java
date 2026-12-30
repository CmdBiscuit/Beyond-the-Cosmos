package com.beyondthecosmos.mixin;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.Crafts;
import com.beyondthecosmos.space.OtherFlight;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class FarMovesSkipCollisionsMixin {
    private static final double FAR = 512;
    private static final double SWEPT_MOST = 65_536;

    @WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"), require = 0)
    private void cosmos$farMoveUnswept(ServerPlayer player, MoverType type, Vec3 movement, Operation<Void> move) {
        boolean far = movement.lengthSqr() > FAR * FAR;
        boolean wide = (Math.abs(movement.x) + 0.6) * (Math.abs(movement.y) + 1.8) * (Math.abs(movement.z) + 0.6) > SWEPT_MOST;
        boolean free = (far || wide) && cosmos$fallingFree(player);
        if (far || free) {
            if (far) BeyondTheCosmos.LOGGER.warn("{} moved {} blocks in one go, from {}: not swept for collisions{}",
                    player.getName().getString(), Math.round(movement.length()), player.position(), free ? "" : " (left where they were)");
            if (free) player.setPos(player.getX() + movement.x, player.getY() + movement.y, player.getZ() + movement.z);
            return;
        }
        move.call(player, type, movement);
    }

    private static boolean cosmos$fallingFree(ServerPlayer player) {
        return !player.onGround() && !OtherFlight.flies(player) && !player.isPassenger() && !Crafts.near(player);
    }
}
