package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.FineMotionClock;
import it.unimi.dsi.fastutil.floats.FloatUnaryOperator;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DeltaTracker.Timer.class)
abstract class FineMotionClockMixin {
    @Shadow private float deltaTicks;
    @Shadow private float deltaTickResidual;
    @Shadow private float realtimeDeltaTicks;
    @Shadow private long lastMs;
    @Shadow private long lastUiMs;
    @Shadow @Final private float msPerTick;
    @Shadow @Final private FloatUnaryOperator targetMsptProvider;
    @Unique private long cosmos$lastGame = Long.MIN_VALUE, cosmos$lastReal = Long.MIN_VALUE;
    @Unique private double cosmos$residual;
    @Unique private float cosmos$written = Float.NaN;

    @Inject(method = "advanceTime", at = @At("HEAD"), cancellable = true)
    private void cosmos$fineMotionClock(long ms, boolean advanceGameTime, CallbackInfoReturnable<Integer> callback) {
        long now = Util.getNanos();
        Minecraft game = Minecraft.getInstance();
        boolean main = game != null && (Object) this == game.getTimer();
        long late = now / 1_000_000L - ms;
        boolean fine = FineMotionClock.on() && late >= 0 && late <= 1 && cosmos$lastReal != Long.MIN_VALUE
                && (!advanceGameTime || cosmos$lastGame != Long.MIN_VALUE);
        if (!fine) {
            if (main) FineMotionClock.wholeMilliseconds(now, (ms - lastMs) * 1_000_000L, advanceGameTime);
            cosmos$lastReal = now;
            if (advanceGameTime) cosmos$lastGame = now;
            cosmos$written = Float.NaN;
            return;
        }
        if (deltaTickResidual != cosmos$written) cosmos$residual = deltaTickResidual;
        realtimeDeltaTicks = (float) ((now - cosmos$lastReal) / 1e6 / msPerTick);
        cosmos$lastReal = now;
        lastUiMs = ms;
        if (!advanceGameTime) {
            callback.setReturnValue(0);
            return;
        }
        long motion = main ? FineMotionClock.motionTime(now) : now;
        long step = Math.max(0, motion - cosmos$lastGame);
        double mspt = targetMsptProvider.apply(msPerTick);
        if (!(mspt > 0)) mspt = msPerTick;
        double ticks = step / 1e6 / mspt;
        deltaTicks = (float) ticks;
        cosmos$lastGame = motion;
        lastMs = ms;
        cosmos$residual += ticks;
        int whole = (int) cosmos$residual;
        cosmos$residual -= whole;
        float left = (float) cosmos$residual;
        deltaTickResidual = left < 1f ? left : Math.nextDown(1f);
        cosmos$written = deltaTickResidual;
        if (main) FineMotionClock.dropped(whole);
        callback.setReturnValue(whole);
    }
}
