package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SurfaceTerrainBridge;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.PlanetShape;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

final class LagWatchSmoke {
    private static final int SETTLE = 40, WATCH = 400, CAP = 40_000, TICK_CAP = 4_000;
    private static final long WATCH_NANOS = WATCH * 50_000_000L;
    private static int step, ticks, clientTicks, ticksBeforeFrame;
    private static boolean listening;
    private static float startYaw, standPitch;
    private static long lastPre, preAt, postAt, lastDraw, tickStart, tickAccum, gcCountAtLastPre, watchStartNanos;
    private static long renderThreadId = -1, serverThreadId = -1;
    private static final List<String> SUMMARY = new ArrayList<>();
    private static final List<GarbageCollectorMXBean> GCS = ManagementFactory.getGarbageCollectorMXBeans();
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    private static final class Phase {
        final String name;
        final boolean turn, noDrawing, noSampling;
        boolean fly;
        Phase flying() { fly = true; return this; }
        final long[] intervals = new long[CAP], draws = new long[CAP], tickTimes = new long[CAP];
        final int[] tickCounts = new int[CAP];
        final boolean[] collected = new boolean[CAP];
        final long[] eachTick = new long[TICK_CAP];
        int n, ticksTimed;
        long gcCount0, gcTime0, gcCount1, gcTime1, cpu0, cpu1, serverCpu0, serverCpu1, wall0, wall1, nanos0, nanos1;
        int sampled0, sampled1, drawn0, drawn1, built0, built1, kept0, kept1;
        volatile boolean recording;
        Phase(String name, boolean turn, boolean noDrawing, boolean noSampling) {
            this.name = name; this.turn = turn; this.noDrawing = noDrawing; this.noSampling = noSampling;
        }
    }
    private static final double HOVER_Y = Double.parseDouble(System.getProperty("beyondthecosmos.smoke.lagY", "NaN"));
    private static final double FLY_REACH = 32;
    private static final Phase[] PHASES = !Double.isNaN(HOVER_Y) ? new Phase[] {
            new Phase("stand", false, false, false),
            new Phase("turn", true, false, false),
            new Phase("fly", false, false, false).flying(),
            new Phase("turn-standin-off", true, true, true),
            new Phase("fly-standin-off", false, true, true).flying(),
            new Phase("turn-again", true, false, false)} : new Phase[] {
            new Phase("stand", false, false, false),
            new Phase("turn", true, false, false),
            new Phase("turn-standin-not-drawn", true, true, false),
            new Phase("turn-standin-not-sampled", true, false, true),
            new Phase("turn-standin-off", true, true, true),
            new Phase("turn-again", true, false, false)};
    private static volatile Phase phase;
    private static double flyX, flyY, flyZ;
    static boolean walks() { return Double.isNaN(HOVER_Y); }

