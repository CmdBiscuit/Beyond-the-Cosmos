package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.sable.PilotHold;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.HeatShieldBlock;
import com.beyondthecosmos.rocketry.Parachutes;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftCrossing;
import com.beyondthecosmos.space.sable.CraftTracking;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Quaterniond;
import org.joml.Vector3d;

final class HomecomingSmoke {
    private enum Stop { NONE, SERVER_AT_EDGE, SERVER_ACROSS, GAME_BEFORE, GAME_ACROSS }
    private record Return(String name, double down, double across, double seconds, int stages, boolean drogue, Stop stop, int ms, int times, double turned, double spin) {
        Return(String name, double down, double across, double seconds, int stages, boolean drogue, Stop stop, int ms, int times) {
            this(name, down, across, seconds, stages, drogue, stop, ms, times, 0, 0);
        }
        boolean loose() { return turned != 0 || spin != 0; }
    }
    private static final List<Return> ALL = List.of(
            new Return("stages", 214, 60, 7, 2, false, Stop.NONE, 0, 0),
            new Return("fast", 655, 80, 6, 0, false, Stop.NONE, 0, 0),
            new Return("edge", 160, 60, 5, 0, false, Stop.SERVER_AT_EDGE, 4500, 1),
            new Return("hiccup", 214, 90, 5, 0, false, Stop.SERVER_ACROSS, 500, 3),
            new Return("hang", 17, 92, 5, 0, false, Stop.GAME_ACROSS, 10_800, 1),
            new Return("before", 100, 60, 5, 0, false, Stop.GAME_BEFORE, 10_800, 1),
            new Return("jolt", 655, 80, 6, 0, false, Stop.GAME_ACROSS, 700, 3));
    private static final List<Return> LOOSE = List.of(
            new Return("side", 100, 60, 5, 0, true, Stop.NONE, 0, 0, 90, 0),
            new Return("over", 100, 60, 5, 0, true, Stop.NONE, 0, 0, 180, 0),
            new Return("tumbling", 100, 60, 5, 0, true, Stop.NONE, 0, 0, 120, 1.5));
    private static final Return TRIP = new Return("trip", 17, 92, 12, 2, true, Stop.NONE, 0, 0);
    private static final int KEPT_AT_EDGE = 120;
    private static final List<Return> RETURNS = chosen();
    private static List<Return> chosen() {
        String only = System.getProperty("beyondthecosmos.smoke.homecoming", "");
        if (only.isEmpty()) return ALL;
        List<Return> chosen = new ArrayList<>();
        for (String each : only.split(",")) {
            String[] parts = each.split("\\*");
            Return way = parts[0].equals(TRIP.name()) ? TRIP : Stream.concat(ALL.stream(), LOOSE.stream()).filter(r -> r.name().equals(parts[0])).findFirst().orElseThrow();
            for (int k = parts.length > 1 ? Integer.parseInt(parts[1]) : 1; k > 0; k--) chosen.add(way);
        }
        return chosen;
    }
    private static Return now() { return RETURNS.get(Math.min(index, RETURNS.size() - 1)); }
    private static final int AFTER = 120;
    private static final long LONGEST = 1000;

