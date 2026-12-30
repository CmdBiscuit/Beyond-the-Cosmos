package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.map.ManeuverNodes;
import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.TimeWarp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.lwjgl.glfw.GLFW;

final class MapWarpSmoke {
    private static int step, ticks, phase;
    private static long deadline;
    private static double height, lap, radius, markX, markY, tillAtStart, tillBefore;
    private static int tillTicks;
    private static long gameBefore, gameAtStart;
    private static boolean shotTarget;
    private static double clickedTill, clickedAt, until, plannedLap;
    private static ManeuverNodes.Node node;
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        long now = System.nanoTime();
        var state = TimeWarpClient.state();
        var earth = CelestialBodies.EARTH;
        switch (step) {
            case 0 -> {
                if (RescaleSmoke.deckInOrbit(game, ticks)) next();
            }
            case 1 -> {
                if (ticks == 1) {
                    radius = RescaleSmoke.radius();
                    height = radius - earth.halfSize();
                    lap = 20 * 2 * Math.PI * Math.sqrt(radius * radius * radius / Gravity.mu(earth));
                    game.setScreen(new OrbitMapScreen());
                }
                if (ticks == 2) OrbitMapScreen.view(MapWorld.EARTH, radius * 3, 0.5, 0.9);
                if (ticks == 40) OrbitMapScreen.record(true);
                if (ticks == 80) {
                    judgeFrames("at normal speed", 1);
                    node = ManeuverNodes.place(game.level.getGameTime() + 0.9 * lap);
                    ManeuverNodes.set(node, 50, 0, 0);
                }
                if (ticks == 90) {
                    var marks = OrbitMapScreen.nodesShown();
                    if (marks.isEmpty()) { fail("the node must be marked on the map"); return finish(game); }
                    markX = marks.get(0)[0]; markY = marks.get(0)[1];
                    double till = node.time() - game.level.getGameTime();
                    var burn = ManeuverNodes.next();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: mapwarp: a node %.0f ticks ahead (a lap is %.0f), marked at %.0f, %.0f; its burn %.1f blocks a second, %.0f s off",
                            till, lap, markX, markY, burn == null ? Double.NaN : burn.deltaV().length(), burn == null ? Double.NaN : burn.secondsToNode()));
                    if (Math.abs(till - (0.9 * lap - 10)) > 3) fail("at normal speed a node comes nearer a tick a tick: " + till + " ticks off ten ticks after it was put " + 0.9 * lap + " ahead");
                    if (burn == null || Math.abs(burn.deltaV().length() - 50) > 1) fail("the node's burn must be the 50 blocks a second it was given");
                    shoot(game, "mapwarp-1-node.png");
                    next();
                }
            }
            case 2 -> {
                if (ticks == 1) { TimeWarpClient.ask(1, 4); deadline = now + 25_000_000_000L; break; }
                if (phase == 0 && (state.rails() == 4 || now > deadline)) {
                    if (state.rails() != 4) { fail("100 times must be in force within 25 seconds, asked on the map: " + state); return finish(game); }
                    phase = 1; ticks = 90;
                }
                if (phase != 1) break;
                if (ticks == 100) {
                    OrbitMapScreen.record(true);
                    tillAtStart = tillBefore = node.time() - game.level.getGameTime();
                    gameBefore = gameAtStart = game.level.getGameTime();
                    tillTicks = 0;
                }
                if (ticks > 100 && ticks <= 140) {
                    long clock = game.level.getGameTime(), went = clock - gameBefore;
                    double till = node.time() - clock, nearer = tillBefore - till;
                    if (Math.abs(nearer - 100 * went) > 3) fail("at 100 times a node comes nearer 100 ticks for each of the game's: " + nearer + " in " + went + " tick(s), at tick " + (ticks - 100));
                    tillBefore = till;
                    gameBefore = clock;
                    tillTicks += went;
                }
                if (ticks == 120) shoot(game, "mapwarp-2-hundred-times.png");
                if (ticks == 140) {
                    judgeFrames("at 100 times", 100);
                    var marks = OrbitMapScreen.nodesShown();
                    double moved = marks.isEmpty() ? Double.NaN : Math.hypot(marks.get(0)[0] - markX, marks.get(0)[1] - markY);
                    var burn = ManeuverNodes.next();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: mapwarp at 100 times: over %d ticks the node came %.0f ticks nearer (now %.0f off, %.0f s by the instruments); its mark moved %.1f pixels; its burn %.2f blocks a second",
                            tillTicks, tillAtStart - tillBefore, tillBefore, burn == null ? Double.NaN : burn.secondsToNode(), moved, burn == null ? Double.NaN : burn.deltaV().length()));
                    if (Math.abs(tillAtStart - tillBefore - 100.0 * (gameBefore - gameAtStart)) > 5 || gameBefore - gameAtStart < 30)
                        fail("at 100 times a node comes nearer 100 ticks for each of the game's: " + (tillAtStart - tillBefore) + " over " + (gameBefore - gameAtStart) + " ticks");
                    if (!(moved < 4)) fail("under warp a node's mark must stay where it is against Earth: it moved " + moved + " pixels");
                    if (burn == null || Math.abs(burn.deltaV().length() - 50) > 1.5) fail("under warp a node's burn must stay what it was given: " + (burn == null ? "none" : burn.deltaV().length()));
                    if (burn != null && Math.abs(burn.secondsToNode() * 20 - tillBefore) > 150) fail("the instruments must count the node down by the space clock: " + burn.secondsToNode() + " s against " + tillBefore + " ticks");
                    next();
                }
            }
            case 3 -> {
                if (ticks == 1) { TimeWarpClient.ask(1, 0); deadline = now + 15_000_000_000L; break; }
                if (phase == 0 && (state.rails() == 0 || now > deadline)) {
                    if (state.rails() != 0) fail("; must end the warp on the map: " + state);
                    phase = 1; ticks = 90;
                }
                if (phase != 1) break;
                if (ticks == 100) { OrbitMapScreen.record(true); tillBefore = node.time() - game.level.getGameTime(); }
                if (ticks == 140) {
                    double till = node.time() - game.level.getGameTime();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: mapwarp after: over 40 ticks the node came %.1f ticks nearer (now %.0f off)", tillBefore - till, till));
                    if (Math.abs(tillBefore - till - 40) > 3) fail("after the warp a node comes nearer a tick a tick again: " + (tillBefore - till) + " over 40 ticks");
                    judgeFrames("after the warp", 1);
                    OrbitMapScreen.record(false);
                    next();
                }
            }
            case 4 -> {
                if (ticks == 1) {
                    tillAtStart = node.time() - game.level.getGameTime();
                    if (!TimeWarpClient.warpToNode()) { fail("a node " + tillAtStart + " ticks ahead must be warped to"); return finish(game); }
                    deadline = now + 40_000_000_000L;
                    break;
                }
                if (phase == 0 && state.rails() > 0) {
                    phase = 1;
                    System.out.println("COSMOS_SMOKE: mapwarp: warping to the node " + tillAtStart + " ticks ahead: " + state);
                    if (!Double.isFinite(state.until())) fail("warping to a node, the game must be told the moment: " + state);
                }
                if (phase == 1 && state.railsWhy() == TimeWarp.TARGET && !shotTarget) { shotTarget = true; shoot(game, "mapwarp-3-nearly-there.png"); }
                if (phase == 1 && state.rails() == 0 && state.askedRails() == 0) { phase = 2; ticks = 100; }
                if (phase == 2 && ticks == 110) {
                    double till = node.time() - game.level.getGameTime();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: mapwarp: the warp to the node ended by itself %.0f ticks before it (30 s is 600): %s", till, state));
                    if (till < 590 || till > 600 + TimeWarp.ARRIVE + 30) fail("a warp to a node must end in time for its burn, 30 seconds and at most five more before it: " + till + " ticks before");
                    if (Double.isFinite(state.until())) fail("at the moment warped to the game must be told there is none any more: " + state);
                    next();
                }
                if (phase < 2 && ticks > 1 && now > deadline) { fail("the warp to the node must run and end by itself: " + state); return finish(game); }
            }
            case 5 -> {
                if (ticks == 20) {
                    var way = OrbitMapScreen.wayShown();
                    if (way.size() < 40) { fail("the map must draw the player's way to click on: " + way.size() + " places"); return finish(game); }
                    double[] there = way.get(way.size() / 5);
                    clickedTill = there[2] - game.level.getGameTime();
                    boolean taken = game.screen != null && game.screen.mouseClicked(there[0], there[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                    game.screen.mouseReleased(there[0], there[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: mapwarp: a right click on the way %.0f ticks ahead: taken %s", clickedTill, taken));
                    clickedAt = SpaceTime.at(game.level.getGameTime());
                    deadline = now + 40_000_000_000L;
                }
                if (ticks <= 20) break;
                if (phase == 0 && state.rails() > 0) {
                    phase = 1;
                    double asked = state.until() - clickedAt;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: mapwarp: warping to the place clicked: the moment asked for is %.0f ticks ahead", asked));
                    if (!(Math.abs(asked - clickedTill) < 30)) fail("a right click on the way must warp to the moment drawn there: " + asked + " ticks ahead against " + clickedTill);
                    until = state.until();
                }
                if (phase == 1 && state.rails() == 0 && state.askedRails() == 0) { phase = 2; ticks = 100; }
                if (phase == 2 && ticks == 110) {
                    double left = until - SpaceTime.at(game.level.getGameTime());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: mapwarp: the warp to the place clicked ended by itself %.0f ticks of the space clock before it", left));
                    if (left < -15 || left > TimeWarp.ARRIVE + 30) fail("a warp to a moment must end at it, five seconds before at the most: " + left + " ticks before");
                }
                if (phase == 2 && ticks == 130) {
                    judgeFrames("after the warps to moments", 1);
                    OrbitMapScreen.record(false);
                    next();
                    break;
                }
                if (phase < 2 && now > deadline) { fail("the warp to the place clicked must run and end by itself: " + state); return finish(game); }
                if (phase == 2 && ticks == 101) OrbitMapScreen.record(true);
            }
            case 6 -> {
                if (ticks == 1) {
                    ManeuverNodes.clear();
                    node = ManeuverNodes.place(game.level.getGameTime() + 0.5 * lap);
                    long time = game.level.getGameTime();
                    double inner = Gravity.near(earth, time), outer = Gravity.far(earth, time);
                    double mu = Gravity.mu(earth), far = inner + (outer - inner) / 3, a = (radius + far) / 2;
                    double burn = Math.sqrt(mu * (2 / radius - 1 / a)) - Math.sqrt(mu / radius);
                    ManeuverNodes.set(node, burn, 0, 0);
                    plannedLap = 20 * 2 * Math.PI * Math.sqrt(a * a * a / mu);
                    OrbitMapScreen.view(MapWorld.EARTH, far * 2.5, 0.5, 0.9);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: mapwarp: a burn of %.1f blocks a second, out to %.0f blocks (Earth's reach thins from %.0f to %.0f): a lap of %.0f ticks by Kepler",
                            burn, far, inner, outer, plannedLap));
                }
                if (ticks == 60) {
                    double[] planned = OrbitMapScreen.plannedPathShown();
                    System.out.println("COSMOS_SMOKE: mapwarp: the way that node plans: " + (planned == null ? "no path ahead" : String.format(Locale.ROOT,
                            "%.0f points over %.0f ticks (%.2f laps by Kepler), whole %s", planned[0], planned[1], planned[1] / plannedLap, planned[2] == 1)));
                    if (planned == null) fail("an orbit reaching into the edge of Earth's reach must be planned as a path ahead");
                    else if (planned[2] != 1 || planned[1] < 0.7 * plannedLap || planned[1] > 1.8 * plannedLap)
                        fail("a planned orbit bound to Earth must be drawn for one lap, not a year of them: " + planned[1] / plannedLap + " laps, whole " + (planned[2] == 1));
                    shoot(game, "mapwarp-4-bound-in-the-edge.png");
                    return finish(game);
                }
            }
            default -> { return true; }
        }
        return false;
    }
    private static boolean finish(Minecraft game) {
        OrbitMapScreen.record(false);
        ManeuverNodes.clear();
        game.setScreen(null);
        System.out.println("COSMOS_SMOKE: mapwarp: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "The map under on-rails warp: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next() {
        step++; ticks = 0; phase = 0;
        System.out.println("COSMOS_SMOKE: mapwarp step " + step);
    }
    private static void fail(String what) {
        if (FAILURES.size() < 12) FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: mapwarp FAILURE: " + what);
    }
    private static void shoot(Minecraft game, String file) {
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {});
        System.out.println("COSMOS_SMOKE: mapwarp shot " + file);
    }

    private static void judgeFrames(String when, double times) {
        var frames = OrbitMapScreen.frames();
        if (frames.size() < 20) { fail(when + " the map drew only " + frames.size() + " frames"); return; }
        double mean = Math.sqrt(Gravity.mu(CelestialBodies.EARTH) / (radius * radius * radius)) / 20;
        double worstLow = 0, worstHigh = 0, worstOut = 0, worstTurn = 0, turned = 0, clock = 0;
        int none = 0, pairs = 0;
        OrbitMapScreen.Frame before = null;
        for (var frame : frames) {
            if (frame.at() == null || Double.isNaN(frame.lowest())) { none++; before = null; continue; }
            worstLow = Math.max(worstLow, Math.abs(frame.lowest() - height));
            worstHigh = Math.max(worstHigh, Math.abs(frame.highest() - height));
            worstOut = Math.max(worstOut, Math.abs(frame.at().length() - radius));
            if (before != null && frame.clock() - before.clock() > 0.05 * times) {
                double turn = Math.atan2(before.at().z, before.at().x) - Math.atan2(frame.at().z, frame.at().x);
                turn -= 2 * Math.PI * Math.rint(turn / (2 * Math.PI));
                double expected = mean * (frame.clock() - before.clock());
                worstTurn = Math.max(worstTurn, Math.abs(turn - expected) / expected);
                turned += turn;
                clock += frame.clock() - before.clock();
                pairs++;
            }
            before = frame;
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: mapwarp %s: %d frames (%d with no orbit): the orbit shown at most %.0f blocks off its lowest and %.0f off its highest (height %.0f);"
                        + " the craft drawn at most %.1f blocks off its height, %.4f laps over %.0f ticks of the space clock (%.4f by its speed), at most %.2f%% off between two frames (%d pairs)",
                when, frames.size(), none, worstLow, worstHigh, height, worstOut, turned / (2 * Math.PI), clock, mean * clock / (2 * Math.PI), worstTurn * 100, pairs));
        if (none > 0) fail(when + " the map must show the player's orbit in every frame: none in " + none);
        if (worstLow > 0.03 * height || worstHigh > 0.03 * height) fail(when + " the map must show the circular orbit as round in every frame: " + worstLow + " and " + worstHigh + " blocks off " + height);
        if (worstOut > 0.002 * radius) fail(when + " the craft must be drawn at its height: " + worstOut + " blocks off");
        if (pairs < 10) fail(when + " too few frames to judge the craft's going round by: " + pairs);
        else if (worstTurn > 0.05) fail(when + " the craft must be drawn going round as far as the space clock went: " + worstTurn * 100 + "% off between two frames");
    }

    private MapWarpSmoke() {}
}
