package com.beyondthecosmos.mixin;

import dev.ryanhcode.sable.network.client.ClientSableInterpolationState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Crafts move on evenly in the player's game. */
@Mixin(value = ClientSableInterpolationState.class, remap = false)
abstract class EvenCraftMotionMixin {
    @Unique private static final double BEHIND = 3;
    @Shadow @Final private Minecraft minecraft;
    @Shadow private double mostRecentTick;
    @Shadow private boolean receivedFirstUpdate;
    @Shadow private double interpolationTick;
    @Shadow private double estimatedServerTickSpeed;
    @Shadow private boolean stopped;
    @Shadow private double latestDelay;
    @Shadow public double mostRecentInterpolationTick;
    @Shadow public double lastInterpolationTick;
    @Shadow public abstract double getTickPointer();
    @Shadow public abstract double getInterpolationDelay();
    @Unique private double cosmos$behind = Double.NaN;
    @Unique private double cosmos$newest = Double.NaN;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
    private void cosmos$tickEvenly(CallbackInfo callback) {
        callback.cancel();
        if (!receivedFirstUpdate || minecraft.level == null) return;
        double delay = getInterpolationDelay();
        double arrived = Double.isNaN(cosmos$newest) ? 1 : mostRecentTick - cosmos$newest;
        cosmos$newest = mostRecentTick;
        if (!stopped && arrived >= 0 && arrived < 10) estimatedServerTickSpeed = Mth.lerp(0.01, estimatedServerTickSpeed, arrived);
        double behind = mostRecentTick - getTickPointer();
        if (behind > 1 + delay + 10) {
            interpolationTick = mostRecentTick;
            behind = delay;
            cosmos$behind = Double.NaN;
        }
        cosmos$behind = Double.isNaN(cosmos$behind) || Math.abs(behind - cosmos$behind) > 3 ? behind : Mth.lerp(0.1, cosmos$behind, behind);
        double steer = Mth.clamp(0.05 * (cosmos$behind - 1 - delay), -0.04, 0.04);
        interpolationTick += estimatedServerTickSpeed + steer;
        interpolationTick = Mth.clamp(interpolationTick, mostRecentTick - BEHIND, mostRecentTick + (stopped ? 0 : 1) + delay);
        latestDelay = mostRecentTick - interpolationTick + delay;
        lastInterpolationTick = mostRecentInterpolationTick;
        mostRecentInterpolationTick = getTickPointer();
    }
}
