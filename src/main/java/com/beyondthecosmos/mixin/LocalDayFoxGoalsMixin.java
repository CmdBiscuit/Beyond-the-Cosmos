package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.EarthLocalDay;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = {"net.minecraft.world.entity.animal.Fox$SeekShelterGoal", "net.minecraft.world.entity.animal.Fox$SleepGoal"})
abstract class LocalDayFoxGoalsMixin {
    @Shadow(remap = false) @Final Fox this$0;

    @WrapOperation(method = {"canUse", "canSleep"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isDay()Z"))
    private boolean cosmos$ownDay(Level level, Operation<Boolean> isDay) {
        if (!EarthLocalDay.applies(level)) return isDay.call(level);
        return EarthLocalDay.isDay(level, this$0.blockPosition());
    }
}
