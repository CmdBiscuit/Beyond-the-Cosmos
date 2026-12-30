package com.beyondthecosmos.mixin;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = SubLevelEntityCollision.class, remap = false)
abstract class CraftSweepBoundedMixin {
    @Unique private static final double MOST_BLOCKS = 8_000;
    @Unique private static final double AROUND = 3;
    @Unique private static final double SLOW = 1;
    @Unique private static final double FARTHEST = 300;

    @ModifyConstant(method = "collide", constant = @Constant(doubleValue = 1.25E8), require = 0)
    private static double cosmos$bounded(double enormous) {
        return MOST_BLOCKS;
    }

    @WrapOperation(method = "collide", at = @At(value = "INVOKE", ordinal = 1, target = "Ldev/ryanhcode/sable/companion/math/BoundingBox3d;transformInverse(Ldev/ryanhcode/sable/companion/math/Pose3dc;Lorg/joml/Matrix4d;Ldev/ryanhcode/sable/companion/math/BoundingBox3d;)Ldev/ryanhcode/sable/companion/math/BoundingBox3d;"), require = 0)
    private static BoundingBox3d cosmos$roundTheRidersSpot(BoundingBox3d mover, Pose3dc pose, Matrix4d baked, BoundingBox3d into, Operation<BoundingBox3d> place,
            @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) LevelReusedVectors sink, @Local SubLevelEntityCollision.CollisionInfo info) {
        BoundingBox3d after = place.call(mover, pose, baked, into);
        var craft = info.trackingSubLevel;
        if (craft == null || craft.logicalPose() != pose || SableCompanion.INSTANCE.getTrackingSubLevel(entity) != craft) return after;
        BoundingBox3d before = sink.localBounds;
        Vector3d spot = new Vector3d((before.minX + before.maxX) / 2, (before.minY + before.maxY) / 2, (before.minZ + before.maxZ) / 2);
        double carried = sink.lastPose.transformPosition(new Vector3d(spot)).distance(pose.transformPosition(new Vector3d(spot)));
        double ticks = entity.level().isClientSide() ? SableCrew.drawnOn(entity.level()) : 1;
        if (carried < SLOW || carried > FARTHEST * ticks) return after;
        return after.set(before).expand(AROUND);
    }

    @Redirect(method = "collide", at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;info(Ljava/lang/String;)V"), require = 0)
    private static void cosmos$quietly(Logger logger, String message) {
        BeyondTheCosmos.LOGGER.debug("A craft's collision sweep left out ({})", message);
    }
}
