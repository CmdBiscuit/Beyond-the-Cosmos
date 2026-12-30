package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.gravity.GravityContent;
import com.beyondthecosmos.gravity.GravityField;
import com.beyondthecosmos.gravity.GravityGeneratorBlock;
import com.beyondthecosmos.gravity.GravityGeneratorBlockEntity;
import com.beyondthecosmos.power.BatteryBlockEntity;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.rooms.Airtight;
import com.beyondthecosmos.smoke.RoomsGameTests;
import com.beyondthecosmos.smoke.TestSteps;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

/** Ship gravity: the Gravity Generator's switch. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GravityGameTests {
    @Nullable private static ServerSubLevel find(ServerLevel level, @Nullable UUID id) {
        if (id == null) return null;
        var crafts = SubLevelContainer.getContainer(level);
        return crafts != null && crafts.getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved() ? craft : null;
    }
    private static void remove(ServerLevel level, @Nullable UUID id) {
        var craft = find(level, id);
        if (craft != null) SubLevelContainer.getContainer(level).removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
    }
    @Nullable private static UUID assemble(ServerLevel level, BlockPos from, BlockPos to) {
        var crafts = SubLevelContainer.getContainer(level);
        var before = new HashSet<>(crafts.getAllSubLevels());
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
        for (var made : crafts.getAllSubLevels()) if (!before.contains(made) && made instanceof ServerSubLevel server) return server.getUniqueId();
        return null;
    }
    @Nullable private static <T extends BlockEntity> T on(ServerLevel level, @Nullable ServerSubLevel craft, Class<T> type) {
        var blocks = craft == null ? null : craft.getPlot().getBoundingBox();
        if (blocks == null) return null;
        for (BlockPos each : BlockPos.betweenClosed(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ()))
            if (type.isInstance(level.getBlockEntity(each))) return type.cast(level.getBlockEntity(each));
        return null;
    }
    private static BlockState generator(Direction facing) {
        return GravityContent.GRAVITY_GENERATOR.get().defaultBlockState().setValue(GravityGeneratorBlock.FACING, facing);
    }
    private static boolean lit(ServerLevel level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        return state.getBlock() instanceof GravityGeneratorBlock && state.getValue(GravityGeneratorBlock.LIT);
    }
    private static void forceChunks(ServerLevel level, BlockPos in, int west, int east, boolean on) {
        for (int cx = (in.getX() - west) >> 4; cx <= (in.getX() + east) >> 4; cx++) for (int cz = (in.getZ() - 3) >> 4; cz <= (in.getZ() + 6) >> 4; cz++) level.setChunkForced(cx, cz, on);
    }
    private static boolean ticking(ServerLevel level, BlockPos from, BlockPos to) {
        for (int cx = from.getX() >> 4; cx <= to.getX() >> 4; cx++) for (int cz = from.getZ() >> 4; cz <= to.getZ() >> 4; cz++)
            if (!level.shouldTickBlocksAt(new BlockPos(cx << 4, from.getY(), cz << 4))) return false;
        return true;
    }

    @GameTest(template = "empty", batch = "gravity", timeoutTicks = 900)
    public static void a_generator_pulls_its_cabin_by_its_switch_and_power(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos in = AeronauticsGameTests.quiet(space, 24);
        forceChunks(space, in, 3, 5, true);
        UUID[] id = new UUID[1];
        BlockPos[] at = new BlockPos[1];
        long[] battery = new long[1];
        BlockPos earthAt = helper.absolutePos(new BlockPos(1, 2, 1));
        new TestSteps(helper, 880, () -> {
            remove(space, id[0]);
            helper.getLevel().setBlockAndUpdate(earthAt, Blocks.AIR.defaultBlockState());
            forceChunks(space, in, 3, 5, false);
        })
                .then("the cabin built", 10, () -> {
                    RoomsGameTests.box(space, in, 3, 3, 3, Blocks.IRON_BLOCK.defaultBlockState());
                    space.setBlockAndUpdate(in.offset(1, -1, 1), generator(Direction.UP));
                    space.setBlockAndUpdate(in.offset(1, -2, 1), PowerContent.BATTERY.get().defaultBlockState());
                    ((BatteryBlockEntity) space.getBlockEntity(in.offset(1, -2, 1))).set(400_000);
                    helper.getLevel().setBlockAndUpdate(earthAt, generator(Direction.UP));
                })
                .then("off a ship and on a world it rests", 10, () -> {
                    var it = space.getBlockEntity(in.offset(1, -1, 1));
                    return ticking(space, in.offset(-2, -3, -2), in.offset(4, 4, 4)) && it instanceof GravityGeneratorBlockEntity generator
                            && generator.rest() != GravityGeneratorBlockEntity.Rest.NOT_SPACE;
                }, () -> {
                    var it = (GravityGeneratorBlockEntity) space.getBlockEntity(in.offset(1, -1, 1));
                    var onEarth = (GravityGeneratorBlockEntity) helper.getLevel().getBlockEntity(earthAt);
                    System.out.println("COSMOS_TEST: gravity: in space off a ship " + it.rest() + ", lit " + lit(space, in.offset(1, -1, 1)) + "; on Earth " + onEarth.rest()
                            + ", lit " + lit(helper.getLevel(), earthAt));
                    helper.assertTrue(it.rest() == GravityGeneratorBlockEntity.Rest.NOT_SHIP && !lit(space, in.offset(1, -1, 1)), "Off a ship a generator must rest: " + it.rest());
                    helper.assertTrue(onEarth.rest() == GravityGeneratorBlockEntity.Rest.NOT_SPACE && !lit(helper.getLevel(), earthAt), "On a world a generator must rest: " + onEarth.rest());
                    id[0] = assemble(space, in.offset(-1, -2, -1), in.offset(3, 3, 3));
                    helper.assertTrue(id[0] != null, "Sable must make the cabin a craft");
                    CraftGravity.exempt(find(space, id[0]), true);
                })
                .then("the generator lit on the craft", 1, () -> {
                    var it = on(space, find(space, id[0]), GravityGeneratorBlockEntity.class);
                    if (it == null) return false;
                    at[0] = it.getBlockPos();
                    return lit(space, at[0]);
                }, () -> {
                    var craft = find(space, id[0]);
                    var bounds = GravityField.shipBounds(space, at[0]);
                    helper.assertTrue(bounds != null, "The generator must be among the craft's blocks");
                    var field = GravityField.of(space, at[0], Direction.UP, bounds, GravityField.reach());
                    var pulls = GravityField.among(space, bounds);
                    var store = on(space, craft, BatteryBlockEntity.class);
                    battery[0] = store.energy();
                    System.out.println("COSMOS_TEST: gravity: on the craft at " + at[0].toShortString() + ": " + ((GravityGeneratorBlockEntity) space.getBlockEntity(at[0])).rest()
                            + ", its field " + field.cells().size() + " blocks of space (a room " + field.room() + "), up " + field.up() + "; pulls on the craft " + pulls.fields().size()
                            + " generators, " + pulls.size() + " blocks; the battery " + battery[0] + " FE");
                    helper.assertTrue(field.room() && field.cells().size() == 27 && field.up() == Direction.UP, "It must pull its whole cabin, 27 blocks, up away from the floor: "
                            + field.cells().size() + " (a room " + field.room() + "), " + field.up());
                    helper.assertTrue(pulls.fields().size() == 1 && pulls.size() == 27 && pulls.at(at[0].above()) != null, "The craft's pulls must be the generator's cabin: " + pulls.size());
                    helper.assertTrue(pulls.at(at[0].above(5)) == null, "Over its roof nothing must be pulled");
                })
                .then("forty ticks drawing on the battery", 40, () -> {
                    var craft = find(space, id[0]);
                    var it = (GravityGeneratorBlockEntity) space.getBlockEntity(at[0]);
                    long drawn = battery[0] - on(space, craft, BatteryBlockEntity.class).energy();
                    System.out.println("COSMOS_TEST: gravity: in forty ticks the battery gave " + drawn + " FE (" + GravityGeneratorBlockEntity.feUse() + " a tick); the generator's store "
                            + it.stored() + ", " + it.rest());
                    helper.assertTrue(it.rest() == GravityGeneratorBlockEntity.Rest.NONE && lit(space, at[0]), "Powered on a craft in space it must pull: " + it.rest());
                    helper.assertTrue(GravityGeneratorBlockEntity.feUse() == 0 || drawn >= 40L * GravityGeneratorBlockEntity.feUse() - 1, "It must draw its power from the battery: " + drawn);
                    it.toggle();
                })
                .then("switched off", 2, () -> {
                    var it = (GravityGeneratorBlockEntity) space.getBlockEntity(at[0]);
                    helper.assertTrue(it.rest() == GravityGeneratorBlockEntity.Rest.OFF && !lit(space, at[0]), "Switched off it must rest: " + it.rest());
                    helper.assertTrue(GravityField.among(space, GravityField.shipBounds(space, at[0])).isEmpty(), "Switched off nothing must be pulled");
                    it.toggle();
                })
                .then("switched on again", 2, () -> {
                    helper.assertTrue(lit(space, at[0]), "Switched on again it must pull");
                    space.setBlockAndUpdate(at[0].east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                })
                .then("a redstone signal on it", 2, () -> {
                    var it = (GravityGeneratorBlockEntity) space.getBlockEntity(at[0]);
                    helper.assertTrue(it.rest() == GravityGeneratorBlockEntity.Rest.REDSTONE && !lit(space, at[0]), "A redstone signal must switch it off: " + it.rest());
                    space.setBlockAndUpdate(at[0].east(), Blocks.IRON_BLOCK.defaultBlockState());
                })
                .then("the signal gone", 2, () -> {
                    helper.assertTrue(lit(space, at[0]), "The signal gone it must pull again");
                    ((BatteryBlockEntity) on(space, find(space, id[0]), BatteryBlockEntity.class)).set(0);
                    ((GravityGeneratorBlockEntity) space.getBlockEntity(at[0])).charge(0);
                })
                .then("out of power", 3, () -> {
                    var it = (GravityGeneratorBlockEntity) space.getBlockEntity(at[0]);
                    if (GravityGeneratorBlockEntity.feUse() == 0) return;
                    helper.assertTrue(it.rest() == GravityGeneratorBlockEntity.Rest.NO_POWER && !lit(space, at[0]), "With no power it must rest: " + it.rest());
                    ((BatteryBlockEntity) on(space, find(space, id[0]), BatteryBlockEntity.class)).set(400_000);
                })
                .then("powered again", 1, () -> lit(space, at[0]), () -> {
                    var it = (GravityGeneratorBlockEntity) space.getBlockEntity(at[0]);
                    System.out.println("COSMOS_TEST: gravity: powered again it pulls with " + it.stored() + " FE stored (it waits for " + GravityGeneratorBlockEntity.RESTART_TICKS
                            + " ticks' worth)");
                    helper.assertTrue(GravityGeneratorBlockEntity.feUse() == 0 || it.stored() >= GravityGeneratorBlockEntity.feUse() * (GravityGeneratorBlockEntity.RESTART_TICKS - 1),
                            "Out of power, it must start again only with some stored: " + it.stored());
                })
                .start();
    }

    @GameTest(template = "empty", batch = "gravity", timeoutTicks = 400)
    public static void two_generators_share_a_room_and_an_open_one_pulls_within_reach(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos in = AeronauticsGameTests.quiet(space, 25);
        forceChunks(space, in, 3, 12, true);
        BlockPos floor = in.offset(0, -1, 1), ceiling = in.offset(4, 3, 1);
        int[] bounds = {in.getX() - 1, in.getY() - 1, in.getZ() - 1, in.getX() + 5, in.getY() + 3, in.getZ() + 3};
        new TestSteps(helper, 380, () -> {
            for (int x = -2; x <= 12; x++) for (int y = -2; y <= 5; y++) for (int z = -2; z <= 5; z++) space.setBlock(in.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            forceChunks(space, in, 3, 12, false);
        })
                .then("a long room with two generators", 10, () -> {
                    RoomsGameTests.box(space, in, 5, 3, 3, Blocks.IRON_BLOCK.defaultBlockState());
                    space.setBlockAndUpdate(floor, generator(Direction.UP));
                    space.setBlockAndUpdate(ceiling, generator(Direction.DOWN));
                })
                .then("their pulls", 2, () -> {
                    int reach = GravityField.reach();
                    var pulls = new GravityField.Pulls(List.of(GravityField.of(space, floor, Direction.UP, bounds, reach), GravityField.of(space, ceiling, Direction.DOWN, bounds, reach)));
                    var nearFloor = pulls.at(in.offset(0, 0, 1)); var nearCeiling = pulls.at(in.offset(4, 2, 1));
                    System.out.println("COSMOS_TEST: gravity: two in one room: " + pulls.fields().size() + " fields over " + pulls.size() + " blocks; by the floor's "
                            + (nearFloor == null ? "none" : nearFloor.up()) + ", by the ceiling's " + (nearCeiling == null ? "none" : nearCeiling.up()));
                    helper.assertTrue(pulls.fields().size() == 2 && pulls.size() == 45, "Both must pull the whole room, 45 blocks: " + pulls.size());
                    for (var field : pulls.fields()) helper.assertTrue(field.room() && field.cells().size() == 45, "Each must find the whole room: " + field.cells().size());
                    helper.assertTrue(nearFloor != null && nearFloor.up() == Direction.UP && nearCeiling != null && nearCeiling.up() == Direction.DOWN,
                            "Each end of the room must be pulled toward its own generator's face");
                    int toFloor = 0, toCeiling = 0;
                    for (var field : pulls.fields()) for (long cell : field.cells()) {
                        var pull = pulls.at(cell);
                        if (pull.up() == Direction.UP) toFloor++; else toCeiling++;
                        BlockPos at = BlockPos.of(cell);
                        double a = at.distSqr(floor), b = at.distSqr(ceiling);
                        helper.assertTrue(a == b || (a < b) == (pull.up() == Direction.UP), "Each block of space must be pulled by the nearer generator: " + at.toShortString());
                    }
                    System.out.println("COSMOS_TEST: gravity: of the room's blocks (counted twice) " + toFloor + " pulled to the floor, " + toCeiling + " to the ceiling");
                    helper.assertTrue(pulls.at(in.offset(6, 1, 1)) == null, "Closed, nothing past its walls must be pulled");
                    space.setBlockAndUpdate(in.offset(5, 1, 1), Blocks.AIR.defaultBlockState());
                })
                .then("the room opened", 2, () -> {
                    int reach = GravityField.reach();
                    var field = GravityField.of(space, floor, Direction.UP, bounds, reach);
                    for (long cell : field.cells()) {
                        BlockPos at = BlockPos.of(cell);
                        helper.assertTrue(at.getY() >= floor.getY() && at.distSqr(floor) <= (double) reach * reach + 1.0E-6, "An open room's pull must stay within its reach on its side: " + at.toShortString());
                        helper.assertTrue(!Airtight.solid(space.getBlockState(at)), "Nothing solid must be pulled: " + at.toShortString());
                    }
                    boolean past = field.cells().contains(in.offset(5, 1, 1).asLong()) && field.cells().contains(in.offset(6, 1, 1).asLong());
                    var none = GravityField.of(space, in.offset(1, -1, 1), Direction.EAST, bounds, reach);
                    System.out.println("COSMOS_TEST: gravity: opened, the floor's generator pulls " + field.cells().size() + " blocks within " + reach + " (a room " + field.room()
                            + "), out through the hole " + past + "; one facing into the floor pulls " + none.cells().size());
                    helper.assertTrue(!field.room() && field.cells().size() > 45 && past, "Opened, it must pull within its reach, out through the hole: " + field.cells().size());
                    helper.assertTrue(none.cells().isEmpty(), "A generator facing a block must pull nothing");
                })
                .start();
    }

    private GravityGameTests() {}
}
