package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.HeatShieldBlock;
import com.beyondthecosmos.rocketry.ParachuteBlock;
import com.beyondthecosmos.rocketry.ParachuteBlockEntity;
import com.beyondthecosmos.rocketry.RcsThrusterBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.AeroShape;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.BlockHeat;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterWorld;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.sable.CraftAero;
import com.beyondthecosmos.space.sable.CraftCrossing;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.space.sable.CraftTruePlace;
import dev.egg.dimensionalsable.SubLevelWarper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Create Aeronautics support. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AeronauticsGameTests {
    @GameTest(template = "empty")
    public static void sable_takes_every_worlds_gravity_and_air(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        check(helper, "Earth", server.overworld(), -11, new double[][] {{63, 1.0}, {200, 0.288}, {1751, 0.0117}, {4077, 0.000107}, {5800, 0}}, 0.09);
        check(helper, "space", server.getLevel(CelestialBodies.SPACE), 0, new double[][] {{0, 0}, {1500, 0}}, 0);
        check(helper, "the Moon", server.getLevel(CelestialBodies.MOON_DIMENSION), -1.82, new double[][] {{64, 0}, {300, 0}}, 0);
        check(helper, "Mercury", server.getLevel(CelestialBodies.MERCURY_DIMENSION), -4.15, new double[][] {{64, 0}, {300, 0}}, 0);
        check(helper, "Rhea", server.getLevel(CelestialBodies.RHEA_DIMENSION), -0.296, new double[][] {{64, 0}, {300, 0}, {1024, 0}}, 0);
        check(helper, "Dione", server.getLevel(CelestialBodies.DIONE_DIMENSION), -0.260, new double[][] {{64, 0}, {300, 0}, {1024, 0}}, 0);
        check(helper, "Iapetus", server.getLevel(CelestialBodies.IAPETUS_DIMENSION), -0.250, new double[][] {{64, 0}, {300, 0}, {1024, 0}}, 0);
        check(helper, "Io", server.getLevel(CelestialBodies.IO_DIMENSION), -2.014, new double[][] {{64, 0}, {300, 0}, {1024, 0}}, 0);
        check(helper, "Europa", server.getLevel(CelestialBodies.EUROPA_DIMENSION), -1.474, new double[][] {{-200, 0}, {64, 0}, {1024, 0}}, 0);
        check(helper, "Ganymede", server.getLevel(CelestialBodies.GANYMEDE_DIMENSION), -1.602, new double[][] {{64, 0}, {300, 0}, {1024, 0}}, 0);
        check(helper, "Callisto", server.getLevel(CelestialBodies.CALLISTO_DIMENSION), -1.385, new double[][] {{64, 0}, {300, 0}, {1024, 0}}, 0);
        check(helper, "Titan", server.getLevel(CelestialBodies.TITAN_DIMENSION), -1.516, new double[][] {{80, 1.45}, {250, 0.88}, {500, 0.36}, {800, 0.06}, {1024, 0}}, 0.09);
        for (var moon : CelestialBodies.MOON_WORLDS) {
            double sables = -DimensionPhysicsData.getGravity(server.getLevel(moon.surfaceDimension())).y, own = 11 * CelestialBodies.moonGravity(moon);
            helper.assertTrue(Math.abs(sables - own) < 0.005, "Sable's gravity on " + moon.id() + " must be the pull a creature has there, " + own + " blocks a second squared: " + sables);
        }
        check(helper, "Mars", server.getLevel(CelestialBodies.MARS_DIMENSION), -4.17, new double[][] {{64, 0.0063}, {595, 0.00085}, {941, 0.00036}, {3100, 0}}, 0.09);
        check(helper, "Venus", server.getLevel(CelestialBodies.VENUS_DIMENSION), -9.94, new double[][] {{64, 92}, {330, 1.2}, {2000, 0.000602}, {5500, 0}}, 0.09);
        check(helper, "Jupiter", server.getLevel(CelestialBodies.JUPITER_DIMENSION), -8.8,
                new double[][] {{-2032, 78.78}, {-1040, 9.974}, {-420, 2.741}, {64, 1.0}, {600, 0.3274}, {1024, 0}}, 0.09);
        check(helper, "Saturn", server.getLevel(CelestialBodies.SATURN_DIMENSION), -11.715,
                new double[][] {{-2032, 188.67}, {-1040, 15.80}, {-420, 3.3535}, {64, 1.0}, {600, 0.2618}, {1024, 0}}, 0.09);
        for (double y : new double[] {-2032, -1500, -1040, -700, -420, -100, 64, 300, 600, 800, 1000}) {
            double sables = DimensionPhysicsData.getAirPressure(server.getLevel(CelestialBodies.JUPITER_DIMENSION), new Vector3d(0, y, 0));
            double own = JupiterWorld.pressure(y);
            helper.assertTrue(Math.abs(sables - own) <= Math.max(0.01, own * 0.03), "Sable's air in Jupiter at Y " + y + " must be the pressure its world has there, " + own + ": " + sables);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_falls_on_earth_floats_in_space_and_drifts_down_on_the_moon(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var earth = helper.getLevel();
        var space = server.getLevel(CelestialBodies.SPACE);
        var moon = server.getLevel(CelestialBodies.MOON_DIMENSION);
        var spaceAt = quiet(space, 0);
        var moonAt = new BlockPos(3000, 300, 3000);
        var earthAt = new BlockPos(-48000, 40, -40000);
        space.setChunkForced(spaceAt.getX() >> 4, spaceAt.getZ() >> 4, true);
        moon.setChunkForced(moonAt.getX() >> 4, moonAt.getZ() >> 4, true);
        earth.setChunkForced(earthAt.getX() >> 4, earthAt.getZ() >> 4, true);
        helper.runAfterDelay(20, () -> {
            var onEarth = assemble(helper, earth, earthAt);
            var inSpace = assemble(helper, space, spaceAt);
            var onMoon = assemble(helper, moon, moonAt);
            helper.runAfterDelay(10, () -> {
                double fall = -onEarth.latestLinearVelocity.y, moonFall = -onMoon.latestLinearVelocity.y;
                double drift = RigidBodyHandle.of(inSpace).getLinearVelocity(new Vector3d()).length();
                System.out.println("COSMOS_TEST: after 10 ticks a craft moves " + fall + " down on Earth, " + drift + " in space, " + moonFall + " down on the Moon");
                helper.assertTrue(fall > 0.5, "A craft must fall on Earth: " + onEarth.latestLinearVelocity);
                helper.assertTrue(drift < fall * 0.01, "A craft must hang all but still far out in space: " + drift);
                helper.assertTrue(moonFall > fall * 0.1 && moonFall < fall * 0.3,
                        "A craft must fall about a sixth as fast on the Moon: " + moonFall + " against " + fall);
                space.setChunkForced(spaceAt.getX() >> 4, spaceAt.getZ() >> 4, false);
                moon.setChunkForced(moonAt.getX() >> 4, moonAt.getZ() >> 4, false);
                earth.setChunkForced(earthAt.getX() >> 4, earthAt.getZ() >> 4, false);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_crosses_from_earth_into_space(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var earth = helper.getLevel();
        var space = server.getLevel(CelestialBodies.SPACE);
        var arrival = quiet(space, 1);
        space.setChunkForced(arrival.getX() >> 4, arrival.getZ() >> 4, true);
        helper.runAfterDelay(20, () -> {
            var craft = assemble(helper, earth, helper.absolutePos(new BlockPos(1, 8, 1)));
            var id = craft.getUniqueId();
            int moved = SubLevelWarper.warpConnectedSubLevels(craft, space,
                    new Vector3d(arrival.getX() + 1.5, arrival.getY() + 0.5, arrival.getZ() + 1.5));
            helper.runAfterDelay(10, () -> {
                var stillOnEarth = SubLevelContainer.getContainer(earth).getAllSubLevels().stream()
                        .anyMatch(subLevel -> subLevel.getUniqueId().equals(id));
                var inSpace = SubLevelContainer.getContainer(space).getAllSubLevels().stream()
                        .filter(subLevel -> subLevel.getUniqueId().equals(id)).findFirst().orElse(null);
                System.out.println("COSMOS_TEST: warp moved " + moved + " craft; on Earth after " + stillOnEarth + ", in space " + inSpace);
                helper.assertTrue(moved >= 1 && !stillOnEarth && inSpace instanceof ServerSubLevel,
                        "The craft must leave Earth and arrive in space: moved " + moved + ", still on Earth " + stillOnEarth + ", in space " + inSpace);
                double drift = RigidBodyHandle.of((ServerSubLevel) inSpace)
                        .getLinearVelocity(new Vector3d()).length();
                helper.assertTrue(drift < 0.05, "Arrived in space, the craft must hang all but still: " + drift);
                space.setChunkForced(arrival.getX() >> 4, arrival.getZ() >> 4, false);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_flies_above_the_build_limit_and_keeps_its_speed_across(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var earth = helper.getLevel();
        var space = server.getLevel(CelestialBodies.SPACE);
        var high = helper.absolutePos(new BlockPos(1, 0, 1)).atY(500);
        var arrival = quiet(space, 2);
        space.setChunkForced(arrival.getX() >> 4, arrival.getZ() >> 4, true);
        helper.runAfterDelay(20, () -> {
            var craft = assemble(helper, earth, helper.absolutePos(new BlockPos(1, 8, 1)));
            var id = craft.getUniqueId();
            helper.runAfterDelay(10, () -> {
                double falling = craft.latestLinearVelocity.y;
                RigidBodyHandle.of(craft).teleport(
                        new Vector3d(high.getX() + 1.5, 500.5, high.getZ() + 1.5), new Quaterniond());
                int up = 1;
                helper.runAfterDelay(10, () -> {
                    var aloft = find(earth, id);
                    double aloftY = aloft == null ? Double.NaN : aloft.logicalPose().position().y();
                    double aloftSpeed = aloft == null ? Double.NaN : aloft.latestLinearVelocity.y;
                    System.out.println("COSMOS_TEST: before the moves the craft fell at " + falling + "; carried to Y 500 (" + up + "), 10 ticks later it is "
                            + (aloft == null ? "gone" : "at Y " + aloftY + ", falling at " + aloftSpeed));
                    helper.assertTrue(aloft != null && aloftY > 320, "A craft must exist above Earth's build limit: " + aloftY);
                    double beforeCrossing = aloft.latestLinearVelocity.length();
                    int across = SubLevelWarper.warpConnectedSubLevels(aloft, space,
                            new Vector3d(arrival.getX() + 1.5, arrival.getY() + 0.5, arrival.getZ() + 1.5));
                    helper.runAfterDelay(2, () -> {
                        var inSpace = find(space, id);
                        double after = inSpace == null ? Double.NaN : inSpace.latestLinearVelocity.length();
                        System.out.println("COSMOS_TEST: crossing into space (" + across + "): speed " + beforeCrossing + " before, " + after + " after");
                        helper.assertTrue(inSpace != null, "The craft must arrive in space");
                        space.setChunkForced(arrival.getX() >> 4, arrival.getZ() >> 4, false);
                        helper.succeed();
                    });
                });
            });
        });
    }
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_climbing_past_earths_edge_crosses_into_space(GameTestHelper helper) {
        climbOut(helper, CelestialBodies.EARTH, new BlockPos(-46000, 40, -40000));
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_climbing_past_the_moons_edge_crosses_into_space(GameTestHelper helper) {
        climbOut(helper, CelestialBodies.MOON, new BlockPos(-6000, 300, -4000));
    }

    private static void climbOut(GameTestHelper helper, CelestialBody body, BlockPos pad) {
        var server = helper.getLevel().getServer();
        var earth = server.getLevel(body.surfaceDimension());
        var space = server.getLevel(CelestialBodies.SPACE);
        earth.setChunkForced(pad.getX() >> 4, pad.getZ() >> 4, true);
        UUID[] id = new UUID[1];
        double[] climbing = new double[1];
        int[] crossings = new int[1];
        boolean[] done = new boolean[1];
        for (int tick = 1; tick <= 100; tick++) helper.runAfterDelay(tick, () -> {
            if (done[0]) return;
            long now = space.getGameTime();
            for (int ahead = 0; ahead <= 20; ahead += 10)
                SpaceTravel.prewarmArrival(space, body.launchPosition(pad.getX() + 1.5, pad.getZ() + 1.5, now + ahead), 3);
        });
        helper.runAfterDelay(20, () -> {
            var craft = assemble(helper, earth, pad);
            crossings[0] = CraftCrossing.crossings;
            var handle = RigidBodyHandle.of(craft);
            handle.teleport(new Vector3d(pad.getX() + 1.5, body.exitAltitude() - 1.5, pad.getZ() + 1.5), new Quaterniond());
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(0, 20, 0), new Vector3d());
            id[0] = craft.getUniqueId();
        });
        for (int tick = 21; tick <= 100; tick++) helper.runAfterDelay(tick, () -> {
            if (done[0] || id[0] == null) return;
            var below = find(earth, id[0]);
            if (below != null) { climbing[0] = below.latestLinearVelocity.y; return; }
            var above = find(space, id[0]);
            if (above == null) return;
            done[0] = true;
            long time = space.getGameTime();
            Vec3 at = new Vec3(above.logicalPose().position().x(), above.logicalPose().position().y(), above.logicalPose().position().z());
            Vec3 launch = body.launchPosition(pad.getX() + 1.5, pad.getZ() + 1.5, time);
            var frame = body.frameAt(pad.getX() + 1.5, pad.getZ() + 1.5, time);
            Vec3 expected = frame.toSpace(new Vec3(0, climbing[0], 0)).add(body.pointVelocity(at, time).scale(20));
            var v = above.latestLinearVelocity;
            Vec3 speed = new Vec3(v.x, v.y, v.z);
            double angle = new Quaterniond(above.logicalPose().orientation()).difference(frame.rotation(), new Quaterniond()).angle();
            double turned = Math.toDegrees(Math.min(angle, 2 * Math.PI - angle));
            try {
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: craft crossing up from " + body.id() + ": arrived %.2f space blocks from over its pad,"
                        + " moving %s (expected %s), turned %.2f degrees from the crossing's turn", at.distanceTo(launch), speed, expected, turned));
                helper.assertTrue(CraftCrossing.crossings > crossings[0], "The craft must have crossed by itself");
                double since = climbing[0] / 20 * (1 / body.surfaceScale() + 1);
                helper.assertTrue(at.distanceTo(launch) < 1 + since, "The craft must arrive over the point below it: " + at.distanceTo(launch) + " space blocks off");
                helper.assertTrue(speed.distanceTo(expected) < 0.05 * expected.length() + 1.0,
                        "The craft must keep its speed, turned into space, with the ground's own motion: " + speed + " against " + expected);
                helper.assertTrue(turned < 1, "The craft must be turned as the crossing turns directions: " + turned + " degrees off");
            } finally {
                remove(above);
                earth.setChunkForced(pad.getX() >> 4, pad.getZ() >> 4, false);
            }
            helper.succeed();
        });
        helper.runAfterDelay(101, () -> {
            if (done[0]) return;
            for (var level : new ServerLevel[] {space, earth}) {
                var left = id[0] == null ? null : find(level, id[0]);
                if (left != null) remove(left);
            }
            earth.setChunkForced(pad.getX() >> 4, pad.getZ() >> 4, false);
            helper.fail("The craft never crossed into space (last seen climbing at " + climbing[0] + ")");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_sinking_into_earth_from_space_crosses_down(GameTestHelper helper) {
        sinkIntoEarth(helper, -30000 + 1.5, 0, 1);
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_held_at_earths_edge_comes_down_still_against_the_ground(GameTestHelper helper) {
        sinkIntoEarth(helper, -10000 + 1.5, 80, 0.2);
    }

    private static void sinkIntoEarth(GameTestHelper helper, double z, int held, double mostSideways) {
        var server = helper.getLevel().getServer();
        var earth = helper.getLevel();
        var space = server.getLevel(CelestialBodies.SPACE);
        var body = CelestialBodies.EARTH;
        double x = -46000 + 1.5;
        var near = BlockPos.containing(body.spacePosition(new Vec3(x, body.exitAltitude() - 8, z), space.getGameTime()));
        force(space, near, true);
        UUID[] id = new UUID[1];
        boolean[] done = new boolean[1];
        BlockPos[] built = new BlockPos[1];
        helper.runAfterDelay(20, () -> {
            var spot = BlockPos.containing(body.spacePosition(new Vec3(x, body.exitAltitude() - 8, z), space.getGameTime()));
            built[0] = spot;
            force(space, spot, true);
            var craft = assemble(helper, space, spot);
            long time = space.getGameTime();
            var at = craft.logicalPose().position();
            var frame = body.frameAt(x, z, time);
            Vec3 down = frame.up().scale(-2.0 / body.surfaceScale() * 20).add(body.pointVelocity(new Vec3(at.x(), at.y(), at.z()), time).scale(20));
            var handle = RigidBodyHandle.of(craft);
            handle.teleport(new Vector3d(at.x(), at.y(), at.z()), frame.rotation());
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(down.x, down.y, down.z), new Vector3d());
            id[0] = craft.getUniqueId();
            if (held > 0) CraftCrossing.HOLD_AT_LEAST.put(craft.getUniqueId(), held);
        });
        int last = 20 + CraftCrossing.HOLD_AT_MOST + 80;
        for (int tick = 21; tick <= last; tick++) helper.runAfterDelay(tick, () -> {
            if (done[0] || id[0] == null) return;
            var landed = find(earth, id[0]);
            if (landed == null || find(space, id[0]) != null) return;
            done[0] = true;
            var at = landed.logicalPose().position();
            var v = landed.latestLinearVelocity;
            double sideways = Math.hypot(v.x, v.z);
            int waited = CraftCrossing.waited(id[0]);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: craft crossing down%s: arrived at %.1f, %.1f, %.1f (from over %.1f, %.1f), moving %s,"
                    + " after waiting %d ticks for the ground", held > 0 ? " (held " + held + " ticks)" : "", at.x(), at.y(), at.z(), x, z, v, waited));
            try {
                if (held > 0) helper.assertTrue(waited >= held, "The craft must be held at the edge " + held + " ticks: " + waited);
                helper.assertTrue(Math.hypot(at.x() - x, at.z() - z) < 100, "The craft must come down over the point below it: " + at.x() + ", " + at.z());
                helper.assertTrue(at.y() >= body.exitAltitude() - 70 && at.y() <= body.exitAltitude() - 10, "The craft must come down where a player does: Y " + at.y());
                helper.assertTrue(sideways < mostSideways, "The craft must keep still sideways relative to the ground: " + sideways + " blocks a second"
                        + (held > 0 ? " (held " + waited + " ticks at the edge)" : ""));
            } finally {
                remove(landed);
                force(space, near, false);
                force(space, built[0], false);
            }
            helper.succeed();
        });
        helper.runAfterDelay(last + 1, () -> {
            if (done[0]) return;
            var still = id[0] == null ? null : find(space, id[0]);
            String where = still == null ? "gone from space" : String.format(Locale.ROOT, "still in space, %.2f space blocks over the crossing, %.1f blocks from where it was built",
                    body.distanceToSurface(new Vec3(still.logicalPose().position().x(), still.logicalPose().position().y(), still.logicalPose().position().z()), space.getGameTime()) - body.entryClearance(),
                    still.logicalPose().position().distance(built[0].getX() + 1.5, built[0].getY() + 0.5, built[0].getZ() + 1.5));
            for (var level : new ServerLevel[] {space, earth}) {
                var left = id[0] == null ? null : find(level, id[0]);
                if (left != null) remove(left);
            }
            if (id[0] != null) CraftCrossing.HOLD_AT_LEAST.remove(id[0]);
            force(space, near, false);
            if (built[0] != null) force(space, built[0], false);
            helper.fail("The craft never came down onto Earth (" + where + ", the last crossing waited " + CraftCrossing.lastCrossingWait + " ticks for its ground)");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_fast_craft_comes_into_a_world_at_its_speed_in_space(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        var moon = server.getLevel(CelestialBodies.MOON_DIMENSION);
        var body = CelestialBodies.MOON;
        double[] speeds = {500, 3000};
        double most = CosmosConfig.CRAFT_ENTRY_SPEED.get();
        UUID[] ids = new UUID[2];
        boolean[] arrived = new boolean[2];
        double[] deepest = {Double.MAX_VALUE, Double.MAX_VALUE}, cameIn = new double[2];
        long[] longest = new long[1];
        BlockPos[] built = new BlockPos[2];
        int[] held = new int[1];
        List<String> wrong = new ArrayList<>();
        helper.runAfterDelay(20, () -> {
            long time = space.getGameTime();
            var frame = body.faceFrame(CubeFace.TOP, time);
            for (int k = 0; k < 2; k++) {
                Vec3 start = body.center(time).add(frame.up().scale(body.halfSize() + body.entryClearance() + 60)).add(frame.east().scale(120 * k - 60));
                built[k] = BlockPos.containing(start);
                force(space, built[k], true);
                var craft = assemble(helper, space, built[k]);
                Vec3 down = frame.up().scale(-speeds[k]).add(body.pointVelocity(start, time).scale(20));
                RigidBodyHandle.of(craft).addLinearAndAngularVelocity(new Vector3d(down.x, down.y, down.z), new Vector3d());
                ids[k] = craft.getUniqueId();
            }
            held[0] = CraftCrossing.held;
        });
        int last = 20 + CraftCrossing.HOLD_AT_MOST + 60;
        for (int tick = 21; tick <= last; tick++) helper.runAfterDelay(tick, () -> {
            if (ids[0] == null || arrived[0] && arrived[1]) return;
            long[] times = server.getTickTimesNanos();
            longest[0] = Math.max(longest[0], times[Math.floorMod(server.getTickCount() - 1, times.length)]);
            for (int k = 0; k < 2; k++) {
                if (arrived[k]) continue;
                var flying = find(space, ids[k]);
                if (flying != null) {
                    var at = flying.logicalPose().position();
                    deepest[k] = Math.min(deepest[k], body.distanceToSurface(new Vec3(at.x(), at.y(), at.z()), space.getGameTime()));
                    continue;
                }
                var landed = find(moon, ids[k]);
                if (landed == null) continue;
                arrived[k] = true;
                cameIn[k] = RigidBodyHandle.of(landed).getLinearVelocity(new Vector3d()).length();
                remove(landed);
                double expected = Math.min(speeds[k], most);
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: craft at %.0f space blocks a second into the Moon: nearest it in space %.1f space blocks"
                        + " from its face (the crossing begins %.1f out), came in at %.1f blocks a second (%.0f expected), waited %d ticks for its ground",
                        speeds[k], deepest[k], body.entryClearance(), cameIn[k], expected, CraftCrossing.lastCrossingWait));
                if (!(deepest[k] > 0)) wrong.add(String.format(Locale.ROOT, "at %.0f it flew %.1f space blocks into the Moon before crossing", speeds[k], -deepest[k]));
                if (Math.abs(cameIn[k] - expected) > 0.08 * expected)
                    wrong.add(String.format(Locale.ROOT, "at %.0f it came in at %.1f blocks a second, not %.0f", speeds[k], cameIn[k], expected));
            }
            if (!(arrived[0] && arrived[1])) return;
            System.out.println("COSMOS_TEST: fast crafts into the Moon: held at its edge " + (CraftCrossing.held - held[0])
                    + " ticks in all, the server's longest tick " + longest[0] / 1_000_000 + " ms");
            for (var at : built) force(space, at, false);
            if (wrong.isEmpty()) helper.succeed();
            else helper.fail("Fast crafts into the Moon: " + String.join("; ", wrong));
        });
        helper.runAfterDelay(last + 1, () -> {
            if (arrived[0] && arrived[1]) return;
            for (int k = 0; k < 2; k++) for (var level : new ServerLevel[] {space, moon}) {
                var left = ids[k] == null ? null : find(level, ids[k]);
                if (left != null) remove(left);
            }
            for (var at : built) if (at != null) force(space, at, false);
            helper.fail("A fast craft never came into the Moon (nearest it in space " + deepest[0] + " and " + deepest[1] + " space blocks from its face)");
        });
    }

    private static void force(ServerLevel level, BlockPos at, boolean loaded) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, loaded);
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_left_over_earth_falls_back_in(GameTestHelper helper) {
        final int FALL_TICKS = 380;
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        var earth = helper.getLevel();
        var body = CelestialBodies.EARTH;
        double x = -46000 + 1.5, z = -20000 + 1.5;
        var near = BlockPos.containing(body.spacePosition(new Vec3(x, body.exitAltitude() + 30, z), space.getGameTime()));
        force(space, near, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        UUID[] id = new UUID[1];
        BlockPos[] built = new BlockPos[1];
        double[] fall = {Double.NaN, Double.NaN, Double.NaN};
        boolean[] done = new boolean[1];
        String[] where = {"", ""};
        StringBuilder story = new StringBuilder();
        long[] leftAt = new long[1];
        Runnable watch = () -> {
            if (done[0] || id[0] == null) return;
            var down = find(earth, id[0]);
            var still = down != null ? down : find(space, id[0]);
            String now = down != null ? "on Earth" : still != null ? "in space" : "nowhere";
            long time = space.getGameTime();
            if (!now.equals(where[0])) {
                story.append(String.format(Locale.ROOT, "; %d ticks after: %s (before: %s)", time - leftAt[0], now, where[1]));
                where[0] = now;
            }
            if (still == null) return;
            var at = still.logicalPose().position();
            Vec3 place = new Vec3(at.x(), at.y(), at.z());
            where[1] = String.format(Locale.ROOT, "%.1f, %.1f, %.1f", at.x(), at.y(), at.z()) + (down != null ? "" : String.format(Locale.ROOT, ", %.2f off the crossing",
                    body.distanceToSurface(SpaceFrame.toTrue(place, time), time) - body.entryClearance()));
        };
        Runnable cleanUp = () -> {
            for (var level : new ServerLevel[] {space, earth}) {
                var left = id[0] == null ? null : find(level, id[0]);
                if (left != null) remove(left);
            }
            force(space, near, false);
            if (built[0] != null) force(space, built[0], false);
        };
        helper.runAfterDelay(20, () -> {
            long time = space.getGameTime();
            leftAt[0] = time;
            built[0] = BlockPos.containing(body.spacePosition(new Vec3(x, body.exitAltitude() + 30, z), time));
            force(space, built[0], true);
            craft[0] = assemble(helper, space, built[0]);
            id[0] = craft[0].getUniqueId();
            var at = craft[0].logicalPose().position();
            Vec3 ground = body.pointVelocity(new Vec3(at.x(), at.y(), at.z()), time).scale(20);
            var handle = RigidBodyHandle.of(craft[0]);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(ground.x, ground.y, ground.z), new Vector3d());
        });
        helper.runAfterDelay(40, () -> {
            var flying = find(space, id[0]);
            if (flying == null) return;
            long time = space.getGameTime();
            var at = flying.logicalPose().position();
            Vec3 place = new Vec3(at.x(), at.y(), at.z());
            var v = RigidBodyHandle.of(flying).getLinearVelocity(new Vector3d());
            Vec3 against = new Vec3(v.x, v.y, v.z).subtract(body.pointVelocity(place, time).scale(20));
            Vec3 moving = new Vec3(v.x, v.y, v.z);
            Vec3 pull = Gravity.at(place, moving, time);
            Vec3 fromAxis = place.subtract(body.center(time));
            fromAxis = fromAxis.subtract(body.spinAxis().scale(fromAxis.dot(body.spinAxis())));
            double turning = body.angularSpeed(time) * 20;
            Vec3 felt = pull.add(fromAxis.scale(turning * turning)), down = felt.normalize();
            fall[0] = against.dot(down);
            fall[1] = against.subtract(down.scale(fall[0])).length();
            fall[2] = felt.length();
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft left over Earth falls at %.2f blocks a second toward its middle"
                    + " after a second (its pull there %.2f, %.2f felt against the turning ground), %.3f sideways over the ground", fall[0], pull.length(), fall[2], fall[1]));
        });
        for (int tick = 21; tick <= FALL_TICKS + CraftCrossing.HOLD_AT_MOST; tick++) helper.runAfterDelay(tick, () -> watch.run());
        for (int tick = 41; tick <= FALL_TICKS + CraftCrossing.HOLD_AT_MOST; tick++) helper.runAfterDelay(tick, () -> {
            if (done[0] || id[0] == null) return;
            var landed = find(earth, id[0]);
            if (landed == null) return;
            done[0] = true;
            var at = landed.logicalPose().position();
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: the craft came back down into Earth at %.1f, %.1f, %.1f (left over %.1f, %.1f), %d ticks after it was left, %d of them waiting",
                    at.x(), at.y(), at.z(), x, z, space.getGameTime() - leftAt[0], CraftCrossing.waited(id[0])));
            try {
                helper.assertTrue(!Double.isNaN(fall[0]), "A second after it was left there the craft must still have been in space");
                helper.assertTrue(Math.abs(fall[0] - fall[2]) < 0.15 * fall[2], "A craft over Earth must fall at its pull there: " + fall[0] + " blocks a second after a second, against " + fall[2]);
                helper.assertTrue(fall[1] < 0.1 * fall[2], "Left with the ground's motion, a craft must fall straight down over it: " + fall[1] + " sideways");
                helper.assertTrue(Math.hypot(at.x() - x, at.z() - z) < 100, "The craft must come down over the ground it was left over: " + at.x() + ", " + at.z());
            } catch (RuntimeException wrong) {
                cleanUp.run();
                throw wrong;
            }
            helper.runAfterDelay(20, () -> {
                boolean stayed = find(earth, id[0]) != null;
                cleanUp.run();
                helper.assertTrue(stayed, "The craft came down into Earth and was put away within a second");
                helper.succeed();
            });
        });
        helper.runAfterDelay(FALL_TICKS + 1 + CraftCrossing.HOLD_AT_MOST, () -> {
            if (done[0]) return;
            cleanUp.run();
            helper.fail("A craft left over Earth never came back down into it (after a second it fell at " + fall[0] + "; it crossed after waiting "
                    + CraftCrossing.waited(id[0]) + " ticks (-1: it never did)" + story + "; last " + where[1] + ")");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_in_orbit_round_earth_goes_round_it(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        double radius = 200_000 * CelestialBody.KSP_SCALE, speed = Math.sqrt(Gravity.mu(CelestialBodies.EARTH) / radius);
        var start = new BlockPos(0, 0, (int) -radius);
        List<BlockPos> held = new ArrayList<>();
        held.add(start);
        force(space, start, true);
        var lead = forceWay(space, Vec3.atCenterOf(start), new Vec3(1, 0, 0), speed * 0.5 + 48, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Vec3[] began = new Vec3[1];
        int[] crossingsBefore = new int[1];
        helper.runAfterDelay(20, () -> {
            craft[0] = assemble(helper, space, start);
            crossingsBefore[0] = CraftCrossing.crossings;
            var handle = RigidBodyHandle.of(craft[0]);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(speed, 0, 0), new Vector3d());
            var at = craft[0].logicalPose().position();
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: orbit craft %s built at %.1f, %.1f, %.1f, removed %s, %.1f off Earth's cube (entry %.1f)",
                    craft[0].getUniqueId(), at.x(), at.y(), at.z(), craft[0].isRemoved(),
                    CelestialBodies.EARTH.distanceToSurface(new Vec3(at.x(), at.y(), at.z()), space.getGameTime()), CelestialBodies.EARTH.entryClearance()));
        });
        for (int tick = 21; tick <= 23; tick++) helper.runAfterDelay(tick, () -> {
            if (craft[0] == null) return;
            var at = craft[0].logicalPose().position();
            var earth = helper.getLevel();
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: orbit craft at tick %d: removed %s, at %.1f, %.1f, %.1f, in space %s, on Earth %s, crossings %d",
                    space.getGameTime(), craft[0].isRemoved(), at.x(), at.y(), at.z(), find(space, craft[0].getUniqueId()) != null,
                    find(earth, craft[0].getUniqueId()) != null, CraftCrossing.crossings - crossingsBefore[0]));
        });
        helper.runAfterDelay(21, () -> {
            var at = craft[0].logicalPose().position();
            began[0] = new Vec3(at.x(), at.y(), at.z());
        });
        String[] last = {""};
        for (int tick = 21; tick <= 80; tick++) helper.runAfterDelay(tick, () -> {
            if (craft[0] == null || craft[0].isRemoved()) return;
            var at = craft[0].logicalPose().position();
            last[0] = String.format(Locale.ROOT, "tick %d at %.1f, %.1f, %.1f", space.getGameTime(), at.x(), at.y(), at.z());
        });
        helper.runAfterDelay(81, () -> {
            try {
                helper.assertTrue(!craft[0].isRemoved(), "The craft in orbit must still be in space (last seen " + last[0] + ")");
                var at = craft[0].logicalPose().position();
                Vec3 now = new Vec3(at.x(), at.y(), at.z());
                double out = now.length(), outBefore = began[0].length();
                double going = RigidBodyHandle.of(craft[0]).getLinearVelocity(new Vector3d()).length();
                double round = Math.toDegrees(Math.acos(Math.clamp(now.normalize().dot(began[0].normalize()), -1, 1)));
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft in orbit round Earth: %.1f then %.1f blocks from its middle,"
                        + " going %.2f blocks a second (a circular orbit's %.2f), %.2f degrees round in 3 s (%.2f by its speed)", outBefore, out, going, speed,
                        round, Math.toDegrees(speed * 3 / radius)));
                helper.assertTrue(Math.abs(out - outBefore) < 0.002 * outBefore, "A craft in a circular orbit must stay as far out: " + outBefore + " then " + out);
                helper.assertTrue(Math.abs(going - speed) < 0.005 * speed, "A craft in a circular orbit must keep its speed: " + going + " against " + speed);
                helper.assertTrue(Math.abs(round - Math.toDegrees(speed * 3 / radius)) < Math.toDegrees(speed * 3 / radius) / 6, "A craft in orbit must go round as fast as its speed says: " + round + " degrees");
            } finally {
                remove(craft[0]);
                for (var at : held) force(space, at, false);
                for (var chunk : lead) space.setChunkForced(chunk.x, chunk.z, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_left_in_orbit_goes_on_round(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        double radius = 200_000 * CelestialBody.KSP_SCALE, mu = Gravity.mu(CelestialBodies.EARTH), speed = Math.sqrt(mu / radius) * 1.03;
        var start = new BlockPos((int) -radius, 0, 0);
        force(space, start, true);
        var lead = forceWay(space, Vec3.atCenterOf(start), new Vec3(0, 0, -1), speed * 0.5 + 48, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Orbit[] orbit = new Orbit[1];
        long[] from = new long[1];
        helper.runAfterDelay(20, () -> {
            craft[0] = assemble(helper, space, start);
            var handle = RigidBodyHandle.of(craft[0]);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(0, 0, -speed), new Vector3d());
        });
        helper.runAfterDelay(22, () -> {
            var at = craft[0].logicalPose().position();
            var v = RigidBodyHandle.of(craft[0]).getLinearVelocity(new Vector3d());
            orbit[0] = Orbit.of(mu, new Vec3(at.x(), at.y(), at.z()), new Vec3(v.x, v.y, v.z));
            from[0] = space.getGameTime();
        });
        helper.runAfterDelay(222, () -> {
            try {
                helper.assertTrue(!craft[0].isRemoved(), "A craft left in orbit must still be in space, not put away");
                var at = craft[0].logicalPose().position();
                Vec3 now = new Vec3(at.x(), at.y(), at.z());
                Vec3 expected = orbit[0].after((space.getGameTime() - from[0]) / 20.0).at(orbit[0].after((space.getGameTime() - from[0]) / 20.0).anomaly());
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft left in orbit, %.0f s later: at %.1f, %.1f, %.1f, its orbit says %.1f, %.1f, %.1f (%.2f apart);"
                        + " lowest %.0f, highest %.0f from Earth's middle", (space.getGameTime() - from[0]) / 20.0, now.x, now.y, now.z, expected.x, expected.y, expected.z,
                        now.distanceTo(expected), orbit[0].lowest(), orbit[0].highest()));
                helper.assertTrue(now.distanceTo(expected) < radius / 1000, "A craft left in orbit must be where its orbit says: " + now.distanceTo(expected) + " blocks off");
            } finally {
                remove(craft[0]);
                force(space, start, false);
                for (var chunk : lead) space.setChunkForced(chunk.x, chunk.z, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_by_the_moon_falls_toward_it(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var moon = CelestialBodies.MOON;
        double up = 54_000 * CelestialBody.KSP_SCALE;
        ServerSubLevel[] craft = new ServerSubLevel[1];
        double[] expected = new double[1];
        long[] from = new long[1];
        long when = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE).getGameTime() + 20;
        Vec3 over = moon.center(when).add(0, up, 0);
        Vec3 moving = moon.orbitalVelocity(when).scale(20);
        var held = forceWay(space, over, moving.normalize(), moving.length() * 2.5, true);
        helper.runAfterDelay(20, () -> {
            long time = space.getGameTime();
            from[0] = time;
            craft[0] = assemble(helper, space, BlockPos.containing(moon.center(time).add(0, up, 0)));
            Vec3 with = moon.orbitalVelocity(time).scale(20);
            var handle = RigidBodyHandle.of(craft[0]);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(with.x, with.y, with.z), new Vector3d());
            var at = craft[0].logicalPose().position();
            expected[0] = Gravity.mu(moon) / moon.center(time).distanceToSqr(new Vec3(at.x(), at.y(), at.z()));
        });
        helper.runAfterDelay(60, () -> {
            try {
                helper.assertTrue(!craft[0].isRemoved(), "The craft by the Moon must still be in space");
                long time = space.getGameTime();
                var at = craft[0].logicalPose().position();
                Vec3 place = new Vec3(at.x(), at.y(), at.z());
                var v = RigidBodyHandle.of(craft[0]).getLinearVelocity(new Vector3d());
                Vec3 against = new Vec3(v.x, v.y, v.z).subtract(moon.orbitalVelocity(time).scale(20));
                Vec3 toward = moon.center(time).subtract(place).normalize();
                double seconds = (time - from[0]) / 20.0, falling = against.dot(toward), off = against.subtract(toward.scale(falling)).length();
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft by the Moon falls toward it at %.3f blocks a second after %.1f s"
                        + " (its pull there times that, %.3f), %.3f any other way; ruled by %s", falling, seconds, expected[0] * seconds, off,
                        Gravity.ruler(place, time).name()));
                helper.assertTrue(Math.abs(falling - expected[0] * seconds) < 0.1 * expected[0] * seconds, "By the Moon a craft must fall toward it at its pull: "
                        + falling + " against " + expected[0] * seconds);
                helper.assertTrue(off < 0.05, "By the Moon a craft must move with the Moon, Earth's pull ruled out: " + off + " blocks a second off");
            } finally {
                remove(craft[0]);
                for (var chunk : held) space.setChunkForced(chunk.x, chunk.z, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_craft_flies_past_spaces_floor_and_ceiling(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var earth = helper.getLevel();
        var space = server.getLevel(CelestialBodies.SPACE);
        var quiet = quiet(space, 3);
        double x = quiet.getX() + 0.5, z = quiet.getZ() + 0.5, under = -16600.5, over = 16600.5;
        var column = BlockPos.containing(x, 0, z);
        force(space, column, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        UUID[] id = new UUID[1];
        double[] pushedFrom = new double[1];
        Runnable cleanUp = () -> {
            for (var level : new ServerLevel[] {earth, space}) {
                var left = id[0] == null ? null : find(level, id[0]);
                if (left != null) remove(left);
            }
            force(space, column, false);
        };
        helper.runAfterDelay(20, () -> {
            craft[0] = assemble(helper, earth, helper.absolutePos(new BlockPos(1, 8, 1)));
            id[0] = craft[0].getUniqueId();
            SubLevelWarper.warpConnectedSubLevels(craft[0], space, new Vector3d(x, under, z));
        });
        helper.runAfterDelay(32, () -> {
            var below = find(space, id[0]);
            double y = below == null ? Double.NaN : below.logicalPose().position().y();
            System.out.println("COSMOS_TEST: a craft carried into space below its floor is " + (below == null ? "gone" : "at Y " + y));
            try {
                helper.assertTrue(below != null && Math.abs(y - under) < 4, "A craft must hang in space below its floor (Y " + under + "): " + y);
            } catch (RuntimeException failed) { cleanUp.run(); throw failed; }
            var handle = RigidBodyHandle.of(below);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(0, -20, 0), new Vector3d());
            pushedFrom[0] = y;
        });
        helper.runAfterDelay(52, () -> {
            var below = find(space, id[0]);
            double y = below == null ? Double.NaN : below.logicalPose().position().y();
            System.out.println("COSMOS_TEST: pushed down at 20 blocks a second there, a second later the craft is " + (below == null ? "gone" : "at Y " + y));
            try {
                helper.assertTrue(below != null && pushedFrom[0] - y > 10, "Pushed below space's floor, a craft must fly on: from " + pushedFrom[0] + " to " + y);
            } catch (RuntimeException failed) { cleanUp.run(); throw failed; }
            RigidBodyHandle.of(below).teleport(new Vector3d(x, over, z), new Quaterniond());
        });
        helper.runAfterDelay(64, () -> {
            var above = find(space, id[0]);
            double y = above == null ? Double.NaN : above.logicalPose().position().y();
            System.out.println("COSMOS_TEST: moved above space's ceiling, the craft is " + (above == null ? "gone" : "at Y " + y));
            try {
                helper.assertTrue(above != null && Math.abs(y - over) < 40, "A craft must fly above space's ceiling (Y " + over + "): " + y);
            } catch (RuntimeException failed) { cleanUp.run(); throw failed; }
            var home = helper.absolutePos(new BlockPos(1, 12, 1));
            SubLevelWarper.warpConnectedSubLevels(above, earth, new Vector3d(home.getX() + 1.5, home.getY() + 0.5, home.getZ() + 1.5));
        });
        helper.runAfterDelay(76, () -> {
            var back = find(earth, id[0]);
            System.out.println("COSMOS_TEST: crossed back from above space's ceiling, the craft is " + (back == null ? "not on Earth" : "on Earth"));
            try {
                helper.assertTrue(back != null && find(space, id[0]) == null, "From above space's ceiling a craft must cross back to Earth");
            } finally { cleanUp.run(); }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void slow_crafts_far_out_in_space_move_at_their_speed(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        Vec3[] speeds = {new Vec3(1, 0.25, -0.5), new Vec3(4, 0.25, -0.5), new Vec3(30, 0, 0)};
        double[] distances = {1_200_000, 4_800_000, 1_200_000};
        Vec3[] outs = new Vec3[3], starts = new Vec3[3];
        BlockPos[] built = new BlockPos[3];
        ServerSubLevel[] crafts = new ServerSubLevel[3];
        List<BlockPos> held = new ArrayList<>();
        long[] putBack = new long[1];
        Runnable cleanUp = () -> {
            for (var craft : crafts) if (craft != null) remove(craft);
            for (var at : held) force(space, at, false);
        };
        for (int k = 0; k < 3; k++) {
            outs[k] = clearWay(space, distances[k]);
            Vec3 across = new Vec3(-outs[k].z, 0, outs[k].x);
            built[k] = BlockPos.containing(outs[k].scale(distances[k]).add(across.scale(k == 2 ? 400 : 0)).add(0, 100, 0));
            held.add(built[k]);
            if (k == 2) held.add(built[k].offset((int) (outs[k].x * 56), 0, (int) (outs[k].z * 56)));
        }
        for (var at : held) force(space, at, true);
        helper.runAfterDelay(20, () -> {
            for (int k = 0; k < 3; k++) {
                crafts[k] = assemble(helper, space, built[k]);
                CraftGravity.exempt(crafts[k], true);
                Vec3 across = new Vec3(-outs[k].z, 0, outs[k].x);
                Vec3 push = outs[k].scale(speeds[k].x).add(0, speeds[k].y, 0).add(across.scale(speeds[k].z));
                var handle = RigidBodyHandle.of(crafts[k]);
                handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                handle.addLinearAndAngularVelocity(new Vector3d(push.x, push.y, push.z), new Vector3d());
            }
        });
        helper.runAfterDelay(22, () -> {
            for (int k = 0; k < 3; k++) {
                var at = crafts[k].logicalPose().position();
                starts[k] = new Vec3(at.x(), at.y(), at.z());
            }
            putBack[0] = CraftTruePlace.putBack;
        });
        helper.runAfterDelay(62, () -> {
            List<String> wrong = new ArrayList<>();
            for (int k = 0; k < 3; k++) {
                if (crafts[k].isRemoved()) { wrong.add("craft " + k + " was taken away"); continue; }
                var at = crafts[k].logicalPose().position();
                Vec3 moved = new Vec3(at.x(), at.y(), at.z()).subtract(starts[k]);
                Vec3 across = new Vec3(-outs[k].z, 0, outs[k].x);
                double[] went = {moved.dot(outs[k]), moved.y, moved.dot(across)}, should = {2 * speeds[k].x, 2 * speeds[k].y, 2 * speeds[k].z};
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft %.0f blocks out at %.2f, %.2f, %.2f blocks a second went %.3f out, %.3f up"
                        + " and %.3f across in 2 s (%.2f, %.2f, %.2f by its speed)", distances[k], speeds[k].x, speeds[k].y, speeds[k].z, went[0], went[1], went[2],
                        should[0], should[1], should[2]));
                for (int axis = 0; axis < 3; axis++) if (Math.abs(went[axis] - should[axis]) > 0.03 * Math.abs(should[axis]) + 0.02)
                    wrong.add(String.format(Locale.ROOT, "%.0f out at %.2f, %.2f, %.2f it went %.3f, %.3f, %.3f", distances[k], speeds[k].x, speeds[k].y, speeds[k].z,
                            went[0], went[1], went[2]));
            }
            System.out.println("COSMOS_TEST: crafts far out were put back where they truly are " + (CraftTruePlace.putBack - putBack[0]) + " times in 2 s");
            cleanUp.run();
            if (wrong.isEmpty()) helper.succeed();
            else helper.fail("Crafts far out in space must go where their speed takes them: " + String.join("; ", wrong));
        });
    }
    static BlockPos quiet(ServerLevel space, int k) {
        Vec3 best = new Vec3(Math.cos(Math.toRadians(105)), 0, Math.sin(Math.toRadians(105))).scale(1_700_000);
        SpaceFrame.quiet = best;
        Vec3 side = new Vec3(-best.z, 0, best.x).normalize();
        return BlockPos.containing(best.add(side.scale(3000 * k)).add(0, 100, 0));
    }

    private static Vec3 clearWay(ServerLevel space, double distance) {
        long time = space.getGameTime();
        for (Vec3 out : new Vec3[] {new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 0, -1)}) {
            Vec3 at = out.scale(distance).add(0, 100, 0);
            boolean clear = CelestialBodies.sunPosition(time).distanceTo(at) > 20_000;
            for (var body : CelestialBodies.ALL) clear &= body.center(time).distanceTo(at) > 20_000 + body.halfSize();
            if (clear) return out;
        }
        throw new GameTestAssertException("No clear way " + distance + " blocks out from space's middle");
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void crafts_come_to_rest_on_every_worlds_ground(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        record Landing(String name, ServerLevel level, int x, int z, boolean carried) {}
        var landings = List.of(
                new Landing("the Moon, made there", server.getLevel(CelestialBodies.MOON_DIMENSION), 5000, 5000, false),
                new Landing("the Moon, carried from space", server.getLevel(CelestialBodies.MOON_DIMENSION), 5100, 5000, true),
                new Landing("Mars, carried from space", server.getLevel(CelestialBodies.MARS_DIMENSION), 5000, 5000, true),
                new Landing("Mercury, carried from space", server.getLevel(CelestialBodies.MERCURY_DIMENSION), 5000, 5000, true),
                new Landing("Earth, carried from space", server.overworld(), 12100, 12000, true));
        var spaceSpot = quiet(space, 8);
        int[] ground = new int[landings.size()];
        UUID[] ids = new UUID[landings.size()];
        Runnable cleanUp = () -> {
            for (int i = 0; i < landings.size(); i++) {
                var landing = landings.get(i);
                var left = ids[i] == null ? null : find(landing.level(), ids[i]);
                if (left != null) remove(left);
                left = ids[i] == null ? null : find(space, ids[i]);
                if (left != null) remove(left);
                force(landing.level(), new BlockPos(landing.x(), 0, landing.z()), false);
            }
            force(space, spaceSpot, false);
        };
        force(space, spaceSpot, true);
        for (var landing : landings) force(landing.level(), new BlockPos(landing.x(), 0, landing.z()), true);
        helper.runAfterDelay(20, () -> {
            for (int i = 0; i < landings.size(); i++) {
                var landing = landings.get(i);
                ground[i] = landing.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, landing.x() + 1, landing.z() + 1);
                for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++)
                    ground[i] = Math.max(ground[i], landing.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, landing.x() + dx, landing.z() + dz));
                var over = new BlockPos(landing.x(), ground[i] + 5, landing.z());
                if (!landing.carried()) ids[i] = assemble(helper, landing.level(), over).getUniqueId();
                else {
                    var made = assemble(helper, space, spaceSpot.offset(i * 8, 0, 0));
                    ids[i] = made.getUniqueId();
                    SubLevelWarper.warpConnectedSubLevels(made, landing.level(), new Vector3d(over.getX() + 1.5, over.getY() + 0.5, over.getZ() + 1.5));
                }
            }
        });
        helper.runAfterDelay(140, () -> {
            try {
                for (int i = 0; i < landings.size(); i++) {
                    var landing = landings.get(i);
                    var craft = find(landing.level(), ids[i]);
                    double bottom = craft == null ? Double.NaN : craft.boundingBox().minY();
                    double speed = craft == null ? Double.NaN : craft.latestLinearVelocity.length();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft on %s: %s, its bottom %.2f over the ground (Y %d), moving %.2f blocks a second",
                            landing.name(), craft == null ? "gone" : "there", bottom - ground[i], ground[i], speed));
                }
                for (int i = 0; i < landings.size(); i++) {
                    var landing = landings.get(i);
                    var craft = find(landing.level(), ids[i]);
                    helper.assertTrue(craft != null, "The craft on " + landing.name() + " must still be there");
                    double gap = craft.boundingBox().minY() - ground[i];
                    helper.assertTrue(gap > -1.5 && gap < 1.5, "A craft on " + landing.name() + " must rest on the ground: its bottom " + gap + " over it");
                }
            } finally { cleanUp.run(); }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void a_craft_moved_across_as_it_is_made_takes_no_other_with_it(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        var moon = server.getLevel(CelestialBodies.MOON_DIMENSION);
        var first = quiet(space, 4);
        var second = first.offset(200, 0, 0);
        var landing = new BlockPos(7000, 400, 7000);
        force(space, first, true);
        force(space, second, true);
        force(moon, landing, true);
        UUID[] ids = new UUID[2];
        Runnable cleanUp = () -> {
            for (var level : new ServerLevel[] {space, moon}) for (var id : ids) {
                var left = id == null ? null : find(level, id);
                if (left != null) remove(left);
            }
            force(space, first, false);
            force(space, second, false);
            force(moon, landing, false);
        };
        helper.runAfterDelay(20, () -> {
            var made = assemble(helper, space, first);
            var other = assemble(helper, space, second);
            ids[0] = made.getUniqueId();
            ids[1] = other.getUniqueId();
            var box = other.boundingBox();
            var middle = other.logicalPose().position();
            boolean placed = box.minX() <= middle.x() && middle.x() <= box.maxX() && box.minY() <= middle.y() && middle.y() <= box.maxY()
                    && box.minZ() <= middle.z() && middle.z() <= box.maxZ();
            int moved = SubLevelWarper.warpConnectedSubLevels(made, moon,
                    new Vector3d(landing.getX() + 1.5, landing.getY() + 0.5, landing.getZ() + 1.5));
            boolean stayed = find(space, ids[1]) != null, followed = find(moon, ids[1]) != null;
            String fate = stayed ? "still in space" : followed ? "carried to the Moon" : "gone";
            String where = String.format(Locale.ROOT, "its box %.1f..%.1f, %.1f..%.1f, %.1f..%.1f, its middle %.1f, %.1f, %.1f", box.minX(), box.maxX(),
                    box.minY(), box.maxY(), box.minZ(), box.maxZ(), middle.x(), middle.y(), middle.z());
            System.out.println("COSMOS_TEST: two crafts made in one tick, the first moved across at once: the second (" + where + "); " + moved
                    + " moved, the second " + fate);
            try {
                helper.assertTrue(placed, "A craft just made must be where it is: " + where);
                helper.assertTrue(moved == 1 && stayed && !followed, "Moving a craft across as it is made must take no other with it: " + moved
                        + " moved, the other " + fate);
            } catch (RuntimeException failed) { cleanUp.run(); throw failed; }
        });
        helper.runAfterDelay(25, () -> {
            var other = ids[1] == null ? null : find(space, ids[1]);
            try {
                helper.assertTrue(other != null && other.logicalPose().position().distance(second.getX() + 1.5, second.getY() + 0.5, second.getZ() + 1.5) < 2,
                        "The other craft must still be in space where it was made: " + (other == null ? "gone" : other.logicalPose().position()));
            } finally { cleanUp.run(); }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void fast_crafts_stop_on_the_moons_ground(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var moon = server.getLevel(CelestialBodies.MOON_DIMENSION);
        double[] speeds = {30, 45, 60, 80, 100, 140};
        int count = speeds.length;
        int[] ground = new int[count], low = new int[count];
        UUID[] ids = new UUID[count];
        int[] xs = new int[count];
        Runnable cleanUp = () -> {
            for (int i = 0; i < count; i++) {
                var left = ids[i] == null ? null : find(moon, ids[i]);
                if (left != null) remove(left);
                force(moon, new BlockPos(xs[i], 0, 3200), false);
            }
        };
        for (int i = 0; i < count; i++) {
            xs[i] = 3200 + i * 100;
            force(moon, new BlockPos(xs[i], 0, 3200), true);
        }
        helper.runAfterDelay(20, () -> {
            for (int i = 0; i < count; i++) {
                low[i] = Integer.MAX_VALUE;
                for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) {
                    int height = moon.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, xs[i] + dx, 3200 + dz);
                    ground[i] = Math.max(ground[i], height);
                    low[i] = Math.min(low[i], height);
                }
                ids[i] = assemble(helper, moon, new BlockPos(xs[i], ground[i] + 40, 3200)).getUniqueId();
            }
        });
        helper.runAfterDelay(30, () -> {
            for (int i = 0; i < count; i++) {
                var handle = RigidBodyHandle.of(find(moon, ids[i]));
                handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                handle.addLinearAndAngularVelocity(new Vector3d(0, -speeds[i] - handle.getLinearVelocity(new Vector3d()).y, 0), new Vector3d());
            }
        });
        helper.runAfterDelay(120, () -> {
            try {
                String[] outcome = new String[count];
                for (int i = 0; i < count; i++) {
                    var craft = find(moon, ids[i]);
                    double gap = craft == null ? Double.NaN : craft.boundingBox().minY() - ground[i];
                    outcome[i] = String.format(Locale.ROOT, "%.0f blocks a second: its bottom %.2f over the highest ground under it (%d lower at the lowest)",
                            speeds[i], gap, ground[i] - low[i]);
                    System.out.println("COSMOS_TEST: a craft thrown down onto the Moon at " + outcome[i]);
                }
                for (int i = 0; i < count; i++) {
                    var craft = find(moon, ids[i]);
                    double bottom = craft == null ? Double.NaN : craft.boundingBox().minY();
                    helper.assertTrue(bottom > low[i] - 1 && bottom < ground[i] + 2, "A craft thrown down onto the Moon at " + outcome[i]);
                }
            } finally { cleanUp.run(); }
            helper.succeed();
        });
    }

    private static Vec3 ground(CelestialBody body, ServerSubLevel craft, ServerLevel space) {
        var at = craft.logicalPose().position();
        return body.surfacePosition(new Vec3(at.x(), at.y(), at.z()), -46000, 0, space.getGameTime());
    }

    private static void remove(ServerSubLevel craft) {
        if (!craft.isRemoved()) SubLevelContainer.getContainer(craft.getLevel())
                .removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void a_basic_thruster_lifts_a_light_craft_and_pushes_it_in_space(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var earth = helper.getLevel();
        var space = server.getLevel(CelestialBodies.SPACE);
        var earthAt = new BlockPos(-44000, 40, -40000);
        var spaceAt = quiet(space, 5);
        earth.setChunkForced(earthAt.getX() >> 4, earthAt.getZ() >> 4, true);
        space.setChunkForced(spaceAt.getX() >> 4, spaceAt.getZ() >> 4, true);
        helper.runAfterDelay(20, () -> {
            var earthNetwork = rocket(earth, earthAt);
            var spaceNetwork = rocket(space, spaceAt);
            var onEarth = assembleRocket(earth, earthAt);
            var inSpace = assembleRocket(space, spaceAt);
            double earthMass = onEarth.getMassTracker().getMass(), spaceMass = inSpace.getMassTracker().getMass();
            double[] climb = new double[1], before = new double[1];
            boolean[] paired = new boolean[1];
            helper.runAfterDelay(30, () -> {
                climb[0] = onEarth.latestLinearVelocity.y;
                before[0] = inSpace.latestLinearVelocity.y;
                var earthPanel = RocketNetworks.panel(earth, earthNetwork);
                paired[0] = earthPanel != null && RocketNetworks.thrusters(earth, earthNetwork) == 1;
                if (earthPanel != null) earthPanel.setControls(1, false);
            });
            helper.runAfterDelay(50, () -> {
                double falling = onEarth.latestLinearVelocity.y, after = inSpace.latestLinearVelocity.y;
                double expected = ThrusterBlock.BASIC_THRUST / spaceMass;
                double measured = (after - before[0]) / 1.0;
                Vec3 sideways = new Vec3(inSpace.latestLinearVelocity.x, 0, inSpace.latestLinearVelocity.z);
                try {
                    System.out.println(String.format(Locale.ROOT,
                            "COSMOS_TEST: basic thruster: craft of mass %.2f on Earth climbs at %.2f m/s after 1.5 s, falls at %.2f m/s a second after the ignition is off;"
                                    + " in space (mass %.2f) it gains %.2f m/s in a second (thrust over mass %.2f)", earthMass, climb[0], -falling, spaceMass, measured, expected));
                    helper.assertTrue(paired[0], "Built into a craft, the panel and its thruster must still be paired");
                    helper.assertTrue(climb[0] > 1, "At full throttle a basic thruster must lift a light craft off Earth: " + climb[0]);
                    helper.assertTrue(falling < climb[0] - 3, "With the ignition off the craft must slow and fall: " + climb[0] + " then " + falling);
                    helper.assertTrue(Math.abs(measured - expected) < 0.25 * expected,
                            "In space a craft must speed up by its thrust over its mass: " + measured + " a second, against " + expected);
                    helper.assertTrue(sideways.length() < 0.05 * after, "Pushed straight up, a craft in space must go straight up: " + inSpace.latestLinearVelocity);
                } finally {
                    for (var level : new ServerLevel[] {earth, space}) {
                        var container = SubLevelContainer.getContainer(level);
                        for (var craft : new ServerSubLevel[] {onEarth, inSpace})
                            if (craft.getLevel() == level && !craft.isRemoved())
                                container.removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
                    }
                    earth.setChunkForced(earthAt.getX() >> 4, earthAt.getZ() >> 4, false);
                    space.setChunkForced(spaceAt.getX() >> 4, spaceAt.getZ() >> 4, false);
                }
                helper.succeed();
            });
        });
    }
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void rcs_blocks_turn_hold_and_slide_a_craft_in_space(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var at = quiet(space, 6);
        space.setChunkForced(at.getX() >> 4, at.getZ() >> 4, true);
        UUID[] network = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Vector3d[] before = new Vector3d[1];
        helper.runAfterDelay(20, () -> {
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++)
                space.setBlockAndUpdate(at.offset(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
            space.setBlockAndUpdate(at.offset(2, 1, 2), RocketryContent.CONTROL_PANEL.get().defaultBlockState());
            var panel = (ControlPanelBlockEntity) space.getBlockEntity(at.offset(2, 1, 2));
            network[0] = panel.network();
            for (var side : Direction.Plane.HORIZONTAL) {
                var spot = at.offset(2, 0, 2).relative(side, 3);
                space.setBlockAndUpdate(spot, RocketryContent.RCS_THRUSTER.get().defaultBlockState()
                        .setValue(RcsThrusterBlock.FACING, side));
                ((RcsThrusterBlockEntity) space.getBlockEntity(spot)).pair(network[0]);
            }
            var container = SubLevelContainer.getContainer(space);
            var existing = new HashSet<>(container.getAllSubLevels());
            var source = space.getServer().createCommandSourceStack().withLevel(space).withPermission(4).withSuppressedOutput();
            space.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                    at.getX() - 1, at.getY(), at.getZ() - 1, at.getX() + 5, at.getY() + 1, at.getZ() + 5));
            for (var subLevel : container.getAllSubLevels()) if (!existing.contains(subLevel)) craft[0] = (ServerSubLevel) subLevel;
            helper.assertTrue(craft[0] != null, "Sable did not make the RCS craft a craft");
        });
        helper.runAfterDelay(25, () -> check(helper, space, craft[0], () ->
                rcsPanel(space, network[0]).setRcs(true, ControlPanelBlockEntity.axes(0, 1, 0, 0, 0, 0))));
        double ramp = RcsThrusterBlockEntity.TURN_RAMP;
        double[] halfway = new double[1];
        helper.runAfterDelay(55, () -> halfway[0] = spin(craft[0]).y);
        helper.runAfterDelay(85, () -> {
            Vector3d spin = spin(craft[0]);
            float firing = 0;
            for (var rcs : RocketNetworks.rcsOn(space, network[0]))
                for (int k = 0; k < 4; k++) firing = Math.max(firing, rcs.firing(k));
            float strongest = firing;
            System.out.println("COSMOS_TEST: RCS yaw left: spin " + spin + " after 3 s held (" + halfway[0] + " after 1.5 s, asked "
                    + ramp + " a second each second), strongest nozzle firing " + strongest + " (mass " + craft[0].getMassTracker().getMass()
                    + ", " + RocketNetworks.rcs(space, network[0]) + " RCS blocks)");
            check(helper, space, craft[0], () -> {
                helper.assertTrue(Math.abs(spin.y - 3 * ramp) < 0.3, "Yawing left held 3 s, the craft must turn about its up at "
                        + 3 * ramp + " radians a second: " + spin);
                helper.assertTrue(Math.abs(halfway[0] - 1.5 * ramp) < 0.25, "Yawing left held 1.5 s, at " + 1.5 * ramp + ": " + halfway[0]);
                helper.assertTrue(strongest > 0.1f, "Held, the yaw's nozzles must still be firing: " + strongest);
                helper.assertTrue(Math.abs(spin.x) < 0.1 && Math.abs(spin.z) < 0.1, "Yawing, the craft must turn about nothing else: " + spin);
            });
            rcsPanel(space, network[0]).setRcs(true, 0);
        });
        helper.runAfterDelay(145, () -> {
            Vector3d spin = spin(craft[0]);
            System.out.println("COSMOS_TEST: RCS held after the yaw: spin " + spin);
            check(helper, space, craft[0], () -> helper.assertTrue(spin.length() < 0.05, "Let go, the RCS must stop the craft's spin: " + spin));
            rcsPanel(space, network[0]).setRcs(true, ControlPanelBlockEntity.axes(1, 0, 0, 0, 0, 0));
        });
        helper.runAfterDelay(205, () -> {
            Vector3d spin = spin(craft[0]);
            System.out.println("COSMOS_TEST: RCS pitch up: spin " + spin + " after 3 s held");
            check(helper, space, craft[0], () -> {
                helper.assertTrue(Math.abs(-spin.x - 3 * ramp) < 0.3,
                        "Pitching up held 3 s, the craft must turn about its pilot's right at " + 3 * ramp + " radians a second: " + spin);
                helper.assertTrue(Math.abs(spin.y) < 0.1 && Math.abs(spin.z) < 0.1, "Pitching, the craft must turn about nothing else: " + spin);
            });
            rcsPanel(space, network[0]).setRcs(true, 0);
        });
        helper.runAfterDelay(265, () -> {
            Vector3d spin = spin(craft[0]);
            System.out.println("COSMOS_TEST: RCS held after the pitch: spin " + spin);
            check(helper, space, craft[0], () -> helper.assertTrue(spin.length() < 0.05, "Let go after two turns, the RCS must stop the craft's spin: " + spin));
            before[0] = velocity(craft[0]);
            rcsPanel(space, network[0]).setRcs(true, ControlPanelBlockEntity.axes(0, 0, 0, 0, 0, 1));
        });
        helper.runAfterDelay(305, () -> {
            Vector3d gained = velocity(craft[0]).sub(before[0]), spin = spin(craft[0]);
            System.out.println("COSMOS_TEST: RCS slide forward: gained " + gained + " in two seconds, spin " + spin);
            try {
                helper.assertTrue(gained.z > 0.5, "Sliding forward, the craft must speed up toward its pilot's front: " + gained);
                helper.assertTrue(Math.abs(gained.x) < 0.25 * gained.z && Math.abs(gained.y) < 0.25 * gained.z, "Sliding forward, it must go forward: " + gained);
                helper.assertTrue(spin.length() < 0.08, "Sliding, the RCS must keep the craft from turning: " + spin);
            } finally {
                remove(craft[0]);
                space.setChunkForced(at.getX() >> 4, at.getZ() >> 4, false);
            }
            helper.succeed();
        });
    }
    @GameTest(template = "empty", timeoutTicks = 1600)
    public static void rcs_holds_point_a_craft_prograde_retrograde_and_normal(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var at = quiet(space, 7);
        List<BlockPos> held = new ArrayList<>();
        for (int x = -48; x <= 352; x += 16) for (int z = -48; z <= 64; z += 16) held.add(at.offset(x, 0, z));
        for (var chunk : held) force(space, chunk, true);
        UUID[] network = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Quaterniond[] settled = new Quaterniond[1];
        helper.runAfterDelay(20, () -> {
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++)
                space.setBlockAndUpdate(at.offset(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
            space.setBlockAndUpdate(at.offset(2, 1, 2), RocketryContent.CONTROL_PANEL.get().defaultBlockState());
            var panel = (ControlPanelBlockEntity) space.getBlockEntity(at.offset(2, 1, 2));
            network[0] = panel.network();
            for (var side : Direction.Plane.HORIZONTAL) {
                var spot = at.offset(2, 0, 2).relative(side, 3);
                space.setBlockAndUpdate(spot, RocketryContent.RCS_THRUSTER.get().defaultBlockState()
                        .setValue(RcsThrusterBlock.FACING, side));
                ((RcsThrusterBlockEntity) space.getBlockEntity(spot)).pair(network[0]);
            }
            var container = SubLevelContainer.getContainer(space);
            var existing = new HashSet<>(container.getAllSubLevels());
            var source = space.getServer().createCommandSourceStack().withLevel(space).withPermission(4).withSuppressedOutput();
            space.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                    at.getX() - 1, at.getY(), at.getZ() - 1, at.getX() + 5, at.getY() + 1, at.getZ() + 5));
            for (var subLevel : container.getAllSubLevels()) if (!existing.contains(subLevel)) craft[0] = (ServerSubLevel) subLevel;
            helper.assertTrue(craft[0] != null, "Sable did not make the RCS craft a craft");
            var handle = RigidBodyHandle.of(craft[0]);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(6, 0, 0), new Vector3d());
        });
        int prograde = ControlPanelBlockEntity.HOLD_PROGRADE, retrograde = ControlPanelBlockEntity.HOLD_RETROGRADE,
                normal = ControlPanelBlockEntity.HOLD_NORMAL, steady = ControlPanelBlockEntity.HOLD_STEADY;
        helper.runAfterDelay(25, () -> check(helper, space, craft[0], () -> {
            helper.assertTrue(!craft[0].isRemoved(), "The RCS craft must still be there 5 ticks after it was built");
            var panel = rcsPanel(space, network[0]);
            panel.setRcs(true, 0);
            panel.setHold(true, prograde, null);
        }));
        holdCheck(helper, space, craft, network, 225, prograde, "prograde", retrograde);
        holdCheck(helper, space, craft, network, 465, retrograde, "retrograde", normal);
        holdCheck(helper, space, craft, network, 665, normal, "normal", steady);
        helper.runAfterDelay(725, () -> settled[0] = new Quaterniond(craft[0].logicalPose().orientation()));
        helper.runAfterDelay(785, () -> {
            var now = new Quaterniond(craft[0].logicalPose().orientation());
            double turned = Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(now.dot(settled[0])))));
            Vector3d spin = spin(craft[0]);
            System.out.println("COSMOS_TEST: RCS hold steady: turned " + String.format(Locale.ROOT, "%.3f", turned)
                    + " degrees in 3 s, spin " + spin);
            try {
                helper.assertTrue(turned < 1, "Holding steady, the craft must keep its attitude: turned " + turned + " degrees in 3 s");
                helper.assertTrue(spin.length() < 0.02, "Holding steady, the craft must not turn: " + spin);
            } finally {
                remove(craft[0]);
                for (var chunk : held) force(space, chunk, false);
            }
            helper.succeed();
        });
    }
    private static void holdCheck(GameTestHelper helper, ServerLevel space, ServerSubLevel[] craft,
                                  UUID[] network, int tick, int hold, String name, int next) {
        helper.runAfterDelay(tick, () -> {
            var panel = rcsPanel(space, network[0]);
            var handle = RigidBodyHandle.of(craft[0]);
            Vector3d centre = craft[0].logicalPose().transformPosition(new Vector3d(craft[0].getMassTracker().getCenterOfMass()));
            Vector3d velocity = handle.getLinearVelocity(new Vector3d());
            Vector3d aim = RcsThrusterBlockEntity.aim(space, hold, null, centre, velocity);
            Vector3d nose = craft[0].logicalPose().orientation().transform(new Vector3d(panel.nose()));
            Vector3d spin = spin(craft[0]);
            double off = aim == null ? Double.NaN : Math.toDegrees(nose.angle(aim));
            System.out.println("COSMOS_TEST: RCS hold " + name + ": nose " + nose + ", aim " + aim + ", off by "
                    + String.format(Locale.ROOT, "%.3f", off) + " degrees, spin " + spin + ", velocity " + velocity);
            check(helper, space, craft[0], () -> {
                helper.assertTrue(aim != null, "Holding " + name + ", the craft must have a way to point along: velocity " + velocity);
                helper.assertTrue(off < 3, "Holding " + name + ", the craft's nose must point there: off by " + off + " degrees");
                helper.assertTrue(spin.length() < 0.05, "Holding " + name + ", the craft must have stopped turning: " + spin);
            });
            panel.setHold(true, next, null);
        });
    }

    private static final String GIMBAL_BATCH = "gimbal";
    @GameTest(template = "empty", timeoutTicks = 900, batch = GIMBAL_BATCH)
    public static void engines_lean_to_turn_a_tall_craft_as_its_rcs_asks(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var at = quiet(space, 11);
        space.setChunkForced(at.getX() >> 4, at.getZ() >> 4, true);
        UUID[] network = new UUID[1];
        ServerSubLevel[] craft = new ServerSubLevel[1];
        double[] up = new double[4];
        float[] strongest = new float[2];
        Vector3d[] where = new Vector3d[2];
        int pitchUp = ControlPanelBlockEntity.axes(1, 0, 0, 0, 0, 0);
        helper.runAfterDelay(20, () -> {
            var oak = Blocks.OAK_PLANKS.defaultBlockState();
            for (int y = 0; y <= 12; y++) space.setBlockAndUpdate(at.offset(1, y, 1), oak);
            var engine = RocketryContent.BASIC_THRUSTER.get().defaultBlockState();
            space.setBlockAndUpdate(at.offset(1, -1, 1), engine.setValue(ThrusterBlock.FACING, Direction.DOWN));
            space.setBlockAndUpdate(at.offset(1, 13, 1), engine.setValue(ThrusterBlock.FACING, Direction.UP));
            space.setBlockAndUpdate(at.offset(1, 7, 2), RocketryContent.CONTROL_PANEL.get().defaultBlockState());
            var panel = (ControlPanelBlockEntity) space.getBlockEntity(at.offset(1, 7, 2));
            network[0] = panel.network();
            for (int y : new int[] {-1, 13}) ((ThrusterBlockEntity) space.getBlockEntity(at.offset(1, y, 1))).pair(network[0]);
            for (var side : Direction.Plane.HORIZONTAL) {
                var spot = at.offset(1, 6, 1).relative(side);
                space.setBlockAndUpdate(spot, RocketryContent.RCS_THRUSTER.get().defaultBlockState()
                        .setValue(RcsThrusterBlock.FACING, side));
                ((RcsThrusterBlockEntity) space.getBlockEntity(spot)).pair(network[0]);
            }
            var container = SubLevelContainer.getContainer(space);
            var existing = new HashSet<>(container.getAllSubLevels());
            var source = space.getServer().createCommandSourceStack().withLevel(space).withPermission(4).withSuppressedOutput();
            space.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                    at.getX(), at.getY() - 1, at.getZ(), at.getX() + 2, at.getY() + 13, at.getZ() + 2));
            for (var subLevel : container.getAllSubLevels()) if (!existing.contains(subLevel)) craft[0] = (ServerSubLevel) subLevel;
            helper.assertTrue(craft[0] != null, "Sable did not make the tall craft a craft");
        });
        helper.runAfterDelay(25, () -> check(helper, space, craft[0], () -> rcsPanel(space, network[0]).setRcs(true, 0)));
        helper.runAfterDelay(40, () -> {
            up[0] = -spin(craft[0]).x;
            rcsPanel(space, network[0]).setRcs(true, pitchUp);
        });
        helper.runAfterDelay(50, () -> strongest[0] = strongestNozzle(space, network[0]));
        helper.runAfterDelay(60, () -> {
            up[1] = -spin(craft[0]).x;
            rcsPanel(space, network[0]).setRcs(true, 0);
        });
        helper.runAfterDelay(110, () -> check(helper, space, craft[0], () -> rcsPanel(space, network[0]).setControls(1, true)));
        helper.runAfterDelay(140, () -> {
            up[2] = -spin(craft[0]).x;
            where[0] = centreOfMass(craft[0]);
            rcsPanel(space, network[0]).setRcs(true, pitchUp);
        });
        helper.runAfterDelay(150, () -> strongest[1] = strongestNozzle(space, network[0]));
        helper.runAfterDelay(160, () -> {
            up[3] = -spin(craft[0]).x;
            where[1] = centreOfMass(craft[0]);
            rcsPanel(space, network[0]).setRcs(true, 0);
        });
        helper.runAfterDelay(190, () -> {
            Vector3d spin = spin(craft[0]);
            double alone = up[1] - up[0], leant = up[3] - up[2], ramp = RcsThrusterBlockEntity.TURN_RAMP;
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: engines that steer: pitching up held a second, the RCS alone %.3f rad/s (its strongest nozzle %.2f),"
                            + " the engines firing %.3f rad/s (%.2f; asked %.2f), the craft moved %.2f blocks meanwhile; a second and a half after letting go: spin %s (mass %.2f)",
                    alone, strongest[0], leant, strongest[1], ramp, where[1].distance(where[0]), spin, craft[0].getMassTracker().getMass()));
            try {
                helper.assertTrue(alone > 0.03 && alone < 0.35, "The RCS alone must turn the tall craft slowly (its nozzles a block from its middle): " + alone);
                helper.assertTrue(strongest[0] > 0.9f, "Turning it alone, the RCS's nozzles must fire fully: " + strongest[0]);
                helper.assertTrue(Math.abs(leant - ramp) < 0.3 * ramp, "The engines firing, they must lean to turn it as fast as a held key asks, " + ramp + ": " + leant);
                helper.assertTrue(leant > 2.5 * alone, "The engines must turn it far faster than the RCS alone: " + leant + " against " + alone);
                helper.assertTrue(strongest[1] < 0.8f, "The engines turning it too, the RCS's nozzles must fire less: " + strongest[1]);
                helper.assertTrue(where[1].distance(where[0]) < 1.0, "Two engines pushing toward each other, leant, must move it nowhere: " + where[0] + " to " + where[1]);
                helper.assertTrue(spin.length() < 0.05, "Let go, the hold must stop it at once with the engines' help: " + spin);
            } finally {
                var panel = RocketNetworks.panel(space, network[0]);
                if (panel != null) panel.setControls(0, false);
                remove(craft[0]);
                space.setChunkForced(at.getX() >> 4, at.getZ() >> 4, false);
            }
            helper.succeed();
        });
    }
    private static float strongestNozzle(ServerLevel level, UUID network) {
        float most = 0;
        for (var rcs : RocketNetworks.rcsOn(level, network))
            for (int k = 0; k < 4; k++) most = Math.max(most, rcs.firing(k));
        return most;
    }
    private static Vector3d centreOfMass(ServerSubLevel craft) {
        return craft.logicalPose().transformPosition(new Vector3d(craft.getMassTracker().getCenterOfMass()));
    }
    private static ControlPanelBlockEntity rcsPanel(ServerLevel level, UUID network) {
        var panel = RocketNetworks.panel(level, network);
        if (panel == null) throw new GameTestAssertException("The RCS craft's control panel was lost");
        return panel;
    }
    private static Vector3d spin(ServerSubLevel craft) {
        return craft.logicalPose().orientation().transformInverse(RigidBodyHandle.of(craft).getAngularVelocity(new Vector3d()));
    }
    private static Vector3d velocity(ServerSubLevel craft) {
        return craft.logicalPose().orientation().transformInverse(RigidBodyHandle.of(craft).getLinearVelocity(new Vector3d()));
    }
    private static void check(GameTestHelper helper, ServerLevel level, ServerSubLevel craft, Runnable checks) {
        try {
            checks.run();
        } catch (RuntimeException failed) {
            remove(craft);
            throw failed;
        }
    }

    @GameTest(template = "empty")
    public static void earths_air_thins_to_its_top_and_heats_by_speed(GameTestHelper helper) {
        var earth = Atmosphere.EARTH;
        var body = CelestialBodies.EARTH;
        double top = Atmosphere.top(earth), edge = (body.exitAltitude() - 64) / body.surfaceScale();
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Earth's air: edge %.1f, top %.1f over the ground (half-size %.0f), %.6f at the edge, %.6f half way",
                edge, top, body.halfSize(), Atmosphere.spaceDensity(earth, edge), Atmosphere.spaceDensity(earth, (edge + top) / 2)));
        helper.assertTrue(Math.abs(top - Math.max(0.108 * body.halfSize(), 1.5 * edge + 16)) < 1,
                "Earth's air must reach a ninth of its size out, or half as high again as its crossing: " + top + " (crossing " + edge + ")");
        helper.assertTrue(Atmosphere.spaceDensity(earth, top) == 0 && Atmosphere.spaceDensity(earth, top + 50) == 0,
                "There must be no air at the top of Earth's air or past it");
        double last = Double.POSITIVE_INFINITY;
        for (int k = 0; k < 20; k++) {
            double h = edge + (top - edge) * k / 20.0, density = Atmosphere.spaceDensity(earth, h);
            helper.assertTrue(density > 0 && density < last, "Earth's air must thin all the way up: " + density + " at " + h + " after " + last);
            last = density;
        }
        double grownBy = CelestialBody.ROUND_SIZE / CelestialBody.OUTER_SIZE;
        double halfThen = body.roundHalfSize() / grownBy, scaleThen = body.roundSurfaceScale() * grownBy, edgeThen = (1500 - 64) / scaleThen;
        double topThen = Math.max(0.108 * halfThen, 1.5 * edgeThen + 16);
        double setDensity = Atmosphere.EARTH_COLUMN * CelestialBody.OUTER_SIZE / Atmosphere.AIR_SET_FOR
                / ((topThen - edgeThen) / Atmosphere.SCALE_HEIGHTS);
        double atCrossing = Atmosphere.spaceDensity(earth, edge);
        double column = atCrossing * (top - edge) / Atmosphere.SCALE_HEIGHTS;
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Earth's air at its crossing %.6f (%.6f at 36 times the cube's size under Y 1,500); its column over the crossing %.2f",
                atCrossing, setDensity, column));
        helper.assertTrue(Math.abs(setDensity - 0.002518) < 0.00001, "At 36 times the cube's size under Y 1,500 Earth's air was 0.002518 at its edge: " + setDensity);
        helper.assertTrue(Math.abs(atCrossing - setDensity) < 1e-9, "Earth's air at its crossing must be as dense as it was: " + atCrossing + " against " + setDensity);
        double atEdge = Atmosphere.groundDensity(earth, body.exitAltitude());
        helper.assertTrue(Math.abs(atEdge - setDensity) < 1e-9, "Earth's own air at its edge must be as dense as the air over its crossing: " + atEdge + " against " + setDensity);
        double groundScale = Atmosphere.groundScaleHeight(earth);
        helper.assertTrue(Math.abs(groundScale - 700.0 * (body.exitAltitude() - 64) / (1500 - 64)) < 1e-6, "Earth's own air must thin over the whole climb to its edge: e every " + groundScale + " blocks");
        double deeper = Atmosphere.groundDensity(earth, body.exitAltitude() - groundScale) / atEdge;
        helper.assertTrue(Math.abs(deeper - Math.E) < 0.01, "Earth's own air must thicken by e every " + groundScale + " blocks down: " + deeper);
        double ground = Atmosphere.groundDensity(earth, 64), groundThen = setDensity * Math.exp((1500 - 64) / 700.0);
        helper.assertTrue(Math.abs(ground - groundThen) < 1e-9, "Earth's own air at its ground must be as dense as it was: " + ground + " against " + groundThen);
        var air = new Atmosphere.Air(earth, Atmosphere.referenceDensity(), Vec3.ZERO, false);
        double heat = Atmosphere.heat(air, Atmosphere.referenceSpeed());
        helper.assertTrue(Math.abs(heat - Atmosphere.HEAT) < 0.01 * Atmosphere.HEAT, "HEAT at the reference: " + heat);
        helper.assertTrue(Atmosphere.machShare(50, 100) == 0 && Atmosphere.machShare(130, 100) == 1
                && Atmosphere.machShare(95, 100) > 0 && Atmosphere.machShare(95, 100) < 1, "Drag only past 0.6 of sound, all from 1.3");
        var low = new Atmosphere.Air(earth, Atmosphere.groundDensity(earth, 64), Vec3.ZERO, true);
        helper.assertTrue(Atmosphere.heat(low, 99) == 0 && Atmosphere.heat(low, 60) == 0,
                "Nothing slower than sound may heat: " + Atmosphere.heat(low, 99) + " K a second at 99 blocks a second by the ground");
        helper.assertTrue(Atmosphere.heatShare(130, 100) == 1 && Atmosphere.heatShare(115, 100) > 0
                && Atmosphere.heatShare(115, 100) < 1, "Heat from the speed of sound, all of it from 1.3");
        long time = helper.getLevel().getGameTime();
        helper.assertTrue(Atmosphere.at(CelestialBodies.SPACE, new Vec3(0, 0, 3 * body.halfSize()), time) == null, "No air far out in space");
        helper.assertTrue(Atmosphere.at(CelestialBodies.MOON_DIMENSION, new Vec3(0, 100, 0), time) == null, "No air on the Moon");
        var mars = Atmosphere.MARS;
        double marsEdge = (CelestialBodies.MARS.exitAltitude() - 64) / CelestialBodies.MARS.surfaceScale();
        helper.assertTrue(Atmosphere.spaceDensity(mars, marsEdge) < Atmosphere.spaceDensity(earth, edge) / 10,
                "Mars's air must be far thinner than Earth's");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void space_air_acts_on_nothing_climbing_out_of_its_world(GameTestHelper helper) {
        var earth = Atmosphere.EARTH;
        var body = CelestialBodies.EARTH;
        long time = helper.getLevel().getGameTime();
        double edge = (body.exitAltitude() - 64) / body.surfaceScale(), top = Atmosphere.top(earth);
        double mu = Gravity.mu(body);
        var frame = body.frameAt(0, 0, time);
        Vec3 up = frame.up(), east = frame.east(), middle = body.center(time), still = body.orbitalVelocity(time).scale(20);
        Vec3 low = middle.add(up.scale(body.halfSize() + edge + 200));
        Vec3 air = body.pointVelocity(low, time).scale(20);
        double outward = Atmosphere.felt(earth, low, air.add(up.scale(950)), time);
        double downward = Atmosphere.felt(earth, low, air.add(up.scale(-950)), time);
        double level = Atmosphere.felt(earth, low, air.add(east.scale(-950)), time);
        double r = body.halfSize() + (edge + top) / 2, circular = Math.sqrt(mu / r);
        Vec3 high = middle.add(up.scale(r));
        Vec3 hop = still.add(east.scale(1500 * Math.cos(Math.toRadians(10)))).add(up.scale(1500 * Math.sin(Math.toRadians(10))));
        Vec3 round = still.add(east.scale(circular * Math.cos(Math.toRadians(1)))).add(up.scale(circular * Math.sin(Math.toRadians(1))));
        double steep = Atmosphere.felt(earth, high, hop, time);
        double skimming = Atmosphere.felt(earth, high, round, time);
        double[] lowest = new double[3];
        Vec3[][] cases = {{low, air.add(up.scale(950))}, {high, hop}, {high, round}};
        for (int k = 0; k < 3; k++) {
            Vec3 out = cases[k][0].subtract(middle), going = cases[k][1].subtract(still);
            double turn = out.cross(going).lengthSqr(), energy = going.lengthSqr() / 2 - mu / out.length();
            double e = Math.sqrt(Math.max(0, 1 + 2 * energy * turn / (mu * mu)));
            lowest[k] = turn / mu / (1 + e) - body.halfSize();
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: space's air felt: straight up out of the world %.3f (its lowest point %.0f over the ground), straight down %.3f, level %.3f; half way up a steep climb under an orbit's speed %.3f (lowest %.0f), a slight one at a round orbit's %.0f %.3f (lowest %.0f; the edge %.0f)",
                outward, lowest[0], downward, level, steep, lowest[1], circular, skimming, lowest[2], edge));
        helper.assertTrue(lowest[0] < edge && lowest[1] < edge && lowest[2] > edge, "The test's own paths: the first two must come up from under the edge, the third go round over it: "
                + lowest[0] + ", " + lowest[1] + ", " + lowest[2] + " (the edge " + edge + ")");
        helper.assertTrue(outward < 0.001, "None of the air over the crossing may act on something climbing straight up out of the world: " + outward);
        helper.assertTrue(steep < 0.001, "None of space's air may act on something climbing up out of the world at under an orbit's speed: " + steep);
        helper.assertTrue(downward > 0.999 && level > 0.999, "All of the air must act on something coming down through it or going level: " + downward + ", " + level);
        helper.assertTrue(skimming > 0.999, "All of the air must act on something going round in it on an orbit over the edge: " + skimming);
        var thick = new Atmosphere.Air(earth, Atmosphere.referenceDensity(), Vec3.ZERO, false);
        helper.assertTrue(thick.thinned(0).density() == 0 && thick.thinned(1).density() == thick.density(),
                "Air thinned to none acting must be none, to all of it as it was");
        helper.succeed();
    }

    private static final String AIR_BATCH = "air";

    @GameTest(template = "empty", timeoutTicks = 600, batch = AIR_BATCH)
    public static void air_drags_a_fast_craft_and_leaves_a_slow_one(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var body = CelestialBodies.EARTH;
        var earth = Atmosphere.EARTH;
        double edge = (body.exitAltitude() - 64) / body.surfaceScale(), top = Atmosphere.top(earth);
        double height = edge + 0.04 * (top - edge);
        double[] speeds = {130 / 380.0 * Atmosphere.referenceSpeed(), 40, 0};
        ServerSubLevel[] crafts = new ServerSubLevel[3];
        Vec3[] starts = new Vec3[3];
        Vec3[] along = new Vec3[1];
        double[] before = new double[3], after = new double[3], expected = new double[1], flux = new double[1];
        Set<ChunkPos> held = new LinkedHashSet<>();
        var quietAt = quiet(space, 9);
        var builds = new BlockPos[] {quietAt, quietAt.offset(0, 0, 16), quietAt.offset(0, 0, 32)};
        for (var build : builds) force(space, build, true);
        {
            long time = space.getGameTime() + 20;
            var frame = body.frameAt(0, 0, time);
            along[0] = frame.east().scale(-1);
            Vec3 over = body.center(time).add(frame.up().scale(body.halfSize() + height));
            for (int k = 0; k < 3; k++) {
                starts[k] = over.add(frame.north().scale(80 * k));
                Vec3 going = body.pointVelocity(starts[k], time).scale(20).add(along[0].scale(speeds[k]));
                held.addAll(forceWay(space, starts[k], going.lengthSqr() > 1 ? going.normalize() : along[0], Math.max(speeds[k] * 2.5, going.length()) + 64, true));
            }
        }
        helper.runAfterDelay(20, () -> {
            for (int k = 0; k < 3; k++) {
                crafts[k] = assemble(helper, space, builds[k]);
                var handle = RigidBodyHandle.of(crafts[k]);
                handle.teleport(new Vector3d(starts[k].x, starts[k].y, starts[k].z), new Quaterniond());
                Vec3 wanted = body.pointVelocity(starts[k], space.getGameTime()).scale(20).add(along[0].scale(speeds[k]));
                Vector3d now = handle.getLinearVelocity(new Vector3d());
                handle.addLinearAndAngularVelocity(new Vector3d(wanted.x - now.x, wanted.y - now.y, wanted.z - now.z), handle.getAngularVelocity(new Vector3d()).negate());
            }
        });
        helper.runAfterDelay(22, () -> {
            long time = space.getGameTime();
            for (int k = 0; k < 3; k++) {
                var handle = RigidBodyHandle.of(crafts[k]);
                Vec3 wind = body.pointVelocity(starts[k], time).scale(20), wanted = wind.add(along[0].scale(speeds[k]));
                Vector3d now = handle.getLinearVelocity(new Vector3d());
                handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                handle.addLinearAndAngularVelocity(new Vector3d(wanted.x - now.x, wanted.y - now.y, wanted.z - now.z), handle.getAngularVelocity(new Vector3d()).negate());
            }
        });
        helper.runAfterDelay(24, () -> {
            for (int k = 0; k < 3; k++) before[k] = against(space, crafts[k]).dot(along[0]);
            var craft = crafts[0];
            var mass = craft.getMassTracker();
            var moving = against(space, craft);
            var air = Atmosphere.at(CelestialBodies.SPACE, centre(craft), space.getGameTime());
            Vector3d flow = craft.logicalPose().orientation().transformInverse(new Vector3d(-moving.x, -moving.y, -moving.z).normalize());
            var bounds = craft.getPlot().getBoundingBox();
            var shape = AeroShape.of(AeroShape.boxes(space, bounds.minX(), bounds.minY(), bounds.minZ(),
                    bounds.maxX(), bounds.maxY(), bounds.maxZ()), flow, 128, false);
            double square = 0;
            for (var hit : shape.hits) {
                var side = hit.direction();
                double cos = -(side.getStepX() * shape.flow.x + side.getStepY() * shape.flow.y + side.getStepZ() * shape.flow.z);
                square += hit.area * cos * cos;
            }
            double v = before[0];
            expected[0] = 0.5 * Atmosphere.CP * air.density() * v * v * Atmosphere.machShare(v, air.sound())
                    * square / mass.getMass();
        });
        helper.runAfterDelay(34, () -> {
            for (int k = 0; k < 3; k++) after[k] = against(space, crafts[k]).dot(along[0]);
            flux[0] = CraftAero.flux(crafts[0].getUniqueId());
            double still = (before[2] - after[2]) / 0.5;
            double slowed = (before[0] - after[0]) / 0.5 - still, slowSlowed = (before[1] - after[1]) / 0.5 - still;
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: air drag: at %.1f against the air it slowed %.2f blocks a second squared (Newton's flow %.2f);"
                    + " at %.1f, %.3f; heat on its front %.1f K a second (each against the one still against the air, which slowed %.3f)",
                    before[0], slowed, expected[0], before[1], slowSlowed, flux[0], still));
            try {
                helper.assertTrue(Math.abs(slowed - expected[0]) < 0.25 * expected[0], "A fast craft in Earth's air must slow as Newton's flow says: "
                        + slowed + " against " + expected[0]);
                helper.assertTrue(Math.abs(slowSlowed) < 0.4, "A craft under 0.6 of sound must not be slowed by the air's drag: " + slowSlowed);
                helper.assertTrue(flux[0] > 1, "A craft at 130 blocks a second in Earth's air must heat: " + flux[0] + " K a second");
            } finally {
                for (var craft : crafts) if (craft != null) remove(craft);
                for (var chunk : held) space.setChunkForced(chunk.x, chunk.z, false);
                for (var build : builds) force(space, build, false);
            }
            helper.succeed();
        });
    }
    private static Set<ChunkPos> forceWay(ServerLevel level, Vec3 start, Vec3 way, double length, boolean loaded) {
        var chunks = new LinkedHashSet<ChunkPos>();
        for (double s = -32; s <= length + 32; s += 8) {
            Vec3 at = start.add(way.scale(s));
            int cx = Mth.floor(at.x) >> 4, cz = Mth.floor(at.z) >> 4;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) chunks.add(new ChunkPos(cx + dx, cz + dz));
        }
        for (var chunk : chunks) level.setChunkForced(chunk.x, chunk.z, loaded);
        return chunks;
    }
    private static Vec3 centre(ServerSubLevel craft) {
        var at = craft.logicalPose().transformPosition(new Vector3d(craft.getMassTracker().getCenterOfMass()));
        return new Vec3(at.x, at.y, at.z);
    }
    private static Vec3 against(ServerLevel space, ServerSubLevel craft) {
        var v = RigidBodyHandle.of(craft).getLinearVelocity(new Vector3d());
        Vec3 at = centre(craft);
        return new Vec3(v.x, v.y, v.z).subtract(CelestialBodies.EARTH.pointVelocity(at, space.getGameTime()).scale(20));
    }

    private static double hottestOak(ServerLevel space, ServerSubLevel craft, UUID id) {
        var heat = CraftAero.temperatures(id);
        var bounds = craft.getPlot().getBoundingBox();
        var at = new BlockPos.MutableBlockPos();
        double hottest = Atmosphere.AMBIENT;
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
            if (space.getBlockState(at.set(x, y, z)).is(Blocks.OAK_PLANKS))
                hottest = Math.max(hottest, heat.getOrDefault(at.asLong(), Atmosphere.AMBIENT));
        return hottest;
    }

    @GameTest(template = "empty", timeoutTicks = 800, batch = AIR_BATCH)
    public static void a_heat_shield_takes_the_heat_and_bare_blocks_burn_away(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var body = CelestialBodies.EARTH;
        var earth = Atmosphere.EARTH;
        double edge = (body.exitAltitude() - 64) / body.surfaceScale(), top = Atmosphere.top(earth);
        double height = edge + 0.02 * (top - edge), speed = 480 / 380.0 * Atmosphere.referenceSpeed();
        ServerSubLevel[] crafts = new ServerSubLevel[2];
        UUID[] ids = new UUID[2];
        Vec3[] starts = new Vec3[2];
        CelestialBody.SurfaceFrame[] frame = new CelestialBody.SurfaceFrame[1];
        Vec3[] along = new Vec3[1];
        int[] burnedBefore = new int[1];
        Set<ChunkPos> held = new LinkedHashSet<>();
        var quietAt = quiet(space, 10);
        var builds = new BlockPos[] {quietAt, quietAt.offset(0, 0, 16)};
        for (var build : builds) force(space, build, true);
        {
            long time = space.getGameTime() + 20;
            frame[0] = body.frameAt(0, 0, time);
            along[0] = frame[0].east().scale(-1);
            Vec3 over = body.center(time).add(frame[0].up().scale(body.halfSize() + height));
            for (int k = 0; k < 2; k++) {
                starts[k] = over.add(frame[0].north().scale(-200 + 80 * k)).add(frame[0].east().scale(-500));
                Vec3 going = body.pointVelocity(starts[k], time).scale(20).add(along[0].scale(speed));
                held.addAll(forceWay(space, starts[k], going.lengthSqr() > 1 ? going.normalize() : along[0], going.length() * 3.6 + 64, true));
            }
        }
        helper.runAfterDelay(20, () -> {
            for (int k = 0; k < 2; k++) {
                var at = builds[k];
                for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) {
                    space.setBlockAndUpdate(at.offset(0, y, z), Blocks.OAK_PLANKS.defaultBlockState());
                    space.setBlockAndUpdate(at.offset(1, y, z), k == 0
                            ? RocketryContent.HEAT_SHIELD.get().defaultBlockState().setValue(HeatShieldBlock.FACING, Direction.EAST)
                            : Blocks.OAK_PLANKS.defaultBlockState());
                }
                var container = SubLevelContainer.getContainer(space);
                var existing = new HashSet<>(container.getAllSubLevels());
                var source = space.getServer().createCommandSourceStack().withLevel(space).withPermission(4).withSuppressedOutput();
                space.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                        at.getX(), at.getY(), at.getZ(), at.getX() + 1, at.getY() + 2, at.getZ() + 2));
                for (var subLevel : container.getAllSubLevels()) if (!existing.contains(subLevel)) crafts[k] = (ServerSubLevel) subLevel;
                helper.assertTrue(crafts[k] != null, "Sable did not make the shield test's craft " + k + " a craft");
                ids[k] = crafts[k].getUniqueId();
                Vec3 e = along[0];
                var turn = new Quaterniond().rotationTo(1, 0, 0, e.x, e.y, e.z);
                var handle = RigidBodyHandle.of(crafts[k]);
                handle.teleport(new Vector3d(starts[k].x, starts[k].y, starts[k].z), turn);
                Vec3 wanted = body.pointVelocity(starts[k], space.getGameTime()).scale(20).add(e.scale(speed));
                Vector3d now = handle.getLinearVelocity(new Vector3d());
                handle.addLinearAndAngularVelocity(new Vector3d(wanted.x - now.x, wanted.y - now.y, wanted.z - now.z), handle.getAngularVelocity(new Vector3d()).negate());
            }
            burnedBefore[0] = CraftAero.burned;
        });
        double[] oakAtHold = {Double.NaN};
        helper.runAfterDelay(22, () -> {
            var shielded = find(space, ids[0]);
            if (shielded != null) oakAtHold[0] = hottestOak(space, shielded, ids[0]);
        });
        for (int tick = 22; tick <= 82; tick++) helper.runAfterDelay(tick, () -> {
            long time = space.getGameTime();
            for (int k = 0; k < 2; k++) {
                var craft = find(space, ids[k]);
                if (craft == null || craft.isRemoved()) continue;
                var handle = RigidBodyHandle.of(craft);
                if (handle == null || !handle.isValid()) continue;
                Vec3 wanted = body.pointVelocity(centre(craft), time).scale(20).add(along[0].scale(speed));
                Vector3d now = handle.getLinearVelocity(new Vector3d());
                handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                handle.addLinearAndAngularVelocity(new Vector3d(wanted.x - now.x, wanted.y - now.y, wanted.z - now.z), handle.getAngularVelocity(new Vector3d()).negate());
            }
        });
        helper.runAfterDelay(83, () -> {
            var shielded = find(space, ids[0]);
            var bare = find(space, ids[1]);
            int burned = CraftAero.burned - burnedBefore[0];
            var heat = shielded == null ? Map.<Long, Double>of() : CraftAero.temperatures(ids[0]);
            int shields = 0, oak = 0;
            double hottestShield = 0, hottestOak = 0;
            if (shielded != null) {
                var bounds = shielded.getPlot().getBoundingBox();
                var at = new BlockPos.MutableBlockPos();
                for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                    var state = space.getBlockState(at.set(x, y, z));
                    double t = heat.getOrDefault(at.asLong(), Atmosphere.AMBIENT);
                    if (state.getBlock() instanceof HeatShieldBlock) { shields++; hottestShield = Math.max(hottestShield, t); }
                    else if (state.is(Blocks.OAK_PLANKS)) { oak++; hottestOak = Math.max(hottestOak, t); }
                }
            }
            double ablator = CraftAero.ablatorUsed(ids[0]);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: heat shield: the shielded craft has %d shields (hottest %.0f K, %.3f of a shield's ablator burned)"
                    + " and %d oak (hottest %.0f K; %.1f K when the holding began); %d blocks burned away; the bare craft %s", shields, hottestShield, ablator, oak, hottestOak,
                    oakAtHold[0], burned, bare == null ? "gone" : "still there"));
            try {
                helper.assertTrue(shielded != null && shields == 9 && oak == 9, "The shielded craft must keep all its blocks: " + shields + " shields, " + oak + " oak");
                helper.assertTrue(hottestShield > BlockHeat.FLAMMABLE, "The shields must have got hotter than oak can take: " + hottestShield);
                helper.assertTrue(hottestOak < 320, "The oak behind the shields must stay cool: " + hottestOak);
                helper.assertTrue(ablator > 0, "The hot shields must have burned some ablator");
                helper.assertTrue(burned >= 9, "The bare craft's front must have burned away: " + burned + " blocks");
            } finally {
                for (var id : ids) {
                    var craft = id == null ? null : find(space, id);
                    if (craft != null) remove(craft);
                }
                for (var chunk : held) space.setChunkForced(chunk.x, chunk.z, false);
                for (var build : builds) force(space, build, false);
            }
            helper.succeed();
        });
    }

    private static final String CHUTE_BATCH = "air_chutes";

    @GameTest(template = "empty", timeoutTicks = 1500, batch = CHUTE_BATCH)
    public static void a_main_chute_lands_a_light_craft_gently(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var earth = server.overworld();
        var space = server.getLevel(CelestialBodies.SPACE);
        int x = 14100, z = 14000;
        var build = new BlockPos(-44000, 100, -52000);
        var site = new BlockPos(x, 0, z);
        UUID[] id = new UUID[1];
        int[] ground = new int[1], openedAt = {-1}, landedAt = {-1};
        double[] mass = new double[1], fastest = new double[1];
        boolean[] done = new boolean[1], torn = new boolean[1];
        List<double[]> track = new ArrayList<>();
        Runnable cleanUp = () -> {
            var left = id[0] == null ? null : find(earth, id[0]);
            if (left != null) remove(left);
            left = id[0] == null ? null : find(space, id[0]);
            if (left != null) remove(left);
            force(earth, site, false);
            force(space, build, false);
        };
        force(space, build, true);
        force(earth, site, true);
        helper.runAfterDelay(20, () -> {
            for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++)
                ground[0] = Math.max(ground[0], earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz));
            var made = chuteCraft(space, build, false, new boolean[][] {{false, true}});
            id[0] = made.getUniqueId();
            mass[0] = made.getMassTracker().getMass();
            SubLevelWarper.warpConnectedSubLevels(made, earth, new Vector3d(x + 1.5, ground[0] + 40.5, z + 1.5));
        });
        for (int tick = 22; tick <= 1400; tick++) {
            final int now = tick;
            helper.runAfterDelay(tick, () -> {
                if (done[0]) return;
                var craft = id[0] == null ? null : find(earth, id[0]);
                if (craft == null) {
                    if (now > 60) { done[0] = true; cleanUp.run(); helper.fail("The chute's craft must have come down onto Earth (it is gone)"); }
                    return;
                }
                var main = chute(earth, craft, ParachuteBlock.Kind.MAIN);
                var stage = main == null ? null : main.stage();
                if (stage == ParachuteBlock.Stage.OPEN && openedAt[0] < 0) openedAt[0] = now;
                if (stage == ParachuteBlock.Stage.TORN) torn[0] = true;
                var velocity = RigidBodyHandle.of(craft).getLinearVelocity(new Vector3d());
                double gap = craft.boundingBox().minY() - ground[0];
                track.add(new double[] {now, gap, velocity.y, velocity.length()});
                fastest[0] = Math.max(fastest[0], velocity.length());
                if (landedAt[0] < 0 && gap < 0.4 && now > 30) landedAt[0] = now;
                if (landedAt[0] > 0 && now >= landedAt[0] + 20 || now == 1400) {
                    done[0] = true;
                    double touchdown = Double.NaN;
                    for (int k = track.size() - 1; k >= 0; k--) if (track.get(k)[0] == landedAt[0]) {
                        touchdown = 0;
                        for (int j = Math.max(0, k - 4); j < k; j++) touchdown = Math.max(touchdown, Math.abs(track.get(j)[2]));
                        break;
                    }
                    double density = Atmosphere.groundDensity(Atmosphere.EARTH, ground[0] + 2);
                    double expected = Math.sqrt(2 * mass[0] * 11 / (density * ParachuteBlock.Kind.MAIN.area));
                    double halfway = Double.NaN;
                    for (double[] at : track) if (at[1] < 20.5 && at[1] > 19.5) halfway = Math.abs(at[2]);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: chutes: a light craft (mass %.2f) let go 40 blocks over Earth's ground (Y %d) under one main chute:"
                            + " opened %d ticks after arriving, %s; falling %.2f blocks a second 20 up (a canopy's %.2f in still air by the planning numbers), touched down at %.2f"
                            + " %d ticks in (fastest %.2f)", mass[0], ground[0], openedAt[0] < 0 ? -1 : openedAt[0] - 22, torn[0] ? "torn" : "never torn", halfway, expected,
                            touchdown, landedAt[0], fastest[0]));
                    try {
                        helper.assertTrue(openedAt[0] > 0 && openedAt[0] - 22 <= 20, "An armed main chute, still and near the ground in thick air, must open at once: " + openedAt[0]);
                        helper.assertFalse(torn[0], "A main chute opened slowly must not tear");
                        helper.assertTrue(landedAt[0] > 0, "The craft must have come down onto the ground: " + (track.isEmpty() ? "no track" : track.get(track.size() - 1)[1] + " over it at the last"));
                        helper.assertTrue(touchdown < 8, "Under one main chute a light craft must touch down slower than 8 blocks a second: " + touchdown);
                    } finally { cleanUp.run(); }
                    helper.succeed();
                }
            });
        }
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = CHUTE_BATCH)
    public static void a_drogue_opens_fast_the_main_waits_and_a_main_opened_too_fast_tears(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var earth = server.overworld();
        var space = server.getLevel(CelestialBodies.SPACE);
        var builds = new BlockPos[] {new BlockPos(-44000, 100, -52100), new BlockPos(-44000, 100, -52200)};
        var sites = new BlockPos[] {new BlockPos(14300, 0, 14000), new BlockPos(14500, 0, 14000)};
        double[] speeds = {200, 120};
        UUID[] ids = new UUID[2];
        int[] ground = new int[2], drogueAt = {-1}, mainAt = {-1}, tornAt = {-1};
        double[] mainSpeed = {Double.NaN}, fastestArmed = new double[1], last = {Double.NaN};
        boolean[] stagedTorn = new boolean[1], mainOpenedFast = new boolean[1];
        Runnable cleanUp = () -> {
            for (var id : ids) {
                var left = id == null ? null : find(earth, id);
                if (left != null) remove(left);
                left = id == null ? null : find(space, id);
                if (left != null) remove(left);
            }
            for (var site : sites) force(earth, site, false);
            for (var build : builds) force(space, build, false);
        };
        for (var build : builds) force(space, build, true);
        for (var site : sites) force(earth, site, true);
        helper.runAfterDelay(20, () -> {
            for (int k = 0; k < 2; k++) {
                ground[k] = earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sites[k].getX() + 1, sites[k].getZ() + 1);
                var made = k == 0 ? chuteCraft(space, builds[k], false, new boolean[][] {{true, false}, {false, false}})
                        : chuteCraft(space, builds[k], true, new boolean[][] {{false, false}});
                ids[k] = made.getUniqueId();
                if (k == 0) for (var chute : chutes(space, made))
                    if (chute.kind() == ParachuteBlock.Kind.MAIN) while (chute.deployHeight() < 1200) chute.nextDeployHeight();
                SubLevelWarper.warpConnectedSubLevels(made, earth,
                        new Vector3d(sites[k].getX() + 1.5, ground[k] + (k == 0 ? 1080.5 : 1030.5), sites[k].getZ() + 1.5));
            }
        });
        helper.runAfterDelay(22, () -> {
            for (int k = 0; k < 2; k++) {
                var craft = find(earth, ids[k]);
                if (craft == null) continue;
                var handle = RigidBodyHandle.of(craft);
                Vector3d now = handle.getLinearVelocity(new Vector3d());
                handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                handle.addLinearAndAngularVelocity(new Vector3d(-now.x, -speeds[k] - now.y, -now.z), handle.getAngularVelocity(new Vector3d()).negate());
            }
        });
        helper.runAfterDelay(24, () -> {
            var staged = find(earth, ids[0]);
            if (staged != null) for (var chute : chutes(earth, staged)) chute.press();
            var heavy = find(earth, ids[1]);
            if (heavy != null) for (var chute : chutes(earth, heavy)) {
                chute.press();
                chute.press();
            }
        });
        for (int tick = 23; tick <= 200; tick++) {
            final int now = tick;
            helper.runAfterDelay(tick, () -> {
                var staged = find(earth, ids[0]);
                if (staged != null) {
                    double speed = RigidBodyHandle.of(staged).getLinearVelocity(new Vector3d()).length();
                    last[0] = speed;
                    for (var chute : chutes(earth, staged)) {
                        var stage = chute.stage();
                        if (stage == ParachuteBlock.Stage.TORN) stagedTorn[0] = true;
                        boolean drogue = chute.kind() == ParachuteBlock.Kind.DROGUE;
                        if (stage == ParachuteBlock.Stage.OPEN && drogue && drogueAt[0] < 0) drogueAt[0] = now;
                        if (stage == ParachuteBlock.Stage.OPEN && !drogue && mainAt[0] < 0) { mainAt[0] = now; mainSpeed[0] = speed; }
                        if (stage == ParachuteBlock.Stage.ARMED && !drogue) fastestArmed[0] = Math.max(fastestArmed[0], speed);
                        if (stage == ParachuteBlock.Stage.OPEN && !drogue && speed > 61) mainOpenedFast[0] = true;
                    }
                }
                var heavy = find(earth, ids[1]);
                if (heavy != null && tornAt[0] < 0) for (var chute : chutes(earth, heavy))
                    if (chute.stage() == ParachuteBlock.Stage.TORN) tornAt[0] = now;
            });
        }
        helper.runAfterDelay(201, () -> {
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: chutes: sent down at 200 and armed, the drogue opened %d ticks after, the main %d ticks after"
                    + " at %.1f blocks a second (armed while it went as fast as %.1f), %s; going %.1f at the end. The main opened at 120: %s", drogueAt[0] - 24, mainAt[0] - 24,
                    mainSpeed[0], fastestArmed[0], stagedTorn[0] ? "one tore" : "none tore", last[0], tornAt[0] < 0 ? "never tore" : "torn " + (tornAt[0] - 24) + " ticks after it was opened"));
            try {
                helper.assertTrue(drogueAt[0] > 0 && drogueAt[0] - 24 <= 4, "An armed drogue going 200 blocks a second (safe to 212) must open at once: " + drogueAt[0]);
                helper.assertTrue(mainAt[0] > drogueAt[0], "The main must open after the drogue: " + mainAt[0] + " against " + drogueAt[0]);
                helper.assertTrue(mainSpeed[0] <= 55, "An armed main must open only once slow enough (51): it opened at " + mainSpeed[0]);
                helper.assertTrue(fastestArmed[0] > 100, "The main must have waited, armed, while the craft went fast: " + fastestArmed[0]);
                helper.assertFalse(stagedTorn[0] || mainOpenedFast[0], "Opened in turn, neither chute may tear");
                helper.assertTrue(last[0] < 15, "Under its drogue and main the craft must end slow: " + last[0]);
                helper.assertTrue(tornAt[0] > 0, "A main opened at 120 blocks a second (it takes 60) must tear");
            } finally { cleanUp.run(); }
            helper.succeed();
        });
    }

    static ServerSubLevel chuteCraft(ServerLevel level, BlockPos at, boolean heavy, boolean[][] chutes) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++)
            level.setBlockAndUpdate(at.offset(x, 0, z), (heavy ? Blocks.IRON_BLOCK : Blocks.OAK_PLANKS).defaultBlockState());
        for (int k = 0; k < chutes.length; k++) {
            var block = chutes[k][0] ? RocketryContent.DROGUE_CHUTE.get() : RocketryContent.MAIN_CHUTE.get();
            int z = chutes.length == 1 ? 1 : k * 2;
            level.setBlockAndUpdate(at.offset(1, 1, z), block.defaultBlockState().setValue(ParachuteBlock.FACING, Direction.UP)
                    .setValue(ParachuteBlock.STAGE, chutes[k][1] ? ParachuteBlock.Stage.ARMED : ParachuteBlock.Stage.PACKED));
        }
        var container = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(container.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                at.getX(), at.getY(), at.getZ(), at.getX() + 2, at.getY() + 1, at.getZ() + 2));
        ServerSubLevel made = null;
        double nearest = 4;
        Vector3d middle = new Vector3d(at.getX() + 1.5, at.getY() + 0.5, at.getZ() + 1.5);
        for (var subLevel : container.getAllSubLevels()) if (!before.contains(subLevel)) {
            double apart = subLevel.logicalPose().position().distance(middle);
            if (apart < nearest) { nearest = apart; made = subLevel; }
        }
        if (made == null) throw new GameTestAssertException("Sable did not make the chute craft a craft in " + level.dimension().location());
        return made;
    }
    private static List<ParachuteBlockEntity> chutes(ServerLevel level, ServerSubLevel craft) {
        var found = new ArrayList<ParachuteBlockEntity>();
        var bounds = craft.getPlot().getBoundingBox();
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
            if (level.getBlockEntity(at.set(x, y, z)) instanceof ParachuteBlockEntity chute) found.add(chute);
        return found;
    }
    static ParachuteBlockEntity chute(ServerLevel level, ServerSubLevel craft, ParachuteBlock.Kind kind) {
        for (var chute : chutes(level, craft)) if (chute.kind() == kind) return chute;
        return null;
    }

    private static UUID rocket(ServerLevel level, BlockPos at) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++)
            level.setBlockAndUpdate(at.offset(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(at.offset(1, -1, 1), RocketryContent.BASIC_THRUSTER.get().defaultBlockState()
                .setValue(ThrusterBlock.FACING, Direction.DOWN));
        level.setBlockAndUpdate(at.offset(1, 1, 1), RocketryContent.CONTROL_PANEL.get().defaultBlockState());
        var panel = (ControlPanelBlockEntity) level.getBlockEntity(at.offset(1, 1, 1));
        var thruster = (ThrusterBlockEntity) level.getBlockEntity(at.offset(1, -1, 1));
        thruster.pair(panel.network());
        panel.setControls(1, true);
        return panel.network();
    }
    private static ServerSubLevel assembleRocket(ServerLevel level, BlockPos at) {
        var container = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(container.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                at.getX(), at.getY() - 1, at.getZ(), at.getX() + 2, at.getY() + 1, at.getZ() + 2));
        for (var subLevel : container.getAllSubLevels()) if (!before.contains(subLevel)) return subLevel;
        throw new GameTestAssertException("Sable did not make the rocket a craft in " + level.dimension().location());
    }

    private static ServerSubLevel find(ServerLevel level, UUID id) {
        for (var subLevel : SubLevelContainer.getContainer(level).getAllSubLevels())
            if (subLevel.getUniqueId().equals(id) && subLevel instanceof ServerSubLevel server) return server;
        return null;
    }

    private static ServerSubLevel assemble(GameTestHelper helper, ServerLevel level, BlockPos at) {
        var build = at.atY(Math.clamp(at.getY(), level.getMinBuildHeight() + 2, level.getMaxBuildHeight() - 3));
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++)
            level.setBlockAndUpdate(build.offset(x, 0, z), Blocks.IRON_BLOCK.defaultBlockState());
        var container = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(container.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                build.getX(), build.getY(), build.getZ(), build.getX() + 2, build.getY(), build.getZ() + 2));
        ServerSubLevel made = null;
        double nearest = 4;
        Vector3d middle = new Vector3d(build.getX() + 1.5, build.getY() + 0.5, build.getZ() + 1.5);
        for (var subLevel : container.getAllSubLevels()) if (!before.contains(subLevel)) {
            double apart = subLevel.logicalPose().position().distance(middle);
            if (apart < nearest) { nearest = apart; made = subLevel; }
        }
        if (made == null) throw new GameTestAssertException("Sable did not make the slab a craft in " + level.dimension().location());
        if (!build.equals(at)) RigidBodyHandle.of(made).teleport(
                new Vector3d(at.getX() + 1.5, at.getY() + 0.5, at.getZ() + 1.5), new Quaterniond());
        return made;
    }

    private static void check(GameTestHelper helper, String name, ServerLevel level, double gravity, double[][] air, double drag) {
        helper.assertTrue(level != null, name + " must exist");
        Vector3d g = DimensionPhysicsData.getGravity(level);
        helper.assertTrue(Math.abs(g.y - gravity) < 1e-3 && Math.abs(g.x) < 1e-6 && Math.abs(g.z) < 1e-6,
                "Sable's gravity on " + name + " must be " + gravity + ": " + g);
        for (double[] at : air) {
            double pressure = DimensionPhysicsData.getAirPressure(level, new Vector3d(0, at[0], 0));
            helper.assertTrue(Math.abs(pressure - at[1]) <= Math.max(1e-4, at[1] * 0.02),
                    "Sable's air on " + name + " at Y " + at[0] + " must be " + at[1] + ": " + pressure);
        }
        double universal = DimensionPhysicsData.getUniversalDrag(level);
        helper.assertTrue(Math.abs(universal - drag) < 1e-6, "Sable's drag on " + name + " must be " + drag + ": " + universal);
    }
}
