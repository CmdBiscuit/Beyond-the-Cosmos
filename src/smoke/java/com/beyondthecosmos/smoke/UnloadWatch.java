package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.ChunkSavePace;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Development aid: in the Saturn V flights or with -Dbeyondthecosmos.unloadwatch=true. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class UnloadWatch {
    private static final boolean ON = Boolean.getBoolean("beyondthecosmos.unloadwatch")
            || System.getProperty("beyondthecosmos.smoke.only", "").matches("saturnv(fly|orbit)|unloadwatch.*");
    private record Before(LongOpenHashSet pending, int toDrop, int heldByGeneration, int queue, int holders) {}
    private static final Map<ResourceKey<Level>, Before> BEFORE = new HashMap<>();
    private static final Map<ResourceKey<Level>, int[]> SECOND = new HashMap<>();
    private static long tickStart, longestThisSecond;
    private static Field toDrop, unloadQueue, pendingUnloads, updatingChunkMap;
    private static boolean failed;

    @SubscribeEvent public static void pre(ServerTickEvent.Pre event) {
        if (!ON || failed) return;
        tickStart = System.nanoTime();
        BEFORE.clear();
        try {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                if (!watched(level)) continue;
                ChunkMap map = level.getChunkSource().chunkMap;
                BEFORE.put(level.dimension(), new Before(new LongOpenHashSet(pending(map).keySet()), toDrop(map).size(), heldByGeneration(map), queue(map).size(), holders(map).size()));
            }
        } catch (Throwable e) {
            failed = true;
            System.out.println("UNLOADWATCH failed: " + e);
        }
    }

    @SubscribeEvent public static void post(ServerTickEvent.Post event) {
        if (!ON || failed) return;
        long took = (System.nanoTime() - tickStart) / 1_000_000;
        longestThisSecond = Math.max(longestThisSecond, took);
        int tick = event.getServer().getTickCount();
        try {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                Before before = BEFORE.get(level.dimension());
                if (before == null) continue;
                ChunkMap map = level.getChunkSource().chunkMap;
                var pending = pending(map);
                int unloaded = 0, minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
                for (long chunk : before.pending) {
                    if (pending.containsKey(chunk)) continue;
                    unloaded++;
                    int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
                    minX = Math.min(minX, x); maxX = Math.max(maxX, x); minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
                }
                int[] second = SECOND.computeIfAbsent(level.dimension(), key -> new int[2]);
                second[0] += unloaded;
                second[1] = Math.max(second[1], unloaded);
                if (took > 250 || unloaded > 100) {
                    String where = unloaded == 0 ? "" : String.format(Locale.ROOT, " (chunks x %d..%d, z %d..%d)", minX, maxX, minZ, maxZ);
                    System.out.println(String.format(Locale.ROOT,
                            "UNLOADWATCH tick %d, %s: the tick took %d ms; %d chunks unloaded%s, the player at %s; to drop %d -> %d (held by unfinished generation %d -> %d), unload queue %d -> %d, waiting to unload %d -> %d, holders %d -> %d; %s",
                            tick, level.dimension().location(), took, unloaded, where, player(level), before.toDrop, toDrop(map).size(),
                            before.heldByGeneration, heldByGeneration(map), before.queue, queue(map).size(), before.pending.size(), pending.size(),
                            before.holders, holders(map).size(), ChunkSavePace.report()));
                }
                if (tick % 20 == 0) {
                    System.out.println(String.format(Locale.ROOT,
                            "UNLOADWATCH second at tick %d, %s: holders %d, to drop %d (held by unfinished generation %d), waiting to unload %d, unload queue %d; this second %d unloaded (most %d in a tick), the longest tick %d ms; the player at %s; %s",
                            tick, level.dimension().location(), holders(map).size(), toDrop(map).size(), heldByGeneration(map), pending.size(), queue(map).size(),
                            second[0], second[1], longestThisSecond, player(level), ChunkSavePace.report()));
                    second[0] = 0;
                    second[1] = 0;
                }
            }
        } catch (Throwable e) {
            failed = true;
            System.out.println("UNLOADWATCH failed: " + e);
        }
        if (tick % 20 == 0) longestThisSecond = 0;
    }

    private static boolean watched(ServerLevel level) {
        return !level.players().isEmpty() || level.dimension().equals(CelestialBodies.SPACE);
    }
    private static String player(ServerLevel level) {
        return level.players().isEmpty() ? "none" : "chunk " + level.players().getFirst().chunkPosition().x + ", " + level.players().getFirst().chunkPosition().z;
    }

    private static Long2ObjectMap<?> pending(ChunkMap map) throws Exception {
        if (pendingUnloads == null) pendingUnloads = field("pendingUnloads");
        return (Long2ObjectMap<?>) pendingUnloads.get(map);
    }
    private static Long2ObjectMap<?> holders(ChunkMap map) throws Exception {
        if (updatingChunkMap == null) updatingChunkMap = field("updatingChunkMap");
        return (Long2ObjectMap<?>) updatingChunkMap.get(map);
    }
    private static LongSet toDrop(ChunkMap map) throws Exception {
        if (toDrop == null) toDrop = field("toDrop");
        return (LongSet) toDrop.get(map);
    }
    private static int heldByGeneration(ChunkMap map) throws Exception {
        var holders = holders(map);
        int held = 0;
        for (long chunk : toDrop(map)) {
            if (holders.get(chunk) instanceof GenerationChunkHolder holder && holder.getGenerationRefCount() != 0) held++;
        }
        return held;
    }
    private static Queue<?> queue(ChunkMap map) throws Exception {
        if (unloadQueue == null) unloadQueue = field("unloadQueue");
        return (Queue<?>) unloadQueue.get(map);
    }
    private static Field field(String name) throws NoSuchFieldException {
        Field field = ChunkMap.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private UnloadWatch() {}
}
