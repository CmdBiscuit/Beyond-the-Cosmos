package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.SpaceClock;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CraftClock;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.Rails;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceShift;
import com.beyondthecosmos.space.SpaceSlots;
import com.beyondthecosmos.space.sable.CraftCrossing;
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
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.system.ticket.PhysicsChunkTicketManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** A craft coming down from space onto a world with the player aboard. */
final class CraftLandingSmoke {
    private record Landing(CelestialBody world, double speed, double height, double along, boolean deep) {
        Landing(CelestialBody world, double speed) { this(world, speed, 6, 0, false); }
        Landing(CelestialBody world, double speed, double height, double along) { this(world, speed, height, along, false); }
    }
    private static final Landing EARTH_GROUND = new Landing(CelestialBodies.EARTH, 2, 6, -183), EARTH_SEA = new Landing(CelestialBodies.EARTH, 2);
    private static final boolean FAST = "craftland-fast-round".equals(System.getProperty("beyondthecosmos.smoke.only"));
    private static final boolean EARTH_ONLY = "craftland-earth-round".equals(System.getProperty("beyondthecosmos.smoke.only"));
    private static final boolean RAILS = "craftland-rails-round".equals(System.getProperty("beyondthecosmos.smoke.only"));
    private static final boolean HIGH = RAILS || "craftland-high-round".equals(System.getProperty("beyondthecosmos.smoke.only"));
    private static final boolean ICY = System.getProperty("beyondthecosmos.smoke.only", "").startsWith("craftland-icy");
    private static final boolean ICY_DEEP = System.getProperty("beyondthecosmos.smoke.only", "").startsWith("craftland-icydeep");
    private static final boolean MOON_WORLDS = System.getProperty("beyondthecosmos.smoke.only", "").startsWith("craftland-moonworlds");
    private static final int REST_WITHIN = 3600;
    private static volatile SpaceFrame.Slot from;
    private static volatile boolean deepLast;
    private static int shiftAskedAt, deepFor;
    private static double farthestOff;

    private static double clearHeight;
    private static volatile boolean railedLast;
    private static volatile String slotLast = "";
    private static final List<Landing> LANDINGS = ICY_DEEP
            ? List.of(new Landing(CelestialBodies.DIONE, 20, 300, 0, true), new Landing(CelestialBodies.RHEA, 20, 300, 0, true))
            : ICY
            ? List.of(new Landing(CelestialBodies.RHEA, 20), new Landing(CelestialBodies.DIONE, 20), new Landing(CelestialBodies.IAPETUS, 20),
                    new Landing(CelestialBodies.DIONE, 20, 300, 0, true), new Landing(CelestialBodies.RHEA, 20, 300, 0, true))
            : MOON_WORLDS
            ? List.of(new Landing(CelestialBodies.IO, 20), new Landing(CelestialBodies.EUROPA, 20), new Landing(CelestialBodies.GANYMEDE, 20),
                    new Landing(CelestialBodies.CALLISTO, 20), new Landing(CelestialBodies.TITAN, 20),
                    new Landing(CelestialBodies.IO, 20, 300, 0, true), new Landing(CelestialBodies.TITAN, 20, 300, 0, true))
            : HIGH
            ? List.of(new Landing(CelestialBodies.MOON, 300, 6000, 9000), new Landing(CelestialBodies.MERCURY, 300, 6000, 0),
                    new Landing(CelestialBodies.MARS, 300, -1, 0), new Landing(CelestialBodies.EARTH, 150, -1, -183))
            : FAST
            ? List.of(new Landing(CelestialBodies.MOON, 300), new Landing(CelestialBodies.MOON, 800, 2400, 3000),
                    new Landing(CelestialBodies.MOON, 1200, 3600, 6000))
            : EARTH_ONLY ? List.of(EARTH_GROUND, EARTH_SEA)
            : List.of(EARTH_GROUND, EARTH_SEA, new Landing(CelestialBodies.MOON, 1), new Landing(CelestialBodies.MOON, 4),
                    new Landing(CelestialBodies.MOON, 10), new Landing(CelestialBodies.MERCURY, 2), new Landing(CelestialBodies.MARS, 2),
                    new Landing(CelestialBodies.MOON, 300));
    private static int step, ticks, landing, inSpaceSince, aboardFor, crossedAt, shot, setupTries;
    private static volatile int movedAt = -1, crossingsAtMove;
    private static volatile UUID holdingFor;
    private static boolean afreshAsked;
    private static int waitingFor;
    private static final int[] SHOTS = {950, 700, 450, 260};
    private static volatile UUID craft;
    private static BlockPos deck;
    private static final List<String> FAILURES = new ArrayList<>();

    private static volatile boolean watching, resting;
    private static volatile int restTicks, fallTicks;
    private static volatile double arrivedY, arrivedSpeed, deepest, impactSpeed, finalGap, playerGap, speedNow;
    private static volatile double deepestUnderSurface, floatGap, waterDepth;

