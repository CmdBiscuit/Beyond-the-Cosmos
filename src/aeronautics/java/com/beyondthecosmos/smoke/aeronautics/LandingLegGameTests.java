package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.LandingStrutBlock;
import com.beyondthecosmos.rocketry.LandingStrutBlockEntity;
import com.beyondthecosmos.rocketry.LandingStruts;
import com.beyondthecosmos.rocketry.RcsThrusterBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.SideLandingStrutBlock;
import com.beyondthecosmos.rocketry.sable.SableLandingStruts;
import com.beyondthecosmos.smoke.TestSteps;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CraftCrash;
import com.mojang.authlib.GameProfile;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Landing legs on real crafts. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LandingLegGameTests {
    private static final String BATCH = "landing_legs";
    @BeforeBatch(batch = BATCH) public static void before(ServerLevel level) { CraftCrash.inTests = true; }
    @AfterBatch(batch = BATCH) public static void after(ServerLevel level) { CraftCrash.inTests = false; }

    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void legs_of_each_size_set_a_craft_down_on_earths_flat_ground(GameTestHelper helper) {
        land(helper, helper.getLevel(), new BlockPos(4_404, 200, -2_612), false, "Earth's flat ground");
    }
    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void legs_of_each_size_stand_a_craft_on_an_earth_slope(GameTestHelper helper) {
        land(helper, helper.getLevel(), new BlockPos(4_404, 200, -3_012), true, "an Earth slope");
    }
    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void legs_of_each_size_set_a_craft_down_on_the_moons_flat_ground(GameTestHelper helper) {
        land(helper, helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION), new BlockPos(6_000, 0, 6_400), false, "the Moon's flat ground");
    }
    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void legs_of_each_size_stand_a_craft_on_a_moon_slope(GameTestHelper helper) {
        land(helper, helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION), new BlockPos(6_000, 0, 6_800), true, "a Moon slope");
    }
    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void side_legs_of_each_size_set_a_craft_down_on_earths_flat_ground(GameTestHelper helper) {
        land(helper, helper.getLevel(), new BlockPos(4_404, 200, -5_012), false, true, "Earth's flat ground");
    }
    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void side_legs_of_each_size_stand_a_craft_on_an_earth_slope(GameTestHelper helper) {
        land(helper, helper.getLevel(), new BlockPos(4_404, 200, -5_412), true, true, "an Earth slope");
    }
    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void side_legs_of_each_size_set_a_craft_down_on_the_moons_flat_ground(GameTestHelper helper) {
        land(helper, helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION), new BlockPos(6_000, 0, 7_200), false, true, "the Moon's flat ground");
    }

    private static void land(GameTestHelper helper, ServerLevel level, BlockPos at, boolean stepped, String where) { land(helper, level, at, stepped, false, where); }
    private static void land(GameTestHelper helper, ServerLevel level, BlockPos at, boolean stepped, boolean side, String where) {
        Lander[] landers = new Lander[3];
        for (int k = 0; k < 3; k++) landers[k] = new Lander(LandingStrutBlock.Size.values()[k], at.offset(k * 24, 0, 0), side);
        double g = DimensionPhysicsData.getGravity(level).length();
        long[] madeAt = {0};
        int[] still = new int[3];
        Vector3d[] restedAt = new Vector3d[3], lateAt = new Vector3d[3];
        Quaterniond[] lateTurn = new Quaterniond[3];
        Runnable cleanUp = () -> {
            for (var lander : landers) {
                JupiterGameTests.remove(JupiterGameTests.find(level, lander.id));
                JupiterGameTests.force(level, lander.spot, false);
            }
        };
        for (var lander : landers) JupiterGameTests.force(level, lander.spot, true);
        new TestSteps(helper, 860, cleanUp)
                .then("the ground's chunks loaded", 2, () -> loaded(level, landers), () -> {
                    for (var lander : landers) {
                        lander.groundAt(level, stepped);
                        build(level, lander, (int) Math.ceil(lander.highest(stepped) + lander.footDrop() + (stepped ? 0 : 1)), false);
                    }
                    madeAt[0] = level.getGameTime();
                })
                .then("every craft at rest on its legs (half a second still)", 5, () -> {
                    boolean all = true;
                    for (int k = 0; k < 3; k++) all &= still(level, landers[k], still, k);
                    return level.getGameTime() - madeAt[0] > 500 || all;
                }, () -> {
                    for (int k = 0; k < 3; k++) {
                        var craft = JupiterGameTests.find(level, landers[k].id);
                        restedAt[k] = craft == null ? null : new Vector3d(craft.logicalPose().position());
                    }
                })
                .then("four and a half seconds later", 90, () -> {
                    for (int k = 0; k < 3; k++) {
                        var craft = JupiterGameTests.find(level, landers[k].id);
                        lateAt[k] = craft == null ? null : new Vector3d(craft.logicalPose().position());
                        lateTurn[k] = craft == null ? null : new Quaterniond(craft.logicalPose().orientation());
                    }
                })
                .then("half a second later", 10, () -> {
                    List<String> wrong = new ArrayList<>();
                    for (int k = 0; k < 3; k++) {
                        var lander = landers[k];
                        var size = lander.size;
                        String name = "the " + size.id + (side ? " side" : "") + " legs' craft on " + where;
                        var craft = JupiterGameTests.find(level, lander.id);
                        if (craft == null) { wrong.add(name + " is gone"); continue; }
                        var legs = legs(level, craft);
                        double mass = craft.getMassTracker().getMass(), total = 0, drift = restedAt[k] == null ? Double.NaN : restedAt[k].distance(craft.logicalPose().position());
                        StringBuilder each = new StringBuilder();
                        for (var leg : legs) {
                            total += leg.force;
                            Vector3d face = world(craft, leg.root());
                            double top = lander.groundUnder(face.x, 0.5, stepped), gap = face.y - top;
                            double expected = (leg.extension() - leg.load * leg.travel()) * Math.cos(Math.toRadians(leg.angle()));
                            each.append(String.format(Locale.ROOT, " [out %.3f%s, in %.3f of its travel, %.1f pushing, its %s %.3f over the ground%s%s%s]", leg.extension(),
                                    side ? String.format(Locale.ROOT, " at %.1f degrees", leg.angle()) : "", leg.load, leg.force, side ? "hinge" : "housing", gap,
                                    leg.grounded ? "" : ", off the ground", leg.bottomed ? ", BOTTOMED" : "", leg.broken ? ", BROKEN" : ""));
                            if (side && Math.abs(leg.angle() - LandingStrutBlockEntity.DOWN_ANGLE) > 1.0E-6) wrong.add(name + ": a side leg is not all the way down: " + leg.angle() + " degrees");
                            if (!leg.grounded || leg.bottomed || leg.broken) wrong.add(name + ": a leg " + (leg.broken ? "broke off" : leg.bottomed ? "is bottomed out" : "is off the ground"));
                            if (gap < 0.2) wrong.add(name + ": a housing is down on the ground (" + String.format(Locale.ROOT, "%.3f", gap) + " over it)");
                            if (!stepped) {
                                double share = mass * g / 4 / (leg.spring() * size.travel);
                                if (Math.abs(leg.load - share) > Math.max(0.25 * share, 0.01))
                                    wrong.add(String.format(Locale.ROOT, "%s: a leg is in %.3f of its travel, its spring has %.3f for a quarter of the craft's weight", name, leg.load, share));
                                if (Math.abs(gap - expected) > 0.1)
                                    wrong.add(String.format(Locale.ROOT, "%s: a %s stands %.3f over the ground, its leg out %.3f less %.3f in (%.3f expected)", name, side ? "hinge" : "housing",
                                            gap, leg.extension(), leg.load * leg.travel(), expected));
                            }
                        }
                        var pose = craft.logicalPose();
                        double speed = lateAt[k] == null ? Double.NaN : Math.max(lateAt[k].distance(pose.position()), turned(lateTurn[k], new Quaterniond(pose.orientation()))) / 0.5;
                        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: legs: %s: mass %.1f in %.2f blocks a second squared (weight %.1f), its legs push %.1f; moving %.3f over the last half second,"
                                + " slid %.3f in the five seconds since it came to rest; %d of %d blocks;%s", name, mass, g, mass * g, total, speed, drift, blocks(craft), lander.blocks, each));
                        if (legs.size() != 4) wrong.add(name + ": " + legs.size() + " of its 4 legs are there");
                        if (blocks(craft) != lander.blocks) wrong.add(name + " lost blocks: " + blocks(craft) + " of " + lander.blocks);
                        if (!(speed < 0.05)) wrong.add(String.format(Locale.ROOT, "%s must be at rest on its legs: moving %.3f blocks a second", name, speed));
                        if (!(drift < 0.02)) wrong.add(String.format(Locale.ROOT, "%s must not slide: %.3f blocks in five seconds", name, drift));
                        if (Math.abs(total - mass * g) > 0.12 * mass * g)
                            wrong.add(String.format(Locale.ROOT, "%s: its legs must hold its weight, %.1f: they push %.1f", name, mass * g, total));
                    }
                    helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
                })
                .start();
    }

    @GameTest(template = "empty", timeoutTicks = 1000, batch = BATCH)
    public static void the_suspension_settings_change_how_a_craft_stands(GameTestHelper helper) {
        var level = helper.getLevel();
        var lander = new Lander(LandingStrutBlock.Size.MEDIUM, new BlockPos(4_404, 200, -3_412));
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "legs-settings"));
        long[] madeAt = {0};
        int[] still = {0};
        double[] before = new double[2], stiffer = new double[1];
        Runnable cleanUp = () -> {
            JupiterGameTests.remove(JupiterGameTests.find(level, lander.id));
            JupiterGameTests.force(level, lander.spot, false);
        };
        JupiterGameTests.force(level, lander.spot, true);
        new TestSteps(helper, 960, cleanUp)
                .then("the ground's chunks loaded", 2, () -> loaded(level, lander), () -> {
                    lander.groundAt(level, false);
                    build(level, lander, (int) Math.ceil(lander.highest(false) + lander.size.reach + 1), false);
                    madeAt[0] = level.getGameTime();
                })
                .then("the craft at rest on its legs", 60, () -> still(level, lander, still, 0) || level.getGameTime() - madeAt[0] > 400, () -> {
                    var craft = craft(helper, level, lander);
                    before[0] = meanLoad(level, craft);
                    before[1] = meanGap(level, craft, lander);
                    send(helper, level, player, craft, 2, LandingStrutBlockEntity.DAMPING, 1);
                    still[0] = 0;
                    for (var leg : legs(level, craft))
                        helper.assertTrue(leg.stiffness() == 2, "Copied to all its craft's legs, every leg must take the new stiffness: " + leg.stiffness());
                })
                .then("at rest on its stiffer legs", 40, () -> still(level, lander, still, 0), () -> {
                    var craft = craft(helper, level, lander);
                    stiffer[0] = meanLoad(level, craft);
                    send(helper, level, player, craft, 2, LandingStrutBlockEntity.DAMPING, 0.5f);
                    still[0] = 0;
                })
                .then("at rest at half its ride height", 40, () -> still(level, lander, still, 0) && allOut(level, lander), () -> {
                    var craft = craft(helper, level, lander);
                    double gap = meanGap(level, craft, lander), load = meanLoad(level, craft);
                    var legs = legs(level, craft);
                    double out = legs.stream().mapToDouble(LandingStrutBlockEntity::extension).average().orElse(Double.NaN);
                    double expected = out - load * Math.min(lander.size.travel, out - 0.03);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: legs: settings: at the usual stiffness the medium legs are in %.3f of their travel, the housings %.3f over the ground; twice as stiff, in %.3f;"
                            + " at half their ride height out %.3f, the housings %.3f over the ground (%.3f expected)", before[0], before[1], stiffer[0], out, gap, expected));
                    helper.assertTrue(stiffer[0] > 0.4 * before[0] && stiffer[0] < 0.62 * before[0],
                            "Twice as stiff, the legs must go in about half as far: " + stiffer[0] + " of their travel, " + before[0] + " before");
                    helper.assertTrue(Math.abs(out - 1) < 0.01, "At half their ride height medium legs must be out a block: " + out);
                    helper.assertTrue(Math.abs(gap - expected) < 0.1, "The housings must stand over the ground by the legs' reach less how far they are in: " + gap + ", " + expected + " expected");
                    helper.assertTrue(before[1] - gap > 0.7, "At half its ride height the craft must stand lower, a block less what its stiffer legs sink in: " + before[1] + " then " + gap);
                    for (var leg : legs) helper.assertTrue(leg.grounded && !leg.stalled(), "Every leg must stand on the ground, none held: grounded " + leg.grounded + ", stalled " + leg.stalled());
                })
                .start();
    }

    @GameTest(template = "empty", timeoutTicks = 1000, batch = BATCH)
    public static void the_gear_key_at_the_panel_puts_every_leg_up_and_down(GameTestHelper helper) {
        var level = helper.getLevel();
        var lander = new Lander(LandingStrutBlock.Size.MEDIUM, new BlockPos(4_404, 200, -3_812));
        ServerPlayer pilot = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "legs-pilot"));
        long[] madeAt = {0};
        int[] still = {0};
        double[] gaps = new double[2];
        Runnable cleanUp = () -> {
            RocketControl.TEST_PILOTS.remove(pilot.getUUID());
            JupiterGameTests.remove(JupiterGameTests.find(level, lander.id));
            JupiterGameTests.force(level, lander.spot, false);
        };
        JupiterGameTests.force(level, lander.spot, true);
        new TestSteps(helper, 960, cleanUp)
                .then("the ground's chunks loaded", 2, () -> loaded(level, lander), () -> {
                    lander.groundAt(level, false);
                    build(level, lander, (int) Math.ceil(lander.highest(false) + lander.size.reach + 1), true);
                    madeAt[0] = level.getGameTime();
                })
                .then("the craft at rest on its legs", 60, () -> still(level, lander, still, 0) || level.getGameTime() - madeAt[0] > 400, () -> {
                    var craft = craft(helper, level, lander);
                    var panel = panelOf(craft);
                    helper.assertTrue(panel != null, "The craft must have its control panel");
                    gaps[0] = meanGap(level, craft, lander);
                    Vector3d at = world(craft, Vec3.atCenterOf(panel.getBlockPos()));
                    pilot.moveTo(at.x + 1.5, at.y - 0.5, at.z, 0, 0);
                    RocketControl.TEST_PILOTS.add(pilot.getUUID());
                    panel.setPilot(pilot.getUUID());
                    LandingStruts.gear(pilot, panel.getBlockPos());
                    still[0] = 0;
                    for (var leg : legs(level, craft)) helper.assertTrue(!leg.deployed(), "G at the panel must put every leg of its craft up");
                })
                .then("down on its housings", 30, () -> still(level, lander, still, 0) && legs(level, craft(helper, level, lander)).stream().allMatch(leg -> leg.extension() == 0), () -> {
                    var craft = craft(helper, level, lander);
                    gaps[1] = meanGap(level, craft, lander);
                    helper.assertTrue(Math.abs(gaps[1]) < 0.15, "With its legs up the craft must rest on its housings: they stand " + gaps[1] + " over the ground");
                    for (var leg : legs(level, craft)) helper.assertTrue(!leg.grounded, "A leg up in its housing must not stand on the ground");
                    Component said = LandingStruts.press(panelOf(craft));
                    helper.assertTrue(said.getContents() instanceof TranslatableContents words && words.getKey().equals("message.beyondthecosmos.gear_down")
                            && words.getArgs().length == 1 && String.valueOf(words.getArgs()[0]).equals("4"), "G again must put the craft's four legs down, and say so: " + said.getString());
                    still[0] = 0;
                })
                .then("lifted back up on its legs", 30, () -> still(level, lander, still, 0) && allOut(level, lander), () -> {
                    var craft = craft(helper, level, lander);
                    double gap = meanGap(level, craft, lander);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: legs: gear: the craft's housings %.3f over the ground on its legs, %.3f with them up, %.3f down again", gaps[0], gaps[1], gap));
                    helper.assertTrue(Math.abs(gap - gaps[0]) < 0.1, "Down again, the legs must lift the craft back to where it stood: " + gap + ", " + gaps[0] + " before");
                    for (var leg : legs(level, craft)) helper.assertTrue(leg.deployed() && leg.grounded && !leg.stalled(), "Every leg must be down and standing, none held");
                })
                .start();
    }

    @GameTest(template = "empty", timeoutTicks = 1000, batch = BATCH)
    public static void side_legs_fold_up_flat_and_swing_back_down_with_the_gear_key(GameTestHelper helper) {
        var level = helper.getLevel();
        var lander = new Lander(LandingStrutBlock.Size.MEDIUM, new BlockPos(4_404, 200, -5_812), true);
        ServerPlayer pilot = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "side-legs-pilot"));
        long[] madeAt = {0};
        int[] still = {0};
        double[] hinges = new double[2];
        Runnable cleanUp = () -> {
            RocketControl.TEST_PILOTS.remove(pilot.getUUID());
            JupiterGameTests.remove(JupiterGameTests.find(level, lander.id));
            JupiterGameTests.force(level, lander.spot, false);
        };
        JupiterGameTests.force(level, lander.spot, true);
        new TestSteps(helper, 960, cleanUp)
                .then("the ground's chunks loaded", 2, () -> loaded(level, lander), () -> {
                    lander.groundAt(level, false);
                    build(level, lander, (int) Math.ceil(lander.highest(false) + lander.footDrop() + 1), true);
                    madeAt[0] = level.getGameTime();
                })
                .then("the craft at rest on its side legs", 60, () -> still(level, lander, still, 0) || level.getGameTime() - madeAt[0] > 400, () -> {
                    var craft = craft(helper, level, lander);
                    var panel = panelOf(craft);
                    helper.assertTrue(panel != null, "The craft must have its control panel");
                    hinges[0] = meanGap(level, craft, lander);
                    for (var leg : legs(level, craft))
                        helper.assertTrue(leg.side() && leg.grounded && Math.abs(leg.angle() - LandingStrutBlockEntity.DOWN_ANGLE) < 1.0E-6,
                                "Every side leg must stand on the ground swung all the way down: grounded " + leg.grounded + ", at " + leg.angle() + " degrees");
                    Vector3d at = world(craft, Vec3.atCenterOf(panel.getBlockPos()));
                    pilot.moveTo(at.x + 1.5, at.y - 0.5, at.z, 0, 0);
                    RocketControl.TEST_PILOTS.add(pilot.getUUID());
                    panel.setPilot(pilot.getUUID());
                    LandingStruts.gear(pilot, panel.getBlockPos());
                    still[0] = 0;
                    for (var leg : legs(level, craft)) helper.assertTrue(!leg.deployed(), "G at the panel must put every side leg up");
                })
                .then("folded up flat, the craft down on its deck", 30, () -> still(level, lander, still, 0) && allOut(level, lander), () -> {
                    var craft = craft(helper, level, lander);
                    hinges[1] = meanGap(level, craft, lander);
                    double onDeck = SideLandingStrutBlock.hingeUp(lander.size) / 16.0;
                    helper.assertTrue(Math.abs(hinges[1] - onDeck) < 0.15, "With its side legs folded the craft must rest on its deck: their hinges stand " + hinges[1]
                            + " over the ground, " + onDeck + " expected");
                    for (var leg : legs(level, craft)) helper.assertTrue(!leg.grounded && Math.abs(leg.angle() - LandingStrutBlockEntity.UP_ANGLE) < 1.0E-6,
                            "A side leg folded up flat must touch nothing: grounded " + leg.grounded + ", at " + leg.angle() + " degrees");
                    Component said = LandingStruts.press(panelOf(craft));
                    helper.assertTrue(said.getContents() instanceof TranslatableContents words && words.getKey().equals("message.beyondthecosmos.gear_down")
                            && words.getArgs().length == 1 && String.valueOf(words.getArgs()[0]).equals("4"), "G again must put the craft's four side legs down, and say so: " + said.getString());
                    still[0] = 0;
                })
                .then("swung back down, the craft lifted", 30, () -> still(level, lander, still, 0) && allOut(level, lander), () -> {
                    var craft = craft(helper, level, lander);
                    double hinge = meanGap(level, craft, lander);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: legs: side gear: the side legs' hinges %.3f over the ground, %.3f folded up, %.3f down again", hinges[0], hinges[1], hinge));
                    helper.assertTrue(Math.abs(hinge - hinges[0]) < 0.1, "Down again, the side legs must lift the craft back to where it stood: " + hinge + ", " + hinges[0] + " before");
                    for (var leg : legs(level, craft)) helper.assertTrue(leg.deployed() && leg.grounded && !leg.stalled() && Math.abs(leg.angle() - LandingStrutBlockEntity.DOWN_ANGLE) < 1.0E-6,
                            "Every side leg must be down, standing and swung all the way, none held: grounded " + leg.grounded + ", stalled " + leg.stalled() + ", at " + leg.angle() + " degrees");
                })
                .start();
    }

    @GameTest(template = "empty", timeoutTicks = 700, batch = BATCH)
    public static void legs_that_bottom_out_too_fast_break_off(GameTestHelper helper) {
        var level = helper.getLevel();
        var lander = new Lander(LandingStrutBlock.Size.SMALL, new BlockPos(4_404, 200, -4_212));
        long[] madeAt = {0};
        int[] brokenBefore = {0};
        Runnable cleanUp = () -> {
            JupiterGameTests.remove(JupiterGameTests.find(level, lander.id));
            JupiterGameTests.force(level, lander.spot, false);
        };
        JupiterGameTests.force(level, lander.spot, true);
        new TestSteps(helper, 660, cleanUp)
                .then("the ground's chunks loaded", 2, () -> loaded(level, lander), () -> {
                    lander.groundAt(level, false);
                    brokenBefore[0] = SableLandingStruts.broken;
                    build(level, lander, (int) Math.ceil(lander.highest(false) + lander.size.reach + 30), false);
                    madeAt[0] = level.getGameTime();
                })
                .then("the craft down", 40, () -> {
                    var craft = JupiterGameTests.find(level, lander.id);
                    return craft == null || legs(level, craft).size() < 4 || level.getGameTime() - madeAt[0] > 400;
                }, () -> {
                    var craft = JupiterGameTests.find(level, lander.id);
                    int left = craft == null ? 0 : legs(level, craft).size();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: legs: a craft on small legs let go 30 blocks over the ground has %d of its 4 legs left (%d broken off); last crash %.1f blocks a second",
                            left, SableLandingStruts.broken - brokenBefore[0], CraftCrash.lastSpeed));
                    helper.assertTrue(left < 4 && SableLandingStruts.broken > brokenBefore[0], "Small legs bottoming out at some 25 blocks a second must break off: " + left + " of 4 left");
                })
                .start();
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = BATCH)
    public static void legs_push_nothing_in_space(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var lander = new Lander(LandingStrutBlock.Size.MEDIUM, AeronauticsGameTests.quiet(space, 48));
        long[] outAt = {0};
        Vector3d[] letGo = new Vector3d[1], atOut = new Vector3d[1];
        Runnable cleanUp = () -> {
            JupiterGameTests.remove(JupiterGameTests.find(space, lander.id));
            JupiterGameTests.force(space, lander.spot, false);
        };
        JupiterGameTests.force(space, lander.spot, true);
        new TestSteps(helper, 560, cleanUp)
                .then("the platform's chunks loaded", 2, () -> loaded(space, lander), () -> {
                    lander.groundAt(space, false);
                    build(space, lander, (int) Math.round(lander.highest(false)) + 1, false);
                    letGo[0] = new Vector3d(craft(helper, space, lander).logicalPose().position());
                })
                .then("its legs all the way out", 1, () -> legs(space, craft(helper, space, lander)).size() == 4 && allOut(space, lander), () -> {
                    outAt[0] = space.getGameTime();
                    atOut[0] = new Vector3d(craft(helper, space, lander).logicalPose().position());
                })
                .then("two seconds on", 1, () -> space.getGameTime() - outAt[0] >= 40, () -> {
                    var craft = craft(helper, space, lander);
                    var legs = legs(space, craft);
                    double drift = letGo[0].distance(craft.logicalPose().position()), total = 0;
                    double seconds = (space.getGameTime() - outAt[0]) / 20.0, average = atOut[0].distance(craft.logicalPose().position()) / seconds;
                    StringBuilder each = new StringBuilder();
                    for (var leg : legs) {
                        total += leg.force;
                        each.append(String.format(Locale.ROOT, " [out %.3f, in %.3f of its travel, %.1f pushing, its housing %.3f over the platform%s]", leg.extension(), leg.load, leg.force,
                                world(craft, leg.footFace()).y - lander.top(0, false), leg.grounded ? ", ON THE GROUND" : ""));
                    }
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: legs: in space: a medium-legged craft let go a block over a platform, its legs out a block into it, pushing %.1f;"
                            + " %.3f blocks a second on average with them out, %.3f from where it was let go two seconds on; %d of %d blocks;%s", total, average, drift, blocks(craft), lander.blocks, each));
                    helper.assertTrue(legs.size() == 4, "The craft must have its 4 legs: " + legs.size());
                    for (var leg : legs) {
                        helper.assertTrue(Math.abs(leg.extension() - lander.size.reach) < 1.0E-3, "In space a leg goes all the way out, nothing stopping it: " + leg.extension());
                        helper.assertTrue(!leg.grounded && leg.force == 0 && leg.load == 0 && !leg.bottomed && !leg.broken,
                                "In space a leg must push nothing, a block into the platform as it is: grounded " + leg.grounded + ", pushing " + leg.force + ", in " + leg.load);
                    }
                    helper.assertTrue(average < 0.4 && drift < 0.5, String.format(Locale.ROOT,
                            "Its legs pushing nothing, the craft must hang where it was let go: it went %.3f blocks a second on average with its legs out, and is %.3f from where it was let go", average, drift));
                    helper.assertTrue(blocks(craft) == lander.blocks, "The craft must keep its blocks: " + blocks(craft) + " of " + lander.blocks);
                })
                .start();
    }

    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void legs_from_before_they_were_sprung_spring_up_once_loaded(GameTestHelper helper) {
        var level = helper.getLevel();
        var lander = new Lander(LandingStrutBlock.Size.MEDIUM, new BlockPos(4_404, 200, -4_612));
        int[] still = {0};
        long[] loadedAt = {0};
        double[] down = {Double.NaN};
        List<BlockPos> old = new ArrayList<>();
        Runnable cleanUp = () -> {
            JupiterGameTests.remove(JupiterGameTests.find(level, lander.id));
            JupiterGameTests.force(level, lander.spot, false);
        };
        JupiterGameTests.force(level, lander.spot, true);
        new TestSteps(helper, 860, cleanUp)
                .then("the ground's chunks loaded", 2, () -> loaded(level, lander), () -> {
                    lander.groundAt(level, false);
                    build(level, lander, (int) Math.round(lander.highest(false)), false);
                    old.addAll(legBlocks(craft(helper, level, lander)));
                    helper.assertTrue(old.size() == 4, "The craft must have its 4 legs' blocks: " + old.size());
                    for (var pos : old) level.getChunkAt(pos).removeBlockEntity(pos);
                })
                .then("a second on, down on its housings", 20, () -> {
                    var craft = craft(helper, level, lander);
                    for (var pos : old) helper.assertTrue(!level.getChunkAt(pos).getBlockEntities().containsKey(pos),
                            "A leg's block entity taken away must stay away till its chunk loads: one is back at " + pos.toShortString());
                    helper.assertTrue(legs(level, craft).isEmpty(), "Legs with no block entity must not be known: " + legs(level, craft).size() + " are");
                    down[0] = old.stream().mapToDouble(pos -> world(craft, footFace(pos)).y - lander.top(0, false)).average().orElse(Double.NaN);
                    helper.assertTrue(Math.abs(down[0]) < 0.15, "Its legs not known, the craft must rest on its housings: they stand " + down[0] + " over the ground");
                    Set<LevelChunk> chunks = new LinkedHashSet<>();
                    for (var pos : old) chunks.add(level.getChunkAt(pos));
                    for (var chunk : chunks) LandingStruts.chunkLoaded(new ChunkEvent.Load(chunk, false));
                    loadedAt[0] = level.getGameTime();
                    still[0] = 0;
                })
                .then("standing on its legs", 5, () -> still(level, lander, still, 0) && allOut(level, lander) || level.getGameTime() - loadedAt[0] > 400, () -> {
                    var craft = craft(helper, level, lander);
                    var legs = legs(level, craft);
                    double gap = meanGap(level, craft, lander), load = meanLoad(level, craft);
                    double out = legs.stream().mapToDouble(LandingStrutBlockEntity::extension).average().orElse(Double.NaN);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: legs: from before legs were sprung: the craft down on its housings (%.3f over the ground), its legs not known;"
                            + " its chunks loaded, %d of its 4 legs given their block entities, out %.3f and in %.3f of their travel, the housings %.3f over the ground", down[0], legs.size(), out, load, gap));
                    helper.assertTrue(legs.size() == 4, "Its chunks loaded, each of its 4 legs must be given its block entity: " + legs.size() + " are known");
                    for (var pos : old) helper.assertTrue(level.getChunkAt(pos).getBlockEntities().get(pos) instanceof LandingStrutBlockEntity, "A leg must have its block entity at " + pos.toShortString());
                    for (var leg : legs) helper.assertTrue(leg.deployed() && leg.grounded && !leg.stalled() && !leg.bottomed && !leg.broken,
                            "Every leg must be down, standing on the ground: deployed " + leg.deployed() + ", grounded " + leg.grounded + ", stalled " + leg.stalled() + ", bottomed " + leg.bottomed);
                    helper.assertTrue(Math.abs(out - lander.size.reach) < 0.01, "Given their block entities the legs must go all the way out: " + out);
                    helper.assertTrue(Math.abs(gap - (out - load * lander.size.travel)) < 0.1 && gap > 1.5,
                            "The legs must lift the craft onto them, its housings over the ground by their reach less how far they are in: " + gap);
                })
                .start();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = BATCH)
    public static void in_a_world_radial_out_is_up_and_a_slow_bounce_turns_no_hold_over(GameTestHelper helper) {
        var moon = helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION);
        var at = new Vector3d(6_000, 100, 7_600);
        for (var way : List.of(new Vector3d(), new Vector3d(0, -5, 0), new Vector3d(30, 2, 4), new Vector3d(1, 3, 0))) {
            var out = RcsThrusterBlockEntity.aim(moon, ControlPanelBlockEntity.HOLD_RADIAL_OUT, null, at, way);
            var in = RcsThrusterBlockEntity.aim(moon, ControlPanelBlockEntity.HOLD_RADIAL_IN, null, at, way);
            helper.assertTrue(out != null && out.distance(0, 1, 0) < 1.0E-9, "In a world radial out must be straight up, going " + way + ": " + out);
            helper.assertTrue(in != null && in.distance(0, -1, 0) < 1.0E-9, "In a world radial in must be straight down, going " + way + ": " + in);
        }
        var falling = RcsThrusterBlockEntity.aim(moon, ControlPanelBlockEntity.HOLD_RETROGRADE, null, at, new Vector3d(0, -5, 0));
        helper.assertTrue(falling != null && falling.distance(0, 1, 0) < 1.0E-9, "Falling slowly, retrograde must be up: " + falling);
        var bounced = RcsThrusterBlockEntity.aim(moon, ControlPanelBlockEntity.HOLD_RETROGRADE, null, at, new Vector3d(0.3, 1.5, 0));
        helper.assertTrue(bounced == null, "Going slowly up off a bounce, retrograde must hold steady: " + bounced);
        var climbing = RcsThrusterBlockEntity.aim(moon, ControlPanelBlockEntity.HOLD_RETROGRADE, null, at, new Vector3d(0, 40, 0));
        helper.assertTrue(climbing != null && climbing.distance(0, -1, 0) < 1.0E-9, "Going up fast, retrograde must be down: " + climbing);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 900, batch = BATCH)
    public static void a_lander_holding_retrograde_stays_upright_through_its_touchdown(GameTestHelper helper) {
        var moon = helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION);
        var lander = new Lander(LandingStrutBlock.Size.SMALL, new BlockPos(6_000, 0, 7_600));
        double[] most = {0};
        int[] still = {0};
        long[] touched = {-1};
        Runnable cleanUp = () -> {
            JupiterGameTests.remove(JupiterGameTests.find(moon, lander.id));
            JupiterGameTests.force(moon, lander.spot, false);
        };
        JupiterGameTests.force(moon, lander.spot, true);
        new TestSteps(helper, 860, cleanUp)
                .then("the ground's chunks loaded", 2, () -> loaded(moon, lander), () -> {
                    lander.groundAt(moon, false);
                    build(moon, lander, (int) Math.round(lander.highest(false)) + 7, true, true);
                    var craft = craft(helper, moon, lander);
                    var panel = panelOf(craft);
                    helper.assertTrue(panel != null, "The lander must have its panel");
                    panel.setRcs(true, 0);
                    panel.setHold(true, ControlPanelBlockEntity.HOLD_RETROGRADE, null);
                    var handle = RigidBodyHandle.of(craft);
                    handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                    handle.addLinearAndAngularVelocity(new Vector3d(0.7, -5.5, 0), new Vector3d());
                })
                .then("five seconds from its touchdown", 1, () -> {
                    var craft = craft(helper, moon, lander);
                    if (touched[0] < 0 && legs(moon, craft).stream().anyMatch(leg -> leg.grounded)) touched[0] = moon.getGameTime();
                    if (touched[0] < 0) return false;
                    most[0] = Math.max(most[0], tilt(craft));
                    return moon.getGameTime() - touched[0] >= 100;
                }, () -> {
                    var craft = craft(helper, moon, lander);
                    var panel = panelOf(craft);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: legs: holding retrograde, down on the Moon at 5.5 blocks a second: leant %.1f degrees at most from its touchdown on,"
                            + " %.1f five seconds after; its RCS paired %d", most[0], tilt(craft), panel == null ? -1 : panel.rcsBlocks()));
                    helper.assertTrue(panel != null && panel.rcsBlocks() == 4 && panel.rcs(), "Its RCS must be on, its 4 blocks paired");
                    helper.assertTrue(most[0] < 15, "Holding retrograde the lander must stay upright through its touchdown: it leant " + most[0] + " degrees");
                    still[0] = 0;
                })
                .then("standing", 1, () -> still(moon, lander, still, 0), () -> {
                    double tilt = tilt(craft(helper, moon, lander));
                    helper.assertTrue(tilt < 3, "The lander must stand upright on its legs: it leans " + tilt + " degrees");
                })
                .start();
    }
    private static double tilt(ServerSubLevel craft) {
        return Math.toDegrees(craft.logicalPose().orientation().transform(new Vector3d(0, 1, 0)).angle(new Vector3d(0, 1, 0)));
    }

    private static final class Lander {
        final LandingStrutBlock.Size size;
        final BlockPos spot;
        final boolean side;
        final int width;
        BlockPos base;
        UUID id;
        int blocks;
        Lander(LandingStrutBlock.Size size, BlockPos spot) { this(size, spot, false); }
        Lander(LandingStrutBlock.Size size, BlockPos spot, boolean side) {
            this.size = size;
            this.spot = spot;
            this.side = side;
            this.width = 5 + 2 * size.ordinal();
        }
        double footDrop() {
            return side ? size.reach * Math.cos(Math.toRadians(LandingStrutBlockEntity.DOWN_ANGLE)) - SideLandingStrutBlock.hingeUp(size) / 16.0 : size.reach;
        }
        void groundAt(ServerLevel level, boolean stepped) {
            int top = level.getMinBuildHeight();
            for (int x = -2; x < width + 2; x++) for (int z = -2; z < width + 2; z++)
                top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, spot.getX() + x, spot.getZ() + z));
            base = new BlockPos(spot.getX(), Math.max(spot.getY(), top + 4), spot.getZ());
            for (int i = -2; i < width + 2; i++) {
                int steps = stepped ? (i + 2) / 2 : 0, full = steps / 2;
                for (int z = -2; z < width + 2; z++) {
                    for (int y = 0; y <= full; y++) level.setBlock(base.offset(i, y, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    if (steps % 2 == 1) level.setBlock(base.offset(i, full + 1, z), Blocks.STONE_SLAB.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        double top(int i, boolean stepped) {
            int steps = stepped ? Math.max(0, i + 2) / 2 : 0;
            return base.getY() + 1 + steps / 2 + (steps % 2) * 0.5;
        }
        double highest(boolean stepped) {
            double top = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < width; i++) top = Math.max(top, top(i, stepped));
            return top;
        }
        double groundUnder(double x, double half, boolean stepped) {
            double top = Double.NEGATIVE_INFINITY;
            for (int i = (int) Math.floor(x - half) - base.getX(); i <= (int) Math.floor(x + half) - base.getX(); i++) top = Math.max(top, top(i, stepped));
            return top;
        }
    }

    private static Block legBlock(LandingStrutBlock.Size size) {
        return switch (size) {
            case SMALL -> RocketryContent.SMALL_LANDING_STRUT.get();
            case MEDIUM -> RocketryContent.LANDING_STRUT.get();
            case LARGE -> RocketryContent.LARGE_LANDING_STRUT.get();
        };
    }
    private static Block sideLegBlock(LandingStrutBlock.Size size) {
        return switch (size) {
            case SMALL -> RocketryContent.SMALL_SIDE_LANDING_STRUT.get();
            case MEDIUM -> RocketryContent.MEDIUM_SIDE_LANDING_STRUT.get();
            case LARGE -> RocketryContent.LARGE_SIDE_LANDING_STRUT.get();
        };
    }

    private static void build(ServerLevel level, Lander lander, int y, boolean panel) { build(level, lander, y, panel, false); }
    private static void build(ServerLevel level, Lander lander, int y, boolean panel, boolean rcs) {
        int w = lander.width, iron = lander.size == LandingStrutBlock.Size.LARGE ? w : w - 2;
        BlockPos corner = new BlockPos(lander.base.getX(), y, lander.base.getZ());
        BlockState leg = legBlock(lander.size).defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.DOWN);
        for (int x = 0; x < w; x++) for (int z = 0; z < w; z++) {
            boolean middle = Math.abs(2 * x - (w - 1)) < iron && Math.abs(2 * z - (w - 1)) < iron;
            level.setBlockAndUpdate(corner.offset(x, 0, z), middle ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
        }
        if (lander.side) {
            int m = w / 2;
            Block sideLeg = sideLegBlock(lander.size);
            level.setBlockAndUpdate(corner.offset(m, 0, 0), sideLeg.defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.NORTH));
            level.setBlockAndUpdate(corner.offset(m, 0, w - 1), sideLeg.defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.SOUTH));
            level.setBlockAndUpdate(corner.offset(0, 0, m), sideLeg.defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.WEST));
            level.setBlockAndUpdate(corner.offset(w - 1, 0, m), sideLeg.defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.EAST));
        } else for (int[] c : new int[][] {{0, 0}, {w - 1, 0}, {0, w - 1}, {w - 1, w - 1}}) level.setBlockAndUpdate(corner.offset(c[0], 0, c[1]), leg);
        if (panel) level.setBlockAndUpdate(corner.offset(w / 2, 1, w / 2), RocketryContent.CONTROL_PANEL.get().defaultBlockState());
        if (rcs) {
            var network = ((ControlPanelBlockEntity) level.getBlockEntity(corner.offset(w / 2, 1, w / 2))).network();
            for (var side : Direction.Plane.HORIZONTAL) {
                var spot = corner.offset(w / 2, 0, w / 2).relative(side, w / 2 + 1);
                level.setBlockAndUpdate(spot, RocketryContent.RCS_THRUSTER.get().defaultBlockState().setValue(RcsThrusterBlock.FACING, side));
                ((RcsThrusterBlockEntity) level.getBlockEntity(spot)).pair(network);
            }
        }
        int out = rcs ? 1 : 0;
        var craft = OresCraftGameTests.assembled(level, corner.offset(-out, 0, -out), corner.offset(w - 1 + out, panel ? 1 : 0, w - 1 + out));
        lander.id = craft.getUniqueId();
        lander.blocks = blocks(craft);
    }

    private static boolean loaded(ServerLevel level, Lander... landers) {
        for (var lander : landers)
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                if (!level.hasChunk((lander.spot.getX() >> 4) + dx, (lander.spot.getZ() >> 4) + dz)) return false;
        return true;
    }
    private static ServerSubLevel craft(GameTestHelper helper, ServerLevel level, Lander lander) {
        var craft = JupiterGameTests.find(level, lander.id);
        helper.assertTrue(craft != null, "The " + lander.size.id + " legs' craft must still be there");
        return craft;
    }
    private static List<BlockPos> legBlocks(ServerSubLevel craft) {
        List<BlockPos> legs = new ArrayList<>();
        var bounds = craft.getPlot().getBoundingBox();
        if (bounds == null) return legs;
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
            if (craft.getLevel().getBlockState(at.set(x, y, z)).getBlock() instanceof LandingStrutBlock) legs.add(at.immutable());
        return legs;
    }
    private static Vec3 footFace(BlockPos leg) {
        return new Vec3(leg.getX() + 0.5, leg.getY(), leg.getZ() + 0.5);
    }
    private static List<LandingStrutBlockEntity> legs(ServerLevel level, ServerSubLevel craft) {
        List<LandingStrutBlockEntity> legs = new ArrayList<>();
        for (var leg : LandingStruts.loaded(level)) if (SableCompanion.INSTANCE.getContaining(leg) == craft) legs.add(leg);
        return legs;
    }
    private static double speed(ServerSubLevel craft) {
        var now = craft.logicalPose();
        var was = craft.lastPose();
        double going = new Vector3d(now.position()).distance(was.position()) / 0.05;
        double turning = turned(new Quaterniond(now.orientation()), new Quaterniond(was.orientation())) / 0.05;
        return Math.max(going, turning);
    }
    private static double turned(Quaterniond a, Quaterniond b) {
        return 2 * Math.acos(Math.min(1, Math.abs(a.dot(b))));
    }
    private static boolean still(ServerLevel level, Lander lander, int[] count, int k) {
        count[k] = resting(level, lander) ? count[k] + 1 : 0;
        return count[k] >= 10;
    }
    private static boolean resting(ServerLevel level, Lander lander) {
        var craft = JupiterGameTests.find(level, lander.id);
        if (craft == null || !(speed(craft) < 0.05)) return false;
        var legs = legs(level, craft);
        return !legs.isEmpty() && legs.stream().allMatch(leg -> leg.grounded || !leg.deployed());
    }
    private static boolean allOut(ServerLevel level, Lander lander) {
        var craft = JupiterGameTests.find(level, lander.id);
        return craft != null && legs(level, craft).stream().allMatch(leg -> Math.abs(leg.extension() - leg.target()) < 1.0E-3 && Math.abs(leg.angle() - leg.targetAngle()) < 1.0E-6);
    }
    private static double meanLoad(ServerLevel level, ServerSubLevel craft) {
        return legs(level, craft).stream().mapToDouble(leg -> leg.load).average().orElse(Double.NaN);
    }
    private static double meanGap(ServerLevel level, ServerSubLevel craft, Lander lander) {
        return legs(level, craft).stream().mapToDouble(leg -> world(craft, leg.root()).y - lander.top(0, false)).average().orElse(Double.NaN);
    }
    private static void send(GameTestHelper helper, ServerLevel level, ServerPlayer player, ServerSubLevel craft, float stiffness, float damping, float ride) {
        var legs = legs(level, craft);
        helper.assertTrue(!legs.isEmpty(), "The craft must have its legs");
        var leg = legs.get(0);
        Vector3d at = world(craft, leg.footFace());
        player.moveTo(at.x - 1.5, at.y, at.z - 1.5, 0, 0);
        LandingStruts.settings(player, new LandingStruts.Settings(leg.getBlockPos(), false, stiffness, damping, ride, true, 0));
    }
    @Nullable private static ControlPanelBlockEntity panelOf(ServerSubLevel craft) {
        var bounds = craft.getPlot().getBoundingBox();
        if (bounds == null) return null;
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
            if (craft.getLevel().getBlockEntity(at.set(x, y, z)) instanceof ControlPanelBlockEntity panel) return panel;
        return null;
    }
    private static Vector3d world(ServerSubLevel craft, Vec3 plot) {
        return craft.logicalPose().transformPosition(new Vector3d(plot.x, plot.y, plot.z));
    }
    private static int blocks(ServerSubLevel craft) {
        var bounds = craft.getPlot().getBoundingBox();
        if (bounds == null) return 0;
        int n = 0;
        var at = new BlockPos.MutableBlockPos();
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
            if (!craft.getLevel().getBlockState(at.set(x, y, z)).isAir()) n++;
        return n;
    }

    private LandingLegGameTests() {}
}
