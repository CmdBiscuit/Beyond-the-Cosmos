package com.beyondthecosmos.power.sable;

import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The power blocks' side of Sable, the physics library under Create Aeronautics. */
public final class SablePower {
    public record Placed(Vec3 place, UnaryOperator<Vec3> toWorld, UnaryOperator<Vec3> toCraft) {}

    @Nullable public static Placed placed(Level level, BlockPos pos, Vec3 point) {
        var craft = SableCompanion.INSTANCE.getContaining(level, pos);
        if (craft == null) return null;
        var pose = craft.logicalPose();
        return new Placed(pose.transformPosition(point), pose::transformNormal, pose::transformNormalInverse);
    }

    private SablePower() {}
}
