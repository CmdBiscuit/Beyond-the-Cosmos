package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.sable.CraftShift;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Moving a group from one slot of space's dimension to another, with nothing to see. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class SpaceShift {
    public record Moved(Vec3 by, Vec3 dv, int sableTick, List<UUID> crafts, int[] things, boolean withPlayer) implements CustomPacketPayload {
        public static final Type<Moved> TYPE = new Type<>(CelestialBodies.id("space_shift"));
        public static final StreamCodec<FriendlyByteBuf, Moved> CODEC = StreamCodec.of((buf, moved) -> {
            buf.writeVec3(moved.by);
            buf.writeVec3(moved.dv);
            buf.writeInt(moved.sableTick);
            buf.writeVarInt(moved.crafts.size());
            for (UUID id : moved.crafts) buf.writeUUID(id);
            buf.writeVarIntArray(moved.things);
            buf.writeBoolean(moved.withPlayer);
        }, buf -> {
            Vec3 by = buf.readVec3();
            Vec3 dv = buf.readVec3();
            int tick = buf.readInt();
            int count = buf.readVarInt();
            List<UUID> crafts = new ArrayList<>(count);
            for (int i = 0; i < count; i++) crafts.add(buf.readUUID());
            int[] things = buf.readVarIntArray();
            return new Moved(by, dv, tick, List.copyOf(crafts), things, buf.readBoolean());
        });
        @Override public Type<Moved> type() { return TYPE; }
    }

    public record Group(UUID key, List<ServerPlayer> players, List<UUID> crafts) {}

    private static final class Pending {
        SpaceFrame.Slot to;
        final long since;
        final boolean asked;
        Group group;
        @Nullable CraftShift.Way way;
        @Nullable SpaceFrame.Slot wayFrom;
        long plannedAt;
        int plans;
        boolean missed;
        final LongOpenHashSet spots = new LongOpenHashSet();
        final Map<UUID, Vec3> seen = new HashMap<>();
        Vec3 jump = Vec3.ZERO, jumpDv = Vec3.ZERO;
        @Nullable Vec3 fixedBy;
        long fixedAt;
        @Nullable SpaceFrame.Slot fixedFrom;
        Pending(Group group, SpaceFrame.Slot to, long since, boolean asked) { this.group = group; this.to = to; this.since = since; this.asked = asked; }
        boolean through() { return jump != Vec3.ZERO; }
    }
    private static Vec3 throughBy(Pending pending, SpaceFrame.Slot from, long time) {
        Vec3 dv = dv(from, pending.to, time).add(pending.jumpDv);
        if (pending.fixedBy == null || !from.equals(pending.fixedFrom)) {
            pending.fixedBy = by(from, pending.to, time).add(pending.jump);
            pending.fixedAt = time;
            pending.fixedFrom = from;
        }
        return pending.fixedBy.add(dv.scale(time - pending.fixedAt));
    }
    private static final Map<UUID, Pending> PENDING = new LinkedHashMap<>();
    private static final int WAIT = 40, MOST_PLANS = 4;
    static final double ALONG = 512;

    public static int shifts, lastWaited, lastCrafts, lastPlayers, lastThings, lastPlans;
    public static long lastNanos;
    public static Vec3 lastDv = Vec3.ZERO;
    public static int lastRiders;
    public static int givenUp;

    public static void request(ServerPlayer player, SpaceFrame.Slot to) {
        PENDING.put(player.getUUID(), new Pending(new Group(player.getUUID(), List.of(player), List.of()), to, player.level().getGameTime(), true));
    }
    public static boolean pending(ServerPlayer player) { return PENDING.containsKey(player.getUUID()); }
    static boolean asked(ServerPlayer player) {
        var pending = PENDING.get(player.getUUID());
        return pending != null && pending.asked;
    }
    static void want(Group group, SpaceFrame.Slot to, long time) {
        var pending = PENDING.get(group.key());
        if (pending != null && (pending.asked || pending.through())) return;
        if (pending != null && pending.to.equals(to)) { pending.group = group; return; }
        PENDING.put(group.key(), new Pending(group, to, time, false));
    }
    static void through(Group group, SpaceFrame.Slot to, Vec3 jump, Vec3 jumpDv, long time) {
        var pending = PENDING.get(group.key());
        if (pending != null && pending.asked) return;
        if (pending != null && pending.through() && pending.to.equals(to)) { pending.group = group; return; }
        var going = new Pending(group, to, time, false);
        going.jump = jump;
        going.jumpDv = jumpDv;
        PENDING.put(group.key(), going);
    }
    static boolean goingThrough(UUID key) {
        var pending = PENDING.get(key);
        return pending != null && pending.through();
    }
    static void drop(UUID key) {
        var pending = PENDING.get(key);
        if (pending != null && !pending.asked && !pending.through()) PENDING.remove(key);
    }
    @Nullable static SpaceFrame.Slot wanted(UUID key) {
        var pending = PENDING.get(key);
        return pending == null || pending.asked ? null : pending.to;
    }
    static boolean goingInto(SpaceFrame.Slot slot) {
        for (var pending : PENDING.values()) if (pending.to.equals(slot)) return true;
        return false;
    }

    private static final Long2LongOpenHashMap LOADING = new Long2LongOpenHashMap();
    private static final int MOST_LOADING = 400, MOST_WAITING = 1000;
    private static void loading(Iterable<Long> chunks, long time) {
        for (long chunk : chunks) LOADING.putIfAbsent(chunk, time);
    }
    private static void keepLoading(ServerLevel space, long time) {
        for (var entries = LOADING.long2LongEntrySet().fastIterator(); entries.hasNext(); ) {
            var entry = entries.next();
            var pos = new ChunkPos(entry.getLongKey());
            if (space.isPositionEntityTicking(pos.getMiddleBlockPosition(64)) || time - entry.getLongValue() > MOST_LOADING) { entries.remove(); continue; }
            space.getChunkSource().addRegionTicket(TICKET, pos, 2, pos);
        }
    }
    public static int loadingNow() { return LOADING.size(); }

    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        if (space == null) { LOADING.clear(); PENDING.clear(); return; }
        long time = space.getGameTime();
        if (!LOADING.isEmpty()) keepLoading(space, time);
        DeepSpace.decide(server, space, time);
        if (PENDING.isEmpty()) return;
        for (var entries = PENDING.entrySet().iterator(); entries.hasNext(); ) {
            var pending = entries.next().getValue();
            if (pending.asked) {
                ServerPlayer player = server.getPlayerList().getPlayer(pending.group.key());
                if (player == null || !player.isAlive() || !player.level().dimension().equals(CelestialBodies.SPACE)) { entries.remove(); continue; }
                pending.group = testGroup(player);
            }
            var moving = moving(space, pending.group, pending.to, time);
            if (moving == null) { entries.remove(); continue; }
            boolean ontoRail = pending.to.rail() != null && SpaceSlots.fresh(pending.to);
            if (ontoRail) pending.to = SpaceSlots.rebase(server, pending.to, moving.from, time);
            Vec3 by = pending.through() ? throughBy(pending, moving.from, time) : by(moving.from, pending.to, time),
                    dv = ontoRail ? Vec3.ZERO : dv(moving.from, pending.to, time).add(pending.jumpDv);
            boolean ready = true;
            if (!moving.crafts.isEmpty()) {
                if (pending.way == null || !moving.from.equals(pending.wayFrom)) {
                    if (LOADING.size() > MOST_WAITING) continue;
                    by = anchorAhead(server, space, pending, moving, time);
                    plan(pending, space, moving, by, dv, time);
                }
                CraftShift.hold(space, pending.way);
                int readiness = CraftShift.readiness(space, moving.crafts, by, dv.scale(20), pending.way, (time - pending.plannedAt) / 20.0);
                if (readiness < 0) {
                    if (!pending.missed) BeyondTheCosmos.LOGGER.info("Space shift: stretch {} of {}'s way across missed, {} ticks after it was planned: {} of {} chunks under it not ticking yet",
                            pending.plans, name(server, pending.group), time - pending.plannedAt, CraftShift.lastNotReady,
                            CraftShift.lastNeeded);
                    pending.missed = true;
                    if (pending.plans >= MOST_PLANS) {
                        BeyondTheCosmos.LOGGER.warn("Space shift: {} not moved: their craft's way across was never ready ({} stretches, {} of {} chunks not ticking at the last)",
                                name(server, pending.group), pending.plans, CraftShift.lastNotReady, CraftShift.lastNeeded);
                        givenUp++;
                        entries.remove();
                        continue;
                    }
                    if (!stillMaking(pending.way) && LOADING.size() <= MOST_WAITING) {
                        by = anchorAhead(server, space, pending, moving, time);
                        plan(pending, space, moving, by, dv, time);
                    }
                }
                if (readiness != 1) ready = false;
            }
            for (ServerPlayer player : moving.walking) {
                Vec3 was = pending.seen.put(player.getUUID(), player.position());
                Vec3 motion = was == null ? Vec3.ZERO : player.position().subtract(was);
                Vec3 across = OtherFlight.flies(player) ? motion : motion.add(dv);
                Vec3 there = player.position().add(by);
                long chunk = ChunkPos.asLong(BlockPos.containing(there));
                if (!pending.spots.contains(chunk) && pending.spots.longStream().noneMatch(LOADING::containsKey)) {
                    pending.spots.clear();
                    holdAlong(space, there, across, pending.spots);
                } else holdAgain(space, pending.spots);
                if (!space.isPositionEntityTicking(BlockPos.containing(there)) || !sendable(space, there)) ready = false;
            }
            if (!ready && (!moving.crafts.isEmpty() || time - pending.since < WAIT)) continue;
            entries.remove();
            if (!ready) BeyondTheCosmos.LOGGER.warn("Space shift: {}'s spot across still not ready after {} ticks; moving all the same", name(server, pending.group), WAIT);
            if (pending.way != null) BeyondTheCosmos.LOGGER.info("Space shift: the crafts' way across ready {} ticks after it was planned ({} stretch(es), {} chunks, {} still being made in all)",
                    time - pending.plannedAt, pending.plans, pending.way.chunks().size(), LOADING.size());
            shift(space, by, dv, moving, pending.to, time, time - pending.since);
            if (pending.way != null && !moving.crafts.isEmpty())
                BeyondTheCosmos.LOGGER.info("Space shift: the crafts came {} blocks from where their way across was planned to bring them", String.format(Locale.ROOT, "%.1f",
                        CraftShift.cameOff(space, moving.crafts, pending.way, (time - pending.plannedAt) / 20.0)));
            lastPlans = pending.plans;
            if (pending.through()) WormholeTransit.wentThrough(space, moving.players(), moving.crafts(), pending.to, time);
        }
    }

    private static Vec3 by(SpaceFrame.Slot from, SpaceFrame.Slot to, long time) {
        return to.toLocal(from.toTrue(Vec3.ZERO, time), time);
    }
    private static Vec3 dv(SpaceFrame.Slot from, SpaceFrame.Slot to, long time) {
        return from.velocity(time).subtract(to.velocity(time));
    }
    private static Vec3 anchorAhead(MinecraftServer server, ServerLevel space, Pending pending, Moving moving, long time) {
        if (pending.to.deep() && SpaceSlots.fresh(pending.to)) {
            boolean shared = false;
            for (var other : PENDING.values()) if (other != pending && other.to.equals(pending.to)) shared = true;
            if (!shared && !DeepSpace.occupied(space, pending.to)) {
                Vec3 velocity = moving.from().trueVelocity(CraftShift.velocity(space, moving.crafts()), time);
                var places = CraftShift.places(space, moving.crafts());
                if (!places.isEmpty()) {
                    Vec3 ahead = moving.from().toTrue(places.get(0), time).add(velocity.scale(CraftShift.lead(velocity.length())));
                    pending.to = SpaceSlots.reanchor(server, pending.to, ahead);
                }
            }
        }
        return pending.through() ? throughBy(pending, moving.from(), time) : by(moving.from(), pending.to, time);
    }

    static boolean ridesAlong(ServerPlayer player) {
        var vehicle = player.getVehicle();
        if (vehicle == null) return false;
        if (vehicle instanceof PathfinderEntity) return true;
        return ModList.get().isLoaded("sable") && CraftShift.seated(player);
    }

    private static final Map<UUID, Long> MOVED = new HashMap<>();
    public static boolean justMoved(UUID id, long time) {
        Long at = MOVED.get(id);
        return at != null && time - at < 40;
    }
    public static void movedNow(UUID id, long time) { MOVED.put(id, time); }

    public record MovedWith(Set<UUID> crafts, int tick) {}
    private static final Map<UUID, MovedWith> MOVED_WITH = new HashMap<>();
    public static final int KEEP = 40;
    @Nullable public static MovedWith movedWith(ServerPlayer player) {
        MovedWith with = MOVED_WITH.get(player.getUUID());
        if (with == null) return null;
        int since = player.server.getTickCount() - with.tick();
        return since >= 0 && since <= KEEP ? with : null;
    }

    private static boolean stillMaking(CraftShift.Way way) {
        for (long chunk : way.chunks()) if (LOADING.containsKey(chunk)) return true;
        return false;
    }

    private static void plan(Pending pending, ServerLevel space, Moving moving, Vec3 by, Vec3 dv, long time) {
        Vec3 pull = Vec3.ZERO;
        var places = CraftShift.places(space, moving.crafts);
        if (!places.isEmpty()) {
            Vec3 velocity = moving.from.trueVelocity(CraftShift.velocity(space, moving.crafts), time);
            var frame = pending.to.rail() != null && SpaceSlots.fresh(pending.to) ? moving.from : pending.to;
            pull = Gravity.at(moving.from.toTrue(places.get(0), time), velocity, time).subtract(frame.acceleration(time));
        }
        pending.way = CraftShift.way(space, moving.crafts, by, dv.scale(20), pull);
        pending.wayFrom = moving.from;
        pending.plannedAt = time;
        pending.plans++;
        pending.missed = false;
        loading(pending.way.chunks(), time);
    }

    private static final TicketType<ChunkPos> TICKET = TicketType.create(
            "beyondthecosmos_shift", Comparator.comparingLong(ChunkPos::toLong), 40);
    private static void holdAround(ServerLevel level, Vec3 at, LongOpenHashSet spots) {
        int cx = SectionPos.blockToSectionCoord(at.x), cz = SectionPos.blockToSectionCoord(at.z);
        long time = level.getGameTime();
        for (int x = cx - 1; x <= cx + 1; x++)
            for (int z = cz - 1; z <= cz + 1; z++) {
                var pos = new ChunkPos(x, z);
                level.getChunkSource().addRegionTicket(TICKET, pos, 2, pos);
                LOADING.putIfAbsent(pos.toLong(), time);
                spots.add(pos.toLong());
            }
    }
    private static void holdAlong(ServerLevel level, Vec3 at, Vec3 motion, LongOpenHashSet spots) {
        double speed = motion.length();
        int steps = speed < 0.5 ? 0 : (int) Math.min(80, Math.ceil(speed * 40 / 16));
        for (int i = 0; i <= steps; i++) holdAround(level, steps == 0 ? at : at.add(motion.scale(40.0 * i / steps)), spots);
    }
    private static void holdAgain(ServerLevel level, LongOpenHashSet spots) {
        for (long chunk : spots) {
            var pos = new ChunkPos(chunk);
            level.getChunkSource().addRegionTicket(TICKET, pos, 2, pos);
        }
    }

    private static Group testGroup(ServerPlayer player) {
        List<ServerPlayer> players = new ArrayList<>();
        List<UUID> crafts = List.of();
        if (ModList.get().isLoaded("sable")) {
            var crafted = CraftShift.group(player);
            crafts = crafted.crafts();
            players.addAll(crafted.crew());
        }
        if (!players.contains(player)) players.add(player);
        return new Group(player.getUUID(), players, crafts);
    }

    private record Moving(SpaceFrame.Slot from, List<UUID> crafts, List<ServerPlayer> players, List<ServerPlayer> walking, int sableTick) {}
    @Nullable private static Moving moving(ServerLevel space, Group group, SpaceFrame.Slot to, long time) {
        SpaceFrame.Slot from = null;
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer player : group.players()) {
            if (!player.isAlive() || player.isRemoved() || player.level() != space) continue;
            var slot = SpaceFrame.at(player.position());
            if (slot.equals(to)) continue;
            if (from == null) from = slot;
            if (slot.equals(from)) players.add(player);
        }
        List<UUID> crafts = List.of();
        List<ServerPlayer> crew = List.of();
        int sableTick = 0;
        if (!group.crafts().isEmpty() && ModList.get().isLoaded("sable")) {
            var crafted = CraftShift.moving(space, group.crafts(), from, to);
            if (crafted != null) {
                if (from == null) from = crafted.from();
                if (crafted.from().equals(from)) {
                    crafts = crafted.crafts();
                    crew = crafted.crew();
                    for (ServerPlayer member : crew) if (!players.contains(member) && member.isAlive()) players.add(member);
                }
                sableTick = crafted.nextTick();
            }
        }
        if (from == null) return null;
        if (ModList.get().isLoaded("sable"))
            for (var each = players.iterator(); each.hasNext(); ) {
                ServerPlayer player = each.next();
                UUID on = crew.contains(player) ? null : CraftShift.aboard(player);
                if (on != null && !crafts.contains(on)) each.remove();
            }
        if (players.isEmpty() && crafts.isEmpty()) return null;
        List<ServerPlayer> walking = new ArrayList<>(players);
        walking.removeAll(crew);
        return new Moving(from, crafts, players, walking, sableTick);
    }

    private static void shift(ServerLevel space, Vec3 by, Vec3 dv, Moving moving, SpaceFrame.Slot to, long time, long waited) {
        long start = System.nanoTime();
        if (to.rail() != null) SpaceSlots.tell(space.getServer());
        SpaceSlots.entered(to);
        MOVED.values().removeIf(at -> time - at > 200);
        for (ServerPlayer player : moving.players()) MOVED.put(player.getUUID(), time);
        for (UUID craft : moving.crafts()) MOVED.put(craft, time);
        int tick = space.getServer().getTickCount();
        MOVED_WITH.values().removeIf(with -> tick - with.tick() > KEEP || tick < with.tick());
        if (!moving.crafts().isEmpty()) {
            Set<UUID> crafts = Set.copyOf(moving.crafts());
            for (ServerPlayer player : moving.players()) {
                MOVED_WITH.put(player.getUUID(), new MovedWith(crafts, tick));
                if (DeckSpot.slipAfterMove > 0) DeckSpot.slip(player.getUUID(), tick + DeckSpot.slipAfterMove);
            }
        }
        List<Entity> things = things(space, moving, by);
        List<ServerPlayer> riders = new ArrayList<>();
        List<PathfinderEntity> vehicles = new ArrayList<>();
        for (ServerPlayer member : moving.players()) {
            if (!ridesAlong(member)) continue;
            riders.add(member);
            if (member.getVehicle() instanceof PathfinderEntity pathfinder && !vehicles.contains(pathfinder)) vehicles.add(pathfinder);
        }
        List<Entity> moved = new ArrayList<>(things);
        moved.addAll(vehicles);
        int[] numbers = moved.stream().mapToInt(Entity::getId).toArray();
        for (ServerPlayer member : moving.walking()) sendAhead(space, member, member.position().add(by));
        var told = new Moved(by, dv, moving.sableTick(), moving.crafts(), numbers, true);
        var riding = new Moved(by, dv, moving.sableTick(), moving.crafts(), numbers, false);
        for (ServerPlayer member : moving.players()) PacketDistributor.sendToPlayer(member, riders.contains(member) ? riding : told);
        if (!moving.crafts().isEmpty()) {
            var watching = CraftShift.watching(space, moving.crafts(), moving.players());
            var seen = new Moved(by, dv, moving.sableTick(), moving.crafts(), new int[0], false);
            for (ServerPlayer watcher : watching) PacketDistributor.sendToPlayer(watcher, seen);
            lastCrafts = CraftShift.move(space, moving.crafts(), by, dv.scale(20));
        } else lastCrafts = 0;
        for (Entity thing : things) {
            thing.teleportTo(thing.getX() + by.x, thing.getY() + by.y, thing.getZ() + by.z);
            if (dv.lengthSqr() > 0) {
                thing.setDeltaMovement(thing.getDeltaMovement().add(dv));
                thing.hurtMarked = true;
            }
        }
        lastDv = dv;
        for (var pathfinder : vehicles) pathfinder.shiftedBetweenSlots(by);
        for (ServerPlayer member : moving.players()) {
            if (!riders.contains(member))
                member.connection.teleport(member.getX() + by.x, member.getY() + by.y, member.getZ() + by.z, member.getYRot(), member.getXRot(), RelativeMovement.ALL);
            AirBurn.shifted(member, by);
        }
        lastRiders = riders.size();
        shifts++;
        lastWaited = (int) waited;
        lastPlayers = moving.players().size();
        lastThings = things.size();
        lastNanos = System.nanoTime() - start;
        BeyondTheCosmos.LOGGER.info("Space shift: moved {} with {} craft(s), {} player(s) and {} loose thing(s) out of slot {} into {}, motion changed by {} a tick, after waiting {} ticks, in {} ms",
                by, lastCrafts, lastPlayers, lastThings, moving.from().id(), to.id(), dv, waited, String.format(Locale.ROOT, "%.2f", lastNanos / 1e6));
    }

    private static boolean sendable(ServerLevel space, Vec3 there) {
        var center = new ChunkPos(BlockPos.containing(there));
        var chunkMap = space.getChunkSource().chunkMap;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (chunkMap.getChunkToSend(ChunkPos.asLong(center.x + dx, center.z + dz)) == null) return false;
        return true;
    }
    private static void sendAhead(ServerLevel space, ServerPlayer player, Vec3 there) {
        if (!player.connection.hasChannel(AheadChunk.TYPE)) return;
        var center = new ChunkPos(BlockPos.containing(there));
        var chunkMap = space.getChunkSource().chunkMap;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                var ready = chunkMap.getChunkToSend(ChunkPos.asLong(center.x + dx, center.z + dz));
                if (ready == null) continue;
                PacketDistributor.sendToPlayer(player, new AheadChunk(space.dimension(), center,
                        new ClientboundLevelChunkWithLightPacket(ready, space.getLightEngine(), null, null)));
                sentAhead++;
            }
    }
    public static int sentAhead;

    private static List<Entity> things(ServerLevel space, Moving moving, Vec3 by) {
        Set<Entity> things = new LinkedHashSet<>();
        List<Vec3> places = new ArrayList<>();
        for (ServerPlayer player : moving.players()) places.add(player.position());
        if (!moving.crafts().isEmpty()) places.addAll(CraftShift.places(space, moving.crafts()));
        for (Vec3 place : places)
            for (Entity entity : space.getEntities((Entity) null, new AABB(place, place).inflate(ALONG), entity ->
                    !(entity instanceof Player) && !entity.isPassenger() && !entity.isVehicle()
                            && entity.isAlive() && moving.from().equals(SpaceFrame.at(entity.position()))))
                things.add(entity);
        return new ArrayList<>(things);
    }

    private static String name(MinecraftServer server, Group group) {
        var player = server.getPlayerList().getPlayer(group.key());
        return player != null ? player.getName().getString() : group.players().isEmpty() ? "a craft " + group.key() : group.players().get(0).getName().getString();
    }

    @SubscribeEvent static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity().getUUID());
        MOVED_WITH.remove(event.getEntity().getUUID());
    }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) { PENDING.clear(); LOADING.clear(); MOVED.clear(); MOVED_WITH.clear(); }

    private SpaceShift() {}
}
