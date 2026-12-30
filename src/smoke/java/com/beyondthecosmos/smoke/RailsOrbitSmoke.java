package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.space.SpaceShiftClient;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.Rail;
import com.beyondthecosmos.space.Rails;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.TimeWarp;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3d;
import org.lwjgl.glfw.GLFW;

final class RailsOrbitSmoke {
    private static int step, ticks, pressed;
    private static long deadline;
    private record Sample(long nanos, long gameTime, double spaceTime, String slot, boolean railed, Vec3 place, Vec3 velocity, double localSpeed, int railsLevel) {}
    private static volatile Sample sample;
    private static Sample before, from;
    private static final List<Sample> RUN = new ArrayList<>();
    private static final List<String> FAILURES = new ArrayList<>();
    private static Method keyPress;
    private static int notAboard, frames;
    private static double lastAngle = Double.NaN, lastDrawn, uneven;
    private static volatile boolean filming;
    private static boolean filmSet;
    private static long askedAt;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        long now = System.nanoTime();
        var state = TimeWarpClient.state();
        trace(game);
        switch (step) {
            case 0 -> {
                if (RescaleSmoke.deckInOrbit(game, ticks)) next();
            }
            case 1 -> {
                if (ticks == 20) { sample = null; CosmosClientSmoke.server(RailsOrbitSmoke::look); }
                if (ticks > 20 && before == null && sample != null) {
                    before = sample;
                    System.out.println("COSMOS_SMOKE: railsorbit before: " + line(before) + String.format(Locale.ROOT, "; once round at that height %.0f ticks", Rail.round(before.place(), before.spaceTime())));
                    ticks = 100;
                }
                if (before == null) break;
                if (ticks > 100 && ticks <= 104) { press(game, GLFW.GLFW_KEY_PERIOD); askedAt = now; deadline = now + 25_000_000_000L; break; }
                if (ticks > 104 && (state.rails() == 4 || now > deadline)) {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsorbit: 100 times in force %.1f s after asking: %s", (now - askedAt) / 1.0E9, state));
                    if (state.rails() != 4) fail("100 times must be in force within 25 seconds of asking aboard a craft in a low orbit: " + state);
                    next();
                }
            }
            case 2 -> {
                if (ticks == 1) {
                    RUN.clear(); notAboard = 0; frames = 0; uneven = 0; lastAngle = Double.NaN;
                    if (!filmSet) { filmSet = true; NeoForge.EVENT_BUS.addListener(RailsOrbitSmoke::frame); }
                    filming = true;
                    DeepSpace.SLIDE = 3_000;
                    CosmosClientSmoke.captureWithGui("railsorbit-1-hundred-times.png");
                }
                if (ticks % 10 == 5) CosmosClientSmoke.server(player -> { look(player); if (sample != null) synchronized (RUN) { RUN.add(sample); } });
                if (!SableCrew.aboard(game.player)) notAboard++;
                if (ticks == 165) {
                    filming = false;
                    DeepSpace.SLIDE = 800_000;
                    judgeRun();
                    next();
                }
            }
            case 3 -> {
                if (ticks <= 3) { press(game, GLFW.GLFW_KEY_PERIOD); break; }
                if (ticks == 40) {
                    System.out.println("COSMOS_SMOKE: railsorbit: asked for the most: " + state);
                    if (state.rails() != 4 || state.askedRails() != TimeWarp.MOST_RAILS || state.railsWhy() != Rails.HEIGHT)
                        fail("in a low orbit 100,000 times asked must give 100 times, held by the height: " + state);
                    next();
                }
            }
            case 4 -> {
                if (ticks == 1) { press(game, GLFW.GLFW_KEY_SEMICOLON); deadline = now + 25_000_000_000L; break; }
                if (ticks % 10 == 0) { sample = null; CosmosClientSmoke.server(RailsOrbitSmoke::look); }
                Sample at = sample;
                if (at != null && ticks > 60 && (state.rails() == 0 || now > deadline)) {
                    System.out.println("COSMOS_SMOKE: railsorbit after: " + line(at) + "; " + state + "; aboard " + SableCrew.aboard(game.player));
                    if (state.rails() != 0 || state.askedRails() != 0) fail("; must end the warp: " + state);
                    double radius = at.place().length(), was = before.place().length();
                    if (Math.abs(radius - was) > 0.005 * was) fail("after the warp the craft must be at the height it had: " + radius + " against " + was);
                    if (Math.abs(at.velocity().length() - before.velocity().length()) > 0.01 * before.velocity().length())
                        fail("after the warp the craft must go as fast as it did: " + at.velocity().length() + " against " + before.velocity().length());
                    double along = Math.abs(at.velocity().normalize().dot(at.place().normalize()));
                    if (along > 0.02) fail("after the warp the craft must still go round in a circle: " + along + " of its speed is up or down");
                    if (!SableCrew.aboard(game.player)) fail("after the warp the player must be on the deck");
                    next();
                }
            }
            case 5 -> {
                if (ticks == 1) CosmosClientSmoke.server(RailsOrbitSmoke::slow);
                if (ticks > 40 && ticks <= 44) { press(game, GLFW.GLFW_KEY_PERIOD); deadline = now + 60_000_000_000L; pressed = 0; break; }
                if (ticks > 44 && pressed == 0 && state.rails() > 0) { pressed = 1; System.out.println("COSMOS_SMOKE: railsorbit: falling toward the air, on rails: " + state); }
                if (ticks > 44 && pressed == 1 && state.rails() == 0 && state.askedRails() == 0) { pressed = 2; ticks = 200; sample = null; CosmosClientSmoke.server(RailsOrbitSmoke::look); }
                if (pressed == 2 && sample != null) {
                    Sample at = sample;
                    double height = CelestialBodies.EARTH.distanceToSurface(at.place(), at.gameTime());
                    boolean air = Atmosphere.inAir(CelestialBodies.EARTH, at.place(), at.gameTime());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsorbit: the warp ended by itself %.0f blocks over the ground%s: %s; aboard %s",
                            height, air ? ", IN THE AIR" : ", above the air", line(at), SableCrew.aboard(game.player)));
                    if (air) fail("the warp must end before the craft is in the air");
                    if (height > CelestialBodies.EARTH.halfSize() * 0.2) fail("the warp must go on until the air is near: it ended " + height + " blocks up");
                    return finish();
                }
                if (now > deadline && ticks > 44) { fail("with its orbit dipping into the air the warp must run and then end by itself: " + state); return finish(); }
            }
            default -> { return true; }
        }
        return false;
    }
    private static boolean finish() {
        System.out.println("COSMOS_SMOKE: railsorbit: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "On-rails warp in orbit: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next() {
        step++; ticks = 0; pressed = 0; sample = null;
        System.out.println("COSMOS_SMOKE: railsorbit step " + step);
    }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: railsorbit FAILURE: " + what);
    }
    private static String line(Sample at) {
        return String.format(Locale.ROOT, "in slot %s%s, %.0f blocks from Earth's middle going %.1f blocks a second (%.2f in its slot), on-rails level %d",
                at.slot(), at.railed() ? " (on a rail)" : "", at.place().length(), at.velocity().length(), at.localSpeed(), at.railsLevel());
    }

    private static void judgeRun() {
        List<Sample> run;
        synchronized (RUN) { run = new ArrayList<>(RUN); }
        if (run.size() < 10) { fail("the server was looked at only " + run.size() + " times through the run"); return; }
        double radius = before.place().length(), mean = Math.sqrt(Gravity.mu(CelestialBodies.EARTH) / (radius * radius * radius)) / 20;
        double worstHeight = 0, worstTurn = 0, fastest = 0, turned = 0;
        int offRails = 0;
        for (int i = 0; i < run.size(); i++) {
            Sample at = run.get(i);
            worstHeight = Math.max(worstHeight, Math.abs(at.place().length() - radius));
            fastest = Math.max(fastest, Math.abs(at.localSpeed() - before.localSpeed()));
            if (!at.railed()) offRails++;
            if (i == 0) continue;
            Sample was = run.get(i - 1);
            double angle = Math.acos(Math.clamp(at.place().normalize().dot(was.place().normalize()), -1, 1)), expected = mean * (at.spaceTime() - was.spaceTime());
            turned += angle;
            worstTurn = Math.max(worstTurn, Math.abs(angle - expected) / expected);
        }
        double clock = run.get(run.size() - 1).spaceTime() - run.get(0).spaceTime(), game = run.get(run.size() - 1).gameTime() - run.get(0).gameTime();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsorbit at 100 times: %d looks over %.0f ticks of the game and %.0f of the space clock: the craft went %.3f laps round Earth"
                        + " (%.3f by its speed), at most %.1f blocks off its height and %.2f%% off its turn between two looks, its speed through its slot at most %.2f blocks a second off what it was, off its rail on %d;"
                        + " the player off the deck on %d ticks; %d frames, the slot at most %.4f off an even turn",
                run.size(), game, clock, turned / (2 * Math.PI), mean * clock / (2 * Math.PI), worstHeight, worstTurn * 100, fastest, offRails, notAboard, frames, uneven));
        if (Math.abs(clock / game - 100) > 1) fail("at 100 times the space clock must go 100 ticks for each of the game's: " + clock / game);
        if (worstHeight > 0.002 * radius) fail("on its rail the craft must keep its height: " + worstHeight + " blocks off");
        if (worstTurn > 0.02) fail("on its rail the craft must go round as fast as 100 times its speed takes it: " + worstTurn * 100 + "% off between two looks");
        if (fastest > 1) fail("on its rail the craft must go on through its slot as it went before: " + fastest + " blocks a second faster or slower");
        if (offRails > 0) fail("the craft must stay on its rail through the warp: off it on " + offRails + " looks");
        var slots = new LinkedHashSet<String>();
        for (Sample at : run) slots.add(at.slot());
        System.out.println("COSMOS_SMOKE: railsorbit at 100 times: in slots " + slots);
        if (slots.size() < 2) fail("come 3,000 blocks out from its slot's middle the craft must slide on into a new slot with the warp going on: it stayed in " + slots);
        if (notAboard > 0) fail("the player must stay on the deck through the warp: off it on " + notAboard + " ticks");
        if (frames < 40 || uneven > 0.05) fail("from frame to frame the slot must go on evenly: " + uneven + " of a frame's turn off at the most over " + frames + " frames");
    }
    private static void frame(RenderFrameEvent.Post event) {
        var game = Minecraft.getInstance();
        if (!filming || game.level == null || game.player == null) return;
        double drawn = game.level.getGameTime() + (double) event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var slot = SpaceFrame.at(game.player.position());
        if (slot.rail() == null) return;
        double clock = SpaceTime.at(drawn);
        Vec3 origin = slot.rail().rail().place(clock);
        double angle = Math.atan2(origin.z, origin.x);
        if (!Double.isNaN(lastAngle) && clock > lastDrawn) {
            double turn = angle - lastAngle;
            turn -= 2 * Math.PI * Math.rint(turn / (2 * Math.PI));
            double radius = origin.length(), expected = Math.sqrt(Gravity.mu(CelestialBodies.EARTH) / (radius * radius * radius)) / 20 * (clock - lastDrawn);
            uneven = Math.max(uneven, Math.abs(Math.abs(turn) - expected) / expected);
        }
        lastAngle = angle;
        lastDrawn = clock;
        frames++;
    }

    private static int movesSeen = -1, traced;
    private static Vec3 lastPlayer, lastCraft;
    private static void trace(Minecraft game) {
        if (game.level == null || game.player == null || RescaleSmoke.craft() == null) return;
        if (!(SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(RescaleSmoke.craft()) instanceof ClientSubLevel on)) return;
        var at = on.logicalPose().position();
        Vec3 craft = new Vec3(at.x(), at.y(), at.z()), player = game.player.position();
        int moves = SpaceShiftClient.shifts;
        if (movesSeen < 0) movesSeen = moves;
        if (moves != movesSeen) { movesSeen = moves; traced = 12; }
        if (traced > 0 && lastPlayer != null) {
            traced--;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsorbit after a move (%d): the player %.2f blocks from the craft's middle, went %.2f this tick, the craft %.2f; on its deck %s; slot %s",
                    12 - traced, player.distanceTo(craft), player.distanceTo(lastPlayer), craft.distanceTo(lastCraft), SableCrew.aboard(game.player), SpaceFrame.at(player).id()));
        }
        lastPlayer = player;
        lastCraft = craft;
    }

    private static ServerSubLevel craftOf(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
        return crafts == null || RescaleSmoke.craft() == null ? null : crafts.getSubLevel(RescaleSmoke.craft()) instanceof ServerSubLevel found && !found.isRemoved() ? found : null;
    }
    private static void look(ServerPlayer player) {
        var sub = craftOf(player);
        if (sub == null) { sample = null; return; }
        var p = sub.logicalPose().position();
        Vec3 local = new Vec3(p.x(), p.y(), p.z());
        var v = RigidBodyHandle.of(sub).getLinearVelocity(new Vector3d());
        Vec3 speed = new Vec3(v.x, v.y, v.z);
        var slot = SpaceFrame.at(local);
        long time = player.server.overworld().getGameTime() + 1;
        sample = new Sample(System.nanoTime(), time, SpaceTime.at(time), slot.id(), slot.rail() != null, slot.toTrue(local, time), slot.trueVelocity(speed, time), speed.length(),
                TimeWarp.railsLevel());
    }
    private static void slow(ServerPlayer player) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to be slowed");
        var handle = RigidBodyHandle.of(sub);
        var p = sub.logicalPose().position();
        Vec3 local = new Vec3(p.x(), p.y(), p.z());
        var slot = SpaceFrame.at(local);
        long time = player.server.overworld().getGameTime() + 1;
        var v = handle.getLinearVelocity(new Vector3d());
        Vec3 truly = slot.trueVelocity(new Vec3(v.x, v.y, v.z), time), change = truly.scale(-0.2);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(change.x, change.y, change.z), new Vector3d());
    }
    private static void press(Minecraft game, int key) {
        try {
            if (keyPress == null) {
                keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, int.class, int.class, int.class);
                keyPress.setAccessible(true);
            }
            keyPress.invoke(game.keyboardHandler, game.getWindow().getWindow(), key, GLFW.glfwGetKeyScancode(key), GLFW.GLFW_PRESS, 0);
            keyPress.invoke(game.keyboardHandler, game.getWindow().getWindow(), key, GLFW.glfwGetKeyScancode(key), GLFW.GLFW_RELEASE, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not press a key as the keyboard does", e);
        }
    }

    private RailsOrbitSmoke() {}
}
