package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.EarthLocalDay;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Villagers keep their own day on round Earth. */
@Mixin(Brain.class)
abstract class LocalDayScheduleMixin {
    @Unique private static final ThreadLocal<LivingEntity> THINKING = new ThreadLocal<>();

    @Inject(method = "tick", at = @At("HEAD"))
    private void cosmos$thinking(ServerLevel level, LivingEntity entity, CallbackInfo info) { THINKING.set(entity); }

    @Inject(method = "tick", at = @At("RETURN"))
    private void cosmos$thought(ServerLevel level, LivingEntity entity, CallbackInfo info) { THINKING.remove(); }

    @ModifyVariable(method = "updateActivityFromSchedule", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private long cosmos$ownTimeOfDay(long dayTime) {
        LivingEntity entity = THINKING.get();
        if (entity == null || !EarthLocalDay.applies(entity.level())) return dayTime;
        return EarthLocalDay.localDayTime(entity.level(), entity.blockPosition());
    }
}
