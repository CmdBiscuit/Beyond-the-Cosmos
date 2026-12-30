package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.space.ArrivalPreload;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.PoseKept;
import com.beyondthecosmos.space.SeamlessWorlds;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.TravelPose;
import dev.egg.dimensionalsable.SubLevelWarper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Crafts crossing between a world and space with everyone aboard. */
public final class CraftCrossing {
    private static final Map<UUID, Long> CROSSED = new HashMap<>();
    private static final Map<UUID, Seat> RESEAT = new HashMap<>();
    record Seat(UUID seat, BlockPos block, ResourceKey<Level> world, int ticksLeft) {}
    record Crew(ServerPlayer player, ServerSubLevel on, Vector3d spot, @Nullable Seat seat) {}
    private static final int RESEAT_AFTER = 3;
    private static final String CARRY = BeyondTheCosmos.MOD_ID + ":carry";

    public static int crossings;

    public static void tick(MinecraftServer server) {
        reseat(server);
        ServerLevel space = server.getLevel(CelestialBodies.SPACE);
        if (space == null) return;
        long time = space.getGameTime();
        for (var body : CelestialBodies.ALL) {
            ServerLevel surface = server.getLevel(body.surfaceDimension());
            var crafts = surface == null ? null : SubLevelContainer.getContainer(surface);
            if (crafts == null) continue;
            for (var craft : List.copyOf(crafts.getAllSubLevels())) {
                if (craft.isRemoved() || waiting(craft, time)) continue;
                double below = body.exitAltitude() - craft.logicalPose().position().y();
                if (below <= 0) launch(craft, body, space, time);
                else climbing(craft, body, space, time, below);
            }
        }
        var crafts = SubLevelContainer.getContainer(space);
        if (crafts == null) return;
        for (var craft : List.copyOf(crafts.getAllSubLevels())) {
            if (craft.isRemoved()) continue;
            Vec3 local = position(craft), at = SpaceFrame.toTrue(local, time);
            CelestialBody below = null;
            if (!waiting(craft, time)) {
                Vec3 velocity = SpaceFrame.at(local).trueVelocity(velocity(craft), time), next = at.add(velocity.scale(1 / 20.0));
                double ahead = Math.max(APPROACH, velocity.length() * ARRIVAL_LEAD / 20);
                Entering entering = ENTERING.get(craft.getUniqueId());
                for (var body : CelestialBodies.ALL) {
                    double distance = body.distanceToSurface(at, time);
                    if (distance <= body.entryClearance() || entering != null && entering.body() == body && distance < body.entryClearance() + ahead
                            || distance < body.entryClearance() + ahead && body.distanceToSurface(next, time + 1) <= body.entryClearance()) {
                        below = body;
                        break;
                    }
                    if (distance < body.entryClearance() + ahead) approach(craft, body, at, distance, server, time);
                }
            }
            if (below == null) ENTERING.remove(craft.getUniqueId());
            if (below != null && !land(craft, below, server, time)) hold(craft, below, local, time);
        }
        CROSSED.values().removeIf(at -> time - at < 0 || time - at >= CosmosConfig.TRANSITION_COOLDOWN.get());
        APPROACHES.values().removeIf(last -> time - last.time() < 0 || time - last.time() > 100);
        HOLDS.values().removeIf(since -> time - since < 0 || time - since > HOLD_AT_MOST + 20);
        if (ENTERING.size() > 64) ENTERING.clear();
    }

