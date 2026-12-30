package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.rocketry.Coupling;
import com.beyondthecosmos.rocketry.DockingPortBlockEntity;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** A docking port with Sable installed. */
class SableDockingPortBlockEntity extends DockingPortBlockEntity implements BlockEntitySubLevelActor {
    @Nullable private FixedConstraintHandle joint;
    @Nullable private ServerSubLevel jointA, jointB;
    @Nullable private BlockPos jointMine, jointTheirs;
    @Nullable private Vector3dc ringMine, ringTheirs;
    @Nullable private Quaterniondc turn;

    SableDockingPortBlockEntity(BlockPos pos, BlockState state) { super(pos, state); }

    boolean holds(@Nullable ServerSubLevel a, @Nullable ServerSubLevel b, DockingPortBlockEntity partner) {
        return joint != null && joint.isValid() && jointA == a && jointB == b && getBlockPos().equals(jointMine) && partner.getBlockPos().equals(jointTheirs);
    }
    void held(FixedConstraintHandle joint, @Nullable ServerSubLevel a, @Nullable ServerSubLevel b, DockingPortBlockEntity partner, Vector3dc ringMine,
              Vector3dc ringTheirs, Quaterniondc turn) {
        this.joint = joint;
        jointA = a;
        jointB = b;
        jointMine = getBlockPos().immutable();
        jointTheirs = partner.getBlockPos().immutable();
        this.ringMine = new Vector3d(ringMine);
        this.ringTheirs = new Vector3d(ringTheirs);
        this.turn = new Quaterniond(turn);
    }
    @Nullable SableDocking.Link link(ServerLevel level) {
        if (joint == null || !joint.isValid() || ringMine == null || ringTheirs == null || turn == null) return null;
        if (jointA != null && jointA.isRemoved() || jointB != null && jointB.isRemoved()) return null;
        var partner = Coupling.port(level, partner());
        if (partner == null || !holds(SableDocking.craftOf(this), SableDocking.craftOf(partner), partner)) return null;
        return new SableDocking.Link(jointA, jointB, ringMine, ringTheirs, turn);
    }
    public boolean holdsJoint() { return joint != null && joint.isValid(); }
    void dropJoint() {
        if (joint != null && joint.isValid()) joint.remove();
        joint = null;
        jointA = jointB = null;
        jointMine = jointTheirs = null;
        ringMine = ringTheirs = null;
        turn = null;
    }

    @Nullable @Override public Iterable<SubLevel> sable$getConnectionDependencies() {
        if (!docked() || !(getLevel() instanceof ServerLevel level)) return null;
        var partner = Coupling.port(level, partner());
        ServerSubLevel craft = partner == null ? null : SableDocking.craftOf(partner);
        return craft == null ? null : List.<SubLevel>of(craft);
    }

    @Override public void setRemoved() {
        super.setRemoved();
        dropJoint();
    }
    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        dropJoint();
    }
}
