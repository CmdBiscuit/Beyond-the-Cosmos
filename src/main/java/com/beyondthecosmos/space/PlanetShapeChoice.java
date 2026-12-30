package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The choice of planets for each world. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class PlanetShapeChoice {
    private static final String SAVE = BeyondTheCosmos.MOD_ID + "_planets";

    public static final class State extends SavedData {
        PlanetShape shape = PlanetShape.CUBE;
        boolean chosen;
        private static State load(CompoundTag tag, HolderLookup.Provider registries) { return read(tag); }
        static State read(CompoundTag tag) {
            var state = new State();
            state.shape = PlanetShape.byKey(tag.getString("shape"));
            state.chosen = tag.getBoolean("chosen");
            return state;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putString("shape", shape.key());
            tag.putBoolean("chosen", chosen);
            return tag;
        }
    }
    private static final SavedData.Factory<State> FACTORY = new SavedData.Factory<>(State::new, State::load, null);
    private static State starting;

    @SubscribeEvent public static void aboutToStart(ServerAboutToStartEvent event) {
        var server = event.getServer();
        Path root = server.getWorldPath(LevelResource.ROOT);
        State state = null;
        Path file = root.resolve("data").resolve(SAVE + ".dat");
        if (Files.isRegularFile(file)) {
            try {
                state = State.read(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("data"));
            } catch (Exception failed) {
                BeyondTheCosmos.LOGGER.warn("Could not read this world's planets ({}); asking again", file, failed);
            }
        }
        if (state == null) {
            state = new State();
            PlanetShape forced = forced(server);
            if (playedBefore(root)) state.chosen = true;
            else if (forced != null) { state.shape = forced; state.chosen = true; }
        }
        starting = state;
        PlanetShape.setServer(state.shape, !state.chosen);
        BeyondTheCosmos.LOGGER.info("This world's planets: {}{}", state.shape.key(), state.chosen ? "" : " (not chosen yet: asking)");
    }

    @SubscribeEvent public static void starting(ServerStartingEvent event) {
        var saved = state(event.getServer());
        if (starting != null && (saved.shape != starting.shape || saved.chosen != starting.chosen)) {
            saved.shape = starting.shape;
            saved.chosen = starting.chosen;
            saved.setDirty();
        }
        starting = null;
    }

    private static State state(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, SAVE);
    }

    private static PlanetShape forced(MinecraftServer server) {
        String value = System.getProperty("beyondthecosmos.planetShape", "");
        if (!value.isEmpty()) return value.equals("ask") ? null : PlanetShape.byKey(value);
        boolean testing = Boolean.getBoolean("beyondthecosmos.smoke") || Boolean.getBoolean("beyondthecosmos.serverSmoke")
                || server instanceof GameTestServer;
        return testing ? PlanetShape.CUBE : null;
    }

    private static boolean playedBefore(Path root) {
        Path data = root.resolve("data");
        return Files.exists(data.resolve(BeyondTheCosmos.MOD_ID + "_auroras.dat"))
                || Files.exists(data.resolve(BeyondTheCosmos.MOD_ID + "_mars_dust_storm.dat"))
                || Files.isDirectory(root.resolve("dimensions").resolve(BeyondTheCosmos.MOD_ID));
    }

    private static boolean mayChoose(ServerPlayer player) {
        var server = player.getServer();
        return server != null && (server.isSingleplayerOwner(player.getGameProfile()) || player.hasPermissions(2));
    }

    @SubscribeEvent public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) send(player);
    }

    private static void send(ServerPlayer player) {
        if (!player.connection.hasChannel(Sync.TYPE)) return;
        boolean pending = PlanetShape.pending();
        PacketDistributor.sendToPlayer(player, new Sync(PlanetShape.current().key(), pending, pending && mayChoose(player)));
        if (pending && !mayChoose(player)) player.displayClientMessage(Component.translatable("message.beyondthecosmos.planets_not_chosen"), false);
    }

    private static void chosen(ServerPlayer player, PlanetShape shape) {
        if (!PlanetShape.pending() || !mayChoose(player)) return;
        var server = player.getServer();
        var state = state(server);
        state.shape = shape;
        state.chosen = true;
        state.setDirty();
        PlanetShape.setServer(shape, false);
        BeyondTheCosmos.LOGGER.info("{} chose this world's planets: {}", player.getGameProfile().getName(), shape.key());
        for (var each : server.getPlayerList().getPlayers()) send(each);
    }

    public record Sync(String shape, boolean pending, boolean ask) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(CelestialBodies.id("planet_shape"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
                (buf, sync) -> { buf.writeUtf(sync.shape); buf.writeBoolean(sync.pending); buf.writeBoolean(sync.ask); },
                buf -> new Sync(buf.readUtf(), buf.readBoolean(), buf.readBoolean()));
        @Override public Type<Sync> type() { return TYPE; }
    }
    public record Choose(String shape) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(CelestialBodies.id("choose_planet_shape"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.of(
                (buf, choose) -> buf.writeUtf(choose.shape), buf -> new Choose(buf.readUtf()));
        @Override public Type<Choose> type() { return TYPE; }
    }

    public static volatile Consumer<Sync> clientHandler = sync -> {};

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToClient(Sync.TYPE, Sync.CODEC, (sync, context) -> context.enqueueWork(() -> {
                PlanetShape.setClient(PlanetShape.byKey(sync.shape));
                clientHandler.accept(sync);
            }));
            registrar.playToServer(Choose.TYPE, Choose.CODEC, (choose, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) chosen(player, PlanetShape.byKey(choose.shape));
            }));
        }
        private Network() {}
    }
    private PlanetShapeChoice() {}
}
