package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.smoke.TestSteps;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Crafts;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.sable.CraftCrossing;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.space.sable.CrewSetDown;
import com.mojang.authlib.GameProfile;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.mixinterface.respawn_point.ServerPlayerRespawnExtension;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.tracking_points.SubLevelTrackingPointSavedData;
import dev.ryanhcode.sable.sublevel.tracking_points.TrackingPoint;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** A ship keeps its crew: one who leaves the game aboard comes back in the ship. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CrewGameTests {
    private static final String BATCH = "crew", AWAY = "crew_away";
    private static final Vector3d LEFT_BEHIND = new Vector3d(503.54, 5818.72, -369.47);

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void one_held_to_a_deck_in_space_comes_back_to_it(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE), earth = helper.getLevel().getServer().overworld();
        BlockPos at = AeronauticsGameTests.quiet(space, 50);
        force(space, at, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        Vector3d[] spot = new Vector3d[1];
        ServerPlayer pilot = someone(space, "crew-deck");
        new TestSteps(helper, 380, () -> {
            remove(craft[0]);
            DeckSpot.forget(pilot.getUUID());
            forget(pilot);
            force(space, at, false);
        })
                .then("the deck built, its word told", 20, () -> {
                    craft[0] = floor(space, at);
                    CraftGravity.exempt(craft[0], true);
                    spot[0] = middle(craft[0]);
                    DeckSpot.told(pilot, new DeckSpot(craft[0].getUniqueId(), spot[0].x, spot[0].y, spot[0].z));
                })
                .then("saved and read again two seconds on", 40, () -> {
                    helper.assertTrue(DeckSpot.craft(pilot) == null, "The deck's word must have grown old for this test");
                    Vector3d there = craft[0].logicalPose().transformPosition(new Vector3d(spot[0]));
                    pilot.setPos(there.x - 170, there.y, there.z);
                    list(earth).setTrackingPoint(pilot.getUUID(), new TrackingPoint(false, null, null, new Vector3d(LEFT_BEHIND), null));
                    CompoundTag save = pilot.saveWithoutId(new CompoundTag());
                    TrackingPoint kept = list(space).getTrackingPoint(pilot.getUUID());
                    System.out.println("COSMOS_TEST: crew: held to a deck in space, saved: kept " + kept);
                    helper.assertTrue(save.hasUUID("LoginPoint") && kept != null && kept.inSubLevel() && craft[0].getUniqueId().equals(kept.subLevelID()) && kept.point().distance(spot[0]) < 0.01,
                            "Their spot on the deck must be kept: " + kept + ", the spot " + spot[0]);
                    helper.assertTrue(list(earth).getTrackingPoint(pilot.getUUID()) == null, "The place left behind in Earth's world must be gone");
                    readBack(helper, pilot, save, space, craft[0], spot[0]);
                    pilot.setPos(there.x - 1000, there.y, there.z);
                    boolean alone = Crafts.aboard(pilot);
                    ((PlayerFreezeExtension) pilot).sable$freezeTo(UUID.randomUUID(), new Vector3d(spot[0]));
                    boolean waiting = Crafts.aboard(pilot);
                    ((PlayerFreezeExtension) pilot).sable$freezeTo(null, null);
                    helper.assertTrue(waiting && !alone, "Held for a craft that is not there yet they must count as aboard (" + waiting + "), on their own not (" + alone + ")");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void only_someone_near_a_ship_can_be_held_on_it(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 70);
        force(space, at, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        ServerPlayer player = someone(space, "crew-claim");
        new TestSteps(helper, 180, () -> {
            remove(craft[0]);
            DeckSpot.forget(player.getUUID());
            force(space, at, false);
        })
                .then("the ship built", 20, () -> {
                    craft[0] = floor(space, at);
                    CraftGravity.exempt(craft[0], true);
                })
                .then("claims from afar and from near", 1, () -> {
                    UUID id = craft[0].getUniqueId();
                    Vector3d spot = middle(craft[0]), there = craft[0].logicalPose().transformPosition(new Vector3d(spot));
                    player.setPos(there.x - 1000, there.y, there.z);
                    DeckSpot.heard(player, new DeckSpot(id, spot.x, spot.y, spot.z));
                    helper.assertTrue(DeckSpot.craft(player) == null, "Held on a ship 1,000 blocks away");
                    player.setPos(there.x - 100, there.y, there.z);
                    DeckSpot.heard(player, new DeckSpot(id, spot.x + 100, spot.y, spot.z));
                    DeckSpot.heard(player, new DeckSpot(id, Double.NaN, spot.y, spot.z));
                    DeckSpot.heard(player, new DeckSpot(UUID.randomUUID(), spot.x, spot.y, spot.z));
                    helper.assertTrue(DeckSpot.craft(player) == null, "Held at a spot that is on no ship");
                    DeckSpot.heard(player, new DeckSpot(id, spot.x, spot.y, spot.z));
                    helper.assertTrue(id.equals(DeckSpot.craft(player)), "One near the ship must be held on it");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1200)
    public static void a_ship_that_crosses_takes_the_places_kept_on_it_along(GameTestHelper helper) {
        ServerLevel earth = helper.getLevel().getServer().overworld(), space = earth.getServer().getLevel(CelestialBodies.SPACE);
        var body = CelestialBodies.EARTH;
        BlockPos pad = new BlockPos(-52000, 40, -41000);
        force(earth, pad, true);
        UUID[] id = new UUID[1], bed = new UUID[1];
        Vector3d[] spot = new Vector3d[1];
        CompoundTag[] save = new CompoundTag[1];
        ServerPlayer away = someone(earth, "crew-away");
        boolean[] over = new boolean[1];
        for (int tick = 1; tick <= 300; tick++) helper.runAfterDelay(tick, () -> {
            if (over[0]) return;
            for (int ahead = 0; ahead <= 20; ahead += 10)
                SpaceTravel.prewarmArrival(space, body.launchPosition(pad.getX() + 1.5, pad.getZ() + 1.5, space.getGameTime() + ahead), 3);
        });
        new TestSteps(helper, 300, () -> {
            over[0] = true;
            for (var level : new ServerLevel[] {earth, space}) remove(find(level, id[0]));
            forget(away);
            if (bed[0] != null) for (var level : new ServerLevel[] {earth, space}) list(level).removeTrackingPoint(bed[0]);
            force(earth, pad, false);
        })
                .then("the ship built, one saved aboard, sent up", 20, () -> {
                    ServerSubLevel craft = floor(earth, pad);
                    id[0] = craft.getUniqueId();
                    spot[0] = middle(craft);
                    Vector3d there = craft.logicalPose().transformPosition(new Vector3d(spot[0]));
                    away.setPos(there.x, there.y, there.z);
                    ((EntityMovementExtension) away).sable$setTrackingSubLevel(craft);
                    save[0] = away.saveWithoutId(new CompoundTag());
                    ((EntityMovementExtension) away).sable$setTrackingSubLevel(null);
                    TrackingPoint kept = list(earth).getTrackingPoint(away.getUUID());
                    helper.assertTrue(save[0].hasUUID("LoginPoint") && kept != null && id[0].equals(kept.subLevelID()) && kept.point().distance(spot[0]) < 0.1,
                            "Saved standing on a ship on Earth, their spot on it must be kept: " + kept + ", the spot " + spot[0]);
                    spot[0] = new Vector3d(kept.point());
                    away.setRespawnPosition(Level.OVERWORLD, BlockPos.containing(spot[0].x, spot[0].y - 0.5, spot[0].z), 0, false, false);
                    bed[0] = ((ServerPlayerRespawnExtension) away).sable$getRespawnPoint();
                    helper.assertTrue(bed[0] != null && list(earth).getTrackingPoint(bed[0]) != null, "Sable must keep the place of a bed slept in on the ship: " + bed[0]);
                    var handle = RigidBodyHandle.of(craft);
                    handle.teleport(new Vector3d(pad.getX() + 1.5, body.exitAltitude() - 1.5, pad.getZ() + 1.5), new Quaterniond());
                    handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                    handle.addLinearAndAngularVelocity(new Vector3d(0, 20, 0), new Vector3d());
                })
                .then("across", 1, () -> find(space, id[0]) != null, () -> "the ship " + (find(earth, id[0]) == null ? "nowhere" : "on Earth at " + find(earth, id[0]).logicalPose().position()), () -> {
                    TrackingPoint left = list(earth).getTrackingPoint(away.getUUID()), kept = list(space).getTrackingPoint(away.getUUID());
                    System.out.println("COSMOS_TEST: crew: the ship across into space, the place kept on it: Earth's " + left + ", space's " + kept);
                    helper.assertTrue(left == null, "No place may be left behind in Earth's world: " + left);
                    helper.assertTrue(kept != null && kept.inSubLevel() && id[0].equals(kept.subLevelID()) && kept.point().distance(spot[0]) < 0.01,
                            "The place kept on the ship must be on it in space: " + kept + ", the spot " + spot[0]);
                    readBack(helper, away, save[0], space, find(space, id[0]), spot[0]);
                    TrackingPoint slept = list(space).getTrackingPoint(bed[0]), sleptOnEarth = list(earth).getTrackingPoint(bed[0]);
                    var again = away.findRespawnPositionAndUseSpawnBlock(true, DimensionTransition.DO_NOTHING);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: crew: the bed on that ship: Earth's place %s, space's %s; come back from a death at %s in %s, the bed missing %s", sleptOnEarth, slept,
                            again.pos(), again.newLevel().dimension().location(), again.missingRespawnBlock()));
                    helper.assertTrue(sleptOnEarth == null && slept != null && slept.inSubLevel() && id[0].equals(slept.subLevelID()), "The bed's place must go with the ship: Earth's " + sleptOnEarth + ", space's " + slept);
                    helper.assertTrue(again.missingRespawnBlock() && again.pos().y < earth.getMaxBuildHeight(), "With the bed gone with the ship they must come back from a death at the world's spawn: " + again.pos());
                })
                .start();
    }

    private static void readBack(GameTestHelper helper, ServerPlayer player, CompoundTag save, ServerLevel in, ServerSubLevel craft, Vector3d spot) {
        player.setPos(0, 0, 0);
        player.load(save);
        Vector3d there = craft.logicalPose().transformPosition(new Vector3d(spot));
        double off = player.position().distanceTo(new Vec3(there.x, there.y, there.z));
        UUID held = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: crew: read again: %.3f blocks off their spot, held to %s, the save's world %s", off, held, save.getString("Dimension")));
        ((PlayerFreezeExtension) player).sable$freezeTo(null, null);
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        helper.assertTrue(off < 0.01, "Read again, they must be at their spot on the ship: " + off + " blocks off");
        helper.assertTrue(craft.getUniqueId().equals(held), "They must be held to the ship till it is there: " + held);
        helper.assertTrue(in.dimension().location().toString().equals(save.getString("Dimension")), "They must come back in the ship's world: " + save.getString("Dimension"));
        helper.assertTrue(!save.contains("LoginPoint"), "Sable must be left nothing to look up in Earth's world");
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void one_aboard_falls_only_as_far_as_they_come_down_on_the_ship(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos at = AeronauticsGameTests.quiet(space, 51);
        force(space, at, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        ServerPlayer rider = someone(space, "crew-falls");
        new TestSteps(helper, 380, () -> {
            remove(craft[0]);
            force(space, at, false);
        })
                .then("the ship built", 20, () -> { craft[0] = floor(space, at); CraftGravity.exempt(craft[0], true); })
                .then("the falls counted", 5, () -> {
                    Vector3d top = middle(craft[0]);
                    var stands = (EntityMovementExtension) rider;
                    set(rider, craft[0], top, 6);
                    double free = fall(rider, -20);
                    stands.sable$setTrackingSubLevel(craft[0]);
                    double takenUp = fall(rider, -20), still = fall(rider, -20);
                    set(rider, craft[0], top, 2);
                    double own = fall(rider, -24);
                    stands.sable$setTrackingSubLevel(null);
                    double letGo = fall(rider, -20), after = fall(rider, -20);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: crew: falls counted: on no ship %.2f of 20, taken up by one %.2f of 20, standing still on it %.2f of 20,"
                            + " coming 4 down on it %.2f of 24, let go of %.2f of 20, on no ship again %.2f of 20", free, takenUp, still, own, letGo, after));
                    helper.assertTrue(Math.abs(free - 20) < 0.01 && Math.abs(after - 20) < 0.01, "On no ship the whole way down must count: " + free + ", " + after);
                    helper.assertTrue(takenUp == 0 && letGo == 0, "The move by which a ship takes them up or lets go must not count: " + takenUp + ", " + letGo);
                    helper.assertTrue(still < 0.05, "Standing still on a ship that comes down must not count: " + still);
                    helper.assertTrue(Math.abs(own - 4) < 0.05, "Coming four blocks down on the ship must count as four: " + own);
                })
                .start();
    }
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void one_against_a_shut_door_stands_on_the_floor_beside_it(GameTestHelper helper) {
        ServerLevel earth = helper.getLevel().getServer().overworld();
        BlockPos at = new BlockPos(-52600, 250, -41600);
        force(earth, at, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        ServerPlayer pilot = someone(earth, "crew-door");
        new TestSteps(helper, 380, () -> {
            remove(craft[0]);
            forget(pilot);
            force(earth, at, false);
        })
                .then("the ship built, sent down", 20, () -> {
                    var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
                    earth.setBlock(at.offset(1, 1, 2), door, 18);
                    earth.setBlock(at.offset(1, 2, 2), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
                    craft[0] = floor(earth, at, 2);
                    CraftGravity.exempt(craft[0], true);
                    RigidBodyHandle.of(craft[0]).addLinearAndAngularVelocity(new Vector3d(0, -30, 0), new Vector3d());
                })
                .then("their spot read", 5, () -> {
                    var blocks = craft[0].getPlot().getBoundingBox();
                    Vector3d spot = middle(craft[0]).add(0, 0, 1.16), inFloor = new Vector3d(spot).add(0, -1.46, 0);
                    helper.assertTrue(earth.getBlockState(BlockPos.containing(spot.x, spot.y, spot.z)).is(Blocks.OAK_DOOR), "The ship must have its door at " + spot);
                    Vector3d there = craft[0].logicalPose().transformPosition(new Vector3d(spot));
                    double before = craft[0].lastPose().transformPositionInverse(new Vector3d(there)).distance(spot);
                    helper.assertTrue(before > 1, "The ship must go over a block a tick for this test: " + before);
                    pilot.setPos(there.x, there.y, there.z);
                    ((EntityMovementExtension) pilot).sable$setTrackingSubLevel(craft[0]);
                    pilot.saveWithoutId(new CompoundTag());
                    ((EntityMovementExtension) pilot).sable$setTrackingSubLevel(null);
                    TrackingPoint kept = list(earth).getTrackingPoint(pilot.getUUID());
                    Vector3d up = CraftCrossing.clear(earth, pilot, inFloor);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: crew: against a shut door, the ship %.2f blocks on in a tick: their spot %s read %s, one in the floor there brought to %s (the floor's top %d)",
                            before, spot, kept == null ? null : kept.point(), up, blocks.minY() + 1));
                    helper.assertTrue(kept != null, "Their spot on the ship must be kept");
                    for (var each : new Vector3d[] {new Vector3d(kept.point()), up}) {
                        helper.assertTrue(each.y >= blocks.minY() + 1 - 0.001 && each.y < blocks.minY() + 1.2, "They must stand on the floor: " + each);
                        helper.assertTrue(each.z + 0.3 <= blocks.minZ() + 2.8126 && new Vector3d(each).sub(spot).mul(1, 0, 1).length() < 0.3, "They must stand just clear of the door, on their side of it: " + each);
                    }
                })
                .start();
    }
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void one_on_the_ceiling_of_a_ship_turned_over_stands_on_its_floor(GameTestHelper helper) {
        ServerLevel earth = helper.getLevel().getServer().overworld();
        BlockPos at = new BlockPos(-52600, 250, -41800);
        force(earth, at, true);
        ServerSubLevel[] craft = new ServerSubLevel[1];
        ServerPlayer pilot = someone(earth, "crew-over");
        new TestSteps(helper, 380, () -> {
            remove(craft[0]);
            forget(pilot);
            force(earth, at, false);
        })
                .then("the ship built, turned over, sent up", 20, () -> {
                    for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) earth.setBlock(at.offset(x, 3, z), Blocks.IRON_BLOCK.defaultBlockState(), 18);
                    for (int y = 1; y < 3; y++) earth.setBlock(at.offset(0, y, 0), Blocks.IRON_BLOCK.defaultBlockState(), 18);
                    craft[0] = floor(earth, at, 3);
                    CraftGravity.exempt(craft[0], true);
                    var handle = RigidBodyHandle.of(craft[0]);
                    handle.teleport(new Vector3d(craft[0].logicalPose().position()), new Quaterniond().rotateX(Math.toRadians(175)));
                    handle.addLinearAndAngularVelocity(new Vector3d(0, 60, 0), new Vector3d());
                })
                .then("their spot read", 5, () -> {
                    var pose = craft[0].logicalPose();
                    Vector3d floor = middle(craft[0]), feet = new Vector3d(floor).add(0, 1.97, 0);
                    helper.assertTrue(pose.orientation().transform(new Vector3d(0, 1, 0)).y < -0.9, "The ship must be upside down");
                    double before = craft[0].lastPose().transformPositionInverse(pose.transformPosition(new Vector3d(feet))).distance(feet);
                    helper.assertTrue(before > 2, "The ship must go over two blocks a tick for this test: " + before);
                    Vector3d there = pose.transformPosition(new Vector3d(feet));
                    pilot.setPos(there.x, there.y, there.z);
                    ((EntityMovementExtension) pilot).sable$setTrackingSubLevel(craft[0]);
                    pilot.saveWithoutId(new CompoundTag());
                    ((EntityMovementExtension) pilot).sable$setTrackingSubLevel(null);
                    TrackingPoint kept = list(earth).getTrackingPoint(pilot.getUUID());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: crew: on the ceiling, the ship %.2f blocks on in a tick: read %s (the floor's middle %s)",
                            before, kept == null ? null : kept.point(), floor));
                    helper.assertTrue(kept != null, "Their spot on the ship must be kept");
                    helper.assertTrue(Math.abs(kept.point().y() - floor.y) < 0.2 && new Vector3d(kept.point()).sub(floor).mul(1, 0, 1).length() < 0.4,
                            "They must stand on the floor under them: " + kept.point());
                })
                .start();
    }
    private static void set(ServerPlayer player, ServerSubLevel craft, Vector3d spot, double up) {
        Vector3d there = craft.logicalPose().transformPosition(new Vector3d(spot).add(0, up, 0));
        player.setPos(there.x, there.y, there.z);
    }
    private static double fall(ServerPlayer player, double up) {
        player.fallDistance = 0;
        player.doCheckFallDamage(0, up, 0, false);
        return player.fallDistance;
    }

    @GameTest(template = "empty", batch = AWAY, timeoutTicks = 3200)
    public static void one_back_on_a_server_is_in_the_ship_that_flew_on(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        leftAndBack(helper, space, AeronauticsGameTests.quiet(space, 52), false, "crew-flew-on");
    }
    @GameTest(template = "empty", batch = AWAY, timeoutTicks = 3200)
    public static void one_back_on_a_server_is_in_the_ship_put_away_meanwhile(GameTestHelper helper) {
        leftAndBack(helper, helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION), new BlockPos(7200, 300, 7200), true, "crew-put-away");
    }
    private static void leftAndBack(GameTestHelper helper, ServerLevel level, BlockPos at, boolean putAway, String name) {
        MinecraftServer server = level.getServer();
        var profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer[] player = new ServerPlayer[1];
        UUID[] id = new UUID[1];
        Vector3d[] spot = new Vector3d[1], leftAt = new Vector3d[1], backAt = new Vector3d[1];
        double[] farthest = new double[1];
        int[] looks = new int[1], waited = new int[1];
        force(level, at, true);
        new TestSteps(helper, 3000, () -> {
            if (player[0] != null) leave(player[0]);
            remove(find(level, id[0]));
            for (var each : server.getAllLevels()) list(each).removeTrackingPoint(profile.getId());
            force(level, at, false);
            deleteSaves(server, profile.getId());
        })
                .then("the ship built", 20, () -> {
                    ServerSubLevel craft = floor(level, at);
                    id[0] = craft.getUniqueId();
                    spot[0] = middle(craft);
                    CraftGravity.exempt(craft, true);
                    if (!putAway) RigidBodyHandle.of(craft).addLinearAndAngularVelocity(new Vector3d(10, 0, 0), new Vector3d());
                })
                .then("left aboard", 10, () -> find(level, id[0]) != null, () -> {
                    ServerSubLevel craft = find(level, id[0]);
                    Vector3d there = leftAt[0] = craft.logicalPose().transformPosition(new Vector3d(spot[0]));
                    player[0] = comeIn(server, profile);
                    player[0].teleportTo(level, there.x, there.y, there.z, 0, 0);
                    helper.assertTrue(player[0].level() == level, "They must be in " + level.dimension().location() + " to board: " + player[0].level().dimension().location());
                    if (level.dimension().equals(CelestialBodies.SPACE)) DeckSpot.told(player[0], new DeckSpot(id[0], spot[0].x, spot[0].y, spot[0].z));
                    else ((EntityMovementExtension) player[0]).sable$setTrackingSubLevel(craft);
                    leave(player[0]);
                    player[0] = null;
                    TrackingPoint kept = list(level).getTrackingPoint(profile.getId());
                    helper.assertTrue(kept != null && id[0].equals(kept.subLevelID()) && kept.point().distance(spot[0]) < 0.1, "Left aboard, their spot on the ship must be kept: " + kept);
                    if (putAway) force(level, at, false);
                })
                .then("back in the game", 40, () -> putAway == (find(level, id[0]) == null), () -> "the ship " + (find(level, id[0]) == null ? "put away" : "still there"), () -> {
                    player[0] = comeIn(server, profile);
                    helper.assertTrue(player[0].level() == level, "They must come back in the ship's world: " + player[0].level().dimension().location());
                    helper.assertTrue(id[0].equals(CrewSetDown.craft(player[0])), "They must be held to the ship: " + CrewSetDown.craft(player[0]));
                })
                .then("held in it for two seconds", 1, () -> {
                    waited[0]++;
                    if (putAway) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.getChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz);
                    ServerSubLevel craft = find(level, id[0]);
                    Vector3d held = craft == null ? null : CrewSetDown.spot(player[0], id[0]);
                    if (craft == null || held == null && looks[0] == 0) return false;
                    if (++looks[0] == 1) return false;
                    Vector3d there = backAt[0] = craft.logicalPose().transformPosition(held == null ? new Vector3d(Double.NaN) : held);
                    double off = Math.sqrt(player[0].distanceToSqr(there.x, there.y, there.z));
                    farthest[0] = Math.max(farthest[0], Double.isNaN(off) ? Double.POSITIVE_INFINITY : off);
                    return looks[0] > 41;
                }, () -> "the ship " + (find(level, id[0]) == null ? "not there" : "there") + ", held to " + (player[0] == null ? null : CrewSetDown.craft(player[0])), () -> {
                    Vector3d held = CrewSetDown.spot(player[0], id[0]);
                    double flown = new Vector3d(backAt[0]).distance(leftAt[0]);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: crew: left a server aboard in %s, back in the ship %s: %.1f blocks on from where they left it, there after %d ticks, at most %.3f off their spot in 40 ticks",
                            level.dimension().location(), putAway ? "put away meanwhile" : "that flew on", flown, waited[0] - looks[0] + 1, farthest[0]));
                    helper.assertTrue(farthest[0] < 0.05, "The server must keep them at their spot on the ship: " + farthest[0] + " blocks off");
                    helper.assertTrue(held != null && held.distance(spot[0]) < 0.25, "The spot they are held at must be the one they left: " + held + ", the spot " + spot[0]);
                    helper.assertTrue(putAway || flown > 15, "The ship must have flown on for this test: " + flown + " blocks");
                    leave(player[0]);
                    player[0] = null;
                    TrackingPoint kept = list(level).getTrackingPoint(profile.getId());
                    helper.assertTrue(kept != null && id[0].equals(kept.subLevelID()) && kept.point().distance(spot[0]) < 0.25, "Leaving again before their game has said a word, they must keep their place: " + kept);
                })
                .start();
    }
    private static ServerPlayer comeIn(MinecraftServer server, GameProfile profile) {
        var cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }
    private static void leave(ServerPlayer player) { player.connection.onDisconnect(new DisconnectionDetails(Component.literal("the test's own leaving"))); }
    private static void deleteSaves(MinecraftServer server, UUID id) {
        try {
            for (String end : new String[] {".dat", ".dat_old"}) Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + end));
            for (var folder : new LevelResource[] {LevelResource.PLAYER_STATS_DIR, LevelResource.PLAYER_ADVANCEMENTS_DIR}) Files.deleteIfExists(server.getWorldPath(folder).resolve(id + ".json"));
        } catch (IOException e) { BeyondTheCosmos.LOGGER.warn("A test's own player files stay: {}", e.toString()); }
    }

    private static ServerSubLevel floor(ServerLevel level, BlockPos at) { return floor(level, at, 0); }
    private static ServerSubLevel floor(ServerLevel level, BlockPos at, int over) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) level.setBlockAndUpdate(at.offset(x, 0, z), Blocks.IRON_BLOCK.defaultBlockState());
        var crafts = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(crafts.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                at.getX(), at.getY(), at.getZ(), at.getX() + 2, at.getY() + over, at.getZ() + 2));
        for (var made : crafts.getAllSubLevels()) if (!before.contains(made) && made instanceof ServerSubLevel craft) return craft;
        throw new GameTestAssertException("Sable did not make the floor a craft");
    }
    private static Vector3d middle(ServerSubLevel craft) {
        var blocks = craft.getPlot().getBoundingBox();
        return new Vector3d(blocks.minX() + 1.5, blocks.minY() + 1.0, blocks.minZ() + 1.5);
    }
    private static void force(ServerLevel level, BlockPos at, boolean loaded) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, loaded);
    }
    private static ServerPlayer someone(ServerLevel level, String name) { return FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name)); }
    private static SubLevelTrackingPointSavedData list(ServerLevel level) { return SubLevelTrackingPointSavedData.getOrLoad(level); }
    private static void forget(ServerPlayer player) { for (var level : player.server.getAllLevels()) list(level).removeTrackingPoint(player.getUUID()); }
    @Nullable private static ServerSubLevel find(ServerLevel level, @Nullable UUID id) {
        return id != null && SubLevelContainer.getContainer(level).getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved() ? craft : null;
    }
    private static void remove(@Nullable ServerSubLevel craft) {
        if (craft != null && !craft.isRemoved()) SubLevelContainer.getContainer(craft.getLevel()).removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
    }

    private CrewGameTests() {}
}
