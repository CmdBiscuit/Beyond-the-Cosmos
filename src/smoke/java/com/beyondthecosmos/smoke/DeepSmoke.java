package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.AheadChunks;
import com.beyondthecosmos.client.space.SpaceShiftClient;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableShift;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceShift;
import com.beyondthecosmos.space.SpaceSlots;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.space.sable.CraftShift;
import com.beyondthecosmos.space.sable.CraftTracking;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.io.File;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
final class DeepSmoke {
    private static final int BEFORE = 20, AFTER = 45;
    private static final double MOST_MORE = 0.01, LONGEST_FRAME_MS = 100, FARTHEST_CRAFT = 8;
    private static final String ONLY = System.getProperty("beyondthecosmos.smoke.only", "");
    private static final boolean PLANET = ONLY.startsWith("planet");
    private static final boolean SLANT = "deep-slant".equals(ONLY), FAST = SLANT || "deep-fast".equals(ONLY) || "planet-fast".equals(ONLY) || "planet-slip".equals(ONLY);
    private static final boolean SLIP = "planet-slip".equals(ONLY);
    private static final boolean DECK = ONLY.startsWith("planet-deck");
    private static final double SLOW = 100;
    private static final CelestialBody WORLD = !PLANET ? CelestialBodies.EARTH
            : ONLY.contains("-mercury") ? CelestialBodies.MERCURY : ONLY.endsWith("-venus") ? CelestialBodies.VENUS
            : ONLY.endsWith("-dione") ? CelestialBodies.DIONE : ONLY.endsWith("-titan") ? CelestialBodies.TITAN
            : ONLY.endsWith("-rhea") ? CelestialBodies.RHEA : ONLY.endsWith("-iapetus") ? CelestialBodies.IAPETUS
            : ONLY.endsWith("-io") ? CelestialBodies.IO : ONLY.endsWith("-ganymede") ? CelestialBodies.GANYMEDE : CelestialBodies.MARS;
    private static final SpaceFrame.Slot HOME = SpaceFrame.of(WORLD);
    private static boolean keptOut = CelestialBodies.planetMoon(WORLD);
    private static int moonIn;
    private static final String NAME = PLANET ? "planet" : "deep";
    private static final double SPEED = FAST ? 5000 : 2500, SLIDE = 20_000;
    private static final int LET_GO = 100;
    private static final double HEIGHT = 1_000.5;

