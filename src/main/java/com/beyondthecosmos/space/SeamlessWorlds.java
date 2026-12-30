package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.SpaceShiftClient;
import com.beyondthecosmos.mixin.HeldWorldServerPlayerAccess;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundChangeDifficultyPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

/** Crossings with no change of world at all. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class SeamlessWorlds {
    public record Hold(CommonPlayerSpawnInfo world) implements CustomPacketPayload {
        public static final Type<Hold> TYPE = new Type<>(CelestialBodies.id("hold_world"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hold> CODEC = StreamCodec.of((buf, hold) -> hold.world.write(buf),
                buf -> new Hold(new CommonPlayerSpawnInfo(buf)));
        @Override public Type<Hold> type() { return TYPE; }
    }
    public record Held(ResourceKey<Level> dimension, int status) implements CustomPacketPayload {
        public static final int HELD = 0, NOT_NOW = 1, UNABLE = 2;
        public static final Type<Held> TYPE = new Type<>(CelestialBodies.id("world_held"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Held> CODEC = StreamCodec.composite(
                ResourceKey.streamCodec(Registries.DIMENSION), Held::dimension, ByteBufCodecs.VAR_INT, Held::status, Held::new);
        @Override public Type<Held> type() { return TYPE; }
    }
    public record Release(ResourceKey<Level> dimension) implements CustomPacketPayload {
        public static final Type<Release> TYPE = new Type<>(CelestialBodies.id("release_world"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Release> CODEC = StreamCodec.composite(
                ResourceKey.streamCodec(Registries.DIMENSION), Release::dimension, Release::new);
        @Override public Type<Release> type() { return TYPE; }
    }
    public record Switch(CommonPlayerSpawnInfo world, Vec3 position, float yaw, float pitch, float rain, float thunder,
                         long gameTime, long dayTime, boolean own) implements CustomPacketPayload {
        public static final Type<Switch> TYPE = new Type<>(CelestialBodies.id("switch_world"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Switch> CODEC = StreamCodec.of((buf, to) -> {
            to.world.write(buf);
            buf.writeDouble(to.position.x); buf.writeDouble(to.position.y); buf.writeDouble(to.position.z);
            buf.writeFloat(to.yaw); buf.writeFloat(to.pitch); buf.writeFloat(to.rain); buf.writeFloat(to.thunder);
            buf.writeLong(to.gameTime); buf.writeLong(to.dayTime); buf.writeBoolean(to.own);
        }, buf -> new Switch(new CommonPlayerSpawnInfo(buf), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readLong(), buf.readLong(), buf.readBoolean()));
        @Override public Type<Switch> type() { return TYPE; }
    }
    public record Lost(ResourceKey<Level> dimension) implements CustomPacketPayload {
        public static final Type<Lost> TYPE = new Type<>(CelestialBodies.id("world_lost"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Lost> CODEC = StreamCodec.composite(
                ResourceKey.streamCodec(Registries.DIMENSION), Lost::dimension, Lost::new);
        @Override public Type<Lost> type() { return TYPE; }
    }

    private static final Map<UUID, Set<ResourceKey<Level>>> ASKED = new HashMap<>(), HELD = new HashMap<>();
    private static Set<ResourceKey<Level>> asked(Player player) { return ASKED.computeIfAbsent(player.getUUID(), id -> new HashSet<>()); }
    private static Set<ResourceKey<Level>> held(Player player) { return HELD.computeIfAbsent(player.getUUID(), id -> new HashSet<>()); }
    private static final Set<UUID> UNABLE = new HashSet<>();
    private static final double KEEP_BEYOND = 100;
    private static boolean crossing;
    public static int crossings;

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 5) return;
        Set<ResourceKey<Level>> asked = asked(player), wanted = wanted(player, asked);
        if (wanted.equals(asked)) return;
        for (var dimension : Set.copyOf(asked)) if (!wanted.contains(dimension)) release(player, dimension);
        for (var dimension : wanted) if (!asked.contains(dimension)) hold(player, dimension);
    }

    private static Set<ResourceKey<Level>> wanted(ServerPlayer player, Set<ResourceKey<Level>> asked) {
        if (!CosmosConfig.SEAMLESS_WORLDS.get() || !player.isAlive() || UNABLE.contains(player.getUUID()) || !player.connection.hasChannel(Hold.TYPE)) return Set.of();
        var here = player.level().dimension();
        if (PlanetShape.round() && CosmosConfig.HOLD_EVERY_WORLD.get() && (here.equals(CelestialBodies.SPACE) || CelestialBodies.forSurface(here).isPresent())) {
            Set<ResourceKey<Level>> every = new LinkedHashSet<>();
            List<CelestialBody> worlds = new ArrayList<>(CelestialBodies.ALL);
            CelestialBody hereMoon = CelestialBodies.forSurface(here).filter(CelestialBodies::moonWorld).orElse(null);
            Vec3 place = null;
            long time = player.level().getGameTime();
            if (here.equals(CelestialBodies.SPACE)) {
                Vec3 truly = SpaceFrame.toTrue(player.position(), time);
                place = truly;
                worlds.sort(Comparator.comparingDouble(body -> body.distanceToSurface(truly, time)));
            } else every.add(CelestialBodies.SPACE);
            for (CelestialBody giant : List.of(CelestialBodies.SATURN, CelestialBodies.JUPITER)) {
                boolean byGiant = hereMoon != null && CelestialBodies.parent(hereMoon) == giant;
                if (place != null) {
                    double reach = Gravity.far(giant, time);
                    byGiant = giant.center(time).distanceToSqr(place) < reach * reach;
                }
                if (!byGiant) worlds.removeIf(body -> CelestialBodies.moonWorld(body) && CelestialBodies.parent(body) == giant);
            }
            boolean byGargantua = place != null ? Gargantua.holds(place) : CelestialBodies.forSurface(here).filter(CelestialBodies::gargantuaPlanet).isPresent();
            worlds.removeIf(body -> CelestialBodies.gargantuaPlanet(body) != byGargantua);
            for (var body : worlds) if (!body.surfaceDimension().equals(here)) every.add(body.surfaceDimension());
            return every;
        }
        var nearest = wantedNearest(player, asked.size() == 1 ? asked.iterator().next() : null);
        return nearest == null ? Set.of() : Set.of(nearest);
    }

    @Nullable private static ResourceKey<Level> wantedNearest(ServerPlayer player, @Nullable ResourceKey<Level> asked) {
        double within = CosmosConfig.HOLD_WORLDS_WITHIN.get();
        var here = player.level().dimension();
        var surface = CelestialBodies.forSurface(here);
        if (surface.isPresent()) {
            double reach = CelestialBodies.SPACE.equals(asked) ? within + KEEP_BEYOND : within;
            return player.getY() > surface.get().exitAltitude() - reach ? CelestialBodies.SPACE : null;
        }
        if (!here.equals(CelestialBodies.SPACE)) return null;
        long time = player.level().getGameTime();
        Vec3 place = SpaceFrame.toTrue(player.position(), time);
        CelestialBody nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (var body : CelestialBodies.ALL) {
            double distance = body.distanceToSurface(place, time) - body.entryClearance();
            double reach = body.surfaceDimension().equals(asked) ? within + KEEP_BEYOND : within;
            if (distance < reach && distance < nearestDistance) { nearest = body; nearestDistance = distance; }
        }
        return nearest == null ? null : nearest.surfaceDimension();
    }

    private static void hold(ServerPlayer player, ResourceKey<Level> dimension) {
        ServerLevel level = player.server.getLevel(dimension);
        if (level == null) return;
        asked(player).add(dimension);
        PacketDistributor.sendToPlayer(player, new Hold(player.createCommonSpawnInfo(level)));
    }

    private static void release(ServerPlayer player, ResourceKey<Level> dimension) {
        held(player).remove(dimension);
        if (asked(player).remove(dimension)) PacketDistributor.sendToPlayer(player, new Release(dimension));
    }

    static void held(ServerPlayer player, Held answer) {
        UUID id = player.getUUID();
        if (!asked(player).contains(answer.dimension())) return;
        switch (answer.status()) {
            case Held.HELD -> { if (!answer.dimension().equals(player.level().dimension())) held(player).add(answer.dimension()); }
            case Held.UNABLE -> { UNABLE.add(id); forget(player); }
            default -> asked(player).remove(answer.dimension());
        }
    }

    public static boolean holds(ServerPlayer player, ServerLevel target) {
        return held(player).contains(target.dimension()) && !player.isRemoved();
    }

    public static boolean cross(ServerPlayer player, ServerLevel target, Vec3 position, float yaw, float pitch) {
        return cross(player, target, position, yaw, pitch, false);
    }
    public static boolean cross(ServerPlayer player, ServerLevel target, Vec3 position, float yaw, float pitch, boolean own) {
        if (!CommonHooks.onTravelToDimension(player, target.dimension())) return false;
        ServerLevel from = player.serverLevel();
        ((HeldWorldServerPlayerAccess) player).cosmos$setChangingDimension(true);
        Crafts.leaving(player, from, true);
        from.removePlayerImmediately(player, Entity.RemovalReason.CHANGED_DIMENSION);
        player.revive();
        long day = target.getDayTime();
        PacketDistributor.sendToPlayer(player, new Switch(player.createCommonSpawnInfo(target), position, yaw, pitch,
                target.getRainLevel(1), target.getThunderLevel(1), target.getGameTime(),
                target.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) ? day : -day, own));
        player.setServerLevel(target);
        player.moveTo(position.x, position.y, position.z, yaw, pitch);
        player.connection.teleport(position.x, position.y, position.z, yaw, pitch, RelativeMovement.ALL);
        player.connection.resetPosition();
        target.addDuringTeleport(player);
        CriteriaTriggers.CHANGED_DIMENSION.trigger(player, from.dimension(), target.dimension());
        var data = target.getLevelData();
        player.connection.send(new ClientboundChangeDifficultyPacket(data.getDifficulty(), data.isDifficultyLocked()));
        player.connection.send(new ClientboundPlayerAbilitiesPacket(player.getAbilities()));
        var players = player.server.getPlayerList();
        players.sendLevelInfo(player, target);
        players.sendAllPlayerInfo(player);
        players.sendActivePlayerEffects(player);
        asked(player).remove(target.dimension());
        held(player).remove(target.dimension());
        asked(player).add(from.dimension());
        held(player).add(from.dimension());
        crossings++;
        crossing = true;
        try {
            EventHooks.firePlayerChangedDimensionEvent(player, from.dimension(), target.dimension());
        } finally {
            crossing = false;
        }
        return true;
    }

    static void lost(ServerPlayer player, Lost lost) {
        if (!player.level().dimension().equals(lost.dimension())) return;
        BeyondTheCosmos.LOGGER.warn("{}'s game could not take up {}; sending it the old way", player.getName().getString(), lost.dimension().location());
        forget(player);
        UNABLE.add(player.getUUID());
        ServerLevel level = player.serverLevel();
        Vec3 at = player.position();
        ((HeldWorldServerPlayerAccess) player).cosmos$setChangingDimension(true);
        Crafts.leaving(player, level, false);
        player.connection.send(new ClientboundRespawnPacket(player.createCommonSpawnInfo(level), ClientboundRespawnPacket.KEEP_ALL_DATA));
        level.removePlayerImmediately(player, Entity.RemovalReason.CHANGED_DIMENSION);
        player.revive();
        player.connection.teleport(at.x, at.y, at.z, player.getYRot(), player.getXRot());
        player.connection.resetPosition();
        level.addDuringTeleport(player);
        player.connection.send(new ClientboundPlayerAbilitiesPacket(player.getAbilities()));
        var players = player.server.getPlayerList();
        players.sendLevelInfo(player, level);
        players.sendAllPlayerInfo(player);
        players.sendActivePlayerEffects(player);
    }

    @SubscribeEvent public static void changedWorld(PlayerEvent.PlayerChangedDimensionEvent event) { if (!crossing) forget(event.getEntity()); }
    @SubscribeEvent public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        forget(event.getEntity());
        DeckSpot.forget(event.getEntity().getUUID());
    }
    @SubscribeEvent public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.getEntity());
        UNABLE.remove(event.getEntity().getUUID());
        OwnPlace.forget(event.getEntity().getUUID());
    }
    @SubscribeEvent public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) { DeckSpot.forget(event.getEntity().getUUID()); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { ASKED.clear(); HELD.clear(); UNABLE.clear(); OwnPlace.forgetAll(); DeckSpot.forgetAll(); }
    private static void forget(Player player) {
        ASKED.remove(player.getUUID());
        HELD.remove(player.getUUID());
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("9");
            registrar.playToClient(SpaceShift.Moved.TYPE, SpaceShift.Moved.CODEC, (moved, context) -> context.enqueueWork(() ->
                    SpaceShiftClient.received(moved)));
            registrar.playToClient(CraftClock.Behind.TYPE, CraftClock.Behind.CODEC, (news, context) -> context.enqueueWork(() -> CraftClock.received(news)));
            registrar.playToServer(OwnPlace.TYPE, OwnPlace.CODEC, (place, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) OwnPlace.told(player, place);
            }));
            registrar.playToServer(DeckSpot.TYPE, DeckSpot.CODEC, (spot, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) DeckSpot.heard(player, spot);
            }));
            registrar.playBidirectional(HoldTaken.TYPE, HoldTaken.CODEC, (asked, context) -> context.enqueueWork(() -> {
                if (context.flow().isClientbound()) context.reply(asked);
                else if (context.player() instanceof ServerPlayer player) Crafts.holdTaken(player, asked.asking());
            }));
            registrar.playToServer(MapCrafts.Watch.TYPE, MapCrafts.Watch.CODEC, (watch, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) MapCrafts.watch(player, watch.open());
            }));
            registrar.playToClient(MapCrafts.Crafts.TYPE, MapCrafts.Crafts.CODEC, (news, context) -> context.enqueueWork(() -> MapCrafts.received(news)));
            registrar.playToClient(Hold.TYPE, Hold.CODEC, (hold, context) -> context.enqueueWork(() ->
                    HeldWorlds.hold(hold)));
            registrar.playToClient(Release.TYPE, Release.CODEC, (release, context) -> context.enqueueWork(() ->
                    HeldWorlds.release(release)));
            registrar.playToClient(Switch.TYPE, Switch.CODEC, (to, context) -> context.enqueueWork(() ->
                    HeldWorlds.switchTo(to)));
            registrar.playToServer(Held.TYPE, Held.CODEC, (answer, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) held(player, answer);
            }));
            registrar.playToServer(Lost.TYPE, Lost.CODEC, (lost, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) lost(player, lost);
            }));
        }
        private Network() {}
    }
    private SeamlessWorlds() {}
}
