package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.EvenFrameCap;
import com.beyondthecosmos.client.FineMotionClock;
import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.space.PlanetShape;
import com.sun.management.OperatingSystemMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

final class PaceWatchSmoke {
    private static final int LENGTH = 120, SETTLE = 40, BLOCK = 20, BLOCKS = 25, SKIP = 3, CHECK = 60, CAP = 80_000;
    private static final int OWN = 0, EVEN = 1, HELD = 2;
    private static final double RATE_SECONDS = 4;
    private static int step, ticks, clientTicks, ticksAtPost, skip, sub;
    private static boolean listening, walkingNow;
    private static CosmosClientConfig.EvenFrames evenWas;
    private static int walkX0 = Integer.MIN_VALUE, walkY, walkZ;
    private static float yaw = -90;
    private static double walked, lastX = Double.NaN, lastZ = Double.NaN, bobMax;
    private static long lastPre, preAt, postAt, lastDraw, gcCountAtLastPre, lastFrameStart = Long.MIN_VALUE, pendingMotion = -1;
    private static long lastCalled, lastShown, lastPaced, lastStart, lastDelay = -1;
    private static long blockAt, blockCpu, blockProcessCpu, blockGcCount, blockGcTime;
    private static long watchFrom, watchDropped, deadline;
    private static int watchTicks;
    private static EvenFrameCap.Stats blockStats, checkStart;
    private static final List<String> SUMMARY = new ArrayList<>();
    private static final List<GarbageCollectorMXBean> GCS = ManagementFactory.getGarbageCollectorMXBeans();
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    private static final class Phase {
        final String name;
        final int limit, mode;
        final FineMotionClock.Way clock;
        final int room;
        final long[] intervals, draws, gaps, called, shown, lets, swaps, delays, changes;
        final long[] motion, starts, leads, out;
        final boolean[] ticked, collected;
        int n, frames, calledN, shownN, letN, swapN, delayN, changeN, evenN, outN, drawnShown, otherWay, mismatched;
        long wall, cpu, processCpu, gcCount, gcTime, paced, held, overdue, late, sleptNanos, spunNanos;
        EvenFrameCap.Stats last;
        double outMean = Double.NaN;
        Phase(String name, int limit, int mode, FineMotionClock.Way clock) {
            this.name = name;
            this.limit = limit;
            this.mode = mode;
            this.clock = clock;
            room = limit < 260 ? Math.min(CAP, limit * BLOCK / 20 * BLOCKS * 3 / 2) : CAP;
            intervals = new long[room]; draws = new long[room]; gaps = new long[room];
            called = new long[room]; shown = new long[room]; lets = new long[room]; swaps = new long[room]; delays = new long[room]; changes = new long[room];
            motion = new long[room]; starts = new long[room]; leads = new long[room]; out = new long[room];
            ticked = new boolean[room]; collected = new boolean[room];
        }
        boolean capped() { return limit < 260; }
        boolean even() { return mode != OWN; }
        boolean fine() { return clock != FineMotionClock.Way.WHOLE_MS; }
        double targetMs() { return 1000.0 / limit; }
    }

    private record Watch(int limit, Phase... phases) {}

    private static Phase way(String cap, int limit, int mode, FineMotionClock.Way clock) {
        String clockName = switch (clock) { case WHOLE_MS -> "ms"; case FRAME_START -> "start"; case SHOWN -> "fine"; };
        return new Phase(cap + (limit < 260 ? "-" + limit : "") + "-" + clockName, limit, mode, clock);
    }

    private static Watch capped(int limit) {
        return new Watch(limit, way("minecraft", limit, OWN, FineMotionClock.Way.WHOLE_MS), way("minecraft", limit, OWN, FineMotionClock.Way.SHOWN),
                way("even", limit, EVEN, FineMotionClock.Way.WHOLE_MS), way("even", limit, EVEN, FineMotionClock.Way.SHOWN),
                way("held", limit, HELD, FineMotionClock.Way.WHOLE_MS), way("held", limit, HELD, FineMotionClock.Way.FRAME_START),
                way("held", limit, HELD, FineMotionClock.Way.SHOWN));
    }

    private static final Watch[] WATCHES = {capped(240), capped(144), capped(75),
            new Watch(260, way("no-cap", 260, OWN, FineMotionClock.Way.WHOLE_MS), way("no-cap", 260, OWN, FineMotionClock.Way.SHOWN))};
    private static volatile Phase phase;

    private enum Check { FREEZE, PAUSE, RESUME }
    private static volatile Check check;
    private static int checkSkip, checkFrames, checkSame, checkChanges, frozenOne;
    private static float checkFirst = Float.NaN, checkLast = Float.NaN;
    private static double resumeError = Double.NaN, resumeStep;
    private static long pausedGameTime, rateFrom;
    private static int rateTicks;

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

    private static long processCpu() {
        return ManagementFactory.getOperatingSystemMXBean() instanceof OperatingSystemMXBean os ? os.getProcessCpuTime() : -1;
    }

