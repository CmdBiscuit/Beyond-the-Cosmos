package com.beyondthecosmos.world;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.mojang.brigadier.arguments.IntegerArgumentType;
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
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Mars's dust storms. */
public final class MarsDustStorm {
    public static final long INTERVAL = 72_000;
    public static final long DURATION = 6_000;
    public static final long RAMP = 600;
    private static final String SAVE = BeyondTheCosmos.MOD_ID + "_mars_dust_storm";
    public static long interval() { return 1_200L * CosmosConfig.get(CosmosConfig.DUST_STORM_EVERY); }
    public static long duration() { return 1_200L * CosmosConfig.get(CosmosConfig.DUST_STORM_MINUTES); }

    public static float intensity(long start, long end, double time) {
        if (end <= start || time <= start || time >= end) return 0;
        double t = Math.clamp(Math.min(time - start, end - time) / RAMP, 0, 1);
        return (float) (t * t * (3 - 2 * t));
    }

    public static final class State extends SavedData {
        long start, end, next = -1;
        private static State load(CompoundTag tag, HolderLookup.Provider registries) {
            var state = new State();
            state.start = tag.getLong("start"); state.end = tag.getLong("end"); state.next = tag.getLong("next");
            return state;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLong("start", start); tag.putLong("end", end); tag.putLong("next", next);
            return tag;
        }
        public float intensity(double time) { return MarsDustStorm.intensity(start, end, time); }
        public long end() { return end; }
        public long next() { return next; }
        public void due(long at) { next = at; setDirty(); }
    }
    private static final SavedData.Factory<State> FACTORY = new SavedData.Factory<>(State::new, State::load, null);

    public static State state(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, SAVE);
    }
    private static long now(MinecraftServer server) { return server.overworld().getGameTime(); }

    public static void start(MinecraftServer server, long duration) {
        var state = state(server);
        long now = now(server);
        float current = state.intensity(now);
        if (current > 0) {
            state.start = now - Math.round(RAMP * current);
            state.end = Math.max(state.end, now + duration);
        } else {
            state.start = now;
            state.end = now + Math.max(duration, 2 * RAMP);
        }
        state.setDirty();
        broadcast(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.level().dimension().equals(CelestialBodies.MARS_DIMENSION))
                player.displayClientMessage(Component.translatable("message.beyondthecosmos.dust_storm_rising"), true);
    }
    public static boolean stop(MinecraftServer server) {
        var state = state(server);
        long now = now(server);
        float current = state.intensity(now);
        if (current <= 0) return false;
        state.end = now + Math.max(1, Math.round(RAMP * current));
        state.start = Math.min(state.start, state.end - 2 * RAMP);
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
            if (state.next < 0 || state.next > now + interval) { state.next = now + interval; state.setDirty(); }
            if (now >= state.next) {
                while (state.next <= now) state.next += interval;
                state.setDirty();
                if (CosmosConfig.get(CosmosConfig.DUST_STORMS)) start(server, duration());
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
            event.getDispatcher().register(Commands.literal("duststorm").requires(source -> source.hasPermission(2))
                    .then(Commands.literal("start")
                            .executes(context -> started(context.getSource(), duration()))
                            .then(Commands.argument("seconds", IntegerArgumentType.integer(60, 3600))
                                    .executes(context -> started(context.getSource(), IntegerArgumentType.getInteger(context, "seconds") * 20L))))
                    .then(Commands.literal("stop").executes(context -> {
                        boolean stopped = stop(context.getSource().getServer());
                        context.getSource().sendSuccess(() -> Component.translatable(stopped
                                ? "commands.beyondthecosmos.duststorm.stopped" : "commands.beyondthecosmos.duststorm.none"), true);
                        return stopped ? 1 : 0;
                    }))
                    .then(Commands.literal("status").executes(context -> {
                        var server = context.getSource().getServer();
                        var state = state(server);
                        long now = now(server);
                        float strength = state.intensity(now);
                        context.getSource().sendSuccess(() -> strength > 0
                                ? Component.translatable("commands.beyondthecosmos.duststorm.active", Math.round(strength * 100), minutes(state.end - now))
                                : Component.translatable("commands.beyondthecosmos.duststorm.clear", minutes(state.next - now)), false);
                        return Math.round(strength * 100);
                    })));
        }
        private static int started(CommandSourceStack source, long duration) {
            start(source.getServer(), duration);
            source.sendSuccess(() -> Component.translatable("commands.beyondthecosmos.duststorm.started", minutes(duration)), true);
            return 1;
        }
        private static String minutes(long ticks) {
            long seconds = Math.max(0, ticks) / 20;
            return seconds / 60 + "m " + seconds % 60 + "s";
        }
        private Events() {}
    }

    private static void broadcast(MinecraftServer server) {
        for (var player : server.getPlayerList().getPlayers()) send(player);
    }
    private static void send(ServerPlayer player) {
        if (!player.connection.hasChannel(Sync.TYPE)) return;
        var state = state(player.getServer());
        PacketDistributor.sendToPlayer(player, new Sync(state.start, state.end));
    }

    private static long seenStart, seenEnd;
    public static float seen(double time) { return intensity(seenStart, seenEnd, time); }

    public record Sync(long start, long end) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(CelestialBodies.id("mars_dust_storm"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
                (buf, sync) -> { buf.writeLong(sync.start); buf.writeLong(sync.end); },
                buf -> new Sync(buf.readLong(), buf.readLong()));
        @Override public Type<Sync> type() { return TYPE; }
    }
    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("1").playToClient(Sync.TYPE, Sync.CODEC, (sync, context) -> context.enqueueWork(() -> {
                seenStart = sync.start; seenEnd = sync.end;
            }));
        }
        private Network() {}
    }
    private MarsDustStorm() {}
}
