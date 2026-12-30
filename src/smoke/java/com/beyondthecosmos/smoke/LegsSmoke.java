package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.LandingStrutRenderer;
import com.beyondthecosmos.client.rocketry.LandingStrutScreen;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.rocketry.RocketHud;
import com.beyondthecosmos.client.rocketry.sable.SableCraftView;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.LandingStrutBlock;
import com.beyondthecosmos.rocketry.LandingStrutBlockEntity;
import com.beyondthecosmos.rocketry.LandingStruts;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.SideLandingStrutBlock;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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

final class LegsSmoke {
    private static int step, ticks, at, stillFor;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile String serverFailure;
    private static ArmorStand camera;
    private static boolean onDeck;

    private static volatile boolean built, landerBuilt, sideBuilt, sideLanderBuilt;
    private static volatile BlockPos origin, panelAt, legAt;
    private static volatile BlockPos[] lineup = new BlockPos[0], landerLegs = new BlockPos[0], sideLineup = new BlockPos[0];
    private static volatile UUID lander, network;
    private static volatile int legs = -1, grounded, down, out, in, folded;
    private static volatile double gap = Double.NaN, speed = Double.NaN;

    private static boolean sawMoving;
    private static double gapStanding = Double.NaN, gapUp = Double.NaN, gapAgain = Double.NaN, sideStanding = Double.NaN;
    private static int drawnAtSizes;
    private static String clicked = "";

