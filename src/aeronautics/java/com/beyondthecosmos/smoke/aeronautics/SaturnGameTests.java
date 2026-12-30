package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.Crush;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.GiantWorld;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterOrbit;
import com.beyondthecosmos.space.JupiterWorld;
import com.beyondthecosmos.space.SaturnOrbit;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceSlots;
import com.beyondthecosmos.space.sable.CraftCrossing;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

/** Saturn, with real crafts in its own slot of space and in its own world of cloud. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SaturnGameTests {
    private static final String BATCH = "saturn";

    private static BlockPos beside(int along) {
        var saturn = CelestialBodies.SATURN;
        return BlockPos.containing(SpaceFrame.SATURN.middle().add(saturn.halfSize() * 1.9, 150, along));
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = BATCH)
    public static void a_craft_by_saturn_falls_toward_it(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var saturn = CelestialBodies.SATURN;
        var slot = SpaceFrame.SATURN;
        long begun = space.getGameTime();
        double over = 1.2 * Atmosphere.top(Atmosphere.SATURN);
        Vec3 local = slot.middle().add(saturn.toSpaceDirection(new Vec3(1, 0, 0), begun).scale(saturn.halfSize() + over));
        double height = saturn.distanceToSurface(slot.toTrue(local, begun), begun);
        helper.assertTrue(height > 0.95 * over && Atmosphere.at(CelestialBodies.SPACE, local, begun) == null,
                "The craft by Saturn must be left some " + Math.round(over) + " blocks over its cloud tops, above its air: " + height);
        BlockPos built = beside(0);
        JupiterGameTests.force(space, built, true);
        JupiterGameTests.force(space, BlockPos.containing(local), true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        long[] from = new long[1];
        double[] pull = new double[1];
        helper.runAfterDelay(20, () -> {
            long time = space.getGameTime();
            helper.assertTrue(saturn.distanceToSurface(slot.toTrue(Vec3.atCenterOf(built), time), time) > Atmosphere.top(Atmosphere.SATURN) + 5000,
                    "The craft must be built well outside Saturn and its air: " + saturn.distanceToSurface(slot.toTrue(Vec3.atCenterOf(built), time), time));
            craft[0] = JupiterGameTests.assemble(helper, space, built, Blocks.IRON_BLOCK.defaultBlockState());
            JupiterGameTests.hold(craft[0], local);
            from[0] = time;
            Vec3 place = slot.toTrue(local, time);
            double apart = place.distanceTo(saturn.center(time));
            pull[0] = Gravity.mu(saturn) / (apart * apart);
            var ruler = Gravity.ruler(place, time);
            helper.assertTrue(ruler.body() == saturn, "By Saturn its pull must rule: " + ruler.name());
        });
        helper.runAfterDelay(60, () -> {
            try {
                helper.assertTrue(!craft[0].isRemoved(), "The craft by Saturn must still be in space");
                long time = space.getGameTime();
                Vec3 velocity = JupiterGameTests.velocity(craft[0]), toward = slot.middle().subtract(JupiterGameTests.centre(craft[0])).normalize();
                double seconds = (time - from[0]) / 20.0, falling = velocity.dot(toward), off = velocity.subtract(toward.scale(falling)).length();
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft a fifth over Saturn's air (%.0f over the face below it) falls toward it at %.2f blocks a second after %.1f s (its pull there times that, %.2f), %.3f any other way",
                        height, falling, seconds, pull[0] * seconds, off));
                helper.assertTrue(Math.abs(falling - pull[0] * seconds) < 0.1 * pull[0] * seconds, "By Saturn a craft must fall toward it at its pull: " + falling + " against " + pull[0] * seconds);
                helper.assertTrue(off < 0.1, "By Saturn a craft must fall straight toward its middle: " + off + " blocks a second off");
            } finally {
                JupiterGameTests.remove(craft[0]);
                JupiterGameTests.force(space, built, false);
                JupiterGameTests.force(space, BlockPos.containing(local), false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = BATCH)
    public static void a_craft_in_orbit_round_saturn_goes_round_it_in_its_rings_plane(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var saturn = CelestialBodies.SATURN;
        var slot = SpaceFrame.SATURN;
        double out = 1.148 * saturn.halfSize(), speed = Math.sqrt(Gravity.mu(saturn) / out);
        long begun = space.getGameTime();
        Vec3 outward = saturn.toSpaceDirection(new Vec3(-1, 0, 0), begun).normalize(), way = saturn.spinAxis().cross(outward).normalize();
        Vec3 local = slot.middle().add(outward.scale(out));
        double height = saturn.distanceToSurface(slot.toTrue(local, begun), begun);
        helper.assertTrue(height > 0.1 * saturn.halfSize() && Atmosphere.at(CelestialBodies.SPACE, local, begun) == null,
                "The craft round Saturn must start some " + Math.round(out - saturn.halfSize()) + " blocks over its cloud tops, above its air: " + height);
        BlockPos built = beside(4000);
        JupiterGameTests.force(space, built, true);
        Set<ChunkPos> held = new LinkedHashSet<>();
        for (double s = -64; s <= speed * 2.6 + 64; s += 8) {
            Vec3 on = local.add(way.scale(s));
            int cx = Mth.floor(on.x) >> 4, cz = Mth.floor(on.z) >> 4;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) held.add(new ChunkPos(cx + dx, cz + dz));
        }
        for (var chunk : held) space.setChunkForced(chunk.x, chunk.z, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        long[] from = new long[1];
        Vec3[] start = new Vec3[1];
        helper.runAfterDelay(20, () -> {
            craft[0] = JupiterGameTests.assemble(helper, space, built, Blocks.IRON_BLOCK.defaultBlockState());
            JupiterGameTests.hold(craft[0], local);
            RigidBodyHandle.of(craft[0]).addLinearAndAngularVelocity(new Vector3d(way.x * speed, way.y * speed, way.z * speed), new Vector3d());
            from[0] = space.getGameTime();
            start[0] = local.subtract(slot.middle());
        });
        helper.runAfterDelay(60, () -> {
            try {
                helper.assertTrue(!craft[0].isRemoved(), "The craft in orbit round Saturn must still be in space");
                double seconds = (space.getGameTime() - from[0]) / 20.0;
                Vec3 now = JupiterGameTests.centre(craft[0]).subtract(slot.middle());
                double apart = now.length(), going = JupiterGameTests.velocity(craft[0]).length();
                double round = Math.acos(Mth.clamp(now.normalize().dot(start[0].normalize()), -1, 1)), expected = speed * seconds / out;
                double offPlane = Math.abs(now.dot(saturn.spinAxis()));
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft in orbit round Saturn: after %.1f s %.0f blocks from its middle (set %.0f, %.0f over the face below it), going %.1f blocks a second (set %.1f), %.5f radians round (%.5f at that speed), %.1f blocks off its rings' plane",
                        seconds, apart, start[0].length(), height, going, speed, round, expected, offPlane));
                helper.assertTrue(Math.abs(apart - start[0].length()) < 0.002 * out, "A round orbit of Saturn must keep its height: " + apart + " against " + start[0].length());
                helper.assertTrue(Math.abs(going - speed) < 0.005 * speed, "A round orbit of Saturn must keep its speed: " + going + " against " + speed);
                helper.assertTrue(Math.abs(round - expected) < 0.05 * expected, "A craft in orbit round Saturn must go round it as fast as it goes: " + round + " against " + expected);
                helper.assertTrue(offPlane < 200, "An orbit begun in the plane of Saturn's rings must stay in it: " + offPlane + " blocks off");
            } finally {
                JupiterGameTests.remove(craft[0]);
                JupiterGameTests.force(space, built, false);
                for (var chunk : held) space.setChunkForced(chunk.x, chunk.z, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void saturns_air_goes_round_with_it_and_heats_less_than_jupiters(GameTestHelper helper) {
        long time = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE).getGameTime();
        var saturn = CelestialBodies.SATURN;
        var slot = SpaceFrame.SATURN;
        double top = Atmosphere.top(Atmosphere.SATURN);
        Vec3 out = saturn.toSpaceDirection(new Vec3(1, 0, 0), time);
        Vec3 low = slot.middle().add(out.scale(saturn.halfSize() + 2000)), high = slot.middle().add(out.scale(saturn.halfSize() + 0.6 * top)),
                over = slot.middle().add(out.scale(saturn.halfSize() + 1.05 * top));
        var lowAir = Atmosphere.at(CelestialBodies.SPACE, low, time);
        var highAir = Atmosphere.at(CelestialBodies.SPACE, high, time);
        helper.assertTrue(lowAir != null && highAir != null && lowAir.kind() == Atmosphere.SATURN, "Saturn must have air over its cloud tops");
        helper.assertTrue(Atmosphere.at(CelestialBodies.SPACE, over, time) == null, "Saturn's air must end at its top, " + top + " blocks over its cloud tops");
        helper.assertTrue(lowAir.density() > 5 * highAir.density(), "Saturn's air must thicken toward its cloud tops: " + lowAir.density() + " against " + highAir.density());
        double wind = lowAir.wind().length(), outward = Math.abs(lowAir.wind().normalize().dot(out));
        double flux = Atmosphere.heat(lowAir, 2000), earths = Atmosphere.heat(new Atmosphere.Air(Atmosphere.EARTH, lowAir.density(), Vec3.ZERO, false), 2000),
                jupiters = Atmosphere.heat(new Atmosphere.Air(Atmosphere.JUPITER, lowAir.density(), Vec3.ZERO, false), 2000);
        double saturnOrbit = Math.sqrt(Gravity.mu(saturn) / (saturn.halfSize() + top)) - 2 * Math.PI * (saturn.halfSize() + top) / (CelestialBodies.SATURN_DAY / 20.0);
        var jupiter = CelestialBodies.JUPITER;
        double jupiterTop = Atmosphere.top(Atmosphere.JUPITER);
        double jupiterOrbit = Math.sqrt(Gravity.mu(jupiter) / (jupiter.halfSize() + jupiterTop)) - 2 * Math.PI * (jupiter.halfSize() + jupiterTop) / (CelestialBodies.JUPITER_DAY / 20.0);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Saturn's air: top %.0f blocks over its cloud tops; density %.5f at 2,000 up, %.6f six tenths of the way up; it goes round at %.0f blocks a second there; at 2,000 blocks a second it heats %.0f K a second where Earth's as thick would %.0f and Jupiter's %.0f; a low orbit goes %.0f against its air, Jupiter's %.0f against Jupiter's",
                top, lowAir.density(), highAir.density(), wind, flux, earths, jupiters, saturnOrbit, jupiterOrbit));
        helper.assertTrue(wind > 700 && wind < 790 && outward < 0.1, "Saturn's air must go round with it at some 740 blocks a second at its equator: " + wind + " (" + outward + " of it outward)");
        helper.assertTrue(Math.abs(flux / earths - 0.36) < 0.01, "Saturn's air must heat 0.36 as much as Earth's: " + flux / earths);
        double same = flux / jupiters * Math.pow(saturnOrbit / jupiterOrbit, 3);
        helper.assertTrue(Math.abs(same - 1) < 0.1, "Coming down from a low orbit Saturn's air must heat as Jupiter's does from one of its own: " + same + " of it");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void saturn_has_its_orbit_its_reach_its_slot_and_its_seasons(GameTestHelper helper) {
        long time = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE).getGameTime();
        var saturn = CelestialBodies.SATURN;
        var jupiter = CelestialBodies.JUPITER;
        double au = CelestialBodies.sunDistance(), least = Double.MAX_VALUE, most = 0, nearestJupiter = Double.MAX_VALUE;
        long year = SaturnOrbit.saturnYear();
        double nearestAt = time;
        for (int i = 0; i < 24_000; i++) {
            double then = time + JupiterOrbit.jupiterYear() * 60.0 * i / 24_000;
            double fromSun = saturn.center(then).distanceTo(CelestialBodies.sunPosition(then)) / au;
            least = Math.min(least, fromSun);
            most = Math.max(most, fromSun);
            double apart = saturn.center(then).distanceTo(jupiter.center(then));
            if (apart < nearestJupiter) { nearestJupiter = apart; nearestAt = then; }
        }
        double far = Gravity.far(saturn, time), near = Gravity.near(saturn, time), titan = 20.27 * saturn.halfSize();
        double low = Math.sqrt(Gravity.mu(saturn) / saturn.halfSize()), top = CosmosConfig.CRAFT_TOP_SPEED.get();
        Vec3 axis = saturn.spinAxis();
        double sunHigh = Math.toDegrees(Math.asin(CelestialBodies.sunPosition(time).subtract(saturn.center(time)).normalize().dot(axis)));
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Saturn: %.2f to %.2f of Earth's distance from the Sun, its year %.0f hours; a low lap at %.0f blocks a second, leaving at %.0f; its pull reaches %.1f million blocks, alone within %.1f (Titan's orbit %.1f); nearest Jupiter %.1f million blocks (Jupiter's reach %.1f); the Sun %.1f degrees over its rings at game time %d",
                least, most, year / 72_000.0, low, low * Math.sqrt(2), far / 1.0E6, near / 1.0E6, titan / 1.0E6, nearestJupiter / 1.0E6, Gravity.far(jupiter, time) / 1.0E6, sunHigh, time));
        helper.assertTrue(least > 9.0 && least < 9.1 && most > 10.05 && most < 10.2, "Saturn stands 9.04 to 10.12 of Earth's distance from the Sun: " + least + " to " + most);
        helper.assertTrue(Math.abs(Gravity.surfaceGravity(saturn) / Gravity.surfaceGravity(CelestialBodies.EARTH) - 1.065 / CelestialBody.KSP_SCALE) < 1.0E-9,
                "Saturn pulls 1.065 g over 6.2 at its cloud tops in space");
        helper.assertTrue(low * Math.sqrt(2) < 0.95 * top, "Leaving Saturn's cloud tops must be slower than a craft's top speed in space: " + low * Math.sqrt(2));
        helper.assertTrue(near > titan + 2_000_000, "Saturn must pull alone well past Titan's orbit: " + near + " against " + titan);
        Vec3 between = saturn.center(nearestAt).add(jupiter.center(nearestAt).subtract(saturn.center(nearestAt)).normalize().scale(0.97 * far));
        var ruler = Gravity.ruler(between, nearestAt);
        helper.assertTrue(ruler.body() == saturn, "Within Saturn's reach Saturn rules, toward Jupiter at their nearest too: " + ruler.name()
                + " (" + between.distanceTo(jupiter.center(nearestAt)) / 1.0E6 + " million blocks from Jupiter)");
        helper.assertTrue(Gravity.ruler(saturn.center(time).add(1.03 * far, 0, 0), time).body() != saturn, "Past its reach Saturn does not rule");
        var slot = SpaceFrame.of(saturn);
        helper.assertTrue(slot == SpaceFrame.SATURN && slot.follows() == saturn, "Saturn has a slot of space of its own");
        for (var other : SpaceFrame.PLANETS) if (other != slot)
            helper.assertTrue(Math.abs(other.middle().x - slot.middle().x) >= other.reach() + slot.reach() || Math.abs(other.middle().z - slot.middle().z) >= other.reach() + slot.reach(),
                    "Saturn's square of space's dimension must not meet " + other.id() + "'s");
        helper.assertTrue(Math.abs(slot.middle().x) + slot.reach() < 30_000_000 && Math.abs(slot.middle().z) + slot.reach() < 30_000_000,
                "Saturn's square must lie inside the dimension's border");
        for (int region = 0; region < SpaceSlots.REGIONS.size(); region++) {
            Vec3 square = SpaceSlots.REGIONS.get(region);
            boolean meets = Math.abs(square.x - slot.middle().x) < SpaceSlots.REACH + slot.reach()
                    && Math.abs(square.z - slot.middle().z) < SpaceSlots.REACH + slot.reach();
            helper.assertTrue(!meets || !SpaceSlots.usable(region), "Deep space must open no square Saturn's covers: " + region);
        }
        helper.assertTrue(slot.middle().x > 0 && slot.middle().z < 0, "Saturn's square is in the corner past +X and -Z");
        Vec3 by = saturn.center(time).add(11_800_000, 0, 0), beyond = saturn.center(time).add(12_000_000, 0, 0);
        Vec3 local = slot.toLocal(by, time);
        helper.assertTrue(SpaceFrame.at(local) == slot && slot.toTrue(local, time).distanceTo(by) < 0.01, "A place by Saturn is in Saturn's slot, and comes back from it the same");
        helper.assertTrue(DeepSpace.home(by, time) == saturn && DeepSpace.home(beyond, time) == null, "Saturn's slot keeps what is within 11.9 million blocks of its middle");
        helper.assertTrue(Math.abs(Math.toDegrees(Math.acos(axis.y)) - 26.73) < 0.01, "Saturn's axis is tipped 26.73 degrees");
        if (time < 2_000_000) helper.assertTrue(sunHigh > 20, "In a new world the Sun stands well over Saturn's rings' north face: " + sunHigh);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void saturns_world_is_a_giants_world_with_its_own_air_and_pull(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var world = server.getLevel(CelestialBodies.SATURN_DIMENSION);
        helper.assertTrue(world != null, "Saturn must have a world of its own");
        var saturn = CelestialBodies.SATURN;
        long time = world.getGameTime();
        var dimension = CelestialBodies.SATURN_DIMENSION;
        helper.assertTrue(GiantWorld.of(dimension) == saturn && GiantWorld.is(dimension) && CelestialBodies.forSurface(dimension).orElse(null) == saturn, "Saturn's world is a gas giant's own world");
        helper.assertTrue(Math.abs(Crush.depth(dimension, new Vec3(0, JupiterWorld.CRUSH_FROM - 800, 0), time) - 800) < 1.0E-6, "Y -1,400 in Saturn's world must read 800 deep");
        helper.assertTrue(Crush.depth(dimension, new Vec3(0, 150, 0), time) < 0 && Crush.depth(dimension, new Vec3(0, -590, 0), time) < 0, "Saturn's upper decks, down to Y -600, must not crush");
        helper.assertTrue(Crush.most(dimension) == JupiterWorld.CRUSH_FROM - JupiterWorld.NOTHING_BELOW, "By the bottom of Saturn's world everything gives way");
        var slot = SpaceFrame.SATURN;
        Vec3 under = slot.middle().add(saturn.spinAxis().scale(saturn.halfSize() - 500));
        double deep = Crush.depth(CelestialBodies.SPACE, under, time);
        helper.assertTrue(Math.abs(deep - 500) < 1, "500 blocks under Saturn's cloud tops in space must read 500 deep: " + deep);
        helper.assertTrue(Math.abs(GiantWorld.pressure(saturn, 64) - 1) < 1.0E-9 && Math.abs(GiantWorld.pressure(saturn, -484) - 3.94) < 0.02 && Math.abs(GiantWorld.pressure(saturn, -2032) - 188.7) < 0.1
                && GiantWorld.pressure(saturn, 1024) == 0, "Saturn's air: a bar at Y 64, 3.9 at its second deck, 189 at the bottom, none at its edge of space");
        helper.assertTrue(GiantWorld.celsius(saturn, 64) < GiantWorld.celsius(CelestialBodies.JUPITER, 64), "Saturn's cloud tops are colder than Jupiter's");
        var gravity = DimensionPhysicsData.getGravity(world);
        helper.assertTrue(Math.abs(gravity.y + 11.715) < 1.0E-6, "Sable's pull in Saturn's world must be 1.065 g: " + gravity.y);
        for (double y : new double[] {-2032, -1500, -1040, -700, -420, -100, 64, 300, 600, 800, 1000}) {
            double sables = DimensionPhysicsData.getAirPressure(world, new Vector3d(0, y, 0));
            double own = GiantWorld.pressure(saturn, y);
            helper.assertTrue(Math.abs(sables - own) <= Math.max(0.01, own * 0.03), "Sable's air in Saturn at Y " + y + " must be the pressure its world has there, " + own + ": " + sables);
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Saturn's world: %.2f bar and %.0f C at Y 64, %.1f bar at its second deck, %.0f at its third, %.0f at the bottom; Sable's pull %.3f",
                GiantWorld.pressure(saturn, 64), GiantWorld.celsius(saturn, 64), GiantWorld.pressure(saturn, -484), GiantWorld.pressure(saturn, -1104), GiantWorld.pressure(saturn, -2032), gravity.y));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200, batch = BATCH)
    public static void a_craft_sinking_into_saturn_crosses_into_its_world_of_cloud(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        var world = server.getLevel(CelestialBodies.SATURN_DIMENSION);
        helper.assertTrue(world != null, "Saturn must have a world of its own");
        var saturn = CelestialBodies.SATURN;
        var slot = SpaceFrame.SATURN;
        Vec3 pole = saturn.spinAxis();
        Vec3 over = slot.middle().add(pole.scale(saturn.halfSize() + saturn.entryClearance() + 30));
        BlockPos built = beside(-4000);
        JupiterGameTests.force(space, built, true);
        JupiterGameTests.force(space, BlockPos.containing(over), true);
        UUID[] id = new UUID[1];
        boolean[] done = new boolean[1];
        helper.runAfterDelay(20, () -> {
            var craft = JupiterGameTests.assemble(helper, space, built, Blocks.IRON_BLOCK.defaultBlockState());
            id[0] = craft.getUniqueId();
            JupiterGameTests.hold(craft, over);
            RigidBodyHandle.of(craft).addLinearAndAngularVelocity(new Vector3d(-pole.x * 40, -pole.y * 40, -pole.z * 40), new Vector3d());
        });
        int last = 20 + CraftCrossing.HOLD_AT_MOST + 120;
        for (int tick = 22; tick <= last; tick++) helper.runAfterDelay(tick, () -> {
            if (done[0] || id[0] == null) return;
            var landed = JupiterGameTests.find(world, id[0]);
            if (landed == null || JupiterGameTests.find(space, id[0]) != null) return;
            done[0] = true;
            Vec3 at = JupiterGameTests.centre(landed);
            Vec3 expected = saturn.arrivalPosition(slot.toTrue(over, world.getGameTime()), 0, world.getGameTime());
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft sinking into Saturn arrived in its world at %.1f, %.1f, %.1f (the place below it there %.1f, %.1f), falling %.1f blocks a second, after waiting %d ticks for its chunks",
                    at.x, at.y, at.z, expected.x, expected.z, -JupiterGameTests.velocity(landed).y, CraftCrossing.lastCrossingWait));
            try {
                helper.assertTrue(at.y >= saturn.exitAltitude() - 90 && at.y <= saturn.exitAltitude() - 10, "The craft must come into Saturn's world where a player does: Y " + at.y);
                helper.assertTrue(Math.hypot(at.x - expected.x, at.z - expected.z) < 400, "The craft must come in over the place below it: " + at.x + ", " + at.z + " against " + expected.x + ", " + expected.z);
            } finally {
                JupiterGameTests.remove(landed);
                JupiterGameTests.force(space, built, false);
                JupiterGameTests.force(space, BlockPos.containing(over), false);
            }
            helper.succeed();
        });
        helper.runAfterDelay(last + 1, () -> {
            if (done[0]) return;
            var still = id[0] == null ? null : JupiterGameTests.find(space, id[0]);
            String where = still == null ? "gone from space" : String.format(Locale.ROOT, "still in space, %.1f blocks over the crossing",
                    saturn.distanceToSurface(slot.toTrue(JupiterGameTests.centre(still), space.getGameTime()), space.getGameTime()) - saturn.entryClearance());
            for (var level : new ServerLevel[] {space, world}) {
                var left = id[0] == null ? null : JupiterGameTests.find(level, id[0]);
                if (left != null) JupiterGameTests.remove(left);
            }
            JupiterGameTests.force(space, built, false);
            JupiterGameTests.force(space, BlockPos.containing(over), false);
            helper.fail("The craft sinking into Saturn never arrived in its world: " + where);
        });
    }

    private SaturnGameTests() {}
}
