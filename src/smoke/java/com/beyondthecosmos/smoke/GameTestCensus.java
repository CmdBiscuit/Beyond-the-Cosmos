package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Development aid: with -Dbeyondthecosmos.gametest.census=true. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class GameTestCensus {
    private static final boolean ON = Boolean.getBoolean("beyondthecosmos.gametest.census");
    private static long last;

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!ON) return;
        long now = System.nanoTime();
        if (now - last < 1_000_000_000L) return;
        last = now;
        long used = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        var out = new StringBuilder(String.format(Locale.ROOT, "CENSUS tick %d, memory in use %d MB:", event.getServer().getTickCount(), used >> 20));
        for (ServerLevel level : event.getServer().getAllLevels()) {
            try {
                report(level, out);
            } catch (Throwable e) {
                out.append("\n    ").append(level.dimension().location().getPath()).append(" failed: ").append(e);
            }
        }
        try {
            var infos = (Iterable<?>) field(GameTestTicker.class, "testInfos").get(GameTestTicker.SINGLETON);
            var names = new TreeSet<String>();
            for (Object each : infos) {
                var info = (GameTestInfo) each;
                if (!info.isDone()) names.add(info.getTestName().replaceFirst("^.*\\.", ""));
            }
            String running = String.join(", ", names);
            if (!running.equals(lastRunning)) out.append("\n    running (").append(names.size()).append("): ").append(running);
            lastRunning = running;
        } catch (Throwable e) {
            out.append("\n    running: unknown (").append(e).append(')');
        }
        System.out.println(out);
    }
    private static String lastRunning = "";

    @SuppressWarnings("unchecked")
    private static void report(ServerLevel level, StringBuilder out) throws Exception {
        ChunkMap map = level.getChunkSource().chunkMap;
        var holders = (Map<Long, ChunkHolder>) field(ChunkMap.class, "updatingChunkMap").get(map);
        if (holders.isEmpty()) return;
        int withChunk = 0;
        Map<Long, Integer> holderSquares = new HashMap<>();
        for (var entry : holders.entrySet()) {
            if (entry.getValue().getLatestChunk() != null) withChunk++;
            holderSquares.merge(square(entry.getKey()), 1, Integer::sum);
        }
        var tickets = (Map<Long, ? extends Iterable<?>>) field(DistanceManager.class, "tickets").get(map.getDistanceManager());
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, Map<Long, Integer>> squares = new HashMap<>();
        for (var entry : tickets.entrySet()) {
            long at = square(entry.getKey());
            for (Object each : entry.getValue()) {
                var ticket = (Ticket<?>) each;
                String kind = ticket.getType() + "@" + ticket.getTicketLevel();
                counts.merge(kind, 1, Integer::sum);
                squares.computeIfAbsent(kind, k -> new HashMap<>()).merge(at, 1, Integer::sum);
            }
        }
        out.append("\n    ").append(level.dimension().location().getPath()).append(": holders ").append(holders.size()).append(" (with a chunk ").append(withChunk)
                .append(") most in ").append(top(holderSquares, 5)).append("; forced ").append(level.getForcedChunks().size()).append("; players ").append(level.players().size());
        for (var player : level.players())
            out.append(String.format(Locale.ROOT, " (%s at %.0f, %.0f, %.0f)", player.getGameProfile().getName(), player.getX(), player.getY(), player.getZ()));
        for (var kind : counts.entrySet()) out.append("\n        ").append(kind.getKey()).append(": ").append(kind.getValue()).append(" in ").append(top(squares.get(kind.getKey()), 4));
    }

    private static long square(long chunk) {
        return ChunkPos.asLong(ChunkPos.getX(chunk) >> 5, ChunkPos.getZ(chunk) >> 5);
    }

    private static String top(Map<Long, Integer> squares, int most) {
        var sorted = squares.entrySet().stream().sorted(Map.Entry.<Long, Integer>comparingByValue().reversed()).limit(most).toList();
        var out = new StringBuilder("[");
        for (int i = 0; i < sorted.size(); i++) {
            long at = sorted.get(i).getKey();
            out.append(i == 0 ? "" : ", ").append(sorted.get(i).getValue()).append(" at ").append((long) ChunkPos.getX(at) * 512).append(',').append((long) ChunkPos.getZ(at) * 512);
        }
        return out.append(']').toString();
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

    private GameTestCensus() {}
}
