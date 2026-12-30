package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.ThroatRide;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Through the wormhole. */
public final class WormholeTransit {
    public record Through(boolean intoNear, boolean moved) implements CustomPacketPayload {
        public static final Type<Through> TYPE = new Type<>(CelestialBodies.id("wormhole_through"));
        public static final StreamCodec<FriendlyByteBuf, Through> CODEC = StreamCodec.of((buf, through) -> {
                    buf.writeBoolean(through.intoNear);
                    buf.writeBoolean(through.moved);
                }, buf -> new Through(buf.readBoolean(), buf.readBoolean()));
        @Override public Type<Through> type() { return TYPE; }
    }

    public static volatile int transits, lastPlayers, lastCrafts;
    public static volatile boolean lastIntoNear;
    public static volatile long askedAt = Long.MIN_VALUE;

    public static CelestialBody goingInto(Vec3 place, Vec3 velocity, double time) {
        for (var mouth : MOUTHS) {
            Vec3 middle = mouth.center(time);
            if (!Gargantua.inMouth(middle, place, 0)) continue;
            Vec3 against = velocity.subtract(mouth.orbitalVelocity(time).scale(20));
            if (against.dot(place.subtract(middle)) < 0) return mouth;
        }
        return null;
    }
    private static final List<CelestialBody> MOUTHS = List.of(CelestialBodies.WORMHOLE, CelestialBodies.FAR_WORMHOLE);

    static void goThrough(SpaceShift.Group group, CelestialBody mouth, Vec3 place, double time, String name) {
        boolean intoNear = mouth == CelestialBodies.WORMHOLE;
        CelestialBody other = intoNear ? CelestialBodies.FAR_WORMHOLE : CelestialBodies.WORMHOLE;
        Vec3 jump = Gargantua.through(place, intoNear, time).subtract(place);
        Vec3 jumpDv = other.orbitalVelocity(time).subtract(mouth.orbitalVelocity(time));
        SpaceShift.through(group, SpaceFrame.of(other), jump, jumpDv, (long) time);
        askedAt = (long) time;
        for (ServerPlayer player : group.players()) PacketDistributor.sendToPlayer(player, new Through(intoNear, false));
        BeyondTheCosmos.LOGGER.info("Wormhole: {} goes into the mouth {} {} blocks from its middle; out of the other {} blocks on",
                name, intoNear ? "by Saturn" : "by Gargantua", Math.round(place.distanceTo(mouth.center(time))), String.format(Locale.ROOT, "%.4g", jump.length()));
    }

    static void wentThrough(ServerLevel space, List<ServerPlayer> players, List<UUID> crafts, SpaceFrame.Slot to, long time) {
        boolean intoNear = to.equals(SpaceFrame.of(CelestialBodies.FAR_WORMHOLE));
        transits++;
        lastPlayers = players.size();
        lastCrafts = crafts.size();
        lastIntoNear = intoNear;
        for (ServerPlayer player : players) PacketDistributor.sendToPlayer(player, new Through(intoNear, true));
        BeyondTheCosmos.LOGGER.info("Wormhole: {} player(s) and {} craft(s) through, out by {}", players.size(), crafts.size(), intoNear ? "Gargantua" : "Saturn");
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("1").playToClient(Through.TYPE, Through.CODEC, (through, context) -> context.enqueueWork(() ->
                    ThroatRide.went(through.intoNear(), through.moved())));
        }
        private Network() {}
    }

    private WormholeTransit() {}
}
