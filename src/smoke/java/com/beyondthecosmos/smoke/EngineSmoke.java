package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.rocketry.RocketHud;
import com.beyondthecosmos.client.rocketry.ThrusterPlumeRenderer;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The basic thruster's look and its plume. */
final class EngineSmoke {
    private static int step, ticks;
    private static BlockPos origin, high, space;
    private static UUID network, spaceNetwork;
    private static final List<BlockPos> firing = new ArrayList<>();
    private static int drawnBefore;
    private static ArmorStand camera;

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                if (ticks == 20) CosmosClientSmoke.server(EngineSmoke::buildOnEarth);
                if (ticks > 60 && network != null && CosmosClientSmoke.ready(Level.OVERWORLD)
                        && game.level.getBlockEntity(origin.offset(3, 1, -3)) instanceof ControlPanelBlockEntity) next();
                CosmosClientSmoke.require(ticks < 400, "The engine stands were never built");
            }
            case 1 -> {
                if (ticks == 10) camera(game, Vec3.atCenterOf(origin).add(-3.6, 2.4, 3.4), Vec3.atCenterOf(origin).add(0.2, 1.4, 0.2));
                if (ticks == 14) CosmosClientSmoke.capture("engine-00-models.png");
                if (ticks == 24) game.setCameraEntity(game.player);
                if (ticks == 30) CosmosClientSmoke.server(player -> RocketControl.use(player, RocketNetworks.panel(player.level(), network)));
                if (ticks > 30 && RocketControlClient.panel() != null) next();
                CosmosClientSmoke.require(ticks < 300, "The player never got the stands' controls");
            }
            case 2 -> {
                RocketControlClient.THROTTLE_UP.setDown(ticks <= 44);
                game.options.keyJump.setDown(ticks >= 50 && ticks <= 52);
                if (ticks == 54) drawnBefore = ThrusterPlumeRenderer.drawn();
                if (ticks == 80) {
                    CosmosClientSmoke.require(RocketControlClient.throttle() > 0.95f && RocketControlClient.ignition(),
                            "Shift and Space must open the throttle and light the ignition: " + RocketControlClient.throttle() + ", " + RocketControlClient.ignition());
                    CosmosClientSmoke.require(ThrusterPlumeRenderer.drawn() > drawnBefore, "The firing thrusters' plumes must be drawn");
                    double[] readings = RocketHud.readings();
                    double expected = RocketControlClient.panel().getY() + 0.5 - game.level.getSeaLevel();
                    System.out.println("COSMOS_SMOKE: engine: instruments read " + String.format(Locale.ROOT, "%.1f m up, climbing %.2f, at %.2f m/s", readings[0], readings[1], readings[2])
                            + "; the panel is at Y " + RocketControlClient.panel().getY() + ", the sea at " + game.level.getSeaLevel());
                    CosmosClientSmoke.require(Math.abs(readings[0] - expected) < 0.01 && Math.abs(readings[1]) < 0.01 && Math.abs(readings[2]) < 0.01,
                            "The instruments must read the standing panel's height and no motion: " + readings[0] + " (" + expected + "), " + readings[1] + ", " + readings[2]);
                    CosmosClientSmoke.captureWithGui("engine-01-at-the-controls.png");
                }
                if (ticks == 90) CosmosClientSmoke.server(player -> {
                    for (BlockPos at : firing) CosmosClientSmoke.require(player.level().getBlockState(at).getValue(ThrusterBlock.BURNING),
                            "Every paired thruster must fire: " + at);
                });
                if (ticks > 100) next();
            }
            case 3 -> {
                Vec3 side = Vec3.atCenterOf(origin.offset(1, 3, 0));
                Vec3 down = Vec3.atCenterOf(origin.offset(4, 7, 2));
                if (ticks == 4) camera(game, side.add(2.8, 0.6, -6.5), side.add(2.8, 0, 0));
                if (ticks == 10) {
                    CosmosClientSmoke.capture("engine-02-firing-side.png");
                    air(game, origin.offset(1, 3, 0), 0.9f, 1.2f, "at sea level");
                }
                if (ticks == 20) camera(game, down.add(-4.2, -2.8, 4.6), down.add(0, -2.2, 0));
                if (ticks == 26) CosmosClientSmoke.capture("engine-03-firing-down.png");
                if (ticks == 32) CosmosClientSmoke.server(player -> player.serverLevel().setDayTime(18000));
                if (ticks == 52) camera(game, side.add(2.8, 0.6, -6.5), side.add(2.8, 0, 0));
                if (ticks == 58) CosmosClientSmoke.capture("engine-04-firing-night.png");
                if (ticks == 64) CosmosClientSmoke.server(player -> player.serverLevel().setDayTime(6000));
                if (ticks == 80) camera(game, Vec3.atCenterOf(high).add(2.8, -0.4, -6.5), Vec3.atCenterOf(high).add(2.4, -0.8, 0));
                if (ticks == 90) {
                    CosmosClientSmoke.capture("engine-05-thin-air.png");
                    air(game, high.offset(1, 0, 0), 0.05f, 0.3f, "near the build limit");
                }
                if (ticks > 100) {
                    game.setCameraEntity(game.player);
                    RocketControlClient.LEAVE.setDown(true);
                    next();
                }
            }
            case 4 -> {
                RocketControlClient.LEAVE.setDown(ticks <= 3);
                if (ticks == 10) {
                    CosmosClientSmoke.require(RocketControlClient.panel() == null, "Backspace must let go of the controls");
                    CosmosClientSmoke.server(player -> RocketNetworks.panel(player.level(), network).setControls(0, false));
                }
                if (ticks == 20) CosmosClientSmoke.server(EngineSmoke::buildInSpace);
                if (ticks > 40 && spaceNetwork != null && CosmosClientSmoke.ready(CelestialBodies.SPACE)
                        && game.level.getBlockEntity(space.offset(-1, 1, 0)) instanceof ControlPanelBlockEntity) next();
                CosmosClientSmoke.require(ticks < 600, "Never reached the stand in space");
            }
            case 5 -> {
                if (ticks == 10) CosmosClientSmoke.server(player -> RocketNetworks.panel(player.level(), spaceNetwork).setControls(1, true));
                Vec3 side = Vec3.atCenterOf(space.offset(1, 3, 0)), down = Vec3.atCenterOf(space.offset(4, 7, 2));
                if (ticks == 40) camera(game, side.add(3.2, 0.8, -8.5), side.add(3.4, 0, 0));
                if (ticks == 48) {
                    CosmosClientSmoke.capture("engine-06-vacuum.png");
                    air(game, space.offset(1, 3, 0), 0, 0.001f, "in space");
                }
                if (ticks == 58) camera(game, down.add(1.6, -6.5, 2.2), down);
                if (ticks == 66) CosmosClientSmoke.capture("engine-07-vacuum-into-the-bell.png");
                if (ticks == 76) {
                    game.setCameraEntity(game.player);
                    CosmosClientSmoke.server(player -> RocketNetworks.panel(player.level(), spaceNetwork).setControls(0, false));
                }
                if (ticks > 86) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    return true;
                }
            }
        }
        return false;
    }
    private static void next() { step++; ticks = 0; }

    private static void air(Minecraft game, BlockPos at, float least, float most, String where) {
        var thruster = (ThrusterBlockEntity) game.level.getBlockEntity(at);
        System.out.println("COSMOS_SMOKE: engine: the plume's air " + where + ": " + String.format(Locale.ROOT, "%.3f", thruster.air));
        CosmosClientSmoke.require(thruster.air >= least && thruster.air <= most, "The plume's air " + where + " must be " + least + " to " + most + ": " + thruster.air);
    }

    private static void camera(Minecraft game, Vec3 eye, Vec3 target) {
        if (camera == null || camera.level() != game.level) {
            camera = new ArmorStand(EntityType.ARMOR_STAND, game.level);
            camera.setInvisible(true);
        }
        Vec3 d = target.subtract(eye).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
        camera.moveTo(eye.x, eye.y - camera.getEyeHeight(), eye.z, yaw, pitch);
        camera.xo = camera.xOld = camera.getX(); camera.yo = camera.yOld = camera.getY(); camera.zo = camera.zOld = camera.getZ();
        camera.yRotO = yaw; camera.xRotO = pitch; camera.setYHeadRot(yaw);
        game.setCameraEntity(camera);
    }

    private static void buildOnEarth(ServerPlayer player) {
        ServerLevel level = player.server.overworld();
        if (player.isPassenger()) player.stopRiding();
        int x = 4246, z = -1294;
        level.getChunk(x >> 4, z >> 4);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        origin = new BlockPos(x, ground, z);
        Vec3 stand = Vec3.atBottomCenterOf(origin.offset(3, 1, -4));
        if (player.level() != level) player.teleportTo(level, stand.x, stand.y, stand.z, 0, 0);
        for (int dx = -3; dx <= 7; dx++) for (int dz = -4; dz <= 4; dz++) {
            level.setBlockAndUpdate(origin.offset(dx, 0, dz), Blocks.SMOOTH_STONE.defaultBlockState());
            for (int dy = 1; dy <= 9; dy++) level.setBlockAndUpdate(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
        }
        for (int dy = 1; dy <= 4; dy++) level.setBlockAndUpdate(origin.offset(0, dy, 0), Blocks.STONE_BRICKS.defaultBlockState());
        for (int dy = 1; dy <= 8; dy++) level.setBlockAndUpdate(origin.offset(6, dy, 2), Blocks.STONE_BRICKS.defaultBlockState());
        level.setBlockAndUpdate(origin.offset(5, 8, 2), Blocks.STONE_BRICKS.defaultBlockState());
        level.setBlockAndUpdate(origin.offset(4, 8, 2), Blocks.STONE_BRICKS.defaultBlockState());
        firing.clear();
        thruster(level, origin.offset(1, 3, 0), Direction.EAST, true);
        thruster(level, origin.offset(4, 7, 2), Direction.DOWN, true);
        thruster(level, origin.offset(-1, 1, -2), Direction.NORTH, false);
        thruster(level, origin.offset(-1, 1, 2), Direction.UP, false);
        high = new BlockPos(x, 306, z + 14);
        level.setBlockAndUpdate(high, Blocks.STONE_BRICKS.defaultBlockState());
        thruster(level, high.below(), Direction.DOWN, true);
        thruster(level, high.east(), Direction.EAST, true);
        network = panel(level, player, origin.offset(3, 1, -3), Direction.NORTH);
        var inventory = player.getInventory();
        inventory.setItem(0, new ItemStack(RocketryContent.BASIC_THRUSTER_ITEM.get()));
        inventory.setItem(1, new ItemStack(RocketryContent.CONTROL_PANEL_ITEM.get()));
        inventory.setItem(2, new ItemStack(RocketryContent.THRUSTER_LINKER.get()));
        inventory.selected = 0;
        player.connection.send(new ClientboundSetCarriedItemPacket(0));
        CosmosClientSmoke.look(player, stand, Vec3.atCenterOf(origin.offset(3, 3, 1)));
    }
    private static void buildInSpace(ServerPlayer player) {
        ServerLevel level = player.server.getLevel(CelestialBodies.SPACE);
        int out = (int) (8000 * CelestialBody.ROUND_SIZE);
        space = new BlockPos(out, 64, out);
        level.getChunk(space.getX() >> 4, space.getZ() >> 4);
        for (int dx = -3; dx <= 7; dx++) for (int dz = -4; dz <= 4; dz++) level.setBlockAndUpdate(space.offset(dx, 0, dz), Blocks.SMOOTH_STONE.defaultBlockState());
        for (int dy = 1; dy <= 4; dy++) level.setBlockAndUpdate(space.offset(0, dy, 0), Blocks.STONE_BRICKS.defaultBlockState());
        for (int dy = 1; dy <= 8; dy++) level.setBlockAndUpdate(space.offset(6, dy, 2), Blocks.STONE_BRICKS.defaultBlockState());
        level.setBlockAndUpdate(space.offset(5, 8, 2), Blocks.STONE_BRICKS.defaultBlockState());
        level.setBlockAndUpdate(space.offset(4, 8, 2), Blocks.STONE_BRICKS.defaultBlockState());
        firing.clear();
        thruster(level, space.offset(1, 3, 0), Direction.EAST, true);
        thruster(level, space.offset(4, 7, 2), Direction.DOWN, true);
        Vec3 stand = Vec3.atBottomCenterOf(space.offset(-2, 1, 0));
        player.teleportTo(level, stand.x, stand.y, stand.z, -90, 0);
        spaceNetwork = panel(level, player, space.offset(-1, 1, 0), Direction.WEST);
    }
    private static void thruster(ServerLevel level, BlockPos at, Direction exhaust, boolean fires) {
        level.setBlockAndUpdate(at, RocketryContent.BASIC_THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, exhaust));
        if (fires) firing.add(at);
    }
    private static UUID panel(ServerLevel level, ServerPlayer player, BlockPos at, Direction facing) {
        level.setBlockAndUpdate(at, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, facing));
        var linker = new ItemStack(RocketryContent.THRUSTER_LINKER.get());
        List<BlockPos> clicks = new ArrayList<>(List.of(at));
        clicks.addAll(firing);
        for (BlockPos click : clicks)
            linker.getItem().useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, linker, new BlockHitResult(Vec3.atCenterOf(click), Direction.UP, click, false)));
        var panel = (ControlPanelBlockEntity) level.getBlockEntity(at);
        CosmosClientSmoke.require(RocketNetworks.thrusters(level, panel.network()) == firing.size(), "The linker must pair every firing thruster with the panel");
        return panel.network();
    }

    private EngineSmoke() {}
}
