package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.SpaceFrame;
import dev.egg.dimensionalsable.SubLevelWarper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** The craft side of moving a group from one slot of space's dimension to another. */
public final class CraftShift {
    public record Group(List<UUID> crafts, List<Vec3> places, List<ServerPlayer> crew, int nextTick) {}

    public static Group group(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var all = SubLevelContainer.getContainer(level);
        ServerSubLevel on = null;
        UUID deck = DeckSpot.craft(player);
        if (all != null && deck != null && all.getSubLevel(deck) instanceof ServerSubLevel held && !held.isRemoved()) on = held;
        if (on == null && SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) instanceof ServerSubLevel standing) on = standing;
        if (on == null && all != null)
            for (var any : all.getAllSubLevels())
                if (any instanceof ServerSubLevel craft && !craft.isRemoved() && craft.boundingBox().toMojang().inflate(1.5).intersects(player.getBoundingBox())) { on = craft; break; }
        int next = all instanceof ServerSubLevelContainer server ? server.trackingSystem().getInterpolationTick() : 0;
        if (on == null) return new Group(List.of(), List.of(), List.of(), next);
        List<ServerSubLevel> members = SubLevelWarper.getSubLevelGroup(on);
        List<UUID> ids = new ArrayList<>();
        List<Vec3> places = new ArrayList<>();
        for (var member : members) {
            ids.add(member.getUniqueId());
            var box = member.boundingBox();
            places.add(new Vec3((box.minX() + box.maxX()) / 2, (box.minY() + box.maxY()) / 2, (box.minZ() + box.maxZ()) / 2));
            places.add(new Vec3(box.minX(), box.minY(), box.minZ()));
            places.add(new Vec3(box.maxX(), box.maxY(), box.maxZ()));
        }
        List<ServerPlayer> crew = new ArrayList<>();
        for (var member : CraftCrossing.crew(level, members)) crew.add(member.player());
        return new Group(List.copyOf(ids), List.copyOf(places), List.copyOf(crew), next);
    }

    public record Moving(SpaceFrame.Slot from, List<UUID> crafts, List<ServerPlayer> crew, int nextTick) {}
    @Nullable
    public static Moving moving(ServerLevel level, List<UUID> ids, @Nullable SpaceFrame.Slot from,
            SpaceFrame.Slot to) {
        var all = SubLevelContainer.getContainer(level);
        if (all == null) return null;
        List<ServerSubLevel> members = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (UUID id : ids) {
            if (!(all.getSubLevel(id) instanceof ServerSubLevel craft) || craft.isRemoved()) continue;
            for (var member : SubLevelWarper.getSubLevelGroup(craft)) {
                if (member.isRemoved() || !seen.add(member.getUniqueId())) continue;
                var at = member.logicalPose().position();
                var slot = SpaceFrame.at(new Vec3(at.x(), at.y(), at.z()));
                if (slot.equals(to)) continue;
                if (from == null) from = slot;
                if (slot.equals(from)) members.add(member);
            }
        }
        if (members.isEmpty()) return null;
        List<ServerPlayer> crew = new ArrayList<>();
        for (var member : CraftCrossing.crew(level, members)) crew.add(member.player());
        int next = all instanceof ServerSubLevelContainer server ? server.trackingSystem().getInterpolationTick() : 0;
        return new Moving(from, members.stream().map(ServerSubLevel::getUniqueId).toList(), crew, next);
    }
    @Nullable
    public static UUID aboard(ServerPlayer player) {
        UUID deck = DeckSpot.craft(player);
        if (deck != null) return deck;
        return SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) instanceof ServerSubLevel on ? on.getUniqueId() : null;
    }
    public static boolean seated(ServerPlayer player) {
        var vehicle = player.getVehicle();
        return vehicle != null && SableCompanion.INSTANCE.getContaining(vehicle) instanceof ServerSubLevel;
    }
    public record Joined(List<UUID> crafts, Vec3 local) {}
    public static List<Joined> all(ServerLevel level) {
        var all = SubLevelContainer.getContainer(level);
        List<Joined> joined = new ArrayList<>();
        if (all == null) return joined;
        Set<UUID> seen = new HashSet<>();
        for (var any : all.getAllSubLevels()) {
            if (!(any instanceof ServerSubLevel craft) || craft.isRemoved() || seen.contains(craft.getUniqueId())) continue;
            List<UUID> ids = new ArrayList<>();
            for (var member : SubLevelWarper.getSubLevelGroup(craft))
                if (!member.isRemoved() && seen.add(member.getUniqueId())) ids.add(member.getUniqueId());
            if (ids.isEmpty()) continue;
            var at = craft.logicalPose().position();
            joined.add(new Joined(List.copyOf(ids), new Vec3(at.x(), at.y(), at.z())));
        }
        return joined;
    }
    @Nullable
    public static String name(ServerLevel level, List<UUID> ids) {
        var all = SubLevelContainer.getContainer(level);
        if (all != null) for (UUID id : ids)
            if (all.getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved() && craft.getName() != null && !craft.getName().isBlank()) return craft.getName();
        return null;
    }
    public static List<Vec3> places(ServerLevel level, List<UUID> ids) {
        var all = SubLevelContainer.getContainer(level);
        List<Vec3> places = new ArrayList<>();
        if (all != null) for (UUID id : ids)
            if (all.getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved()) {
                var at = craft.logicalPose().position();
                places.add(new Vec3(at.x(), at.y(), at.z()));
            }
        return places;
    }

    private static final double LEAD = 4, LENGTH = 0.75, READY = 0.25;
    private static final TicketType<ChunkPos> WAY = TicketType.create(
            "beyondthecosmos_shift_way", Comparator.comparingLong(ChunkPos::toLong), 40);
    public static int lastNotReady, lastNeeded;

    public record Way(LongOpenHashSet chunks, double from, double to, @Nullable Vec3 start,
            Vec3 velocity, Vec3 pull) {
        public Vec3 planned(double seconds) { return start.add(velocity.scale(seconds)).add(pull.scale(seconds * seconds / 2)); }
    }
    public static Way way(ServerLevel level, List<UUID> crafts, Vec3 by, Vec3 dv) { return way(level, crafts, by, dv, Vec3.ZERO); }
    public static Way way(ServerLevel level, List<UUID> crafts, Vec3 by, Vec3 dv, Vec3 pull) {
        var all = SubLevelContainer.getContainer(level);
        var chunks = new LongOpenHashSet();
        double from = 0;
        if (all != null) for (UUID id : crafts) {
            if (!(all.getSubLevel(id) instanceof ServerSubLevel craft) || craft.isRemoved()) continue;
            Vector3d velocity = across(craft, dv);
            if (velocity.length() >= 8) from = LEAD;
        }
        Vec3 start = null, going = Vec3.ZERO, bentFirst = Vec3.ZERO;
        if (all != null) for (UUID id : crafts) {
            if (!(all.getSubLevel(id) instanceof ServerSubLevel craft) || craft.isRemoved()) continue;
            Vector3d velocity = across(craft, dv);
            Vec3 bent = CraftGravity.exempt(craft) ? Vec3.ZERO : pull;
            var box = CraftAhead.boundsNow(craft);
            chunks.addAll(CraftAhead.under(box, velocity, velocity.length(), by.x, by.z, from, LEAD + LENGTH, bent.x, bent.z));
            if (start == null) {
                start = new Vec3((box.minX() + box.maxX()) / 2 + by.x, (box.minY() + box.maxY()) / 2 + by.y, (box.minZ() + box.maxZ()) / 2 + by.z);
                going = new Vec3(velocity.x, velocity.y, velocity.z);
                bentFirst = bent;
            }
        }
        return new Way(chunks, from, LEAD + LENGTH, start, going, bentFirst);
    }
    private static Vector3d across(ServerSubLevel craft, Vec3 dv) {
        return velocity(craft).add(dv.x, dv.y, dv.z);
    }
    public static void hold(ServerLevel level, Way way) {
        var chunks = level.getChunkSource();
        for (long chunk : way.chunks()) {
            var pos = new ChunkPos(chunk);
            chunks.addRegionTicket(WAY, pos, 2, pos);
        }
    }
    public static int readiness(ServerLevel level, List<UUID> crafts, Vec3 by, Vec3 dv, Way way, double seconds) {
        if (seconds > way.to()) return -1;
        var all = SubLevelContainer.getContainer(level);
        if (all == null) return 1;
        int notReady = 0, needed = 0;
        boolean inside = true;
        for (UUID id : crafts) {
            if (!(all.getSubLevel(id) instanceof ServerSubLevel craft) || craft.isRemoved()) continue;
            Vector3d velocity = across(craft, dv);
            var box = CraftAhead.boundsNow(craft);
            box.expand(1, box);
            for (long chunk : CraftAhead.under(box, velocity, velocity.length(), by.x, by.z, 0, READY, 0, 0)) {
                needed++;
                if (!besideOrIn(way.chunks(), chunk)) { inside = false; continue; }
                if (!level.shouldTickBlocksAt(chunk)) notReady++;
            }
        }
        lastNotReady = notReady;
        lastNeeded = needed;
        if (!inside && seconds >= (way.from() + way.to()) / 2 && seconds < (way.from() + way.to()) / 2 + 0.06) {
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (long chunk : way.chunks()) {
                int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
                minX = Math.min(minX, x); maxX = Math.max(maxX, x); minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
            }
            for (UUID id : crafts)
                if (all.getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved()) {
                    var box = CraftAhead.boundsNow(craft);
                    Vector3d v = across(craft, dv);
                    double cx = (box.minX() + box.maxX()) / 2 + by.x, cz = (box.minZ() + box.maxZ()) / 2 + by.z;
                    BeyondTheCosmos.LOGGER.info("Space shift: missed a stretch {} s after planned: the craft across at chunk {}, {} (box {} wide), going {}, {}; "
                            + "the stretch chunks {} to {}, {} to {} ({} chunks), for {} to {} s; by {}", String.format(Locale.ROOT, "%.2f", seconds),
                            (int) Math.floor(cx) >> 4, (int) Math.floor(cz) >> 4, String.format(Locale.ROOT, "%.1f", box.maxX() - box.minX()),
                            String.format(Locale.ROOT, "%.1f", v.x), String.format(Locale.ROOT, "%.1f", v.z),
                            minX, maxX, minZ, maxZ, way.chunks().size(), way.from(), way.to(), by);
                    break;
                }
        }
        if (!inside) return seconds < (way.from() + way.to()) / 2 ? 0 : -1;
        return notReady == 0 ? 1 : 0;
    }
    private static boolean besideOrIn(LongOpenHashSet chunks, long chunk) {
        int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (chunks.contains(ChunkPos.asLong(x + dx, z + dz))) return true;
        return false;
    }
    public static double lead(double speed) { return speed >= 8 ? LEAD : 0; }
    public static Vec3 velocity(ServerLevel level, List<UUID> crafts) {
        var all = SubLevelContainer.getContainer(level);
        if (all != null) for (UUID id : crafts)
            if (all.getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved()) {
                Vector3d v = velocity(craft);
                return new Vec3(v.x, v.y, v.z);
            }
        return Vec3.ZERO;
    }
    private static Vector3d velocity(ServerSubLevel craft) {
        var handle = RigidBodyHandle.of(craft);
        return handle != null && handle.isValid() ? handle.getLinearVelocity(new Vector3d()) : new Vector3d(craft.latestLinearVelocity);
    }

    public static int move(ServerLevel level, List<UUID> crafts, Vec3 by, Vec3 dv) {
        var all = SubLevelContainer.getContainer(level);
        if (all == null) return 0;
        int moved = 0;
        for (UUID id : crafts) {
            if (!(all.getSubLevel(id) instanceof ServerSubLevel craft) || craft.isRemoved()) continue;
            var handle = RigidBodyHandle.of(craft);
            if (handle == null || !handle.isValid()) continue;
            var pose = craft.logicalPose();
            handle.teleport(new Vector3d(pose.position()).add(by.x, by.y, by.z), new Quaterniond(pose.orientation()));
            if (dv.lengthSqr() > 0) {
                handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                handle.addLinearAndAngularVelocity(new Vector3d(dv.x, dv.y, dv.z), new Vector3d());
            }
            craft.updateBoundingBox();
            moved++;
        }
        return moved;
    }

    public static volatile double lastCameOff, mostCameOff;
    public static double cameOff(ServerLevel level, List<UUID> crafts, Way way, double seconds) {
        if (way.start() == null) return 0;
        var all = SubLevelContainer.getContainer(level);
        if (all != null) for (UUID id : crafts)
            if (all.getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved()) {
                var box = CraftAhead.boundsNow(craft);
                Vec3 planned = way.planned(seconds);
                double dx = (box.minX() + box.maxX()) / 2 - planned.x, dz = (box.minZ() + box.maxZ()) / 2 - planned.z;
                lastCameOff = Math.sqrt(dx * dx + dz * dz);
                mostCameOff = Math.max(mostCameOff, lastCameOff);
                return lastCameOff;
            }
        return 0;
    }

    public static List<ServerPlayer> watching(ServerLevel level, List<UUID> crafts, List<ServerPlayer> crew) {
        var all = SubLevelContainer.getContainer(level);
        List<ServerPlayer> watching = new ArrayList<>();
        if (all == null) return watching;
        for (UUID id : crafts) {
            if (!(all.getSubLevel(id) instanceof ServerSubLevel craft)) continue;
            for (UUID player : craft.getTrackingPlayers()) {
                var watcher = level.getServer().getPlayerList().getPlayer(player);
                if (watcher != null && !crew.contains(watcher) && !watching.contains(watcher)) watching.add(watcher);
            }
        }
        return watching;
    }

    private CraftShift() {}
}
