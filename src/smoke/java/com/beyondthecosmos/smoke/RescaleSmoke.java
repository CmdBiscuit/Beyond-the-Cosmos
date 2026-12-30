package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.OldLayout;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.sable.CraftCrossing;
import com.beyondthecosmos.space.sable.CraftRescale;
import com.beyondthecosmos.space.sable.CraftTracking;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Worlds played before round realistic planets last grew and moved apart. */
final class RescaleSmoke {
    private static int step, ticks, inSpaceSince, aboardFor;
    private static volatile UUID craft;
    private static BlockPos deck;
    private static Vector3d spot;
    private static double radius;
    private static volatile Vec3 oldAt, oldVelocity;
    private static volatile int oldLayout = 1;
    private static volatile int movedBefore, crossingsBefore;
    private static final Vec3 USER_AT = new Vec3(-9578.33, -17578.38, 38294.94), USER_VELOCITY = new Vec3(-239.208, 2.009, 79.313);
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        var earth = CelestialBodies.EARTH;
        switch (step) {
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(RescaleSmoke::sums);
                if (deckInOrbit(game, ticks)) next();
            }
            case 1 -> {
                double r = 800_000;
                if (ticks == 1) CosmosClientSmoke.server(player -> setOld(player, new Vec3(0, 0, -r), new Vec3(Math.sqrt(OldLayout.earthMuThen(5) / r), 0, 0), true, false, 5));
                if (ticks == 4) CosmosClientSmoke.server(RescaleSmoke::board);
                if (ticks == 30) CosmosClientSmoke.server(player -> markOld(player, true, 5));
                if (ticks == 42) CosmosClientSmoke.server(player -> check(player, "crewed", true, true));
                if (ticks == 60) CosmosClientSmoke.capture("rescale-1-crewed.png");
                if (ticks == 100) CosmosClientSmoke.server(player -> check(player, "crewed, 3 s on", true, false));
                if (ticks == 44 || ticks == 100) {
                    boolean aboard = SableCrew.aboard(game.player);
                    System.out.println("COSMOS_SMOKE: rescale crewed: the player's game has them " + (aboard ? "aboard the craft" : "NOT aboard any craft"));
                    if (!aboard) fail("crewed: the player must still be aboard in their own game");
                }
                if (ticks == 102) next();
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(RescaleSmoke::leave);
                if (ticks == 20) CosmosClientSmoke.server(player -> setOld(player, USER_AT, USER_VELOCITY, false, true, 1));
                if (ticks == 32) CosmosClientSmoke.server(player -> check(player, "alone", false, true));
                if (ticks == 172) CosmosClientSmoke.server(player -> check(player, "alone, 7 s on", false, false));
                if (ticks == 174) next();
            }
            case 3 -> {
                double r = 36_500;
                if (ticks == 1) CosmosClientSmoke.server(player -> setOld(player, new Vec3(0, 0, -r), new Vec3(Math.sqrt(OldLayout.earthMuThen(2) / r), 0, 0), false, true, 2));
                if (ticks == 12) CosmosClientSmoke.server(player -> check(player, "alone, low", false, true));
                if (ticks == 70) CosmosClientSmoke.server(player -> check(player, "alone, low, 3 s on", false, false));
                if (ticks == 73) next();
            }
            case 4 -> {
                double r = earth.halfSize() * OldLayout.layout(5).size() / CelestialBody.ROUND_SIZE * 1.3;
                if (ticks == 1) CosmosClientSmoke.server(player -> setOld(player, new Vec3(0, 0, -r), new Vec3(Math.sqrt(OldLayout.earthMuThen(5) / r), 0, 0), false, true, 5));
                if (ticks == 12) CosmosClientSmoke.server(player -> check(player, "alone, round Earth from layout 5", false, true));
                if (ticks == 60) CosmosClientSmoke.server(player -> check(player, "alone, round Earth from layout 5, 2 s on", false, false));
                if (ticks == 62) next();
            }
            case 5 -> {
                if (ticks == 1) CosmosClientSmoke.server(RescaleSmoke::setRoundSun);
                if (ticks == 12) CosmosClientSmoke.server(player -> checkRoundSun(player, "alone, round the Sun from layout 4", true));
                if (ticks == 152) CosmosClientSmoke.server(player -> checkRoundSun(player, "alone, round the Sun from layout 4, 7 s on", false));
                if (ticks == 154) next();
            }
            case 6 -> {
                if (ticks == 1) CosmosClientSmoke.server(RescaleSmoke::setByMars);
                if (ticks == 4) CosmosClientSmoke.server(RescaleSmoke::board);
                if (ticks == 30) CosmosClientSmoke.server(RescaleSmoke::markByMars);
                if (ticks == 42) CosmosClientSmoke.server(player -> checkByMars(player, "crewed, by Mars from layout 4", true));
                if (ticks == 43) DeepSpace.paused = false;
                if (ticks == 60) CosmosClientSmoke.capture("rescale-2-by-mars.png");
                if (ticks == 100) CosmosClientSmoke.server(player -> checkByMars(player, "crewed, by Mars from layout 4, 3 s on", false));
                if (ticks == 44 || ticks == 100) {
                    boolean aboard = SableCrew.aboard(game.player);
                    System.out.println("COSMOS_SMOKE: rescale crewed, by Mars: the player's game has them " + (aboard ? "aboard the craft" : "NOT aboard any craft"));
                    if (!aboard) fail("crewed, by Mars: the player must still be aboard in their own game");
                }
                if (ticks == 103) {
                    System.out.println("COSMOS_SMOKE: rescale: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Old crafts must move out with the worlds: " + String.join("; ", FAILURES));
                    return true;
                }
            }
            default -> { return true; }
        }
        return false;
    }
    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: rescale step " + step); }

    static boolean deckInOrbit(Minecraft game, int ticks) { return deckInOrbit(game, ticks, CelestialBodies.EARTH.halfSize() * 1.2 + 2000); }
    static boolean deckInOrbit(Minecraft game, int ticks, double orbitRadius) {
        var earth = CelestialBodies.EARTH;
        if (ticks == 1) {
            inSpaceSince = 0;
            aboardFor = 0;
            craft = null;
            radius = orbitRadius;
            deckSaid = "";
            CosmosClientSmoke.server(RescaleSmoke::goToBuild);
        }
        if (inSpaceSince == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) inSpaceSince = ticks;
        CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
        if (inSpaceSince == 0) return false;
        if (ticks == inSpaceSince + 40) CosmosClientSmoke.server(RescaleSmoke::build);
        if (ticks == inSpaceSince + 50) CosmosClientSmoke.server(RescaleSmoke::found);
        if (ticks == inSpaceSince + 56) { moving(); CosmosClientSmoke.server(player -> setOld(player, new Vec3(radius, 0, 0), new Vec3(0, 0, -Math.sqrt(Gravity.mu(earth) / radius)), true, false, OldLayout.NOW)); }
        if (ticks > inSpaceSince + 56) {
            settledAfterPut(game, ticks - inSpaceSince - 56);
            if (ticks <= inSpaceSince + 96) sayDeck(game, ticks - inSpaceSince - 56);
        }
        if (ticks > inSpaceSince + 66 && craft != null && putBackAt < 0 && SableCrew.aboard(game.player)) aboardFor++;
        else aboardFor = 0;
        CosmosClientSmoke.require(ticks < inSpaceSince + 400 + 160 * putBacks, "The deck never became a craft in space with the player on it: " + lastSeen);
        return aboardFor > 20 && ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel() == null;
    }
    private static String deckSaid = "";
    private static void sayDeck(Minecraft game, int sincePut) {
        var player = game.player;
        UUID id = craft;
        UUID frozen = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
        String has = "no craft";
        double step = Double.NaN;
        if (id != null && SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                && crafts.getSubLevel(id) instanceof ClientSubLevel on) {
            has = on.isFinalized() ? "the craft" : "the craft, not yet finalized";
            var now = on.logicalPose().position();
            var before = on.lastPose().position();
            step = new Vec3(now.x(), now.y(), now.z()).distanceTo(new Vec3(before.x(), before.y(), before.z()));
        }
        String held = frozen == null ? "Sable not holding them" : frozen.equals(id) ? "Sable holding them for it" : "Sable holding them for another craft";
        String chunk = game.level.hasChunkAt(player.getBlockX(), player.getBlockZ()) ? "loaded" : "NOT loaded";
        String state = has + "; " + held + "; the chunk they are in " + chunk + "; the deck: " + SableCrew.why.replaceAll("\\d+", "#");
        if (state.equals(deckSaid)) return;
        deckSaid = state;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deck in orbit, %d ticks after the move (server tick %d): their game has %s (drawn %.0f blocks on this tick); %s; the chunk they are in %s; the deck: %s; %.1f blocks from their spot on it",
                sincePut, CosmosClientSmoke.serverTick(), has, step, held, chunk, SableCrew.why, offSpot(game)));
    }
    static boolean deckRound(Minecraft game, int ticks, CelestialBody body, double out) {
        return deckRound(game, ticks, body, out, new Vec3(1, 0, 0));
    }
    static boolean deckRound(Minecraft game, int ticks, CelestialBody body, double out, Vec3 side) {
        Vec3 middle = SpaceFrame.of(body).middle();
        if (ticks == 1) {
            inSpaceSince = 0;
            aboardFor = 0;
            goingSince = 0;
            craft = null;
            radius = out;
            CosmosClientSmoke.server(player -> {
                ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
                player.teleportTo(space, middle.x + side.x * (out + 3000) + side.z * 3000 + 0.5, 1000.01, middle.z + side.z * (out + 3000) - side.x * 3000 + 0.5,
                        Set.of(), 0, 60);
                player.setDeltaMovement(Vec3.ZERO);
            });
        }
        if (inSpaceSince == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) inSpaceSince = ticks;
        CosmosClientSmoke.require(ticks < 600, "The player never got out to space by " + body.id());
        if (inSpaceSince == 0) return false;
        if (ticks == inSpaceSince + 40) CosmosClientSmoke.server(RescaleSmoke::build);
        if (ticks == inSpaceSince + 50) CosmosClientSmoke.server(RescaleSmoke::found);
        if (ticks == inSpaceSince + 56) { moving(); CosmosClientSmoke.server(player -> setOld(player, middle.add(side.scale(out)), Vec3.ZERO, true, false, OldLayout.NOW)); }
        if (boardWhenReady(game, ticks, inSpaceSince + 62, inSpaceSince + 90)) goingSince = 0;
        if (ticks > inSpaceSince + 66 && craft != null && SableCrew.aboard(game.player)) aboardFor++;
        else aboardFor = 0;
        boolean held = aboardFor > 20 && ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel() == null;
        if (held && goingSince == 0) {
            goingSince = ticks;
            CosmosClientSmoke.server(player -> {
                var sub = craftOf(player);
                CosmosClientSmoke.require(sub != null, "The craft must be by " + body.id());
                var at = sub.logicalPose().position();
                Vec3 from = new Vec3(at.x() - middle.x, 0, at.z() - middle.z);
                Vec3 round = new Vec3(from.z, 0, -from.x).normalize().scale(Math.sqrt(Gravity.mu(body) / from.length()));
                Vector3d now = RigidBodyHandle.of(sub).getLinearVelocity(new Vector3d());
                push(player, round.subtract(now.x, now.y, now.z));
            });
        }
        if (ticks > inSpaceSince + 66 && (ticks - inSpaceSince) % 40 == 0) {
            boolean aboard = SableCrew.aboard(game.player);
            Vec3 mine = game.player.position();
            CosmosClientSmoke.server(player -> {
                var sub = craft == null ? null : craftOf(player);
                var pose = sub == null ? null : sub.logicalPose().position();
                var handle = sub == null ? null : RigidBodyHandle.of(sub);
                var speed = handle == null || !handle.isValid() ? null : handle.getLinearVelocity(new Vector3d());
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deck by %s: craft %s at %s going %s; the player at %s on the server, %s in their game (%s the deck there), %.1f blocks from the craft, moving %s, flying %s",
                        body.id(), craft == null ? "not found" : sub == null ? "gone" : "there", pose == null ? "?" : fmt(new Vec3(pose.x(), pose.y(), pose.z())),
                        speed == null ? "?" : fmt(new Vec3(speed.x, speed.y, speed.z)), fmt(player.position()), fmt(mine), aboard ? "on" : "NOT on",
                        pose == null ? Double.NaN : player.position().distanceTo(new Vec3(pose.x(), pose.y(), pose.z())), fmt(player.getDeltaMovement()), player.getAbilities().flying));
            });
        }
        CosmosClientSmoke.require(ticks < inSpaceSince + 400, "The deck never became a craft by " + body.id() + " with the player on it");
        return held && goingSince != 0 && ticks > goingSince + 40;
    }
    private static int goingSince;
    static volatile int movedAt = -1;
    private static boolean boardAsked;
    static boolean boardable() {
        return movedAt >= 0 && CosmosClientSmoke.serverTick() >= movedAt + 2;
    }
    private static boolean boardWhenReady(Minecraft game, int ticks, int from, int latest) {
        if (boardAsked || ticks < from || !(boardable() || ticks >= latest)) return false;
        boardAsked = true;
        if (ticks > from) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deck: the player held to it again %d ticks later than first wanted (the server at its tick %d, the move made in %d)",
                ticks - from, CosmosClientSmoke.serverTick(), movedAt));
        CosmosClientSmoke.server(RescaleSmoke::board);
        return true;
    }
    static void moving() {
        movedAt = -1;
        boardAsked = false;
        watchFrom = heldFor = offFor = putBacks = waitingFor = 0;
        putBackAt = -1;
        keeping = false;
        lastSeen = "";
        serverSays = null;
        flungByTest = false;
    }

    private static int watchFrom, heldFor, offFor, putBacks, putBackAt = -1, waitingFor;
    private static String lastSeen = "";
    private static volatile String serverSays;
    private static final int HOLD = 40, OFF_FOR = 60, PUT_BACKS = 4;
    private static final double NEAR = 30, FLUNG = 2_000;

    static boolean settledAfterPut(Minecraft game, int sincePut) {
        CosmosClientSmoke.require(sincePut < 1200, "After the craft was moved, the player must be held to its deck again within a minute: " + lastSeen);
        if (!boardAsked) {
            if (boardWhenReady(game, sincePut, 6, 40)) watchFrom = sincePut + 1;
            return false;
        }
        UUID id = craft;
        if (putBackAt >= 0) {
            UUID frozen = ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel();
            waitingFor = id != null && id.equals(frozen) && Double.isNaN(offSpot(game)) ? waitingFor + 1 : 0;
            if (waitingFor >= 2 || sincePut >= putBackAt + 20) {
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deck, %d ticks after the move: the craft sent to the player's game afresh (%s)",
                        sincePut, waitingFor >= 2 ? "held for it there " + waitingFor + " ticks" : "NOT seen held for it there: " + SableCrew.why));
                putBackAt = -1;
                watchFrom = sincePut + 6;
                CosmosClientSmoke.server(RescaleSmoke::sendAfresh);
            } else CosmosClientSmoke.server(RescaleSmoke::keepWithCraft);
            return false;
        }
        if (keeping && !(id != null && id.equals(SableCrew.heldCraft()) && offSpot(game) < NEAR)) CosmosClientSmoke.server(RescaleSmoke::keepWithCraft);
        else keeping = false;
        if (sincePut < watchFrom) return false;
        if (FLING && !flungByTest && sincePut >= watchFrom + 3) fling(game);
        boolean held = id != null && id.equals(SableCrew.heldCraft());
        double off = offSpot(game);
        boolean good = held && off < NEAR;
        String seen = (held ? "held to it" : "NOT held to it") + " (the deck: " + SableCrew.why + ")";
        if (!seen.equals(lastSeen) || !good && offFor % 20 == 0) {
            lastSeen = seen;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deck, %d ticks after the move: the player %s, %.1f blocks from their spot on it in their game",
                    sincePut, seen, off));
        }
        if (good) { heldFor++; offFor = 0; }
        else { heldFor = 0; offFor++; }
        if (heldFor >= HOLD && (heldFor - HOLD) % 20 == 0) {
            serverSays = null;
            CosmosClientSmoke.server(RescaleSmoke::whatServerSays);
        }
        String says = serverSays;
        if (heldFor > HOLD && says != null && says.startsWith("told")) {
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deck: the player held to it %d ticks in a row, %d ticks after the move (put back on it %d time(s)); the server: %s",
                    heldFor, sincePut, putBacks, says));
            return true;
        }
        if (off > FLUNG || offFor > OFF_FOR) {
            putBacks++;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deck: the player off the craft %d ticks after the move, %.0f blocks from their spot on it in their game, %s: put back on its deck (%d)",
                    sincePut, off, seen, putBacks));
            CosmosClientSmoke.require(putBacks <= PUT_BACKS, "After the craft was moved, the player must be held to its deck again: put back on it " + PUT_BACKS + " times and still off it, " + seen);
            heldFor = offFor = waitingFor = 0;
            putBackAt = sincePut;
            keeping = true;
            CosmosClientSmoke.server(RescaleSmoke::putBack);
        }
        return false;
    }
    private static boolean keeping;
    private static void keepWithCraft(ServerPlayer player) {
        var sub = craftOf(player);
        if (sub == null || spot == null) return;
        Vector3d there = sub.logicalPose().transformPosition(new Vector3d(spot));
        player.setPos(there.x, there.y, there.z);
    }
    private static final boolean FLING = Boolean.getBoolean("beyondthecosmos.smoke.deck.fling");
    private static boolean flungByTest;
    private static void fling(Minecraft game) {
        flungByTest = true;
        var player = game.player;
        Vec3 way = new Vec3(1, 0, 0);
        UUID id = craft;
        if (id != null && SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                && crafts.getSubLevel(id) instanceof ClientSubLevel on) {
            var now = on.logicalPose().position();
            var before = on.lastPose().position();
            Vec3 step = new Vec3(now.x() - before.x(), now.y() - before.y(), now.z() - before.z());
            if (step.lengthSqr() > 1.0E-6) way = step.normalize();
        }
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        SableCrew.letGo();
        player.setDeltaMovement(way.scale(81_000));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deck: the player flung off it by the test (-Dbeyondthecosmos.smoke.deck.fling) from %s, going %s a tick",
                fmt(player.position()), fmt(player.getDeltaMovement())));
    }
    private static double offSpot(Minecraft game) {
        UUID id = craft;
        if (id == null || spot == null || game.level == null || game.player == null) return Double.NaN;
        if (!(SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(id) instanceof ClientSubLevel on)) return Double.NaN;
        Vector3d now = on.logicalPose().transformPosition(new Vector3d(spot)), before = on.lastPose().transformPosition(new Vector3d(spot));
        Vec3 at = game.player.position();
        return Math.min(at.distanceTo(new Vec3(now.x, now.y, now.z)), at.distanceTo(new Vec3(before.x, before.y, before.z)));
    }
    private static void putBack(ServerPlayer player) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to put the player back on its deck");
        var pose = sub.logicalPose();
        Vector3d there = pose.transformPosition(new Vector3d(spot));
        Vector3d up = pose.orientation().transform(new Vector3d(0, 1, 0));
        Vector3d going = RigidBodyHandle.of(sub).getLinearVelocity(new Vector3d());
        Vec3 was = player.position();
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.connection.teleport(there.x + up.x * 0.05, there.y + up.y * 0.05, there.z + up.z * 0.05, player.getYRot(), player.getXRot());
        player.setDeltaMovement(going.x / 20, going.y / 20, going.z / 20);
        CraftTracking.leaving(player, player.serverLevel(), true);
        sub.getTrackingPlayers().add(player.getGameProfile().getId());
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: deck: the player put back on it from %s on the server (%.0f blocks off its spot) and held for it, the craft going %.1f blocks a second",
                fmt(was), was.distanceTo(new Vec3(there.x, there.y, there.z)), going.length()));
    }
    private static void sendAfresh(ServerPlayer player) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to send it to the player afresh");
        keepWithCraft(player);
        sub.getTrackingPlayers().remove(player.getGameProfile().getId());
        CraftTracking.send(player, sub);
    }
    private static void whatServerSays(ServerPlayer player) {
        var sub = craftOf(player);
        UUID told = DeckSpot.craft(player);
        double off = Double.NaN;
        if (sub != null) {
            Vector3d onIt = sub.logicalPose().transformPosition(new Vector3d(spot));
            off = player.position().distanceTo(new Vec3(onIt.x, onIt.y, onIt.z));
        }
        serverSays = String.format(Locale.ROOT, "%s, %.1f blocks from their spot on it there", craft != null && craft.equals(told) ? "told the deck holds them" : "NOT told the deck holds them", off);
    }
    static double radius() { return radius; }
    static UUID craft() { return craft; }
    private static void fail(String what) {
        synchronized (FAILURES) { FAILURES.add(what); }
        System.out.println("COSMOS_SMOKE: rescale FAILURE: " + what);
    }

    private static void sums(ServerPlayer player) {
        for (int from = 1; from < OldLayout.NOW; from++) sums(player, from);
    }
    private static void sums(ServerPlayer player, int from) {
        double t = player.serverLevel().getGameTime();
        var then = OldLayout.layout(from);
        double muEarthThen = OldLayout.earthMuThen(from), grow = CelestialBody.ROUND_SIZE / then.size();
        double apart = CelestialBodies.ROUND_DISTANCE / then.apart();
        double s = then.size() / 6;
        Vec3 at = new Vec3(20_000 * s, 300, 0), v = new Vec3(0, 0, -440 * Math.sqrt(s));
        var moved = OldLayout.moved(at, v, t, from);
        same("Earth", from, Orbit.of(muEarthThen, at, v), Orbit.of(Gravity.mu(CelestialBodies.EARTH), moved.at(), moved.velocity()), grow, moved.around(), "earth");
        var moon = CelestialBodies.MOON;
        double muMoonThen = Gravity.mu(moon) / (grow * grow);
        Vec3 moonThen = OldLayout.moonThen(from, t), moonVelocityThen = OldLayout.moonThen(from, t + 0.5).subtract(OldLayout.moonThen(from, t - 0.5)).scale(20);
        Vec3 off = new Vec3(0, 0, 6_000 * s), round = new Vec3(Math.sqrt(muMoonThen / (6_000 * s)), 0, 0);
        moved = OldLayout.moved(moonThen.add(off), moonVelocityThen.add(round), t, from);
        same("the Moon", from, Orbit.of(muMoonThen, off, round), Orbit.of(Gravity.mu(moon), moved.at().subtract(moon.center(t)),
                moved.velocity().subtract(moon.orbitalVelocity(t).scale(20))), grow, moved.around(), "moon");
        var mars = CelestialBodies.MARS;
        double muMarsThen = Gravity.mu(mars) / (grow * grow), byMars = 1.6 * mars.halfSize() / grow;
        Vec3 marsThen = OldLayout.planetThen(mars, from, t);
        Vec3 marsVelocityThen = OldLayout.planetThen(mars, from, t + 0.5).subtract(OldLayout.planetThen(mars, from, t - 0.5)).scale(20);
        off = new Vec3(0, 0, byMars);
        round = new Vec3(Math.sqrt(muMarsThen / byMars), 0, 0);
        moved = OldLayout.moved(marsThen.add(off), marsVelocityThen.add(round), t, from);
        same("Mars", from, Orbit.of(muMarsThen, off, round), Orbit.of(Gravity.mu(mars), moved.at().subtract(mars.center(t)),
                moved.velocity().subtract(mars.orbitalVelocity(t).scale(20))), grow, moved.around(), "mars");
        Vec3 sunThen = OldLayout.sunThen(from, t), sunVelocityThen = OldLayout.sunThen(from, t + 0.5).subtract(OldLayout.sunThen(from, t - 0.5)).scale(20);
        double out = 1.3 * 300_000 * then.apart(), muSunThen = Gravity.SUN_STRENGTH * muEarthThen;
        Vec3 way = clearWay(t, from, out, apart);
        off = way.scale(out);
        round = new Vec3(-way.z, 0, way.x).scale(1.1 * Math.sqrt(muSunThen / out));
        moved = OldLayout.moved(sunThen.add(off), sunVelocityThen.add(round), t, from);
        Vec3 sunNow = CelestialBodies.sunPosition(t), sunVelocityNow = CelestialBodies.sunPosition(t + 0.5).subtract(CelestialBodies.sunPosition(t - 0.5)).scale(20);
        same("the Sun", from, Orbit.of(muSunThen, off, round), Orbit.of(Gravity.sunMu(), moved.at().subtract(sunNow), moved.velocity().subtract(sunVelocityNow)),
                apart, moved.around(), "sun");
    }
    private static Vec3 clearWay(double t, int from, double out, double scale) {
        Vec3 sunThen = OldLayout.sunThen(from, t), sunNow = CelestialBodies.sunPosition(t), best = new Vec3(0, 0, -1);
        double most = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 32; i++) {
            Vec3 way = new Vec3(Math.cos(i * Math.PI / 16), 0, Math.sin(i * Math.PI / 16));
            Vec3 placeThen = sunThen.add(way.scale(out)), placeNow = sunNow.add(way.scale(out * scale));
            double clear = Double.POSITIVE_INFINITY;
            for (var body : Gravity.PLANETS) {
                if (body != CelestialBodies.JUPITER && !CelestialBodies.inBelt(body))
                    clear = Math.min(clear, (OldLayout.planetThen(body, from, t).distanceTo(placeThen) - OldLayout.reachThen(body, from)) * scale);
                clear = Math.min(clear, body.center(t).distanceTo(placeNow) - Gravity.far(body, t));
            }
            if (clear > most) { most = clear; best = way; }
        }
        return best;
    }

    private static volatile Vec3 setOff, setRound;
    private static void setRoundSun(ServerPlayer player) {
        double t = player.serverLevel().getGameTime(), out = 1.3 * 300_000 * OldLayout.layout(4).apart(), muSunThen = Gravity.SUN_STRENGTH * OldLayout.earthMuThen(4);
        Vec3 way = clearWay(t, 4, out, CelestialBodies.ROUND_DISTANCE / OldLayout.layout(4).apart());
        Vec3 sunThen = OldLayout.sunThen(4, t), sunVelocityThen = OldLayout.sunThen(4, t + 0.5).subtract(OldLayout.sunThen(4, t - 0.5)).scale(20);
        setOff = way.scale(out);
        setRound = new Vec3(-way.z, 0, way.x).scale(1.1 * Math.sqrt(muSunThen / out));
        setOld(player, sunThen.add(setOff), sunVelocityThen.add(setRound), false, true, 4);
    }
    private static void checkRoundSun(ServerPlayer player, String what, boolean first) {
        var sub = craftOf(player);
        if (sub == null) { fail(what + ": the craft is gone from space"); return; }
        var handle = RigidBodyHandle.of(sub);
        if (handle == null || !handle.isValid()) { fail(what + ": the craft has no physics"); return; }
        double t = player.server.getLevel(CelestialBodies.SPACE).getGameTime();
        var p = sub.logicalPose().position();
        var v = handle.getLinearVelocity(new Vector3d());
        Vec3 local = new Vec3(p.x(), p.y(), p.z());
        var slot = SpaceFrame.at(local);
        Vec3 at = slot.toTrue(local, t), velocity = slot.trueVelocity(new Vec3(v.x, v.y, v.z), t);
        Vec3 sunNow = CelestialBodies.sunPosition(t), sunVelocityNow = CelestialBodies.sunPosition(t + 0.5).subtract(CelestialBodies.sunPosition(t - 0.5)).scale(20);
        double apart = CelestialBodies.ROUND_DISTANCE / OldLayout.layout(4).apart();
        Orbit then = Orbit.of(Gravity.SUN_STRENGTH * OldLayout.earthMuThen(4), setOff, setRound), now = Orbit.of(Gravity.sunMu(), at.subtract(sunNow), velocity.subtract(sunVelocityNow));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rescale %s: in slot %s at %s, truly %s, %.0f from the Sun (set %.0f); e %.4f (was %.4f), lowest x%.3f, highest x%.3f;"
                + " crafts moved %d (before %d)", what, slot.id(), fmt(local), fmt(at), at.distanceTo(sunNow), setOff.length(), now.eccentricity(), then.eccentricity(),
                now.lowest() / then.lowest(), now.highest() / then.highest(), CraftRescale.crafts, movedBefore));
        if (first && CraftRescale.crafts != movedBefore + 1) fail(what + ": the craft must have been moved once: " + (CraftRescale.crafts - movedBefore));
        if (!slot.deep()) fail(what + ": the craft must be in one of deep space's slots, not " + slot.id());
        if (Math.abs(now.eccentricity() - then.eccentricity()) > 0.01 || Math.abs(now.lowest() / then.lowest() - apart) > 0.02 * apart
                || Math.abs(now.highest() / then.highest() - apart) > 0.02 * apart)
            fail(what + String.format(Locale.ROOT, ": its orbit round the Sun must be the same shape, %.0f times as big: e %.4f (was %.4f), lowest x%.3f, highest x%.3f",
                    apart, now.eccentricity(), then.eccentricity(), now.lowest() / then.lowest(), now.highest() / then.highest()));
        var notes = sub.getUserDataTag();
        if (notes == null || notes.getInt(OldLayout.NOTE) != OldLayout.NOW) fail(what + ": the craft must be noted with the layout");
    }

    private static double marsGrew() { return CelestialBodies.sizeFactor(CelestialBodies.MARS) / OldLayout.layout(4).size(); }
    private static double marsMuThen() { return Gravity.mu(CelestialBodies.MARS) / (marsGrew() * marsGrew()); }
    private static void setByMars(ServerPlayer player) {
        DeepSpace.paused = true;
        var mars = CelestialBodies.MARS;
        double t = player.serverLevel().getGameTime(), r = 1.6 * mars.halfSize() / marsGrew();
        Vec3 marsThen = OldLayout.planetThen(mars, 4, t), marsVelocityThen = OldLayout.planetThen(mars, 4, t + 0.5).subtract(OldLayout.planetThen(mars, 4, t - 0.5)).scale(20);
        setOld(player, marsThen.add(0, 0, -r), marsVelocityThen.add(Math.sqrt(marsMuThen() / r), 0, 0), true, false, 4);
    }
    private static void markByMars(ServerPlayer player) {
        markOld(player, true, 4);
        double t = player.serverLevel().getGameTime();
        var mars = CelestialBodies.MARS;
        Vec3 marsThen = OldLayout.planetThen(mars, 4, t), marsVelocityThen = OldLayout.planetThen(mars, 4, t + 0.5).subtract(OldLayout.planetThen(mars, 4, t - 0.5)).scale(20);
        setOff = oldAt.subtract(marsThen);
        setRound = oldVelocity.subtract(marsVelocityThen);
    }
    private static void checkByMars(ServerPlayer player, String what, boolean first) {
        var sub = craftOf(player);
        if (sub == null) { fail(what + ": the craft is gone from space"); return; }
        var handle = RigidBodyHandle.of(sub);
        if (handle == null || !handle.isValid()) { fail(what + ": the craft has no physics"); return; }
        var mars = CelestialBodies.MARS;
        double t = player.serverLevel().getGameTime();
        var p = sub.logicalPose().position();
        var v = handle.getLinearVelocity(new Vector3d());
        Vec3 local = new Vec3(p.x(), p.y(), p.z());
        var slot = SpaceFrame.at(local);
        Vec3 at = slot.toTrue(local, t), velocity = slot.trueVelocity(new Vec3(v.x, v.y, v.z), t);
        Orbit then = Orbit.of(marsMuThen(), setOff, setRound), now = Orbit.of(Gravity.mu(mars), at.subtract(mars.center(t)), velocity.subtract(mars.orbitalVelocity(t).scale(20)));
        double grew = marsGrew();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rescale %s: in slot %s at %s, %.0f from Mars's middle (set %.0f), %.1f b/s against it (set %.1f); lowest x%.3f,"
                + " highest x%.3f; crafts moved %d, crossings %d (before %d, %d)", what, slot.id(), fmt(local), at.distanceTo(mars.center(t)), setOff.length(),
                velocity.subtract(mars.orbitalVelocity(t).scale(20)).length(), setRound.length(), now.lowest() / then.lowest(), now.highest() / then.highest(),
                CraftRescale.crafts, CraftCrossing.crossings, movedBefore, crossingsBefore));
        if (first && CraftRescale.crafts != movedBefore + 1) fail(what + ": the craft must have been moved once: " + (CraftRescale.crafts - movedBefore));
        if (!slot.equals(SpaceFrame.MARS)) fail(what + ": the craft must be in Mars's own slot, not " + slot.id());
        if (Math.abs(now.lowest() / then.lowest() - grew) > 0.02 * grew || Math.abs(now.highest() / then.highest() - grew) > 0.02 * grew)
            fail(what + String.format(Locale.ROOT, ": its orbit round Mars must be as it was, grown %.1f times with Mars: lowest x%.3f, highest x%.3f", grew,
                    now.lowest() / then.lowest(), now.highest() / then.highest()));
        if (CraftCrossing.crossings != crossingsBefore) fail(what + ": nothing may have crossed into a world");
        var notes = sub.getUserDataTag();
        if (notes == null || notes.getInt(OldLayout.NOTE) != OldLayout.NOW) fail(what + ": the craft must be noted with the layout");
        Vector3d onIt = sub.logicalPose().transformPosition(new Vector3d(spot));
        double off = player.position().distanceTo(new Vec3(onIt.x, onIt.y, onIt.z));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rescale %s: the player %.2f blocks from their spot on the deck, in %s, noted %d",
                what, off, player.level().dimension().location(), SpaceTravel.data(player).getInt(OldLayout.NOTE)));
        if (!player.level().dimension().equals(CelestialBodies.SPACE)) fail(what + ": the player must still be in space");
        if (off > 3 + new Vec3(v.x, v.y, v.z).length() * 0.25) fail(what + String.format(Locale.ROOT, ": the player must still be with the craft (%.1f blocks off it)", off));
        if (SpaceTravel.data(player).getInt(OldLayout.NOTE) != OldLayout.NOW) fail(what + ": the player must be noted with the layout");
    }
    private static void same(String round, int from, Orbit then, Orbit now, double grow, String around, String expected) {
        boolean ok = around.equals(expected) && Math.abs(now.eccentricity() - then.eccentricity()) < 1.0E-6
                && Math.abs(now.lowest() / then.lowest() - grow) < 1.0E-6 && Math.abs(now.highest() / then.highest() - grow) < 1.0E-6;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rescale sums round %s from layout %d (as %s): e %.4f -> %.4f, lowest %.0f -> %.0f, highest %.0f -> %.0f (x%.0f)",
                round, from, around, then.eccentricity(), now.eccentricity(), then.lowest(), now.lowest(), then.highest(), now.highest(), grow));
        if (!ok) fail("an orbit round " + round + " from layout " + from + " must keep its shape, grown " + grow + " times");
    }

    private static void goToBuild(ServerPlayer player) {
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        player.teleportTo(space, 3000.5, 1000.01, -radius - 3000 + 0.5, Set.of(), 0, 60);
        player.setDeltaMovement(Vec3.ZERO);
    }
    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        deck = BlockPos.containing(player.position()).below();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                deck.getX() - 2, deck.getY(), deck.getZ() - 2, deck.getX() + 2, deck.getY(), deck.getZ() + 2));
    }
    private static void found(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        ServerSubLevel sub = null;
        if (crafts != null) for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel one && one.logicalPose().position().distance(deck.getX() + 0.5, deck.getY() + 0.5, deck.getZ() + 0.5) < 4) sub = one;
        CosmosClientSmoke.require(sub != null, "The deck must have become a craft in space");
        craft = sub.getUniqueId();
        spot = sub.logicalPose().transformPositionInverse(new Vector3d(deck.getX() + 0.5, deck.getY() + 1.0, deck.getZ() + 0.5));
    }
    private static ServerSubLevel craftOf(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
        return crafts == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel found && !found.isRemoved() ? found : null;
    }

    static void put(ServerPlayer player, Vec3 at, Vec3 velocity) { setOld(player, at, velocity, true, false, OldLayout.NOW); }
    static void aboard(ServerPlayer player) { board(player); }
    static void push(ServerPlayer player, Vec3 burn) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to be pushed");
        var handle = RigidBodyHandle.of(sub);
        Vector3d before = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(burn.x, burn.y, burn.z), new Vector3d());
        Vector3d after = handle.getLinearVelocity(new Vector3d());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: push of %.3f blocks a second at tick %d: the craft went %.3f, %.3f, %.3f and goes %.3f, %.3f, %.3f (in space's own frame)",
                burn.length(), player.serverLevel().getGameTime(), before.x, before.y, before.z, after.x, after.y, after.z));
        player.setDeltaMovement(player.getDeltaMovement().add(burn.scale(1 / 20.0)));
    }
    private static void setOld(ServerPlayer player, Vec3 at, Vec3 velocity, boolean crewed, boolean old, int from) {
        var level = player.serverLevel();
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space");
        var pose = sub.logicalPose();
        Vec3 up = at.normalize();
        var turn = new Quaterniond().rotationTo(0, 1, 0, up.x, up.y, up.z).mul(pose.orientation());
        OldLayout.holdChunks(level, at);
        if (crewed) {
            CraftTracking.leaving(player, level, true);
            ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
            var moved = new Pose3d(pose);
            moved.orientation().set(turn);
            moved.position().set(at.x, at.y, at.z);
            Vector3d there = moved.transformPosition(new Vector3d(spot));
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            player.connection.teleport(there.x + up.x * 0.05, there.y + up.y * 0.05, there.z + up.z * 0.05, 0, 60);
            player.setDeltaMovement(velocity.scale(1 / 20.0));
        }
        var handle = RigidBodyHandle.of(sub);
        handle.teleport(new Vector3d(at.x, at.y, at.z), turn);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate().add(velocity.x, velocity.y, velocity.z),
                handle.getAngularVelocity(new Vector3d()).negate());
        if (crewed) movedAt = player.server.getTickCount();
        if (!old) return;
        var notes = sub.getUserDataTag();
        if (notes == null) { notes = new CompoundTag(); sub.setUserDataTag(notes); }
        noteLayout(notes, from);
        var noted = new CompoundTag();
        noted.putDouble("x", velocity.x);
        noted.putDouble("y", velocity.y);
        noted.putDouble("z", velocity.z);
        notes.put(BeyondTheCosmos.MOD_ID + ":velocity", noted);
        if (crewed) noteLayout(SpaceTravel.data(player), from);
        oldAt = at;
        oldVelocity = velocity;
        oldLayout = from;
        movedBefore = CraftRescale.crafts;
        crossingsBefore = CraftCrossing.crossings;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rescale: craft set as saved in layout %d at %s (%.0f from Earth's middle), %.1f blocks a second%s",
                from, fmt(at), at.length(), velocity.length(), crewed ? ", the player on it" : ", alone"));
    }
    private static void noteLayout(CompoundTag notes, int from) {
        if (from <= 1) notes.remove(OldLayout.NOTE);
        else notes.putInt(OldLayout.NOTE, from);
    }

    private static void markOld(ServerPlayer player, boolean crewed, int from) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in space");
        var v = RigidBodyHandle.of(sub).getLinearVelocity(new Vector3d());
        var p = sub.logicalPose().position();
        var notes = sub.getUserDataTag();
        if (notes == null) { notes = new CompoundTag(); sub.setUserDataTag(notes); }
        noteLayout(notes, from);
        var noted = new CompoundTag();
        noted.putDouble("x", v.x);
        noted.putDouble("y", v.y);
        noted.putDouble("z", v.z);
        notes.put(BeyondTheCosmos.MOD_ID + ":velocity", noted);
        if (crewed) noteLayout(SpaceTravel.data(player), from);
        oldAt = new Vec3(p.x(), p.y(), p.z());
        oldVelocity = new Vec3(v.x, v.y, v.z);
        oldLayout = from;
        movedBefore = CraftRescale.crafts;
        crossingsBefore = CraftCrossing.crossings;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rescale: craft taken as saved in layout %d at %s (%.0f from Earth's middle), %.1f blocks a second%s",
                from, fmt(oldAt), oldAt.length(), oldVelocity.length(), crewed ? ", the player on it" : ", alone"));
    }

    private static void board(ServerPlayer player) {
        var sub = craftOf(player);
        CosmosClientSmoke.require(sub != null, "The craft must be in orbit");
        CraftTracking.send(player, sub);
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
    }

    private static void leave(ServerPlayer player) {
        var level = player.serverLevel();
        CraftTracking.leaving(player, level, true);
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        double over = 1.9 * CelestialBodies.EARTH.halfSize();
        OldLayout.holdChunks(level, new Vec3(0, over, 0));
        player.connection.teleport(0.5, over, 0.5, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static double expectedGrow(Orbit then, double grow) {
        var earth = CelestialBodies.EARTH;
        var kind = Atmosphere.EARTH;
        double halfThen = earth.halfSize() / grow, scaleThen = earth.surfaceScale() * grow;
        if (then.lowest() < halfThen + Atmosphere.topAt(kind, halfThen, scaleThen, Atmosphere.setExit(kind))) return grow;
        return Math.max(grow, (earth.halfSize() + 1.05 * Atmosphere.top(kind)) / then.lowest());
    }
    private static void check(ServerPlayer player, String what, boolean crewed, boolean first) {
        var sub = craftOf(player);
        if (sub == null) { fail(what + ": the craft is gone from space"); return; }
        var handle = RigidBodyHandle.of(sub);
        if (handle == null || !handle.isValid()) { fail(what + ": the craft has no physics"); return; }
        var p = sub.logicalPose().position();
        Vec3 at = new Vec3(p.x(), p.y(), p.z());
        var v = handle.getLinearVelocity(new Vector3d());
        Vec3 velocity = new Vec3(v.x, v.y, v.z);
        Orbit then = Orbit.of(OldLayout.earthMuThen(oldLayout), oldAt, oldVelocity), now = Orbit.of(Gravity.mu(CelestialBodies.EARTH), at, velocity);
        double grow = expectedGrow(then, CelestialBody.ROUND_SIZE / OldLayout.layout(oldLayout).size());
        var earth = CelestialBodies.EARTH;
        double edge = earth.halfSize() + earth.entryClearance();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rescale %s (from layout %d): at %s (%.0f from Earth's middle; it was set %.0f out), %.1f b/s (set %.1f);"
                + " lowest %.0f (was %.0f, x%.3f), highest %.0f (was %.0f, x%.3f); Earth's crossing %.0f out; crafts moved %d, crossings %d (before %d, %d)",
                what, oldLayout, fmt(at), at.length(), oldAt.length(), velocity.length(), oldVelocity.length(), now.lowest(), then.lowest(), now.lowest() / then.lowest(),
                now.highest(), then.highest(), now.highest() / then.highest(), edge, CraftRescale.crafts, CraftCrossing.crossings, movedBefore, crossingsBefore));
        if (first && CraftRescale.crafts != movedBefore + 1) fail(what + ": the craft must have been moved once: " + (CraftRescale.crafts - movedBefore));
        if (Math.abs(now.lowest() / then.lowest() - grow) > 0.02 * grow || Math.abs(now.highest() / then.highest() - grow) > 0.02 * grow)
            fail(what + String.format(Locale.ROOT, ": its orbit must be %.2f times as big: lowest x%.3f, highest x%.3f", grow, now.lowest() / then.lowest(), now.highest() / then.highest()));
        if (now.lowest() < edge) fail(what + ": its orbit must stay clear of Earth's crossing: lowest " + Math.round(now.lowest()));
        if (CraftCrossing.crossings != crossingsBefore) fail(what + ": nothing may have crossed into a world");
        var notes = sub.getUserDataTag();
        if (notes == null || notes.getInt(OldLayout.NOTE) != OldLayout.NOW) fail(what + ": the craft must be noted with the layout");
        if (crewed) {
            Vector3d onIt = sub.logicalPose().transformPosition(new Vector3d(spot));
            double off = player.position().distanceTo(new Vec3(onIt.x, onIt.y, onIt.z));
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: rescale %s: the player %.2f blocks from their spot on the deck, in %s, noted %d",
                    what, off, player.level().dimension().location(), SpaceTravel.data(player).getInt(OldLayout.NOTE)));
            if (!player.level().dimension().equals(CelestialBodies.SPACE)) fail(what + ": the player must still be in space");
            if (off > 3 + velocity.length() * 0.25) fail(what + String.format(Locale.ROOT, ": the player must still be with the craft (%.1f blocks off it)", off));
            if (SpaceTravel.data(player).getInt(OldLayout.NOTE) != OldLayout.NOW) fail(what + ": the player must be noted with the layout");
        }
    }
    private static String fmt(Vec3 v) { return String.format(Locale.ROOT, "(%.0f, %.0f, %.0f)", v.x, v.y, v.z); }

    private RescaleSmoke() {}
}
