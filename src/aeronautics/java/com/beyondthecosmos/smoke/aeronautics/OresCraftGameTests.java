package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.LandingAirbagsBlock;
import com.beyondthecosmos.rocketry.LandingStrutBlock;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.sable.SableLandingStruts;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.JupiterWorld;
import com.beyondthecosmos.space.sable.CraftCrash;
import com.beyondthecosmos.space.sable.CraftCrush;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.mojang.authlib.GameProfile;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.HashSet;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

/** The parts made of the worlds' ores on real crafts. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OresCraftGameTests {
    private static final String BATCH = "ores_crafts";
    @BeforeBatch(batch = BATCH) public static void before(ServerLevel level) { CraftCrash.inTests = true; }
    @AfterBatch(batch = BATCH) public static void after(ServerLevel level) { CraftCrash.inTests = false; }

    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void landing_legs_take_a_landing_that_breaks_a_bare_slab(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos spot = new BlockPos(3_404, 0, -2_412);
        JupiterGameTests.force(level, spot, true);
        ServerSubLevel[] crafts = new ServerSubLevel[2];
        LivingEntity[] pigs = new LivingEntity[2];
        int[] grounds = new int[2];
        long[] dropped = new long[1];
        helper.runAfterDelay(60, () -> {
            grounds[0] = ground(level, spot.getX() + 2, spot.getZ() + 2);
            grounds[1] = ground(level, spot.getX() + 10, spot.getZ() + 2);
            BlockPos bare = new BlockPos(spot.getX() + 1, grounds[0] + 12, spot.getZ() + 1), struts = new BlockPos(spot.getX() + 9, grounds[1] + 12, spot.getZ() + 1);
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
                level.setBlockAndUpdate(bare.offset(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
                level.setBlockAndUpdate(struts.offset(x, 1, z), Blocks.OAK_PLANKS.defaultBlockState());
                level.setBlockAndUpdate(struts.offset(x, 0, z), RocketryContent.LANDING_STRUT.get().defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.DOWN));
            }
            crafts[0] = assembled(level, bare, bare.offset(2, 0, 2));
            crafts[1] = assembled(level, struts, struts.offset(2, 1, 2));
            pigs[0] = pig(level, bare.getX() + 1.5, bare.getY() + 1.05, bare.getZ() + 1.5);
            pigs[1] = pig(level, struts.getX() + 1.5, struts.getY() + 2.05, struts.getZ() + 1.5);
            dropped[0] = level.getGameTime();
        });
        String[] verdict = {null};
        boolean[] judged = {false};
        helper.succeedWhen(() -> {
            if (judged[0]) { helper.assertTrue(verdict[0] == null, verdict[0]); return; }
            helper.assertTrue(dropped[0] > 0 && level.getGameTime() - dropped[0] > 140, "Not yet: the slabs are falling");
            int bare = count(crafts[0]), onStruts = count(crafts[1]);
            if (bare == 9 && level.getGameTime() - dropped[0] < 700) helper.assertTrue(false, "Not yet: the bare slab has not hit");
            judged[0] = true;
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: struts: the bare slab let fall 12 blocks has %d of 9 blocks, its pig %.1f of %.1f; the slab on legs has %d of 18, its pig %.1f of %.1f; last crash %.1f b/s, on legs %s; legs broken off %d",
                    bare, pigs[0].getHealth(), pigs[0].getMaxHealth(), onStruts, pigs[1].getHealth(), pigs[1].getMaxHealth(), CraftCrash.lastSpeed, CraftCrash.lastStruts,
                    SableLandingStruts.broken));
            try {
                helper.assertTrue(bare < 9, "A bare slab hitting the ground at some 16 blocks a second must lose blocks: " + bare + " of 9 left");
                helper.assertTrue(onStruts == 18, "A slab landing on medium legs at the same speed must lose nothing: " + onStruts + " of 18 left");
                helper.assertTrue(pigs[1].getHealth() >= pigs[1].getMaxHealth(), "A creature aboard a craft landing on legs must not be hurt: " + pigs[1].getHealth());
            } catch (GameTestAssertException failed) {
                verdict[0] = failed.getMessage();
                throw failed;
            } finally {
                for (var craft : crafts) JupiterGameTests.remove(craft);
                for (var pig : pigs) if (pig != null) pig.discard();
                JupiterGameTests.force(level, spot, false);
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1000, batch = BATCH)
    public static void landing_airbags_take_a_landing_too_hard_for_struts(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos spot = new BlockPos(3_404, 0, -2_312);
        JupiterGameTests.force(level, spot, true);
        ServerSubLevel[] crafts = new ServerSubLevel[3];
        LivingEntity[] pigs = new LivingEntity[3];
        long[] dropped = new long[1];
        helper.runAfterDelay(60, () -> {
            for (int k = 0; k < 3; k++) {
                int ground = ground(level, spot.getX() + 2 + k * 8, spot.getZ() + 2);
                BlockPos base = new BlockPos(spot.getX() + 1 + k * 8, ground + 80, spot.getZ() + 1);
                BlockState under = k == 1 ? RocketryContent.LANDING_STRUT.get().defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.DOWN)
                        : RocketryContent.LANDING_AIRBAGS.get().defaultBlockState().setValue(LandingAirbagsBlock.FACING, Direction.DOWN);
                for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
                    level.setBlockAndUpdate(base.offset(x, k == 0 ? 0 : 1, z), Blocks.OAK_PLANKS.defaultBlockState());
                    if (k > 0) level.setBlockAndUpdate(base.offset(x, 0, z), under);
                }
                crafts[k] = assembled(level, base, base.offset(2, k == 0 ? 0 : 1, 2));
                pigs[k] = pig(level, base.getX() + 1.5, base.getY() + (k == 0 ? 1.05 : 2.05), base.getZ() + 1.5);
            }
            dropped[0] = level.getGameTime();
        });
        String[] verdict = {null};
        boolean[] judged = {false};
        helper.succeedWhen(() -> {
            if (judged[0]) { helper.assertTrue(verdict[0] == null, verdict[0]); return; }
            helper.assertTrue(dropped[0] > 0 && level.getGameTime() - dropped[0] > 200, "Not yet: the slabs are falling");
            int bare = count(crafts[0]), onStruts = count(crafts[1]), onBags = count(crafts[2]);
            if ((bare == 9 || onStruts == 18) && level.getGameTime() - dropped[0] < 800) helper.assertTrue(false, "Not yet: a slab has not hit");
            judged[0] = true;
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: airbags: let fall 80 blocks, the bare slab has %d of 9 blocks, the one on struts %d of 18, the one on airbags %d of 18 (its pig %.1f of %.1f); last crash %.1f b/s",
                    bare, onStruts, onBags, pigs[2].getHealth(), pigs[2].getMaxHealth(), CraftCrash.lastSpeed));
            try {
                helper.assertTrue(bare < 9, "A bare slab hitting the ground at some 40 blocks a second must lose blocks: " + bare + " of 9 left");
                helper.assertTrue(onStruts < 18, "A slab on struts at some 40 blocks a second, past what struts take, must lose blocks: " + onStruts + " of 18 left");
                helper.assertTrue(onBags == 18, "A slab landing on airbags at the same speed must lose nothing: " + onBags + " of 18 left");
                helper.assertTrue(pigs[2].getHealth() >= pigs[2].getMaxHealth(), "A creature aboard a craft landing on airbags must not be hurt: " + pigs[2].getHealth());
            } catch (GameTestAssertException failed) {
                verdict[0] = failed.getMessage();
                throw failed;
            } finally {
                for (var craft : crafts) JupiterGameTests.remove(craft);
                for (var pig : pigs) if (pig != null) pig.discard();
                JupiterGameTests.force(level, spot, false);
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = BATCH)
    public static void pressure_hull_outlasts_iron_deep_in_jupiter(GameTestHelper helper) {
        var world = helper.getLevel().getServer().getLevel(CelestialBodies.JUPITER_DIMENSION);
        BlockPos at = new BlockPos(44_000, 150, 44_000);
        Vec3 deep = new Vec3(44_001.5, JupiterWorld.CRUSH_FROM - 1_200, 44_001.5);
        JupiterGameTests.force(world, at, true);
        UUID[] id = new UUID[1];
        BlockState hull = RocketryContent.PRESSURE_HULL.get().defaultBlockState(), iron = Blocks.IRON_BLOCK.defaultBlockState();
        helper.runAfterDelay(20, () -> {
            for (int x = 0; x < 3; x++) {
                world.setBlockAndUpdate(at.offset(x, 0, 0), hull);
                world.setBlockAndUpdate(at.offset(x, 0, 1), hull);
                world.setBlockAndUpdate(at.offset(x, 0, 2), iron);
            }
            var craft = assembled(world, at, at.offset(2, 0, 2));
            id[0] = craft.getUniqueId();
            JupiterGameTests.hold(craft, deep);
        });
        int[] hullLeft = {-1}, ironLeft = {-1};
        for (int tick = 21; tick <= 400; tick++) helper.runAfterDelay(tick, () -> {
            for (var subLevel : SubLevelContainer.getContainer(world).getAllSubLevels())
                if (subLevel instanceof ServerSubLevel craft && !craft.isRemoved() && Math.abs(craft.logicalPose().position().y() - deep.y) < 80
                        && Math.hypot(craft.logicalPose().position().x() - deep.x, craft.logicalPose().position().z() - deep.z) < 16) JupiterGameTests.hold(craft, deep);
        });
        helper.runAfterDelay(400, () -> {
            int[] n = new int[2];
            for (var subLevel : SubLevelContainer.getContainer(world).getAllSubLevels()) {
                if (!(subLevel instanceof ServerSubLevel craft) || craft.isRemoved() || Math.hypot(craft.logicalPose().position().x() - deep.x, craft.logicalPose().position().z() - deep.z) > 16) continue;
                var bounds = craft.getPlot().getBoundingBox();
                if (bounds == null) continue;
                var pos = new BlockPos.MutableBlockPos();
                for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                    BlockState state = craft.getLevel().getBlockState(pos.set(x, y, z));
                    if (state.is(RocketryContent.PRESSURE_HULL.get())) n[0]++;
                    if (state.is(Blocks.IRON_BLOCK)) n[1]++;
                }
                JupiterGameTests.remove(craft);
            }
            hullLeft[0] = n[0];
            ironLeft[0] = n[1];
            JupiterGameTests.force(world, at, false);
            System.out.println("COSMOS_TEST: pressure hull: after 19 s 1,200 blocks deep in Jupiter " + n[0] + " of 6 hull blocks and " + n[1] + " of 3 iron are left");
            helper.assertTrue(n[1] == 0, "Iron 1,200 blocks deep in Jupiter must be crushed: " + n[1] + " of 3 left");
            helper.assertTrue(n[0] == 6, "Pressure hull 1,200 blocks deep must hold: " + n[0] + " of 6 left");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void a_cabin_walled_with_pressure_hull_shelters_its_crew(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = new BlockPos(3_704, 120, -2_112);
        JupiterGameTests.force(level, at, true);
        helper.runAfterDelay(10, () -> {
            boolean[] sheltered = new boolean[3];
            for (int k = 0; k < 2; k++) {
                BlockState wall = k == 0 ? RocketryContent.PRESSURE_HULL.get().defaultBlockState() : Blocks.IRON_BLOCK.defaultBlockState();
                BlockPos base = at.offset(k * 8, 0, 0);
                for (int x = 0; x < 3; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 3; z++)
                    level.setBlockAndUpdate(base.offset(x, y, z), x == 1 && z == 1 && (y == 1 || y == 2) ? Blocks.AIR.defaultBlockState() : wall);
                var craft = assembled(level, base, base.offset(2, 3, 2));
                CraftGravity.exempt(craft, true);
                var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ores-cabin-" + k));
                player.moveTo(base.getX() + 1.5, base.getY() + 1.0, base.getZ() + 1.5, 0, 0);
                sheltered[k] = CraftCrush.sheltered(player);
                if (k == 0) {
                    var bounds = craft.getPlot().getBoundingBox();
                    craft.getLevel().setBlock(new BlockPos(bounds.minX(), bounds.minY() + 2, bounds.minZ() + 1), Blocks.AIR.defaultBlockState(), 3);
                    sheltered[2] = CraftCrush.sheltered(player);
                }
                JupiterGameTests.remove(craft);
            }
            JupiterGameTests.force(level, at, false);
            helper.assertTrue(sheltered[0], "A player in a cabin walled with pressure hull must be sheltered from the crush");
            helper.assertTrue(!sheltered[2], "With a wall block gone the cabin must shelter nobody");
            helper.assertTrue(!sheltered[1], "A cabin walled with iron must shelter nobody");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = BATCH)
    public static void aerogel_panels_weigh_a_tenth_of_stone(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = new BlockPos(3_904, 120, -2_212);
        JupiterGameTests.force(level, at, true);
        helper.runAfterDelay(10, () -> {
            double[] mass = new double[2];
            for (int k = 0; k < 2; k++) {
                BlockState block = k == 0 ? RocketryContent.AEROGEL_PANEL.get().defaultBlockState() : Blocks.STONE.defaultBlockState();
                BlockPos base = at.offset(k * 6, 0, 0);
                for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) level.setBlockAndUpdate(base.offset(x, 0, z), block);
                var craft = assembled(level, base, base.offset(2, 0, 2));
                CraftGravity.exempt(craft, true);
                mass[k] = craft.getMassTracker().getMass();
                JupiterGameTests.remove(craft);
            }
            JupiterGameTests.force(level, at, false);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: aerogel: a 3 x 3 slab of aerogel panels weighs %.3f, of stone %.3f", mass[0], mass[1]));
            helper.assertTrue(mass[0] > 0 && mass[0] < 0.15 * mass[1], "Aerogel panels must weigh about a tenth of stone: " + mass[0] + " against " + mass[1]);
            helper.succeed();
        });
    }

    private static int ground(ServerLevel level, int x, int z) {
        return level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
    }
    static ServerSubLevel assembled(ServerLevel level, BlockPos from, BlockPos to) {
        var container = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(container.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
        ServerSubLevel made = null;
        double nearest = 8;
        Vector3d middle = new Vector3d((from.getX() + to.getX() + 1) / 2.0, (from.getY() + to.getY() + 1) / 2.0, (from.getZ() + to.getZ() + 1) / 2.0);
        for (var subLevel : container.getAllSubLevels()) if (!before.contains(subLevel) && subLevel instanceof ServerSubLevel server) {
            double apart = server.logicalPose().position().distance(middle);
            if (apart < nearest) { nearest = apart; made = server; }
        }
        if (made == null) throw new GameTestAssertException("Sable did not make the blocks a craft");
        var handle = RigidBodyHandle.of(made);
        if (handle != null) handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        return made;
    }
    private static LivingEntity pig(ServerLevel level, double x, double y, double z) {
        var pig = EntityType.PIG.create(level);
        pig.moveTo(x, y, z, 0, 0);
        BeltGameTestsAccess.still(pig);
        level.addFreshEntity(pig);
        return pig;
    }
    private static int count(ServerSubLevel craft) {
        if (craft == null || craft.isRemoved()) return 0;
        var bounds = craft.getPlot().getBoundingBox();
        if (bounds == null) return 0;
        int blocks = 0;
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
            if (!craft.getLevel().getBlockState(at.set(x, y, z)).isAir()) blocks++;
        return blocks;
    }

    private static final class BeltGameTestsAccess {
        static void still(Mob mob) {
            var speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.setBaseValue(0);
            mob.setPersistenceRequired();
        }
    }

    private OresCraftGameTests() {}
}
