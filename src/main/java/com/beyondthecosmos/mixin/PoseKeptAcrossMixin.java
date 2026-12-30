package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.PoseKept;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** One who crosses the edge of space with their craft stays on their feet. */
@Mixin(Player.class)
public abstract class PoseKeptAcrossMixin implements PoseKept {
    @Unique private int cosmos$poseKept;

    @Override public void cosmos$keepPose(int ticks) { cosmos$poseKept = ticks; }

    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void cosmos$asTheyWere(CallbackInfo info) {
        if (cosmos$poseKept <= 0) return;
        cosmos$poseKept--;
        info.cancel();
    }
}