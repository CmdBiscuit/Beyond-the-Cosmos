package com.beyondthecosmos.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerPlayer.class)
public interface HeldWorldServerPlayerAccess {
    @Accessor("isChangingDimension") void cosmos$setChangingDimension(boolean changing);
}
