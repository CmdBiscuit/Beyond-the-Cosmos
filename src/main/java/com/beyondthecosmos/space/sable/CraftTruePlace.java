package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.rocketry.sable.SableDocking;
import com.beyondthecosmos.space.CelestialBodies;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePostPhysicsTickEvent;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Crafts in space go where their speed takes them, however far out. */
public final class CraftTruePlace {
    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CraftTruePlace::before);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CraftTruePlace::after);
    }

    private static final class Track {
        final Vector3d place = new Vector3d(), speed = new Vector3d();
        boolean stepping;
        long seen = Long.MIN_VALUE;
    }
    private static final Map<UUID, Track> TRACKS = new HashMap<>();
    public static long putBack;

    private static void before(ForgeSablePrePhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        var level = system.getLevel();
        if (!level.dimension().equals(CelestialBodies.SPACE)) return;
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        long tick = level.getGameTime();
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved()) continue;
            var handle = system.getPhysicsHandle(craft);
            var mass = craft.getMassTracker();
            if (handle == null || !handle.isValid() || mass == null || mass.isInvalid()) continue;
            Vector3d centre = centre(craft, mass.getCenterOfMass());
            Track track = TRACKS.computeIfAbsent(craft.getUniqueId(), id -> new Track());
            if (track.seen < tick - 1) track.place.set(centre);
            else retakeAxes(track.place, centre, 2);
            handle.getLinearVelocity(track.speed);
            track.stepping = true;
            track.seen = tick;
        }
        if (TRACKS.size() > 2 * crafts.getAllSubLevels().size() + 32) TRACKS.values().removeIf(track -> track.seen < tick - 100);
    }

    private static void after(ForgeSablePostPhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        var level = system.getLevel();
        if (level.dimension().equals(CelestialBodies.SPACE)) putBack(event);
        SableDocking.keepTogether(level);
    }

    private static void putBack(ForgeSablePostPhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        var level = system.getLevel();
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        double seconds = event.getTimeStep();
        double rounding = system.getConfig().solverIterations / 2.0 + 1;
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            Track track = TRACKS.get(craft.getUniqueId());
            if (track == null || !track.stepping) continue;
            track.stepping = false;
            if (craft.isRemoved()) continue;
            var handle = system.getPhysicsHandle(craft);
            var mass = craft.getMassTracker();
            if (handle == null || !handle.isValid() || mass == null || mass.isInvalid()) continue;
            Vector3d centre = centre(craft, mass.getCenterOfMass());
            Vector3d speed = handle.getLinearVelocity(new Vector3d());
            Vector3d truth = new Vector3d(track.speed).add(speed).mul(seconds / 2).add(track.place);
            retakeAxes(truth, centre, rounding);
            track.place.set(truth);
            if (onPlace(truth, centre)) continue;
            var pose = craft.logicalPose();
            handle.teleport(new Vector3d(pose.position()).add(truth).sub(centre), new Quaterniond(pose.orientation()));
            putBack++;
        }
    }

    public static void retake(ServerSubLevel craft) { TRACKS.remove(craft.getUniqueId()); }

    private static void retakeAxes(Vector3d place, Vector3dc centre, double steps) {
        if (!close(place.x, centre.x(), steps)) place.x = centre.x();
        if (!close(place.y, centre.y(), steps)) place.y = centre.y();
        if (!close(place.z, centre.z(), steps)) place.z = centre.z();
    }

    private static Vector3d centre(ServerSubLevel craft, Vector3dc own) {
        return craft.logicalPose().transformPosition(new Vector3d(own));
    }

    static final double TRUE_TO = 0.01;

    private static boolean onPlace(Vector3dc truth, Vector3dc centre) {
        return onAxis(truth.x(), centre.x()) && onAxis(truth.y(), centre.y()) && onAxis(truth.z(), centre.z());
    }
    private static boolean onAxis(double truth, double centre) {
        return Math.abs(truth - centre) <= Math.min(TRUE_TO, 0.5 * Math.ulp((float) Math.max(Math.abs(truth), Math.abs(centre)))) + 1.0E-7;
    }

    private static boolean close(double a, double b, double steps) {
        return Math.abs(a - b) <= steps * Math.ulp((float) Math.max(Math.abs(a), Math.abs(b))) + 1.0E-7;
    }

    private CraftTruePlace() {}
}
