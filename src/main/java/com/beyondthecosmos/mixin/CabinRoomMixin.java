package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.sable.CabinRoom;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A player aboard a moving craft has room to stand in it as in one that stands still. */
@Mixin(Player.class)
public abstract class CabinRoomMixin {
    @Unique private static Boolean cosmos$sable;

    @Inject(method = "canPlayerFitWithinBlocksAndEntitiesWhen", at = @At("HEAD"), cancellable = true)
    private void cosmos$roomAboard(Pose pose, CallbackInfoReturnable<Boolean> info) {
        if (cosmos$sable == null) cosmos$sable = ModList.get().isLoaded("sable");
        if (!cosmos$sable) return;
        var player = (Player) (Object) this;
        var box = player.getDimensions(pose).makeBoundingBox(player.position()).deflate(1.0E-7);
        Boolean fits = CabinRoom.fits(player, box);
        if (fits != null) info.setReturnValue(fits && player.level().noCollision(player, box));
    }
}