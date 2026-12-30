package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.rocketry.RocketHud;
import com.beyondthecosmos.client.rocketry.sable.SableCraftView;
import com.beyondthecosmos.client.space.PackSkyLayer;
import com.beyondthecosmos.client.space.SpaceSunlight;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.Coupling;
import com.beyondthecosmos.rocketry.DecouplerBlock;
import com.beyondthecosmos.rocketry.DecouplerBlockEntity;
import com.beyondthecosmos.rocketry.DockingPortBlock;
import com.beyondthecosmos.rocketry.DockingPortBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.rocketry.sable.SableDocking;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

final class CouplingSmoke {
    private static int step, ticks, mark, at;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile String serverFailure;
    private static ArmorStand camera;
    private static Vec3 sun = new Vec3(1, 0, 0);
    private static boolean onDeck;
    private static final Set<UUID> MINE = ConcurrentHashMap.newKeySet();

    private static volatile boolean built;
    private static volatile BlockPos origin, panelAt, portA, portB;
    private static volatile UUID rocket, network, crewCraft, newCraft, craftA, craftB, portAId, portBId, deckOn, deckLater;
    private static volatile Vec3 pilotFeet, panelCentre, crewFeet, crewLook, dockFeet, dockLook;
    private static volatile Set<UUID> before = Set.of();
    private static volatile int lit = -1, litOnRocket = -1, made = -1;
    private static volatile int noted, madeSince = -1;
    private static int expected;
    private static volatile boolean panelOnRocket, docked;
    private static volatile double gap = Double.NaN, closing = Double.NaN;
    private static volatile String fired = "";
    private static long keptBefore;

    private static double ringsApart(Minecraft game) {
        if (portA == null || portB == null) return Double.NaN;
        Vec3 a = ring(game, portA), b = ring(game, portB);
        return a == null || b == null ? Double.NaN : a.distanceTo(b);
    }
    @Nullable private static Vec3 ring(Minecraft game, BlockPos port) {
        var state = game.level.getBlockState(port);
        if (!state.hasProperty(DockingPortBlock.FACING)) return null;
        Direction facing = state.getValue(DockingPortBlock.FACING);
        Vec3 at = Vec3.atCenterOf(port).add(facing.getStepX() * 0.5, facing.getStepY() * 0.5, facing.getStepZ() * 0.5);
        return SableCompanion.INSTANCE.projectOutOfSubLevel(game.level, at);
    }
    private static int[] stagesBefore, stagesAfterBoosters, stagesAtEnd;
    private static int droppedAt, pieceHeldAt, dockedAt, lampsLitAt, undockedAt, lampsOutAt;
    private static Vec3 offsetOnPiece;
    private static double keptApart, gapDocked, gapUndocked;
    private static String clicked = "";

