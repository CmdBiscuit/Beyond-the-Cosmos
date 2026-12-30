package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.TimeWarp;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;
import org.lwjgl.glfw.GLFW;

final class WarpSmoke {
    private static int step, ticks, clientTicks, pressed, changes;
    private static long deadline;
    private record Sample(long nanos, int tick, long gameTime, double angle, double radius, double speed, float tickRate) {}
    private static volatile Sample sample, from;
    private static int clientFrom;
    private static long clientFromNanos;
    private static final List<String> FAILURES = new ArrayList<>();
    private static Method keyPress;
    private static final double DECK_SPEED = 1_000;

    static boolean tick(Minecraft game) {
        ticks++;
        clientTicks++;
        CosmosClientSmoke.done();
        long now = System.nanoTime();
        switch (step) {
            case 0 -> {
                var earth = CelestialBodies.EARTH;
                double out = Math.max(earth.halfSize() * 1.2 + 2000, Gravity.mu(earth) / (DECK_SPEED * DECK_SPEED));
                if (RescaleSmoke.deckInOrbit(game, ticks, out)) next();
            }
            case 1 -> {
                if (measured(now, 2.5)) {
                    rates("at normal speed", 20);
                    normal = film("at normal speed");
                    next();
                }
            }
            case 2 -> {
                if (ticks <= 3) { press(game, GLFW.GLFW_KEY_PERIOD); deadline = now + 3_000_000_000L; break; }
                if (pressed == 0) {
                    if (TimeWarpClient.level() == TimeWarp.MOST) { pressed = 1; System.out.println("COSMOS_SMOKE: warp: four times in force " + ticks + " ticks after the first press: " + TimeWarpClient.state()); }
                    else if (now > deadline) { fail("four times must be in force within three seconds of asking: " + TimeWarpClient.state()); next(); }
                    break;
                }
                if (phase == 0) { CosmosClientSmoke.captureWithGui("warp-1-four-times.png"); changes = 0; }
                if (TimeWarpClient.level() != TimeWarp.MOST) changes++;
                if (measured(now, 5)) {
                    rates("at four times", 80);
                    round("at four times");
                    Film fast = film("at four times");
                    if (normal != null && fast.swing() > normal.swing() + 0.25) fail("at four times the craft must be drawn as steadily under the player as at normal speed: a swing of "
                            + fast.swing() + " against " + normal.swing());
                    if (normal != null && fast.perSecond() < normal.perSecond() * 0.5) fail("at four times the frames must come at least half as often as at normal speed: "
                            + fast.perSecond() + " a second against " + normal.perSecond());
                    boolean aboard = SableCrew.aboard(game.player);
                    System.out.println("COSMOS_SMOKE: warp: at four times the player's game has them " + (aboard ? "aboard the craft" : "NOT aboard any craft")
                            + "; the level was other than four times on " + changes + " of its ticks");
                    if (!aboard) fail("at four times the player must still be on the deck in their own game");
                    if (changes > 0) fail("in a steady orbit four times must stay in force: it was not on " + changes + " ticks");
                    next();
                }
            }
            case 3 -> {
                if (ticks == 1) game.setScreen(new OrbitMapScreen());
                if (ticks == 20) { press(game, GLFW.GLFW_KEY_COMMA); deadline = now + 3_000_000_000L; }
                if (ticks > 20 && pressed == 0) {
                    if (TimeWarpClient.level() == 3 && TimeWarpClient.state().asked() == 3) { pressed = 1; ticks = 100; CosmosClientSmoke.captureWithGui("warp-2-on-the-map.png"); }
                    else if (now > deadline) { fail("on the map , must take four times down to three: " + TimeWarpClient.state()); pressed = 1; ticks = 100; }
                }
                if (pressed == 1 && ticks == 140) { press(game, GLFW.GLFW_KEY_PERIOD); deadline = now + 3_000_000_000L; pressed = 2; }
                if (pressed == 2 && (TimeWarpClient.level() == TimeWarp.MOST || now > deadline)) {
                    System.out.println("COSMOS_SMOKE: warp on the map: , then . : " + TimeWarpClient.state());
                    if (TimeWarpClient.level() != TimeWarp.MOST) fail("on the map . must take three times back up to four: " + TimeWarpClient.state());
                    game.setScreen(null);
                    next();
                }
            }
            case 4 -> {
                if (ticks == 1) { press(game, GLFW.GLFW_KEY_SEMICOLON); deadline = now + 3_000_000_000L; break; }
                if (pressed == 0) {
                    if (TimeWarpClient.level() == 1) pressed = 1;
                    else if (now > deadline) { fail("normal speed must be back within three seconds of ;: " + TimeWarpClient.state()); next(); }
                    break;
                }
                if (measured(now, 2.5)) {
                    rates("back at normal speed", 20);
                    if (sample != null && Math.abs(sample.tickRate() - 20) > 0.01) fail("Minecraft's tick rate must be put back to 20: " + sample.tickRate());
                    next();
                }
            }
            case 5 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> send(player, 2_000));
                if (ticks >= 30 && ticks <= 32) { press(game, GLFW.GLFW_KEY_PERIOD); deadline = now + 5_000_000_000L; }
                if (ticks > 32 && held(now, 2, TimeWarp.SPEED, "at 2,000 blocks a second")) next();
            }
            case 6 -> {
                if (ticks == 1) { CosmosClientSmoke.server(player -> send(player, 3_000)); deadline = now + 5_000_000_000L; }
                if (ticks > 1 && held(now, 1, TimeWarp.SPEED, "at 3,000 blocks a second")) next();
            }
            case 7 -> {
                if (ticks == 1) { CosmosClientSmoke.server(player -> send(player, 900)); deadline = now + 8_000_000_000L; }
                if (ticks > 1 && held(now, TimeWarp.MOST, TimeWarp.NOTHING, "at 900 blocks a second")) next();
            }
            case 8 -> {
                if (ticks == 1) {
                    if (!hogging) { hogging = true; NeoForge.EVENT_BUS.addListener(WarpSmoke::hog); }
                    hog = true;
                    deadline = now + 16_000_000_000L;
                }
                if (pressed == 0 && ticks > 1 && held(now, 2, TimeWarp.BEHIND, "with every tick 17 ms longer")) {
                    pressed = 1; ticks = 100;
                    deadline = now + 4_000_000_000L;
                }
                if (pressed == 1 && ticks == 104) CosmosClientSmoke.captureWithGui("warp-3-cannot-keep-up.png");
                if (pressed == 1 && now > deadline) {
                    var state = TimeWarpClient.state();
                    System.out.println("COSMOS_SMOKE: warp four seconds on with every tick 17 ms longer: " + state);
                    if (state.level() != 2 || state.why() != TimeWarp.BEHIND) fail("with every tick 17 ms longer twice must stay in force: " + state);
                    hog = false;
                    press(game, GLFW.GLFW_KEY_PERIOD);
                    deadline = now + 4_000_000_000L;
                    pressed = 2;
                    break;
                }
                if (pressed == 2 && held(now, TimeWarp.MOST, TimeWarp.NOTHING, "asked again with the load gone")) next();
            }
            case 9 -> {
                if (ticks == 1) { press(game, GLFW.GLFW_KEY_SEMICOLON); deadline = now + 3_000_000_000L; break; }
                if (TimeWarpClient.level() == 1 || now > deadline) {
                    if (TimeWarpClient.level() != 1) fail("normal speed must be back at the end: " + TimeWarpClient.state());
                    System.out.println("COSMOS_SMOKE: warp: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Physics warp: " + String.join("; ", FAILURES));
                    return true;
                }
            }
            default -> { return true; }
        }
        return false;
    }
    private static void next() {
        step++; ticks = 0; pressed = 0; phase = 0; from = null; sample = null;
        System.out.println("COSMOS_SMOKE: warp step " + step);
    }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: warp FAILURE: " + what);
    }

    private static boolean measured(long now, double seconds) {
        switch (phase) {
            case 0 -> { sample = null; CosmosClientSmoke.server(WarpSmoke::look); phase = 1; }
            case 1 -> {
                if (sample == null) break;
                from = sample;
                sample = null;
                clientFrom = clientTicks;
                clientFromNanos = now;
                if (!filmSet) { filmSet = true; NeoForge.EVENT_BUS.addListener(WarpSmoke::frame); }
                synchronized (FRAMES) { FRAMES.clear(); }
                filming = true;
                phase = 2;
            }
            case 2 -> {
                if (now - clientFromNanos < seconds * 1.0E9) break;
                filming = false;
                CosmosClientSmoke.server(WarpSmoke::look);
                phase = 3;
            }
            default -> { return sample != null; }
        }
        return false;
    }
    private static int phase;

    private static final List<double[]> FRAMES = new ArrayList<>();
    private static volatile boolean filming;
    private static boolean filmSet;
    private static void frame(RenderFrameEvent.Post event) {
        if (!filming) return;
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null || RescaleSmoke.craft() == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double gap = Double.NaN;
        if (SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                && crafts.getSubLevel(RescaleSmoke.craft()) instanceof ClientSubLevel on) {
            var at = on.renderPose(partial).position();
            gap = game.player.getPosition(partial).distanceTo(new Vec3(at.x(), at.y(), at.z()));
        }
        synchronized (FRAMES) { FRAMES.add(new double[] {System.nanoTime(), gap}); }
    }
    private record Film(int frames, double perSecond, double longest, double nearest, double farthest, int unseen) {
        double swing() { return farthest - nearest; }
    }
    private static Film film(String when) {
        double longest = 0, nearest = Double.MAX_VALUE, farthest = 0;
        int count, unseen = 0;
        double seconds;
        synchronized (FRAMES) {
            count = FRAMES.size();
            seconds = count < 2 ? 0 : (FRAMES.get(count - 1)[0] - FRAMES.get(0)[0]) / 1.0E9;
            for (int i = 0; i < count; i++) {
                if (i > 0) longest = Math.max(longest, (FRAMES.get(i)[0] - FRAMES.get(i - 1)[0]) / 1.0E6);
                double gap = FRAMES.get(i)[1];
                if (!Double.isFinite(gap)) { unseen++; continue; }
                nearest = Math.min(nearest, gap);
                farthest = Math.max(farthest, gap);
            }
        }
        var film = new Film(count, seconds <= 0 ? 0 : (count - 1) / seconds, longest, nearest, farthest, unseen);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: warp %s: %d frames, %.0f a second, the longest %.1f ms; the craft drawn %.3f to %.3f blocks from the player (a swing of %.3f; not drawn on %d)",
                when, film.frames(), film.perSecond(), film.longest(), film.nearest(), film.farthest(), film.swing(), film.unseen()));
        if (film.frames() < 20 || film.unseen() > 0) fail(when + " the craft must be drawn on every frame: " + film);
        return film;
    }
    private static Film normal;
    private static void rates(String when, double wanted) {
        double seconds = (sample.nanos() - from.nanos()) / 1.0E9, server = (sample.tick() - from.tick()) / seconds;
        double client = (clientTicks - clientFrom) / ((System.nanoTime() - clientFromNanos) / 1.0E9);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: warp %s: the server ticked %.1f times a second (%d ticks in %.2f s, its tick rate %.0f), the player's game %.1f; wanted %.0f",
                when, server, sample.tick() - from.tick(), seconds, sample.tickRate(), client, wanted));
        if (Math.abs(server / wanted - 1) > 0.1) fail(when + " the server must tick " + wanted + " times a second: " + String.format(Locale.ROOT, "%.1f", server));
        if (Math.abs(client / wanted - 1) > 0.12) fail(when + " the player's game must tick " + wanted + " times a second: " + String.format(Locale.ROOT, "%.1f", client));
    }
    private static void round(String when) {
        double radius = RescaleSmoke.radius(), rate = Math.sqrt(Gravity.mu(CelestialBodies.EARTH) / (radius * radius * radius));
        double turned = Math.abs(sample.angle() - from.angle());
        if (turned > Math.PI) turned = 2 * Math.PI - turned;
        double expected = rate * (sample.gameTime() - from.gameTime()) / 20.0;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: warp %s: in %d ticks of the game the craft went %.4f radians round Earth (%.4f by its speed), %.0f blocks from its middle (its orbit %.0f)",
                when, sample.gameTime() - from.gameTime(), turned, expected, sample.radius(), radius));
        if (Math.abs(turned / expected - 1) > 0.03) fail(when + " the craft must go round as far as its speed takes it: " + turned + " against " + expected);
        if (Math.abs(sample.radius() / radius - 1) > 0.01) fail(when + " the craft must keep its height: " + sample.radius() + " against " + radius);
    }
    private static boolean held(long now, int level, int why, String when) {
        var state = TimeWarpClient.state();
        boolean right = state.level() == level && state.asked() == TimeWarp.MOST && state.why() == why;
        if (!right && now < deadline) return false;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: warp %s: %dx in force, %dx asked, why %d (the fastest player %.0f blocks a second by the server, the game keeps up with %dx)",
                when, state.level(), state.asked(), state.why(), TimeWarp.fastest(), TimeWarp.held()));
        if (!right) fail(when + " the warp in force must be " + level + "x, why " + why + ": " + state);
        return true;
    }
    private static volatile boolean hog;
    private static boolean hogging;
    private static void hog(ServerTickEvent.Pre event) {
        if (!hog) return;
        long until = System.nanoTime() + 17_000_000L;
        while (System.nanoTime() < until) Thread.onSpinWait();
    }

    private static ServerSubLevel craftOf(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
        return crafts == null || RescaleSmoke.craft() == null ? null : crafts.getSubLevel(RescaleSmoke.craft()) instanceof ServerSubLevel found && !found.isRemoved() ? found : null;
    }
    private static void look(ServerPlayer player) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must still be in space");
        var p = sub.logicalPose().position();
        var v = RigidBodyHandle.of(sub).getLinearVelocity(new Vector3d());
        sample = new Sample(System.nanoTime(), player.server.getTickCount(), player.serverLevel().getGameTime(), Math.atan2(p.z(), p.x()),
                Math.sqrt(p.x() * p.x() + p.y() * p.y() + p.z() * p.z()), v.length(), player.server.tickRateManager().tickrate());
    }
    private static void send(ServerPlayer player, double speed) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to be sent along at " + speed);
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        Vector3d wanted = v.length() < 1 ? new Vector3d(speed, 0, 0) : new Vector3d(v).normalize().mul(speed);
        handle.addLinearAndAngularVelocity(wanted.sub(v), new Vector3d());
    }
    private static void press(Minecraft game, int key) {
        int held = key == GLFW.GLFW_KEY_PERIOD || key == GLFW.GLFW_KEY_COMMA ? GLFW.GLFW_MOD_ALT : 0;
        try {
            if (keyPress == null) {
                keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, int.class, int.class, int.class);
                keyPress.setAccessible(true);
            }
            keyPress.invoke(game.keyboardHandler, game.getWindow().getWindow(), key, GLFW.glfwGetKeyScancode(key), GLFW.GLFW_PRESS, held);
            keyPress.invoke(game.keyboardHandler, game.getWindow().getWindow(), key, GLFW.glfwGetKeyScancode(key), GLFW.GLFW_RELEASE, held);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not press a key as the keyboard does", e);
        }
    }

    private WarpSmoke() {}
}
