package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.api.physics.force.ForceGroups;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Matrix4d;
import org.joml.Matrix4dc;
import org.joml.Quaterniond;
import org.joml.Vector3d;

class SableRcsThrusterBlockEntity extends RcsThrusterBlockEntity implements BlockEntitySubLevelActor {
    SableRcsThrusterBlockEntity(BlockPos pos, BlockState state) { super(pos, state); }

    @Override public void sable$physicsTick(ServerSubLevel craft, RigidBodyHandle body, double seconds) {
        var mass = craft.getMassTracker();
        if (mass == null || mass.isInvalid()) return;
        Craft whole = docked(craft);
        if (whole == null) {
            var pose = craft.logicalPose();
            Quaterniond orientation = new Quaterniond(pose.orientation());
            Vector3d spin = orientation.transformInverse(body.getAngularVelocity(new Vector3d()));
            Vector3d position = pose.transformPosition(new Vector3d(mass.getCenterOfMass()));
            whole = new Craft(mass.getCenterOfMass(), mass.getInverseInertiaTensor(), spin, orientation, position, body.getLinearVelocity(new Vector3d()));
        }
        engines(whole.frames() == null ? SableGimbal.firing(craft, flownBy()) : List.of());
        allocate(whole);
        var group = craft.getOrCreateQueuedForceGroup(ForceGroups.PROPULSION.get());
        for (int k = 0; k < 4; k++) {
            float firing = firing(k);
            if (firing <= 0) continue;
            Direction out = nozzle(k);
            group.applyAndRecordPointForce(mouth(k), new Vector3d(-out.getStepX(), -out.getStepY(), -out.getStepZ()).mul(nozzleThrust() * firing * seconds));
        }
    }

    @Nullable private Craft docked(ServerSubLevel craft) {
        var panel = flownBy();
        if (panel == null || !(SableCompanion.INSTANCE.getContaining(panel) instanceof ServerSubLevel home) || home.isRemoved()) return null;
        Set<ServerSubLevel> together = SableDocking.group(home);
        if (together.size() < 2 || !together.contains(craft)) return null;
        var homePose = home.logicalPose();
        Quaterniond q = new Quaterniond(homePose.orientation());
        Matrix4d toHome = homePose.bakeIntoMatrix(new Matrix4d()).invertAffine();
        Map<ServerSubLevel, Matrix4d> frames = new IdentityHashMap<>();
        double total = 0;
        Vector3d centre = new Vector3d();
        record Part(double mass, Vector3d centre, Matrix3d inertia) {}
        List<Part> parts = new ArrayList<>();
        for (ServerSubLevel member : together) {
            var mass = member.getMassTracker();
            if (member.isRemoved() || mass == null || mass.isInvalid()) return null;
            Matrix4d frame = new Matrix4d(toHome).mul(member.logicalPose().bakeIntoMatrix(new Matrix4d()));
            frames.put(member, frame);
            Vector3d at = frame.transformPosition(new Vector3d(mass.getCenterOfMass()));
            Matrix3d turn = new Matrix3d();
            frame.get3x3(turn);
            Matrix3d inertia = new Matrix3d(turn).mul(new Matrix3d(mass.getInertiaTensor())).mul(new Matrix3d(turn).transpose());
            parts.add(new Part(mass.getMass(), at, inertia));
            total += mass.getMass();
            centre.fma(mass.getMass(), at);
        }
        if (!(total > 0)) return null;
        centre.div(total);
        Matrix3d inertia = new Matrix3d().zero();
        for (Part part : parts) {
            Vector3d d = new Vector3d(part.centre()).sub(centre);
            double dd = d.lengthSquared();
            Matrix3d shift = new Matrix3d(
                    dd - d.x * d.x, -d.y * d.x, -d.z * d.x,
                    -d.x * d.y, dd - d.y * d.y, -d.z * d.y,
                    -d.x * d.z, -d.y * d.z, dd - d.z * d.z).scale(part.mass());
            inertia.add(part.inertia()).add(shift);
        }
        if (!(Math.abs(inertia.determinant()) > 1.0E-12)) return null;
        Matrix3d inverse = new Matrix3d(inertia).invert();
        RigidBodyHandle homeBody = RigidBodyHandle.of(home);
        var homeMass = home.getMassTracker();
        if (homeBody == null || !homeBody.isValid() || homeMass == null || homeMass.isInvalid()) return null;
        Vector3d worldSpin = homeBody.getAngularVelocity(new Vector3d());
        Vector3d spin = q.transformInverse(new Vector3d(worldSpin));
        Vector3d position = homePose.transformPosition(new Vector3d(centre));
        Vector3d homeCentre = homePose.transformPosition(new Vector3d(homeMass.getCenterOfMass()));
        Vector3d velocity = homeBody.getLinearVelocity(new Vector3d()).add(new Vector3d(worldSpin).cross(new Vector3d(position).sub(homeCentre)));
        Matrix4d none = new Matrix4d();
        Function<RcsThrusterBlockEntity, Matrix4dc> frameOf = block -> {
            var on = SableCompanion.INSTANCE.getContaining(block);
            Matrix4d frame = on instanceof ServerSubLevel member ? frames.get(member) : null;
            if (frame == null && on instanceof ServerSubLevel member && !member.isRemoved()) {
                frame = new Matrix4d(toHome).mul(member.logicalPose().bakeIntoMatrix(new Matrix4d()));
                frames.put(member, frame);
            }
            return frame == null ? none : frame;
        };
        return new Craft(centre, inverse, spin, q, position, velocity, frameOf);
    }
}