    static boolean walking() { return onDeck; }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) {
            String failure = serverFailure;
            serverFailure = null;
            CosmosClientSmoke.require(false, "coupling: " + failure);
        }
        if (game.player == null || game.level == null) return false;
        switch (step) {
            case 0 -> {
                if (ticks == 1 && !CosmosClientSmoke.worldChecked()) { ticks = 0; return false; }
                CosmosClientSmoke.require(ModList.get().isLoaded("sable"), "The coupling test needs Sable (its crafts)");
                if (ticks == 10) CosmosClientSmoke.server(CouplingSmoke::lineup);
                if (ticks > 10 && built) next("the parts set out on Earth by day");
                CosmosClientSmoke.require(ticks < 600, "The parts were never set out");
            }
            case 1 -> {
                if (ticks == 60) CosmosClientSmoke.capture("coupling-parts.png");
                if (ticks == 70) CosmosClientSmoke.server(p -> face(p, byParts(-1.5, 1.6, 0.6), byParts(-1.5, 0.45, -2.5)));
                if (ticks == 100) CosmosClientSmoke.capture("coupling-parts-decouplers.png");
                if (ticks == 110) CosmosClientSmoke.server(p -> face(p, byParts(4.5, 1.3, -0.4), byParts(4.5, 0.5, -2.5)));
                if (ticks == 140) CosmosClientSmoke.capture("coupling-parts-ports.png");
                if (ticks == 150) CosmosClientSmoke.server(p -> face(p, byParts(0.5, 1.5, 2.5), byParts(0.5, 0.3, -2.5)));
                if (ticks == 180) CosmosClientSmoke.captureWithGui("coupling-icons.png");
                if (ticks > 186 && !CosmosClientSmoke.capturing()) next("into space");
            }
            case 2 -> {
                if (ticks == 1) {
                    mark = 0;
                    game.player.getInventory().selected = 8;
                    CosmosClientSmoke.server(CouplingSmoke::intoSpace);
                }
                if (!arrived()) break;
                int t = ticks - mark;
                if (t == 40) {
                    sun = sunWay(game);
                    say("in space; the Sun toward %s", fmt(sun));
                    CosmosClientSmoke.server(CouplingSmoke::buildRocket);
                }
                if (t == 50) {
                    onDeck = true;
                    CosmosClientSmoke.server(p -> board(p, rocket, pilotFeet, panelCentre));
                }
                if (t == 64) CosmosClientSmoke.server(CouplingSmoke::takeControls);
                if (t > 64 && RocketControlClient.panel() != null) next("at the rocket's controls");
                CosmosClientSmoke.require(t < 400, "The player never got to the rocket's controls");
            }
            case 3 -> {
                int[] shown = RocketHud.stagesShown();
                if (stagesBefore == null) {
                    if (Arrays.equals(shown, new int[] {2 << 16, 9})) {
                        stagesBefore = shown;
                        at = ticks;
                    }
                    CosmosClientSmoke.require(ticks < 300, "The instruments must list the rocket's two stages, its boosters' 2 radial decouplers first, then its"
                            + " lower stage's 9 stack decouplers: " + stages(shown));
                    break;
                }
                int since = ticks - at;
                if (since == 4) CosmosClientSmoke.captureWithGui("coupling-1-stages.png");
                RocketControlClient.THROTTLE_UP.setDown(since >= 10 && since < 18);
                game.options.keyJump.setDown(since >= 24 && since < 26);
                if (since >= 30 && since % 4 == 0) CosmosClientSmoke.server(CouplingSmoke::poll);
                if (since > 30 && lit >= 5) {
                    say("the instruments listed %s; Shift took the throttle to %.2f, and Space lit %d engines (ignition %s)", stages(stagesBefore),
                            RocketControlClient.throttle(), lit, RocketControlClient.ignition());
                    next("Space for the boosters");
                }
                CosmosClientSmoke.require(since < 200, "Space must light the rocket's five engines: " + lit + " burning, the ignition " + RocketControlClient.ignition()
                        + ", the throttle " + RocketControlClient.throttle());
            }
            case 4 -> {
                if (staging(game, 2, "boosters", "coupling-2-boosters-dropped.png")) {
                    stagesAfterBoosters = RocketHud.stagesShown();
                    say("Space dropped %d crafts; %d engines burn (%d on the rocket), the panel %s on the rocket; the list shows %s",
                            made, lit, litOnRocket, panelOnRocket ? "still" : "NOT", stages(stagesAfterBoosters));
                    if (made != 2) fail("Space must drop both boosters, each a craft of its own: " + made + " crafts made");
                    if (lit != 3 || litOnRocket != 3) fail("The boosters' engines must go out and the rocket's three burn on: " + lit + " burning, " + litOnRocket + " on the rocket");
                    if (!panelOnRocket) fail("The panel's part must keep the rocket's craft");
                    if (!Arrays.equals(stagesAfterBoosters, new int[] {9})) fail("With the boosters gone the list must show the lower stage's 9 stack decouplers: " + stages(stagesAfterBoosters));
                    next("Space for the lower stage");
                }
            }
            case 5 -> {
                if (stagesAtEnd == null && staging(game, 1, "lower stage", "coupling-3-stage-dropped.png")) {
                    stagesAtEnd = RocketHud.stagesShown();
                    say("Space dropped %d craft; %d engines burn (%d on the rocket), the panel %s on the rocket; the list shows %s",
                            made, lit, litOnRocket, panelOnRocket ? "still" : "NOT", stages(stagesAtEnd));
                    if (made != 1) fail("Space must drop the lower stage as a craft of its own: " + made + " crafts made");
                    if (lit != 2 || litOnRocket != 2) fail("The lower stage's engine must go out and the upper two burn on: " + lit + " burning, " + litOnRocket + " on the rocket");
                    if (!panelOnRocket) fail("The panel's part must keep the rocket's craft");
                    if (stagesAtEnd.length != 0) fail("With both stages gone the list must be empty: " + stages(stagesAtEnd));
                    at = ticks;
                }
                if (stagesAtEnd != null) {
                    int since = ticks - at;
                    if (since == 4) CosmosClientSmoke.captureWithGui("coupling-4-instruments-after.png");
                    RocketControlClient.THROTTLE_CUT.setDown(since >= 10 && since < 12);
                    RocketControlClient.LEAVE.setDown(since >= 16 && since < 18);
                    if (since >= 22) {
                        CosmosClientSmoke.require(RocketControlClient.panel() == null, "Backspace must let go of the controls");
                        next("crew on a dropped part");
                    }
                }
            }
            case 6 -> {
                if (ticks == 1) {
                    onDeck = false;
                    game.setCameraEntity(game.player);
                }
                if (ticks == 6) CosmosClientSmoke.server(CouplingSmoke::buildCrew);
                if (ticks == 15) onDeck = true;
                if (ticks == 16) CosmosClientSmoke.server(p -> board(p, crewCraft, crewFeet, crewLook));
                boolean onIt = ticks > 16 && SableCrew.heldFace() != null && crewCraft != null && crewCraft.equals(SableCrew.heldCraft());
                if (onIt && ticks % 5 == 0) CosmosClientSmoke.server(p -> deckOn = DeckSpot.craft(p));
                if (onIt && crewCraft.equals(deckOn)) next("a block of redstone");
                CosmosClientSmoke.require(ticks < 600, "The deck never took the player on the platform: " + SableCrew.why + "; held on " + SableCrew.heldCraft()
                        + ", the server's deck " + deckOn + ", the craft " + crewCraft);
            }
            case 7 -> {
                if (ticks == 2) CosmosClientSmoke.server(CouplingSmoke::fireByRedstone);
                if (pieceHeldAt == 0 && newCraft != null && newCraft.equals(SableCrew.heldCraft()) && SableCrew.heldFace() != null) {
                    Vec3 piece = craftAt(game, newCraft), kept = craftAt(game, crewCraft);
                    if (piece != null && kept != null) {
                        pieceHeldAt = ticks;
                        offsetOnPiece = game.player.position().subtract(piece);
                        keptApart = game.player.position().distanceTo(kept);
                    }
                }
                if (pieceHeldAt > 0) {
                    int since = ticks - pieceHeldAt;
                    Vec3 piece = craftAt(game, newCraft);
                    if (since >= 14 && since <= 20 && piece != null) chase(game, piece, 11, 3.5, 4, new Vec3(-2.5, 0, 0));
                    if (since == 18) CosmosClientSmoke.capture("coupling-5-crew-on-dropped-part.png");
                    if (since == 26) game.setCameraEntity(game.player);
                    if (since == 30) CosmosClientSmoke.server(p -> deckLater = DeckSpot.craft(p));
                    if (since == 40) {
                        Vec3 kept = craftAt(game, crewCraft);
                        double slid = piece == null ? Double.NaN : game.player.position().subtract(piece).distanceTo(offsetOnPiece);
                        double apart = kept == null ? Double.NaN : game.player.position().distanceTo(kept);
                        say("%s; the player's game held them on the platform's new craft %d ticks after; two seconds on they had slid %.2f blocks on it, and"
                                        + " gone from %.1f to %.1f blocks from the platform with the panel; the server's deck then on %s (%s)",
                                fired, pieceHeldAt - 2, slid, keptApart, apart, deckLater, newCraft.equals(deckLater) ? "the new craft" : "NOT the new craft");
                        if (!(slid < 0.5)) fail("Standing on the dropped platform the player must go with it, where they stood: slid " + slid + " blocks on it");
                        if (!(apart > keptApart + 2)) fail("The platform must carry the player away from the one with the panel: " + keptApart + " then " + apart + " blocks");
                        if (!newCraft.equals(deckLater)) fail("The server's deck must go on holding the player on the platform's craft: " + deckLater);
                        next("docking");
                    }
                }
                CosmosClientSmoke.require(ticks < 200 || pieceHeldAt > 0, "The player's deck must move to the dropped platform's craft: held on " + SableCrew.heldCraft()
                        + " (" + SableCrew.why + "), the server's deck " + deckOn + ", the platform's new craft " + newCraft);
            }
            case 8 -> {
                if (ticks == 1) {
                    onDeck = false;
                    keptBefore = SableDocking.keptTogether;
                }
                if (ticks == 6) CosmosClientSmoke.server(CouplingSmoke::buildDock);
                if (ticks == 15) onDeck = true;
                if (ticks == 16) CosmosClientSmoke.server(p -> board(p, craftA, dockFeet, dockLook));
                Vec3 middle = ports(game);
                if (ticks >= 34 && ticks <= 40 && middle != null) chase(game, middle, 9, 4, 3, Vec3.ZERO);
                if (ticks == 38) CosmosClientSmoke.capture("coupling-6-ports-apart.png");
                if (ticks == 46) game.setCameraEntity(game.player);
                if (ticks == 50) CosmosClientSmoke.server(CouplingSmoke::sendB);
                if (ticks > 50 && ticks % 4 == 0) CosmosClientSmoke.server(CouplingSmoke::pollDock);
                if (ticks > 50 && docked && dockedAt == 0) dockedAt = ticks;
                if (dockedAt > 0) {
                    int since = ticks - dockedAt;
                    if (lampsLitAt == 0 && lamps(game, true)) lampsLitAt = ticks;
                    if (since >= 24 && since <= 30 && middle != null) chase(game, middle, 4.5, 2, 1.5, Vec3.ZERO);
                    if (since == 28) CosmosClientSmoke.capture("coupling-7-docked.png");
                    if (since == 34) game.setCameraEntity(game.player);
                    if (since == 40) {
                        gapDocked = gap;
                        double seen = ringsApart(game);
                        say("the second craft came in at a block a second and docked %d ticks after it was sent; the lamps lit in the player's game %s;"
                                        + " two seconds on the rings %.3f apart (%.3f in the player's game), the crafts closing at %.3f blocks a second;"
                                        + " set where their joint holds them %d times",
                                dockedAt - 50, lampsLitAt > 0 ? (lampsLitAt - dockedAt) + " ticks after" : "NEVER", gap, seen, closing, SableDocking.keptTogether - keptBefore);
                        if (lampsLitAt == 0) fail("Docked, both ports' lamps must light in the player's game");
                        if (!(gap < 0.3 && Math.abs(closing) < 0.2)) fail("Docked, the crafts must hold together ring to ring: " + gap + " apart, closing at " + closing);
                        if (!(seen < 0.3)) fail("Docked, the player's game must show the crafts ring to ring: " + seen + " apart");
                        next("the player's right-click on their port");
                    }
                }
                CosmosClientSmoke.require(ticks < 600, "The ports never docked: " + gap + " apart, closing at " + closing + " blocks a second");
            }
            case 9 -> {
                if (ticks == 2) game.player.getInventory().selected = 8;
                if (ticks == 6) {
                    var hit = new BlockHitResult(Vec3.atCenterOf(portA).add(0, 0.5, 0), Direction.UP, portA, false);
                    clicked = String.valueOf(game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, hit));
                }
                if (ticks > 6 && ticks % 4 == 0) CosmosClientSmoke.server(CouplingSmoke::pollDock);
                if (ticks > 10 && !docked && undockedAt == 0) {
                    undockedAt = ticks;
                    gapUndocked = gap;
                }
                if (undockedAt > 0) {
                    int since = ticks - undockedAt;
                    if (lampsOutAt == 0 && lamps(game, false)) lampsOutAt = ticks;
                    Vec3 middle = ports(game);
                    if (since >= 54 && since <= 60 && middle != null) chase(game, middle, 7, 3, 2.5, Vec3.ZERO);
                    if (since == 58) CosmosClientSmoke.capture("coupling-8-undocked.png");
                    if (since == 66) game.setCameraEntity(game.player);
                    if (since == 80) {
                        say("the player's right-click on their port (%s) undocked them %d ticks after; the lamps went out in their game %s; four seconds on"
                                        + " the rings %.2f apart (%.2f when let go; %.2f in the player's game), %s",
                                clicked, undockedAt - 6, lampsOutAt > 0 ? (lampsOutAt - undockedAt) + " ticks after" : "NEVER", gap, gapUndocked, ringsApart(game),
                                docked ? "DOCKED AGAIN" : "not docked again");
                        if (lampsOutAt == 0) fail("Undocked, the ports' lamps must go out in the player's game");
                        if (!(gap > gapUndocked + 1.0)) fail("Undocked, the crafts must part: " + gapUndocked + " then " + gap + " apart");
                        if (docked) fail("Undocked, the crafts must not dock again till they have been apart");
                        next("done");
                    }
                }
                CosmosClientSmoke.require(ticks < 200 || undockedAt > 0, "The player's right-click on their port (" + clicked + ") must undock the crafts: still docked");
            }
            case 10 -> {
                if (ticks == 2) CosmosClientSmoke.server(CouplingSmoke::cleanUp);
                if (ticks < 8) break;
                if (camera != null) game.setCameraEntity(game.player);
                camera = null;
                onDeck = false;
                System.out.println("COSMOS_SMOKE: coupling: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                CosmosClientSmoke.require(FAILURES.isEmpty(), "Coupling: " + String.join("; ", FAILURES));
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static boolean staging(Minecraft game, int count, String what, String picture) {
        if (ticks == 2) {
            expected = noted + 1;
            CosmosClientSmoke.server(CouplingSmoke::noteCrafts);
        }
        game.options.keyJump.setDown(ticks >= 8 && ticks < 10);
        if (ticks >= 12 && ticks % 4 == 0) CosmosClientSmoke.server(CouplingSmoke::poll);
        if (droppedAt == 0 && madeSince == expected && made >= count) droppedAt = ticks;
        if (droppedAt == 0) {
            CosmosClientSmoke.require(ticks < 200, "Space must drop the " + what + ": " + made + " crafts made");
            return false;
        }
        int since = ticks - droppedAt;
        Vec3 panel = panelAt == null ? null : SableCraftView.position(game.level, panelAt);
        if (since >= 24 && since <= 30 && panel != null) chase(game, panel, 16, 2, 6, new Vec3(0, -3, 0));
        if (since == 28) CosmosClientSmoke.capture(picture);
        if (since == 36) game.setCameraEntity(game.player);
        if (since < 40) return false;
        droppedAt = 0;
        return true;
    }

    private static boolean arrived() {
        if (mark == 0 && ticks > 5 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) { mark = ticks; return false; }
        CosmosClientSmoke.require(mark > 0 || ticks < 900, "coupling: the player never got to space");
        return mark > 0;
    }
    private static Vec3 sunWay(Minecraft game) {
        if (SpaceSunlight.on()) {
            var s = SpaceSunlight.sun();
            return new Vec3(s.x, s.y, s.z);
        }
        double time = game.level.getGameTime();
        Vec3 eye = SpaceFrame.toTrue(game.player.position(), time);
        return CosmosClientSmoke.nightSunAt(PackSkyLayer.edition(), time, game.level.getDayTime(), eye);
    }
    private static void chase(Minecraft game, Vec3 focus, double distance, double up, double side, Vec3 look) {
        Vec3 flat = new Vec3(sun.x, 0, sun.z);
        flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : flat.normalize();
        Vec3 across = new Vec3(-flat.z, 0, flat.x);
        Vec3 from = focus.add(flat.scale(distance)).add(0, up, 0).add(across.scale(side)), target = focus.add(look);
        if (camera == null || camera.level() != game.level) {
            camera = new ArmorStand(EntityType.ARMOR_STAND, game.level);
            camera.setInvisible(true);
            camera.setNoGravity(true);
        }
        Vec3 d = target.subtract(from).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
        camera.moveTo(from.x, from.y - camera.getEyeHeight(), from.z, yaw, pitch);
        camera.xo = camera.xOld = camera.getX();
        camera.yo = camera.yOld = camera.getY();
        camera.zo = camera.zOld = camera.getZ();
        camera.yRotO = yaw;
        camera.xRotO = pitch;
        camera.setYHeadRot(yaw);
        game.setCameraEntity(camera);
    }
    @Nullable private static Vec3 craftAt(Minecraft game, UUID id) {
        var crafts = SubLevelContainer.getContainer(game.level);
        var craft = crafts == null || id == null ? null : crafts.getSubLevel(id);
        if (craft == null) return null;
        var p = craft.logicalPose().position();
        return new Vec3(p.x(), p.y(), p.z());
    }
    @Nullable private static Vec3 ports(Minecraft game) {
        if (portA == null || portB == null) return null;
        return SableCraftView.position(game.level, portA).add(SableCraftView.position(game.level, portB)).scale(0.5);
    }
    private static boolean lamps(Minecraft game, boolean lit) {
        for (BlockPos pos : new BlockPos[] {portA, portB}) {
            var state = game.level.getBlockState(pos);
            if (!state.hasProperty(DockingPortBlock.DOCKED) || state.getValue(DockingPortBlock.DOCKED) != lit) return false;
        }
        return true;
    }

    private static void lineup(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos feet = player.blockPosition();
        origin = feet;
        for (int x = -7; x <= 7; x++) for (int z = -6; z <= 4; z++) {
            for (int y = 0; y <= 4; y++) level.setBlock(feet.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(feet.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        var stack = RocketryContent.STACK_DECOUPLER.get().defaultBlockState().setValue(DecouplerBlock.FACING, Direction.UP);
        var radial = RocketryContent.RADIAL_DECOUPLER.get().defaultBlockState().setValue(DecouplerBlock.FACING, Direction.SOUTH);
        var port = RocketryContent.DOCKING_PORT.get().defaultBlockState().setValue(DockingPortBlock.FACING, Direction.SOUTH);
        BlockPos row = feet.offset(0, 0, -3);
        level.setBlock(row.offset(-5, 0, 0), stack, Block.UPDATE_ALL);
        level.setBlock(row.offset(-3, 0, 0), stack.setValue(DecouplerBlock.FIRED, true), Block.UPDATE_ALL);
        level.setBlock(row.offset(-1, 0, 0), radial, Block.UPDATE_ALL);
        level.setBlock(row.offset(1, 0, 0), radial.setValue(DecouplerBlock.FIRED, true), Block.UPDATE_ALL);
        level.setBlock(row.offset(3, 0, 0), port, Block.UPDATE_ALL);
        level.setBlock(row.offset(5, 0, 0), port.setValue(DockingPortBlock.DOCKED, true), Block.UPDATE_ALL);
        level.setDayTime(6000);
        level.setWeatherParameters(6000, 0, false, false);
        var inventory = player.getInventory();
        inventory.clearContent();
        inventory.setItem(0, new ItemStack(RocketryContent.STACK_DECOUPLER_ITEM.get(), 9));
        inventory.setItem(1, new ItemStack(RocketryContent.RADIAL_DECOUPLER_ITEM.get(), 2));
        inventory.setItem(2, new ItemStack(RocketryContent.DOCKING_PORT_ITEM.get(), 2));
        inventory.selected = 0;
        face(player, byParts(0.5, 1.5, 2.5), byParts(0.5, 0.3, -2.5));
        built = true;
    }
    private static Vec3 byParts(double x, double y, double z) {
        return new Vec3(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
    }

    private static void intoSpace(ServerPlayer player) {
        long time = player.level().getGameTime();
        Vec3 middle = CelestialBodies.EARTH.center(time), from = CosmosCommand.before(CelestialBodies.EARTH, 20, time).subtract(middle);
        Vec3 flat = new Vec3(from.x, 0, from.z).normalize().scale(CelestialBodies.EARTH.halfSize() * 20);
        CosmosClientSmoke.toSpace(player, new Vec3(middle.x + flat.x, 100, middle.z + flat.z), 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }

    private static void planks(ServerLevel level, BlockPos corner, int y) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) level.setBlockAndUpdate(corner.offset(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
    }
    private static void thruster(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, RocketryContent.BASIC_THRUSTER.get().defaultBlockState().setValue(ThrusterBlock.FACING, Direction.DOWN));
        ((ThrusterBlockEntity) level.getBlockEntity(pos)).pair(network);
    }
    private static void decoupler(ServerLevel level, BlockPos pos, boolean stack, Direction facing) {
        var block = stack ? RocketryContent.STACK_DECOUPLER.get() : RocketryContent.RADIAL_DECOUPLER.get();
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(DecouplerBlock.FACING, facing));
    }
    @Nullable private static ServerSubLevel assemble(ServerLevel level, BlockPos from, BlockPos to) {
        Set<UUID> was = ids(level);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
        for (var craft : crafts(level))
            if (!was.contains(craft.getUniqueId())) {
                CraftGravity.exempt(craft, true);
                MINE.add(craft.getUniqueId());
                return craft;
            }
        return null;
    }
    private static List<ServerSubLevel> crafts(ServerLevel level) {
        List<ServerSubLevel> all = new ArrayList<>();
        for (var sub : SubLevelContainer.getContainer(level).getAllSubLevels())
            if (sub instanceof ServerSubLevel craft && !craft.isRemoved()) all.add(craft);
        return all;
    }
    private static Set<UUID> ids(ServerLevel level) {
        Set<UUID> all = new HashSet<>();
        for (var craft : crafts(level)) all.add(craft.getUniqueId());
        return all;
    }
    @Nullable private static ServerSubLevel craft(ServerLevel level, @Nullable UUID id) {
        return id != null && SubLevelContainer.getContainer(level).getSubLevel(id) instanceof ServerSubLevel craft && !craft.isRemoved() ? craft : null;
    }
    private static void face(ServerPlayer player, Vec3 feet, Vec3 target) {
        Vec3 d = target.subtract(feet.add(0, player.getEyeHeight(), 0)).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
        player.connection.teleport(feet.x, feet.y, feet.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO);
    }
    private static void board(ServerPlayer player, UUID id, Vec3 feet, Vec3 target) {
        var craft = craft(player.serverLevel(), id);
        if (craft == null) { serverFailure = "The craft to board was not there"; return; }
        face(player, feet, target);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        var spot = craft.logicalPose().transformPositionInverse(new Vector3d(feet.x, feet.y, feet.z));
        ((PlayerFreezeExtension) player).sable$freezeTo(id, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(id, spot)));
    }

    private static void buildRocket(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        origin = player.blockPosition();
        BlockPos r = origin.offset(2, -4, 2);
        for (BlockPos each : BlockPos.betweenClosed(r.offset(-3, -3, -4), r.offset(5, 5, 6))) level.setBlock(each, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        planks(level, r, 0);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) decoupler(level, r.offset(x, 1, z), true, Direction.UP);
        planks(level, r, 2);
        BlockPos panel = r.offset(1, 3, 1);
        level.setBlockAndUpdate(panel, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        network = ((ControlPanelBlockEntity) level.getBlockEntity(panel)).network();
        thruster(level, r.offset(1, -1, 1));
        thruster(level, r.offset(-1, 2, 1));
        thruster(level, r.offset(3, 2, 1));
        for (int side : new int[] {-1, 1}) {
            int z = side < 0 ? -1 : 3, out = side < 0 ? -2 : 4;
            decoupler(level, r.offset(1, 0, z), false, side < 0 ? Direction.NORTH : Direction.SOUTH);
            level.setBlockAndUpdate(r.offset(1, 0, out), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(r.offset(1, 1, out), Blocks.OAK_PLANKS.defaultBlockState());
            thruster(level, r.offset(1, -1, out));
        }
        var made = assemble(level, r.offset(-1, -1, -2), r.offset(3, 3, 4));
        if (made == null) { serverFailure = "Sable did not make the rocket a craft"; return; }
        rocket = made.getUniqueId();
        pilotFeet = new Vec3(r.getX() + 1.5, r.getY() + 3, r.getZ() + 2.5);
        panelCentre = Vec3.atCenterOf(panel);
        say("the rocket built at %s and made craft %s", r.toShortString(), rocket);
    }
    private static void takeControls(ServerPlayer player) {
        var panel = RocketNetworks.panel(player.level(), network);
        if (panel == null) { serverFailure = "The rocket's control panel was lost"; return; }
        panelAt = panel.getBlockPos();
        if (!player.getUUID().equals(panel.pilot())) RocketControl.use(player, panel);
        say("the controls %s", player.getUUID().equals(panel.pilot()) ? "taken" : "NOT taken (out of reach?)");
    }
    private static void noteCrafts(ServerPlayer player) {
        before = ids(player.serverLevel());
        made = 0;
        noted++;
        madeSince = noted;
    }
    private static void poll(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var rocketCraft = craft(level, rocket);
        int total = 0, onRocket = 0;
        for (var thruster : RocketNetworks.thrustersOn(level, network)) {
            if (thruster.power() <= 0.05f) continue;
            total++;
            if (rocketCraft != null && SableCompanion.INSTANCE.getContaining(thruster) == rocketCraft) onRocket++;
        }
        lit = total;
        litOnRocket = onRocket;
        if (noted > 0) {
            int count = 0;
            for (var craft : crafts(level))
                if (!before.contains(craft.getUniqueId())) {
                    count++;
                    MINE.add(craft.getUniqueId());
                }
            made = count;
            madeSince = noted;
        }
        var panel = RocketNetworks.panel(level, network);
        panelOnRocket = panel != null && rocketCraft != null && SableCompanion.INSTANCE.getContaining(panel) == rocketCraft;
    }

    private static void buildCrew(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos c = origin.offset(-40, 0, 0);
        player.connection.teleport(c.getX() + 5.5, c.getY() + 3, c.getZ() + 1.5, 90, 20);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        removeMine(level);
        for (BlockPos each : BlockPos.betweenClosed(c.offset(-2, -2, -2), c.offset(8, 4, 4))) level.setBlock(each, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        planks(level, c, 0);
        level.setBlockAndUpdate(c.offset(1, 1, 0), RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        decoupler(level, c.offset(3, 0, 1), false, Direction.EAST);
        planks(level, c.offset(4, 0, 0), 0);
        var made = assemble(level, c, c.offset(6, 1, 2));
        if (made == null) { serverFailure = "Sable did not make the platforms a craft"; return; }
        crewCraft = made.getUniqueId();
        crewFeet = new Vec3(c.getX() + 5.5, c.getY() + 1, c.getZ() + 1.5);
        crewLook = new Vec3(c.getX() + 1.5, c.getY() + 1.2, c.getZ() + 1.5);
    }
    private static void fireByRedstone(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var craft = craft(level, crewCraft);
        if (craft == null) { serverFailure = "The platforms' craft was gone before the redstone"; return; }
        DecouplerBlockEntity decoupler = null;
        for (var each : Coupling.decouplers(level)) if (SableCompanion.INSTANCE.getContaining(each) == craft) decoupler = each;
        if (decoupler == null) { serverFailure = "The platforms' radial decoupler was not on their craft"; return; }
        Set<UUID> was = ids(level);
        level.setBlockAndUpdate(decoupler.getBlockPos().relative(decoupler.facing().getOpposite()), Blocks.REDSTONE_BLOCK.defaultBlockState());
        for (var each : crafts(level))
            if (!was.contains(each.getUniqueId())) {
                newCraft = each.getUniqueId();
                MINE.add(newCraft);
            }
        deckOn = DeckSpot.craft(player);
        fired = "a block of redstone fired the radial decoupler: the platform under the player " + (newCraft == null ? "did NOT come away" : "made craft " + newCraft)
                + ", the server's deck holding them on " + (newCraft != null && newCraft.equals(deckOn) ? "it at once" : deckOn + " (NOT the new craft)");
        say("%s", fired);
        if (newCraft == null) serverFailure = "The redstone must fire the decoupler, the platform the player stood on flying off as a craft of its own";
        else if (!newCraft.equals(deckOn)) serverFailure = "The server's deck must hold the player on the platform's new craft at once: " + deckOn + ", not " + newCraft;
    }

    private static void buildDock(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos d = origin.offset(0, 0, 40);
        player.connection.teleport(d.getX() + 1.5, d.getY() + 3, d.getZ() + 1.5, -90, 20);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        removeMine(level);
        for (BlockPos each : BlockPos.betweenClosed(d.offset(-3, -3, -3), d.offset(13, 4, 5))) level.setBlock(each, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        planks(level, d, 0);
        level.setBlockAndUpdate(d.offset(3, 0, 1), RocketryContent.DOCKING_PORT.get().defaultBlockState().setValue(DockingPortBlock.FACING, Direction.EAST));
        level.setBlockAndUpdate(d.offset(7, 0, 1), RocketryContent.DOCKING_PORT.get().defaultBlockState().setValue(DockingPortBlock.FACING, Direction.WEST));
        planks(level, d.offset(8, 0, 0), 0);
        var a = assemble(level, d, d.offset(3, 0, 2));
        var b = assemble(level, d.offset(7, 0, 0), d.offset(10, 0, 2));
        if (a == null || b == null) { serverFailure = "Sable did not make both docking crafts crafts"; return; }
        craftA = a.getUniqueId();
        craftB = b.getUniqueId();
        portA = portOn(level, a);
        portB = portOn(level, b);
        if (portA == null || portB == null) { serverFailure = "Each docking craft must have its port on it"; return; }
        portAId = ((DockingPortBlockEntity) level.getBlockEntity(portA)).id();
        portBId = ((DockingPortBlockEntity) level.getBlockEntity(portB)).id();
        docked = false;
        dockFeet = new Vec3(d.getX() + 1.5, d.getY() + 1, d.getZ() + 1.5);
        dockLook = new Vec3(d.getX() + 3.5, d.getY() + 0.6, d.getZ() + 1.5);
    }
    @Nullable private static BlockPos portOn(ServerLevel level, ServerSubLevel craft) {
        var box = craft.getPlot().getBoundingBox();
        for (BlockPos each : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
            if (level.getBlockEntity(each) instanceof DockingPortBlockEntity) return each.immutable();
        return null;
    }
    private static void sendB(ServerPlayer player) {
        var b = craft(player.serverLevel(), craftB);
        if (b == null) { serverFailure = "The second docking craft was gone"; return; }
        var handle = RigidBodyHandle.of(b);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate().add(-1, 0, 0), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static void pollDock(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var a = Coupling.port(level, portAId);
        var b = Coupling.port(level, portBId);
        if (a == null || b == null) return;
        docked = portBId.equals(a.partner()) && portAId.equals(b.partner()) && (SableDocking.holdsJoint(a) || SableDocking.holdsJoint(b));
        gap = SableDocking.face(a).distance(SableDocking.face(b));
        var ca = craft(level, craftA);
        var cb = craft(level, craftB);
        if (ca != null && cb != null) {
            Vector3d relative = RigidBodyHandle.of(cb).getLinearVelocity(new Vector3d()).sub(RigidBodyHandle.of(ca).getLinearVelocity(new Vector3d()));
            Vector3d way = SableDocking.face(b).sub(SableDocking.face(a));
            closing = way.lengthSquared() < 1.0E-8 ? relative.length() : -relative.dot(way.normalize());
        }
    }
    private static void removeMine(ServerLevel level) {
        var container = SubLevelContainer.getContainer(level);
        for (UUID id : new ArrayList<>(MINE)) {
            var craft = craft(level, id);
            if (craft != null) container.removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
        }
        MINE.clear();
    }
    private static void cleanUp(ServerPlayer player) {
        removeMine(player.serverLevel());
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }

    private static String stages(int[] plan) {
        StringBuilder text = new StringBuilder();
        for (int stage : plan) text.append(text.isEmpty() ? "" : ", ").append(stage & 0xFFFF).append(" stack + ").append(stage >>> 16).append(" radial");
        return "[" + text + "]";
    }
    private static String fmt(Vec3 v) { return String.format(Locale.ROOT, "(%.3f, %.3f, %.3f)", v.x, v.y, v.z); }
    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: coupling: " + String.format(Locale.ROOT, format, values)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: coupling FAILURE: " + what);
    }
    private static void next(String what) {
        step++;
        ticks = 0;
        System.out.println("COSMOS_SMOKE: coupling step " + step + ": " + what);
    }
    private CouplingSmoke() {}
}
