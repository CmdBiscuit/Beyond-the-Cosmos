package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class TimeWarp {
    public static final int MOST = 4;
    public static final double MOST_PACE = 5_000;
    public static final int NOTHING = 0, OTHERS = 1, SPEED = 2, BEHIND = 3, FROZEN = 4;

    private static final int[] RAILS = {1, 5, 10, 50, 100, 1_000, 10_000, 100_000};
    public static final int MOST_RAILS = RAILS.length - 1;
    public static int rails(int index) { return RAILS[Math.clamp(index, 0, MOST_RAILS)]; }
    public static int mostPhysics() { return Math.clamp(CosmosConfig.get(CosmosConfig.MOST_PHYSICS_WARP), 1, MOST); }
    public static int mostRails() { return Math.clamp(CosmosConfig.get(CosmosConfig.MOST_RAILS_WARP).level(), 0, MOST_RAILS); }
    public static final int SPACE = 5;
    public static final int EDGE = 10;
    private static final double EDGE_BELOW = 512, EDGE_OVER = 400;
    private static boolean atEdge(ServerPlayer player) {
        var world = CelestialBodies.forSurface(player.level().dimension());
        if (world.isPresent()) return player.getY() >= world.get().exitAltitude() - EDGE_BELOW;
        if (!player.level().dimension().equals(CelestialBodies.SPACE)) return false;
        long time = player.level().getGameTime();
        Vec3 place = SpaceFrame.toTrue(player.position(), time);
        for (var body : CelestialBodies.VISIBLE) if (body.distanceToSurface(place, time) < body.entryClearance() + EDGE_OVER) return true;
        return false;
    }

    public record Ask(int level, int rails, double until) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(CelestialBodies.id("time_warp_ask"));
        public static final StreamCodec<FriendlyByteBuf, Ask> CODEC = StreamCodec.of((buf, ask) -> { buf.writeVarInt(ask.level); buf.writeVarInt(ask.rails); buf.writeDouble(ask.until); },
                buf -> new Ask(buf.readVarInt(), buf.readVarInt(), buf.readDouble()));
        @Override public Type<Ask> type() { return TYPE; }
    }
    public static final int TARGET = 11;
    public static final double ARRIVE = 100, LEVEL_SECONDS = 1;
    public static int byTarget(double left) {
        int level = 0;
        while (level < MOST_RAILS && RAILS[level + 1] * 20 * LEVEL_SECONDS <= left) level++;
        return level;
    }
    private static final Map<UUID, Double> UNTIL = new HashMap<>();
    public record State(int level, int asked, int why, int others, int rails, int askedRails, int railsWhy, boolean canRail, String craft, double until) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(CelestialBodies.id("time_warp"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of((buf, state) -> {
            buf.writeVarInt(state.level);
            buf.writeVarInt(state.asked);
            buf.writeVarInt(state.why);
            buf.writeVarInt(state.others);
            buf.writeVarInt(state.rails);
            buf.writeVarInt(state.askedRails);
            buf.writeVarInt(state.railsWhy);
            buf.writeBoolean(state.canRail);
            buf.writeUtf(state.craft, 64);
            buf.writeDouble(state.until);
        }, buf -> new State(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readUtf(64),
                buf.readDouble()));
        @Override public Type<State> type() { return TYPE; }
        public static final State NORMAL = new State(1, 1, NOTHING, 0, 0, 0, NOTHING, false, "", Double.NaN);
    }
    public static volatile Consumer<State> clientHandler = state -> {};

    private static final Map<UUID, Integer> ASKED = new HashMap<>();
    private static final Map<UUID, Pace> SEEN = new HashMap<>();
    private static final Map<UUID, State> TOLD = new HashMap<>();
    private static int level = 1, held = MOST;
    private static boolean ours;
    private static double fastest;
    private static int counted, slow;
    private static long countedFrom;

    private static final class Pace {
        static final int TICKS = 20;
        static final double JUMP = 2_000;
        private final double[] steps = new double[TICKS];
        private Vec3 was;
        private Object wasIn;
        private int next, filled;
        private double sum;
        double at(Vec3 now, Object in) {
            double step = was == null ? 0 : was.distanceTo(now);
            if (step > JUMP || !in.equals(wasIn)) step = filled == 0 ? 0 : sum / filled;
            was = now;
            wasIn = in;
            sum += step - steps[next];
            steps[next] = step;
            next = (next + 1) % TICKS;
            if (filled < TICKS) filled++;
            return Math.max(0, sum) / filled * 20;
        }
    }

    public static int level() { return level; }
    public static double fastest() { return fastest; }
    public static int held() { return held; }

    public static boolean slow(int level, int ticks, long nanos) { return nanos > ticks * (50_000_000L / level) * 11 / 10; }

    public static int bySpeed(double speed) { return speed < 1 ? MOST : (int) Math.clamp(Math.floor(MOST_PACE / speed), 1, MOST); }
    public static int allowed(int now, int lowest, double fastest, int held) {
        int down = bySpeed(fastest), up = bySpeed(fastest * 1.05);
        int speed = now >= down ? down : Math.max(now, up);
        return Math.max(1, Math.min(Math.min(lowest, speed), held));
    }

    public static int why(int level, int asked, int lowest, int speed, int held, boolean frozen) {
        return level >= asked ? NOTHING : frozen ? FROZEN : lowest < asked && lowest <= Math.min(speed, held) ? OTHERS : speed <= held ? SPEED : BEHIND;
    }

    public static void ask(ServerPlayer player, int asked, int askedRails) { ask(player, asked, askedRails, Double.NaN); }
    public static void ask(ServerPlayer player, int asked, int askedRails, double until) {
        if (Double.isFinite(until) && askedRails > 0) UNTIL.put(player.getUUID(), until);
        else UNTIL.remove(player.getUUID());
        ASKED.put(player.getUUID(), Math.clamp(asked, 1, mostPhysics()));
        RAILS_ASKED.put(player.getUUID(), Math.clamp(askedRails, 0, mostRails()));
        held = MOST;
        counted = slow = 0;
    }
    public static int asked(ServerPlayer player) { return ASKED.getOrDefault(player.getUUID(), 1); }
    public static int askedRails(ServerPlayer player) { return RAILS_ASKED.getOrDefault(player.getUUID(), 0); }
    private static final Map<UUID, Integer> RAILS_ASKED = new HashMap<>();
    private static int rails;
    public static int railsLevel() { return rails; }
    public static int railsAllowed(int lowest, boolean inSpace, boolean frozen) { return inSpace || frozen ? 0 : Math.clamp(lowest, 0, MOST_RAILS); }

    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        var players = server.getPlayerList().getPlayers();
        if (players.isEmpty() && level == 1 && rails == 0) return;
        int lowest = players.isEmpty() ? 1 : mostPhysics(), lowestRails = players.isEmpty() ? 0 : mostRails();
        boolean inSpace = false, atEdge = false;
        fastest = 0;
        int mostTo = MOST_RAILS;
        double worldsClock = SpaceTime.at(server.overworld().getGameTime() + 1);
        for (ServerPlayer player : players) {
            Double until = UNTIL.get(player.getUUID());
            if (until == null) continue;
            double left = until - worldsClock;
            if (left <= ARRIVE || RAILS_ASKED.getOrDefault(player.getUUID(), 0) == 0) {
                UNTIL.remove(player.getUUID());
                if (left <= ARRIVE) {
                    RAILS_ASKED.put(player.getUUID(), 0);
                    player.displayClientMessage(Component.translatable("hud.beyondthecosmos.warp.arrived"), true);
                    BeyondTheCosmos.LOGGER.info("Time warp on rails: {} is at the moment warped to ({} ticks of the space clock short of it)", player.getName().getString(), Math.round(left));
                }
            } else mostTo = Math.min(mostTo, byTarget(left));
        }
        for (ServerPlayer player : players) {
            atEdge |= atEdge(player);
            lowest = Math.min(lowest, ASKED.getOrDefault(player.getUUID(), 1));
            lowestRails = Math.min(lowestRails, RAILS_ASKED.getOrDefault(player.getUUID(), 0));
            inSpace |= player.level().dimension().equals(CelestialBodies.SPACE);
            fastest = Math.max(fastest, SEEN.computeIfAbsent(player.getUUID(), id -> new Pace()).at(player.position(), player.level().dimension()));
        }
        var manager = server.tickRateManager();
        boolean frozen = manager.isFrozen() || manager.isSprinting();
        if (level > 1 && !frozen && !server.isPaused()) {
            long clock = System.nanoTime();
            if (counted == 0) countedFrom = clock;
            if (++counted > 20 * level) {
                long took = clock - countedFrom;
                slow = slow(level, counted - 1, took) ? slow + 1 : 0;
                if (slow >= 2) {
                    held = level - 1;
                    BeyondTheCosmos.LOGGER.info("Time warp: the game cannot keep up with {}x ({} ticks a second, {} wanted): held to {}x",
                            level, String.format(Locale.ROOT, "%.1f", (counted - 1) * 1.0E9 / took), 20 * level, held);
                    slow = 0;
                }
                counted = 1;
                countedFrom = clock;
            }
        } else counted = slow = 0;
        boolean wanted = lowestRails > 0 && !frozen;
        boolean falling = inSpace || DeepSpace.lastGroups > 0 && DeepSpace.on(server);
        Rails.want(wanted && falling);
        int most = MOST_RAILS, holds = NOTHING;
        String craft = "";
        if (wanted && falling) {
            if (!Rails.ready()) { most = 0; holds = Rails.why(); craft = Rails.whyFor(); }
            else {
                double mostRate = Rails.capRate(SpaceTime.at(server.overworld().getGameTime() + 1), RAILS[lowestRails]);
                most = 0;
                while (most < lowestRails && RAILS[most + 1] <= mostRate) most++;
                holds = Rails.held();
                craft = Rails.heldFor();
                if (Rails.ended() != null) {
                    RAILS_ASKED.clear();
                    UNTIL.clear();
                    lowestRails = 0;
                    var world = Component.translatable("body.beyondthecosmos." + Rails.ended().id());
                    for (ServerPlayer player : players)
                        player.displayClientMessage(Component.translatable("hud.beyondthecosmos.warp.rails_low", world, Rails.endedFor()), true);
                    BeyondTheCosmos.LOGGER.info("Time warp on rails: ended, {}'s air or ground ahead of {}", Rails.ended().id(), Rails.endedFor());
                }
            }
            SpaceSlots.anyRails(server);
        }
        if (wanted && atEdge) { most = 0; holds = EDGE; craft = ""; }
        if (wanted && mostTo < most) { most = mostTo; holds = TARGET; craft = ""; }
        int railsNow = railsAllowed(Math.min(lowestRails, most), false, frozen);
        if (railsNow != rails) {
            BeyondTheCosmos.LOGGER.info("Time warp on rails: {}x (was {}x; the lowest asked {}x{})", RAILS[railsNow], RAILS[rails], RAILS[lowestRails],
                    falling ? ", in space: " + (holds == NOTHING ? "all on rails" : (Rails.ready() ? "held, " : "not all on rails, ") + holds + (craft.isEmpty() ? "" : " by " + craft)) : "");
            rails = railsNow;
        }
        SpaceTime.run(server, RAILS[rails]);
        int speed = allowed(level, MOST, fastest, MOST);
        int now = frozen || rails > 0 ? 1 : allowed(level, lowest, fastest, held);
        if (now != level) {
            BeyondTheCosmos.LOGGER.info("Time warp: {}x (was {}x; the lowest asked {}x, the fastest player {} blocks a second, the game keeps up with {}x)",
                    now, level, lowest, Math.round(fastest), held);
            level = now;
            if (level > 1 || ours) manager.setTickRate(20f * level);
            ours = level > 1;
            counted = slow = 0;
        }
        for (ServerPlayer player : players) {
            int asked = ASKED.getOrDefault(player.getUUID(), 1), others = 0;
            for (ServerPlayer other : players) if (other != player && ASKED.getOrDefault(other.getUUID(), 1) < asked) others++;
            int askedRails = RAILS_ASKED.getOrDefault(player.getUUID(), 0);
            int railsWhy = rails >= askedRails ? NOTHING : frozen ? FROZEN : lowestRails < askedRails && lowestRails <= most ? OTHERS : holds != NOTHING ? holds : OTHERS;
            var state = new State(level, asked, rails > 0 ? NOTHING : why(level, asked, lowest, speed, held, frozen), others, rails, askedRails, railsWhy,
                    !frozen && mostRails() > 0, railsWhy == holds && holds != NOTHING ? craft : "", UNTIL.getOrDefault(player.getUUID(), Double.NaN));
            if (state.equals(TOLD.put(player.getUUID(), state)) || !player.connection.hasChannel(State.TYPE)) continue;
            PacketDistributor.sendToPlayer(player, state);
        }
    }

    @SubscribeEvent static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        ASKED.remove(id);
        RAILS_ASKED.remove(id);
        UNTIL.remove(id);
        SEEN.remove(id);
        TOLD.remove(id);
    }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) {
        ASKED.clear();
        RAILS_ASKED.clear();
        UNTIL.clear();
        rails = 0;
        Rails.stopped();
        SEEN.clear();
        TOLD.clear();
        level = 1;
        held = MOST;
        counted = slow = 0;
        ours = false;
        fastest = 0;
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToServer(Ask.TYPE, Ask.CODEC, (ask, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) ask(player, ask.level(), ask.rails(), ask.until());
            }));
            registrar.playToClient(State.TYPE, State.CODEC, (state, context) -> context.enqueueWork(() -> clientHandler.accept(state)));
        }
        private Network() {}
    }

    private TimeWarp() {}
}
