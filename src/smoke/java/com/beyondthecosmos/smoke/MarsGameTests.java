package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.spacecraft.CraftTravel;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.spacecraft.PathfinderHull;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import com.beyondthecosmos.world.Auroras;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.MarsDustStorm;
import com.beyondthecosmos.world.MarsGeography;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MarsGameTests {
    public static Vec3 surfaceAt(double lat, double lon) {
        var body = CelestialBodies.MARS;
        double a = Math.toRadians(lon - 35), phi = Math.toRadians(lat);
        Vec3 direction = new Vec3(Math.cos(phi) * Math.cos(a), Math.sin(phi), Math.cos(phi) * Math.sin(a));
        Vec3 space = body.center(0).add(body.toSpaceDirection(direction.scale(body.halfSize() + 0.5 * CelestialBodies.SIZE_SCALE * CelestialBody.ROUND_SIZE), 0));
        return body.surfacePosition(space, 0, 0, 0);
    }
    private static MarsGeography.Column column(double lat, double lon) {
        Vec3 at = surfaceAt(lat, lon);
        return MarsGeography.at(at.x, at.z);
    }

    @GameTest(template = "empty")
    public static void mars_terrain_follows_the_orbital_art(GameTestHelper helper) {
        var plains = column(40, 120);
        var shoulder = column(19, -126);
        var caldera = column(19.7, -134.5);
        var valles = column(-11, -70);
        helper.assertTrue(shoulder.region() == MarsGeography.Region.VOLCANIC && shoulder.height() > plains.height() + 80,
                "Olympus Mons must tower over the plains: " + shoulder + " vs " + plains);
        helper.assertTrue(caldera.height() < shoulder.height() + 120 && caldera.height() > plains.height(),
                "Olympus must have a summit caldera: " + caldera);
        helper.assertTrue(valles.region() == MarsGeography.Region.CANYON && valles.height() < plains.height() - 30,
                "Valles Marineris must cut deep below the plains: " + valles + " vs " + plains);
        helper.assertTrue(column(88, 0).region() == MarsGeography.Region.POLAR && column(-88, 0).region() == MarsGeography.Region.POLAR,
                "Both poles must be icy");
        helper.assertTrue(column(45, 100).region() != MarsGeography.Region.POLAR, "Mid-latitudes must not be icy");
        for (double lat = -85; lat <= 85; lat += 17) for (double lon = -180; lon < 180; lon += 23) {
            double h = column(lat, lon).height();
            helper.assertTrue(h >= -40 && h <= 312, "Mars terrain must stay inside its world: " + h + " at " + lat + "," + lon);
        }
        helper.assertTrue(Math.abs(SpaceEnvironment.gravityFactor(CelestialBodies.MARS_DIMENSION) - 0.38) < 1e-9, "Mars gravity must be 0.38 g");
        helper.succeed();
    }

    static double marsSunHeight(Vec3 surface, double time, double dayTime) {
        var body = CelestialBodies.MARS;
        return CelestialBodies.atDayTime(time, dayTime, () -> {
            Vec3 at = body.spacePosition(surface, time);
            Vec3 sun = CelestialBodies.marsSurfaceSun(surface.x, surface.z, time).subtract(at).normalize();
            return body.frameAt(surface.x, surface.z, time).up().dot(sun);
        });
    }
    @GameTest(template = "empty")
    public static void mars_days_are_regular(GameTestHelper helper) {
        double rate = CelestialBodies.DAY_RATE;
        for (double lat : new double[] {0, 40, -40}) for (double lon : new double[] {20, -122, 160}) {
            Vec3 site = surfaceAt(lat, lon);
            double previous = marsSunHeight(site, 0, 0), last = Double.NaN;
            int sunrises = 0;
            for (int t = 125; t < 750_000; t += 125) {
                double h = marsSunHeight(site, t, t * rate);
                if (previous < 0 && h >= 0) {
                    helper.assertTrue(Double.isNaN(last) || Math.abs(t - last - CelestialBodies.DAY_TICKS) <= 250,
                            "A Mars sol must last one day (" + (t - last) + " ticks at " + lat + "," + lon + ")");
                    last = t; sunrises++;
                }
                previous = h;
            }
            helper.assertTrue(sunrises >= 12, "The Sun must rise every day on Mars at " + lat + "," + lon + ": " + sunrises);
        }
        helper.assertTrue(marsSunHeight(surfaceAt(0, 0), 0, 6000) > 0.9 && marsSunHeight(surfaceAt(0, 180), 0, 6000) < -0.9,
                "Mars's lit half must face its Sun");
        long year = MarsOrbit.marsYear(), northSummer = 0, northWinter = 0;
        for (long t = 0; t < year; t += year / 400) {
            double season = Math.sin(MarsOrbit.yearAngle(t));
            if (season > Math.sin(MarsOrbit.yearAngle(northSummer))) northSummer = t;
            if (season < Math.sin(MarsOrbit.yearAngle(northWinter))) northWinter = t;
        }
        Vec3 cap = surfaceAt(85, 0);
        helper.assertTrue(marsSunHeight(cap, northSummer, 18_000) > 0 && marsSunHeight(cap, northWinter, 6000) < 0,
                "The north cap must have midnight sun in its summer and polar night in winter");
        var orbit = CelestialBodies.MARS;
        double nearest = Double.MAX_VALUE, farthest = 0, sunNear = Double.MAX_VALUE, sunFar = 0;
        for (long t = 0; t < 2 * year; t += year / 200) {
            double d = orbit.center(t).length();
            nearest = Math.min(nearest, d); farthest = Math.max(farthest, d);
            double r = MarsOrbit.sunDistanceRatio(t);
            sunNear = Math.min(sunNear, r); sunFar = Math.max(sunFar, r);
        }
        System.out.println("COSMOS_PROBE: Mars from Earth " + (int) nearest + " to " + (int) farthest + " blocks, now " + (int) orbit.center(0).length()
                + "; from the Sun " + sunNear + " to " + sunFar + " AU");
        double au = CelestialBodies.DISTANCE_SCALE * CelestialBodies.apart();
        helper.assertTrue(nearest > 60_000 * au && farthest < 420_000 * au && orbit.center(0).length() > 150_000 * au, "Mars must be far out, but reachable");
        helper.assertTrue(sunNear > 1.36 && sunNear < 1.40 && sunFar > 1.64 && sunFar < 1.68, "Mars's orbit must be its real ellipse");
        for (long t = 0; t < year; t += year / 50) {
            Vec3 fromSun = orbit.center(t).subtract(CelestialBodies.sunPosition(t));
            Vec3 velocity = orbit.orbitalVelocity(t).subtract(CelestialBodies.sunPosition(t + 0.5).subtract(CelestialBodies.sunPosition(t - 0.5))).scale(20);
            double horizontal = Math.hypot(fromSun.x, fromSun.z);
            double expected = Math.sqrt(Gravity.sunMu() * (2 / horizontal - 1 / MarsOrbit.marsRadius()));
            helper.assertTrue(Math.abs(Math.hypot(velocity.x, velocity.z) / expected - 1) < 0.005,
                    "Mars must go round the Sun as fast as its pull needs: " + Math.hypot(velocity.x, velocity.z) + " against " + expected + " at " + t);
        }
        for (var world : CelestialBodies.ALL) for (Vec3 from : new Vec3[] {new Vec3(0, 1500, 30_000), new Vec3(-50_000, 0, 0), new Vec3(400_000, 0, -300_000)}) {
            Vec3 arrival = PathfinderEntity.hyperdriveArrival(world, from, 5000);
            double clearance = world.distanceToSurface(arrival, 5000), standoff = PathfinderEntity.hyperStandoff(world);
            helper.assertTrue(Math.abs(clearance - standoff) < 50,
                    "A hyperdrive jump to " + world.id() + " must drop out about " + Math.round(standoff) + " blocks out: " + clearance);
            helper.assertTrue(standoff > world.carryReach(), "A hyperdrive jump to " + world.id() + " must drop out past its hover zone: " + standoff);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1500)
    public static void auroras_come_every_four_hours_and_on_command(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var auroras = Auroras.class;
        var state = Auroras.state(server);
        long now = server.overworld().getGameTime(), interval = Auroras.INTERVAL;
        for (var sky : Auroras.Sky.values())
            helper.assertTrue(state.next(sky) > now && state.next(sky) <= now + interval,
                    "The next " + sky + " aurora must be due within four hours: " + (state.next(sky) - now) + " ticks (" + auroras.getSimpleName() + ")");
        helper.assertTrue(Auroras.DURATION == 24_000 && interval == 288_000, "Auroras: every four hours, for twenty minutes");
        var console = server.createCommandSourceStack().withSuppressedOutput().withLevel(server.getLevel(CelestialBodies.SPACE));
        server.getCommands().performPrefixedCommand(console, "aurora start 120");
        long ramp = Auroras.RAMP;
        helper.runAfterDelay(ramp + 20, () -> {
            double time = server.overworld().getGameTime();
            helper.assertTrue(state.intensity(Auroras.Sky.EARTH, time) == 1
                    && state.intensity(Auroras.Sky.MARS, time) == 1, "/aurora start must light both worlds' auroras");
            server.getCommands().performPrefixedCommand(console, "aurora stop");
            helper.runAfterDelay(ramp + 20, () -> {
                double later = server.overworld().getGameTime();
                helper.assertTrue(state.intensity(Auroras.Sky.EARTH, later) == 0
                        && state.intensity(Auroras.Sky.MARS, later) == 0, "/aurora stop must fade them out");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty")
    public static void pathfinder_hull_follows_the_model(GameTestHelper helper) {
        var craft = SpacecraftContent.PATHFINDER.get().create(helper.getLevel());
        craft.moveTo(100.5, 120, 100.5, 30, 0);
        Predicate<Vec3> solid = local -> PathfinderHull.blocks(craft, craft.modelToWorld(local), 0.3, 1.8);
        double wing = PathfinderHull.WING;
        helper.assertTrue(solid.test(new Vec3(1.9, 0.6, 1.5)) && solid.test(new Vec3(-1.9, 0.6, 1.5)), "The nacelles must be solid");
        helper.assertTrue(solid.test(new Vec3(2.6, 1.1, 1.5)) && solid.test(new Vec3(-2.6, 1.1, 1.5)), "The wings must be solid");
        helper.assertTrue(solid.test(new Vec3(0, 2.4, -0.5)), "The closed canopy must be solid");
        helper.assertTrue(solid.test(new Vec3(-1.6, wing, 0.3)), "The cockpit's side must be solid");
        helper.assertTrue(!solid.test(PathfinderEntity.BOARDING) && !solid.test(new Vec3(1.84375, wing, 0.3125)),
                "The wing roots must be open to stand on");
        helper.assertTrue(!solid.test(new Vec3(-2.0, 2.6, 0.3)) && !solid.test(new Vec3(0, 0.9, -4.2)) && !solid.test(new Vec3(-3.2, 0, -2.0)),
                "There must be no invisible walls outside the ship");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1500)
    public static void mars_dust_storms_come_hourly_and_on_command(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var storm = MarsDustStorm.class;
        long ramp = MarsDustStorm.RAMP;
        helper.assertTrue(MarsDustStorm.intensity(1000, 9000, 999) == 0
                && MarsDustStorm.intensity(1000, 9000, 1000 + ramp / 2) == 0.5f
                && MarsDustStorm.intensity(1000, 9000, 5000) == 1
                && MarsDustStorm.intensity(1000, 9000, 9000) == 0, "Dust storms must build up and clear smoothly");
        var state = MarsDustStorm.state(server);
        long now = server.overworld().getGameTime();
        helper.assertTrue(state.next() > now && state.next() <= now + MarsDustStorm.INTERVAL,
                "The next storm must be due within the hour: " + (state.next() - now) + " ticks (" + storm.getSimpleName() + ")");
        var console = server.createCommandSourceStack().withSuppressedOutput();
        server.getCommands().performPrefixedCommand(console, "duststorm start 120");
        helper.assertTrue(state.end() == now + 2400, "/duststorm start 120 must raise a two-minute storm");
        ServerLevel mars = server.getLevel(CelestialBodies.MARS_DIMENSION);
        var walker = EntityType.ARMOR_STAND.create(mars);
        Vec3 site = surfaceAt(42, 118);
        walker.moveTo(site.x, 90, site.z, 0, 0);
        walker.setNoGravity(true);
        mars.addFreshEntity(walker);
        helper.runAfterDelay(ramp + 20, () -> {
            helper.assertTrue(state.intensity(server.overworld().getGameTime()) == 1, "The storm must reach full strength");
            SpaceEnvironment.update(walker);
            helper.assertTrue(Math.abs(SpaceEnvironment.stormSpeedShare(walker) - (1 - SpaceEnvironment.STORM_SLOWDOWN)) < 0.02,
                    "A full dust storm must slow walking: " + SpaceEnvironment.stormSpeedShare(walker));
            server.getCommands().performPrefixedCommand(console, "duststorm stop");
            helper.runAfterDelay(ramp + 20, () -> {
                helper.assertTrue(state.intensity(server.overworld().getGameTime()) == 0, "/duststorm stop must clear the storm");
                SpaceEnvironment.update(walker);
                helper.assertTrue(SpaceEnvironment.stormSpeedShare(walker) == 1, "Walking must recover once the storm clears");
                walker.discard();
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void mars_dimension_generates_the_mapped_surface(GameTestHelper helper) {
        ServerLevel mars = helper.getLevel().getServer().getLevel(CelestialBodies.MARS_DIMENSION);
        helper.assertTrue(mars != null, "The Mars dimension must exist");
        double[][] sites = {{42, 118}, {19, -126}, {-11, -70}, {86, 20}};
        for (double[] site : sites) {
            Vec3 at = surfaceAt(site[0], site[1]);
            var pos = BlockPos.containing(at);
            mars.getChunk(pos);
            int ground = mars.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
            var column = MarsGeography.at(pos.getX(), pos.getZ());
            helper.assertTrue(Math.abs(ground - column.height()) < 3, "Mars ground must follow its map at " + site[0] + "," + site[1]
                    + ": generated " + ground + ", mapped " + column.height());
            BlockState top = mars.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
            boolean martian = top.is(CosmosContent.MARTIAN_SAND.get()) || top.is(CosmosContent.MARTIAN_STONE.get());
            boolean icy = top.is(Blocks.SNOW_BLOCK) || top.is(Blocks.PACKED_ICE);
            helper.assertTrue(column.region() == MarsGeography.Region.POLAR ? icy : martian, "Wrong Mars surface at " + site[0] + "," + site[1] + ": " + top);
            helper.assertTrue(mars.getBlockState(new BlockPos(pos.getX(), -64, pos.getZ())).is(Blocks.BEDROCK), "Mars's floor must be bedrock");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void mars_round_trip_keeps_place_motion_and_gravity(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerLevel mars = server.getLevel(CelestialBodies.MARS_DIMENSION);
        var body = CelestialBodies.MARS;
        var entity = EntityType.ARMOR_STAND.create(mars);
        Vec3 site = surfaceAt(42, 118);
        entity.moveTo(site.x, body.exitAltitude(), site.z, 35, -20);
        entity.setNoGravity(true);
        mars.addFreshEntity(entity);
        Entity current = entity;
        try {
            double base = entity.getAttributeBaseValue(Attributes.GRAVITY);
            SpaceEnvironment.update(entity);
            helper.assertTrue(Math.abs(entity.getAttributeValue(Attributes.GRAVITY) - base * CelestialBodies.MARS_GRAVITY) < 1.0E-8,
                    "Mars gravity must be 0.38 g");
            Vec3 motion = new Vec3(0.25, 0.5, -0.125);
            entity.setDeltaMovement(motion);
            current = SpaceTravel.launch(entity, body);
            helper.assertTrue(current != null && current.level().dimension().equals(CelestialBodies.SPACE), "Mars launch failed");
            long arrived = current.level().getGameTime();
            helper.assertTrue(SpaceFrame.at(current.position()).equals(SpaceFrame.MARS),
                    "Leaving Mars must come out in Mars's slot of space");
            helper.assertTrue(Math.abs(body.distanceToSurface(SpaceFrame.toTrue(current.position(), arrived), arrived) - body.launchClearance()) < 0.01,
                    "Leaving Mars must arrive just above it in space");
            current = SpaceTravel.land(current, body);
            helper.assertTrue(current != null && current.level().dimension().equals(CelestialBodies.MARS_DIMENSION), "Mars landing failed");
            helper.assertTrue(Math.abs(current.getX() - site.x) < 1.0E-6 && Math.abs(current.getZ() - site.z) < 1.0E-6, "A Mars round trip changed place");
            helper.assertTrue(current.getDeltaMovement().distanceTo(motion) < 1.0E-6, "Landing must restore motion relative to Mars");
            var space = server.getLevel(CelestialBodies.SPACE);
            var deep = EntityType.ARMOR_STAND.create(space);
            deep.moveTo(body.center(space.getGameTime())); space.addFreshEntity(deep);
            var landed = SpaceTravel.land(deep, body);
            helper.assertTrue(landed != null && landed.getY() >= body.exitAltitude() - 64, "A deep Mars entry must land above the terrain");
            if (landed != null) landed.discard();
            helper.succeed();
        } finally { if (current != null) current.discard(); }
    }

    private MarsGameTests() {}
}
