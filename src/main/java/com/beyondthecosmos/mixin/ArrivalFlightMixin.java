package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.CosmosTravelView;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
abstract class ArrivalFlightMixin {
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;hasChunkAt(II)Z"),require=0)
    private boolean cosmos$flyOn(Level level, int x, int z, Operation<Boolean> loaded) {
        return loaded.call(level, x, z) || CosmosTravelView.flyingOnWithoutGround((LocalPlayer) (Object) this);
    }
}
