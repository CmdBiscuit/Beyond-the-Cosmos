package com.beyondthecosmos.mixin;

import com.beyondthecosmos.spacecraft.PathfinderEntity;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Set;

/** A seat cannot depend on the chunk queue for tracking its own vehicle. */
@Mixin(targets="net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class PathfinderCrewTrackingMixin {
    @Shadow @Final private Entity entity;
    @Shadow @Final private ServerEntity serverEntity;
    @Shadow @Final private Set<ServerPlayerConnection> seenBy;

    @Inject(method="updatePlayer",at=@At("HEAD"),cancellable=true)
    private void cosmos$keepCrewPaired(ServerPlayer player,CallbackInfo callback) {
        if (entity instanceof PathfinderEntity craft) {
            if (!craft.inAtmosphere() && craft.hasPassenger(player)) {
                if (player.connection.chunkSender.isPending(craft.chunkPosition().toLong()))
                    PathfinderEntity.crewTrackingHolds++;
                if (seenBy.add(player.connection)) serverEntity.addPairing(player);
                callback.cancel();
            }
            return;
        }
        if (entity != player && entity.hasIndirectPassenger(player)) {
            if (seenBy.add(player.connection)) serverEntity.addPairing(player);
            callback.cancel();
        }
    }
}
