package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.space.BeltSurfaces;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceFrame;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3d;

public final class CraftSurfaces {
    public static void register() { NeoForge.EVENT_BUS.addListener(CraftSurfaces::step); }

    private static void step(ForgeSablePrePhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        var level = system.getLevel();
        if (!level.dimension().equals(CelestialBodies.SPACE)) return;
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        double seconds = event.getTimeStep(), time = level.getGameTime() + system.getPartialPhysicsTick();
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved() || CraftGravity.exempt(craft)) continue;
            var handle = system.getPhysicsHandle(craft);
            var mass = craft.getMassTracker();
            var blocks = craft.getPlot().getBoundingBox();
            if (handle == null || !handle.isValid() || mass == null || mass.isInvalid() || blocks == null) continue;
            Vector3d centre = craft.logicalPose().transformPosition(new Vector3d(mass.getCenterOfMass()));
            Vec3 local = new Vec3(centre.x, centre.y, centre.z);
            var slot = SpaceFrame.at(local);
            Vec3 place = slot.toTrue(local, time);
            double size = 0.5 * Math.sqrt(Math.pow(blocks.maxX() - blocks.minX() + 1, 2) + Math.pow(blocks.maxY() - blocks.minY() + 1, 2) + Math.pow(blocks.maxZ() - blocks.minZ() + 1, 2));
            for (CelestialBody world : CelestialBodies.NO_WORLD_YET) {
                double above = world.distanceToSurface(place, time);
                if (above > size + 2_000) continue;
                Vector3d moving = handle.getLinearVelocity(new Vector3d());
                Vec3 velocity = slot.trueVelocity(new Vec3(moving.x, moving.y, moving.z), time).subtract(world.orbitalVelocity(time).scale(20));
                Vec3 up = BeltSurfaces.up(world, place, time);
                double down = -velocity.dot(up);
                if (down <= 0) continue;
                double room = above - size, allowed = Math.max(0, room) / seconds;
                if (down <= allowed) continue;
                double cut = room > 0.05 ? down - allowed : down;
                handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                handle.addLinearAndAngularVelocity(new Vector3d(up.x * cut, up.y * cut, up.z * cut), new Vector3d());
                if (room <= 0.05) CraftCrash.impact(level, craft, new Vector3d(up.x, up.y, up.z), down);
            }
        }
    }
    private CraftSurfaces() {}
}
