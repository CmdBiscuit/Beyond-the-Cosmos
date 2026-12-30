package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.AheadChunk;
import com.beyondthecosmos.space.ArrivalPreload;
import com.beyondthecosmos.space.TravelPose;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

/** The world across a crossing. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class AheadChunks {
    private static final int CAPACITY = 1400;
    private static final long KEEP = 120_000_000_000L;
    private static final int AT_ONCE = 6, PER_TICK = 32;
    private record Kept(ClientboundLevelChunkWithLightPacket chunk, long received) {}
    private static final Map<ResourceKey<Level>, Long2ObjectLinkedOpenHashMap<Kept>> KEPT = new HashMap<>();
    private static final ArrayDeque<ClientboundLevelChunkWithLightPacket> LATER = new ArrayDeque<>();
    @Nullable private static ClientLevel laterFor;
    @Nullable private static TravelPose expected;
    private static long expectedAt, arrivedAt;
    public static int placed, received;
    public static long placingNanos;

    public static void receive(AheadChunk data) {
        received++;
        if (HeldWorlds.feed(data)) return;
        long now = System.nanoTime();
        var chunks = KEPT.computeIfAbsent(data.dimension(), dimension -> new Long2ObjectLinkedOpenHashMap<>());
        chunks.putAndMoveToLast(ChunkPos.asLong(data.chunk().getX(), data.chunk().getZ()), new Kept(data.chunk(), now));
        trim(now);
    }

    static void handOver(ClientLevel level) {
        var chunks = KEPT.remove(level.dimension());
        if (chunks == null || chunks.isEmpty()) return;
        var first = chunks.get(chunks.firstLongKey()).chunk();
        ChunkPos center = new ChunkPos(first.getX(), first.getZ());
        for (var kept : chunks.values()) HeldWorlds.feed(new AheadChunk(level.dimension(), center, kept.chunk()));
    }
    private static void trim(long now) {
        int total = 0;
        for (var chunks : KEPT.values()) {
            while (!chunks.isEmpty() && now - chunks.get(chunks.firstLongKey()).received > KEEP) chunks.removeFirst();
            total += chunks.size();
        }
        while (total > CAPACITY) {
            Long2ObjectLinkedOpenHashMap<Kept> oldest = null;
            for (var chunks : KEPT.values())
                if (!chunks.isEmpty() && (oldest == null || chunks.get(chunks.firstLongKey()).received < oldest.get(oldest.firstLongKey()).received)) oldest = chunks;
            oldest.removeFirst();
            total--;
        }
    }

    public static void expect(TravelPose pose) {
        expected = pose;
        expectedAt = System.nanoTime();
    }

    @SubscribeEvent public static void crossed(ClientPlayerNetworkEvent.Clone event) {
        var level = event.getNewPlayer().clientLevel;
        if (event.getOldPlayer().level().dimension().equals(level.dimension())) return;
        placed = 0;
        LATER.clear();
        laterFor = null;
        var chunks = KEPT.remove(level.dimension());
        TravelPose pose = expected;
        expected = null;
        var connection = Minecraft.getInstance().getConnection();
        if (chunks == null || pose == null || connection == null || !pose.dimension().equals(level.dimension().location())
                || System.nanoTime() - expectedAt > 10_000_000_000L) return;
        long start = System.nanoTime();
        ChunkPos center = new ChunkPos(BlockPos.containing(pose.position()));
        level.getChunkSource().updateViewCenter(center.x, center.z);
        var farther = new ArrayList<ClientboundLevelChunkWithLightPacket>();
        for (var kept : chunks.values()) {
            var chunk = kept.chunk();
            int away = Math.max(Math.abs(chunk.getX() - center.x), Math.abs(chunk.getZ() - center.z));
            if (away > ArrivalPreload.MAX_RADIUS + 3) continue;
            if (away > AT_ONCE) { farther.add(chunk); continue; }
            connection.handleLevelChunkWithLight(chunk);
            placed++;
        }
        farther.sort(Comparator.comparingInt(chunk -> Math.max(Math.abs(chunk.getX() - center.x), Math.abs(chunk.getZ() - center.z))));
        LATER.addAll(farther);
        laterFor = level;
        arrivedAt = System.nanoTime();
        placingNanos = arrivedAt - start;
        BeyondTheCosmos.LOGGER.debug("Arrival in {}: {} chunks were already here, {} more to come", level.dimension().location(), placed, farther.size());
    }

    public static void slotMove(ClientLevel level, Vec3 at) {
        var chunks = KEPT.remove(level.dimension());
        var connection = Minecraft.getInstance().getConnection();
        if (chunks == null || connection == null) return;
        ChunkPos center = new ChunkPos(BlockPos.containing(at));
        level.getChunkSource().updateViewCenter(center.x, center.z);
        for (var kept : chunks.values()) {
            var chunk = kept.chunk();
            if (Math.max(Math.abs(chunk.getX() - center.x), Math.abs(chunk.getZ() - center.z)) > 2) continue;
            connection.handleLevelChunkWithLight(chunk);
            slotPlaced++;
        }
    }
    public static int slotPlaced;

    @SubscribeEvent public static void later(ClientTickEvent.Post event) {
        if (LATER.isEmpty()) return;
        var game = Minecraft.getInstance();
        var connection = game.getConnection();
        if (game.level == null || game.level != laterFor || connection == null) {
            LATER.clear();
            laterFor = null;
            return;
        }
        for (int i = 0; i < PER_TICK && !LATER.isEmpty(); i++) {
            var chunk = LATER.poll();
            if (game.level.getChunkSource().hasChunk(chunk.getX(), chunk.getZ())) continue;
            connection.handleLevelChunkWithLight(chunk);
            placed++;
        }
    }

    public static boolean justArrived() {
        return placed > 0 && System.nanoTime() - arrivedAt < 3_000_000_000L || HeldWorlds.justSwapped();
    }

    @SubscribeEvent public static void disconnected(ClientPlayerNetworkEvent.LoggingOut event) {
        KEPT.clear();
        LATER.clear();
        laterFor = null;
        expected = null;
    }
    private AheadChunks() {}
}
