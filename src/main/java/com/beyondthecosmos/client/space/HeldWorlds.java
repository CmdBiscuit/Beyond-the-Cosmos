package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.mixin.HeldWorldConnectionAccess;
import com.beyondthecosmos.mixin.HeldWorldEntityAccess;
import com.beyondthecosmos.mixin.HeldWorldLevelAccess;
import com.beyondthecosmos.mixin.HeldWorldMinecraftAccess;
import com.beyondthecosmos.mixin.HeldWorldPlayerAccess;
import com.beyondthecosmos.mixin.HeldWorldRendererAccess;
import com.beyondthecosmos.space.AheadChunk;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SeamlessWorlds;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.StarSystem;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** The worlds across the crossings. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class HeldWorlds {
    private static final Map<ResourceKey<Level>, ClientLevel> HELD = new LinkedHashMap<>();
    private static final ArrayDeque<LevelRenderer> SPARES = new ArrayDeque<>();
    private static final List<LevelRenderer> MADE = new ArrayList<>();
    private static final Map<LevelRenderer, Long> SIZES = new IdentityHashMap<>();
    @Nullable private static ClientLevel making;
    @Nullable private static CommonPlayerSpawnInfo makingWorld;
    @Nullable private static GradualSectionGrid grid;
    private static final ArrayDeque<CommonPlayerSpawnInfo> WAITING = new ArrayDeque<>();
    private static final int SECTIONS_PER_TICK = 2500;
    private static final Map<ResourceKey<Level>, ChunkPos> CENTERS = new HashMap<>();
    public static int holds, switches, respawns, fed;
    public static long switchedAt, switchNanos, holdNanos, buildNanos, takeUpNanos;
    public static double arrivalApart = -1;
    public static long busiestTickNanos, heldTickNanos;

    public static boolean justSwapped() { return switches > 0 && System.nanoTime() - switchedAt < 3_000_000_000L; }

    @Nullable public static ClientLevel held(ResourceKey<Level> dimension) { return HELD.get(dimension); }
    public static boolean pipelinesBuilt() {
        return !PlanetShape.round()
                || making == null && WAITING.isEmpty() && HELD.keySet().stream().allMatch(IrisPipelines::has);
    }
    public static int heldCount() { return HELD.size(); }

    public static void hold(SeamlessWorlds.Hold request) {
        var world = request.world();
        try {
            if (!begin(world)) answer(world.dimension(), SeamlessWorlds.Held.NOT_NOW);
        } catch (RuntimeException e) {
            BeyondTheCosmos.LOGGER.error("Could not hold {} ready; crossings into it go the old way", world.dimension().location(), e);
            cancel();
            answer(world.dimension(), SeamlessWorlds.Held.UNABLE);
        }
    }

    private static void answer(ResourceKey<Level> dimension, int status) {
        PacketDistributor.sendToServer(new SeamlessWorlds.Held(dimension, status));
    }

    private static boolean begin(CommonPlayerSpawnInfo world) {
        var game = Minecraft.getInstance();
        var connection = game.getConnection();
        ClientLevel current = game.level;
        if (current == null || connection == null || game.player == null || world.dimension().equals(current.dimension())) return false;
        if (HELD.containsKey(world.dimension())) {
            answer(world.dimension(), SeamlessWorlds.Held.HELD);
            return true;
        }
        if (making != null && making.dimension().equals(world.dimension())) return true;
        if (making != null) {
            WAITING.removeIf(waiting -> waiting.dimension().equals(world.dimension()));
            WAITING.add(world);
            return true;
        }
        long start = System.nanoTime();
        LevelRenderer renderer = spare();
        var access = (HeldWorldConnectionAccess) connection;
        var data = new ClientLevel.ClientLevelData(current.getLevelData().getDifficulty(), current.getLevelData().isHardcore(), world.isFlat());
        ClientLevel level = new ClientLevel(connection, data, world.dimension(), world.dimensionType(), access.cosmos$chunkRadius(),
                access.cosmos$simulationDistance(), game::getProfiler, renderer, world.isDebug(), world.seed());
        ((HeldWorldLevelAccess) level).cosmos$addMaps(((HeldWorldLevelAccess) current).cosmos$maps());
        keepTime(level, current);
        making = level;
        makingWorld = world;
        if (!ModList.get().isLoaded("sodium") && !ModList.get().isLoaded("embeddium")) {
            var dispatcher = new SectionRenderDispatcher(level, renderer, Util.backgroundExecutor(), game.renderBuffers(),
                    game.getBlockRenderer(), game.getBlockEntityRenderDispatcher());
            ((HeldWorldRendererAccess) renderer).cosmos$setDispatcher(dispatcher);
            grid = new GradualSectionGrid(dispatcher, level, SpaceSectionGrid.distance(level, game.options.getEffectiveRenderDistance()), renderer);
        }
        holdNanos = System.nanoTime() - start;
        buildNanos = 0;
        if (grid == null) takeUp();
        return true;
    }

    private static void beginNext() {
        while (making == null && !WAITING.isEmpty()) {
            var world = WAITING.poll();
            try {
                if (!begin(world)) answer(world.dimension(), SeamlessWorlds.Held.NOT_NOW);
            } catch (RuntimeException e) {
                BeyondTheCosmos.LOGGER.error("Could not hold {} ready; crossings into it go the old way", world.dimension().location(), e);
                cancel();
                answer(world.dimension(), SeamlessWorlds.Held.UNABLE);
            }
        }
    }

    private static void building(Minecraft game) {
        if (making == null || grid == null || game.player == null) return;
        long start = System.nanoTime();
        boolean full = grid.fill(SECTIONS_PER_TICK, game.player.getX(), game.player.getZ());
        buildNanos = Math.max(buildNanos, System.nanoTime() - start);
        if (full) takeUp();
    }

    private static void takeUp() {
        var game = Minecraft.getInstance();
        ClientLevel level = making;
        making = null;
        makingWorld = null;
        if (level == null) return;
        long start = System.nanoTime();
        ((HeldWorldLevelAccess) level).cosmos$levelRenderer().setLevel(level);
        grid = null;
        game.getEntityRenderDispatcher().setLevel(game.level);
        HELD.put(level.dimension(), level);
        CENTERS.remove(level.dimension());
        holds++;
        takeUpNanos = System.nanoTime() - start;
        BeyondTheCosmos.LOGGER.debug("Holding {} ready ({} ms at once, at most {} ms a tick building, {} ms taking it up)", level.dimension().location(),
                holdNanos / 1e6, buildNanos / 1e6, takeUpNanos / 1e6);
        AheadChunks.handOver(level);
        answer(level.dimension(), SeamlessWorlds.Held.HELD);
        beginNext();
    }

    @Nullable public static ViewArea builtGrid(LevelRenderer renderer, Level level, int distance) {
        var built = grid;
        return built != null && built.renderer == renderer && built.level() == level && built.distance == distance && built.full() ? built : null;
    }

    private static void cancel() {
        ClientLevel level = making;
        making = null;
        makingWorld = null;
        grid = null;
        if (level == null) return;
        LevelRenderer renderer = ((HeldWorldLevelAccess) level).cosmos$levelRenderer();
        var access = (HeldWorldRendererAccess) renderer;
        if (access.cosmos$dispatcher() != null) {
            access.cosmos$dispatcher().dispose();
            access.cosmos$setDispatcher(null);
        }
        NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level));
        SPARES.push(renderer);
    }

    @Nullable private static ClientLevel makeNow(CommonPlayerSpawnInfo world) {
        if (making != null && !making.dimension().equals(world.dimension())) {
            if (makingWorld != null) WAITING.addFirst(makingWorld);
            cancel();
        }
        WAITING.removeIf(waiting -> waiting.dimension().equals(world.dimension()));
        if (!begin(world)) return null;
        var player = Minecraft.getInstance().player;
        if (making != null && making.dimension().equals(world.dimension())) {
            if (grid != null && player != null) grid.fill(Integer.MAX_VALUE, player.getX(), player.getZ());
            takeUp();
        }
        return held(world.dimension());
    }

    private static LevelRenderer spare() {
        if (!SPARES.isEmpty()) return SPARES.pop();
        var game = Minecraft.getInstance();
        var renderer = new LevelRenderer(game, game.getEntityRenderDispatcher(), game.getBlockEntityRenderDispatcher(), game.renderBuffers());
        renderer.onResourceManagerReload(game.getResourceManager());
        MADE.add(renderer);
        SIZES.put(renderer, windowSize());
        return renderer;
    }

    public static void release(SeamlessWorlds.Release request) {
        WAITING.removeIf(waiting -> waiting.dimension().equals(request.dimension()));
        if (making != null && making.dimension().equals(request.dimension())) {
            cancel();
            beginNext();
        }
        if (held(request.dimension()) != null) drop(request.dimension());
    }

    private static void drop(ResourceKey<Level> dimension) {
        ClientLevel level = HELD.remove(dimension);
        CENTERS.remove(dimension);
        if (level == null) return;
        var game = Minecraft.getInstance();
        LevelRenderer renderer = ((HeldWorldLevelAccess) level).cosmos$levelRenderer();
        NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level));
        if (renderer == game.levelRenderer) return;
        renderer.setLevel(null);
        game.getEntityRenderDispatcher().setLevel(game.level);
        SPARES.push(renderer);
        if (!otherStarSystem(dimension)) IrisPipelines.forget(dimension);
    }
    private static boolean otherStarSystem(ResourceKey<Level> dimension) {
        var game = Minecraft.getInstance();
        CelestialBody body = CelestialBodies.forSurface(dimension).orElse(null);
        if (body == null || game.player == null || game.level == null) return false;
        double time = game.level.getGameTime();
        var on = CelestialBodies.forSurface(game.level.dimension());
        Vec3 at = on.isPresent() ? on.get().spacePosition(game.player.position(), time)
                : SpaceFrame.toTrue(game.player.position(), time);
        return CelestialBodies.inGargantuasSystem(body)
                != (StarSystem.of(at) == StarSystem.GARGANTUA);
    }
    private static void dropAll() {
        WAITING.clear();
        cancel();
        for (var dimension : List.copyOf(HELD.keySet())) drop(dimension);
    }

    private static Boolean sable;
    private static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }

    public static void switchTo(SeamlessWorlds.Switch to) {
        var game = Minecraft.getInstance();
        var player = game.player;
        ClientLevel from = game.level;
        var connection = game.getConnection();
        if (player == null || from == null || connection == null) return;
        long start = System.nanoTime();
        ClientLevel into = held(to.world().dimension());
        if (into == null) {
            try {
                into = makeNow(to.world());
            } catch (RuntimeException e) {
                BeyondTheCosmos.LOGGER.error("Could not take up {}", to.world().dimension().location(), e);
            }
            if (into == null) {
                PacketDistributor.sendToServer(new SeamlessWorlds.Lost(to.world().dimension()));
                return;
            }
        }
        HELD.remove(into.dimension());
        CENTERS.remove(into.dimension());
        var access = (HeldWorldConnectionAccess) connection;
        Arrival arrival = ownArrival(game, player, from, to);
        if (arrival == null && to.own() && !player.isPassenger() && to.world().dimension().equals(CelestialBodies.SPACE)) {
            long clock = from.getGameTime();
            Vec3 at = SpaceCarry.arrivalAt(player, to.position(), clock + 1), was = SpaceCarry.arrivalAt(player, to.position(), clock);
            if (at != null && was != null) arrival = new Arrival(at, was, to.yaw(), to.pitch());
        }
        if (arrival != null && to.world().dimension().equals(CelestialBodies.SPACE)) SpaceCarry.arrivedFor(arrival.position(), from.getGameTime() + 1);
        if (player.isPassenger()) player.removeVehicle();
        if (sable()) SableCrew.crossed(player);
        from.removeEntity(player.getId(), Entity.RemovalReason.CHANGED_DIMENSION);
        player.revive();
        ((HeldWorldEntityAccess) player).cosmos$setLevel(into);
        ((HeldWorldPlayerAccess) player).cosmos$setClientLevel(into);
        Vec3 at = arrival != null ? arrival.position() : to.position();
        float yaw = arrival != null ? arrival.yaw() : to.yaw();
        player.moveTo(at.x, at.y, at.z, yaw, arrival != null ? arrival.pitch() : to.pitch());
        player.setOldPosAndRot();
        if (arrival != null) { player.xo = arrival.before().x; player.yo = arrival.before().y; player.zo = arrival.before().z; }
        player.yHeadRot = player.yHeadRotO = player.yBodyRot = player.yBodyRotO = yaw;
        keepTime(into, from);
        easing = EASE_FOR;
        seenTime = into.getGameTime();
        seenDay = CelestialBodies.exactDayTime(into);
        timeOwed = 0;
        dayOwed = 0;
        into.getWorldBorder().applySettings(from.getWorldBorder().createSettings());
        into.tickRateManager().setTickRate(from.tickRateManager().tickrate());
        into.tickRateManager().setFrozen(from.tickRateManager().isFrozen());
        into.setServerSimulationDistance(from.getServerSimulationDistance());
        into.getChunkSource().updateViewRadius(access.cosmos$chunkRadius());
        into.getChunkSource().updateViewCenter(SectionPos.blockToSectionCoord(at.x), SectionPos.blockToSectionCoord(at.z));
        into.getLevelData().setRaining(to.rain() > 0);
        into.setRainLevel(to.rain());
        into.setThunderLevel(to.thunder());
        ((HeldWorldLevelAccess) into).cosmos$addMaps(((HeldWorldLevelAccess) from).cosmos$maps());
        into.addEntity(player);
        game.level = into;
        access.cosmos$setLevel(into);
        access.cosmos$setLevelData(into.getLevelData());
        LevelRenderer drawing = game.levelRenderer, renderer = ((HeldWorldLevelAccess) into).cosmos$levelRenderer();
        if (renderer != drawing) {
            var incoming = (HeldWorldRendererAccess) renderer;
            incoming.cosmos$setTicks(((HeldWorldRendererAccess) drawing).cosmos$ticks());
            if ((incoming.cosmos$transparency() != null) != Minecraft.useShaderTransparency()) renderer.graphicsChanged();
            long size = windowSize();
            SIZES.put(drawing, size);
            Long last = SIZES.remove(renderer);
            if (last == null || last != size) renderer.resize(game.getWindow().getWidth(), game.getWindow().getHeight());
            ((HeldWorldMinecraftAccess) game).cosmos$setLevelRenderer(renderer);
        }
        game.particleEngine.setLevel(into);
        game.getBlockEntityRenderDispatcher().setLevel(into);
        game.getEntityRenderDispatcher().setLevel(into);
        game.hitResult = null;
        game.crosshairPickEntity = null;
        HELD.put(from.dimension(), from);
        IrisPipelines.swappedInto(into.dimension());
        CosmosTravelView.swappedInto(into.dimension());
        switches++;
        switchedAt = System.nanoTime();
        switchNanos = switchedAt - start;
        NeoForge.EVENT_BUS.post(new Swapped(from, into));
        BeyondTheCosmos.LOGGER.debug("Swapped from {} into the held {} ({} ms; the server's arrival {} blocks from the game's own)",
                from.dimension().location(), into.dimension().location(), switchNanos / 1e6, arrivalApart);
    }

    private record Arrival(Vec3 position, Vec3 before, float yaw, float pitch) {}

    @Nullable private static Arrival ownArrival(Minecraft game, LocalPlayer player, ClientLevel from, SeamlessWorlds.Switch to) {
        arrivalApart = -1;
        if (!to.own() || player.isPassenger()) return null;
        var into = to.world().dimension();
        var left = CelestialBodies.forSurface(from.dimension());
        var reached = CelestialBodies.forSurface(into);
        double time = from.getGameTime();
        Vec3 now = player.position(), before = new Vec3(player.xo, player.yo, player.zo), look = player.getLookAngle(), at, was;
        if (left.isPresent() && into.equals(CelestialBodies.SPACE)) {
            CelestialBody body = left.get();
            var slot = SpaceFrame.of(body);
            at = slot.toLocal(body.spacePosition(now, time + 1), time + 1);
            was = slot.toLocal(body.spacePosition(before, time), time);
            look = body.frameAt(now.x, now.z, time + 1).toSpace(look);
            arrivalApart = at.distanceTo(to.position()) * body.surfaceScale();
        } else if (reached.isPresent() && from.dimension().equals(CelestialBodies.SPACE)) {
            CelestialBody body = reached.get();
            time = SpaceCarry.placeTick(from) - 1;
            at = body.arrivalPosition(SpaceFrame.toTrue(now, time + 1), to.position().x, time + 1);
            was = body.arrivalPosition(SpaceFrame.toTrue(before, time), to.position().x, time);
            look = body.frameAt(at.x, at.z, time + 1).toSurface(look);
            arrivalApart = at.distanceTo(to.position());
        } else return null;
        if (arrivalApart > ownArrivalWithin(game)) return null;
        return new Arrival(at, was, (float) Math.toDegrees(Math.atan2(-look.x, look.z)),
                (float) -Math.toDegrees(Math.asin(Math.clamp(look.normalize().y, -1, 1))));
    }

    private static double ownArrivalWithin(Minecraft game) { return game.isLocalServer() ? 64 : 8; }

    private static final ArrayDeque<AheadChunk> FEEDING = new ArrayDeque<>();
    private static final int FEED_PER_TICK = 8;

    public static boolean feed(AheadChunk chunk) {
        if (held(chunk.dimension()) == null) return false;
        FEEDING.add(chunk);
        return true;
    }

    private static void feeding(Minecraft game) {
        var connection = game.getConnection();
        if (connection == null) { FEEDING.clear(); return; }
        for (int i = 0; i < FEED_PER_TICK && !FEEDING.isEmpty(); i++) {
            AheadChunk chunk = FEEDING.poll();
            ClientLevel level = held(chunk.dimension());
            if (level != null) {
                if (!chunk.center().equals(CENTERS.get(chunk.dimension()))) {
                    CENTERS.put(chunk.dimension(), chunk.center());
                    var area = ((HeldWorldRendererAccess) ((HeldWorldLevelAccess) level).cosmos$levelRenderer()).cosmos$viewArea();
                    if (area != null) area.repositionCamera(chunk.center().getMiddleBlockX(), chunk.center().getMiddleBlockZ());
                }
                level.getChunkSource().updateViewCenter(chunk.center().x, chunk.center().z);
                within(level, () -> connection.handleLevelChunkWithLight(chunk.chunk()));
                fed++;
            } else if (game.level != null && game.level.dimension().equals(chunk.dimension())
                    && !game.level.getChunkSource().hasChunk(chunk.chunk().getX(), chunk.chunk().getZ())) {
                connection.handleLevelChunkWithLight(chunk.chunk());
                fed++;
            }
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null) return;
        long start = System.nanoTime();
        building(game);
        feeding(game);
        for (ClientLevel level : HELD.values()) {
            keepTime(level, game.level);
            within(level, () -> {
                level.pollLightUpdates();
                level.getChunkSource().getLightEngine().runLightUpdates();
            });
        }
        long spent = System.nanoTime() - start;
        busiestTickNanos = Math.max(busiestTickNanos, spent);
        heldTickNanos += spent;
        ease(game.level);
        if (ThroatRide.riding()) sinceRide = 0;
        else if (sinceRide < AFTER_RIDE) sinceRide++;
        if (PlanetShape.round() && sinceRide >= AFTER_RIDE && ++prebuildTicks >= PREBUILD_EVERY) {
            prebuildTicks = 0;
            var next = HELD.containsKey(CelestialBodies.SPACE) && !IrisPipelines.has(CelestialBodies.SPACE) ? CelestialBodies.SPACE
                    : HELD.keySet().stream().filter(dimension -> !IrisPipelines.has(dimension)).findFirst().orElse(null);
            if (next != null) IrisPipelines.prebuild(next);
        }
    }
    private static int prebuildTicks;
    private static final int PREBUILD_EVERY = 40;
    private static final int AFTER_RIDE = 100;
    private static int sinceRide = AFTER_RIDE;

    private static int easing;
    private static long seenTime, timeOwed;
    private static double seenDay, dayOwed;
    private static final int EASE_FOR = 40, EASE_AT_MOST = 100;

    @SubscribeEvent public static void clock(ClientTickEvent.Pre event) { takeBack(); }
    @SubscribeEvent public static void clock(RenderFrameEvent.Pre event) { takeBack(); }
    private static void takeBack() {
        var level = Minecraft.getInstance().level;
        if (easing <= 0 || level == null) return;
        long time = level.getGameTime();
        if (time != seenTime && Math.abs(timeOwed + time - seenTime) <= EASE_AT_MOST) {
            timeOwed += time - seenTime;
            level.setGameTime(seenTime);
        }
        double day = CelestialBodies.exactDayTime(level);
        double most = EASE_AT_MOST * CelestialBodies.dayPerTick(level);
        if (daylight(level) && day != seenDay && Math.abs(dayOwed + day - seenDay) <= most) {
            dayOwed += day - seenDay;
            CelestialBodies.setExactDay(level, seenDay, level::setDayTime);
        }
    }

    private static void ease(ClientLevel level) {
        if (easing <= 0) return;
        double per = CelestialBodies.dayPerTick(level);
        long time = Long.signum(timeOwed);
        double day = daylight(level) ? Math.signum(dayOwed) * Math.min(Math.abs(dayOwed), per) : 0;
        if (--easing == 0) { time = timeOwed; day = daylight(level) ? dayOwed : 0; }
        if (time != 0) level.setGameTime(level.getGameTime() + time);
        if (day != 0) CelestialBodies.moveDayOn(level, day, level::setDayTime);
        timeOwed -= time;
        dayOwed -= day;
        if (easing == 0) { timeOwed = 0; dayOwed = 0; }
        seenTime = level.getGameTime();
        seenDay = CelestialBodies.exactDayTime(level);
    }

    private static boolean daylight(ClientLevel level) { return level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT); }

    private static void within(ClientLevel level, Runnable task) {
        var connection = (HeldWorldConnectionAccess) Minecraft.getInstance().getConnection();
        if (connection == null) return;
        ClientLevel drawn = connection.cosmos$level();
        connection.cosmos$setLevel(level);
        try {
            task.run();
        } finally {
            connection.cosmos$setLevel(drawn);
        }
    }

    private static void keepTime(ClientLevel level, ClientLevel from) {
        level.setGameTime(from.getGameTime());
        level.setDayTime(from.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) ? from.getDayTime() : -from.getDayTime());
        level.setDayTimePerTick(from.getDayTimePerTick());
        level.setDayTimeFraction(from.getDayTimeFraction());
    }

    private static long windowSize() {
        var window = Minecraft.getInstance().getWindow();
        return (long) window.getWidth() << 32 | window.getHeight();
    }

    public static void respawning() {
        respawns++;
        easing = 0;
        dropAll();
    }

    @SubscribeEvent public static void loggedIn(ClientPlayerNetworkEvent.LoggingIn event) {
        if (SPARES.isEmpty() && MADE.isEmpty()) SPARES.push(spare());
    }

    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        easing = 0;
        dropAll();
        FEEDING.clear();
    }

    public static final ResourceManagerReloadListener RELOAD = manager -> MADE.forEach(renderer -> renderer.onResourceManagerReload(manager));

    public static final class Swapped extends Event {
        private final ClientLevel from, into;
        public Swapped(ClientLevel from, ClientLevel into) { this.from = from; this.into = into; }
        public ClientLevel from() { return from; }
        public ClientLevel into() { return into; }
    }

    private HeldWorlds() {}
}
