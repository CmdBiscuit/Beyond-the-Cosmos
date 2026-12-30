package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.map.ManeuverNodes;
import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.map.TransferPlanner;
import com.beyondthecosmos.client.rocketry.NavTarget;
import com.beyondthecosmos.client.space.ThroatRide;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.Belt;
import com.beyondthecosmos.space.BeltOrbit;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterOrbit;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.Rail;
import com.beyondthecosmos.space.RockSlots;
import com.beyondthecosmos.space.SaturnOrbit;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.StarSystem;
import com.beyondthecosmos.space.TimeWarp;
import com.beyondthecosmos.space.WormholeTransit;
import com.beyondthecosmos.space.sable.CraftShift;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

final class PlanSmoke {
    private static int step, ticks, phase;
    private static long deadline;
    private static double keptTime, lap;
    private static Vec3 keptFrom;
    private static boolean aboardAgain;
    private static boolean trimmedInside, wasOut;
    private static Rail checkRail;
    private static int trims, inside;
    private static double insideBurned;
    private static boolean trimmedInEarth;
    private static boolean trimmedPast, trimmedNear;
    @Nullable private static CelestialBody passing;
    private static Vec3 pushFrom, pushBy, pushAt;
    private static long pushTime;
    private static int pushAge;
    private static int replans;
    private static long replanAt;
    private static final List<String> FAILURES = new ArrayList<>();
    private static final String ONLY = System.getProperty("beyondthecosmos.smoke.only", "");
    private static final boolean FLY = "planfly-round".equals(ONLY), MOON = "planmoon-round".equals(ONLY), MOON_FLY = "planmoonfly-round".equals(ONLY);
    private static final boolean JUPITER = "planjupiter-round".equals(ONLY), JUPITER_FLY = "planjupiterfly-round".equals(ONLY);
    private static final boolean SATURN = "plansaturn-round".equals(ONLY), SATURN_FLY = "plansaturnfly-round".equals(ONLY);
    private static final boolean TITAN = "plantitan-round".equals(ONLY), TITAN_FLY = "plantitanfly-round".equals(ONLY), DIONE_FLY = "plandionefly-round".equals(ONLY),
            TITAN_DOWN = "plantitandown-round".equals(ONLY), TITAN_DOWN_FLY = "plantitandownfly-round".equals(ONLY);
    private static final boolean GANYMEDE = "planganymede-round".equals(ONLY), GANYMEDE_FLY = "planganymedefly-round".equals(ONLY), IO_FLY = "planiofly-round".equals(ONLY),
            GANYMEDE_DOWN = "planganymededown-round".equals(ONLY), GANYMEDE_DOWN_FLY = "planganymededownfly-round".equals(ONLY);
    private static final boolean WORMHOLE = "planwormhole-round".equals(ONLY), WORMHOLE_FLY = "planwormholefly-round".equals(ONLY);
    private static final CelestialBody ROUND = TITAN || TITAN_FLY || DIONE_FLY ? CelestialBodies.SATURN : TITAN_DOWN || TITAN_DOWN_FLY ? CelestialBodies.TITAN
            : GANYMEDE || GANYMEDE_FLY || IO_FLY ? CelestialBodies.JUPITER : GANYMEDE_DOWN || GANYMEDE_DOWN_FLY ? CelestialBodies.GANYMEDE : null;
    private static final double GROWN = CelestialBody.KSP_SCALE;
    private static final double FASTER = Math.sqrt(GROWN);
    private static final boolean CERES = "planceres-round".equals(ONLY), CERES_FLY = "planceresfly-round".equals(ONLY),
            ROCK = "planrock-round".equals(ONLY), ROCK_FLY = "planrockfly-round".equals(ONLY);
    private static int rock = -1, rockTries, clockJumps;
    private static final double LATEST_ROCK_BURN = 6 * 72_000;
    private static int rock() {
        if (rock < 0) rock = smaller(-1);
        return rock;
    }
    private static int smaller(int than) {
        int best = -1;
        for (int i = 0; i < Belt.COUNT; i++) {
            if (than >= 0 && !below(i, than)) continue;
            if (best < 0 || below(best, i)) best = i;
        }
        return best;
    }
    private static boolean below(int one, int other) {
        double a = Belt.size(one), b = Belt.size(other);
        return a < b || a == b && one < other;
    }
    private static boolean otherRock(CelestialBody target) {
        var result = TransferPlanner.last();
        if (!isRock(target) || result == null || result.through().isEmpty() || rockTries >= 12) return false;
        rockTries++;
        int next = smaller(rock());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: the way to %s passes through %s's pull: to %s instead", target.id(), String.join(" and ", result.through()),
                Belt.body(next).id()));
        rock = next;
        return true;
    }
    private static boolean isRock(CelestialBody target) { return target.id().startsWith(Belt.ID); }
    private static boolean tilted(CelestialBody target) { return CelestialBodies.inBelt(target) || isRock(target); }

    static boolean tick(Minecraft game) {
        ticks++;
        had(game.level.getGameTime());
        CosmosClientSmoke.done();
        long now = System.nanoTime();
        var earth = CelestialBodies.EARTH;
        var moon = CelestialBodies.MOON;
        long time = game.level.getGameTime();
        switch (step) {
            case 0 -> {
                if (ROUND == null ? RescaleSmoke.deckInOrbit(game, ticks) : RescaleSmoke.deckRound(game, ticks, ROUND, TransferPlanner.wanted(ROUND) * 1.05)) {
                    double radius = RescaleSmoke.radius();
                    lap = 20 * 2 * Math.PI * Math.sqrt(radius * radius * radius / Gravity.mu(ROUND == null ? earth : ROUND));
                    game.setScreen(new OrbitMapScreen());
                    next();
                    if (FLY) step = 6;
                    if (MOON || MOON_FLY) step = 7;
                    if (JUPITER) step = 14;
                    if (JUPITER_FLY) step = 15;
                    if (CERES) step = 16;
                    if (CERES_FLY) step = 17;
                    if (ROCK) step = 18;
                    if (ROCK_FLY) step = 19;
                    if (SATURN) step = 20;
                    if (SATURN_FLY) step = 21;
                    if (ROUND != null) step = 22;
                    if (WORMHOLE) step = 40;
                    if (WORMHOLE_FLY) step = 41;
                }
            }
            case 40 -> {
                var mouth = CelestialBodies.WORMHOLE;
                if (ticks == 1) {
                    OrbitMapScreen.view(MapWorld.SUN, SaturnOrbit.saturnRadius() * 2.6, 0.5, 1.25);
                    TransferPlanner.plan(CelestialBodies.PANTAGRUEL);
                    System.out.println("COSMOS_SMOKE: plan: to Pantagruel from round Earth: " + TransferPlanner.stage());
                    if (TransferPlanner.stage() != TransferPlanner.Stage.FAILED) fail("from round Earth the way to Pantagruel is not planned (through the wormhole first): " + TransferPlanner.stage());
                    TransferPlanner.plan(CelestialBodies.GARGANTUA);
                    if (TransferPlanner.stage() != TransferPlanner.Stage.FAILED) fail("no way is planned into Gargantua: " + TransferPlanner.stage());
                    TransferPlanner.plan(mouth);
                    deadline = now + 180_000_000_000L;
                    phase = 1;
                    break;
                }
                if (phase == 1 && settled(now)) {
                    planned("to the wormhole", mouth, TransferPlanner.Kind.EJECT, 1, false);
                    var result = TransferPlanner.last();
                    if (result != null) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 380 * FASTER && result.burn() < 1100 * FASTER)) fail("the burn that sets out for the wormhole from low round Earth is 965 blocks a second and some more: " + result.burn());
                        if (!(hours > 30 * FASTER && hours < 1600 * FASTER)) fail("the flight to the wormhole takes days, not " + hours + " hours");
                        if (!Double.isNaN(result.capture())) fail("through the wormhole nothing stays: no capture is planned: " + result.capture());
                        if (!(result.closest() < 1.5 * Gravity.far(mouth, time))) fail("the way must pass near enough the mouth to be trimmed through it on the way: " + result.closest());
                    }
                    if (!NavTarget.is(mouth)) fail("planning the way to the wormhole must make it the navigation target");
                    phase = 2; ticks = 100;
                }
                if (phase == 2 && ticks == 130) { shoot(game, "plan-wormhole.png"); return finish(game); }
            }
            case 41 -> {
                if (through(game, now, time)) return finish(game);
            }
            case 1 -> {
                if (ticks == 2) OrbitMapScreen.view(MapWorld.EARTH, moon.center(time).distanceTo(earth.center(time)) * 2.8, 0.5, 1.1);
                if (ticks == 30) {
                    float[] at = OrbitMapScreen.worldShown(MapWorld.MOON);
                    if (at == null || game.screen == null) { fail("the Moon must be on the map to click on"); return finish(game); }
                    game.screen.mouseClicked(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                    game.screen.mouseReleased(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: a right click on the Moon at %.0f, %.0f: the menu %s", at[0], at[1],
                            OrbitMapScreen.menuShown() == null ? "did not open" : "opened"));
                }
                if (ticks == 34) shoot(game, "plan-1-menu.png");
                if (ticks == 38) {
                    float[] line = OrbitMapScreen.menuShown(1);
                    if (line == null || game.screen == null) fail("a right click on the Moon must offer to set it as the target");
                    else {
                        targetWas = NavTarget.is(moon);
                        game.screen.mouseClicked(line[0], line[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                        game.screen.mouseReleased(line[0], line[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                        boolean is = NavTarget.is(moon);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: the menu's target line clicked: the Moon %s the target (it %s before)", is ? "is" : "is not", targetWas ? "was" : "was not"));
                        if (is == targetWas) fail("a click on the menu's target line must set the Moon as the target, or let it go");
                        if (OrbitMapScreen.menuShown() != null) fail("a click on the menu's target line must shut the menu");
                        NavTarget.set(targetWas ? moon : null);
                    }
                }
                if (ticks == 42) {
                    float[] at = OrbitMapScreen.worldShown(MapWorld.MOON);
                    if (at == null || game.screen == null) { fail("the Moon must be on the map to click on"); return finish(game); }
                    game.screen.mouseClicked(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                    game.screen.mouseReleased(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                }
                if (ticks == 48) {
                    float[] line = OrbitMapScreen.menuShown();
                    if (line == null) { fail("a right click on a world must open the menu to plan the way there"); return finish(game); }
                    game.screen.mouseClicked(line[0], line[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                    game.screen.mouseReleased(line[0], line[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                    if (OrbitMapScreen.menuShown() != null) fail("a click on the menu's line must shut the menu");
                    if (TransferPlanner.stage() != TransferPlanner.Stage.WORKING && TransferPlanner.stage() != TransferPlanner.Stage.DONE)
                        fail("a click on \"Maneuver to the Moon\" must set the planner to work: " + TransferPlanner.stage());
                    deadline = now + 90_000_000_000L;
                    phase = 1;
                    break;
                }
                if (phase == 1 && settled(now)) {
                    planned("to the Moon, by the menu", moon, TransferPlanner.Kind.DIRECT, 2);
                    phase = 2; ticks = 100;
                }
                if (phase == 2 && ticks == 130) { shoot(game, "plan-2-moon.png"); next(); }
            }
            case 2, 3, 4, 8, 9, 10 -> {
                CelestialBody target = step % 6 == 2 ? CelestialBodies.VENUS : step % 6 == 3 ? CelestialBodies.MARS : CelestialBodies.MERCURY;
                if (ticks == 1) {
                    OrbitMapScreen.view(MapWorld.SUN, MarsOrbit.marsRadius() * 3.2, 0.5, 1.25);
                    TransferPlanner.plan(target);
                    deadline = now + 120_000_000_000L;
                    phase = 1;
                    break;
                }
                if (phase == 1 && settled(now)) {
                    boolean fromMoon = step > 4;
                    planned((fromMoon ? "from the Moon to " : "to ") + target.id(), target, TransferPlanner.Kind.EJECT, nodesPlanned(), !fromMoon);
                    var result = TransferPlanner.last();
                    if (fromMoon && result != null && !(result.burn() > 20 * FASTER && result.burn() < 250 * FASTER))
                        fail("from round the Moon the burn that sets out for " + target.id() + " is a third or so of the one out of a low orbit round Earth: " + result.burn());
                    phase = 2; ticks = 100;
                }
                if (phase == 2 && ticks == 130) {
                    shoot(game, "plan-" + (step + 1) + "-" + target.id() + ".png");
                    if (step == 2 && !ManeuverNodes.nodes().isEmpty()) { phase = 3; ticks = 200; } else next();
                }
                if (phase == 3 && ticks == 201) {
                    var node = ManeuverNodes.nodes().get(0);
                    keptTime = node.time();
                    keptFrom = node.at().subtract(earth.center(node.time())).normalize();
                    var here = ManeuverNodes.actualAt(time);
                    double radius = RescaleSmoke.radius(), speed = Math.sqrt(Gravity.mu(earth) / radius);
                    double angle = Math.atan2(-here.at().z, here.at().x) + Math.toRadians(40);
                    Vec3 at = new Vec3(radius * Math.cos(angle), 0, -radius * Math.sin(angle)), velocity = new Vec3(-speed * Math.sin(angle), 0, -speed * Math.cos(angle));
                    RescaleSmoke.moving();
                    aboardAgain = false;
                    CosmosClientSmoke.server(player -> RescaleSmoke.put(player, at, velocity));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: the burn for Venus stands %.0f ticks ahead; the craft put 40 degrees on in its orbit (a lap is %.0f ticks)", keptTime - time, lap));
                }
                if (phase == 3 && ticks > 201 && !aboardAgain) aboardAgain = RescaleSmoke.settledAfterPut(game, ticks - 201);
                if (phase == 3 && ticks >= 360 && aboardAgain) {
                    var nodes = ManeuverNodes.nodes();
                    if (nodes.isEmpty()) { fail("the plan must still stand after the craft was moved"); next(); break; }
                    var node = nodes.get(0);
                    var there = ManeuverNodes.actualAt(node.time());
                    Vec3 from = there.at().subtract(earth.center(node.time())).normalize();
                    double off = Math.toDegrees(Math.acos(Math.clamp(from.dot(keptFrom), -1, 1))), moved = node.time() - keptTime;
                    double share = (moved + lap * 40 / 360) / lap, whole = Math.abs(share - Math.rint(share)) * lap;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: kept on time: the node moved %.0f ticks (40 degrees is %.0f, a lap %.0f); the craft will be %.2f degrees from the place planned at its moment; its burn %.1f blocks a second",
                            moved, lap * 40 / 360, lap, off, node.deltaV()));
                    if (whole > 0.01 * lap) fail("a burn out of an orbit must be kept on time: the craft moved 40 degrees on, the node " + moved + " ticks");
                    if (off > 1.5) fail("kept on time, the burn must stand where in the orbit it was planned: " + off + " degrees off");
                    next();
                }
            }
            case 5 -> {
                if (flown(game, earth, moon, now, time)) return finish(game);
            }
            case 6 -> {
                if (flown(game, earth, CelestialBodies.VENUS, now, time)) return finish(game);
            }
            case 7 -> {
                double radius = TransferPlanner.wanted(moon) * 1.05;
                if (ticks == 2) {
                    double speed = Math.sqrt(Gravity.mu(moon) / radius);
                    RescaleSmoke.moving();
                    aboardAgain = false;
                    CosmosClientSmoke.server(player -> {
                        double then = player.serverLevel().getGameTime();
                        RescaleSmoke.put(player, moon.center(then).add(radius, 0, 0), moon.orbitalVelocity(then).scale(20).add(0, 0, -speed));
                    });
                }
                if (ticks > 2 && !aboardAgain) aboardAgain = RescaleSmoke.settledAfterPut(game, ticks - 2);
                if (ticks >= 120 && aboardAgain) {
                    var here = ManeuverNodes.actualAt(time);
                    var ruler = here == null ? null : Gravity.ruler(here.at(), time);
                    if (ruler == null || ruler.body() != moon) { fail("the craft must be round the Moon to plan from there: " + (ruler == null ? "not known" : ruler.name())); return finish(game); }
                    Orbit orbit = Orbit.of(ruler.mu(), here.at().subtract(ruler.center()), here.velocity().subtract(ruler.velocity().scale(20)));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: round the Moon from %.0f to %.0f blocks from its middle (put at %.0f; its ground at %.0f), a lap %.0f s",
                            orbit.lowest(), orbit.highest(), radius, moon.halfSize(), orbit.closed() ? orbit.period() : -1));
                    if (!orbit.closed() || orbit.lowest() < moon.halfSize() || orbit.highest() > 1.2 * radius) { fail("put round the Moon, the craft must be in a low orbit there"); return finish(game); }
                    next();
                    if (MOON_FLY) step = 12;
                }
            }
            case 11 -> {
                if (flown(game, moon, earth, now, time)) { next(); step = 13; }
            }
            case 13 -> {
                if (kept(game, now, time)) return finish(game);
            }
            case 12 -> {
                if (flown(game, moon, CelestialBodies.VENUS, now, time)) return finish(game);
            }
            case 14 -> {
                var jupiter = CelestialBodies.JUPITER;
                if (ticks == 1) {
                    OrbitMapScreen.view(MapWorld.SUN, JupiterOrbit.jupiterRadius() * 2.6, 0.5, 1.25);
                    TransferPlanner.plan(jupiter);
                    deadline = now + 180_000_000_000L;
                    phase = 1;
                    break;
                }
                if (phase == 1 && settled(now)) {
                    planned("to jupiter", jupiter, TransferPlanner.Kind.EJECT, nodesPlanned());
                    var result = TransferPlanner.last();
                    if (result != null) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 400 * FASTER && result.burn() < 900 * FASTER)) fail("the burn that sets out for Jupiter from low round Earth is 973 blocks a second and some more: " + result.burn());
                        if (!(hours > 20 * FASTER && hours < 950 * FASTER)) fail("the flight to Jupiter takes days, not " + hours + " hours");
                        if (!(result.capture() > 1150 && result.capture() < 1800)) fail("the capture low round Jupiter is some 1,220 blocks a second and a little more: " + result.capture());
                    }
                    phase = 2; ticks = 100;
                }
                if (phase == 2 && ticks == 130) { shoot(game, "plan-jupiter.png"); return finish(game); }
            }
            case 15 -> {
                if (flown(game, earth, CelestialBodies.JUPITER, now, time)) return finish(game);
            }
            case 16, 18 -> {
                CelestialBody target = step == 16 ? CelestialBodies.CERES : Belt.body(rock());
                if (ticks == 1) {
                    OrbitMapScreen.view(MapWorld.SUN, BeltOrbit.au() * 8, 0.5, 1.25);
                    TransferPlanner.plan(target);
                    deadline = now + 180_000_000_000L;
                    phase = 1;
                    break;
                }
                if (phase == 1 && settled(now)) {
                    if (otherRock(target)) { ticks = 0; break; }
                    check("to " + target.id(), target, TransferPlanner.Kind.EJECT, nodesPlanned(), false);
                    var result = TransferPlanner.last();
                    if (result != null) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 380 * FASTER && result.burn() < 1300 * FASTER)) fail("the burn that sets out for the belt from low round Earth is 1,045 blocks a second and some more: " + result.burn());
                        if (!(hours > 20 * FASTER && hours < 900 * FASTER)) fail("the flight to the belt takes days, not " + hours + " hours");
                        if (!Double.isNaN(result.capture()) && !(result.capture() > 2 && result.capture() < 600 * FASTER)) fail("the burn that stays at " + target.id() + " is some tens of blocks a second: " + result.capture());
                    }
                    phase = 2; ticks = 100;
                }
                if (phase == 2 && ticks == 130) { shoot(game, "plan-" + (step == 16 ? "ceres" : "rock") + ".png"); return finish(game); }
            }
            case 17 -> {
                if (flown(game, earth, CelestialBodies.CERES, now, time)) return finish(game);
            }
            case 19 -> {
                if (flown(game, earth, Belt.body(rock()), now, time)) return finish(game);
            }
            case 20 -> {
                var saturn = CelestialBodies.SATURN;
                if (ticks == 1) {
                    OrbitMapScreen.view(MapWorld.SUN, SaturnOrbit.saturnRadius() * 2.6, 0.5, 1.25);
                    TransferPlanner.plan(CelestialBodies.TITAN);
                    System.out.println("COSMOS_SMOKE: plan: to Titan from round Earth: " + TransferPlanner.stage());
                    if (TransferPlanner.stage() != TransferPlanner.Stage.FAILED) fail("from round Earth the way to Titan is not planned (it is planned from round Saturn): " + TransferPlanner.stage());
                    TransferPlanner.plan(saturn);
                    deadline = now + 180_000_000_000L;
                    phase = 1;
                    break;
                }
                if (phase == 1 && settled(now)) {
                    planned("to saturn", saturn, TransferPlanner.Kind.EJECT, nodesPlanned());
                    var result = TransferPlanner.last();
                    if (result != null) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 400 * FASTER && result.burn() < 1100 * FASTER)) fail("the burn that sets out for Saturn from low round Earth is 973 blocks a second and some more: " + result.burn());
                        if (!(hours > 30 * FASTER && hours < 1600 * FASTER)) fail("the flight to Saturn takes days, not " + hours + " hours");
                        if (!(result.capture() > 1250 && result.capture() < 2100)) fail("the capture low round Saturn is some 1,330 blocks a second and a little more: " + result.capture());
                    }
                    phase = 2; ticks = 100;
                }
                if (phase == 2 && ticks == 130) { shoot(game, "plan-saturn.png"); return finish(game); }
            }
            case 21 -> {
                if (flown(game, earth, CelestialBodies.SATURN, now, time)) return finish(game);
            }
            case 22 -> {
                if (ticks == 100) {
                    if (!round(game, ROUND, RescaleSmoke.radius(), time)) return finish(game);
                    next();
                    if (TITAN_FLY) step = 24;
                    if (DIONE_FLY) step = 25;
                    if (TITAN_DOWN) step = 26;
                    if (TITAN_DOWN_FLY) step = 27;
                    if (GANYMEDE) step = 28;
                    if (GANYMEDE_FLY) step = 29;
                    if (IO_FLY) step = 30;
                    if (GANYMEDE_DOWN) step = 31;
                    if (GANYMEDE_DOWN_FLY) step = 32;
                }
            }
            case 28 -> {
                var ganymede = CelestialBodies.GANYMEDE;
                var io = CelestialBodies.IO;
                if (phase == 0 && ticks == 1) {
                    OrbitMapScreen.view(MapWorld.JUPITER, CelestialBodies.CALLISTO_ORBIT.farthest() * 4.2, 0.5, 1.25);
                    TransferPlanner.plan(ganymede);
                    deadline = now + 180_000_000_000L;
                    phase = 1;
                    break;
                }
                if (phase == 1 && settled(now)) {
                    planned("from round jupiter to ganymede", ganymede, TransferPlanner.Kind.DIRECT, 2);
                    var result = TransferPlanner.last();
                    if (result != null) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 940 && result.burn() < 1140)) fail("the burn that sets out for Ganymede from low round Jupiter is some 1,040 blocks a second: " + result.burn());
                        if (!(hours > 5 * GROWN && hours < 10 * GROWN)) fail("the flight from Jupiter out to Ganymede takes some 43 hours, not " + hours);
                        if (!(result.capture() > 290 && result.capture() < 440)) fail("the capture low round Ganymede is some 360 blocks a second: " + result.capture());
                    }
                    phase = 2; ticks = 100;
                }
                if (phase == 2 && ticks == 130) {
                    shoot(game, "plan-ganymede.png");
                    TransferPlanner.plan(io);
                    deadline = now + 180_000_000_000L;
                    phase = 3;
                    break;
                }
                if (phase == 3 && settled(now)) {
                    planned("from round jupiter to io", io, TransferPlanner.Kind.DIRECT, 2);
                    var result = TransferPlanner.last();
                    if (result != null) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 750 && result.burn() < 930)) fail("the burn that sets out for Io from low round Jupiter is some 840 blocks a second: " + result.burn());
                        if (!(hours > 1.5 * GROWN && hours < 2.8 * GROWN)) fail("the flight from Jupiter out to Io takes twelve hours or so, not " + hours);
                        if (!(result.capture() > 330 && result.capture() < 490)) fail("the capture low round Io is some 410 blocks a second: " + result.capture());
                    }
                    phase = 4; ticks = 100;
                }
                if (phase == 4 && ticks == 130) {
                    shoot(game, "plan-io.png");
                    TransferPlanner.plan(CelestialBodies.TITAN);
                    System.out.println("COSMOS_SMOKE: plan: to Titan from round Jupiter: " + TransferPlanner.stage());
                    if (TransferPlanner.stage() != TransferPlanner.Stage.FAILED) fail("from round Jupiter the way to Titan is not planned (it is planned from round Saturn): " + TransferPlanner.stage());
                    return finish(game);
                }
            }
            case 31 -> {
                var jupiter = CelestialBodies.JUPITER;
                if (phase == 0 && ticks == 1) {
                    OrbitMapScreen.view(MapWorld.JUPITER, CelestialBodies.CALLISTO_ORBIT.farthest() * 4.2, 0.5, 1.25);
                    TransferPlanner.plan(jupiter);
                    deadline = now + 180_000_000_000L;
                    phase = 6;
                    break;
                }
                if (phase == 6 && settled(now)) {
                    planned("from round ganymede down to jupiter", jupiter, TransferPlanner.Kind.EJECT, nodesPlanned(), false);
                    var result = TransferPlanner.last();
                    if (result != null && TransferPlanner.stage() == TransferPlanner.Stage.DONE) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 290 && result.burn() < 440)) fail("the burn out of a low orbit round Ganymede down to Jupiter is some 380 blocks a second: " + result.burn());
                        if (!(hours > 5 * GROWN && hours < 10 * GROWN)) fail("the flight from Ganymede down to Jupiter takes some 43 hours, not " + hours);
                        if (!Double.isNaN(result.capture()) && !(result.capture() > 950 && result.capture() < 1200)) fail("the capture low round Jupiter from Ganymede's way is some 1,070 blocks a second: " + result.capture());
                    }
                    phase = 7; ticks = 100;
                }
                if (phase == 7 && ticks == 130) {
                    shoot(game, "plan-ganymede-down.png");
                    TransferPlanner.plan(CelestialBodies.MARS);
                    System.out.println("COSMOS_SMOKE: plan: to Mars from round Ganymede: " + TransferPlanner.stage());
                    if (TransferPlanner.stage() != TransferPlanner.Stage.FAILED) fail("from round Ganymede only the way down to Jupiter is planned: to Mars " + TransferPlanner.stage());
                    TransferPlanner.plan(CelestialBodies.IO);
                    if (TransferPlanner.stage() != TransferPlanner.Stage.FAILED) fail("from round Ganymede another moon is not planned to (from round Jupiter it is): to Io " + TransferPlanner.stage());
                    return finish(game);
                }
            }
            case 32 -> {
                if (flown(game, CelestialBodies.GANYMEDE, CelestialBodies.JUPITER, now, time)) return finish(game);
            }
            case 29 -> {
                if (flown(game, CelestialBodies.JUPITER, CelestialBodies.GANYMEDE, now, time)) return finish(game);
            }
            case 30 -> {
                if (flown(game, CelestialBodies.JUPITER, CelestialBodies.IO, now, time)) return finish(game);
            }
            case 23 -> {
                var saturn = CelestialBodies.SATURN;
                var titan = CelestialBodies.TITAN;
                var dione = CelestialBodies.DIONE;
                if (phase == 0 && ticks == 1) {
                    OrbitMapScreen.view(MapWorld.SATURN, CelestialBodies.IAPETUS_ORBIT.farthest() * 4.2, 0.5, 1.25);
                    TransferPlanner.plan(titan);
                    deadline = now + 180_000_000_000L;
                    phase = 1;
                    break;
                }
                if (phase == 1 && settled(now)) {
                    planned("from round saturn to titan", titan, TransferPlanner.Kind.DIRECT, 2);
                    var result = TransferPlanner.last();
                    if (result != null) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 1000 && result.burn() < 1300)) fail("the burn that sets out for Titan from low round Saturn is some 1,140 blocks a second: " + result.burn());
                        if (!(hours > 6 * GROWN && hours < 14 * GROWN)) fail("the flight from Saturn out to Titan takes some 56 hours, not " + hours);
                        if (!(result.capture() > 280 && result.capture() < 470)) fail("the capture low round Titan is some 360 blocks a second: " + result.capture());
                    }
                    phase = 2; ticks = 100;
                }
                if (phase == 2 && ticks == 130) {
                    shoot(game, "plan-titan.png");
                    TransferPlanner.plan(dione);
                    deadline = now + 180_000_000_000L;
                    phase = 3;
                    break;
                }
                if (phase == 3 && settled(now)) {
                    planned("from round saturn to dione", dione, TransferPlanner.Kind.DIRECT, 2);
                    var result = TransferPlanner.last();
                    if (result != null) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 820 && result.burn() < 1010)) fail("the burn that sets out for Dione from low round Saturn is some 910 blocks a second: " + result.burn());
                        if (!(hours > 1.2 * GROWN && hours < 2.7 * GROWN)) fail("the flight from Saturn out to Dione takes eleven hours or so, not " + hours);
                        if (!(result.capture() > 460 && result.capture() < 660)) fail("the capture low round Dione is some 540 blocks a second: " + result.capture());
                    }
                    phase = 4; ticks = 100;
                }
                if (phase == 4 && ticks == 130) { shoot(game, "plan-dione.png"); return finish(game); }
            }
            case 26 -> {
                var saturn = CelestialBodies.SATURN;
                var dione = CelestialBodies.DIONE;
                if (phase == 0 && ticks == 1) {
                    OrbitMapScreen.view(MapWorld.SATURN, CelestialBodies.IAPETUS_ORBIT.farthest() * 4.2, 0.5, 1.25);
                    TransferPlanner.plan(saturn);
                    deadline = now + 180_000_000_000L;
                    phase = 6;
                    break;
                }
                if (phase == 6 && settled(now)) {
                    planned("from round titan down to saturn", saturn, TransferPlanner.Kind.EJECT, nodesPlanned(), false);
                    var result = TransferPlanner.last();
                    if (result != null && TransferPlanner.stage() == TransferPlanner.Stage.DONE) {
                        double hours = result.flight() / 72_000;
                        if (!(result.burn() > 280 && result.burn() < 470)) fail("the burn out of a low orbit round Titan down to Saturn is some 370 blocks a second: " + result.burn());
                        if (!(hours > 6 * GROWN && hours < 14 * GROWN)) fail("the flight from Titan down to Saturn takes some 56 hours, not " + hours);
                        if (!Double.isNaN(result.capture()) && !(result.capture() > 1000 && result.capture() < 1400)) fail("the capture low round Saturn from Titan's way is some 1,170 blocks a second: " + result.capture());
                    }
                    phase = 7; ticks = 100;
                }
                if (phase == 7 && ticks == 130) {
                    shoot(game, "plan-titan-down.png");
                    TransferPlanner.plan(CelestialBodies.MARS);
                    System.out.println("COSMOS_SMOKE: plan: to Mars from round Titan: " + TransferPlanner.stage());
                    if (TransferPlanner.stage() != TransferPlanner.Stage.FAILED) fail("from round Titan only the way down to Saturn is planned: to Mars " + TransferPlanner.stage());
                    TransferPlanner.plan(dione);
                    if (TransferPlanner.stage() != TransferPlanner.Stage.FAILED) fail("from round Titan another moon is not planned to (from round Saturn it is): to Dione " + TransferPlanner.stage());
                    return finish(game);
                }
            }
            case 27 -> {
                if (flown(game, CelestialBodies.TITAN, CelestialBodies.SATURN, now, time)) return finish(game);
            }
            case 24 -> {
                if (flown(game, CelestialBodies.SATURN, CelestialBodies.TITAN, now, time)) return finish(game);
            }
            case 25 -> {
                if (flown(game, CelestialBodies.SATURN, CelestialBodies.DIONE, now, time)) return finish(game);
            }
            default -> { return true; }
        }
        return false;
    }

    private static boolean throughSaturnsMouth;
    private static boolean targetWas;
    private static int ridesBefore;
    private static int transitsBefore;
    private static boolean rideTold;
    private static String deckWhy = "";
    private static volatile boolean stalled;
    private static long askedBefore;
    private static void watchDeck(Minecraft game, String where) {
        String why = SableCrew.why;
        if (why.equals(deckWhy)) return;
        deckWhy = why;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through (%s): the deck: %s; the player at %s in %s, flying %s, going %s a tick",
                where, why, game.player.position(), SpaceFrame.at(game.player.position()).id(), game.player.getAbilities().flying,
                game.player.getDeltaMovement()));
        CosmosClientSmoke.server(player -> System.out.println(String.format(Locale.ROOT,
                "COSMOS_SMOKE: plan: through (%s), the server: the player at %s; deck told %s; aboard %s; Sable has them on %s",
                where, player.position(), DeckSpot.craft(player) != null, CraftShift.aboard(player) != null,
                SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) != null)));
    }
    private static boolean through(Minecraft game, long now, long time) {
        var state = TimeWarpClient.state();
        var mouth = CelestialBodies.WORMHOLE;
        var earth = CelestialBodies.EARTH;
        var here = ManeuverNodes.actualAt(time);
        var ruling = here == null ? earth : Gravity.ruler(here.at(), time).body();
        switch (phase) {
            case 0 -> {
                OrbitMapScreen.view(MapWorld.SUN, SaturnOrbit.saturnRadius() * 2.6, 0.5, 1.25);
                throughSaturnsMouth = false;
                ridesBefore = ThroatRide.rides;
                transitsBefore = WormholeTransit.transits;
                rideTold = false;
                stalled = false;
                askedBefore = WormholeTransit.askedAt;
                TransferPlanner.plan(mouth);
                deadline = now + 180_000_000_000L;
                phase = 1;
            }
            case 1 -> {
                if (!settled(now)) break;
                if (!planned("to the wormhole, to be flown", mouth, TransferPlanner.Kind.EJECT, 1, false)) return true;
                TimeWarpClient.warpToNode();
                shoot(game, "planwormhole-1-planned.png");
                deadline = now + 300_000_000_000L;
                phase = 2;
            }
            case 2, 5, 10 -> {
                var nodes = ManeuverNodes.nodes();
                if (nodes.isEmpty()) { fail("the plan through the wormhole must stand till its burn (phase " + phase + ")"); return true; }
                var node = nodes.get(0);
                if (node.time() - time <= 0.5 && state.rails() == 0) {
                    var burn = ManeuverNodes.next();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: at the node (phase %d): %.2f blocks a second to burn (planned %.2f)", phase, burn.deltaV().length(), node.deltaV()));
                    if (phase == 2) burned(burn.deltaV().add(node.alongWay().scale(-2)).add(node.out().scale(1.5)), time);
                    else if (phase == 5) { Vec3 push = burn.deltaV(); CosmosClientSmoke.server(player -> RescaleSmoke.push(player, push)); }
                    else burned(burn.deltaV(), time);
                    ManeuverNodes.clear();
                    phase = phase == 2 ? 3 : phase == 5 ? 6 : 11;
                    ticks = 100;
                } else if (now > deadline) { fail("a node on the way through the wormhole never came (phase " + phase + "): " + (node.time() - time) + " ticks ahead, " + state); return true; }
            }
            case 3, 8, 14 -> {
                if (ticks < 160) break;
                TransferPlanner.plan(mouth);
                deadline = now + 180_000_000_000L;
                phase++;
            }
            case 4, 9, 15 -> {
                if (!settled(now)) break;
                var result = TransferPlanner.last();
                String where = phase == 4 ? "in Earth's pull" : phase == 9 ? "out of Earth's pull" : "in Saturn's pull";
                if (TransferPlanner.stage() != TransferPlanner.Stage.DONE || result == null || result.kind() != TransferPlanner.Kind.CORRECT) {
                    fail("the course through the wormhole must be trimmed " + where + " (" + TransferPlanner.stage() + ")");
                    return true;
                }
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: trimmed %s: burn %.2f blocks a second, passing %.0f blocks from the mouth's middle (%.0f wanted), %.1f h on; %d flights tried",
                        where, result.burn(), result.closest(), result.wanted(), result.flight() / 72_000, result.tried()));
                if (phase == 4 && !(result.burn() < 10)) fail("a burn 2 blocks a second short and 1.5 out is trimmed with a small burn while still in Earth's pull: " + result.burn());
                if (phase == 4) shoot(game, "planwormhole-2-trim.png");
                if (Double.isNaN(result.leaveIn())) { phase = phase == 4 ? 6 : 11; ticks = 100; break; }
                TimeWarpClient.warpToNode();
                deadline = now + 300_000_000_000L;
                phase = phase == 4 ? 5 : 10;
            }
            case 6, 11 -> {
                if (ticks < 140) break;
                TimeWarpClient.ask(1, TimeWarp.MOST_RAILS);
                deadline = now + 600_000_000_000L;
                phase = phase == 6 ? 7 : 12;
            }
            case 7 -> {
                if (ticks % 200 == 0 && here != null) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: leaving Earth: %.0f blocks from it, in %s's pull, %s",
                        here.at().distanceTo(earth.center(time)), ruling == null ? "the Sun" : ruling.id(), state));
                if (ruling != earth && state.askedRails() > 0) TimeWarpClient.ask(1, 0);
                if (ruling != earth && state.rails() == 0 && state.askedRails() == 0) { phase = 8; ticks = 100; }
                else if (now > deadline) { fail("the craft never left Earth's pull on its way to the wormhole: " + state); return true; }
            }
            case 12 -> {
                double apart = here == null ? Double.NaN : here.at().distanceTo(mouth.center(time));
                if (ticks % 200 == 0) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: on the way: %.0f blocks from the mouth, in %s's pull, %s", apart,
                        ruling == null ? "the Sun" : ruling.id(), state));
                if (!throughSaturnsMouth && ruling == CelestialBodies.SATURN && apart > 3_000_000) {
                    throughSaturnsMouth = true;
                    TimeWarpClient.ask(1, 0);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: in Saturn's pull %.0f blocks from the mouth: the course trimmed once more", apart));
                    phase = 13;
                    break;
                }
                if (state.rails() == 0 && state.askedRails() == 0 && apart < 2_000_000) {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: the warp ended %.0f blocks from the mouth's middle", apart));
                    deadline = now + 240_000_000_000L;
                    phase = 16;
                    break;
                }
                if (state.rails() == 0 && state.askedRails() == 0 && ticks % 200 == 0) {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: the warp ended %.0f blocks from the mouth: asked for again", apart));
                    TimeWarpClient.ask(1, TimeWarp.MOST_RAILS);
                }
                if (now > deadline) { fail("the craft never came to the wormhole: " + apart + " blocks from it, " + state); return true; }
            }
            case 13 -> {
                if (state.rails() == 0 && state.askedRails() == 0) { phase = 14; ticks = 100; }
            }
            case 16 -> {
                watchDeck(game, "going in");
                if (!stalled) CosmosClientSmoke.server(player -> {
                    if (stalled || WormholeTransit.askedAt == askedBefore) return;
                    long since = player.level().getGameTime() - WormholeTransit.askedAt;
                    if (since < 76) return;
                    stalled = true;
                    long start = System.nanoTime();
                    player.server.saveEverything(true, false, true);
                    try { Thread.sleep(600); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: the server saved and held up %.0f ms, %d ticks after the move through was asked for",
                            (System.nanoTime() - start) / 1e6, since));
                });
                if (ThroatRide.rides > ridesBefore && !rideTold) {
                    rideTold = true;
                    System.out.println("COSMOS_SMOKE: plan: through: into the mouth, the ride down the throat begun");
                }
                if (WormholeTransit.transits > transitsBefore) {
                    if (!rideTold) fail("going into the mouth, the ride down the throat must begin before the move across is made");
                    phase = 17;
                    ticks = 0;
                    break;
                }
                if (ticks % 100 == 0 && here != null) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: %.0f blocks from the mouth's middle, going %.0f blocks a second against it",
                        here.at().distanceTo(mouth.center(time)), here.velocity().subtract(mouth.orbitalVelocity(time).scale(20)).length()));
                if (now > deadline) { fail("flown as planned, the craft must go through the wormhole: it never did"); return true; }
            }
            case 17 -> {
                watchDeck(game, "through");
                if (ticks <= 40 && ticks % 5 == 0) {
                    var id = SableCrew.heldCraft();
                    Vec3 craftAt = null;
                    if (id != null && SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                            && crafts.getSubLevel(id) instanceof ClientSubLevel craft) {
                        var p = craft.logicalPose().position();
                        craftAt = new Vec3(p.x(), p.y(), p.z());
                    }
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through, tick %d: the player at %s (%s), the craft held to %s; the deck: %s",
                            ticks, game.player.position(), SpaceFrame.at(game.player.position()).id(), craftAt == null ? "none" : craftAt.toString(),
                            SableCrew.why));
                }
                if (ticks == (int) (20 * 3)) CosmosClientSmoke.captureWithGui("planwormhole-3-throat.png");
                if (ticks < 20 * ThroatRide.SECONDS + 20 || ThroatRide.riding()) break;
                Vec3 at = SpaceFrame.toTrue(game.player.position(), time), far = CelestialBodies.FAR_WORMHOLE.center(time);
                boolean aboard = SableCrew.aboard(game.player);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: through: out of the far mouth, %.0f blocks from its middle, in %s's system, %s",
                        at.distanceTo(far), StarSystem.of(at).starName(), aboard ? "on the deck" : "NOT on the deck"));
                if (StarSystem.of(at) != StarSystem.GARGANTUA) fail("flown through the wormhole, the craft must come out in Gargantua's system");
                else if (!(at.distanceTo(far) < 400_000)) fail("flown through the wormhole, the craft must come out by the far mouth: " + at.distanceTo(far));
                if (!aboard) fail("flown through the wormhole, the player must still be on the deck");
                shoot(game, "planwormhole-4-gargantua.png");
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static boolean flown(Minecraft game, CelestialBody from, CelestialBody target, long now, long time) {
        var state = TimeWarpClient.state();
        var earth = CelestialBodies.EARTH;
        var moon = CelestialBodies.MOON;
        watchDeck(game, "to " + target.id());
        boolean saturnMoon = CelestialBodies.planetMoon(target), fromSaturnMoon = CelestialBodies.planetMoon(from);
        boolean jovian = CelestialBodies.jupiterMoon(target) || CelestialBodies.jupiterMoon(from);
        boolean planet = CelestialBodies.parent(target) != from && CelestialBodies.parent(from) != target, leaves = planet || CelestialBodies.parent(from) != null;
        String name = target.id(), shots = from == moon ? "planmoon-" + name + "-" : fromSaturnMoon ? "plan" + from.id() + "down-" : planet ? "planfly-" : saturnMoon ? "plan" + name + "-" : "plan-";
        int shot = from == moon || planet || saturnMoon || fromSaturnMoon ? 0 : 4;
        if (phase == 0) {
            if (now < replanAt) return false;
            if (jovian) OrbitMapScreen.view(MapWorld.JUPITER, CelestialBodies.CALLISTO_ORBIT.farthest() * 4.2, 0.5, 1.25);
            else if (saturnMoon || fromSaturnMoon) OrbitMapScreen.view(MapWorld.SATURN, CelestialBodies.IAPETUS_ORBIT.farthest() * 4.2, 0.5, 1.25);
            else if (target == CelestialBodies.JUPITER) OrbitMapScreen.view(MapWorld.SUN, JupiterOrbit.jupiterRadius() * 2.6, 0.5, 1.25);
            else if (target == CelestialBodies.SATURN) OrbitMapScreen.view(MapWorld.SUN, SaturnOrbit.saturnRadius() * 2.6, 0.5, 1.25);
            else if (planet) OrbitMapScreen.view(MapWorld.SUN, MarsOrbit.marsRadius() * 3.2, 0.5, 1.25);
            else OrbitMapScreen.view(MapWorld.EARTH, moon.center(time).distanceTo(earth.center(time)) * 2.8, 0.5, 1.1);
            trimmedInside = !planet;
            wasOut = false;
            trims = 0;
            inside = 0;
            insideBurned = 0;
            trimmedInEarth = false;
            trimmedPast = trimmedNear = false;
            passing = null;
            checkRail = null;
            TransferPlanner.plan(target);
            deadline = now + 120_000_000_000L;
            phase = 1;
            return false;
        }
        if (phase == 1 && settled(now)) {
            if (otherRock(target)) { phase = 0; return false; }
            if (TransferPlanner.stage() == TransferPlanner.Stage.FAILED && ManeuverNodes.nodes().isEmpty() && replans < 3) {
                replans++;
                replanAt = now + 1_000_000_000L;
                System.out.println("COSMOS_SMOKE: plan: the planner had no orbit to plan from yet (asked " + replans + " time(s)): asking again in a second");
                phase = 0;
                return false;
            }
            replans = 0;
            if (!check("from " + from.id() + " to " + name + ", to be flown", target, CelestialBodies.parent(target) == from ? TransferPlanner.Kind.DIRECT : TransferPlanner.Kind.EJECT,
                    planet ? nodesPlanned() : 2, !(from == moon && planet) && !tilted(target))) return true;
            var node = ManeuverNodes.nodes().get(0);
            double burnAhead = node.time() - time;
            if (isRock(target) && burnAhead > LATEST_ROCK_BURN && clockJumps < 2) {
                clockJumps++;
                double jump = burnAhead - 72_000;
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: the burn for %s is %.0f ticks ahead (%.0f hours): the space clock set on %.0f ticks, the way planned afresh from there",
                        name, burnAhead, burnAhead / 72_000, jump));
                ManeuverNodes.clear();
                CosmosClientSmoke.server(player -> SpaceTime.set(player.server, SpaceTime.saved(player.server) + jump));
                replanAt = now + 3_000_000_000L;
                phase = 0;
                return false;
            }
            boolean warping = TimeWarpClient.warpToNode();
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: the burn for %s is %.0f ticks ahead: %s", name, node.time() - time, warping ? "warping to it" : "waited for"));
            if (leaves) shoot(game, shots + "1-planned.png");
            deadline = now + (from == moon && planet ? 900_000_000_000L : 300_000_000_000L);
            phase = 2;
            return false;
        }
        if (phase == 2) {
            var nodes = ManeuverNodes.nodes();
            if (nodes.isEmpty()) { fail("the plan must stand till its burn"); return true; }
            var node = nodes.get(0);
            if (node.time() - time <= 0.5 && state.rails() == 0) {
                var burn = ManeuverNodes.next();
                double short_ = tilted(target) ? 0.3 : 2, out_ = tilted(target) ? 0.2 : 1.5;
                Vec3 push = burn.deltaV().add(node.alongWay().scale(-short_)).add(node.out().scale(out_));
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: at the node: %.2f blocks a second still to burn (planned %.2f); burned %.1f short and %.1f out", burn.deltaV().length(), node.deltaV(), short_, out_));
                if (Math.abs(burn.deltaV().length() - node.deltaV()) > 0.03 * node.deltaV())
                    fail("at its moment the burn still to make must be the one planned: " + burn.deltaV().length() + " against " + node.deltaV());
                burned(push, time);
                ManeuverNodes.clear();
                phase = 3; ticks = 100;
            } else if (now > deadline) { fail("the node for " + name + " never came: " + (node.time() - time) + " ticks ahead, " + state); return true; }
            return false;
        }
        if (phase == 3 && ticks == 160) {
            if (!leaves) { phase = 4; ticks = 0; return false; }
            TransferPlanner.plan(target);
            deadline = now + 120_000_000_000L;
            phase = 20;
            return false;
        }
        if (phase == 20 && settled(now)) {
            var result = TransferPlanner.last();
            var here = ManeuverNodes.actualAt(time);
            var ruling = here == null ? null : Gravity.ruler(here.at(), time).body();
            String in = ruling == null ? "the Sun" : ruling.id();
            if (TransferPlanner.stage() != TransferPlanner.Stage.DONE || result == null || result.kind() != TransferPlanner.Kind.CORRECT) {
                fail("on the way out of " + in + "'s pull the course to " + name + " must be trimmed (" + TransferPlanner.stage() + ")");
                return true;
            }
            inside++;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: trimmed in %s's pull on the way out (%d): burn %.2f blocks a second, %d node(s), passing %.0f blocks from %s's middle (%.0f wanted), capture %.1f; %d flights tried",
                    in, inside, result.burn(), ManeuverNodes.nodes().size(), result.closest(), name, result.wanted(), result.capture(), result.tried()));
            insideBurned += result.burn();
            boolean tilt = from == moon && planet;
            double small = tilt ? 60 * FASTER : 10, weighed = tilt ? insideBurned : result.burn();
            if (!(weighed < small)) fail("a burn 2 blocks a second short and 1.5 out is trimmed with a small burn while still in " + in + "'s pull: "
                    + result.burn() + (tilt ? " (" + weighed + " with the trims before it)" : "") + " (under " + small + ")");
            if (inside == 1) shoot(game, shots + "1b-trim-inside.png");
            deadline = now + 300_000_000_000L;
            if (Double.isNaN(result.leaveIn())) { phase = 22; ticks = 100; return false; }
            TimeWarpClient.warpToNode();
            phase = 21;
            return false;
        }
        if (phase == 21) {
            var nodes = ManeuverNodes.nodes();
            if (nodes.isEmpty()) { fail("the trim planned on the way out must stand till its burn"); return true; }
            var node = nodes.get(0);
            if (node.time() - time <= 0.5 && state.rails() == 0) {
                var burn = ManeuverNodes.next();
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: at the node of the trim on the way out: %.2f blocks a second still to burn (planned %.2f)", burn.deltaV().length(), node.deltaV()));
                Vec3 push = burn.deltaV();
                CosmosClientSmoke.server(player -> RescaleSmoke.push(player, push));
                ManeuverNodes.delete(node);
                phase = 22; ticks = 100;
            } else if (now > deadline) { fail("the node of the trim on the way out never came: " + (node.time() - time) + " ticks ahead, " + state); return true; }
            return false;
        }
        if (phase == 22 && ticks == 140) {
            TimeWarpClient.ask(1, TimeWarp.MOST_RAILS);
            deadline = now + 300_000_000_000L;
            phase = 23;
            return false;
        }
        if (phase == 24) {
            if (state.rails() == 0 && state.askedRails() == 0) { phase = 3; ticks = 120; }
            return false;
        }
        if (phase == 23) {
            var here = ManeuverNodes.actualAt(time);
            var ruling = here == null ? from : Gravity.ruler(here.at(), time).body();
            if (ticks % 200 == 0 && here != null) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: leaving %s: %.0f blocks from it, in %s's pull, %s", from.id(),
                    here.at().distanceTo(from.center(time)), ruling == null ? "the Sun" : ruling.id(), state));
            if (!wasOut && planet && from == moon && ruling == earth && !trimmedInEarth) {
                trimmedInEarth = true;
                TimeWarpClient.ask(1, 0);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: out of the Moon's pull %.0f blocks from it, in Earth's: trimmed there too", here.at().distanceTo(from.center(time))));
                phase = 24;
                return false;
            }
            if (!wasOut && ruling != from && !(planet && ruling == earth)) {
                wasOut = true;
                TimeWarpClient.ask(1, 0);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: out of %s's pull %.0f blocks from it, in %s's", from.id(), here.at().distanceTo(from.center(time)), ruling == null ? "the Sun" : ruling.id()));
            }
            if (wasOut && state.rails() == 0 && state.askedRails() == 0) { phase = 4; ticks = 0; }
            else if (now > deadline) { fail("the craft never left " + from.id() + "'s pull: " + state); return true; }
            return false;
        }
        if (phase == 4 && ticks == 60) {
            TransferPlanner.plan(target);
            deadline = now + 120_000_000_000L;
            phase = 5;
            return false;
        }
        if (phase == 5 && settled(now)) {
            trims++;
            var result = TransferPlanner.last();
            if (TransferPlanner.stage() != TransferPlanner.Stage.DONE || result == null) { fail("on the way to " + name + " the course must be trimmed (" + TransferPlanner.stage() + ")"); return true; }
            boolean first = !Double.isNaN(result.leaveIn());
            if (!check("to " + name + ", on the way (" + trims + ")", target, null, nodesPlanned(), true)) return true;
            if (leaves && trims == 1) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: out of the pulls left, after %d trim(s) on the way out: %.2f blocks a second more to trim", inside, result.burn()));
            if (leaves && trims == 1 && !(result.burn() < 10)) fail("trimmed on the way out of the pulls it left, the course needs little more once out of them: " + result.burn());
            if (from == earth && !planet && trims == 1 && !(result.burn() > 0.05 && result.burn() < 40)) fail("a burn 2 blocks a second short and 1.5 out is trimmed with a burn, and a small one: " + result.burn());
            if (trims == 1) shoot(game, shots + (shot + 2) + "-trim.png");
            deadline = now + 300_000_000_000L;
            if (!first) { phase = 7; ticks = 100; return false; }
            TimeWarpClient.warpToNode();
            phase = 6;
            return false;
        }
        if (phase == 6) {
            var nodes = ManeuverNodes.nodes();
            if (nodes.isEmpty()) { fail("the trimmed plan must stand till its burn"); return true; }
            var node = nodes.get(0);
            if (node.time() - time <= 0.5 && state.rails() == 0) {
                var burn = ManeuverNodes.next();
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: at the trim's node: %.2f blocks a second still to burn (planned %.2f)", burn.deltaV().length(), node.deltaV()));
                Vec3 push = burn.deltaV();
                burned(push, time);
                ManeuverNodes.delete(node);
                phase = 7; ticks = 100;
            } else if (now > deadline) { fail("the trim's node never came: " + (node.time() - time) + " ticks ahead, " + state); return true; }
            return false;
        }
        if (phase == 7 && ticks == 140) {
            var nodes = ManeuverNodes.nodes();
            if (nodes.size() > 1) { fail("one node at the most is left once the trim is burned: " + nodes.size()); return true; }
            if (nodes.isEmpty()) {
                if (trimmedInside || trims >= 4) { fail("trimmed in " + name + "'s own pull, the way must pass where it pulls alone and the capture be set"); return true; }
                System.out.println("COSMOS_SMOKE: plan: no capture yet: on under warp to " + name + "'s pull");
                TimeWarpClient.ask(1, TimeWarp.MOST_RAILS);
            } else {
                var burn = ManeuverNodes.next();
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: the capture is %.0f s ahead, %.1f blocks a second (planned %.1f)", burn.secondsToNode(), burn.deltaV().length(), nodes.get(0).deltaV()));
                var craft = ManeuverNodes.actualAt(time);
                if (craft != null) {
                    double clock = SpaceTime.at(time), nodeTime = nodes.get(0).time();
                    checkRail = new Rail(clock, craft.at(), craft.velocity(), CelestialBodies.dayTime(time) - clock);
                    Vec3 there = checkRail.place(SpaceTime.at(nodeTime)), middle = target.center(nodeTime);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: a rail from here is %.0f blocks from %s's middle at the capture's moment (planned %.0f), %.0f blocks from the place planned; %d steps",
                            there.distanceTo(middle), name, nodes.get(0).at().distanceTo(middle), there.distanceTo(nodes.get(0).at()), checkRail.steps()));
                }
                if (!TimeWarpClient.warpToNode()) { fail("the capture must be warped to"); return true; }
            }
            deadline = now + 480_000_000_000L;
            phase = 8;
            return false;
        }
        if (phase == 8) {
            var nodes = ManeuverNodes.nodes();
            var here = ManeuverNodes.actualAt(time);
            if (here == null) { fail("the craft must be known on its way"); return true; }
            var ruling = Gravity.ruler(here.at(), time).body();
            double apart = here.at().distanceTo(target.center(time));
            if (ticks % 200 == 0) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: on the way: %.0f blocks from %s, in %s's pull, %s%s", apart, name, ruling == null ? "the Sun" : ruling.id(), state,
                    checkRail == null ? "" : String.format(Locale.ROOT, "; %.0f blocks from where the rail worked out at the last plan has it", checkRail.place(SpaceTime.at(time)).distanceTo(here.at()))));
            if (!trimmedInside && ruling == target && (nodes.isEmpty() || nodes.get(0).time() - time > 20 * 900)) {
                trimmedInside = true;
                TimeWarpClient.ask(1, 0);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: in %s's pull %.0f blocks from its middle: the course trimmed once more", name, apart));
                phase = 9;
                return false;
            }
            if (ruling != null && ruling != target && ruling != from && ruling != earth) passing = ruling;
            if (!trimmedPast && passing != null && ruling == null && (nodes.isEmpty() || nodes.get(0).time() - time > 20 * 900)) {
                trimmedPast = true;
                TimeWarpClient.ask(1, 0);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: out of %s's pull, passed through on the way, %.0f blocks from %s: the course trimmed once more", passing.id(), apart, name));
                phase = 9;
                return false;
            }
            if (!trimmedNear && isRock(target) && apart < 2_000_000 * CelestialBody.KSP_SCALE
                    && (nodes.isEmpty() || nodes.get(0).time() - time > 20 * 900)) {
                trimmedNear = true;
                TimeWarpClient.ask(1, 0);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: %.0f blocks from %s: the course trimmed once more", apart, name));
                phase = 9;
                return false;
            }
            if (!nodes.isEmpty() && nodes.get(0).time() - time <= 0.5 && state.rails() == 0) {
                var node = nodes.get(0);
                var ruler = Gravity.of(target, time);
                Orbit orbit = Orbit.of(ruler.mu(), here.at().subtract(ruler.center()), here.velocity().subtract(ruler.velocity().scale(20)));
                double wanted = TransferPlanner.wanted(target), out = here.at().distanceTo(ruler.center());
                var burn = ManeuverNodes.next();
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: at the capture: %.0f blocks from %s's middle (%.0f wanted), its way passing %.0f at the nearest (%.1f degrees round from there); %.1f blocks a second to burn (planned %.1f)",
                        out, name, wanted, orbit.lowest(), Math.toDegrees(orbit.anomaly()), burn.deltaV().length(), node.deltaV()));
                if (checkRail != null) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: at the capture: %.0f blocks from the place planned, %.0f from where the rail worked out at the last plan has it",
                        here.at().distanceTo(node.at()), checkRail.place(SpaceTime.at(time)).distanceTo(here.at())));
                if (isRock(target)) {
                    if (out > 20_000) fail("flown as planned, the craft must meet " + name + " within 20,000 blocks: " + out);
                } else {
                    if (Math.abs(orbit.lowest() - wanted) > 0.2 * wanted) fail("flown as planned, the craft must pass " + name + " at the height planned: " + orbit.lowest() + " against " + wanted);
                    if (Math.abs(out - wanted) > 0.25 * wanted) fail("at the capture's moment the craft must be at its nearest to " + name + ": " + out + " blocks from its middle against " + wanted);
                }
                Vec3 push = burn.deltaV();
                burned(push, time);
                ManeuverNodes.clear();
                shoot(game, shots + (shot + 3) + "-capture.png");
                phase = 10; ticks = 100;
            } else if (now > deadline) { fail("the capture never came: " + (nodes.isEmpty() ? "no node" : (nodes.get(0).time() - time) + " ticks ahead") + ", " + state); return true; }
            return false;
        }
        if (phase == 9 && state.rails() == 0 && state.askedRails() == 0) { phase = 4; ticks = 0; return false; }
        if (phase == 10 && ticks == 160 && isRock(target)) {
            var here = ManeuverNodes.actualAt(time);
            Vec3 rockAt = target.center(time), rockGoes = target.orbitalVelocity(time).scale(20);
            double apart = here == null ? Double.NaN : here.at().distanceTo(rockAt), against = here == null ? Double.NaN : here.velocity().subtract(rockGoes).length();
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: after the meeting burn: %.0f blocks from %s, going %.2f blocks a second against it", apart, name, against));
            if (!(apart < 25_000)) fail("after the meeting the craft must be by " + name + ": " + apart + " blocks off");
            if (!(against < 2)) fail("the meeting burn must leave the craft going as " + name + " goes: " + against + " blocks a second against it");
            shoot(game, shots + (shot + 4) + "-met-" + name + ".png");
            phase = 11;
            return false;
        }
        if (phase == 11) {
            var slot = SpaceFrame.at(game.player.position());
            if (RockSlots.is(slot)) {
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: by the rock, moved into its slot of space, %s, %d ticks after the meeting", slot.id(), ticks - 160));
                return true;
            }
            if (ticks > 1400) { fail("met within 25,000 blocks of a rock, the craft must be moved into its slot of space: in " + slot.id()); return true; }
            return false;
        }
        if (phase == 10 && ticks == 160) {
            var here = ManeuverNodes.actualAt(time);
            var ruler = Gravity.of(target, time);
            Orbit orbit = Orbit.of(ruler.mu(), here.at().subtract(ruler.center()), here.velocity().subtract(ruler.velocity().scale(20)));
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: after the capture: round %s from %.0f to %.0f blocks from its middle (its ground at %.0f)", name, orbit.lowest(), orbit.highest(), target.halfSize()));
            if (!orbit.closed() || orbit.lowest() < target.halfSize() || orbit.highest() > Gravity.near(target, time))
                fail("the capture must leave the craft in orbit round " + name + ": from " + orbit.lowest() + " to " + orbit.highest());
            if (saturnMoon) {
                String slot = SpaceFrame.at(game.player.position()).id();
                boolean aboard = SableCrew.aboard(game.player);
                System.out.println("COSMOS_SMOKE: plan: after the capture the player is " + (aboard ? "on the deck" : "NOT on the deck") + ", in the slot " + slot);
                if (!aboard) fail("after the capture at " + name + " the player must still be on the craft's deck");
            }
            shoot(game, shots + (shot + 4) + "-round-" + name + ".png");
            return true;
        }
        return false;
    }

    private static boolean round(Minecraft game, CelestialBody body, double radius, long time) {
        var here = ManeuverNodes.actualAt(time);
        var ruler = here == null ? null : Gravity.ruler(here.at(), time);
        if (ruler == null || ruler.body() != body) { fail("the craft must be round " + body.id() + " to plan from there: " + (ruler == null ? "not known" : ruler.name())); return false; }
        Orbit orbit = Orbit.of(ruler.mu(), here.at().subtract(ruler.center()), here.velocity().subtract(ruler.velocity().scale(20)));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: round %s from %.0f to %.0f blocks from its middle (put at %.0f; its ground at %.0f), a lap %.0f s; in the slot %s",
                body.id(), orbit.lowest(), orbit.highest(), radius, body.halfSize(), orbit.closed() ? orbit.period() : -1, SpaceFrame.at(game.player.position()).id()));
        if (!orbit.closed() || orbit.lowest() < body.halfSize() || orbit.highest() > 1.2 * radius) { fail("put round " + body.id() + ", the craft must be in a low orbit there"); return false; }
        return true;
    }

    private static int keptSince;
    private static Vec3 keptWith, keptWithout;
    private static boolean kept(Minecraft game, long now, long time) {
        var state = TimeWarpClient.state();
        if (phase == 0) {
            if (ticks == 1) { TimeWarpClient.ask(1, 0); keptSince = 0; }
            if (ticks == 40) { TimeWarpClient.ask(1, 2); deadline = now + 60_000_000_000L; phase = 1; ticks = 0; }
            return false;
        }
        if (phase == 1) {
            if (state.rails() > 0 && keptSince == 0) keptSince = ticks;
            if (keptSince > 0 && ticks == keptSince + 40) TimeWarpClient.ask(1, 0);
            if (keptSince > 0 && ticks > keptSince + 40 && state.rails() == 0 && state.askedRails() == 0) { phase = 2; ticks = 0; }
            else if (now > deadline) { fail("a warp on rails must begin in a low orbit round Earth: " + state); return true; }
            return false;
        }
        if (phase == 2 && ticks == 40) {
            var here = ManeuverNodes.actualAt(time);
            if (here == null) { fail("the craft must be known in its orbit"); return true; }
            var node = ManeuverNodes.place(time + 20 * 1200);
            var without = ManeuverNodes.actualAt(node.time());
            if (without == null) { fail("the craft's way must be known twenty minutes on"); return true; }
            keptWithout = without.at();
            Vec3 burn = here.velocity().normalize().scale(0.3);
            CosmosClientSmoke.server(player -> RescaleSmoke.push(player, burn));
            return false;
        }
        if (phase == 2 && ticks == 80) {
            var nodes = ManeuverNodes.nodes();
            var with = nodes.isEmpty() ? null : ManeuverNodes.actualAt(nodes.get(0).time());
            if (with == null) { fail("the craft's way must be known after the burn"); return true; }
            keptWith = with.at();
            double apart = keptWith.distanceTo(keptWithout);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: 0.3 blocks a second burned between two warps: twenty minutes on it puts the craft %.0f blocks from where it would have been", apart));
            if (apart < 200) { fail("a burn of 0.3 blocks a second along the way must move where the craft is twenty minutes on by hundreds of blocks: " + apart); return true; }
            if (!TimeWarpClient.warpToNode()) { fail("the moment twenty minutes on must be warped to"); return true; }
            deadline = now + 180_000_000_000L;
            phase = 3; ticks = 0;
            return false;
        }
        if (phase == 3) {
            var nodes = ManeuverNodes.nodes();
            if (nodes.isEmpty()) { fail("the node warped to must stand"); return true; }
            var node = nodes.get(0);
            if (ticks == 60) System.out.println("COSMOS_SMOKE: plan: warping on after the small burn: " + state);
            if (node.time() - time <= 0.5 && state.rails() == 0) {
                var there = ManeuverNodes.actualAt(node.time());
                if (there == null) { fail("the craft must be known after the warp"); return true; }
                double off = there.at().distanceTo(keptWith), from = there.at().distanceTo(keptWithout), apart = keptWith.distanceTo(keptWithout);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: after the warp the craft is %.0f blocks from where the burn sends it and %.0f from where it would have been without (%.0f apart)", off, from, apart));
                if (off > 0.25 * apart) fail("a burn of 0.3 blocks a second between two warps must be kept by the second: the craft is " + off + " blocks from where the burn sends it, " + from
                        + " from where it would have been without it");
                return true;
            } else if (now > deadline) { fail("the moment twenty minutes on never came: " + (node.time() - time) + " ticks ahead, " + state); return true; }
        }
        return false;
    }

    private static void burned(Vec3 burn, long time) {
        var here = ManeuverNodes.actualAt(time);
        pushFrom = here == null ? null : here.velocity();
        pushAt = here == null ? null : here.at();
        pushTime = time;
        pushBy = burn;
        pushAge = 0;
        CosmosClientSmoke.server(player -> RescaleSmoke.push(player, burn));
    }
    private static void had(long time) {
        if (pushBy == null) return;
        pushAge++;
        if (pushAge != 6 && pushAge != 16 && pushAge != 30) return;
        var here = ManeuverNodes.actualAt(time);
        double share = Double.NaN;
        if (here != null && pushFrom != null && pushAt != null) {
            Vec3 pulled = Gravity.at(pushAt, pushFrom, pushTime).scale((time - pushTime) / 20.0);
            share = here.velocity().subtract(pushFrom).subtract(pulled).dot(pushBy) / pushBy.lengthSqr();
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan: %d ticks after a burn of %.2f blocks a second the craft has %.2f of it", pushAge, pushBy.length(), share));
        if (pushAge < 30) return;
        if (pushFrom != null && pushBy.length() >= 1 && !(share > 0.5 && share < 1.5)) fail("a burn made must be had by the craft: of " + pushBy.length() + " blocks a second it has " + share);
        pushBy = null;
    }

    private static int nodesPlanned() {
        var result = TransferPlanner.last();
        return result == null ? 0 : (Double.isNaN(result.leaveIn()) ? 0 : 1) + (Double.isNaN(result.capture()) ? 0 : 1);
    }
    private static boolean settled(long now) {
        var stage = TransferPlanner.stage();
        if (stage == TransferPlanner.Stage.DONE || stage == TransferPlanner.Stage.FAILED) return true;
        if (now > deadline) { fail("the planner must be done within its time: " + stage); return true; }
        return false;
    }
    private static boolean planned(String what, CelestialBody target, TransferPlanner.Kind kind, int count) { return planned(what, target, kind, count, true); }
    private static boolean planned(String what, CelestialBody target, TransferPlanner.Kind kind, int count, boolean exact) {
        var result = TransferPlanner.last();
        var nodes = ManeuverNodes.nodes();
        if (TransferPlanner.stage() != TransferPlanner.Stage.DONE || result == null || !result.target().equals(target.id())) {
            fail(what + ": nothing was planned (" + TransferPlanner.stage() + ")");
            return false;
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan %s: %s, %d node(s): burn %.2f blocks a second in %.0f s, %.1f h on the way, passing %.0f blocks from its middle (%.0f wanted), capture %.1f; %d flights tried",
                what, result.kind(), nodes.size(), result.burn(), result.leaveIn() / 20, result.flight() / 72_000, result.closest(), result.wanted(), result.capture(), result.tried()));
        boolean good = true;
        if (kind != null && result.kind() != kind) { fail(what + ": planned as " + result.kind() + ", not " + kind); good = false; }
        if (nodes.size() != count) { fail(what + ": " + nodes.size() + " node(s), not " + count); return false; }
        if (Double.isNaN(result.capture())) return good;
        if (exact && Math.abs(result.closest() - result.wanted()) > 0.05 * result.wanted()) { fail(what + ": the way must pass at the height wanted: " + result.closest() + " against " + result.wanted()); good = false; }
        var first = nodes.get(0);
        if (count == 2 && (!(result.leaveIn() > 0) || !(first.deltaV() > 0.05))) { fail(what + ": the first burn must be ahead and more than nothing: " + result.leaveIn() + " ticks, " + first.deltaV()); good = false; }
        var capture = nodes.get(nodes.size() - 1);
        var ruler = Gravity.ruler(capture.at(), capture.time());
        Orbit after = Orbit.of(ruler.mu(), capture.at().subtract(ruler.center()), capture.after().subtract(ruler.velocity().scale(20)));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan %s: the capture stands in %s's pull, %.0f blocks from its middle; after it an orbit from %.0f to %.0f (eccentricity %.4f)",
                what, ruler.name(), capture.at().distanceTo(ruler.center()), after.lowest(), after.highest(), after.eccentricity()));
        if (ruler.body() != target) { fail(what + ": the capture must stand in " + target.id() + "'s pull, not " + ruler.name() + "'s"); good = false; }
        else if (!after.closed() || after.eccentricity() > 0.03) { fail(what + ": the capture must leave a round orbit: eccentricity " + after.eccentricity()); good = false; }
        return good;
    }

    private static boolean check(String what, CelestialBody target, TransferPlanner.Kind kind, int count, boolean exact) {
        if (!isRock(target)) return planned(what, target, kind, count, exact);
        var result = TransferPlanner.last();
        var nodes = ManeuverNodes.nodes();
        if (TransferPlanner.stage() != TransferPlanner.Stage.DONE || result == null || !result.target().equals(target.id())) {
            fail(what + ": nothing was planned (" + TransferPlanner.stage() + ")");
            return false;
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan %s: %s, %d node(s): burn %.2f blocks a second in %.0f s, %.1f h on the way, passing %.0f blocks from its middle (%.0f wanted), meeting burn %.1f; %d flights tried",
                what, result.kind(), nodes.size(), result.burn(), result.leaveIn() / 20, result.flight() / 72_000, result.closest(), result.wanted(), result.capture(), result.tried()));
        boolean good = true;
        if (kind != null && result.kind() != kind) { fail(what + ": planned as " + result.kind() + ", not " + kind); good = false; }
        if (nodes.size() != count) { fail(what + ": " + nodes.size() + " node(s), not " + count); return false; }
        if (Double.isNaN(result.capture())) {
            if (exact) { fail(what + ": the meeting burn must be planned at the rock: the way passes " + result.closest() + " blocks from it"); return false; }
            return good;
        }
        if (exact && Math.abs(result.closest() - result.wanted()) > 0.1 * result.wanted()) { fail(what + ": the way must pass at the distance wanted: " + result.closest() + " against " + result.wanted()); good = false; }
        var meeting = nodes.get(nodes.size() - 1);
        double against = meeting.after().subtract(target.orbitalVelocity(meeting.time()).scale(20)).length();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: plan %s: after the meeting burn the craft goes %.3f blocks a second against the rock", what, against));
        if (against > 1) { fail(what + ": after the meeting burn the craft must go as the rock goes: " + against + " blocks a second against it"); good = false; }
        return good;
    }

    private static boolean finish(Minecraft game) {
        ManeuverNodes.clear();
        TimeWarpClient.ask(1, 0);
        game.setScreen(null);
        System.out.println("COSMOS_SMOKE: plan: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "The way to another world planned: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next() {
        step++; ticks = 0; phase = 0;
        System.out.println("COSMOS_SMOKE: plan step " + step);
    }
    private static void fail(String what) {
        if (FAILURES.size() < 12) FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: plan FAILURE: " + what);
    }
    private static void shoot(Minecraft game, String file) {
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {});
        System.out.println("COSMOS_SMOKE: plan shot " + file);
    }

    private PlanSmoke() {}
}
