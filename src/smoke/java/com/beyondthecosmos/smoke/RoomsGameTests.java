package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.rooms.Airtight;
import com.beyondthecosmos.rooms.OxygenSupplyBlock;
import com.beyondthecosmos.rooms.OxygenSupplyBlockEntity;
import com.beyondthecosmos.rooms.Room;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.rooms.RoomsContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.suit.Oxygen;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Sealed rooms on the server. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RoomsGameTests {
    private static final String BATCH = "rooms";

    private static ServerLevel moon(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(CelestialBodies.MOON_DIMENSION); }
    private static BlockPos place(ServerLevel level, int k, int tall) {
        int x = 6000 + 96 * k, z = 6000;
        for (int cx = (x - 2) >> 4; cx <= (x + 14) >> 4; cx++) for (int cz = (z - 2) >> 4; cz <= (z + 14) >> 4; cz++) {
            level.setChunkForced(cx, cz, true);
            level.getChunk(cx, cz);
        }
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        return new BlockPos(x, Math.min(ground + 24, level.getMaxBuildHeight() - tall - 4), z);
    }
    private static void letGo(ServerLevel level, BlockPos at) {
        for (int cx = (at.getX() - 2) >> 4; cx <= (at.getX() + 14) >> 4; cx++) for (int cz = (at.getZ() - 2) >> 4; cz <= (at.getZ() + 14) >> 4; cz++) level.setChunkForced(cx, cz, false);
    }
    public static void box(ServerLevel level, BlockPos in, int sx, int sy, int sz, BlockState wall) {
        for (int x = -1; x <= sx; x++) for (int y = -1; y <= sy; y++) for (int z = -1; z <= sz; z++) {
            boolean shell = x == -1 || y == -1 || z == -1 || x == sx || y == sy || z == sz;
            level.setBlockAndUpdate(in.offset(x, y, z), shell ? wall : Blocks.AIR.defaultBlockState());
        }
    }
    public static OxygenSupplyBlockEntity supply(ServerLevel level, BlockPos at, int oxygen) {
        level.setBlockAndUpdate(at, RoomsContent.OXYGEN_SUPPLY.get().defaultBlockState());
        var supply = (OxygenSupplyBlockEntity) level.getBlockEntity(at);
        supply.set(oxygen);
        return supply;
    }
    static ServerPlayer someone(ServerLevel level, BlockPos feet, String name) {
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
        player.setPos(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
        for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) player.setItemSlot(slot, ItemStack.EMPTY);
        player.getInventory().clearContent();
        player.setAirSupply(player.getMaxAirSupply());
        return player;
    }
    private static OxygenSupplyBlock.Lamp lamp(ServerLevel level, BlockPos at) { return level.getBlockState(at).getValue(OxygenSupplyBlock.LAMP); }
    private static void needingAir(Runnable test) {
        Boolean before = Oxygen.forced;
        Oxygen.forced = true;
        try { test.run(); } finally { Oxygen.forced = before; }
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void closed_doors_hold_air_and_open_ones_do_not(GameTestHelper helper) {
        var stone = Blocks.STONE.defaultBlockState();
        for (Direction face : Direction.values()) {
            helper.assertTrue(Airtight.closes(stone, face) && Airtight.closes(Blocks.GLASS.defaultBlockState(), face) && Airtight.closes(Blocks.IRON_BLOCK.defaultBlockState(), face),
                    "A full block and glass must hold air on every side: " + face);
            helper.assertTrue(!Airtight.closes(Blocks.AIR.defaultBlockState(), face) && !Airtight.closes(Blocks.GLASS_PANE.defaultBlockState(), face)
                            && !Airtight.closes(Blocks.IRON_BARS.defaultBlockState(), face) && !Airtight.closes(Blocks.OAK_FENCE.defaultBlockState(), face)
                            && !Airtight.closes(Blocks.LADDER.defaultBlockState(), face) && !Airtight.closes(Blocks.TORCH.defaultBlockState(), face),
                    "Air, panes, bars, fences, ladders and torches must hold nothing: " + face);
            helper.assertTrue(!Airtight.closes(Blocks.WHITE_CARPET.defaultBlockState(), face) && !Airtight.closes(Blocks.SNOW.defaultBlockState(), face)
                    && !Airtight.closes(Blocks.OAK_LEAVES.defaultBlockState(), face), "Carpets, snow and leaves must hold nothing: " + face);
        }
        var door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
        var open = door.setValue(DoorBlock.OPEN, true);
        int closedSides = 0, openSides = 0;
        for (Direction face : Direction.values()) { if (Airtight.closes(door, face)) closedSides++; if (Airtight.closes(open, face)) openSides++; }
        helper.assertTrue(Airtight.closes(door, Direction.WEST) && !Airtight.closes(door, Direction.EAST) && closedSides == 1, "A closed door must hold air on the side its leaf stands at, and only there: " + closedSides);
        helper.assertTrue(!Airtight.closes(open, Direction.WEST) && !Airtight.closes(open, Direction.EAST) && openSides == 1, "An open door must leave the way through it free: " + openSides);
        var hatch = Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.BOTTOM);
        helper.assertTrue(Airtight.closes(hatch, Direction.DOWN) && !Airtight.closes(hatch, Direction.UP), "A closed trapdoor must hold air where it lies");
        helper.assertTrue(!Airtight.closes(hatch.setValue(TrapDoorBlock.OPEN, true), Direction.DOWN) && !Airtight.closes(hatch.setValue(TrapDoorBlock.OPEN, true), Direction.UP),
                "An open trapdoor must leave the way up and down free");
        var slab = Blocks.STONE_SLAB.defaultBlockState();
        helper.assertTrue(Airtight.closes(slab, Direction.DOWN) && !Airtight.closes(slab, Direction.UP) && !Airtight.closes(slab, Direction.NORTH), "A slab must hold air on its flat side alone");
        helper.assertTrue(Airtight.closes(slab.setValue(SlabBlock.TYPE, SlabType.TOP), Direction.UP) && Airtight.closes(slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE), Direction.NORTH), "A top slab holds above, a double slab all round");
        var stairs = Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        helper.assertTrue(Airtight.closes(stairs, Direction.DOWN) && Airtight.closes(stairs, Direction.NORTH) && !Airtight.closes(stairs, Direction.SOUTH) && !Airtight.closes(stairs, Direction.UP),
                "Stairs must hold air below and behind");
        helper.assertTrue(Airtight.closes(RoomsContent.OXYGEN_SUPPLY.get().defaultBlockState(), Direction.UP), "The Oxygen Supply is a full block: it closes a wall it is built into");
        helper.assertTrue(OxygenSupplyBlock.level(0) == 0 && OxygenSupplyBlock.level(1) == 1 && OxygenSupplyBlock.level(Rooms.STORE_FULL / 4) == 1 && OxygenSupplyBlock.level(Rooms.STORE_FULL / 4 + 1) == 2
                && OxygenSupplyBlock.level(Rooms.STORE_FULL) == 4, "The gauge must show a light for each quarter of the store begun");
        helper.succeed();
    }

    private static boolean full(ServerLevel level, BlockPos cell) {
        Room room = Rooms.at(level, cell);
        return room != null && !room.draining() && room.pressure() == 1;
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void a_closed_room_is_filled_at_its_cost_and_gives_air(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos in = place(moon, 0, 6);
        box(moon, in, 3, 3, 3, Blocks.GLASS.defaultBlockState());
        BlockPos at = in.offset(-1, 1, 1), cell = in.offset(1, 1, 1);
        var supply = supply(moon, at, 100_000);
        new TestSteps(helper, 580, () -> letGo(moon, in))
                .then("the room found", 1, () -> Rooms.at(moon, cell) != null, () -> {
                    Room room = Rooms.at(moon, cell);
                    helper.assertTrue(room.size() == 27 && !room.draining() && room.craft() == null, "The closed space must be one room of 27 blocks: " + room.size());
                    helper.assertTrue(room.pressure() > 0 && room.pressure() < 0.3f && !room.breathable(), "Just found, the room must be filling yet too thin to breathe: " + room.pressure());
                    helper.assertTrue(room.taps().size() == 1 && room.taps().get(0).pos().equals(at) && room.taps().get(0).face() == Direction.EAST, "The room must be the supply's, by its east face: " + room.taps());
                })
                .then("the room full", 1, () -> full(moon, cell), () -> needingAir(() -> {
                    Room room = Rooms.at(moon, cell);
                    int cost = 100_000 - supply.oxygen();
                    System.out.println("COSMOS_TEST: rooms: a room of 27 filled for " + cost + " of the store (16,200 by the rule); lamp " + lamp(moon, at) + ", gauge " + moon.getBlockState(at).getValue(OxygenSupplyBlock.LEVEL));
                    helper.assertTrue(room.breathable(), "A full room must have air to breathe");
                    helper.assertTrue(Math.abs(cost - 27 * Rooms.CELL_OXYGEN) <= 60, "Filling 27 blocks of space must cost 27 times " + Rooms.CELL_OXYGEN + " of the store: " + cost);
                    helper.assertTrue(lamp(moon, at) == OxygenSupplyBlock.Lamp.SEALED && moon.getBlockState(at).getValue(OxygenSupplyBlock.LEVEL) == 1, "Its lamp must be green and its gauge show one light");
                    helper.assertTrue(supply.sealed() && !supply.leaking() && supply.cells() == 27, "The supply must know its room: " + supply.cells());
                    var inside = someone(moon, in.offset(1, 0, 1), "rooms-in");
                    var outside = someone(moon, in.offset(-3, 0, 1), "rooms-out");
                    helper.assertTrue(Rooms.roomOf(inside) == room && Rooms.air(inside) && Oxygen.breathableAt(inside) && !Oxygen.airless(inside), "In the room there must be air to breathe");
                    helper.assertTrue(Rooms.roomOf(outside) == null && !Rooms.air(outside) && Oxygen.airless(outside), "Outside the room, by the supply's other face, there must be none");
                    for (int tick = 0; tick < 40; tick++) { CommonHooks.onLivingBreathe(inside, 1, 4); CommonHooks.onLivingBreathe(outside, 1, 4); }
                    helper.assertTrue(inside.getAirSupply() == inside.getMaxAirSupply() && outside.getAirSupply() == outside.getMaxAirSupply() - 40,
                            "Breath must stay full inside and run down outside: " + inside.getAirSupply() + ", " + outside.getAirSupply());
                    var tag = supply.saveWithoutMetadata(moon.registryAccess());
                    helper.assertTrue(tag.getInt("Oxygen") == supply.oxygen() && tag.getFloat("Air" + Direction.EAST.get3DDataValue()) == 1 && !tag.contains("Air" + Direction.WEST.get3DDataValue()),
                            "The supply must write down its store and the air of the room at its face: " + tag);
                }))
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 800)
    public static void an_open_door_lets_the_air_out_and_closed_in_time_keeps_what_is_left(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos in = place(moon, 1, 6);
        box(moon, in, 3, 3, 3, Blocks.IRON_BLOCK.defaultBlockState());
        BlockPos at = in, cell = in.offset(1, 1, 1);
        var supply = supply(moon, at, 100_000);
        BlockPos foot = in.offset(3, 0, 1);
        var door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
        Runnable shut = () -> {
            moon.setBlock(foot, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
            moon.setBlock(foot.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
        };
        Runnable open = () -> {
            moon.setBlock(foot, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER).setValue(DoorBlock.OPEN, true), Block.UPDATE_CLIENTS);
            moon.setBlock(foot.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER).setValue(DoorBlock.OPEN, true), Block.UPDATE_CLIENTS);
        };
        shut.run();
        int[] before = new int[1];
        new TestSteps(helper, 780, () -> letGo(moon, in))
                .then("the room full behind its closed door", 1, () -> full(moon, cell), () -> {
                    Room room = Rooms.at(moon, cell);
                    helper.assertTrue(room.size() == 26, "Behind its closed door the room must have 26 blocks (the supply stands in it): " + room.size());
                    before[0] = supply.oxygen();
                    open.run();
                    Rooms.findNow(moon);
                    Room leak = Rooms.at(moon, cell);
                    helper.assertTrue(leak != null && leak.draining() && leak.breathable(), "The door opened, the room must be losing its air, which can still be breathed");
                })
                .then("the lamp red", 6, () -> {
                    helper.assertTrue(lamp(moon, at) == OxygenSupplyBlock.Lamp.LEAK && supply.leaking(), "The lamp must be red while the room loses its air: " + lamp(moon, at));
                })
                .then("a second open", 14, () -> {
                    Room leak = Rooms.at(moon, cell);
                    helper.assertTrue(leak != null && leak.draining() && Math.abs(leak.pressure() - 0.8f) < 0.03f, "A second on a fifth of the air must be gone: " + (leak == null ? "no room" : leak.pressure()));
                    helper.assertTrue(supply.oxygen() == before[0], "A room losing its air must not be filled: " + (before[0] - supply.oxygen()) + " of the store went");
                    shut.run();
                    Rooms.findNow(moon);
                    Room room = Rooms.at(moon, cell);
                    helper.assertTrue(room != null && !room.draining() && room.size() == 26 && Math.abs(room.pressure() - 0.8f) < 0.03f, "Closed again, the room must keep the air it has left: " + (room == null ? "none" : room.pressure()));
                })
                .then("made up again", 1, () -> full(moon, cell), () -> {
                    int cost = before[0] - supply.oxygen();
                    System.out.println("COSMOS_TEST: rooms: a fifth of a room of 26 made up for " + cost + " of the store (3,120 by the rule)");
                    helper.assertTrue(cost > 2_400 && cost < 3_900, "Making up a fifth of 26 blocks must cost about 3,120: " + cost);
                })
                .then("the lamp green again", 6, () -> {
                    helper.assertTrue(lamp(moon, at) == OxygenSupplyBlock.Lamp.SEALED, "The lamp must be green again: " + lamp(moon, at));
                    open.run();
                    Rooms.findNow(moon);
                })
                .then("open 55 ticks", 55, () -> {
                    Room leak = Rooms.at(moon, cell);
                    helper.assertTrue(leak != null && leak.draining() && !leak.breathable(), "Open for 55 ticks, the room's air must be too thin to breathe: " + (leak == null ? "no room" : leak.pressure()));
                })
                .then("the air gone", 1, () -> Rooms.at(moon, cell) == null, () -> { })
                .then("the lamp amber", 6, () -> {
                    helper.assertTrue(lamp(moon, at) == OxygenSupplyBlock.Lamp.OPEN && !supply.sealed() && !supply.leaking(), "With nothing closed round it the lamp must be amber: " + lamp(moon, at));
                    var inside = someone(moon, in.offset(1, 0, 1), "rooms-door");
                    needingAir(() -> helper.assertTrue(!Rooms.air(inside) && Oxygen.airless(inside), "In the opened room there must be nothing to breathe"));
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void a_room_too_large_for_one_supply_takes_two(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos in = place(moon, 2, 13);
        box(moon, in, 10, 9, 10, Blocks.STONE.defaultBlockState());
        var first = supply(moon, in, 100_000);
        BlockPos middle = in.offset(5, 5, 5);
        new TestSteps(helper, 580, () -> {
            for (int x = -1; x <= 10; x++) for (int y = -1; y <= 9; y++) for (int z = -1; z <= 10; z++) moon.setBlock(in.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            letGo(moon, in);
        })
                .then("the supply at work", 1, () -> lamp(moon, in) != OxygenSupplyBlock.Lamp.OFF, () -> { })
                .then("a second's looking", 20, () -> {
                    helper.assertTrue(Rooms.at(moon, middle) == null && !first.sealed(), "899 blocks of space must be too many for one supply");
                    helper.assertTrue(first.oxygen() == 100_000 && lamp(moon, in) == OxygenSupplyBlock.Lamp.OPEN, "It must fill nothing, its lamp amber: " + first.oxygen() + ", " + lamp(moon, in));
                    supply(moon, in.offset(9, 0, 9), 100_000);
                })
                .then("the hall found", 1, () -> Rooms.at(moon, middle) != null, () -> {
                    Room room = Rooms.at(moon, middle);
                    helper.assertTrue(room.size() == 898 && room.supplies() == 2, "Two supplies must have the hall between them: " + room.size() + " blocks, " + room.supplies() + " supplies");
                    helper.assertTrue(first.sealed() && room.pressure() > 0, "The hall must be filling: " + room.pressure());
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void a_wall_across_a_room_leaves_a_pocket_with_the_air_it_has(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos in = place(moon, 3, 6);
        box(moon, in, 5, 3, 3, Blocks.STONE.defaultBlockState());
        var supply = supply(moon, in, 100_000);
        BlockPos near = in.offset(1, 1, 1), far = in.offset(4, 1, 1);
        new TestSteps(helper, 580, () -> letGo(moon, in))
                .then("the room full", 1, () -> full(moon, far), () -> {
                    Room whole = Rooms.at(moon, far);
                    helper.assertTrue(whole.size() == 44 && Rooms.at(moon, near) == whole, "The room must be one of 44: " + whole.size());
                    for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) moon.setBlockAndUpdate(in.offset(2, y, z), Blocks.STONE.defaultBlockState());
                    Rooms.findNow(moon);
                    Room kept = Rooms.at(moon, near), pocket = Rooms.at(moon, far);
                    helper.assertTrue(kept != null && kept.size() == 17 && kept.supplies() == 1 && kept.pressure() == 1, "The supply's side must stay its room, full: " + (kept == null ? "none" : kept.size()));
                    helper.assertTrue(pocket != null && pocket != kept && pocket.size() == 18 && pocket.taps().isEmpty() && pocket.pressure() == 1 && !pocket.draining(),
                            "The other side must be a closed pocket with its air: " + (pocket == null ? "none" : pocket.size() + " at " + pocket.pressure()));
                    int store = supply.oxygen();
                    var inside = someone(moon, in.offset(4, 0, 1), "rooms-pocket");
                    needingAir(() -> {
                        helper.assertTrue(Rooms.roomOf(inside) == pocket && !Oxygen.airless(inside), "In the pocket there must be air to breathe");
                        Oxygen.second(inside);
                    });
                    helper.assertTrue(supply.oxygen() == store && Math.abs(pocket.pressure() - (1 - 20f / (18 * Rooms.CELL_OXYGEN))) < 1.0E-5f,
                            "A second's breath in the pocket must come out of the pocket's own air: " + pocket.pressure() + ", the store " + (store - supply.oxygen()));
                })
                .then("the pocket opened", 10, () -> {
                    helper.assertTrue(lamp(moon, in) == OxygenSupplyBlock.Lamp.SEALED && !supply.leaking(), "The supply's lamp must stay green: the pocket is no longer its room");
                    moon.setBlockAndUpdate(in.offset(5, 1, 1), Blocks.AIR.defaultBlockState());
                    Rooms.findNow(moon);
                    Room pocket = Rooms.at(moon, far), kept = Rooms.at(moon, near);
                    helper.assertTrue(pocket != null && pocket.draining(), "Opened, the pocket must lose its air");
                    helper.assertTrue(kept != null && !kept.draining() && kept.pressure() == 1, "The supply's room must not be touched by it");
                })
                .then("the pocket's air gone", 1, () -> Rooms.at(moon, far) == null, () -> {
                    helper.assertTrue(full(moon, near), "The supply's room must still be there, full");
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void breath_and_a_suits_filling_come_out_of_the_store(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos in = place(moon, 4, 6);
        box(moon, in, 3, 3, 3, Blocks.GLASS.defaultBlockState());
        var supply = supply(moon, in.offset(0, 0, 2), 100_000);
        BlockPos cell = in.offset(1, 1, 1);
        new TestSteps(helper, 580, () -> letGo(moon, in))
                .then("the room full", 1, () -> full(moon, cell), () -> needingAir(() -> {
                    Room room = Rooms.at(moon, cell);
                    helper.assertTrue(room.size() == 26, "The room must have 26 blocks: " + room.size());
                    var player = someone(moon, in.offset(1, 0, 1), "rooms-breath");
                    int store = supply.oxygen();
                    Oxygen.second(player);
                    helper.assertTrue(supply.oxygen() == store - 20, "A second's breath must come out of the store: " + (store - supply.oxygen()));
                    player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(SuitContent.HELMET.get()));
                    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(SuitContent.TORSO.get()));
                    player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(SuitContent.LEGS.get()));
                    player.setItemSlot(EquipmentSlot.FEET, new ItemStack(SuitContent.BOOTS.get()));
                    ItemStack torso = Suit.torso(player);
                    Suit.propellant(torso, 100);
                    var spare = new ItemStack(SuitContent.OXYGEN_TANK.get());
                    Suit.oxygen(spare, 100);
                    player.getInventory().setItem(4, spare);
                    helper.assertTrue(Oxygen.supplied(player) && !Oxygen.onTank(player) && !Oxygen.airless(player), "In a room's air the suit's tank must not be breathed from");
                    Suit.oxygen(torso, 0);
                    store = supply.oxygen();
                    Oxygen.second(player);
                    helper.assertTrue(Suit.oxygen(torso) == Rooms.TANK_FILL && Suit.oxygen(spare) == 100 + Rooms.TANK_FILL && Suit.propellant(torso) == 100,
                            "In a room the suit's tank and a spare must fill, and propellant not: " + Suit.oxygen(torso) + ", " + Suit.oxygen(spare) + ", " + Suit.propellant(torso));
                    helper.assertTrue(supply.oxygen() == store - 20 - 2 * Rooms.TANK_FILL, "What fills them must come out of the store: " + (store - supply.oxygen()));
                    torso.set(SuitContent.TANKS.get(), 1);
                    Suit.oxygen(torso, 0);
                    Oxygen.second(player);
                    helper.assertTrue(Suit.oxygen(torso) == 2 * Rooms.TANK_FILL, "A torso's titanium tanks must fill a minute from empty, as on Earth: " + Suit.oxygen(torso));
                    supply.set(0);
                    int held = Suit.oxygen(torso);
                    Oxygen.second(player);
                    helper.assertTrue(Suit.oxygen(torso) == held && Math.abs(room.pressure() - (1 - 20f / (26 * Rooms.CELL_OXYGEN))) < 1.0E-5f,
                            "With the store empty the room itself must be breathed down, and no tank fill: " + room.pressure() + ", " + Suit.oxygen(torso));
                    supply.set(1_000);
                    player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
                    player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                    player.getInventory().clearContent();
                    float air = room.pressure();
                    Oxygen.second(player);
                    helper.assertTrue(supply.oxygen() == 1_000 && room.pressure() == air, "A creative player must use no air: " + supply.oxygen());
                    player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
                }))
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void on_earth_the_store_fills_and_takes_a_tank_and_the_block_keeps_it(GameTestHelper helper) {
        ServerLevel earth = helper.getLevel();
        BlockPos in = new BlockPos(-47000, 200, -43000);
        earth.setChunkForced(in.getX() >> 4, in.getZ() >> 4, true);
        earth.getChunk(in.getX() >> 4, in.getZ() >> 4);
        box(earth, in, 3, 3, 3, Blocks.GLASS.defaultBlockState());
        var supply = supply(earth, in, 0);
        int[] store = new int[1];
        new TestSteps(helper, 580, () -> {
            for (int x = -1; x <= 3; x++) for (int y = -1; y <= 3; y++) for (int z = -1; z <= 3; z++) earth.setBlock(in.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            earth.setChunkForced(in.getX() >> 4, in.getZ() >> 4, false);
        })
                .then("the room found", 1, () -> Rooms.at(earth, in.offset(1, 1, 1)) != null, () -> store[0] = supply.oxygen())
                .then("two seconds of Earth's air", 40, () -> {
                    Room room = Rooms.at(earth, in.offset(1, 1, 1));
                    int gained = supply.oxygen() - store[0];
                    System.out.println("COSMOS_TEST: rooms: on Earth the store gained " + gained + " in 40 ticks (" + 2 * Rooms.STORE_FILL + " by the rule)");
                    helper.assertTrue(gained == 2 * Rooms.STORE_FILL, "In Earth's air the store must fill by itself, a 240th a second: " + gained + " in two seconds");
                    helper.assertTrue(room != null && room.pressure() == 1 && lamp(earth, in) == OxygenSupplyBlock.Lamp.SEALED, "A closed room on Earth must be full, the lamp green: " + (room == null ? "none" : room.pressure()) + ", " + lamp(earth, in));
                    ServerPlayer player = FakePlayerFactory.get(earth, new GameProfile(UUID.randomUUID(), "rooms-pour"));
                    var tank = new ItemStack(SuitContent.OXYGEN_TANK.get());
                    player.setItemInHand(InteractionHand.MAIN_HAND, tank);
                    int before = supply.oxygen();
                    earth.getBlockState(in).useItemOn(tank, earth, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(in), Direction.UP, in, false));
                    helper.assertTrue(supply.oxygen() == before + Suit.OXYGEN_FULL && Suit.oxygen(tank) == 0, "A tank poured in must go into the store: " + (supply.oxygen() - before) + ", the tank " + Suit.oxygen(tank));
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    var drops = Block.getDrops(earth.getBlockState(in), earth, in, supply);
                    helper.assertTrue(drops.size() == 1 && drops.get(0).is(RoomsContent.OXYGEN_SUPPLY_ITEM.get()) && drops.get(0).getOrDefault(SuitContent.OXYGEN.get(), -1) == supply.oxygen(),
                            "Taken down, the block must keep its store: " + drops);
                    earth.setBlockAndUpdate(in.offset(3, 1, 1), Blocks.AIR.defaultBlockState());
                    Rooms.findNow(earth);
                    helper.assertTrue(Rooms.at(earth, in.offset(1, 1, 1)) == null, "Opened on Earth, a room is simply no room: nothing drains there");
                })
                .then("the lamp amber", 10, () -> {
                    helper.assertTrue(lamp(earth, in) == OxygenSupplyBlock.Lamp.OPEN, "With nothing closed round it on Earth the lamp must be amber: " + lamp(earth, in));
                })
                .start();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void candles_and_frozen_oxygen_go_in_by_hand_and_by_hopper(GameTestHelper helper) {
        ServerLevel moon = moon(helper);
        BlockPos at = place(moon, 5, 4);
        var supply = supply(moon, at, 0);
        BlockPos hopperAt = at.above();
        int[] before = new int[1];
        new TestSteps(helper, 580, () -> {
            moon.setBlock(hopperAt, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            moon.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            letGo(moon, at);
        })
                .then("by hand", 2, () -> {
                    ServerPlayer player = FakePlayerFactory.get(moon, new GameProfile(UUID.randomUUID(), "rooms-feed"));
                    player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
                    var frozen = new ItemStack(OresContent.FROZEN_OXYGEN.get(), 5);
                    player.setItemInHand(InteractionHand.MAIN_HAND, frozen);
                    var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
                    supply.set(Rooms.STORE_FULL - 2 * Rooms.FROZEN_OXYGEN - 100);
                    var event = CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit);
                    helper.assertTrue(event.isCanceled() && frozen.getCount() == 4 && supply.oxygen() == Rooms.STORE_FULL - Rooms.FROZEN_OXYGEN - 100,
                            "A right-click must put one piece of frozen oxygen in, half an hour: " + frozen.getCount() + " left, the store " + supply.oxygen());
                    player.setShiftKeyDown(true);
                    CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit);
                    helper.assertTrue(frozen.getCount() == 3 && supply.oxygen() == Rooms.STORE_FULL - 100, "Sneaking, as many as fit whole must go in (one here): " + frozen.getCount() + " left, the store " + supply.oxygen());
                    CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit);
                    helper.assertTrue(frozen.getCount() == 3 && supply.oxygen() == Rooms.STORE_FULL - 100, "With no room for a whole one nothing must go in: " + frozen.getCount());
                    player.setShiftKeyDown(false);
                    supply.set(0);
                    var candles = new ItemStack(OresContent.OXYGEN_CANDLE.get(), 2);
                    player.setItemInHand(InteractionHand.MAIN_HAND, candles);
                    CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit);
                    helper.assertTrue(candles.getCount() == 1 && supply.oxygen() == Rooms.CANDLE, "A candle must put its ten minutes in: " + supply.oxygen());
                    var dirt = new ItemStack(Blocks.DIRT, 3);
                    player.setItemInHand(InteractionHand.MAIN_HAND, dirt);
                    helper.assertTrue(!CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit).isCanceled() && supply.oxygen() == Rooms.CANDLE, "Anything else must be left to Minecraft");
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    var inlet = moon.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.NORTH);
                    helper.assertTrue(inlet != null, "The supply must take items from its sides");
                    var three = new ItemStack(OresContent.OXYGEN_CANDLE.get(), 3);
                    helper.assertTrue(inlet.insertItem(0, three, true).isEmpty() && supply.oxygen() == Rooms.CANDLE, "Trying, nothing must go in yet");
                    helper.assertTrue(inlet.insertItem(0, three, false).isEmpty() && supply.oxygen() == 4 * Rooms.CANDLE, "Three candles must go in through the item handler: " + supply.oxygen());
                    helper.assertTrue(inlet.extractItem(0, 64, false).isEmpty() && inlet.insertItem(0, new ItemStack(Blocks.DIRT, 3), false).getCount() == 3, "Nothing must come out, and nothing else go in");
                    moon.setBlockAndUpdate(hopperAt, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
                    ((HopperBlockEntity) moon.getBlockEntity(hopperAt)).setItem(0, new ItemStack(OresContent.OXYGEN_CANDLE.get(), 2));
                    before[0] = supply.oxygen();
                })
                .then("the hopper emptied into it", 1, () -> moon.getBlockEntity(hopperAt) instanceof HopperBlockEntity hopper && hopper.isEmpty(), () -> {
                    System.out.println("COSMOS_TEST: rooms: a hopper fed two candles into a supply: the store " + before[0] + " to " + supply.oxygen() + " (" + 2 * Rooms.CANDLE + " more by the rule)");
                    helper.assertTrue(supply.oxygen() == before[0] + 2 * Rooms.CANDLE, "A hopper's two candles must put twenty minutes in: " + (supply.oxygen() - before[0]));
                })
                .start();
    }

    private RoomsGameTests() {}
}
