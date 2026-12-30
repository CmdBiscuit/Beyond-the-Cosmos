package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableEva;
import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.TimeWarp;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftTracking;
import com.beyondthecosmos.space.sable.CrewSetDown;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.tracking_points.SubLevelTrackingPointSavedData;
import dev.ryanhcode.sable.sublevel.tracking_points.TrackingPoint;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.apache.commons.io.FileUtils;
import org.joml.Vector3d;

final class QuitAboardSmoke {
    private static final ResourceLocation SEAT = ResourceLocation.parse("create:white_seat");
    private enum Where {
        ORBIT, SLOW, SUIT, EVA, WORD, HOLD, STUTTER, STAGE, JUMP, FLY, SEAT, MOON, EARTH, HOME, LATE, OLD_SAVE;
        boolean suited() { return this == SUIT || outside(); }
        boolean outside() { return this == EVA || this == WORD || this == HOLD || this == STUTTER || this == STAGE; }
        boolean floats() { return outside() || this == JUMP; }
        boolean stutters() { return this == STUTTER || this == JUMP; }
        boolean comesHome() { return this == HOME || this == LATE; }
        boolean heldUp() { return this == SLOW || this == LATE; }
    }
    private static final List<String> OLD_SAVES = List.of(System.getProperty("beyondthecosmos.smoke.world", "").split(",")).stream().filter(each -> !each.isBlank()).toList();
    static boolean opensOldSaves() { return !OLD_SAVES.isEmpty(); }
    private static final int WARP = Integer.getInteger("beyondthecosmos.smoke.quitwarp", 0);
    private static int warpedAt, warped, leavingAt;
    private static volatile String leftWorld = "";
    private static volatile Vector3d leftSpot;
    private static volatile double keptOff;
    private static final List<Where> CASES = chosen();
    private static List<Where> chosen() {
        List<Where> chosen = new ArrayList<>(List.of(Where.values()));
        chosen.remove(Where.OLD_SAVE);
        if (opensOldSaves()) return Collections.nCopies(OLD_SAVES.size(), Where.OLD_SAVE);
        String only = System.getProperty("beyondthecosmos.smoke.quitaboard", "");
        if (!only.isEmpty()) {
            chosen.clear();
            for (String each : only.split(",")) chosen.add(Where.valueOf(each.toUpperCase(Locale.ROOT)));
        }
        if (!BuiltInRegistries.BLOCK.containsKey(SEAT)) chosen.remove(Where.SEAT);
        return chosen;
    }
    private static final double DOWN = 100, FROM = 6, LEFT_AT = 0.5, LATE_AT = 1;
    private static final int STOOD_STILL = Integer.getInteger("beyondthecosmos.smoke.stoodstill", 600), STILL_FIRST = 10, STILL_AGAIN = 24;
    private static final int PAUSE_AT = 12;
    private static final int BACK = 100;
    private static final double NEAR = 1.5;
    private static final int HELD_UP = 1_500;
    private static final int ADRIFT = 40;
    private static final double MOVED = 30;
    private static final int SHOWN = 40;