    private static long gcCount() {
        long count = 0;
        for (var gc : GCS) count += Math.max(0, gc.getCollectionCount());
        return count;
    }
    private static long gcTime() {
        long time = 0;
        for (var gc : GCS) time += Math.max(0, gc.getCollectionTime());
        return time;
    }
    private static long cpu(long threadId) {
        if (threadId < 0) return 0;
        try { return Math.max(0, THREADS.getThreadCpuTime(threadId)); } catch (Exception e) { return 0; }
    }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, RenderFrameEvent.Pre.class, LagWatchSmoke::beforeFrame);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderFrameEvent.Post.class, LagWatchSmoke::afterFrame);
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, ClientTickEvent.Pre.class, LagWatchSmoke::tickBegins);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, ClientTickEvent.Post.class, LagWatchSmoke::tickEnds);
            listening = true;
        }
        switch (step) {
            case 0 -> {
                if (game.player == null || game.level == null || game.screen != null) { ticks = 0; return false; }
                boolean maps = !PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount();
                CosmosClientSmoke.require(ticks < 4800, "lagwatch: the realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
                if (ticks > 40 && maps) {
                    startYaw = game.player.getYRot();
                    standPitch = game.player.getXRot();
                    game.options.graphicsMode().set(GraphicsStatus.FANCY);
                    game.options.renderDistance().set(12);
                    game.options.simulationDistance().set(12);
                    game.options.fov().set(110);
                    game.options.bobView().set(true);
                    game.options.particles().set(ParticleStatus.ALL);
                    game.options.cloudStatus().set(CloudStatus.FANCY);
                    game.options.entityShadows().set(true);
                    game.options.ambientOcclusion().set(true);
                    game.options.guiScale().set(0);
                    game.options.enableVsync().set(false);
                    game.getWindow().updateVsync(false);
                    game.options.framerateLimit().set(260);
                    game.getWindow().setFramerateLimit(260);
                    game.resizeDisplay();
                    CosmosClientSmoke.server(player -> {
                        var rules = player.server.getGameRules();
                        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, player.server);
                        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, player.server);
                        serverThreadId = Thread.currentThread().getId();
                        if (!walks()) {
                            player.teleportTo(player.serverLevel(), player.getX(), HOVER_Y, player.getZ(), player.getYRot(), player.getXRot());
                            player.getAbilities().mayfly = true;
                            player.getAbilities().flying = true;
                            player.onUpdateAbilities();
                        }
                    });
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: lagwatch: in %s at %.2f %.2f %.2f, view yaw %.1f pitch %.1f, planets %s; the window %d x %d; day time %d",
                            game.level.dimension().location(), game.player.getX(), game.player.getY(), game.player.getZ(), startYaw, standPitch,
                            PlanetShape.round() ? "round" : "cube", game.getWindow().getWidth(), game.getWindow().getHeight(), game.level.getDayTime()));
                    next();
                }
            }
            case 1 -> {
                if (ticks % 100 == 0) System.out.println("COSMOS_SMOKE: lagwatch: settling " + ticks + ": " + game.levelRenderer.getSectionStatistics()
                        + "; stand-in tiles " + SurfaceTerrainBridge.tileCount(CelestialBodies.EARTH) + ", sampled " + SurfaceTerrainBridge.sampledTiles + "; " + game.fpsString);
                if (ticks >= 700) next();
            }
            default -> {
                if (step - 2 < PHASES.length) {
                    watch(game, PHASES[step - 2]);
                    return false;
                }
                SurfaceTerrainBridge.testNoDrawing = false;
                SurfaceTerrainBridge.testNoSampling = false;
                game.options.framerateLimit().set(60);
                game.getWindow().setFramerateLimit(60);
                for (String line : SUMMARY) System.out.println("COSMOS_SMOKE: lagwatch summary: " + line);
                return true;
            }
        }
        return false;
    }

    private static void watch(Minecraft game, Phase p) {
        if (ticks == 1) {
            SurfaceTerrainBridge.testNoDrawing = p.noDrawing;
            SurfaceTerrainBridge.testNoSampling = p.noSampling;
            p.recording = false;
            p.n = 0;
            phase = p;
            if (p.fly && game.player != null && game.level != null) {
                flyX = game.player.getX();
                flyZ = game.player.getZ();
                flyY = HOVER_Y;
                for (int dx = (int) -FLY_REACH - 1; dx <= FLY_REACH + 1; dx++) for (int dz = -1; dz <= 1; dz++)
                    flyY = Math.max(flyY, game.level.getHeight(Heightmap.Types.MOTION_BLOCKING,
                            (int) Math.floor(flyX) + dx, (int) Math.floor(flyZ) + dz) + 3);
            }
            System.out.println("COSMOS_SMOKE: lagwatch " + p.name + ": " + (p.turn ? "turning once round in 20 s" : p.fly
                    ? String.format(Locale.ROOT, "flying %.0f blocks east, back and as far west, and back in 20 s, from %.1f %.1f %.1f", FLY_REACH, flyX, flyY, flyZ)
                    : "standing with the saved view")
                    + (p.noDrawing ? ", the stand-in not drawn" : "") + (p.noSampling ? ", the stand-in not sampled" : ""));
        }
        if (ticks == SETTLE) {
            p.gcCount0 = gcCount();
            p.gcTime0 = gcTime();
            p.cpu0 = cpu(renderThreadId);
            p.serverCpu0 = cpu(serverThreadId);
            p.sampled0 = SurfaceTerrainBridge.sampledTiles;
            p.built0 = SurfaceTerrainBridge.builtMeshes;
            p.kept0 = SurfaceTerrainBridge.keptMeshes;
            p.drawn0 = SurfaceTerrainBridge.renderedFrames;
            p.wall0 = System.currentTimeMillis();
            p.nanos0 = System.nanoTime();
            watchStartNanos = p.nanos0;
            p.ticksTimed = 0;
            p.recording = true;
            System.out.println("COSMOS_SMOKE: lagwatch " + p.name + ": watch from " + p.wall0 + " (wall clock ms)");
        }
        if (p.fly && game.player != null) {
            double along = Math.min(1, Math.max(0, ticks - SETTLE) / (double) WATCH);
            game.player.setPos(flyX + FLY_REACH * Math.sin(2 * Math.PI * along), flyY, flyZ);
        }
        if (ticks >= SETTLE + WATCH) {
            p.recording = false;
            p.wall1 = System.currentTimeMillis();
            p.nanos1 = System.nanoTime();
            p.gcCount1 = gcCount();
            p.gcTime1 = gcTime();
            p.cpu1 = cpu(renderThreadId);
            p.serverCpu1 = cpu(serverThreadId);
            p.sampled1 = SurfaceTerrainBridge.sampledTiles;
            p.built1 = SurfaceTerrainBridge.builtMeshes;
            p.kept1 = SurfaceTerrainBridge.keptMeshes;
            p.drawn1 = SurfaceTerrainBridge.renderedFrames;
            phase = null;
            System.out.println("COSMOS_SMOKE: lagwatch " + p.name + ": watch to " + p.wall1 + " (wall clock ms)");
            report(game, p);
            next();
        }
    }

    private static void tickBegins(ClientTickEvent.Pre event) { tickStart = System.nanoTime(); }

    private static void tickEnds(ClientTickEvent.Post event) {
        long took = System.nanoTime() - tickStart;
        clientTicks++;
        ticksBeforeFrame++;
        tickAccum += took;
        Phase p = phase;
        if (p != null && p.recording && p.ticksTimed < TICK_CAP) p.eachTick[p.ticksTimed++] = took;
    }

    private static void beforeFrame(RenderFrameEvent.Pre event) {
        long now = System.nanoTime();
        if (renderThreadId < 0) renderThreadId = Thread.currentThread().getId();
        long gcNow = gcCount();
        Phase p = phase;
        if (p != null && p.recording && lastPre != 0 && postAt != 0 && p.n < CAP) {
            int i = p.n;
            p.intervals[i] = now - lastPre;
            p.draws[i] = lastDraw;
            p.tickTimes[i] = tickAccum;
            p.tickCounts[i] = ticksBeforeFrame;
            p.collected[i] = gcNow != gcCountAtLastPre;
            p.n = i + 1;
        }
        tickAccum = 0;
        ticksBeforeFrame = 0;
        gcCountAtLastPre = gcNow;
        lastPre = now;
        preAt = now;
        var player = Minecraft.getInstance().player;
        if (p != null && player != null) {
            float yaw = startYaw, pitch = standPitch;
            if (p.turn) {
                pitch = 10;
                if (p.recording) yaw = startYaw + 360f * (float) Math.min(1.0, (now - watchStartNanos) / (double) WATCH_NANOS);
            }
            player.setYRot(yaw);
            player.yRotO = yaw;
            player.setXRot(pitch);
            player.xRotO = pitch;
        }
    }

    private static void afterFrame(RenderFrameEvent.Post event) {
        long now = System.nanoTime();
        lastDraw = now - preAt;
        postAt = now;
    }

    private static void report(Minecraft game, Phase p) {
        int n = p.n;
        if (n < 10) {
            System.out.println("COSMOS_SMOKE: lagwatch " + p.name + ": only " + n + " frames timed");
            SUMMARY.add(p.name + ": only " + n + " frames");
            return;
        }
        double[] ms = new double[n], drawMs = new double[n], tickMs = new double[n], restMs = new double[n];
        double sum = 0, drawSum = 0, tickSum = 0, restSum = 0;
        int tickedFrames = 0;
        for (int i = 0; i < n; i++) {
            ms[i] = p.intervals[i] / 1e6;
            drawMs[i] = p.draws[i] / 1e6;
            tickMs[i] = p.tickTimes[i] / 1e6;
            restMs[i] = Math.max(0, ms[i] - drawMs[i] - tickMs[i]);
            sum += ms[i]; drawSum += drawMs[i]; tickSum += tickMs[i]; restSum += restMs[i];
            if (p.tickCounts[i] > 0) tickedFrames++;
        }
        double seconds = sum / 1000;
        double[] sorted = ms.clone(), drawSorted = drawMs.clone(), restSorted = restMs.clone();
        Arrays.sort(sorted); Arrays.sort(drawSorted); Arrays.sort(restSorted);
        double[] eachTick = new double[Math.max(1, p.ticksTimed)];
        for (int i = 0; i < p.ticksTimed; i++) eachTick[i] = p.eachTick[i] / 1e6;
        Arrays.sort(eachTick);
        int over8 = 0, over16 = 0, over33 = 0, hitchTicked = 0, hitchCollected = 0, collectedFrames = 0;
        for (int i = 0; i < n; i++) {
            if (p.collected[i]) collectedFrames++;
            if (ms[i] > 8) { over8++; if (p.tickCounts[i] > 0) hitchTicked++; if (p.collected[i]) hitchCollected++; }
            if (ms[i] > 1000.0 / 60) over16++;
            if (ms[i] > 1000.0 / 30) over33++;
        }
        double wallSeconds = (p.nanos1 - p.nanos0) / 1e9;
        double renderBusy = (p.cpu1 - p.cpu0) / 1e9 / wallSeconds * 100, serverBusy = (p.serverCpu1 - p.serverCpu0) / 1e9 / wallSeconds * 100;
        var server = game.getSingleplayerServer();
        double serverTick = server == null ? Double.NaN : server.getAverageTickTimeNanos() / 1e6;
        System.out.println(String.format(Locale.ROOT,
                "COSMOS_SMOKE: lagwatch %s: %d frames in %.1f s (%.1f a second); frame to frame: mean %.3f ms, median %.3f, 10%% %.3f, 90%% %.3f, 99%% %.3f, 99.9%% %.3f, longest %.3f",
                p.name, n, seconds, n / seconds, sum / n, pct(sorted, 50), pct(sorted, 10), pct(sorted, 90), pct(sorted, 99), pct(sorted, 99.9), sorted[n - 1]));
        System.out.println(String.format(Locale.ROOT,
                "COSMOS_SMOKE: lagwatch %s: per frame on average: drawing %.3f ms (median %.3f, 99%% %.3f), client ticks %.3f ms, the rest (blit, swap, waiting for the card) %.3f ms (median %.3f, 99%% %.3f)",
                p.name, drawSum / n, pct(drawSorted, 50), pct(drawSorted, 99), tickSum / n, restSum / n, pct(restSorted, 50), pct(restSorted, 99)));
        System.out.println(String.format(Locale.ROOT,
                "COSMOS_SMOKE: lagwatch %s: client ticks %d (%d frames had one before them): each median %.3f ms, 90%% %.3f, 99%% %.3f, longest %.3f; stand-in tiles sampled %d (meshes built %d, kept %d), drawn in %d frames, %d tiles held",
                p.name, p.ticksTimed, tickedFrames, pct(eachTick, 50), pct(eachTick, 90), pct(eachTick, 99), eachTick[eachTick.length - 1],
                p.sampled1 - p.sampled0, p.built1 - p.built0, p.kept1 - p.kept0, p.drawn1 - p.drawn0, SurfaceTerrainBridge.tileCount(CelestialBodies.EARTH)));
        System.out.println(String.format(Locale.ROOT,
                "COSMOS_SMOKE: lagwatch %s: frames over 8 ms %d (%.1f a second), over 16.7 ms %d, over 33 ms %d; of those over 8 ms %d had a tick before them, %d a garbage collection; collections %d taking %d ms, in %d frames; render thread busy %.0f %%, server thread %.0f %%, server tick %.2f ms; %s",
                p.name, over8, over8 / seconds, over16, over33, hitchTicked, hitchCollected, p.gcCount1 - p.gcCount0, p.gcTime1 - p.gcTime0, collectedFrames,
                renderBusy, serverBusy, serverTick, game.levelRenderer.getSectionStatistics()));
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Long.compare(p.intervals[b], p.intervals[a]));
        StringBuilder worst = new StringBuilder();
        for (int k = 0; k < Math.min(8, n); k++) {
            int i = order[k];
            if (k > 0) worst.append("; ");
            worst.append(String.format(Locale.ROOT, "%.2f ms (drawing %.2f, ticks %.2f x%d, rest %.2f%s)", ms[i], drawMs[i], tickMs[i], p.tickCounts[i], restMs[i], p.collected[i] ? ", GC" : ""));
        }
        System.out.println("COSMOS_SMOKE: lagwatch " + p.name + ": longest: " + worst);
        SUMMARY.add(String.format(Locale.ROOT, "%s: %.0f a second, frame median %.2f ms, mean %.2f, 99%% %.2f; drawing %.2f, ticks %.2f (each tick median %.2f, 99%% %.2f), rest %.2f; over 8 ms %.1f/s; GC %d (%d ms); render busy %.0f %%; tiles sampled %d (built %d, kept %d); wall %d-%d",
                p.name, n / seconds, pct(sorted, 50), sum / n, pct(sorted, 99), drawSum / n, tickSum / n, pct(eachTick, 50), pct(eachTick, 99), restSum / n, over8 / seconds,
                p.gcCount1 - p.gcCount0, p.gcTime1 - p.gcTime0, renderBusy, p.sampled1 - p.sampled0, p.built1 - p.built0, p.kept1 - p.kept0, p.wall0, p.wall1));
    }

    private static double pct(double[] sorted, double percent) {
        int i = (int) Math.round(percent / 100 * (sorted.length - 1));
        return sorted[Math.max(0, Math.min(sorted.length - 1, i))];
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: lagwatch step " + step); }

    private LagWatchSmoke() {}
}
