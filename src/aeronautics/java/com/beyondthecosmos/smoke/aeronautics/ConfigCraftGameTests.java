package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.ParachuteBlock;
import com.beyondthecosmos.smoke.TestSteps;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.sable.CraftAero;
import com.beyondthecosmos.space.sable.CraftCrash;
import dev.egg.dimensionalsable.SubLevelWarper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

/** The world's settings for crafts take hold on crafts in flight. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ConfigCraftGameTests {
    private static final String CRASH_BATCH = "config_crashes", CHUTE_BATCH = "config_chutes";

    @BeforeBatch(batch = CRASH_BATCH) public static void before(ServerLevel level) { CraftCrash.inTests = true; }
    @AfterBatch(batch = CRASH_BATCH) public static void after(ServerLevel level) { CraftCrash.inTests = false; }

    private static final class Changed {
        private final List<Runnable> back = new ArrayList<>();
        <T> Changed set(ModConfigSpec.ConfigValue<T> value, T to) {
            T was = value.get();
            back.add(() -> value.set(was));
            value.set(to);
            return this;
        }
        void close() {
            for (int i = back.size() - 1; i >= 0; i--) back.get(i).run();
            back.clear();
        }
    }

    @GameTest(template = "empty", timeoutTicks = 1600, batch = CRASH_BATCH)
    public static void crash_settings_spare_or_break_crafts_and_their_crew(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos spot = new BlockPos(2_904, 0, -2_912);
        JupiterGameTests.force(level, spot, true);
        Changed changed = new Changed();
        ServerSubLevel[] crafts = new ServerSubLevel[3];
        LivingEntity[] pigs = new LivingEntity[3];
        int[] grounds = new int[3], left = new int[3], crashesBefore = new int[3], crashesAfter = new int[3];
        long[] dropped = new long[3];
        float[] hurt = new float[3];
        Runnable[] drop = new Runnable[3];
        for (int i = 0; i < 3; i++) {
            int k = i;
            drop[k] = () -> {
                int x = spot.getX() + 1 + 8 * k, z = spot.getZ() + 1;
                grounds[k] = BeltGameTests.ground(level, x + 1, z + 1);
                crashesBefore[k] = CraftCrash.crashes;
                crafts[k] = BeltGameTests.drop(helper, level, new BlockPos(x, grounds[k] + 20, z), 0, pigs, k);
                dropped[k] = level.getGameTime();
            };
        }
        TestSteps steps = new TestSteps(helper, 1580, () -> {
            changed.close();
            for (var craft : crafts) JupiterGameTests.remove(craft);
            for (var pig : pigs) if (pig != null) pig.discard();
            JupiterGameTests.force(level, spot, false);
        });
        for (int i = 0; i < 3; i++) {
            int k = i;
            steps.then("slab " + (k + 1) + " let fall", k == 0 ? 60 : 1, () -> {
                switch (k) {
                    case 0 -> changed.set(CosmosConfig.CRASH_SPEED, 50.0);
                    case 1 -> changed.set(CosmosConfig.CRASH_SPEED, CraftCrash.SPEED).set(CosmosConfig.CRASH_SEVERITY, 0.0);
                    default -> changed.set(CosmosConfig.CRASH_SEVERITY, 1.0).set(CosmosConfig.CRASHES_HURT_CREW, false);
                }
                drop[k].run();
            });
            steps.then("slab " + (k + 1) + " down", 30, () -> {
                var craft = crafts[k];
                return BeltGameTests.count(craft) == 0 || craft.logicalPose().position().y() - grounds[k] < 3;
            }, () -> { });
            steps.then("slab " + (k + 1) + " settled", 30, () -> {
                left[k] = BeltGameTests.count(crafts[k]);
                crashesAfter[k] = CraftCrash.crashes;
                hurt[k] = pigs[k].isAlive() ? pigs[k].getMaxHealth() - pigs[k].getHealth() : pigs[k].getMaxHealth();
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: config: slab %d (%s) let fall 20 blocks onto ground at Y %d: %d of 9 blocks left, %d crash(es) (the last at %.1f blocks a second), its pig hurt %.1f",
                        k + 1, k == 0 ? "crashes from 50" : k == 1 ? "nothing breaks" : "crews not hurt", grounds[k], left[k], crashesAfter[k] - crashesBefore[k], CraftCrash.lastSpeed, hurt[k]));
                switch (k) {
                    case 0 -> {
                        helper.assertTrue(left[0] == 9, "With crashes from 50 blocks a second a slab hitting at 20 must stay whole: " + left[0] + " of 9");
                        helper.assertTrue(crashesAfter[0] == crashesBefore[0], "... and no crash must be counted");
                    }
                    case 1 -> {
                        helper.assertTrue(crashesAfter[1] > crashesBefore[1], "At 20 blocks a second with crashes from 10 it must crash");
                        helper.assertTrue(left[1] == 9, "With nothing set to break the crashing slab must stay whole: " + left[1] + " of 9");
                        helper.assertTrue(hurt[1] > hurt[0] + 0.5, "... and its pig must be hurt by the crash: " + hurt[1] + " against " + hurt[0] + " with no crash");
                    }
                    default -> {
                        helper.assertTrue(left[2] < 9, "As tuned a slab crashing at 20 blocks a second must lose blocks: " + left[2] + " of 9");
                        helper.assertTrue(hurt[2] <= hurt[0] + 0.5, "With crews not hurt its pig must be no worse off than with no crash: " + hurt[2] + " against " + hurt[0]);
                    }
                }
                JupiterGameTests.remove(crafts[k]);
                pigs[k].discard();
            });
        }
        steps.start();
    }

    @GameTest(template = "empty", timeoutTicks = 1500, batch = CHUTE_BATCH)
    public static void chute_drag_setting_lets_a_craft_down_slower(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var earth = server.overworld();
        var space = server.getLevel(CelestialBodies.SPACE);
        int x = 14_300, z = 14_000;
        BlockPos build = new BlockPos(-44_000, 100, -52_400), site = new BlockPos(x, 0, z);
        Changed changed = new Changed();
        UUID[] id = new UUID[1];
        int[] ground = new int[1], landedAt = {-1};
        double[] mass = new double[1];
        List<double[]> track = new ArrayList<>();
        JupiterGameTests.force(space, build, true);
        JupiterGameTests.force(earth, site, true);
        TestSteps steps = new TestSteps(helper, 1480, () -> {
            changed.close();
            for (var level : new ServerLevel[] {earth, space}) {
                var left = id[0] == null ? null : JupiterGameTests.find(level, id[0]);
                if (left != null) JupiterGameTests.remove(left);
            }
            JupiterGameTests.force(earth, site, false);
            JupiterGameTests.force(space, build, false);
        });
        steps.then("made and carried down", 20, () -> {
            changed.set(CosmosConfig.PARACHUTE_DRAG, 4.0);
            for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++)
                ground[0] = Math.max(ground[0], earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz));
            var made = AeronauticsGameTests.chuteCraft(space, build, false, new boolean[][] {{false, true}});
            id[0] = made.getUniqueId();
            mass[0] = made.getMassTracker().getMass();
            SubLevelWarper.warpConnectedSubLevels(made, earth, new Vector3d(x + 1.5, ground[0] + 40.5, z + 1.5));
        });
        steps.then("down", 2, () -> {
            var craft = id[0] == null ? null : JupiterGameTests.find(earth, id[0]);
            if (craft == null) return false;
            var velocity = RigidBodyHandle.of(craft).getLinearVelocity(new Vector3d());
            double gap = craft.boundingBox().minY() - ground[0];
            track.add(new double[] {earth.getGameTime(), gap, velocity.y});
            if (landedAt[0] < 0 && gap < 0.4 && track.size() > 8) landedAt[0] = track.size() - 1;
            return landedAt[0] >= 0 && track.size() > landedAt[0] + 20;
        }, () -> {
            var main = JupiterGameTests.find(earth, id[0]) == null ? null : AeronauticsGameTests.chute(earth, JupiterGameTests.find(earth, id[0]), ParachuteBlock.Kind.MAIN);
            double touchdown = 0, halfway = Double.NaN;
            for (int j = Math.max(0, landedAt[0] - 4); j < landedAt[0]; j++) touchdown = Math.max(touchdown, Math.abs(track.get(j)[2]));
            for (double[] at : track) if (at[1] < 20.5 && at[1] > 19.5) halfway = Math.abs(at[2]);
            double density = Atmosphere.groundDensity(Atmosphere.EARTH, ground[0] + 2);
            double planned = Math.sqrt(2 * mass[0] * 11 / (density * ParachuteBlock.Kind.MAIN.area));
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: config: a light craft (mass %.2f) under one main chute at four times the drag: falling %.2f blocks a second 20 up "
                    + "(one main's planning number %.2f), touched down at %.2f; the chute %s", mass[0], halfway, planned, touchdown, main == null ? "gone" : main.stage().name().toLowerCase(Locale.ROOT)));
            helper.assertTrue(main != null && main.stage() != ParachuteBlock.Stage.TORN, "The chute must have opened and held");
            helper.assertTrue(halfway < 0.7 * planned && halfway > 0.3 * planned, "At four times the drag it must fall about half as fast as one main's planning number: " + halfway + " against " + planned);
            helper.assertTrue(touchdown < 0.7 * planned, "... and touch down slower than that: " + touchdown);
        });
        steps.start();
    }

    @GameTest(template = "empty", batch = CHUTE_BATCH)
    public static void heat_shield_life_setting_slows_the_ablator(GameTestHelper helper) {
        double rate = 1.0 / 60;
        Changed changed = new Changed();
        try {
            double tuned = CraftAero.ablatedInTick(rate);
            helper.assertTrue(Math.abs(tuned - rate / 20) < 1e-12, "As tuned a shield must burn its rate a twentieth a tick: " + tuned);
            changed.set(CosmosConfig.HEAT_SHIELD_LIFE, 2.0);
            double longer = CraftAero.ablatedInTick(rate);
            changed.set(CosmosConfig.HEAT_SHIELD_LIFE, 0.25);
            double shorter = CraftAero.ablatedInTick(rate);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: config: a shield burning a whole shield a minute burns %.6f a tick as tuned, %.6f lasting twice as long, %.6f at a quarter",
                    tuned, longer, shorter));
            helper.assertTrue(Math.abs(longer - tuned / 2) < 1e-12, "Lasting twice as long it must burn half as fast: " + longer);
            helper.assertTrue(Math.abs(shorter - tuned * 4) < 1e-12, "At a quarter of the life it must burn four times as fast: " + shorter);
        } finally {
            changed.close();
        }
        helper.succeed();
    }

    private ConfigCraftGameTests() {}
}