    private static void say(String line) { System.out.println("COSMOS_SMOKE: pacewatch " + line); }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            NeoForge.EVENT_BUS.addListener(PaceWatchSmoke::beforeFrame);
            NeoForge.EVENT_BUS.addListener(PaceWatchSmoke::afterFrame);
            NeoForge.EVENT_BUS.addListener(PaceWatchSmoke::clientTick);
            EvenFrameCap.watch(PaceWatchSmoke::capWaited);
            listening = true;
            evenWas = CosmosClientConfig.EVEN_FRAME_CAP.get();
            game.options.graphicsMode().set(GraphicsStatus.FANCY);
            game.options.renderDistance().set(12);
            game.options.bobView().set(true);
            game.options.guiScale().set(0);
            game.options.enableVsync().set(false);
            game.getWindow().updateVsync(false);
            game.resizeDisplay();
            System.out.println("COSMOS_SMOKE: pacewatch: Fancy, 12 chunks, view bobbing on, VSync off; the window "
                    + game.getWindow().getWidth() + " x " + game.getWindow().getHeight() + (game.isWindowActive() ? ", focused" : ", not focused")
                    + "; Sodium " + (ModList.get().isLoaded("sodium") ? "on" : "off") + ", Iris " + (ModList.get().isLoaded("iris") ? "on" : "off")
                    + "; the even cap " + (EvenFrameCap.switchedOn() ? "can pace here" : "CANNOT pace here") + " (setting " + evenWas + ", the default "
                    + CosmosClientConfig.EVEN_FRAME_CAP.getDefault() + "); the fine motion clock " + (FineMotionClock.on() ? "on" : "off") + " (the default "
                    + CosmosClientConfig.FINE_MOTION_CLOCK.getDefault() + "); " + Runtime.getRuntime().availableProcessors() + " processor threads");
        }
        if (walkingNow) walk(game);
        switch (step) {
            case 0 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(PaceWatchSmoke::lay);
                if (ticks == 60 && game.player != null) {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch: the player at %.1f %.1f %.1f in %s, walkway from x %d at y %d",
                            game.player.getX(), game.player.getY(), game.player.getZ(), game.level == null ? "?" : game.level.dimension().location(), walkX0, walkY));
                    yaw = -90;
                    game.player.setYRot(yaw);
                    game.player.yRotO = yaw;
                    game.player.setXRot(5);
                    game.player.xRotO = 5;
                    walkingNow = true;
                }
                if (ticks >= 200) next();
                CosmosClientSmoke.require(ticks < 400, "pacewatch: the walkway was never laid");
            }
            case 2, 3, 4, 5 -> watch(game, WATCHES[step - 2]);
            case 6 -> clockRate(game);
            case 7 -> clockTickRate(game);
            case 8 -> clockFreeze(game);
            case 9 -> clockPause(game);
            case 10 -> clockWarp(game);
            case 11 -> check(game, "vsync-check", true, false);
            case 12 -> check(game, "vsync-check-held", true, true);
            case 13 -> check(game, "unfocused-check", false, false);
            case 14 -> check(game, "unfocused-check-held", false, true);
            case 15 -> {
                walkingNow = false;
                game.options.keyUp.setDown(false);
                EvenFrameCap.watch(null);
                EvenFrameCap.evenWhenUnfocused(false);
                FineMotionClock.test(null);
                CosmosClientConfig.EVEN_FRAME_CAP.set(evenWas);
                game.options.enableVsync().set(true);
                game.getWindow().updateVsync(true);
                game.options.framerateLimit().set(60);
                game.getWindow().setFramerateLimit(60);
                game.options.renderDistance().set(10);
                game.options.guiScale().set(3);
                game.resizeDisplay();
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch: walked %.0f blocks, view bobbing reached %.3f", walked, bobMax));
                for (String line : SUMMARY) System.out.println("COSMOS_SMOKE: pacewatch summary: " + line);
                CosmosClientSmoke.require(walked > 50, "pacewatch: the player never walked (" + walked + " blocks)");
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void cap(Minecraft game, int limit, int mode, FineMotionClock.Way clock, boolean evenWhenUnfocused) {
        game.options.enableVsync().set(false);
        game.getWindow().updateVsync(false);
        if (limit % 10 == 0) game.options.framerateLimit().set(limit);
        game.getWindow().setFramerateLimit(limit);
        CosmosClientConfig.EVEN_FRAME_CAP.set(switch (mode) {
            case EVEN -> CosmosClientConfig.EvenFrames.EVEN;
            case HELD -> CosmosClientConfig.EvenFrames.SMOOTHEST;
            default -> CosmosClientConfig.EvenFrames.OFF;
        });
        EvenFrameCap.evenWhenUnfocused(evenWhenUnfocused);
        FineMotionClock.test(clock);
    }

    private static void check(Minecraft game, String name, boolean vsync, boolean hold) {
        if (ticks == 1) {
            cap(game, 240, hold ? HELD : EVEN, null, vsync);
            if (vsync) {
                game.options.enableVsync().set(true);
                game.getWindow().updateVsync(true);
            }
            System.out.println("COSMOS_SMOKE: pacewatch " + name + ": " + (vsync ? "VSync on" : "VSync off, the window " + (game.isWindowActive() ? "focused" : "not focused"))
                    + ", cap 240, the even cap on, " + (hold ? "holding the swap" : "waiting after the swap"));
        }
        if (ticks == 10) checkStart = EvenFrameCap.stats();
        if (ticks == 10 + CHECK) {
            long paced = EvenFrameCap.stats().paced() - checkStart.paced();
            System.out.println("COSMOS_SMOKE: pacewatch " + name + ": frames the even cap paced in " + CHECK + " ticks: " + paced);
            if (!vsync && game.isWindowActive()) System.out.println("COSMOS_SMOKE: pacewatch " + name + ": the window was focused, so not judged");
            else CosmosClientSmoke.require(paced == 0, "pacewatch " + name + ": with " + (vsync ? "VSync on" : "the window not focused")
                    + " the even cap must leave the frames to Minecraft's own wait: it paced " + paced);
            if (vsync) {
                game.options.enableVsync().set(false);
                game.getWindow().updateVsync(false);
            }
            next();
        }
    }

    private static double rate() {
        long now = System.nanoTime();
        if (rateFrom == 0) {
            rateFrom = now;
            rateTicks = clientTicks;
            return Double.NaN;
        }
        if (now - rateFrom < RATE_SECONDS * 1e9) return Double.NaN;
        double r = (clientTicks - rateTicks) / ((now - rateFrom) / 1e9);
        rateFrom = 0;
        return r;
    }

    private static void waitFor(double seconds) { deadline = System.nanoTime() + (long) (seconds * 1e9); }
    private static void stillWaiting(String what) {
        CosmosClientSmoke.require(System.nanoTime() < deadline, "pacewatch clock: " + what + " never came");
    }

    private static void command(String line) {
        say("clock: /" + line);
        CosmosClientSmoke.server(player -> player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4), line));
    }

    private static void clockRate(Minecraft game) {
        if (ticks == 1) {
            cap(game, 240, HELD, null, true);
            rateFrom = 0;
            say("clock: the fine motion clock as set (" + FineMotionClock.way() + "), cap 240, the swap held: the game's ticks a second over " + RATE_SECONDS + " s");
        }
        if (ticks < 20) return;
        double r = rate();
        if (Double.isNaN(r)) return;
        say(String.format(Locale.ROOT, "clock: %.3f ticks a second (20 wanted)", r));
        CosmosClientSmoke.require(Math.abs(r - 20) <= 0.25, "pacewatch clock: the game must tick 20 times a second: " + r);
        next();
    }

    private static void clockTickRate(Minecraft game) {
        var rates = game.level.tickRateManager();
        switch (sub) {
            case 0 -> { command("tick rate 10"); waitFor(15); sub = 1; }
            case 1 -> {
                if (rates.tickrate() == 10f) { rateFrom = 0; sub = 2; } else stillWaiting("the tick rate of 10");
            }
            case 2 -> {
                double r = rate();
                if (Double.isNaN(r)) return;
                say(String.format(Locale.ROOT, "clock: at /tick rate 10, %.3f ticks a second (10 wanted)", r));
                CosmosClientSmoke.require(Math.abs(r - 10) <= 0.2, "pacewatch clock: at /tick rate 10 the game must tick 10 times a second: " + r);
                command("tick rate 20");
                waitFor(15);
                sub = 3;
            }
            default -> {
                if (rates.tickrate() == 20f) next(); else stillWaiting("the tick rate of 20 again");
            }
        }
    }

    private static void clockFreeze(Minecraft game) {
        var rates = game.level.tickRateManager();
        switch (sub) {
            case 0 -> { command("tick freeze"); waitFor(15); sub = 1; }
            case 1 -> {
                if (!rates.runsNormally()) {
                    checkFrames = frozenOne = checkChanges = 0;
                    checkLast = Float.NaN;
                    checkSkip = 2;
                    check = Check.FREEZE;
                    rateFrom = 0;
                    sub = 2;
                } else stillWaiting("the frozen ticks");
            }
            case 2 -> {
                double r = rate();
                if (Double.isNaN(r)) return;
                check = null;
                say(String.format(Locale.ROOT, "clock: frozen, %d frames watched: the world's partial tick 1 in %d, the player's changed in %d; %.3f ticks a second (20 wanted)",
                        checkFrames, frozenOne, checkChanges, r));
                CosmosClientSmoke.require(checkFrames >= 30, "pacewatch clock: too few frames watched while frozen: " + checkFrames);
                CosmosClientSmoke.require(frozenOne == checkFrames, "pacewatch clock: frozen, the world must be drawn at its tick (partial tick 1) every frame: " + frozenOne + " of " + checkFrames);
                CosmosClientSmoke.require(checkChanges >= checkFrames / 2, "pacewatch clock: frozen, the player's own partial tick must go on: it changed in " + checkChanges + " of " + checkFrames);
                CosmosClientSmoke.require(Math.abs(r - 20) <= 0.25, "pacewatch clock: frozen, the game must still tick 20 times a second: " + r);
                command("tick unfreeze");
                waitFor(15);
                sub = 3;
            }
            default -> {
                if (!rates.isFrozen() && rates.runsNormally()) next(); else stillWaiting("the end of the freeze");
            }
        }
    }

    private static void clockPause(Minecraft game) {
        switch (sub) {
            case 0 -> {
                say("clock: a screen that pauses the game opened");
                game.setScreen(new Screen(Component.literal("Fine motion clock: pause check")) {});
                waitFor(10);
                sub = 1;
            }
            case 1 -> {
                if (game.isPaused()) { waitFor(0.25); sub = 2; }
                else stillWaiting("the pause");
            }
            case 2 -> {
                if (System.nanoTime() < deadline) return;
                pausedGameTime = game.level.getGameTime();
                checkFrames = checkSame = 0;
                checkFirst = Float.NaN;
                check = Check.PAUSE;
                waitFor(0.75);
                sub = 3;
            }
            case 3 -> {
                if (System.nanoTime() < deadline) return;
                check = null;
                long timeNow = game.level.getGameTime();
                say(String.format(Locale.ROOT, "clock: paused, %d frames watched: the world's partial tick %.5f the same in %d; the world's time %d, %d when paused",
                        checkFrames, checkFirst, checkSame, timeNow, pausedGameTime));
                CosmosClientSmoke.require(checkFrames >= 20, "pacewatch clock: too few frames watched while paused: " + checkFrames);
                CosmosClientSmoke.require(checkSame == checkFrames - 1, "pacewatch clock: paused, the world must be drawn where it stood: the same in " + checkSame + " of " + (checkFrames - 1));
                CosmosClientSmoke.require(timeNow == pausedGameTime, "pacewatch clock: paused, the world's time must stand still: " + pausedGameTime + " then " + timeNow);
                resumeError = Double.NaN;
                check = Check.RESUME;
                game.setScreen(null);
                waitFor(10);
                sub = 4;
            }
            default -> {
                if (Double.isNaN(resumeError)) { stillWaiting("a frame after the pause"); return; }
                say(String.format(Locale.ROOT, "clock: unpaused: the first frame drawn %.6f ticks from where the world stood and its own step (%.5f ticks) on", resumeError, resumeStep));
                CosmosClientSmoke.require(resumeError < 1e-3, "pacewatch clock: unpaused, the world must go on from where it stood, by the frame's own step: off by " + resumeError + " ticks");
                next();
            }
        }
    }

    private static void clockWarp(Minecraft game) {
        switch (sub) {
            case 0 -> { say("clock: twice the speed by physics warp asked for"); TimeWarpClient.ask(2); waitFor(20); sub = 1; }
            case 1 -> {
                if (TimeWarpClient.state().level() == 2 && TimeWarpClient.tickMillis() > 0) { rateFrom = 0; sub = 2; }
                else stillWaiting("physics warp 2 (" + TimeWarpClient.state() + ")");
            }
            case 2 -> {
                double r = rate();
                if (Double.isNaN(r)) return;
                say(String.format(Locale.ROOT, "clock: at physics warp 2, %.3f ticks a second (40 wanted)", r));
                CosmosClientSmoke.require(Math.abs(r - 40) <= 0.5, "pacewatch clock: at physics warp 2 the game must tick 40 times a second: " + r);
                TimeWarpClient.ask(1);
                waitFor(20);
                sub = 3;
            }
            case 3 -> {
                if (TimeWarpClient.state().level() == 1 && TimeWarpClient.tickMillis() == 0) { rateFrom = 0; sub = 4; }
                else stillWaiting("normal speed again (" + TimeWarpClient.state() + ")");
            }
            default -> {
                double r = rate();
                if (Double.isNaN(r)) return;
                say(String.format(Locale.ROOT, "clock: back at normal speed, %.3f ticks a second (20 wanted)", r));
                CosmosClientSmoke.require(Math.abs(r - 20) <= 0.25, "pacewatch clock: back at normal speed the game must tick 20 times a second: " + r);
                next();
            }
        }
    }

    private static void watch(Minecraft game, Watch w) {
        if (ticks == 1) {
            phase = null;
            Phase first = w.phases()[0];
            cap(game, w.limit(), first.mode, first.clock, true);
            StringBuilder ways = new StringBuilder();
            for (Phase p : w.phases()) ways.append(ways.length() > 0 ? ", " : "").append(p.name);
            System.out.println("COSMOS_SMOKE: pacewatch cap " + (w.limit() < 260 ? String.valueOf(w.limit()) : "none") + ", VSync off: " + ways
                    + (w.phases().length > 1 ? " in turn, a second at a time, " + BLOCKS + " seconds each" : ", " + BLOCKS + " seconds"));
        }
        int t = ticks - SETTLE;
        if (t < 0 || t % BLOCK != 0) return;
        int turn = t / BLOCK, ways = w.phases().length;
        if (turn == 0) {
            watchFrom = System.nanoTime();
            watchTicks = clientTicks;
            watchDropped = FineMotionClock.droppedTicks();
        }
        if (turn > 0) endTurn(w.phases()[(turn - 1) % ways]);
        if (turn < BLOCKS * ways) {
            Phase p = w.phases()[turn % ways];
            if (turn > 0 && ways > 1) cap(game, w.limit(), p.mode, p.clock, true);
            startTurn(p);
        } else {
            double seconds = (System.nanoTime() - watchFrom) / 1e9;
            int ticked = clientTicks - watchTicks;
            long dropped = FineMotionClock.droppedTicks() - watchDropped;
            double perSecond = ticked / seconds;
            for (Phase p : w.phases()) report(p);
            say(String.format(Locale.ROOT, "cap %s: the game ticked %d times in %.2f s, %.4f a second (20 wanted; %d let go after long stops)",
                    w.limit() < 260 ? String.valueOf(w.limit()) : "none", ticked, seconds, perSecond, dropped));
            CosmosClientSmoke.require(Math.abs((ticked + dropped) / seconds - 20) <= 0.1, "pacewatch: over a watch the game must tick 20 times a second: " + perSecond);
            judgeClocks(w);
            next();
        }
    }

    private static void judgeClocks(Watch w) {
        Phase heldMs = null, heldFine = null, heldStart = null;
        for (Phase p : w.phases()) {
            if (p.mode != HELD) continue;
            if (p.clock == FineMotionClock.Way.WHOLE_MS) heldMs = p;
            else if (p.clock == FineMotionClock.Way.SHOWN) heldFine = p;
            else heldStart = p;
        }
        if (heldMs == null || heldFine == null) return;
        String line = String.format(Locale.ROOT, "cap %d, the swap held: motion out of step with showing by %.3f ms a frame on average on Minecraft's clock, %.3f on the fine clock at each frame's start, %.3f on the fine clock as made",
                w.limit(), heldMs.outMean, heldStart == null ? Double.NaN : heldStart.outMean, heldFine.outMean);
        say(line);
        SUMMARY.add(line);
        CosmosClientSmoke.require(heldFine.outMean < heldMs.outMean, "pacewatch: with the swap held, motion must keep more in step with showing on the fine clock than on Minecraft's: "
                + heldFine.outMean + " ms against " + heldMs.outMean);
    }

    private static void startTurn(Phase p) {
        blockAt = System.nanoTime();
        blockCpu = THREADS.getCurrentThreadCpuTime();
        blockProcessCpu = processCpu();
        blockGcCount = gcCount();
        blockGcTime = gcTime();
        blockStats = EvenFrameCap.stats();
        lastPre = 0;
        lastCalled = lastShown = lastPaced = lastStart = 0;
        lastDelay = -1;
        pendingMotion = -1;
        skip = SKIP;
        phase = p;
    }

    private static void endTurn(Phase p) {
        phase = null;
        p.wall += System.nanoTime() - blockAt;
        p.cpu += THREADS.getCurrentThreadCpuTime() - blockCpu;
        long processNow = processCpu();
        p.processCpu = processNow < 0 || blockProcessCpu < 0 || p.processCpu < 0 ? -1 : p.processCpu + processNow - blockProcessCpu;
        p.gcCount += gcCount() - blockGcCount;
        p.gcTime += gcTime() - blockGcTime;
        EvenFrameCap.Stats now = EvenFrameCap.stats();
        p.paced += now.paced() - blockStats.paced();
        p.held += now.heldSwaps() - blockStats.heldSwaps();
        p.overdue += now.overdue() - blockStats.overdue();
        p.late += now.lateLets() - blockStats.lateLets();
        p.sleptNanos += now.sleptNanos() - blockStats.sleptNanos();
        p.spunNanos += now.spunNanos() - blockStats.spunNanos();
        p.last = now;
    }

    private static void walk(Minecraft game) {
        var player = game.player;
        if (player == null) return;
        player.getAbilities().flying = false;
        game.options.keyUp.setDown(true);
        game.options.keySprint.setDown(false);
        player.setSprinting(false);
        if (yaw < 0 && player.getX() > walkX0 + LENGTH - 3) yaw = 90;
        else if (yaw > 0 && player.getX() < walkX0 + 3) yaw = -90;
        if (player.getYRot() != yaw) { player.setYRot(yaw); player.yRotO = yaw; }
        if (!Double.isNaN(lastX)) walked += Math.hypot(player.getX() - lastX, player.getZ() - lastZ);
        lastX = player.getX();
        lastZ = player.getZ();
        bobMax = Math.max(bobMax, player.bob);
        if (walkX0 != Integer.MIN_VALUE && player.getY() < walkY - 3) {
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch: the player fell off at %.1f %.1f %.1f: put back", player.getX(), player.getY(), player.getZ()));
            CosmosClientSmoke.server(PaceWatchSmoke::putAtStart);
            yaw = -90;
            lastX = Double.NaN;
        }
    }

    private static void lay(ServerPlayer player) {
        var level = player.server.getLevel(Level.OVERWORLD);
        var spawn = level.getSharedSpawnPos();
        int x0 = spawn.getX(), z0 = spawn.getZ(), top = level.getMinBuildHeight() + 1;
        for (int x = x0 - 2; x <= x0 + LENGTH + 2; x++) for (int dz = -2; dz <= 2; dz++) {
            level.getChunkAt(new BlockPos(x, 0, z0 + dz));
            top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z0 + dz));
        }
        int y = Math.min(top, level.getMaxBuildHeight() - 6);
        for (int x = x0; x <= x0 + LENGTH; x++) for (int dz = -1; dz <= 1; dz++) {
            level.setBlock(new BlockPos(x, y, z0 + dz), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            for (int dy = 1; dy <= 3; dy++) level.setBlock(new BlockPos(x, y + dy, z0 + dz), Blocks.AIR.defaultBlockState(), 2);
        }
        walkX0 = x0;
        walkY = y + 1;
        walkZ = z0;
        System.out.println("COSMOS_SMOKE: pacewatch: a walkway " + (LENGTH + 1) + " blocks long at y " + y + " from " + x0 + " " + z0 + " (highest ground along it " + (top - 1) + ")");
        putAtStart(player);
    }

    private static void putAtStart(ServerPlayer player) {
        var level = player.server.getLevel(Level.OVERWORLD);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.teleportTo(level, walkX0 + 2.5, walkY, walkZ + 0.5, -90, 5);
    }

    private static void clientTick(ClientTickEvent.Post event) { clientTicks++; }

    private static void beforeFrame(RenderFrameEvent.Pre event) {
        long now = System.nanoTime();
        Phase p = phase;
        long gcNow = gcCount();
        long motion = FineMotionClock.lastStep(), start = FineMotionClock.lastStart();
        DeltaTracker tracker = event.getPartialTick();
        pendingMotion = -1;
        if (p != null) {
            p.frames++;
            if (skip > 0) skip--;
            else if (lastPre != 0 && postAt != 0 && p.n < p.room) {
                int i = p.n;
                p.intervals[i] = now - lastPre;
                p.draws[i] = lastDraw;
                p.gaps[i] = now - postAt;
                p.motion[i] = motion;
                p.starts[i] = lastFrameStart == Long.MIN_VALUE ? -1 : start - lastFrameStart;
                p.leads[i] = FineMotionClock.lastLead();
                if (FineMotionClock.lastShown()) p.drawnShown++;
                if (FineMotionClock.lastWay() != p.clock) p.otherWay++;
                if (Math.abs(tracker.getGameTimeDeltaTicks() * 50.0 - motion / 1e6) > 0.001) p.mismatched++;
                p.ticked[i] = clientTicks != ticksAtPost;
                p.collected[i] = gcNow != gcCountAtLastPre;
                p.n = i + 1;
                pendingMotion = motion;
            }
        }
        lastFrameStart = start;
        Check c = check;
        if (c != null) watchCheck(c, tracker);
        gcCountAtLastPre = gcNow;
        lastPre = now;
        preAt = now;
    }

    private static void watchCheck(Check c, DeltaTracker tracker) {
        var game = Minecraft.getInstance();
        float world = tracker.getGameTimeDeltaPartialTick(false), own = tracker.getGameTimeDeltaPartialTick(true);
        switch (c) {
            case FREEZE -> {
                if (checkSkip > 0) { checkSkip--; return; }
                checkFrames++;
                if (world == 1f) frozenOne++;
                if (!Float.isNaN(checkLast) && own != checkLast) checkChanges++;
                checkLast = own;
            }
            case PAUSE -> {
                if (!game.isPaused()) return;
                checkFrames++;
                if (Float.isNaN(checkFirst)) checkFirst = own;
                else if (own == checkFirst) checkSame++;
            }
            case RESUME -> {
                if (game.isPaused()) return;
                double d = own - checkFirst - tracker.getGameTimeDeltaTicks();
                d -= Math.floor(d);
                resumeStep = tracker.getGameTimeDeltaTicks();
                resumeError = Math.min(d, 1 - d);
                check = null;
            }
        }
    }

    private static void afterFrame(RenderFrameEvent.Post event) {
        long now = System.nanoTime();
        lastDraw = now - preAt;
        postAt = now;
        ticksAtPost = clientTicks;
    }

    private static void capWaited(long calledAt, long shownAt, long pacedAt, long startAt, boolean even) {
        Phase p = phase;
        if (p != null && skip == 0) {
            if (lastCalled != 0 && p.calledN < p.room) p.called[p.calledN++] = calledAt - lastCalled;
            if (lastShown != 0 && p.shownN < p.room) p.shown[p.shownN++] = shownAt - lastShown;
            if (lastPaced != 0 && p.letN < p.room) p.lets[p.letN++] = pacedAt - lastPaced;
            if (p.swapN < p.room) p.swaps[p.swapN++] = shownAt - calledAt;
            if (lastStart != 0) {
                long delay = calledAt - lastStart;
                if (p.delayN < p.room) p.delays[p.delayN++] = delay;
                if (lastDelay >= 0 && p.changeN < p.room) p.changes[p.changeN++] = Math.abs(delay - lastDelay);
                lastDelay = delay;
            }
            if (pendingMotion >= 0 && lastCalled != 0 && p.outN < p.room) p.out[p.outN++] = Math.abs(pendingMotion - (calledAt - lastCalled));
            if (even) p.evenN++;
        }
        pendingMotion = -1;
        lastCalled = calledAt;
        lastShown = shownAt;
        lastPaced = pacedAt;
        lastStart = startAt;
    }

    private static String spread(long[] nanos, int n, double target) {
        if (n < 10) return "only " + n + " frames";
        double[] ms = new double[n];
        double sum = 0, sumSq = 0, change = 0;
        int within025 = 0, within05 = 0, over1 = 0, over2x = 0;
        for (int i = 0; i < n; i++) {
            ms[i] = nanos[i] / 1e6;
            sum += ms[i];
            sumSq += ms[i] * ms[i];
            if (i > 0) change += Math.abs(ms[i] - ms[i - 1]);
            if (Math.abs(ms[i] - target) <= 0.25) within025++;
            if (Math.abs(ms[i] - target) <= 0.5) within05++;
            if (ms[i] > target + 1) over1++;
            if (ms[i] > 2 * target) over2x++;
        }
        double mean = sum / n, sd = Math.sqrt(Math.max(0, sumSq / n - mean * mean));
        Arrays.sort(ms);
        return String.format(Locale.ROOT, "mean %.3f ms, sd %.3f, median %.3f, 1%% %.3f, 99%% %.3f, longest %.3f; within 0.25 ms of %.3f: %.1f %%, "
                        + "within 0.5 ms: %.1f %%, over it by 1 ms: %.1f %%, over twice it: %d; change from one to the next %.3f ms on average",
                mean, sd, pct(ms, 50), pct(ms, 1), pct(ms, 99), ms[n - 1], target, 100.0 * within025 / n, 100.0 * within05 / n, 100.0 * over1 / n, over2x, change / (n - 1));
    }

    private static double within(long[] nanos, int n, double target, double ms) {
        if (n == 0) return Double.NaN;
        int in = 0;
        for (int i = 0; i < n; i++) if (Math.abs(nanos[i] / 1e6 - target) <= ms) in++;
        return 100.0 * in / n;
    }

    private static double[] sortedMs(long[] nanos, int n) {
        double[] ms = new double[n];
        for (int i = 0; i < n; i++) ms[i] = nanos[i] / 1e6;
        Arrays.sort(ms);
        return ms;
    }

    private static double meanMs(long[] nanos, int n) {
        double sum = 0;
        for (int i = 0; i < n; i++) sum += nanos[i] / 1e6;
        return n == 0 ? Double.NaN : sum / n;
    }

    private static void report(Phase p) {
        int n = p.n;
        if (n < 10) {
            System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": only " + n + " frames timed");
            SUMMARY.add(p.name + ": only " + n + " frames");
            CosmosClientSmoke.require(!p.even(), "pacewatch " + p.name + ": only " + n + " frames timed");
            return;
        }
        double seconds = p.wall / 1e9;
        double[] ms = new double[n], drawMs = new double[n], gapMs = new double[n];
        for (int i = 0; i < n; i++) {
            ms[i] = p.intervals[i] / 1e6;
            drawMs[i] = p.draws[i] / 1e6;
            gapMs[i] = p.gaps[i] / 1e6;
        }
        double[] sorted = ms.clone(), drawSorted = drawMs.clone(), gapSorted = gapMs.clone();
        Arrays.sort(sorted);
        Arrays.sort(drawSorted);
        Arrays.sort(gapSorted);
        double target = p.capped() ? p.targetMs() : pct(sorted, 50);
        int within05 = 0;
        for (double v : ms) if (Math.abs(v - target) <= 0.5) within05++;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch %s: %d frames in %.1f s (%.1f a second; %d timed); drawing start to drawing start: %s",
                p.name, p.frames, seconds, p.frames / seconds, n, spread(p.intervals, n, target)));
        double delayMedian = Double.NaN, changeMean = Double.NaN, change025 = Double.NaN, out025 = Double.NaN;
        if (p.capped()) {
            System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": handed to the card (the swap called) to the next: " + spread(p.called, p.calledN, target));
            System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": the swap's return to the next: " + spread(p.shown, p.shownN, target));
            System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": the cap's let-go to the next (the held swap, or the end of the wait after the swap): " + spread(p.lets, p.letN, target));
            if (p.swapN >= 10) {
                double[] swaps = sortedMs(p.swaps, p.swapN);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch %s: the swap took median %.3f ms, 90%% %.3f, 99%% %.3f, longest %.3f",
                        p.name, pct(swaps, 50), pct(swaps, 90), pct(swaps, 99), swaps[swaps.length - 1]));
            }
            if (p.delayN >= 10 && p.changeN >= 10) {
                double[] delays = sortedMs(p.delays, p.delayN), changes = sortedMs(p.changes, p.changeN);
                delayMedian = pct(delays, 50);
                changeMean = meanMs(p.changes, p.changeN);
                change025 = within(p.changes, p.changeN, 0, 0.25);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch %s: a frame's delay (its start, when its time and the mouse are taken, to its handing to the card): "
                                + "median %.3f ms, 10%% %.3f, 90%% %.3f, 99%% %.3f; its change from one frame to the next (motion and showing out of step with a perfect clock at each "
                                + "frame's start): mean %.3f ms, within 0.1 ms %.1f %%, within 0.25 ms %.1f %%, within 0.5 ms %.1f %%, 99%% %.3f",
                        p.name, delayMedian, pct(delays, 10), pct(delays, 90), pct(delays, 99), changeMean, within(p.changes, p.changeN, 0, 0.1), change025,
                        within(p.changes, p.changeN, 0, 0.5), pct(changes, 99)));
            }
            if (p.outN >= 10) {
                double[] outs = sortedMs(p.out, p.outN);
                p.outMean = meanMs(p.out, p.outN);
                out025 = within(p.out, p.outN, 0, 0.25);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch %s: motion and showing out of step as the game's clock moved (a frame's motion step against the time "
                                + "since the last frame was handed to the card): mean %.3f ms, within 0.1 ms %.1f %%, within 0.25 ms %.1f %%, within 0.5 ms %.1f %%, 99%% %.3f, longest %.3f; "
                                + "a craft at 5,000 blocks a second drawn %.2f blocks off its even pace a frame on average, %.2f at 99%%",
                        p.name, p.outMean, within(p.out, p.outN, 0, 0.1), out025, within(p.out, p.outN, 0, 0.5), pct(outs, 99), outs[outs.length - 1], 5 * p.outMean, 5 * pct(outs, 99)));
            }
        }
        System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": the game's motion steps (" + clockName(p.clock) + "): " + spread(p.motion, n, target));
        TreeMap<Float, Integer> stepCounts = new TreeMap<>();
        int whole = 0;
        for (int i = 0; i < n; i++) {
            stepCounts.merge(Math.round(p.motion[i] / 1e4) / 100f, 1, Integer::sum);
            if (Math.abs(p.motion[i] - Math.round(p.motion[i] / 1e6) * 1_000_000L) < 1_000) whole++;
        }
        StringBuilder stepText = new StringBuilder();
        stepCounts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(6).forEach(e -> {
            if (stepText.length() > 0) stepText.append(", ");
            stepText.append(String.format(Locale.ROOT, "%.2f ms %d (%.1f %%)", e.getKey(), e.getValue(), 100.0 * e.getValue() / n));
        });
        double wholeShare = (double) whole / n;
        double startOff = 0, leadSum = 0;
        int startN = 0;
        for (int i = 0; i < n; i++) {
            leadSum += p.leads[i];
            if (p.starts[i] >= 0) { startOff += Math.abs(p.motion[i] - p.starts[i]); startN++; }
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch %s: motion steps most often: %s; whole milliseconds %.1f %% of them; against the time from one frame's start to "
                        + "the next off by %.3f ms on average; drawn %.3f ms ahead of its start on average, %.1f %% of frames at the time they were to be shown; "
                        + "frames that went by another clock than the turn's %d; the timer's step and the clock's apart in %d frames",
                p.name, stepText, 100 * wholeShare, startN == 0 ? Double.NaN : startOff / startN / 1e6, leadSum / n / 1e6, 100.0 * p.drawnShown / n, p.otherWay, p.mismatched));
        System.out.println(String.format(Locale.ROOT,
                "COSMOS_SMOKE: pacewatch %s: drawing alone median %.3f ms, 90%% %.3f, 99%% %.3f, longest %.3f; after the drawing (swap, cap, ticks) median %.3f ms, 1%% %.3f, 99%% %.3f, longest %.3f",
                p.name, pct(drawSorted, 50), pct(drawSorted, 90), pct(drawSorted, 99), drawSorted[n - 1], pct(gapSorted, 50), pct(gapSorted, 1), pct(gapSorted, 99), gapSorted[n - 1]));
        double renderCore = p.cpu / (double) p.wall;
        double gameCores = p.processCpu >= 0 ? p.processCpu / (double) p.wall : Double.NaN;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch %s: processor: the render thread %.1f %% of a core, the whole game %.2f cores (%.1f %% of all %d threads)",
                p.name, 100 * renderCore, gameCores, 100 * gameCores / Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().availableProcessors()));
        long waited = p.paced - p.overdue;
        double sleptMs = p.sleptNanos / 1e6, spunMs = p.spunNanos / 1e6;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch %s: the even cap paced %d frames (%d swaps held; %d told the watcher; %d already past their time, %d let go over 0.5 ms late); "
                        + "a frame waited for slept %.3f ms and spun %.3f ms on average (spinning: %.1f %% of a core); the timer set to wake %.3f ms early, its last wakes late by %.3f ms (middle), %.3f ms (97 in 100)",
                p.name, p.paced, p.held, p.evenN, p.overdue, p.late, waited > 0 ? sleptMs / waited : 0, waited > 0 ? spunMs / waited : 0, 100 * spunMs / 1e3 / seconds,
                p.last.early() / 1e6, p.last.wakeMedian() / 1e6, p.last.wake97() / 1e6));
        double top = Math.max(12, 2 * target);
        int bins = (int) Math.ceil(top / 0.25) + 1;
        int[] counts = new int[bins];
        for (double v : ms) counts[Math.min(bins - 1, (int) (v / 0.25))]++;
        StringBuilder hist = new StringBuilder();
        for (int b = 0; b < bins; b++) {
            if (counts[b] == 0) continue;
            if (hist.length() > 0) hist.append(", ");
            hist.append(b == bins - 1 ? String.format(Locale.ROOT, "%.0f+", top) : String.format(Locale.ROOT, "%.2f", b * 0.25)).append(": ").append(counts[b]);
        }
        System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": drawing start to drawing start in quarter milliseconds (from): " + hist);
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Long.compare(p.intervals[b], p.intervals[a]));
        StringBuilder worst = new StringBuilder();
        for (int k = 0; k < Math.min(5, n); k++) {
            int i = order[k];
            if (k > 0) worst.append("; ");
            worst.append(String.format(Locale.ROOT, "frame %d %.2f ms (drawing %.2f, after it %.2f%s%s)", i, ms[i], drawMs[i], gapMs[i], p.ticked[i] ? ", a tick before it" : "", p.collected[i] ? ", GC" : ""));
        }
        System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": longest: " + worst);
        int over8 = 0, over16 = 0, collectedFrames = 0;
        for (int i = 0; i < n; i++) {
            if (p.collected[i]) collectedFrames++;
            if (ms[i] > 8) over8++;
            if (ms[i] > 1000.0 / 60) over16++;
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: pacewatch %s: frames over 8 ms %d (%.1f a second), over 16.7 ms %d; garbage collections in its turns %d taking %d ms in all, %d frames with one in them",
                p.name, over8, over8 / seconds, over16, p.gcCount, p.gcTime, collectedFrames));
        System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": drawing starts, 24 in a row from the middle (ms): " + run(p.intervals, n));
        if (p.capped() && p.calledN >= 24) System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": handed to the card, 24 in a row from the middle (ms): " + run(p.called, p.calledN));
        System.out.println("COSMOS_SMOKE: pacewatch " + p.name + ": motion steps, 24 in a row from the middle (ms): " + run(p.motion, n));
        SUMMARY.add(String.format(Locale.ROOT, "%s: %.0f a second; handed to the card within 0.25 ms of %.2f: %.0f %% (the swap's return %.0f %%); "
                        + "motion and showing out of step by under 0.25 ms as the clock moved: %.0f %% of frames (mean %.3f ms), with a perfect clock at each frame's start %.0f %% "
                        + "(mean %.3f ms); motion steps against each frame's start off by %.3f ms on average, whole ms %.0f %%; delay median %.2f ms; drawing starts within 0.5 ms: %.0f %%; "
                        + "over 8 ms %.1f a second; render thread %.0f %% of a core, game %.2f cores%s",
                p.name, p.frames / seconds, target, within(p.called, p.calledN, target, 0.25), within(p.shown, p.shownN, target, 0.25),
                out025, p.outMean, change025, changeMean, startN == 0 ? Double.NaN : startOff / startN / 1e6, 100 * wholeShare, delayMedian, 100.0 * within05 / n, over8 / seconds,
                100 * renderCore, gameCores,
                p.even() ? String.format(Locale.ROOT, "; even cap spun %.3f ms a frame, %d of %d let go late", waited > 0 ? spunMs / waited : 0, p.late, waited) : ""));
        if (p.even()) {
            CosmosClientSmoke.require(p.paced >= 0.9 * p.frames, "pacewatch " + p.name + ": the even cap must pace (nearly) every frame: " + p.paced + " of " + p.frames);
            CosmosClientSmoke.require(p.late <= 0.1 * Math.max(1, waited), "pacewatch " + p.name + ": the even cap must let 9 in 10 frames go within 0.5 ms of their time: " + p.late + " of " + waited + " late");
            if (p.mode == HELD) CosmosClientSmoke.require(p.held >= 0.9 * p.frames, "pacewatch " + p.name + ": the even cap must hold (nearly) every frame's swap: " + p.held + " of " + p.frames);
            else CosmosClientSmoke.require(p.held == 0, "pacewatch " + p.name + ": waiting after the swap, the even cap must hold no swap: it held " + p.held);
        } else {
            CosmosClientSmoke.require(p.paced == 0, "pacewatch " + p.name + ": with the even cap off (or no cap) it must pace nothing: it paced " + p.paced);
        }
        CosmosClientSmoke.require(p.otherWay == 0, "pacewatch " + p.name + ": every frame timed must go by the turn's clock (" + p.clock + "): " + p.otherWay + " did not");
        CosmosClientSmoke.require(p.mismatched == 0, "pacewatch " + p.name + ": the timer's own step must be the clock's: apart in " + p.mismatched + " frames");
        if (p.fine()) CosmosClientSmoke.require(wholeShare < 0.2, "pacewatch " + p.name + ": the fine clock's steps must not be whole milliseconds: " + 100 * wholeShare + " % were");
        else CosmosClientSmoke.require(whole == n, "pacewatch " + p.name + ": Minecraft's clock's steps must be whole milliseconds: " + whole + " of " + n);
        if (p.mode == HELD && p.clock == FineMotionClock.Way.SHOWN)
            CosmosClientSmoke.require(p.drawnShown >= 0.9 * n, "pacewatch " + p.name + ": with the swap held, nine in ten frames must be drawn at the time they are shown: " + p.drawnShown + " of " + n);
        if (p.clock != FineMotionClock.Way.SHOWN)
            CosmosClientSmoke.require(p.drawnShown == 0, "pacewatch " + p.name + ": by " + p.clock + " no frame may be drawn at the time it is shown: " + p.drawnShown);
    }

    private static String clockName(FineMotionClock.Way clock) {
        return switch (clock) {
            case WHOLE_MS -> "Minecraft's clock, whole milliseconds";
            case FRAME_START -> "the fine clock at each frame's start";
            case SHOWN -> "the fine clock as made";
        };
    }

    private static String run(long[] nanos, int n) {
        StringBuilder run = new StringBuilder();
        for (int i = n / 2; i < Math.min(n, n / 2 + 24); i++) {
            if (run.length() > 0) run.append(' ');
            run.append(String.format(Locale.ROOT, "%.2f", nanos[i] / 1e6));
        }
        return run.toString();
    }

    private static double pct(double[] sorted, double percent) {
        int i = (int) Math.round(percent / 100 * (sorted.length - 1));
        return sorted[Math.max(0, Math.min(sorted.length - 1, i))];
    }

    static boolean walks() { return walkingNow; }

    private static void next() { step++; ticks = 0; sub = 0; System.out.println("COSMOS_SMOKE: pacewatch step " + step); }

    private PaceWatchSmoke() {}
}
