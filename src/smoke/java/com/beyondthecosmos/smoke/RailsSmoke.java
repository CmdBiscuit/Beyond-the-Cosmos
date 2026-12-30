package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.TimeWarp;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

final class RailsSmoke {
    private static int step, ticks, pressed;
    private static long deadline;
    private record Sample(long nanos, int tick, long gameTime, double ahead, double dayTime, double rate, float tickRate, double moonAngle, double saved) {}
    private static volatile Sample sample;
    private static Sample from;
    private static int phase;
    private static long measureFrom;
    private static final List<String> FAILURES = new ArrayList<>();
    private static Method keyPress;
    private static double mostOff, lastFrame = Double.NaN, lastDrawn, smallestStep, largestStep, uneven;
    private static int frames, backward;
    private static volatile boolean filming;
    private static boolean filmSet;
    private static double stoppedAt = Double.NaN;
    private static Vec3 home;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        long now = System.nanoTime();
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    home = game.player.position();
                    CosmosClientSmoke.server(player -> player.server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(true, player.server));
                }
                if (ticks > 40 && measured(now, 2)) {
                    report("at normal speed");
                    if (sample.ahead() != from.ahead() || sample.rate() != 1) fail("at normal speed the space clock must stay as far ahead as it is: " + from.ahead() + " then " + sample.ahead());
                    next();
                }
            }
            case 1 -> {
                if (ticks <= 5) { press(game, GLFW.GLFW_KEY_PERIOD, 0); deadline = now + 3_000_000_000L; break; }
                if (pressed == 0) {
                    var state = TimeWarpClient.state();
                    if (state.rails() == 5 && state.askedRails() == 5) { pressed = 1; ticks = 100; System.out.println("COSMOS_SMOKE: rails: 1,000 times in force: " + state); }
                    else if (now > deadline) { fail("1,000 times must be in force within three seconds of asking: " + state); next(); }
                    break;
                }
                if (ticks == 125) CosmosClientSmoke.captureWithGui("rails-1-thousand-times.png");
                if (ticks > 130 && measured(now, 4)) {
                    report("at 1,000 times");
                    running("at 1,000 times", 1_000);
                    next();
                }
            }
            case 2 -> {
                if (ticks == 1) { press(game, GLFW.GLFW_KEY_SEMICOLON, 0); stoppedAt = 0; break; }
                if (ticks < 40) { stoppedAt = Math.max(stoppedAt, SpaceTime.ahead()); break; }
                if (measured(now, 2)) {
                    report("stopped");
                    if (stoppedAt > sample.ahead()) fail("as the warp ends the player's game must not count past where the server stops: " + stoppedAt + " against " + sample.ahead());
                    var state = TimeWarpClient.state();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rails stopped: the game's space clock %.0f ahead, the server's %.0f, kept in the save %.0f (and the test shift %d); %s",
                            SpaceTime.ahead(), sample.ahead(), sample.saved(), SpaceTime.TEST, state));
                    if (sample.ahead() != from.ahead() || sample.rate() != 1) fail("stopped, the space clock must stay where it is: " + from.ahead() + " then " + sample.ahead());
                    if (SpaceTime.ahead() != sample.ahead()) fail("stopped, the player's game must have the space clock where the server has it: " + SpaceTime.ahead() + " against " + sample.ahead());
                    if (sample.saved() + SpaceTime.TEST != sample.ahead() || sample.saved() < 999 * 60) fail("what the space clock is ahead must be kept in the save: " + sample.saved());
                    if (state.rails() != 0 || state.askedRails() != 0) fail("; must end on-rails warp: " + state);
                    if (sample.tickRate() != 20) fail("on-rails warp must leave the game's tick rate alone: " + sample.tickRate());
                    next();
                }
            }
            case 3 -> {
                if (ticks == 1) { press(game, GLFW.GLFW_KEY_PERIOD, GLFW.GLFW_MOD_ALT); deadline = now + 3_000_000_000L; break; }
                var state = TimeWarpClient.state();
                if (pressed == 0 && (state.level() == 2 && state.rails() == 0 || now > deadline)) {
                    System.out.println("COSMOS_SMOKE: rails: Alt and . on the ground: " + state);
                    if (state.level() != 2 || state.rails() != 0) fail("Alt and . must give physics warp on the ground: " + state);
                    press(game, GLFW.GLFW_KEY_SEMICOLON, 0);
                    pressed = 1; deadline = now + 3_000_000_000L;
                    break;
                }
                if (pressed == 1 && (state.level() == 1 || now > deadline)) {
                    if (state.level() != 1) fail("; must end physics warp: " + state);
                    next();
                }
            }
            case 4 -> {
                if (ticks <= 7) { press(game, GLFW.GLFW_KEY_PERIOD, 0); deadline = now + 3_000_000_000L; break; }
                if (pressed == 0) {
                    var state = TimeWarpClient.state();
                    if (state.rails() == TimeWarp.MOST_RAILS) { pressed = 1; ticks = 100; }
                    else if (now > deadline) { fail("100,000 times must be in force within three seconds of asking: " + state); next(); }
                    break;
                }
                if (ticks == 125) CosmosClientSmoke.captureWithGui("rails-2-hundred-thousand-times.png");
                if (ticks > 130 && pressed == 1 && measured(now, 3)) {
                    report("at 100,000 times");
                    running("at 100,000 times", 100_000);
                    CosmosClientSmoke.server(RailsSmoke::toSpace);
                    pressed = 2; ticks = 200;
                    break;
                }
                if (pressed == 2 && ticks == 300) {
                    var state = TimeWarpClient.state();
                    boolean on = state.rails() == TimeWarp.MOST_RAILS && CosmosClientSmoke.ready(CelestialBodies.SPACE);
                    System.out.println("COSMOS_SMOKE: rails: hovering out in space: " + state + ", the game's clock running " + SpaceTime.rate() + " times");
                    if (!on) fail("on-rails warp must go on for a player hovering out in space: " + state);
                    press(game, GLFW.GLFW_KEY_SEMICOLON, 0);
                    pressed = 3; ticks = 200;
                }
                if (pressed == 3 && ticks == 230) {
                    if (SpaceTime.rate() != 1 || TimeWarpClient.state().rails() != 0) fail("; must end the warp out in space too: " + TimeWarpClient.state() + ", the clock running " + SpaceTime.rate());
                    CosmosClientSmoke.server(RailsSmoke::home);
                }
                if (pressed == 3 && ticks > 240 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    CosmosClientSmoke.server(player -> player.teleportTo(player.server.overworld(), home.x, CelestialBodies.EARTH.exitAltitude() - 300, home.z, player.getYRot(), player.getXRot()));
                    pressed = 4; ticks = 400;
                    break;
                }
                if (pressed == 4 && ticks == 420) TimeWarpClient.ask(1, 5);
                if (pressed == 4 && ticks == 460) {
                    var state = TimeWarpClient.state();
                    System.out.println("COSMOS_SMOKE: rails: 300 blocks under Earth's edge of space, 1,000 times asked: " + state);
                    if (state.rails() != 0 || state.askedRails() != 5 || state.railsWhy() != TimeWarp.EDGE) fail("close under a world's edge of space on-rails warp must wait, and say why: " + state);
                    CosmosClientSmoke.captureWithGui("rails-3-at-the-edge.png");
                    CosmosClientSmoke.server(RailsSmoke::home);
                }
                if (pressed == 4 && ticks == 520) {
                    var state = TimeWarpClient.state();
                    System.out.println("COSMOS_SMOKE: rails: back down: " + state);
                    if (state.rails() != 5) fail("back down from the edge the warp asked for must run: " + state);
                    TimeWarpClient.ask(1, 0);
                }
                if (pressed == 4 && ticks == 560) {
                    if (SpaceTime.rate() != 1 || TimeWarpClient.state().rails() != 0) fail("the warp must end when asked: " + TimeWarpClient.state());
                    System.out.println("COSMOS_SMOKE: rails: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "On-rails warp: " + String.join("; ", FAILURES));
                    return true;
                }
                CosmosClientSmoke.require(ticks < 900, "The player never came back from space");
            }
            default -> { return true; }
        }
        if (phase == 2 && from != null && from.rate() > 1 && game.level != null) {
            double line = from.ahead() + (from.rate() - 1) * (game.level.getGameTime() - from.gameTime());
            mostOff = Math.max(mostOff, Math.abs(SpaceTime.ahead() - line));
        }
        return false;
    }
    private static void next() {
        step++; ticks = 0; pressed = 0; phase = 0; from = null; sample = null;
        System.out.println("COSMOS_SMOKE: rails step " + step);
    }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: rails FAILURE: " + what);
    }

    private static boolean measured(long now, double seconds) {
        switch (phase) {
            case 0 -> { sample = null; CosmosClientSmoke.server(RailsSmoke::look); phase = 1; }
            case 1 -> {
                if (sample == null) break;
                from = sample;
                sample = null;
                measureFrom = now;
                mostOff = 0; frames = 0; backward = 0; lastFrame = Double.NaN; smallestStep = Double.MAX_VALUE; largestStep = 0; uneven = 0;
                if (!filmSet) { filmSet = true; NeoForge.EVENT_BUS.addListener(RailsSmoke::frame); }
                filming = true;
                phase = 2;
            }
            case 2 -> {
                if (now - measureFrom < seconds * 1.0E9) break;
                filming = false;
                CosmosClientSmoke.server(RailsSmoke::look);
                phase = 3;
            }
            default -> { return sample != null; }
        }
        return false;
    }
    private static void frame(RenderFrameEvent.Post event) {
        var game = Minecraft.getInstance();
        if (!filming || game.level == null) return;
        double drawn = game.level.getGameTime() + (double) event.getPartialTick().getGameTimeDeltaPartialTick(false), clock = SpaceTime.at(drawn);
        if (!Double.isNaN(lastFrame)) {
            double step = clock - lastFrame, game1 = drawn - lastDrawn;
            if (step < 0 && game1 >= 0) backward++;
            uneven = Math.max(uneven, Math.abs(step - SpaceTime.rate() * game1));
            smallestStep = Math.min(smallestStep, step);
            largestStep = Math.max(largestStep, step);
        }
        lastFrame = clock;
        lastDrawn = drawn;
        frames++;
    }
    private static void report(String when) {
        double seconds = (sample.nanos() - from.nanos()) / 1.0E9;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rails %s: %d ticks of the game in %.2f s (%.1f a second, tick rate %.0f); the space clock's lead %.0f -> %.0f, the day %.2f -> %.2f,"
                        + " the Moon %.4f radians round; in the player's game the lead at most %.1f off the server's at a tick, %d frames, the space clock %.1f to %.1f on a frame, back on %d, at most %.3f off its rate times the game's own step",
                when, sample.gameTime() - from.gameTime(), seconds, (sample.tick() - from.tick()) / seconds, sample.tickRate(), from.ahead(), sample.ahead(), from.dayTime(), sample.dayTime(),
                turned(), mostOff, frames, frames > 1 ? smallestStep : 0, largestStep, backward, uneven));
    }
    private static double turned() {
        double turned = Math.abs(sample.moonAngle() - from.moonAngle());
        return turned > Math.PI ? 2 * Math.PI - turned : turned;
    }
    private static void running(String when, int rate) {
        long ticked = sample.gameTime() - from.gameTime();
        double seconds = (sample.nanos() - from.nanos()) / 1.0E9, pace = (sample.tick() - from.tick()) / seconds;
        if (Math.abs(pace / 20 - 1) > 0.1 || sample.tickRate() != 20) fail(when + " the game must still tick 20 times a second: " + pace + " (tick rate " + sample.tickRate() + ")");
        if (sample.rate() != rate || from.rate() != rate) fail(when + " the server's clock must run " + rate + " times: " + from.rate() + ", " + sample.rate());
        if (sample.ahead() - from.ahead() != (double) (rate - 1) * ticked) fail(when + " the space clock must gain " + (rate - 1) + " ticks a tick: "
                + (sample.ahead() - from.ahead()) + " in " + ticked + " ticks");
        double day = (double) rate * ticked * CelestialBodies.DAY_RATE;
        if (Math.abs(sample.dayTime() - from.dayTime() - day) > 0.01 + 1.0E-6 * day) fail(when + " the day must go on " + rate + " ticks' worth a tick: " + (sample.dayTime() - from.dayTime()) + " in " + ticked + " ticks, against " + day);
        double expected = 2 * Math.PI * ((double) rate * ticked) / CelestialBodies.moonMonth();
        expected -= 2 * Math.PI * Math.floor(expected / (2 * Math.PI));
        if (expected > Math.PI) expected = 2 * Math.PI - expected;
        if (Math.abs(turned() - expected) > 0.01) fail(when + " the Moon must go round as far as the space clock says: " + turned() + " radians against " + expected);
        if (mostOff > 0.5) fail(when + " the player's game must have the space clock where the server has it at every tick: " + mostOff + " ticks off");
        if (backward > 0) fail(when + " the space clock must never go back from one frame to the next: it did on " + backward + " of " + frames);
        if (frames < 20 || largestStep > 4.0 * rate) fail(when + " the space clock must go on evenly from frame to frame: " + largestStep + " at the most over " + frames + " frames");
        if (uneven > 1.0E-3 * rate) fail(when + " from frame to frame the space clock must go " + rate + " times as far as the game's own: " + uneven + " ticks off at the most");
    }

    private static void look(ServerPlayer player) {
        var server = player.server;
        var overworld = server.overworld();
        double time = overworld.getGameTime() + 1;
        Vec3 moon = CelestialBodies.MOON.center(time).subtract(CelestialBodies.EARTH.center(time));
        sample = new Sample(System.nanoTime(), server.getTickCount(), overworld.getGameTime() + 1, SpaceTime.ahead(), CelestialBodies.exactDayTime(overworld) + CelestialBodies.dayPerTick(overworld), SpaceTime.rate(),
                server.tickRateManager().tickrate(), Math.atan2(moon.z, moon.x), SpaceTime.saved(server));
    }
    private static void toSpace(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        player.teleportTo(space, CelestialBodies.EARTH.halfSize() * 1.6, 0, 0, player.getYRot(), player.getXRot());
    }
    private static void home(ServerPlayer player) {
        player.teleportTo(player.server.overworld(), home.x, home.y, home.z, player.getYRot(), player.getXRot());
    }
    private static void press(Minecraft game, int key, int modifiers) {
        try {
            if (keyPress == null) {
                keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, int.class, int.class, int.class);
                keyPress.setAccessible(true);
            }
            keyPress.invoke(game.keyboardHandler, game.getWindow().getWindow(), key, GLFW.glfwGetKeyScancode(key), GLFW.GLFW_PRESS, modifiers);
            keyPress.invoke(game.keyboardHandler, game.getWindow().getWindow(), key, GLFW.glfwGetKeyScancode(key), GLFW.GLFW_RELEASE, modifiers);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not press a key as the keyboard does", e);
        }
    }

    private RailsSmoke() {}
}
