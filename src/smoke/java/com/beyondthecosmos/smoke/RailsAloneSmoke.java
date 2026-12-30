package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MapCrafts;
import com.beyondthecosmos.space.Rails;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.TimeWarp;
import com.beyondthecosmos.space.sable.CraftAhead;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

final class RailsAloneSmoke {
    private static final String NAME = "Smoke Station";
    private static int step, ticks, phase;
    private static long deadline, askedAt;
    private record Sample(long nanos, long gameTime, double spaceTime, String slot, boolean railed, Vec3 place, Vec3 velocity, int railsLevel,
                          boolean ellipse, long steps, boolean kept, boolean listed, double off) {}
    private static volatile Sample sample;
    private static volatile boolean gone;
    private static Sample before, left;
    private static final List<Sample> RUN = new ArrayList<>();
    private static final List<String> FAILURES = new ArrayList<>();
    private static boolean named, saidLow, onDeck = true;

    private static int markTicks, markMissing;
    private static double worstMarkOut, worstMarkTurn, markClock;
    private static Vec3 markBefore;
    private static void mark(Minecraft game) {
        Vec3 shown = OrbitMapScreen.craftShown(RescaleSmoke.craft());
        if (shown == null) { markMissing++; markBefore = null; return; }
        double clock = SpaceTime.at(game.level.getGameTime()), radius = before.place().length();
        markTicks++;
        worstMarkOut = Math.max(worstMarkOut, Math.abs(shown.length() - radius));
        if (markBefore != null && clock > markClock) {
            double turn = Math.atan2(markBefore.z, markBefore.x) - Math.atan2(shown.z, shown.x), expected = mean(before) * (clock - markClock);
            turn -= expected;
            turn -= 2 * Math.PI * Math.rint(turn / (2 * Math.PI));
            worstMarkTurn = Math.max(worstMarkTurn, Math.abs(turn) / expected);
        }
        markBefore = shown;
        markClock = clock;
    }

