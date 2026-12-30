package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CraftClock;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MapCrafts;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CraftTracking;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

final class OrbitMapSmoke {
    private static int step, ticks, inSpaceSince, aboardFor, leavingSeen, coastBegun;
    private static final double KICK = 0.01;
    private static double outKick() { return PlanetShape.round() ? 1 : 0.3; }
    private static volatile long kickFirst, kickLast;
    private static double pathBefore;
    private static long playedTicks() { return 15 * CelestialBodies.moonMonth(); }
    private static volatile long serverBehind = Long.MIN_VALUE;
    private static double leaving() { return PlanetShape.round() ? 15 : 2; }
    private static double leavingLowest = Double.NaN;
    private static volatile UUID craft;
    private static volatile Vec3 above;
    private static BlockPos deck;
    private static Vector3d spot;
    private static double radius, speed;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        var earth = CelestialBodies.EARTH;
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    CosmosClientSmoke.server(OrbitMapSmoke::played);
                    double size = earth.halfSize();
                    radius = PlanetShape.round() ? size * 1.2 + 2000 : Math.sqrt(3) * (size + earth.carryReach()) + 1500;
                    speed = Math.sqrt(Gravity.mu(earth) / radius);
                    above = new Vec3(0, 0, -radius);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: a circular orbit %.0f blocks from Earth's middle (it is %.0f), %.1f blocks a second",
                            radius, size, speed));
                    CosmosClientSmoke.server(OrbitMapSmoke::goToBuild);
                }
                if (inSpaceSince == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) inSpaceSince = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (inSpaceSince == 0) return false;
                if (ticks == inSpaceSince + 40) CosmosClientSmoke.server(OrbitMapSmoke::build);
                if (ticks == inSpaceSince + 50) CosmosClientSmoke.server(OrbitMapSmoke::moveOut);
                if (ticks == inSpaceSince + 56) CosmosClientSmoke.server(OrbitMapSmoke::board);
                if (ticks > inSpaceSince + 60 && craft != null && SableCrew.aboard(game.player)) aboardFor++;
                else aboardFor = 0;
                if (aboardFor > 20 && ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel() == null) next();
                CosmosClientSmoke.require(ticks < inSpaceSince + 400, "The deck never became a craft in orbit with the player on it");
            }
            case 1 -> {
                if (ticks == 1) game.setScreen(new OrbitMapScreen());
                if (ticks == 2) OrbitMapScreen.view(null, radius * 3, 0.5, 0.9);
                if (ticks == 40) {
                    CosmosClientSmoke.require(game.screen instanceof OrbitMapScreen, "The map must be open");
                    var own = MapCrafts.latest().crafts().stream().filter(MapCrafts.Craft::aboard).findFirst().orElse(null);
                    System.out.println("COSMOS_SMOKE: orbit map: " + MapCrafts.latest().crafts().size() + " craft(s) in space told, the player's own "
                            + (own == null ? "not among them" : "among them") + "; following " + OrbitMapScreen.followed());
                    CosmosClientSmoke.require(own != null && own.id().equals(craft), "The map must know the player's own craft");
                    double[] shown = OrbitMapScreen.orbitShown();
                    double height = radius - earth.halfSize(), lap = 2 * Math.PI * radius / speed;
                    CosmosClientSmoke.require(shown != null, "The map must show the player's orbit");
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: height %.0f (orbit %.0f), lowest %.0f, highest %.0f, a lap %.1f s (%.1f by its speed)",
                            shown[0], height, shown[1], shown[2], shown[3], lap));
                    CosmosClientSmoke.require(Math.abs(shown[1] - height) < 0.03 * height && Math.abs(shown[2] - height) < 0.03 * height,
                            "The map must show a circular orbit as round: lowest " + shown[1] + " and highest " + shown[2] + " against " + height);
                    CosmosClientSmoke.require(Math.abs(shown[3] - lap) < 0.03 * lap, "The map must give the lap its speed gives: " + shown[3] + " against " + lap);
                }
                if (ticks == 50) shoot(game, "orbitmap-1-craft.png");
                if (ticks == 60) OrbitMapScreen.view(MapWorld.EARTH, CelestialBodies.MOON.center(game.level.getGameTime()).length() * 2.6, 0.5, 0.7);
                if (ticks == 75) shoot(game, "orbitmap-2-earth-moon.png");
                if (ticks == 85) OrbitMapScreen.view(MapWorld.SUN, 1_600_000 * systemScale(), 0.3, 1.2);
                if (ticks == 100) shoot(game, "orbitmap-3-system.png");
                if (ticks == 110) OrbitMapScreen.view(MapWorld.MOON, CelestialBodies.MOON.halfSize() * 6, 0.8, 0.4);
                if (ticks == 125) shoot(game, "orbitmap-4-moon.png");
                if (ticks == 130) OrbitMapScreen.view(MapWorld.SUN, CelestialBodies.sunHalfSize() * 3.2, 0.3, 0.25);
                if (ticks == 145) shoot(game, "orbitmap-5-sun.png");
                if (ticks == 150) OrbitMapScreen.view(MapWorld.SUN, CelestialBodies.sunHalfSize() * 14, 0.3, 0.25);
                if (ticks == 165) shoot(game, "orbitmap-6-sun-off.png");
                if (ticks == 175) {
                    game.setScreen(null);
                    next();
                }
            }
            case 2 -> {
                if (ticks == 1) game.setScreen(new OrbitMapScreen());
                if (ticks == 2) {
                    OrbitMapScreen.view(null, radius * 3, 0.5, 0.9);
                    OrbitMapScreen.record(true);
                    CosmosClientSmoke.server(player -> {
                        var space = player.server.getLevel(CelestialBodies.SPACE);
                        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
                        if (crafts != null) serverBehind = space.getGameTime() - (crafts.trackingSystem().getInterpolationTick() - 1);
                    });
                }
                if (ticks == 10) {
                    double told = CraftClock.gameTime(CelestialBodies.SPACE, 0);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: in space Sable's count is told as %.0f ticks behind the game's clock (the server has it %d behind)", told, serverBehind));
                    CosmosClientSmoke.require(Double.isFinite(told) && Math.abs(told - serverBehind) <= 1,
                            "The game must be told how far Sable's count is behind the game's clock in space: " + told + " against " + serverBehind);
                }
                if (ticks == 30) CosmosClientSmoke.server(player -> kick(player, KICK * speed, true));
                if (ticks == 60) checkKick();
                if (ticks >= 62 && ticks < 82) {
                    boolean first = ticks == 62;
                    CosmosClientSmoke.server(player -> kick(player, -KICK * speed / 20, first));
                }                if (ticks == 115) checkBurn();
                if (ticks == 118) CosmosClientSmoke.server(OrbitMapSmoke::roundAgain);
                if (ticks == 130) {
                    OrbitMapScreen.record(false);
                    game.setScreen(null);
                    next();
                }
            }
            case 3 -> {
                if (ticks == 20) CosmosClientSmoke.server(player -> {
                    var space = player.server.getLevel(CelestialBodies.SPACE);
                    var crafts = space == null ? null : SubLevelContainer.getContainer(space);
                    var sub = crafts == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel found ? found : null;
                    CosmosClientSmoke.require(sub != null, "The craft must still be in space");
                    var at = sub.logicalPose().position();
                    double out = SpaceFrame.toTrue(at.x(), at.y(), at.z(), space.getGameTime()).distanceTo(earth.center(space.getGameTime()));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: after the map the craft is %.0f blocks from Earth's middle (its orbit %.0f)", out, radius));
                    CosmosClientSmoke.require(Math.abs(out - radius) < 0.02 * radius, "The craft must still be in its orbit: " + out + " against " + radius);
                    var handle = RigidBodyHandle.of(sub);
                    Vector3d now = handle.getLinearVelocity(new Vector3d());
                    double wanted = Math.sqrt(leaving() * leaving() + 2 * Gravity.mu(earth) / out);
                    handle.addLinearAndAngularVelocity(new Vector3d(now).normalize().mul(wanted).sub(now), new Vector3d());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: the craft burns from %.1f to %.1f blocks a second, to leave Earth at %.0f", now.length(), wanted, leaving()));
                });
                if (ticks == 40) next();
            }
            case 4 -> {
                if (ticks == 1) {
                    game.setScreen(new OrbitMapScreen());
                    OrbitMapScreen.view(MapWorld.EARTH, Gravity.far(earth, game.level.getGameTime()) * 3, 0.5, 1.1);
                    OrbitMapScreen.record(true);
                }
                var path = OrbitMapScreen.pathShown();
                if (path != null && path.done() && leavingSeen == 0) {
                    leavingSeen = ticks;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: the path ahead (%d points) leaves Earth's pull in %.0f s, then round %s %.0f to %.0f from its middle (%s); it ends %s",
                            path.points(), path.leaving(), path.next(), path.lowest(), path.highest(), path.closed() ? "closed" : "open", path.ending()));
                    System.out.println("COSMOS_SMOKE: orbit map: the path ahead's stretches: " + OrbitMapScreen.pathStretches());
                    CosmosClientSmoke.require(path.next().equals("sun") && path.closed() && path.leaving() > 0,
                            "Leaving Earth at " + leaving() + " blocks a second, the map must show the path going on round the Sun: " + path);
                    CosmosClientSmoke.require(path.lowest() > CelestialBodies.sunHalfSize(), "The orbit round the Sun must miss the Sun: " + path.lowest());
                }
                CosmosClientSmoke.require(ticks < 400 || leavingSeen > 0, "The map never worked out the path ahead");
                if (leavingSeen > 0 && ticks == leavingSeen + 10) shoot(game, "orbitmap-7-leaving-earth.png");
                if (leavingSeen > 0 && ticks == leavingSeen + 15) OrbitMapScreen.view(MapWorld.SUN, 1_300_000 * systemScale(), 0.3, 1.25);
                if (leavingSeen > 0 && ticks == leavingSeen + 30) shoot(game, "orbitmap-8-round-the-sun.png");
                if (leavingSeen > 0 && ticks == leavingSeen + 35) {
                    var frames = OrbitMapScreen.frames();
                    var last = frames.isEmpty() ? null : frames.get(frames.size() - 1);
                    CosmosClientSmoke.require(last != null && last.pathDone(), "The path ahead must be whole a second and a half after it is first drawn");
                    int begun = last.pathsBegun() - coastBegun;
                    System.out.println("COSMOS_SMOKE: orbit map: coasting out, the path ahead was begun again " + begun + " time(s) in 1.25 s (" + last.pathPoints() + " points)");
                    CosmosClientSmoke.require(begun <= 2, "Coasting, the path ahead must seldom be begun again: " + begun + " times in 1.25 s");
                    coastBegun = last.pathsBegun();
                    pathBefore = last.pathBegun();
                    CosmosClientSmoke.server(player -> kick(player, outKick(), true));
                }
                if (leavingSeen > 0 && ticks == leavingSeen + 10) {
                    var frames = OrbitMapScreen.frames();
                    if (!frames.isEmpty()) coastBegun = frames.get(frames.size() - 1).pathsBegun();
                }
                if (leavingSeen > 0 && ticks == leavingSeen + 60) checkPathKick();
                if (leavingSeen > 0 && ticks >= leavingSeen + 62 && ticks < leavingSeen + 82) {
                    boolean first = ticks == leavingSeen + 62;
                    CosmosClientSmoke.server(player -> kick(player, -outKick() / 20, first));
                }
                if (leavingSeen > 0 && ticks == leavingSeen + 105) checkPathBurn();
                if (leavingSeen > 0 && ticks == leavingSeen + 110) {
                    double[] shown = OrbitMapScreen.orbitShown();
                    leavingLowest = shown == null ? Double.NaN : shown[1];
                    OrbitMapScreen.record(false);
                    game.setScreen(null);
                    next();
                }
            }
            case 5 -> {
                if (ticks == 20) CosmosClientSmoke.server(player -> {
                    var space = player.server.getLevel(CelestialBodies.SPACE);
                    var crafts = space == null ? null : SubLevelContainer.getContainer(space);
                    var sub = crafts == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel found ? found : null;
                    CosmosClientSmoke.require(sub != null, "The craft must still be in space");
                    crafts.removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
                });
                if (ticks == 80) {
                    double[] shown = OrbitMapScreen.orbitShown();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: the craft gone, the player %s: height %s, lowest %s, highest %s (the craft's lowest %.0f)",
                            SpaceCarry.falling() ? "falls" : "does not fall",
                            shown == null ? "-" : String.format(Locale.ROOT, "%.0f", shown[0]), shown == null ? "-" : String.format(Locale.ROOT, "%.0f", shown[1]),
                            shown == null ? "-" : String.format(Locale.ROOT, "%.0f", shown[2]), leavingLowest));
                    CosmosClientSmoke.require(shown != null && SpaceCarry.falling(), "With the craft gone the player must fall in space");
                    CosmosClientSmoke.require(Math.abs(shown[1] - leavingLowest) < 0.05 * Math.abs(leavingLowest) && !Double.isFinite(shown[2]),
                            "With the craft gone the player must go on along its way out: lowest " + shown[1] + " against " + leavingLowest + ", highest " + shown[2]);
                }
                if (ticks > 90) {
                    CosmosClientSmoke.server(player -> { player.getAbilities().flying = true; player.onUpdateAbilities(); });
                    step = 0; ticks = 0; leavingSeen = 0; return true;
                }
            }
            default -> throw new AssertionError("COSMOS_SMOKE: orbit map: no step " + step);
        }
        return false;
    }
    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: orbit map step " + step); }

    private static ServerSubLevel craftOf(ServerPlayer player) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
        var sub = crafts == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel found ? found : null;
        CosmosClientSmoke.require(sub != null, "The craft must still be in space");
        return sub;
    }
    private static void kick(ServerPlayer player, double by, boolean first) {
        var handle = RigidBodyHandle.of(craftOf(player));
        Vector3d now = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(now).normalize().mul(by), new Vector3d());
        long at = System.nanoTime();
        if (first) kickFirst = at;
        kickLast = at;
    }
    private static void roundAgain(ServerPlayer player) {
        var sub = craftOf(player);
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var at = sub.logicalPose().position();
        Vec3 out = SpaceFrame.toTrue(at.x(), at.y(), at.z(), space.getGameTime()).subtract(CelestialBodies.EARTH.center(space.getGameTime()));
        var handle = RigidBodyHandle.of(sub);
        Vector3d now = handle.getLinearVelocity(new Vector3d());
        Vec3 velocity = new Vec3(now.x, now.y, now.z), up = out.normalize();
        Vec3 along = velocity.subtract(up.scale(velocity.dot(up))).normalize().scale(Math.sqrt(Gravity.mu(CelestialBodies.EARTH) / out.length()));
        handle.addLinearAndAngularVelocity(new Vector3d(along.x - now.x, along.y - now.y, along.z - now.z), new Vector3d());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: the craft set round again %.0f blocks from Earth's middle (its orbit %.0f)", out.length(), radius));
    }
    private static double middleHighest(List<OrbitMapScreen.Frame> frames, long from, long to) {
        var list = new ArrayList<Double>();
        for (var frame : frames) if (frame.nanos() >= from && frame.nanos() < to && Double.isFinite(frame.highest())) list.add(frame.highest());
        if (list.isEmpty()) return Double.NaN;
        Collections.sort(list);
        return list.get(list.size() / 2);
    }
    private static void checkKick() {
        var frames = OrbitMapScreen.frames();
        long kicked = kickFirst;
        CosmosClientSmoke.require(kicked != 0 && !frames.isEmpty(), "The kick must have been made, with the map drawing");
        double before = middleHighest(frames, kicked - 500_000_000L, kicked);
        double after = frames.get(frames.size() - 1).highest(), change = after - before;
        double mu = Gravity.mu(CelestialBodies.EARTH), faster = speed * (1 + KICK), a = 1 / (2 / radius - faster * faster / mu);
        double expected = 2 * a - radius - radius;
        long first = -1, all = -1;
        for (var frame : frames) {
            if (frame.nanos() < kicked || !Double.isFinite(frame.highest())) continue;
            if (first < 0 && Math.abs(frame.highest() - before) > 0.1 * Math.abs(change)) first = frame.nanos();
            if (all < 0 && Math.abs(frame.highest() - after) < 0.1 * Math.abs(change)) all = frame.nanos();
        }
        long count = frames.stream().filter(frame -> frame.nanos() >= kicked).count();
        double seconds = (frames.get(frames.size() - 1).nanos() - kicked) / 1.0E9;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: a kick of %.2f blocks a second along the way: the highest point drawn went from %.0f to %.0f over the ground (%.0f higher, %.0f by its speed); first seen on the map %.0f ms after it, all of it %.0f ms after (%.0f frames a second)",
                KICK * speed, before, after, change, expected, (first - kicked) / 1.0E6, (all - kicked) / 1.0E6, count / seconds));
        CosmosClientSmoke.require(change > 0.5 * expected && change < 1.5 * expected, "The kick must raise the orbit's highest point drawn by about " + expected + ": " + change);
        CosmosClientSmoke.require(first > 0 && first - kicked < 400_000_000L, "The map must show a kick within 0.4 s: " + (first - kicked) / 1.0E6 + " ms");
        CosmosClientSmoke.require(all > 0 && all - kicked < 500_000_000L, "The map must show all of a kick within 0.5 s: " + (all - kicked) / 1.0E6 + " ms");
    }
    private static void checkBurn() {
        var frames = OrbitMapScreen.frames();
        long start = kickFirst, end = kickLast;
        CosmosClientSmoke.require(start != 0 && end > start, "The burn must have been made");
        double before = middleHighest(frames, start - 500_000_000L, start);
        double after = middleHighest(frames, end + 700_000_000L, Long.MAX_VALUE), change = after - before;
        int from = -1, to = -1;
        for (int i = 0; i < frames.size(); i++) {
            var frame = frames.get(i);
            if (frame.nanos() < start || !Double.isFinite(frame.highest())) continue;
            if (from < 0 && Math.abs(frame.highest() - before) > 0.02 * Math.abs(change)) from = i;
            if (from >= 0 && Math.abs(frame.highest() - after) < 0.02 * Math.abs(change)) { to = i; break; }
        }
        CosmosClientSmoke.require(from >= 0 && to > from, "The map must follow a steady burn: highest " + before + " to " + after);
        int count = to - from;
        double seconds = (frames.get(to).nanos() - frames.get(from).nanos()) / 1.0E9;
        double even = Math.abs(change) / Math.max(count, seconds * 20);
        int moved = 0;
        double biggest = 0;
        for (int i = from + 1; i <= to; i++) {
            double jump = Math.abs(frames.get(i).highest() - frames.get(i - 1).highest());
            biggest = Math.max(biggest, jump);
            if (jump > 0.05 * even) moved++;
        }
        long first = frames.get(from).nanos();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: a steady burn back of %.2f blocks a second over a second: the highest point drawn went from %.0f to %.0f; first seen %.0f ms after it began, followed over %d frames in %.2f s (%.0f a second), moving on %d of them (%.0f%%); the biggest move between two frames %.1f blocks, an even share %.1f",
                KICK * speed, before, after, (first - start) / 1.0E6, count, seconds, count / seconds, moved, 100.0 * moved / count, biggest, even));
        CosmosClientSmoke.require(first - start < 400_000_000L, "The map must show a burn within 0.4 s: " + (first - start) / 1.0E6 + " ms");
        CosmosClientSmoke.require(moved >= 0.6 * count, "The orbit drawn must move on with a burn nearly every frame: " + moved + " of " + count);
        CosmosClientSmoke.require(biggest <= 5 * even, "The orbit drawn must follow a burn smoothly, not in jumps: " + biggest + " blocks at once against an even " + even);
    }
    private static void checkPathKick() {
        var frames = OrbitMapScreen.frames();
        long kicked = kickFirst;
        long begun = -1, whole = -1;
        int again = 0, points = 0;
        for (var frame : frames) {
            if (frame.nanos() < kicked) continue;
            if (frame.pathsBegun() > coastBegun && frame.pathBegun() > pathBefore) {
                if (begun < 0) begun = frame.nanos();
                if (frame.pathsBegun() != again) { again = frame.pathsBegun(); whole = -1; }
                if (whole < 0 && frame.pathDone()) { whole = frame.nanos(); points = frame.pathPoints(); }
            }
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: a kick of %.1f blocks a second on the way out: the path ahead begun again %.0f ms after it (%d time(s) in all), whole %.0f ms after it (%d points)",
                outKick(), (begun - kicked) / 1.0E6, again - coastBegun, (whole - kicked) / 1.0E6, points));
        CosmosClientSmoke.require(begun > 0 && begun - kicked < 400_000_000L, "The map must begin the path ahead again within 0.4 s of a kick: " + (begun - kicked) / 1.0E6 + " ms");
        CosmosClientSmoke.require(whole > 0 && whole - kicked < 1_000_000_000L, "The path ahead must be whole within a second of a kick: " + (whole - kicked) / 1.0E6 + " ms");
    }
    private static void checkPathBurn() {
        var frames = OrbitMapScreen.frames();
        long start = kickFirst, end = kickLast + 300_000_000L;
        int count = 0, whole = 0, begunFirst = -1, begunLast = 0, longest = 0;
        for (var frame : frames) {
            if (frame.nanos() < start || frame.nanos() > end) continue;
            if (begunFirst < 0) begunFirst = frame.pathsBegun();
            begunLast = frame.pathsBegun();
            count++;
            if (frame.pathDone()) whole++;
            longest = Math.max(longest, frame.pathPoints());
        }
        double most = longest <= 500 ? 0.8 : 0.6;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbit map: a steady burn back of %.1f blocks a second over a second on the way out: the path ahead begun again %d times, drawn whole on %d of %d frames (%.0f%%; up to %d points, so %.0f%% wanted)",
                outKick(), begunLast - begunFirst, whole, count, count == 0 ? 0 : 100.0 * whole / count, longest, 100 * most));
        CosmosClientSmoke.require(count > 0 && begunLast - begunFirst >= 2, "The path ahead must be begun again through a burn: " + (begunLast - begunFirst) + " times");
        CosmosClientSmoke.require(whole >= most * count, "Through a burn the path ahead must be drawn whole on most frames: " + whole + " of " + count + " (up to " + longest + " points)");
    }
    private static void shoot(Minecraft game, String file) {
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {});
        System.out.println("COSMOS_SMOKE: orbit map shot " + file);
    }

    private static void played(ServerPlayer player) {
        var server = player.server;
        var data = server.getWorldData().overworldData();
        long before = data.getGameTime();
        data.setGameTime(before + playedTicks());
        var overworld = server.overworld();
        server.getPlayerList().broadcastAll(new ClientboundSetTimePacket(data.getGameTime(), overworld.getDayTime(),
                overworld.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
        System.out.println("COSMOS_SMOKE: orbit map: the world's clock moved on from " + before + " to " + data.getGameTime() + " (a world played a while)");
    }
    private static void goToBuild(ServerPlayer player) {
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        Vec3 build = SpaceFrame.EARTH.toLocal(new Vec3(3000.5, 1000.01, -radius - 3000 + 0.5), space.getGameTime());
        player.teleportTo(space, build.x, build.y, build.z, Set.of(), 0, 60);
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
    private static void moveOut(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        CosmosClientSmoke.require(crafts != null && crafts.getAllSubLevels().size() >= 1, "The deck must have become a craft in space");
        ServerSubLevel sub = null;
        for (var any : crafts.getAllSubLevels()) if (any instanceof ServerSubLevel found && found.logicalPose().position().distance(deck.getX() + 0.5, deck.getY() + 0.5, deck.getZ() + 0.5) < 4) sub = found;
        CosmosClientSmoke.require(sub != null, "The deck's craft must be found");
        craft = sub.getUniqueId();
        var pose = sub.logicalPose();
        spot = pose.transformPositionInverse(new Vector3d(deck.getX() + 0.5, deck.getY() + 1.0, deck.getZ() + 0.5));
        CraftTracking.leaving(player, level, true);
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        Vec3 up = above.subtract(CelestialBodies.EARTH.center(level.getGameTime())).normalize();
        var turn = new Quaterniond().rotationTo(0, 1, 0, up.x, up.y, up.z).mul(pose.orientation());
        var moved = new Pose3d(pose);
        moved.orientation().set(turn);
        Vector3d at = moved.transformPosition(new Vector3d(spot));
        Vec3 there = SpaceFrame.EARTH.toLocal(above, level.getGameTime());
        moved.position().add(there.x - at.x, there.y - at.y, there.z - at.z);
        at = moved.transformPosition(new Vector3d(spot));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.connection.teleport(at.x + up.x * 0.05, at.y + up.y * 0.05, at.z + up.z * 0.05, 0, 60);
        player.setDeltaMovement(Vec3.ZERO);
        var handle = RigidBodyHandle.of(sub);
        handle.teleport(new Vector3d(moved.position()), turn);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate().add(speed, 0, 0), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static void board(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        var sub = crafts == null ? null : (ServerSubLevel) crafts.getSubLevel(craft);
        CosmosClientSmoke.require(sub != null, "The craft must be in orbit");
        CraftTracking.send(player, sub);
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
    }

    private static double systemScale() { return Math.max(1, CelestialBodies.apart() / 4); }

    private OrbitMapSmoke() {}
}
