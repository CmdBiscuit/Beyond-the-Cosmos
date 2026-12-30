package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceFrame;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3d;

/** Crafts in space fall toward whichever body rules where they are. */
public final class CraftGravity {
    public static final String EXEMPT = BeyondTheCosmos.MOD_ID + ":no_gravity";

    public static void register() { NeoForge.EVENT_BUS.addListener(CraftGravity::step); }

    private static void step(ForgeSablePrePhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        var level = system.getLevel();
        if (!level.dimension().equals(CelestialBodies.SPACE)) return;
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        double seconds = event.getTimeStep();
        double time = level.getGameTime() + system.getPartialPhysicsTick();
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved() || exempt(craft)) continue;
            var handle = system.getPhysicsHandle(craft);
            var mass = craft.getMassTracker();
            if (handle == null || !handle.isValid() || mass == null || mass.isInvalid()) continue;
            Vector3d centre = craft.logicalPose().transformPosition(new Vector3d(mass.getCenterOfMass()));
            Vector3d moving = handle.getLinearVelocity(new Vector3d());
            Vec3 pull = SpaceFrame.gravity(new Vec3(centre.x, centre.y, centre.z), new Vec3(moving.x, moving.y, moving.z), time).scale(seconds);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(pull.x, pull.y, pull.z), new Vector3d());
        }
    }

    public static boolean exempt(ServerSubLevel craft) {
        CompoundTag notes = craft.getUserDataTag();
        return notes != null && notes.getBoolean(EXEMPT);
    }
    public static void exempt(ServerSubLevel craft, boolean exempt) {
        CompoundTag notes = craft.getUserDataTag();
        if (notes == null) {
            notes = new CompoundTag();
            craft.setUserDataTag(notes);
        }
        if (exempt) notes.putBoolean(EXEMPT, true);
        else notes.remove(EXEMPT);
    }

    private CraftGravity() {}
}