    static boolean walking() { return onDeck; }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) {
            String failure = serverFailure;
            serverFailure = null;
            CosmosClientSmoke.require(false, "legs: " + failure);
        }
        if (game.player == null || game.level == null) return false;
        switch (step) {
            case 0 -> {
                if (ticks == 1 && !CosmosClientSmoke.worldChecked()) { ticks = 0; return false; }
                CosmosClientSmoke.require(ModList.get().isLoaded("sable"), "The legs test needs Sable (its crafts)");
                if (ticks == 10) CosmosClientSmoke.server(LegsSmoke::lineup);
                if (ticks > 10 && built) next("the three sizes under a beam on Earth by day");
                CosmosClientSmoke.require(ticks < 600, "The legs were never set out");
            }
            case 1 -> {
                if (ticks == 60) CosmosClientSmoke.capture("legs-1-sizes.png");
                if (ticks == 68) {
                    drawnAtSizes = LandingStrutRenderer.drawn();
                    if (drawnAtSizes == 0) fail("The legs must be drawn (their renderer drew none)");
                    say("the three out, drawn %s long (they reach 1, 2 and 3)", shownLengths(game, lineup));
                    for (int k = 0; k < 3; k++)
                        if (!(Math.abs(shown(game, lineup[k]) - (k + 1)) < 0.05)) fail("Out, each leg must be drawn as far as it reaches: " + shownLengths(game, lineup));
                }
                if (ticks == 70) CosmosClientSmoke.server(p -> deployLineup(p, false));
                if (ticks == 130) CosmosClientSmoke.capture("legs-2-sizes-up.png");
                if (ticks == 136) {
                    say("the three up, drawn %s long", shownLengths(game, lineup));
                    for (BlockPos pos : lineup)
                        if (!(shown(game, pos) < 0.02)) fail("Up, each leg must be drawn in its housing: " + shownLengths(game, lineup));
                }
                if (ticks == 140) game.player.getInventory().selected = 1;
                if (ticks == 150) CosmosClientSmoke.captureWithGui("legs-3-icons.png");
                if (ticks > 156 && !CosmosClientSmoke.capturing()) next("a lander let go a block over the floor");
            }
            case 2 -> {
                if (ticks == 1) {
                    game.player.getInventory().selected = 8;
                    CosmosClientSmoke.server(LegsSmoke::buildLander);
                }
                if (!landerBuilt) {
                    CosmosClientSmoke.require(ticks < 200, "The lander was never built");
                    break;
                }
                if (ticks % 2 == 0) CosmosClientSmoke.server(LegsSmoke::poll);
                if (at == 0 && settled(legs == 4 && grounded == 4 && out == 4)) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 400, "The lander must come to rest on its four legs: " + state());
                if (at == 0) break;
                int since = ticks - at;
                Vec3 panel = panelSeen(game);
                if (since >= 2 && since <= 8 && panel != null) view(game, panel.add(6.5, 1.5, 7.5), panel.add(0, -1.5, 0));
                if (since == 6) CosmosClientSmoke.capture("legs-4-lander.png");
                if (since == 14) {
                    game.setCameraEntity(game.player);
                    gapStanding = gap;
                    say("the lander came down on its legs and stands: %s; its legs drawn %s long", state(), shownLengths(game, landerLegs));
                    if (!(gap > 1.5 && gap < 2)) fail("On its medium legs (two blocks out) the lander's housings must stand over the floor by their reach less how far they are in: " + gap);
                    for (BlockPos pos : landerLegs)
                        if (!(Math.abs(shown(game, pos) - gap) < 0.1)) fail("The lander's legs must be drawn down to the floor (" + gap + "): " + shownLengths(game, landerLegs));
                    next("at its controls");
                }
            }
            case 3 -> {
                if (ticks == 2) {
                    onDeck = true;
                    CosmosClientSmoke.server(LegsSmoke::board);
                }
                if (ticks == 16) CosmosClientSmoke.server(LegsSmoke::takeControls);
                boolean ready = ticks > 16 && RocketControlClient.panel() != null && "DOWN".equals(RocketHud.gearWord());
                if (at == 0 && ready) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 400, "At the lander's controls the instruments' GEAR column must say DOWN: the controls "
                        + (RocketControlClient.panel() == null ? "NOT taken" : "taken") + ", the column says " + RocketHud.gearWord());
                if (at == 0) break;
                int since = ticks - at;
                if (since == 6) {
                    int width = game.getWindow().getGuiScaledWidth();
                    var lines = RocketHud.hintLines(game.font, Component.translatable("hud.beyondthecosmos.rocket_keys"), width);
                    for (String line : lines)
                        if (game.font.width(line) > width - 8) fail("The keys' hint must fit the window (" + width + " wide): \"" + line + "\" is " + game.font.width(line));
                    say("the keys' hint in %d line(s) %s, the window %d wide", lines.size(), lines.stream().map(line -> String.valueOf(game.font.width(line))).toList(), width);
                    CosmosClientSmoke.captureWithGui("legs-5-hud-down.png");
                }
                if (since > 10 && !CosmosClientSmoke.capturing()) next("G: the legs up");
            }
            case 4 -> {
                RocketControlClient.GEAR.setDown(ticks >= 4 && ticks < 6);
                if ("MOVING".equals(RocketHud.gearWord())) sawMoving = true;
                if (ticks > 6 && ticks % 2 == 0) CosmosClientSmoke.server(LegsSmoke::poll);
                if (at == 0 && ticks > 10 && "UP".equals(RocketHud.gearWord()) && settled(in == 4 && down == 0)) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 400, "G at the controls must put every leg up, the lander down on its housings: the column says "
                        + RocketHud.gearWord() + "; " + state());
                if (at == 0) break;
                int since = ticks - at;
                Vec3 panel = panelSeen(game);
                if (since >= 2 && since <= 8 && panel != null) view(game, panel.add(6.5, 1.5, 7.5), panel.add(0, -1.5, 0));
                if (since == 6) CosmosClientSmoke.capture("legs-6-lander-up.png");
                if (since == 12) game.setCameraEntity(game.player);
                if (since == 18) CosmosClientSmoke.captureWithGui("legs-7-hud-up.png");
                if (since == 24) {
                    gapUp = gap;
                    say("G put the legs up (the column said MOVING %s, then UP); the lander down on its housings: %s", sawMoving ? "on the way" : "NEVER", state());
                    if (!sawMoving) fail("While the legs go up the GEAR column must say MOVING");
                    if (!(Math.abs(gap) < 0.15)) fail("With its legs up the lander must rest on its housings: they stand " + gap + " over the floor");
                    next("G again: the legs down");
                }
            }
            case 5 -> {
                if (ticks == 1) sawMoving = false;
                RocketControlClient.GEAR.setDown(ticks >= 4 && ticks < 6);
                if ("MOVING".equals(RocketHud.gearWord())) sawMoving = true;
                if (ticks > 6 && ticks % 2 == 0) CosmosClientSmoke.server(LegsSmoke::poll);
                if (at == 0 && ticks > 10 && "DOWN".equals(RocketHud.gearWord()) && settled(grounded == 4 && out == 4)) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 400, "G again must put every leg down and lift the lander: the column says " + RocketHud.gearWord() + "; " + state());
                if (at == 0) break;
                if (ticks - at == 4) {
                    gapAgain = gap;
                    say("G again put them down (MOVING %s, then DOWN) and lifted the lander: %s", sawMoving ? "on the way" : "NEVER", state());
                    if (!(Math.abs(gapAgain - gapStanding) < 0.15)) fail("Down again, the legs must lift the lander back to where it stood: " + gapAgain + ", " + gapStanding + " before");
                    next("U: the settings of all the legs");
                }
            }
            case 6 -> {
                RocketControlClient.LEGS.setDown(ticks >= 4 && ticks < 6);
                if (at == 0 && game.screen instanceof LandingStrutScreen) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 100, "U at the controls must open the legs' settings: " + game.screen);
                if (at == 0) break;
                int since = ticks - at;
                if (since == 8) {
                    String title = game.screen == null ? "" : game.screen.getTitle().getString();
                    if (!"All Landing Legs".equals(title)) fail("From the controls the screen must be for all the legs: " + title);
                    if (game.screen instanceof LandingStrutScreen screen && !screen.wordsFit()) fail("The screen for all the legs: its words must fit (lines in its panel, labels on their buttons)");
                    picture(game, "legs-8-screen-all.png");
                }
                if (since == 14 && game.screen != null) game.screen.onClose();
                if (since > 16 && game.screen == null) next("Backspace, then a right-click on a leg");
            }
            case 7 -> {
                RocketControlClient.LEAVE.setDown(ticks >= 2 && ticks < 4);
                if (ticks == 8) {
                    CosmosClientSmoke.require(RocketControlClient.panel() == null, "Backspace must let go of the controls");
                    game.player.getInventory().selected = 8;
                    CosmosClientSmoke.server(LegsSmoke::nearestLeg);
                }
                if (ticks == 14) {
                    CosmosClientSmoke.require(legAt != null, "A leg of the lander to right-click must be found");
                    var hit = new BlockHitResult(Vec3.atCenterOf(legAt).add(0, 0.5, 0), Direction.UP, legAt, false);
                    clicked = String.valueOf(game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, hit));
                }
                if (ticks > 14 && at == 0 && game.screen instanceof LandingStrutScreen) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 100, "A right-click on a leg with an empty hand must open its settings (" + clicked + "): " + game.screen);
                if (at == 0) break;
                int since = ticks - at;
                if (since == 8) {
                    String title = game.screen == null ? "" : game.screen.getTitle().getString();
                    if (!"Landing Leg".equals(title)) fail("A right-click on one leg must open that leg's screen: " + title);
                    if (game.screen instanceof LandingStrutScreen screen && !screen.wordsFit()) fail("A leg's screen: its words must fit (lines in its panel, labels on their buttons)");
                    picture(game, "legs-9-screen-one.png");
                }
                if (since == 14 && game.screen != null) game.screen.onClose();
                if (since > 16 && game.screen == null) next("the side legs on a wall");
            }
            case 8 -> {
                if (ticks == 2) {
                    onDeck = false;
                    CosmosClientSmoke.server(LegsSmoke::sideLineup);
                }
                if (!sideBuilt) {
                    CosmosClientSmoke.require(ticks < 200, "The side legs were never set out");
                    break;
                }
                if (at == 0) at = ticks;
                int since = ticks - at;
                if (since >= 40 && since <= 48) view(game, near(5.5, 3.5, 2.5), near(0.0, 3.4, -2.4));
                if (since >= 100 && since <= 108) view(game, near(5.5, 3.5, 2.5), near(0.0, 5.0, -2.8));
                if (since == 44) CosmosClientSmoke.capture("legs-10-side-legs.png");
                if (since == 50) {
                    say("the three side legs down, drawn %s long at %s degrees (they reach 1, 2 and 3, splayed %.0f)", shownLengths(game, sideLineup), shownAngles(game, sideLineup),
                            LandingStrutBlockEntity.DOWN_ANGLE);
                    for (int k = 0; k < 3; k++) {
                        if (!(Math.abs(shown(game, sideLineup[k]) - (k + 1)) < 0.05)) fail("Down, each side leg must be drawn as long as it reaches: " + shownLengths(game, sideLineup));
                        if (!(Math.abs(shownAngle(game, sideLineup[k]) - LandingStrutBlockEntity.DOWN_ANGLE) < 0.5)) fail("Down, each side leg must be drawn splayed out: " + shownAngles(game, sideLineup));
                    }
                }
                if (since == 52) game.setCameraEntity(game.player);
                if (since == 56) CosmosClientSmoke.server(p -> deploy(p, sideLineup, false));
                if (since == 104) CosmosClientSmoke.capture("legs-11-side-legs-folded.png");
                if (since == 110) {
                    say("the three side legs folded up, drawn %s long at %s degrees", shownLengths(game, sideLineup), shownAngles(game, sideLineup));
                    for (BlockPos pos : sideLineup)
                        if (!(Math.abs(shownAngle(game, pos) - LandingStrutBlockEntity.UP_ANGLE) < 0.5)) fail("Up, each side leg must be drawn folded flat: " + shownAngles(game, sideLineup));
                }
                if (since == 112) game.setCameraEntity(game.player);
                if (since == 114) game.player.getInventory().selected = 4;
                if (since == 124) CosmosClientSmoke.captureWithGui("legs-12-side-icons.png");
                if (since > 130 && !CosmosClientSmoke.capturing()) {
                    game.player.getInventory().selected = 8;
                    next("a lander on side legs");
                }
            }
            case 9 -> {
                if (ticks == 1) CosmosClientSmoke.server(LegsSmoke::buildSideLander);
                if (!sideLanderBuilt) {
                    CosmosClientSmoke.require(ticks < 200, "The side legs' lander was never built");
                    break;
                }
                if (ticks % 2 == 0) CosmosClientSmoke.server(LegsSmoke::poll);
                if (at == 0 && settled(legs == 4 && grounded == 4 && out == 4)) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 400, "The side legs' lander must come to rest on its four legs: " + state());
                if (at == 0) break;
                int since = ticks - at;
                Vec3 panel = panelSeen(game);
                if (since >= 2 && since <= 8 && panel != null) view(game, panel.add(6.5, 0.5, 6.5), panel.add(0, -2.2, 0));
                if (since == 6) CosmosClientSmoke.capture("legs-13-side-lander.png");
                if (since == 14) {
                    game.setCameraEntity(game.player);
                    sideStanding = gap;
                    double cos = Math.cos(Math.toRadians(LandingStrutBlockEntity.DOWN_ANGLE));
                    say("the lander came down on its side legs and stands: %s; its legs drawn %s long", state(), shownLengths(game, landerLegs));
                    if (!(gap > 1.0 && gap < 2 * cos + 0.02)) fail("On its medium side legs (two blocks long, splayed) the lander's leg hinges must stand over the floor by their length less how far they are in, times the splay's cosine: " + gap);
                    for (BlockPos pos : landerLegs)
                        if (!(Math.abs(shown(game, pos) - gap / cos) < 0.1)) fail("The side legs must be drawn down to the floor (" + gap / cos + " along them): " + shownLengths(game, landerLegs));
                    next("at the side legs' lander's controls");
                }
            }
            case 10 -> {
                if (ticks == 2) {
                    onDeck = true;
                    CosmosClientSmoke.server(LegsSmoke::board);
                }
                if (ticks == 16) CosmosClientSmoke.server(LegsSmoke::takeControls);
                boolean ready = ticks > 16 && RocketControlClient.panel() != null && "DOWN".equals(RocketHud.gearWord());
                if (at == 0 && ready) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 400, "At the side legs' lander's controls the GEAR column must say DOWN: the controls "
                        + (RocketControlClient.panel() == null ? "NOT taken" : "taken") + ", the column says " + RocketHud.gearWord());
                if (at == 0) break;
                if (ticks - at == 6) CosmosClientSmoke.captureWithGui("legs-15-side-hud-down.png");
                if (ticks - at > 10 && !CosmosClientSmoke.capturing()) next("G: the side legs folded up");
            }
            case 11 -> {
                if (ticks == 1) sawMoving = false;
                RocketControlClient.GEAR.setDown(ticks >= 4 && ticks < 6);
                if ("MOVING".equals(RocketHud.gearWord())) sawMoving = true;
                if (ticks > 6 && ticks % 2 == 0) CosmosClientSmoke.server(LegsSmoke::poll);
                if (at == 0 && ticks > 10 && "UP".equals(RocketHud.gearWord()) && settled(folded == 4 && down == 0)) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 400, "G at the controls must fold every side leg up, the lander down on its hull: the column says "
                        + RocketHud.gearWord() + "; " + state());
                if (at == 0) break;
                int since = ticks - at;
                Vec3 panel = panelSeen(game);
                if (since >= 2 && since <= 8 && panel != null) view(game, panel.add(6.5, 0.5, 6.5), panel.add(0, -2.2, 0));
                if (since == 6) CosmosClientSmoke.capture("legs-14-side-lander-folded.png");
                if (since == 12) game.setCameraEntity(game.player);
                if (since == 18) CosmosClientSmoke.captureWithGui("legs-16-side-hud-up.png");
                if (since == 24) {
                    double onHull = SideLandingStrutBlock.hingeUp(LandingStrutBlock.Size.MEDIUM) / 16.0;
                    say("G folded the side legs up (the column said MOVING %s, then UP); the lander down on its hull: %s", sawMoving ? "on the way" : "NEVER", state());
                    if (!sawMoving) fail("While the side legs fold up the GEAR column must say MOVING");
                    if (!(Math.abs(gap - onHull) < 0.15)) fail("With its side legs folded the lander must rest on its hull: their hinges stand " + gap + " over the floor, " + onHull + " expected");
                    next("G again: the side legs down");
                }
            }
            case 12 -> {
                if (ticks == 1) sawMoving = false;
                RocketControlClient.GEAR.setDown(ticks >= 4 && ticks < 6);
                if ("MOVING".equals(RocketHud.gearWord())) sawMoving = true;
                if (ticks > 6 && ticks % 2 == 0) CosmosClientSmoke.server(LegsSmoke::poll);
                if (at == 0 && ticks > 10 && "DOWN".equals(RocketHud.gearWord()) && settled(grounded == 4 && out == 4)) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 400, "G again must swing every side leg down and lift the lander: the column says " + RocketHud.gearWord() + "; " + state());
                if (at == 0) break;
                if (ticks - at == 4) {
                    say("G again swung the side legs down (MOVING %s, then DOWN) and lifted the lander: %s", sawMoving ? "on the way" : "NEVER", state());
                    if (!(Math.abs(gap - sideStanding) < 0.15)) fail("Down again, the side legs must lift the lander back to where it stood: " + gap + ", " + sideStanding + " before");
                    next("Backspace, then a right-click on a side leg");
                }
            }
            case 13 -> {
                RocketControlClient.LEAVE.setDown(ticks >= 2 && ticks < 4);
                if (ticks == 8) {
                    CosmosClientSmoke.require(RocketControlClient.panel() == null, "Backspace must let go of the controls");
                    game.player.getInventory().selected = 8;
                    CosmosClientSmoke.server(LegsSmoke::nearestLeg);
                }
                if (ticks == 14) {
                    CosmosClientSmoke.require(legAt != null, "A side leg of the lander to right-click must be found");
                    var hit = new BlockHitResult(Vec3.atCenterOf(legAt).add(0, 0.4, 0), Direction.UP, legAt, false);
                    clicked = String.valueOf(game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, hit));
                }
                if (ticks > 14 && at == 0 && game.screen instanceof LandingStrutScreen) at = ticks;
                CosmosClientSmoke.require(at > 0 || ticks < 100, "A right-click on a side leg with an empty hand must open its settings (" + clicked + "): " + game.screen);
                if (at == 0) break;
                int since = ticks - at;
                if (since == 8) {
                    String title = game.screen == null ? "" : game.screen.getTitle().getString();
                    if (!"Landing Leg".equals(title)) fail("A right-click on a side leg must open that leg's screen: " + title);
                    if (game.screen instanceof LandingStrutScreen screen && !screen.wordsFit()) fail("A side leg's screen: its words must fit (lines in its panel, labels on their buttons)");
                    picture(game, "legs-17-side-screen.png");
                }
                if (since == 14 && game.screen != null) game.screen.onClose();
                if (since > 16 && game.screen == null) next("done");
            }
            case 14 -> {
                if (ticks == 2) CosmosClientSmoke.server(LegsSmoke::cleanUp);
                if (ticks < 8) break;
                if (camera != null) game.setCameraEntity(game.player);
                camera = null;
                onDeck = false;
                System.out.println("COSMOS_SMOKE: legs: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                CosmosClientSmoke.require(FAILURES.isEmpty(), "Landing legs: " + String.join("; ", FAILURES));
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static boolean settled(boolean holds) {
        if (!holds || !(speed < 0.05)) {
            stillFor = 0;
            return false;
        }
        return ++stillFor >= 5;
    }
    private static double shown(Minecraft game, BlockPos pos) {
        return game.level.getBlockEntity(pos) instanceof LandingStrutBlockEntity leg ? leg.shownLength : Double.NaN;
    }
    private static String shownLengths(Minecraft game, BlockPos[] places) {
        StringBuilder all = new StringBuilder();
        for (BlockPos pos : places) all.append(all.isEmpty() ? "" : ", ").append(String.format(Locale.ROOT, "%.3f", shown(game, pos)));
        return "[" + all + "]";
    }
    private static double shownAngle(Minecraft game, BlockPos pos) {
        return game.level.getBlockEntity(pos) instanceof LandingStrutBlockEntity leg && leg.side() ? leg.shownAngle(game.level.getGameTime()) : Double.NaN;
    }
    private static String shownAngles(Minecraft game, BlockPos[] places) {
        StringBuilder all = new StringBuilder();
        for (BlockPos pos : places) all.append(all.isEmpty() ? "" : ", ").append(String.format(Locale.ROOT, "%.1f", shownAngle(game, pos)));
        return "[" + all + "]";
    }
    private static void picture(Minecraft game, String file) {
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {
            CosmosClientSmoke.CAPTURES.incrementAndGet();
            System.out.println("COSMOS_SMOKE: captured " + file);
        });
    }
    @Nullable private static Vec3 panelSeen(Minecraft game) {
        return panelAt == null ? null : SableCraftView.position(game.level, panelAt);
    }
    private static void view(Minecraft game, Vec3 from, Vec3 target) {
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

    private static void lineup(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos feet = player.blockPosition();
        origin = feet;
        for (int x = -12; x <= 9; x++) for (int z = -15; z <= 6; z++) {
            for (int y = 0; y <= 8; y++) level.setBlock(feet.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(feet.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        BlockPos beam = feet.offset(0, 5, -4);
        for (int x = -5; x <= 5; x++) level.setBlock(beam.offset(x, 0, 0), Blocks.POLISHED_ANDESITE.defaultBlockState(), Block.UPDATE_ALL);
        Block[] sizes = {RocketryContent.SMALL_LANDING_STRUT.get(), RocketryContent.LANDING_STRUT.get(), RocketryContent.LARGE_LANDING_STRUT.get()};
        BlockPos[] placed = new BlockPos[3];
        for (int k = 0; k < 3; k++) {
            placed[k] = beam.offset(-3 + 3 * k, -1, 0);
            level.setBlock(placed[k], sizes[k].defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.DOWN), Block.UPDATE_ALL);
        }
        lineup = placed;
        level.setDayTime(6000);
        level.setWeatherParameters(6000, 0, false, false);
        var inventory = player.getInventory();
        inventory.clearContent();
        inventory.setItem(0, new ItemStack(RocketryContent.SMALL_LANDING_STRUT_ITEM.get(), 4));
        inventory.setItem(1, new ItemStack(RocketryContent.LANDING_STRUT_ITEM.get(), 4));
        inventory.setItem(2, new ItemStack(RocketryContent.LARGE_LANDING_STRUT_ITEM.get(), 4));
        inventory.selected = 8;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        face(player, near(0.5, 1.0, 1.5), near(0.5, 3.2, -4));
        built = true;
    }
    private static Vec3 near(double x, double y, double z) {
        return new Vec3(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
    }
    private static void deployLineup(ServerPlayer player, boolean deployed) { deploy(player, lineup, deployed); }
    private static void deploy(ServerPlayer player, BlockPos[] places, boolean deployed) {
        for (BlockPos pos : places)
            if (player.serverLevel().getBlockEntity(pos) instanceof LandingStrutBlockEntity leg) leg.setDeployed(deployed);
    }

    private static void sideLineup(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        for (BlockPos pos : lineup) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        for (int x = -5; x <= 5; x++) for (int y = 1; y <= 8; y++) level.setBlock(origin.offset(x, y, -4), Blocks.POLISHED_ANDESITE.defaultBlockState(), Block.UPDATE_ALL);
        Block[] sizes = {RocketryContent.SMALL_SIDE_LANDING_STRUT.get(), RocketryContent.MEDIUM_SIDE_LANDING_STRUT.get(), RocketryContent.LARGE_SIDE_LANDING_STRUT.get()};
        BlockPos[] placed = new BlockPos[3];
        for (int k = 0; k < 3; k++) {
            placed[k] = origin.offset(-3 + 3 * k, 4, -3);
            level.setBlock(placed[k], sizes[k].defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        }
        sideLineup = placed;
        var inventory = player.getInventory();
        inventory.setItem(3, new ItemStack(RocketryContent.SMALL_SIDE_LANDING_STRUT_ITEM.get(), 4));
        inventory.setItem(4, new ItemStack(RocketryContent.MEDIUM_SIDE_LANDING_STRUT_ITEM.get(), 4));
        inventory.setItem(5, new ItemStack(RocketryContent.LARGE_SIDE_LANDING_STRUT_ITEM.get(), 4));
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        face(player, near(8.5, 1.0, 5.5), near(0.0, 3.2, -3));
        sideBuilt = true;
    }

    private static void buildSideLander(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var old = craft(level, lander);
        if (old != null) SubLevelContainer.getContainer(level).removeSubLevel(old, SubLevelRemovalReason.REMOVED);
        lander = null;
        panelAt = null;
        BlockPos corner = origin.offset(-10, 3, -13);
        for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++)
            level.setBlockAndUpdate(corner.offset(x, y, z), y == 0 ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
        var leg = RocketryContent.MEDIUM_SIDE_LANDING_STRUT.get().defaultBlockState();
        level.setBlockAndUpdate(corner.offset(1, 0, -1), leg.setValue(LandingStrutBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(corner.offset(1, 0, 3), leg.setValue(LandingStrutBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(corner.offset(-1, 0, 1), leg.setValue(LandingStrutBlock.FACING, Direction.WEST));
        level.setBlockAndUpdate(corner.offset(3, 0, 1), leg.setValue(LandingStrutBlock.FACING, Direction.EAST));
        BlockPos panel = corner.offset(1, 3, 1);
        level.setBlockAndUpdate(panel, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        network = ((ControlPanelBlockEntity) level.getBlockEntity(panel)).network();
        Set<UUID> was = ids(level);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                corner.getX() - 1, corner.getY(), corner.getZ() - 1, corner.getX() + 3, corner.getY() + 3, corner.getZ() + 3));
        for (var craft : crafts(level)) if (!was.contains(craft.getUniqueId())) lander = craft.getUniqueId();
        if (lander == null) { serverFailure = "Sable did not make the side legs' lander a craft"; return; }
        sideLanderBuilt = true;
        say("the side legs' lander built at %s and made craft %s", corner.toShortString(), lander);
    }

    private static void buildLander(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos corner = origin.offset(-11, 3, -14);
        var leg = RocketryContent.LANDING_STRUT.get().defaultBlockState().setValue(LandingStrutBlock.FACING, Direction.DOWN);
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            boolean middle = x >= 1 && x <= 3 && z >= 1 && z <= 3, edge = (x == 0 || x == 4) && (z == 0 || z == 4);
            level.setBlockAndUpdate(corner.offset(x, 0, z), edge ? leg : middle ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
        }
        BlockPos panel = corner.offset(2, 1, 2);
        level.setBlockAndUpdate(panel, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.SOUTH));
        network = ((ControlPanelBlockEntity) level.getBlockEntity(panel)).network();
        Set<UUID> was = ids(level);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        level.getServer().getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                corner.getX(), corner.getY(), corner.getZ(), corner.getX() + 4, corner.getY() + 1, corner.getZ() + 4));
        for (var craft : crafts(level)) if (!was.contains(craft.getUniqueId())) lander = craft.getUniqueId();
        if (lander == null) { serverFailure = "Sable did not make the lander a craft"; return; }
        landerBuilt = true;
        say("the lander built at %s and made craft %s", corner.toShortString(), lander);
    }
    private static void poll(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var craft = craft(level, lander);
        if (craft == null) { serverFailure = "The lander was gone"; return; }
        var panel = RocketNetworks.panel(level, network);
        if (panel != null) panelAt = panel.getBlockPos();
        int n = 0, ground = 0, deployed = 0, full = 0, none = 0, flat = 0;
        double sum = 0;
        List<BlockPos> places = new ArrayList<>();
        for (var leg : LandingStruts.loaded(level)) {
            if (SableCompanion.INSTANCE.getContaining(leg) != craft) continue;
            n++;
            places.add(leg.getBlockPos().immutable());
            if (leg.grounded) ground++;
            if (leg.deployed()) deployed++;
            if (leg.deployed() && Math.abs(leg.extension() - leg.target()) < 1.0E-3 && Math.abs(leg.angle() - leg.targetAngle()) < 1.0E-6) full++;
            if (leg.extension() == 0) none++;
            if (leg.side() && Math.abs(leg.angle() - LandingStrutBlockEntity.UP_ANGLE) < 1.0E-6) flat++;
            Vec3 root = leg.root();
            sum += craft.logicalPose().transformPosition(new Vector3d(root.x, root.y, root.z)).y - origin.getY();
        }
        legs = n;
        landerLegs = places.toArray(new BlockPos[0]);
        grounded = ground;
        down = deployed;
        out = full;
        in = none;
        folded = flat;
        gap = n == 0 ? Double.NaN : sum / n;
        speed = new Vector3d(craft.logicalPose().position()).distance(craft.lastPose().position()) / 0.05;
    }
    private static void board(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var craft = craft(level, lander);
        if (craft == null || panelAt == null) { serverFailure = "The lander to board was not there"; return; }
        var pose = craft.logicalPose();
        Vector3d feet = pose.transformPosition(new Vector3d(panelAt.getX() + 0.5, panelAt.getY(), panelAt.getZ() + 1.5));
        Vector3d look = pose.transformPosition(new Vector3d(panelAt.getX() + 0.5, panelAt.getY() + 0.5, panelAt.getZ() + 0.5));
        face(player, new Vec3(feet.x, feet.y, feet.z), new Vec3(look.x, look.y, look.z));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        var spot = pose.transformPositionInverse(new Vector3d(feet));
        ((PlayerFreezeExtension) player).sable$freezeTo(lander, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(lander, spot)));
    }
    private static void takeControls(ServerPlayer player) {
        var panel = RocketNetworks.panel(player.level(), network);
        if (panel == null) { serverFailure = "The lander's control panel was lost"; return; }
        if (!player.getUUID().equals(panel.pilot())) RocketControl.use(player, panel);
        say("the controls %s", player.getUUID().equals(panel.pilot()) ? "taken" : "NOT taken (out of reach?)");
    }
    private static void nearestLeg(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var craft = craft(level, lander);
        if (craft == null) { serverFailure = "The lander was gone"; return; }
        BlockPos best = null;
        double nearest = Double.MAX_VALUE;
        for (var leg : LandingStruts.loaded(level)) {
            if (SableCompanion.INSTANCE.getContaining(leg) != craft) continue;
            Vec3 c = Vec3.atCenterOf(leg.getBlockPos());
            Vector3d w = craft.logicalPose().transformPosition(new Vector3d(c.x, c.y, c.z));
            double d = player.getEyePosition().distanceToSqr(w.x, w.y, w.z);
            if (d < nearest) { nearest = d; best = leg.getBlockPos().immutable(); }
        }
        legAt = best;
    }
    private static void cleanUp(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var craft = craft(level, lander);
        if (craft != null) SubLevelContainer.getContainer(level).removeSubLevel(craft, SubLevelRemovalReason.REMOVED);
        for (BlockPos pos : lineup) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        for (BlockPos pos : sideLineup) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        if (sideBuilt) for (int x = -5; x <= 5; x++) for (int y = 1; y <= 8; y++) level.setBlock(origin.offset(x, y, -4), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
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

    private static String state() {
        return String.format(Locale.ROOT, "%d legs, %d on the ground, %d down, %d all the way out, %d all the way in; housings %.3f over the floor; going %.3f a second",
                legs, grounded, down, out, in, gap, speed);
    }
    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: legs: " + String.format(Locale.ROOT, format, values)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: legs FAILURE: " + what);
    }
    private static void next(String what) {
        step++;
        ticks = 0;
        at = 0;
        stillFor = 0;
        System.out.println("COSMOS_SMOKE: legs step " + step + ": " + what);
    }
    private LegsSmoke() {}
}
