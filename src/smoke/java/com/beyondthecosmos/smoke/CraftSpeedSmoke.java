package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftGravity;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** Fast flight in space aboard a Create Aeronautics craft. */
final class CraftSpeedSmoke {
    private static final String MODE = System.getProperty("beyondthecosmos.smoke.only", "");
    private static final boolean SEATED = MODE.equals("craftspeed-seated"), FAST = MODE.equals("craftspeed-fast"), FAR = MODE.equals("craftspeed-far"),
            LONG = MODE.equals("craftspeed-long"), PANEL = MODE.equals("craftspeed-panel");
    private static final double[] SPEEDS = FAST ? new double[] {800, 1600, 3200, 5000, 8000} : LONG ? new double[] {400}
            : PANEL ? new double[] {50, 100, 200, 400} : new double[] {25, 50, 100, 200, 400};
    private static final int PHASE = LONG ? 2400 : 200;
    private static int step, ticks, phase, inSpaceSince, aboardFor;
    private static volatile UUID craft;
    private static final List<String> FAILURES = new ArrayList<>();

    private static volatile boolean flying;
    private static volatile long lastTickAt, longestGap, serverTicks, gapsOver100;
    private static volatile int reloads, missingOnServer;
    private static volatile double furthestPlayer, startX, endX, endSpeed;
    private static volatile long startTick, endTick;
    private static ServerSubLevel seen;
    private static int missingInGame, notAboard;
    private static final List<Double> moves = new ArrayList<>();
    private static final List<Double> lags = new ArrayList<>();
    private static Vec3 lastInGame;
    private static Field newest;
    private static final ArrayDeque<String> recent = new ArrayDeque<>();
    private static double furthestSpot;
    private static Vec3 firstSpot;

