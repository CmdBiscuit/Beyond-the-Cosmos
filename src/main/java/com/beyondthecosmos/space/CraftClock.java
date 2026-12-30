package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Which game tick Sable's places for crafts stand for, in the player's game. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class CraftClock {
    public record Behind(ResourceKey<Level> world, long behind) implements CustomPacketPayload {
        public static final Type<Behind> TYPE = new Type<>(CelestialBodies.id("craft_clock"));
        public static final StreamCodec<FriendlyByteBuf, Behind> CODEC = StreamCodec.of((buf, news) -> {
            buf.writeResourceKey(news.world);
            buf.writeLong(news.behind);
        }, buf -> new Behind(buf.readResourceKey(Registries.DIMENSION), buf.readLong()));
        @Override public Type<Behind> type() { return TYPE; }
    }

    private static final Map<UUID, Map<ResourceKey<Level>, Long>> TOLD = new HashMap<>();

    public static void sending(ServerLevel world, int count) {
        long behind = world.getGameTime() - count;
        for (ServerPlayer player : world.getServer().getPlayerList().getPlayers()) {
            var told = TOLD.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
            Long before = told.put(world.dimension(), behind);
            if (before == null || before != behind) PacketDistributor.sendToPlayer(player, new Behind(world.dimension(), behind));
        }
    }
    @SubscribeEvent static void left(PlayerEvent.PlayerLoggedOutEvent event) { TOLD.remove(event.getEntity().getUUID()); }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) { TOLD.clear(); }

    private static final Map<ResourceKey<Level>, Long> KNOWN = new ConcurrentHashMap<>();
    public static void received(Behind news) { KNOWN.put(news.world(), news.behind()); }
    public static double gameTime(ResourceKey<Level> world, double count) {
        Long behind = KNOWN.get(world);
        return behind == null ? Double.NaN : count + behind;
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class Client {
        @SubscribeEvent static void out(ClientPlayerNetworkEvent.LoggingOut event) { KNOWN.clear(); }
        private Client() {}
    }

    private CraftClock() {}
}
