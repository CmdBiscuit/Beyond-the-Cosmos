package com.beyondthecosmos.world;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Auroras on Earth and Mars. */
public final class Auroras {
    public static final long INTERVAL = 288_000, DURATION = 24_000, RAMP = 600;
    private static final String SAVE = BeyondTheCosmos.MOD_ID + "_auroras";
    public static long interval() { return 1_200L * CosmosConfig.get(CosmosConfig.AURORA_EVERY); }

    public enum Sky { EARTH, MARS }

    public static float intensity(long start, long end, double time) {
        if (end <= start || time <= start || time >= end) return 0;
        double t = Math.clamp(Math.min(time - start, end - time) / RAMP, 0, 1);
        return (float) (t * t * (3 - 2 * t));
    }

    public static final class State extends SavedData {
        final long[] start = new long[2], end = new long[2], next = {-1, -1};
        private static State load(CompoundTag tag, HolderLookup.Provider registries) {
            var state = new State();
            for (Sky sky : Sky.values()) {
                String key = sky.name().toLowerCase(Locale.ROOT);
                state.start[sky.ordinal()] = tag.getLong(key + "Start");
                state.end[sky.ordinal()] = tag.getLong(key + "End");
                state.next[sky.ordinal()] = tag.contains(key + "Next") ? tag.getLong(key + "Next") : -1;
            }
            return state;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            for (Sky sky : Sky.values()) {
                String key = sky.name().toLowerCase(Locale.ROOT);
                tag.putLong(key + "Start", start[sky.ordinal()]);
                tag.putLong(key + "End", end[sky.ordinal()]);
                tag.putLong(key + "Next", next[sky.ordinal()]);
            }
            return tag;
        }
        public float intensity(Sky sky, double time) { return Auroras.intensity(start[sky.ordinal()], end[sky.ordinal()], time); }
        public long end(Sky sky) { return end[sky.ordinal()]; }
        public long next(Sky sky) { return next[sky.ordinal()]; }
        public void due(Sky sky, long at) { next[sky.ordinal()] = at; setDirty(); }
    }
    private static final SavedData.Factory<State> FACTORY = new SavedData.Factory<>(State::new, State::load, null);

