package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.Belt;
import com.beyondthecosmos.space.BeltOrbit;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterOrbit;
import com.beyondthecosmos.space.Rock;
import com.beyondthecosmos.space.RockBlocks;
import com.beyondthecosmos.space.RockPull;
import com.beyondthecosmos.space.RockSlots;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceSlots;
import com.beyondthecosmos.space.sable.CraftCrash;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.HashSet;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

/** The asteroid belt: its rocks. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BeltGameTests {
    private static final String BATCH = "belt";

    @BeforeBatch(batch = BATCH) public static void before(ServerLevel level) { CraftCrash.inTests = true; }
    @AfterBatch(batch = BATCH) public static void after(ServerLevel level) { CraftCrash.inTests = false; }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_belt_holds_its_rocks_where_the_real_one_does(GameTestHelper helper) {
        double au = BeltOrbit.au();
        int fifteen = 0, inGap = 0, besideGap = 0, metal = 0, carbon = 0;
        double smallest = Double.MAX_VALUE, biggest = 0, nearest = Double.MAX_VALUE, farthest = 0, steepest = 0;
        for (int i = 0; i < Belt.COUNT; i++) {
            double size = Belt.size(i);
            smallest = Math.min(smallest, size);
            biggest = Math.max(biggest, size);
            if (size >= 15) fifteen++;
            var orbit = Belt.orbit(i);
            double a = orbit.radius() / au;
            nearest = Math.min(nearest, orbit.nearest() / au);
            farthest = Math.max(farthest, a);
            steepest = Math.max(steepest, Math.toDegrees(orbit.tilt()));
            if (Math.abs(a - 2.502) < 0.006) inGap++;
            if (Math.abs(a - 2.44) < 0.006) besideGap++;
            if (Belt.kind(i) == Belt.Kind.METAL) metal++;
            if (Belt.kind(i) == Belt.Kind.CARBON) carbon++;
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: the belt: %d rocks, %d of 15 blocks and more, from %.1f to %.0f blocks across; orbits out to %.2f, in to %.2f Earth distances; steepest tilt %.2f degrees; %d in Jupiter's 3:1 gap, %d in as wide a strip beside it; %d metal, %d carbon-rich",
                Belt.COUNT, fifteen, smallest, biggest, farthest, nearest, steepest, inGap, besideGap, metal, carbon));
        helper.assertTrue(smallest >= Belt.SMALLEST && biggest <= Belt.BIGGEST, "The belt's rocks must be 10 to 2,000 blocks across: " + smallest + " to " + biggest);
        helper.assertTrue(fifteen > 24_000 && fifteen < 33_000, "Some 28,000 of the belt's rocks must be 15 blocks across or more: " + fifteen);
        helper.assertTrue(nearest >= 1.8 - 1.0E-9 && farthest <= Belt.OUTER, "The belt's rocks must stay between 1.8 and 3.3 Earth distances: " + nearest + " to " + farthest);
        helper.assertTrue(inGap * 4 < besideGap, "Jupiter's 3:1 gap must be all but empty: " + inGap + " rocks in it, " + besideGap + " beside it");
        helper.assertTrue(steepest < 1, "The belt's tilts must be flattened (under a degree): " + steepest);
        helper.assertTrue(metal > Belt.COUNT / 20 && metal < Belt.COUNT / 8, "About one rock in twelve must be metal: " + metal);
        helper.assertTrue(Belt.size(12345) == Belt.size(12345) && Belt.orbit(12345).equals(Belt.orbit(12345)), "A rock must be the same each time it is asked for");
        helper.assertTrue(Belt.designation(0).matches("\\d{4} [A-Z]{2}\\d*"), "A rock's name must be a provisional designation: " + Belt.designation(0));
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_belts_four_worlds_go_round_the_sun_in_their_slots(GameTestHelper helper) {
        for (CelestialBody world : CelestialBodies.BELT_WORLDS) {
            BeltOrbit orbit = CelestialBodies.beltOrbit(world.id());
            for (double time : new double[] {0, 1_234_567, 3_333_333, 40_000_000}) {
                double fromSun = world.center(time).distanceTo(CelestialBodies.sunPosition(time));
                helper.assertTrue(fromSun > orbit.nearest() - 1 && fromSun < orbit.farthest() + 1, world.id() + " must stay on its orbit: " + fromSun + " from the Sun, its orbit from " + orbit.nearest() + " to " + orbit.farthest());
                Vec3 by = world.center(time).add(world.halfSize() + 5_000, 0, 0);
                var ruler = Gravity.ruler(by, time);
                helper.assertTrue(ruler.body() == world, "5,000 blocks over " + world.id() + " its pull must rule: " + ruler.name());
                var slot = SpaceFrame.of(world);
                helper.assertTrue(slot.follows() == world && SpaceFrame.at(slot.middle()) == slot, world.id() + " must have a slot of its own");
                helper.assertTrue(slot.toTrue(slot.middle(), time).distanceTo(world.center(time)) < 1.0E-3, world.id() + " must stand at its slot's middle");
            }
            double speed = orbit.velocity(1000).length() * 20, wanted = Math.sqrt(Gravity.sunMu() / orbit.radius());
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: %s: %.0f blocks across, %.4f g at its ground, its reach %.0f, a year of %.0f hours, going %.1f blocks a second (%.1f round its mean distance against Earth's frame)",
                    world.id(), 2 * world.halfSize(), Gravity.surfaceGravity(world) / 11, Gravity.far(world, 0), orbit.period() / 72_000.0, speed, wanted));
            double ksp = CelestialBody.KSP_SCALE;
            helper.assertTrue(Gravity.far(world, 0) > 400_000 * ksp && Gravity.far(world, 0) < 1_300_000 * ksp, world.id() + "'s reach must be some millions of blocks: " + Gravity.far(world, 0));
        }
        helper.assertTrue(Math.abs(CelestialBodies.CERES.halfSize() - 44_231) < 30, "Ceres must be 44,231 blocks from its middle to its ground: " + CelestialBodies.CERES.halfSize());
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void a_belt_world_keeps_its_own_reach_when_jupiters_sweeps_over(GameTestHelper helper) {
        var ceres = CelestialBodies.CERES;
        double found = Double.NaN, apart = Double.MAX_VALUE;
        long year = JupiterOrbit.jupiterYear();
        for (double time = 0; time < 3 * year; time += year / 2000.0) {
            double d = ceres.center(time).distanceTo(CelestialBodies.JUPITER.center(time));
            if (d < apart) { apart = d; found = time; }
        }
        double jupiterReach = Gravity.far(CelestialBodies.JUPITER, found);
        Vec3 by = ceres.center(found).add(0, 0, 100_000);
        var ruler = Gravity.ruler(by, found);
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: Ceres and Jupiter at their nearest in three of Jupiter's years: %.0f blocks apart (Jupiter's reach %.0f); 100,000 blocks from Ceres, %s rules",
                apart, jupiterReach, ruler.name()));
        helper.assertTrue(ruler.body() == ceres, "Within Ceres's own reach its pull must rule" + (apart < jupiterReach ? " even with Jupiter's over it: " : ": ") + ruler.name());
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void the_rocks_squares_stand_clear_of_every_other_slot(GameTestHelper helper) {
        for (int square = 0; square < RockSlots.COLUMNS * RockSlots.COLUMNS; square++) {
            Vec3 middle = RockSlots.middle(square);
            helper.assertTrue(RockSlots.square(middle) == square, "A rock square's middle must be in it: " + square);
            for (Vec3 corner : new Vec3[] {middle.add(-RockSlots.REACH, 0, -RockSlots.REACH), middle.add(RockSlots.REACH - 1, 0, RockSlots.REACH - 1)}) {
                helper.assertTrue(Math.abs(corner.x) > SpaceFrame.PLANET_OUT - SpaceFrame.PLANET_REACH && Math.abs(corner.z) > SpaceFrame.PLANET_OUT - SpaceFrame.PLANET_REACH,
                        "Rock square " + square + " must lie past Earth's part of the dimension: " + corner);
                helper.assertTrue(Math.abs(corner.x) < SpaceSlots.INNER && Math.abs(corner.z) < SpaceSlots.INNER, "Rock square " + square + " must lie short of deep space's squares: " + corner);
                for (var planet : SpaceFrame.PLANETS) helper.assertTrue(!planet.holds(corner), "Rock square " + square + " must stand clear of " + planet.id() + "'s");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = BATCH)
    public static void a_rocks_blocks_are_made_in_its_slot_and_it_pulls_gently(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        int rock = -1;
        for (int i = 0; i < Belt.COUNT && rock < 0; i++) if (Belt.kind(i) == Belt.Kind.STONE && Belt.size(i) > 120 && Belt.size(i) < 200) rock = i;
        int chosen = rock;
        var slot = RockSlots.open(space.getServer(), chosen, space.getGameTime());
        helper.assertTrue(slot != null && RockSlots.rock(slot) == chosen, "A rock must be given a slot");
        Vec3 middle = slot.middle();
        BlockPos at = BlockPos.containing(middle);
        force(space, at, true);
        helper.runAfterDelay(20, () -> {
            try {
                var shape = Rock.of(chosen);
                int solid = 0, own = 0, out = 0;
                var pos = new BlockPos.MutableBlockPos();
                for (int y = -(int) shape.farthest - 4; y <= shape.farthest + 4; y++) for (int x = -24; x <= 24; x += 6) for (int z = -24; z <= 24; z += 6) {
                    BlockState state = space.getBlockState(pos.set(at.getX() + x, y, at.getZ() + z));
                    if (state.isAir()) continue;
                    solid++;
                    if (RockBlocks.rockBlock(state)) own++;
                    if (Math.sqrt(x * x + y * y + z * z) > shape.farthest + 1) out++;
                }
                boolean changed = space.getChunkAt(at).isUnsaved();
                space.setBlock(at.above(0), Blocks.AIR.defaultBlockState(), 3);
                boolean minedChanged = space.getChunkAt(at).isUnsaved();
                Vec3 over = middle.add(0, shape.farthest + 20, 0), away = middle.add(3_000, 0, 0);
                Vec3 pull = RockPull.at(slot, over), none = RockPull.at(SpaceFrame.at(away), away);
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: rock %d (%s, %.0f blocks across) in %s: %d blocks of %d looked at solid, %d of them the rock's own, %d past its shape; its chunk marked changed %s before mining, %s after; the pull over it %s, 3,000 blocks off %s",
                        chosen, Belt.designation(chosen), Belt.size(chosen), slot.id(), solid, 9 * 9 * (2 * (int) shape.farthest + 9), own, out, changed, minedChanged, pull, none));
                helper.assertTrue(own > 100 && own == solid, "A rock's blocks must be made round its slot's middle, all of them the rock's own: " + own + " of " + solid);
                helper.assertTrue(out == 0, "No block of a rock may stand past its shape: " + out);
                helper.assertTrue(!changed, "A rock's chunk nobody has changed must not be marked changed (it is made again the same)");
                helper.assertTrue(minedChanged, "A rock's chunk mined into must be marked changed (and saved)");
                helper.assertTrue(Math.abs(pull.y + 11 * RockPull.SHARE) < 1.0E-9 && pull.x == 0 && pull.z == 0, "Over a rock things must be pulled gently down onto it: " + pull);
                helper.assertTrue(none.lengthSqr() == 0, "Away from a rock nothing pulls so: " + none);
            } finally {
                force(space, at, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void a_craft_crashing_fast_breaks_and_one_landing_gently_does_not(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos spot = new BlockPos(3_104, 0, -2_712);
        force(level, spot, true);
        int[] grounds = new int[2];
        ServerSubLevel[] crafts = new ServerSubLevel[2];
        LivingEntity[] pigs = new LivingEntity[2];
        int[] before = new int[1];
        long[] dropped = new long[1];
        helper.runAfterDelay(60, () -> {
            grounds[0] = ground(level, spot.getX() + 2, spot.getZ() + 2);
            grounds[1] = ground(level, spot.getX() + 10, spot.getZ() + 2);
            BlockPos hard = new BlockPos(spot.getX() + 1, grounds[0] + 20, spot.getZ() + 1), soft = new BlockPos(spot.getX() + 9, grounds[1] + 1, spot.getZ() + 1);
            before[0] = CraftCrash.crashes;
            crafts[0] = drop(helper, level, hard, 0, pigs, 0);
            crafts[1] = drop(helper, level, soft, 0, pigs, 1);
            for (var craft : crafts) CraftCrash.TRACED.add(craft.getUniqueId());
            dropped[0] = level.getGameTime();
        });
        String[] verdict = {null};
        boolean[] judged = {false};
        helper.succeedWhen(() -> {
            if (judged[0]) { helper.assertTrue(verdict[0] == null, verdict[0]); return; }
            helper.assertTrue(dropped[0] > 0 && level.getGameTime() - dropped[0] > 120, "Not yet: the slabs are falling");
            int left0 = count(crafts[0]), left1 = count(crafts[1]);
            if (left0 == 9 && level.getGameTime() - dropped[0] < 700) helper.assertTrue(false, "Not yet: the slab let fall 20 blocks has not hit");
            judged[0] = true;
            double y0 = left0 == 0 ? Double.NaN : crafts[0].logicalPose().position().y(), y1 = left1 == 0 ? Double.NaN : crafts[1].logicalPose().position().y();
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: crashes: %d since the drops (the last at %.1f blocks a second, breaking %d); the slab let fall 20 blocks onto ground at Y %d has %d of 9 blocks (at Y %.1f), its pig %.1f of %.1f; the one let fall a block onto ground at Y %d has %d (at Y %.1f), its pig %.1f of %.1f",
                    CraftCrash.crashes - before[0], CraftCrash.lastSpeed, CraftCrash.lastBroken, grounds[0], left0, y0, pigs[0].getHealth(), pigs[0].getMaxHealth(),
                    grounds[1], left1, y1, pigs[1].getHealth(), pigs[1].getMaxHealth()));
            for (var craft : crafts) if (craft != null) CraftCrash.TRACED.remove(craft.getUniqueId());
            try {
                helper.assertTrue(left1 == 0 || Math.abs(y1 - grounds[1]) < 3, "The slab let fall a block must stand on the ground at Y " + grounds[1] + ": at Y " + y1);
                helper.assertTrue(left0 == 0 || Math.abs(y0 - grounds[0]) < 4, "The slab let fall 20 blocks must lie on the ground at Y " + grounds[0] + ": at Y " + y0);
                helper.assertTrue(left0 < 9, "A craft hitting the ground at some 20 blocks a second must lose blocks: " + left0 + " of 9 left");
                helper.assertTrue(!pigs[0].isAlive() || pigs[0].getHealth() < pigs[0].getMaxHealth(), "A creature aboard a craft crashing at some 20 blocks a second must be hurt");
                helper.assertTrue(left1 == 9, "A craft let fall a block must lose nothing: " + left1 + " of 9 left");
                helper.assertTrue(pigs[1].getHealth() >= pigs[1].getMaxHealth(), "A creature aboard a craft let down gently must not be hurt");
            } catch (GameTestAssertException failed) {
                verdict[0] = failed.getMessage();
                throw failed;
            } finally {
                for (var craft : crafts) remove(craft);
                for (var pig : pigs) if (pig != null) pig.discard();
                force(level, spot, false);
            }
        });
    }

    static int ground(ServerLevel level, int x, int z) {
        return level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
    }

    static ServerSubLevel drop(GameTestHelper helper, ServerLevel level, BlockPos at, double speed, LivingEntity[] pigs, int index) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) level.setBlockAndUpdate(at.offset(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
        var container = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(container.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                at.getX(), at.getY(), at.getZ(), at.getX() + 2, at.getY(), at.getZ() + 2));
        ServerSubLevel made = null;
        for (var subLevel : container.getAllSubLevels()) if (!before.contains(subLevel) && subLevel instanceof ServerSubLevel server) made = server;
        if (made == null) throw new GameTestAssertException("Sable did not make the slab a craft");
        var handle = RigidBodyHandle.of(made);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(0, speed, 0).sub(handle.getLinearVelocity(new Vector3d())), new Vector3d());
        var pig = EntityType.PIG.create(level);
        pig.moveTo(at.getX() + 1.5, at.getY() + 1.05, at.getZ() + 1.5, 0, 0);
        still(pig);
        level.addFreshEntity(pig);
        pigs[index] = pig;
        return made;
    }
    static void still(Mob mob) {
        var speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(0);
        mob.setPersistenceRequired();
    }
    static int count(ServerSubLevel craft) {
        if (craft == null || craft.isRemoved()) return 0;
        var bounds = craft.getPlot().getBoundingBox();
        if (bounds == null) return 0;
        int blocks = 0;
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
            if (!craft.getLevel().getBlockState(at.set(x, y, z)).isAir()) blocks++;
        return blocks;
    }
    private static void remove(ServerSubLevel craft) {
        if (craft != null && !craft.isRemoved()) SubLevelContainer.getContainer(craft.getLevel())
                .removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
    }
    private static void force(ServerLevel level, BlockPos at, boolean loaded) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, loaded);
    }

    private BeltGameTests() {}
}
