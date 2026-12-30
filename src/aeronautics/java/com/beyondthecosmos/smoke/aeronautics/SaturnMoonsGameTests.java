package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.BeltSurfaces;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gravity;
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

/** Saturn's four moons: their orbits round Saturn. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SaturnMoonsGameTests {
    private static final String BATCH = "saturn_moons";
    private static final double[] MOMENTS = {0, 1_234_567, 3_333_333, 40_000_000};

    @GameTest(template = "empty", batch = BATCH)
    public static void saturns_four_moons_go_round_it_as_the_real_ones_do(GameTestHelper helper) {
        var saturn = CelestialBodies.SATURN;
        double mu = Gravity.mu(saturn), grown = CelestialBody.KSP_SCALE;
        double[] radii = {6.262, 8.746, 20.274, 23.6}, sizes = {8_527 * grown, 11_601 * grown, 39_106 * grown, 11_156 * grown}, pulls = {0.0236, 0.0269, 0.1378, 0.0227};
        double inner = 0;
        for (int m = 0; m < 4; m++) {
            CelestialBody moon = CelestialBodies.SATURN_MOONS.get(m);
            MoonOrbit orbit = CelestialBodies.moonOrbit(moon.id());
            helper.assertTrue(CelestialBodies.parent(moon) == saturn && CelestialBodies.VISIBLE.contains(moon) && CelestialBodies.ALL.contains(moon) && CelestialBodies.moonWorld(moon),
                    moon.id() + " must stand in space as a moon of Saturn's, among the worlds to cross into, with a world of its own");
            helper.assertTrue(Math.abs(orbit.radius() / saturn.halfSize() - radii[m]) < 0.01, moon.id() + " must go round " + radii[m] + " of Saturn's radii out: " + orbit.radius() / saturn.halfSize());
            helper.assertTrue(Math.abs(moon.halfSize() - sizes[m]) < 5 * grown, moon.id() + " must be " + Math.round(sizes[m]) + " blocks from its middle to its ground: " + moon.halfSize());
            helper.assertTrue(Math.abs(Gravity.surfaceGravity(moon) / 11 - pulls[m]) < 1.0E-4, moon.id() + " must pull " + pulls[m] + " g at its ground");
            long lap = orbit.period();
            helper.assertTrue(lap == Gravity.periodTicks(orbit.radius(), mu) && moon.orbitPeriodTicks() == lap, moon.id() + " must go round as fast as Saturn's pull needs");
            double highest = 0, worstSpeed = 0;
            for (double start : MOMENTS) for (int k = 0; k < 64; k++) {
                double time = start + lap * k / 64.0;
                Vec3 from = moon.center(time).subtract(saturn.center(time));
                double out = from.length();
                helper.assertTrue(out > orbit.nearest() - 1 && out < orbit.farthest() + 1, moon.id() + " must stay on its orbit: " + out + ", its orbit from " + orbit.nearest() + " to " + orbit.farthest());
                highest = Math.max(highest, Math.abs(from.y));
                Vec3 going = moon.orbitalVelocity(time).subtract(saturn.orbitalVelocity(time)).scale(20);
                double kepler = Math.sqrt(mu * (2 / out - 1 / orbit.radius()));
                worstSpeed = Math.max(worstSpeed, Math.abs(going.length() - kepler) / kepler);
                helper.assertTrue(from.cross(going).normalize().dot(saturn.spinAxis()) > 0.85, moon.id() + " must go round the way Saturn turns");
            }
            helper.assertTrue(worstSpeed < 2.0E-3, moon.id() + " must go as fast as Kepler's ellipse has it everywhere: " + worstSpeed + " off");
            helper.assertTrue(highest < 1, moon.id() + "'s orbit must be level with Saturn's own way round the Sun: " + highest + " blocks over or under Saturn's middle");
            double reach = Gravity.far(moon, 0), alone = Gravity.near(moon, 0);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: %s: %.0f blocks across, %.4f g, %.2f Saturn radii out (%.0f blocks), a lap of %.1f hours at %.0f blocks a second, up to %.0f over or under Saturn's middle; its reach %.0f (alone within %.0f: %.1f of its size)",
                    moon.id(), 2 * moon.halfSize(), Gravity.surfaceGravity(moon) / 11, orbit.radius() / saturn.halfSize(), orbit.radius(), lap / 72_000.0,
                    Math.sqrt(mu / orbit.radius()), highest, reach, alone, alone / moon.halfSize()));
            helper.assertTrue(orbit.plane() == 0 && moon.axialTilt() == 0, moon.id() + " must go round level and stand upright");
            helper.assertTrue(reach == orbit.reach(moon) && alone > 3.5 * moon.halfSize(), moon.id() + " must pull alone to well over its ground: " + alone);
            helper.assertTrue(orbit.nearest() - reach > inner + 50_000, moon.id() + "'s reach must stand clear of the next moon in's: " + (orbit.nearest() - reach) + " against " + inner);
            inner = orbit.farthest() + reach;
        }
        helper.assertTrue(inner < Gravity.near(saturn, 0) - 100_000, "Iapetus's reach at its farthest must stay inside where Saturn pulls alone: " + inner + " against " + Gravity.near(saturn, 0));
        helper.assertTrue(CelestialBodies.DIONE_ORBIT.nearest() - Gravity.far(CelestialBodies.DIONE, 0) > SpaceFrame.hold(SpaceFrame.SATURN) + 1_000_000,
                "Dione, the innermost, must go round well outside what Saturn's own slot keeps");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void each_moon_keeps_one_face_to_saturn(GameTestHelper helper) {
        var saturn = CelestialBodies.SATURN;
        for (CelestialBody moon : CelestialBodies.SATURN_MOONS) {
            long lap = CelestialBodies.moonOrbit(moon.id()).period();
            double worst = 0;
            for (double start : MOMENTS) for (int k = 0; k < 64; k++) {
                double time = start + lap * k / 64.0;
                Vec3 face = moon.toSpaceDirection(new Vec3(1, 0, 0), time).normalize(), toSaturn = saturn.center(time).subtract(moon.center(time)).normalize();
                worst = Math.max(worst, Math.toDegrees(Math.acos(Math.clamp(face.dot(toSaturn), -1, 1))));
                helper.assertTrue(moon.angularSpeed(time) > 0, moon.id() + " must turn the way it goes round");
            }
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: %s keeps its face to Saturn within %.2f degrees all the way round", moon.id(), worst));
            helper.assertTrue(worst < 4.5, moon.id() + " must keep one face to Saturn: " + worst + " degrees off at the worst");
            helper.assertTrue(moon.rotationPeriodTicks() == lap, moon.id() + " must turn once a lap");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_moon_rules_within_its_reach_and_holds_an_orbit(GameTestHelper helper) {
        var saturn = CelestialBodies.SATURN;
        for (CelestialBody moon : CelestialBodies.SATURN_MOONS) {
            for (double time : MOMENTS) {
                double reach = Gravity.far(moon, time);
                helper.assertTrue(Gravity.ruler(moon.center(time).add(moon.halfSize() + 5_000, 0, 0), time).body() == moon, "5,000 blocks over " + moon.id() + " its pull must rule");
                helper.assertTrue(Gravity.ruler(moon.center(time).add(0, 0, 0.98 * reach), time).body() == moon, "Just inside " + moon.id() + "'s reach its pull must rule");
                helper.assertTrue(Gravity.ruler(moon.center(time).add(0, 0, 1.05 * reach), time).body() == saturn, "Just past " + moon.id() + "'s reach Saturn's pull must rule: "
                        + Gravity.ruler(moon.center(time).add(0, 0, 1.05 * reach), time).name());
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
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void saturns_moons_have_slots_of_their_own(GameTestHelper helper) {
        for (CelestialBody moon : CelestialBodies.SATURN_MOONS) {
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
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_rail_round_saturn_meets_a_moon_in_its_way(GameTestHelper helper) {
        var dione = CelestialBodies.DIONE;
        double start = 54_321;
        double[] worst = SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, 0, () -> {
            double missed = 0, mostTime = 0;
            Vec3 center = dione.center(start), going = dione.orbitalVelocity(start).scale(20);
            Vec3 ahead = going.normalize(), aside = ahead.cross(new Vec3(0, 1, 0)).normalize();
            for (int k = 0; k < 8; k++) {
                double off = 600_000 + k * 23_000.0;
                Vec3 place = center.add(ahead.scale(off)).add(aside.scale(11_000));
                Vec3 velocity = going.add(ahead.scale(-2_500));
                Vec3 p = place, v = velocity;
                double time = start, fineTime = Double.NaN;
                for (int i = 0; i < 200_000 && Double.isNaN(fineTime); i++) {
                    Vec3[] next = stepped(p, v, time, 4);
                    p = next[0]; v = next[1]; time += 4;
                    if (dione.distanceToSurface(p, time) <= dione.entryClearance()) fineTime = time;
                    else if (!nearing(p, v, dione, time)) break;
                }
                var rail = new Rail(start, place, velocity, 0);
                rail.ahead(start + 20 * (off / 2_500 + 120));
                boolean seen = rail.lowWorld() == dione;
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rail at Dione from %.0f blocks ahead of it, aimed 11,000 from its middle: %s after %.1f s, in %d steps; by fine steps within its crossing height after %.1f s",
                        off, seen ? "comes down on it" : "passes it by" + (rail.lowWorld() == null ? "" : " (" + rail.lowWorld().id() + ")"), (rail.low() - start) / 20, rail.steps(), (fineTime - start) / 20));
                if (!seen || Double.isNaN(fineTime)) missed++;
                else mostTime = Math.max(mostTime, Math.abs(rail.low() - fineTime) / 20);
            }
            return new double[] {missed, mostTime};
        }));
        helper.assertTrue(worst[0] == 0, "A rail aimed to graze Dione must find that it comes down on it: missed " + (int) worst[0] + " times of 8");
        helper.assertTrue(worst[1] < 3, "A rail aimed at Dione must come down on it when the game's gravity has it there: " + worst[1] + " s off at the worst");
        helper.succeed();
    }
    @GameTest(template = "empty", batch = BATCH)
    public static void an_orbit_a_moon_can_come_by_is_stepped_not_one_ellipse(GameTestHelper helper) {
        var saturn = CelestialBodies.SATURN;
        double mu = Gravity.mu(saturn);
        for (double moment : MOMENTS) SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, 0, () -> {
            double start = 777_777 + moment;
            Vec3 middle = saturn.center(start), going = saturn.orbitalVelocity(start).scale(20);
            Vec3 fromRhea = middle.subtract(CelestialBodies.RHEA.center(start)).normalize();
            Vec3 across = fromRhea.cross(new Vec3(0, 1, 0)).normalize();
            double asRhea = CelestialBodies.RHEA_ORBIT.radius(), inside = 3_000_000 * CelestialBody.KSP_SCALE;
            var byRhea = new Rail(start, middle.add(fromRhea.scale(asRhea)), going.add(across.scale(Math.sqrt(mu / asRhea))), 0);
            var clear = new Rail(start, middle.add(fromRhea.scale(inside)), going.add(across.scale(Math.sqrt(mu / inside))), 0);
            var titan = CelestialBodies.TITAN;
            double out = 3 * titan.halfSize();
            var roundTitan = new Rail(start, titan.center(start).add(out, 0, 0), titan.orbitalVelocity(start).scale(20).add(0, 0, -Math.sqrt(Gravity.mu(titan) / out)), 0);
            String when = " (the space clock at " + (long) start + ")";
            helper.assertTrue(!byRhea.ellipse(), "A circle round Saturn as far out as Rhea must not be taken for one ellipse for good: Rhea comes by" + when);
            helper.assertTrue(clear.ellipse(), "A circle round Saturn 18.6 million blocks out, inside every moon's way, must be one ellipse" + when);
            helper.assertTrue(roundTitan.ellipse(), "A circle round Titan at three times its size must be one ellipse" + when);
            return null;
        }));
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void what_comes_down_onto_saturns_moons_is_taken_into_their_worlds(GameTestHelper helper) {
        double time = 500_000;
        for (CelestialBody moon : CelestialBodies.SATURN_MOONS) {
            helper.assertTrue(!CelestialBodies.noWorldYet(moon) && CelestialBodies.moonWorld(moon) && CelestialBodies.ALL.contains(moon),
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
    private static double closing(Vec3 place, Vec3 velocity, CelestialBody world, double time) {
        Vec3 from = place.subtract(world.center(time));
        return -velocity.subtract(world.orbitalVelocity(time).scale(20)).dot(from) / from.length();
    }
    private static boolean nearing(Vec3 place, Vec3 velocity, CelestialBody world, double time) { return closing(place, velocity, world, time) > 0; }
}