    private static Vec3 lastPlace;
    private static ResourceKey<Level> lastWorld;
    private static boolean jumpSeen;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        CosmosClientSmoke.settingUp = step != 1 || ticks < 3;
        Landing now = LANDINGS.get(landing);
        Vec3 here = game.player.position();
        boolean besideMoon = now.deep() && game.level.dimension().equals(CelestialBodies.SPACE);
        if (besideMoon && step == 1 && crossedAt == 0 && ticks > 1) {
            var crafts = SubLevelContainer.getContainer(game.level);
            var known = crafts == null || craft == null ? null : crafts.getSubLevel(craft);
            if (known != null) {
                var p = known.logicalPose().position();
                double off = here.distanceTo(new Vec3(p.x(), p.y(), p.z()));
                if (off > 8 && off > farthestOff) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing: beside %s (tick %d) the player's game has them %.1f blocks from the craft's middle: player %s, craft %.1f %.1f %.1f",
                        now.world().id(), ticks, off, here, p.x(), p.y(), p.z()));
                farthestOff = Math.max(farthestOff, off);
            }
        }
        if (step == 1 && !jumpSeen && ticks > 1 && (here.x >= SpaceSlots.PLOT_CORNER && here.z >= SpaceSlots.PLOT_CORNER
                || lastPlace != null && game.level.dimension() == lastWorld && here.distanceTo(lastPlace) > 500 && !betweenSlots(game, here) && !besideMoon)) {
            jumpSeen = true;
            FAILURES.add(String.format(Locale.ROOT, "%s at %.0f: the player's game put them at %s (%.0f blocks from where they were the tick before, in %s)",
                    now.world().id(), now.speed(), here, lastPlace == null ? Double.NaN : here.distanceTo(lastPlace), game.level.dimension().location()));
        }
        if (FAST && step == 1 && (crossedAt == 0 || ticks <= crossedAt + 40)) trace(game);
        if (now.deep() && step == 1 && crossedAt == 0 && ticks <= 60) trace(game);
        if (lastPlace != null && here.distanceTo(lastPlace) > 500) {
            var held = ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel();
            var crafts = SubLevelContainer.getContainer(game.level);
            var known = crafts == null || craft == null ? null : crafts.getSubLevel(craft);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing: the player jumped %.0f blocks in a tick, from %s to %s, in %s (step %d, tick %d);"
                    + " held to %s; the craft %s", here.distanceTo(lastPlace), lastPlace, here, game.level.dimension().location(), step, ticks, held,
                    known == null ? "unknown to the game" : "drawn at " + known.logicalPose().position()));
        }
        lastPlace = here;
        lastWorld = game.level.dimension();
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    inSpaceSince = 0;
                    aboardFor = 0;
                    shiftAskedAt = 0;
                    deepFor = 0;
                    craft = null;
                    above = null;
                    movedAt = -1;
                    holdingFor = null;
                    afreshAsked = false;
                    waitingFor = 0;
                    CosmosClientSmoke.server(player -> goAbove(player, now.world()));
                }
                if (shiftAskedAt > 0) {
                    boolean there = SpaceFrame.at(game.player.position()).deep() && SableCrew.aboard(game.player);
                    deepFor = there ? deepFor + 1 : 0;
                    CosmosClientSmoke.require(ticks < shiftAskedAt + 900, "Over " + now.world().id() + " the craft with the player aboard was never moved into the deep slot: shifts on the server "
                            + SpaceShift.shifts + ", given up " + SpaceShift.givenUp + "; the player's game has them in slot "
                            + SpaceFrame.at(game.player.position()).id() + ", aboard " + SableCrew.aboard(game.player));
                    if (deepFor > 40) {
                        System.out.println("COSMOS_SMOKE: craft landing: over " + now.world().id() + " the craft and the player are in deep space's slot "
                                + SpaceFrame.at(game.player.position()).id() + ", " + (ticks - shiftAskedAt) + " ticks after the move was asked for");
                        game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                        step = 1;
                        ticks = 0;
                        setupTries = 0;
                    }
                    return false;
                }
                Vec3 target = above;
                if (inSpaceSince == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE) && target != null
                        && Math.hypot(game.player.getX() - target.x, game.player.getZ() - target.z) < 128) inSpaceSince = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space over " + now.world().id());
                if (inSpaceSince == 0) return false;
                int lead = Integer.getInteger("beyondthecosmos.smoke.warp", 1) > 1 ? 200 : 40;
                if (ticks == inSpaceSince + lead) CosmosClientSmoke.server(CraftLandingSmoke::build);
                if (ticks == inSpaceSince + lead + 5) CosmosClientSmoke.server(CraftLandingSmoke::hover);
                if (ticks == inSpaceSince + lead + 10) CosmosClientSmoke.server(CraftLandingSmoke::moveOut);
                if (!afreshAsked && ticks > inSpaceSince + lead + 10) {
                    UUID id = craft;
                    var crafts = SubLevelContainer.getContainer(game.level);
                    UUID frozen = ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel();
                    waitingFor = id != null && id.equals(frozen) && (crafts == null || crafts.getSubLevel(id) == null) ? waitingFor + 1 : 0;
                    boolean moved = movedAt >= 0 && CosmosClientSmoke.serverTick() >= movedAt + 2;
                    if (moved && (waitingFor >= 2 || ticks >= inSpaceSince + lead + 20)) {
                        afreshAsked = true;
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing: over %s the craft sent to the player's game afresh %d ticks after its move out (%s; the server at its tick %d, the move made in %d)",
                                now.world().id(), ticks - inSpaceSince - lead - 10, waitingFor >= 2 ? "held for it there " + waitingFor + " ticks" : "NOT seen held for it there",
                                CosmosClientSmoke.serverTick(), movedAt));
                        CosmosClientSmoke.server(CraftLandingSmoke::board);
                    }
                }
                if (afreshAsked && ticks > inSpaceSince + lead + 20 && craft != null && SableCrew.aboard(game.player)) aboardFor++;
                else aboardFor = 0;
                if (aboardFor > 20 && ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel() == null) {
                    if (now.deep()) {
                        shiftAskedAt = ticks;
                        CosmosClientSmoke.server(CraftLandingSmoke::intoDeep);
                        return false;
                    }
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    step = 1;
                    ticks = 0;
                    setupTries = 0;
                    return false;
                }
                if (ticks == inSpaceSince + lead + 110 && setupTries < 2) {
                    setupTries++;
                    System.out.println("COSMOS_SMOKE: craft landing: over " + now.world().id() + " the player never boarded the deck; setting it up again");
                    ticks = 0;
                    return false;
                }
                CosmosClientSmoke.require(ticks < inSpaceSince + lead + 360, "Over " + now.world().id() + " the deck never became a craft with the player on it");
            }
            case 1 -> {
                if (ticks == 1) {
                    shot = 0;
                    jumpSeen = false;
                    watching = false;
                    resting = false;
                    restTicks = 0;
                    fallTicks = 0;
                    deepest = Double.MAX_VALUE;
                    deepestUnderSurface = Double.MAX_VALUE;
                    farthestOff = 0;
                    floatGap = Double.NaN;
                    waterDepth = Double.NaN;
                    impactSpeed = 0;
                    crossedAt = 0;
                    slotLast = "";
                    railedLast = false;
                    Rails.always = RAILS;
                    CosmosClientSmoke.server(player -> sendDown(player, now));
                }
                if (crossedAt == 0 && game.level.dimension().equals(now.world().surfaceDimension())) {
                    crossedAt = ticks;
                    farSeen = false;
                    lastDrawn = null;
                    MOVES.clear();
                    stillTicks = 0;
                    CosmosClientSmoke.server(player -> watching = true);
                }
                if (crossedAt > 0 && ticks < crossedAt + 60) watchArrival(game, ticks - crossedAt);
                if (crossedAt == 0 && ticks % 20 == 0) CosmosClientSmoke.server(player -> approachLine(player, now, ticks));
                if ((HIGH || ICY || MOON_WORLDS) && crossedAt == 0 && ticks % 5 == 0) CosmosClientSmoke.server(CraftLandingSmoke::slotNow);
                if (crossedAt == 0 && ticks % 20 == 10) drawnBehind(game, now);
                CosmosClientSmoke.require(crossedAt > 0 || ticks < (HIGH ? 6000 : ICY || MOON_WORLDS ? 2400 : 600), "The craft never came down into " + now.world().id());
                if (crossedAt > 0 && shot < SHOTS.length && game.player.getY() < SHOTS[shot] && !CosmosClientSmoke.capturing())
                    CosmosClientSmoke.capture(String.format(Locale.ROOT, "craft-landing-%d-%s-y%04d.png", landing, now.world().id(), SHOTS[shot++]));
                if (crossedAt > 0 && ticks % 40 == 0) System.out.println(String.format(Locale.ROOT,
                        "COSMOS_SMOKE: craft landing on %s at %.0f: player at %s, %.1f blocks a second, lowest %.1f over the solid ground so far"
                        + " (%.1f over the surface, water or ground)", now.world().id(), now.speed(), game.player.position(), speedNow, deepest, deepestUnderSurface));
                if (crossedAt > 0 && (resting || ticks > crossedAt + REST_WITHIN)) {
                    watching = false;
                    CosmosClientSmoke.capture("craft-landing-" + landing + "-" + now.world().id() + ".png");
                    judge(now, ticks > crossedAt + REST_WITHIN);
                    step = 2;
                    ticks = 0;
                }
            }
            case 2 -> {
                if (ticks == 1 && RAILS) Rails.always = false;
                if (ticks == 5) CosmosClientSmoke.server(CraftLandingSmoke::removeCraft);
                if (ticks > (FAST ? 60 : 10)) {
                    step = 0;
                    ticks = 0;
                    if (++landing == LANDINGS.size()) {
                        DeepSpace.paused = false;
                        game.options.setCameraType(CameraType.FIRST_PERSON);
                        CosmosClientSmoke.require(FAILURES.isEmpty(), "Crafts coming down onto worlds: " + String.join("; ", FAILURES));
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void drawnBehind(Minecraft game, Landing landing) {
        var crafts = SubLevelContainer.getContainer(game.level);
        if (!(crafts instanceof ClientSubLevelContainer client) || craft == null
                || !(crafts.getSubLevel(craft) instanceof ClientSubLevel on)) return;
        var state = client.getInterpolation();
        float partial = game.getTimer().getGameTimeDeltaPartialTick(false);
        double drawn = CraftClock.gameTime(game.level.dimension(),
                state.lastInterpolationTick + (state.mostRecentInterpolationTick - state.lastInterpolationTick) * partial);
        if (!Double.isFinite(drawn)) {
            FAILURES.add("over " + landing.world().id() + " the game was never told which game tick Sable's places for crafts stand for");
            return;
        }
        double clock = game.level.getGameTime() + (double) partial;
        double speed = Double.NaN;
        synchronized (on.getInterpolator().buffer) {
            var buffer = new ArrayList<>(on.getInterpolator().buffer);
            if (buffer.size() >= 2) {
                var a = buffer.get(buffer.size() - 2);
                var b = buffer.get(buffer.size() - 1);
                double ticks = b.gameTick() - a.gameTick();
                if (ticks > 0) speed = new Vec3(b.pose().position().x() - a.pose().position().x(), b.pose().position().y() - a.pose().position().y(),
                        b.pose().position().z() - a.pose().position().z()).length() / ticks * 20;
            }
        }
        double world = landing.world().orbitalVelocity(clock).length() * 20;
        double sky = SpaceClock.drawn(game.level, partial);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing on %s: drawn %.2f ticks behind the game's clock, going %.0f blocks a second"
                + " in space (the world %.0f); the sky drawn %.2f ticks behind it: the worlds look %.1f blocks off it (%.1f at the game's clock)",
                landing.world().id(), clock - drawn, speed, world, clock - sky, speed * Math.abs(sky - drawn) / 20, speed * (clock - drawn) / 20));
        if (Math.abs(sky - drawn) > 0.5) FAILURES.add(String.format(Locale.ROOT, "over %s the sky was drawn %.2f ticks off the craft (%.0f blocks)",
                landing.world().id(), sky - drawn, speed * Math.abs(sky - drawn) / 20));
    }

    private static boolean farSeen;
    private static Vec3 lastDrawn;
    private static final List<Double> MOVES = new ArrayList<>();
    private static final int WATCHED = 12;
    private static int stillTicks;

    private static void watchArrival(Minecraft game, int across) {
        var crafts = SubLevelContainer.getContainer(game.level);
        if (crafts == null || craft == null || !(crafts.getSubLevel(craft) instanceof ClientSubLevel on)) return;
        var at = on.logicalPose().position();
        Vec3 drawn = new Vec3(at.x(), at.y(), at.z());
        if (lastDrawn != null && across <= WATCHED) MOVES.add(drawn.distanceTo(lastDrawn));
        lastDrawn = drawn;
        double apart = game.player.position().distanceTo(drawn);
        boolean far = apart >= 50 && !farSeen;
        farSeen |= far;
        if (!far && (across != WATCHED || MOVES.size() < 4)) return;
        List<Double> sorted = new ArrayList<>(MOVES);
        sorted.sort(null);
        double usual = sorted.isEmpty() ? 0 : sorted.get(sorted.size() / 2);
        double still = usual * 0.25 / CosmosClientSmoke.warped();
        if (across == WATCHED) stillTicks = (int) MOVES.stream().filter(move -> move < still).count();
        StringBuilder held = new StringBuilder();
        synchronized (on.getInterpolator().buffer) {
            for (var snapshot : on.getInterpolator().buffer)
                held.append(String.format(Locale.ROOT, " [%d: %.1f %.1f %.1f]", snapshot.gameTick(), snapshot.pose().position().x(),
                        snapshot.pose().position().y(), snapshot.pose().position().z()));
        }
        var state = ((ClientSubLevelContainer) crafts).getInterpolation();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing: %d ticks across, the craft drawn %.0f blocks from the player,"
                + " standing still %d of its first %d ticks (each tick it moved %.2f blocks: %s; player %s, craft %.1f %.1f %.1f); pointer %.2f;"
                + " Sable's positions of it:%s", across, apart, stillTicks, MOVES.size(), usual,
                MOVES.stream().map(move -> String.format(Locale.ROOT, "%.2f", move)).toList(), game.player.position(), at.x(), at.y(), at.z(),
                state.getTickPointer(), held));
    }

    private static volatile Vec3 above;
    private static volatile double landingX;
    private static double landingX(CelestialBody world, long time) {
        double width = 2 * world.halfSize() * world.surfaceScale(), top = CubeFace.TOP.ordinal() * width + 0.5;
        if (world == CelestialBodies.EARTH) return top;
        double alt = world.surfaceAltitude(world.entryClearance() + 6);
        double best = top, nearest = Double.MAX_VALUE;
        if (PlanetShape.round()) {
            double lap = 2 * Math.PI * world.halfSize() * world.surfaceScale();
            for (int i = 0; i < 720; i++) {
                double x = top + lap * i / 720, off = Math.abs(world.spacePosition(new Vec3(x, alt, 0.5), time).y);
                if (off < nearest) { nearest = off; best = x; }
            }
            return best;
        }
        for (int face = 0; face < 6; face++) for (int i = 0; i <= 60; i++) {
            double x = face * width + (i / 60.0 - 0.5) * 0.8 * width + 0.5, off = Math.abs(world.spacePosition(new Vec3(x, alt, 0.5), time).y);
            if (off < nearest) { nearest = off; best = x; }
        }
        return best;
    }
    private static void turnEarthLevel(ServerPlayer player, long time) {
        var earth = CelestialBodies.EARTH;
        Vec3 ground = new Vec3(landingX, earth.surfaceAltitude(earth.entryClearance() + 6), 0.5);
        long best = 0;
        double least = Double.MAX_VALUE, height = 0;
        for (long day = 0; day < 24_000; day++) {
            double[] found = CelestialBodies.atDayTime(time, day, () -> {
                Vec3 middle = earth.center(time), place = earth.spacePosition(ground, time);
                return new double[] {place.y, place.subtract(middle).normalize().dot(CelestialBodies.sunPosition(time).subtract(middle).normalize())};
            });
            double off = Math.abs(found[0]) + (found[1] < -0.1 ? 1.0E7 : 0);
            if (off < least) { least = off; best = day; height = found[0]; }
        }
        long before = player.server.overworld().getDayTime();
        player.server.overworld().setDayTime(best);
        CelestialBodies.serverDayClock(time, best, player.server.overworld().getGameRules().getBoolean(GameRules.RULE_DAYLIGHT));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing: Earth turned to day time %d (it was %d) so ground x %.1f stands %.0f blocks from space's middle height",
                best, Math.floorMod(before, 24_000L), landingX, height));
        CosmosClientSmoke.require(Math.abs(height) < 1500, "No time of day has Earth's landing spot level with space's middle height: " + height);
    }
    private static Vector3d spot;

    private static void goAbove(ServerPlayer player, CelestialBody world) {
        removeAll(player.server);
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        {
            long month = CelestialBodies.moonMonth();
            CelestialBodies.moonClockShift = world == CelestialBodies.MOON ? Math.floorMod(Math.round(month / 4.0 - space.getGameTime()), month) : 0;
        }
        landingX = landingX(world, space.getGameTime()) + LANDINGS.get(landing).along();
        if (world == CelestialBodies.EARTH) turnEarthLevel(player, space.getGameTime());
        if (LANDINGS.get(landing).height() < 0) {
            clearHeight = clearHeight(world, space.getGameTime());
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing onto %s: from %.0f blocks over where you cross into it, 4,000 over its air", world.id(), clearHeight));
        }
        Vec3 over = above(world, space.getGameTime());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing onto %s at ground x %.1f: over it in space at %.0f %.0f %.0f (game time %d)",
                world.id(), landingX, over.x, over.y, over.z, space.getGameTime()));
        if (LANDINGS.get(landing).equals(EARTH_GROUND) || HIGH && world == CelestialBodies.EARTH) fellTrees(player.server.getLevel(world.surfaceDimension()), landingX, 0.5, 24);
        Vec3 out = over.subtract(world.center(space.getGameTime())).multiply(1, 0, 1);
        Vec3 side = over.add(out.lengthSqr() < 1 ? new Vec3(3000, 0, 0) : out.normalize().scale(3000));
        DeepSpace.paused = false;
        from = SpaceFrame.of(world);
        side = from.toLocal(side, space.getGameTime());
        Vec3 build = new Vec3(Math.floor(side.x) + 0.5, Math.clamp(Math.floor(over.y), -1990, 1990) + 0.01, Math.floor(side.z) + 0.5);
        player.teleportTo(space, build.x, build.y, build.z, Set.of(), 0, 60);
        player.setDeltaMovement(Vec3.ZERO);
        above = build;
    }

    private static void fellTrees(ServerLevel level, double x, double z, int radius) {
        var generator = level.getChunkSource().getGenerator();
        var random = level.getChunkSource().randomState();
        var pos = new BlockPos.MutableBlockPos();
        int middleX = (int) Math.floor(x), middleZ = (int) Math.floor(z), felled = 0;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            int bx = middleX + dx, bz = middleZ + dz;
            level.getChunk(bx >> 4, bz >> 4);
            int ground = generator.getBaseHeight(bx, bz, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
            for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz); y >= ground; y--) {
                pos.set(bx, y, bz);
                if (level.getBlockState(pos).isAir()) continue;
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                felled++;
            }
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing: %d blocks taken away over the ground round %.1f, %.1f in %s",
                felled, x, z, level.dimension().location()));
    }

    private static Vec3 above(CelestialBody world, long time) {
        double height = LANDINGS.get(landing).height();
        return world.spacePosition(new Vec3(landingX, world.surfaceAltitude(world.entryClearance() + (height < 0 ? clearHeight : height)), 0.5), time);
    }
    private static double clearHeight(CelestialBody world, long time) {
        for (double height = 500; height < 200_000; height += 500) {
            Vec3 place = world.spacePosition(new Vec3(landingX, world.surfaceAltitude(world.entryClearance() + height), 0.5), time);
            if (!Atmosphere.inAir(world, place, time)) return height + 4000;
        }
        return 204_000;
    }

    private static void trace(Minecraft game) {
        var player = game.player;
        UUID frozen = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
        UUID aboard = SableCrew.craftAboard(player);
        var crafts = SubLevelContainer.getContainer(game.level);
        String drawn = "unknown to the game";
        if (crafts != null && craft != null && crafts.getSubLevel(craft) instanceof ClientSubLevel on) {
            var p = on.logicalPose().position();
            var l = on.lastPose().position();
            int held;
            synchronized (on.getInterpolator().buffer) { held = on.getInterpolator().buffer.size(); }
            var state = ((ClientSubLevelContainer) crafts).getInterpolation();
            drawn = String.format(Locale.ROOT, "at %.1f %.1f %.1f (last %.1f %.1f %.1f, %.0f from the player), %d places held, finalized %s, pointer %.2f",
                    p.x(), p.y(), p.z(), l.x(), l.y(), l.z(), player.position().distanceTo(new Vec3(p.x(), p.y(), p.z())), held, on.isFinalized(),
                    state == null ? Double.NaN : state.getTickPointer());
        }
        long clock = System.nanoTime();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft trace %d (%.0f ms after the last, its chunk %s): %s, player %.1f %.1f %.1f going %.0f a second, held to %s, aboard %s; the craft %s",
                ticks, tracedAt == 0 ? 0 : (clock - tracedAt) / 1e6, game.level.hasChunkAt(player.getBlockX(), player.getBlockZ()) ? "in" : "NOT in the game",
                game.level.dimension().location().getPath(), player.getX(), player.getY(), player.getZ(), player.getDeltaMovement().length() * 20,
                frozen == null ? "-" : frozen.toString().substring(0, 8), aboard == null ? "-" : aboard.toString().substring(0, 8), drawn));
        tracedAt = clock;
    }
    private static long tracedAt;

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        deck = BlockPos.containing(player.position()).below();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
            level.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                deck.getX() - 2, deck.getY(), deck.getZ() - 2, deck.getX() + 2, deck.getY(), deck.getZ() + 2));
        holdStart(player, 20);
    }
    private static void intoDeep(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        long time = space.getGameTime();
        var crafts = SubLevelContainer.getContainer(space);
        var sub = crafts == null || craft == null ? null : crafts.getSubLevel(craft);
        CosmosClientSmoke.require(sub != null, "The craft must be in space over " + LANDINGS.get(landing).world().id() + " to be moved into a deep slot");
        var at = sub.logicalPose().position();
        Vec3 truly = from.toTrue(new Vec3(at.x(), at.y(), at.z()), time);
        for (var old : SpaceSlots.open(player.server)) SpaceSlots.close(player.server, old);
        var opened = SpaceSlots.open(player.server, truly);
        CosmosClientSmoke.require(opened != null, "No deep slot is free for the landing onto " + LANDINGS.get(landing).world().id());
        SpaceShift.request(player, opened);
        from = opened;
        craftsNow(player, "asked out of the moon's own slot into deep space's " + opened.id());
    }
    private static void craftsNow(ServerPlayer player, String when) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var world = player.server.getLevel(LANDINGS.get(landing).world().surfaceDimension());
        StringBuilder said = new StringBuilder();
        for (var level : new ServerLevel[] {space, world}) {
            var crafts = level == null ? null : SubLevelContainer.getContainer(level);
            said.append("; in ").append(level == null ? "?" : level.dimension().location().getPath()).append(' ').append(crafts == null ? "no crafts' list" : crafts.getAllSubLevels().size() + " craft(s)");
            if (crafts != null) for (var any : crafts.getAllSubLevels()) {
                var p = any.logicalPose().position();
                said.append(String.format(Locale.ROOT, " [%.0f %.0f %.0f, slot %s]", p.x(), p.y(), p.z(),
                        level == space ? SpaceFrame.at(new Vec3(p.x(), p.y(), p.z())).id() : "-"));
            }
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing (game time %d): %s: the player at %.0f %.0f %.0f in %s (slot %s)%s", space.getGameTime(), when,
                player.getX(), player.getY(), player.getZ(), player.level().dimension().location().getPath(),
                player.level() == space ? SpaceFrame.at(player.position()).id() : "-", said));
    }

    private static void hover(ServerPlayer player) {
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.connection.teleport(player.getX(), player.getY() + 3, player.getZ(), player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static final TicketType<ChunkPos> START = TicketType.create(
            "beyondthecosmos_test_landing_start", Comparator.comparingLong(ChunkPos::toLong), 100);
    private static void holdStart(ServerPlayer player, int ahead) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        CelestialBody world = LANDINGS.get(landing).world();
        long time = space.getGameTime();
        var chunks = space.getChunkSource();
        var held = new HashSet<ChunkPos>();
        for (int t = 0; t <= ahead; t += 2) {
            Vec3 start = from.toLocal(above(world, time + t), time + t);
            held.add(new ChunkPos(BlockPos.containing(start)));
        }
        for (var pos : held) chunks.addRegionTicket(START, pos, 2, pos);
    }

    private static void moveOut(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        CosmosClientSmoke.require(crafts != null && crafts.getAllSubLevels().size() == 1, "The deck must have become one craft in space: "
                + (crafts == null ? "no crafts there" : crafts.getAllSubLevels().size() + " crafts"));
        var sub = (ServerSubLevel) crafts.getAllSubLevels().getFirst();
        craft = sub.getUniqueId();
        var pose = sub.logicalPose();
        CelestialBody world = LANDINGS.get(landing).world();
        long time = level.getGameTime();
        var slot = from;
        Vec3 over = above(world, time);
        above = slot.toLocal(over, time);
        spot = pose.transformPositionInverse(new Vector3d(deck.getX() + 0.5, deck.getY() + 1.0, deck.getZ() + 0.5));
        CraftTracking.leaving(player, level, true);
        sub.getTrackingPlayers().add(player.getGameProfile().getId());
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        Vec3 up = world.upAt(over, time);
        var turn = new Quaterniond().rotationTo(0, 1, 0, up.x, up.y, up.z).mul(pose.orientation());
        var moved = new Pose3d(pose);
        moved.orientation().set(turn);
        Vector3d at = moved.transformPosition(new Vector3d(spot));
        moved.position().add(above.x - at.x, above.y - at.y, above.z - at.z);
        at = moved.transformPosition(new Vector3d(spot));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.connection.teleport(at.x + up.x * 0.05, at.y + up.y * 0.05, at.z + up.z * 0.05, 0, 60);
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
        var handle = RigidBodyHandle.of(sub);
        handle.teleport(new Vector3d(moved.position()), turn);
        Vec3 with = slot.localVelocity(world.pointVelocity(over, time).scale(20), time);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate().add(with.x, with.y, with.z), handle.getAngularVelocity(new Vector3d()).negate());
        holdStart(player, 30);
        movedAt = player.server.getTickCount();
        holdingFor = player.getUUID();
        crossingsAtMove = CraftCrossing.crossings;
        int cold = 0, under = 0;
        for (int cx = Mth.floor(above.x - 9) >> 4; cx <= Mth.floor(above.x + 9) >> 4; cx++)
            for (int cz = Mth.floor(above.z - 9) >> 4; cz <= Mth.floor(above.z + 9) >> 4; cz++) {
                under++;
                if (!PhysicsChunkTicketManager.isChunkLoadedEnough(level, cx, cz)) cold++;
            }
        if (cold > 0) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing: over %s the deck moved out to its start with %d of the %d chunks round it out of Sable's ticking range (game time %d)",
                world.id(), cold, under, time));
    }

    private static void keepWithCraft(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null || player.level() != space ? null : SubLevelContainer.getContainer(space);
        var sub = crafts == null || craft == null ? null : crafts.getSubLevel(craft);
        if (sub == null || spot == null) return;
        Vector3d there = sub.logicalPose().transformPosition(new Vector3d(spot));
        player.setPos(there.x, there.y, there.z);
    }

    private static void board(ServerPlayer player) {
        holdingFor = null;
        var level = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = level == null ? null : SubLevelContainer.getContainer(level);
        var sub = crafts == null || craft == null ? null : (ServerSubLevel) crafts.getSubLevel(craft);
        CelestialBody world = LANDINGS.get(landing).world();
        long time = level.getGameTime();
        if (sub == null) {
            var surface = player.server.getLevel(world.surfaceDimension());
            var across = surface == null ? null : SubLevelContainer.getContainer(surface);
            var there = across == null ? null : across.getSubLevel(craft);
            System.out.println("COSMOS_SMOKE: craft landing: at boarding the craft is gone from space ("
                    + (crafts != null && craft != null && crafts.getHoldingChunkMap().getHoldingSubLevel(craft) != null ? "put away by Sable there" : "not put away there")
                    + "); in " + world.id() + ": " + (there == null ? across != null && craft != null && across.getHoldingChunkMap().getHoldingSubLevel(craft) != null ? "put away there" : "no"
                    : "yes, at " + there.logicalPose().position()) + "; crafts' crossings since its move out: "
                    + (CraftCrossing.crossings - crossingsAtMove) + "; the player in " + player.level().dimension().location());
        } else {
            var p = sub.logicalPose().position();
            Vec3 place = new Vec3(p.x(), p.y(), p.z());
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing: at boarding the craft is %.2f / %.2f / %.2f over the crossing by the world a tick"
                    + " before, at and after game time %d (6 when moved out, %d of the server's ticks before)", world.distanceToSurface(CosmosClientSmoke.truly(place, time - 1), time - 1) - world.entryClearance(),
                    world.distanceToSurface(CosmosClientSmoke.truly(place, time), time) - world.entryClearance(),
                    world.distanceToSurface(CosmosClientSmoke.truly(place, time + 1), time + 1) - world.entryClearance(), time, player.server.getTickCount() - movedAt));
        }
        CosmosClientSmoke.require(sub != null, "The craft must be over the world in space");
        CosmosClientSmoke.require(player.level() == level, "The player must still be in space to board the deck over " + world.id() + ", but is in "
                + player.level().dimension().location() + " at " + player.position());
        keepWithCraft(player);
        player.setDeltaMovement(Vec3.ZERO);
        sub.getTrackingPlayers().remove(player.getGameProfile().getId());
        CraftTracking.send(player, sub);
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
    }

    private static boolean betweenSlots(Minecraft game, Vec3 here) {
        return game.level.dimension().equals(CelestialBodies.SPACE)
                && !SpaceFrame.at(here).id().equals(SpaceFrame.at(lastPlace).id());
    }
    private static void slotNow(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = SubLevelContainer.getContainer(space);
        var sub = crafts == null || craft == null ? null : crafts.getSubLevel(craft);
        if (sub == null) return;
        var at = sub.logicalPose().position();
        var slot = SpaceFrame.at(new Vec3(at.x(), at.y(), at.z()));
        if (!slot.id().equals(slotLast)) System.out.println("COSMOS_SMOKE: craft landing: the craft in slot " + slot.id() + (slot.rail() != null ? " (on a rail)" : ""));
        slotLast = slot.id();
        railedLast = slot.rail() != null;
        deepLast = slot.deep();
    }
    private static void sendDown(ServerPlayer player, Landing landing) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = SubLevelContainer.getContainer(space);
        var sub = crafts == null ? null : (ServerSubLevel) crafts.getSubLevel(craft);
        CosmosClientSmoke.require(sub != null, "The craft must be in space over " + landing.world().id());
        var at = sub.logicalPose().position();
        Vec3 down = landing.world().upAt(CosmosClientSmoke.truly(new Vec3(at.x(), at.y(), at.z()), space.getGameTime()), space.getGameTime()).scale(-landing.speed());
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(down.x, down.y, down.z), new Vector3d());
        DeepSpace.paused = false;
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnServer {
        static volatile double longestPause;
        static volatile double longestDown;
        static final double[] PAUSES = new double[16];
        private static int crossingsSeen = -1, ticksSince;
        private static long lastTickStart;

        @SubscribeEvent static void tickBegins(ServerTickEvent.Pre event) {
            long now = System.nanoTime();
            int crossings = CraftCrossing.crossings;
            if (crossings != crossingsSeen) {
                crossingsSeen = crossings;
                ticksSince = 0;
                longestPause = 0;
                longestDown = 0;
            }
            double pause = lastTickStart == 0 ? 0 : (now - lastTickStart) / 1e6;
            if (ticksSince < PAUSES.length) PAUSES[ticksSince] = pause;
            if (ticksSince++ < 10) longestPause = Math.max(longestPause, pause);
            if (watching) longestDown = Math.max(longestDown, pause);
            lastTickStart = now;
            UUID holding = holdingFor;
            var held = holding == null ? null : event.getServer().getPlayerList().getPlayer(holding);
            if (held != null) keepWithCraft(held);
        }

        @SubscribeEvent static void tick(ServerTickEvent.Post event) {
            if (!watching || craft == null) return;
            Landing now = LANDINGS.get(landing);
            ServerLevel level = event.getServer().getLevel(now.world().surfaceDimension());
            var crafts = level == null ? null : SubLevelContainer.getContainer(level);
            var sub = crafts == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel found ? found : null;
            if (sub == null) return;
            var handle = RigidBodyHandle.of(sub);
            double speed = handle == null || !handle.isValid() ? 0 : handle.getLinearVelocity(new Vector3d()).length();
            speedNow = speed;
            var box = sub.boundingBox();
            if (fallTicks++ == 0) {
                arrivedY = sub.logicalPose().position().y();
                arrivedSpeed = speed;
            }
            int top = Integer.MIN_VALUE, surface = Integer.MAX_VALUE, solid = Integer.MAX_VALUE, water = 0;
            for (int x = (int) Math.floor(box.minX()); x <= (int) Math.floor(box.maxX()); x++)
                for (int z = (int) Math.floor(box.minZ()); z <= (int) Math.floor(box.maxZ()); z++) {
                    int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), floor = solidGround(level, x, z, height);
                    top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
                    surface = Math.min(surface, height);
                    solid = Math.min(solid, floor);
                    water = Math.max(water, height - floor);
                }
            double gap = box.minY() - top;
            if (gap < 8 && impactSpeed == 0) impactSpeed = speed;
            deepest = Math.min(deepest, box.minY() - solid);
            deepestUnderSurface = Math.min(deepestUnderSurface, box.minY() - surface);
            if (speed < 0.3 && gap < 4) restTicks++;
            else restTicks = 0;
            if (restTicks > 20) {
                finalGap = box.minY() - solid;
                floatGap = box.minY() - surface;
                waterDepth = water;
                var players = event.getServer().getPlayerList().getPlayers();
                playerGap = players.isEmpty() || players.getFirst().level() != level ? Double.NaN : players.getFirst().getY() - surface;
                resting = true;
                watching = false;
            }
        }

        private static int solidGround(ServerLevel level, int x, int z, int surface) {
            var pos = new BlockPos.MutableBlockPos(x, surface - 1, z);
            while (pos.getY() > level.getMinBuildHeight()) {
                var state = level.getBlockState(pos);
                if (state.getFluidState().isEmpty() || !state.getCollisionShape(level, pos).isEmpty()) break;
                pos.move(0, -1, 0);
            }
            return pos.getY() + 1;
        }
    }

    private static void judge(Landing landing, boolean timedOut) {
        var game = Minecraft.getInstance();
        boolean inWorld = game.level.dimension().equals(landing.world().surfaceDimension());
        String line = String.format(Locale.ROOT, "%s at %.0f space blocks a second onto ground x %.0f: arrived at Y %.0f going %.1f blocks a second, hit the"
                        + " surface at %.1f, at its lowest %.2f over the lowest solid ground under it (%.2f over the surface, water or ground), at rest %.2f over"
                        + " the solid ground (%.2f over the surface, water %s deep under it) after %d ticks; the player %.2f over the surface, aboard %s, in %s;"
                        + " across, the craft stood still %d ticks in the player's game, the crossing waited %d ticks for its ground and the server's longest"
                        + " pause between ticks just after was %.0f ms, and on the way down to rest %.0f ms%s",
                landing.world().id(), landing.speed(), landingX, arrivedY, arrivedSpeed, impactSpeed, deepest, deepestUnderSurface, finalGap, floatGap,
                timedOut ? "?" : String.format(Locale.ROOT, "%.0f", waterDepth), fallTicks, playerGap, SableCrew.aboard(game.player),
                game.level.dimension().location(), stillTicks, CraftCrossing.lastCrossingWait,
                OnServer.longestPause, OnServer.longestDown, timedOut ? ", NEVER CAME TO REST" : "");
        System.out.println("COSMOS_SMOKE: craft landing: " + line);
        if (HIGH || ICY || MOON_WORLDS) System.out.println("COSMOS_SMOKE: craft landing: it crossed out of slot " + slotLast + (railedLast ? " (on a rail)" : deepLast ? " (one of deep space's)" : ""));
        if (RAILS && !railedLast) FAILURES.add(landing.world().id() + " at " + landing.speed() + ": the craft must cross out of a slot on a rail, and was in " + slotLast);
        if (landing.deep() && !deepLast && !railedLast) FAILURES.add(landing.world().id() + " at " + landing.speed()
                + ": the craft, someone on its deck, must cross out of one of deep space's slots (never taken into the moon's own), and was in " + slotLast);
        if (landing.deep()) {
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing: beside %s in the deep slot the player's game had them at most %.2f blocks from the craft's middle",
                    landing.world().id(), farthestOff));
            if (farthestOff > 8) FAILURES.add(String.format(Locale.ROOT, "%s at %.0f (out of a deep slot): beside the moon the player's game had them %.1f blocks from the craft's middle",
                    landing.world().id(), landing.speed(), farthestOff));
        }
        System.out.println("COSMOS_SMOKE: craft landing: the server's first ticks after the crossing began this far apart (ms): "
                + Arrays.stream(OnServer.PAUSES).mapToObj(pause -> String.format(Locale.ROOT, "%.0f", pause)).toList()
                + "; the player's game ticks every " + game.level.tickRateManager().millisecondsPerTick() + " ms by its world's word");
        List<String> wrong = new ArrayList<>();
        if (timedOut) wrong.add("it never came to rest");
        if (FAST && OnServer.longestDown > 1000) wrong.add(String.format(Locale.ROOT, "the server stood %.1f seconds on the way down", OnServer.longestDown / 1000));
        if (stillTicks > 2) wrong.add("it stood still " + stillTicks + " ticks across in the player's game");
        if (deepest < -1) wrong.add("it sank " + String.format(Locale.ROOT, "%.1f", -deepest) + " blocks into the ground");
        if (!timedOut && finalGap < -1) wrong.add("it came to rest inside the ground");
        if (!timedOut && landing.equals(EARTH_GROUND) && waterDepth > 0)
            wrong.add(String.format(Locale.ROOT, "it came down in water %.0f deep, not onto the dry ground it was aimed at", waterDepth));
        if (!timedOut && landing.equals(EARTH_SEA)) {
            if (!(waterDepth > 0)) wrong.add("it came down onto dry ground, not into the sea it was aimed at");
            else if (!(finalGap > 2 && floatGap > -3)) wrong.add(String.format(Locale.ROOT, "it came to rest %.1f under the water's surface and %.1f over"
                    + " the sea floor, not afloat", -floatGap, finalGap));
        }
        if (!inWorld) wrong.add("the player was not in the world");
        else if (!(playerGap > -0.5)) wrong.add("the player ended up under the surface (the ground's or the water's)");
        else if (!SableCrew.aboard(game.player)) wrong.add("the player came down without the craft");
        if (!wrong.isEmpty()) FAILURES.add(landing.world().id() + " at " + (int) landing.speed()
                + (landing.along() != 0 ? String.format(Locale.ROOT, " (%.0f along)", landing.along()) : "") + (landing.deep() ? " (out of a deep slot)" : "") + ": " + String.join(", ", wrong));
    }

    private static void approachLine(ServerPlayer player, Landing landing, int sent) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
        var sub = crafts == null || craft == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel found ? found : null;
        if (sub == null) { System.out.println("COSMOS_SMOKE: craft landing: " + sent + " ticks after it was sent down the craft is not in space"); return; }
        var at = sub.logicalPose().position();
        Vec3 place = new Vec3(at.x(), at.y(), at.z());
        long time = space.getGameTime();
        var speed = RigidBodyHandle.of(sub).getLinearVelocity(new Vector3d());
        Vec3 orbit = landing.world().orbitalVelocity(time);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft landing on %s, %d ticks after it was sent down: at %.3f %.3f %.3f, %.2f over the crossing,"
                        + " going %.2f %.2f %.2f a second; the world moves %.3f %.3f %.3f a tick", landing.world().id(), sent, place.x, place.y, place.z,
                landing.world().distanceToSurface(CosmosClientSmoke.truly(place, time), time) - landing.world().entryClearance(), speed.x, speed.y, speed.z, orbit.x, orbit.y, orbit.z));
    }

    private static void removeAll(MinecraftServer server) {
        for (var level : server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts != null) for (var left : List.copyOf(crafts.getAllSubLevels()))
                crafts.removeSubLevel(left, SubLevelRemovalReason.REMOVED);
        }
    }

    private static void removeCraft(ServerPlayer player) { removeAll(player.server); }

    private CraftLandingSmoke() {}
}
