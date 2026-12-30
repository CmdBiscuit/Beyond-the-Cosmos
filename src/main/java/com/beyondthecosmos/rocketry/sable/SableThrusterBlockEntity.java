package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.rocketry.Gimbal;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.api.physics.force.ForceGroups;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;

/** A thruster on a craft: Sable calls it on each step of its physics. */
class SableThrusterBlockEntity extends ThrusterBlockEntity implements BlockEntitySubLevelActor {
    SableThrusterBlockEntity(BlockPos pos, BlockState state) { super(pos, state); }

    @Override public void sable$physicsTick(ServerSubLevel craft, RigidBodyHandle body, double seconds) {
        double thrust = thrust();
        if (thrust <= 0) return;
        Direction exhaust = exhaust();
        Vector3d way = new Vector3d(-exhaust.getStepX(), -exhaust.getStepY(), -exhaust.getStepZ()), at = JOMLConversion.atCenterOf(getBlockPos());
        var want = SableGimbal.steering(this, craft);
        var mass = want == null ? null : craft.getMassTracker();
        if (mass != null && !mass.isInvalid()) way = Gimbal.lean(at, way, mass.getCenterOfMass(), mass.getInverseInertiaTensor(), want);
        craft.getOrCreateQueuedForceGroup(ForceGroups.PROPULSION.get()).applyAndRecordPointForce(at, way.mul(thrust * seconds));
    }
}
