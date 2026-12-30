package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The worlds' own clock, the space clock: time warp's second piece. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class SpaceTime {
    public static final long TEST = Long.getLong("beyondthecosmos.spaceClockShift", 0L);
    private static final String SAVE = "beyondthecosmos_space_time";

    private static volatile double serverAhead = TEST, clientAhead = TEST;
    private static volatile Thread clientThread;

    public static double ahead() {
        if (BY_SPACE_CLOCK.get() != null) return 0;
        return Thread.currentThread() == clientThread ? clientAhead : serverAhead;
    }
    private static final ThreadLocal<Boolean> BY_SPACE_CLOCK = new ThreadLocal<>();
    public static <T> T bySpaceClock(Supplier<T> work) {
        Boolean before = BY_SPACE_CLOCK.get();
        BY_SPACE_CLOCK.set(Boolean.TRUE);
        try { return work.get(); } finally { if (before == null) BY_SPACE_CLOCK.remove(); }
    }
    public static double at(double gameTime) { return gameTime + ahead(); }
    public static double game(double spaceTime) { return spaceTime - ahead(); }
    public static double phase(double gameTime, long period) { return (gameTime + ahead()) % period * (2 * Math.PI / period); }

    public static final class State extends SavedData {
        double ahead;
        static State load(CompoundTag tag, HolderLookup.Provider registries) {
            State state = new State();
            state.ahead = tag.getDouble("ahead");
            return state;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putDouble("ahead", ahead);
            return tag;
        }
    }
    private static final SavedData.Factory<State> FACTORY = new SavedData.Factory<>(State::new, State::load, null);
    private static State state(MinecraftServer server) { return server.overworld().getDataStorage().computeIfAbsent(FACTORY, SAVE); }

    public static void set(MinecraftServer server, double ahead) {
        State state = state(server);
        if (state.ahead == ahead) return;
        state.ahead = ahead;
        state.setDirty();
        serverAhead = ahead + TEST;
        tell(server);
    }
    public static double saved(MinecraftServer server) { return state(server).ahead; }

    private static volatile int serverRate = 1;
    private static volatile double clientRate = 1;
    public static double rate() { return Thread.currentThread() == clientThread ? clientRate : serverRate; }
    public static void run(MinecraftServer server, int rate) {
        var overworld = server.overworld();
        long now = overworld.getGameTime();
        boolean day = overworld.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
        if (rate != wantedRate) {
            wantedRate = rate;
            switchAt = now + 1 + LEAD;
            tell(server, new Told(serverAhead + (double) (serverRate - 1) * (switchAt - now), rate, switchAt, day ? rate - 1 : 0));
        }
        if (now >= switchAt && serverRate != wantedRate) serverRate = wantedRate;
        if (serverRate > 1) {
            State state = state(server);
            state.ahead += serverRate - 1;
            state.setDirty();
            serverAhead = state.ahead + TEST;
            if (day) CelestialBodies.moveDayOn(overworld, (serverRate - 1) * CelestialBodies.dayPerTick(overworld), overworld::setDayTime);
            if (serverRate == wantedRate && server.getTickCount() % 20 == 0) tell(server, new Told(serverAhead, serverRate, now + 1, day ? serverRate - 1 : 0));
        }
    }
    private static final int LEAD = 5;
    private static volatile int wantedRate = 1;
    private static volatile long switchAt;
    private static void tell(MinecraftServer server, Told told) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) if (player.connection.hasChannel(Told.TYPE)) PacketDistributor.sendToPlayer(player, told);
    }
    private static void tell(MinecraftServer server) { tell(server, told(server)); }
    private static Told told(MinecraftServer server) {
        var overworld = server.overworld();
        boolean day = overworld.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
        return new Told(serverAhead, serverRate, overworld.getGameTime(), day ? serverRate - 1 : 0);
    }

    private static volatile boolean serverRunning;
    @SubscribeEvent static void started(ServerStartedEvent event) {
        serverRunning = true;
        serverAhead = state(event.getServer()).ahead + TEST;
        if (serverAhead != 0) BeyondTheCosmos.LOGGER.info("The space clock is {} ticks ahead of game time{}", serverAhead,
                TEST != 0 ? " (" + TEST + " of them the test shift, -PspaceClockShift)" : "");
    }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) { serverRunning = false; serverAhead = TEST; serverRate = 1; }
    @SubscribeEvent static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.connection.hasChannel(Told.TYPE)) PacketDistributor.sendToPlayer(player, told(player.server));
    }

    public record Told(double ahead, double rate, long gameTime, long dayExtra) implements CustomPacketPayload {
        public static final Type<Told> TYPE = new Type<>(CelestialBodies.id("space_time"));
        public static final StreamCodec<FriendlyByteBuf, Told> CODEC = StreamCodec.of((buf, told) -> {
            buf.writeDouble(told.ahead);
            buf.writeDouble(told.rate);
            buf.writeLong(told.gameTime);
            buf.writeLong(told.dayExtra);
        }, buf -> new Told(buf.readDouble(), buf.readDouble(), buf.readLong(), buf.readLong()));
        @Override public Type<Told> type() { return TYPE; }
    }
    private static volatile Told clientTold = new Told(TEST, 1, 0, 0), clientNext;
    private static volatile double clientGame = Double.NaN;
    public static void told(Told told) {
        clientThread = Thread.currentThread();
        if (!serverRunning) serverAhead = told.ahead();
        if (told.gameTime() > clientGame) { clientNext = told; return; }
        clientTold = told;
        clientNext = null;
        clientRate = told.rate();
        clientNow(Double.isNaN(clientGame) ? told.gameTime() : clientGame);
    }
    public static void clientNow(double gameTime) {
        clientGame = gameTime;
        Told next = clientNext;
        if (next != null && gameTime >= next.gameTime()) {
            clientTold = next;
            clientNext = null;
            clientRate = next.rate();
        }
        Told told = clientTold;
        clientAhead = told.ahead() + (told.rate() - 1) * (gameTime - told.gameTime());
    }
    public static long clientDayExtra() { return clientTold.dayExtra(); }
    public static void left() { clientTold = new Told(TEST, 1, 0, 0); clientNext = null; clientGame = Double.NaN; clientAhead = TEST; clientRate = 1; }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class Client {
        @SubscribeEvent static void out(ClientPlayerNetworkEvent.LoggingOut event) { left(); }
        @SubscribeEvent static void tick(ClientTickEvent.Pre event) { now(1); }
        @SubscribeEvent static void frame(RenderFrameEvent.Pre event) { now(event.getPartialTick().getGameTimeDeltaPartialTick(false)); }
        private static void now(double on) {
            var level = Minecraft.getInstance().level;
            if (level != null) clientNow(level.getGameTime() + on);
        }
        private Client() {}
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("1").playToClient(Told.TYPE, Told.CODEC, (told, context) -> context.enqueueWork(() -> told(told)));
        }
        private Network() {}
    }

    private SpaceTime() {}
}
