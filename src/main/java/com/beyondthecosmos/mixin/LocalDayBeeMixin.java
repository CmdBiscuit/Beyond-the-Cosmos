package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.EarthLocalDay;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Bee.class)
abstract class LocalDayBeeMixin {
    @WrapOperation(method = "wantsToEnterHive", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isNight()Z"))
    private boolean cosmos$ownNight(Level level, Operation<Boolean> isNight) {
        if (!EarthLocalDay.applies(level)) return isNight.call(level);
        return EarthLocalDay.isNight(level, ((Bee) (Object) this).blockPosition());
    }
}
