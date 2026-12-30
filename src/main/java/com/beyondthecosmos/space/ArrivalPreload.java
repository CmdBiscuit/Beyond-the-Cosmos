package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The world across a crossing is loaded before the traveller gets there. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class ArrivalPreload {
    public static final int MAX_RADIUS = 12;
    private static final int SENDS_LOCAL = 24, SENDS_REMOTE = 4;
    private static final int LAPSE = 100;
    private static final TicketType<ChunkPos> AHEAD = TicketType.create("beyondthecosmos_ahead", Comparator.comparingLong(ChunkPos::toLong), LAPSE);
    private static final int RETARGET = 3;

    private record Target(ResourceKey<Level> dimension, ChunkPos center, int radius, long[] order, long lastAhead) {}
    private static final Map<UUID, Target> TARGETS = new HashMap<>();
    private static final Map<UUID, LongOpenHashSet> SENT = new HashMap<>();
    public static int sentChunks;

    public static void ahead(ServerPlayer player, ServerLevel level, Vec3 arrival) { ahead(player, level, arrival, MAX_RADIUS); }
    public static void ahead(ServerPlayer player, ServerLevel level, Vec3 arrival, int reach) {
        if (!CosmosConfig.LOAD_AHEAD.get()) return;
        int radius = Math.min(Math.min(MAX_RADIUS, reach), viewDistance(player, level));
        ChunkPos center = new ChunkPos(BlockPos.containing(SpaceTravel.insideBorder(level, arrival)));
        long now = level.getServer().getTickCount();
        Target target = TARGETS.get(player.getUUID());
        boolean sameWorld = target != null && target.dimension.equals(level.dimension());
        if (!sameWorld) SENT.remove(player.getUUID());
        if (!sameWorld || target.radius != radius || target.center.getChessboardDistance(center) > RETARGET)
            target = new Target(level.dimension(), center, radius, nearestFirst(center, radius), now);
        else target = new Target(target.dimension, target.center, target.radius, target.order, now);
        TARGETS.put(player.getUUID(), target);
        var source = level.getChunkSource();
        for (long chunk : target.order) {
            var pos = new ChunkPos(chunk);
            source.addRegionTicket(AHEAD, pos, 1, pos);
        }
    }

    private static int viewDistance(ServerPlayer player, ServerLevel level) {
        int server = player.server.getPlayerList().getViewDistance();
        if (level.dimension().equals(CelestialBodies.SPACE)) return Math.clamp(SpaceEnvironment.SPACE_VIEW_DISTANCE, 2, server);
        var data = SpaceTravel.data(player);
        return Math.clamp(data.contains("originalViewDistance") ? data.getInt("originalViewDistance") : player.requestedViewDistance(), 2, server);
    }

    private static long[] nearestFirst(ChunkPos center, int radius) {
        int side = 2 * radius + 1;
        Long[] chunks = new Long[side * side];
        int i = 0;
        for (int dz = -radius; dz <= radius; dz++) for (int dx = -radius; dx <= radius; dx++)
            chunks[i++] = ChunkPos.asLong(center.x + dx, center.z + dz);
        Arrays.sort(chunks, Comparator.comparingInt(chunk -> {
            int dx = ChunkPos.getX(chunk) - center.x, dz = ChunkPos.getZ(chunk) - center.z;
            return dx * dx + dz * dz;
        }));
        return Arrays.stream(chunks).mapToLong(Long::longValue).toArray();
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Target target = TARGETS.get(player.getUUID());
        if (target == null) return;
        ServerLevel level = player.server.getLevel(target.dimension);
        if (level == null || player.level() == level || player.server.getTickCount() - target.lastAhead > LAPSE) {
            forget(player);
            return;
        }
        var sent = SENT.computeIfAbsent(player.getUUID(), id -> new LongOpenHashSet());
        int budget = player.connection.getConnection().isMemoryConnection() ? SENDS_LOCAL : SENDS_REMOTE;
        var chunkMap = level.getChunkSource().chunkMap;
        for (long chunk : target.order) {
            if (budget == 0) break;
            if (sent.contains(chunk)) continue;
            LevelChunk ready = chunkMap.getChunkToSend(chunk);
            if (ready == null) continue;
            PacketDistributor.sendToPlayer(player, new AheadChunk(level.dimension(), target.center,
                    new ClientboundLevelChunkWithLightPacket(ready, level.getLightEngine(), null, null)));
            sent.add(chunk);
            sentChunks++;
            budget--;
        }
    }

    public static int[] progress(ServerPlayer player) {
        Target target = TARGETS.get(player.getUUID());
        var sent = SENT.get(player.getUUID());
        return new int[] {sent == null ? 0 : sent.size(), target == null ? 0 : target.order.length};
    }

    private static void forget(ServerPlayer player) {
        TARGETS.remove(player.getUUID());
        SENT.remove(player.getUUID());
    }
    @SubscribeEvent public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) forget(player);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { TARGETS.clear(); SENT.clear(); }
    private ArrivalPreload() {}
}
