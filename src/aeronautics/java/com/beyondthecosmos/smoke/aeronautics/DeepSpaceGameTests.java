package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.OldLayout;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.Rails;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceShift;
import com.beyondthecosmos.space.SpaceSlots;
import com.beyondthecosmos.space.sable.CraftRescale;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Deep space: its slots kept and found. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DeepSpaceGameTests {
    private static final String BATCH = "deep_space";
    private static final List<ServerSubLevel> MADE = new ArrayList<>();
    private static final List<BlockPos> FORCED = new ArrayList<>();

    @BeforeBatch(batch = BATCH)
    public static void rulesOn(ServerLevel level) {
        DeepSpace.inGameTests = true;
        DeepSpace.letGoAfter = 40;
    }
    @AfterBatch(batch = BATCH)
    public static void rulesOff(ServerLevel level) {
        var space = level.getServer().getLevel(CelestialBodies.SPACE);
        var container = SubLevelContainer.getContainer(space);
        for (var craft : MADE) if (container != null && !craft.isRemoved()) container.removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
        MADE.clear();
        for (var at : List.copyOf(FORCED)) force(space, at, false);
        FORCED.clear();
        for (var slot : SpaceSlots.open(level.getServer())) SpaceSlots.close(level.getServer(), slot);
        DeepSpace.inGameTests = false;
        DeepSpace.letGoAfter = 1200;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void deep_slots_are_found_and_kept(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        Vec3 truly = new Vec3(-1_234_567.3, 0, 987_654.9);
        var slot = SpaceSlots.open(server, truly);
        helper.assertTrue(slot != null && slot.deep(), "A deep slot must open");
        try {
            Vec3 anchor = slot.anchor();
            helper.assertTrue(Math.abs(anchor.x - truly.x) <= 8 && Math.abs(anchor.z - truly.z) <= 8 && anchor.x % 16 == 0 && anchor.z % 16 == 0,
                    "A deep slot's anchor must be its true place on a whole chunk: " + anchor);
            Vec3 inside = slot.middle().add(123_456.25, 700.5, -654_321.75);
            helper.assertTrue(SpaceFrame.at(inside).equals(slot), "A place in a deep slot's square must be found in it: " + SpaceFrame.at(inside).id());
            helper.assertTrue(SpaceFrame.at(slot.middle().add(slot.reach() + 10, 0, 0)).equals(SpaceFrame.EARTH), "A place past a deep slot's square must be Earth's");
            helper.assertTrue(SpaceFrame.at(new Vec3(5_000_000, 0, -3_000_000)).equals(SpaceFrame.EARTH), "A place near the middle must be Earth's");
            Vec3 there = slot.toTrue(inside, 0);
            helper.assertTrue(there.distanceTo(anchor.add(123_456.25, 700.5, -654_321.75)) < 1.0E-6, "A place in a deep slot must truly be its anchor plus its way from the middle: " + there);
            helper.assertTrue(slot.toLocal(there, 0).distanceTo(inside) < 1.0E-6, "A deep slot's true place must turn back into the place in it");
            var saved = SpaceSlots.state(server).save(new CompoundTag(), server.registryAccess());
            var read = SpaceSlots.State.load(saved, server.registryAccess()).slots();
            helper.assertTrue(read.contains(slot), "A deep slot must come back from the save as it was: " + read);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: deep slot %s, middle %s, anchor %s; %d squares in all", slot.id(), slot.middle(), anchor, SpaceSlots.REGIONS.size()));
        } finally {
            SpaceSlots.close(server, slot);
        }
        helper.assertTrue(SpaceFrame.at(slot.middle()).equals(SpaceFrame.EARTH), "A closed deep slot's square must be Earth's again");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1600)
    public static void a_craft_past_earths_reach_goes_into_deep_space_and_back(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        Vec3 way = clearWay(space, time, 0);
        double reach = DeepSpace.hold(CelestialBodies.EARTH, time);
        Vec3 out = way.scale(reach * DeepSpace.OUT + 250_000).add(0, 200, 0), in = way.scale(reach - 150_000).add(0, 200, 0);
        BlockPos start = BlockPos.containing(out), back = BlockPos.containing(in);
        force(space, start, true);
        force(space, back, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        String[] deep = new String[1];
        BlockPos[] inDeep = new BlockPos[1];
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    craft[0] = made(helper, space, start);
                    still(craft[0]);
                })
                .thenWaitUntil(() -> {
                    var slot = SpaceFrame.at(place(craft[0]));
                    helper.assertTrue(slot.deep(), "A craft past Earth's reach must go into deep space, still in " + slot.id());
                })
                .thenExecute(() -> {
                    var slot = SpaceFrame.at(place(craft[0]));
                    Vec3 truly = slot.toTrue(place(craft[0]), space.getGameTime());
                    deep[0] = slot.id();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: deep space: the craft went into %s, truly at %s (%.1f blocks from where it was built)",
                            slot.id(), truly, truly.distanceTo(Vec3.atBottomCenterOf(start))));
                    helper.assertTrue(truly.distanceTo(Vec3.atBottomCenterOf(start)) < 200, "A craft moved into deep space must truly be where it was: " + truly);
                    inDeep[0] = BlockPos.containing(slot.toLocal(Vec3.atBottomCenterOf(back), space.getGameTime()));
                    force(space, inDeep[0], true);
                })
                .thenExecuteAfter(20, () -> {
                    RigidBodyHandle.of(craft[0]).teleport(new Vector3d(inDeep[0].getX() + 0.5, inDeep[0].getY(), inDeep[0].getZ() + 0.5),
                            new Quaterniond(craft[0].logicalPose().orientation()));
                    still(craft[0]);
                })
                .thenWaitUntil(() -> {
                    var slot = SpaceFrame.at(place(craft[0]));
                    helper.assertTrue(slot.equals(SpaceFrame.EARTH), "A craft inside Earth's reach must go into Earth's slot, still in " + slot.id());
                })
                .thenExecute(() -> {
                    Vec3 truly = place(craft[0]);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: deep space: back in Earth's slot at %s (%.1f blocks from where it was put)",
                            truly, truly.distanceTo(Vec3.atBottomCenterOf(back))));
                    helper.assertTrue(truly.distanceTo(Vec3.atBottomCenterOf(back)) < 200, "A craft moved into Earth's slot must truly be where it was: " + truly);
                })
                .thenExecute(() -> force(space, inDeep[0], false))
                .thenWaitUntil(() -> helper.assertTrue(SpaceFrame.byId(deep[0]) == null, "An empty deep slot must be let go: " + deep[0] + " still open"))
                .thenExecute(() -> {
                    remove(craft[0]);
                    force(space, start, false);
                    force(space, back, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1200)
    public static void crafts_near_each_other_in_two_deep_slots_go_into_one(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        Vec3 way = clearWay(space, time, 0);
        double reach = DeepSpace.hold(CelestialBodies.EARTH, time);
        Vec3 one = way.scale(reach * 1.6).add(0, 300, 0), other = one.add(way.scale(5_000));
        var first = SpaceSlots.open(server, one);
        var second = SpaceSlots.open(server, other);
        helper.assertTrue(first != null && second != null, "Two deep slots must open");
        BlockPos a = BlockPos.containing(first.toLocal(one, time)), b = BlockPos.containing(second.toLocal(other, time));
        force(space, a, true);
        force(space, b, true);
        ServerSubLevel[] crafts = new ServerSubLevel[2];
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    crafts[0] = made(helper, space, a);
                    crafts[1] = made(helper, space, b);
                    still(crafts[0]);
                    still(crafts[1]);
                })
                .thenWaitUntil(() -> {
                    var x = SpaceFrame.at(place(crafts[0])); var y = SpaceFrame.at(place(crafts[1]));
                    helper.assertTrue(x.deep() && x.equals(y), "Crafts near each other in two deep slots must go into one: in " + x.id() + " and " + y.id());
                })
                .thenExecute(() -> {
                    var slot = SpaceFrame.at(place(crafts[0]));
                    long now = space.getGameTime();
                    Vec3 x = slot.toTrue(place(crafts[0]), now), y = slot.toTrue(place(crafts[1]), now);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: deep space: both crafts in %s, truly %.1f and %.1f blocks from where they were built, %.1f apart",
                            slot.id(), x.distanceTo(one), y.distanceTo(other), x.distanceTo(y)));
                    helper.assertTrue(x.distanceTo(one) < 200 && y.distanceTo(other) < 200, "Crafts put into one deep slot must truly be where they were");
                    remove(crafts[0]);
                    remove(crafts[1]);
                    force(space, a, false);
                    force(space, b, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void planets_slots_follow_their_planets(GameTestHelper helper) {
        long time = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE).getGameTime();
        for (var slot : SpaceFrame.PLANETS) {
            var planet = slot.follows();
            helper.assertTrue(planet != null && SpaceFrame.of(planet).equals(slot), "A crossing up out of " + slot.id() + " must come out in its slot");
            Vec3 outer = slot.middle().add(Math.signum(slot.middle().x) * (slot.reach() - 10), 500, Math.signum(slot.middle().z) * (slot.reach() - 10));
            Vec3 corner = slot.middle().add(slot.reach() - 10, 500, -(slot.reach() - 10));
            boolean earths = Math.hypot(corner.x, corner.z) < SpaceFrame.EARTH_PART;
            helper.assertTrue(SpaceFrame.at(slot.middle()).equals(slot) && SpaceFrame.at(outer).equals(slot) && (earths ? SpaceFrame.at(corner).equals(SpaceFrame.EARTH) : SpaceFrame.at(corner).equals(slot)),
                    "A place in " + slot.id() + "'s square must be found in it (Earth's where Earth's part is)");
            helper.assertTrue(!SpaceFrame.at(slot.middle().add(slot.reach() + 10, 0, 0)).equals(slot), "A place past " + slot.id() + "'s square must not be in it");
            helper.assertTrue(slot.toTrue(slot.middle(), time).distanceTo(planet.center(time)) < 1.0E-6, slot.id() + "'s middle must show its planet's middle");
            Vec3 off = new Vec3(12_345.5, -678.25, -91_011.75);
            helper.assertTrue(slot.toLocal(planet.center(time + 0.5).add(off), time + 0.5).distanceTo(slot.middle().add(off)) < 1.0E-6,
                    slot.id() + " must show a place by its planet at the same place from its middle at any moment");
            helper.assertTrue(slot.trueVelocity(Vec3.ZERO, time).distanceTo(planet.orbitalVelocity(time).scale(20)) < 1.0E-6, slot.id() + " must go as fast as its planet");
            double hold = DeepSpace.hold(planet, time), far = hold * DeepSpace.OUT;
            double reach = CelestialBodies.planetMoon(planet) ? Math.max(Gravity.far(planet, time), DeepSpace.MOON_VIEW * planet.halfSize()) : Gravity.far(planet, time);
            helper.assertTrue(hold == Math.min(reach, SpaceFrame.hold(slot)), slot.id() + "'s slot must keep its planet's reach, or what its square holds: " + hold);
            double laidOut = CelestialBodies.giant(planet) ? 11_900_000 : CelestialBodies.inBelt(planet) ? 500_000
                    : CelestialBodies.planetMoon(planet) || CelestialBodies.wormhole(planet) ? 1_000_000 : SpaceFrame.PLANET_HOLD;
            helper.assertTrue(SpaceFrame.hold(slot) == laidOut, slot.id() + "'s square must keep as far as it was laid out for: " + SpaceFrame.hold(slot));
            helper.assertTrue(slot.reach() > far + 400_000, slot.id() + "'s square must hold what it keeps and 2%, with room: " + slot.reach() + " against " + far);
            Vec3 kept = planet.center(time).add(hold * 0.99, 0, 0), past = planet.center(time).add(hold * 1.01, 0, 0);
            helper.assertTrue(planet == DeepSpace.home(kept, time) || DeepSpace.home(kept, time) == CelestialBodies.EARTH,
                    "A place " + slot.id() + "'s slot keeps must be its own (or Earth's, where Earth pulls harder): " + DeepSpace.home(kept, time));
            helper.assertTrue(DeepSpace.home(past, time) != planet, "A place past what " + slot.id() + "'s slot keeps must not be its own");
            double out = Math.max(planet.halfSize() * 1.5, (planet.halfSize() + planet.carryReach()) * Math.sqrt(3) + 100);
            Vec3 pull = SpaceFrame.gravity(slot.middle().add(out, 0, 0), Vec3.ZERO, time);
            double own = Gravity.mu(planet) / (out * out);
            System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: %s's slot: middle %s, reach %.0f (what it keeps and 2%%: %.0f; its planet's reach %.0f); pull %.0f blocks out %s, its own %.4f",
                    slot.id(), slot.middle(), slot.reach(), far, Gravity.far(planet, time), out, pull, own));
            if (CelestialBodies.wormhole(planet)) {
                Vec3 other = SpaceFrame.gravity(slot.middle().add(-out, 0, 0), Vec3.ZERO, time);
                helper.assertTrue(pull.subtract(other).length() <= 0.1 * pull.length() + 1.0E-9, "The mouth in " + slot.id() + "'s slot must pull nothing: " + pull + " on one side, " + other + " on the other");
                continue;
            }
            helper.assertTrue(pull.add(own, 0, 0).length() < own * 0.01, "The pull in " + slot.id() + "'s slot must be its planet's own toward its middle: " + pull + " against " + own);
        }
        helper.assertTrue(SpaceFrame.of(CelestialBodies.MOON).equals(SpaceFrame.EARTH) && SpaceFrame.of(CelestialBodies.EARTH).equals(SpaceFrame.EARTH),
                "Earth and the Moon must come out in Earth's slot");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1600)
    public static void a_craft_coming_into_mars_reach_goes_into_its_slot_as_it_truly_goes(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        var mars = CelestialBodies.MARS;
        long when = space.getGameTime() + 20;
        Vec3 away = mars.center(when).subtract(CelestialBodies.EARTH.center(when)).multiply(1, 0, 1).normalize();
        double r = DeepSpace.hold(mars, when) * 0.9;
        Vec3 truly = mars.center(when).add(away.scale(r)).add(0, 300, 0);
        Vec3 round = new Vec3(-away.z, 0, away.x).scale(Math.sqrt(Gravity.mu(mars) / r));
        Vec3 velocity = mars.orbitalVelocity(when).scale(20).add(round);
        helper.assertTrue(!DeepSpace.within(CelestialBodies.EARTH, truly, DeepSpace.OUT, when), "Mars must be past what Earth's slot keeps for this test: " + truly);
        var held = SpaceSlots.open(server, truly);
        helper.assertTrue(held != null, "A deep slot must open");
        SpaceSlots.entered(held);
        BlockPos start = BlockPos.containing(held.toLocal(truly, when));
        force(space, start, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        record Seen(long tick, String slot, Vec3 at, Vec3 velocity) {}
        List<Seen> seen = new ArrayList<>();
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    craft[0] = made(helper, space, start);
                    var handle = RigidBodyHandle.of(craft[0]);
                    handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                    Vector3d v = handle.getLinearVelocity(new Vector3d());
                    handle.addLinearAndAngularVelocity(new Vector3d(velocity.x - v.x, velocity.y - v.y, velocity.z - v.z), handle.getAngularVelocity(new Vector3d()).negate());
                })
                .thenWaitUntil(() -> {
                    long now = space.getGameTime();
                    var slot = SpaceFrame.at(place(craft[0]));
                    Vector3d v = RigidBodyHandle.of(craft[0]).getLinearVelocity(new Vector3d());
                    seen.add(new Seen(now, slot.id(), slot.toTrue(place(craft[0]), now), slot.trueVelocity(new Vec3(v.x, v.y, v.z), now)));
                    helper.assertTrue(slot.equals(SpaceFrame.MARS) && seen.size() > 3 && seen.get(seen.size() - 3).slot().equals(SpaceFrame.MARS.id()),
                            "A craft going round Mars past Earth's reach must go into Mars's slot, still in " + slot.id());
                })
                .thenExecute(() -> {
                    double worstStep = 0, worstTurn = 0;
                    int move = -1;
                    for (int i = 1; i < seen.size(); i++) {
                        var was = seen.get(i - 1); var now = seen.get(i);
                        if (!now.slot().equals(was.slot())) move = i;
                        double ticks = now.tick() - was.tick();
                        if (ticks <= 0) continue;
                        Vec3 expected = was.at().add(was.velocity().add(now.velocity()).scale(ticks / 40.0));
                        worstStep = Math.max(worstStep, now.at().distanceTo(expected));
                        worstTurn = Math.max(worstTurn, now.velocity().distanceTo(was.velocity()) / ticks);
                    }
                    var last = seen.get(seen.size() - 1);
                    Vec3 local = place(craft[0]);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: planet slots: the craft went into %s at look %d of %d; through it each tick's true step at most %.2f blocks off its speed, "
                                    + "its true speed changed at most %.2f blocks a second in a tick; in the slot %.0f blocks from its middle, going %s there (%.1f against Mars, %.1f truly)",
                            last.slot(), move, seen.size(), worstStep, worstTurn, local.distanceTo(SpaceFrame.MARS.middle()),
                            SpaceFrame.MARS.localVelocity(last.velocity(), last.tick()), SpaceFrame.MARS.localVelocity(last.velocity(), last.tick()).length(), last.velocity().length()));
                    helper.assertTrue(move > 0, "The move into Mars's slot must have been seen");
                    helper.assertTrue(worstStep < 5, "A craft moved into Mars's slot must truly go on where it went: a tick " + worstStep + " blocks off");
                    helper.assertTrue(worstTurn < 5, "A craft moved into Mars's slot must truly go on as fast as it went: its speed changed " + worstTurn + " blocks a second in a tick");
                    double fromMars = SpaceFrame.MARS.toTrue(local, space.getGameTime()).distanceTo(mars.center(space.getGameTime()));
                    helper.assertTrue(Math.abs(fromMars - truly.subtract(0, 300, 0).distanceTo(mars.center(when))) < 5_000,
                            "The craft must be as far from Mars as it went round it: " + fromMars);
                    remove(craft[0]);
                    force(space, start, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1200)
    public static void a_craft_left_in_orbit_round_mars_in_its_slot_goes_on_round(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var mars = CelestialBodies.MARS;
        double radius = mars.halfSize() * 1.6, mu = Gravity.mu(mars), speed = Math.sqrt(mu / radius) * 1.03;
        BlockPos start = BlockPos.containing(SpaceFrame.MARS.middle().add(-radius, 0, 0));
        force(space, start, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Orbit[] orbit = new Orbit[1];
        long[] from = new long[1];
        helper.runAfterDelay(20, () -> {
            craft[0] = made(helper, space, start);
            var handle = RigidBodyHandle.of(craft[0]);
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            Vector3d v = handle.getLinearVelocity(new Vector3d());
            handle.addLinearAndAngularVelocity(new Vector3d(-v.x, -v.y, -speed - v.z), handle.getAngularVelocity(new Vector3d()).negate());
        });
        helper.runAfterDelay(22, () -> {
            Vec3 at = place(craft[0]).subtract(SpaceFrame.MARS.middle());
            var v = RigidBodyHandle.of(craft[0]).getLinearVelocity(new Vector3d());
            orbit[0] = Orbit.of(mu, at, new Vec3(v.x, v.y, v.z));
            from[0] = space.getGameTime();
        });
        helper.runAfterDelay(222, () -> {
            try {
                helper.assertTrue(!craft[0].isRemoved(), "A craft left in orbit round Mars must still be in space, not put away");
                helper.assertTrue(SpaceFrame.at(place(craft[0])).equals(SpaceFrame.MARS), "A craft in orbit round Mars must stay in Mars's slot");
                Vec3 now = place(craft[0]).subtract(SpaceFrame.MARS.middle());
                double seconds = (space.getGameTime() - from[0]) / 20.0;
                var then = orbit[0].after(seconds);
                Vec3 expected = then.at(then.anomaly());
                System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft left in orbit round Mars in its slot, %.0f s later: %.1f blocks from where its orbit says (lowest %.0f, highest %.0f from Mars's middle)",
                        seconds, now.distanceTo(expected), orbit[0].lowest(), orbit[0].highest()));
                helper.assertTrue(now.distanceTo(expected) < radius / 1000, "A craft left in orbit round Mars must be where its orbit says: " + now.distanceTo(expected) + " blocks off");
            } finally {
                remove(craft[0]);
                force(space, start, false);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void old_deep_slots_move_out_from_the_sun_with_the_worlds(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        double time = server.getLevel(CelestialBodies.SPACE).getGameTime();
        Vec3 anchor = new Vec3(4_321_008, 0, -2_468_016);
        int free = 0;
        while (!SpaceSlots.usable(free)) free++;
        helper.assertTrue(!SpaceSlots.usable(7), "Square 7 (26 million blocks along +X, 20.8 million along -Z) must lie in Saturn's square");
        var saved = new CompoundTag();
        var list = new ListTag();
        for (int region : new int[] {free, 7}) {
            var one = new CompoundTag();
            one.putInt("region", region);
            one.putDouble("x", anchor.x);
            one.putDouble("z", anchor.z);
            list.add(one);
        }
        saved.put("slots", list);
        var state = SpaceSlots.State.load(saved, server.registryAccess());
        helper.assertTrue(state.layout() == 4, "A save that says nothing of its layout must be taken as layout 4: " + state.layout());
        helper.assertTrue(SpaceSlots.relay(state, time) == 2, "An old save's deep slots must be moved out");
        helper.assertTrue(state.slots().size() == 1 && state.slots().get(0).id().equals(SpaceSlots.PREFIX + free) && state.retired().size() == 1
                && state.retired().get(0).id().equals(SpaceSlots.PREFIX + 7), "The slot in Saturn's square must be let go of and kept aside, the other kept: " + state.slots() + ", " + state.retired());
        helper.assertTrue(state.relayedFrom() == 4, "The layout the slots were moved out from must be noted: " + state.relayedFrom());
        Vec3 now = state.slots().get(0).anchor();
        helper.assertTrue(state.retired().get(0).anchor().equals(now), "The slot let go of must be kept aside as it was moved: " + state.retired().get(0).anchor());
        Vec3 unmoved = OldLayout.anchorUnmoved(now, time, 4);
        helper.assertTrue(Math.abs(unmoved.x - anchor.x) < 1 && Math.abs(unmoved.z - anchor.z) < 1, "Where a moved slot's anchor stood must be found again: " + unmoved + " against " + anchor);
        Vec3 sunThen = OldLayout.sunThen(4, time), sunNow = CelestialBodies.sunPosition(time);
        double apart = CelestialBodies.ROUND_DISTANCE / OldLayout.layout(4).apart();
        Vec3 expected = sunNow.add(anchor.subtract(sunThen).scale(apart));
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: an old deep slot's anchor %s -> %s (%.0f blocks from the Sun as it stood, %.0f from it now)",
                anchor, now, anchor.distanceTo(sunThen), now.distanceTo(sunNow)));
        helper.assertTrue(Math.abs(now.x - expected.x) <= 8 && Math.abs(now.z - expected.z) <= 8 && now.x % 16 == 0 && now.z % 16 == 0,
                "An old deep slot's anchor must go " + apart + " times as far from the Sun, on a whole chunk: " + now + " against " + expected);
        helper.assertTrue(state.layout() == OldLayout.NOW && SpaceSlots.relay(state, time) == 0, "Deep slots must be moved out once only");
        var again = SpaceSlots.State.load(state.save(new CompoundTag(), server.registryAccess()), server.registryAccess());
        helper.assertTrue(again.layout() == OldLayout.NOW && again.slots().get(0).anchor().equals(now) && again.relayedFrom() == 4
                && again.retired().size() == 1 && again.retired().get(0).anchor().equals(now), "The layout, the one moved out from and the slots let go of must be kept in the save with the slots");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void a_craft_in_a_deep_slot_from_an_older_layout_only_changes_its_speed(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        Vec3 truly = clearWay(space, time, 2).scale(DeepSpace.hold(CelestialBodies.EARTH, time) * 1.35).add(0, 250, 0);
        var slot = SpaceSlots.open(server, truly);
        helper.assertTrue(slot != null, "A deep slot must open");
        SpaceSlots.entered(slot);
        BlockPos start = BlockPos.containing(slot.toLocal(truly, time));
        force(space, start, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Vec3 saved = new Vec3(20, 0, -10);
        int[] before = new int[2];
        Vec3[] was = new Vec3[1];
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    craft[0] = made(helper, space, start);
                    var handle = RigidBodyHandle.of(craft[0]);
                    handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                    Vector3d v = handle.getLinearVelocity(new Vector3d());
                    handle.addLinearAndAngularVelocity(new Vector3d(saved.x - v.x, saved.y - v.y, saved.z - v.z), handle.getAngularVelocity(new Vector3d()).negate());
                })
                .thenExecuteAfter(2, () -> {
                    var notes = craft[0].getUserDataTag();
                    if (notes == null) { notes = new CompoundTag(); craft[0].setUserDataTag(notes); }
                    notes.putInt(OldLayout.NOTE, 4);
                    var noted = new CompoundTag();
                    noted.putDouble("x", saved.x);
                    noted.putDouble("y", saved.y);
                    noted.putDouble("z", saved.z);
                    notes.put(BeyondTheCosmos.MOD_ID + ":velocity", noted);
                    before[0] = CraftRescale.crafts;
                    before[1] = CraftRescale.respeeded;
                    was[0] = place(craft[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(craft[0].getUserDataTag().getInt(OldLayout.NOTE) == OldLayout.NOW,
                        "A craft from an older layout must be noted with the layout now"))
                .thenExecute(() -> {
                    long now = space.getGameTime();
                    Vector3d v = RigidBodyHandle.of(craft[0]).getLinearVelocity(new Vector3d());
                    Vec3 expected = OldLayout.sunVelocity(saved, now, 4), velocity = new Vec3(v.x, v.y, v.z);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft in deep slot %s from layout 4: %.1f blocks from where it was, going %s (set %s; as that far out needs %s)",
                            SpaceFrame.at(place(craft[0])).id(), place(craft[0]).distanceTo(was[0]), velocity, saved, expected));
                    helper.assertTrue(SpaceFrame.at(place(craft[0])).equals(slot) && place(craft[0]).distanceTo(was[0]) < 200, "A craft in an old deep slot must stay where it is in it");
                    helper.assertTrue(CraftRescale.crafts == before[0] && CraftRescale.respeeded == before[1] + 1,
                            "A craft in an old deep slot must only have its speed set");
                    helper.assertTrue(velocity.distanceTo(expected) < 2, "A craft in an old deep slot must go as fast against the Sun as that far out needs: " + velocity + " against " + expected);
                    helper.assertTrue(expected.distanceTo(saved) > 5, "The speed that far out must differ for this test to tell: " + expected);
                    remove(craft[0]);
                    force(space, start, false);
                })
                .thenSucceed();
    }

    private static final String RAILS = "deep_space_rails";
    @BeforeBatch(batch = RAILS)
    public static void railsOn(ServerLevel level) { rulesOn(level); }
    @AfterBatch(batch = RAILS)
    public static void railsOff(ServerLevel level) {
        Rails.always = false;
        rulesOff(level);
    }

    @GameTest(template = "empty", batch = RAILS, timeoutTicks = 1200)
    public static void a_craft_met_by_one_on_a_rail_comes_into_its_slot(GameTestHelper helper) {
        var space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        var earth = CelestialBodies.EARTH;
        double radius = earth.halfSize() * 2.5, speed = Math.sqrt(Gravity.mu(earth) / radius);
        BlockPos start = BlockPos.containing(SpaceFrame.EARTH.middle().add(-radius, 0, 0));
        force(space, start, true);
        ServerSubLevel[] crafts = new ServerSubLevel[2];
        BlockPos[] second = new BlockPos[1];
        String[] railSlot = new String[1];
        double[] apart = new double[1];
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    crafts[0] = made(helper, space, start);
                    going(crafts[0], new Vec3(0, 0, speed));
                    Rails.always = true;
                })
                .thenWaitUntil(() -> helper.assertTrue(SpaceFrame.at(place(crafts[0])).rail() != null, "With everything falling put on rails, a craft in orbit must come into a slot on one: in "
                        + SpaceFrame.at(place(crafts[0])).id()))
                .thenExecute(() -> {
                    Rails.always = false;
                    long now = space.getGameTime();
                    var slot = SpaceFrame.at(place(crafts[0]));
                    railSlot[0] = slot.id();
                    Vec3 truly = slot.toTrue(place(crafts[0]), now), goes = slot.trueVelocity(velocity(crafts[0]), now);
                    second[0] = BlockPos.containing(SpaceFrame.EARTH.toLocal(truly.add(goes.scale(2)).add(0, 300, 0), now + 40));
                    force(space, second[0], true);
                })
                .thenExecuteAfter(40, () -> {
                    long now = space.getGameTime();
                    var slot = SpaceFrame.at(place(crafts[0]));
                    crafts[1] = made(helper, space, second[0]);
                    going(crafts[1], SpaceFrame.EARTH.localVelocity(slot.trueVelocity(velocity(crafts[0]), now), now));
                    apart[0] = slot.toTrue(place(crafts[0]), now).distanceTo(SpaceFrame.EARTH.toTrue(place(crafts[1]), now));
                    helper.assertTrue(apart[0] < 450, "The second craft must be built within reach of the first: " + apart[0] + " blocks from it");
                })
                .thenWaitUntil(() -> {
                    var x = SpaceFrame.at(place(crafts[0])); var y = SpaceFrame.at(place(crafts[1]));
                    helper.assertTrue(x.equals(y), "A craft met by one on a rail must come into one slot with it: in " + x.id() + " and " + y.id());
                })
                .thenExecute(() -> {
                    long now = space.getGameTime();
                    var slot = SpaceFrame.at(place(crafts[0]));
                    double then = slot.toTrue(place(crafts[0]), now).distanceTo(slot.toTrue(place(crafts[1]), now));
                    double faster = slot.trueVelocity(velocity(crafts[0]), now).distanceTo(slot.trueVelocity(velocity(crafts[1]), now));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a craft met by one on a rail: both in %s (the rail's: %s), %.1f blocks apart (%.1f as built), going %.2f blocks a second apart; moved with a change of %s a tick",
                            slot.id(), railSlot[0], then, apart[0], faster, SpaceShift.lastDv));
                    try {
                        helper.assertTrue(slot.id().equals(railSlot[0]) && slot.rail() != null, "The craft on the rail must stay in its slot, the other come over: both in " + slot.id() + ", the rail's was " + railSlot[0]);
                        helper.assertTrue(Math.abs(then - apart[0]) < 60, "Moved into the slot on the rail, a craft must truly be where it was: " + then + " blocks from the other, " + apart[0] + " as built");
                        helper.assertTrue(faster < 5, "Moved into the slot on the rail, a craft must go on as it truly went: " + faster + " blocks a second off the other's");
                    } finally {
                        remove(crafts[0]);
                        remove(crafts[1]);
                        force(space, start, false);
                        force(space, second[0], false);
                    }
                })
                .thenSucceed();
    }
    private static void going(ServerSubLevel craft, Vec3 velocity) {
        var handle = RigidBodyHandle.of(craft);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(velocity.x - v.x, velocity.y - v.y, velocity.z - v.z), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static Vec3 velocity(ServerSubLevel craft) {
        var v = RigidBodyHandle.of(craft).getLinearVelocity(new Vector3d());
        return new Vec3(v.x, v.y, v.z);
    }

    private static Vec3 clearWay(ServerLevel space, long time, int skip) {
        double reach = DeepSpace.hold(CelestialBodies.EARTH, time);
        record Choice(Vec3 way, double clear) {}
        List<Choice> choices = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2 * i / 16;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            double clear = Double.POSITIVE_INFINITY;
            for (double r = 0.9; r <= 1.7; r += 0.05) {
                Vec3 at = out.scale(reach * r);
                for (var body : Gravity.PLANETS) if (body != CelestialBodies.EARTH) clear = Math.min(clear, body.center(time).distanceTo(at) - Gravity.far(body, time));
                clear = Math.min(clear, CelestialBodies.sunPosition(time).distanceTo(at) - 4 * CelestialBodies.sunHalfSize());
            }
            choices.add(new Choice(out, clear));
        }
        choices.sort((x, y) -> Double.compare(y.clear(), x.clear()));
        return choices.get(Math.min(skip, choices.size() - 1)).way();
    }

    private static ServerSubLevel made(GameTestHelper helper, ServerLevel space, BlockPos at) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++)
            space.setBlockAndUpdate(at.offset(x, 0, z), Blocks.IRON_BLOCK.defaultBlockState());
        var container = SubLevelContainer.getContainer(space);
        var before = new HashSet<>(container.getAllSubLevels());
        var source = space.getServer().createCommandSourceStack().withLevel(space).withPermission(4).withSuppressedOutput();
        space.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                at.getX(), at.getY(), at.getZ(), at.getX() + 2, at.getY(), at.getZ() + 2));
        ServerSubLevel made = null;
        double nearest = 4;
        Vector3d middle = new Vector3d(at.getX() + 1.5, at.getY() + 0.5, at.getZ() + 1.5);
        for (var subLevel : container.getAllSubLevels()) if (!before.contains(subLevel)) {
            double apart = subLevel.logicalPose().position().distance(middle);
            if (apart < nearest) { nearest = apart; made = subLevel; }
        }
        if (made == null) throw new GameTestAssertException("Sable did not make the slab a craft in space at " + at);
        MADE.add(made);
        return made;
    }
    private static void still(ServerSubLevel craft) {
        var handle = RigidBodyHandle.of(craft);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate(), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static Vec3 place(ServerSubLevel craft) {
        var at = craft.logicalPose().position();
        return new Vec3(at.x(), at.y(), at.z());
    }
    private static void remove(ServerSubLevel craft) {
        if (craft == null || craft.isRemoved()) return;
        var container = SubLevelContainer.getContainer(craft.getLevel());
        if (container != null) container.removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
    }
    private static void force(ServerLevel level, BlockPos at, boolean loaded) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, loaded);
        if (loaded) FORCED.add(at); else FORCED.remove(at);
    }

    private DeepSpaceGameTests() {}
}
