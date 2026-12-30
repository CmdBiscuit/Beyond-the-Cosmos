package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.GargantuaFallView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Falling into Gargantua. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class GargantuaFall {
    public static final int RIDE_SECONDS = 8;
    public static final int RIDE_TICKS = RIDE_SECONDS * 20;
    public static final double SEEN_WITHIN = 10_000;
    public static final double OUT_PAST_MOUTH = 20_000;
    public static final ResourceKey<DamageType> SPAGHETTIFIED = ResourceKey.create(Registries.DAMAGE_TYPE, CelestialBodies.id("spaghettified"));

    private record OnRide(int id, long began, boolean creative, Vec3 crossed, boolean told) {
        OnRide over() { return new OnRide(id, began, creative, crossed, true); }
    }
    private static final Map<UUID, OnRide> RIDES = new HashMap<>();
    private static int lastRide;
    public static volatile int begun, spaghettified, putOut;
    static final int LATE_TICKS = 200;

    public record Ride(int id, int ticks, boolean creative, Vec3 crossed) implements CustomPacketPayload {
        public static final Type<Ride> TYPE = new Type<>(CelestialBodies.id("gargantua_ride"));
        public static final StreamCodec<FriendlyByteBuf, Ride> CODEC = StreamCodec.of((buf, ride) -> {
                    buf.writeVarInt(ride.id);
                    buf.writeVarInt(ride.ticks);
                    buf.writeBoolean(ride.creative);
                    buf.writeDouble(ride.crossed.x); buf.writeDouble(ride.crossed.y); buf.writeDouble(ride.crossed.z);
                }, buf -> new Ride(buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())));
        @Override public Type<Ride> type() { return TYPE; }
    }
    public record RideOver(int id) implements CustomPacketPayload {
        public static final Type<RideOver> TYPE = new Type<>(CelestialBodies.id("gargantua_ride_over"));
        public static final StreamCodec<FriendlyByteBuf, RideOver> CODEC = StreamCodec.of((buf, over) -> buf.writeVarInt(over.id),
                buf -> new RideOver(buf.readVarInt()));
        @Override public Type<RideOver> type() { return TYPE; }
    }
    public record Froze(UUID player, String name, Vec3 place, float yaw) implements CustomPacketPayload {
        public static final Type<Froze> TYPE = new Type<>(CelestialBodies.id("gargantua_froze"));
        public static final StreamCodec<FriendlyByteBuf, Froze> CODEC = StreamCodec.of((buf, froze) -> {
                    buf.writeUUID(froze.player);
                    buf.writeUtf(froze.name, 64);
                    buf.writeDouble(froze.place.x); buf.writeDouble(froze.place.y); buf.writeDouble(froze.place.z);
                    buf.writeFloat(froze.yaw);
                }, buf -> new Froze(buf.readUUID(), buf.readUtf(64), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readFloat()));
        @Override public Type<Froze> type() { return TYPE; }
    }

    static void inside(ServerPlayer player, Vec3 place, long time) {
        if (RIDES.containsKey(player.getUUID())) return;
        Long ended = ENDED.get(player.getUUID());
        if (ended != null && time - ended < GRACE_TICKS) return;
        crossed(player, place, time);
    }
    static final int GRACE_TICKS = 60;
    private static final Map<UUID, Long> ENDED = new HashMap<>();
    public static void crossed(ServerPlayer player, Vec3 place, long time) {
        boolean creative = player.isCreative();
        int id = ++lastRide;
        RIDES.put(player.getUUID(), new OnRide(id, time, creative, place, false));
        begun++;
        if (ownGame(player)) PacketDistributor.sendToPlayer(player, new Ride(id, RIDE_TICKS, creative, place));
        int seen = 0;
        for (ServerPlayer other : watchers(player.server.getLevel(CelestialBodies.SPACE), place, player.getUUID())) {
            PacketDistributor.sendToPlayer(other, new Froze(player.getUUID(), player.getGameProfile().getName(), place, player.getYRot()));
            seen++;
        }
        BeyondTheCosmos.LOGGER.info("Gargantua: {} fell past its horizon ({}); {} near saw them freeze there; {} radii from its middle, the server's copy at {} ({}'s square)",
                player.getName().getString(), creative ? "creative: out by the far mouth after the ride" : "the ride, then spaghettified", seen,
                String.format(Locale.ROOT, "%.6f", place.distanceTo(Gargantua.ORIGIN) / Gargantua.HORIZON), player.position(), SpaceFrame.at(player.position()).id());
    }
    public static List<ServerPlayer> watchers(ServerLevel space, Vec3 place, UUID but) {
        List<ServerPlayer> near = new ArrayList<>();
        if (space == null) return near;
        long time = space.getGameTime();
        for (ServerPlayer other : space.players()) {
            if (other.getUUID().equals(but) || other instanceof FakePlayer) continue;
            if (SpaceFrame.toTrue(other.position(), time).distanceToSqr(place) < SEEN_WITHIN * SEEN_WITHIN) near.add(other);
        }
        return near;
    }

    private static boolean ownGame(ServerPlayer player) {
        return player.connection != null && !(player instanceof FakePlayer);
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        tick(player);
    }
    public static void tick(ServerPlayer player) {
        OnRide ride = RIDES.get(player.getUUID());
        if (ride == null) return;
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        int most = ownGame(player) ? RIDE_TICKS + LATE_TICKS : RIDE_TICKS;
        long now = space == null ? ride.began + most : space.getGameTime();
        if (!ride.told() && now - ride.began < most) return;
        RIDES.remove(player.getUUID());
        ENDED.put(player.getUUID(), now);
        if (!player.isAlive()) return;
        if (player.isCreative()) {
            outBy(player);
            putOut++;
        } else {
            player.hurt(spaghettification(player), Float.MAX_VALUE);
            spaghettified++;
            BeyondTheCosmos.LOGGER.info("Gargantua: {} was spaghettified", player.getName().getString());
        }
    }
    public static DamageSource spaghettification(ServerPlayer player) {
        return new DamageSource(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(SPAGHETTIFIED));
    }
    public static boolean riding(ServerPlayer player) { return RIDES.containsKey(player.getUUID()); }
    static void over(ServerPlayer player, int id) {
        RIDES.computeIfPresent(player.getUUID(), (uuid, ride) -> ride.id() == id ? ride.over() : ride);
    }

    public static void outBy(ServerPlayer player) {
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        if (space == null) return;
        double time = space.getGameTime();
        Vec3 place = outPlace(time), look = Gargantua.ORIGIN.subtract(place).normalize();
        Vec3 at = CosmosCommand.localFor(player, place, time);
        if (at == null) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)), pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(look.y, -1, 1)));
        player.stopRiding();
        player.teleportTo(space, at.x, at.y, at.z, yaw, pitch);
        if (player instanceof FakePlayer) player.absMoveTo(at.x, at.y, at.z, yaw, pitch);
        CosmosCommand.still(player, true);
        player.displayClientMessage(Component.translatable("hud.beyondthecosmos.gargantua.out"), false);
        BeyondTheCosmos.LOGGER.info("Gargantua: {} (creative) put out by the far mouth", player.getName().getString());
    }
    public static Vec3 outPlace(double time) {
        Vec3 mouth = CelestialBodies.FAR_WORMHOLE.center(time), toHole = Gargantua.ORIGIN.subtract(mouth).normalize();
        return mouth.add(toHole.scale(CosmosCommand.mouthEdge(toHole) + OUT_PAST_MOUTH));
    }

    @SubscribeEvent public static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        RIDES.remove(event.getEntity().getUUID());
        ENDED.remove(event.getEntity().getUUID());
    }
    @SubscribeEvent public static void respawned(PlayerEvent.PlayerRespawnEvent event) { RIDES.remove(event.getEntity().getUUID()); }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToClient(Ride.TYPE, Ride.CODEC, (ride, context) -> context.enqueueWork(() ->
                    GargantuaFallView.rideBegun(ride.id(), ride.ticks(), ride.creative(), ride.crossed())));
            registrar.playToServer(RideOver.TYPE, RideOver.CODEC, (over, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) over(player, over.id());
            }));
            registrar.playToClient(Froze.TYPE, Froze.CODEC, (froze, context) -> context.enqueueWork(() ->
                    GargantuaFallView.froze(froze.player(), froze.name(), froze.place(), froze.yaw())));
        }
        private Network() {}
    }

    private GargantuaFall() {}
}
