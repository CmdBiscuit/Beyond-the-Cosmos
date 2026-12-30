package com.beyondthecosmos.smoke.aeronautics;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.power.BatteryBlockEntity;
import com.beyondthecosmos.power.ElectrolyserBlockEntity;
import com.beyondthecosmos.power.Grid;
import com.beyondthecosmos.power.PanelBlockEntity;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.power.PowerGrids;
import com.beyondthecosmos.power.SolarPanelBlock;
import com.beyondthecosmos.power.SolarPanelBlockEntity;
import com.beyondthecosmos.power.Sunlight;
import com.beyondthecosmos.rooms.OxygenSupplyBlockEntity;
import com.beyondthecosmos.rooms.Room;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.smoke.RoomsGameTests;
import com.beyondthecosmos.smoke.TestSteps;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.HashSet;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Power on a Create Aeronautics craft. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PowerCraftGameTests {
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
    private static Direction build(ServerLevel level, BlockPos in, int charge, int supply, Vec3 toSun) {
        RoomsGameTests.box(level, in, 3, 3, 3, Blocks.IRON_BLOCK.defaultBlockState());
        RoomsGameTests.supply(level, in.offset(-1, 1, 1), supply);
        BlockPos electrolyser = in.offset(-2, 1, 1), battery = in.offset(-2, 0, 1);
        level.setBlockAndUpdate(electrolyser, PowerContent.ELECTROLYSER.get().defaultBlockState());
        ((ElectrolyserBlockEntity) level.getBlockEntity(electrolyser)).setWater(8000);
        level.setBlockAndUpdate(battery, PowerContent.BATTERY.get().defaultBlockState());
        ((BatteryBlockEntity) level.getBlockEntity(battery)).set(charge);
        Direction best = Direction.WEST;
        for (Direction side : new Direction[] {Direction.WEST, Direction.NORTH, Direction.SOUTH, Direction.DOWN})
            if (toSun.dot(Vec3.atLowerCornerOf(side.getNormal())) > toSun.dot(Vec3.atLowerCornerOf(best.getNormal()))) best = side;
        level.setBlockAndUpdate(battery.relative(best), PowerContent.SOLAR_PANEL.get().defaultBlockState().setValue(SolarPanelBlock.FACING, best));
        return best;
    }

    @GameTest(template = "empty", batch = "power", timeoutTicks = 900)
    public static void a_craft_carries_its_powered_room(GameTestHelper helper) {
        ServerLevel space = helper.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        BlockPos in = AeronauticsGameTests.quiet(space, 31);
        for (int cx = (in.getX() - 5) >> 4; cx <= (in.getX() + 5) >> 4; cx++) for (int cz = (in.getZ() - 3) >> 4; cz <= (in.getZ() + 5) >> 4; cz++) space.setChunkForced(cx, cz, true);
        UUID[] id = new UUID[1];
        long[] mark = new long[2];
        Direction[] facing = new Direction[1];
        new TestSteps(helper, 880, () -> {
            remove(space, id[0]);
            for (int cx = (in.getX() - 5) >> 4; cx <= (in.getX() + 5) >> 4; cx++) for (int cz = (in.getZ() - 3) >> 4; cz <= (in.getZ() + 5) >> 4; cz++) space.setChunkForced(cx, cz, false);
        })
                .then("the powered cabin built", 20, () -> facing[0] = build(space, in, 400_000, 50_000, Sunlight.at(space, Vec3.atCenterOf(in)).toSun()))
                .then("its room full, made a craft", 1, () -> {
                    Room room = Rooms.at(space, in.offset(1, 1, 1));
                    return room != null && room.pressure() == 1;
                }, () -> {
                    Grid grid = PowerGrids.of(space, in.offset(-2, 0, 1));
                    helper.assertTrue(grid != null && grid.batteryCount() == 1 && grid.panelCount() == 1 && grid.machineCount() == 1, "Built, the battery and panel must be one grid with the electrolyser");
                    id[0] = assemble(space, in.offset(-3, -1, -1), in.offset(3, 3, 3));
                    helper.assertTrue(id[0] != null, "Sable must make the powered cabin a craft");
                    CraftGravity.exempt(find(space, id[0]), true);
                })
                .then("its grid found on the craft", 2, () -> {
                    var battery = on(space, find(space, id[0]), BatteryBlockEntity.class);
                    return battery != null && PowerGrids.of(space, battery.getBlockPos()) != null && on(space, find(space, id[0]), OxygenSupplyBlockEntity.class) != null;
                }, () -> {
                    var craft = find(space, id[0]);
                    var battery = on(space, craft, BatteryBlockEntity.class);
                    Grid grid = PowerGrids.of(space, battery.getBlockPos());
                    System.out.println("COSMOS_TEST: power: the cabin made a craft: its battery at " + battery.getBlockPos().toShortString() + " with " + battery.energy() + " FE, its grid "
                            + grid.nodeCount() + " nodes, " + grid.panelCount() + " panels, " + grid.machineCount() + " machines");
                    helper.assertTrue(grid.batteryCount() == 1 && grid.panelCount() == 1 && grid.machineCount() == 1, "On the craft the battery, the panel and the electrolyser must be one grid still");
                    mark[0] = battery.energy();
                    mark[1] = on(space, craft, OxygenSupplyBlockEntity.class).oxygen();
                })
                .then("40 ticks on the craft", 40, () -> {
                    var craft = find(space, id[0]);
                    var battery = on(space, craft, BatteryBlockEntity.class);
                    var supply = on(space, craft, OxygenSupplyBlockEntity.class);
                    var it = on(space, craft, ElectrolyserBlockEntity.class);
                    var panel = on(space, craft, SolarPanelBlockEntity.class);
                    long gained = supply.oxygen() - mark[1];
                    var pose = craft.logicalPose();
                    Vec3 cells = Vec3.atCenterOf(panel.getBlockPos()).add(Vec3.atLowerCornerOf(facing[0].getNormal()).scale(3.0 / 16 - 0.5));
                    var light = Sunlight.at(space, pose.transformPosition(cells));
                    double angle = Math.max(0, pose.transformNormalInverse(light.toSun()).normalize().dot(Vec3.atLowerCornerOf(facing[0].getNormal())));
                    double expected = SolarPanelBlockEntity.RATING * light.strength() * angle;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: power: on the craft the electrolyser made %d ticks of breathing into the cabin's supply in 40 ticks (%d people), "
                            + "the battery now %d FE (%d before); the panel faces %s: %.2f FE/t (%.2f by the craft's pose, light %.3f, %s)", gained, it.madeNow(), battery.energy(), mark[0],
                            facing[0], panel.rate(), expected, light.strength(), panel.why()));
                    helper.assertTrue(gained >= 60 && it.madeNow() == ElectrolyserBlockEntity.MOST_EACH, "On the craft the electrolyser must keep filling the cabin's supply from the battery: " + gained);
                    helper.assertTrue(Math.abs(panel.rate() - expected) <= 0.03 * Math.max(expected, 1), "The panel must take its light from where the craft is and how it is turned: "
                            + panel.rate() + " against " + expected);
                })
                .start();
    }

    @GameTest(template = "empty", batch = "power", timeoutTicks = 1200)
    public static void a_powered_cabin_crossing_into_space_keeps_its_grid(GameTestHelper helper) {
        var earth = helper.getLevel();
        var space = earth.getServer().getLevel(CelestialBodies.SPACE);
        var body = CelestialBodies.EARTH;
        BlockPos in = new BlockPos(-47600, 150, -41600);
        for (int cx = (in.getX() - 5) >> 4; cx <= (in.getX() + 5) >> 4; cx++) for (int cz = (in.getZ() - 3) >> 4; cz <= (in.getZ() + 5) >> 4; cz++) earth.setChunkForced(cx, cz, true);
        UUID[] id = new UUID[1];
        int[] inSpace = new int[1];
        long[] mark = new long[1];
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
            for (int cx = (in.getX() - 5) >> 4; cx <= (in.getX() + 5) >> 4; cx++) for (int cz = (in.getZ() - 3) >> 4; cz <= (in.getZ() + 5) >> 4; cz++) earth.setChunkForced(cx, cz, false);
        })
                .then("the powered cabin built on Earth", 20, () -> build(earth, in, 500_000, 50_000, new Vec3(0, -1, 0)))
                .then("made a craft", 20, () -> {
                    id[0] = assemble(earth, in.offset(-3, -1, -1), in.offset(3, 3, 3));
                    helper.assertTrue(id[0] != null, "Sable must make the powered cabin a craft on Earth");
                })
                .then("sent up to Earth's edge", 20, () -> find(earth, id[0]) != null, () -> {
                    var battery = on(earth, find(earth, id[0]), BatteryBlockEntity.class);
                    mark[0] = battery.energy();
                    var handle = RigidBodyHandle.of(find(earth, id[0]));
                    handle.teleport(new Vector3d(in.getX() + 1.5, body.exitAltitude() - 3.5, in.getZ() + 1.5), new Quaterniond());
                    handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                    handle.addLinearAndAngularVelocity(new Vector3d(0, 20, 0), new Vector3d());
                })
                .then("in space twenty ticks", 1, () -> find(space, id[0]) != null && ++inSpace[0] >= 20, () -> {
                    var above = find(space, id[0]);
                    var battery = on(space, above, BatteryBlockEntity.class);
                    var it = on(space, above, ElectrolyserBlockEntity.class);
                    var supply = on(space, above, OxygenSupplyBlockEntity.class);
                    helper.assertTrue(battery != null && it != null && supply != null, "The battery, the electrolyser and the supply must have crossed with the cabin");
                    Grid grid = PowerGrids.of(space, battery.getBlockPos());
                    System.out.println("COSMOS_TEST: power: a powered cabin crossed from Earth into space: its battery " + battery.energy() + " FE (" + mark[0] + " when it left), its grid "
                            + (grid == null ? "none" : grid.nodeCount() + " nodes, " + grid.machineCount() + " machines") + ", the electrolyser making " + it.madeNow() + ", lamp " + it.lamp()
                            + ", the supply's store " + supply.oxygen());
                    helper.assertTrue(grid != null && grid.batteryCount() == 1 && grid.machineCount() == 1, "In space its grid must be found again among the craft's blocks");
                    helper.assertTrue(battery.energy() <= mark[0] && battery.energy() >= mark[0] - 60_000, "The battery must have crossed with its charge: " + battery.energy() + " of " + mark[0]);
                    helper.assertTrue(it.madeNow() > 0, "The electrolyser must go on making oxygen in space: lamp " + it.lamp());
                })
                .start();
    }

    private PowerCraftGameTests() {}
}
