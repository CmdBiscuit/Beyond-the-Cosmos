package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.space.CalmSky;
import com.beyondthecosmos.client.space.MarsDimensionEffects;
import com.beyondthecosmos.client.space.MoonDimensionEffects;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

final class CalmSmoke {
    private static int step, ticks, phase;
    private static long deadline;
    private static volatile DoubleSupplier measured;
    private static final List<double[]> FRAMES = new ArrayList<>();
    private static final List<String> FAILURES = new ArrayList<>();
    private static boolean listening;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        long now = System.nanoTime();
        var state = TimeWarpClient.state();
        if (!listening) { listening = true; NeoForge.EVENT_BUS.addListener(CalmSmoke::frame); }
        switch (step) {
            case 0 -> {
                if (ticks == 1) { CosmosClientSmoke.server(player -> player.server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(true, player.server)); break; }
                if (ticks == 20) { TimeWarpClient.ask(1, 4); deadline = now + 5_000_000_000L; }
                if (ticks > 20 && phase == 0 && (state.rails() == 4 || now > deadline)) {
                    if (state.rails() != 4) { fail("100 times must run on the ground: " + state); return finish(game); }
                    phase = 1; ticks = 100;
                }
                if (phase == 1 && ticks == 160) {
                    System.out.println("COSMOS_SMOKE: calm: on Earth at 100 times the picture is calmed by " + CalmSky.amount());
                    if (CalmSky.amount() != 0) fail("at 100 times Earth's sky is good to watch and must be as ever: calmed by " + CalmSky.amount());
                    next();
                }
            }
            case 1 -> {
                if (ticks == 1) { TimeWarpClient.ask(1, 6); deadline = now + 5_000_000_000L; break; }
                if (phase == 0 && (state.rails() == 6 || now > deadline)) {
                    if (state.rails() != 6) { fail("10,000 times must run on the ground: " + state); return finish(game); }
                    phase = 1; ticks = 100;
                }
                if (phase == 1 && ticks == 140) measure(() -> game.level.getSkyDarken(game.getTimer().getGameTimeDeltaPartialTick(false)));
                if (phase == 1 && ticks == 170) CosmosClientSmoke.captureWithGui("calm-1-earth-ten-thousand-times.png");
                if (phase == 1 && ticks == 200) {
                    judge("Earth's sky light at 10,000 times", 0.03);
                    measure(() -> {
                        var sky = game.level.getSkyColor(game.gameRenderer.getMainCamera().getPosition(), game.getTimer().getGameTimeDeltaPartialTick(false));
                        return (sky.x + sky.y + sky.z) / 3;
                    });
                }
                if (phase == 1 && ticks == 240) {
                    judge("Earth's sky colour at 10,000 times", 0.03);
                    measure(() -> { float[] fog = RenderSystem.getShaderFogColor(); return (fog[0] + fog[1] + fog[2]) / 3; });
                }
                if (phase == 1 && ticks == 280) {
                    judge("Earth's fog at 10,000 times", 0.05);
                    if (CalmSky.amount() < 0.98f) fail("at 10,000 times Earth's sky must be calmed all the way: " + CalmSky.amount());
                    next();
                }
            }
            case 2 -> {
                if (ticks == 1) { CosmosClientSmoke.server(player -> to(player, CelestialBodies.MARS_DIMENSION)); break; }
                if (phase == 0 && ticks > 5 && CosmosClientSmoke.ready(CelestialBodies.MARS_DIMENSION)) { phase = 1; ticks = 100; }
                CosmosClientSmoke.require(ticks < 900, "The player never got to Mars");
                if (phase == 1 && ticks == 200) {
                    if (state.rails() != 6) fail("on-rails warp must go on on Mars: " + state);
                    measure(() -> MarsDimensionEffects.daylight(game.level, game.getTimer().getGameTimeDeltaPartialTick(false)));
                }
                if (phase == 1 && ticks == 230) CosmosClientSmoke.captureWithGui("calm-2-mars-ten-thousand-times.png");
                if (phase == 1 && ticks == 260) { judge("Mars's daylight at 10,000 times", 0.03); next(); }
            }
            case 3 -> {
                if (ticks == 1) { CosmosClientSmoke.server(player -> to(player, CelestialBodies.MOON_DIMENSION)); TimeWarpClient.ask(1, 5); break; }
                if (phase == 0 && ticks > 5 && CosmosClientSmoke.ready(CelestialBodies.MOON_DIMENSION)) { phase = 1; ticks = 100; }
                CosmosClientSmoke.require(ticks < 900, "The player never got to the Moon");
                if (phase == 1 && ticks == 200) {
                    System.out.println("COSMOS_SMOKE: calm: on the Moon at 1,000 times the picture is calmed by " + CalmSky.amount() + ": " + state);
                    if (state.rails() != 5 || CalmSky.amount() != 0) fail("at 1,000 times the Moon's sky (a day is a month) must be as ever: calmed by " + CalmSky.amount() + ", " + state);
                    TimeWarpClient.ask(1, 7);
                }
                if (phase == 1 && ticks == 260) {
                    if (state.rails() != 7) fail("100,000 times must run on the Moon: " + state);
                    measure(() -> MoonDimensionEffects.daylight(game.level, game.getTimer().getGameTimeDeltaPartialTick(false)));
                }
                if (phase == 1 && ticks == 290) CosmosClientSmoke.captureWithGui("calm-3-moon-hundred-thousand-times.png");
                if (phase == 1 && ticks == 320) {
                    judge("the Moon's daylight at 100,000 times", 0.03);
                    if (CalmSky.amount() < 0.98f) fail("at 100,000 times the Moon's sky must be calmed all the way: " + CalmSky.amount());
                    next();
                }
            }
            case 4 -> {
                if (ticks == 1) { TimeWarpClient.ask(1, 0); break; }
                if (ticks == 60) {
                    System.out.println("COSMOS_SMOKE: calm: after the warp the picture is calmed by " + CalmSky.amount() + ": " + state);
                    if (state.rails() != 0 || CalmSky.amount() != 0) fail("after the warp nothing is calmed: " + CalmSky.amount() + ", " + state);
                    CosmosClientSmoke.server(player -> {
                        player.server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, player.server);
                        player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0);
                    });
                }
                if (ticks > 70 && CosmosClientSmoke.ready(Level.OVERWORLD)) return finish(game);
                CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
            }
            default -> { return true; }
        }
        return false;
    }
    private static boolean finish(Minecraft game) {
        measured = null;
        System.out.println("COSMOS_SMOKE: calm: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "A calm picture under fast warp: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next() {
        step++; ticks = 0; phase = 0; measured = null;
        System.out.println("COSMOS_SMOKE: calm step " + step);
    }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: calm FAILURE: " + what);
    }

    private static void measure(DoubleSupplier what) {
        synchronized (FRAMES) { FRAMES.clear(); }
        measured = what;
    }
    private static void frame(RenderFrameEvent.Post event) {
        var what = measured;
        var game = Minecraft.getInstance();
        if (what == null || game.level == null || game.player == null) return;
        double value;
        try { value = what.getAsDouble(); } catch (RuntimeException gone) { return; }
        synchronized (FRAMES) { if (FRAMES.size() < 20_000) FRAMES.add(new double[] {value, CalmSky.amount()}); }
    }
    private static void judge(String what, double most) {
        List<double[]> frames;
        synchronized (FRAMES) { frames = new ArrayList<>(FRAMES); }
        measured = null;
        if (frames.size() < 30) { fail(what + ": only " + frames.size() + " frames were measured"); return; }
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE, calm = 1;
        for (double[] frame : frames) { low = Math.min(low, frame[0]); high = Math.max(high, frame[0]); calm = Math.min(calm, frame[1]); }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: calm: %s: %.4f to %.4f over %d frames (calmed by %.3f at the least)", what, low, high, frames.size(), calm));
        if (high - low > most) fail(what + " must hold steady: it went from " + low + " to " + high + " over " + frames.size() + " frames");
    }

    private static void to(ServerPlayer player, ResourceKey<Level> world) {
        var level = player.server.getLevel(world);
        level.getChunk(0, 0);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 8, 8);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(level, 8.5, ground + 12, 8.5, 0, 0);
    }

    private CalmSmoke() {}
}
