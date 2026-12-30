package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

/** The belt's rocks' own slots of space's dimension. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class RockSlots {
    public static final String PREFIX = "rock-";
    public static final double REACH = 100_000;
    public static final double HOLD = 30_000;
    private static final double FROM = SpaceFrame.PLANET_OUT - SpaceFrame.PLANET_REACH + 150_000;
    public static final int COLUMNS = 28;
    private static final String SAVE = BeyondTheCosmos.MOD_ID + "_rock_slots";

    public static Vec3 middle(int square) {
        return new Vec3(-(FROM + REACH + 2 * REACH * (square % COLUMNS)), 0, -(FROM + REACH + 2 * REACH * (square / COLUMNS)));
    }
    public static int square(Vec3 local) {
        double x = -local.x - FROM, z = -local.z - FROM;
        if (x < 0 || z < 0) return -1;
        int column = (int) (x / (2 * REACH)), row = (int) (z / (2 * REACH));
        return column < COLUMNS && row < COLUMNS ? row * COLUMNS + column : -1;
    }
    public static boolean is(@Nullable SpaceFrame.Slot slot) { return slot != null && slot.id().startsWith(PREFIX); }

    record Given(int rock, SpaceFrame.Railed railed) {}
    private static volatile Map<Integer, Given> given = Map.of();
    private static volatile Map<Integer, Integer> squareOf = Map.of();
    private static volatile SpaceFrame.Slot[] slots = new SpaceFrame.Slot[COLUMNS * COLUMNS];

    @Nullable public static SpaceFrame.Slot at(Vec3 local) {
        int square = square(local);
        return square < 0 ? null : slots[square];
    }
    @Nullable public static SpaceFrame.Slot of(int rock) {
        Integer square = squareOf.get(rock);
        return square == null ? null : slots[square];
    }
    public static int rock(SpaceFrame.Slot slot) {
        if (!is(slot)) return -1;
        try {
            var held = given.get(Integer.parseInt(slot.id().substring(PREFIX.length())));
            return held == null ? -1 : held.rock();
        } catch (NumberFormatException e) { return -1; }
    }
    public static int rockIn(int square) {
        var held = given.get(square);
        return held == null ? -1 : held.rock();
    }
    @Nullable public static Vec3 pathPlace(int rock, double time) {
        Integer square = squareOf.get(rock);
        if (square == null) return null;
        var held = given.get(square);
        return held == null ? null : held.railed().rail().place(SpaceTime.at(time));
    }
    public static List<SpaceFrame.Slot> all() {
        List<SpaceFrame.Slot> list = new ArrayList<>();
        for (SpaceFrame.Slot slot : slots) if (slot != null) list.add(slot);
        return list;
    }

    public static final class State extends SavedData {
        final Map<Integer, Given> squares = new TreeMap<>();
        public static State load(CompoundTag tag, HolderLookup.Provider registries) {
            var state = new State();
            for (Tag each : tag.getList("rocks", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) each;
                int square = entry.getInt("square"), rock = entry.getInt("rock");
                var railed = railed(entry.getLongArray("path"));
                if (square >= 0 && square < COLUMNS * COLUMNS && rock >= 0 && rock < Belt.COUNT && railed != null) state.squares.put(square, new Given(rock, railed));
            }
            return state;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var list = new ListTag();
            for (var entry : squares.entrySet()) {
                var each = new CompoundTag();
                each.putInt("square", entry.getKey());
                each.putInt("rock", entry.getValue().rock());
                each.putLongArray("path", numbers(entry.getValue().railed()));
                list.add(each);
            }
            tag.put("rocks", list);
            return tag;
        }
    }
    private static final SavedData.Factory<State> FACTORY = new SavedData.Factory<>(State::new, State::load, null);
    public static State state(MinecraftServer server) { return server.overworld().getDataStorage().computeIfAbsent(FACTORY, SAVE); }

    private static long[] numbers(SpaceFrame.Railed railed) {
        var rail = railed.rail();
        var knot = rail.first();
        double[] all = {knot.time(), knot.place().x, knot.place().y, knot.place().z, knot.velocity().x, knot.velocity().y, knot.velocity().z, rail.dayAhead()};
        long[] bits = new long[all.length];
        for (int i = 0; i < all.length; i++) bits[i] = Double.doubleToRawLongBits(all[i]);
        return bits;
    }
    @Nullable private static SpaceFrame.Railed railed(long[] bits) {
        if (bits.length != 8) return null;
        double[] n = new double[8];
        for (int i = 0; i < 8; i++) n[i] = Double.longBitsToDouble(bits[i]);
        return new SpaceFrame.Railed(new Rail(n[0], new Vec3(n[1], n[2], n[3]), new Vec3(n[4], n[5], n[6]), n[7]), Vec3.ZERO, Vec3.ZERO, 0);
    }
    private static SpaceFrame.Slot slot(int square, SpaceFrame.Railed railed) {
        return new SpaceFrame.Slot(PREFIX + square, middle(square), REACH, Vec3.ZERO, null, railed);
    }

    @Nullable public static SpaceFrame.Slot open(MinecraftServer server, int rock, double time) {
        var existing = of(rock);
        if (existing != null) return existing;
        var state = state(server);
        for (int square = 0; square < COLUMNS * COLUMNS; square++) {
            if (state.squares.containsKey(square)) continue;
            Vec3 place = Belt.kepler(rock, time), velocity = Belt.kepler(rock, time + 0.5).subtract(Belt.kepler(rock, time - 0.5)).scale(20);
            var rail = new Rail(SpaceTime.at(time), place, velocity, CelestialBodies.dayAhead(time));
            state.squares.put(square, new Given(rock, new SpaceFrame.Railed(rail, Vec3.ZERO, Vec3.ZERO, time)));
            state.setDirty();
            publish(server);
            BeyondTheCosmos.LOGGER.info("Belt: rock {} ({}, {} blocks across, {}) given slot {}, at {}, {}, {} going {} blocks a second", rock, Belt.designation(rock),
                    Math.round(Belt.size(rock)), Belt.kind(rock).name().toLowerCase(Locale.ROOT), PREFIX + square,
                    Math.round(place.x), Math.round(place.y), Math.round(place.z), Math.round(velocity.length()));
            return slots[square];
        }
        BeyondTheCosmos.LOGGER.warn("Belt: every one of the {} rock slots is given; rock {} is left as it is", COLUMNS * COLUMNS, rock);
        return null;
    }
    public static void tell(MinecraftServer server) { publish(server); }

    private static void publish(MinecraftServer server) {
        var state = state(server);
        install(state.squares);
        var news = Sync.of(state.squares);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) send(player, news);
    }
    private static void install(Map<Integer, Given> table) {
        var copy = new HashMap<>(table);
        Map<Integer, Integer> squares = new HashMap<>();
        var made = new SpaceFrame.Slot[COLUMNS * COLUMNS];
        for (var entry : copy.entrySet()) {
            squares.put(entry.getValue().rock(), entry.getKey());
            made[entry.getKey()] = slot(entry.getKey(), entry.getValue().railed());
        }
        given = copy;
        squareOf = squares;
        slots = made;
    }
    private static void send(ServerPlayer player, Sync news) {
        if (player.connection.hasChannel(Sync.TYPE)) PacketDistributor.sendToPlayer(player, news);
    }

    @SubscribeEvent static void starting(ServerStartingEvent event) {
        var state = state(event.getServer());
        install(state.squares);
        if (!state.squares.isEmpty()) BeyondTheCosmos.LOGGER.info("Belt: {} rock(s) have slots", state.squares.size());
    }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) { install(Map.of()); NEAR.clear(); }
    public static void left() { install(Map.of()); }
    @SubscribeEvent static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getServer() == null) return;
        send(player, Sync.of(state(player.getServer()).squares));
    }
    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 1200 == 0 && !given.isEmpty()) state(server).setDirty();
    }

    private record Looked(long time, List<Integer> rocks) {}
    private static final Map<UUID, Looked> NEAR = new HashMap<>();
    private static final double LOOK = HOLD + 4 * 2 * 5_000;
    public static int near(UUID group, List<Vec3> places, long time) {
        Vec3 first = places.get(0);
        if (!Belt.within(first, time, LOOK)) { NEAR.remove(group); return -1; }
        var looked = NEAR.get(group);
        if (looked == null || time - looked.time() >= 40 || time < looked.time()) {
            double spread = 0;
            for (Vec3 place : places) spread = Math.max(spread, place.distanceTo(first));
            List<Integer> rocks = new ArrayList<>();
            for (var near : Belt.near(first, time, LOOK + spread, 8)) rocks.add(near.rock());
            looked = new Looked(time, rocks);
            NEAR.put(group, looked);
            if (NEAR.size() > 64) NEAR.clear();
        }
        int best = -1;
        double nearest = HOLD;
        for (int rock : looked.rocks()) {
            Vec3 at = Belt.center(rock, time);
            for (Vec3 place : places) {
                double apart = at.distanceTo(place);
                if (apart < nearest) { nearest = apart; best = rock; }
            }
        }
        return best;
    }
    public static boolean keeps(SpaceFrame.Slot slot, List<Vec3> places, double factor, long time) {
        int rock = rock(slot);
        if (rock < 0) return false;
        Vec3 at = Belt.center(rock, time);
        for (Vec3 place : places) if (at.distanceTo(place) < HOLD * factor) return true;
        return false;
    }

    public record Sync(int[] squares, int[] rocks, long[][] paths) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(CelestialBodies.id("rock_slots"));
        public static final StreamCodec<FriendlyByteBuf, Sync> CODEC = StreamCodec.of((buf, sync) -> {
            buf.writeVarInt(sync.squares.length);
            for (int i = 0; i < sync.squares.length; i++) {
                buf.writeVarInt(sync.squares[i]);
                buf.writeVarInt(sync.rocks[i]);
                buf.writeLongArray(sync.paths[i]);
            }
        }, buf -> {
            int n = buf.readVarInt();
            int[] squares = new int[n], rocks = new int[n];
            long[][] paths = new long[n][];
            for (int i = 0; i < n; i++) {
                squares[i] = buf.readVarInt();
                rocks[i] = buf.readVarInt();
                paths[i] = buf.readLongArray();
            }
            return new Sync(squares, rocks, paths);
        });
        static Sync of(Map<Integer, Given> table) {
            int n = table.size(), i = 0;
            int[] squares = new int[n], rocks = new int[n];
            long[][] paths = new long[n][];
            for (var entry : table.entrySet()) {
                squares[i] = entry.getKey();
                rocks[i] = entry.getValue().rock();
                paths[i++] = numbers(entry.getValue().railed());
            }
            return new Sync(squares, rocks, paths);
        }
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("1").playToClient(Sync.TYPE, Sync.CODEC, (sync, context) -> context.enqueueWork(() -> {
                if (ServerLifecycleHooks.getCurrentServer() != null) return;
                Map<Integer, Given> table = new HashMap<>();
                for (int i = 0; i < sync.squares().length; i++) {
                    var railed = railed(sync.paths()[i]);
                    if (railed != null) table.put(sync.squares()[i], new Given(sync.rocks()[i], railed));
                }
                install(table);
            }));
        }
    }

    private RockSlots() {}
}
