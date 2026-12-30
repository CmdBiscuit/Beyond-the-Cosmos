package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CraftRides;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.MapCrafts;
import com.beyondthecosmos.space.SpaceFrame;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** The map's list of crafts in space, from Sable. */
public final class MapCraftLister {
    public static void register() {
        MapCrafts.lister = MapCraftLister::list;
        MapCrafts.riding = MapCraftLister::riding;
    }

    private static final int MOST = 200;

    private static List<MapCrafts.Craft> list(MinecraftServer server, ServerPlayer player) {
        var space = server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
        if (crafts == null) return List.of();
        record Found(UUID id, String name, Vec3 at, Vec3 velocity, boolean aboard) {}
        List<Found> found = new ArrayList<>();
        var standing = player.level() == space ? SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) : null;
        var deck = player.level() == space ? DeckSpot.craft(player) : null;
        List<UUID> rode = CraftRides.of(server, player.getUUID());
        for (var any : crafts.getAllSubLevels()) {
            if (!(any instanceof ServerSubLevel craft) || craft.isRemoved()) continue;
            boolean aboard = standing == craft || craft.getUniqueId().equals(deck);
            if (found.size() >= MOST && !aboard && !rode.contains(craft.getUniqueId())) continue;
            var mass = craft.getMassTracker();
            var handle = RigidBodyHandle.of(craft);
            if (mass == null || mass.isInvalid() || handle == null || !handle.isValid()) continue;
            Vector3d centre = craft.logicalPose().transformPosition(new Vector3d(mass.getCenterOfMass()));
            Vector3d velocity = handle.getLinearVelocity(new Vector3d());
            String name = craft.getName();
            Vec3 local = new Vec3(centre.x, centre.y, centre.z);
            var slot = SpaceFrame.at(local);
            double time = space.getGameTime();
            found.add(new Found(craft.getUniqueId(), name == null ? "" : name, slot.toTrue(local, time),
                    slot.trueVelocity(new Vec3(velocity.x, velocity.y, velocity.z), time), aboard));
        }
        UUID yours = null;
        int latest = Integer.MAX_VALUE;
        for (var craft : found) {
            if (craft.aboard()) { yours = craft.id(); break; }
            int at = rode.indexOf(craft.id());
            if (at >= 0 && at < latest) { latest = at; yours = craft.id(); }
        }
        List<MapCrafts.Craft> list = new ArrayList<>(found.size());
        for (var craft : found) list.add(new MapCrafts.Craft(craft.id(), craft.name(), craft.at(), craft.velocity(), craft.aboard(), craft.id().equals(yours)));
        return list;
    }

    @Nullable private static UUID riding(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        if (space == null || player.level() != space) return null;
        if (SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) instanceof ServerSubLevel craft && !craft.isRemoved()) return craft.getUniqueId();
        return DeckSpot.craft(player);
    }

    private MapCraftLister() {}
}
