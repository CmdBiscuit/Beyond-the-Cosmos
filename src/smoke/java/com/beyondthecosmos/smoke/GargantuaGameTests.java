package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.GargantuaHazards;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.Rail;
import com.beyondthecosmos.space.SaturnOrbit;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.StarSystem;
import com.beyondthecosmos.space.WormholeTransit;
import com.beyondthecosmos.world.PantagruelWaves;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Gargantua's system: its numbers and pulls. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GargantuaGameTests {
    private static final String BATCH = "gargantua";

    private static long time(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(CelestialBodies.SPACE).getGameTime(); }

    @GameTest(template = "empty", batch = BATCH)
    public static void gargantua_pulls_as_planned(GameTestHelper helper) {
        long time = time(helper);
        var gargantua = CelestialBodies.GARGANTUA;
        double horizonPull = Gravity.surfaceGravity(gargantua), grown = CelestialBody.KSP_SCALE;
        helper.assertTrue(Math.abs(Gargantua.HORIZON - 2_000_000 * grown) < 1 && Math.abs(horizonPull - 25 / grown) < 1.0E-6,
                "Gargantua's horizon is 12.4 million blocks out and pulls 4.03 there: " + Gargantua.HORIZON + ", " + horizonPull);
        helper.assertTrue(StarSystem.of(Gargantua.ORIGIN) == StarSystem.GARGANTUA && StarSystem.of(CelestialBodies.EARTH.center(time)) == StarSystem.SOL
                && StarSystem.of(CelestialBodies.SATURN.center(time)) == StarSystem.SOL, "Gargantua's system is its own, and the Solar System's worlds are not in it");
        double[] radii = {15, 50, 150}, speeds = {1826, 1000, 577}, hours = {28.7 * grown, 7.3 * 24 * grown, 37.8 * 24 * grown}, pulls = {1.3, 0.8, 0.9};
        for (int i = 0; i < 3; i++) {
            CelestialBody planet = CelestialBodies.GARGANTUA_PLANETS.get(i);
            Vec3 at = planet.center(time);
            double out = at.distanceTo(Gargantua.ORIGIN) / Gargantua.HORIZON, speed = planet.orbitalVelocity(time).scale(20).length();
            double lap = CelestialBodies.gargantuaOrbit(planet.id()).period() / 72_000.0, pull = Gravity.surfaceGravity(planet) / 11;
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: gargantua: %s %.2f of its radii out, going %.0f blocks a second, a lap %.1f hours, pulling %.2f g; in %s's system",
                    planet.id(), out, speed, lap, pull, StarSystem.of(at).starName()));
            helper.assertTrue(Math.abs(out / radii[i] - 1) < 0.04, planet.id() + " goes round " + radii[i] + " of Gargantua's radii out: " + out);
            helper.assertTrue(Math.abs(speed / speeds[i] - 1) < 0.05, planet.id() + " goes round at some " + speeds[i] + " blocks a second: " + speed);
            helper.assertTrue(Math.abs(lap / hours[i] - 1) < 0.03, planet.id() + "'s lap is some " + hours[i] + " hours: " + lap);
            helper.assertTrue(Math.abs(pull - pulls[i]) < 1.0E-6, planet.id() + " pulls " + pulls[i] + " of Earth's: " + pull);
            helper.assertTrue(StarSystem.of(at) == StarSystem.GARGANTUA && StarSystem.GARGANTUA.has(planet) && !StarSystem.SOL.has(planet), planet.id() + " is in Gargantua's system");
            var near = Gravity.ruler(at.add(planet.halfSize() * 3, 0, 0), time);
            helper.assertTrue(near.body() == planet, planet.id() + " rules close over itself: " + near.name());
        }
        var between = Gravity.ruler(Gargantua.ORIGIN.add(0, 0, 32 * Gargantua.HORIZON), time);
        helper.assertTrue(between.body() == null && between.system() == StarSystem.GARGANTUA && between.mu() == Gargantua.MU,
                "Between its worlds Gargantua rules, as the Sun does in the Solar System: " + between.name());
        Vec3 pull = between.pull(Gargantua.ORIGIN.add(0, 0, 32 * Gargantua.HORIZON), Vec3.ZERO, time);
        helper.assertTrue(pull.z < 0 && Math.abs(pull.length() - Gargantua.MU / Math.pow(32 * Gargantua.HORIZON, 2)) < 1.0E-9, "Gargantua pulls toward its middle by its strength: " + pull);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_wormholes_mouths_stand_as_planned(GameTestHelper helper) {
        long now = time(helper);
        double year = SaturnOrbit.saturnYear();
        for (int k = 0; k < 12; k++) {
            double time = now + year * k / 12;
            Vec3 saturn = CelestialBodies.SATURN.center(time), near = CelestialBodies.WORMHOLE.center(time), far = CelestialBodies.FAR_WORMHOLE.center(time);
            Vec3 sunward = CelestialBodies.sunPosition(time).subtract(saturn).normalize(), out = near.subtract(saturn);
            helper.assertTrue(Math.abs(out.length() - Gargantua.NEAR_MOUTH_OUT) < 1 && out.normalize().dot(sunward) > Math.cos(Math.toRadians(31)),
                    "The near mouth stands 31 million blocks from Saturn's middle on its sunward side: " + out.length() + ", " + Math.toDegrees(Math.acos(out.normalize().dot(sunward))) + " degrees off sunward");
            helper.assertTrue(Math.abs(far.distanceTo(Gargantua.ORIGIN) - 25 * Gargantua.HORIZON) < 1 && Math.abs(far.y - Gargantua.ORIGIN.y) < 1,
                    "The far mouth stands 25 of Gargantua's radii out in its planets' plane: " + far.distanceTo(Gargantua.ORIGIN));
            Vec3 fromMiddle = far.subtract(Gargantua.ORIGIN).normalize(), round = new Vec3(fromMiddle.z, 0, -fromMiddle.x);
            Vec3 toSaturn = saturn.subtract(near).normalize();
            helper.assertTrue(round.dot(toSaturn) > 0.999, "At the far mouth the planets' way round must be the way from the near mouth to Saturn: " + round.dot(toSaturn));
            for (var moon : CelestialBodies.SATURN_MOONS) {
                double apart = moon.center(time).distanceTo(near), reach = Gravity.far(moon, time);
                helper.assertTrue(apart > reach + 4 * Gargantua.MOUTH_RADIUS, "The near mouth must stand clear of " + moon.id() + "'s reach: " + apart + " against " + reach);
            }
            Vec3 in = near.add(new Vec3(-25_000, 3_000, 7_000));
            helper.assertTrue(Gargantua.through(in, true, time).distanceTo(far.subtract(in.subtract(near))) < 1.0E-3, "Into the near mouth, out of the far one on the far side");
            helper.assertTrue(Gargantua.through(Gargantua.through(in, true, time), false, time).distanceTo(in) < 1.0E-3, "Through and back again, where one went in");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void what_goes_into_a_mouth_goes_through(GameTestHelper helper) {
        long time = time(helper);
        for (var mouth : new CelestialBody[] {CelestialBodies.WORMHOLE, CelestialBodies.FAR_WORMHOLE}) {
            Vec3 middle = mouth.center(time), going = mouth.orbitalVelocity(time).scale(20);
            Vec3 in = middle.add(20_000, 0, 0), out = middle.add(Gargantua.MOUTH_RADIUS * 1.8, 0, 0);
            helper.assertTrue(WormholeTransit.goingInto(in, going.add(-1500, 0, 0), time) == mouth, "Inside " + mouth.id() + " going in, it goes through");
            helper.assertTrue(WormholeTransit.goingInto(in, going.add(1500, 0, 0), time) == null, "Inside " + mouth.id() + " going out of it (just come through), it does not");
            helper.assertTrue(WormholeTransit.goingInto(out, going.add(-1500, 0, 0), time) == null, "Outside " + mouth.id() + ", nothing");
            helper.assertTrue(WormholeTransit.goingInto(in, going, time) == null, "Going as " + mouth.id() + " goes, nothing goes in");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void gargantuas_squares_stand_clear(GameTestHelper helper) {
        long time = time(helper);
        var squares = List.of(SpaceFrame.WORMHOLE, SpaceFrame.FAR_WORMHOLE, SpaceFrame.PANTAGRUEL, SpaceFrame.PANURGE, SpaceFrame.THELEME);
        for (var slot : squares) {
            for (var other : SpaceFrame.PLANETS) {
                if (other == slot) continue;
                boolean apart = Math.abs(other.middle().x - slot.middle().x) >= other.reach() + slot.reach() || Math.abs(other.middle().z - slot.middle().z) >= other.reach() + slot.reach();
                helper.assertTrue(apart, slot.id() + "'s square must stand clear of " + other.id() + "'s");
            }
            double r = slot.reach(), nearX = Math.clamp(0, slot.middle().x - r, slot.middle().x + r), nearZ = Math.clamp(0, slot.middle().z - r, slot.middle().z + r);
            helper.assertTrue(Math.hypot(nearX, nearZ) > SpaceFrame.EARTH_PART, slot.id() + "'s square must stand clear of Earth's part of space");
            var world = slot.follows();
            Vec3 by = world.center(time).add(100_000, 0, 50_000);
            helper.assertTrue(DeepSpace.home(by, time) == world && SpaceFrame.forTrue(by, time) == slot, "A place by " + world.id() + " must be kept in its square: " + DeepSpace.home(by, time));
        }
        Vec3 empty = Gargantua.ORIGIN.add(80 * Gargantua.HORIZON, 0, -60 * Gargantua.HORIZON);
        helper.assertTrue(DeepSpace.home(empty, time) == null && SpaceFrame.forTrue(empty, time) == SpaceFrame.FAR_WORMHOLE,
                "Far from Gargantua's worlds a place in its system is put in the far mouth's square (nothing there is Earth's)");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void gargantua_burns_and_swallows(GameTestHelper helper) {
        Vec3 origin = Gargantua.ORIGIN, up = GargantuaHazards.DISK_UP, along = new Vec3(1, 0, 0);
        double r = Gargantua.HORIZON;
        helper.assertTrue(GargantuaHazards.pastHorizon(origin.add(0, 0, 0.99 * r)) && !GargantuaHazards.pastHorizon(origin.add(0, 0, 1.01 * r)), "The horizon is where it is");
        helper.assertTrue(GargantuaHazards.inDisk(origin.add(along.scale(6 * r))) > 0.99, "The disk's middle plane, 6 radii out, burns");
        helper.assertTrue(GargantuaHazards.inDisk(origin.add(along.scale(6 * r)).add(up.scale(0.15 * r))) > 0, "Within its thickness, 6 radii out, it burns");
        helper.assertTrue(GargantuaHazards.inDisk(origin.add(along.scale(6 * r)).add(up.scale(0.25 * r))) == 0, "Over its thickness it does not");
        helper.assertTrue(GargantuaHazards.inDisk(origin.add(along.scale(2 * r))) == 0 && GargantuaHazards.inDisk(origin.add(along.scale(13 * r))) == 0,
                "Inside its inner edge and past its outer one there is no disk");
        double rise = Math.tan(Gargantua.DISK_TILT) * 10 * r;
        helper.assertTrue(GargantuaHazards.inDisk(origin.add(0, -rise, 10 * r)) > 0.9 && GargantuaHazards.inDisk(origin.add(0, rise, 10 * r)) == 0,
                "The disk is tipped from the planets' plane as it is drawn");
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        Vec3 truly = origin.add(along.scale(7 * r));
        Vec3 local = SpaceFrame.FAR_WORMHOLE.toLocal(truly, time);
        boolean held = SpaceFrame.at(local).equals(SpaceFrame.FAR_WORMHOLE);
        if (!held) {
            var slot = DeepSpace.slotFor(space.getServer(), truly, time);
            if (slot != null) local = slot.toLocal(truly, time);
        }
        int cx = SectionPos.blockToSectionCoord(local.x), cz = SectionPos.blockToSectionCoord(local.z);
        space.setChunkForced(cx, cz, true);
        LivingEntity pig = EntityType.PIG.create(space);
        helper.assertTrue(pig != null, "A pig to put in the disk");
        pig.moveTo(local.x, local.y, local.z, 0, 0);
        pig.setNoGravity(true);
        space.addFreshEntity(pig);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: gargantua: a pig put in the disk, 7 radii out, at %.0f %.0f %.0f in space's dimension (%s)", local.x, local.y, local.z, SpaceFrame.at(local).id()));
        helper.runAfterDelay(60, () -> {
            boolean dead = !pig.isAlive();
            System.out.println("COSMOS_TEST: gargantua: the pig in the disk after three seconds: " + (dead ? "burnt up" : "alive, health " + pig.getHealth()));
            space.setChunkForced(cx, cz, false);
            if (!dead) pig.discard();
            helper.assertTrue(dead, "A creature in Gargantua's disk must burn up within three seconds: health " + pig.getHealth());
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void warp_ends_before_a_mouth_and_the_disk(GameTestHelper helper) {
        long time = time(helper);
        double clock = SpaceTime.at(time);
        double grown = CelestialBody.KSP_SCALE;
        Vec3 mouth = CelestialBodies.WORMHOLE.center(time), going = CelestialBodies.WORMHOLE.orbitalVelocity(time).scale(20);
        Vec3 toSaturn = CelestialBodies.SATURN.center(time).subtract(mouth).normalize();
        Vec3 from = mouth.subtract(toSaturn.scale(300_000 * grown));
        var rail = new Rail(clock, from, going.add(toSaturn.scale(1500)), 0);
        rail.ahead(clock + 20 * 600 * grown);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: gargantua: a rail at the near mouth from 1.86 million blocks: meets %s after %.0f s, in %d steps",
                rail.lowWorld() == null ? "nothing" : rail.lowWorld().id(), (rail.low() - clock) / 20, rail.steps()));
        helper.assertTrue(rail.lowWorld() == CelestialBodies.WORMHOLE, "A rail through the near mouth must meet it ahead: " + (rail.lowWorld() == null ? "nothing" : rail.lowWorld().id()));
        double seconds = (rail.low() - clock) / 20;
        helper.assertTrue(seconds > 130 * grown && seconds < 175 * grown, "... some sixteen minutes on (1.49 million blocks at 1,500 and more): " + seconds);
        Vec3 out = Gargantua.ORIGIN.add(20 * Gargantua.HORIZON, 0, 0);
        double circular = Math.sqrt(Gargantua.MU / (20 * Gargantua.HORIZON));
        var dive = new Rail(clock, out, new Vec3(-0.6 * circular, 0, -0.1 * circular), 0);
        dive.ahead(clock + 20 * 40_000 * grown);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: gargantua: a rail diving in from 20 radii: meets %s after %.0f s, %.1f radii from the middle",
                dive.lowWorld() == null ? "nothing" : dive.lowWorld().id(), (dive.low() - clock) / 20, dive.lowWorld() == null ? -1 : dive.place(dive.low()).distanceTo(Gargantua.ORIGIN) / Gargantua.HORIZON));
        helper.assertTrue(dive.lowWorld() == CelestialBodies.GARGANTUA, "A rail diving into Gargantua's disk must meet Gargantua ahead");
        helper.assertTrue(dive.place(dive.low()).distanceTo(Gargantua.ORIGIN) > 11 * Gargantua.HORIZON, "... at the disk's outer edge, not deeper");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void pantagruels_waves_come_every_five_minutes(GameTestHelper helper) {
        var waves = PantagruelWaves.class;
        double x = 12_345.5, z = -6_789.5;
        List<Double> crests = new ArrayList<>();
        double before = Double.NaN;
        for (int tick = 0; tick < 72_000; tick += 20) {
            double ahead = PantagruelWaves.nearest(x, z, tick).ahead();
            if (!Double.isNaN(before) && before > 0 && ahead <= 0) crests.add(tick / 20.0);
            before = ahead;
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: gargantua: %d of %s's crests over one place in an hour, first at %.0f s", crests.size(), waves.getSimpleName(), crests.isEmpty() ? Double.NaN : crests.get(0)));
        helper.assertTrue(crests.size() >= 11 && crests.size() <= 13, "A wave must go over a place every five minutes: " + crests.size() + " in an hour");
        for (int i = 1; i < crests.size(); i++) helper.assertTrue(Math.abs(crests.get(i) - crests.get(i - 1) - 300) <= 1, "... evenly: " + crests);
        double tallest = PantagruelWaves.heightAt(3, 0);
        helper.assertTrue(tallest > 180 && tallest < 260, "A crest stands a couple of hundred blocks over the sea: " + tallest);
        helper.assertTrue(PantagruelWaves.heightAt(3, 100) < 0.2 * tallest && PantagruelWaves.heightAt(3, -100) > 0.8 * tallest,
                "Its front is steep and its back long");
        var held = PantagruelWaves.holding(new Vec3(x, PantagruelWaves.SEA + 1, z), crests.get(0) * 20);
        helper.assertTrue(held != null && PantagruelWaves.thrown(held).x * 20 < PantagruelWaves.SPEED,
                "Under a crest one is held, and thrown on more slowly than the wave runs");
        helper.assertTrue(PantagruelWaves.holding(new Vec3(x, PantagruelWaves.SEA + 1, z), (crests.get(0) + 120) * 20) == null,
                "Two minutes after its crest a wave has let go");
        helper.succeed();
    }

    private GargantuaGameTests() {}
}
