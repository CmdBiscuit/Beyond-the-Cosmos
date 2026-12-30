package com.beyondthecosmos.client.space.sable;

import com.beyondthecosmos.client.space.SpaceShiftClient;
import com.beyondthecosmos.mixin.ShiftedCraftAccess;
import com.beyondthecosmos.space.SpaceShift;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.network.client.SubLevelSnapshotInterpolator;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** Crafts moved from one slot of space's dimension to another, in the player's game. */
public final class SableShift {
    private record Late(int below, Vec3 by) {}
    private static final Map<SubLevelSnapshotInterpolator, Late> LATE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final class Early {
        final Vec3 by;
        final int first;
        final Map<Integer, Pose3dc> came = new HashMap<>();
        Early(Vec3 by, int first) { this.by = by; this.first = first; }
    }
    private static final Map<SubLevelSnapshotInterpolator, Early> EARLY = Collections.synchronizedMap(new WeakHashMap<>());
    private static final double JUMP = 100_000;
    private static final int MOST_EARLY = 60;
    public static int moved, lateMoved, earlyHeld, earlyReckoned, earlyTimedOut;
    public static double earlyWorstMiss;

    public static void moved(SpaceShift.Moved move) {
        var game = Minecraft.getInstance();
        if (game.level == null || !(SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts)) return;
        Vec3 by = move.by();
        for (UUID id : move.crafts()) {
            if (!(crafts.getSubLevel(id) instanceof ClientSubLevel craft)) continue;
            var keeper = craft.getInterpolator();
            synchronized (keeper.buffer) {
                LATE.put(keeper, new Late(move.sableTick(), by));
                Early early = EARLY.remove(keeper);
                if (early != null) earlyWorstMiss = Math.max(earlyWorstMiss, early.by.distanceTo(by));
                for (int i = 0; i < keeper.buffer.size(); i++) {
                    var place = keeper.buffer.get(i);
                    Pose3dc came = early == null ? null : early.came.get(place.gameTick());
                    if (came != null) keeper.buffer.set(i, new SubLevelSnapshotInterpolator.Snapshot(place.gameTick(), came));
                    else if (place.gameTick() < move.sableTick())
                        keeper.buffer.set(i, new SubLevelSnapshotInterpolator.Snapshot(place.gameTick(), shifted(place.pose(), by)));
                }
            }
            craft.logicalPose().position().add(by.x, by.y, by.z);
            ((Pose3d) craft.lastPose()).position().add(by.x, by.y, by.z);
            var drawn = (ShiftedCraftAccess) craft;
            drawn.cosmos$renderPose().position().add(by.x, by.y, by.z);
            drawn.cosmos$lastBoundsCenter().add(by.x, by.y, by.z);
            craft.forceUpdateBounds();
            moved++;
        }
    }

    public static Pose3dc late(SubLevelSnapshotInterpolator keeper, int gameTick, Pose3dc pose) {
        Late late = LATE.get(keeper);
        if (late == null || gameTick >= late.below()) return pose;
        lateMoved++;
        return shifted(pose, late.by());
    }

    public static Pose3dc early(SubLevelSnapshotInterpolator keeper, int gameTick, Pose3dc pose,
            @Nullable SubLevelSnapshotInterpolator.Snapshot newest, Vector3d pace) {
        Early early = EARLY.get(keeper);
        if (early != null && gameTick - early.first > MOST_EARLY) {
            for (int i = 0; i < keeper.buffer.size(); i++) {
                var place = keeper.buffer.get(i);
                Pose3dc came = early.came.get(place.gameTick());
                if (came != null) keeper.buffer.set(i, new SubLevelSnapshotInterpolator.Snapshot(place.gameTick(), came));
            }
            EARLY.remove(keeper);
            earlyTimedOut++;
            early = null;
        }
        if (newest == null) return pose;
        Vector3d course = new Vector3d(pace).mul(Math.max(1, gameTick - newest.gameTick())).add(newest.pose().position());
        Vector3d off = new Vector3d(pose.position()).sub(course);
        if (off.length() < JUMP) return pose;
        if (early == null) {
            Vec3 by = new Vec3(off.x, off.y, off.z);
            Vec3 told = SpaceShiftClient.waitingBy();
            if (told != null && told.distanceTo(by) < 2_000) by = told;
            else earlyReckoned++;
            early = new Early(by, gameTick);
            EARLY.put(keeper, early);
        }
        early.came.put(gameTick, pose);
        earlyHeld++;
        return shifted(pose, early.by.scale(-1));
    }

    public static boolean seatedOn(Player player, List<UUID> crafts) {
        var vehicle = player.getVehicle();
        return vehicle != null && SableCompanion.INSTANCE.getContaining(vehicle) instanceof ClientSubLevel craft
                && crafts.contains(craft.getUniqueId());
    }

    private static Pose3d shifted(Pose3dc pose, Vec3 by) {
        Pose3d moved = new Pose3d(pose);
        moved.position().add(by.x, by.y, by.z);
        return moved;
    }

    private SableShift() {}
}
