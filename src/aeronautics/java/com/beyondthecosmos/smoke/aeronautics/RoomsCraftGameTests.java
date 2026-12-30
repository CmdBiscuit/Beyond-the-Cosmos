package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rooms.OxygenSupplyBlock;
import com.beyondthecosmos.rooms.OxygenSupplyBlockEntity;
import com.beyondthecosmos.rooms.Room;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.smoke.RoomsGameTests;
import com.beyondthecosmos.smoke.TestSteps;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.suit.Oxygen;
import com.mojang.authlib.GameProfile;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.HashSet;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** A sealed room on a Create Aeronautics craft. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RoomsCraftGameTests {
    private static ServerPlayer someone(ServerLevel level, Vec3 feet, String name) {
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
        player.setPos(feet.x, feet.y, feet.z);
        return player;
    }
    @Nullable private static ServerSubLevel find(ServerLevel level, @Nullable UUID id) {
        if (id == null) return null;
        var crafts = SubLevelContainer.getContainer(level);
        return crafts != null && crafts.getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved() ? craft : null;
    }
    private static void remove(ServerLevel level, @Nullable UUID id) {
        var craft = find(level, id);
        if (craft != null) SubLevelContainer.getContainer(level).removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
    }
    @Nullable private static UUID assemble(ServerLevel level, BlockPos in) {
        var crafts = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(crafts.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                in.getX() - 1, in.getY() - 1, in.getZ() - 1, in.getX() + 3, in.getY() + 3, in.getZ() + 3));
        for (var made : crafts.getAllSubLevels()) if (!before.contains(made) && made instanceof ServerSubLevel server) return server.getUniqueId();
        return null;
    }
    @Nullable private static BlockPos supplyOn(ServerLevel level, @Nullable ServerSubLevel craft) {
        var blocks = craft == null ? null : craft.getPlot().getBoundingBox();
        if (blocks == null) return null;
        for (BlockPos each : BlockPos.betweenClosed(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ()))
            if (level.getBlockState(each).getBlock() instanceof OxygenSupplyBlock && level.getBlockEntity(each) instanceof OxygenSupplyBlockEntity) return each.immutable();
        return null;
    }

    @GameTest(template = "empty", batch = "rooms", timeoutTicks = 900)
    public static void a_cabin_made_a_craft_keeps_its_air_and_loses_it_when_opened(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos in = AeronauticsGameTests.quiet(space, 23);
        for (int cx = (in.getX() - 2) >> 4; cx <= (in.getX() + 5) >> 4; cx++) for (int cz = (in.getZ() - 2) >> 4; cz <= (in.getZ() + 5) >> 4; cz++) space.setChunkForced(cx, cz, true);
        OxygenSupplyBlockEntity[] built = new OxygenSupplyBlockEntity[1];
        UUID[] id = new UUID[1];
        int[] store = new int[1];
        BlockPos[] plot = new BlockPos[1];
        ServerPlayer[] inside = new ServerPlayer[1];
        new TestSteps(helper, 880, () -> {
            remove(space, id[0]);
            for (int cx = (in.getX() - 2) >> 4; cx <= (in.getX() + 5) >> 4; cx++) for (int cz = (in.getZ() - 2) >> 4; cz <= (in.getZ() + 5) >> 4; cz++) space.setChunkForced(cx, cz, false);
        })
                .then("the cabin built", 20, () -> {
                    RoomsGameTests.box(space, in, 3, 3, 3, Blocks.IRON_BLOCK.defaultBlockState());
                    built[0] = RoomsGameTests.supply(space, in.offset(-1, 1, 1), 100_000);
                })
                .then("the cabin full, made a craft", 1, () -> {
                    Room room = Rooms.at(space, in.offset(1, 1, 1));
                    return room != null && room.pressure() == 1;
                }, () -> {
                    Room room = Rooms.at(space, in.offset(1, 1, 1));
                    helper.assertTrue(room.size() == 27 && room.craft() == null, "Built in space, the cabin must be a full room of the world's own: " + room.size());
                    store[0] = built[0].oxygen();
                    id[0] = assemble(space, in);
                    helper.assertTrue(id[0] != null, "Sable must make the cabin a craft");
                    CraftGravity.exempt(find(space, id[0]), true);
                })
                .then("the craft's room found", 1, () -> {
                    plot[0] = supplyOn(space, find(space, id[0]));
                    return plot[0] != null && Rooms.at(space, plot[0].offset(2, 0, 0)) != null;
                }, () -> {
                    var craft = find(space, id[0]);
                    var supply = (OxygenSupplyBlockEntity) space.getBlockEntity(plot[0]);
                    BlockPos cell = plot[0].offset(2, 0, 0);
                    Room room = Rooms.at(space, cell);
                    System.out.println("COSMOS_TEST: rooms: the cabin made a craft: its supply at " + plot[0].toShortString() + " (built at " + in.offset(-1, 1, 1).toShortString() + "), its room "
                            + room.size() + " blocks at " + room.pressure() + ", on craft " + room.craft() + "; the store " + supply.oxygen() + " (" + store[0] + " before)");
                    helper.assertTrue(room.size() == 27 && craft.getUniqueId().equals(room.craft()), "The cabin must be a room of the craft's: " + room.size() + " on " + room.craft());
                    helper.assertTrue(room.pressure() == 1 && supply.oxygen() == store[0], "Made a craft, the cabin must keep its air at no cost: " + room.pressure() + ", the store " + (store[0] - supply.oxygen()) + " less");
                    helper.assertTrue(Rooms.at(space, in.offset(1, 1, 1)) == null, "Where the cabin was built no room of the world's own must be left (and none losing air)");
                })
                .then("someone in the cabin", 6, () -> {
                    var craft = find(space, id[0]);
                    BlockPos cell = plot[0].offset(2, 0, 0);
                    Room room = Rooms.at(space, cell);
                    helper.assertTrue(space.getBlockState(plot[0]).getValue(OxygenSupplyBlock.LAMP) == OxygenSupplyBlock.Lamp.SEALED, "Its lamp must be green on the craft");
                    var pose = craft.logicalPose();
                    inside[0] = someone(space, pose.transformPosition(new Vec3(cell.getX() + 0.5, cell.getY() - 1, cell.getZ() + 0.5)), "rooms-cabin");
                    var outside = someone(space, pose.transformPosition(new Vec3(cell.getX() + 0.5, cell.getY() + 4, cell.getZ() + 0.5)), "rooms-hull");
                    Boolean forced = Oxygen.forced;
                    Oxygen.forced = true;
                    try {
                        helper.assertTrue(Rooms.roomOf(inside[0]) == room && Rooms.air(inside[0]) && !Oxygen.airless(inside[0]), "In the cabin of a craft there must be air to breathe");
                        helper.assertTrue(Rooms.roomOf(outside) == null && Oxygen.airless(outside), "On the craft's roof there must be none");
                    } finally { Oxygen.forced = forced; }
                    space.setBlockAndUpdate(plot[0].offset(4, 0, 0), Blocks.AIR.defaultBlockState());
                    Rooms.findNow(space);
                    Room leak = Rooms.at(space, cell);
                    helper.assertTrue(leak != null && leak.draining(), "A wall out, the cabin must be losing its air");
                })
                .then("the lamp red", 4, () -> {
                    helper.assertTrue(space.getBlockState(plot[0]).getValue(OxygenSupplyBlock.LAMP) == OxygenSupplyBlock.Lamp.LEAK, "Its lamp must be red while the cabin loses its air");
                })
                .then("the cabin's air gone", 1, () -> Rooms.at(space, plot[0].offset(2, 0, 0)) == null, () -> {
                    helper.assertTrue(Rooms.roomOf(inside[0]) == null, "With the cabin's air gone nobody in it has any");
                })
                .then("the lamp amber", 6, () -> {
                    helper.assertTrue(space.getBlockState(plot[0]).getValue(OxygenSupplyBlock.LAMP) == OxygenSupplyBlock.Lamp.OPEN, "With the cabin open its lamp must be amber");
                })
                .start();
    }

    @GameTest(template = "empty", batch = "rooms", timeoutTicks = 1200)
    public static void a_cabin_climbing_into_space_keeps_earths_air(GameTestHelper helper) {
        var earth = helper.getLevel();
        var space = earth.getServer().getLevel(CelestialBodies.SPACE);
        var body = CelestialBodies.EARTH;
        BlockPos in = new BlockPos(-46400, 60, -40400);
        for (int cx = (in.getX() - 2) >> 4; cx <= (in.getX() + 5) >> 4; cx++) for (int cz = (in.getZ() - 2) >> 4; cz <= (in.getZ() + 5) >> 4; cz++) earth.setChunkForced(cx, cz, true);
        UUID[] id = new UUID[1];
        int[] store = new int[1], inSpace = new int[1];
        boolean[] over = new boolean[1];
        for (int tick = 1; tick <= 1100; tick++) helper.runAfterDelay(tick, () -> {
            if (over[0]) return;
            long now = space.getGameTime();
            for (int ahead = 0; ahead <= 20; ahead += 10)
                SpaceTravel.prewarmArrival(space, body.launchPosition(in.getX() + 1.5, in.getZ() + 1.5, now + ahead), 3);
        });
        new TestSteps(helper, 1180, () -> {
            over[0] = true;
            remove(space, id[0]);
            remove(earth, id[0]);
            for (int cx = (in.getX() - 2) >> 4; cx <= (in.getX() + 5) >> 4; cx++) for (int cz = (in.getZ() - 2) >> 4; cz <= (in.getZ() + 5) >> 4; cz++) earth.setChunkForced(cx, cz, false);
        })
                .then("the cabin built on Earth", 20, () -> {
                    RoomsGameTests.box(earth, in, 3, 3, 3, Blocks.IRON_BLOCK.defaultBlockState());
                    RoomsGameTests.supply(earth, in.offset(-1, 1, 1), 50_000);
                })
                .then("the cabin full, made a craft", 1, () -> {
                    Room room = Rooms.at(earth, in.offset(1, 1, 1));
                    return room != null && room.pressure() == 1;
                }, () -> {
                    store[0] = ((OxygenSupplyBlockEntity) earth.getBlockEntity(in.offset(-1, 1, 1))).oxygen();
                    id[0] = assemble(earth, in);
                    helper.assertTrue(id[0] != null, "Sable must make the cabin a craft on Earth");
                })
                .then("sent up to Earth's edge", 20, () -> find(earth, id[0]) != null, () -> {
                    var handle = RigidBodyHandle.of(find(earth, id[0]));
                    handle.teleport(new Vector3d(in.getX() + 1.5, body.exitAltitude() - 3.5, in.getZ() + 1.5), new Quaterniond());
                    handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                    handle.addLinearAndAngularVelocity(new Vector3d(0, 20, 0), new Vector3d());
                })
                .then("in space ten ticks", 1, () -> find(space, id[0]) != null && ++inSpace[0] >= 10, () -> {
                    var above = find(space, id[0]);
                    BlockPos plot = supplyOn(space, above);
                    helper.assertTrue(plot != null, "The supply must have crossed with the cabin");
                    var supply = (OxygenSupplyBlockEntity) space.getBlockEntity(plot);
                    Room room = Rooms.at(space, plot.offset(2, 0, 0));
                    System.out.println("COSMOS_TEST: rooms: a cabin crossed from Earth into space: ten ticks there its room " + (room == null ? "none" : room.size() + " blocks, " + room.pressure() + " full")
                            + "; the store " + supply.oxygen() + " (" + store[0] + " on Earth when it was made a craft); lamp " + space.getBlockState(plot).getValue(OxygenSupplyBlock.LAMP));
                    helper.assertTrue(room != null && room.size() == 27 && above.getUniqueId().equals(room.craft()), "In space the cabin must be the craft's room: " + (room == null ? "none" : room.size()));
                    helper.assertTrue(room.pressure() == 1, "It must have crossed with Earth's air in it: " + room.pressure() + " full");
                    helper.assertTrue(supply.oxygen() >= store[0], "The crossing must cost the store nothing: " + (store[0] - supply.oxygen()) + " less");
                    helper.assertTrue(space.getBlockState(plot).getValue(OxygenSupplyBlock.LAMP) == OxygenSupplyBlock.Lamp.SEALED, "Its lamp must be green in space");
                })
                .start();
    }

    private RoomsCraftGameTests() {}
}