    static boolean onDeck() { return onDeck; }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        long now = System.nanoTime();
        var state = TimeWarpClient.state();
        switch (step) {
            case 0 -> {
                if (RescaleSmoke.deckInOrbit(game, ticks)) next();
            }
            case 1 -> {
                if (ticks == 20) { sample = null; CosmosClientSmoke.server(RailsAloneSmoke::look); }
                if (ticks > 20 && before == null && sample != null) {
                    before = sample;
                    System.out.println("COSMOS_SMOKE: railsalone before: " + line(before));
                    ticks = 100;
                }
                if (before == null) break;
                if (ticks == 101) { onDeck = false; CosmosClientSmoke.server(RailsAloneSmoke::leave); }
                if (ticks > 101 && phase == 0 && CosmosClientSmoke.ready(Level.OVERWORLD)) { phase = 1; ticks = 200; }
                CosmosClientSmoke.require(ticks < 700, "The player never got down to Earth");
                if (phase == 1 && ticks == 400) { sample = null; gone = false; CosmosClientSmoke.server(RailsAloneSmoke::look); }
                if (phase == 1 && ticks > 400 && (sample != null || gone)) {
                    Sample at = sample;
                    System.out.println("COSMOS_SMOKE: railsalone, ten seconds after the player left: " + (at == null ? "the craft is gone" : line(at)));
                    if (at == null) { fail("left in orbit with nobody near, the craft must go on: it is gone (put away)"); return finish(); }
                    judgeOrbit(at, "left alone for ten seconds");
                    if (!at.kept()) fail("a craft left in orbit must be told to Sable to stay loaded");
                    left = at;
                    next();
                }
            }
            case 2 -> {
                if (ticks == 20) {
                    game.level.disconnect();
                    game.disconnect(new TitleScreen());
                    phase = 1;
                    deadline = now + 120_000_000_000L;
                    break;
                }
                if (phase == 1 && ticks > 40 && game.screen instanceof TitleScreen && game.getOverlay() == null) {
                    game.createWorldOpenFlows().openWorld(CosmosClientSmoke.world(), () -> game.setScreen(new TitleScreen()));
                    phase = 2;
                    break;
                }
                if (phase == 2 && CosmosClientSmoke.ready(Level.OVERWORLD)) { phase = 3; ticks = 100; }
                if (phase >= 1 && phase < 3 && now > deadline) { fail("the world never opened again"); return finish(); }
                if (phase == 3 && ticks == 160) { sample = null; gone = false; CosmosClientSmoke.server(RailsAloneSmoke::look); }
                if (phase == 3 && ticks > 160 && (sample != null || gone)) {
                    Sample at = sample;
                    System.out.println("COSMOS_SMOKE: railsalone, the world opened again: " + (at == null ? "the craft is NOT loaded" : line(at)));
                    if (at == null) { fail("after the game was left and the world opened again, a craft left in orbit must be loaded with nobody near"); return finish(); }
                    judgeOrbit(at, "after the world was opened again");
                    double turned = turn(left, at), expected = mean(left) * (at.spaceTime() - left.spaceTime());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsalone: since the look before leaving the craft went %.4f of a lap (%.4f by its speed and the clock)",
                            turned / (2 * Math.PI), expected / (2 * Math.PI)));
                    if (Math.abs(turned - expected) > 0.05 + 0.1 * expected) fail("a craft left in orbit must have gone on by the game's clock: " + turned + " radians against " + expected);
                    next();
                }
            }
            case 3 -> {
                if (ticks == 1) { TimeWarpClient.ask(1, 5); askedAt = now; deadline = now + 25_000_000_000L; break; }
                if (phase == 0 && (state.rails() == 5 || now > deadline)) {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsalone: 1,000 times in force %.1f s after asking on the ground: %s", (now - askedAt) / 1.0E9, state));
                    if (state.rails() != 5) { fail("with a craft left in orbit, 1,000 times asked on the ground must be in force within 25 seconds: " + state); return finish(); }
                    phase = 1; ticks = 88; RUN.clear();
                    CosmosClientSmoke.captureWithGui("railsalone-1-thousand-times.png");
                }
                if (phase == 1 && ticks >= 100 && ticks % 4 == 0) CosmosClientSmoke.server(player -> { look(player); if (sample != null) synchronized (RUN) { RUN.add(sample); } });
                if (phase == 1 && ticks == 100) { game.setScreen(new OrbitMapScreen()); markTicks = markMissing = 0; worstMarkOut = worstMarkTurn = 0; markBefore = null; }
                if (phase == 1 && ticks >= 115 && ticks < 196) mark(game);
                if (phase == 1 && ticks == 196) game.setScreen(null);
                if (phase == 1 && ticks == 204) {
                    judgeRun(1_000, "1,000");
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsalone at 1,000 times, on the map: the craft's mark over %d ticks (none on %d): at most %.0f blocks off its height, %.2f%% off its turn from tick to tick",
                            markTicks, markMissing, worstMarkOut, worstMarkTurn * 100));
                    if (markTicks < 60 || markMissing > 0) fail("the map must mark the craft through the warp: on " + markTicks + " ticks, none on " + markMissing);
                    if (worstMarkOut > 0.005 * before.place().length()) fail("on the map the craft's mark must stay on its orbit between two tellings: " + worstMarkOut + " blocks off its height");
                    if (worstMarkTurn > 0.05) fail("on the map the craft's mark must go round as far as the space clock goes each tick: " + worstMarkTurn * 100 + "% off");
                    next();
                }
            }
            case 4 -> {
                if (ticks == 1) { TimeWarpClient.ask(1, TimeWarp.MOST_RAILS); askedAt = now; deadline = now + 15_000_000_000L; break; }
                if (phase == 0 && (state.rails() == TimeWarp.MOST_RAILS || now > deadline)) {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsalone: 100,000 times in force %.1f s after asking: %s", (now - askedAt) / 1.0E9, state));
                    if (state.rails() != TimeWarp.MOST_RAILS) { fail("with nobody aboard, 100,000 times must be in force (no limit by height): " + state); return finish(); }
                    phase = 1; ticks = 88; RUN.clear();
                    CosmosClientSmoke.captureWithGui("railsalone-2-hundred-thousand-times.png");
                }
                if (phase == 1 && ticks >= 100 && ticks % 3 == 0) CosmosClientSmoke.server(player -> { look(player); if (sample != null) synchronized (RUN) { RUN.add(sample); } });
                if (phase == 1 && ticks == 163) { judgeRun(100_000, "100,000"); next(); }
            }
            case 5 -> {
                if (ticks == 1) { TimeWarpClient.ask(1, 0); deadline = now + 15_000_000_000L; break; }
                if (ticks % 10 == 0) { sample = null; CosmosClientSmoke.server(RailsAloneSmoke::look); }
                Sample at = sample;
                if (at != null && ticks > 40 && (state.rails() == 0 || now > deadline)) {
                    System.out.println("COSMOS_SMOKE: railsalone after: " + line(at) + "; " + state);
                    if (state.rails() != 0 || state.askedRails() != 0) fail("; must end the warp: " + state);
                    judgeOrbit(at, "after the warp");
                    next();
                }
            }
            case 6 -> {
                if (ticks == 1) CosmosClientSmoke.server(RailsAloneSmoke::slow);
                if (ticks == 40) { TimeWarpClient.ask(1, 5); deadline = now + 90_000_000_000L; break; }
                if (ticks > 40 && phase == 0 && state.rails() > 0) { phase = 1; System.out.println("COSMOS_SMOKE: railsalone: falling toward the air, on rails: " + state); }
                if (phase == 1 && state.railsWhy() == Rails.LOW && !saidLow) {
                    saidLow = true;
                    named = NAME.equals(state.craft());
                    System.out.println("COSMOS_SMOKE: railsalone: air or ground ahead: " + state);
                    CosmosClientSmoke.captureWithGui("railsalone-3-air-ahead-of-the-craft.png");
                }
                if (phase == 1 && state.rails() == 0 && state.askedRails() == 0) { phase = 2; ticks = 200; sample = null; CosmosClientSmoke.server(RailsAloneSmoke::look); }
                if (phase == 2 && sample != null) {
                    Sample at = sample;
                    double height = CelestialBodies.EARTH.distanceToSurface(at.place(), at.gameTime());
                    boolean air = Atmosphere.inAir(CelestialBodies.EARTH, at.place(), at.gameTime());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsalone: the warp ended by itself with the craft %.0f blocks over the ground%s: %s; said: %s",
                            height, air ? ", IN THE AIR" : ", above the air", line(at), Rails.lastEnd()));
                    if (air) fail("the warp must end before a craft with nobody near is in the air");
                    if (height > 2 * Atmosphere.top(Atmosphere.EARTH)) fail("the warp must go on until the air is near: it ended " + height + " blocks up");
                    if (!named) fail("the plate must name the craft the air is ahead of");
                    if (!Rails.lastEnd().equals("earth:" + NAME)) fail("what is said as the warp ends must name Earth and the craft: " + Rails.lastEnd());
                    TimeWarpClient.ask(1, 5);
                    phase = 3; ticks = 300; deadline = now + 10_000_000_000L;
                    break;
                }
                if (phase == 3 && ticks > 320 && (state.askedRails() == 0 && state.rails() == 0 || now > deadline)) {
                    System.out.println("COSMOS_SMOKE: railsalone: asked again with the air close ahead: " + state);
                    if (state.rails() != 0 || state.askedRails() != 0) fail("asked again with air close ahead of the craft, the warp must end again at once: " + state);
                    return finish();
                }
                if (phase < 2 && ticks > 40 && now > deadline) { fail("with the craft's orbit dipping into the air the warp must run and then end by itself: " + state); return finish(); }
            }
            default -> { return true; }
        }
        return false;
    }
    private static boolean finish() {
        System.out.println("COSMOS_SMOKE: railsalone: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "A craft left in orbit under time warp: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next() {
        step++; ticks = 0; phase = 0; sample = null;
        System.out.println("COSMOS_SMOKE: railsalone step " + step);
    }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: railsalone FAILURE: " + what);
    }
    private static String line(Sample at) {
        return String.format(Locale.ROOT, "in slot %s%s, %.0f blocks from Earth's middle going %.1f blocks a second, on-rails level %d%s, %s, %s",
                at.slot(), at.railed() ? " (on a rail" + (at.ellipse() ? ", one ellipse" : ", " + at.steps() + " steps") + ")" : "", at.place().length(), at.velocity().length(), at.railsLevel(),
                at.kept() ? ", kept loaded" : "", at.listed() ? "on the map's list" : "NOT on the map's list", String.format(Locale.ROOT, "game time %d", at.gameTime()));
    }
    private static double mean(Sample at) {
        double mu = Gravity.mu(CelestialBodies.EARTH), a = 1 / (2 / at.place().length() - at.velocity().lengthSqr() / mu);
        return Math.sqrt(mu / (a * a * a)) / 20;
    }
    private static double turn(Sample from, Sample to) {
        double turn = Math.atan2(from.place().z, from.place().x) - Math.atan2(to.place().z, to.place().x);
        return turn - 2 * Math.PI * Math.floor(turn / (2 * Math.PI));
    }
    private static void judgeOrbit(Sample at, String when) {
        double radius = at.place().length(), was = before.place().length();
        if (Math.abs(radius - was) > 0.005 * was) fail(when + " the craft must be at the height it had: " + radius + " against " + was);
        if (Math.abs(at.velocity().length() - before.velocity().length()) > 0.01 * before.velocity().length())
            fail(when + " the craft must go as fast as it did: " + at.velocity().length() + " against " + before.velocity().length());
        double along = Math.abs(at.velocity().normalize().dot(at.place().normalize()));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsalone %s: %.7f of the craft's speed is up or down (a tick of its turn is %.7f)", when, along, at.velocity().length() / at.place().length() / 20));
        if (along > 0.00005) fail(when + " the craft must still go round in a circle: " + along + " of its speed is up or down");
        if (!at.listed()) fail(when + " the map's list must have the craft where it is");
    }

    private static void judgeRun(int times, String name) {
        List<Sample> run;
        synchronized (RUN) { run = new ArrayList<>(RUN); }
        if (run.size() < 10) { fail("the server was looked at only " + run.size() + " times through the run at " + name + " times"); return; }
        double radius = before.place().length(), worstHeight = 0, worstTurn = 0, laps = 0, worstOff = 0;
        int offRails = 0, notEllipse = 0, notListed = 0;
        long steps = 0;
        for (int i = 0; i < run.size(); i++) {
            Sample at = run.get(i);
            worstHeight = Math.max(worstHeight, Math.abs(at.place().length() - radius));
            worstOff = Math.max(worstOff, at.off());
            if (!at.railed()) offRails++;
            if (!at.ellipse()) notEllipse++;
            if (!at.listed()) notListed++;
            steps = Math.max(steps, at.steps());
            if (i == 0) continue;
            Sample was = run.get(i - 1);
            double expected = mean(was) * (at.spaceTime() - was.spaceTime()), off = turn(was, at) - expected;
            off -= 2 * Math.PI * Math.rint(off / (2 * Math.PI));
            laps += expected / (2 * Math.PI);
            worstTurn = Math.max(worstTurn, Math.abs(off));
        }
        Sample first = run.get(0), last = run.get(run.size() - 1);
        double clock = last.spaceTime() - first.spaceTime(), game = last.gameTime() - first.gameTime(), millis = (last.nanos() - first.nanos()) / 1.0E6 / Math.max(1, game);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsalone at %s times: %d looks over %.0f ticks of the game (%.1f ms each) and %.0f of the space clock: the craft went %.1f laps round Earth,"
                        + " at most %.1f blocks off its height and %.4f radians off where Kepler has it between two looks; off its rail on %d looks, not one ellipse on %d (%d steps worked out), not on the map's list on %d",
                name, run.size(), game, millis, clock, laps, worstHeight, worstTurn, offRails, notEllipse, steps, notListed));
        if (Math.abs(clock / game - times) > 0.01 * times) fail("at " + name + " times the space clock must go that many ticks for each of the game's: " + clock / game);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: railsalone at %s times: the craft at most %.2f blocks from its path's place", name, worstOff));
        if (worstOff > 5) fail("carried along its orbit the craft must stay at its path's place: " + worstOff + " blocks off at " + name + " times");
        if (worstHeight > 0.0002 * radius) fail("carried along its orbit the craft must keep its height: " + worstHeight + " blocks off at " + name + " times");
        if (worstTurn > 0.02) fail("carried along its orbit the craft must be where Kepler has it: " + worstTurn + " radians off between two looks at " + name + " times");
        if (offRails > 0) fail("the craft must stay on its rail through the warp: off it on " + offRails + " looks at " + name + " times");
        if (notEllipse > 0) fail("a clean low orbit's path must be one ellipse, with no steps: not on " + notEllipse + " looks at " + name + " times");
        if (notListed > 0) fail("the map's list must have the craft where it is through the warp: not on " + notListed + " looks at " + name + " times");
        if (millis > 60) fail("the game must keep its 20 ticks a second at " + name + " times: " + millis + " ms a tick");
    }

    private static ServerSubLevel craftOf(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
        return crafts == null || RescaleSmoke.craft() == null ? null : crafts.getSubLevel(RescaleSmoke.craft()) instanceof ServerSubLevel found && !found.isRemoved() ? found : null;
    }
    private static void look(ServerPlayer player) {
        var sub = craftOf(player);
        if (sub == null || RigidBodyHandle.of(sub) == null) { sample = null; gone = true; return; }
        var p = sub.logicalPose().position();
        Vec3 local = new Vec3(p.x(), p.y(), p.z());
        var v = RigidBodyHandle.of(sub).getLinearVelocity(new Vector3d());
        var slot = SpaceFrame.at(local);
        long time = player.server.overworld().getGameTime() + 1;
        Vec3 read = slot.toTrue(local, time);
        Vec3 place = slot.rail() == null ? read : read.add(slot.rail().drift());
        boolean kept = SubLevelContainer.getContainer(sub.getLevel()) instanceof ServerSubLevelContainer crafts && crafts.collectForceLoadedSubLevels().contains(sub) && CraftAhead.keptLoaded() > 0;
        boolean listed = false;
        for (var craft : MapCrafts.lister.apply(player.server, player))
            if (craft.id().equals(sub.getUniqueId())) listed = craft.at().distanceTo(read) < 0.01 * read.length() && NAME.equals(craft.name());
        var rail = slot.rail() == null ? null : slot.rail().rail();
        double off = rail == null ? 0 : place.distanceTo(rail.place(SpaceTime.at(time)));
        sample = new Sample(System.nanoTime(), time, SpaceTime.at(time), slot.id(), slot.rail() != null, place, slot.trueVelocity(new Vec3(v.x, v.y, v.z), time), TimeWarp.railsLevel(),
                rail != null && rail.ellipse(), rail == null ? 0 : rail.steps(), kept, listed, off);
    }
    private static void leave(ServerPlayer player) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space as the player leaves it");
        sub.setName(NAME);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
    }
    private static void slow(ServerPlayer player) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to be slowed");
        var handle = RigidBodyHandle.of(sub);
        var p = sub.logicalPose().position();
        var slot = SpaceFrame.at(new Vec3(p.x(), p.y(), p.z()));
        long time = player.server.overworld().getGameTime() + 1;
        var v = handle.getLinearVelocity(new Vector3d());
        Vec3 change = slot.trueVelocity(new Vec3(v.x, v.y, v.z), time).scale(-0.2);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(change.x, change.y, change.z), new Vector3d());
    }

    private RailsAloneSmoke() {}
}
