package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeckSpot;
import com.mojang.serialization.Dynamic;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.tracking_points.SubLevelTrackingPointSavedData;
import dev.ryanhcode.sable.sublevel.tracking_points.TrackingPoint;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** A player who left the game aboard a ship comes back in it, at their spot. */
public final class LoginSpots {
    private static final String KEPT = "LoginPoint";

    public static void saved(ServerPlayer player, CompoundTag tag) {
        try {
            ServerLevel level = player.serverLevel();
            UUID key = player.getUUID();
            var aboard = player.isPassenger() || !player.isAlive() || player.isSpectator() ? null : aboard(player, level);
            if (aboard != null) {
                var craft = aboard.on();
                var pointer = craft.getLastSerializationPointer();
                Vector3d spot = CraftCrossing.clear(level, player, aboard.spot());
                list(level).setTrackingPoint(key, new TrackingPoint(true, craft.getUniqueId(), pointer, new Vector3d(spot),
                        pointer == null ? craft.logicalPose().transformPosition(new Vector3d(spot)) : null));
                tag.putUUID(KEPT, key);
            } else if (!tag.hasUUID(KEPT) && held(player) && list(level).getTrackingPoint(key) != null) {
                tag.putUUID(KEPT, key);
            }
            if (!tag.hasUUID(KEPT)) return;
            for (ServerLevel other : player.server.getAllLevels())
                if (other != level && list(other).getTrackingPoint(key) != null) list(other).removeTrackingPoint(key);
        } catch (RuntimeException e) {
            BeyondTheCosmos.LOGGER.error("Could not keep {}'s place aboard", player.getName().getString(), e);
        }
    }
    @Nullable private static CraftCrossing.Crew aboard(ServerPlayer player, ServerLevel level) {
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return null;
        UUID kept = CrewSetDown.craft(player);
        if (kept != null && crafts.getSubLevel(kept) instanceof ServerSubLevel on && !on.isRemoved())
            return new CraftCrossing.Crew(player, on, CrewSetDown.spot(player, kept), null);
        boolean space = level.dimension().equals(CelestialBodies.SPACE);
        DeckSpot deck = space ? DeckSpot.last(player) : null;
        if (deck != null && crafts.getSubLevel(deck.craft()) instanceof ServerSubLevel on && !on.isRemoved())
            return new CraftCrossing.Crew(player, on, new Vector3d(deck.x(), deck.y(), deck.z()), null);
        var member = CraftCrossing.member(level, player, List.copyOf(crafts.getAllSubLevels()), space);
        Vector3d by = member == null || !space ? null : floating(level, player, member.on());
        return by == null ? member : new CraftCrossing.Crew(player, member.on(), by, null);
    }
    @Nullable private static Vector3d floating(ServerLevel level, ServerPlayer player, ServerSubLevel craft) {
        var blocks = craft.getPlot().getBoundingBox();
        if (blocks == null) return null;
        AABB box = new AABB(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX() + 1.0, blocks.maxY() + 1.0, blocks.maxZ() + 1.0);
        Vector3d best = null;
        for (var pose : List.of(craft.logicalPose(), craft.lastPose())) {
            Vector3d spot = CabinEyes.feet(player, pose);
            if (best == null || box.distanceToSqr(new Vec3(spot.x, spot.y, spot.z)) < box.distanceToSqr(new Vec3(best.x, best.y, best.z))) best = spot;
        }
        return SableCompanion.INSTANCE.getContaining(level, best) == craft ? best : null;
    }

    public static void loading(ServerPlayer player, CompoundTag tag) {
        if (!tag.hasUUID(KEPT)) return;
        try {
            UUID key = tag.getUUID(KEPT);
            ServerLevel saved = player.server.getLevel(DimensionType.parseLegacy(new Dynamic<>(NbtOps.INSTANCE, tag.get("Dimension"))).result().orElse(Level.OVERWORLD));
            ServerLevel in = keeping(player, saved, key);
            tag.remove(KEPT);
            var place = in == null ? null : list(in).take(key, false);
            if (place == null) {
                BeyondTheCosmos.LOGGER.warn("{} was saved aboard a craft, but no place is kept for them on it: they come back where they were", player.getName().getString());
                return;
            }
            var at = place.position();
            ListTag position = new ListTag();
            for (double each : new double[] {at.x(), at.y(), at.z()}) position.add(DoubleTag.valueOf(each));
            tag.put("Pos", position);
            tag.putString("Dimension", in.dimension().location().toString());
            tag.remove("RootVehicle");
            if (place.subLevelId() != null && place.localAnchor() != null) {
                double up = in.dimension().equals(CelestialBodies.SPACE) ? 0 : 0.2;
                ((PlayerFreezeExtension) player).sable$freezeTo(place.subLevelId(), new Vector3d(place.localAnchor()).add(0, up, 0));
            }
            BeyondTheCosmos.LOGGER.info("{} comes back aboard craft {} in {} at {} (saved in {})", player.getName().getString(), place.subLevelId(), in.dimension().location(), at,
                    saved == null ? "no world there is" : saved.dimension().location());
        } catch (RuntimeException e) {
            BeyondTheCosmos.LOGGER.error("Could not find {}'s place aboard", player.getName().getString(), e);
        }
    }
    @Nullable private static ServerLevel keeping(ServerPlayer player, @Nullable ServerLevel saved, UUID key) {
        if (saved != null && list(saved).getTrackingPoint(key) != null) return saved;
        ServerLevel fixed = null;
        for (ServerLevel level : player.server.getAllLevels()) {
            TrackingPoint place = list(level).getTrackingPoint(key);
            if (place == null) continue;
            if (place.inSubLevel()) return level;
            fixed = level;
        }
        return fixed;
    }
    public static boolean held(ServerPlayer player) { return CrewSetDown.craft(player) != null; }

    static Map<UUID, TrackingPoint> leaving(ServerLevel from, List<ServerSubLevel> group) {
        Map<UUID, TrackingPoint> kept = new HashMap<>();
        for (var entry : list(from).getAllTrackingPoints())
            for (var craft : group) if (on(entry.getValue(), craft)) kept.put(entry.getKey(), entry.getValue());
        for (UUID key : kept.keySet()) list(from).removeTrackingPoint(key);
        return kept;
    }
    private static boolean on(TrackingPoint place, ServerSubLevel craft) {
        if (!place.inSubLevel()) return false;
        if (place.subLevelID() != null) return place.subLevelID().equals(craft.getUniqueId());
        return place.lastSavedSubLevelPointer() != null && place.lastSavedSubLevelPointer().equals(craft.getLastSerializationPointer());
    }
    static void arrived(ServerLevel from, ServerLevel target, Map<UUID, TrackingPoint> kept) {
        if (kept.isEmpty()) return;
        kept.forEach((key, place) -> {
            if (SableCompanion.INSTANCE.getContaining(target, place.point()) instanceof ServerSubLevel there)
                list(target).setTrackingPoint(key, new TrackingPoint(true, there.getUniqueId(), there.getLastSerializationPointer(),
                        place.point(), there.logicalPose().transformPosition(new Vector3d(place.point()))));
            else list(from).setTrackingPoint(key, place);
        });
    }

    private static SubLevelTrackingPointSavedData list(ServerLevel level) { return SubLevelTrackingPointSavedData.getOrLoad(level); }

    private LoginSpots() {}
}
