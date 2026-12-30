package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.spacecraft.PathfinderOrbit;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Matrix3d;
import org.joml.Quaterniond;

/** The Pathfinder's orbit: the maths round every world. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OrbitGameTests {
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void an_orbit_round_earth_holds_its_height_for_a_lap(GameTestHelper helper) { laps(helper, CelestialBodies.EARTH); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void an_orbit_round_the_moon_holds_its_height_for_a_lap(GameTestHelper helper) { laps(helper, CelestialBodies.MOON); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void an_orbit_round_mars_holds_its_height_for_a_lap(GameTestHelper helper) { laps(helper, CelestialBodies.MARS); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void an_orbit_round_venus_holds_its_height_for_a_lap(GameTestHelper helper) { laps(helper, CelestialBodies.VENUS); }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void an_orbit_round_mercury_holds_its_height_for_a_lap(GameTestHelper helper) { laps(helper, CelestialBodies.MERCURY); }

    private static void laps(GameTestHelper helper, CelestialBody body) {
        double start = helper.getLevel().getGameTime();
        boolean earth = body == CelestialBodies.EARTH;
        Vec3 pole = earth ? new Vec3(0.15, 0.2, -1) : new Vec3(0.15, 1, 0.2);
        Vec3[] places = {new Vec3(1, 0.05, 0.02), new Vec3(1, 0.9, 0.1), new Vec3(1, 0.8, 0.85), pole, earth ? new Vec3(1, 0.1, -0.9) : new Vec3(1, 0.9, 0.1)};
        String[] names = {"face", "edge", "corner", "pole", "slant"};
        var report = new StringBuilder();
        double low = PathfinderOrbit.lowest(body), top = PathfinderOrbit.reach(body);
        for (int place = 0; place < places.length; place++) {
            double[] heights = place == 0 ? new double[] {low + 5, (low + top) / 2, top - 100}
                    : place == 4 ? new double[] {low + 0.6 * (top - low)} : new double[] {low + 5, top - 100};
            for (double height : heights) {
                Vec3 out = body.toSpaceDirection(places[place].normalize(), start);
                Vec3 position = body.center(start).add(out.scale(PathfinderOrbit.radius(body, out, height, start)));
                if (Math.abs(position.y) > CelestialBodies.spaceReach() - 60) {
                    report.append(String.format(Locale.ROOT, " %s %.0f: outside space's reach;", names[place], height));
                    continue;
                }
                report.append(String.format(Locale.ROOT, " %s %.0f: %s;", names[place], height, lap(helper, body, position, start, names[place] + " " + Math.round(height))));
            }
        }
        if (body == CelestialBodies.EARTH) {
            Vec3 out = body.toSpaceDirection(new Vec3(1, 0, -0.78).normalize(), start);
            Vec3 position = body.center(start).add(out.scale(PathfinderOrbit.radius(body, out, low + 0.1 * (top - low), start)));
            Vec3 axis = body.spinAxis(), plane = PathfinderOrbit.plane(body, position, start);
            double latitude = Math.toDegrees(Math.asin(Math.abs(out.dot(axis)))), lean = Math.toDegrees(Math.acos(plane.dot(axis)));
            helper.assertTrue(PathfinderOrbit.start(position, start) != null, "High over Earth's leaning axis, over the middle of a face and above the hover zone, an orbit must start: "
                    + body.carryWeight(position, start) + " of the carry there, " + body.distanceToSurface(position, start) + " blocks over the ground, its top " + body.carryReach());
            helper.assertTrue(Math.abs(lean - latitude) < 1,
                    "High over Earth's leaning axis, the plane must keep to the equator's as near as it can: " + lean + " degrees off it, at latitude " + latitude);
            report.append(String.format(Locale.ROOT, " steep 500: %s, %.1f degrees past the equator's;", lap(helper, body, position, start, "steep 500"), lean - latitude));
        }
        System.out.println("ORBIT_TEST " + body.id() + ":" + report);
        helper.succeed();
    }

    private static String lap(GameTestHelper helper, CelestialBody body, Vec3 position, double start, String what) {
        var orbit = new PathfinderOrbit(body, PathfinderOrbit.plane(body, position, start));
        String where = body.id() + " from the " + what;
        double height = PathfinderOrbit.height(body, position, start), speed = PathfinderOrbit.speed(body, height);
        double lap = PathfinderOrbit.lap(body, height);
        Vec3 axis = body.spinAxis().scale(body.rotationPeriodTicks() < 0 ? -1 : 1);
        Vec3 from = position.subtract(body.center(start));
        Vec3 first = orbit.next(position, start).subtract(body.center(start + 1)).subtract(from);
        if (Math.abs(from.normalize().dot(axis)) < 0.9)
            helper.assertTrue(first.dot(axis.cross(from)) > 0, where + ": the orbit must go eastward with the spin");
        double swept = 0, worstHeight = 0, worstSpeed = 0, worstTurn = 0, nearest = Double.MAX_VALUE, highest = 0;
        Vec3 up = PathfinderOrbit.up(body, position, start);
        double time = start;
        int ticks = 0;
        while (swept < 2 * Math.PI) {
            helper.assertTrue(ticks < lap * 1.35, where + ": the lap must come round within a third of its time ("
                    + Math.round(lap) + " ticks), but after " + ticks + " it had gone " + Math.round(Math.toDegrees(swept)) + " degrees");
            if (orbit.atEdge(position, time)) {
                boolean started = PathfinderOrbit.start(body.center(start).add(from), start) != null;
                helper.assertTrue(body == CelestialBodies.MOON || !started, where + ": the lap must stay inside space's height, but reached the edge at " + position);
                return started ? String.format(Locale.ROOT, "to the edge of space after %d degrees (the Moon at y %.0f)", Math.round(Math.toDegrees(swept)),
                        body.center(time).y) : "no orbit starts here (no lap could stay inside space's height)";
            }
            Vec3 next = orbit.next(position, time);
            Vec3 before = position.subtract(body.center(time)), after = next.subtract(body.center(time + 1));
            Vec3 flatBefore = before.subtract(orbit.normal().scale(before.dot(orbit.normal())));
            Vec3 flatAfter = after.subtract(orbit.normal().scale(after.dot(orbit.normal())));
            swept += Math.atan2(flatBefore.cross(flatAfter).dot(orbit.normal()), flatBefore.dot(flatAfter));
            worstSpeed = Math.max(worstSpeed, (Math.abs(after.distanceTo(before) - speed) - Math.abs(body.angularSpeed(time)) * Math.sqrt(3) * body.halfSize()) / speed);
            Vec3 nextUp = PathfinderOrbit.up(body, next, time + 1);
            double turningBy = Math.abs(body.angularSpeed(time)) * (Math.sqrt(3) * body.halfSize() + height);
            worstTurn = Math.max(worstTurn, Math.acos(Math.clamp(up.dot(nextUp), -1, 1)) - ((speed + turningBy) / height + 0.002));
            up = nextUp;
            position = next;
            time++;
            ticks++;
            worstHeight = Math.max(worstHeight, Math.abs(PathfinderOrbit.height(body, position, time) - height));
            nearest = Math.min(nearest, body.distanceToSurface(position, time));
            highest = Math.max(highest, Math.abs(position.y));
        }
        helper.assertTrue(worstHeight < 0.01, where + ": the orbit must hold its height, but strayed " + worstHeight);
        helper.assertTrue(nearest > body.entryClearance() + 50, where + ": the orbit came within " + nearest + " of the cube (entry " + body.entryClearance() + ")");
        helper.assertTrue(highest < CelestialBodies.spaceReach(), where + ": the orbit left space's reach (y " + highest + ")");
        helper.assertTrue(worstSpeed < 0.1, where + ": the orbit must keep its speed, but was off by " + worstSpeed);
        helper.assertTrue(worstTurn <= 0, where + ": up must turn smoothly, but turned " + worstTurn + " radians more than the path in a tick");
        helper.assertTrue(ticks > lap * 0.75, where + ": the lap came round too soon: " + ticks + " ticks, against " + Math.round(lap));
        double lean = Math.toDegrees(Math.acos(Math.clamp(orbit.normal().dot(axis), -1, 1)));
        double latitude = Math.toDegrees(Math.asin(Math.clamp(Math.abs(from.normalize().dot(axis)), 0, 1)));
        return String.format(Locale.ROOT, "a lap in %d ticks (%.2f of %.0f), height within %.1e, nearest %.0f, highest y %.0f, speed within %.1f%%,"
                        + " plane %.1f degrees off the equator (latitude %.1f)", ticks, ticks / lap, lap, worstHeight, nearest, highest, worstSpeed * 100, lean, latitude);
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void a_crewed_craft_settles_into_orbit_and_thrust_takes_it_out(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var earth = CelestialBodies.EARTH;
        long time = space.getGameTime();
        double day = CelestialBodies.dayTime(time);
        int[] tick = {0};
        Vec3 out = at(time, day, () -> earth.toSpaceDirection(new Vec3(1, 0, 0), time));
        var craft = SpacecraftContent.PATHFINDER.get().create(space);
        Vec3 at = earth.center(time).add(out.scale(earth.halfSize() + (PathfinderOrbit.lowest(earth) + PathfinderOrbit.reach(earth)) / 2));
        craft.moveTo(at, 0, 0);
        Vec3 ahead = at(time, day, () -> PathfinderOrbit.plane(earth, at, time)).cross(out).normalize(), side = ahead.cross(out);
        craft.setAttitude(new Quaterniond().setFromNormalized(new Matrix3d(side.x, side.y, side.z, out.x, out.y, out.z, -ahead.x, -ahead.y, -ahead.z)));
        space.addFreshEntity(craft);
        var pilot = helper.makeMockPlayer(GameType.CREATIVE);
        pilot.moveTo(craft.position());
        craft.interact(pilot, InteractionHand.MAIN_HAND);
        helper.assertTrue(craft.getControllingPassenger() == pilot, "The stand-in must pilot the craft");
        double[] clock = {day};
        Runnable step = () -> {
            double now = clock[0];
            at(time, now, () -> { craft.tick(); return null; });
            tick[0]++;
            double wanted = at(time, now, () -> earth.rotationRadians(time + 1));
            double next = now + CelestialBodies.DAY_RATE - (double) CelestialBodies.CLOCK_DAY / MarsOrbit.earthYear();
            for (int i = 0; i < 4; i++) {
                double guess = next;
                double off = turned(at(time, guess, () -> earth.rotationRadians(time)) - wanted);
                double rate = turned(at(time, guess + 0.5, () -> earth.rotationRadians(time)) - at(time, guess - 0.5, () -> earth.rotationRadians(time)));
                if (Math.abs(rate) < 1.0E-12) break;
                next -= off / rate;
            }
            clock[0] = next;
        };
        Supplier<Double> height = () -> at(time, clock[0], () -> PathfinderOrbit.height(earth, craft.position(), time));
        Supplier<Vec3> ground = () -> at(time, clock[0], () -> PathfinderOrbit.up(earth, craft.position(), time));
        craft.receiveInput(pilot, 0, 0, 0, 0, 0, false);
        for (int i = 0; i < PathfinderOrbit.SETTLE - 1; i++) step.run();
        helper.assertTrue(craft.orbit() == null, "The craft must wait a second before it settles into orbit");
        step.run(); step.run();
        helper.assertTrue(craft.orbit() != null && craft.orbit().body() == earth, "Let go over Earth's lowest orbit, the craft must settle into orbit round it");
        double start = height.get();
        Vec3 startPosition = craft.position();
        double worst = 0;
        for (int i = 0; i < 1300; i++) {
            step.run();
            worst = Math.max(worst, Math.abs(height.get() - start));
        }
        double swept = Math.toDegrees(Math.acos(Math.clamp(startPosition.subtract(earth.center(time)).normalize()
                .dot(craft.position().subtract(earth.center(time)).normalize()), -1, 1)));
        double due = Math.toDegrees(1300 * PathfinderOrbit.speed(earth, start) / (earth.halfSize() + start));
        helper.assertTrue(swept > 0.75 * due, "The orbit must carry the craft round Earth: " + swept + " degrees, against some " + due);
        helper.assertTrue(worst < Math.max(3, 0.002 * start), "The craft must keep its height round the orbit: strayed " + worst + " from " + start);
        helper.assertTrue(craft.up().dot(ground.get()) > 0.999, "The world must stay below the craft round the edge: up " + craft.up() + " against the ground's " + ground.get());
        Vec3 before = craft.position();
        step.run();
        double orbitPace = craft.position().distanceTo(before);
        craft.receiveInput(pilot, 1, 0, 0, 0, 0, false);
        before = craft.position();
        step.run();
        helper.assertTrue(craft.orbit() == null, "Thrust must take the craft out of orbit at once");
        double pace = craft.position().distanceTo(before);
        double carried = Math.min(orbitPace, PathfinderEntity.SPACE_TOP_SPEED);
        helper.assertTrue(pace > carried * 0.9, "Leaving orbit the craft must carry on at its pace: " + pace + " against " + orbitPace
                + " (its top speed " + PathfinderEntity.SPACE_TOP_SPEED + ")");
        for (int i = 0; i < 20; i++) step.run();
        helper.assertTrue(craft.orbit() == null, "Under thrust the craft must stay out of orbit");
        craft.receiveInput(pilot, 0, 0, 0, 0, 0, false);
        for (int i = 0; i < PathfinderOrbit.SETTLE + 1; i++) step.run();
        helper.assertTrue(craft.orbit() != null, "Let go again, the craft must settle into a new orbit");
        craft.receiveInput(pilot, 0, 1, 0, 1, 0, false);
        for (int i = 0; i < 10; i++) step.run();
        helper.assertTrue(craft.orbit() != null, "Turning must not take the craft out of orbit");
        craft.receiveInput(pilot, 0, 0, 0, 0, 0, false);
        pilot.stopRiding();
        step.run();
        helper.assertTrue(craft.orbit() == null, "A craft with nobody at the controls must not orbit");
        craft.discard();
        helper.succeed();
    }
    private static <T> T at(long time, double dayTime, Supplier<T> work) { return CelestialBodies.atDayTime(time, dayTime, work); }
    private static double turned(double angle) { return angle - 2 * Math.PI * Math.rint(angle / (2 * Math.PI)); }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void no_orbit_in_the_hover_zone_or_out_of_reach(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var mars = CelestialBodies.MARS;
        var earth = CelestialBodies.EARTH;
        long time = space.getGameTime();
        double day = CelestialBodies.dayTime(time);
        Vec3 earthOut = earth.toSpaceDirection(new Vec3(1, 0, 0), time);
        var craft = SpacecraftContent.PATHFINDER.get().create(space);
        craft.moveTo(earth.center(time).add(earthOut.scale(earth.halfSize() + PathfinderOrbit.lowest(earth) - 40)), 0, 0);
        space.addFreshEntity(craft);
        var pilot = helper.makeMockPlayer(GameType.CREATIVE);
        pilot.moveTo(craft.position());
        craft.interact(pilot, InteractionHand.MAIN_HAND);
        craft.receiveInput(pilot, 0, 0, 0, 0, 0, false);
        for (int i = 0; i < 100; i++) { int tick = i; at(time, day + tick, () -> { craft.tick(); return null; }); }
        helper.assertTrue(craft.orbit() == null, "Let go in the hover zone, the craft must hover, not orbit");
        Vec3 out = mars.toSpaceDirection(new Vec3(1, 0, 0), time);
        helper.assertTrue(PathfinderOrbit.start(mars.center(time).add(out.scale(mars.halfSize() + PathfinderOrbit.reach(mars) + 50)), time) == null,
                "Out of reach, no orbit must start");
        helper.assertTrue(PathfinderOrbit.start(mars.center(time).add(out.scale(mars.halfSize() + PathfinderOrbit.reach(mars) - 50)), time) != null,
                "Just within reach, an orbit must start");
        craft.ejectPassengers();
        craft.discard();
        helper.succeed();
    }
}