    static boolean tick(Minecraft game) {
        ticks++;
        OnFrame.gameTicks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(CraftSpeedSmoke::goOut);
                if (inSpaceSince == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) inSpaceSince = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (inSpaceSince == 0) return false;
                if (ticks == inSpaceSince + 40) CosmosClientSmoke.server(CraftSpeedSmoke::build);
                if (ticks == inSpaceSince + 50) CosmosClientSmoke.server(CraftSpeedSmoke::board);
                if (ticks > inSpaceSince + 50 && craft != null && aboard(game)) aboardFor++;
                else aboardFor = 0;
                if (aboardFor > 20 && ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel() == null) {
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    step = 1;
                    ticks = 0;
                }
                if (ticks >= inSpaceSince + 400) {
                    var crafts = SubLevelContainer.getContainer(game.level);
                    var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(game.player);
                    CosmosClientSmoke.require(false, "The deck never became a craft with the player on it: craft " + craft + ", aboard " + aboard(game)
                            + "; in their game in " + game.level.dimension().location() + " at " + game.player.position() + ", seated " + game.player.isPassenger()
                            + " on " + game.player.getVehicle() + ", its craft " + (on == null ? "none" : on.getUniqueId()) + ", Sable holding them "
                            + (((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel() != null)
                            + "; crafts there " + (crafts == null ? "none" : crafts.getAllSubLevels().size() + ", ours " + (craft != null && crafts.getSubLevel(craft) != null)));
                }
            }
            case 1 -> {
                boolean record = System.getenv("COSMOS_SMOKE_JFR") != null;
                int flown = phase;
                if (ticks == 1) {
                    double speed = SPEEDS[phase];
                    missingInGame = 0;
                    notAboard = 0;
                    furthestSpot = 0;
                    firstSpot = null;
                    moves.clear();
                    lags.clear();
                    lastInGame = null;
                    CosmosClientSmoke.server(player -> {
                        if (record && flown == SPEEDS.length - 2) command(player, "jfr start");
                        send(player, speed);
                    });
                }
                if (ticks > 20) watchGame(game);
                if (ticks == 20) {
                    CosmosClientSmoke.server(player -> begin());
                    OnFrame.start();
                }
                if (ticks % 40 == 0) report(game);
                if (PANEL) panel(game, ticks, SPEEDS[phase]);
                else if (ticks == 100) CosmosClientSmoke.capture(String.format(Locale.ROOT, SEATED ? "craft-speed-seated-%03d.png" : "craft-speed-%03d.png", (int) SPEEDS[phase]));
                if (ticks == PHASE) {
                    OnFrame.stop();
                    CosmosClientSmoke.server(player -> {
                        end();
                        if (record && flown == SPEEDS.length - 1) command(player, "jfr stop");
                    });
                }
                if (ticks == PHASE + 5) {
                    judge(SPEEDS[phase]);
                    ticks = 0;
                    if (++phase == SPEEDS.length) step = 2;
                }
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(CraftSpeedSmoke::removeCraft);
                if (ticks > 10) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Fast flight in space aboard a craft: " + String.join("; ", FAILURES));
                    return true;
                }
            }
        }
        return false;
    }

    private static void goOut(ServerPlayer player) {
        for (var level : player.server.getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts != null) for (var left : List.copyOf(crafts.getAllSubLevels()))
                crafts.removeSubLevel(left, SubLevelRemovalReason.REMOVED);
        }
        double x = Math.floor((System.nanoTime() % 60_000L + 60_000L) % 60_000L - 40_000) + 0.5, z = FAR ? -673_749.5 : 60_000.5;
        if (FAR) x -= 243_000;
        long time = player.level().getGameTime();
        for (int tries = 0; tries < 40 && nearAWorld(x, z, time); tries++) x += 25_000;
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft speed: flying from %.1f 101 %.1f, %.0f blocks from Earth", x, z, Math.hypot(x, z)));
        player.teleportTo(space, x, 101, z, Set.of(), -90, 10);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static boolean nearAWorld(double x, double z, long time) {
        double length = 0;
        for (double speed : SPEEDS) length += speed * PHASE / 20.0;
        Vec3 from = new Vec3(x, 101, z), to = new Vec3(x + length, 101, z);
        for (var body : CelestialBodies.ALL)
            if (apart(body.center(time), from, to) < 2 * body.halfSize() + 5_000) return true;
        return apart(CelestialBodies.sunPosition(time), from, to) < 30_000;
    }
    private static double apart(Vec3 point, Vec3 from, Vec3 to) {
        Vec3 line = to.subtract(from);
        double along = Math.clamp(point.subtract(from).dot(line) / line.lengthSqr(), 0, 1);
        return point.distanceTo(from.add(line.scale(along)));
    }

    private static BlockPos deck;

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        CosmosClientSmoke.require(level.dimension().equals(CelestialBodies.SPACE), "The deck must be built in space, but the player is in "
                + level.dimension().location() + " at " + player.position());
        deck = BlockPos.containing(player.position()).below();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
            level.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
        if (SEATED) {
            var seat = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:white_seat"));
            CosmosClientSmoke.require(seat != Blocks.AIR, "The seated craft speed test needs Create's seat");
            level.setBlockAndUpdate(deck.above(), seat.defaultBlockState());
        }
        if (PANEL) {
            BlockPos at = deck.offset(2, 1, 0);
            level.setBlockAndUpdate(at, RocketryContent.CONTROL_PANEL.get().defaultBlockState().setValue(ControlPanelBlock.FACING, Direction.WEST));
            panelNetwork = ((ControlPanelBlockEntity) level.getBlockEntity(at)).network();
        }
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                deck.getX() - 2, deck.getY(), deck.getZ() - 2, deck.getX() + 2, deck.getY() + (SEATED || PANEL ? 1 : 0), deck.getZ() + 2));
    }

    private static void board(ServerPlayer player) {
        var level = player.serverLevel();
        var crafts = SubLevelContainer.getContainer(level);
        CosmosClientSmoke.require(crafts != null && crafts.getAllSubLevels().size() == 1, "The deck must have become one craft in space: "
                + (crafts == null ? "no crafts there" : crafts.getAllSubLevels().size() + " crafts"));
        var sub = (ServerSubLevel) crafts.getAllSubLevels().getFirst();
        craft = sub.getUniqueId();
        CraftGravity.exempt(sub, true);
        if (PANEL) {
            var panel = RocketNetworks.panel(level, panelNetwork);
            CosmosClientSmoke.require(panel != null, "The control panel must be on the craft");
            panelAt = panel.getBlockPos();
        }
        if (SEATED) {
            BlockPos seat = null;
            var blocks = sub.getPlot().getBoundingBox();
            for (BlockPos at : BlockPos.betweenClosed(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ()))
                if (BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock()).getPath().endsWith("_seat")) seat = at.immutable();
            CosmosClientSmoke.require(seat != null, "The seat must be among the craft's blocks");
            try {
                Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
                        .getMethod("sitDown", Level.class, BlockPos.class, Entity.class)
                        .invoke(null, level, seat, player);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("COSMOS_SMOKE: could not sit the player in the seat", e);
            }
            System.out.println("COSMOS_SMOKE: craft speed: a craft in space at " + deck + ", " + craft + ", the player seated: " + player.isPassenger());
            return;
        }
        Vector3d at = new Vector3d(deck.getX() + 0.5, deck.getY() + 1.0, deck.getZ() + 0.5);
        player.teleportTo(level, at.x, at.y, at.z, Set.of(), -90, 10);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        Vector3d spot = sub.logicalPose().transformPositionInverse(new Vector3d(at));
        ((PlayerFreezeExtension) player).sable$freezeTo(craft, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(craft, spot)));
        System.out.println("COSMOS_SMOKE: craft speed: a craft in space at " + deck + ", " + craft);
    }

    @Nullable
    private static ServerSubLevel craft(MinecraftServer server) {
        var crafts = SubLevelContainer.getContainer(server.getLevel(CelestialBodies.SPACE));
        return crafts == null || craft == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel sub ? sub : null;
    }

    private static void send(ServerPlayer player, double speed) {
        var sub = craft(player.server);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to be sent along at " + speed);
        var handle = RigidBodyHandle.of(sub);
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(speed - v.x, -v.y, -v.z), handle.getAngularVelocity(new Vector3d()).negate());
    }

    private static void begin() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        var sub = craft(server);
        seen = sub;
        reloads = 0;
        missingOnServer = 0;
        furthestPlayer = 0;
        longestGap = 0;
        gapsOver100 = 0;
        serverTicks = 0;
        lastTickAt = 0;
        outsideTicks = 0;
        unloadedTicks = 0;
        outsideApart = 0;
        startTick = server.getTickCount();
        startX = sub == null ? Double.NaN : trueX(sub);
        flying = true;
    }
    private static double trueX(ServerSubLevel sub) {
        var at = sub.logicalPose().position();
        return SpaceFrame.toTrue(new Vec3(at.x(), at.y(), at.z()), sub.getLevel().getGameTime()).x;
    }

    private static void end() {
        flying = false;
        var server = Minecraft.getInstance().getSingleplayerServer();
        var sub = craft(server);
        endTick = server.getTickCount();
        endX = sub == null ? Double.NaN : trueX(sub);
        var handle = sub == null ? null : RigidBodyHandle.of(sub);
        endSpeed = handle == null || !handle.isValid() ? Double.NaN : handle.getLinearVelocity(new Vector3d()).length();
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnServer {
        @SubscribeEvent static void tick(ServerTickEvent.Post event) {
            if (!flying) return;
            long now = System.nanoTime();
            if (lastTickAt != 0) {
                long gap = now - lastTickAt;
                longestGap = Math.max(longestGap, gap);
                if (gap > 100_000_000L) gapsOver100++;
            }
            lastTickAt = now;
            serverTicks++;
            var sub = craft(event.getServer());
            if (sub == null) {
                if (missingOnServer++ == 0) {
                    var players = event.getServer().getPlayerList().getPlayers();
                    System.out.println("COSMOS_SMOKE: craft speed: the craft is gone on the server at tick " + event.getServer().getTickCount() + ", last at "
                            + lastAt + ", the player at " + (players.isEmpty() ? "nowhere" : players.getFirst().position()));
                }
                return;
            }
            if (sub != seen) { reloads++; seen = sub; }
            lastAt = new Vec3(sub.logicalPose().position().x(), sub.logicalPose().position().y(), sub.logicalPose().position().z());
            var players = event.getServer().getPlayerList().getPlayers();
            if (players.isEmpty()) return;
            var player = players.getFirst();
            var at = sub.logicalPose().position();
            double apart = player.position().distanceTo(new Vec3(at.x(), at.y(), at.z()));
            if (player.level().dimension().equals(CelestialBodies.SPACE)) furthestPlayer = Math.max(furthestPlayer, apart);
            var box = sub.boundingBox();
            var chunks = sub.getLevel().getChunkSource();
            boolean outside = false, unloaded = false;
            for (int x = ((int) Math.floor(box.minX() - 1)) >> 4; x <= ((int) Math.floor(box.maxX() + 1)) >> 4; x++)
                for (int z = ((int) Math.floor(box.minZ() - 1)) >> 4; z <= ((int) Math.floor(box.maxZ() + 1)) >> 4; z++) {
                    if (!chunks.chunkMap.getDistanceManager().inBlockTickingRange(ChunkPos.asLong(x, z))) outside = true;
                    if (chunks.getChunkNow(x, z) == null) unloaded = true;
                }
            if (outside) { outsideTicks++; outsideApart = Math.max(outsideApart, apart); }
            if (unloaded) unloadedTicks++;
        }
    }
    private static volatile int outsideTicks, unloadedTicks;
    private static volatile Vec3 lastAt;
    private static volatile double outsideApart;

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnFrame {
        private record Frame(double at, Vec3 camera, Vec3 craft) {}
        private static final List<Frame> FRAMES = new ArrayList<>();
        private static boolean on;
        static long gameTicks;
        static void start() { FRAMES.clear(); on = true; }
        static void stop() { on = false; }

        @SubscribeEvent static void frame(RenderLevelStageEvent event) {
            if (!on || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
            var game = Minecraft.getInstance();
            var crafts = game.level == null ? null : SubLevelContainer.getContainer(game.level);
            if (crafts == null || craft == null || !(crafts.getSubLevel(craft) instanceof ClientSubLevel on)) return;
            float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            var drawn = on.renderPose(partial).position();
            double time = game.level.getGameTime() + (double) partial;
            FRAMES.add(new Frame(gameTicks + partial, SpaceFrame.toTrue(event.getCamera().getPosition(), time),
                    SpaceFrame.toTrue(new Vec3(drawn.x(), drawn.y(), drawn.z()), time)));
        }

        static String figures() {
            if (FRAMES.size() < 10) return "only " + FRAMES.size() + " frames";
            List<Vec3> offsets = new ArrayList<>();
            for (var frame : FRAMES) offsets.add(frame.camera().subtract(frame.craft()));
            Vec3 usual = median(offsets);
            double wobble = 0;
            for (var offset : offsets) wobble = Math.max(wobble, offset.distanceTo(usual));
            String camera = steps(true), drawn = steps(false);
            return String.format(Locale.ROOT, "%d frames; the camera at most %.3f blocks off its place on the craft; camera %s; craft %s",
                    FRAMES.size(), wobble, camera, drawn);
        }

        private static String steps(boolean camera) {
            List<Double> speeds = new ArrayList<>();
            for (int i = 1; i < FRAMES.size(); i++) {
                var a = FRAMES.get(i - 1);
                var b = FRAMES.get(i);
                double seconds = (b.at() - a.at()) / 20;
                Vec3 from = camera ? a.camera() : a.craft(), to = camera ? b.camera() : b.craft();
                if (seconds > 1.0E-4) speeds.add(to.distanceTo(from) / seconds);
            }
            if (speeds.size() < 3) return "too few frames";
            List<Double> sorted = new ArrayList<>(speeds);
            sorted.sort(null);
            double usual = sorted.get(sorted.size() / 2), worst = 0;
            int hitches = 0;
            for (int i = 1; i + 1 < speeds.size(); i++) {
                double off = Math.abs(speeds.get(i) - (speeds.get(i - 1) + speeds.get(i + 1)) / 2) / Math.max(usual, 1.0E-6);
                worst = Math.max(worst, off);
                if (off > 0.25) hitches++;
            }
            return String.format(Locale.ROOT, "%.1f blocks a second as drawn, %d uneven frames, the worst %.0f%% off", usual, hitches, worst * 100);
        }

        private static Vec3 median(List<Vec3> points) {
            List<Double> x = new ArrayList<>(), y = new ArrayList<>(), z = new ArrayList<>();
            for (var p : points) { x.add(p.x); y.add(p.y); z.add(p.z); }
            x.sort(null); y.sort(null); z.sort(null);
            int half = points.size() / 2;
            return new Vec3(x.get(half), y.get(half), z.get(half));
        }
    }

    private static void watchGame(Minecraft game) {
        var crafts = SubLevelContainer.getContainer(game.level);
        var on = crafts == null ? null : crafts.getSubLevel(craft);
        if (on == null) { missingInGame++; return; }
        var at = on.logicalPose().position();
        Vec3 here = SpaceFrame.toTrue(new Vec3(at.x(), at.y(), at.z()), game.level.getGameTime());
        if (lastInGame != null) moves.add(here.distanceTo(lastInGame));
        lastInGame = here;
        if (crafts instanceof ClientSubLevelContainer client) {
            var state = client.getInterpolation();
            try {
                if (newest == null) {
                    newest = state.getClass().getDeclaredField("mostRecentTick");
                    newest.setAccessible(true);
                }
                double latest = newest.getDouble(state), pointer = state.getTickPointer();
                double move = moves.isEmpty() ? 0 : moves.getLast();
                lags.add(latest - pointer);
                recent.addLast(String.format(Locale.ROOT, "[newest %.0f pointer %.2f behind %.2f move %.2f]", latest, pointer, latest - pointer, move));
                if (recent.size() > 6) recent.removeFirst();
                double usual = SPEEDS[phase] / 20;
                if (moves.size() > 5 && Math.abs(move - usual) / usual > 0.15)
                    System.out.println("COSMOS_SMOKE: craft speed uneven tick at " + SPEEDS[phase] + ": " + String.join(" ", recent));
            } catch (ReflectiveOperationException e) {
                newest = null;
            }
        }
        if (!aboard(game)) notAboard++;
        if (SEATED) return;
        Vec3 spot = CabinEyes.feet(game.player, on.logicalPose(), game.player.position());
        if (firstSpot == null) firstSpot = spot;
        furthestSpot = Math.max(furthestSpot, spot.distanceTo(firstSpot));
    }

    private static boolean aboard(Minecraft game) {
        if (!SEATED) return SableCrew.aboard(game.player);
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(game.player);
        return game.player.isPassenger() && on != null && on.getUniqueId().equals(craft);
    }

    private static void report(Minecraft game) {
        var crafts = SubLevelContainer.getContainer(game.level);
        var on = crafts == null ? null : crafts.getSubLevel(craft);
        var server = Minecraft.getInstance().getSingleplayerServer();
        var runtime = Runtime.getRuntime();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft speed %.0f: player at %s, craft in their game %s, aboard %s, server tick %d;"
                        + " space chunks on the server %d, in the game %d; memory in use %d MB of %d", SPEEDS[phase], game.player.position(),
                on == null ? "missing" : "at " + on.logicalPose().position(), SableCrew.aboard(game.player), server.getTickCount(),
                server.getLevel(CelestialBodies.SPACE).getChunkSource().getLoadedChunksCount(), game.level.getChunkSource().getLoadedChunksCount(),
                (runtime.totalMemory() - runtime.freeMemory()) >> 20, runtime.maxMemory() >> 20));
    }

    private static void judge(double speed) {
        long ticksServed = endTick - startTick;
        double went = ticksServed <= 0 ? Double.NaN : (endX - startX) / ticksServed * 20;
        String line = String.format(Locale.ROOT, "%.0f blocks a second: the server ran %d ticks in %d (%.0f%%), longest gap %.0f ms, %d over 100 ms;"
                        + " the craft went %.1f a second (%.1f at the end), put away and loaded again %d times, missing on the server %d ticks,"
                        + " the player at most %.1f blocks from it there; in their game missing %d ticks, the player off its deck %d ticks, at most %.2f blocks from their spot",
                speed, ticksServed, PHASE - 20, 100.0 * ticksServed / (PHASE - 20), longestGap / 1e6, gapsOver100, went, endSpeed, reloads, missingOnServer,
                furthestPlayer, missingInGame, notAboard, furthestSpot);
        System.out.println("COSMOS_SMOKE: craft speed: " + line);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft speed: %.0f blocks a second: over a chunk outside every ticking range %d ticks"
                + " (the player up to %.1f blocks from it then), over a chunk not loaded yet %d ticks", speed, outsideTicks, outsideApart, unloadedTicks));
        List<Double> sorted = new ArrayList<>(moves);
        sorted.sort(null);
        double usual = sorted.isEmpty() ? Double.NaN : sorted.get(sorted.size() / 2), uneven = 0;
        for (double move : moves) uneven = Math.max(uneven, Math.abs(move - usual) / usual);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft speed: %.0f blocks a second, in the player's game: each tick it moved %.2f blocks,"
                + " at most %.1f%% more or less; %s", speed, usual, uneven * 100, OnFrame.figures()));
        double lagSum = 0, lagLeast = Double.MAX_VALUE, lagMost = -Double.MAX_VALUE;
        int pastNewest = 0;
        for (double lag : lags) {
            lagSum += lag;
            lagLeast = Math.min(lagLeast, lag);
            lagMost = Math.max(lagMost, lag);
            if (lag < 0) pastNewest++;
        }
        if (!lags.isEmpty()) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft speed: %.0f blocks a second: drawn on average %.2f ticks"
                + " behind the newest the server sent (%.2f to %.2f), past it %d ticks", speed, lagSum / lags.size(), lagLeast, lagMost, pastNewest));
        List<String> wrong = new ArrayList<>();
        if (!(uneven < 0.15)) wrong.add(String.format(Locale.ROOT, "in the player's game it jerked along (a tick's move up to %.0f%% off)", uneven * 100));
        if (ticksServed < (PHASE - 20) * 0.9) wrong.add("the server fell behind");
        if (longestGap > 250_000_000L) wrong.add("a server tick took " + longestGap / 1_000_000 + " ms");
        if (reloads > 0 || missingOnServer > 0) wrong.add("the craft was put away");
        double top = CosmosConfig.CRAFT_TOP_SPEED.get(), held = Math.min(speed, top);
        if (!(endSpeed >= held * 0.98) || !(went >= held * 0.95)) wrong.add("the craft slowed down");
        if (endSpeed > top * 1.001 || went > top * 1.01) wrong.add(String.format(Locale.ROOT, "the craft went past the top speed (%.0f): %.1f a second", top, went));
        if (missingInGame > 0) wrong.add("the craft went missing in the player's game");
        if (notAboard > 0 || furthestSpot > 1) wrong.add("the player came off the deck");
        if (!wrong.isEmpty()) FAILURES.add((int) speed + " blocks a second: " + String.join(", ", wrong));
    }

    private static UUID panelNetwork;
    private static volatile BlockPos panelAt;
    private static boolean panelSeen, panelLost;

    private static void panel(Minecraft game, int ticks, double speed) {
        if (ticks == 60) {
            CosmosClientSmoke.server(player -> {
                var panel = RocketNetworks.panel(player.level(), panelNetwork);
                if (panel == null) return;
                double server = Math.sqrt(SableRocketry.distanceSquared(player.level(), player.getEyePosition(), panel.getBlockPos().getCenter()));
                double deck = SableRocketry.onDeck(player, panel);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: craft speed panel: at %.0f blocks a second the server has the pilot's eye %.1f blocks"
                        + " from the panel, %s on the deck; in reach %s", speed, server, deck < 0 ? "no spot told" : String.format(Locale.ROOT, "%.1f", Math.sqrt(deck)),
                        RocketControl.inReach(player, panel)));
            });
            panelSeen = panelLost = false;
            if (panelAt != null) game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(panelAt), Direction.WEST, panelAt, false));
        }
        if (ticks > 60 && ticks <= 100) {
            if (RocketControlClient.panel() != null) panelSeen = true;
            else if (panelSeen && !panelLost) {
                panelLost = true;
                System.out.println("COSMOS_SMOKE: craft speed panel: at " + (int) speed + " blocks a second the controls were let go " + (ticks - 60) + " ticks after the click");
            }
        }
        if (ticks == 90) CosmosClientSmoke.captureWithGui(String.format(Locale.ROOT, "craft-speed-panel-%03d.png", (int) speed));
        if (ticks == 100) {
            System.out.println("COSMOS_SMOKE: craft speed panel: at " + (int) speed + " blocks a second the controls "
                    + (!panelSeen ? "never came up" : panelLost ? "came up and were let go" : "came up and were kept"));
            if (!panelSeen || panelLost) FAILURES.add((int) speed + " blocks a second: the controls " + (panelSeen ? "were let go again after the click" : "never came up on the click"));
        }
        RocketControlClient.LEAVE.setDown(ticks >= 102 && ticks <= 104);
        if (ticks == 115 && RocketControlClient.panel() != null) FAILURES.add((int) speed + " blocks a second: Backspace did not let go of the controls");
    }

    private static void command(ServerPlayer player, String command) {
        player.server.getCommands().performPrefixedCommand(player.server.createCommandSourceStack().withPermission(4), command);
    }

    private static void removeCraft(ServerPlayer player) {
        var sub = craft(player.server);
        if (sub != null) SubLevelContainer.getContainer(sub.getLevel()).removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
    }

    private CraftSpeedSmoke() {}
}
