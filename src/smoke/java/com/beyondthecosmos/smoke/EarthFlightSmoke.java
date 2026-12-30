package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

final class EarthFlightSmoke {
    private static final String MODE = System.getProperty("beyondthecosmos.smoke.only", "");
    private static final double[] SPEEDS = {50, 100, 150, 200};
    private static final int PHASE = 300;
    private static final double HIGH = 2000, CLIMB = 150;
    private static int step, ticks, phase, readyAt, seatedFor;
    private static final List<String> FAILURES = new ArrayList<>();

    private static volatile UUID craft;
    private static volatile BlockPos deck, seat;
    private static volatile Vector3d kept;
    private static volatile String serverFailure;
    private static volatile boolean measuring;
    private static volatile long lastPost, longestGap, gapsOver100, gapsOver500, longestTick, serverTicks, stalledMs;
    private static volatile int reloads, missing, newChunks, mostBehind, underIdle, underUnloaded;
    private static volatile double startZ, endZ, endSpeed;
    private static ServerSubLevel seen;
    private static final Map<String, Integer> STALLS = new HashMap<>();
    private static Thread sampler;

    private static Vec3 lastSpot;
    private static int stillTicks, stillRun, longestStill, stillRuns;
    private static long lastFrame, longestFrame, framesOver100;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) CosmosClientSmoke.require(false, serverFailure);
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    game.options.renderDistance().set(12);
                    game.options.simulationDistance().set(14);
                    CosmosClientSmoke.server(EarthFlightSmoke::goOut);
                }
                if (readyAt == 0 && ticks > 1 && CosmosClientSmoke.ready(Level.OVERWORLD)) readyAt = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got to Earth's air");
                if (readyAt == 0) return false;
                if (ticks == readyAt + 60) CosmosClientSmoke.server(EarthFlightSmoke::build);
                if (ticks == readyAt + 70) CosmosClientSmoke.server(EarthFlightSmoke::sit);
                if (ticks > readyAt + 70 && seated(game)) seatedFor++;
                else seatedFor = 0;
                if (seatedFor > 20) {
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    CosmosClientSmoke.server(player -> kept = new Vector3d(0, CLIMB, 0));
                    step = 1;
                    ticks = 0;
                }
                CosmosClientSmoke.require(ticks < readyAt + 400, "The player was never seated on the craft");
            }
            case 1 -> {
                CosmosClientSmoke.require(seated(game), "The player must stay seated on the craft on the way up");
                if (game.player.getY() >= HIGH - 2) {
                    CosmosClientSmoke.server(player -> kept = new Vector3d(0, 0, 0));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: earth flight: up at %.0f after %d ticks, at %s", game.player.getY(), ticks, game.player.position()));
                    step = 2;
                    ticks = 0;
                }
                CosmosClientSmoke.require(ticks < 600, "The craft never got up to " + HIGH + ": at " + game.player.getY());
            }
            case 2 -> {
                double speed = SPEEDS[phase];
                if (ticks == 1) CosmosClientSmoke.server(player -> kept = new Vector3d(0, 0, speed));
                if (ticks == 20) {
                    begin();
                    lastSpot = null;
                    stillTicks = stillRun = longestStill = stillRuns = 0;
                    lastFrame = 0;
                    longestFrame = framesOver100 = 0;
                    OnFrame.on = true;
                }
                if (ticks > 20 && ticks <= PHASE) watch(game, speed);
                if (ticks == PHASE) {
                    OnFrame.on = false;
                    end();
                }
                if (ticks == PHASE + 5) {
                    judge(speed);
                    ticks = 0;
                    if (++phase == SPEEDS.length) step = 3;
                }
            }
            case 3 -> {
                if (ticks == 1) CosmosClientSmoke.server(EarthFlightSmoke::removeCraft);
                if (ticks > 10) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Fast flight over Earth aboard a craft: " + String.join("; ", FAILURES));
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
        double x = -60_000.5 - (System.nanoTime() % 40_000L + 40_000L) % 40_000L, z = -36_000.5;
        ServerLevel earth = player.server.getLevel(Level.OVERWORLD);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: earth flight: from %.1f 252 %.1f", x, z));
        deck = new BlockPos((int) Math.floor(x), 250, (int) Math.floor(z));
        player.teleportTo(earth, x, 252, z, Set.of(), 0, 10);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = player.getAbilities().mayfly;
        player.onUpdateAbilities();
    }

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        if (!level.dimension().equals(Level.OVERWORLD)) { serverFailure = "The deck must be built on Earth, but the player is in " + level.dimension().location(); return; }
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
            level.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.IRON_BLOCK.defaultBlockState());
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:white_seat"));
        if (block == Blocks.AIR) { serverFailure = "The Earth flight test needs Create's seat"; return; }
        level.setBlockAndUpdate(deck.above(), block.defaultBlockState());
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                deck.getX() - 2, deck.getY(), deck.getZ() - 2, deck.getX() + 2, deck.getY() + 1, deck.getZ() + 2));
    }

    private static void sit(ServerPlayer player) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null || crafts.getAllSubLevels().size() != 1) {
            serverFailure = "The deck must have become one craft: " + (crafts == null ? "no crafts there" : crafts.getAllSubLevels().size() + " crafts");
            return;
        }
        var sub = (ServerSubLevel) crafts.getAllSubLevels().getFirst();
        craft = sub.getUniqueId();
        kept = new Vector3d();
        set(sub, kept);
        var blocks = sub.getPlot().getBoundingBox();
        for (BlockPos at : BlockPos.betweenClosed(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX(), blocks.maxY(), blocks.maxZ()))
            if (BuiltInRegistries.BLOCK.getKey(sub.getLevel().getBlockState(at).getBlock()).getPath().endsWith("_seat")) seat = at.immutable();
        if (seat == null) { serverFailure = "The seat is not among the craft's blocks"; return; }
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        try {
            Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
                    .getMethod("sitDown", Level.class, BlockPos.class, Entity.class)
                    .invoke(null, player.serverLevel(), seat, player);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("COSMOS_SMOKE: could not sit the player in the seat", e);
        }
        startSampler(player.server);
        System.out.println("COSMOS_SMOKE: earth flight: a craft at " + deck + ", " + craft + ", the player seated " + player.isPassenger());
    }

    private static boolean seated(Minecraft game) {
        if (craft == null || !game.player.isPassenger()) return false;
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(game.player);
        return on != null && on.getUniqueId().equals(craft);
    }

    @Nullable
    private static ServerSubLevel craft(MinecraftServer server) {
        var crafts = SubLevelContainer.getContainer(server.getLevel(Level.OVERWORLD));
        return crafts == null || craft == null ? null : crafts.getSubLevel(craft) instanceof ServerSubLevel sub ? sub : null;
    }

    private static void set(ServerSubLevel sub, Vector3d velocity) {
        var handle = RigidBodyHandle.of(sub);
        if (handle == null || !handle.isValid()) return;
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        handle.addLinearAndAngularVelocity(new Vector3d(velocity).sub(v), handle.getAngularVelocity(new Vector3d()).negate());
    }

    private static void begin() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            var sub = craft(server);
            seen = sub;
            reloads = missing = newChunks = mostBehind = underIdle = underUnloaded = 0;
            longestGap = gapsOver100 = gapsOver500 = longestTick = serverTicks = stalledMs = 0;
            lastPost = 0;
            synchronized (STALLS) { STALLS.clear(); }
            startZ = sub == null ? Double.NaN : sub.logicalPose().position().z();
            measuring = true;
        });
    }

    private static void end() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            measuring = false;
            var sub = craft(server);
            endZ = sub == null ? Double.NaN : sub.logicalPose().position().z();
            var handle = sub == null ? null : RigidBodyHandle.of(sub);
            endSpeed = handle == null || !handle.isValid() ? Double.NaN : handle.getLinearVelocity(new Vector3d()).length();
        });
    }

    private static void watch(Minecraft game, double speed) {
        if (!seated(game)) FAILURES.add("at " + speed + " the player was not seated at tick " + ticks);
        Vec3 here = game.player.position();
        if (lastSpot != null) {
            boolean still = here.distanceTo(lastSpot) < speed / 20 * 0.1;
            if (still) {
                stillTicks++;
                if (++stillRun == 2) stillRuns++;
                longestStill = Math.max(longestStill, stillRun);
            } else stillRun = 0;
        }
        lastSpot = here;
        if (ticks % 20 == 0) {
            var server = game.getSingleplayerServer();
            var player = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().getFirst();
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: earth flight %.0f: tick %d, at %.0f %.0f %.0f; still %d (longest %d); server gap %d ms (over 100: %d); new chunks %d, most not ready by the player %d; server has the player %s",
                    speed, ticks, here.x, here.y, here.z, stillTicks, longestStill, longestGap / 1_000_000, gapsOver100, newChunks, mostBehind,
                    player == null ? "nowhere" : String.format(Locale.ROOT, "%.0f %.0f %.0f", player.getX(), player.getY(), player.getZ())));
        }
    }

    private static void judge(double speed) {
        String stalls;
        synchronized (STALLS) {
            List<Map.Entry<String, Integer>> top = new ArrayList<>(STALLS.entrySet());
            top.sort((a, b) -> b.getValue() - a.getValue());
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < Math.min(8, top.size()); i++) text.append("\n    ").append(top.get(i).getValue()).append(" x ").append(top.get(i).getKey());
            stalls = text.length() == 0 ? " none" : text.toString();
        }
        double flown = endZ - startZ, seconds = (PHASE - 20) / 20.0;
        String figures = String.format(Locale.ROOT, "at %.0f blocks a second: flew %.0f blocks (%.0f a second), speed at the end %.1f; server ticks %d, longest gap %d ms, over 100 ms %d, over 500 ms %d, longest tick %d ms; craft put away %d times, missing %d ticks; over chunks not ticking %d ticks, not loaded %d ticks; new chunks %d (%.0f a second), most not ready within render distance %d; in the game still %d ticks, %d runs of 2+, longest %d; longest frame %d ms, frames over 100 ms %d; stalled samples (10 ms each):%s",
                speed, flown, flown / seconds, endSpeed, serverTicks, longestGap / 1_000_000, gapsOver100, gapsOver500, longestTick / 1_000_000,
                reloads, missing, underIdle, underUnloaded, newChunks, newChunks / seconds, mostBehind, stillTicks, stillRuns, longestStill,
                longestFrame / 1_000_000, framesOver100, stalls);
        System.out.println("COSMOS_SMOKE: earth flight " + figures);
        if (reloads > 0 || missing > 0 || longestGap > 1_000_000_000L || longestStill >= 10) FAILURES.add(figures.substring(0, figures.indexOf("; stalled")));
    }

    private static void removeCraft(ServerPlayer player) {
        kept = null;
        measuring = false;
        if (sampler != null) { sampler.interrupt(); sampler = null; }
        player.stopRiding();
        var sub = craft(player.server);
        if (sub != null) SubLevelContainer.getContainer(sub.getLevel()).removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
        player.getAbilities().flying = player.getAbilities().mayfly;
        player.onUpdateAbilities();
    }

    private static void startSampler(MinecraftServer server) {
        if (sampler != null) return;
        Thread serverThread = server.getRunningThread();
        sampler = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try { Thread.sleep(10); } catch (InterruptedException e) { return; }
                long last = lastPost;
                if (!measuring || last == 0 || System.nanoTime() - last < 100_000_000L) continue;
                String signature = signature(serverThread.getStackTrace());
                synchronized (STALLS) { STALLS.merge(signature, 1, Integer::sum); }
            }
        }, "Earth flight stall sampler");
        sampler.setDaemon(true);
        sampler.start();
    }

    private static String signature(StackTraceElement[] stack) {
        if (stack.length == 0) return "(no stack)";
        StringBuilder text = new StringBuilder(shortName(stack[0]));
        int shown = 0;
        for (StackTraceElement frame : stack) {
            String name = frame.getClassName();
            if (!(name.startsWith("net.minecraft") || name.startsWith("dev.") || name.startsWith("com.beyondthecosmos") || name.startsWith("com.simibubi")
                    || name.startsWith("net.neoforged"))) continue;
            text.append(shown == 0 ? " | " : " < ").append(shortName(frame));
            if (++shown == 12) break;
        }
        return text.toString();
    }
    private static String shortName(StackTraceElement frame) {
        String name = frame.getClassName();
        return name.substring(name.lastIndexOf('.') + 1) + "." + frame.getMethodName() + ":" + frame.getLineNumber();
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnServer {
        private static long tickStart;

        @SubscribeEvent static void pre(ServerTickEvent.Pre event) { tickStart = System.nanoTime(); }

        @SubscribeEvent static void post(ServerTickEvent.Post event) {
            long now = System.nanoTime();
            var sub = craft(event.getServer());
            Vector3d motion = kept;
            if (motion != null && sub != null) set(sub, motion);
            if (!measuring) { lastPost = now; return; }
            if (lastPost != 0) {
                long gap = now - lastPost;
                longestGap = Math.max(longestGap, gap);
                if (gap > 100_000_000L) gapsOver100++;
                if (gap > 500_000_000L) gapsOver500++;
            }
            longestTick = Math.max(longestTick, now - tickStart);
            lastPost = now;
            serverTicks++;
            if (sub == null) { missing++; return; }
            if (sub != seen) { reloads++; seen = sub; }
            var level = sub.getLevel();
            var box = sub.boundingBox();
            var chunks = level.getChunkSource();
            boolean idle = false, unloaded = false;
            for (int x = ((int) Math.floor(box.minX() - 1)) >> 4; x <= ((int) Math.floor(box.maxX() + 1)) >> 4; x++)
                for (int z = ((int) Math.floor(box.minZ() - 1)) >> 4; z <= ((int) Math.floor(box.maxZ() + 1)) >> 4; z++) {
                    if (!chunks.chunkMap.getDistanceManager().inBlockTickingRange(ChunkPos.asLong(x, z))) idle = true;
                    if (chunks.getChunkNow(x, z) == null) unloaded = true;
                }
            if (idle) underIdle++;
            if (unloaded) underUnloaded++;
            if (serverTicks % 20 == 0 && !level.players().isEmpty()) {
                var player = level.players().getFirst();
                int cx = player.chunkPosition().x, cz = player.chunkPosition().z, behind = 0;
                for (int x = cx - 12; x <= cx + 12; x++) for (int z = cz - 12; z <= cz + 12; z++) if (chunks.getChunkNow(x, z) == null) behind++;
                mostBehind = Math.max(mostBehind, behind);
            }
        }

        @SubscribeEvent static void load(ChunkEvent.Load event) {
            if (measuring && event.isNewChunk() && event.getLevel() instanceof ServerLevel level && level.dimension().equals(Level.OVERWORLD)) newChunks++;
        }
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnFrame {
        static volatile boolean on;

        @SubscribeEvent static void frame(RenderFrameEvent.Pre event) {
            if (!on) return;
            long now = System.nanoTime();
            if (lastFrame != 0) {
                long gap = now - lastFrame;
                longestFrame = Math.max(longestFrame, gap);
                if (gap > 100_000_000L) framesOver100++;
            }
            lastFrame = now;
        }
    }

    private EarthFlightSmoke() {}
}
