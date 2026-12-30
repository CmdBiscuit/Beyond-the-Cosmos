package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.EarthLocalDay;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.entity.animal.Cat$CatRelaxOnOwnerGoal")
abstract class LocalDayCatGiftMixin {
    @Shadow @Final private Cat cat;

    @WrapOperation(method = "stop", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getTimeOfDay(F)F"))
    private float cosmos$ownMorning(Level level, float partialTick, Operation<Float> timeOfDay) {
        if (!EarthLocalDay.applies(level)) return timeOfDay.call(level, partialTick);
        return EarthLocalDay.timeOfDay(level, cat.getX(), cat.getY(), cat.getZ());
    }
}
