package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.Belt;
import com.beyondthecosmos.space.BeltOrbit;
import com.beyondthecosmos.space.BeltSurfaces;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterOrbit;
import com.beyondthecosmos.space.MoonOrbit;
import com.beyondthecosmos.space.Rail;
import com.beyondthecosmos.space.RockSlots;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceSlots;
import com.beyondthecosmos.space.SpaceTime;
import java.util.Locale;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class JupiterMoonsGameTests {
    private static final String BATCH = "jupiter_moons";
    private static final double[] MOMENTS = {0, 1_234_567, 3_333_333, 40_000_000};

    @GameTest(template = "empty", batch = BATCH)
    public static void jupiters_four_moons_go_round_it_as_the_real_ones_do(GameTestHelper helper) {
        var jupiter = CelestialBodies.JUPITER;
        double mu = Gravity.mu(jupiter), grown = CelestialBody.KSP_SCALE;
        double[] radii = {5.899, 9.386, 14.972, 0.7 * 26.334}, sizes = {27_668 * grown, 23_707 * grown, 40_009 * grown, 36_610 * grown}, pulls = {0.1831, 0.1340, 0.1456, 0.1259};
        double inner = 0;
        for (int m = 0; m < 4; m++) {
            CelestialBody moon = CelestialBodies.JUPITER_MOONS.get(m);
            MoonOrbit orbit = CelestialBodies.moonOrbit(moon.id());
            helper.assertTrue(CelestialBodies.parent(moon) == jupiter && CelestialBodies.VISIBLE.contains(moon) && CelestialBodies.ALL.contains(moon) && CelestialBodies.jupiterMoonWorld(moon)
                            && CelestialBodies.planetMoon(moon) && CelestialBodies.jupiterMoon(moon) && !CelestialBodies.saturnMoon(moon),
                    moon.id() + " must stand in space as a moon of Jupiter's, among the worlds to cross into, with a world of its own");
            helper.assertTrue(Math.abs(orbit.radius() / jupiter.halfSize() - radii[m]) < 0.01, moon.id() + " must go round " + radii[m] + " of Jupiter's radii out: " + orbit.radius() / jupiter.halfSize());
            helper.assertTrue(Math.abs(moon.halfSize() - sizes[m]) < 5 * grown, moon.id() + " must be " + Math.round(sizes[m]) + " blocks from its middle to its ground: " + moon.halfSize());
            helper.assertTrue(Math.abs(Gravity.surfaceGravity(moon) / 11 - pulls[m]) < 1.0E-4, moon.id() + " must pull " + pulls[m] + " g at its ground");
            long lap = orbit.period();
            helper.assertTrue(lap == Gravity.periodTicks(orbit.radius(), mu) && moon.orbitPeriodTicks() == lap, moon.id() + " must go round as fast as Jupiter's pull needs");
            double highest = 0, worstSpeed = 0;
            for (double start : MOMENTS) for (int k = 0; k < 64; k++) {
                double time = start + lap * k / 64.0;
                Vec3 from = moon.center(time).subtract(jupiter.center(time));
                double out = from.length();
                helper.assertTrue(out > orbit.nearest() - 1 && out < orbit.farthest() + 1, moon.id() + " must stay on its orbit: " + out + ", its orbit from " + orbit.nearest() + " to " + orbit.farthest());
                highest = Math.max(highest, Math.abs(from.y));
                Vec3 going = moon.orbitalVelocity(time).subtract(jupiter.orbitalVelocity(time)).scale(20);
                double kepler = Math.sqrt(mu * (2 / out - 1 / orbit.radius()));
                worstSpeed = Math.max(worstSpeed, Math.abs(going.length() - kepler) / kepler);
                helper.assertTrue(from.cross(going).normalize().dot(jupiter.spinAxis()) > 0.85, moon.id() + " must go round the way Jupiter turns");
            }
            helper.assertTrue(worstSpeed < 2.0E-3, moon.id() + " must go as fast as Kepler's ellipse has it everywhere: " + worstSpeed + " off");
            helper.assertTrue(highest < 1, moon.id() + "'s orbit must be level with Jupiter's own way round the Sun: " + highest + " blocks over or under Jupiter's middle");
            double reach = Gravity.far(moon, 0), alone = Gravity.near(moon, 0);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: %s: %.0f blocks across, %.4f g, %.2f Jupiter radii out (%.0f blocks), a lap of %.1f hours at %.0f blocks a second, up to %.0f over or under Jupiter's middle; its reach %.0f (alone within %.0f: %.1f of its size)",
                    moon.id(), 2 * moon.halfSize(), Gravity.surfaceGravity(moon) / 11, orbit.radius() / jupiter.halfSize(), orbit.radius(), lap / 72_000.0,
                    Math.sqrt(mu / orbit.radius()), highest, reach, alone, alone / moon.halfSize()));
            helper.assertTrue(orbit.plane() == 0 && moon.axialTilt() == 0, moon.id() + " must go round level and stand upright");
            helper.assertTrue(reach == orbit.reach(moon) && alone > 3.5 * moon.halfSize(), moon.id() + " must pull alone to well over its ground: " + alone);
            helper.assertTrue(orbit.nearest() - reach > inner + 50_000, moon.id() + "'s reach must stand clear of the next moon in's: " + (orbit.nearest() - reach) + " against " + inner);
            inner = orbit.farthest() + reach;
        }
        helper.assertTrue(inner < Gravity.near(jupiter, 0) - 100_000, "Callisto's reach at its farthest must stay inside where Jupiter pulls alone: " + inner + " against " + Gravity.near(jupiter, 0));
        helper.assertTrue(CelestialBodies.IO_ORBIT.nearest() - Gravity.far(CelestialBodies.IO, 0) > SpaceFrame.hold(SpaceFrame.JUPITER) + 1_000_000,
                "Io, the innermost, must go round well outside what Jupiter's own slot keeps");
        for (CelestialBody moon : CelestialBodies.SATURN_MOONS)
            helper.assertTrue(CelestialBodies.parent(moon) == CelestialBodies.SATURN && CelestialBodies.planetMoon(moon) && !CelestialBodies.jupiterMoon(moon), moon.id() + " must still be Saturn's");
        helper.assertTrue(CelestialBodies.moonsOf(jupiter).equals(CelestialBodies.JUPITER_MOONS) && CelestialBodies.PLANET_MOONS.size() == 8, "Jupiter's moons must be its four, eight moons of giants in all");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void callisto_goes_round_clear_of_the_belt(GameTestHelper helper) {
        var callisto = CelestialBodies.CALLISTO;
        MoonOrbit orbit = CelestialBodies.CALLISTO_ORBIT;
        double sunward = JupiterOrbit.jupiterRadius() * (1 - JupiterOrbit.JUPITER_ECCENTRICITY) - orbit.farthest() - Gravity.far(callisto, 0);
        double beltEdge = Belt.OUTER * BeltOrbit.au(), beltWorlds = 0;
        for (CelestialBody world : CelestialBodies.BELT_WORLDS)
            beltWorlds = Math.max(beltWorlds, CelestialBodies.beltOrbit(world.id()).farthest() + Gravity.far(world, 0));
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Callisto at %.0f blocks from Jupiter (%.2f of its radii, a lap of %.1f hours); with Jupiter at its nearest to the Sun its reach comes in to %.2f million blocks from the Sun: %.2f million outside the belt's edge, %.2f million outside the belt worlds' farthest reach",
                orbit.radius(), orbit.radius() / CelestialBodies.JUPITER.halfSize(), orbit.period() / 72_000.0, sunward / 1.0E6, (sunward - beltEdge) / 1.0E6, (sunward - beltWorlds) / 1.0E6));
        helper.assertTrue(sunward - beltEdge > 5_000_000, "Callisto's reach must stay well outside the belt's edge with Jupiter at its nearest to the Sun: " + (sunward - beltEdge) + " blocks");
        helper.assertTrue(sunward - beltWorlds > 2_000_000, "Callisto's reach must stay outside every belt world's reach: " + (sunward - beltWorlds) + " blocks");
        double ganymede = CelestialBodies.GANYMEDE_ORBIT.farthest() + Gravity.far(CelestialBodies.GANYMEDE, 0);
        helper.assertTrue(orbit.nearest() - Gravity.far(callisto, 0) - ganymede > 1_000_000, "Callisto's reach must stay well clear of Ganymede's: " + (orbit.nearest() - Gravity.far(callisto, 0) - ganymede));
        helper.assertTrue(Math.abs(orbit.radius() / CelestialBodies.JUPITER.halfSize() - 0.7 * 26.334) < 0.01, "Callisto must go round at 0.7 of its true distance: " + orbit.radius() / CelestialBodies.JUPITER.halfSize() + " of Jupiter's radii");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_inner_three_keep_laplaces_resonance(GameTestHelper helper) {
        MoonOrbit io = CelestialBodies.IO_ORBIT, europa = CelestialBodies.EUROPA_ORBIT, ganymede = CelestialBodies.GANYMEDE_ORBIT;
        double twice = (double) europa.period() / io.period(), again = (double) ganymede.period() / europa.period();
        helper.assertTrue(Math.abs(twice - 2.007) < 0.005 && Math.abs(again - 2.015) < 0.005, "Europa must take all but twice Io's lap and Ganymede all but twice Europa's: " + twice + ", " + again);
        double worst = 0, nearestLine = 360;
        for (double time = 0; time <= 60_000_000; time += 250_000) {
            double angle = Math.toDegrees(io.meanLongitude(time) - 3 * europa.meanLongitude(time) + 2 * ganymede.meanLongitude(time));
            double off = Math.abs(angle - 180 - 360 * Math.rint((angle - 180) / 360));
            worst = Math.max(worst, off);
            double a = Math.toDegrees(io.meanLongitude(time)), b = Math.toDegrees(europa.meanLongitude(time)), c = Math.toDegrees(ganymede.meanLongitude(time));
            double spread = Math.max(apart(a, b), Math.max(apart(b, c), apart(a, c)));
            nearestLine = Math.min(nearestLine, spread);
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Jupiter's inner three: Europa's lap %.4f of Io's, Ganymede's %.4f of Europa's; Laplace's angle within %.3f degrees of half a turn over 60 million ticks; never nearer one line than %.1f degrees apart",
                twice, again, worst, nearestLine));
        helper.assertTrue(worst < 2, "Io's longitude less three of Europa's plus two of Ganymede's must stay half a turn: " + worst + " degrees off at the worst");
        helper.assertTrue(nearestLine > 20, "The inner three must never stand in one line on the same side of Jupiter: within " + nearestLine + " degrees once");
        helper.succeed();
    }
    private static double apart(double a, double b) { return Math.abs(a - b - 360 * Math.rint((a - b) / 360)); }

    @GameTest(template = "empty", batch = BATCH)
    public static void each_moon_keeps_one_face_to_jupiter(GameTestHelper helper) {
        var jupiter = CelestialBodies.JUPITER;
        for (CelestialBody moon : CelestialBodies.JUPITER_MOONS) {
            long lap = CelestialBodies.moonOrbit(moon.id()).period();
            double worst = 0;
            for (double start : MOMENTS) for (int k = 0; k < 64; k++) {
                double time = start + lap * k / 64.0;
                Vec3 face = moon.toSpaceDirection(new Vec3(1, 0, 0), time).normalize(), toJupiter = jupiter.center(time).subtract(moon.center(time)).normalize();
                worst = Math.max(worst, Math.toDegrees(Math.acos(Math.clamp(face.dot(toJupiter), -1, 1))));
                helper.assertTrue(moon.angularSpeed(time) > 0, moon.id() + " must turn the way it goes round");
            }
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: %s keeps its face to Jupiter within %.2f degrees all the way round", moon.id(), worst));
            helper.assertTrue(worst < 2.5, moon.id() + " must keep one face to Jupiter: " + worst + " degrees off at the worst");
            helper.assertTrue(moon.rotationPeriodTicks() == lap, moon.id() + " must turn once a lap");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_moon_rules_within_its_reach_and_holds_an_orbit(GameTestHelper helper) {
        var jupiter = CelestialBodies.JUPITER;
        for (CelestialBody moon : CelestialBodies.JUPITER_MOONS) {
            for (double time : MOMENTS) {
                double reach = Gravity.far(moon, time);
                helper.assertTrue(Gravity.ruler(moon.center(time).add(moon.halfSize() + 5_000, 0, 0), time).body() == moon, "5,000 blocks over " + moon.id() + " its pull must rule");
                helper.assertTrue(Gravity.ruler(moon.center(time).add(0, 0, 0.98 * reach), time).body() == moon, "Just inside " + moon.id() + "'s reach its pull must rule");
                helper.assertTrue(Gravity.ruler(moon.center(time).add(0, 0, 1.05 * reach), time).body() == jupiter, "Just past " + moon.id() + "'s reach Jupiter's pull must rule: "
                        + Gravity.ruler(moon.center(time).add(0, 0, 1.05 * reach), time).name());
                helper.assertTrue(Gravity.inPlanetMoonsReach(moon.center(time).add(0, 0, 0.5 * reach), time) == moon && Gravity.inSaturnMoonsReach(moon.center(time), time) == null,
                        "A place by " + moon.id() + " must be found in its reach, and in none of Saturn's moons'");
            }
            double start = 2_000_000, mu = Gravity.mu(moon), out = Math.max(2 * moon.halfSize(), 1.5 * (moon.halfSize() + moon.carryReach())), speed = Math.sqrt(mu / out);
            helper.assertTrue(out < 0.9 * Gravity.near(moon, start), "The orbit tried round " + moon.id() + " must lie where it pulls alone: " + out + " against " + Gravity.near(moon, start));
            double lap = 2 * Math.PI * out / speed;
            double[] ends = SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, 0, () -> {
                Vec3 p = moon.center(start).add(out, 0, 0), v = moon.orbitalVelocity(start).scale(20).add(0, 0, -speed);
                double time = start, lowest = out, highest = out;
                for (int i = 0; i < (int) Math.ceil(lap); i++) {
                    Vec3[] next = stepped(p, v, time, 20);
                    p = next[0]; v = next[1]; time += 20;
                    double now = p.distanceTo(moon.center(time));
                    lowest = Math.min(lowest, now); highest = Math.max(highest, now);
                }
                return new double[] {lowest, highest};
            }));
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a lap round %s at %.0f blocks from its middle (%.0f blocks a second, %.0f s): from %.0f to %.0f",
                    moon.id(), out, speed, lap, ends[0], ends[1]));
            helper.assertTrue(ends[0] > 0.985 * out && ends[1] < 1.015 * out, "An orbit round " + moon.id() + " must hold: from " + ends[0] + " to " + ends[1] + " blocks out, begun " + out);
        }
        for (CelestialBody moon : CelestialBodies.SATURN_MOONS)
            helper.assertTrue(Gravity.ruler(moon.center(0).add(moon.halfSize() + 5_000, 0, 0), 0).body() == moon && Gravity.inJupiterMoonsReach(moon.center(0), 0) == null,
                    "5,000 blocks over " + moon.id() + " its pull must still rule");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void jupiters_moons_have_slots_of_their_own(GameTestHelper helper) {
        for (CelestialBody moon : CelestialBodies.JUPITER_MOONS) {
            var slot = SpaceFrame.of(moon);
            helper.assertTrue(slot.follows() == moon && SpaceFrame.at(slot.middle()) == slot && SpaceFrame.byId(moon.id()) == slot, moon.id() + " must have a slot of its own");
            double r = slot.reach();
            double nearX = Math.clamp(0, slot.middle().x - r, slot.middle().x + r), nearZ = Math.clamp(0, slot.middle().z - r, slot.middle().z + r);
            helper.assertTrue(Math.hypot(nearX, nearZ) > SpaceFrame.EARTH_PART, moon.id() + "'s square must lie past Earth's part of the dimension: " + slot.middle());
            for (Vec3 corner : new Vec3[] {slot.middle().add(-r, 0, -r), slot.middle().add(r, 0, r), slot.middle().add(-r, 0, r), slot.middle().add(r, 0, -r)}) {
                helper.assertTrue(Math.abs(corner.x) < SpaceSlots.INNER && Math.abs(corner.z) < SpaceSlots.INNER, moon.id() + "'s square must lie short of deep space's squares: " + corner);
                helper.assertTrue(RockSlots.at(corner) == null, moon.id() + "'s square must stand clear of the belt's rocks' squares: " + corner);
                for (var other : SpaceFrame.PLANETS) if (other != slot) helper.assertTrue(!other.holds(corner), moon.id() + "'s square must stand clear of " + other.id() + "'s");
            }
            for (double time : MOMENTS) {
                helper.assertTrue(slot.toTrue(slot.middle(), time).distanceTo(moon.center(time)) < 1.0E-3, moon.id() + " must stand at its slot's middle");
                double hold = DeepSpace.hold(moon, time);
                helper.assertTrue(hold >= Math.min(12 * moon.halfSize(), 1_000_000) - 1 && hold >= Math.min(Gravity.far(moon, time), 1_000_000) - 1 && hold <= 1_000_000,
                        moon.id() + "'s slot must keep a dozen times its size, its reach where that is more, a million blocks at the most: " + hold);
                helper.assertTrue(DeepSpace.home(moon.center(time).add(3 * moon.halfSize(), 0, 0), time) == moon, "A place by " + moon.id() + " must be its slot's");
                helper.assertTrue(DeepSpace.home(moon.center(time).add(0, 0, 0.99 * hold), time) == moon, "A place " + moon.id() + "'s slot keeps must be its own");
                helper.assertTrue(DeepSpace.home(moon.center(time).add(0, 0, 1.01 * hold), time) != moon, "A place past what " + moon.id() + "'s slot keeps must not be its own");
                helper.assertTrue(slot.reach() > hold * DeepSpace.OUT + 400_000, moon.id() + "'s square must hold what it keeps and 2%, with room");
            }
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: %s's slot: middle %s, reach %.0f, keeps %.0f blocks round it (its own reach %.0f); it goes %.1f blocks a tick",
                    moon.id(), slot.middle(), slot.reach(), DeepSpace.hold(moon, 0), Gravity.far(moon, 0), slot.velocity(0).length()));
        }
        for (CelestialBody moon : CelestialBodies.SATURN_MOONS)
            helper.assertTrue(DeepSpace.home(moon.center(0).add(3 * moon.halfSize(), 0, 0), 0) == moon, "A place by " + moon.id() + " must still be its slot's");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_rail_round_jupiter_meets_a_moon_in_its_way(GameTestHelper helper) {
        var europa = CelestialBodies.EUROPA;
        double start = 54_321, speed = 5_000;
        double[] worst = SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, 0, () -> {
            double missed = 0, mostTime = 0;
            Vec3 center = europa.center(start), going = europa.orbitalVelocity(start).scale(20);
            Vec3 ahead = going.normalize(), aside = ahead.cross(new Vec3(0, 1, 0)).normalize();
            for (int k = 0; k < 8; k++) {
                double off = 900_000 + k * 53_000.0;
                Vec3 place = center.add(ahead.scale(off)).add(aside.scale(25_500));
                Vec3 velocity = going.add(ahead.scale(-speed));
                Vec3 p = place, v = velocity;
                double time = start, fineTime = Double.NaN;
                for (int i = 0; i < 200_000 && Double.isNaN(fineTime); i++) {
                    Vec3[] next = stepped(p, v, time, 4);
                    p = next[0]; v = next[1]; time += 4;
                    if (europa.distanceToSurface(p, time) <= europa.entryClearance()) fineTime = time;
                    else if (!nearing(p, v, europa, time)) break;
                }
                var rail = new Rail(start, place, velocity, 0);
                rail.ahead(start + 20 * (off / speed + 120));
                boolean seen = rail.lowWorld() == europa;
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rail at Europa from %.0f blocks ahead of it, aimed 25,500 from its middle: %s after %.1f s, in %d steps; by fine steps within its crossing height after %.1f s",
                        off, seen ? "comes down on it" : "passes it by" + (rail.lowWorld() == null ? "" : " (" + rail.lowWorld().id() + ")"), (rail.low() - start) / 20, rail.steps(), (fineTime - start) / 20));
                if (!seen || Double.isNaN(fineTime)) missed++;
                else mostTime = Math.max(mostTime, Math.abs(rail.low() - fineTime) / 20);
            }
            return new double[] {missed, mostTime};
        }));
        helper.assertTrue(worst[0] == 0, "A rail aimed to graze Europa must find that it comes down on it: missed " + (int) worst[0] + " times of 8");
        helper.assertTrue(worst[1] < 3, "A rail aimed at Europa must come down on it when the game's gravity has it there: " + worst[1] + " s off at the worst");
        helper.succeed();
    }
    @GameTest(template = "empty", batch = BATCH)
    public static void an_orbit_a_moon_can_come_by_is_stepped_not_one_ellipse(GameTestHelper helper) {
        var jupiter = CelestialBodies.JUPITER;
        double mu = Gravity.mu(jupiter);
        for (double moment : MOMENTS) SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, 0, () -> {
            double start = 777_777 + moment;
            Vec3 middle = jupiter.center(start), going = jupiter.orbitalVelocity(start).scale(20);
            Vec3 fromEuropa = middle.subtract(CelestialBodies.EUROPA.center(start)).normalize();
            Vec3 across = fromEuropa.cross(new Vec3(0, 1, 0)).normalize();
            double asEuropa = CelestialBodies.EUROPA_ORBIT.radius(), inside = 3_600_000 * CelestialBody.KSP_SCALE;
            var byEuropa = new Rail(start, middle.add(fromEuropa.scale(asEuropa)), going.add(across.scale(Math.sqrt(mu / asEuropa))), 0);
            var clear = new Rail(start, middle.add(fromEuropa.scale(inside)), going.add(across.scale(Math.sqrt(mu / inside))), 0);
            var ganymede = CelestialBodies.GANYMEDE;
            double out = 3 * ganymede.halfSize();
            var roundGanymede = new Rail(start, ganymede.center(start).add(out, 0, 0), ganymede.orbitalVelocity(start).scale(20).add(0, 0, -Math.sqrt(Gravity.mu(ganymede) / out)), 0);
            String when = " (the space clock at " + (long) start + ")";
            helper.assertTrue(!byEuropa.ellipse(), "A circle round Jupiter as far out as Europa must not be taken for one ellipse for good: Europa comes by" + when);
            helper.assertTrue(clear.ellipse(), "A circle round Jupiter 22.3 million blocks out, inside every moon's way, must be one ellipse" + when);
            helper.assertTrue(roundGanymede.ellipse(), "A circle round Ganymede at three times its size must be one ellipse" + when);
            return null;
        }));
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void what_comes_down_onto_a_moon_is_taken_into_its_world(GameTestHelper helper) {
        double time = 500_000;
        for (CelestialBody moon : CelestialBodies.JUPITER_MOONS) {
            helper.assertTrue(!CelestialBodies.noWorldYet(moon) && CelestialBodies.jupiterMoonWorld(moon) && CelestialBodies.ALL.contains(moon),
                    moon.id() + " must be a world to cross into, no longer among the worlds with none of their own");
            var slot = SpaceFrame.of(moon);
            Vec3 up = moon.toSpaceDirection(new Vec3(1, 0, 0), time).normalize();
            Vec3 local = slot.toLocal(moon.center(time).add(up.scale(moon.halfSize() + 6)), time);
            Vec3 held = BeltSurfaces.held(local, up.scale(-30), time);
            helper.assertTrue(held.distanceTo(up.scale(-30)) < 1.0E-6, "Coming down onto " + moon.id() + " nothing may be held at its surface: it has a world to cross into, " + held);
            helper.assertTrue(moon.entryHalfSize() > moon.halfSize() + 1_000, "The way into " + moon.id() + " must stand well above its ground: " + (moon.entryHalfSize() - moon.halfSize()));
        }
        helper.succeed();
    }

    private static Vec3[] stepped(Vec3 p, Vec3 v, double time, double h) {
        double dt = h / 20;
        Vec3 a1 = Gravity.at(p, v, time);
        Vec3 p2 = p.add(v.scale(dt / 2)), v2 = v.add(a1.scale(dt / 2)), a2 = Gravity.at(p2, v2, time + h / 2);
        Vec3 p3 = p.add(v2.scale(dt / 2)), v3 = v.add(a2.scale(dt / 2)), a3 = Gravity.at(p3, v3, time + h / 2);
        Vec3 p4 = p.add(v3.scale(dt)), v4 = v.add(a3.scale(dt)), a4 = Gravity.at(p4, v4, time + h);
        return new Vec3[] {p.add(v.add(v2.scale(2)).add(v3.scale(2)).add(v4).scale(dt / 6)), v.add(a1.add(a2.scale(2)).add(a3.scale(2)).add(a4).scale(dt / 6))};
    }
    private static boolean nearing(Vec3 place, Vec3 velocity, CelestialBody world, double time) {
        Vec3 from = place.subtract(world.center(time));
        return -velocity.subtract(world.orbitalVelocity(time).scale(20)).dot(from) / from.length() > 0;
    }
}