    private static int index, step, ticks, inSpaceSince, aboardFor, crossedAt, stallsDone, off, mostOff;
    private static double farthest;
    private static BlockPos origin;
    private static volatile UUID craft, network;
    private static final List<UUID> STAGES = new ArrayList<>();
    private static Vector3d spot;
    private static final List<String> PROBLEMS = new ArrayList<>(), REPORT = new ArrayList<>();
    private static boolean listening;
    private static volatile boolean watching;
    private static volatile long lastTick, longestTick, excused, stalled;
    private static volatile float mostFall;
    private static volatile String speedAtEdge = "never crossed", hurt = "";
    private static volatile boolean pilotKept;
    private static volatile int heldSince;
    private static volatile boolean aboutToCross;
    private static volatile long lastFrame, longestFrame, gameStopped;
    private static volatile boolean stopping;
    private static double farthestDrawnOn;
    private static long began;
    private static PrintWriter trace;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(HomecomingSmoke::serverTicked);
            NeoForge.EVENT_BUS.addListener(HomecomingSmoke::hurt);
            NeoForge.EVENT_BUS.addListener(HomecomingSmoke::frame);
            watchFrames(Thread.currentThread());
            try {
                trace = new PrintWriter(Files.newBufferedWriter(game.gameDirectory.toPath().resolve("homecoming-trace.txt")), true);
            } catch (IOException e) { throw new AssertionError("COSMOS_SMOKE: no trace file", e); }
        }
        if (index >= RETURNS.size()) {
            REPORT.forEach(System.out::println);
            PROBLEMS.forEach(problem -> System.out.println("COSMOS_SMOKE: homecoming PROBLEM: " + problem));
            CosmosClientSmoke.require(PROBLEMS.isEmpty(), "Coming home must be safe: " + String.join("; ", PROBLEMS));
            return true;
        }
        Return way = RETURNS.get(index);
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    craft = null; inSpaceSince = aboardFor = 0;
                    CosmosClientSmoke.server(HomecomingSmoke::goToBuild);
                }
                if (inSpaceSince == 0 && ticks > 5 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) inSpaceSince = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (inSpaceSince == 0) return false;
                if (ticks == inSpaceSince + 40) CosmosClientSmoke.server(player -> build(player, way));
                if (ticks == inSpaceSince + 50) CosmosClientSmoke.server(player -> moveOut(player, way));
                if (ticks == inSpaceSince + 56) CosmosClientSmoke.server(HomecomingSmoke::board);
                aboardFor = ticks > inSpaceSince + 60 && craft != null && SableCrew.aboard(game.player) ? aboardFor + 1 : 0;
                CosmosClientSmoke.require(ticks < inSpaceSince + 400, "The capsule never became a craft over Earth with the player in it (" + way.name() + ")");
                if (aboardFor > 20) next();
            }
            case 1 -> {
                if (ticks == 1) {
                    began = System.nanoTime();
                    crossedAt = stallsDone = off = mostOff = heldSince = 0;
                    farthest = farthestDrawnOn = 0;
                    aboutToCross = false;
                    lastFrame = System.nanoTime();
                    longestFrame = gameStopped = 0;
                    line("==== " + way);
                    CosmosClientSmoke.server(player -> launch(player, way));
                }
                if (ticks == 3) CosmosClientSmoke.server(HomecomingSmoke::takeControls);
                if (ticks < 5) return false;
                follow(game, way);
                boolean across = game.level != null && game.level.dimension().equals(Level.OVERWORLD);
                if (across && crossedAt == 0) {
                    crossedAt = ticks;
                    line("---- the player's game is across");
                }
                switch (way.stop()) {
                    case SERVER_AT_EDGE -> {
                        if (stallsDone == 0 && heldSince > 0 && !across) {
                            if (heldSince == 1) heldSince = ticks;
                            if (ticks >= heldSince + 25) {
                                stallsDone++;
                                CosmosClientSmoke.server(player -> stall(way.ms()));
                            }
                        }
                    }
                    case SERVER_ACROSS -> {
                        if (crossedAt > 0 && stallsDone < way.times() && ticks >= crossedAt + 12 + 25 * stallsDone) {
                            stallsDone++;
                            CosmosClientSmoke.server(player -> stall(way.ms()));
                        }
                    }
                    case GAME_BEFORE -> {
                        if (aboutToCross && stallsDone == 0) { stallsDone++; stopGame(way.ms()); }
                    }
                    case GAME_ACROSS -> {
                        if (crossedAt > 0 && stallsDone < way.times() && ticks >= crossedAt + 2 + 30 * stallsDone) { stallsDone++; stopGame(way.ms()); }
                    }
                    default -> { }
                }
                if (crossedAt > 0 && ticks > crossedAt + AFTER || ticks > 20 * (way.seconds() + 25)) {
                    watching = false;
                    CosmosClientSmoke.server(HomecomingSmoke::clearAway);
                    next();
                }
            }
            case 2 -> {
                if (ticks == 1) judge(way);
                if (ticks < 30) return false;
                index++;
                step = ticks = 0;
            }
            default -> { }
        }
        return false;
    }

    private static void judge(Return way) {
        String at = way.name() + ": ";
        if (crossedAt == 0) PROBLEMS.add(at + "the player never crossed into Earth's world");
        if (!hurt.isEmpty()) PROBLEMS.add(at + "the player was hurt:" + hurt);
        if (mostFall > 3) PROBLEMS.add(at + String.format(Locale.ROOT, "%.1f blocks counted as the player's own fall", mostFall));
        if (mostOff > 3) PROBLEMS.add(at + String.format(Locale.ROOT, "the player was off their spot in the capsule %d ticks in a row, %.1f blocks at the most", mostOff, farthest));
        if (!pilotKept) PROBLEMS.add(at + "the player lost the capsule's controls");
        if (longestTick > LONGEST) PROBLEMS.add(at + "a server tick took " + longestTick + " ms");
        if (longestFrame > LONGEST) PROBLEMS.add(at + "the player's game stood still " + longestFrame + " ms");
        REPORT.add(String.format(Locale.ROOT, "COSMOS_SMOKE: homecoming %s: %s; the server's longest tick %d ms (and held up %d ms by the test); the player's game's longest frame %d ms"
                        + " (and stopped %d ms by the test); the crossing waited %d ticks; the capsule drawn on %.1f blocks in one tick at the most;"
                        + " the most counted as a fall %.1f blocks; hurt:%s; off their spot %d ticks in a row at the most, %.2f blocks; the controls %s",
                way.name(), speedAtEdge, longestTick, excused, longestFrame, gameStopped, craft == null ? -1 : CraftCrossing.waited(craft), farthestDrawnOn, mostFall,
                hurt.isEmpty() ? " no" : hurt, mostOff, farthest, pilotKept ? "kept" : "lost"));
        System.out.println(REPORT.getLast());
    }

    private static void follow(Minecraft game, Return way) {
        var player = game.player;
        if (player == null || game.level == null) return;
        var sub = clientCraft(game);
        double from = Double.NaN;
        String drawn = "the capsule not in the game";
        if (sub != null) {
            var pose = sub.logicalPose();
            double eye = PilotHold.holds() ? player.getEyeHeight() : 0;
            Vector3d now = eye == 0 ? CabinEyes.feet(player, pose)
                    : pose.transformPositionInverse(new Vector3d(player.getX(), player.getY() + eye, player.getZ())).sub(0, eye, 0);
            from = now.distance(spot);
            var a = sub.lastPose().position();
            var b = pose.position();
            if (crossedAt > 0 && ticks > crossedAt + 1) farthestDrawnOn = Math.max(farthestDrawnOn, a.distance(b));
            var state = SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts ? crafts.getInterpolation() : null;
            drawn = String.format(Locale.ROOT, "spot off by %.2f %.2f %.2f, the capsule drawn on by %.1f %.1f %.1f to Y %.1f, pointer %.2f",
                    now.x - spot.x, now.y - spot.y, now.z - spot.z, b.x() - a.x(), b.y() - a.y(), b.z() - a.z(), b.y(), state == null ? Double.NaN : state.getTickPointer());
        }
        var on = SableCompanion.INSTANCE.getTrackingSubLevel(player);
        UUID frozen = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
        line(String.format(Locale.ROOT, "C %d %s: Sable on %s, frozen %s, deck %s (%s), %s, player Y %.1f going %.2f, %s", ticks, world(game.level.dimension()),
                brief(on == null ? null : on.getUniqueId()), brief(frozen), brief(SableCrew.heldCraft()), SableCrew.why, player.onGround() ? "on ground" : "in the air",
                player.getY(), player.getDeltaMovement().y, drawn));
        if (crossedAt > 0 && ticks <= crossedAt + 3) return;
        boolean aboard = from <= 1.5;
        off = aboard ? 0 : off + 1;
        if (!aboard) farthest = Math.max(farthest, Double.isNaN(from) ? 0 : from);
        mostOff = Math.max(mostOff, off);
    }

    private static ClientSubLevel clientCraft(Minecraft game) {
        var container = craft == null ? null : SubLevelContainer.getContainer(game.level);
        return container != null && container.getSubLevel(craft) instanceof ClientSubLevel sub ? sub : null;
    }
    private static String brief(UUID id) {
        return id == null ? "-" : id.equals(craft) ? "capsule" : STAGES.contains(id) ? "stage " + (STAGES.indexOf(id) + 1) : id.toString().substring(0, 8);
    }
    private static String world(ResourceKey<Level> world) { return world.location().getPath(); }
    private static synchronized void line(String text) {
        trace.println(String.format(Locale.ROOT, "%8.1f ", (System.nanoTime() - began) / 1e6) + text);
    }
    private static void next() { step++; ticks = 0; }

    private static void stopGame(int ms) {
        line("#### the player's game stopped " + ms + " ms by the test");
        stopping = true;
        long from = System.nanoTime();
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        gameStopped += (System.nanoTime() - from) / 1_000_000;
        lastFrame = System.nanoTime();
        stopping = false;
    }
    private static void frame(RenderFrameEvent.Pre event) {
        long now = System.nanoTime();
        if (watching && lastFrame != 0) longestFrame = Math.max(longestFrame, (now - lastFrame) / 1_000_000);
        lastFrame = now;
    }
    private static void watchFrames(Thread drawing) {
        var watch = new Thread(() -> {
            long said = 0;
            int samples = 0;
            while (true) {
                try { Thread.sleep(100); } catch (InterruptedException e) { return; }
                long last = lastFrame, now = System.nanoTime();
                if (!watching || stopping || last == 0 || now - last < 500_000_000L) continue;
                if (last != said) { said = last; samples = 0; }
                if (++samples > 40) continue;
                var out = new StringBuilder("COSMOS_SMOKE: homecoming FRAMEWATCH: no frame for " + (now - last) / 1_000_000 + " ms (" + drawing.getState() + ")\n");
                for (var at : drawing.getStackTrace()) out.append("    at ").append(at).append('\n');
                if (samples == 1) Thread.getAllStackTraces().forEach((thread, stack) -> {
                    if (thread == drawing || thread == Thread.currentThread() || stack.length == 0) return;
                    if (thread.getState() != Thread.State.RUNNABLE && !thread.getName().startsWith("Sound") && !thread.getName().startsWith("Server thread")) return;
                    out.append("  ").append(thread.getName()).append(" (").append(thread.getState()).append(")\n");
                    for (int k = 0; k < Math.min(12, stack.length); k++) out.append("      at ").append(stack[k]).append('\n');
                });
                System.out.println(out);
                line("#### the player's game without a frame for " + (now - last) / 1_000_000 + " ms");
            }
        }, "BeyondTheCosmos frame watch");
        watch.setDaemon(true);
        watch.start();
    }

    private static void serverTicked(ServerTickEvent.Post event) {
        long now = System.nanoTime();
        if (!watching) { lastTick = now; return; }
        long took = (now - lastTick) / 1_000_000 - stalled;
        lastTick = now;
        excused += stalled;
        stalled = 0;
        longestTick = Math.max(longestTick, took);
        var server = event.getServer();
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        var player = server.getPlayerList().getPlayers().getFirst();
        mostFall = Math.max(mostFall, player.fallDistance);
        String where = "";
        for (var level : server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts == null) continue;
            for (var any : crafts.getAllSubLevels()) {
                if (!(any instanceof ServerSubLevel sub) || !sub.getUniqueId().equals(craft) && !STAGES.contains(sub.getUniqueId())) continue;
                var handle = RigidBodyHandle.of(sub);
                Vector3d v = handle == null || !handle.isValid() ? new Vector3d() : handle.getLinearVelocity(new Vector3d());
                var at = sub.logicalPose().position();
                Vec3 local = new Vec3(at.x(), at.y(), at.z());
                boolean capsule = sub.getUniqueId().equals(craft);
                double time = level.getGameTime();
                if (level.dimension().equals(CelestialBodies.SPACE)) {
                    var earth = CelestialBodies.EARTH;
                    var slot = SpaceFrame.at(local);
                    Vec3 truly = slot.toTrue(local, time);
                    Vec3 against = slot.trueVelocity(new Vec3(v.x, v.y, v.z), time).subtract(earth.pointVelocity(truly, time).scale(20));
                    double over = earth.distanceToSurface(truly, time) - earth.entryClearance();
                    where += String.format(Locale.ROOT, "; %s in space %.0f over the edge, going %.0f against Earth", brief(sub.getUniqueId()), over, against.length());
                    if (capsule && over < RETURNS.get(Math.min(index, RETURNS.size() - 1)).down() / 5 + 2) aboutToCross = true;
                } else {
                    where += String.format(Locale.ROOT, "; %s in %s at Y %.1f going %.1f %.1f %.1f, leaning %.0f degrees", brief(sub.getUniqueId()), world(level.dimension()), at.y(), v.x, v.y, v.z, Math.toDegrees(Math.acos(Math.clamp(sub.logicalPose().orientation().transform(new Vector3d(0, 1, 0)).y, -1, 1))));
                    if (capsule && speedAtEdge.startsWith("never")) speedAtEdge = String.format(Locale.ROOT, "crossed at %.0f blocks a second, %.0f of them down", v.length(), -v.y);
                }
                if (!capsule) continue;
                if (handle != null && handle.isValid() && !now().loose()) handle.addLinearAndAngularVelocity(new Vector3d(), handle.getAngularVelocity(new Vector3d()).negate());
                if (heldSince == 0 && CraftCrossing.HOLD_AT_LEAST.containsKey(craft) && level.dimension().equals(CelestialBodies.SPACE) && CraftCrossing.held > heldBefore) heldSince = 1;
                boolean pilot = false;
                for (var chunk : sub.getPlot().getLoadedChunks()) for (var entity : chunk.getChunk().getBlockEntities().values())
                    if (entity instanceof ControlPanelBlockEntity panel && player.getUUID().equals(panel.pilot())) pilot = true;
                pilotKept = pilot;
                where += player.level() == level ? String.format(Locale.ROOT, ", the player as the server has them %.1f from it", player.position().distanceTo(local)) : ", the player in another world";
                where += pilot ? ", at its controls" : ", nobody at its controls";
            }
        }
        var on = SableCompanion.INSTANCE.getTrackingSubLevel(player);
        UUID frozen = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
        line(String.format(Locale.ROOT, "S %d (%d ms) %s: Sable on %s, frozen %s, deck told %s, %s, fall %.2f, health %.1f%s", server.getTickCount(), took, world(player.level().dimension()),
                brief(on == null ? null : on.getUniqueId()), brief(frozen), DeckSpot.lastTold(player).replace(craft == null ? "?" : craft.toString(), "capsule"),
                player.onGround() ? "on ground" : "in the air", player.fallDistance, player.getHealth(), where));
    }
    private static int heldBefore;

    private static void hurt(LivingIncomingDamageEvent event) {
        if (!watching || !(event.getEntity() instanceof ServerPlayer)) return;
        String said = String.format(Locale.ROOT, " %.1f half hearts (%s)", event.getAmount(), event.getSource().getMsgId());
        if (hurt.length() < 200) hurt += said;
        line("!!!! hurt:" + said);
        event.setCanceled(true);
    }

    private static void stall(int ms) {
        line("#### the server held up " + ms + " ms by the test");
        long from = System.nanoTime();
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        stalled += (System.nanoTime() - from) / 1_000_000;
    }

    private static void goToBuild(ServerPlayer player) {
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        var earth = CelestialBodies.EARTH;
        double out = Math.max(60_000, 1.7 * (earth.halfSize() + Atmosphere.top(Atmosphere.EARTH)));
        player.setGameMode(GameType.CREATIVE);
        player.teleportTo(space, 3000.5 + 200 * index, 1000.01, -out - 0.5, Set.of(), 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }

    private static void build(ServerPlayer player, Return way) {
        var level = player.serverLevel();
        origin = BlockPos.containing(player.position()).offset(-2, -2, -2);
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            level.setBlockAndUpdate(origin.offset(x, 0, z), RocketryContent.HEAT_SHIELD.get().defaultBlockState().setValue(HeatShieldBlock.FACING, Direction.DOWN));
            level.setBlockAndUpdate(origin.offset(x, 1, z), Blocks.IRON_BLOCK.defaultBlockState());
            for (int y = 2; y <= 3; y++) if (x == 0 || z == 0 || x == 4 || z == 4) level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.GLASS.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(x, 4, z), Blocks.IRON_BLOCK.defaultBlockState());
        }
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            var at = origin.offset(x, 0, z);
            level.setBlockAndUpdate(at, HeatShieldBlock.joined(level.getBlockState(at), level, at));
        }
        level.setBlockAndUpdate(origin.offset(2, 2, 1), RocketryContent.CONTROL_PANEL.get().defaultBlockState());
        network = ((ControlPanelBlockEntity) level.getBlockEntity(origin.offset(2, 2, 1))).network();
        if (way.drogue()) level.setBlockAndUpdate(origin.offset(2, 5, 2), RocketryContent.DROGUE_CHUTE.get().defaultBlockState());
        for (int i = 0; i < way.stages(); i++) {
            var from = stage(i);
            for (int x = 0; x < 3; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 3; z++) level.setBlockAndUpdate(from.offset(x, y, z), Blocks.IRON_BLOCK.defaultBlockState());
            assemble(player, from, from.offset(2, 3, 2));
        }
        assemble(player, origin, origin.offset(4, way.drogue() ? 5 : 4, 4));
    }
    private static BlockPos stage(int i) { return origin.offset(i == 0 ? 14 : -14, 0, 0); }
    static void assemble(ServerPlayer player, BlockPos from, BlockPos to) {
        var source = player.server.createCommandSourceStack().withLevel(player.serverLevel()).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
    }
    static ServerSubLevel near(ServerLevel level, Vec3 middle) {
        ServerSubLevel best = null;
        double closest = 5;
        for (var any : SubLevelContainer.getContainer(level).getAllSubLevels()) {
            if (!(any instanceof ServerSubLevel found) || found.isRemoved()) continue;
            var box = found.boundingBox();
            double apart = middle.distanceTo(new Vec3((box.minX() + box.maxX()) / 2, (box.minY() + box.maxY()) / 2, (box.minZ() + box.maxZ()) / 2));
            if (apart < closest) { closest = apart; best = found; }
        }
        return best;
    }

    private static Vec3 ground() { return new Vec3(21_000 + 7_000 * (index % 8), 0, 9_000 + 4_000 * (index / 8)); }

    private static void moveOut(ServerPlayer player, Return way) {
        var level = player.serverLevel();
        var sub = near(level, Vec3.atLowerCornerOf(origin).add(2.5, 2.5, 2.5));
        CosmosClientSmoke.require(sub != null, "The capsule must have become a craft");
        craft = sub.getUniqueId();
        STAGES.clear();
        List<ServerSubLevel> dropped = new ArrayList<>();
        for (int i = 0; i < way.stages(); i++) {
            var stage = near(level, Vec3.atLowerCornerOf(stage(i)).add(1.5, 2, 1.5));
            CosmosClientSmoke.require(stage != null && stage != sub, "Stage " + (i + 1) + " must have become a craft");
            STAGES.add(stage.getUniqueId());
            dropped.add(stage);
        }
        var pose = sub.logicalPose();
        spot = pose.transformPositionInverse(new Vector3d(origin.getX() + 2.5, origin.getY() + 2.0, origin.getZ() + 2.5));
        CraftTracking.leaving(player, level, true);
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        long time = level.getGameTime();
        var moved = put(sub, ground(), new Vec3(0, way.down() * way.seconds(), 0), time);
        Vector3d at = moved.transformPosition(new Vector3d(spot));
        if (!dropped.isEmpty()) put(dropped.get(0), ground(), new Vec3(70, way.down() * (way.seconds() - 3), 25), time);
        if (dropped.size() > 1) put(dropped.get(1), ground(), new Vec3(-60, way.down() * way.seconds() + 50, -40), time);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        Vector3d feetUp = moved.orientation().transform(new Vector3d(0, 0.05, 0));
        player.connection.teleport(at.x + feetUp.x, at.y + feetUp.y, at.z + feetUp.z, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
    }
    static Pose3d put(ServerSubLevel sub, Vec3 ground, Vec3 off, long time) {
        var earth = CelestialBodies.EARTH;
        var frame = earth.frameAt(ground.x, ground.z, time);
        Vec3 truly = earth.spacePosition(new Vec3(ground.x, CelestialBody.SURFACE_DATUM, ground.z), time)
                .add(frame.toSpace(new Vec3(off.x, earth.entryClearance() + off.y, off.z)));
        var slot = SpaceFrame.of(earth);
        Vec3 local = slot.toLocal(truly, time), wind = slot.localVelocity(earth.pointVelocity(truly, time).scale(20), time);
        var moved = new Pose3d(sub.logicalPose());
        moved.orientation().set(frame.rotation());
        moved.position().set(local.x, local.y, local.z);
        var handle = RigidBodyHandle.of(sub);
        handle.teleport(new Vector3d(moved.position()), moved.orientation());
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate().add(wind.x, wind.y, wind.z), handle.getAngularVelocity(new Vector3d()).negate());
        return moved;
    }

    private static void board(ServerPlayer player) {
        var level = player.serverLevel();
        var sub = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(craft);
        CosmosClientSmoke.require(sub != null, "The capsule must be over Earth");
        CraftTracking.send(player, sub);
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
    }

    private static void launch(ServerPlayer player, Return way) {
        var level = player.server.getLevel(CelestialBodies.SPACE);
        player.setGameMode(GameType.SURVIVAL);
        player.setHealth(player.getMaxHealth());
        player.fallDistance = 0;
        hurt = "";
        mostFall = 0;
        longestTick = excused = stalled = 0;
        speedAtEdge = "never crossed";
        pilotKept = false;
        heldBefore = CraftCrossing.held;
        if (way.stop() == Stop.SERVER_AT_EDGE) CraftCrossing.HOLD_AT_LEAST.put(craft, KEPT_AT_EDGE);
        push(level, craft, way.across(), way.down());
        for (var stage : STAGES) push(level, stage, way.across(), way.down());
        if (way.loose()) {
            var sub = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(craft);
            var handle = RigidBodyHandle.of(sub);
            var pose = sub.logicalPose();
            var turned = new Quaterniond(pose.orientation()).rotateZ(Math.toRadians(way.turned()));
            handle.teleport(new Vector3d(pose.position()), turned);
            handle.addLinearAndAngularVelocity(new Vector3d(), turned.transform(new Vector3d(0.3, 0, 1).normalize(way.spin())));
        }
        lastTick = System.nanoTime();
        watching = true;
        System.out.println("COSMOS_SMOKE: homecoming: let go, " + way);
    }
    static void push(ServerLevel level, UUID id, double across, double down) {
        var sub = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(id);
        CosmosClientSmoke.require(sub != null, "Every craft must still be over Earth");
        var earth = CelestialBodies.EARTH;
        double time = level.getGameTime();
        var p = sub.logicalPose().position();
        Vec3 local = new Vec3(p.x(), p.y(), p.z());
        var slot = SpaceFrame.at(local);
        Vec3 truly = slot.toTrue(local, time);
        Vec3 wanted = slot.localVelocity(earth.pointVelocity(truly, time).scale(20).add(earth.frameOver(truly, time).toSpace(new Vec3(across, -down, 0))), time);
        var handle = RigidBodyHandle.of(sub);
        Vector3d now = handle.getLinearVelocity(new Vector3d());
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(wanted.x - now.x, wanted.y - now.y, wanted.z - now.z), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static void takeControls(ServerPlayer player) {
        var panel = RocketNetworks.panel(player.server.getLevel(CelestialBodies.SPACE), network);
        if (panel != null) RocketControl.use(player, panel);
        CosmosClientSmoke.require(panel != null && player.getUUID().equals(panel.pilot()), "The player must have the capsule's controls: "
                + (panel == null ? "no panel found" : "out of reach"));
        System.out.println("COSMOS_SMOKE: homecoming: the chute key: " + Parachutes.press(panel).getString());
    }

    private static void clearAway(ServerPlayer player) {
        player.setGameMode(GameType.CREATIVE);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.fallDistance = 0;
        List<UUID> ours = new ArrayList<>(STAGES);
        ours.add(craft);
        for (var level : player.server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts == null) continue;
            for (UUID id : ours) if (crafts.getSubLevel(id) instanceof ServerSubLevel sub)
                crafts.removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
        }
    }

    private HomecomingSmoke() {}
}