    public static State state(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, SAVE);
    }
    private static long now(MinecraftServer server) { return server.overworld().getGameTime(); }

    public static void start(MinecraftServer server, Sky sky, long duration) {
        var state = state(server);
        long now = now(server);
        int i = sky.ordinal();
        float current = state.intensity(sky, now);
        if (current > 0) {
            state.start[i] = now - Math.round(RAMP * current);
            state.end[i] = Math.max(state.end[i], now + duration);
        } else {
            state.start[i] = now;
            state.end[i] = now + Math.max(duration, 2 * RAMP);
        }
        state.setDirty();
        broadcast(server);
        var dimension = sky == Sky.EARTH ? Level.OVERWORLD : CelestialBodies.MARS_DIMENSION;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.level().dimension().equals(dimension))
                player.displayClientMessage(Component.translatable("message.beyondthecosmos.aurora_" + sky.name().toLowerCase(Locale.ROOT)), true);
    }
    public static boolean stop(MinecraftServer server, Sky sky) {
        var state = state(server);
        long now = now(server);
        int i = sky.ordinal();
        float current = state.intensity(sky, now);
        if (current <= 0) return false;
        state.end[i] = now + Math.max(1, Math.round(RAMP * current));
        state.start[i] = Math.min(state.start[i], state.end[i] - 2 * RAMP);
        state.setDirty();
        broadcast(server);
        return true;
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
    public static final class Events {
        @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
            var server = event.getServer();
            var state = state(server);
            long now = now(server);
            long interval = interval();
            boolean on = CosmosConfig.get(CosmosConfig.AURORAS);
            for (Sky sky : Sky.values()) {
                int i = sky.ordinal();
                if (state.next[i] < 0 || state.next[i] > now + interval) { state.next[i] = now + (sky == Sky.EARTH ? interval : interval / 2); state.setDirty(); }
                if (now >= state.next[i]) {
                    while (state.next[i] <= now) state.next[i] += interval;
                    state.setDirty();
                    if (on) start(server, sky, DURATION);
                }
            }
            if (server.getTickCount() % 100 == 0) broadcast(server);
        }
        @SubscribeEvent public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) send(player);
        }
        @SubscribeEvent public static void moved(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) send(player);
        }
        @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
            event.getDispatcher().register(Commands.literal("aurora").requires(source -> source.hasPermission(2))
                    .then(Commands.literal("start")
                            .executes(context -> started(context.getSource(), DURATION))
                            .then(Commands.argument("seconds", IntegerArgumentType.integer(60, 7200))
                                    .executes(context -> started(context.getSource(), IntegerArgumentType.getInteger(context, "seconds") * 20L))))
                    .then(Commands.literal("stop").executes(context -> {
                        boolean any = false;
                        for (Sky sky : skies(context.getSource())) any |= stop(context.getSource().getServer(), sky);
                        boolean stopped = any;
                        context.getSource().sendSuccess(() -> Component.translatable(stopped
                                ? "commands.beyondthecosmos.aurora.stopped" : "commands.beyondthecosmos.aurora.none"), true);
                        return stopped ? 1 : 0;
                    }))
                    .then(Commands.literal("status").executes(context -> {
                        var server = context.getSource().getServer();
                        var state = state(server);
                        long now = now(server);
                        for (Sky sky : Sky.values()) {
                            float strength = state.intensity(sky, now);
                            Component world = Component.translatable("body.beyondthecosmos." + sky.name().toLowerCase(Locale.ROOT));
                            context.getSource().sendSuccess(() -> strength > 0
                                    ? Component.translatable("commands.beyondthecosmos.aurora.active", world, Math.round(strength * 100), minutes(state.end(sky) - now))
                                    : Component.translatable("commands.beyondthecosmos.aurora.next", world, minutes(state.next(sky) - now)), false);
                        }
                        return 1;
                    })));
        }
        private static int started(CommandSourceStack source, long duration) {
            for (Sky sky : skies(source)) start(source.getServer(), sky, duration);
            source.sendSuccess(() -> Component.translatable("commands.beyondthecosmos.aurora.started", minutes(duration)), true);
            return 1;
        }
        private static List<Sky> skies(CommandSourceStack source) {
            var dimension = source.getLevel().dimension();
            if (dimension.equals(Level.OVERWORLD)) return List.of(Sky.EARTH);
            if (dimension.equals(CelestialBodies.MARS_DIMENSION)) return List.of(Sky.MARS);
            return List.of(Sky.values());
        }
        private static String minutes(long ticks) {
            long seconds = Math.max(0, ticks) / 20;
            return seconds / 3600 > 0 ? seconds / 3600 + "h " + seconds % 3600 / 60 + "m" : seconds / 60 + "m " + seconds % 60 + "s";
        }
        private Events() {}
    }

    private static void broadcast(MinecraftServer server) {
        for (var player : server.getPlayerList().getPlayers()) send(player);
    }
    private static void send(ServerPlayer player) {
        if (player.connection.hasChannel(Sync.TYPE)) PacketDistributor.sendToPlayer(player, sync(state(player.getServer())));
    }
    private static Sync sync(State state) { return new Sync(state.start[0], state.end[0], state.start[1], state.end[1]); }

    private static final long[] seenStart = new long[2], seenEnd = new long[2];
    public static float seen(Sky sky, double time) { return intensity(seenStart[sky.ordinal()], seenEnd[sky.ordinal()], time); }
    public static long seenStart(Sky sky) { return seenStart[sky.ordinal()]; }

    public record Sync(long earthStart, long earthEnd, long marsStart, long marsEnd) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(CelestialBodies.id("auroras"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
                (buf, sync) -> { buf.writeLong(sync.earthStart); buf.writeLong(sync.earthEnd); buf.writeLong(sync.marsStart); buf.writeLong(sync.marsEnd); },
                buf -> new Sync(buf.readLong(), buf.readLong(), buf.readLong(), buf.readLong()));
        @Override public Type<Sync> type() { return TYPE; }
    }
    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("1").playToClient(Sync.TYPE, Sync.CODEC, (sync, context) -> context.enqueueWork(() -> {
                seenStart[0] = sync.earthStart; seenEnd[0] = sync.earthEnd;
                seenStart[1] = sync.marsStart; seenEnd[1] = sync.marsEnd;
            }));
        }
        private Network() {}
    }
    private Auroras() {}
}
