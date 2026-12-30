package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Crush;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterWorld;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CraftCrossing;
import com.beyondthecosmos.space.sable.CraftCrush;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Jupiter, with real crafts in its own slot of space and in its own world of cloud. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class JupiterGameTests {
    private static final String BATCH = "jupiter";

    @GameTest(template = "empty", timeoutTicks = 600, batch = BATCH)
    public static void a_craft_by_jupiter_falls_toward_it(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var jupiter = CelestialBodies.JUPITER;
        var slot = SpaceFrame.JUPITER;
        double over = 1.2 * Atmosphere.top(Atmosphere.JUPITER), out = jupiter.halfSize() + over;
        long begun = space.getGameTime();
        Vec3 local = slot.middle().add(overAFace(jupiter, new Vec3(1, 0, 0), begun).scale(out)).add(0, 200, 0);
        double height = jupiter.distanceToSurface(slot.toTrue(local, begun), begun);
        helper.assertTrue(height > 0.95 * over && Atmosphere.at(CelestialBodies.SPACE, local, begun) == null,
                "The craft by Jupiter must be left some " + Math.round(over) + " blocks over its cloud tops, above its air: " + height);
        BlockPos at = BlockPos.containing(local);
        force(space, at, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        long[] from = new long[1];
        double[] pull = new double[1];
        helper.runAfterDelay(20, () -> {
            craft[0] = assemble(helper, space, at, Blocks.IRON_BLOCK.defaultBlockState());
            still(craft[0]);
            from[0] = space.getGameTime();
            Vec3 place = slot.toTrue(centre(craft[0]), from[0]);
            double apart = place.distanceTo(jupiter.center(from[0]));
            pull[0] = Gravity.mu(jupiter) / (apart * apart);
            var ruler = Gravity.ruler(place, from[0]);
            helper.assertTrue(ruler.body() == jupiter, "By Jupiter its pull must rule: " + ruler.name());
        });
        helper.runAfterDelay(60, () -> {
            try {
                helper.assertTrue(!craft[0].isRemoved(), "The craft by Jupiter must still be in space");
                long time = space.getGameTime();
                Vec3 velocity = velocity(craft[0]), toward = slot.middle().subtract(centre(craft[0])).normalize();
                double seconds = (time - from[0]) / 20.0, falling = velocity.dot(toward), off = velocity.subtract(toward.scale(falling)).length();
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft a fifth over Jupiter's air (%.0f over the face below it, %.1f degrees turned) falls toward it at %.2f blocks a second after %.1f s (its pull there times that, %.2f), %.3f any other way",
                        height, Math.toDegrees(jupiter.rotationRadians(begun)) % 360, falling, seconds, pull[0] * seconds, off));
                helper.assertTrue(Math.abs(falling - pull[0] * seconds) < 0.1 * pull[0] * seconds, "By Jupiter a craft must fall toward it at its pull: " + falling + " against " + pull[0] * seconds);
                helper.assertTrue(off < 0.1, "By Jupiter a craft must fall straight toward its middle: " + off + " blocks a second off");
            } finally {
                remove(craft[0]);
                force(space, at, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = BATCH)
    public static void a_craft_in_orbit_round_jupiter_goes_round_it(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var jupiter = CelestialBodies.JUPITER;
        var slot = SpaceFrame.JUPITER;
        double out = 1.107 * jupiter.halfSize(), speed = Math.sqrt(Gravity.mu(jupiter) / out);
        long begun = space.getGameTime();
        Vec3 outward = overAFace(jupiter, new Vec3(-1, 0, 0), begun);
        Vec3 local = slot.middle().add(outward.scale(out)).add(0, 300, 0), way = new Vec3(outward.z, 0, -outward.x);
        double height = jupiter.distanceToSurface(slot.toTrue(local, begun), begun);
        helper.assertTrue(height > 0.09 * jupiter.halfSize() && Atmosphere.at(CelestialBodies.SPACE, local, begun) == null,
                "The craft round Jupiter must start some " + Math.round(out - jupiter.halfSize()) + " blocks over its cloud tops, above its air: " + height);
        BlockPos at = BlockPos.containing(local);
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
            craft[0] = assemble(helper, space, at, Blocks.IRON_BLOCK.defaultBlockState());
            still(craft[0]);
            var handle = RigidBodyHandle.of(craft[0]);
            handle.addLinearAndAngularVelocity(new Vector3d(way.x * speed, way.y * speed, way.z * speed), new Vector3d());
            from[0] = space.getGameTime();
            start[0] = centre(craft[0]).subtract(slot.middle());
        });
        helper.runAfterDelay(60, () -> {
            try {
                helper.assertTrue(!craft[0].isRemoved(), "The craft in orbit round Jupiter must still be in space");
                double seconds = (space.getGameTime() - from[0]) / 20.0;
                Vec3 now = centre(craft[0]).subtract(slot.middle());
                double apart = now.length(), going = velocity(craft[0]).length();
                double round = Math.acos(Mth.clamp(now.normalize().dot(start[0].normalize()), -1, 1)), expected = speed * seconds / out;
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft in orbit round Jupiter: after %.1f s %.0f blocks from its middle (set %.0f, %.0f over the face below it), going %.1f blocks a second (set %.1f), %.5f radians round (%.5f at that speed)",
                        seconds, apart, start[0].length(), height, going, speed, round, expected));
                helper.assertTrue(Math.abs(apart - start[0].length()) < 0.002 * out, "A round orbit of Jupiter must keep its height: " + apart + " against " + start[0].length());
                helper.assertTrue(Math.abs(going - speed) < 0.005 * speed, "A round orbit of Jupiter must keep its speed: " + going + " against " + speed);
                helper.assertTrue(Math.abs(round - expected) < 0.05 * expected, "A craft in orbit round Jupiter must go round it as fast as it goes: " + round + " against " + expected);
            } finally {
                remove(craft[0]);
                for (var chunk : held) space.setChunkForced(chunk.x, chunk.z, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void jupiters_air_goes_round_with_it_and_heats_less_than_earths(GameTestHelper helper) {
        long time = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE).getGameTime();
        var jupiter = CelestialBodies.JUPITER;
        var slot = SpaceFrame.JUPITER;
        double top = Atmosphere.top(Atmosphere.JUPITER);
        Vec3 out = jupiter.toSpaceDirection(new Vec3(1, 0, 0), time);
        Vec3 low = slot.middle().add(out.scale(jupiter.halfSize() + 2000)), high = slot.middle().add(out.scale(jupiter.halfSize() + 0.6 * top)),
                over = slot.middle().add(out.scale(jupiter.halfSize() + 1.05 * top));
        var lowAir = Atmosphere.at(CelestialBodies.SPACE, low, time);
        var highAir = Atmosphere.at(CelestialBodies.SPACE, high, time);
        helper.assertTrue(lowAir != null && highAir != null && lowAir.kind() == Atmosphere.JUPITER, "Jupiter must have air over its cloud tops");
        helper.assertTrue(Atmosphere.at(CelestialBodies.SPACE, over, time) == null, "Jupiter's air must end at its top, " + top + " blocks over its cloud tops");
        helper.assertTrue(lowAir.density() > 5 * highAir.density(), "Jupiter's air must thicken toward its cloud tops: " + lowAir.density() + " against " + highAir.density());
        double wind = lowAir.wind().length();
        double outward = Math.abs(lowAir.wind().normalize().dot(out));
        double flux = Atmosphere.heat(lowAir, 2000), earths = Atmosphere.heat(new Atmosphere.Air(Atmosphere.EARTH, lowAir.density(), Vec3.ZERO, false), 2000);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Jupiter's air: top %.0f blocks over its cloud tops; density %.5f at 2,000 up, %.6f six tenths of the way up; it goes round at %.0f blocks a second there; at 2,000 blocks a second it heats %.0f K a second where Earth's as thick would %.0f",
                top, lowAir.density(), highAir.density(), wind, flux, earths));
        helper.assertTrue(wind > 900 && wind < 1000 && outward < 0.1, "Jupiter's air must go round with it at some 950 blocks a second at its equator: " + wind + " (" + outward + " of it outward)");
        helper.assertTrue(Math.abs(flux / earths - 0.6) < 0.01, "Jupiter's air must heat 0.6 as much as Earth's: " + flux / earths);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 800, batch = BATCH)
    public static void what_sinks_deep_into_jupiter_is_crushed(GameTestHelper helper) {
        var world = helper.getLevel().getServer().getLevel(CelestialBodies.JUPITER_DIMENSION);
        helper.assertTrue(world != null, "Jupiter must have a world of its own");
        BlockPos at = new BlockPos(40_000, 150, 40_000);
        Vec3 shallow = new Vec3(40_001.5, JupiterWorld.CRUSH_FROM - 800, 40_002), deep = new Vec3(40_001.5, JupiterWorld.NOTHING_BELOW - 12, 40_002);
        force(world, at, true);
        UUID[] id = new UUID[1];
        int[] crushedBefore = new int[1];
        Pig[] pig = new Pig[1], safe = new Pig[1];
        BlockState[] kinds = {Blocks.OAK_PLANKS.defaultBlockState(), Blocks.GLASS.defaultBlockState(), Blocks.IRON_BLOCK.defaultBlockState(), Blocks.OBSIDIAN.defaultBlockState()};
        int[] rows = {0, 2, 3, 1};
        helper.runAfterDelay(20, () -> {
            long time = world.getGameTime();
            double depth = Crush.depth(CelestialBodies.JUPITER_DIMENSION, shallow, time);
            helper.assertTrue(Math.abs(depth - 800) < 1.0E-6, "Y -1,400 in Jupiter's world must read 800 deep: " + depth);
            helper.assertTrue(Crush.depth(CelestialBodies.JUPITER_DIMENSION, new Vec3(0, 150, 0), time) < 0 && Crush.depth(CelestialBodies.JUPITER_DIMENSION, new Vec3(0, -590, 0), time) < 0,
                    "Jupiter's upper decks, down to Y -600, must not crush");
            helper.assertTrue(Crush.limit(kinds[0]) < Crush.limit(kinds[1]) && Crush.limit(kinds[1]) < 800 && Crush.limit(kinds[2]) > 800 && Crush.limit(kinds[3]) > Crush.limit(kinds[2]),
                    "Oak and glass give way before 800 blocks down, iron and obsidian after: " + Crush.limit(kinds[0]) + ", " + Crush.limit(kinds[1]) + ", " + Crush.limit(kinds[2]) + ", " + Crush.limit(kinds[3]));
            helper.assertTrue(Crush.most(CelestialBodies.JUPITER_DIMENSION) < Crush.limit(kinds[3]) && Crush.depth(CelestialBodies.JUPITER_DIMENSION, deep, time) > Crush.most(CelestialBodies.JUPITER_DIMENSION),
                    "By the bottom of Jupiter's world everything gives way, obsidian too: " + Crush.most(CelestialBodies.JUPITER_DIMENSION));
            for (int x = 0; x < 3; x++) for (int z = 0; z < 4; z++) world.setBlockAndUpdate(at.offset(x, 0, z), kinds[rows[z]]);
            var craft = assembled(helper, world, at, at.offset(2, 0, 3));
            id[0] = craft.getUniqueId();
            hold(craft, shallow);
            crushedBefore[0] = CraftCrush.crushed;
            pig[0] = pigAt(world, shallow.add(8, 0, 8));
            safe[0] = pigAt(world, new Vec3(shallow.x + 8, JupiterWorld.DECK_BASES[1] + 40, shallow.z + 8));
        });
        helper.runAfterDelay(23, () -> {
            var there = find(world, id[0]);
            helper.assertTrue(there != null, "The craft must still be there, held deep in Jupiter");
            double depth = Crush.depth(CelestialBodies.JUPITER_DIMENSION, centre(there), world.getGameTime());
            helper.assertTrue(Math.abs(depth - 800) < 20, "The craft must be held 800 blocks deep in Jupiter: " + depth);
        });
        int[] stage = {1}, since = {20}, left = new int[4], after = new int[4], pieces = new int[2];
        int last = 20 + 2 * CRUSH_WAIT + 2;
        for (int tick = 21; tick <= last; tick++) {
            int now = tick;
            helper.runAfterDelay(tick, () -> {
                if (stage[0] == 1) {
                    hold(find(world, id[0]), shallow);
                    int[] n = new int[4];
                    int whole = blocksNear(world, shallow, kinds, n);
                    if (now - since[0] < 60 || n[0] + n[1] > 0 && now - since[0] < CRUSH_WAIT) return;
                    System.arraycopy(n, 0, left, 0, 4);
                    pieces[0] = whole;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: crushed: after %.2f s at Y -1,400 in Jupiter the craft has %d oak, %d glass, %d iron, %d obsidian of 3 each, in %d piece%s (%d blocks crushed); the pig there has %.1f of %.1f health, the one in the second deck %.1f",
                            (now - since[0]) / 20.0, left[0], left[1], left[2], left[3], pieces[0], pieces[0] == 1 ? "" : "s", CraftCrush.crushed - crushedBefore[0], pig[0].getHealth(), pig[0].getMaxHealth(), safe[0].getHealth()));
                    stage[0] = 2;
                    since[0] = now;
                    hold(find(world, id[0]), deep);
                    return;
                }
                if (stage[0] != 2) return;
                for (var piece : near(world, deep)) rest(piece);
                int[] n = new int[4];
                pieces[1] = Math.max(pieces[1], blocksNear(world, deep, kinds, n));
                if (n[0] + n[1] + n[2] + n[3] > 0 && now - since[0] < CRUSH_WAIT) return;
                stage[0] = 3;
                System.arraycopy(n, 0, after, 0, 4);
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: crushed: after %.2f s more at Y -2,012 there are %d oak, %d glass, %d iron, %d obsidian left (in up to %d piece%s on the way; %d blocks crushed in all)",
                        (now - since[0]) / 20.0, after[0], after[1], after[2], after[3], pieces[1], pieces[1] == 1 ? "" : "s", CraftCrush.crushed - crushedBefore[0]));
                try {
                    helper.assertTrue(left[0] == 0 && left[1] == 0, "800 blocks deep in Jupiter oak and glass must be crushed within " + CRUSH_WAIT / 20 + " s: " + left[0] + " oak, " + left[1] + " glass left");
                    helper.assertTrue(left[2] == 3 && left[3] == 3, "800 blocks deep in Jupiter iron and obsidian must last: " + left[2] + " iron, " + left[3] + " obsidian left");
                    helper.assertTrue(pieces[0] == 1, "Losing the oak and glass at its ends must leave the craft in one piece: " + pieces[0] + " pieces");
                    helper.assertTrue(after[0] + after[1] + after[2] + after[3] == 0, "Just over the bottom of Jupiter's world nothing of a craft must be left within " + CRUSH_WAIT / 20 + " s: " + (after[0] + after[1] + after[2] + after[3]) + " blocks");
                    helper.assertTrue(CraftCrush.crushed - crushedBefore[0] == 12, "Each of the craft's twelve blocks must have been crushed once: " + (CraftCrush.crushed - crushedBefore[0]));
                    helper.assertTrue(pig[0].getHealth() < pig[0].getMaxHealth() || !pig[0].isAlive(), "A pig 800 blocks deep in Jupiter must be hurt");
                    helper.assertTrue(safe[0].isAlive() && safe[0].getHealth() == safe[0].getMaxHealth(), "A pig in Jupiter's second deck of cloud must not be hurt: " + safe[0].getHealth());
                } finally {
                    remove(find(world, id[0]));
                    for (var spot : new Vec3[] {shallow, deep}) for (var piece : near(world, spot)) remove(piece);
                    pig[0].discard();
                    safe[0].discard();
                    force(world, at, false);
                }
                helper.succeed();
            });
        }
    }
    private static final int CRUSH_WAIT = 240;
    private static List<ServerSubLevel> near(ServerLevel level, Vec3 spot) {
        List<ServerSubLevel> found = new ArrayList<>();
        for (var subLevel : SubLevelContainer.getContainer(level).getAllSubLevels()) {
            if (!(subLevel instanceof ServerSubLevel craft) || craft.isRemoved()) continue;
            var at = craft.logicalPose().position();
            if (Math.hypot(at.x() - spot.x, at.z() - spot.z) < 16 && Math.abs(at.y() - spot.y) < 64) found.add(craft);
        }
        return found;
    }
    private static int blocksNear(ServerLevel level, Vec3 spot, BlockState[] kinds, int[] into) {
        int crafts = 0;
        for (var craft : near(level, spot)) {
            int[] its = new int[kinds.length];
            count(level, craft, kinds, its);
            int blocks = 0;
            for (int k = 0; k < kinds.length; k++) { into[k] += its[k]; blocks += its[k]; }
            if (blocks > 0) crafts++;
        }
        return crafts;
    }
    private static void rest(ServerSubLevel craft) {
        var handle = RigidBodyHandle.of(craft);
        if (handle != null && handle.isValid()) still(craft);
    }
    private static Pig pigAt(ServerLevel level, Vec3 at) {
        var pig = EntityType.PIG.create(level);
        pig.moveTo(at.x, at.y, at.z);
        pig.setNoGravity(true);
        pig.setNoAi(true);
        level.addFreshEntity(pig);
        return pig;
    }

    @GameTest(template = "empty", timeoutTicks = 1200, batch = BATCH)
    public static void a_craft_sinking_into_jupiter_crosses_into_its_world_of_cloud(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        var world = server.getLevel(CelestialBodies.JUPITER_DIMENSION);
        helper.assertTrue(world != null, "Jupiter must have a world of its own");
        var jupiter = CelestialBodies.JUPITER;
        var slot = SpaceFrame.JUPITER;
        Vec3 pole = jupiter.spinAxis();
        Vec3 over = slot.middle().add(pole.scale(jupiter.halfSize() + jupiter.entryClearance() + 30));
        BlockPos built = BlockPos.containing(slot.middle().add(jupiter.halfSize() * 1.9, 150, 0));
        force(space, built, true);
        force(space, BlockPos.containing(over), true);
        UUID[] id = new UUID[1];
        boolean[] done = new boolean[1];
        helper.runAfterDelay(20, () -> {
            long time = space.getGameTime();
            helper.assertTrue(jupiter.distanceToSurface(slot.toTrue(Vec3.atCenterOf(built), time), time) > jupiter.entryClearance() + 5000,
                    "The craft must be built well outside Jupiter: " + jupiter.distanceToSurface(slot.toTrue(Vec3.atCenterOf(built), time), time));
            var craft = assemble(helper, space, built, Blocks.IRON_BLOCK.defaultBlockState());
            id[0] = craft.getUniqueId();
            hold(craft, over);
            RigidBodyHandle.of(craft).addLinearAndAngularVelocity(new Vector3d(-pole.x * 40, -pole.y * 40, -pole.z * 40), new Vector3d());
        });
        int last = 20 + CraftCrossing.HOLD_AT_MOST + 120;
        for (int tick = 22; tick <= last; tick++) helper.runAfterDelay(tick, () -> {
            if (done[0] || id[0] == null) return;
            var landed = find(world, id[0]);
            if (landed == null || find(space, id[0]) != null) return;
            done[0] = true;
            Vec3 at = centre(landed);
            Vec3 expected = jupiter.arrivalPosition(slot.toTrue(over, world.getGameTime()), 0, world.getGameTime());
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft sinking into Jupiter arrived in its world at %.1f, %.1f, %.1f (the place below it there %.1f, %.1f), falling %.1f blocks a second, after waiting %d ticks for its chunks",
                    at.x, at.y, at.z, expected.x, expected.z, -velocity(landed).y, CraftCrossing.lastCrossingWait));
            try {
                helper.assertTrue(at.y >= jupiter.exitAltitude() - 90 && at.y <= jupiter.exitAltitude() - 10, "The craft must come into Jupiter's world where a player does: Y " + at.y);
                helper.assertTrue(Math.hypot(at.x - expected.x, at.z - expected.z) < 400, "The craft must come in over the place below it: " + at.x + ", " + at.z + " against " + expected.x + ", " + expected.z);
            } finally {
                remove(landed);
                force(space, built, false);
                force(space, BlockPos.containing(over), false);
            }
            helper.succeed();
        });
        helper.runAfterDelay(last + 1, () -> {
            if (done[0]) return;
            var still = id[0] == null ? null : find(space, id[0]);
            String where = still == null ? "gone from space" : String.format(Locale.ROOT, "still in space, %.1f blocks over the crossing",
                    jupiter.distanceToSurface(slot.toTrue(centre(still), space.getGameTime()), space.getGameTime()) - jupiter.entryClearance());
            for (var level : new ServerLevel[] {space, world}) {
                var left = id[0] == null ? null : find(level, id[0]);
                if (left != null) remove(left);
            }
            force(space, built, false);
            force(space, BlockPos.containing(over), false);
            helper.fail("The craft sinking into Jupiter never arrived in its world: " + where);
        });
    }
    private static Vec3 overAFace(CelestialBody jupiter, Vec3 face, long time) {
        Vec3 normal = jupiter.toSpaceDirection(face, time);
        return new Vec3(normal.x, 0, normal.z).normalize();
    }

    static void force(ServerLevel level, BlockPos at, boolean loaded) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, loaded);
    }
    static ServerSubLevel assemble(GameTestHelper helper, ServerLevel level, BlockPos at, BlockState block) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) level.setBlockAndUpdate(at.offset(x, 0, z), block);
        return assembled(helper, level, at, at.offset(2, 0, 2));
    }
    private static ServerSubLevel assembled(GameTestHelper helper, ServerLevel level, BlockPos from, BlockPos to) {
        var container = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(container.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
        ServerSubLevel made = null;
        double nearest = 6;
        Vector3d middle = new Vector3d((from.getX() + to.getX() + 1) / 2.0, from.getY() + 0.5, (from.getZ() + to.getZ() + 1) / 2.0);
        for (var subLevel : container.getAllSubLevels()) if (!before.contains(subLevel) && subLevel instanceof ServerSubLevel server) {
            double apart = server.logicalPose().position().distance(middle);
            if (apart < nearest) { nearest = apart; made = server; }
        }
        if (made == null) throw new GameTestAssertException("Sable did not make the blocks by Jupiter a craft");
        return made;
    }
    static ServerSubLevel find(ServerLevel level, UUID id) {
        if (id == null) return null;
        for (var subLevel : SubLevelContainer.getContainer(level).getAllSubLevels())
            if (subLevel.getUniqueId().equals(id) && subLevel instanceof ServerSubLevel server && !server.isRemoved()) return server;
        return null;
    }
    static void remove(ServerSubLevel craft) {
        if (craft != null && !craft.isRemoved()) SubLevelContainer.getContainer(craft.getLevel())
                .removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
    }
    static Vec3 centre(ServerSubLevel craft) {
        var at = craft.logicalPose().transformPosition(new Vector3d(craft.getMassTracker().getCenterOfMass()));
        return new Vec3(at.x, at.y, at.z);
    }
    static Vec3 velocity(ServerSubLevel craft) {
        var v = RigidBodyHandle.of(craft).getLinearVelocity(new Vector3d());
        return new Vec3(v.x, v.y, v.z);
    }
    static void still(ServerSubLevel craft) {
        var handle = RigidBodyHandle.of(craft);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate(), handle.getAngularVelocity(new Vector3d()).negate());
    }
    static void hold(ServerSubLevel craft, Vec3 at) {
        if (craft == null) return;
        var handle = RigidBodyHandle.of(craft);
        if (handle == null || !handle.isValid()) return;
        handle.teleport(new Vector3d(at.x, at.y, at.z), new Quaterniond());
        still(craft);
    }
    private static void count(ServerLevel level, ServerSubLevel craft, BlockState[] kinds, int[] into) {
        var bounds = craft.getPlot().getBoundingBox();
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
            var state = craft.getLevel().getBlockState(at.set(x, y, z));
            for (int k = 0; k < kinds.length; k++) if (state.is(kinds[k].getBlock())) into[k]++;
        }
    }

    private JupiterGameTests() {}
}