    private static int index, step, ticks, thereSince, aboardFor, pausedAt;
    private static BlockPos origin;
    private static volatile UUID craft;
    private static volatile Vector3d spot;
    private static final List<String> PROBLEMS = new ArrayList<>(), REPORT = new ArrayList<>();
    private static PrintWriter trace;
    private static long opened, lastFrame, longestFrame;
    private static int arrivedAt, firstThere, inRow;
    private static double farthest;
    private static String left = "", came = "";
    private static volatile boolean watching, quitNow, falling;
    private static volatile String hurt = "", serverSays, setUpFailure;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (trace == null) begin(game);
        CosmosClientSmoke.require(setUpFailure == null, "Quitting aboard, setting up: " + setUpFailure);
        if (index >= CASES.size()) {
            REPORT.forEach(System.out::println);
            PROBLEMS.forEach(problem -> System.out.println("COSMOS_SMOKE: quitaboard PROBLEM: " + problem));
            CosmosClientSmoke.require(PROBLEMS.isEmpty(), "Leaving the game aboard a ship must keep the player in it: " + String.join("; ", PROBLEMS));
            return true;
        }
        Where where = CASES.get(index);
        long now = System.nanoTime();
        if (where == Where.OLD_SAVE && step < 2) {
            step = 2;
            ticks = 1;
            craft = null;
            hurt = "";
            left = "saved by " + (OLD_SAVES.get(index).equals(leftWorld) ? "this test" + (warpedAt > 0 ? " under " + TimeWarp.rails(warpedAt) + " times warp" : "") : "hand") + " in \"" + OLD_SAVES.get(index) + "\"";
            keptOff = 0;
            opened = now;
        }
        switch (step) {
            case 0 -> { if (aboard(game, where)) next(); }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> settle(player, where));
                if (where.floats()) floating(game);
                if (where == Where.STAGE && ticks == 5) { CosmosClientSmoke.server(QuitAboardSmoke::crafts); roundEach(game); }
                if (where.stutters() && (ticks == STILL_FIRST || ticks == STILL_AGAIN)) standStill();
                if (where.floats() && !where.stutters()) {
                    if (ticks == PAUSE_AT) { CosmosClientSmoke.mayPause = true; game.pauseGame(false); }
                    if (ticks == PAUSE_AT + 10) { game.setScreen(null); CosmosClientSmoke.mayPause = false; }
                }
                if (pausedAt == 0 && (where.comesHome() ? quitNow : ticks == 40)) {
                    var sub = clientCraft(game);
                    if (sub == null) {
                        PROBLEMS.add(name(where) + ": the ship was gone from the player's game before they left it");
                        game.options.keyJump.setDown(false);
                        falling = false;
                        step = 4;
                        ticks = 0;
                        return false;
                    }
                    spot = feet(game.player, sub.logicalPose());
                    left = String.format(Locale.ROOT, "left in %s at %.0f %.0f %.0f%s", world(game.level.dimension()), game.player.getX(), game.player.getY(), game.player.getZ(),
                            game.player.isPassenger() ? ", seated" : where.floats() || where == Where.FLY ? String.format(Locale.ROOT, ", %.1f blocks off the ship", off(sub, spot)) : "");
                    if (where == Where.JUMP) {
                        double moved = stoodAt == null ? Double.NaN : spot.distance(stoodAt.x, stoodAt.y, stoodAt.z);
                        left += String.format(Locale.ROOT, ", %.2f from where its deck let go of them", moved);
                        if (!(moved < 0.5)) PROBLEMS.add(name(where) + String.format(Locale.ROOT, ": the ship kept them %.2f blocks from where they stood on it", moved));
                    }
                    pausedAt = ticks;
                    game.options.keyJump.setDown(false);
                    CosmosClientSmoke.mayPause = true;
                    game.pauseGame(false);
                }
                CosmosClientSmoke.require(ticks < 600, "The ship never came to where the game is left (" + name(where) + ")");
                if (pausedAt > 0 && ticks == pausedAt + 20) saveAndQuit(game);
            }
            case 2 -> {
                CosmosClientSmoke.require(now - opened < 120_000_000_000L, "The title screen never came after Save and Quit");
                if (ticks > 10 && game.screen instanceof TitleScreen && game.getOverlay() == null) {
                    next();
                    CosmosClientSmoke.mayPause = false;
                    opened = lastFrame = now;
                    longestFrame = 0;
                    arrivedAt = firstThere = inRow = adriftAt = 0;
                    wordHeld = false;
                    farthest = adrift = 0;
                    came = "never came into the world again";
                    serverSays = null;
                    watching = true;
                    line("==== " + name(where) + " opened again");
                    game.createWorldOpenFlows().openWorld(where == Where.OLD_SAVE ? copyOf(game, OLD_SAVES.get(index)) : CosmosClientSmoke.world(), () -> game.setScreen(new TitleScreen()));
                }
            }
            case 3 -> {
                if (watch(game, where) || now - opened > 90_000_000_000L) {
                    watching = falling = false;
                    game.options.keyUp.setDown(false);
                    judge(where);
                    next();
                }
            }
            case 4 -> {
                if (where == Where.OLD_SAVE) {
                    if (index == CASES.size() - 1) { index++; return false; }
                    if (ticks == 1) {
                        warpedAt = warped = leavingAt = 0;
                        if (WARP > 0) TimeWarpClient.ask(1, WARP);
                    }
                    if (WARP > 0 && leavingAt == 0 && TimeWarpClient.state().rails() > 0) { warped++; warpedAt = TimeWarpClient.state().rails(); }
                    CosmosClientSmoke.require(ticks < 400, "On-rails warp never ran in \"" + OLD_SAVES.get(index) + "\": " + TimeWarpClient.state());
                    if (leavingAt == 0 && warped >= (WARP > 0 ? 20 : 0)) {
                        var sub = clientCraft(game);
                        CosmosClientSmoke.require(sub != null, "The ship must be in the player's game as they leave it (" + left + ")");
                        leftSpot = feet(game.player, sub.logicalPose());
                        leftWorld = OLD_SAVES.get(index) + "-opened";
                        leavingAt = ticks;
                        CosmosClientSmoke.mayPause = true;
                        game.pauseGame(false);
                    }
                    if (leavingAt > 0 && ticks == leavingAt + 20) { saveAndQuit(game); index++; step = ticks = 0; }
                    return false;
                }
                if (ticks == 1) {
                    if (game.player.isDeadOrDying()) { game.player.respawn(); game.setScreen(null); }
                    thereSince = 0;
                }
                if (ticks == 20) CosmosClientSmoke.server(QuitAboardSmoke::clearAway);
                if (ticks > 25 && thereSince == 0 && CosmosClientSmoke.ready(Level.OVERWORLD)) thereSince = ticks;
                CosmosClientSmoke.require(ticks < 900, "The player never got back to Earth after " + name(where));
                if (thereSince > 0 && ticks > thereSince + 40) { index++; step = ticks = 0; }
            }
            default -> { }
        }
        return false;
    }
    private static void next() { step++; ticks = 0; }
    private static String copyOf(Minecraft game, String world) {
        var saves = game.gameDirectory.toPath().resolve("saves");
        var from = saves.resolve(world);
        var to = saves.resolve(world + "-opened");
        try {
            FileUtils.deleteDirectory(to.toFile());
            FileUtils.copyDirectory(from.toFile(), to.toFile());
        } catch (IOException e) { throw new AssertionError("COSMOS_SMOKE: no copy of the world " + from, e); }
        return to.getFileName().toString();
    }
    private static Vector3d feet(Player player, Pose3dc pose) {
        return player.isPassenger() ? pose.transformPositionInverse(new Vector3d(player.getX(), player.getY(), player.getZ())) : CabinEyes.feet(player, pose);
    }
    private static String name(Where where) { return where.name().toLowerCase(Locale.ROOT); }

    private static void begin(Minecraft game) {
        NeoForge.EVENT_BUS.addListener(QuitAboardSmoke::serverTicked);
        NeoForge.EVENT_BUS.addListener(QuitAboardSmoke::hurt);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> {
            if (!watching || !CASES.get(index).heldUp()) return;
            line("C their game held up as it comes in");
            try { Thread.sleep(HELD_UP); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ClientTickEvent.Post event) -> {
            Minecraft now = Minecraft.getInstance();
            if (!watching || wordHeld || CASES.get(index) != Where.WORD || now.player == null) return;
            var sub = clientCraft(now);
            if (sub == null || feet(now.player, sub.logicalPose()).distance(spot) > 4) return;
            wordHeld = true;
            line("C their game stands still " + WORD_STILL + " ms between its first two words of them by the ship");
            long till = System.nanoTime() + WORD_STILL * 1_000_000L;
            now.managedBlock(() -> System.nanoTime() > till);
            line("C and goes on, the ship " + (clientCraft(now) == null ? "gone from it" : "still in it"));
        });
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre event) -> {
            long now = System.nanoTime();
            if (watching && arrivedAt > 0) longestFrame = Math.max(longestFrame, (now - lastFrame) / 1_000_000);
            lastFrame = now;
        });
        try {
            trace = new PrintWriter(Files.newBufferedWriter(game.gameDirectory.toPath().resolve("quitaboard-trace.txt")), true);
        } catch (IOException e) { throw new AssertionError("COSMOS_SMOKE: no trace file", e); }
        opened = System.nanoTime();
    }
    private static final int WORD_STILL = 400;
    private static boolean wordHeld;
    private static synchronized void line(String text) {
        trace.println(String.format(Locale.ROOT, "%9.1f ", (System.nanoTime() - opened) / 1e6) + text);
    }
    private static String world(ResourceKey<Level> world) { return world.location().getPath(); }
    private static String brief(UUID id) { return id == null ? "-" : id.equals(craft) ? "the ship" : id.toString().substring(0, 8); }
    private static ClientSubLevel clientCraft(Minecraft game) {
        var crafts = craft == null || game.level == null ? null : SubLevelContainer.getContainer(game.level);
        return crafts != null && crafts.getSubLevel(craft) instanceof ClientSubLevel sub ? sub : null;
    }

    private static void saveAndQuit(Minecraft game) {
        CosmosClientSmoke.require(game.screen != null, "The game must be paused");
        for (var child : game.screen.children())
            if (child instanceof AbstractButton button && button.getMessage().equals(Component.translatable("menu.returnToMenu"))) {
                next();
                opened = System.nanoTime();
                System.out.println("COSMOS_SMOKE: quitaboard " + name(CASES.get(index)) + ": Save and Quit to Title, " + left);
                button.onPress();
                return;
            }
        CosmosClientSmoke.require(false, "The pause menu must have Save and Quit to Title");
    }

    private static boolean watch(Minecraft game, Where where) {
        var player = game.player;
        if (game.level == null || player == null) return false;
        if (arrivedAt == 0) {
            arrivedAt = ticks;
            came = String.format(Locale.ROOT, "in %s %.1f s after opening it, at %.0f %.0f %.0f", world(game.level.dimension()), (System.nanoTime() - opened) / 1e9,
                    player.getX(), player.getY(), player.getZ());
        }
        var sub = clientCraft(game);
        double from = sub == null ? Double.NaN : feet(player, sub.logicalPose()).distance(spot);
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player);
        line(String.format(Locale.ROOT, "C %d %s: %s, Sable on %s, frozen %s, deck %s (%s), at %.1f %.1f %.1f, health %.1f, screen %s", ticks, world(game.level.dimension()),
                sub == null ? "the ship not in the game" : String.format(Locale.ROOT, "%.2f from their spot", from), brief(on == null ? null : on.getUniqueId()),
                brief(((PlayerFreezeExtension) player).sable$getFrozenToSubLevel()), brief(SableCrew.heldCraft()), SableCrew.why, player.getX(), player.getY(), player.getZ(),
                player.getHealth(), game.screen == null ? "none" : game.screen.getClass().getSimpleName()));
        if (from <= NEAR && game.screen == null) {
            if (firstThere == 0) firstThere = ticks;
            if (!where.comesHome() || game.level.dimension().equals(Level.OVERWORLD)) inRow++;
        } else {
            if (firstThere > 0 && adriftAt == 0 && !Double.isNaN(from)) farthest = Math.max(farthest, from);
            inRow = 0;
        }
        if (inRow == BACK - 20) CosmosClientSmoke.server(QuitAboardSmoke::say);
        if (inRow == BACK - 10) CosmosClientSmoke.captureWithGui("quitaboard-" + (where == Where.OLD_SAVE ? OLD_SAVES.get(index) : name(where)) + ".png");
        if (where.outside() && inRow >= BACK) {
            if (adriftAt == 0) adriftAt = ticks;
            game.options.keyUp.setDown(ticks - adriftAt < 5);
            adrift = Math.max(adrift, Double.isNaN(from) ? Double.POSITIVE_INFINITY : from);
            if (ticks - adriftAt < ADRIFT) return false;
        } else if (adriftAt > 0) {
            game.options.keyUp.setDown(ticks - adriftAt < 5);
            adrift = Math.max(adrift, Double.isNaN(from) ? Double.POSITIVE_INFINITY : from);
            if (ticks - adriftAt < ADRIFT) return false;
            inRow = BACK;
        }
        return inRow >= BACK && serverSays != null;
    }
    private static int adriftAt;
    private static double adrift;

    private static void judge(Where where) {
        String at = name(where) + ": ", says = serverSays;
        if (where.floats() && !(offShip < (where == Where.HOLD ? 2 : 1) * LEFT_BEHIND)) PROBLEMS.add(at + String.format(Locale.ROOT, "the ship had left them behind before the game was left: %.0f blocks", offShip));
        if (where == Where.WORD && !wordHeld) PROBLEMS.add(at + "their game was never held up after its first word: nothing tried");
        if (inRow < BACK) PROBLEMS.add(at + (arrivedAt == 0 ? came : firstThere == 0 ? "the player was never back in the ship (" + came + ")" : "the player did not stay in the ship, " + String.format(Locale.ROOT, "%.1f blocks off their spot", farthest)));
        else if (says != null && !says.startsWith("aboard")) PROBLEMS.add(at + "the server must have the player aboard too: " + says);
        if (firstThere > 0 && firstThere - arrivedAt > SHOWN) PROBLEMS.add(at + "the loading screen stayed up " + (firstThere - arrivedAt) + " ticks");
        if (keptOff > NEAR) PROBLEMS.add(at + left + String.format(Locale.ROOT, ": the spot kept is %.1f blocks from where they stood", keptOff));
        if (adriftAt > 0 && adrift > MOVED) PROBLEMS.add(at + String.format(Locale.ROOT, "once they moved, the ship left the player %.0f blocks behind", adrift));
        if (!hurt.isEmpty()) PROBLEMS.add(at + "the player was hurt:" + hurt);
        if (longestFrame > 10_000) PROBLEMS.add(at + "the player's game stood still " + longestFrame + " ms");
        REPORT.add(String.format(Locale.ROOT, "COSMOS_SMOKE: quitaboard %s: %s; %s; %s; the longest frame %d ms; the server: %s; hurt:%s", name(where), left, came,
                (firstThere == 0 ? "NEVER back in the ship" : String.format(Locale.ROOT, "back at their spot in the ship after %d ticks, then at most %.2f blocks off it", firstThere - arrivedAt, farthest))
                        + (adriftAt == 0 ? "" : String.format(Locale.ROOT, "; %.1f blocks from it %d ticks after moving off", adrift, ADRIFT)),
                longestFrame, says, hurt.isEmpty() ? " no" : hurt));
        System.out.println(REPORT.getLast());
    }
    private static void say(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player);
        boolean aboard = on != null && on.getUniqueId().equals(craft) || craft != null && craft.equals(DeckSpot.craft(player));
        double from = crafts != null && crafts.getSubLevel(craft) instanceof ServerSubLevel sub
                ? feet(player, sub.logicalPose()).distance(spot) : Double.NaN;
        serverSays = String.format(Locale.ROOT, "%s in %s, %.2f from their spot, health %.1f", aboard ? "aboard" : "NOT aboard", world(level.dimension()), from, player.getHealth());
    }

    private static boolean aboard(Minecraft game, Where where) {
        if (ticks == 1) { thereSince = aboardFor = pausedAt = 0; quitNow = falling = false; hurt = ""; craft = null; stoodAt = null; }
        return switch (where) {
            case ORBIT, SLOW, SUIT, EVA, WORD, HOLD, STUTTER, STAGE, JUMP, FLY, SEAT -> inOrbit(game, where);
            case MOON -> onTheGround(game, CelestialBodies.MOON_DIMENSION);
            case EARTH -> onTheGround(game, Level.OVERWORLD);
            case HOME, LATE -> comingHome(game);
            case OLD_SAVE -> true;
        };
    }

    private static boolean inOrbit(Minecraft game, Where where) {
        if (thereSince == 0) {
            if (RescaleSmoke.deckInOrbit(game, ticks)) {
                thereSince = ticks;
                craft = RescaleSmoke.craft();
                if (where == Where.SEAT) CosmosClientSmoke.server(QuitAboardSmoke::sitDown);
                if (where.suited() || where == Where.JUMP) CosmosClientSmoke.server(player -> { player.setGameMode(GameType.SURVIVAL); suit(player, where.suited()); });
                if (where == Where.FLY) CosmosClientSmoke.server(player -> { player.getAbilities().flying = true; player.onUpdateAbilities(); });
            }
            return false;
        }
        int since = ticks - thereSince;
        CosmosClientSmoke.require(since < 200, "The player was never as wanted by the deck in orbit (" + name(where) + "): " + SableCrew.why);
        if (where == Where.STAGE && since == 2) CosmosClientSmoke.server(QuitAboardSmoke::addStage);
        if (where == Where.STAGE && since == 12) CosmosClientSmoke.server(player -> { for (BlockPos at : new BlockPos[]{ jointEnd, joint }) player.serverLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState()); });
        if (where == Where.STAGE && (since == 11 || since == 17 || since == 36)) CosmosClientSmoke.server(QuitAboardSmoke::crafts);
        if (where.outside()) game.options.keyJump.setDown(where == Where.HOLD ? since >= 20 && since < 40 : since == 20 || since >= 30 && since < 40);
        if (where == Where.HOLD) held(game, since);
        if (where == Where.JUMP) {
            if (since == 20) stoodAt = SableCrew.heldSpot();
            game.options.keyJump.setDown(since >= 20);
        }
        boolean so = switch (where) {
            case SEAT -> game.player.isPassenger();
            case SUIT -> Suit.sealed(game.player) && SableCrew.heldCraft() != null;
            case EVA, WORD, HOLD, STUTTER, STAGE -> SableCrew.heldCraft() == null && craft.equals(SableEva.keptBy(game.player));
            case JUMP -> since > 20 && SableCrew.heldCraft() == null;
            case FLY -> since > 10 && game.player.getAbilities().flying && SableCrew.heldCraft() == null;
            default -> true;
        };
        if (where.floats() || where == Where.FLY) {
            var sub = clientCraft(game);
            line(String.format(Locale.ROOT, "C off the deck, %d: jump %s, the deck %s (%s) at %s, floating by %s, at %s going %s; the pack %s, %s, flying %s, taken up %d kept on %d; at %s of the ship, turned %s", since,
                    game.options.keyJump.isDown(), brief(SableCrew.heldCraft()), SableCrew.why, SableCrew.heldSpot(), brief(SableEva.keptBy(game.player)), SableEva.keptSpot(game.player), SableEva.past(),
                    Suit.pack(game.player), game.player.getPose(), game.player.getAbilities().flying, SableEva.takenUp, SableEva.keptOn,
                    sub == null ? null : feet(game.player, sub.logicalPose()), sub == null ? null : sub.logicalPose().orientation()));
        }
        aboardFor = so ? aboardFor + 1 : 0;
        return aboardFor > 20;
    }
    private static void held(Minecraft game, int since) {
        if (since == 20) {
            stoodAt = SableCrew.heldSpot();
            tookBack = 0;
            tooFast = 0;
            double time = game.level.getGameTime();
            Vec3 away = CelestialBodies.EARTH.frameOver(SpaceFrame.toTrue(game.player.position(), time), time).up(), head = SuitFlight.above();
            CosmosClientSmoke.require(SuitFlight.level() >= 1, "This low over Earth its surface frame must hold wholly: " + SuitFlight.level());
            if (head.dot(away) < 0.999) PROBLEMS.add(String.format(Locale.ROOT, "hold: their head points %.0f degrees off the way up over Earth", Math.toDegrees(Math.acos(head.dot(away)))));
        }
        if (since < 22) return;
        if (SableCrew.heldCraft() != null) tookBack++;
        Vec3 past = SableEva.past();
        double most = SpaceCarry.PUSH_OFF + Suit.spaceThrust() * (Math.min(since, 40) - 19) + 0.005;
        if (past != null) tooFast = Math.max(tooFast, past.length() - most);
        if (aboardFor < 20) return;
        Vec3 spot = SableEva.keptSpot(game.player);
        double up = spot == null || stoodAt == null ? Double.NaN : spot.y - stoodAt.y;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: quitaboard hold: %.2f blocks off the floor, going %.3f blocks a tick past the ship (%.3f at the most), taken back %d ticks",
                up, past == null ? Double.NaN : past.length(), most, tookBack));
        if (tookBack > 0) PROBLEMS.add("hold: the deck took them back with the key still down");
        if (tooFast > 0) PROBLEMS.add(String.format(Locale.ROOT, "hold: they went past the ship %.3f blocks a tick faster than their push and their pack", tooFast));
        if (!(up > 1)) PROBLEMS.add(String.format(Locale.ROOT, "hold: they never got off the floor: %.2f blocks", up));
    }
    private static int tookBack;
    private static double tooFast;
    private static void roundEach(Minecraft game) {
        var ship = clientCraft(game);
        if (ship == null || !(SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts)) { PROBLEMS.add("stage: no ship to ask about"); return; }
        ClientSubLevel stage = null;
        for (var any : crafts.getAllSubLevels())
            if (any != ship && any.logicalPose().position().distance(ship.logicalPose().position()) < 200) stage = any;
        if (stage == null) { PROBLEMS.add("stage: no stage behind the ship"); return; }
        Vec3 inShip = ship.logicalPose().transformPosition(ship.getPlot().getBoundingBox().toAABB().getCenter());
        Vec3 inStage = stage.logicalPose().transformPosition(stage.getPlot().getBoundingBox().toAABB().getCenter());
        boolean both = ship.boundingBox().toMojang().contains(inStage) || stage.boundingBox().toMojang().contains(inShip);
        boolean right = SableCrew.around(crafts, inShip) == ship && SableCrew.around(crafts, inStage) == stage;
        System.out.println("COSMOS_SMOKE: quitaboard stage: one's box in the world holds the other: " + both + "; each found round its own middle: " + right);
        if (!both) PROBLEMS.add("stage: neither's box in the world held the other: nothing tried");
        if (!right) PROBLEMS.add("stage: the ship and its stage are taken for one another");
    }
    private static void floating(Minecraft game) {
        var sub = clientCraft(game);
        var player = game.player;
        Vector3d at = new Vector3d(player.getX(), player.getY(), player.getZ());
        offShip = sub == null ? Double.NaN : off(sub, feet(player, sub.logicalPose()));
        line(String.format(Locale.ROOT, "C floating, %d: %.1f off the ship (%s of its middle), kept by %s at %s going past at %s, taken up %d kept on %d, Sable on %s; the ship's move %s, the deck %s (%s)", ticks, offShip,
                sub == null ? null : new Vector3d(at).sub(sub.logicalPose().position()), brief(SableEva.keptBy(player)), SableEva.keptSpot(player), SableEva.past(), SableEva.takenUp, SableEva.keptOn,
                brief(SableCompanion.INSTANCE.getTrackingSubLevel(player) == null ? null : SableCompanion.INSTANCE.getTrackingSubLevel(player).getUniqueId()),
                sub == null ? null : new Vector3d(sub.logicalPose().position()).sub(sub.lastPose().position()).length(), brief(SableCrew.heldCraft()), SableCrew.why));
    }
    private static double off(ClientSubLevel ship, Vector3d spot) {
        return Math.sqrt(ship.getPlot().getBoundingBox().toAABB().distanceToSqr(new Vec3(spot.x, spot.y, spot.z)));
    }
    private static Vec3 stoodAt;
    private static double offShip;
    private static final double LEFT_BEHIND = 10;
    private static void standStill() {
        line("C their game stands still");
        try { Thread.sleep(STOOD_STILL); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
    private static void suit(ServerPlayer player, boolean on) {
        player.setItemSlot(EquipmentSlot.HEAD, on ? new ItemStack(SuitContent.HELMET.get()) : ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.CHEST, on ? new ItemStack(SuitContent.TORSO.get()) : ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.LEGS, on ? new ItemStack(SuitContent.LEGS.get()) : ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.FEET, on ? new ItemStack(SuitContent.BOOTS.get()) : ItemStack.EMPTY);
    }
    private static void addStage(ServerPlayer player) {
        var level = player.serverLevel();
        var sub = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(craft);
        var blocks = sub.getPlot().getBoundingBox();
        Vector3d back = sub.logicalPose().orientation().transformInverse(RigidBodyHandle.of(sub).getLinearVelocity(new Vector3d()).negate());
        Direction behind = Math.abs(back.x) > Math.abs(back.z) ? back.x > 0 ? Direction.EAST : Direction.WEST : back.z > 0 ? Direction.SOUTH : Direction.NORTH;
        BlockPos middle = new BlockPos(blocks.minX() + 2, blocks.minY(), blocks.minZ() + 2), wall = middle.relative(behind, 5);
        joint = middle.relative(behind, 3);
        jointEnd = middle.relative(behind, 4);
        for (int side = -3; side <= 3; side++) for (int up = -1; up <= 1; up++)
            level.setBlockAndUpdate(wall.relative(behind.getClockWise(), side).above(up), Blocks.OAK_PLANKS.defaultBlockState());
        for (BlockPos at : new BlockPos[]{ joint, jointEnd }) level.setBlockAndUpdate(at, Blocks.OAK_PLANKS.defaultBlockState());
        line("S a stage on the ship, " + behind + " of its deck; what is behind it in its own blocks: " + back);
    }
    private static void crafts(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        var ship = crafts.getSubLevel(craft);
        for (var any : crafts.getAllSubLevels()) line("S crafts: " + brief(any.getUniqueId()) + " " + any.getPlot().getBoundingBox() + ", "
                + (ship == null ? "no ship" : any.logicalPose().position().distance(ship.logicalPose().position()) + " from the ship"));
    }
    private static BlockPos joint, jointEnd;
    private static void sitDown(ServerPlayer player) {
        var level = player.serverLevel();
        var sub = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(craft);
        var blocks = sub.getPlot().getBoundingBox();
        BlockPos seat = new BlockPos(blocks.minX() + 3, blocks.minY() + 1, blocks.minZ() + 3);
        level.setBlockAndUpdate(seat, BuiltInRegistries.BLOCK.get(SEAT).defaultBlockState());
        try {
            Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
                    .getMethod("sitDown", Level.class, BlockPos.class, Entity.class).invoke(null, level, seat, player);
        } catch (ReflectiveOperationException e) { setUpFailure = "could not sit the player in the seat: " + e; }
    }

    private static boolean onTheGround(Minecraft game, ResourceKey<Level> dimension) {
        if (ticks == 1) CosmosClientSmoke.server(player -> {
            if (dimension.equals(Level.OVERWORLD)) {
                var spawn = player.server.overworld().getSharedSpawnPos();
                player.teleportTo(player.server.overworld(), spawn.getX() + 0.5, spawn.getY() + 20, spawn.getZ() + 0.5, 0, 0);
                return;
            }
            player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2).withSuppressedOutput(), "cosmos tp moon");
        });
        if (thereSince == 0 && ticks > 10 && CosmosClientSmoke.ready(dimension)) thereSince = ticks;
        CosmosClientSmoke.require(ticks < 900, "The player never got to " + dimension.location());
        if (thereSince == 0) return false;
        if (ticks == thereSince + 60) CosmosClientSmoke.server(QuitAboardSmoke::buildOnTheGround);
        if (ticks == thereSince + 75) CosmosClientSmoke.server(player -> board(player, true));
        CosmosClientSmoke.require(ticks < thereSince + 400, "The player never stood in the cabin on " + dimension.location());
        var on = SableCompanion.INSTANCE.getTrackingSubLevel(game.player);
        aboardFor = ticks > thereSince + 80 && craft != null && on != null && on.getUniqueId().equals(craft) && game.player.onGround() ? aboardFor + 1 : 0;
        return aboardFor > 60;
    }
    private static void buildOnTheGround(ServerPlayer player) {
        var level = player.serverLevel();
        int best = Integer.MAX_VALUE;
        for (int dx = -40; dx <= 40; dx += 2) for (int dz = -40; dz <= 40; dz += 2) {
            int x = player.getBlockX() + dx, z = player.getBlockZ() + dz, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            boolean dry = true;
            for (int i = 0; i < 5; i++) for (int k = 0; k < 5; k++) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + i, z + k);
                low = Math.min(low, top);
                high = Math.max(high, top);
                dry &= level.getFluidState(new BlockPos(x + i, top - 1, z + k)).isEmpty();
            }
            if (!dry || high - low >= best) continue;
            best = high - low;
            origin = new BlockPos(x, high + 1, z);
        }
        if (best == Integer.MAX_VALUE) { setUpFailure = "no dry ground near " + player.position(); return; }
        cabin(player);
    }
    private static void cabin(ServerPlayer player) {
        var level = player.serverLevel();
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            level.setBlockAndUpdate(origin.offset(x, 0, z), Blocks.IRON_BLOCK.defaultBlockState());
            for (int y = 1; y <= 3; y++) if (x == 0 || z == 0 || x == 4 || z == 4) level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.GLASS.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(x, 4, z), Blocks.IRON_BLOCK.defaultBlockState());
        }
        HomecomingSmoke.assemble(player, origin, origin.offset(4, 4, 4));
    }
    private static void board(ServerPlayer player, boolean find) {
        var level = player.serverLevel();
        var sub = find ? HomecomingSmoke.near(level, Vec3.atLowerCornerOf(origin).add(2.5, 2.5, 2.5)) : (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(craft);
        if (sub == null) { setUpFailure = "the cabin must have become a craft"; return; }
        craft = sub.getUniqueId();
        Vector3d floor = floor(sub);
        Vector3d at = sub.logicalPose().transformPosition(new Vector3d(floor).add(0, 0.05, 0));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.connection.teleport(at.x, at.y, at.z, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        if (!find) CraftTracking.send(player, sub);
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, floor);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, floor)));
    }
    private static Vector3d floor(ServerSubLevel sub) {
        var blocks = sub.getPlot().getBoundingBox();
        return new Vector3d(blocks.minX() + 2.5, blocks.minY() + 1.0, blocks.minZ() + 2.5);
    }

    private static boolean comingHome(Minecraft game) {
        if (ticks == 1) CosmosClientSmoke.server(player -> {
            double out = Math.max(60_000, 1.7 * (CelestialBodies.EARTH.halfSize() + Atmosphere.top(Atmosphere.EARTH)));
            player.teleportTo(player.server.getLevel(CelestialBodies.SPACE), 7000.5, 1000.01, -out - 0.5, Set.of(), 0, 0);
            player.setDeltaMovement(Vec3.ZERO);
        });
        if (thereSince == 0 && ticks > 10 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) thereSince = ticks;
        CosmosClientSmoke.require(ticks < 900, "The player never got out to space");
        if (thereSince == 0) return false;
        if (ticks == thereSince + 40) CosmosClientSmoke.server(player -> { origin = BlockPos.containing(player.position()).offset(-2, -1, -2); cabin(player); });
        if (ticks == thereSince + 50) CosmosClientSmoke.server(QuitAboardSmoke::moveOut);
        if (ticks == thereSince + 56) CosmosClientSmoke.server(player -> board(player, false));
        CosmosClientSmoke.require(ticks < thereSince + 400, "The cabin never became a craft over Earth with the player in it");
        aboardFor = ticks > thereSince + 60 && craft != null && SableCrew.aboard(game.player) ? aboardFor + 1 : 0;
        return aboardFor > 20;
    }
    private static final Vec3 GROUND = new Vec3(23_500, 0, 17_000);
    private static void moveOut(ServerPlayer player) {
        var level = player.serverLevel();
        var sub = HomecomingSmoke.near(level, Vec3.atLowerCornerOf(origin).add(2.5, 2.5, 2.5));
        if (sub == null) { setUpFailure = "the cabin must have become a craft in space"; return; }
        craft = sub.getUniqueId();
        CraftTracking.leaving(player, level, true);
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        var moved = HomecomingSmoke.put(sub, GROUND, new Vec3(0, DOWN * FROM, 0), level.getGameTime());
        Vector3d at = moved.transformPosition(floor(sub).add(0, 0.05, 0));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.connection.teleport(at.x, at.y, at.z, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static void settle(ServerPlayer player, Where where) {
        if (where != Where.FLY) player.setGameMode(GameType.SURVIVAL);
        player.setHealth(player.getMaxHealth());
        player.fallDistance = 0;
        if (where != Where.EARTH) SubLevelTrackingPointSavedData.getOrLoad(player.server.overworld())
                .setTrackingPoint(player.getUUID(), new TrackingPoint(false, null, null, new Vector3d(503.54, 5818.72, -369.47), null));
        if (where.comesHome()) {
            HomecomingSmoke.push(player.serverLevel(), craft, 20, DOWN);
            falling = true;
        }
    }

    private static void serverTicked(ServerTickEvent.Post event) {
        if (!falling && !watching) return;
        var server = event.getServer();
        if (watching && craft == null && opensOldSaves()) kept(server);
        for (var level : server.getAllLevels()) {
            var crafts = craft == null ? null : SubLevelContainer.getContainer(level);
            if (crafts == null || !(crafts.getSubLevel(craft) instanceof ServerSubLevel sub)) continue;
            var handle = RigidBodyHandle.of(sub);
            if (falling && handle != null && handle.isValid()) handle.addLinearAndAngularVelocity(new Vector3d(), handle.getAngularVelocity(new Vector3d()).negate());
            var at = sub.logicalPose().position();
            Vec3 local = new Vec3(at.x(), at.y(), at.z());
            double over = Double.NaN;
            if (level.dimension().equals(CelestialBodies.SPACE)) {
                double time = level.getGameTime();
                over = CelestialBodies.EARTH.distanceToSurface(SpaceFrame.toTrue(local, time), time) - CelestialBodies.EARTH.entryClearance();
                if (falling && over < DOWN * (CASES.get(index) == Where.LATE ? LATE_AT : LEFT_AT)) quitNow = true;
            }
            if (!watching) continue;
            var players = server.getPlayerList().getPlayers();
            var player = players.isEmpty() ? null : players.getFirst();
            var on = player == null ? null : SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player);
            line(String.format(Locale.ROOT, "S %d: the ship in %s at %.0f %.0f %.0f%s; the player %s", server.getTickCount(), world(level.dimension()), local.x, local.y, local.z,
                    Double.isNaN(over) ? "" : String.format(Locale.ROOT, " (%.0f over Earth's edge)", over),
                    player == null ? "not here yet" : player.level() != level ? "in " + world(player.level().dimension()) : String.format(Locale.ROOT, "%.1f from it, Sable on %s, frozen %s, kept on %s, deck told %s",
                            player.position().distanceTo(local), brief(on == null ? null : on.getUniqueId()), brief(((PlayerFreezeExtension) player).sable$getFrozenToSubLevel()),
                            brief(CrewSetDown.craft(player)), brief(DeckSpot.craft(player)))));
        }
    }

    private static void kept(MinecraftServer server) {
        var players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        for (var level : server.getAllLevels()) {
            var place = SubLevelTrackingPointSavedData.getOrLoad(level).getTrackingPoint(players.getFirst().getUUID());
            if (place == null || !place.inSubLevel() || place.subLevelID() == null) continue;
            spot = new Vector3d(place.point());
            craft = place.subLevelID();
            if (OLD_SAVES.get(index).equals(leftWorld)) keptOff = spot.distance(leftSpot);
            line("S the save has them aboard " + craft + " in " + world(level.dimension()) + ", at " + spot + ", " + keptOff + " from where they stood as this test left it");
            return;
        }
        setUpFailure = "the save has the player aboard no ship";
    }

    private static void hurt(LivingIncomingDamageEvent event) {
        if (!watching || !(event.getEntity() instanceof ServerPlayer)) return;
        String said = String.format(Locale.ROOT, " %.1f half hearts (%s)", event.getAmount(), event.getSource().getMsgId());
        if (hurt.length() < 200) hurt += said;
        line("!!!! hurt:" + said);
        event.setCanceled(true);
    }

    private static void clearAway(ServerPlayer player) {
        player.setGameMode(GameType.CREATIVE);
        suit(player, false);
        player.stopRiding();
        for (var level : player.server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts != null && craft != null && crafts.getSubLevel(craft) instanceof ServerSubLevel sub) {
                for (var any : new ArrayList<>(crafts.getAllSubLevels()))
                    if (any != sub && any.logicalPose().position().distance(sub.logicalPose().position()) < 200) crafts.removeSubLevel(any, SubLevelRemovalReason.REMOVED);
                crafts.removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
            }
        }
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.fallDistance = 0;
        player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private QuitAboardSmoke() {}
}
