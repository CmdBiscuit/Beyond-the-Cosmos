package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceChunkWork;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import javax.management.ObjectName;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.util.thread.ProcessorHandle;
import net.minecraft.util.thread.ProcessorMailbox;
import net.minecraft.util.thread.StrictQueue;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Development aid: in the top-speed runs. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class ChunkCensus {
    private static final boolean ON = System.getProperty("beyondthecosmos.smoke.only", "").matches("deep-fast|deep-slant|craftspeed-fast|census.*");
    private static long lastHistogram = -1;
    private static final Map<String, long[]> LAST_GC = new HashMap<>();

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!ON || event.getServer().getTickCount() % 20 != 0) return;
        ServerLevel space = event.getServer().getLevel(CelestialBodies.SPACE);
        if (space == null) return;
        try {
            report(space, event.getServer().getTickCount());
        } catch (Throwable e) {
            System.out.println("CENSUS failed: " + e);
        }
    }

    @SuppressWarnings("unchecked")
    private static void report(ServerLevel level, int tick) throws Exception {
        ChunkMap map = level.getChunkSource().chunkMap;
        var updating = (Map<Long, ChunkHolder>) field(ChunkMap.class, "updatingChunkMap").get(map);
        var pending = (Map<Long, ChunkHolder>) field(ChunkMap.class, "pendingUnloads").get(map);
        var toDrop = (Set<Long>) field(ChunkMap.class, "toDrop").get(map);
        var unloadQueue = (Queue<?>) field(ChunkMap.class, "unloadQueue").get(map);
        int loaded = 0, held = 0, maxRef = 0;
        int[] byLevel = new int[4];
        for (ChunkHolder holder : updating.values()) {
            if (holder.getLatestChunk() != null) loaded++;
            int refs = holder.getGenerationRefCount();
            if (refs > 0) held++;
            maxRef = Math.max(maxRef, refs);
            int at = holder.getTicketLevel();
            byLevel[at <= 33 ? 0 : at == 34 ? 1 : at <= 44 ? 2 : 3]++;
        }
        int pendingLoaded = 0;
        for (ChunkHolder holder : pending.values()) if (holder.getLatestChunk() != null) pendingLoaded++;
        var light = (ThreadedLevelLightEngine) field(ChunkMap.class, "lightEngine").get(map);
        int lightTasks = ((List<?>) field(ThreadedLevelLightEngine.class, "lightTasks").get(light)).size();
        var tickets = (Map<Long, ?>) field(DistanceManager.class, "tickets").get(map.getDistanceManager());
        int serverJobs = ((BlockableEventLoop<?>) field(ChunkMap.class, "mainThreadExecutor").get(map)).getPendingTasksCount()
                + (SpaceChunkWork.space == null ? 0 : SpaceChunkWork.space.waiting());
        long kept = -1, max = Runtime.getRuntime().maxMemory();
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans())
            if (pool.getName().contains("Old Gen") && pool.getCollectionUsage() != null) kept = pool.getCollectionUsage().getUsed();
        long used = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        var collections = new StringBuilder();
        for (var gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            long[] was = LAST_GC.getOrDefault(gc.getName(), new long[2]);
            long count = gc.getCollectionCount(), time = gc.getCollectionTime();
            if (count > was[0]) collections.append(", ").append(gc.getName()).append(' ').append(count - was[0]).append('/').append(time - was[1]).append(" ms");
            LAST_GC.put(gc.getName(), new long[] {count, time});
        }
        String line = String.format(Locale.ROOT, "CENSUS tick %d: holders %d (full %d, ring 34: %d, 35-44: %d, above: %d), with a chunk %d, held by tasks %d (most %d), "
                        + "to drop %d, unloading %d (with a chunk %d), unload queue %d, light tasks %d, server-thread jobs %d, ticket places %d; memory in use %d MB, old gen kept %d MB of %d%s",
                tick, updating.size(), byLevel[0], byLevel[1], byLevel[2], byLevel[3], loaded, held, maxRef, toDrop.size(), pending.size(), pendingLoaded,
                unloadQueue.size(), lightTasks, serverJobs, tickets.size(), used >> 20, kept >> 20, max >> 20, collections);
        Object sorter = field(ChunkMap.class, "queueSorter").get(map);
        var queues = (Map<ProcessorHandle<?>, ?>) field(sorter.getClass(), "queues").get(sorter);
        var mailbox = (ProcessorMailbox<StrictQueue.IntRunnable>) field(sorter.getClass(), "mailbox").get(sorter);
        mailbox.tell(new StrictQueue.IntRunnable(0, () -> {
            var out = new StringBuilder(line).append("; queued");
            try {
                for (var entry : queues.entrySet()) {
                    Object queue = entry.getValue();
                    var buckets = (List<Map<Long, List<?>>>) field(queue.getClass(), "taskQueue").get(queue);
                    int all = 0, low = 0, places = 0;
                    for (int i = 0; i < buckets.size(); i++)
                        for (List<?> tasks : buckets.get(i).values()) {
                            places++;
                            all += tasks.size();
                            if (i >= 35) low += tasks.size();
                        }
                    out.append(' ').append(entry.getKey().name()).append(' ').append(all).append(" (").append(low).append(" low, ").append(places).append(" places)");
                }
            } catch (Throwable e) {
                out.append(" failed: ").append(e);
            }
            System.out.println(out);
        }));
        if (kept > 0.6 * max && (lastHistogram < 0 || tick - lastHistogram >= 400)) {
            lastHistogram = tick;
            histogram();
        }
    }

    private static void histogram() {
        try {
            var server = ManagementFactory.getPlatformMBeanServer();
            String text = (String) server.invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram",
                    new Object[] {new String[0]}, new String[] {String[].class.getName()});
            var lines = text.split("\n");
            var out = new StringBuilder("CENSUS histogram:\n");
            for (int i = 0; i < Math.min(lines.length, 28); i++) out.append("    ").append(lines[i]).append('\n');
            System.out.println(out);
        } catch (Throwable e) {
            System.out.println("CENSUS histogram failed: " + e);
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> at = type; at != null; at = at.getSuperclass()) {
            try {
                Field field = at.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }

    private ChunkCensus() {}
}