    public static boolean aboard(ServerPlayer player) {
        if (SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) != null || CraftRescale.moving(player) || LoginSpots.held(player)) return true;
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null) return false;
        UUID deck = DeckSpot.craft(player);
        if (deck != null && crafts.getSubLevel(deck) != null) return true;
        AABB box = player.getBoundingBox();
        for (var craft : crafts.getAllSubLevels()) if (near(craft, box)) return true;
        return false;
    }

    private static void launch(ServerSubLevel craft, CelestialBody body, ServerLevel space, long time) {
        Vec3 origin = position(craft);
        var frame = body.frameAt(origin.x, origin.z, time);
        Vec3 at = body.spacePosition(origin, time);
        data(craft).putDouble(body.id() + "AnchorX", origin.x);
        var slot = SpaceFrame.of(body);
        move(craft, space, slot.toLocal(at, time), frame.rotation(), frame.up(),
                member -> slot.localVelocity(body.craftToSpace(velocity(member), at, frame, time), time),
                player -> SpaceTravel.data(player).putDouble(body.id() + "AnchorX", player.getX()),
                slot.localVelocity(body.motionToSpace(velocity(craft).scale(1 / 20.0), at, frame, time, 0).scale(20), time), time);
    }

    private static final int UP_LEAD = 10;

    private static void climbing(ServerSubLevel craft, CelestialBody body, ServerLevel space, long time, double below) {
        Vec3 velocity = velocity(craft);
        if (velocity.y <= 0 || below > velocity.y * UP_LEAD / 20) return;
        double ticks = Math.ceil(below / velocity.y * 20);
        Vec3 origin = position(craft);
        var frame = body.frameAt(origin.x, origin.z, time);
        Vec3 at = body.spacePosition(origin, time), speed = body.motionToSpace(velocity.scale(1 / 20.0), at, frame, time, 0).scale(20);
        var slot = SpaceFrame.of(body);
        var group = SubLevelWarper.getSubLevelGroup(craft);
        double fast = slot.localVelocity(speed, time).length();
        for (double k = ticks; k <= ticks + 1; k++)
            loaded(group, new Vector3d(craft.logicalPose().position()), space, slot.toLocal(at.add(speed.scale(k / 20)), time + k), frame.rotation(), fast, 1);
    }

    private static boolean land(ServerSubLevel craft, CelestialBody body, MinecraftServer server, long time) {
        ServerLevel surface = server.getLevel(body.surfaceDimension());
        if (surface == null) return false;
        Vec3 at = SpaceFrame.toTrue(position(craft), time);
        Vec3 position = SpaceTravel.insideBorder(surface, body.arrivalPosition(at, data(craft).getDouble(body.id() + "AnchorX"), time));
        var frame = body.frameAt(position.x, position.z, time);
        var group = SubLevelWarper.getSubLevelGroup(craft);
        boolean crossed = move(craft, surface, position, frame.rotation().conjugate(), new Vec3(0, 1, 0),
                member -> entrySpeed(member, body, frame, position, time), player -> {}, null, time);
        if (crossed) for (var member : group) ENTERING.remove(member.getUniqueId());
        return crossed;
    }

    private static Vec3 entrySpeed(ServerSubLevel member, CelestialBody body, CelestialBody.SurfaceFrame frame, Vec3 position, long time) {
        Entering came = ENTERING.get(member.getUniqueId());
        Vec3 speed = came != null ? body.frameAt(position.x, position.z, came.since()).toSurface(came.speed()) : frame.toSurface(against(member, body, time));
        double most = CosmosConfig.CRAFT_ENTRY_SPEED.get(), length = speed.length();
        return length > most ? speed.scale(most / length) : speed;
    }
    private static Vec3 against(ServerSubLevel craft, CelestialBody body, long time) {
        Vec3 local = position(craft);
        var slot = SpaceFrame.at(local);
        return slot.trueVelocity(velocity(craft), time).subtract(body.pointVelocity(slot.toTrue(local, time), time).scale(20));
    }

    private record Entering(CelestialBody body, Vec3 speed, long since) {}
    private static final Map<UUID, Entering> ENTERING = new HashMap<>();
    private static final double HOLD_SPEED = 1;

    private static void hold(ServerSubLevel craft, CelestialBody body, Vec3 local, long time) {
        SpaceTravel.prewarmArrival(craft.getLevel(), local, 2);
        var handle = RigidBodyHandle.of(craft);
        if (handle == null || !handle.isValid()) return;
        Vec3 against = against(craft, body, time);
        ENTERING.putIfAbsent(craft.getUniqueId(), new Entering(body, against, time));
        double length = against.length();
        if (length <= HOLD_SPEED) return;
        Vec3 change = against.scale(HOLD_SPEED / length - 1);
        push(handle, new Vector3d(change.x, change.y, change.z), new Vector3d());
        held++;
    }
    public static int held;

    private static final double APPROACH = 400;
    private static final double ARRIVAL_LEAD = 160, AHEAD_IN_FULL = 80;
    private static final int SETTLED_CHUNKS = 4;
    private static final int ARRIVAL_RADIUS = 4;
    private record Approach(Vec3 at, long time, @Nullable ChunkPos chunk, double eta, long ahead) {}
    private static final Map<UUID, Approach> APPROACHES = new HashMap<>();

    private static void approach(ServerSubLevel craft, CelestialBody body, Vec3 at, double distance, MinecraftServer server, long time) {
        Approach last = APPROACHES.get(craft.getUniqueId());
        if (last != null && time - last.time() >= 0 && time - last.time() < Math.clamp((long) (last.eta() / 4), 2, 10)) return;
        var group = SubLevelWarper.getSubLevelGroup(craft);
        var crew = crew(craft.getLevel(), group);
        if (last == null || time <= last.time() || crew.isEmpty()) {
            APPROACHES.put(craft.getUniqueId(), new Approach(at, time, null, Double.POSITIVE_INFINITY, time - 10));
            return;
        }
        Vec3 step = at.subtract(last.at()).scale(1.0 / (time - last.time()));
        double closing = distance - body.distanceToSurface(at.add(step), time + 1);
        double eta = closing > 1.0E-4 ? (distance - body.entryClearance()) / closing : Double.POSITIVE_INFINITY;
        ServerLevel surface = server.getLevel(body.surfaceDimension());
        if (eta > ARRIVAL_LEAD || surface == null) {
            APPROACHES.put(craft.getUniqueId(), new Approach(at, time, null, eta, last.ahead()));
            return;
        }
        Vec3 spot = SpaceTravel.insideBorder(surface, body.arrivalPosition(at.add(step.scale(eta)), data(craft).getDouble(body.id() + "AnchorX"), time + eta));
        var chunk = new ChunkPos(BlockPos.containing(spot));
        SpaceTravel.prewarmArrival(surface, spot, ARRIVAL_RADIUS);
        long ahead = last.ahead();
        if (time - ahead >= 10 && last.chunk() != null && chunk.getChessboardDistance(last.chunk()) <= SETTLED_CHUNKS
                && surface.getChunkSource().getChunkNow(chunk.x, chunk.z) != null) {
            ahead = time;
            for (var member : crew) ArrivalPreload.ahead(member.player(), surface, spot, eta <= AHEAD_IN_FULL ? ArrivalPreload.MAX_RADIUS : 4);
        }
        APPROACHES.put(craft.getUniqueId(), new Approach(at, time, chunk, eta, ahead));
    }

    public static final int HOLD_AT_MOST = 200;
    private static final double MOST_MARGIN = 32;
    private static final Map<UUID, Long> HOLDS = new HashMap<>();

    private static boolean move(ServerSubLevel craft, ServerLevel target, Vec3 position, Quaterniond turn, Vec3 up,
                                Function<ServerSubLevel, Vec3> speed, Consumer<ServerPlayer> launched, @Nullable Vec3 passing, long time) {
        ServerLevel from = craft.getLevel();
        var group = SubLevelWarper.getSubLevelGroup(craft);
        Vector3d origin = new Vector3d(craft.logicalPose().position());
        Map<UUID, Vec3> speeds = new HashMap<>();
        Map<UUID, Vector3d> spins = new HashMap<>();
        for (var member : group) {
            speeds.put(member.getUniqueId(), speed.apply(member));
            spins.put(member.getUniqueId(), turn.transform(spin(member)));
        }
        List<Crew> crew = crew(from, group);
        boolean ahead = !crew.isEmpty() && !target.dimension().equals(CelestialBodies.SPACE);
        SpaceTravel.prewarmArrival(target, position, ahead ? ARRIVAL_RADIUS : 3);
        if (!ready(craft, group, origin, target, position, turn, passing != null ? passing : speeds.get(craft.getUniqueId()), time, ahead ? 2 : 1)) return false;
        long start = System.nanoTime();
        Map<BlockPos, UUID> pilots = pilots(group);
        for (var member : crew) member.player().connection.suspendFlushing();
        if (from.dimension().equals(CelestialBodies.SPACE)) for (var member : group) CraftAhead.letGo(member);
        try {
            carryAcross(craft, group, target, position, turn, up, origin, speeds, spins, pilots, crew, launched);
        } finally {
            for (var member : crew) member.player().connection.resumeFlushing();
        }
        lastCrossingNanos = System.nanoTime() - start;
        return true;
    }
    public static long lastCrossingNanos;
    public static int lastCrossingWait;
    public static int waited(UUID craft) { return WAITED.getOrDefault(craft, -1); }
    private static final Map<UUID, Integer> WAITED = new HashMap<>();
    public static final Map<UUID, Integer> HOLD_AT_LEAST = new HashMap<>();

    private static boolean ready(ServerSubLevel craft, List<ServerSubLevel> group, Vector3d origin, ServerLevel target, Vec3 position,
                                 Quaterniond turn, Vec3 velocity, long time, int around) {
        double speed = velocity.length();
        boolean ready = loaded(group, origin, target, position, turn, speed, around);
        if (!ready && target.dimension().equals(CelestialBodies.SPACE))
            loaded(group, origin, target, position.add(velocity.scale(UP_LEAD / 20.0)), turn, speed, around);
        Long since = HOLDS.get(craft.getUniqueId());
        Integer least = HOLD_AT_LEAST.get(craft.getUniqueId());
        if (ready && least != null && (since == null || time - since < least)) ready = false;
        if (ready || since != null && time - since >= HOLD_AT_MOST) {
            HOLDS.remove(craft.getUniqueId());
            HOLD_AT_LEAST.remove(craft.getUniqueId());
            lastCrossingWait = since == null ? 0 : (int) (time - since);
            if (WAITED.size() > 64) WAITED.clear();
            WAITED.put(craft.getUniqueId(), lastCrossingWait);
            if (!ready) BeyondTheCosmos.LOGGER.debug("Craft {} crosses into {} after waiting {} ticks, its ground there still not ready",
                    craft.getUniqueId(), target.dimension().location(), lastCrossingWait);
            return true;
        }
        if (since == null) HOLDS.put(craft.getUniqueId(), time);
        return false;
    }
    private static boolean loaded(List<ServerSubLevel> group, Vector3d origin, ServerLevel target, Vec3 position, Quaterniond turn,
                                  double speed, int around) {
        double minX = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        Vector3d corner = new Vector3d();
        for (var member : group) {
            var box = member.boundingBox();
            for (int i = 0; i < 8; i++) {
                corner.set((i & 1) == 0 ? box.minX() : box.maxX(), (i & 2) == 0 ? box.minY() : box.maxY(), (i & 4) == 0 ? box.minZ() : box.maxZ());
                turn.transform(corner.sub(origin)).add(position.x, position.y, position.z);
                minX = Math.min(minX, corner.x);
                minZ = Math.min(minZ, corner.z);
                maxX = Math.max(maxX, corner.x);
                maxZ = Math.max(maxZ, corner.z);
            }
        }
        double margin = Math.min(2 + speed / 10, MOST_MARGIN);
        boolean ready = true;
        var chunks = target.getChunkSource();
        for (int x = SectionPos.blockToSectionCoord(minX - margin); x <= SectionPos.blockToSectionCoord(maxX + margin); x++)
            for (int z = SectionPos.blockToSectionCoord(minZ - margin); z <= SectionPos.blockToSectionCoord(maxZ + margin); z++) {
                SpaceTravel.prewarmArrival(target, new Vec3(SectionPos.sectionToBlockCoord(x, 8), position.y, SectionPos.sectionToBlockCoord(z, 8)), around);
                if (chunks.getChunkNow(x, z) == null) ready = false;
            }
        return ready;
    }

    private static void carryAcross(ServerSubLevel craft, List<ServerSubLevel> group, ServerLevel target, Vec3 position, Quaterniond turn, Vec3 up,
                                    Vector3d origin, Map<UUID, Vec3> speeds, Map<UUID, Vector3d> spins, Map<BlockPos, UUID> pilots,
                                    List<Crew> crew, Consumer<ServerPlayer> launched) {
        ServerLevel from = craft.getLevel();
        for (var member : crew) {
            launched.accept(member.player());
            leave(member, target, origin, position, turn, up, speeds.get(member.on().getUniqueId()));
        }
        var kept = LoginSpots.leaving(from, group);
        int moved = SubLevelWarper.warpConnectedSubLevels(craft, group, target, new Vector3d(position.x, position.y, position.z), turn);
        LoginSpots.arrived(from, target, kept);
        var arrivals = SubLevelContainer.getContainer(target);
        long time = target.getGameTime();
        for (var member : group) {
            var arrived = arrivals == null ? null : (ServerSubLevel) arrivals.getSubLevel(member.getUniqueId());
            CROSSED.put(member.getUniqueId(), time);
            if (arrived == null) continue;
            var handle = RigidBodyHandle.of(arrived);
            if (handle != null && handle.isValid()) {
                Vec3 want = speeds.get(member.getUniqueId());
                push(handle, new Vector3d(want.x, want.y, want.z).sub(handle.getLinearVelocity(new Vector3d())),
                        new Vector3d(spins.get(member.getUniqueId())).sub(handle.getAngularVelocity(new Vector3d())));
            }
            data(arrived).remove(CARRY);
            data(arrived).remove(CraftAhead.VELOCITY);
        }
        pilots.forEach((at, pilot) -> {
            if (target.getBlockEntity(at) instanceof ControlPanelBlockEntity panel) {
                panel.setPilot(pilot);
                RocketNetworks.arrived(panel);
            }
        });
        for (var member : crew) arrive(member, target, group);
        crossings++;
        BeyondTheCosmos.LOGGER.debug("Craft {} ({} moved, {} aboard): {} -> {} at {}", craft.getUniqueId(), moved, crew.size(),
                from.dimension().location(), target.dimension().location(), position);
    }

    private static Map<BlockPos, UUID> pilots(List<ServerSubLevel> group) {
        Map<BlockPos, UUID> pilots = new HashMap<>();
        for (var member : group) for (var chunk : member.getPlot().getLoadedChunks())
            for (var entity : chunk.getChunk().getBlockEntities().values())
                if (entity instanceof ControlPanelBlockEntity panel && panel.pilot() != null) pilots.put(panel.getBlockPos(), panel.pilot());
        return pilots;
    }

    static List<Crew> crew(ServerLevel from, List<ServerSubLevel> group) {
        List<Crew> crew = new ArrayList<>();
        for (ServerPlayer player : List.copyOf(from.players())) {
            if (!player.isAlive() || player.isSpectator()) continue;
            Crew member = member(from, player, group, true);
            if (member != null) crew.add(member);
        }
        return crew;
    }
    @Nullable static Crew member(ServerLevel from, ServerPlayer player, List<ServerSubLevel> group, boolean by) {
        ServerSubLevel on = null;
        UUID kept = CrewSetDown.craft(player);
        if (kept != null) for (var member : group) if (member.getUniqueId().equals(kept)) return new Crew(player, member, CrewSetDown.spot(player, kept), null);
        UUID deck = DeckSpot.craft(player);
        if (deck != null) for (var member : group) if (member.getUniqueId().equals(deck)) on = member;
        Vector3d told = on == null ? null : DeckSpot.spot(player, on.getUniqueId());
        if (on == null && SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) instanceof ServerSubLevel standing && group.contains(standing)) on = standing;
        if (on == null && by) for (var member : group) if (near(member, player.getBoundingBox())) { on = member; break; }
        if (on == null) return null;
        var vehicle = player.getVehicle();
        Seat seat = vehicle != null && SableCompanion.INSTANCE.getContaining(vehicle) == on
                ? new Seat(vehicle.getUUID(), vehicle.blockPosition(), from.dimension(), RESEAT_AFTER) : null;
        if (seat != null && told == null) told = new Vector3d(seat.block().getX() + 0.5, seat.block().getY() + 0.5, seat.block().getZ() + 0.5);
        return new Crew(player, on, told != null ? told : onTheCraft(on, standingSpot(from, player, on)), seat);
    }
    private static Vector3d standingSpot(ServerLevel level, ServerPlayer player, ServerSubLevel craft) {
        Vector3d now = CabinEyes.feet(player, craft.logicalPose());
        Vector3d last = CabinEyes.feet(player, craft.lastPose());
        Vector3d tick = new Vector3d(last).sub(now);
        Vector3d found = null;
        List<Vector3d> feet = List.of(now, last, new Vector3d(last).add(tick), new Vector3d(now).sub(tick)), reads = feet;
        if (!CabinEyes.applies(level)) {
            Vector3d upright = upright(player, craft);
            List<Vector3d> bodies = feet.stream().map(at -> new Vector3d(at).add(upright)).toList();
            boolean over = craft.logicalPose().orientation().transform(new Vector3d(0, 1, 0)).y < 0.7;
            reads = new ArrayList<>(over ? bodies : feet);
            reads.addAll(over ? feet : bodies);
            if (atControls(player, craft)) reads.addAll(0, List.of(byEye(player, craft.logicalPose()), byEye(player, craft.lastPose())));
        }
        for (int low = 0; found == null && low < (reads == feet ? 1 : 3); low++) for (Vector3d at : reads)
            if ((low == 0 || within(craft, at)) && (found = onFloor(level, player, new Vector3d(at).sub(0, low * 0.45, 0))) != null) break;
        if (found == null && reads != feet) for (Vector3d at : reads.subList(0, feet.size()))
            if (!blocked(level, player, at.x, at.y, at.z) && within(craft, at)) { found = at; break; }
        spotRead = String.format(Locale.ROOT, "against the newest pose %.2f %.2f %.2f, the last %.2f %.2f %.2f, taken %s",
                now.x, now.y, now.z, last.x, last.y, last.z, found == null ? "the last (none stands)" : String.format(Locale.ROOT, "%.2f %.2f %.2f", found.x, found.y, found.z));
        return found == null ? last : found;
    }
    private static Vector3d upright(ServerPlayer player, ServerSubLevel craft) {
        return craft.logicalPose().orientation().transformInverse(new Vector3d(0, 1, 0)).sub(0, 1, 0).mul(player.getBbHeight() / 2);
    }
    private static Vector3d byEye(ServerPlayer player, Pose3dc pose) {
        double eye = player.getEyeHeight();
        return pose.transformPositionInverse(new Vector3d(player.getX(), player.getY() + eye, player.getZ())).sub(0, eye, 0);
    }
    private static boolean atControls(ServerPlayer player, ServerSubLevel craft) {
        return pilots(List.of(craft)).containsValue(player.getUUID());
    }
    private static boolean within(ServerSubLevel craft, Vector3d spot) {
        var blocks = craft.getPlot().getBoundingBox();
        return blocks != null && spot.x >= blocks.minX() && spot.x <= blocks.maxX() + 1 && spot.y >= blocks.minY() && spot.y <= blocks.maxY() + 1
                && spot.z >= blocks.minZ() && spot.z <= blocks.maxZ() + 1;
    }
    public static volatile String spotRead = "";
    @Nullable private static Vector3d onFloor(ServerLevel level, ServerPlayer player, Vector3d at) {
        Vector3d found = floorUnder(level, player, at);
        for (int side = 0; found == null && side < ASIDE.size(); side++) found = floorUnder(level, player, new Vector3d(at).add(ASIDE.get(side)));
        return found;
    }
    private static final List<Vector3d> ASIDE = aside();
    private static List<Vector3d> aside() {
        List<Vector3d> steps = new ArrayList<>();
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++)
            if ((x != 0 || z != 0) && x * x + z * z <= 36) steps.add(new Vector3d(x / 16.0, 0, z / 16.0));
        steps.sort(Comparator.comparingDouble(Vector3d::lengthSquared));
        return List.copyOf(steps);
    }
    @Nullable private static Vector3d floorUnder(ServerLevel level, ServerPlayer player, Vector3d at) {
        Vector3d spot = new Vector3d(at);
        for (int step = 0; step < 16 && blocked(level, player, spot.x, spot.y, spot.z); step++) spot.y += 1 / 32.0;
        if (blocked(level, player, spot.x, spot.y, spot.z) || !blocked(level, player, spot.x, spot.y - 0.5, spot.z)) return null;
        for (int step = 0; step < 16 && !blocked(level, player, spot.x, spot.y - 1 / 32.0, spot.z); step++) spot.y -= 1 / 32.0;
        return spot;
    }
    private static Vector3d onTheCraft(ServerSubLevel craft, Vector3d spot) {
        var blocks = craft.getPlot().getBoundingBox();
        if (blocks == null) return spot;
        double minX = blocks.minX(), minY = blocks.minY(), minZ = blocks.minZ();
        double maxX = blocks.maxX() + 1.0, maxY = blocks.maxY() + 1.0, maxZ = blocks.maxZ() + 1.0;
        if (spot.x >= minX - 0.2 && spot.x <= maxX + 0.2 && spot.z >= minZ - 0.2 && spot.z <= maxZ + 0.2 && spot.y >= minY - 1 && spot.y <= maxY + 2.5) return spot;
        return new Vector3d(Math.clamp(spot.x, minX + 0.3, maxX - 0.3), Math.clamp(spot.y, minY, maxY), Math.clamp(spot.z, minZ + 0.3, maxZ - 0.3));
    }

    private static void leave(Crew member, ServerLevel target, Vector3d origin, Vec3 position, Quaterniond turn, Vec3 up, Vec3 speed) {
        var player = member.player();
        if (member.seat() != null) player.removeVehicle();
        ((PoseKept) player).cosmos$keepPose(PoseKept.ACROSS);
        double eye = player.getEyeHeight();
        Vector3d head = member.seat() != null && CabinEyes.applies(player.level()) ? member.on().logicalPose().orientation().transform(new Vector3d(0, eye, 0)) : new Vector3d(0, eye, 0);
        Vector3d at = turn.transform(new Vector3d(player.getX(), player.getY(), player.getZ()).add(head).sub(origin)).add(position.x, position.y - eye, position.z);
        Vec3 there = new Vec3(at.x, at.y, at.z);
        Vec3 view = player.getLookAngle();
        Vector3d look = turn.transform(new Vector3d(view.x, view.y, view.z));
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(look.y, -1, 1)));
        Vec3 motion = speed.scale(1 / 20.0);
        PacketDistributor.sendToPlayer(player, new TravelPose(target.dimension().location(), there, motion, yaw, pitch, up));
        if (SeamlessWorlds.holds(player, target)) SeamlessWorlds.cross(player, target, there, yaw, pitch);
        else {
            CraftTracking.leaving(player, player.serverLevel(), false);
            player.teleportTo(target, there.x, there.y, there.z, Set.of(), yaw, pitch);
        }
        player.setDeltaMovement(motion);
        player.fallDistance = 0;
        SpaceTravel.data(player).putLong("lastTransition", target.getGameTime());
        SpaceEnvironment.update(player);
    }

    private static void arrive(Crew member, ServerLevel target, List<ServerSubLevel> group) {
        var player = member.player();
        var arrivals = SubLevelContainer.getContainer(target);
        if (player.level() != target || arrivals == null) return;
        if (!(arrivals.getSubLevel(member.on().getUniqueId()) instanceof ServerSubLevel on)) return;
        for (var joined : group) if (arrivals.getSubLevel(joined.getUniqueId()) instanceof ServerSubLevel arrived) CraftTracking.send(player, arrived);
        Vector3d spot = clear(target, player, member.spot());
        ((PlayerFreezeExtension) player).sable$freezeTo(on.getUniqueId(), spot);
        player.connection.send(new ClientboundCustomPayloadPacket(new ClientboundFreezePlayerPacket(on.getUniqueId(), spot)));
        if (member.seat() != null) RESEAT.put(player.getUUID(), new Seat(member.seat().seat(), member.seat().block(), target.dimension(), RESEAT_AFTER));
    }

    public static Vector3d clear(ServerLevel level, ServerPlayer player, Vector3d spot) {
        Vector3d best = null;
        double least = Double.MAX_VALUE;
        for (int step = 0; step <= 16 && step * 0.125 < least; step++) {
            double up = step * 0.125, y = spot.y + up;
            if (!blocked(level, player, spot.x, y, spot.z)) return new Vector3d(spot.x, y, spot.z);
            for (Vector3d aside : ASIDE) {
                double way = up + aside.length();
                if (way >= least) break;
                double x = spot.x + aside.x, z = spot.z + aside.z;
                if (blocked(level, player, x, y, z) || !blocked(level, player, x, y - 0.5, z)) continue;
                best = new Vector3d(x, y, z);
                least = way;
                break;
            }
        }
        return best != null ? best : spot;
    }

    private static boolean blocked(ServerLevel level, ServerPlayer player, double x, double y, double z) {
        AABB box = player.getDimensions(player.getPose()).makeBoundingBox(x, y, z).deflate(1.0E-4);
        for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            var shape = level.getBlockState(at).getCollisionShape(level, at);
            if (!shape.isEmpty() && shape.bounds().move(at).intersects(box)) return true;
        }
        return false;
    }

    private static void reseat(MinecraftServer server) {
        var seats = RESEAT.entrySet().iterator();
        while (seats.hasNext()) {
            var entry = seats.next();
            var seat = entry.getValue();
            if (seat.ticksLeft() > 0) {
                entry.setValue(new Seat(seat.seat(), seat.block(), seat.world(), seat.ticksLeft() - 1));
                continue;
            }
            seats.remove();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            ServerLevel level = server.getLevel(seat.world());
            if (player == null || level == null || player.level() != level || player.isPassenger()) continue;
            var vehicle = level.getEntity(seat.seat());
            if (vehicle != null && vehicle.isAlive()) player.startRiding(vehicle, true);
            else sitDown(level, seat.block(), player);
        }
    }

    private static void sitDown(ServerLevel level, BlockPos block, ServerPlayer player) {
        try {
            Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
                    .getMethod("sitDown", Level.class, BlockPos.class, Entity.class).invoke(null, level, block, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            BeyondTheCosmos.LOGGER.debug("Could not seat {} again at {}", player.getName().getString(), block, e);
        }
    }

    private static void push(RigidBodyHandle handle, Vector3d linear, Vector3d angular) {
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(linear, angular);
    }

    private static CompoundTag data(ServerSubLevel craft) {
        var tag = craft.getUserDataTag();
        if (tag == null) {
            tag = new CompoundTag();
            craft.setUserDataTag(tag);
        }
        return tag;
    }

    private static boolean waiting(ServerSubLevel craft, long time) {
        Long at = CROSSED.get(craft.getUniqueId());
        return at != null && time - at >= 0 && time - at < CosmosConfig.TRANSITION_COOLDOWN.get();
    }

    private static final double HOLD_REACH = 256, HOLD_TICKS = 40, HOLD_OUTSIDE = 8;
    /** Whether a craft can be holding this player at a spot on it: the spot is on the craft, the craft near them. */
    public static boolean canHold(ServerPlayer player, UUID id, Vector3d spot) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null || !(crafts.getSubLevel(id) instanceof ServerSubLevel craft) || craft.isRemoved()) return false;
        var blocks = craft.getPlot().getBoundingBox();
        if (blocks != null && !new AABB(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX() + 1.0, blocks.maxY() + 1.0, blocks.maxZ() + 1.0)
                .inflate(HOLD_OUTSIDE).contains(spot.x, spot.y, spot.z)) return false;
        Vector3d there = craft.logicalPose().transformPosition(new Vector3d(spot));
        double reach = HOLD_REACH + velocity(craft).length() / 20 * HOLD_TICKS;
        return player.distanceToSqr(there.x, there.y, there.z) <= reach * reach;
    }

    private static boolean near(ServerSubLevel craft, AABB box) { return craft.boundingBox().toMojang().inflate(1.5).intersects(box); }

    private static Vec3 position(ServerSubLevel craft) {
        var at = craft.logicalPose().position();
        return new Vec3(at.x(), at.y(), at.z());
    }

    private static Vec3 velocity(ServerSubLevel craft) {
        var handle = RigidBodyHandle.of(craft);
        var v = handle != null && handle.isValid() ? handle.getLinearVelocity(new Vector3d()) : new Vector3d(craft.latestLinearVelocity);
        return new Vec3(v.x, v.y, v.z);
    }

    private static Vector3d spin(ServerSubLevel craft) {
        var handle = RigidBodyHandle.of(craft);
        return handle != null && handle.isValid() ? handle.getAngularVelocity(new Vector3d()) : new Vector3d(craft.latestAngularVelocity);
    }

    private CraftCrossing() {}
}
