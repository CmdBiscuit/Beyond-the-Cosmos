package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The map's news of the crafts in space. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class MapCrafts {
    public record Watch(boolean open) implements CustomPacketPayload {
        public static final Type<Watch> TYPE = new Type<>(CelestialBodies.id("map_watch"));
        public static final StreamCodec<ByteBuf, Watch> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Watch::open, Watch::new);
        @Override public Type<Watch> type() { return TYPE; }
    }
    public record Craft(UUID id, String name, Vec3 at, Vec3 velocity, boolean aboard, boolean yours) {}
    public record Crafts(double clock, List<Craft> crafts) implements CustomPacketPayload {
        public double time() { return SpaceTime.game(clock); }
        public static final Type<Crafts> TYPE = new Type<>(CelestialBodies.id("map_crafts"));
        public static final StreamCodec<FriendlyByteBuf, Crafts> CODEC = StreamCodec.of((buf, news) -> {
            buf.writeDouble(news.clock);
            buf.writeVarInt(news.crafts.size());
            for (var craft : news.crafts) {
                UUIDUtil.STREAM_CODEC.encode(buf, craft.id);
                buf.writeUtf(craft.name, 64);
                buf.writeVec3(craft.at);
                buf.writeVec3(craft.velocity);
                buf.writeBoolean(craft.aboard);
                buf.writeBoolean(craft.yours);
            }
        }, buf -> {
            double clock = buf.readDouble();
            int count = buf.readVarInt();
            List<Craft> crafts = new ArrayList<>(count);
            for (int i = 0; i < count; i++) crafts.add(new Craft(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(64), buf.readVec3(), buf.readVec3(), buf.readBoolean(), buf.readBoolean()));
            return new Crafts(clock, crafts);
        });
        @Override public Type<Crafts> type() { return TYPE; }
    }

    public static BiFunction<MinecraftServer, ServerPlayer, List<Craft>> lister = (server, player) -> List.of();
    public static Function<ServerPlayer, UUID> riding = player -> null;
    private static final Set<UUID> WATCHING = new HashSet<>();

    public static void watch(ServerPlayer player, boolean open) {
        if (open) {
            WATCHING.add(player.getUUID());
            send(player);
        } else WATCHING.remove(player.getUUID());
    }
    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 10 != 0) return;
        var space = server.getLevel(CelestialBodies.SPACE);
        if (space != null) for (ServerPlayer player : space.players()) {
            UUID craft = riding.apply(player);
            if (craft != null) CraftRides.rode(player, craft);
        }
        if (WATCHING.isEmpty()) return;
        for (UUID id : List.copyOf(WATCHING)) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) WATCHING.remove(id);
            else send(player);
        }
    }
    private static void send(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        if (space == null) return;
        PacketDistributor.sendToPlayer(player, new Crafts(SpaceTime.at(space.getGameTime()), lister.apply(player.server, player)));
    }
    @SubscribeEvent static void left(PlayerEvent.PlayerLoggedOutEvent event) { WATCHING.remove(event.getEntity().getUUID()); }

    private static volatile Crafts latest = new Crafts(0, List.of());
    public static void received(Crafts news) { latest = news; }
    public static Crafts latest() { return latest; }

    private MapCrafts() {}
}
