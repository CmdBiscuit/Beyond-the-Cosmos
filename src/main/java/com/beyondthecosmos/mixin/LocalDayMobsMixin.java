package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.EarthLocalDay;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Endermen teleport away from their own daylight on round Earth. */
@Mixin({EnderMan.class, Fox.class})
abstract class LocalDayMobsMixin {
    @WrapOperation(method = {"customServerAiStep", "getAmbientSound"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isDay()Z"))
    private boolean cosmos$ownDay(Level level, Operation<Boolean> isDay) {
        if (!EarthLocalDay.applies(level)) return isDay.call(level);
        return EarthLocalDay.isDay(level, ((Entity) (Object) this).blockPosition());
    }
}
