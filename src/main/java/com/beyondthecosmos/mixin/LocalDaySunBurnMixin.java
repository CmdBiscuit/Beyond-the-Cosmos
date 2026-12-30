package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.EarthLocalDay;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Mob.class)
abstract class LocalDaySunBurnMixin {
    @WrapOperation(method = "isSunBurnTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isDay()Z"))
    private boolean cosmos$ownDaylight(Level level, Operation<Boolean> isDay) {
        if (!EarthLocalDay.applies(level)) return isDay.call(level);
        Mob mob = (Mob) (Object) this;
        return EarthLocalDay.isDay(level, mob.getX(), mob.getEyeY(), mob.getZ());
    }
}
