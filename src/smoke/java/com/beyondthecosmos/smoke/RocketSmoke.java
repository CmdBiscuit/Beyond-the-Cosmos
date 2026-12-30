package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.RcsPuffRenderer;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.rocketry.RocketHud;
import com.beyondthecosmos.client.rocketry.sable.SableCraftView;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RcsThrusterBlock;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterLinkerItem;
import com.beyondthecosmos.rocketry.sable.PanelAssembly;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import dev.ryanhcode.sable.companion.SableCompanion;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** The rocketry in a real game with Create Aeronautics. */
final class RocketSmoke {
    private static int step, ticks;
    private static BlockPos floor;
    private static volatile BlockPos thrusterAt, rcsAt;
    private static Vector3f headingThen;
    private static int turningShot, stoppingShot;
    private static UUID network;
    private static Vec3 startedAt;
    private static volatile double height;
    private static float throttleTaken;

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                CosmosClientSmoke.require(ModList.get().isLoaded("sable"), "The rocket test needs Sable (its crafts)");
                if (ticks == 20) CosmosClientSmoke.server(RocketSmoke::build);
                if (ThrusterLinkerItem.assembles()) {
                    if (network != null) madeAtPanel(game);
                    CosmosClientSmoke.require(ticks < 400, "The rocket was never made a craft at its panel");
                } else if (ticks > 60 && network != null) next();
            }
            case 1 -> {
                if (ticks == 2) sideCamera(game);
                if (ticks == 4) CosmosClientSmoke.capture("rocket-00-on-the-pad.png");
                if (ticks == 12) game.setCameraEntity(game.player);
                if (ticks >= 14) lookAtPanel(game);
                rightClick(game, ticks, 20);
                if (ticks > 22 && RocketControlClient.panel() != null) next();
                CosmosClientSmoke.require(ticks < 200, "The player never got the rocket's controls (looking at " + game.hitResult + ")");
            }
            case 2 -> {
                lookAtPanel(game);
                if (ticks == 10) keyboard(game, GLFW.GLFW_KEY_BACKSPACE, true);
                if (ticks == 12) keyboard(game, GLFW.GLFW_KEY_BACKSPACE, false);
                if (ticks == 20) CosmosClientSmoke.require(RocketControlClient.panel() == null, "Backspace must let go of the controls");
                rightClick(game, ticks, 30);
                watchTaken(ticks, 31, 70, "taken again by a right-click after Backspace");
                rightClick(game, ticks, 80);
                if (ticks == 95) CosmosClientSmoke.require(RocketControlClient.panel() == null, "Right-clicking the panel at its controls must let go");
                rightClick(game, ticks, 110);
                watchTaken(ticks, 111, 150, "taken again by a right-click after letting go with one");
                if (ticks == 132) keyboard(game, GLFW.GLFW_KEY_LEFT_SHIFT, true);
                if (ticks == 150) CosmosClientSmoke.require(RocketControlClient.throttle() > 0.3f, "Shift on the keyboard must open the throttle: " + RocketControlClient.throttle());
                if (ticks == 152) keyboard(game, GLFW.GLFW_KEY_BACKSPACE, true);
                if (ticks == 154) keyboard(game, GLFW.GLFW_KEY_BACKSPACE, false);
                if (ticks == 156) keyboard(game, GLFW.GLFW_KEY_LEFT_SHIFT, false);
                if (ticks == 162) CosmosClientSmoke.require(RocketControlClient.panel() == null, "Backspace must let go of the controls again");
                holdRightClick(game, ticks, 170, 12);
                watchTaken(ticks, 171, 210, "taken by a right-click held a while");
                if (ticks == 184) throttleTaken = RocketControlClient.throttle();
                if (ticks == 204) CosmosClientSmoke.require(Math.abs(RocketControlClient.throttle() - throttleTaken) < 1.0E-4f,
                        "Shift let go after Backspace must not open the throttle by itself once the controls are taken again: "
                                + throttleTaken + " then " + RocketControlClient.throttle());
                if (ticks == 206) keyboard(game, GLFW.GLFW_KEY_X, true);
                if (ticks == 208) keyboard(game, GLFW.GLFW_KEY_X, false);
                if (ticks == 212) {
                    CosmosClientSmoke.require(RocketControlClient.throttle() == 0, "X must cut the throttle: " + RocketControlClient.throttle());
                    System.out.println("COSMOS_SMOKE: rocket: the controls taken, let go and taken again by right-clicks, a held one and Backspace (pressed as the"
                            + " keyboard does), and kept; Shift let go after Backspace left the throttle at " + throttleTaken + " once they were taken again");
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    next();
                }
            }
            case 3 -> {
                RocketControlClient.THROTTLE_UP.setDown(ticks <= 40);
                if (ticks == 42) CosmosClientSmoke.server(player -> {
                    modeBefore = player.gameMode.getGameModeForPlayer();
                    player.setGameMode(GameType.SURVIVAL);
                });
                if (ticks == 50) {
                    CosmosClientSmoke.require(RocketControlClient.throttle() > 0.95f, "Holding Shift must open the throttle: " + RocketControlClient.throttle());
                    CosmosClientSmoke.captureWithGui("rocket-01-at-the-controls.png");
                }
                if (ticks == 56) CosmosClientSmoke.server(player -> { if (modeBefore != null) player.setGameMode(modeBefore); });
                if (ticks == 60) CosmosClientSmoke.server(player -> {
                    var panel = RocketNetworks.panel(player.level(), network);
                    CosmosClientSmoke.require(panel != null && panel.throttle() > 0.95f && !panel.ignition(),
                            "The server's panel must have the throttle open and the ignition still off");
                    startedAt = height(player);
                    thrusterAt = RocketNetworks.thrustersOn(player.level(), network).iterator().next().getBlockPos();
                });
                if (ticks > 70 && startedAt != null) next();
            }
            case 4 -> {
                game.options.keyJump.setDown(ticks >= 2 && ticks <= 4);
                if (ticks == 10) { game.options.setCameraType(CameraType.FIRST_PERSON); sideCamera(game); }
                if (ticks == 12) CosmosClientSmoke.capture("rocket-02a-liftoff-from-the-side.png");
                if (ticks == 20) { game.setCameraEntity(game.player); game.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
                if (ticks == 30) CosmosClientSmoke.captureWithGui("rocket-02-liftoff.png");
                if (ticks >= 40 && ticks <= 48) {
                    Vec3 thruster = SableCraftView.position(game.level, thrusterAt);
                    chaseCamera(game, thruster.add(6.5, -4.5, 5), thruster.add(0, -2.2, 0));
                    if (ticks == 46) {
                        game.options.hideGui = true;
                        CosmosClientSmoke.captureWithGui("rocket-02c-plume-climbing.png");
                    }
                }
                if (ticks == 50) game.setCameraEntity(game.player);
                if (ticks == 60) {
                    double[] readings = RocketHud.readings();
                    System.out.println("COSMOS_SMOKE: rocket: instruments read " + String.format(Locale.ROOT, "%.1f m up, climbing %.1f, at %.1f m/s", readings[0], readings[1], readings[2]));
                    CosmosClientSmoke.require(readings[1] > 1 && readings[2] >= readings[1] - 0.5, "The instruments must show the rocket climbing: " + readings[1] + ", " + readings[2]);
                    CosmosClientSmoke.captureWithGui("rocket-02b-instruments-climbing.png");
                }
                if (ticks == 70) CosmosClientSmoke.capture("rocket-03-climbing.png");
                if (ticks == 80) CosmosClientSmoke.server(player -> {
                    Vec3 now = height(player);
                    height = now.y - startedAt.y;
                    System.out.println("COSMOS_SMOKE: rocket: climbed " + String.format("%.1f", height) + " blocks in 4 s of burn; the player is "
                            + String.format("%.1f", player.position().distanceTo(now)) + " blocks from the panel");
                    CosmosClientSmoke.require(height > 5, "Lit at full throttle, the light rocket must climb: " + height + " blocks");
                    CosmosClientSmoke.require(RocketNetworks.thrustersOn(player.level(), network).stream().allMatch(t -> t.getBlockState().getValue(ThrusterBlock.BURNING)),
                            "Its thruster must be lit while it fires");
                });
                if (ticks > 90) next();
            }
            case 5 -> {
                RocketControlClient.RCS_TOGGLE.setDown(ticks >= 2 && ticks <= 4 || ticks >= 132 && ticks <= 134);
                RocketControlClient.YAW_LEFT.setDown(ticks >= 10 && ticks < 50);
                RocketControlClient.HOLD_KEYS.get(ControlPanelBlockEntity.HOLD_PROGRADE).setDown(ticks >= 92 && ticks <= 94);
                RocketControlClient.HOLD_KEYS.get(ControlPanelBlockEntity.HOLD_STEADY).setDown(ticks >= 122 && ticks <= 124);
                if (ticks >= 40 && ticks < 50 && rcsAt != null) CosmosClientSmoke.server(player -> {
                    for (var rcs : RocketNetworks.rcsOn(player.level(), network))
                        for (int k = 0; k < 4; k++) lateFiring = Math.max(lateFiring, rcs.firing(k));
                });
                if (ticks == 52) {
                    System.out.println("COSMOS_SMOKE: rocket RCS: strongest nozzle in the last half second of holding A " + lateFiring);
                    CosmosClientSmoke.require(lateFiring > 0.05f, "Held, A's nozzles must still be firing at its end: " + lateFiring);
                }
                if (ticks == 100) {
                    CosmosClientSmoke.require(RocketControlClient.sas() && RocketControlClient.hold() == ControlPanelBlockEntity.HOLD_PROGRADE,
                            "2 must hold prograde");
                    CosmosClientSmoke.server(player -> {
                        var panel = RocketNetworks.panel(player.level(), network);
                        CosmosClientSmoke.require(panel != null && panel.sas() && panel.hold() == ControlPanelBlockEntity.HOLD_PROGRADE,
                                "The server's panel must hold prograde");
                    });
                }
                if (ticks == 118) {
                    var sky = RocketHud.sky();
                    var up = heading(game, new Vector3f(0, 1, 0));
                    double off = sky.prograde() == null ? Double.NaN : Math.toDegrees(sky.prograde().angle(new Vector3d(up.x, up.y, up.z)));
                    System.out.println("COSMOS_SMOKE: rocket RCS: holding prograde, the way " + sky.prograde() + " at " + String.format(Locale.ROOT, "%.1f", sky.speed())
                            + " m/s, the nose " + String.format(Locale.ROOT, "%.1f", off) + " degrees off it");
                    CosmosClientSmoke.require(off < 12, "Holding prograde, the rocket's nose must be along its way: " + off + " degrees off");
                    CosmosClientSmoke.captureWithGui("rocket-07-navball-prograde.png");
                }
                if (ticks == 128) CosmosClientSmoke.require(RocketControlClient.hold() == ControlPanelBlockEntity.HOLD_STEADY, "1 must hold steady");
                if (ticks == 6) CosmosClientSmoke.require(RocketControlClient.rcs(), "R must turn the RCS on");
                if (ticks == 8) CosmosClientSmoke.server(player -> rcsAt = RocketNetworks.rcsOn(player.level(), network).iterator().next().getBlockPos());
                if (ticks == 20) CosmosClientSmoke.captureWithGui("rocket-04-rcs-on.png");
                if ((ticks >= 9 && ticks < 30 || ticks >= 49 && ticks < 70) && rcsAt != null) {
                    Vec3 rcs = SableCraftView.position(game.level, rcsAt);
                    chaseCamera(game, rcs.add(2.4, 2.2, 2.0), rcs.add(0, -0.4, 0));
                    float strongest = 0;
                    if (game.level.getBlockEntity(rcsAt) instanceof RcsThrusterBlockEntity block)
                        for (int k = 0; k < 4; k++) strongest = Math.max(strongest, block.shownFiring(k, 0));
                    boolean turning = ticks < 30;
                    if (strongest > 0.05f && (turning ? turningShot : stoppingShot) == 0 && !CosmosClientSmoke.capturing()) {
                        if (turning) turningShot = ticks; else stoppingShot = ticks;
                        System.out.println("COSMOS_SMOKE: rocket RCS: nozzle firing at " + strongest + " in the game, " + (turning ? "turning" : "stopping") + " (tick " + ticks + ")");
                        game.options.hideGui = true;
                        CosmosClientSmoke.captureWithGui(turning ? "rocket-05-rcs-puffs-turning.png" : "rocket-06-rcs-puffs-stopping.png");
                    }
                }
                if (ticks == 30 || ticks == 70) {
                    game.setCameraEntity(game.player);
                    CosmosClientSmoke.require((ticks == 30 ? turningShot : stoppingShot) > 0, "The game must show the RCS's nozzles firing as the turn "
                            + (ticks == 30 ? "starts" : "stops"));
                }
                if (ticks == 30 || ticks == 50 || ticks == 80 || ticks == 90) {
                    var heading = heading(game);
                    if (ticks == 50 || ticks == 90) {
                        double turned = Math.atan2(headingThen.x * heading.z - headingThen.z * heading.x, headingThen.x * heading.x + headingThen.z * heading.z);
                        double rate = -turned / ((ticks == 50 ? 20 : 10) / 20.0);
                        double expected = ticks == 50 ? 1.5 * RcsThrusterBlockEntity.TURN_RAMP : 0;
                        System.out.println("COSMOS_SMOKE: rocket RCS: " + (ticks == 50 ? "yawing left" : "held") + " at " + String.format(Locale.ROOT, "%.3f", rate)
                                + " radians a second (about " + expected + " asked), puffs drawn " + RcsPuffRenderer.drawn());
                        if (ticks == 50) {
                            CosmosClientSmoke.require(rate > 0.6 * expected && rate < 1.4 * expected, "Holding A with the RCS on must yaw the rocket left, faster and faster: " + rate);
                            CosmosClientSmoke.require(RcsPuffRenderer.drawn() > 0, "The RCS's nozzles must be seen puffing");
                        } else CosmosClientSmoke.require(Math.abs(rate) < 0.1, "Let go, the RCS must hold the rocket's heading: " + rate);
                    }
                    headingThen = heading;
                }
                if (ticks == 140) {
                    CosmosClientSmoke.require(!RocketControlClient.rcs(), "R again must turn the RCS off");
                    next();
                }
            }
            case 6 -> {
                RocketControlClient.LEAVE.setDown(ticks >= 2 && ticks <= 4);
                if (ticks == 10) {
                    CosmosClientSmoke.require(RocketControlClient.panel() == null, "Backspace must let go of the controls");
                    CosmosClientSmoke.server(player -> RocketNetworks.panel(player.level(), network).setControls(0, false));
                }
                if (ticks > 20) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    return true;
                }
            }
        }
        return false;
    }
    private static void next() { step++; ticks = 0; }

    private static int atPanel;
    private static volatile boolean madeCraft;
    private static volatile int madeOf;
    private static void madeAtPanel(Minecraft game) {
        atPanel++;
        lookAtPanel(game);
        if (atPanel == 20) game.options.keyShift.setDown(true);
        rightClick(game, atPanel, 26);
        rightClick(game, atPanel, 36);
        if (atPanel == 42) game.options.keyShift.setDown(false);
        if (atPanel == 46) CosmosClientSmoke.server(player -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            var panel = RocketNetworks.panel(player.level(), network);
            madeOf = PanelAssembly.lastBlocks();
            madeCraft = panel != null && SableRocketry.onCraft(panel);
        });
        if (atPanel == 56) {
            CosmosClientSmoke.require(madeCraft, "Without Create Aeronautics, two sneak-right-clicks on the panel with the linker must make the rocket a craft");
            CosmosClientSmoke.require(madeOf == 15, "The rocket is 15 blocks (floor 9, thruster, panel, 4 RCS; its stone pad left behind): made of " + madeOf);
            System.out.println("COSMOS_SMOKE: rocket: made a craft of " + madeOf + " blocks at its panel by two sneak-right-clicks with the linker (no Create Aeronautics)");
            panelAt = null;
            next();
        }
    }
    private static volatile GameType modeBefore;

    private static volatile BlockPos panelAt;
    private static boolean seenTaken, lostAgain;
    private static void lookAtPanel(Minecraft game) {
        if (panelAt == null) {
            CosmosClientSmoke.server(player -> panelAt = RocketNetworks.panel(player.level(), network).getBlockPos());
            return;
        }
        Vec3 target = SableCraftView.position(game.level, panelAt);
        Vec3 d = target.subtract(game.player.getEyePosition()).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
        game.player.setYRot(yaw); game.player.setXRot(pitch);
        game.player.yRotO = yaw; game.player.xRotO = pitch;
    }
    private static void keyboard(Minecraft game, int key, boolean press) {
        try {
            if (keyPress == null) {
                keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, int.class, int.class, int.class);
                keyPress.setAccessible(true);
            }
            keyPress.invoke(game.keyboardHandler, game.getWindow().getWindow(), key, GLFW.glfwGetKeyScancode(key),
                    press ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, key == GLFW.GLFW_KEY_LEFT_SHIFT && press ? GLFW.GLFW_MOD_SHIFT : 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not press a key as the keyboard does", e);
        }
    }
    private static Method keyPress;
    private static void holdRightClick(Minecraft game, int ticks, int at, int length) {
        if (ticks == at) {
            game.options.keyUse.setDown(true);
            KeyMapping.click(game.options.keyUse.getKey());
        }
        if (ticks == at + length) game.options.keyUse.setDown(false);
    }
    private static void rightClick(Minecraft game, int ticks, int at) {
        if (ticks == at) {
            boolean onPanel = game.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK && block.getBlockPos().equals(panelAt);
            System.out.println("COSMOS_SMOKE: rocket: right-click " + (onPanel ? "on the panel" : "on " + (game.hitResult == null ? "nothing" : game.hitResult.getType()) + ", not the panel")
                    + ", at the controls: " + (RocketControlClient.panel() != null));
            game.options.keyUse.setDown(true);
            KeyMapping.click(game.options.keyUse.getKey());
        }
        if (ticks == at + 2) game.options.keyUse.setDown(false);
    }
    private static void watchTaken(int ticks, int from, int to, String what) {
        if (ticks == from) { seenTaken = false; lostAgain = false; }
        if (ticks > from && ticks <= to) {
            boolean taken = RocketControlClient.panel() != null;
            if (taken) seenTaken = true;
            else if (seenTaken && !lostAgain) {
                lostAgain = true;
                System.out.println("COSMOS_SMOKE: rocket: the controls " + what + " were lost again " + (ticks - from) + " ticks after the click");
            }
        }
        if (ticks == to) CosmosClientSmoke.require(seenTaken && !lostAgain, "The controls must stay " + what + ": seen taken " + seenTaken + ", lost again " + lostAgain);
    }
    private static Vector3f heading(Minecraft game) {
        BlockPos panel = RocketControlClient.panel();
        var turn = SableCraftView.orientation(panel, 0);
        var facing = game.level.getBlockState(panel).getValue(ControlPanelBlock.FACING).getOpposite();
        var forward = (turn == null ? new Quaternionf() : turn).transform(new Vector3f(facing.getStepX(), 0, facing.getStepZ()));
        return forward.set(forward.x, 0, forward.z).normalize();
    }
    private static Vector3f heading(Minecraft game, Vector3f own) {
        var turn = SableCraftView.orientation(RocketControlClient.panel(), 0);
        return (turn == null ? new Quaternionf() : turn).transform(new Vector3f(own));
    }
    private static volatile float lateFiring;

    private static ArmorStand camera;
    private static void sideCamera(Minecraft game) {
        Vec3 target = new Vec3(floor.getX() + 1.5, floor.getY() - 0.3, floor.getZ() + 1.5);
        chaseCamera(game, target.add(6, 0.8, 4.5), target);
    }
    private static void chaseCamera(Minecraft game, Vec3 eye, Vec3 target) {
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

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        int x = 4206, z = -1294;
        level.getChunk(x >> 4, z >> 4);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        boolean byPanel = ThrusterLinkerItem.assembles();
        for (int dx = -2; dx <= 4; dx++) for (int dz = -2; dz <= 4; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, ground, z + dz), (byPanel ? Blocks.STONE : Blocks.SMOOTH_STONE).defaultBlockState());
            for (int dy = 1; dy <= 6; dy++) level.setBlockAndUpdate(new BlockPos(x + dx, ground + dy, z + dz), Blocks.AIR.defaultBlockState());
        }
        floor = new BlockPos(x, ground + 2, z);
        for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) level.setBlockAndUpdate(floor.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        BlockPos thrusterAt = floor.offset(1, -1, 1), panelAt = floor.offset(1, 1, 1);
        level.setBlockAndUpdate(thrusterAt, RocketryContent.BASIC_THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        level.setBlockAndUpdate(panelAt, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.NORTH));
        var parts = new ArrayList<>(List.of(panelAt, thrusterAt));
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos at = floor.offset(1, 0, 1).relative(side, 2);
            level.setBlockAndUpdate(at, RocketryContent.RCS_THRUSTER.get().defaultBlockState().setValue(RcsThrusterBlock.FACING, side));
            parts.add(at);
        }
        var linker = new ItemStack(RocketryContent.THRUSTER_LINKER.get());
        for (BlockPos at : parts)
            linker.getItem().useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, linker, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
        var panel = (ControlPanelBlockEntity) level.getBlockEntity(panelAt);
        CosmosClientSmoke.require(RocketNetworks.thrusters(level, panel.network()) == 1, "The linker must pair the thruster with the panel");
        CosmosClientSmoke.require(RocketNetworks.rcs(level, panel.network()) == 4, "The linker must pair the four RCS blocks with the panel");
        if (byPanel) player.setItemInHand(InteractionHand.MAIN_HAND, linker);
        else {
            var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
            player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                    floor.getX() - 1, floor.getY() - 1, floor.getZ() - 1, floor.getX() + 3, floor.getY() + 1, floor.getZ() + 3));
        }
        CosmosClientSmoke.look(player, new Vec3(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.3), Vec3.atCenterOf(panelAt).add(0, 0.2, 0));
        network = panel.network();
    }
    private static Vec3 height(ServerPlayer player) {
        var panel = RocketNetworks.panel(player.level(), network);
        return SableCompanion.INSTANCE.projectOutOfSubLevel(player.level(), Vec3.atCenterOf(panel.getBlockPos()));
    }
    private RocketSmoke() {}
}
