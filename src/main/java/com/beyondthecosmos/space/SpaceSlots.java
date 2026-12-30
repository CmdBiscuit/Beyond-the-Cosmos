package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

/** Deep space's slots: step 3 of space without an edge. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class SpaceSlots {
    public static final String PREFIX = "deep-";
    public static final double REACH = 1_000_000;
    public static final double OUT = 26_000_000, INNER = OUT - REACH;
    public static final double PLOT_CORNER = 20_380_000;
    public static final List<Vec3> REGIONS = regions();
    public static boolean usable(int region) { return Usable.OF[region]; }
    private static final class Usable {
        static final boolean[] OF = new boolean[REGIONS.size()];
        static {
            for (int region = 0; region < OF.length; region++) {
                Vec3 middle = REGIONS.get(region);
                boolean free = true;
                for (SpaceFrame.Slot world : SpaceFrame.PLANETS)
                    if (Math.abs(middle.x - world.middle().x) < REACH + world.reach() && Math.abs(middle.z - world.middle().z) < REACH + world.reach()) free = false;
                OF[region] = free;
            }
        }
    }
    private static List<Vec3> regions() {
        List<Vec3> regions = new ArrayList<>();
        double step = 2 * OUT / 20;
        for (int i = 0; i <= 20; i++) {
            double along = -OUT + step * i;
            regions.add(new Vec3(-OUT, 0, along));
            if (along + REACH < PLOT_CORNER) regions.add(new Vec3(OUT, 0, along));
            if (i > 0 && i < 20) regions.add(new Vec3(along, 0, -OUT));
            if (i > 0 && along + REACH < PLOT_CORNER) regions.add(new Vec3(along, 0, OUT));
        }
        return List.copyOf(regions);
    }

    private static final String SAVE = BeyondTheCosmos.MOD_ID + "_space_slots";
    public static final class State extends SavedData {
        final Map<Integer, Vec3> slots = new TreeMap<>();
        final Map<UUID, Integer> away = new HashMap<>();
        final Map<Integer, SpaceFrame.Railed> rails = new HashMap<>();
        final Map<Integer, Vec3> retired = new TreeMap<>();
        final Map<Integer, SpaceFrame.Railed> retiredRails = new HashMap<>();
        int layout = OldLayout.NOW;
        int relayedFrom = -1;
        double relayedAt = -1;
        public int layout() { return layout; }
        public int relayedFrom() { return relayedFrom; }
        public List<SpaceFrame.Slot> slots() {
            List<SpaceFrame.Slot> list = new ArrayList<>();
            for (var entry : slots.entrySet()) list.add(slot(entry.getKey(), entry.getValue(), rails.get(entry.getKey())));
            return list;
        }
        public List<SpaceFrame.Slot> retired() {
            List<SpaceFrame.Slot> list = new ArrayList<>();
            for (var entry : retired.entrySet()) list.add(slot(entry.getKey(), entry.getValue(), retiredRails.get(entry.getKey())));
            return list;
        }
        public static State load(CompoundTag tag, HolderLookup.Provider registries) {
            var state = new State();
            state.layout = tag.contains("layout") ? tag.getInt("layout") : 4;
            if (tag.contains("relayedFrom")) {
                state.relayedFrom = tag.getInt("relayedFrom");
                state.relayedAt = tag.getDouble("relayedAt");
            }
            for (Tag each : tag.getList("slots", Tag.TAG_COMPOUND)) {
                var slot = (CompoundTag) each;
                int region = slot.getInt("region");
                if (region >= 0 && region < REGIONS.size()) {
                    state.slots.put(region, new Vec3(slot.getDouble("x"), 0, slot.getDouble("z")));
                    if (slot.contains("rail")) state.rails.put(region, railed(slot.getCompound("rail").getLongArray("at")));
                }
            }
            for (Tag each : tag.getList("retired", Tag.TAG_COMPOUND)) {
                var slot = (CompoundTag) each;
                int region = slot.getInt("region");
                if (region >= 0 && region < REGIONS.size()) {
                    state.retired.put(region, new Vec3(slot.getDouble("x"), 0, slot.getDouble("z")));
                    if (slot.contains("rail")) state.retiredRails.put(region, railed(slot.getCompound("rail").getLongArray("at")));
                }
            }
            for (Tag each : tag.getList("away", Tag.TAG_COMPOUND)) {
                var player = (CompoundTag) each;
                if (player.hasUUID("player")) state.away.put(player.getUUID("player"), player.getInt("region"));
            }
            return state;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.put("slots", listed(slots, rails));
            if (!retired.isEmpty()) tag.put("retired", listed(retired, retiredRails));
            var away = new ListTag();
            for (var entry : this.away.entrySet()) {
                var player = new CompoundTag();
                player.putUUID("player", entry.getKey());
                player.putInt("region", entry.getValue());
                away.add(player);
            }
            tag.put("away", away);
            tag.putInt("layout", layout);
            if (relayedFrom > 0) {
                tag.putInt("relayedFrom", relayedFrom);
                tag.putDouble("relayedAt", relayedAt);
            }
            return tag;
        }
        private static ListTag listed(Map<Integer, Vec3> anchors, Map<Integer, SpaceFrame.Railed> rails) {
            var list = new ListTag();
            for (var entry : anchors.entrySet()) {
                var slot = new CompoundTag();
                slot.putInt("region", entry.getKey());
                slot.putDouble("x", entry.getValue().x);
                slot.putDouble("z", entry.getValue().z);
                var railed = rails.get(entry.getKey());
                if (railed != null) {
                    var rail = new CompoundTag();
                    rail.putLongArray("at", numbers(railed));
                    slot.put("rail", rail);
                }
                list.add(slot);
            }
            return list;
        }
    }
    public static List<SpaceFrame.Slot> retired(MinecraftServer server) { return state(server).retired(); }
    public static int relayedFrom(MinecraftServer server) { return state(server).relayedFrom; }
    public static Vec3 anchorThen(MinecraftServer server, Vec3 anchor) {
        var state = state(server);
        return state.relayedFrom > 0 ? OldLayout.anchorUnmoved(anchor, state.relayedAt, state.relayedFrom) : anchor;
    }
    public static int relay(State state, double time) {
        if (state.layout >= OldLayout.NOW) return 0;
        int from = Math.max(state.layout, 4);
        for (var entry : state.slots.entrySet()) {
            Vec3 was = entry.getValue(), now = OldLayout.anchorMoved(was, time, from);
            entry.setValue(new Vec3(Math.round(now.x / 16) * 16.0, 0, Math.round(now.z / 16) * 16.0));
            if (now.distanceToSqr(was) > 256)
                BeyondTheCosmos.LOGGER.info("Deep space: slot {} moved out with the worlds (from layout {}): showing {}, {} at its middle, {}, {} before",
                        PREFIX + entry.getKey(), from, entry.getValue().x, entry.getValue().z, was.x, was.z);
        }
        int moved = state.slots.size();
        for (var it = state.slots.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            if (usable(entry.getKey())) continue;
            state.retired.put(entry.getKey(), entry.getValue());
            var railed = state.rails.remove(entry.getKey());
            if (railed != null) state.retiredRails.put(entry.getKey(), railed);
            it.remove();
            BeyondTheCosmos.LOGGER.info("Deep space: slot {} let go of, its square now in a giant's: what is in it moves out as it is next seen", PREFIX + entry.getKey());
        }
        state.relayedFrom = from;
        state.relayedAt = time;
        state.layout = OldLayout.NOW;
        state.setDirty();
        return moved;
    }
    public static boolean away(MinecraftServer server, SpaceFrame.Slot slot) {
        int region = region(slot);
        return region >= 0 && state(server).away.containsValue(region);
    }
    @SubscribeEvent static void leaving(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getServer() == null || !player.level().dimension().equals(CelestialBodies.SPACE)) return;
        int region = region(SpaceFrame.at(player.position()));
        if (region < 0) return;
        var state = state(player.getServer());
        state.away.put(player.getUUID(), region);
        state.setDirty();
    }
    private static final SavedData.Factory<State> FACTORY = new SavedData.Factory<>(State::new, State::load, null);
    public static State state(MinecraftServer server) { return server.overworld().getDataStorage().computeIfAbsent(FACTORY, SAVE); }

    public static SpaceFrame.Slot slot(int region, Vec3 anchor) { return slot(region, anchor, null); }
    private static SpaceFrame.Slot slot(int region, Vec3 anchor, @Nullable SpaceFrame.Railed railed) {
        return new SpaceFrame.Slot(PREFIX + region, REGIONS.get(region), REACH, new Vec3(anchor.x, 0, anchor.z), null, railed);
    }
    private static long[] numbers(SpaceFrame.Railed railed) {
        var knot = railed.rail().first();
        double[] all = {knot.time(), knot.place().x, knot.place().y, knot.place().z, knot.velocity().x, knot.velocity().y, knot.velocity().z,
                railed.rail().dayAhead(), railed.offset().x, railed.offset().y, railed.offset().z, railed.drift().x, railed.drift().y, railed.drift().z, railed.since()};
        long[] bits = new long[all.length];
        for (int i = 0; i < all.length; i++) bits[i] = Double.doubleToRawLongBits(all[i]);
        return bits;
    }
    @Nullable private static SpaceFrame.Railed railed(long[] bits) {
        if (bits.length != 15) return null;
        double[] n = new double[15];
        for (int i = 0; i < 15; i++) n[i] = Double.longBitsToDouble(bits[i]);
        return new SpaceFrame.Railed(new Rail(n[0], new Vec3(n[1], n[2], n[3]), new Vec3(n[4], n[5], n[6]), n[7]), new Vec3(n[8], n[9], n[10]), new Vec3(n[11], n[12], n[13]), n[14]);
    }

    @Nullable public static SpaceFrame.Slot openRail(MinecraftServer server, double spaceTime, Vec3 place, Vec3 velocity, double dayAhead, double gameTime, Vec3 drift) {
        var state = state(server);
        for (int region = 0; region < REGIONS.size(); region++) {
            if (state.slots.containsKey(region) || !usable(region)) continue;
            Vec3 anchor = new Vec3(Math.round(place.x / 16) * 16.0, 0, Math.round(place.z / 16) * 16.0);
            var railed = new SpaceFrame.Railed(new Rail(spaceTime, place, velocity, dayAhead), place.subtract(anchor), drift, gameTime);
            state.slots.put(region, anchor);
            state.rails.put(region, railed);
            state.setDirty();
            FRESH.add(region);
            publish(server);
            BeyondTheCosmos.LOGGER.info("Deep space: slot {} opened on a rail, from {}, {}, {} going {} blocks a second", PREFIX + region, Math.round(place.x), Math.round(place.y),
                    Math.round(place.z), Math.round(velocity.length()));
            return slot(region, anchor, railed);
        }
        BeyondTheCosmos.LOGGER.warn("Deep space: every one of the {} slots is in use", REGIONS.size());
        return null;
    }
    @Nullable public static SpaceFrame.Slot openRail(MinecraftServer server, SpaceFrame.Railed like, Vec3 place, double gameTime) {
        var state = state(server);
        for (int region = 0; region < REGIONS.size(); region++) {
            if (state.slots.containsKey(region) || !usable(region)) continue;
            Vec3 anchor = new Vec3(Math.round(place.x / 16) * 16.0, 0, Math.round(place.z / 16) * 16.0);
            var railed = new SpaceFrame.Railed(like.rail(), like.rail().place(SpaceTime.at(gameTime)).subtract(anchor), like.drift(), gameTime);
            state.slots.put(region, anchor);
            state.rails.put(region, railed);
            state.setDirty();
            FRESH.add(region);
            publish(server);
            BeyondTheCosmos.LOGGER.info("Deep space: slot {} opened on the rail of another, at {}, {}, {}", PREFIX + region, Math.round(place.x), Math.round(place.y), Math.round(place.z));
            return slot(region, anchor, railed);
        }
        BeyondTheCosmos.LOGGER.warn("Deep space: every one of the {} slots is in use", REGIONS.size());
        return null;
    }
    public static boolean anyRails(MinecraftServer server) {
        var state = state(server);
        if (state.rails.isEmpty()) return false;
        state.setDirty();
        return true;
    }
    public static int region(SpaceFrame.Slot slot) {
        if (!slot.deep()) return -1;
        try { return Integer.parseInt(slot.id().substring(PREFIX.length())); } catch (NumberFormatException e) { return -1; }
    }

    @Nullable public static SpaceFrame.Slot open(MinecraftServer server, Vec3 at) {
        var state = state(server);
        for (int region = 0; region < REGIONS.size(); region++) {
            if (state.slots.containsKey(region) || !usable(region)) continue;
            Vec3 anchor = new Vec3(Math.round(at.x / 16) * 16.0, 0, Math.round(at.z / 16) * 16.0);
            state.slots.put(region, anchor);
            state.setDirty();
            FRESH.add(region);
            publish(server);
            BeyondTheCosmos.LOGGER.info("Deep space: slot {} opened, showing {}, {} at its middle", PREFIX + region, anchor.x, anchor.z);
            return slot(region, anchor);
        }
        BeyondTheCosmos.LOGGER.warn("Deep space: every one of the {} slots is in use", REGIONS.size());
        return null;
    }
    public static void close(MinecraftServer server, SpaceFrame.Slot slot) {
        int region = region(slot);
        var state = state(server);
        FRESH.remove(region);
        state.rails.remove(region);
        if (region < 0 || state.slots.remove(region) == null) return;
        state.setDirty();
        publish(server);
        BeyondTheCosmos.LOGGER.info("Deep space: slot {} let go", slot.id());
    }

    private static final Set<Integer> FRESH = new HashSet<>();
    public static boolean fresh(SpaceFrame.Slot slot) { return FRESH.contains(region(slot)); }
    public static void entered(SpaceFrame.Slot slot) { FRESH.remove(region(slot)); }
    public static SpaceFrame.Slot reanchor(MinecraftServer server, SpaceFrame.Slot slot, Vec3 at) {
        int region = region(slot);
        var state = state(server);
        if (!FRESH.contains(region) || !state.slots.containsKey(region) || state.rails.containsKey(region)) return slot;
        Vec3 anchor = new Vec3(Math.round(at.x / 16) * 16.0, 0, Math.round(at.z / 16) * 16.0);
        state.slots.put(region, anchor);
        state.setDirty();
        publish(server);
        return slot(region, anchor);
    }
    public static SpaceFrame.Slot rebase(MinecraftServer server, SpaceFrame.Slot slot, SpaceFrame.Slot from, double time) {
        int region = region(slot);
        var state = state(server);
        var railed = state.rails.get(region);
        if (railed == null || !FRESH.contains(region) || !state.slots.containsKey(region)) return slot;
        double clock = SpaceTime.at(time);
        Vec3 drift = railed.rail().velocity(clock).scale(1 / 20.0).subtract(from.velocity(time)).scale(SpaceTime.rate());
        var now = new SpaceFrame.Railed(railed.rail(), railed.rail().place(clock).subtract(railed.origin(time)), drift, time);
        state.rails.put(region, now);
        state.setDirty();
        SpaceFrame.deepSlots(open(server));
        return slot(region, state.slots.get(region), now);
    }
    public static void tell(MinecraftServer server) { publish(server); }
    public static List<SpaceFrame.Slot> open(MinecraftServer server) {
        return state(server).slots();
    }

    private static void publish(MinecraftServer server) {
        var slots = open(server);
        SpaceFrame.deepSlots(slots);
        var news = Sync.of(slots);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) send(player, news);
    }
    private static void send(ServerPlayer player, Sync news) {
        if (player.connection.hasChannel(Sync.TYPE)) PacketDistributor.sendToPlayer(player, news);
    }

    @SubscribeEvent static void starting(ServerStartingEvent event) {
        var server = event.getServer();
        relay(state(server), server.overworld().getGameTime());
        SpaceFrame.deepSlots(open(server));
        int count = state(server).slots.size();
        if (count > 0) BeyondTheCosmos.LOGGER.info("Deep space: {} slot(s) in use", count);
        for (SpaceFrame.Slot slot : SpaceFrame.PLANETS) {
            double needed = DeepSpace.hold(slot.follows(), 0) * DeepSpace.OUT;
            if (needed > slot.reach() - 400_000)
                BeyondTheCosmos.LOGGER.error("Space: {}'s slot reaches {} blocks, too little for what it keeps and 2% ({}): groups going out of it would leave its square",
                        slot.id(), slot.reach(), Math.round(needed));
        }
    }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) { SpaceFrame.deepSlots(List.of()); FRESH.clear(); }
    @SubscribeEvent static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getServer() == null) return;
        var state = state(player.getServer());
        if (state.away.remove(player.getUUID()) != null) state.setDirty();
        send(player, Sync.of(open(player.getServer())));
    }

    public record Sync(int[] regions, double[] anchors, long[][] rails) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(CelestialBodies.id("space_slots"));
        public static final StreamCodec<FriendlyByteBuf, Sync> CODEC = StreamCodec.of((buf, sync) -> {
            buf.writeVarInt(sync.regions.length);
            for (int i = 0; i < sync.regions.length; i++) {
                buf.writeVarInt(sync.regions[i]);
                buf.writeDouble(sync.anchors[2 * i]);
                buf.writeDouble(sync.anchors[2 * i + 1]);
                buf.writeLongArray(sync.rails[i] == null ? new long[0] : sync.rails[i]);
            }
        }, buf -> {
            int count = buf.readVarInt();
            int[] regions = new int[count];
            double[] anchors = new double[2 * count];
            long[][] rails = new long[count][];
            for (int i = 0; i < count; i++) {
                regions[i] = buf.readVarInt();
                anchors[2 * i] = buf.readDouble();
                anchors[2 * i + 1] = buf.readDouble();
                rails[i] = buf.readLongArray();
            }
            return new Sync(regions, anchors, rails);
        });
        static Sync of(List<SpaceFrame.Slot> slots) {
            int[] regions = new int[slots.size()];
            double[] anchors = new double[2 * slots.size()];
            long[][] rails = new long[slots.size()][];
            for (int i = 0; i < slots.size(); i++) {
                regions[i] = region(slots.get(i));
                anchors[2 * i] = slots.get(i).anchor().x;
                anchors[2 * i + 1] = slots.get(i).anchor().z;
                rails[i] = slots.get(i).rail() == null ? null : numbers(slots.get(i).rail());
            }
            return new Sync(regions, anchors, rails);
        }
        List<SpaceFrame.Slot> slots() {
            List<SpaceFrame.Slot> slots = new ArrayList<>();
            for (int i = 0; i < regions.length; i++)
                if (regions[i] >= 0 && regions[i] < REGIONS.size())
                    slots.add(slot(regions[i], new Vec3(anchors[2 * i], 0, anchors[2 * i + 1]), rails[i] == null || rails[i].length == 0 ? null : railed(rails[i])));
            return slots;
        }
        @Override public Type<Sync> type() { return TYPE; }
    }

    static void received(Sync news) {
        if (ServerLifecycleHooks.getCurrentServer() == null) SpaceFrame.deepSlots(news.slots());
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToClient(Sync.TYPE, Sync.CODEC, (news, context) -> context.enqueueWork(() -> received(news)));
        }
        private Network() {}
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class Client {
        @SubscribeEvent static void out(ClientPlayerNetworkEvent.LoggingOut event) {
            if (ServerLifecycleHooks.getCurrentServer() == null) SpaceFrame.deepSlots(List.of());
        }
        private Client() {}
    }

    private SpaceSlots() {}
}