    private static int step, ticks;
    private static long inSpaceAt = -1;
    private static volatile Vec3 way;
    private static volatile double reach;
    private static UUID craft, boarded;
    private static BlockPos deck;
    private static boolean turned;
    private static int printedMoves, secondMoveAt = -1;
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    DeepSpace.paused = true;
                    DeepSpace.SLIDE = DECK ? 800_000 : SLIDE;
                    DeepSpace.letGoAfter = LET_GO;
                    if (DECK) CosmosClientSmoke.server(DeepSmoke::fastest);
                    if (SLIP) DeckSpot.slipAfterMove = 20;
                }
                if (ticks == (DECK ? 30 : 1)) CosmosClientSmoke.server(DeepSmoke::goOut);
                if (inSpaceAt < 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) inSpaceAt = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (inSpaceAt > 0 && ticks > inSpaceAt + 60) next(FAST || DECK ? 4 : 1);
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> place(player, reach * 1.05));
                if (film(game, ticks, "walk-out", false, 1)) {
                    expect("walk-out", List.of("deep"));
                    next(2);
                }
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> place(player, reach * 0.96));
                if (film(game, ticks, "walk-in", false, 1)) {
                    expect("walk-in", List.of("home"));
                    next(3);
                }
            }
            case 3 -> {
                DeepSpace.paused = false;
                if (ticks == LET_GO + 80) {
                    var left = SpaceFrame.deepSlots();
                    System.out.println("COSMOS_SMOKE: deep: after the walks, deep slots in use " + left.size());
                    if (!left.isEmpty()) FAILURES.add("the walk's deep slot was not let go: " + left);
                    DeepSpace.paused = true;
                    next(PLANET ? 7 : 4);
                }
            }
            case 7 -> {
                traceRide(game);
                if (ticks == 1) CosmosClientSmoke.server(DeepSmoke::embark);
                if (ticks == 10) CosmosClientSmoke.server(player -> placeShip(player, reach * 1.05));
                if (ticks > 10 && film(game, ticks, "ride-out", false, 1)) {
                    expect("ride-out", List.of("deep"));
                    stillAboard(game, "ride-out");
                    next(8);
                }
            }
            case 8 -> {
                traceRide(game);
                if (ticks == 1) CosmosClientSmoke.server(player -> placeShip(player, reach * 0.96));
                if (ticks > 1 && film(game, ticks, "ride-in", false, 1)) {
                    expect("ride-in", List.of("home"));
                    stillAboard(game, "ride-in");
                    next(9);
                }
            }
            case 9 -> {
                if (ticks == 1) CosmosClientSmoke.server(DeepSmoke::disembark);
                DeepSpace.paused = ticks < 5;
                if (ticks == LET_GO + 80) {
                    var left = SpaceFrame.deepSlots();
                    System.out.println("COSMOS_SMOKE: planet: after the Pathfinder's runs, deep slots in use " + left.size()
                            + ", the Pathfinder moved between slots " + PathfinderEntity.slotMoves + " times, its pilot's reports from before a move let pass "
                            + PathfinderEntity.reportsFromBeforeMoves + ", refused " + PathfinderEntity.refusedMoves
                            + ", chunks sent ahead " + SpaceShift.sentAhead + " and put in " + AheadChunks.slotPlaced);
                    if (!left.isEmpty()) FAILURES.add("the Pathfinder's deep slot was not let go: " + left);
                    if (PathfinderEntity.slotMoves < 2) FAILURES.add("the Pathfinder was moved between slots "
                            + PathfinderEntity.slotMoves + " times, not twice");
                    DeepSpace.paused = true;
                    next(4);
                }
            }
            case 4 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> place(player, DECK ? reach * DeepSpace.OUT - 1_500 : Math.max(reach * 1.005, reach * DeepSpace.OUT - 37_000)));
                if (ticks == 1) CraftShift.mostCameOff = 0;
                if (ticks == 20) CosmosClientSmoke.server(DeepSmoke::build);
                if (ticks == 30) CosmosClientSmoke.server(DeepSmoke::board);
                if (ticks > 30 && ticks % 10 == 0 && aboard(game) && frozen(game) == null && ticks > 70) {
                    craft = boarded;
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    CosmosClientSmoke.server(player -> send(player, way.scale(DECK ? SLOW : SPEED)));
                    next(DECK ? 10 : 5);
                }
                CosmosClientSmoke.require(ticks < 400, "The deck never became a craft with the player on it");
            }
            case 5 -> {
                CosmosClientSmoke.require(game.player != null && game.level != null, "The player's game lost its world during the craft run (dropped by the server)");
                int moves = Film.on ? Film.moves() : 0;
                if (moves > printedMoves) {
                    printedMoves = moves;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep craft: move %d taken up; in the game so far %d late places moved, %d early places held "
                                    + "in the old slot (%d moves reckoned from the craft's course alone, %d held their time out, the worst reckoning %.1f blocks off)",
                            moves, SableShift.lateMoved, SableShift.earlyHeld,
                            SableShift.earlyReckoned, SableShift.earlyTimedOut,
                            SableShift.earlyWorstMiss));
                }
                if (moves >= 2 && secondMoveAt < 0) secondMoveAt = ticks;
                if (!turned && moves >= 2 && ticks - secondMoveAt >= 40) {
                    turned = true;
                    Film.turnedAt = Film.frames.size();
                    CosmosClientSmoke.server(player -> send(player, way.scale(-SPEED)));
                    System.out.println("COSMOS_SMOKE: " + NAME + " craft: turned round at frame " + Film.turnedAt);
                }
                if (ticks % 40 == 0) {
                    var on = SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts ? crafts.getSubLevel(craft) : null;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep craft: tick %d, moves %d, slot %s, the craft in the game %s, the player at %s",
                            ticks, moves, SpaceFrame.at(game.player.position()).id(), on == null ? "gone" : on.logicalPose().position().toString(), game.player.position()));
                }
                boolean in = moves >= 3 && !Film.frames.isEmpty() && Film.frames.get(Film.frames.size() - 1).slot().equals(HOME.id());
                onDeck(game);
                if (film(game, ticks, "craft", true, in ? moves : Integer.MAX_VALUE)) {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: " + NAME + " craft: through the run the player off the deck on %d ticks (%d of them in the 60 after a move was taken up), at most %.2f blocks from the craft's middle", deckOff, deckOffAfter, deckFarthest));
                    System.out.println("COSMOS_SMOKE: " + NAME + " craft: kept in the player's game after a move alone (out of Sable's range, no deck's word, carried by nothing) on "
                            + CraftTracking.keptAfterMove + " looks" + (SLIP ? ", the deck's word taken as unsaid for 20 ticks from each move" : ""));
                    if (SLIP && CraftTracking.keptAfterMove == 0)
                        FAILURES.add("with the deck's word taken as unsaid after each move, nothing needed keeping the craft in the player's game: the run tried nothing");
                    double cameOff = CraftShift.mostCameOff;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: " + NAME + " craft: at most %.1f blocks from where its way across was planned to bring it at a move", cameOff));
                    if (cameOff > 32) FAILURES.add(String.format(Locale.ROOT, "a move brought the craft %.1f blocks from where its way across was planned to bring it (more than 32)", cameOff));
                    DeckSpot.slipAfterMove = 0;
                    List<String> kinds = new ArrayList<>();
                    for (int k = 0; k < moves; k++) kinds.add(k == moves - 1 ? "home" : "deep");
                    expect("craft", kinds);
                    next(6);
                }
                CosmosClientSmoke.require(ticks < 2400 + (int) (reach * (DeepSpace.OUT - 1) / SPEED * 20), "The craft's moves never came round: " + Film.moves()
                        + " so far, shifts on the server " + SpaceShift.shifts + ", given up " + SpaceShift.givenUp);
            }
            case 10 -> {
                onDeck(game);
                if (film(game, ticks, "deck-out", true, 1)) {
                    expect("deck-out", List.of("deep"));
                    deckJudged("deck-out");
                    next(11);
                }
                CosmosClientSmoke.require(ticks < 2400, "The slow craft was never moved out of " + WORLD.id() + "'s slot: shifts on the server " + SpaceShift.shifts
                        + ", given up " + SpaceShift.givenUp + ", rules asked " + DeepSpace.wanted + " moves");
            }
            case 11 -> {
                onDeck(game);
                if (ticks == 1) { outNow = Double.NaN; CosmosClientSmoke.server(player -> send(player, way.scale(-SPEED))); }
                if (ticks > 1 && ticks % 4 == 0) CosmosClientSmoke.server(DeepSmoke::lookOut);
                if (ticks > 20 && outNow < reach + 2_500) {
                    CosmosClientSmoke.server(player -> send(player, way.scale(-SLOW)));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: planet deck: back %.0f blocks short of where %s's slot takes it up; on the way (the test's own changes of speed) "
                            + "the player off the deck on %d ticks, at most %.2f blocks from the craft's middle", outNow - reach, WORLD.id(), deckOff, deckFarthest));
                    deckOff = 0; deckOffAfter = 0; deckFarthest = 0; deckSince = 0;
                    next(12);
                }
                CosmosClientSmoke.require(ticks < 1200, "The slow craft never came back to where " + WORLD.id() + "'s slot takes it up: " + outNow + " blocks out, of " + reach);
            }
            case 12 -> {
                onDeck(game);
                if (ticks == 1) {
                    keptOut = DeepSpace.keepsDecksOut(WORLD, SpaceFrame.at(game.player.position()), game.level.getGameTime());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: planet deck: %s's slot goes %.2f blocks a tick past the craft's; with the player on its deck the craft is %s",
                            WORLD.id(), SpaceFrame.at(game.player.position()).velocity(game.level.getGameTime()).subtract(HOME.velocity(game.level.getGameTime())).length(),
                            keptOut ? "kept out of it" : "taken in"));
                }
                if (keptOut) {
                    DeepSpace.paused = false;
                    if (ticks == 1) { outNow = Double.NaN; moonIn = 0; CosmosClientSmoke.server(player -> send(player, way.scale(-SPEED))); }
                    if (ticks > 1 && ticks % 4 == 0) CosmosClientSmoke.server(DeepSmoke::lookOut);
                    if (moonIn == 0 && ticks > 20 && outNow < reach - 20_000) {
                        moonIn = ticks;
                        CosmosClientSmoke.server(player -> send(player, way.scale(-SLOW)));
                    }
                    if (moonIn > 0 && ticks == moonIn + 20) { deckOff = 0; deckOffAfter = 0; deckFarthest = 0; deckSince = 0; }
                    if (moonIn > 0 && ticks > moonIn + 120) {
                        String slot = SpaceFrame.at(game.player.position()).id();
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: planet deck-in: %.0f blocks from %s's middle, %.0f inside what its slot keeps, for five seconds: in the slot %s; the player off the deck on %d ticks, at most %.2f blocks from the craft's middle",
                                outNow, WORLD.id(), reach - outNow, slot, deckOff, deckFarthest));
                        if (slot.equals(HOME.id())) FAILURES.add("a craft with the player on its deck was taken into " + WORLD.id() + "'s own slot");
                        if (deckOff > 0) FAILURES.add("by " + WORLD.id() + ", inside what its slot keeps, the player was off the craft's deck on " + deckOff + " ticks");
                        if (deckFarthest > 4) FAILURES.add("by " + WORLD.id() + " the player was " + deckFarthest + " blocks from the craft's middle");
                        deckOff = 0; deckOffAfter = 0; deckFarthest = 0; deckSince = 0;
                        DeepSpace.paused = true;
                        next(6);
                    }
                    CosmosClientSmoke.require(ticks < 1800, "The slow craft never came 20,000 blocks inside what " + WORLD.id() + "'s slot keeps: " + outNow + " blocks out, of " + reach);
                } else
                if (film(game, ticks, "deck-in", true, 1)) {
                    expect("deck-in", List.of("home"));
                    deckJudged("deck-in");
                    next(6);
                }
                CosmosClientSmoke.require(ticks < 2400, "The slow craft was never moved back into " + WORLD.id() + "'s slot: shifts on the server " + SpaceShift.shifts
                        + ", given up " + SpaceShift.givenUp + ", rules asked " + DeepSpace.wanted + " moves");
            }
            case 6 -> {
                DeepSpace.paused = false;
                if (ticks == LET_GO + 80) {
                    var left = SpaceFrame.deepSlots();
                    System.out.println("COSMOS_SMOKE: deep: after the craft, deep slots in use " + left.size());
                    if (!left.isEmpty() && !keptOut) FAILURES.add("the craft's deep slots were not let go: " + left);
                    CosmosClientSmoke.server(DeepSmoke::removeCraft);
                }
                if (ticks > LET_GO + 90) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    DeepSpace.paused = false;
                    DeepSpace.SLIDE = 800_000;
                    DeepSpace.letGoAfter = 1200;
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Deep space: " + String.join("; ", FAILURES));
                    return true;
                }
            }
            default -> throw new AssertionError("COSMOS_SMOKE: deep: no step " + step);
        }
        return false;
    }
    private static void next(int to) { step = to; ticks = 0; }

    private static boolean film(Minecraft game, int ticks, String name, boolean craftRun, int moves) {
        if (ticks == 40 && !Film.on) Film.start(name, craftRun);
        if (!Film.on) return false;
        if (Film.frames.size() >= BEFORE && !Film.letGo) {
            Film.letGo = true;
            DeepSpace.paused = false;
            System.out.println("COSMOS_SMOKE: deep " + name + ": rules let go at frame " + Film.frames.size());
        }
        if (Film.moves() >= moves && Film.framesSince(moves) >= AFTER) {
            Film.on = false;
            DeepSpace.paused = true;
            judge(name, craftRun);
            return true;
        }
        if (!craftRun)
            CosmosClientSmoke.require(ticks < 600, "The " + name + " move was never taken up: shifts on the server " + SpaceShift.shifts + ", in the game "
                    + SpaceShiftClient.shifts + ", rules asked " + DeepSpace.wanted + " moves, " + DeepSpace.lastGroups + " group(s)");
        return false;
    }

    private static void expect(String name, List<String> kinds) {
        var slots = Film.slotsAfter();
        String before = Film.slotBefore;
        for (int k = 0; k < kinds.size(); k++) {
            String got = k < slots.size() ? slots.get(k) : "none";
            boolean right = kinds.get(k).equals("home") ? got.equals(HOME.id())
                    : got.startsWith(SpaceSlots.PREFIX) && !got.equals(before);
            System.out.println("COSMOS_SMOKE: deep " + name + " move " + (k + 1) + ": from " + before + " into " + got + " (wanted " + kinds.get(k) + ")");
            if (!right) FAILURES.add("the " + name + " move " + (k + 1) + " went from " + before + " into " + got + ", not " + kinds.get(k));
            before = got;
        }
        if (slots.size() != kinds.size()) FAILURES.add("the " + name + " run made " + slots.size() + " moves, not " + kinds.size());
    }

    private static void goOut(ServerPlayer player) {
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        reach = DeepSpace.hold(WORLD, time);
        double best = Double.NEGATIVE_INFINITY;
        for (int i = SLANT ? 2 : 0; i < 16; i += FAST ? 4 : 1) {
            double angle = Math.PI * 2 * i / 16;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            double clear = Double.POSITIVE_INFINITY;
            for (double r = 0.9; r <= 1.4; r += 0.05) {
                Vec3 at = WORLD.center(time).add(out.scale(reach * r));
                for (var body : Gravity.PLANETS) if (body != WORLD) clear = Math.min(clear, body.center(time).distanceTo(at) - Gravity.far(body, time));
                clear = Math.min(clear, CelestialBodies.sunPosition(time).distanceTo(at) - 4 * CelestialBodies.sunHalfSize());
            }
            if (clear > best) { best = clear; way = out; }
        }
        Vec3 truly = WORLD.center(time).add(way.scale(reach * 1.005)).add(0, HEIGHT, 0);
        Vec3 at = HOME.toLocal(truly, time);
        player.teleportTo(space, at.x, at.y, at.z, Set.of(), yaw(way.scale(-1)), 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: %s's reach %.0f; out along %s (%.0f blocks clear of other worlds' reaches); at %s in slot %s",
                NAME, WORLD.id(), reach, way, best, at, HOME.id()));
    }
    private static void fastest(ServerPlayer player) {
        long time = player.server.overworld().getGameTime();
        double most = 0, now = WORLD.orbitalVelocity(time).length();
        long best = 0;
        for (long ahead = 0; ahead <= 34_000_000L; ahead += 20_000) {
            double speed = WORLD.orbitalVelocity(time + ahead).length();
            if (speed > most) { most = speed; best = ahead; }
        }
        SpaceTime.set(player.server, best);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: planet deck: %s goes %.2f blocks a tick past Earth's frame now; the space clock set %d ticks ahead, where it goes %.2f",
                WORLD.id(), now, best, most));
    }
    private static float yaw(Vec3 look) { return (float) Math.toDegrees(Math.atan2(-look.x, look.z)); }

    private static void place(ServerPlayer player, double out) {
        ServerLevel space = player.serverLevel();
        long time = space.getGameTime();
        Vec3 truly = WORLD.center(time).add(way.scale(out)).add(0, HEIGHT, 0);
        var slot = SpaceFrame.at(player.position());
        Vec3 at = slot.toLocal(truly, time);
        player.teleportTo(space, at.x, at.y, at.z, Set.of(), yaw(way.scale(-1)), 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep: the player put %.0f blocks out (%.3f of the reach) in slot %s, at %s", out, out / reach, slot.id(), at));
    }

    private static UUID ship;
    private static void embark(ServerPlayer player) {
        var level = player.serverLevel();
        var made = SpacecraftContent.PATHFINDER.get().create(level);
        made.moveTo(player.position(), yaw(way.scale(-1)), 0);
        level.addFreshEntity(made);
        ship = made.getUUID();
        CosmosClientSmoke.require(player.startRiding(made, true), "The pilot could not board the Pathfinder in space");
        System.out.println("COSMOS_SMOKE: planet: the player at the Pathfinder's controls at " + made.position() + " in slot " + SpaceFrame.at(made.position()).id());
    }
    private static void placeShip(ServerPlayer player, double out) {
        CosmosClientSmoke.require(player.getVehicle() instanceof PathfinderEntity, "The player must be in the Pathfinder to place it");
        var craft = player.getVehicle();
        ServerLevel space = player.serverLevel();
        long time = space.getGameTime();
        var slot = SpaceFrame.at(craft.position());
        Vec3 at = slot.toLocal(WORLD.center(time).add(way.scale(out)).add(0, HEIGHT, 0), time);
        craft.setDeltaMovement(Vec3.ZERO);
        craft.teleportTo(at.x, at.y, at.z);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: planet: the Pathfinder put %.0f blocks out (%.3f of the reach) in slot %s, at %s", out, out / reach, slot.id(), at));
    }
    private static void disembark(ServerPlayer player) {
        var vehicle = player.getVehicle();
        player.stopRiding();
        if (vehicle != null) vehicle.discard();
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }
    private static int tracedShifts = -1, traceLeft;
    private static void traceRide(Minecraft game) {
        if (tracedShifts < 0) tracedShifts = SpaceShiftClient.shifts;
        if (SpaceShiftClient.shifts != tracedShifts) { tracedShifts = SpaceShiftClient.shifts; traceLeft = 15; }
        if (traceLeft <= 0 || game.player == null) return;
        traceLeft--;
        var vehicle = game.player.getVehicle();
        System.out.println(String.format(Locale.ROOT, "COSMOS_TRACE: game tick %d (%d after the move): the Pathfinder %s, the player at %.2f %.2f %.2f, corrections %d",
                game.level.getGameTime(), 14 - traceLeft, vehicle == null ? "none" : String.format(Locale.ROOT, "at %.2f %.2f %.2f (from %.2f %.2f %.2f, drawn from %.2f %.2f %.2f), going %s, in the game's list %s",
                        vehicle.getX(), vehicle.getY(), vehicle.getZ(), vehicle.xo, vehicle.yo, vehicle.zo, vehicle.xOld, vehicle.yOld, vehicle.zOld, vehicle.getDeltaMovement(),
                        game.level.getEntity(vehicle.getId()) == vehicle),
                game.player.getX(), game.player.getY(), game.player.getZ(), PathfinderEntity.clientPositionCorrections));
    }

    private static void stillAboard(Minecraft game, String run) {
        boolean aboard = game.player.getVehicle() instanceof PathfinderEntity;
        System.out.println("COSMOS_SMOKE: planet " + run + ": the player " + (aboard ? "still" : "NOT") + " in the Pathfinder, at " + game.player.position()
                + (game.player.getVehicle() == null ? "" : ", it at " + game.player.getVehicle().position()));
        if (!aboard) FAILURES.add("the " + run + " run left the player out of the Pathfinder");
    }

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        deck = BlockPos.containing(player.position()).below(2);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
            level.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                deck.getX() - 2, deck.getY(), deck.getZ() - 2, deck.getX() + 2, deck.getY(), deck.getZ() + 2));
    }
    private static void board(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        ServerSubLevel sub = null;
        if (crafts != null) for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(deck.getX() + 0.5, deck.getY() + 0.5, deck.getZ() + 0.5) < 4) sub = found;
        CosmosClientSmoke.require(sub != null, "The deck must have become a craft in space");
        boarded = sub.getUniqueId();
        CraftGravity.exempt(sub, true);
        Vector3d at = new Vector3d(deck.getX() + 0.5, deck.getY() + 1.0, deck.getZ() + 0.5);
        player.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw(way.scale(-1)), 10);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        Vector3d spot = sub.logicalPose().transformPositionInverse(new Vector3d(at));
        ((PlayerFreezeExtension) player).sable$freezeTo(boarded, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(boarded, spot)));
        System.out.println("COSMOS_SMOKE: deep: a craft in space at " + deck + ", " + boarded);
    }
    private static boolean aboard(Minecraft game) { return SableCrew.aboard(game.player); }
    private static UUID frozen(Minecraft game) {
        return ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel();
    }
    @Nullable private static ServerSubLevel craft(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        return crafts == null || craft == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel sub ? sub : null;
    }
    private static void send(ServerPlayer player, Vec3 velocity) {
        var sub = craft(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to be sent along at " + velocity);
        long time = player.serverLevel().getGameTime();
        var at = sub.logicalPose().position();
        velocity = SpaceFrame.at(new Vec3(at.x(), at.y(), at.z())).localVelocity(WORLD.orbitalVelocity(time).scale(20).add(velocity), time);
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(velocity.x - v.x, velocity.y - v.y, velocity.z - v.z), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static volatile double outNow = Double.NaN;
    private static void lookOut(ServerPlayer player) {
        var sub = craft(player);
        if (sub == null) return;
        long time = player.serverLevel().getGameTime();
        var at = sub.logicalPose().position();
        outNow = SpaceFrame.toTrue(new Vec3(at.x(), at.y(), at.z()), time).distanceTo(WORLD.center(time));
    }
    private static int deckOff, deckOffAfter, deckSince, deckMoves = -1, deckTraced;
    private static double deckFarthest;
    private static Vec3 deckPlayerWas, deckCraftWas;
    private static void onDeck(Minecraft game) {
        if (game.level == null || game.player == null || craft == null) return;
        boolean aboard = aboard(game);
        int moves = SpaceShiftClient.shifts;
        if (deckMoves < 0) deckMoves = moves;
        if (moves != deckMoves) { deckMoves = moves; deckTraced = 15; deckSince = 60; }
        if (!aboard) { deckOff++; if (deckSince > 0) deckOffAfter++; }
        if (deckSince > 0) deckSince--;
        Vec3 player = game.player.position(), at = null;
        if (SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                && crafts.getSubLevel(craft) instanceof ClientSubLevel on) {
            var middle = on.logicalPose().position();
            at = new Vec3(middle.x(), middle.y(), middle.z());
        }
        double apart = at == null ? Double.POSITIVE_INFINITY : player.distanceTo(at);
        deckFarthest = Math.max(deckFarthest, apart);
        if ((deckTraced > 0 || !aboard && deckOff <= 10) && deckPlayerWas != null) {
            if (deckTraced > 0) deckTraced--;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: planet deck tick %d (game tick %d)%s: the player %.2f blocks from the craft's middle, went %.2f this tick, the craft %s; on its deck %s; slot %s",
                    ticks, game.level.getGameTime(), deckSince > 0 ? ", " + (60 - deckSince) + " after a move" : "", apart, player.distanceTo(deckPlayerWas),
                    at == null ? "gone" : deckCraftWas == null ? "new" : String.format(Locale.ROOT, "%.2f", at.distanceTo(deckCraftWas)), aboard, SpaceFrame.at(player).id()));
        }
        deckPlayerWas = player;
        deckCraftWas = at;
    }
    private static void deckJudged(String run) {
        Vec3 dv = SpaceShift.lastDv;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: planet %s: the move changed the craft's motion by %.2f blocks a tick (%s); the player off the deck on %d ticks "
                        + "(%d of them in the 60 after the move was taken up), at most %.2f blocks from the craft's middle",
                run, dv.length(), dv, deckOff, deckOffAfter, deckFarthest));
        if (dv.length() < 5) FAILURES.add("the " + run + " move changed the craft's motion by " + dv.length() + " blocks a tick only: not a move into or out of a planet's slot as meant");
        if (deckOff > 0) FAILURES.add("the " + run + " run had the player off the craft's deck on " + deckOff + " ticks (" + deckOffAfter + " in the 60 after the move)");
        if (deckFarthest > 4) FAILURES.add("the " + run + " run had the player " + deckFarthest + " blocks from the craft's middle");
        deckOff = 0; deckOffAfter = 0; deckFarthest = 0; deckSince = 0;
    }

    private static void removeCraft(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        var sub = craft(player);
        if (crafts != null && sub != null) crafts.removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
    }

    private record Frame(long nanos, double time, double[] change, Vec3 trueEye, Vec3 eye, int moves, String slot, double craftGap, double ticked,
            long stops, long stoppedMs, double drawn, double timed) {}
    private static final class Film {
        static boolean on, letGo, craftRun;
        static String name, slotBefore;
        static final List<Frame> frames = new ArrayList<>();
        static int shiftsBefore, shot, oddFrames, turnedAt = -1, saveLeft;
        static int[] lastBrightness;
        static long ownTicks, lastClock = Long.MIN_VALUE;
        static final List<long[]> clockSets = new ArrayList<>();
        static final List<Double> changes = new ArrayList<>();
        static double clockAtStart = Double.NaN;
        static volatile double sableToClock = Double.NaN;
        static final List<GarbageCollectorMXBean> STOPPERS = ManagementFactory.getGarbageCollectorMXBeans().stream()
                .filter(bean -> bean.getName().contains("Old Generation") || bean.getName().contains("MarkSweep")).toList();
        static long[] stops() {
            long count = 0, ms = 0;
            for (var bean : STOPPERS) {
                count += Math.max(0, bean.getCollectionCount());
                ms += Math.max(0, bean.getCollectionTime());
            }
            return new long[] {count, ms};
        }
        static void start(String run, boolean craft) {
            name = run;
            craftRun = craft;
            frames.clear();
            ownTicks = 0;
            lastClock = Long.MIN_VALUE;
            clockSets.clear();
            changes.clear();
            clockAtStart = Double.NaN;
            sableToClock = Double.NaN;
            var game = Minecraft.getInstance();
            var server = game.getSingleplayerServer();
            if (craft && server != null && game.level != null) {
                var dimension = game.level.dimension();
                server.execute(() -> {
                    var level = server.getLevel(dimension);
                    if (level != null && SubLevelContainer.getContainer(level) instanceof ServerSubLevelContainer crafts)
                        sableToClock = level.getGameTime() - crafts.trackingSystem().getInterpolationTick();
                });
            }
            letGo = false;
            shiftsBefore = SpaceShiftClient.shifts;
            slotBefore = SpaceFrame.at(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()).id();
            lastBrightness = null;
            shot = 0;
            oddFrames = 0;
            turnedAt = -1;
            on = true;
        }
        static int moves() { return frames.isEmpty() ? 0 : frames.get(frames.size() - 1).moves(); }
        static int moveFrame(int k) {
            for (int i = 0; i < frames.size(); i++) if (frames.get(i).moves() >= k) return i;
            return -1;
        }
        static int framesSince(int k) { int at = moveFrame(k); return at < 0 ? -1 : frames.size() - 1 - at; }
        static List<String> slotsAfter() {
            List<String> slots = new ArrayList<>();
            for (int k = 1; k <= moves(); k++) {
                int at = moveFrame(k);
                slots.add(frames.get(Math.min(frames.size() - 1, at + 2)).slot());
            }
            return slots;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public static void frame(RenderFrameEvent.Post event) {
        if (!Film.on) return;
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = game.level.getGameTime() + (double) partial;
        Vec3 eye = game.gameRenderer.getMainCamera().getPosition();
        int moves = SpaceShiftClient.shifts - Film.shiftsBefore;
        if (Film.craftRun && Double.isNaN(Film.sableToClock)) return;
        double gap = Double.NaN, drawn = Double.NaN;
        if (Film.craftRun && craft != null && SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                && crafts.getSubLevel(craft) instanceof ClientSubLevel on) {
            var at = on.renderPose(partial).position();
            gap = game.player.getPosition(partial).distanceTo(new Vec3(at.x(), at.y(), at.z()));
            var pointer = crafts.getInterpolation();
            drawn = pointer.lastInterpolationTick + (pointer.mostRecentInterpolationTick - pointer.lastInterpolationTick) * partial;
        }
        var image = Screenshot.takeScreenshot(game.getMainRenderTarget());
        int[] brightness = CrossingSmoke.brightness(image);
        double[] change = Film.lastBrightness == null ? new double[3] : CrossingSmoke.changed(Film.lastBrightness, brightness);
        Film.lastBrightness = brightness;
        int last = Film.frames.isEmpty() ? 0 : Film.frames.get(Film.frames.size() - 1).moves();
        if (moves != last) Film.saveLeft = 10;
        while (Film.changes.size() < moves) Film.changes.add(SpaceShift.lastDv.length());
        if (Film.frames.size() < 3 || Film.saveLeft-- > 0) {
            String file = String.format(Locale.ROOT, "film-" + NAME + "-%s-%04d.png", Film.name, Film.frames.size());
            var saved = new File(new File(game.gameDirectory, "screenshots"), file);
            saved.getParentFile().mkdirs();
            Util.ioPool().execute(() -> {
                try { image.writeToFile(saved); } catch (Exception e) { System.out.println("COSMOS_SMOKE: could not save " + file + ": " + e); } finally { image.close(); }
            });
        } else image.close();
        double ticked = Film.ownTicks + (double) partial;
        if (Double.isNaN(Film.clockAtStart)) Film.clockAtStart = time - ticked;
        double timed = Film.craftRun ? drawn : ticked;
        Vec3 trueEye = SpaceFrame.toTrue(eye, Film.craftRun && Double.isFinite(drawn) ? drawn + Film.sableToClock : Film.clockAtStart + ticked);
        long[] stops = Film.stops();
        Film.frames.add(new Frame(System.nanoTime(), time, change, trueEye, eye, moves, SpaceFrame.at(eye).id(), gap, ticked, stops[0], stops[1], drawn, timed));
        if (Film.craftRun && (!Double.isFinite(gap) || gap > FARTHEST_CRAFT) && Film.oddFrames++ < 6)
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep %s frame %d: the craft drawn %.2f blocks from the player (eye %s)",
                    Film.name, Film.frames.size() - 1, gap, eye));
    }

    @SubscribeEvent public static void ownTick(ClientTickEvent.Post event) {
        if (!Film.on) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        Film.ownTicks++;
        long clock = level.getGameTime();
        if (Film.lastClock != Long.MIN_VALUE && clock != Film.lastClock + 1) Film.clockSets.add(new long[] {Film.frames.size(), clock - Film.lastClock - 1});
        Film.lastClock = clock;
    }

    private static void judge(String name, boolean craftRun) {
        var frames = Film.frames;
        int count = frames.size(), moves = Film.moves();
        double[] pace = new double[count], ms = new double[count], paceOwn = new double[count];
        for (int i = 1; i < count; i++) {
            ms[i] = (frames.get(i).nanos() - frames.get(i - 1).nanos()) / 1e6;
            double step = frames.get(i).trueEye().distanceTo(frames.get(i - 1).trueEye());
            double ticks = frames.get(i).timed() - frames.get(i - 1).timed();
            pace[i] = !(ticks > 1.0E-4) ? Double.NaN : step / ticks * 20;
            double own = frames.get(i).ticked() - frames.get(i - 1).ticked();
            paceOwn[i] = !(own > 1.0E-4) ? Double.NaN : step / own * 20;
        }
        StringBuilder sets = new StringBuilder();
        for (long[] set : Film.clockSets) sets.append(String.format(Locale.ROOT, " frame %d: %+d;", set[0], set[1]));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep %s: the game's clock set by the server off its own count %d time(s) in %d of its ticks:%s",
                name, Film.clockSets.size(), Film.ownTicks, sets));
        boolean[] quiet = new boolean[count];
        for (int i = 2; i < count; i++) quiet[i] = true;
        for (int k = 1; k <= moves; k++) {
            int at = Film.moveFrame(k);
            for (int i = Math.max(0, at - 1); i <= Math.min(count - 1, at + 6); i++) quiet[i] = false;
        }
        if (Film.turnedAt >= 0) for (int i = Math.max(0, Film.turnedAt - 2); i <= Math.min(count - 1, Film.turnedAt + 12); i++) quiet[i] = false;
        List<Double> paces = new ArrayList<>(), lengths = new ArrayList<>();
        double[] mostElse = new double[3];
        double longestElse = 0;
        int longElse = 0;
        for (int i = 0; i < count; i++) {
            if (!quiet[i]) continue;
            if (Double.isFinite(pace[i])) paces.add(pace[i]);
            lengths.add(ms[i]);
            longestElse = Math.max(longestElse, ms[i]);
            if (ms[i] > LONGEST_FRAME_MS) longElse++;
            for (int third = 0; third < 3; third++) mostElse[third] = Math.max(mostElse[third], frames.get(i).change()[third]);
        }
        double medianPace = median(paces), medianMs = median(lengths), farthestGap = 0;
        double slowestElse = Double.MAX_VALUE, fastestElse = 0, slowestOwn = Double.MAX_VALUE, fastestOwn = 0;
        int overElse = 0, underElse = 0, overOwn = 0, underOwn = 0;
        for (int i = 40; i < count; i++) {
            if (!quiet[i]) continue;
            if (Double.isFinite(paceOwn[i])) {
                slowestOwn = Math.min(slowestOwn, paceOwn[i]);
                fastestOwn = Math.max(fastestOwn, paceOwn[i]);
                if (paceOwn[i] > 2 * medianPace) overOwn++;
                if (paceOwn[i] < 0.5 * medianPace) underOwn++;
            }
            if (!Double.isFinite(pace[i])) continue;
            slowestElse = Math.min(slowestElse, pace[i]);
            fastestElse = Math.max(fastestElse, pace[i]);
            if (pace[i] > 2 * medianPace) overElse++;
            if (pace[i] < 0.5 * medianPace) underElse++;
        }
        if (craftRun) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep %s: the film's own frames from its 40th went %.1f to %.1f blocks a second by the server's ticks the craft "
                        + "was drawn at, %d of them over twice the median and %d under half; by the game's own ticks %.1f to %.1f, %d over and %d under",
                name, slowestElse, fastestElse, overElse, underElse, slowestOwn, fastestOwn, overOwn, underOwn));
        for (var frame : frames) if (Double.isFinite(frame.craftGap())) farthestGap = Math.max(farthestGap, frame.craftGap());
        long gone = craftRun ? frames.stream().filter(frame -> !Double.isFinite(frame.craftGap())).count() : 0;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep %s: %d frames, %d move(s); other frames changed at most %.1f%% / %.1f%% / %.1f%% of the top / middle / bottom third, "
                        + "median frame %.0f ms, longest %.0f ms (%d of %d over %.0f ms), median true pace %.1f blocks a second; the craft drawn at most %.2f blocks from the player, gone in %d frames; "
                        + "the server: %d shifts, last waited %d ticks, %d craft(s), %d player(s), %d loose thing(s), %.2f ms; in the game %d late places moved, "
                        + "%d early places held in the old slot",
                name, count, moves, mostElse[0] * 100, mostElse[1] * 100, mostElse[2] * 100, medianMs, longestElse, longElse, lengths.size(), LONGEST_FRAME_MS,
                medianPace, farthestGap, gone,
                SpaceShift.shifts, SpaceShift.lastWaited, SpaceShift.lastCrafts, SpaceShift.lastPlayers, SpaceShift.lastThings, SpaceShift.lastNanos / 1e6,
                SableShift.lateMoved, SableShift.earlyHeld));
        for (int k = 1; k <= moves; k++) {
            int at = Film.moveFrame(k);
            double[] mostAt = new double[3];
            double longestAt = 0, slowest = Double.MAX_VALUE, fastest = 0, slowestOwnAt = Double.MAX_VALUE, fastestOwnAt = 0;
            for (int i = at; i <= Math.min(count - 1, at + 5); i++) {
                for (int third = 0; third < 3; third++) mostAt[third] = Math.max(mostAt[third], frames.get(i).change()[third]);
                longestAt = Math.max(longestAt, ms[i]);
                if (Double.isFinite(paceOwn[i])) {
                    slowestOwnAt = Math.min(slowestOwnAt, paceOwn[i]);
                    fastestOwnAt = Math.max(fastestOwnAt, paceOwn[i]);
                }
                if (!Double.isFinite(pace[i])) continue;
                slowest = Math.min(slowest, pace[i]);
                fastest = Math.max(fastest, pace[i]);
            }
            StringBuilder stopped = new StringBuilder();
            long stoppedMs = 0;
            int firstStop = -1;
            for (int i = Math.max(1, at - 10); i <= Math.min(count - 1, at + 5); i++) {
                if (frames.get(i).stops() <= frames.get(i - 1).stops()) continue;
                long cleared = frames.get(i).stoppedMs() - frames.get(i - 1).stoppedMs();
                stopped.append(String.format(Locale.ROOT, " frame %d: %d ms;", i, cleared));
                stoppedMs += cleared;
                if (firstStop < 0) firstStop = i;
            }
            String move = "the " + name + " move " + k;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep %s move %d: taken up at frame %d (%s to %s), at most %.1f%% / %.1f%% / %.1f%% changed, longest frame %.0f ms, "
                            + "true pace %.1f to %.1f%s%s", name, k, at, at > 0 ? frames.get(at - 1).slot() : "?", frames.get(Math.min(count - 1, at + 2)).slot(),
                    mostAt[0] * 100, mostAt[1] * 100, mostAt[2] * 100, longestAt, slowest, fastest,
                    craftRun ? String.format(Locale.ROOT, " (by the game's own ticks %.1f to %.1f)", slowestOwnAt, fastestOwnAt) : "",
                    stopped.isEmpty() ? "" : "; the game stopped whole to clear its memory by it:" + stopped));
            for (int i = Math.max(1, firstStop < 0 ? at - 2 : Math.min(at - 2, firstStop - 2)); i <= Math.min(count - 1, at + 5); i++) {
                var frame = frames.get(i);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep %s frame %d%s: %.0f ms, true eye (%.2f %.2f %.2f), eye (%.2f %.2f %.2f), pace %.1f (by the game's own ticks %.1f; "
                                + "the server's tick drawn %.2f, the game's own ticks %.2f, its clock %.2f), change %.1f%% %.1f%% %.1f%%, craft %.2f",
                        name, i, i == at ? " (taken up)" : "", ms[i], frame.trueEye().x, frame.trueEye().y, frame.trueEye().z, frame.eye().x, frame.eye().y, frame.eye().z,
                        pace[i], paceOwn[i], frame.drawn(), frame.ticked(), frame.time(), frame.change()[0] * 100, frame.change()[1] * 100, frame.change()[2] * 100, frame.craftGap()));
            }
            for (int third = 0; third < 3; third++)
                if (mostAt[third] > mostElse[third] + MOST_MORE) FAILURES.add(String.format(Locale.ROOT, "%s changed %.1f%% of a third of the screen (any other frame %.1f%%)",
                        move, mostAt[third] * 100, mostElse[third] * 100));
            if (longestAt > Math.max(LONGEST_FRAME_MS, longestElse))
                FAILURES.add(String.format(Locale.ROOT, "%s held a frame %.0f ms (the longest other frame %.0f ms)", move, longestAt, longestElse));
            if (DECK) {
                double off = 0, dv = SpaceShift.lastDv.length();
                for (int i = at; i <= Math.min(count - 1, at + 8); i++) {
                    double ticks = frames.get(i).timed() - frames.get(i - 1).timed();
                    if (!Double.isFinite(ticks)) ticks = frames.get(i).ticked() - frames.get(i - 1).ticked();
                    off += frames.get(i).trueEye().subtract(frames.get(i - 1).trueEye()).length() - medianPace / 20 * ticks;
                }
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep %s move %d: drawn %.1f blocks further on in true space than its pace takes it over the move (%.1f ticks of the change of speed, %.2f blocks a tick)",
                        name, k, off, dv > 0 ? off / dv : 0, dv));
                if (Math.abs(off) > 8 * dv + 5) FAILURES.add(String.format(Locale.ROOT, "%s drew the craft %.1f blocks off in true space (more than 8 ticks of the change of speed, %.2f blocks a tick)", move, off, dv));
            } else if (craftRun) {
                boolean slow = slowest < 0.5 * medianPace, fast = fastest > 2 * medianPace;
                double change = k <= Film.changes.size() ? Film.changes.get(k - 1) : 0, off = 0, mostOff = 0;
                double going = Double.isFinite(pace[at - 1]) ? pace[at - 1] : medianPace;
                for (int i = at; i <= Math.min(count - 1, at + 8); i++) {
                    double ticks = frames.get(i).timed() - frames.get(i - 1).timed();
                    if (!Double.isFinite(ticks)) continue;
                    off += frames.get(i).trueEye().distanceTo(frames.get(i - 1).trueEye()) - going / 20 * ticks;
                    mostOff = Math.max(mostOff, Math.abs(off));
                }
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep %s move %d: at most %.1f blocks off its way over the move, the change of speed %.2f blocks a tick", name, k, mostOff, change));
                boolean slotsApart = change > 1 && mostOff <= 8 * change;
                if (!slotsApart && (slow && slowest < slowestElse || fast && fastest > fastestElse))
                    FAILURES.add(String.format(Locale.ROOT, "%s jumped or stopped in true space: pace %.1f to %.1f blocks a second (median %.1f; the film's own frames %.1f to %.1f)",
                            move, slowest, fastest, medianPace, slowestElse, fastestElse));
                else if (slow || fast)
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deep %s move %d: its pace there %.1f to %.1f blocks a second (median %.1f) not held against the move: "
                            + "the film's own frames went %.1f to %.1f%s", name, k, slowest, fastest, medianPace, slowestElse, fastestElse,
                            stopped.isEmpty() ? "" : String.format(Locale.ROOT, "; the game stopped whole to clear its memory by it (%d ms in all)", stoppedMs)));
            } else if (!PLANET && fastest > 30)
                FAILURES.add(String.format(Locale.ROOT, "%s jumped or stopped in true space: pace %.1f to %.1f blocks a second (median %.1f)", move, slowest, fastest, medianPace));
        }
        if (craftRun && farthestGap > FARTHEST_CRAFT) FAILURES.add(String.format(Locale.ROOT, "the %s run drew the craft %.1f blocks from the player", name, farthestGap));
        if (gone > 0) FAILURES.add("the " + name + " run had the craft gone from the player's game for " + gone + " of " + count + " frames");
    }
    private static double median(List<Double> values) {
        if (values.isEmpty()) return 0;
        var sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        return sorted.get(sorted.size() / 2);
    }

    private DeepSmoke() {}
}
