package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketPart;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** The rocketry without Create Aeronautics. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RocketryGameTests {
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void thrusters_pair_with_a_control_panel_and_fire_with_its_throttle(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos panelAt = helper.absolutePos(new BlockPos(1, 2, 1)), thrusterAt = helper.absolutePos(new BlockPos(3, 2, 1)),
                otherAt = helper.absolutePos(new BlockPos(5, 2, 1));
        level.setBlockAndUpdate(panelAt, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        var thrusterState = RocketryContent.BASIC_THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN);
        level.setBlockAndUpdate(thrusterAt, thrusterState);
        level.setBlockAndUpdate(otherAt, thrusterState);
        var player = helper.makeMockPlayer(GameType.CREATIVE);
        var linker = new ItemStack(RocketryContent.THRUSTER_LINKER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, linker);
        var panel = (ControlPanelBlockEntity) level.getBlockEntity(panelAt);
        var thruster = (ThrusterBlockEntity) level.getBlockEntity(thrusterAt);
        var other = (ThrusterBlockEntity) level.getBlockEntity(otherAt);

        click(player, linker, thrusterAt);
        helper.assertTrue(thruster.network() == null, "A linker set to no panel must pair nothing");
        click(player, linker, panelAt);
        helper.assertTrue(panel.network() != null && panel.network().equals(linker.get(RocketryContent.LINKED_PANEL.get())),
                "Right-clicking a control panel must set the linker to it");
        click(player, linker, thrusterAt);
        helper.assertTrue(panel.network().equals(thruster.network()) && other.network() == null, "Only the thruster clicked must be paired");
        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    helper.assertTrue(panel.thrusters() == 1, "The panel must count its one paired thruster: " + panel.thrusters());
                    panel.setControls(0.5f, false);
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(thruster.power() == 0 && !level.getBlockState(thrusterAt).getValue(ThrusterBlock.BURNING),
                            "With the ignition off, a thruster must not fire: " + thruster.power());
                    panel.setControls(0.5f, true);
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(Math.abs(thruster.power() - 0.5f) < 1e-4 && level.getBlockState(thrusterAt).getValue(ThrusterBlock.BURNING),
                            "At half throttle with the ignition on, a thruster must fire at half power, lit: " + thruster.power());
                    helper.assertTrue(Math.abs(thruster.thrust() - ThrusterBlock.BASIC_THRUST / 2) < 1e-3, "Half power must be half the thrust: " + thruster.thrust());
                    helper.assertTrue(other.power() == 0, "An unpaired thruster must not fire");
                    panel.setControls(0, true);
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(thruster.power() == 0 && !level.getBlockState(thrusterAt).getValue(ThrusterBlock.BURNING),
                            "Throttle cut, a thruster must stop: " + thruster.power());
                    player.setShiftKeyDown(true);
                    click(player, linker, thrusterAt);
                    player.setShiftKeyDown(false);
                    helper.assertTrue(thruster.network() == null, "Sneak-clicking a thruster with the linker must unpair it");
                })
                .thenExecuteAfter(2, () -> helper.assertTrue(panel.thrusters() == 0, "Unpaired, the panel must count none: " + panel.thrusters()))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "linker", timeoutTicks = 100)
    public static void the_linker_pairs_what_a_player_right_clicks(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos panelAt = helper.absolutePos(new BlockPos(1, 2, 2)), engineAt = helper.absolutePos(new BlockPos(3, 2, 2)),
                rcsAt = helper.absolutePos(new BlockPos(5, 2, 2));
        level.setBlockAndUpdate(panelAt, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(engineAt, RocketryContent.BASIC_THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        level.setBlockAndUpdate(rcsAt, RocketryContent.RCS_THRUSTER.get().defaultBlockState());
        var panel = (ControlPanelBlockEntity) level.getBlockEntity(panelAt);
        var engine = (ThrusterBlockEntity) level.getBlockEntity(engineAt);
        var rcs = (RocketPart) level.getBlockEntity(rcsAt);
        var player = joined(helper, "rocketry-linker");
        Vec3 beside = Vec3.atBottomCenterOf(panelAt.north(2));
        player.teleportTo(beside.x, beside.y, beside.z);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RocketryContent.THRUSTER_LINKER.get()));
            rightClick(player, panelAt);
            var linked = player.getMainHandItem().get(RocketryContent.LINKED_PANEL.get());
            helper.assertTrue(panel.network() != null && panel.network().equals(linked), "A right-click on the panel must set the linker to it: " + linked);
            helper.assertTrue(panel.pilot() == null, "A right-click on the panel with the linker must not take its controls");
            rightClick(player, engineAt);
            helper.assertTrue(panel.network().equals(engine.network()), "A right-click on an engine with the linker must pair it, not read its fuel");
            rightClick(player, rcsAt);
            helper.assertTrue(panel.network().equals(rcs.network()), "A right-click on an RCS block with the linker must pair it");

            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            InteractionResult read = rightClick(player, engineAt);
            helper.assertTrue(read.consumesAction() && panel.network().equals(engine.network()),
                    "An empty hand on an engine must read its fuel and leave it paired: " + read);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.STONE, 2));
            rightClick(player, engineAt);
            helper.assertTrue(level.getBlockState(engineAt.north()).is(Blocks.STONE),
                    "A block in hand must be placed against an engine: " + level.getBlockState(engineAt.north()));
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            rightClick(player, panelAt);
            helper.assertTrue(player.getUUID().equals(panel.pilot()), "An empty hand on the panel must take its controls");
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }
    private static InteractionResult rightClick(ServerPlayer player, BlockPos at) {
        return player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at).relative(Direction.NORTH, 0.5), Direction.NORTH, at, false));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void the_controls_take_input_only_from_the_pilot_within_reach(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos panelAt = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(panelAt, RocketryContent.CONTROL_PANEL.get().defaultBlockState());
        var panel = (ControlPanelBlockEntity) level.getBlockEntity(panelAt);
        var pilot = joined(helper, "rocketry-pilot");
        var other = joined(helper, "rocketry-other");
        Vec3 beside = Vec3.atBottomCenterOf(panelAt.north(2));
        pilot.teleportTo(beside.x, beside.y, beside.z);
        other.teleportTo(beside.x, beside.y, beside.z);

        RocketControl.use(pilot, panel);
        helper.assertTrue(pilot.getUUID().equals(panel.pilot()), "Right-clicking the panel must take its controls");
        RocketControl.use(other, panel);
        helper.assertTrue(pilot.getUUID().equals(panel.pilot()), "A second player must not take the controls from the first");
        RocketControl.input(other, new RocketControl.Input(panelAt, 1, true, false));
        helper.assertTrue(panel.throttle() == 0 && !panel.ignition(), "Input from anyone but the pilot must be ignored");
        RocketControl.input(pilot, new RocketControl.Input(panelAt, 0.6f, true, false));
        helper.assertTrue(Math.abs(panel.throttle() - 0.6f) < 1e-6 && panel.ignition(), "The pilot's throttle and ignition must be taken");
        RocketControl.input(pilot, new RocketControl.Input(panelAt, 2, true, false));
        helper.assertTrue(panel.throttle() == 1, "The throttle must stay within full: " + panel.throttle());

        pilot.teleportTo(beside.x + 20, beside.y, beside.z);
        helper.startSequence()
                .thenExecuteAfter(2, () -> helper.assertTrue(pilot.getUUID().equals(panel.pilot()),
                        "Out of reach for only two ticks, the pilot must still be at the controls"))
                .thenExecuteAfter(RocketControl.AWAY_TICKS, () -> {
                    helper.assertTrue(panel.pilot() == null, "Out of reach for half a second, the pilot must let go of the controls");
                    RocketControl.input(pilot, new RocketControl.Input(panelAt, 0.2f, false, false));
                    helper.assertTrue(panel.throttle() == 1 && panel.ignition(), "Once let go, the old pilot's input must be ignored");
                    pilot.teleportTo(beside.x, beside.y, beside.z);
                    RocketControl.use(pilot, panel);
                    helper.assertTrue(pilot.getUUID().equals(panel.pilot()), "Back in reach, the controls can be taken again");
                    RocketControl.use(pilot, panel);
                    helper.assertTrue(panel.pilot() == null, "Right-clicking the panel again must let go");
                    level.getServer().getPlayerList().remove(pilot);
                    level.getServer().getPlayerList().remove(other);
                })
                .thenSucceed();
    }

    static ServerPlayer joined(GameTestHelper helper, String name) {
        return joined(helper, name, true);
    }
    static ServerPlayer joined(GameTestHelper helper, String name, boolean creative) {
        var server = helper.getLevel().getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        var player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public boolean isSpectator() {
                return false;
            }
            @Override
            public boolean isCreative() {
                return creative;
            }
        };
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private static void click(Player player, ItemStack stack, BlockPos at) {
        stack.getItem().useOn(new UseOnContext(player.level(), player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }
    private RocketryGameTests() {}
}
