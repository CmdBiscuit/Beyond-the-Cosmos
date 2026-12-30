package com.beyondthecosmos.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The connection's own idea of which world the player is in. */
@Mixin(ClientPacketListener.class)
public interface HeldWorldConnectionAccess {
    @Accessor("level") ClientLevel cosmos$level();
    @Accessor("level") void cosmos$setLevel(ClientLevel level);
    @Accessor("levelData") void cosmos$setLevelData(ClientLevel.ClientLevelData data);
    @Accessor("serverChunkRadius") int cosmos$chunkRadius();
    @Accessor("serverSimulationDistance") int cosmos$simulationDistance();
}
