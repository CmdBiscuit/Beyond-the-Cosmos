package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.rocketry.ParachuteBlockEntity;
import com.beyondthecosmos.rocketry.Parachutes;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.physics.force.ForceGroups;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Parachutes on Create Aeronautics crafts, on Sable's side. */
public final class SableParachutes {
    public static void register() { NeoForge.EVENT_BUS.addListener(SableParachutes::step); }

    @Nullable public static Parachutes.Motion motion(BlockEntity chute, Vec3 mouth) {
        if (!(SableCompanion.INSTANCE.getContaining(chute) instanceof ServerSubLevel craft) || craft.isRemoved()) return null;
        var pose = craft.logicalPose();
        Vector3d at = pose.transformPosition(new Vector3d(mouth.x, mouth.y, mouth.z));
        var handle = RigidBodyHandle.of(craft);
        if (handle == null || !handle.isValid()) return new Parachutes.Motion(new Vec3(at.x, at.y, at.z), Vec3.ZERO);
        Vector3d velocity = handle.getLinearVelocity(new Vector3d());
        var mass = craft.getMassTracker();
        if (mass != null && !mass.isInvalid()) {
            Vector3d middle = pose.transformPosition(new Vector3d(mass.getCenterOfMass()));
            velocity.add(handle.getAngularVelocity(new Vector3d()).cross(new Vector3d(at).sub(middle)));
        }
        return new Parachutes.Motion(new Vec3(at.x, at.y, at.z), new Vec3(velocity.x, velocity.y, velocity.z));
    }

    public static List<ParachuteBlockEntity> onCraftOf(BlockEntity entity) {
        var craft = entity.getLevel() == null ? null : SableCompanion.INSTANCE.getContaining(entity);
        if (craft == null) return List.of();
        List<ParachuteBlockEntity> chutes = new ArrayList<>();
        for (var chute : Parachutes.loaded(entity.getLevel())) if (SableCompanion.INSTANCE.getContaining(chute) == craft) chutes.add(chute);
        return chutes;
    }

    private record Pull(Vector3d mouth, Vector3d impulse) {}

    private static void step(ForgeSablePrePhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        ServerLevel level = system.getLevel();
        List<ParachuteBlockEntity> open = Parachutes.open(level);
        if (open.isEmpty()) return;
        double seconds = event.getTimeStep();
        double time = level.getGameTime() + system.getPartialPhysicsTick();
        Map<ServerSubLevel, List<ParachuteBlockEntity>> byCraft = new IdentityHashMap<>();
        for (var chute : open)
            if (SableCompanion.INSTANCE.getContaining(chute) instanceof ServerSubLevel craft && !craft.isRemoved())
                byCraft.computeIfAbsent(craft, c -> new ArrayList<>()).add(chute);
        for (var entry : byCraft.entrySet()) {
            ServerSubLevel craft = entry.getKey();
            if (CraftGravity.exempt(craft)) continue;
            var handle = system.getPhysicsHandle(craft);
            var mass = craft.getMassTracker();
            if (handle == null || !handle.isValid() || mass == null || mass.isInvalid() || mass.getMass() <= 0) continue;
            var pose = craft.logicalPose();
            Quaterniond turn = new Quaterniond(pose.orientation());
            Vector3d middle = pose.transformPosition(new Vector3d(mass.getCenterOfMass()));
            Vector3d velocity = handle.getLinearVelocity(new Vector3d()), spin = handle.getAngularVelocity(new Vector3d());
            List<Pull> pulls = new ArrayList<>();
            Vector3d total = new Vector3d();
            double area = 0, densityArea = 0;
            Vec3 wind = null;
            for (var chute : entry.getValue()) {
                Vec3 mouth = chute.mouth();
                Vector3d local = new Vector3d(mouth.x, mouth.y, mouth.z);
                Vector3d at = pose.transformPosition(new Vector3d(local));
                var air = Atmosphere.at(level.dimension(), new Vec3(at.x, at.y, at.z), time);
                if (air == null || air.density() <= 0) continue;
                double drag = chute.kind().area * Parachutes.dragShare(chute.opening(time)) * CosmosConfig.get(CosmosConfig.PARACHUTE_DRAG);
                Vector3d going = new Vector3d(spin).cross(new Vector3d(at).sub(middle)).add(velocity).sub(air.wind().x, air.wind().y, air.wind().z);
                double speed = going.length();
                if (speed < 1.0E-3) continue;
                double pull = 0.5 * air.density() * drag * speed * speed * seconds;
                Vector3d impulse = going.mul(-pull / speed);
                pulls.add(new Pull(local, impulse));
                total.add(impulse);
                area += drag;
                densityArea += air.density() * drag;
                if (wind == null) wind = air.wind();
            }
            if (pulls.isEmpty()) continue;
            double m = mass.getMass();
            Vector3d moving = new Vector3d(velocity).sub(wind.x, wind.y, wind.z);
            double speed = moving.length(), rate = 0.5 * (densityArea / area) * area / m * speed * seconds;
            double most = m * speed * rate / (1 + rate), taken = total.length();
            double share = taken > most && taken > 0 ? most / taken : 1;
            var group = craft.getOrCreateQueuedForceGroup(ForceGroups.DRAG.get());
            for (Pull pull : pulls) group.applyAndRecordPointForce(pull.mouth(), turn.transformInverse(new Vector3d(pull.impulse())).mul(share));
        }
    }

    private SableParachutes() {}
}
