package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.suit.SuitPoses;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The limbs of a space suit's wearer on the pack. */
@Mixin(HumanoidModel.class)
public abstract class SuitModelPoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void cosmos$suitLimbs(LivingEntity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, CallbackInfo info) {
        SuitPoses.pose((HumanoidModel<?>) (Object) this, entity, age);
    }
}