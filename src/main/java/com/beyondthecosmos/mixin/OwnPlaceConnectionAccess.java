package com.beyondthecosmos.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether the server still waits for a player's game to take up its last move of them. */
@Mixin(ServerGamePacketListenerImpl.class)
public interface OwnPlaceConnectionAccess {
    @Accessor("awaitingPositionFromClient") @Nullable Vec3 cosmos$awaitingPositionFromClient();
    @Accessor("awaitingTeleport") int cosmos$awaitingTeleport();
}
