package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.Shelf;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.TimeWarpClient;
import com.beyondthecosmos.client.compat.ShaderPackSwitch;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.space.AuroraRenderer;
import com.beyondthecosmos.client.space.CosmosTransitionScreen;
import com.beyondthecosmos.client.space.CosmosTravelView;
import com.beyondthecosmos.client.space.EarthSkyRenderer;
import com.beyondthecosmos.client.space.ExitView;
import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.MarsDimensionEffects;
import com.beyondthecosmos.client.space.MarsDustDevils;
import com.beyondthecosmos.client.space.MarsDustStormEffects;
import com.beyondthecosmos.client.space.MercuryDimensionEffects;
import com.beyondthecosmos.client.space.MoonDimensionEffects;
import com.beyondthecosmos.client.space.PackSky;
import com.beyondthecosmos.client.space.PackSkyLayer;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.SpaceScene;
import com.beyondthecosmos.client.space.SpaceSkyRenderer;
import com.beyondthecosmos.client.space.SurfaceTerrainBridge;
import com.beyondthecosmos.client.space.VenusDimensionEffects;
import com.beyondthecosmos.client.space.VenusVolumetricClouds;
import com.beyondthecosmos.client.spacecraft.PathfinderControls;
import com.beyondthecosmos.client.spacecraft.PathfinderGhost;
import com.beyondthecosmos.client.spacecraft.PathfinderRenderer;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.OwnPlace;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.MercuryOrbit;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.spacecraft.CraftTravel;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.beyondthecosmos.spacecraft.PathfinderHull;
import com.beyondthecosmos.spacecraft.PathfinderOrbit;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import com.beyondthecosmos.world.Auroras;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.MarsDustStorm;
import com.beyondthecosmos.world.MarsGeography;
import com.beyondthecosmos.world.MercuryGeography;
import com.beyondthecosmos.world.MercuryLandforms;
import com.beyondthecosmos.world.MoonGeography;
import com.beyondthecosmos.world.VenusGeography;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;
import java.util.function.LongFunction;
import java.util.function.LongToDoubleFunction;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Isolated CEM-style client checks. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class CosmosClientSmoke {
    private static final long START = System.nanoTime();
    private static final String WORLD = "cosmos-foundation-" + System.currentTimeMillis();
    static String world() { return WORLD; }
    static final AtomicInteger CHECKS = new AtomicInteger(), CAPTURES = new AtomicInteger();
    private static final BlockPos MARKER = new BlockPos(1, 150, 1);
    private static final double GROWN = CelestialBodies.SIZE_SCALE / 1.4 * CelestialBody.ROUND_SIZE;
    private static int stage, ticks;
    private static int totalTicks, captureDue, warpTicks, warpAsked = 1;
    static boolean mayPause;
    static boolean settingUp;
    static int warped() { return Integer.getInteger("beyondthecosmos.smoke.warp", 1) > 1 ? TimeWarpClient.level() : 1; }
    private static String queuedCapture;
    static volatile float viewYaw, viewPitch;
    private static double earthShotTime, moonShotTime;
    private static Vec3 earthShotEquator = Vec3.ZERO;
    private static int capturedCrossings, swapsSeen;
    private static boolean crossingWasVisible;
    private static ResourceKey<Level> lastDimension;
    private static int worldTicks, shaderWorldChecks;
    private static boolean shaderWorldChecked;
    private static Boolean shaderPackRun;
    static boolean shaderPackRun() { return Boolean.TRUE.equals(shaderPackRun) || ShaderPacks.inUse(); }
    static boolean worldChecked() { return !Boolean.TRUE.equals(shaderPackRun) || shaderWorldChecked; }
    static boolean editionRun() { return Boolean.TRUE.equals(shaderPackRun) && editionPack; }
    private static boolean editionPack;
    private static int editionLayers, editionReads;
    private static int departureReadyTicks;
    private static CompletableFuture<?> pending;

    private static boolean editionDrew() {
        var level = Minecraft.getInstance().level;
        boolean ownSky = level != null && ShaderPackSwitch.everyPackOff(level.dimension());
        return (PackSkyLayer.edition() || ownSky && editionPack) && PackSkyLayer.layersDrawn() > 0
                && PackSkyLayer.packReads() > 0;
    }

    static void require(boolean value, String message) {
        if (!value) throw new AssertionError("COSMOS_SMOKE: " + message);
        CHECKS.incrementAndGet();
    }
    private static void next() { stage++; ticks = 0; padReached = false; padReachedAt = 0; System.out.println("COSMOS_SMOKE: stage " + stage); }
    static void server(Consumer<ServerPlayer> action) {
        var game = Minecraft.getInstance();
        var server = game.getSingleplayerServer();
        var id = game.player.getUUID();
        pending = server.submit(() -> { action.accept(server.getPlayerList().getPlayer(id)); return null; });
    }
    static int serverTick() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        return server == null ? 0 : server.getTickCount();
    }
    static boolean done() {
        if (pending == null || !pending.isDone()) return false;
        pending.join(); pending = null; return true;
    }
    static boolean ready(ResourceKey<Level> dimension) {
        var game = Minecraft.getInstance();
        return game.level != null && game.player != null && game.level.dimension().equals(dimension) && game.screen == null;
    }
    static void capture(String file) {
        var game = Minecraft.getInstance();
        queuedCapture = file;
        captureDue = totalTicks + 3;
        game.options.hideGui = true;
    }
    static void captureWithGui(String file) {
        queuedCapture = file;
        captureDue = totalTicks + 1;
    }
    static boolean capturing() { return queuedCapture != null; }
    private static int afterNight() { return System.getProperty("beyondthecosmos.smoke.only", "").isEmpty() ? shelvedTested() ? 180 : 197 : 40; }
    static boolean shelvedTested() {
        return Boolean.getBoolean("beyondthecosmos.smoke.shelved") || !System.getProperty("beyondthecosmos.smoke.only", "").isEmpty();
    }
    private static PathfinderEntity smoothInstance;
    private static int smoothReplacements;
    private static int smoothLeg, smoothSlow, smoothStopped, smoothLongest, smoothRun, smoothSamples;
    private static int smoothBackwards, smoothSeatErrors;
    private static Vec3 smoothPrevious;
    private static long smoothWorst;
    private static final List<String> smoothResults = new ArrayList<>();
    private static int crewSwaps, crewRespawns;
    private static void crewCrossing() {
        crewSwaps = HeldWorlds.switches;
        crewRespawns = HeldWorlds.respawns;
    }
    private static void requireCrewSwapped(String into) {
        int swaps = HeldWorlds.switches - crewSwaps, respawns = HeldWorlds.respawns - crewRespawns;
        System.out.println("COSMOS_SMOKE: Pathfinder crew crossed into " + into + ": " + swaps + " swap(s) into the world held ready, "
                + respawns + " change(s) of world, " + HeldWorlds.switchNanos / 1e6 + " ms");
        require(swaps == 1 && respawns == 0, "The Pathfinder's crew must cross into " + into + " with no change of world (" + swaps
                + " swaps into the world held ready, " + respawns + " changes of world)");
    }
    private static Vec3 turboHome, turboFrom;
    private static float turboHomeYaw;
    static void look(ServerPlayer player, Vec3 position, Vec3 target) {
        Vec3 at = position;
        if (player.level().dimension().equals(CelestialBodies.SPACE)) {
            double time = player.level().getGameTime();
            var current = SpaceFrame.at(player.position());
            position = given(position, player.position(), current, time);
            target = given(target, player.position(), current, time);
            at = localFor(player, position, time);
        }
        turnTo(player, at, target.subtract(position));
    }
    static void lookTrue(ServerPlayer player, Vec3 position, Vec3 target) {
        toSpace(player, position, 0, 0);
        turnTo(player, localFor(player, position, player.level().getGameTime()), target.subtract(position));
    }
    static void toSpace(ServerPlayer player, Vec3 truePlace, float yaw, float pitch) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        Vec3 at = localFor(player, truePlace, space.getGameTime());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: into space at the true place %.0f %.0f %.0f: in its dimension %.0f %.0f %.0f (%s's slot; the numbers alone would be %s's)",
                truePlace.x, truePlace.y, truePlace.z, at.x, at.y, at.z, SpaceFrame.at(at).id(), SpaceFrame.at(truePlace).id()));
        player.teleportTo(space, at.x, at.y, at.z, yaw, pitch);
    }
    private static Vec3 localFor(ServerPlayer player, Vec3 position, double time) {
        var current = player.level().dimension().equals(CelestialBodies.SPACE) ? SpaceFrame.at(player.position())
                : SpaceFrame.EARTH;
        var slot = SpaceFrame.forTrue(position, time);
        if (slot.equals(SpaceFrame.EARTH) && current.deep()) slot = current;
        Vec3 there = slot.toLocal(position, time);
        boolean held = Math.abs(there.x) < 29_000_000 && Math.abs(there.z) < 29_000_000 && SpaceFrame.at(there).equals(slot);
        if (!held) {
            var deep = DeepSpace.slotFor(player.server, position, time);
            if (deep != null) slot = deep;
        }
        return slot.toLocal(position, time);
    }
    private static void turnTo(ServerPlayer player, Vec3 at, Vec3 direction) {
        direction = direction.normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
        float pitch = (float) -Math.toDegrees(Math.asin(direction.y));
        viewYaw = yaw;
        viewPitch = pitch;
        player.connection.teleport(at.x, at.y, at.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
    }
    private static Vec3 given(Vec3 place, Vec3 own, SpaceFrame.Slot current, double time) {
        if (Math.abs(place.x - own.x) < 100_000 && Math.abs(place.z - own.z) < 100_000) return current.toTrue(place, time);
        var slot = SpaceFrame.at(place);
        if (slot.equals(SpaceFrame.EARTH)) return place;
        for (var body : CelestialBodies.VISIBLE) if (body.center(time).distanceTo(place) < 3 * body.halfSize() + 500_000) return place;
        if (CelestialBodies.sunPosition(time).distanceTo(place) < 3 * CelestialBodies.sunHalfSize() + 500_000) return place;
        return slot.toTrue(place, time);
    }

    private record Shot(String file, Consumer<ServerPlayer> setup) {}
    private static List<Shot> shots;
    private static int shotIndex, dissolveCaptured, arrivalTicks;
    private static UUID spacecraftId, crewId;
    private static Vec3 craftStart;
    private static float craftYaw;
    private static int rollPhase, rollReached;
    private static Vec3 rollStartUp = new Vec3(0, 1, 0);
    private static Vec3 parkedAt;
    private static final Vec3 PAD_CRAFT = new Vec3(4200.5, 151, -1300.5);
    private static void craftView(ServerPlayer player, Vec3 eye, Vec3 target) {
        Vec3 eyeHeight = new Vec3(0, player.getEyeHeight(), 0);
        look(player, PAD_CRAFT.add(eye).subtract(eyeHeight), PAD_CRAFT.add(target).subtract(eyeHeight));
    }
    private static PathfinderEntity clientCraft() {
        for (var entity : Minecraft.getInstance().level.entitiesForRendering())
            if (entity.getUUID().equals(spacecraftId)) return lastClientCraft = (PathfinderEntity) entity;
        return null;
    }
    private static PathfinderEntity lastClientCraft;
    private static PathfinderEntity takeoffCraft;
    private static boolean takeoffFollowed;
    private static long takeoffPlaceTick;
    private static int takeoffCraftTicks;
    private static double takeoffFirstClearance;
    private static long clockThisTick;
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void readClockThisTick(ClientTickEvent.Pre event) {
        var level = Minecraft.getInstance().level;
        if (level != null) clockThisTick = level.getGameTime();
    }
    private static void followTakeoff(CelestialBody body, PathfinderEntity craft) {
        boolean flown = craft.isControlledByLocalInstance();
        if (craft != takeoffCraft || !flown) {
            takeoffCraft = flown ? craft : null;
            takeoffFollowed = false;
        } else if (!takeoffFollowed) {
            takeoffFollowed = true;
            takeoffPlaceTick = clockThisTick + 1;
            takeoffFirstClearance = body.distanceToSurface(truly(craft.position(), takeoffPlaceTick), takeoffPlaceTick);
        } else takeoffPlaceTick += craft.tickCount - takeoffCraftTicks;
        takeoffCraftTicks = craft.tickCount;
    }
    private static double takeoffClearance(String name, CelestialBody body, PathfinderEntity craft) {
        require(takeoffFollowed && takeoffCraft == craft, "The pilot's game must fly the craft that took off from " + name + " from its first ticks in space");
        return body.distanceToSurface(truly(craft.position(), takeoffPlaceTick), takeoffPlaceTick);
    }
    private static String takeoffClock(CelestialBody body, PathfinderEntity craft) {
        long clock = Minecraft.getInstance().level.getGameTime();
        return String.format(Locale.ROOT, "; followed from %.3f, the game's clock %+d ticks from the craft's own, which reads %.3f",
                takeoffFirstClearance, clock - takeoffPlaceTick, body.distanceToSurface(truly(craft.position(), clock), clock));
    }
    static Vec3 truly(Vec3 local, double tick) { return SpaceFrame.toTrue(local, tick); }
    private static String aimedAt(@Nullable PathfinderEntity craft) {
        if (craft == null) return "-";
        var aim = craft.hyperdriveAim();
        return aim == null ? "nothing" : aim.id();
    }
    private static String loadedAround(Minecraft game, int radius) {
        if (game.player == null || game.level == null) return "-";
        int cx = game.player.getBlockX() >> 4, cz = game.player.getBlockZ() >> 4, have = 0, total = 0;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) { total++; if (game.level.getChunkSource().hasChunk(cx + dx, cz + dz)) have++; }
        return have + "/" + total;
    }
    private static boolean chunksAround(BlockPos at, int radius) {
        var level = Minecraft.getInstance().level;
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++)
            if (dx * dx + dz * dz <= radius * radius && !level.getChunkSource().hasChunk(cx + dx, cz + dz)) return false;
        return true;
    }
    private static int moonStart;
    private static int marsCraftAt, marsLandedAt, marsSite, marsShotAt;
    private static Vec3 marsShotEye;
    private static boolean marsOrbitShot;
    private static int marsMeshedFor, marsStormAt, hyperStep, hyperShotAt, hyperJumps, padReachedAt;
    private static volatile boolean padReached;
    private static volatile boolean padPlaced;
    private static boolean walking;
    private static int auroraShotAt, cloudShots, fadedCloudsBefore;
    private static Vec3 hyperFrom = Vec3.ZERO, hyperDropOut = Vec3.ZERO;
    private static void aimCraft(ServerPlayer player, CelestialBody body) {
        if (!(player.getVehicle() instanceof PathfinderEntity ship)) return;
        long now = player.level().getGameTime();
        Vec3 look = body.center(now).subtract(truly(ship.position(), now)).normalize();
        ship.setAttitude(PathfinderEntity.level((float) Math.toDegrees(Math.atan2(-look.x, look.z)))
                .rotateX(Math.asin(Math.clamp(look.y, -1, 1))));
        ship.setDeltaMovement(Vec3.ZERO);
    }
    private static void clearWayTo(ServerPlayer player, CelestialBody body) {
        if (!(player.getVehicle() instanceof PathfinderEntity ship)) return;
        aimCraft(player, body);
        var aimed = ship.hyperdriveAim();
        if (aimed == null || aimed == body) return;
        long time = player.level().getGameTime();
        Vec3 here = truly(ship.position(), time);
        Vec3 to = body.center(time).subtract(here).normalize();
        Vec3 side = to.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : side.normalize();
        if (side.dot(here.subtract(aimed.center(time))) < 0) side = side.reverse();
        double aside = 10_000, off = Math.toDegrees(Math.acos(Math.clamp(to.dot(aimed.center(time).subtract(here).normalize()), -1, 1)));
        for (; aside < 5_000_000; aside *= 1.25) {
            Vec3 there = here.add(side.scale(aside)), toWorld = aimed.center(time).subtract(there);
            double between = Math.acos(Math.clamp(body.center(time).subtract(there).normalize().dot(toWorld.normalize()), -1, 1));
            if (between > Math.atan(1.75 * aimed.halfSize() / toWorld.length()) + Math.toRadians(3)) break;
        }
        Vec3 out = ship.position().add(side.scale(aside));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s stands in front of %s from the craft (%.1f degrees from its middle, %.0f blocks off): moving it %.0f blocks aside",
                aimed.id(), body.id(), off, aimed.center(time).distanceTo(here), aside));
        ship.teleportTo(out.x, out.y, out.z);
    }
    static int lightmapSample(Minecraft game) { return lightmapTexel(game, 15); }
    private static int lightmapTexel(Minecraft game, int skyLight) {
        try {
            var field = LightTexture.class.getDeclaredField("lightPixels");
            field.setAccessible(true);
            var pixels = (NativeImage) field.get(game.gameRenderer.lightTexture());
            return pixels.getPixelRGBA(0, skyLight);
        } catch (ReflectiveOperationException e) { return -1; }
    }
    private static int weatherDry;
    private static float weatherRain, weatherThunder;
    private static void earthWeatherCheck(Minecraft game, String world, int since) {
        if (since == 0) {
            weatherRain = game.level.getRainLevel(1);
            weatherThunder = weatherRain > 0 ? game.level.getThunderLevel(1) / weatherRain : 0;
            game.level.setRainLevel(0);
            game.level.setThunderLevel(0);
        }
        if (since == 4) {
            weatherDry = lightmapSample(game);
            game.level.setRainLevel(1);
            game.level.setThunderLevel(1);
        }
        if (since == 8) {
            int wet = lightmapSample(game);
            System.out.println("COSMOS_SMOKE: " + world + " in Earth's thunderstorm: lightmap " + Integer.toHexString(wet) + " (dry "
                    + Integer.toHexString(weatherDry) + "; the world's own rain " + weatherRain + ", thunder " + weatherThunder + ")");
            for (int shift = 0; shift <= 16; shift += 8)
                require(Math.abs((wet >> shift & 0xFF) - (weatherDry >> shift & 0xFF)) <= 4, "Earth's rain must not change the light on " + world
                        + ": lightmap " + Integer.toHexString(wet) + ", dry " + Integer.toHexString(weatherDry));
            game.level.setRainLevel(weatherRain);
            game.level.setThunderLevel(weatherThunder);
        }
    }
    private static float lightmapBlueOverRed(Minecraft game, int skyLight) {
        int texel = lightmapTexel(game, skyLight);
        return ((texel >> 16) & 255) / (float) Math.max(1, texel & 255);
    }
    private static double groundBrightness(String file) {
        Path path = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots").resolve(file);
        try (var in = Files.newInputStream(path); var image = NativeImage.read(in)) {
            double sum = 0;
            int count = 0;
            for (int y = image.getHeight() * 2 / 3; y < image.getHeight(); y += 4)
                for (int x = 0; x < image.getWidth(); x += 4, count++) {
                    int c = image.getPixelRGBA(x, y);
                    sum += 0.299 * (c & 0xFF) + 0.587 * (c >> 8 & 0xFF) + 0.114 * (c >> 16 & 0xFF);
                }
            return sum / count;
        } catch (IOException | RuntimeException e) { return -1; }
    }
    private static long marsDay, marsDusk, marsAfterglow, marsNight, marsClockBefore;
    private static final float[] marsLight = new float[4], marsPackSun = new float[3], marsWarmth = new float[3];
    private static long moonNight, moonDay;
    private static float moonNightLight;
    private static int moonNightAt, moonDayAt;
    private static double moonSunHeight(Vec3 eye, double time, double shift) {
        return CelestialBodies.atMoonShift(shift, () -> CelestialBodies.MOON.frameAt(eye.x, eye.z, time).toSurface(
                CelestialBodies.moonSurfaceSun(eye.x, eye.z, time).subtract(CelestialBodies.MOON.spacePosition(eye, time)).normalize()).y);
    }
    static long moonShiftFor(Vec3 eye, double time, double up) {
        long best = 0;
        double closest = 9;
        for (long shift = 0; shift < CelestialBodies.moonMonth(); shift += 100) {
            double off = Math.abs(moonSunHeight(eye, time, shift) - up);
            if (off < closest) { closest = off; best = shift; }
        }
        return best;
    }

    private static boolean clientDayTimeNear(long dayTime) {
        var level = Minecraft.getInstance().level;
        return level != null && Math.floorMod(level.getDayTime() - dayTime, 24_000L) < 400;
    }
    private static String filmPrefix;
    private static int filmFrame;
    private static long filmLastTick = -1;
    private static int deathAt, respawnedAt;
    private static Vec3 respawnFrom;
    private static int moonStalls, moonPullbacks, moonLongestStall, moonStall, moonArrived, moonCorrections, moonCorrectionsFrom;
    private static long moonWorst;
    private static Vec3 moonLast;
    private static int cruiseChunks, cruiseLandings;
    private static Vec3 cruiseFrom;
    private static long cruiseWorst;
    private static Set<Long> cruiseHeld = Set.of();
    private static Set<Long> heldChunks(MinecraftServer server, ServerLevel level) {
        return server.submit(() -> {
            var held = new HashSet<Long>();
            try {
                var chunks = ChunkMap.class.getDeclaredMethod("getChunks");
                chunks.setAccessible(true);
                for (Object holder : (Iterable<?>) chunks.invoke(level.getChunkSource().chunkMap))
                    held.add(((ChunkHolder) holder).getPos().toLong());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            return held;
        }).join();
    }
    private static int venusAimAt, venusShotAt, venusCraftAt, venusLandedAt, venusShot, venusTouchdown, venusSite, venusMeshedFor, venusDiscs;
    private static double venusOverTheTops() {
        double tops = CelestialBodies.VENUS_CLOUD_TOPS, exit = venusOwnSkyTop() - 4;
        return tops + 0.6 * (exit - tops);
    }
    private static int venusOwnSkyTop() {
        return (int) Math.min(CelestialBodies.VENUS.exitAltitude(), VenusDimensionEffects.OWN_SKY_TOP);
    }
    private static int venusDryLight, venusRainAt, venusCloudsDrawn;
    private static final int[] VENUS_CLIMB = {300, 320, 345, 380, 420, 446, 462, 476, 0, 0, 0};
    private static int venusClimbHeight(int step) {
        int exit = CelestialBodies.VENUS.exitAltitude(), top = venusOwnSkyTop();
        return step == VENUS_CLIMB.length - 3 ? (476 + top) / 2 : step == VENUS_CLIMB.length - 2 ? (exit > top + 200 ? (top + exit) / 2 : (476 + top) / 2)
                : step == VENUS_CLIMB.length - 1 ? exit - 30 : VENUS_CLIMB[step];
    }
    private static final double[] venusClimbSeen = new double[VENUS_CLIMB.length], venusClimbHorizon = new double[VENUS_CLIMB.length],
            venusClimbShell = new double[VENUS_CLIMB.length], venusClimbCovered = new double[VENUS_CLIMB.length];
    private static NativeImage venusClimbOn;
    private static double frameBrightness(NativeImage image, double from, double to) {
        double sum = 0;
        int count = 0;
        for (int y = (int) (from * image.getHeight()) / 4 * 4; y < to * image.getHeight(); y += 4)
            for (int x = 0; x < image.getWidth(); x += 4, count++) sum += brightness(image.getPixelRGBA(x, y));
        return count == 0 ? 0 : sum / count;
    }
    private static double frameDifference(NativeImage a, NativeImage b, double from, double to) {
        double sum = 0;
        int count = 0;
        for (int y = (int) (from * a.getHeight()) / 4 * 4; y < Math.min(to * a.getHeight(), b.getHeight()); y += 4)
            for (int x = 0; x < Math.min(a.getWidth(), b.getWidth()); x += 4, count++)
                sum += Math.abs(brightness(a.getPixelRGBA(x, y)) - brightness(b.getPixelRGBA(x, y)));
        return count == 0 ? 0 : sum / count;
    }
    static double[] screenPoint(Vec3 world) {
        var game = Minecraft.getInstance();
        var camera = game.gameRenderer.getMainCamera();
        Vec3 rel = world.subtract(camera.getPosition());
        var view = new Vector3f((float) rel.x, (float) rel.y, (float) rel.z).rotate(new Quaternionf(camera.rotation()).conjugate());
        var clip = game.gameRenderer.getProjectionMatrix(game.options.fov().get()).transform(new Vector4f(view, 1));
        if (clip.w <= 0) return null;
        var target = game.getMainRenderTarget();
        return new double[]{(clip.x / clip.w + 1) / 2 * target.width, (1 - clip.y / clip.w) / 2 * target.height};
    }
    private static double patch(NativeImage image, double[] at) {
        if (at == null) return -1;
        int cx = (int) at[0], cy = (int) at[1];
        if (cx < 4 || cy < 4 || cx >= image.getWidth() - 4 || cy >= image.getHeight() - 4) return -1;
        double sum = 0;
        for (int y = cy - 4; y <= cy + 4; y++)
            for (int x = cx - 4; x <= cx + 4; x++) sum += brightness(image.getPixelRGBA(x, y));
        return sum / 81;
    }
    private static long airlessClockBefore = -1;
    private static double airlessFovEffect = -1;
    private static Vec3 airlessSunPoint, airlessShadePoint, airlessTorchPoint, airlessViewEye, airlessViewAt;
    private static BlockPos airlessTorch;
    private static double airlessShade;
    private static int airlessLandAt, airlessWallAt;
    private static UUID airlessCraft, airlessStand;
    private static int airlessSkyLight(UUID id) {
        var game = Minecraft.getInstance();
        if (id == null || game.level == null) return -1;
        for (var entity : game.level.entitiesForRendering())
            if (entity.getUUID().equals(id))
                return LightTexture.sky(game.getEntityRenderDispatcher().getPackedLightCoords(entity, 1f));
        return -1;
    }
    private static int airlessX, airlessZ, airlessFloor;
    private static BlockState airlessStone;
    private static void airlessPlatform(ServerPlayer player, ServerLevel level, int x, int z,
                                        BlockState stone) {
        int ground = level.getMinBuildHeight();
        for (int dz = -16; dz <= 16; dz++)
            for (int dx = -16; dx <= 16; dx++) {
                level.getChunk((x + dx) >> 4, (z + dz) >> 4);
                ground = Math.max(ground, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz));
            }
        int floor = ground + 12;
        var air = Blocks.AIR.defaultBlockState();
        for (int dz = -16; dz <= 16; dz++)
            for (int dx = -16; dx <= 16; dx++) {
                level.setBlock(new BlockPos(x + dx, floor, z + dz), stone, 3);
                for (int dy = 1; dy <= 8; dy++) level.setBlock(new BlockPos(x + dx, floor + dy, z + dz), air, 3);
            }
        airlessX = x; airlessZ = z; airlessFloor = floor; airlessStone = stone;
        player.stopRiding();
        player.teleportTo(level, x + 0.5, floor + 25, z + 0.5, 0, 90);
        player.getAbilities().flying = true; player.onUpdateAbilities();
        look(player, new Vec3(x + 0.5, floor + 25, z + 0.5), new Vec3(x + 0.5, floor, z + 0.5));
    }
    private static void airlessWall(ServerPlayer player, Vec3 toSun) {
        var level = player.serverLevel();
        int x = airlessX, z = airlessZ, floor = airlessFloor;
        var stone = airlessStone;
        Vec3 across = new Vec3(toSun.x, 0, toSun.z).normalize();
        boolean alongZ = Math.abs(across.x) >= Math.abs(across.z);
        Vec3 axis = alongZ ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
        for (int i = -4; i <= 4; i++)
            for (int dy = 1; dy <= 6; dy++)
                level.setBlock(new BlockPos(x + (alongZ ? 0 : i), floor + dy, z + (alongZ ? i : 0)), stone, 3);
        Vec3 wall = new Vec3(x + 0.5, floor + 1, z + 0.5);
        airlessTorch = BlockPos.containing(wall.subtract(across.scale(6)).add(axis.scale(2)));
        airlessSunPoint = wall.add(across.scale(7));
        airlessShadePoint = wall.subtract(across.scale(5));
        airlessTorchPoint = Vec3.atBottomCenterOf(airlessTorch).subtract(axis.scale(1.2));
        airlessViewEye = wall.add(axis.scale(15)).subtract(across.scale(3)).add(0, 4, 0);
        airlessViewAt = wall.subtract(across.scale(5)).add(axis.scale(-6));
        Vec3 eye = wall.subtract(across.scale(3)).add(0, 24, 0);
        look(player, eye, eye.add(0, -1, 0));
    }
    private static void airlessMeasure(String world, NativeImage image) {
        double sun = patch(image, screenPoint(airlessSunPoint)), shade = patch(image, screenPoint(airlessShadePoint));
        boolean pack = ShaderPacks.inUse();
        airlessShade = shade;
        System.out.println("COSMOS_SMOKE: " + world + "'s light (brightness of 255): in the Sun " + String.format("%.1f", sun) + ", behind the wall "
                + String.format("%.1f", shade) + (pack ? " (a shader pack draws it)" : " (Minecraft's even light)"));
        require(sun > 20 && shade >= 0, world + "'s test platform must be in view, lit: " + sun + ", " + shade);
        if (pack) require(shade < 0.35 * sun, "Under a shader pack " + world + "'s shade must be dark: " + shade + " against " + sun + " in the Sun");
        else require(shade > 0.75 * sun, world + " must be lit evenly, as Minecraft lights it: " + shade + " against " + sun);
    }
    private static float venusRain, venusThunder;
    private static double[] texture(String file, double from, double to) {
        Path path = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots").resolve(file);
        try (var in = Files.newInputStream(path); var image = NativeImage.read(in)) {
            double sum = 0, differences = 0;
            int count = 0;
            for (int y = Math.max(1, (int) (image.getHeight() * from)); y < Math.min(image.getHeight() - 9, (int) (image.getHeight() * to)); y += 3)
                for (int x = 1; x < image.getWidth() - 9; x += 3, count++) {
                    double here = brightness(image, x, y);
                    sum += here;
                    differences += Math.abs(here - brightness(image, x + 8, y)) + Math.abs(here - brightness(image, x, y + 8));
                }
            return count == 0 ? null : new double[] {sum / count, differences / (2.0 * count)};
        } catch (IOException | RuntimeException e) { return null; }
    }
    private static double brightness(NativeImage image, int x, int y) {
        double total = 0;
        for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) total += brightness(image.getPixelRGBA(x + dx, y + dy));
        return total / 9;
    }
    private static double brightness(int abgr) { return 0.299 * (abgr & 0xFF) + 0.587 * (abgr >> 8 & 0xFF) + 0.114 * (abgr >> 16 & 0xFF); }
    private static void configKeys(UnmodifiableConfig config, Set<String> keys) {
        for (var entry : config.valueMap().entrySet()) {
            keys.add(entry.getKey());
            if (entry.getValue() instanceof UnmodifiableConfig section) configKeys(section, keys);
        }
    }
    private static long venusDay, venusDusk, venusNight, venusClockBefore = -1;
    private static boolean venusCloudsOnly;
    private static final float[] venusLight = new float[3];
    private static Vec3 venusShotEye;
    private static double venusLastY;
    private static Vec3 marsSky(Vec3 at, double time, long day) {
        return CelestialBodies.atDayTime(time, day, () -> CelestialBodies.MARS.frameAt(at.x, at.z, time).toSurface(
                CelestialBodies.marsSurfaceSun(at.x, at.z, time).subtract(CelestialBodies.MARS.spacePosition(at, time)).normalize()));
    }
    private static Vec3 venusSky(Vec3 at, double time, long day) {
        return CelestialBodies.atDayTime(time, day, () -> CelestialBodies.VENUS.frameAt(at.x, at.z, time).toSurface(
                CelestialBodies.venusSurfaceSun(at.x, at.z, time).subtract(CelestialBodies.VENUS.spacePosition(at, time)).normalize()));
    }
    private static long venusSunTime(Vec3 site, double time, double up) {
        long best = 0;
        double closest = Double.MAX_VALUE;
        for (long day = 0; day < CelestialBodies.VENUS_SOLAR_DAY; day += 100) {
            double off = Math.abs(VenusGameTests.venusSunHeight(site, time, day) - up);
            if (off < closest) { closest = off; best = day; }
        }
        return best;
    }
    private static int moonSite, moonShotAt, moonMeshedFor;
    private static int worldsShotAt;
    private static long worldsClockBefore = -1;
    private static int benchWorld, benchReadyAt;
    private static final List<ResourceKey<Level>> BENCH_WORLDS = List.of(Level.OVERWORLD,
            CelestialBodies.MOON_DIMENSION, CelestialBodies.MARS_DIMENSION, CelestialBodies.VENUS_DIMENSION,
            CelestialBodies.MERCURY_DIMENSION, CelestialBodies.SPACE);
    private static void benchView(ServerPlayer player, int which) {
        var server = player.getServer();
        player.stopRiding();
        player.getAbilities().flying = true; player.onUpdateAbilities();
        long time = server.overworld().getGameTime() + 40;
        switch (which) {
            case 0 -> {
                var earth = server.overworld();
                earth.getChunk(4200 >> 4, -1300 >> 4);
                int ground = earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4200, -1300);
                server.overworld().setDayTime(3000);
                Vec3 eye = new Vec3(4200.5, ground + 3, -1300.5);
                player.teleportTo(earth, eye.x, eye.y, eye.z, 0, 0);
                look(player, eye, eye.add(100, -6, 30));
            }
            case 1 -> {
                var moon = server.getLevel(CelestialBodies.MOON_DIMENSION);
                int x = (int) CelestialBodies.MOON_NEAR_SIDE_X + 40, z = 24;
                moon.getChunk(x >> 4, z >> 4);
                Vec3 eye = new Vec3(x + 0.5, moon.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 4, z + 0.5);
                CelestialBodies.moonClockShift = 0;
                CelestialBodies.moonClockShift = moonShiftFor(eye, time, 0.5);
                player.teleportTo(moon, eye.x, eye.y, eye.z, 0, 0);
                look(player, eye, eye.add(100, -14, 30));
            }
            case 2 -> {
                var mars = server.getLevel(CelestialBodies.MARS_DIMENSION);
                int x = 39226, z = -9622;
                mars.getChunk(x >> 4, z >> 4);
                server.overworld().setDayTime(6000);
                Vec3 eye = new Vec3(x + 0.5, mars.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 3, z + 0.5);
                player.teleportTo(mars, eye.x, eye.y, eye.z, 0, 0);
                look(player, eye, eye.add(100, -8, 30));
            }
            case 3 -> venusPlainsByDay(player);
            case 4 -> mercuryPlainsByDay(player);
            default -> {
                var space = server.getLevel(CelestialBodies.SPACE);
                var normal = CelestialBodies.EARTH.frameAt(4200, -1300, time).up();
                Vec3 eye = CelestialBodies.EARTH.surfacePoint(4200, -1300, time).add(normal.scale(CelestialBodies.EARTH.entryClearance() + 180 * CelestialBody.ROUND_SIZE));
                player.teleportTo(space, eye.x, eye.y, eye.z, 0, 0);
                look(player, eye, CelestialBodies.EARTH.center(time));
            }
        }
    }
    private static Vec3 moonShotEye;
    private static long moonTourClock = -1;
    private static final String[] MOON_TOUR = {"110-moon-imbrium-plains", "111-moon-apennines", "112-moon-copernicus", "113-moon-tycho",
            "114-moon-plato", "115-moon-southern-highlands", "116-moon-shackleton", "117-moon-materials"};
    private static void moonTourView(ServerPlayer player, int index) {
        var moon = player.getServer().getLevel(CelestialBodies.MOON_DIMENSION);
        var overworld = player.getServer().overworld();
        if (moonTourClock < 0) moonTourClock = overworld.getDayTime();
        double[][] views = {
                {29.0, -22.0, 14, 29.0, -21.2, 0},
                {20.55, -3.7, 12, 19.9, -2.9, 10},
                {10.69, -20.08, 40, 9.62, -20.08, 10},
                {-42.4, -11.36, 40, -43.31, -11.36, 10},
                {52.6, -9.4, 24, 51.6, -9.4, 0},
                {-30.0, 6.0, 30, -30.6, 6.8, 0},
                {-89.31, 129.78, 10, -89.67, 129.78, 0},
                {29.0, -22.0, 0, 29.0, -22.0, 0}};
        double[] v = views[index];
        Vec3 from = MoonGameTests.surfaceAt(v[0], v[1]), to = MoonGameTests.surfaceAt(v[3], v[4]);
        moon.getChunk(BlockPos.containing(from));
        moon.getChunk(BlockPos.containing(to));
        int fromGround = moon.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(from.x), (int) Math.floor(from.z));
        int toGround = moon.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(to.x), (int) Math.floor(to.z));
        Vec3 eye = new Vec3(from.x, fromGround + v[2], from.z), aim = new Vec3(to.x, toGround + v[5], to.z);
        if (index < MoonGameTests.SITES.length) {
            double[] site = MoonGameTests.SITES[index];
            var pos = BlockPos.containing(MoonGameTests.surfaceAt(site[0], site[1]));
            moon.getChunk(pos);
            int ground = moon.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
            var top = moon.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
            var column = MoonGeography.at(pos.getX(), pos.getZ());
            System.out.println("COSMOS_SMOKE: Moon " + MOON_TOUR[index] + " at " + pos.getX() + "," + pos.getZ() + " ground " + ground + " top " + top.getBlock() + " " + column);
            require(Math.abs(ground - column.height()) < 3 && MoonGameTests.rightTop(column.region(), top), "Wrong Moon ground at " + MOON_TOUR[index] + ": " + top + " " + column);
        } else {
            int x = (int) Math.floor(from.x), z = (int) Math.floor(from.z), floor = fromGround;
            var blocks = List.of(CosmosContent.MOON_REGOLITH.get(), CosmosContent.MARE_REGOLITH.get(), CosmosContent.BRIGHT_MOON_REGOLITH.get(),
                    CosmosContent.MOON_STONE.get(), CosmosContent.MARE_BASALT.get());
            for (int dx = -2; dx <= 15; dx++) for (int dz = -9; dz <= 4; dz++) {
                moon.setBlock(new BlockPos(x + dx, floor - 1, z + dz), CosmosContent.MARE_REGOLITH.get().defaultBlockState(), 2);
                for (int dy = 0; dy <= 6; dy++) moon.setBlock(new BlockPos(x + dx, floor + dy, z + dz), Blocks.AIR.defaultBlockState(), 2);
            }
            for (int b = 0; b < blocks.size(); b++) for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 2; dy++) for (int dz = 0; dz < 2; dz++)
                moon.setBlock(new BlockPos(x + b * 3 + dx, floor + dy, z + dz), blocks.get(b).defaultBlockState(), 2);
            eye = new Vec3(x + 6.5, floor + 2.6, z - 6.5);
            aim = new Vec3(x + 6.5, floor + 0.6, z + 1);
        }
        CelestialBodies.moonClockShift = 0;
        CelestialBodies.moonClockShift = moonShiftFor(eye, overworld.getGameTime() + 40, index == 6 ? 2 : 0.57);
        if (!player.level().dimension().equals(CelestialBodies.MOON_DIMENSION)) player.teleportTo(moon, eye.x, eye.y, eye.z, 0, 0);
        player.getAbilities().flying = true; player.onUpdateAbilities();
        moonShotEye = eye;
        look(player, eye, aim);
    }
    private static int mercuryAimAt, mercuryShotAt, mercuryCraftAt, mercuryLandedAt, mercuryShot, mercuryTouchdown, mercurySite, mercuryMeshedFor;
    private static int mercuryWeatherAt, mercuryBehindAt, mercuryBehindShot;
    private static double mercuryDay, mercuryLow, mercuryNight;
    private static final float[] mercuryLight = new float[3];
    private static Vec3 mercuryShotEye;
    private static double mercuryLastY;
    private static final MercuryLandforms.Region[] MERCURY_SITE_REGIONS = {
            MercuryLandforms.Region.SMOOTH_PLAINS, MercuryLandforms.Region.MASSIFS,
            MercuryLandforms.Region.SMOOTH_PLAINS, MercuryLandforms.Region.BRIGHT_RAYS,
            MercuryLandforms.Region.HOLLOWS, null, MercuryLandforms.Region.POLAR_ICE,
            MercuryLandforms.Region.CHAOTIC_TERRAIN};
    private static double mercuryShiftFor(Vec3 site, double time, double up) {
        double base = time - MercuryOrbit.clockShift, best = 0, closest = Double.MAX_VALUE;
        for (int shift = 0; shift < CelestialBodies.MERCURY_SOLAR_DAY; shift += 100) {
            double off = Math.abs(MercuryGameTests.mercurySunHeight(site, base + shift) - up);
            if (off < closest) { closest = off; best = shift; }
        }
        return best;
    }
    private static double mercuryPerihelionShift(double time) {
        double base = time - MercuryOrbit.clockShift, best = 0, nearest = Double.MAX_VALUE;
        for (int shift = 0; shift < CelestialBodies.MERCURY_SOLAR_DAY; shift += 10) {
            if (Math.abs(MercuryOrbit.subsolarLongitude(base + shift)) > 2) continue;
            double ratio = MercuryOrbit.surfaceSunDistanceRatio(base + shift);
            if (ratio < nearest) { nearest = ratio; best = shift; }
        }
        return best;
    }
    private static void mercuryPlainsByDay(ServerPlayer player) {
        var server = player.getServer();
        var mercury = server.getLevel(CelestialBodies.MERCURY_DIMENSION);
        Vec3 at = MercuryGameTests.surfaceAt(24, 170);
        mercury.getChunk(BlockPos.containing(at));
        int ground = mercury.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
        mercuryDay = mercuryShiftFor(new Vec3(at.x, ground, at.z), server.overworld().getGameTime() + 40, 2);
        MercuryOrbit.clockShift = mercuryDay;
        player.stopRiding();
        player.teleportTo(mercury, at.x, ground + 12, at.z, 0, 0);
        player.getAbilities().flying = true; player.onUpdateAbilities();
        look(player, new Vec3(at.x, ground + 12, at.z), new Vec3(at.x + 60, ground + 4, at.z + 25));
    }
    private static void venusPlainsByDay(ServerPlayer player) {
        var server = player.getServer();
        var venus = server.getLevel(CelestialBodies.VENUS_DIMENSION);
        Vec3 at = VenusGameTests.surfaceAt(22, -35);
        venus.getChunk(BlockPos.containing(at));
        int ground = venus.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
        if (venusClockBefore < 0) venusClockBefore = server.overworld().getDayTime();
        venusDay = venusSunTime(new Vec3(at.x, ground, at.z), server.overworld().getGameTime() + 40, 2);
        server.overworld().setDayTime(venusDay);
        player.stopRiding();
        player.teleportTo(venus, at.x, ground + 12, at.z, 0, 0);
        player.getAbilities().flying = true; player.onUpdateAbilities();
        look(player, new Vec3(at.x, ground + 12, at.z), new Vec3(at.x + 60, ground + 4, at.z + 25));
    }

    private static void fluidRing(ServerLevel level, boolean place) {
        var pad = BlockPos.containing(PAD_CRAFT);
        for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) for (int y = 0; y <= 5; y++) {
            var pos = pad.offset(x, y, z);
            int ring = Math.max(Math.abs(x), Math.abs(z));
            if (place && ring >= 8 && ring <= 9 && y <= 3)
                level.setBlock(pos, (x < 0 ? Blocks.WATER : Blocks.LAVA).defaultBlockState(), 2);
            else if (!place) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private static boolean freeLook, liveControls;
    private static Vec3 turboProbePrevious, turboProbeStart;
    private static int turboProbeFrozen, turboProbeLongestFreeze, turboProbeSnaps;

    private static Vec3 moveStart, moveDirection, ownMotion = Vec3.ZERO;
    private static double moveTime, heightStart;
    private static final double COLD_X = 98304 + 3000, COLD_Z = 2500;
    private static Vec3 coldLook(ServerPlayer player, double hoverY) {
        double time = player.level().getGameTime();
        var frame = CelestialBodies.EARTH.frameAt(COLD_X, COLD_Z, time);
        Vec3 eye = CelestialBodies.EARTH.spacePosition(new Vec3(COLD_X, hoverY, COLD_Z), time);
        look(player, eye, eye.add(frame.up().scale(-100)).add(frame.north().scale(40)));
        return eye;
    }

    private static boolean runShots() {
        if (ticks == 1) server(shots.get(shotIndex).setup());
        if (pending != null && pending.isDone()) done();
        if (ticks == 45) capture(shots.get(shotIndex).file());
        if (ticks > 52 && queuedCapture == null) {
            shotIndex++;
            ticks = 0;
            return shotIndex >= shots.size();
        }
        return false;
    }
    private static Vec3 sky(ServerPlayer player, long dayTime, Vec3 spaceDirection) {
        double time = player.level().getGameTime() + 45;
        return CelestialBodies.atDayTime(time, dayTime, () -> {
            var frame = CelestialBodies.EARTH.frameAt(4200, -1300, time);
            Vec3 observer = CelestialBodies.EARTH.spacePosition(new Vec3(4200,70,-1300), time);
            Vec3 direction = spaceDirection != null ? spaceDirection
                    : CelestialBodies.earthSurfaceSun(4200, -1300, time).subtract(observer);
            return frame.toSurface(direction).normalize();
        });
    }
    private static Vec3 moonFromEarth(ServerPlayer player, long dayTime) {
        double time = player.level().getGameTime() + 45;
        return CelestialBodies.atDayTime(time, dayTime, () ->
                CelestialBodies.MOON.center(time).subtract(CelestialBodies.EARTH.spacePosition(new Vec3(4200,70,-1300),time)));
    }
    private static Vec3 surfaceSun(ServerPlayer player, Vec3 position) {
        double time = player.level().getGameTime();
        return CelestialBodies.EARTH.frameAt(position.x,position.z,time).toSurface(
                CelestialBodies.earthSurfaceSun(position.x, position.z, time).subtract(CelestialBodies.EARTH.spacePosition(position,time))).normalize();
    }
    private static final class ProbeCamera extends Camera {
        void at(Vec3 position) { setPosition(position); }
    }
    private static void verifySharedSky() {
        var game = Minecraft.getInstance();
        var camera = new ProbeCamera();
        camera.at(new Vec3(4200,70,-1300));
        SpaceScene ground = SpaceScene.earthSky(game.level,camera,0,1);
        Vec3 sun = ground.directionToLocal(ground.sunDirection());
        Vec3 moon = ground.directionToLocal(CelestialBodies.MOON.center(ground.gameTime()).subtract(ground.observerPosition())).normalize();
        double sameSun = 5.0E-15 * CelestialBodies.sunDistance();
        for (double y : new double[] {256,300,430,545,559}) {
            camera.at(new Vec3(4200,y,-1300));
            SpaceScene above = SpaceScene.earthSky(game.level,camera,0,1-EarthSkyRenderer.ascent(y));
            require(above.sunPosition().distanceTo(ground.sunPosition()) < sameSun, "Ascent created a different Sun position: " + above.sunPosition().distanceTo(ground.sunPosition()) + " blocks off.");
            require(sun.dot(above.directionToLocal(above.sunDirection())) > 0.99999999, "The real Earth sky rotated the Sun during ascent.");
            Vec3 moonAbove = above.directionToLocal(CelestialBodies.MOON.center(above.gameTime()).subtract(above.observerPosition())).normalize();
            require(moon.dot(moonAbove) > 0.999999, "The actual Moon changed sky frames during ascent.");
        }
        camera.at(new Vec3(4200,560,-1300));
        SpaceScene surface = SpaceScene.earthSky(game.level,camera,0,0);
        camera.at(surface.observerPosition());
        SpaceScene orbit = SpaceScene.spaceScene(camera,surface.gameTime(),surface.dayTime());
        require(orbit.sunPosition().distanceTo(surface.sunPosition()) < sameSun, "Space and Earth used different Suns: " + orbit.sunPosition().distanceTo(surface.sunPosition()) + " blocks apart.");
        require(surface.localFrame().toSpace(surface.directionToLocal(surface.sunDirection())).distanceTo(orbit.sunDirection()) < 1.0E-9,
                "The Sun direction changed at the shared surface/space observer.");
        require(CelestialBodies.sunPosition(surface.gameTime()+100).distanceTo(surface.sunPosition()) > 1,
                "The shared Sun stopped updating its live position.");
        System.out.println("COSMOS_SMOKE: shared Sun/Moon projection agrees from ground through ascent into space.");
    }
    private static long bestDayTime(LongToDoubleFunction score) {
        long best = 0;
        double bestScore = -Double.MAX_VALUE;
        for (long time = 0; time < 24000; time += 25) {
            double value = score.applyAsDouble(time);
            if (value > bestScore) { bestScore = value; best = time; }
        }
        return best;
    }
    private static Vec3 surfaceEye(ServerPlayer player) {
        player.serverLevel().getChunk(4200 >> 4, -1300 >> 4);
        int y = player.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4200, -1300);
        return new Vec3(4200.5, y + 3, -1300.5);
    }
    private static void skyShot(ServerPlayer player, long dayTime, Vec3 eye, Vec3 direction) {
        player.serverLevel().setDayTime(dayTime);
        look(player, eye, eye.add(direction.normalize().scale(100)));
    }
    private static long ascentDayTime(ServerPlayer player) {
        return bestDayTime(t -> { Vec3 sun = sky(player, t, null);
            return -Math.abs(sun.y - 0.30) - (sun.x > 0 ? 0 : 10); });
    }
    private static Vec3 ascentAim(ServerPlayer player) {
        Vec3 sun = sky(player, ascentDayTime(player), null);
        return new Vec3(sun.x, 0, sun.z).normalize().add(0, 0.05, 0).normalize();
    }
    private static void ascentShot(ServerPlayer player, int y) {
        long time = ascentDayTime(player);
        player.serverLevel().setDayTime(time);
        Vec3 eye = new Vec3(4200.5, y, -1300.5);
        look(player, eye, eye.add(ascentAim(player).scale(100)));
    }

    private static final List<CelestialBody> NIGHT_BODIES = List.of(CelestialBodies.EARTH, CelestialBodies.MOON, CelestialBodies.MARS, CelestialBodies.VENUS,
            CelestialBodies.MERCURY, CelestialBodies.CERES);
    private static final String[] NIGHT_VIEWS = {"1-behind", "2-crescent", "3-half", "4-full", "5-full-20-degrees-off"};
    private static int nightShot, nightReadyAt;
    private static long nightDayTime;
    private static Vec3 nightDark = Vec3.ZERO, nightLit = Vec3.ZERO, nightSun = Vec3.ZERO, nightFullCamera = Vec3.ZERO;
    private static double nightFullMean;
    private static double[] nightMoonShifts = new double[2];
    private static Vec3 nightMoonCamera = Vec3.ZERO;
    private static void nightView(ServerPlayer player, CelestialBody body, int view) {
        var space = player.getServer().getLevel(CelestialBodies.SPACE);
        double time = space.getGameTime() + 40;
        if (body != CelestialBodies.MOON || view < 3) CelestialBodies.moonClockShift = 0;
        Vec3 center = body.center(time);
        boolean edition = PackSkyLayer.edition();
        if (body == CelestialBodies.MOON && !edition && view >= 3) {
            if (view == 3) nightMoonShifts = moonSurgeShifts(time);
            CelestialBodies.moonClockShift = nightMoonShifts[view - 3];
            Vec3 moon = body.center(time), sun = CelestialBodies.sunPosition(time).subtract(moon).normalize();
            if (view == 3) nightMoonCamera = body.toBodyDirection(sun, time);
            Vec3 camera = body.toSpaceDirection(nightMoonCamera, time).normalize();
            Vec3 eye = moon.add(camera.scale(nightDistance(body, moon, camera)));
            nightSun = sun;
            player.stopRiding();
            lookTrue(player, eye, moon);
            player.getAbilities().flying = true; player.onUpdateAbilities();
            return;
        }
        LongToDoubleFunction score = t -> CelestialBodies.atDayTime(time, t, () -> {
            Vec3 sun = nightSunAt(edition, time, t, center);
            Vec3[] faces = nightFaces(body, time, sun);
            if (nightDistance(body, center, nightCamera(sun, faces, view)) < 1.9 * body.halfSize()) return -10.0;
            return view == 0 || view == 3 ? -Math.abs(sun.y) : faces[1].dot(sun);
        });
        long dayTime = bestDayTime(score);
        require(score.applyAsDouble(dayTime) > -10, "No time of day shows the night side of " + body.id() + " from inside space's height bounds");
        nightDayTime = dayTime;
        player.getServer().overworld().setDayTime(dayTime);
        Vec3 sun = nightSunAt(edition, time, dayTime, center);
        Vec3[] faces = CelestialBodies.atDayTime(time, dayTime, () -> nightFaces(body, time, sun));
        nightDark = faces[0]; nightLit = faces[1]; nightSun = sun;
        Vec3 camera = nightCamera(sun, faces, view);
        nightFullCamera = camera;
        Vec3 eye = center.add(camera.scale(nightDistance(body, center, camera)));
        player.stopRiding();
        lookTrue(player, eye, center);
        player.getAbilities().flying = true; player.onUpdateAbilities();
    }
    static Vec3 nightSunAt(boolean edition, double time, long dayTime, Vec3 center) {
        boolean mercury = center.distanceTo(CelestialBodies.MERCURY.center(time)) < 1;
        Vec3 real = (mercury ? CelestialBodies.mercurySunPosition(time) : CelestialBodies.sunPosition(time)).subtract(center).normalize();
        if (!edition) return real;
        double reach = Math.max(0.05, Math.cos(Math.toRadians(ShaderPacks.sunPathRotation())));
        double turn = Math.acos(Math.clamp(Math.clamp(Math.abs(real.y), 0.26, 0.97) / reach, -1, 1)) / (2 * Math.PI);
        return PackSky.packSun((float) (1 - turn));
    }
    private static double[] moonSurgeShifts(double time) {
        var moon = CelestialBodies.MOON;
        LongFunction<Vec3> sun = shift -> CelestialBodies.atMoonShift(shift, () ->
                moon.toBodyDirection(CelestialBodies.sunPosition(time).subtract(moon.center(time)), time).normalize());
        long middle = 0;
        double best = -1;
        for (long shift = 0; shift < CelestialBodies.moonMonth(); shift += 50) {
            Vec3 s = sun.apply(shift);
            double nearest = Math.max(Math.abs(s.x), Math.max(Math.abs(s.y), Math.abs(s.z)));
            if (nearest > best) { best = nearest; middle = shift; }
        }
        for (long half = 25; half < CelestialBodies.moonMonth() / 8; half += 25)
            if (sun.apply(middle - half).dot(sun.apply(middle + half)) <= Math.cos(Math.toRadians(20)))
                return new double[] {middle - half, middle + half};
        throw new AssertionError("COSMOS_SMOKE: The Sun never moved 20 degrees across the Moon");
    }
    private static Vec3[] nightFaces(CelestialBody body, double time, Vec3 sun) {
        Vec3 dark = null, lit = null;
        for (var face : CubeFace.values()) {
            Vec3 normal = body.faceFrame(face, time).up();
            if (dark == null || normal.dot(sun) < dark.dot(sun)) dark = normal;
        }
        for (var face : CubeFace.values()) {
            Vec3 normal = body.faceFrame(face, time).up();
            if (Math.abs(normal.dot(dark)) < 0.5 && (lit == null || normal.dot(sun) > lit.dot(sun))) lit = normal;
        }
        return new Vec3[] {dark, lit};
    }
    private static Vec3 nightCamera(Vec3 sun, Vec3[] faces, int view) {
        if (view == 3) return sun;
        return view == 0 ? sun.scale(-1) : faces[0].scale(view == 1 ? 2 : 1).add(faces[1]).normalize();
    }
    private static double nightDistance(CelestialBody body, Vec3 center, Vec3 camera) {
        double room = Math.abs(camera.y) < 1.0E-6 ? Double.MAX_VALUE : (CelestialBodies.spaceReach() - 100 - Math.signum(camera.y) * center.y) / Math.abs(camera.y);
        return Math.min(3.2 * body.halfSize(), room);
    }
    private static void checkNightSide(Minecraft game, CelestialBody body, int view) throws IOException {
        String file = "night-" + body.id() + "-" + NIGHT_VIEWS[view] + ".png";
        try (var image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
            Path saved = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
            Files.createDirectories(saved.getParent());
            image.writeToFile(saved);
            CAPTURES.incrementAndGet();
            int width = image.getWidth(), height = image.getHeight();
            double time = game.level.getGameTime();
            Vec3 eye = truly(game.gameRenderer.getMainCamera().getPosition(), time), toBody = body.center(time).subtract(eye);
            double radius = body.halfSize() / toBody.length() / Math.tan(Math.toRadians(50)) * height / 2;
            if (view >= 3) {
                int[] disc = box(image, width / 2.0, height / 2.0, radius * 0.5);
                double mean = disc[3] / (double) Math.max(1, disc[1]);
                System.out.println("COSMOS_SMOKE: full phase " + file + ": mean brightness " + String.format("%.1f", mean));
                require(mean > 30, "The full " + body.id() + " must be lit (" + file + "): mean brightness " + mean);
                if (view == 3) nightFullMean = mean;
                else {
                    System.out.println("COSMOS_SMOKE: opposition surge of the " + body.id() + ": full " + String.format("%.1f", nightFullMean)
                            + ", 20 degrees off " + String.format("%.1f", mean) + ", ratio " + String.format("%.3f", nightFullMean / mean));
                    require(nightFullMean > mean * 1.04, "The full Moon must be clearly brighter than 20 degrees off full (opposition surge): "
                            + nightFullMean + " against " + mean);
                }
                return;
            }
            var camera = game.gameRenderer.getMainCamera();
            Vec3 right = new Vec3(-camera.getLeftVector().x(), -camera.getLeftVector().y(), -camera.getLeftVector().z()),
                    up = new Vec3(camera.getUpVector().x(), camera.getUpVector().y(), camera.getUpVector().z());
            Vec3 across = nightDark.subtract(nightLit);
            double darkX = across.dot(right), darkY = -across.dot(up), length = Math.max(1.0E-6, Math.hypot(darkX, darkY));
            darkX /= length; darkY /= length;
            double shift = view == 2 ? 1.0 : view == 1 ? 0.3 : 0;
            double darkCenterX = width / 2.0 + darkX * radius * shift, darkCenterY = height / 2.0 + darkY * radius * shift;
            double darkHalf = radius * (view == 2 ? 0.12 : view == 0 ? 0.35 : 0.15);
            int[] dark = box(image, darkCenterX, darkCenterY, darkHalf);
            int[] whole = box(image, width / 2.0, height / 2.0, Math.max(width, height));
            System.out.println("COSMOS_SMOKE: night side " + file + ": " + dark[0] + " of " + dark[1] + " night pixels not black (brightest channel "
                    + dark[2] + "), " + whole[0] + " pixels lit in the whole frame");
            require(dark[1] > 100, "The night-side patch of " + file + " is off the frame");
            if (PackSkyLayer.edition()) {
                int[] drawn, layerCorner = null, frameCorner = null;
                int edge = Math.min(width, height) / 15;
                try (var layer = new NativeImage(width, height, false)) {
                    RenderSystem.bindTexture(game.getTextureManager().getTexture(PackSkyLayer.SKY).getId());
                    layer.downloadTexture(0, false);
                    layer.flipY();
                    layer.writeToFile(saved.resolveSibling(file.replace(".png", "-layer.png")));
                    drawn = box(layer, darkCenterX, darkCenterY, darkHalf);
                    for (int corner = 0; corner < 4; corner++) {
                        int[] patch = awayFromLight(image, layer, corner % 2 == 0 ? edge : width - edge, corner < 2 ? edge : height - edge, edge);
                        if (layerCorner == null || patch[0] > layerCorner[0]) layerCorner = patch;
                        if (patch[1] * 5 >= patch[3] * 2 && (frameCorner == null || patch[2] * (long) frameCorner[1] > frameCorner[2] * (long) patch[1]))
                            frameCorner = patch;
                    }
                }
                System.out.println("COSMOS_SMOKE: night side " + file + ": drawn by the mod " + drawn[0] + " of " + drawn[1]
                        + " not black; space in the mod's darkest corner " + layerCorner[0] + " of " + layerCorner[3] + " black"
                        + (frameCorner == null ? "" : "; in the blackest corner of the frame " + frameCorner[2] + " of " + frameCorner[1]
                        + " pixels away from the mod's light exactly black") + "; Sun " + nightSun);
                require(drawn[0] == 0, "This mod must draw the night side of " + body.id() + " true black (" + file + "-layer): "
                        + drawn[0] + " of " + drawn[1] + " pixels lit, brightest channel " + drawn[2]);
                require(layerCorner[0] * 20 >= layerCorner[3] * 19, "This mod must draw space black (" + file + "-layer): "
                        + layerCorner[0] + " of " + layerCorner[3] + " pixels black in its darkest corner");
                require(frameCorner != null, "Every corner of " + file + " is mostly this mod's own light: no space left to check the pack's black");
                require(frameCorner[2] * 100 >= frameCorner[1] * 99, "Under a shader pack the black of space must stay exactly black (" + file + "): "
                        + frameCorner[2] + " of " + frameCorner[1] + " pixels away from this mod's own light in the blackest corner");
                require(dark[2] <= 24, "The pack must add only glare to the night side of " + body.id() + " (" + file + "): brightest channel " + dark[2]);
            } else {
                require(dark[0] == 0, "The night side of " + body.id() + " must be true black (" + file + "): "
                        + dark[0] + " of " + dark[1] + " pixels lit, brightest channel " + dark[2]);
            }
            require(whole[0] > (CelestialBodies.inBelt(body) ? 150 : 500), "The " + file + " frame shows nothing at all");
            Vec3 sun = nightSun;
            if (view == 2 && nightLit.dot(sun) > 0.3) {
                double mean = 0;
                for (double out = 0.3; out <= 1.65; out += 0.15) {
                    int[] lit = box(image, width / 2.0 - darkX * radius * out, height / 2.0 - darkY * radius * out, radius * 0.08);
                    mean = Math.max(mean, lit[3] / (double) Math.max(1, lit[1]));
                }
                System.out.println("COSMOS_SMOKE: day side " + file + ": mean brightness " + String.format("%.1f", mean)
                        + " (Sun at " + String.format("%.2f", nightLit.dot(sun)) + " on the lit face, " + String.format("%.2f", nightDark.dot(sun)) + " on the unlit one)");
                require(mean > 12, "The day side of " + body.id() + " must be lit (" + file + "): mean brightness " + mean);
            }
            if (view == 2) {
                double jump = SpaceSkyRenderer.edgeLightMismatch(body,
                        SpaceScene.from(game.level, game.gameRenderer.getMainCamera(), 0));
                System.out.println("COSMOS_SMOKE: edges of " + body.id() + ": the light differs across an edge by at most " + String.format("%.6f", jump));
                require(jump < 0.002, "Day must end in one line across the edges of " + body.id() + ": the light jumps by " + jump + " at an edge");
            }
        }
    }
    private static void checkBehindSun(Minecraft game) {
        var scene = SpaceScene.from(game.level, game.gameRenderer.getMainCamera(), 0);
        Vec3 toEarth = CelestialBodies.EARTH.center(scene.gameTime()).subtract(scene.observerPosition()).normalize();
        double apart = Math.toDegrees(Math.acos(Math.clamp(scene.sunDirection().dot(toEarth), -1, 1)));
        double half = Math.toDegrees(CelestialBodies.sunHalfSize() / scene.sunPosition().distanceTo(scene.observerPosition()));
        try (var image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
            int[] middle = box(image, image.getWidth() / 2.0, image.getHeight() / 2.0, 2);
            double mean = middle[3] / (double) Math.max(1, middle[1]);
            System.out.println("COSMOS_SMOKE: Earth behind Mercury's Sun: " + String.format("%.2f", apart) + " degrees from its middle (half-width "
                    + String.format("%.2f", half) + "); brightness where Earth is " + String.format("%.1f", mean));
            require(apart + 0.6 < half, "The Sun must stand on Earth for this check: " + apart + " degrees apart, half-width " + half);
            require(mean > 150, "Earth must be hidden behind Mercury's Sun, not drawn across it: brightness " + mean + " where Earth is");
        }
    }
    private static int[] box(NativeImage image, double x, double y, double half) {
        int lit = 0, all = 0, brightest = 0, sum = 0;
        for (int py = (int) Math.max(0, y - half); py < Math.min(image.getHeight(), y + half); py++) {
            for (int px = (int) Math.max(0, x - half); px < Math.min(image.getWidth(), x + half); px++) {
                int pixel = image.getPixelRGBA(px, py);
                int channel = Math.max(pixel & 255, Math.max((pixel >> 8) & 255, (pixel >> 16) & 255));
                all++;
                sum += channel;
                if (channel > 0) lit++;
                brightest = Math.max(brightest, channel);
            }
        }
        return new int[] {lit, all, brightest, sum};
    }
    private static final int PACK_BLOOM_REACH = 28;
    private static int[] awayFromLight(NativeImage frame, NativeImage layer,
                                       int x, int y, int half) {
        int width = frame.getWidth(), height = frame.getHeight(), reach = PACK_BLOOM_REACH;
        int x0 = Math.max(0, x - half), x1 = Math.min(width, x + half), y0 = Math.max(0, y - half), y1 = Math.min(height, y + half);
        int left = Math.max(0, x0 - reach), top = Math.max(0, y0 - reach), right = Math.min(width, x1 + reach), bottom = Math.min(height, y1 + reach);
        int span = right - left + 1;
        int[] sums = new int[span * (bottom - top + 1)];
        for (int py = top; py < bottom; py++) {
            for (int px = left; px < right; px++) {
                int pixel = layer.getPixelRGBA(px, py), lit = (pixel & 0xFFFFFF) != 0 ? 1 : 0;
                int row = py - top + 1, column = px - left + 1;
                sums[row * span + column] = lit + sums[(row - 1) * span + column] + sums[row * span + column - 1] - sums[(row - 1) * span + column - 1];
            }
        }
        IntBinaryOperator below = (px, py) -> sums[(Math.clamp(py, top, bottom) - top) * span + Math.clamp(px, left, right) - left];
        int layerBlack = 0, away = 0, awayBlack = 0;
        for (int py = y0; py < y1; py++) {
            for (int px = x0; px < x1; px++) {
                if (below.applyAsInt(px + 1, py + 1) - below.applyAsInt(px, py + 1) - below.applyAsInt(px + 1, py) + below.applyAsInt(px, py) == 0) layerBlack++;
                int near = below.applyAsInt(px + reach + 1, py + reach + 1) - below.applyAsInt(px - reach, py + reach + 1)
                        - below.applyAsInt(px + reach + 1, py - reach) + below.applyAsInt(px - reach, py - reach);
                if (near > 0) continue;
                away++;
                if ((frame.getPixelRGBA(px, py) & 0xFFFFFF) == 0) awayBlack++;
            }
        }
        return new int[] {layerBlack, away, awayBlack, (x1 - x0) * (y1 - y0)};
    }

    @SubscribeEvent
    public static void skipAccessibilityWelcome(ScreenEvent.Opening event) {
        if (!Boolean.getBoolean("beyondthecosmos.smoke")
                || !(event.getNewScreen() instanceof AccessibilityOnboardingScreen)) return;
        var options = Minecraft.getInstance().options;
        options.narrator().set(NarratorStatus.OFF);
        options.onboardingAccessibilityFinished();
        event.setNewScreen(new TitleScreen(true));
        System.out.println("COSMOS_SMOKE: skipped Minecraft's first-start accessibility welcome (narrator off)");
    }

    private static long serverStoppingAt;
    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        if (Boolean.getBoolean("beyondthecosmos.smoke")) serverStoppingAt = System.nanoTime();
    }
    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        if (Boolean.getBoolean("beyondthecosmos.smoke") && serverStoppingAt != 0)
            System.out.println("COSMOS_SMOKE: the server saved and stopped in " + String.format("%.1f", (System.nanoTime() - serverStoppingAt) / 1e9) + " s");
    }

    private static volatile long framesDrawn;
    static long framesDrawn() { return framesDrawn; }
    private static long nightHiddenAtFrame;

    @SubscribeEvent
    public static void transitionFrame(RenderFrameEvent.Post event) {
        if (!Boolean.getBoolean("beyondthecosmos.smoke")) return;
        framesDrawn++;
        var game = Minecraft.getInstance();
        float reveal = CosmosTravelView.revealProgress();
        if (reveal >= 0.35f && reveal <= 0.75f && dissolveCaptured < capturedCrossings) {
            dissolveCaptured = capturedCrossings;
            String file = "06b-dissolve-" + capturedCrossings + ".png";
            Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {
                CAPTURES.incrementAndGet(); System.out.println("COSMOS_SMOKE: captured " + file);
            });
        }
        if (filmPrefix != null && game.level != null && game.level.getGameTime() != filmLastTick && game.level.getGameTime() % 2 == 0) {
            filmLastTick = game.level.getGameTime();
            String file = filmPrefix + String.format("%03d", filmFrame++) + ".png";
            Screenshot.grab(game.gameDirectory, "film-" + file, game.getMainRenderTarget(), message -> {});
            var craft = clientCraft();
            System.out.println("COSMOS_SMOKE: film " + file + " dim=" + game.level.dimension().location().getPath() + " view=" + CosmosTravelView.hasView()
                    + " screen=" + (game.screen == null ? "-" : game.screen.getClass().getSimpleName())
                    + (craft == null ? " craft=-" : " speed=" + String.format("%.3f", craft.getDeltaMovement().length()) + " y=" + String.format("%.2f", craft.getY())
                        + " crew=" + craft.getPassengers().size())
                    + " ghost=" + PathfinderGhost.bridging()
                    + " chunks=" + loadedAround(game, 3)
                    + " riding=" + (game.player != null && game.player.getVehicle() != null));
        }
        int swaps = HeldWorlds.switches;
        boolean visible = CosmosTravelView.hasView() || swaps != swapsSeen;
        swapsSeen = swaps;
        if (visible && !crossingWasVisible) {
            String file = "06-visible-crossing-" + (++capturedCrossings) + ".png";
            Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {
                CAPTURES.incrementAndGet(); System.out.println("COSMOS_SMOKE: captured " + file);
            });
        }
        crossingWasVisible = visible;
    }

    @SubscribeEvent
    public static void startAtGameTime(ServerStartedEvent event) {
        long start = Long.getLong("beyondthecosmos.smoke.gameTime", 0L);
        if (start <= 0 || event.getServer().overworld().getGameTime() >= start) return;
        event.getServer().getWorldData().overworldData().setGameTime(start);
        System.out.println("COSMOS_SMOKE: the world's game time set to " + start + " (-PsmokeGameTime)");
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("beyondthecosmos.smoke")) return;
        if (System.nanoTime() - START > 1_800_000_000_000L) throw new AssertionError("COSMOS_SMOKE timeout at stage " + stage);
        var game = Minecraft.getInstance();
        game.options.pauseOnLostFocus = false;
        if (game.screen instanceof PauseScreen && !mayPause) game.setScreen(null);
        if (System.getProperty("beyondthecosmos.smoke.only", "").startsWith("realistic")) RealisticSmoke.choose(game);
        if (System.getProperty("beyondthecosmos.smoke.only", "").startsWith("showcase")) ShowcaseSmoke.choose(game);
        if (game.screen != null && !(game.screen instanceof TitleScreen)) {
            String skip = Component.translatable("selectWorld.backupJoinSkipButton").getString();
            for (var child : game.screen.children()) {
                if (child instanceof Button button && button.getMessage().getString().equals(skip)) {
                    System.out.println("COSMOS_SMOKE: confirmed experimental-settings warning");
                    button.onPress();
                    break;
                }
            }
        }
        if (game.player != null) {
            game.mouseHandler.releaseMouse();
            if (!walking) game.player.getAbilities().flying = true;
            if (!liveControls) game.player.setDeltaMovement(Vec3.ZERO);
            if (game.level != null && !game.level.dimension().equals(lastDimension)) {
                lastDimension = game.level.dimension(); viewYaw = game.player.getYRot(); viewPitch = game.player.getXRot();
                worldTicks = 0; shaderWorldChecked = false;
            }
            worldTicks++;
            int warp = Integer.getInteger("beyondthecosmos.smoke.warp", 1), wanted = settingUp ? 1 : warp;
            if (warp > 1 && (wanted != warpAsked || worldTicks % 40 == 20 && TimeWarpClient.state().asked() != wanted)) {
                System.out.println("COSMOS_SMOKE: asking for " + wanted + " times physics warp (-PsmokeWarp)");
                TimeWarpClient.ask(wanted);
                warpAsked = wanted;
            }
            if (shaderPackRun == null && stage >= 1 && game.level != null && game.level.dimension().equals(Level.OVERWORLD) && game.screen == null && worldTicks > 40) {
                shaderPackRun = ShaderPacks.inUse();
                editionPack = shaderPackRun && ShaderPacks.packName().toLowerCase(Locale.ROOT).contains("beyond the cosmos");
                System.out.println("COSMOS_SMOKE: Iris " + (ShaderPacks.available() ? "installed" : "not installed")
                        + ", shader pack " + (shaderPackRun ? "drawing" : "off") + (editionPack ? " (a Beyond the Cosmos edition)" : ""));
            }
            if (Boolean.TRUE.equals(shaderPackRun) && game.level != null && worldTicks >= 60 && !shaderWorldChecked && game.screen == null) {
                shaderWorldChecked = true;
                boolean off = ShaderPackSwitch.packOff(game.level.dimension());
                boolean drawing = ShaderPacks.inUse();
                System.out.println("COSMOS_SMOKE: shader pack " + (drawing ? "drawing" : "off") + " in " + game.level.dimension().location()
                        + (game.level.dimension().equals(CelestialBodies.MARS_DIMENSION) ? ", time of day " + game.level.getTimeOfDay(0) : ""));
                boolean ownSky = ShaderPackSwitch.everyPackOff(game.level.dimension());
                require(drawing == (!off || editionPack && !ownSky), "A shader pack must draw at Earth and on Mars (an edition everywhere but on Titan and Gargantua's planets) and be"
                        + " switched off in space, on the Moon, on Titan and on Gargantua's planets: drawing " + drawing + " in " + game.level.dimension().location());
                shaderWorldChecks++;
            }
            if (!CosmosTravelView.hasView() && !freeLook) { game.player.setYRot(viewYaw); game.player.setXRot(viewPitch); }
            if (!liveControls) game.options.keyJump.setDown(stage == 4 && game.level != null && game.level.dimension().equals(Level.OVERWORLD));
        }
        int warped = warped();
        if (warped > 1 && ++warpTicks % warped != 0) return;
        totalTicks++;
        if (queuedCapture != null && totalTicks >= captureDue && game.screen == null) {
            String file = queuedCapture;
            queuedCapture = null;
            Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {
                CAPTURES.incrementAndGet(); System.out.println("COSMOS_SMOKE: captured " + file);
            });
            System.out.println("COSMOS_SMOKE: camera " + file + " position=" + game.player.position()
                    + " yaw=" + game.player.getYRot() + " pitch=" + game.player.getXRot());
            game.options.hideGui = false;
        }
        ticks++;
        switch (stage) {
            case 0 -> {
                if (game.screen instanceof TitleScreen && game.getOverlay() == null) {
                    game.options.pauseOnLostFocus = false;
                    game.options.hideGui = false;
                    game.options.fov().set(75);
                    game.options.renderDistance().set(10);
                    game.options.simulationDistance().set(5);
                    game.options.guiScale().set(3);
                    boolean measuring = Boolean.getBoolean("beyondthecosmos.fpsprobe");
                    game.options.framerateLimit().set(measuring ? 260 : 60);
                    if (measuring) game.options.enableVsync().set(false);
                    if (List.of("saturnvfly", "saturnvorbit").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                        SaturnVFlightSmoke.open(game);
                        stage = 304;
                        ticks = 0;
                        break;
                    }
                    String ownWorld = System.getProperty("beyondthecosmos.smoke.world", "");
                    if ("lagwatch".equals(System.getProperty("beyondthecosmos.smoke.only")) && !ownWorld.isEmpty()) {
                        System.out.println("COSMOS_SMOKE: opening the copied world " + ownWorld);
                        game.createWorldOpenFlows().openWorld(ownWorld, () -> game.setScreen(new TitleScreen()));
                        stage = 258;
                        ticks = 0;
                        break;
                    }
                    if ("quitaboard-round".equals(System.getProperty("beyondthecosmos.smoke.only")) && QuitAboardSmoke.opensOldSaves()) {
                        stage = 311;
                        ticks = 0;
                        break;
                    }
                    if (List.of("savedreturn", "savedlaunch").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                        SavedReturnSmoke.open(game);
                        stage = 316;
                        ticks = 0;
                        break;
                    }
                    if (System.getProperty("beyondthecosmos.smoke.only", "").startsWith("realistic")) System.setProperty("beyondthecosmos.planetShape", "ask");
                    if (System.getProperty("beyondthecosmos.smoke.only", "").startsWith("showcase")) System.setProperty("beyondthecosmos.planetShape", "ask");
                    if (System.getProperty("beyondthecosmos.smoke.only", "").endsWith("-round")) System.setProperty("beyondthecosmos.planetShape", "round");
                    if (System.getProperty("beyondthecosmos.smoke.only", "").startsWith("floatland") && FloatLandSmoke.ownWorld()) {
                        System.out.println("COSMOS_SMOKE: opening the copied world " + FloatLandSmoke.ownWorldName());
                        game.createWorldOpenFlows().openWorld(FloatLandSmoke.ownWorldName(), () -> game.setScreen(new TitleScreen()));
                        stage = 264;
                        ticks = 0;
                        break;
                    }
                    var rules = new GameRules();
                    rules.getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, null);
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                    game.createWorldOpenFlows().createFreshLevel(WORLD,
                            new LevelSettings("Beyond the Cosmos automated validation", GameType.CREATIVE, false,
                                    Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(20261019L, false, false), WorldPresets::createNormalWorldDimensions, new TitleScreen());
                    next();
                }
            }
            case 1 -> {
                if (game.player != null && game.getSingleplayerServer() != null && game.screen == null) {
                    server(player -> {
                        require(player.getServer().getLevel(CelestialBodies.MOON_DIMENSION) != null, "Moon dimension missing in real client world.");
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                        player.serverLevel().setDayTime(6000);
                        player.serverLevel().getChunk(4200 >> 4, -1300 >> 4);
                        long stall = Long.getLong("beyondthecosmos.smoke.startStall", 0);
                        if (stall > 0) {
                            System.out.println("COSMOS_SMOKE: the server held up " + stall + " ms at the start (-Dbeyondthecosmos.smoke.startStall)");
                            try { Thread.sleep(stall); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                        }
                        int surface = player.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4200, -1300);
                        look(player, new Vec3(4200, surface + 50, -1300), new Vec3(4200, surface, -1200));
                        player.getInventory().clearContent();
                    });
                    next();
                }
            }
            case 2 -> {
                if (ticks == 1) System.out.println("COSMOS_SMOKE: levels " + game.getSingleplayerServer().levelKeys());
                if (ticks == 1) require(game.getSingleplayerServer().getLevel(CelestialBodies.MARS_DIMENSION) != null, "The Mars dimension must exist");
                if (ticks == 1) {
                    var container = ModList.get().getModContainerById(BeyondTheCosmos.MOD_ID).orElseThrow();
                    var factory = container.getCustomExtension(IConfigScreenFactory.class);
                    require(factory.isPresent() && factory.get().createScreen(container, null) != null, "Beyond the Cosmos must have a config screen");
                    var keys = new TreeSet<String>();
                    configKeys(CosmosClientConfig.SPEC.getValues(), keys);
                    configKeys(CosmosConfig.SPEC.getValues(), keys);
                    configKeys(Shelf.SPEC.getValues(), keys);
                    require(keys.contains("venusVolumetricClouds") && keys.contains("crashSpeed") && keys.contains("blueprintsNeeded"),
                            "The settings must have venusVolumetricClouds, crashSpeed and blueprintsNeeded: " + keys);
                    for (String key : keys) {
                        String name = "beyondthecosmos.configuration." + key;
                        require(I18n.exists(name), "The config screen must name the setting " + key);
                        require(I18n.exists(name + ".tooltip"), "The config screen must explain the setting " + key + " (" + name + ".tooltip)");
                        int wide = game.font.width(Component.translatable(name));
                        require(wide <= 150, "The setting " + key + "'s name must fit its label: " + wide + " pixels of 150");
                    }
                    for (var choice : CosmosConfig.RailsWarp.values()) require(!choice.getTranslatedName().getString().contains("configuration"), "Unnamed choice " + choice);
                    for (var choice : CosmosClientConfig.ShadowSharpness.values()) require(!choice.getTranslatedName().getString().contains("configuration"), "Unnamed choice " + choice);
                    for (var choice : CosmosClientConfig.FarGroundDetail.values()) require(!choice.getTranslatedName().getString().contains("configuration"), "Unnamed choice " + choice);
                    System.out.println("COSMOS_SMOKE: config: " + keys.size() + " settings and sections named, each with a tooltip");
                }
                if ("mars".equals(System.getProperty("beyondthecosmos.smoke.only")) && done()) { stage = 99; next(); break; }
                if ("venus".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 149; next(); }
                    break;
                }
                if ("venusclouds".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (!venusCloudsOnly && shaderPackRun != null && done()) { server(CosmosClientSmoke::venusPlainsByDay); venusCloudsOnly = true; ticks = 0; }
                    else if (venusCloudsOnly && ticks > 80 && ready(CelestialBodies.VENUS_DIMENSION) && (pending == null || pending.isDone())) { done(); stage = 155; ticks = 0; }
                    break;
                }
                if ("sky".equals(System.getProperty("beyondthecosmos.smoke.only")) && done()) { server(player -> {}); stage = 25; ticks = 0; break; }
                if ("mercury".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 159; next(); }
                    break;
                }
                if ("airless".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 170; ticks = 0; }
                    break;
                }
                if ("aurora".equals(System.getProperty("beyondthecosmos.smoke.only")) && done()) { server(player -> {}); stage = 110; ticks = 0; break; }
                if ("night".equals(System.getProperty("beyondthecosmos.smoke.only")) && done()) { stage = 130; ticks = 0; nightShot = 0; break; }
                if ("worlds".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 144; ticks = 0; }
                    break;
                }
                if ("map".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 180; ticks = 0; }
                    break;
                }
                if ("hyperdrive".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 190; ticks = 0; }
                    break;
                }
                if (List.of("orbit", "orbit-quick").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 195; ticks = 0; }
                    break;
                }
                if ("arrival".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 197; ticks = 0; }
                    break;
                }
                if ("rocket".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 198; ticks = 0; }
                    break;
                }
                if (List.of("craftcross", "craftcross-seated").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 201; ticks = 0; }
                    break;
                }
                if (List.of("craftspeed", "craftspeed-seated", "craftspeed-fast", "craftspeed-far", "craftspeed-long", "craftspeed-panel")
                        .contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 202; ticks = 0; }
                    break;
                }
                if (List.of("earthflight", "earthflight-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 303; ticks = 0; }
                    break;
                }
                if (List.of("dismount", "dismount-cabin", "dismount-suit", "dismount-air", "dismount-turned").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 301; ticks = 0; }
                    break;
                }
                if (List.of("gravity", "gravity-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 302; ticks = 0; }
                    break;
                }
                if (List.of("craftland", "craftland-round", "craftland-earth-round", "craftland-fast-round", "craftland-rails-round", "craftland-high-round", "craftland-icy", "craftland-icy-round", "craftland-icydeep", "craftland-icydeep-round", "craftland-moonworlds", "craftland-moonworlds-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 203; ticks = 0; }
                    break;
                }
                if ("rescale-round".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 216; ticks = 0; }
                    break;
                }
                if ("nodes-round".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 217; ticks = 0; }
                    break;
                }
                if (List.of("reentry", "reentry-round", "reentry-steep-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 218; ticks = 0; }
                    break;
                }
                if (List.of("parachute", "parachute-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 219; ticks = 0; }
                    break;
                }
                if (List.of("shift-round", "shift-hover-round", "shift-fast-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 220; ticks = 0; }
                    break;
                }
                if (List.of("deep", "deep-fast", "deep-slant", "deep-round", "planet", "planet-fast", "planet-slip", "planet-deck", "planet-deck-venus", "planet-deck-mercury", "planet-deck-dione", "planet-deck-titan", "planet-deck-rhea", "planet-deck-iapetus", "planet-deck-io", "planet-deck-ganymede").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 221; ticks = 0; }
                    break;
                }
                if (List.of("warp", "warp-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 222; ticks = 0; }
                    break;
                }
                if (List.of("rails", "rails-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 223; ticks = 0; }
                    break;
                }
                if (List.of("railsorbit", "railsorbit-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 224; ticks = 0; }
                    break;
                }
                if ("calm-round".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 227; ticks = 0; }
                    break;
                }
                if (List.of("plan-round", "planfly-round", "planmoon-round", "planmoonfly-round", "planjupiter-round", "planjupiterfly-round",
                        "planceres-round", "planceresfly-round", "planrock-round", "planrockfly-round", "plansaturn-round", "plansaturnfly-round",
                        "plantitan-round", "plantitanfly-round", "plandionefly-round", "plantitandown-round", "plantitandownfly-round",
                        "planganymede-round", "planganymedefly-round", "planiofly-round", "planganymededown-round", "planganymededownfly-round",
                        "planwormhole-round", "planwormholefly-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 228; ticks = 0; }
                    break;
                }
                if (List.of("jmoons", "jmoons-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 245; ticks = 0; }
                    break;
                }
                if (List.of("jupiter", "jupiter-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 229; ticks = 0; }
                    break;
                }
                if (List.of("cosmoscmd", "cosmoscmd-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 230; ticks = 0; }
                    break;
                }
                if (List.of("suit", "suit-round", "suitclip").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 240; ticks = 0; }
                    break;
                }
                if (List.of("ores", "ores-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 250; ticks = 0; }
                    break;
                }
                if (List.of("spacelight", "spacelight-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 242; ticks = 0; }
                    break;
                }
                if (List.of("eclipse", "eclipse-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 244; ticks = 0; }
                    break;
                }
                if (List.of("rooms", "rooms-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 241; ticks = 0; }
                    break;
                }
                if (List.of("power", "power-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 243; ticks = 0; }
                    break;
                }
                if (List.of("belt", "belt-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 231; ticks = 0; }
                    break;
                }
                if (List.of("saturn", "saturn-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 232; ticks = 0; }
                    break;
                }
                if (List.of("moons", "moons-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 233; ticks = 0; }
                    break;
                }
                if (List.of("icymoons", "icymoons-round", "jmoonworlds", "jmoonworlds-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 234; ticks = 0; }
                    break;
                }
                if (List.of("farground", "farground-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 238; ticks = 0; }
                    break;
                }
                if (List.of("titan", "titan-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 237; ticks = 0; }
                    break;
                }
                if (List.of("gargantua", "gargantua-round", "throatclip", "throatclip-round", "gargantuarim", "gargantuarim-round",
                        "pantagruelwave", "pantagruelwave-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 248; ticks = 0; }
                    break;
                }
                if (List.of("gargantuafall", "gargantuafall-round", "fallclip", "fallclip-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 249; ticks = 0; }
                    break;
                }
                if (List.of("gargantuaroll", "gargantuaroll-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 247; ticks = 0; }
                    break;
                }
                if (List.of("gargantuaspeed", "gargantuaspeed-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 252; ticks = 0; }
                    break;
                }
                if (List.of("wormholespeed", "wormholespeed-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 253; ticks = 0; }
                    break;
                }
                if (List.of("overhang", "overhang-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 262; ticks = 0; }
                    break;
                }
                if (List.of("bobwatch", "bobwatch-round", "bobwatch-high", "bobwatch-high-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 257; ticks = 0; }
                    break;
                }
                if (List.of("pacewatch", "pacewatch-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 256; ticks = 0; }
                    break;
                }
                if (List.of("floatland", "floatland-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 264; ticks = 0; }
                    break;
                }
                if (List.of("wormholering", "wormholering-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 246; ticks = 0; }
                    break;
                }
                if (List.of("icysights", "icysights-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 235; ticks = 0; }
                    break;
                }
                if ("mapwarp-round".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 226; ticks = 0; }
                    break;
                }
                if ("railsalone-round".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 225; ticks = 0; }
                    break;
                }
                if (List.of("orbitmap", "orbitmap-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 205; ticks = 0; }
                    break;
                }
                if (List.of("orbitground", "orbitground-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 236; ticks = 0; }
                    break;
                }
                if ("engine".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 199; ticks = 0; }
                    break;
                }
                if (List.of("crossing", "crossing-round", "fall").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 196; ticks = 0; }
                    break;
                }
                if ("config".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 270; ticks = 0; }
                    break;
                }
                if ("workbench".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 271; ticks = 0; }
                    break;
                }
                if ("coupling".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 272; ticks = 0; }
                    break;
                }
                if ("fuel".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 290; ticks = 0; }
                    break;
                }
                if (List.of("orbitflight", "orbitflight-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 300; ticks = 0; }
                    break;
                }
                if ("homecoming-round".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 310; ticks = 0; }
                    break;
                }
                if ("quitaboard-round".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 311; ticks = 0; }
                    break;
                }
                if ("cabineyes-round".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 312; ticks = 0; }
                    break;
                }
                if (List.of("walls", "walls-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 313; ticks = 0; }
                    break;
                }
                if (List.of("hull", "hull-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 314; ticks = 0; }
                    break;
                }
                if (List.of("lookdown", "lookdown-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 315; ticks = 0; }
                    break;
                }
                if (List.of("falseplace", "falseplace-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 318; ticks = 0; }
                    break;
                }
                if (List.of("ringflight", "ringflight-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 317; ticks = 0; }
                    break;
                }
                if (List.of("launchsmoke", "launchsmoke-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 305; ticks = 0; }
                    break;
                }
                if ("legs".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 280; ticks = 0; }
                    break;
                }
                if (List.of("voxel-round", "voxelmars-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 260; ticks = 0; }
                    break;
                }
                if ("realistic".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 204; ticks = 0; }
                    break;
                }
                if (List.of("showcase", "showcase-realistic").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 306; ticks = 0; }
                    break;
                }
                if (List.of("skysame", "skysame-round").contains(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 259; ticks = 0; }
                    break;
                }
                if ("bench".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                    if (shaderPackRun != null && done()) { stage = 147; ticks = 0; benchWorld = 0; }
                    break;
                }
                if (done()) {
                    if ("movement".equals(System.getProperty("beyondthecosmos.smoke.only"))) {
                        server(player -> SpaceTravel.launch(player, CelestialBodies.EARTH));
                        stage = 29;
                    }
                    if ("spacecraft".equals(System.getProperty("beyondthecosmos.smoke.only"))) stage = 33;
                    if ("turbo".equals(System.getProperty("beyondthecosmos.smoke.only"))) stage = 69;
                    if (List.of("moon", "moon-textures").contains(System.getProperty("beyondthecosmos.smoke.only"))) stage = 79;
                    if (System.getProperty("beyondthecosmos.smoke.only", "").startsWith("smooth")) stage = 89;
                    if (System.getProperty("beyondthecosmos.smoke.only", "").isEmpty()) { stage = 307; ticks = 0; break; }
                    next();
                }
            }
            case 3 -> {
                if (ticks == 35) capture("00-earth-before-launch.png");
                if (ticks == 41) {
                    server(player -> {
                        Vec3 position = new Vec3(4200, CosmosConfig.EARTH_EXIT_Y.get() - 1, -1300);
                        Vec3 aim = surfaceSun(player,position);
                        look(player, position, position.add(aim.scale(100)));
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 65) server(player -> look(player, player.position(), player.position().add(0,-100,0)));
                if (ticks == 75) capture("15-terrain-before.png");
                if (ticks == 82) server(player -> {
                    Vec3 aim = surfaceSun(player,player.position());
                    look(player, player.position(), player.position().add(aim.scale(100)));
                });
                if (ticks == 90) {
                    require(SurfaceTerrainBridge.hasTerrain(CelestialBodies.EARTH), "No live Earth terrain mesh was prepared before departure.");
                    capture("13-boundary-before.png");
                }
                if (ticks > 100 && (ticks > 400 || chunksAround(game.player.blockPosition(), 8))) {
                    game.options.keyJump.setDown(true);
                    next();
                }
            }
            case 4 -> {
                if (pending != null && pending.isDone()) done();
                if (ready(CelestialBodies.SPACE)) {
                    departureReadyTicks++;
                    if (departureReadyTicks == 8) {
                        require(SurfaceTerrainBridge.renderedFrames > 0, "The real terrain mesh was not rendered in space.");
                        require(CosmosTravelView.renderedCrossings > 0, "The handoff never kept a view (the new world at once, or the stand-in).");
                        int covered = SurfaceTerrainBridge.columnsNear(CelestialBodies.EARTH, 128);
                        System.out.println("COSMOS_SMOKE: departure terrain columns within 128 blocks: " + covered);
                        require(covered > 0.85 * Math.PI * 128 * 128, "Full-resolution terrain did not cover the loaded area at takeoff.");
                        require(CosmosTravelView.inputPreservedTransitions > 0, "The handoff did not preserve held flight input.");
                        capture("14-boundary-after.png");
                    }
                    if (departureReadyTicks == 14) server(player -> {
                        Vec3 direction = CelestialBodies.EARTH.frameAt(4200,-1300,player.level().getGameTime()).toSpace(new Vec3(0,-100,0.001));
                        look(player,player.position(),player.position().add(direction));
                    });
                    if (departureReadyTicks == 30) capture("16-terrain-after.png");
                    if (departureReadyTicks < 40) break;
                    game.options.keyJump.setDown(false);
                    if (departureReadyTicks < 55) break;
                    server(player -> {
                        require(player.getAttributeValue(Attributes.GRAVITY) == 0, "Player space gravity was not zero.");
                        float flying = player.getAbilities().getFlyingSpeed();
                        long flyingAt = player.level().getGameTime();
                        float wanted = SpaceEnvironment.flightSpeedAt(player.position(), flyingAt, 0.05f);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: flight speed over Earth's crossing %.6f, for where the player is %.6f (from their true place %.6f); moving %s",
                                flying, wanted, SpaceEnvironment.flightSpeedAt(truly(player.position(), flyingAt), flyingAt, 0.05f), player.getDeltaMovement()));
                        Vec3 trueAt = truly(player.position(), flyingAt), up = CelestialBodies.EARTH.upAt(trueAt, flyingAt);
                        float higher = SpaceEnvironment.flightSpeedAt(trueAt.add(up.scale(0.05)), flyingAt, 0.05f),
                                lower = SpaceEnvironment.flightSpeedAt(trueAt.subtract(up.scale(0.05)), flyingAt, 0.05f);
                        require(flying >= Math.min(higher, lower) - 1.0E-5 && flying <= Math.max(higher, lower) + 1.0E-5,
                                "Scaled near-surface flight speed did not activate: " + flying + " against " + wanted + " (" + Math.min(higher, lower) + " to " + Math.max(higher, lower) + " within 0.05 blocks)");
                        require(Math.abs(SpaceTravel.data(player).getDouble("earthAnchorX") - 4200) < 0.001, "Launch anchor was lost.");
                        look(player, new Vec3(-2300, 1500, -1100).scale(GROWN), CelestialBodies.EARTH.center(player.level().getGameTime()));
                    });
                    next();
                }
            }
            case 5 -> { if (done()) next(); }
            case 6 -> {
                if (ticks == 60) {
                    require(capturedCrossings >= 1, "Earth departure never rendered the outgoing world during loading.");
                    require(Math.abs(game.player.getAbilities().getFlyingSpeed()-CosmosConfig.SPACE_FLIGHT_SPEED.get()) < 1.0E-5, "Full orbital flight speed did not activate away from the surface.");
                    require(game.player.getLookAngle().normalize().dot(CelestialBodies.EARTH.center(game.level.getGameTime()).subtract(game.player.position()).normalize()) > 0.9999,
                            "Earth screenshot camera is not aimed at Earth.");
                    capture("01-earth-from-space.png");
                    earthShotTime = game.level.getGameTime();
                    earthShotEquator = CelestialBodies.EARTH.toSpaceDirection(new Vec3(1, 0, 0), earthShotTime);
                    server(player -> player.getServer().overworld().setDayTime(player.getServer().overworld().getDayTime() + 1000));
                }
                if (ticks == 460) {
                    require(earthShotEquator.dot(CelestialBodies.EARTH.toSpaceDirection(new Vec3(1, 0, 0), game.level.getGameTime())) < 0.997,
                            "Earth did not turn with the day clock while the camera stayed still.");
                    capture("01b-earth-after-rotation.png");
                }
                if (ticks > 465) {
                    server(player -> {
                        Vec3 moon = CelestialBodies.MOON.center(player.level().getGameTime()), out = moon.normalize();
                        Vec3 side = out.cross(new Vec3(0, 1, 0)).normalize();
                        look(player, out.scale(-3400 * GROWN).add(side.scale(1500 * GROWN)).add(0, 1300 * GROWN, 0), moon.scale(0.3));
                    });
                    next();
                }
            }
            case 7 -> { if (done()) next(); }
            case 8 -> {
                if (ticks == 45) capture("02-earth-moon-system.png");
                if (ticks > 50) {
                    server(player -> {
                        Vec3 center = CelestialBodies.MOON.center(player.level().getGameTime());
                        look(player, center.add(0, 650 * GROWN, 350 * GROWN), center);
                    });
                    next();
                }
            }
            case 9 -> { if (done()) next(); }
            case 10 -> {
                if (ticks == 40) server(player -> look(player, player.position(), CelestialBodies.MOON.center(player.level().getGameTime() + 5)));
                if (ticks == 45) {
                    require(game.player.getLookAngle().normalize().dot(CelestialBodies.MOON.center(game.level.getGameTime()).subtract(game.player.position()).normalize()) > 0.998,
                            "Moon screenshot camera is not aimed at Moon.");
                    capture("03-approaching-the-moon.png");
                    moonShotTime = game.level.getGameTime();
                }
                if (ticks == 445) {
                    require(CelestialBodies.MOON.center(moonShotTime).distanceTo(CelestialBodies.MOON.center(game.level.getGameTime())) > 90,
                            "Moon did not advance along its slow orbit while the camera stayed still.");
                    double now = game.level.getGameTime();
                    Vec3 toEarth = CelestialBodies.MOON.toBodyDirection(CelestialBodies.EARTH.center(now).subtract(CelestialBodies.MOON.center(now)), now).normalize();
                    require(toEarth.x < -0.98, "The tidally locked Moon must keep its near side toward Earth: " + toEarth);
                    capture("03b-moon-after-orbit.png");
                }
                if (ticks == 451) {
                    server(player -> {
                        Vec3 center = CelestialBodies.MOON.center(player.level().getGameTime());
                        look(player,center.add(0,CelestialBodies.MOON.halfSize()+CelestialBodies.MOON.entryClearance()+40,0),center);
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks >= 1000 && ticks % 200 == 0 && !SurfaceTerrainBridge.hasTerrain(CelestialBodies.MOON)) {
                    double time = game.level.getGameTime();
                    System.out.println("COSMOS_SMOKE: still waiting for the Moon's terrain tiles, tick " + ticks + ": player " + game.player.position()
                            + ", above the Moon by " + CelestialBodies.MOON.distanceToSurface(game.player.position(), time) + ", the point below "
                            + CelestialBodies.MOON.surfacePosition(game.player.position(), 0, 0, time));
                }
                if (ticks > 650 && SurfaceTerrainBridge.hasTerrain(CelestialBodies.MOON)) {
                    Vec3 previewAnchor = SurfaceTerrainBridge.surfaceAnchor(CelestialBodies.MOON);
                    server(player -> {
                        Vec3 center = CelestialBodies.MOON.center(player.level().getGameTime());
                        long time = player.level().getGameTime();
                        var frame = CelestialBodies.MOON.frameAt(previewAnchor.x,previewAnchor.z,time);
                        var position = CelestialBodies.MOON.surfacePoint(previewAnchor.x,previewAnchor.z,time)
                                .add(frame.up().scale(CelestialBodies.MOON.entryClearance()-0.1));
                        look(player, position, center);
                        player.setDeltaMovement(0, -0.2, 0);
                    });
                    next();
                }
            }
            case 11 -> { if (done()) next(); }
            case 12 -> {
                require(ticks < 1200, "The player never came down onto the Moon: in " + game.level.dimension().location() + " at " + game.player.position());
                if (ready(CelestialBodies.MOON_DIMENSION)) {
                    server(player -> {
                        require(Math.abs(player.getAttributeValue(Attributes.GRAVITY) - 0.08 / 6) < 1.0E-6, "Player lunar gravity is incorrect.");
                        require(Math.abs(player.getAbilities().getFlyingSpeed() - 0.05) < 1.0E-5, "Space flight speed leaked onto Moon.");
                        int x = -1800, z = 96;
                        player.serverLevel().getChunk(x >> 4, z >> 4);
                        int y = player.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                        require(MoonGameTests.lunar(player.serverLevel().getBlockState(new BlockPos(x, y - 1, z))), "Moon surface did not generate the Moon's own ground.");
                        look(player, new Vec3(x + 0.5, y + 5, z + 0.5), new Vec3(x - 100, y + 15, z));
                        player.serverLevel().setBlock(MARKER, CosmosContent.MOON_STONE.get().defaultBlockState(), 3);
                    });
                    next();
                }
            }
            case 13 -> { if (done()) next(); }
            case 14 -> {
                if (ticks == 80) {
                    require(capturedCrossings >= 2, "Moon arrival did not preserve the outgoing view.");
                    require(ready(CelestialBodies.MOON_DIMENSION), "Lunar landing bounced back into space.");
                    var stone = game.getItemRenderer().getModel(new ItemStack(CosmosContent.MOON_STONE_ITEM.get()), game.level, game.player, 0);
                    var dust = game.getItemRenderer().getModel(new ItemStack(CosmosContent.MOON_REGOLITH_ITEM.get()), game.level, game.player, 0);
                    require(stone != game.getModelManager().getMissingModel() && dust != game.getModelManager().getMissingModel(), "Missing lunar inventory models.");
                    capture("04-moon-surface.png");
                }
                if (ticks == 60) server(player -> {
                    Vec3 eye = new Vec3(CelestialBodies.MOON_NEAR_SIDE_X + 0.5, CosmosConfig.MOON_EXIT_Y.get() - 40, 0.5);
                    var level = player.serverLevel();
                    double time = level.getGameTime();
                    Vec3 earth = CelestialBodies.EARTH.center(time).subtract(CelestialBodies.MOON.spacePosition(eye, time));
                    Vec3 up = CelestialBodies.MOON.frameAt(eye.x, eye.z, time).toSurface(earth.normalize());
                    require(up.y > 0.85, "Earth must stand high over the Moon's near side: " + up);
                    look(player, eye, eye.add(up.scale(100)));
                });
                if (ticks == 75) capture("04b-earth-from-moon.png");
                if (ticks == 86) server(player -> {
                    Vec3 eye = new Vec3(CelestialBodies.MOON_NEAR_SIDE_X + 0.5, CosmosConfig.MOON_EXIT_Y.get() - 40, 0.5);
                    long time = player.getServer().overworld().getGameTime();
                    double lowest = 2, highest = -2;
                    for (long shift = 0; shift < CelestialBodies.moonMonth(); shift += 500) {
                        double up = moonSunHeight(eye, time, shift);
                        if (up < lowest) { lowest = up; moonNight = shift; }
                        if (up > highest) { highest = up; moonDay = shift; }
                    }
                    System.out.println("COSMOS_SMOKE: lunar night with the Moon moved on " + moonNight + " ticks (sun " + lowest + "), day at "
                            + moonDay + " (sun " + highest + ")");
                    CelestialBodies.moonClockShift = moonNight;
                    look(player, eye, eye.add(100, -60, 30));
                });
                if (ticks == 86) { moonNightAt = 0; moonDayAt = 0; }
                if (ticks >= 145 && moonNightAt == 0) {
                    moonNightAt = ticks;
                    moonNightLight = MoonDimensionEffects.daylight(game.level, 0);
                    capture("04c-moon-night.png");
                }
                if (moonNightAt > 0 && ticks == moonNightAt + 1) CelestialBodies.moonClockShift = moonDay;
                if (moonNightAt > 0 && moonDayAt == 0 && ticks >= moonNightAt + 20) {
                    moonDayAt = ticks;
                    float dayLight = MoonDimensionEffects.daylight(game.level, 0);
                    System.out.println("COSMOS_SMOKE: moon daylight night " + moonNightLight + ", day " + dayLight);
                    require(moonNightLight < 0.2f && dayLight > 0.9f, "Moon daylight must follow the Sun: night " + moonNightLight + ", day " + dayLight);
                    capture("04d-moon-day.png");
                }
                if (moonDayAt > 0 && ticks >= moonDayAt + 6 && ticks <= moonDayAt + 14) earthWeatherCheck(game, "the Moon", ticks - moonDayAt - 6);
                if (moonDayAt > 0 && ticks == moonDayAt + 15) CelestialBodies.moonClockShift = 0;
                if (moonDayAt > 0 && ticks > moonDayAt + 18) {
                    server(player -> look(player, new Vec3(player.getX(), CosmosConfig.MOON_EXIT_Y.get() + 1, player.getZ()),
                            new Vec3(player.getX(), CosmosConfig.MOON_EXIT_Y.get() + 100, player.getZ())));
                    next();
                }
                require(ticks < 700, "The client never saw the Moon's night and day times");
            }
            case 15 -> { if (done()) next(); }
            case 16 -> {
                if (ready(CelestialBodies.SPACE)) {
                    game.options.keyJump.setDown(false);
                    server(player -> {
                        require(player.getAttributeValue(Attributes.GRAVITY) == 0, "Moon departure did not restore zero gravity.");
                        var motion = new Vec3(0.3, -0.2, 0.15);
                        long time = player.level().getGameTime();
                        var normal = CelestialBodies.EARTH.frameAt(4200, -1300, time).up();
                        look(player, CelestialBodies.EARTH.surfacePoint(4200, -1300, time).add(normal.scale(CelestialBodies.EARTH.entryClearance() + 72 * CelestialBody.ROUND_SIZE)), Vec3.ZERO);
                        player.setDeltaMovement(motion);
                        var expected = CelestialBodies.EARTH.motionToSurface(motion, player.position(), CelestialBodies.EARTH.frameAt(4200, -1300, time), time);
                        SpaceTravel.land(player, CelestialBodies.EARTH);
                        require(player.getDeltaMovement().distanceTo(expected) < 1.0E-6, "ServerPlayer momentum was lost.");
                        var lookBefore = player.getLookAngle();
                        SpaceTravel.launch(player, CelestialBodies.EARTH);
                        require(player.getLookAngle().dot(CelestialBodies.EARTH.frameAt(4200, -1300, time).toSpace(lookBefore)) > 0.9999, "ServerPlayer camera direction was lost.");
                        look(player, CelestialBodies.EARTH.surfacePoint(4200, -1300, time).add(normal.scale(CelestialBodies.EARTH.entryClearance() + 32 * CelestialBody.ROUND_SIZE)), Vec3.ZERO);
                    });
                    next();
                }
            }
            case 17 -> { if (done()) next(); }
            case 18 -> {
                if (ticks > 55 && ready(CelestialBodies.SPACE)) {
                    server(player -> {
                        long time = player.level().getGameTime();
                        var normal = CelestialBodies.EARTH.frameAt(4200, -1300, time).up();
                        look(player, CelestialBodies.EARTH.surfacePoint(4200, -1300, time).add(normal.scale(CelestialBodies.EARTH.entryClearance() - 0.1)), Vec3.ZERO);
                        player.setDeltaMovement(normal.scale(-0.2));
                    });
                    next();
                }
            }
            case 19 -> { if (done()) next(); }
            case 20 -> {
                if (ready(Level.OVERWORLD)) {
                    server(player -> {
                        require(Math.abs(player.getX() - 4200) < 8 && Math.abs(player.getZ() + 1300) < 8, "Earth return missed the original launch area while the cube rotated.");
                        require(Math.abs(player.getAttributeValue(Attributes.GRAVITY) - 0.08) < 1.0E-6, "Earth gravity did not restore.");
                        require(Math.abs(player.getAbilities().getFlyingSpeed() - 0.05) < 1.0E-5, "Creative flight speed did not restore.");
                        require(!SpaceTravel.data(player).contains("originalFlyingSpeed"), "Temporary space state was not cleaned up.");
                        look(player, player.position(), player.position().add(0, -60, 100));
                    });
                    next();
                }
            }
            case 21 -> { if (done()) next(); }
            case 22 -> {
                if (ticks == 60) {
                    require(ready(Level.OVERWORLD), "Earth re-entry bounced back into space.");
                    require(CosmosTravelView.renderedCrossings >= 4, "Not all four dimension crossings kept a rendered view.");
                    capture("05-return-to-earth.png");
                }
                if (ticks > 70 && CAPTURES.get() >= 12) {
                    game.level.disconnect();
                    game.disconnect(new TitleScreen());
                    next();
                }
            }
            case 23 -> {
                if (game.screen instanceof TitleScreen && game.getOverlay() == null && ticks > 20) {
                    game.createWorldOpenFlows().openWorld(WORLD, () -> game.setScreen(new TitleScreen()));
                    next();
                }
            }
            case 24 -> {
                if (ready(Level.OVERWORLD)) {
                    require(!CosmosTravelView.hasView(), "A previous world's travel image leaked across disconnect/reload.");
                    server(player -> {
                        require(Math.abs(SpaceTravel.data(player).getDouble("earthAnchorX") - 4200) < 0.01, "Launch anchor did not survive world reload.");
                        var moon = player.getServer().getLevel(CelestialBodies.MOON_DIMENSION);
                        require(moon.getBlockState(MARKER).is(CosmosContent.MOON_STONE.get()), "Lunar block did not survive world reload.");
                    });
                    next();
                }
            }
            case 25 -> {
                if (done()) {
                    verifySharedSky();
                    shots = List.of(
                            new Shot("07-earth-sky-sun.png", player -> {
                                long time = bestDayTime(t -> { Vec3 sun = sky(player, t, null);
                                    return -Math.abs(sun.y - 0.45) - (sun.x > 0 ? 0 : 10); });
                                skyShot(player, time, surfaceEye(player), sky(player, time, null));
                            }),
                            new Shot("07b-earth-sky-sunset.png", player -> {
                                long time = bestDayTime(t -> { Vec3 sun = sky(player, t, null);
                                    return -Math.abs(sun.y - 0.06) - (sun.x < 0 ? 0 : 10); });
                                Vec3 sun = sky(player, time, null);
                                skyShot(player, time, surfaceEye(player), new Vec3(sun.x, 0, sun.z).normalize().add(0, 0.12, 0));
                            }),
                            new Shot("08-earth-sky-moon-night.png", player -> {
                                long time = bestDayTime(t -> sky(player, t, null).y < -0.25 ? sky(player, t, moonFromEarth(player, t)).y : -10);
                                skyShot(player, time, surfaceEye(player), sky(player, time, moonFromEarth(player, time)));
                            }),
                            new Shot("08b-earth-sky-moon-day.png", player -> {
                                long time = bestDayTime(t -> sky(player, t, null).y > 0.35 ? sky(player, t, moonFromEarth(player, t)).y : -10);
                                skyShot(player, time, surfaceEye(player), sky(player, time, moonFromEarth(player, time)));
                            }),
                            new Shot("09a-ascent-y300.png", player -> ascentShot(player, 300)),
                            new Shot("09b-ascent-y900.png", player -> ascentShot(player, 900)),
                            new Shot("09c-ascent-near-space.png", player -> ascentShot(player, CosmosConfig.EARTH_EXIT_Y.get() - 15)));
                    if (ShaderPacks.inUse()) {
                        var withPack = new ArrayList<>(shots);
                        withPack.add(1, new Shot("07p-earth-sun-under-pack.png", player -> {
                            long time = 2500;
                            Vec3 sun = PackSky.packSun(player.level().dimensionType().timeOfDay(time));
                            skyShot(player, time, surfaceEye(player), sun);
                        }));
                        shots = withPack;
                    }
                    shotIndex = 0;
                    next();
                }
            }
            case 26 -> {
                if (runShots()) {
                    if ("sky".equals(System.getProperty("beyondthecosmos.smoke.only"))) { stage = 120; ticks = 0; } else next();
                }
            }
            case 120 -> {
                if (ticks == 1) {
                    if (ShaderPacks.inUse())
                        require(PackSky.packSunHidden() && (PackSky.sunsDrawn() > 0
                                        || editionDrew()),
                                "Under a shader pack the cube Sun must be drawn over Earth's sky, with the pack's own flat sun hidden");
                    server(player -> {
                        var mars = player.getServer().getLevel(CelestialBodies.MARS_DIMENSION);
                        Vec3 at = MarsGameTests.surfaceAt(42, 118);
                        mars.getChunk(BlockPos.containing(at));
                        int ground = mars.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                        player.teleportTo(mars, at.x, ground + 20, at.z, 0, 0);
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks > 40 && ready(CelestialBodies.MARS_DIMENSION)) { stage = 102; ticks = 0; }
                require(ticks < 1200, "Never reached Mars for its sky");
            }
            case 121 -> {
                if (ticks == 1) server(player -> player.getServer().overworld().setDayTime(marsDay));
                if (pending != null && pending.isDone()) done();
                if (ticks == 30) {
                    Vec3 sun = ShaderPacks.inUse()
                            ? PackSky.packSun(game.level.getTimeOfDay(0)) : new Vec3(0.3, 0.6, 0.2);
                    server(player -> look(player, player.position(), player.position().add(sun.scale(100))));
                }
                if (ticks == 70) {
                    if (ShaderPacks.inUse())
                        require((PackSky.marsSkiesTinted() > 0 || editionDrew())
                                        && PackSky.packSunHidden(),
                                "Under a shader pack Mars's sky must be tinted to Mars's colours, with the pack's flat sun hidden");
                    capture("65-mars-sun-under-pack.png");
                }
                if (ticks > 80 && queuedCapture == null) {
                    server(player -> player.getServer().overworld().setDayTime(marsClockBefore));
                    stage = 125; ticks = 0;
                }
            }
            case 122 -> {
                if (ticks == 1) server(player -> {
                    var moon = player.getServer().getLevel(CelestialBodies.MOON_DIMENSION);
                    int x = (int) CelestialBodies.MOON_NEAR_SIDE_X + 40, z = 24;
                    moon.getChunk(x >> 4, z >> 4);
                    int ground = moon.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    player.teleportTo(moon, x + 0.5, ground + 4, z + 0.5, 0, 0);
                    player.getAbilities().flying = true; player.onUpdateAbilities();
                });
                if (pending != null && pending.isDone()) done();
                if (ticks > 60 && ready(CelestialBodies.MOON_DIMENSION)) { stage = 123; ticks = 0; }
                require(ticks < 1200, "Never reached the Moon for its sky under the pack");
            }
            case 123 -> {
                if (ticks == 1) {
                    editionLayers = PackSkyLayer.layersDrawn();
                    editionReads = PackSkyLayer.packReads();
                    server(player -> {
                        long time = player.getServer().overworld().getGameTime() + 20;
                        Vec3 eye = player.getEyePosition();
                        moonDay = moonShiftFor(eye, time, 0.35);
                        moonNight = moonShiftFor(eye, time, -1);
                        CelestialBodies.moonClockShift = moonDay;
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 30) {
                    Vec3 sun = PackSky.packSun(game.level.getTimeOfDay(0));
                    server(player -> look(player, player.position(), player.position().add(sun.x * 100, sun.y * 100 - 12, sun.z * 100)));
                }
                if (ticks == 70) {
                    require(ShaderPacks.inUse(), "A Beyond the Cosmos edition must stay on on the Moon");
                    require(PackSkyLayer.layersDrawn() > editionLayers
                                    && PackSkyLayer.packReads() > editionReads,
                            "On the Moon the edition must draw the mod's sky from its texture");
                    float moonLight = MoonDimensionEffects.daylight(game.level, 0);
                    System.out.println("COSMOS_SMOKE: Moon under the edition: daylight " + moonLight + ", time of day " + game.level.getTimeOfDay(0)
                            + ", sky layer drawn " + (PackSkyLayer.layersDrawn() - editionLayers) + " frames");
                    capture("66-moon-day-under-pack.png");
                }
                if (ticks == 76) server(player -> {
                    Vec3 eye = player.getEyePosition();
                    double time = player.level().getGameTime();
                    Vec3 earth = CelestialBodies.EARTH.center(time).subtract(CelestialBodies.MOON.spacePosition(eye, time));
                    Vec3 up = CelestialBodies.MOON.frameAt(eye.x, eye.z, time).toSurface(earth.normalize());
                    look(player, player.position(), player.position().add(up.x * 100, up.y * 100 - 30, up.z * 100));
                });
                if (ticks == 110) capture("66b-earth-from-moon-under-pack.png");
                if (ticks == 116) server(player -> {
                    CelestialBodies.moonClockShift = moonNight;
                    look(player, player.position(), player.position().add(100, -25, 30));
                });
                if (ticks == 160) capture("67-moon-night-under-pack.png");
                if (ticks == 166) server(player -> {
                    CelestialBodies.moonClockShift = 0;
                    var space = player.getServer().getLevel(CelestialBodies.SPACE);
                    long time = player.level().getGameTime();
                    var normal = CelestialBodies.EARTH.frameAt(4200, -1300, time).up();
                    Vec3 eye = CelestialBodies.EARTH.surfacePoint(4200, -1300, time).add(normal.scale(CelestialBodies.EARTH.entryClearance() + 180 * CelestialBody.ROUND_SIZE));
                    player.teleportTo(space, eye.x, eye.y, eye.z, 0, 0);
                });
                if (ticks > 170 && ready(CelestialBodies.SPACE)) { stage = 124; ticks = 0; }
                require(ticks < 1400, "Never reached space under the pack");
            }
            case 124 -> {
                if (ticks == 20) {
                    Vec3 sun = PackSky.packSun(game.level.getTimeOfDay(0));
                    Vec3 level = new Vec3(sun.x, 0, sun.z).normalize();
                    server(player -> look(player, player.position(), player.position().add(level.x * 100, sun.y * 100 - 30, level.z * 100)));
                }
                if (ticks == 70) {
                    require(ShaderPacks.inUse(), "A Beyond the Cosmos edition must stay on in space");
                    System.out.println("COSMOS_SMOKE: space under the edition: time of day " + game.level.getTimeOfDay(0));
                    capture("68-space-under-pack.png");
                }
                if (ticks > 80 && queuedCapture == null) { stage = 40; ticks = 0; }
            }
            case 130 -> {
                liveControls = false;
                var body = NIGHT_BODIES.get(nightShot / NIGHT_VIEWS.length);
                int view = nightShot % NIGHT_VIEWS.length;
                if (ticks == 1 && game.level.dimension().equals(Level.OVERWORLD)
                        && (worldTicks < 70 || shaderPackRun == null || shaderPackRun && !shaderWorldChecked)) { ticks = 0; break; }
                if (ticks == 1 && view == 4 && (body != CelestialBodies.MOON || PackSkyLayer.edition())) {
                    ticks = 0;
                    if (++nightShot == NIGHT_BODIES.size() * NIGHT_VIEWS.length) stage = afterNight();
                    break;
                }
                if (ticks == 1) { nightReadyAt = 0; server(player -> nightView(player, body, view)); }
                if (pending != null && pending.isDone()) done();
                if (nightReadyAt == 0 && ticks > 5 && pending == null && ready(CelestialBodies.SPACE) && clientDayTimeNear(nightDayTime)) nightReadyAt = ticks;
                int since = nightReadyAt == 0 ? -1 : ticks - nightReadyAt;
                if (since == 30) server(player -> look(player, player.position(), body.center(player.level().getGameTime() + 12)));
                if (since == 40) { game.options.hideGui = true; nightHiddenAtFrame = framesDrawn; }
                if (since >= 44 && game.options.hideGui && framesDrawn > nightHiddenAtFrame + 1 && game.getMainRenderTarget().width >= 320) {
                    checkNightSide(game, body, view);
                    game.options.hideGui = false;
                }
                if (since > 46 && !game.options.hideGui && pending == null) {
                    ticks = 0;
                    if (++nightShot == NIGHT_BODIES.size() * NIGHT_VIEWS.length) stage = afterNight();
                }
                require(ticks < 1200, "The night-side view of " + body.id() + " (" + NIGHT_VIEWS[view] + ") never loaded");
            }
            case 27 -> {
                server(player -> {
                    Vec3 eye = new Vec3(4200.5, CosmosConfig.EARTH_EXIT_Y.get() + 1, -1300.5);
                    look(player, eye, eye.add(ascentAim(player)));
                    player.setDeltaMovement(0, 0.4, 0);
                });
                next();
            }
            case 28 -> {
                if (pending != null && pending.isDone()) done();
                if (pending == null && ready(CelestialBodies.SPACE)) {
                    shots = List.of(
                            new Shot("09d-space-after-launch.png", player -> {
                                double time = player.level().getGameTime();
                                Vec3 aim = CelestialBodies.EARTH.frameAt(4200, -1300, time).toSpace(ascentAim(player));
                                look(player, player.position(), player.position().add(aim.scale(100)));
                            }),
                            new Shot("09e-sun-farther-into-space.png", player -> {
                                Vec3 position = player.position().add(0,120,0);
                                look(player,position,position.add(player.getLookAngle().scale(100)));
                            }),
                            new Shot("10-sun-glow-space.png", player ->
                                    look(player, player.position(), CelestialBodies.sunPosition(player.level().getGameTime()))),
                            new Shot("11-earth-atmosphere-limb.png", player ->
                                    look(player, new Vec3(1800, 1650, 3300).scale(GROWN), CelestialBodies.EARTH.center(player.level().getGameTime()))),
                            new Shot("12-near-earth-corner.png", player -> {
                                double time = player.level().getGameTime();
                                double reach = CelestialBodies.EARTH.halfSize() + CelestialBodies.EARTH.entryClearance() + 1.2;
                                Vec3 eye = CelestialBodies.EARTH.center(time).add(
                                        CelestialBodies.EARTH.toSpaceDirection(new Vec3(reach, reach, reach), time));
                                look(player, eye, CelestialBodies.EARTH.center(time));
                            }));
                    shotIndex = 0;
                    next();
                }
            }
            case 29 -> { if (runShots()) next(); }
            case 30 -> {
                if (!ready(CelestialBodies.SPACE)) { ticks = 0; break; }
                if (ticks >= 25 && ticks <= 185 && ticks % 20 == 5) System.out.println("COSMOS_SMOKE: controls tick " + ticks + " delta=" + game.player.getDeltaMovement()
                        + " flight=" + SpaceCarry.velocity() + " flying=" + game.player.getAbilities().flying + " speed=" + game.player.getAbilities().getFlyingSpeed()
                        + " forward=" + game.player.input.forwardImpulse + " jump=" + game.player.input.jumping + " keyUp=" + game.options.keyUp.isDown()
                        + " pos=" + game.player.position());
                if (ticks == 1) server(player -> {
                    double time = player.level().getGameTime();
                    Vec3 eye = CelestialBodies.EARTH.launchPosition(4200, -1300, time);
                    look(player, eye, eye.add(CelestialBodies.EARTH.frameAt(4200, -1300, time).east().scale(100)));
                });
                if (pending != null && pending.isDone()) done();
                if (ticks == 25) {
                    liveControls = true; freeLook = true;
                    moveStart = game.player.position(); moveTime = game.level.getGameTime();
                    moveDirection = game.player.getLookAngle();
                    ownMotion = Vec3.ZERO;
                    game.options.keyUp.setDown(true);
                }
                if (ticks > 25 && ticks <= 65) ownMotion = ownMotion.add(SpaceCarry.velocity());
                if (ticks == 65) {
                    game.options.keyUp.setDown(false);
                    Vec3 from = CelestialBodies.EARTH.surfacePosition(moveStart, 4200, 0, moveTime);
                    Vec3 to = CelestialBodies.EARTH.surfacePosition(game.player.position(), 4200, 0, game.level.getGameTime());
                    System.out.println("COSMOS_SMOKE: forward flight moved " + to.subtract(from) + " surface blocks");
                    Vec3 moved = ownMotion.scale(CelestialBodies.EARTH.surfaceScale());
                    System.out.println("COSMOS_SMOKE: own flight " + moved + " surface blocks along look " + moveDirection);
                    require(moved.dot(moveDirection) > 8 && moved.dot(moveDirection) > 0.95 * moved.length(), "Holding forward in space did not fly forward along the view.");
                    heightStart = CelestialBodies.EARTH.distanceToSurface(game.player.position(), game.level.getGameTime());
                    game.options.keyJump.setDown(true);
                }
                if (ticks == 185) game.options.keyJump.setDown(false);
                if (ticks == 190) {
                    double height = CelestialBodies.EARTH.distanceToSurface(game.player.position(), game.level.getGameTime());
                    System.out.println("COSMOS_SMOKE: holding jump climbed " + (height - heightStart) + " space blocks, flight speed " + game.player.getAbilities().getFlyingSpeed());
                    require(height - heightStart > 0.5, "Holding jump in space did not climb away from the surface.");
                    require(game.player.getAbilities().getFlyingSpeed() >= Math.min(0.05 / CelestialBodies.EARTH.surfaceScale() * 3, CosmosConfig.SPACE_FLIGHT_SPEED.get() - 1.0E-6),
                            "Flight did not speed up while climbing away from Earth.");
                    liveControls = false; freeLook = false;
                    if ("movement".equals(System.getProperty("beyondthecosmos.smoke.only"))) stage = 32;
                    next();
                }
            }
            case 31 -> {
                if (ticks == 1) server(player -> coldLook(player, CosmosConfig.EARTH_EXIT_Y.get() + 150));
                if (ticks > 1 && game.level.dimension().equals(CelestialBodies.SPACE)) {
                    game.player.setPos(CelestialBodies.EARTH.spacePosition(new Vec3(COLD_X, CosmosConfig.EARTH_EXIT_Y.get() + 150, COLD_Z), game.level.getGameTime()));
                }
                if (pending != null && pending.isDone()) done();
                int covered = SurfaceTerrainBridge.columnsNear(CelestialBodies.EARTH, 96);
                boolean patch = CelestialBodies.EARTH.launchClearance() + 150 / CelestialBodies.EARTH.surfaceScale() < 180;
                if (ticks > 40 && (!patch || covered > 0.85 * Math.PI * 96 * 96) && arrivalTicks == 0) arrivalTicks = ticks;
                if (arrivalTicks > 0 && ticks == arrivalTicks + 25) {
                    Vec3 anchor = SurfaceTerrainBridge.surfaceAnchor(CelestialBodies.EARTH);
                    require(!patch || Math.abs(anchor.x - COLD_X) < 160 && Math.abs(anchor.z - COLD_Z) < 160, "Space-side terrain was not anchored over the cold arrival point.");
                    var face = CelestialBodies.EARTH.frameAt(COLD_X, COLD_Z, game.level.getGameTime()).up();
                    System.out.println("COSMOS_SMOKE: cold arrival tiles " + SurfaceTerrainBridge.tileCount(CelestialBodies.EARTH) + ", columns within 96: " + covered);
                    capture("17-cold-arrival-before.png");
                }
                if (arrivalTicks > 0 && ticks > arrivalTicks + 32 && queuedCapture == null) {
                    freeLook = true;
                    server(player -> {
                        double time = player.level().getGameTime();
                        Vec3 eye = coldLook(player, CelestialBodies.EARTH.surfaceAltitude(CelestialBodies.EARTH.entryClearance() - 0.05));
                        player.setDeltaMovement(CelestialBodies.EARTH.frameAt(COLD_X, COLD_Z, time).up().scale(-0.1)
                                .add(CelestialBodies.EARTH.pointVelocity(eye, time)));
                    });
                    arrivalTicks = 0;
                    next();
                }
                if (ticks % 100 == 0) System.out.println("COSMOS_SMOKE: waiting for cold tiles: " + SurfaceTerrainBridge.tileCount(CelestialBodies.EARTH) + " tiles, " + covered + " columns, anchor " + SurfaceTerrainBridge.surfaceAnchor(CelestialBodies.EARTH));
                require(ticks < 1200, "Server terrain tiles for the cold arrival never arrived.");
            }
            case 32 -> {
                if (pending != null && pending.isDone()) done();
                if (ready(Level.OVERWORLD)) {
                    arrivalTicks++;
                    if (!liveControls) game.player.setDeltaMovement(Vec3.ZERO);
                    if (arrivalTicks == 6) {
                        require(Math.abs(game.player.getX() - COLD_X) < 200 && Math.abs(game.player.getZ() - COLD_Z) < 200, "Cold arrival landed away from the previewed terrain.");
                        require(game.player.getXRot() > 45 && game.player.getXRot() < 85, "Cold arrival did not keep the downward camera direction.");
                        capture("18-cold-arrival-after.png");
                    }
                    if (arrivalTicks == 120) capture("18b-cold-arrival-settled.png");
                    if (arrivalTicks > 128 && queuedCapture == null) { freeLook = false; next(); }
                }
                require(ticks < 1200, "Cold arrival never reached the Overworld.");
            }
            case 33 -> {
                if (!shelvedTested()) { stage = 62; ticks = 0; deathAt = 0; respawnedAt = 0; break; }
                if ("movement".equals(System.getProperty("beyondthecosmos.smoke.only"))) stage = 39;
                next();
            }
            case 34 -> {
                if (ticks == 1) server(player -> {
                    var level = player.serverLevel();
                    require(level.dimension().equals(Level.OVERWORLD), "Spacecraft pad must be on Earth");
                    level.setDayTime(6000);
                    level.setWeatherParameters(6000, 0, false, false);
                    for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
                        var block = Blocks.SMOOTH_STONE;
                        if (Math.abs(x) == 5 || Math.abs(z) == 5) block = Blocks.YELLOW_CONCRETE;
                        level.setBlockAndUpdate(BlockPos.containing(PAD_CRAFT).offset(x,-1,z), block.defaultBlockState());
                        for (int y = 0; y <= 5; y++) level.removeBlock(BlockPos.containing(PAD_CRAFT).offset(x,y,z), false);
                    }
                    craftView(player, new Vec3(7,4,-8), new Vec3(0,1.3,0));
                });
                if (ticks > 1 && !padPlaced && ticks % 5 == 0 && (pending == null || done())) server(player -> {
                    var level = player.serverLevel();
                    if (padPlaced || !level.areEntitiesLoaded(ChunkPos.asLong(BlockPos.containing(PAD_CRAFT)))) return;
                    craftView(player, new Vec3(7,4,-8), new Vec3(0,1.3,0));
                    player.setYRot(180);
                    var stack = new ItemStack(SpacecraftContent.PATHFINDER_ITEM.get());
                    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    var hit = new BlockHitResult(PAD_CRAFT, Direction.UP,
                            BlockPos.containing(PAD_CRAFT).below(), false);
                    var result = stack.getItem().useOn(new UseOnContext(level, player,
                            InteractionHand.MAIN_HAND, stack, hit));
                    require(result.consumesAction(), "Real placement item failed on the landing pad");
                    var craft = level.getEntitiesOfClass(PathfinderEntity.class,
                            new AABB(PAD_CRAFT, PAD_CRAFT).inflate(4)).getFirst();
                    spacecraftId = craft.getUUID();
                    require(craft.getBoundingBox().getXsize() == PathfinderEntity.WIDTH
                            && craft.getBoundingBox().getZsize() == PathfinderEntity.LENGTH,
                            "Placed craft must keep the Lyra's size: " + craft.getBoundingBox());
                    require(player.getMainHandItem().getCount() == 1, "Creative placement must preserve the item");
                    craftView(player, new Vec3(7,4,-8), new Vec3(0,1.3,0));
                    player.getInventory().clearContent();
                    padPlaced = true;
                });
                require(ticks < 400, "The landing pad's chunk never loaded its entities");
                if (padPlaced && done()) {
                    Vec3 walkway = PathfinderEntity.BOARDING.add(0, 1.62, 0);
                    shots = List.of(
                        new Shot("19-pathfinder-front.png", p -> craftView(p,new Vec3(8.5,5.2,-9.5),new Vec3(0,1.8,0))),
                        new Shot("20-pathfinder-rear.png", p -> craftView(p,new Vec3(-8.5,4.8,9.5),new Vec3(0,1.8,0))),
                        new Shot("21-pathfinder-glass.png", p -> craftView(p,new Vec3(3.6,3.6,-4.6),new Vec3(0,2.9,-0.8))),
                        new Shot("22-pathfinder-cockpit.png", p -> craftView(p,walkway,new Vec3(0.2,1.9,-1.15))),
                        new Shot("22b-pathfinder-glass-water.png", p -> { fluidRing(p.serverLevel(), true); craftView(p,new Vec3(3.6,3.6,-4.6),new Vec3(0,2.9,-0.8)); }),
                        new Shot("22c-pathfinder-cockpit-water.png", p -> craftView(p,walkway,new Vec3(0,4.0,-1.2))),
                        new Shot("22d-pathfinder-pad-cleared.png", p -> { fluidRing(p.serverLevel(), false); craftView(p,new Vec3(8.5,5.2,-9.5),new Vec3(0,1.8,0)); })
                    );
                    shotIndex = 0;
                    next();
                }
            }
            case 35 -> {
                if (ticks > 20 && clientCraft() == null) { require(ticks < 300, "Placed spacecraft never arrived on the client"); break; }
                if (ticks > 20) {
                    require(game.getEntityRenderDispatcher().getRenderer(clientCraft()) instanceof
                            PathfinderRenderer, "Spacecraft renderer missing");
                    require(clientCraft().canopyOpen(1) == 1 && clientCraft().gearUp(1) == 0,
                            "An empty craft on the ground must have its canopy open and gear down: canopy " + clientCraft().canopyOpen(1) + ", gear " + clientCraft().gearUp(1));
                }
                if (runShots()) { stage = 49; next(); }
            }
            case 50 -> {
                if (ticks == 1) server(player -> {
                    var craft = (PathfinderEntity) player.serverLevel().getEntity(spacecraftId);
                    player.moveTo(craft.modelToWorld(PathfinderEntity.BOARDING));
                    require(craft.interact(player, InteractionHand.MAIN_HAND).consumesAction() && player.getVehicle() == craft, "The pilot could not board");
                    var crew = EntityType.ARMOR_STAND.create(player.serverLevel());
                    crew.moveTo(craft.position());
                    player.serverLevel().addFreshEntity(crew);
                    require(crew.startRiding(craft) && craft.getPassengers().size() == 2, "The second seat could not be filled");
                    crewId = crew.getUUID();
                });
                if (pending != null && pending.isDone()) done();
                if (ticks == 20) {
                    require(game.player.getVehicle() instanceof PathfinderEntity, "The client never saw the pilot seated");
                    freeLook = true;
                    game.player.setYRot(clientCraft().getYRot()); game.player.setXRot(12);
                    craftStart = clientCraft().position(); craftYaw = clientCraft().getYRot();
                }
                if (ticks == 39) require(clientCraft().canopyOpen(1) == 0, "The canopy did not close once the crew sat down: " + clientCraft().canopyOpen(1));
                if (ticks == 40) capture("24-pathfinder-seated.png");
                if (ticks > 46 && queuedCapture == null) next();
            }
            case 51 -> {
                liveControls = true;
                var options = game.options;
                options.keyJump.setDown(ticks <= 30);
                options.keyUp.setDown(ticks > 30 && ticks <= 95);
                options.keyLeft.setDown(ticks > 80 && ticks <= 95);
                if (ticks == 30) require(clientCraft().getY() > craftStart.y + 5, "Holding jump did not lift the shuttle off the pad");
                if (ticks == 50) options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (ticks == 60) capture("25-pathfinder-flying.png");
                if (ticks == 96) {
                    Vec3 moved = clientCraft().position().subtract(craftStart);
                    System.out.println("COSMOS_SMOKE: shuttle flew " + moved + " yaw " + craftYaw + " -> " + clientCraft().getYRot() + ", gear up " + clientCraft().gearUp(1));
                    if (moved.y > 14) require(clientCraft().gearUp(1) == 1, "The gear did not stow in flight: " + clientCraft().gearUp(1));
                    require(moved.dot(Vec3.directionFromRotation(0, craftYaw)) > 10, "Holding forward did not fly the shuttle along its nose");
                    require(clientCraft().getYRot() < craftYaw - 10, "Holding left did not turn the shuttle left");
                }
                if (ticks > 100 && queuedCapture == null) { options.setCameraType(CameraType.FIRST_PERSON); next(); }
            }
            case 52 -> {
                if (ticks == 1) server(player -> {
                    var craft = player.getVehicle();
                    craft.teleportTo(craft.getX(), CosmosConfig.EARTH_EXIT_Y.get() - 6, craft.getZ());
                });
                if (ticks == 1) crewCrossing();
                if (pending != null && pending.isDone()) done();
                game.options.keyJump.setDown(ticks > 5 && !game.level.dimension().equals(CelestialBodies.SPACE)
                        && HeldWorlds.held(CelestialBodies.SPACE) != null);
                if (game.level.dimension().equals(CelestialBodies.SPACE) && game.screen == null
                        && game.player.getVehicle() instanceof PathfinderEntity) {
                    if (arrivalTicks == 0) {
                        arrivalTicks = ticks;
                        requireCrewSwapped("space");
                        server(player -> {
                            var craft = player.getVehicle();
                            require(craft instanceof PathfinderEntity && craft.level().dimension().equals(CelestialBodies.SPACE)
                                    && craft.getPassengers().size() == 2 && craft.getPassengers().stream().anyMatch(p -> p.getUUID().equals(crewId)),
                                    "The shuttle did not reach space with both seats filled");
                        });
                    }
                    if (ticks == arrivalTicks + 30) { game.options.setCameraType(CameraType.THIRD_PERSON_BACK); capture("26-pathfinder-space.png"); }
                    if (ticks == arrivalTicks + 45) { game.options.setCameraType(CameraType.FIRST_PERSON); capture("26b-pathfinder-space-cockpit.png"); }
                    if (ticks > arrivalTicks + 52 && queuedCapture == null) { arrivalTicks = 0; stage = 56; next(); }
                }
                require(ticks < 900, "The shuttle never reached space");
            }
            case 57 -> {
                var roll = PathfinderControls.ROLL_RIGHT;
                if (ticks == 1) { rollPhase = 0; rollReached = 0; rollStartUp = clientCraft().up(); }
                double upY = clientCraft().up().dot(rollStartUp);
                if (rollPhase == 0 && upY < -0.85) { rollPhase = 1; rollReached = ticks; }
                else if (rollPhase == 2 && upY > 0.85) { rollPhase = 3; rollReached = ticks; }
                roll.setDown(rollPhase == 0 || rollPhase == 2);
                require(ticks < 1200, "Holding roll never turned the shuttle " + (rollPhase < 2 ? "upside down" : "back upright"));
                int at = ticks - rollReached;
                if (rollPhase == 1) {
                    if (at == 12) {
                        System.out.println("COSMOS_SMOKE: rolled craft up " + clientCraft().up() + " nose " + clientCraft().nose());
                        if (clientCraft().up().dot(rollStartUp) > -0.8) { rollPhase = 0; rollReached = ticks; break; }
                        capture("26c-pathfinder-upside-down.png");
                    }
                    if (at == 20) { game.options.setCameraType(CameraType.THIRD_PERSON_BACK); capture("26d-pathfinder-upside-down-outside.png"); }
                    if (at == 24) {
                        game.options.setCameraType(CameraType.FIRST_PERSON);
                        game.player.setYRot(game.player.getYRot() + 30);
                    }
                    if (at == 30) {
                        Vec3 view = game.player.getViewVector(1);
                        Vec3 starboard = clientCraft().rotate(new Vec3(1, 0, 0));
                        System.out.println("COSMOS_SMOKE: upside-down mouse look " + view + " nose " + clientCraft().nose() + " starboard " + starboard);
                        require(Math.abs(view.dot(clientCraft().nose()) - Math.cos(Math.toRadians(30))) < 0.03 && view.dot(starboard) > 0.45,
                                "Mouse look did not turn right relative to the upside-down cockpit");
                        game.player.setYRot(game.player.getYRot() - 30);
                    }
                    if (at > 40 && queuedCapture == null) rollPhase = 2;
                }
                if (rollPhase == 3 && at >= 5) { stage = 57; next(); }
            }
            case 58 -> {
                liveControls = true;
                var options = game.options;
                if (ticks == 1) server(player -> {
                    var craft = (PathfinderEntity) player.getVehicle();
                    turboHome = craft.position(); turboHomeYaw = craft.getYRot();
                    craft.setDeltaMovement(Vec3.ZERO);
                    var earth = CelestialBodies.EARTH;
                    long time = player.serverLevel().getGameTime();
                    double out = earth.halfSize();
                    while (earth.distanceToSurface(earth.center(time).add(-out, 0, 0), time) < earth.entryClearance() + 2_300) out += 250;
                    craft.teleportTo(earth.center(time).x - out - 0.5, 0, 0.5);
                    craft.setAttitude(PathfinderEntity.level(90));
                });
                if (pending != null && pending.isDone()) done();
                boolean hold = ticks > 40 && ticks <= 170;
                options.keyUp.setDown(hold);
                options.keySprint.setDown(hold);
                if (ticks == 40 + 45) {
                    require(clientCraft().turboLevel() == 0, "Turbo engaged before its countdown finished");
                    captureWithGui("31-pathfinder-turbo-countdown.png");
                }
                if (ticks == 40 + 62) captureWithGui("32-pathfinder-turbo-engaged.png");
                if (ticks > 1 && ticks <= 40 && clientCraft() == null) {
                    if (ticks == 40) {
                        var serverPlayer = game.getSingleplayerServer().getPlayerList().getPlayer(game.player.getUUID());
                        System.out.println("COSMOS_SMOKE: JUMP client pos=" + game.player.position() + " vehicle=" + game.player.getVehicle()
                                + " server vehicle=" + serverPlayer.getVehicle() + " server player=" + serverPlayer.position()
                                + " tracked=" + serverPlayer.getChunkTrackingView() + " last client craft=" + lastClientCraft
                                + " removed=" + (lastClientCraft == null ? "-" : lastClientCraft.getRemovalReason()));
                    }
                    require(ticks < 40, "The shuttle never reappeared after the test jump"); break;
                }
                if (ticks > 172 && ticks < 240 && (clientCraft() == null || game.player.getVehicle() != clientCraft())) break;
                if (ticks > 40 && (clientCraft() == null || game.player.getVehicle() != clientCraft())) {
                    var p = game.player.position();
                    System.out.println("COSMOS_SMOKE: LOST craft=" + (clientCraft() != null) + " vehicle=" + game.player.getVehicle() + " pos=" + p
                            + " chunkLoaded=" + game.level.hasChunk(SectionPos.blockToSectionCoord(p.x), SectionPos.blockToSectionCoord(p.z))
                            + " dim=" + game.level.dimension().location() + " last client craft=" + lastClientCraft
                            + " removed=" + (lastClientCraft == null ? "-" : lastClientCraft.getRemovalReason()));
                    var serverSpace = game.getSingleplayerServer().getLevel(CelestialBodies.SPACE);
                    var serverCraft = serverSpace.getEntity(spacecraftId);
                    var serverPlayer = game.getSingleplayerServer().getPlayerList().getPlayer(game.player.getUUID());
                    System.out.println("COSMOS_SMOKE: LOST server craft=" + serverCraft + " removed=" + (serverCraft == null ? "-" : serverCraft.getRemovalReason())
                            + " playerVehicle=" + serverPlayer.getVehicle() + " playerPos=" + serverPlayer.position() + " playerDim=" + serverPlayer.level().dimension().location());
                    require(false, "The client lost the shuttle during fast flight at tick " + ticks);
                }
                if (ticks == 41) turboFrom = clientCraft().position();
                if (ticks == 160) {
                    double speed = clientCraft().position().distanceTo(turboFrom) / 119;
                    System.out.println("COSMOS_SMOKE: turbo level " + clientCraft().turboLevel() + " speed " + speed + " blocks/tick at " + clientCraft().position());
                    require(clientCraft().turboLevel() > 0.9 && speed > 1, "Turbo did not engage or move the shuttle far from Earth");
                    capture("33-pathfinder-turbo.png");
                }
                if (ticks == 172) {
                    liveControls = false;
                    server(player -> {
                        var craft = (PathfinderEntity) player.getVehicle();
                        craft.setDeltaMovement(Vec3.ZERO);
                        craft.teleportTo(turboHome.x, turboHome.y, turboHome.z);
                        craft.setAttitude(PathfinderEntity.level(turboHomeYaw));
                    });
                }
                if (ticks > 200 && queuedCapture == null && (pending == null || pending.isDone())) {
                    done();
                    stage = 58; next();
                }
            }
            case 59 -> {
                if (ticks == 1) server(player -> {
                    var craft = (PathfinderEntity) player.getVehicle();
                    craft.setDeltaMovement(Vec3.ZERO);
                    var frame = CelestialBodies.EARTH.frameAt(4200, -1300, player.level().getGameTime());
                    Vec3 above = turboHome.add(frame.up().scale(50));
                    craft.teleportTo(above.x, above.y, above.z);
                    craft.setAttitude(CraftTravel.toSpace(frame).mul(PathfinderEntity.level(0)));
                });
                var server = game.getSingleplayerServer();
                var overworld = server.getLevel(Level.OVERWORLD);
                if (ticks == 20) {
                    cruiseChunks = overworld.getChunkSource().getLoadedChunksCount(); cruiseFrom = clientCraft().position(); cruiseWorst = 0;
                    cruiseHeld = heldChunks(server, overworld); cruiseLandings = 0;
                }
                if (ticks >= 20 && ticks <= 160 && ticks % 20 == 0) {
                    var serverCraft = (PathfinderEntity) server.getLevel(CelestialBodies.SPACE).getEntity(spacecraftId);
                    if (serverCraft != null) {
                        if (serverCraft.landingSoon()) cruiseLandings++;
                        System.out.println("COSMOS_SMOKE: low cruise tick " + ticks + ": " + String.format("%.1f", CelestialBodies.EARTH.distanceToSurface(serverCraft.position(), server.overworld().getGameTime()))
                                + " off Earth, speed " + String.format("%.2f", serverCraft.getDeltaMovement().length()) + ", landing expected " + serverCraft.landingSoon()
                                + ", Earth chunks held " + overworld.getChunkSource().getLoadedChunksCount());
                    }
                }
                boolean hold = ticks > 20 && ticks <= 120;
                game.options.keyUp.setDown(hold);
                game.options.keySprint.setDown(hold);
                liveControls = ticks <= 160;
                if (ticks > 20 && ticks <= 160) {
                    long[] times = server.getTickTimesNanos();
                    cruiseWorst = Math.max(cruiseWorst, times[Math.floorMod(server.getTickCount() - 1, times.length)]);
                }
                if (ticks == 160) {
                    int grown = overworld.getChunkSource().getLoadedChunksCount() - cruiseChunks;
                    double moved = clientCraft().position().distanceTo(cruiseFrom);
                    var now = heldChunks(server, overworld);
                    int fresh = 0;
                    for (long chunk : now) if (!cruiseHeld.contains(chunk)) fresh++;
                    System.out.println("COSMOS_SMOKE: low cruise moved " + moved + " space blocks, worst server tick " + cruiseWorst / 1_000_000 + " ms, Earth chunks loaded +" + grown
                            + " (" + fresh + " the server did not hold before; a landing expected at " + cruiseLandings + " of 8 looks)");
                    require(moved > 20, "The shuttle did not cruise above Earth");
                    require(cruiseWorst < 1_000_000_000L, "Cruising low over Earth stalled the server");
                    require(fresh < 600, "Cruising low over Earth made the server load terrain across the world (" + fresh + " new chunks)");
                    server(player -> {
                        var craft = (PathfinderEntity) player.getVehicle();
                        craft.setDeltaMovement(Vec3.ZERO);
                        craft.teleportTo(turboHome.x, turboHome.y, turboHome.z);
                        craft.setAttitude(PathfinderEntity.level(turboHomeYaw));
                    });
                }
                if (ticks > 200 && clientCraft() != null && game.player.getVehicle() == clientCraft() && (pending == null || pending.isDone())) {
                    done();
                    stage = 59; next();
                }
            }
            case 60 -> {
                var server = game.getSingleplayerServer();
                if (ticks == 1) {
                    moonStalls = 0; moonPullbacks = 0; moonWorst = 0; moonLongestStall = 0; moonStall = 0; moonLast = null; moonStart = 0;
                    moonCorrections = 0; moonCorrectionsFrom = 0;
                    PathfinderEntity.refusedMoves = 0;
                    crewCrossing();
                    server(player -> {
                        var craft = (PathfinderEntity) player.getVehicle();
                        Vec3 moon = CelestialBodies.MOON.center(player.level().getGameTime());
                        craft.setDeltaMovement(Vec3.ZERO);
                        craft.teleportTo(moon.x, moon.y, moon.z - CelestialBodies.MOON.halfSize() - CelestialBodies.MOON.entryClearance() - 1500);
                        craft.setAttitude(PathfinderEntity.level(0));
                    });
                }
                boolean onMoon = game.level.dimension().equals(CelestialBodies.MOON_DIMENSION);
                liveControls = !onMoon;
                var craft = clientCraft();
                if (moonStart == 0 && ticks > 1 && craft != null && game.player.getVehicle() == craft
                        && CelestialBodies.MOON.distanceToSurface(craft.position(), game.level.getGameTime()) < CelestialBodies.MOON.entryClearance() + 3000
                        && chunksAround(craft.blockPosition(), 3)) moonStart = ticks;
                boolean started = moonStart > 0 && ticks > moonStart + 20;
                boolean thrust = started && !onMoon;
                game.options.keyUp.setDown(thrust);
                game.options.keySprint.setDown(thrust);
                if (started) {
                    long[] times = server.getTickTimesNanos();
                    moonWorst = Math.max(moonWorst, times[Math.floorMod(server.getTickCount() - 1, times.length)]);
                }
                if (started && ticks > moonStart + 40 && !onMoon && craft != null && game.player.getVehicle() == craft) {
                    Vec3 now = craft.position();
                    if (moonLast != null) {
                        Vec3 step = now.subtract(moonLast);
                        Vec3 carried = Vec3.ZERO;
                        for (var body : CelestialBodies.ALL) carried = carried.add(body.carryVelocity(moonLast, game.level.getGameTime()));
                        boolean stalled = step.length() < 0.02;
                        if (!stalled && step.subtract(carried).dot(craft.nose()) < -1) moonPullbacks++;
                        if (stalled) { moonStalls++; moonStall++; moonLongestStall = Math.max(moonLongestStall, moonStall); }
                        else moonStall = 0;
                    } else moonCorrectionsFrom = PathfinderEntity.clientPositionCorrections;
                    moonCorrections = PathfinderEntity.clientPositionCorrections - moonCorrectionsFrom;
                    moonLast = now;
                }
                if (ticks % 100 == 0 && craft != null) System.out.println("COSMOS_SMOKE: moon run t=" + ticks + " dim=" + game.level.dimension().location()
                        + " clearance=" + (onMoon ? "-" : String.valueOf(CelestialBodies.MOON.distanceToSurface(craft.position(), game.level.getGameTime())))
                        + " speed=" + craft.getDeltaMovement().length() + " refused=" + PathfinderEntity.refusedMoves);
                if (onMoon && moonArrived == 0) moonArrived = ticks;
                if (filmPrefix == null && moonArrived == 0 && craft != null && !onMoon
                        && CelestialBodies.MOON.distanceToSurface(craft.position(), game.level.getGameTime()) < CelestialBodies.MOON.entryClearance() + 25) {
                    filmPrefix = "moon-"; filmFrame = 0;
                }
                if (filmPrefix != null && moonArrived > 0 && ticks > moonArrived + 40) filmPrefix = null;
                if (onMoon && ticks - moonArrived == 60 && craft != null && game.player.getVehicle() == craft) {
                    System.out.println("COSMOS_SMOKE: moon run arrived at t=" + moonArrived + " worst server tick " + moonWorst / 1_000_000 + " ms, pull-backs "
                            + moonPullbacks + ", stalled ticks " + moonStalls + " (longest " + moonLongestStall + "), server refusals "
                            + PathfinderEntity.refusedMoves + " (since the test's jump), corrections in flight "
                            + moonCorrections + ", Moon position " + craft.position());
                    captureWithGui("34-pathfinder-moon-arrival.png");
                    require(moonWorst < 1_000_000_000L, "Flying to the Moon stalled the server");
                    require(moonPullbacks == 0, "Fast flight pulled the shuttle back " + moonPullbacks + " times");
                    require(moonLongestStall < 20, "Fast flight stalled for " + moonLongestStall + " ticks in a row");
                    requireCrewSwapped("the Moon");
                    moonArrived = -1;
                }
                if (moonArrived == -1 && queuedCapture == null && (pending == null || pending.isDone())) {
                    done();
                    moonArrived = 0;
                    server(player -> {
                        var ship = (PathfinderEntity) player.getVehicle();
                        var space = player.getServer().getLevel(CelestialBodies.SPACE);
                        var moved = ship.changeDimension(new DimensionTransition(space, turboHome, Vec3.ZERO,
                                turboHomeYaw, 0, DimensionTransition.DO_NOTHING));
                        if (moved instanceof PathfinderEntity back)
                            back.setAttitude(PathfinderEntity.level(turboHomeYaw));
                    });
                    stage = 61; ticks = 0;
                    break;
                }
                if (!onMoon) require(ticks < 1800, "The shuttle never reached the Moon; refusals "
                        + PathfinderEntity.refusedMoves + ", at " + (craft == null ? "-" : craft.position()));
            }
            case 61 -> {
                if (pending != null && pending.isDone()) done();
                if (ticks > 60 && game.level.dimension().equals(CelestialBodies.SPACE) && clientCraft() != null && game.player.getVehicle() == clientCraft()) {
                    craftStart = clientCraft().position(); craftYaw = clientCraft().getYRot();
                    stage = 52; next();
                }
                require(ticks < 600, "The shuttle did not return to space after the Moon run");
            }
            case 53 -> {
                if (ticks == 1) {
                    craftStart = null;
                    crewCrossing();
                    server(player -> {
                        if (!(player.getVehicle() instanceof PathfinderEntity ship)) return;
                        var frame = CelestialBodies.EARTH.frameAt(PAD_CRAFT.x, PAD_CRAFT.z, player.level().getGameTime());
                        ship.setAttitude(CraftTravel.toSpace(frame)
                                .mul(PathfinderEntity.level(ship.getYRot())));
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 40) craftStart = clientCraft().position();
                game.options.keyUp.setDown(ticks > 40 && ticks <= 80);
                if (ticks < 85) break;
                if (ticks == 85) {
                    System.out.println("COSMOS_SMOKE: in space, craft up " + clientCraft().up() + ", Earth face up "
                            + CelestialBodies.EARTH.frameAt(PAD_CRAFT.x, PAD_CRAFT.z, game.level.getGameTime()).up());
                    Vec3 moved = clientCraft().position().subtract(craftStart);
                    System.out.println("COSMOS_SMOKE: shuttle in space moved " + moved);
                    require(moved.length() > 0.1, "The shuttle did not fly in space");
                }
                PathfinderControls.DESCEND.setDown(ticks > 90 && game.level.dimension().equals(CelestialBodies.SPACE)
                        && HeldWorlds.held(Level.OVERWORLD) != null);
                if (ticks > 90 && game.level.dimension().equals(Level.OVERWORLD) && game.screen == null
                        && game.player.getVehicle() instanceof PathfinderEntity) {
                    if (arrivalTicks == 0) {
                        arrivalTicks = ticks;
                        requireCrewSwapped("Earth");
                        System.out.println("COSMOS_SMOKE: back on Earth, craft up " + clientCraft().up() + " at " + clientCraft().position());
                        server(player -> require(player.getVehicle() != null && player.getVehicle().getPassengers().size() == 2
                                && Math.abs(player.getVehicle().getX() - PAD_CRAFT.x) < 2000 && Math.abs(player.getVehicle().getZ() - PAD_CRAFT.z) < 2000,
                                "The shuttle did not return to Earth near its launch area with both seats filled"));
                    }
                    if (ticks == arrivalTicks + 20) { game.options.setCameraType(CameraType.THIRD_PERSON_BACK); capture("27-pathfinder-return.png"); }
                    if (ticks > arrivalTicks + 26 && queuedCapture == null) { arrivalTicks = 0; game.options.setCameraType(CameraType.FIRST_PERSON); next(); }
                }
                require(ticks < 1200, "The shuttle never returned to Earth");
            }
            case 54 -> {
                if (ticks < 600 && ticks % 4 == 1 && !padReached) server(player -> {
                    var craft = player.getVehicle();
                    if (craft == null) return;
                    craft.setDeltaMovement(Vec3.ZERO);
                    Vec3 target = new Vec3(PAD_CRAFT.x, PAD_CRAFT.y + 14, PAD_CRAFT.z), offset = target.subtract(craft.position());
                    if (offset.length() < 0.5) {
                        if (craft instanceof PathfinderEntity ship)
                            ship.setAttitude(PathfinderEntity.level(ship.getYRot()));
                        padReached = true;
                        return;
                    }
                    Vec3 step = craft.position().add(offset.length() > 48 ? offset.normalize().scale(48) : offset);
                    var level = (ServerLevel) craft.level();
                    SpaceTravel.prewarm(level, step);
                    if (level.isPositionEntityTicking(BlockPos.containing(step))) craft.teleportTo(step.x, step.y, step.z);
                });
                if (pending != null && pending.isDone()) done();
                if (padReached && padReachedAt == 0) padReachedAt = ticks;
                boolean landed = padReachedAt > 0 && ticks > padReachedAt + 20 && clientCraft() != null && Math.abs(clientCraft().getY() - PAD_CRAFT.y) < 0.01;
                PathfinderControls.DESCEND.setDown(padReachedAt > 0 && ticks > padReachedAt + 10 && !landed);
                if (landed && arrivalTicks == 0) arrivalTicks = ticks;
                if (arrivalTicks > 0 && ticks == arrivalTicks + 15) game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (arrivalTicks > 0 && ticks == arrivalTicks + 45) {
                    require(clientCraft().gearUp(1) == 0, "The gear was not down after landing: " + clientCraft().gearUp(1));
                    capture("28-pathfinder-landed.png");
                }
                if (arrivalTicks > 0 && ticks > arrivalTicks + 51 && queuedCapture == null) { arrivalTicks = 0; game.options.setCameraType(CameraType.FIRST_PERSON); next(); }
                require(ticks < 600, "The shuttle never landed on the pad: reached " + padReached + " at " + padReachedAt
                        + ", client craft " + (clientCraft() == null ? "missing" : clientCraft().position()) + ", pad " + PAD_CRAFT
                        + ", riding " + (game.player.getVehicle() != null) + ", dimension " + game.level.dimension().location());
            }
            case 55 -> {
                var craft = clientCraft();
                double wing = PathfinderHull.WING;
                game.options.keyShift.setDown(ticks <= 3);
                if (ticks == 20) {
                    require(!game.player.isPassenger(), "Sneak did not leave the pilot seat");
                    Vec3 local = craft.worldToModel(game.player.position());
                    System.out.println("COSMOS_SMOKE: stood up at model " + local);
                    require(local.distanceTo(PathfinderEntity.BOARDING) < 0.05,
                            "Leaving the seat did not stand the player on the port walkway");
                    game.player.setYRot(craft.getYRot() + 35); game.player.setXRot(28);
                    walking = true; liveControls = true;
                    game.player.getAbilities().flying = false;
                    server(player -> { player.getAbilities().flying = false; player.onUpdateAbilities(); });
                }
                if (ticks == 56) {
                    require(craft.canopyOpen(1) == 1, "The canopy did not open once the pilot had climbed out: " + craft.canopyOpen(1));
                    capture("29-pathfinder-climbed-out.png");
                }
                if (ticks == 60) game.player.setYRot(craft.getYRot());
                game.options.keyRight.setDown(ticks > 62 && ticks <= 75);
                if (ticks == 80) {
                    Vec3 local = craft.worldToModel(game.player.position());
                    System.out.println("COSMOS_SMOKE: walked inboard to model " + local);
                    require(local.x <= -1.78 && Math.abs(local.y - wing) < 0.05,
                            "The cockpit's side did not stop the player, or the wing did not hold them: model " + local);
                }
                game.options.keyLeft.setDown(ticks > 82 && ticks <= 95);
                if (ticks == 125) {
                    Vec3 local = craft.worldToModel(game.player.position());
                    System.out.println("COSMOS_SMOKE: stepped off the wing to model " + local);
                    require(local.x < -3.3 && Math.abs(local.y) < 0.05, "The player did not step off the wing onto the pad: model " + local);
                    game.player.setYRot(craft.getYRot() + 70); game.player.setXRot(8);
                }
                if (ticks == 129) capture("30-pathfinder-walked-out.png");
                if (ticks == 132) { walking = false; server(player -> { player.getAbilities().flying = true; player.onUpdateAbilities(); }); }
                if (ticks > 135 && queuedCapture == null) {
                    liveControls = false; freeLook = false;
                    game.options.keyLeft.setDown(false); game.options.keyRight.setDown(false); game.options.keyShift.setDown(false);
                    stage = 35; next();
                }
            }
            case 36 -> {
                if (ticks == 1) pending = game.reloadResourcePacks();
                if (done()) next();
            }
            case 37 -> {
                if (ticks > 20 && game.screen == null && game.getOverlay() == null) {
                    require(clientCraft() != null, "Resource reload lost the spacecraft");
                    parkedAt = clientCraft().position();
                    game.level.disconnect();
                    game.disconnect(new TitleScreen());
                    next();
                }
            }
            case 38 -> {
                if (game.screen instanceof TitleScreen && game.getOverlay() == null && ticks > 20) {
                    game.createWorldOpenFlows().openWorld(WORLD, () -> game.setScreen(new TitleScreen()));
                    next();
                }
            }
            case 39 -> {
                if (ready(Level.OVERWORLD) && clientCraft() != null) {
                    if (ticks < 40) break;
                    System.out.println("COSMOS_SMOKE: parked " + parkedAt + " reloaded " + clientCraft().position() + " motion " + clientCraft().getDeltaMovement());
                    require(clientCraft().position().distanceTo(parkedAt == null ? PAD_CRAFT : parkedAt) < 0.001,
                            "Spacecraft did not persist at its placed position after world reload");
                    server(player -> craftView(player,new Vec3(8.5,5.2,-9.5),new Vec3(0,1.8,0)));
                    stage = 41; ticks = 0;
                }
            }
            case 41 -> {
                if (pending != null && pending.isDone()) done();
                if (ticks == 45) capture("23-pathfinder-reloaded.png");
                if (ticks > 55 && queuedCapture == null) { stage = 62; ticks = 0; deathAt = 0; respawnedAt = 0; }
            }
            case 62 -> {
                if (ticks == 1) server(player -> {
                    player.stopRiding();
                    var launched = SpaceTravel.launch(player, CelestialBodies.EARTH);
                    System.out.println("COSMOS_SMOKE: death test launch " + (launched != null) + " vehicle " + player.getVehicle() + " dim " + player.level().dimension().location());
                });
                if (pending != null && pending.isDone()) done();
                if (ticks % 200 == 0) System.out.println("COSMOS_SMOKE: death test t=" + ticks + " dim=" + game.level.dimension().location()
                        + " screen=" + game.screen + " vehicle=" + game.player.getVehicle() + " pos=" + game.player.position());
                if (deathAt == 0 && ready(CelestialBodies.SPACE) && worldTicks > 10) {
                    deathAt = ticks;
                    server(player -> player.kill());
                }
                if (deathAt > 0 && respawnedAt == 0 && ticks > deathAt + 20) {
                    if (ticks % 20 == 0) System.out.println("COSMOS_SMOKE: after death t=" + ticks + " dead=" + game.player.isDeadOrDying() + " health=" + game.player.getHealth()
                            + " screen=" + game.screen + " dim=" + game.level.dimension().location());
                    if (game.player.isDeadOrDying() || game.screen instanceof DeathScreen) {
                        game.player.respawn();
                        game.setScreen(null);
                        respawnedAt = ticks;
                    } else if (game.level.dimension().equals(Level.OVERWORLD)) respawnedAt = ticks;
                }
                if (respawnedAt > 0 && ticks > respawnedAt + 100 && ready(Level.OVERWORLD) && !game.player.isDeadOrDying()) {
                    if (ticks == respawnedAt + 101) server(player -> {
                        int ground = player.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
                        Vec3 air = new Vec3(player.getX(), ground + 12, player.getZ());
                        look(player, air, air.add(0, 0, 10));
                    });
                    if (pending != null && pending.isDone()) done();
                    if (ticks == respawnedAt + 110) respawnFrom = game.player.position();
                    game.options.keyUp.setDown(ticks > respawnedAt + 110 && ticks <= respawnedAt + 140);
                    if (ticks == respawnedAt + 150) {
                        var serverPlayer = game.getSingleplayerServer().getPlayerList().getPlayer(game.player.getUUID());
                        double gravity = game.player.getAttributeValue(Attributes.GRAVITY);
                        double walked = game.player.position().distanceTo(respawnFrom);
                        System.out.println("COSMOS_SMOKE: respawn after space death: view " + CosmosTravelView.hasView() + " gravity " + gravity
                                + " view distance " + serverPlayer.clientInformation().viewDistance() + "/" + game.options.renderDistance().get() + " walked " + walked
                                + " from " + respawnFrom + " to " + game.player.position() + " colliding " + game.player.horizontalCollision
                                + " flying " + game.player.getAbilities().flying);
                        require(!CosmosTravelView.hasView(), "The travel view stayed over the screen after respawning");
                        require(Math.abs(gravity - 0.08) < 1.0E-6, "Gravity was not restored after dying in space: " + gravity);
                        require(serverPlayer.clientInformation().viewDistance() == game.options.renderDistance().get(), "View distance was not restored after dying in space");
                        require(walked > 1, "Could not walk after respawning from space");
                        capture("35-respawn-after-space-death.png");
                    }
                    if (ticks > respawnedAt + 170 && queuedCapture == null) { respawnFrom = null; stage = 100; ticks = 0; }
                }
                require(ticks < 2400, "Death and respawn from space did not complete (death at " + deathAt + ", respawn at " + respawnedAt + ")");
            }
            case 100 -> {
                liveControls = true;
                if (!marsOrbitShot) {
                    if (ticks == 1) server(player -> {
                        player.stopRiding();
                        var space = player.getServer().getLevel(CelestialBodies.SPACE);
                        double time = space.getGameTime() + 40;
                        Vec3 center = CelestialBodies.MARS.center(time);
                        Vec3 sun = CelestialBodies.sunPosition(time).subtract(center).normalize();
                        Vec3 side = sun.cross(new Vec3(0, 1, 0)).normalize();
                        Vec3 eye = center.add(sun.scale(0.45).add(side.scale(0.85)).add(0, 0.3, 0).normalize().scale(1700 * GROWN));
                        lookTrue(player, eye, center);
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                    });
                    if (pending != null && pending.isDone()) done();
                    if (ticks == 50) server(player -> look(player, player.position(), CelestialBodies.MARS.center(player.level().getGameTime())));
                    if (marsShotAt == 0 && ticks > 70 && ready(CelestialBodies.SPACE)) { marsShotAt = ticks; capture("39-mars-from-orbit.png"); }
                    if (marsShotAt > 0 && ticks > marsShotAt + 6 && queuedCapture == null) { marsShotAt = 0; marsOrbitShot = true; ticks = 0; }
                    require(ticks < 600, "Mars orbit view never loaded");
                    break;
                }
                if (ticks == 1) server(player -> {
                    player.stopRiding();
                    var space = player.getServer().getLevel(CelestialBodies.SPACE);
                    var mars = CelestialBodies.MARS;
                    double time = space.getGameTime();
                    Vec3 above = mars.center(time).add(mars.faceFrame(CubeFace.TOP, time).up()
                            .scale(mars.halfSize() + mars.entryClearance() + 100));
                    toSpace(player, above, 0, 30);
                });
                if (pending != null && pending.isDone()) done();
                if (marsCraftAt == 0 && ticks > 40 && ready(CelestialBodies.SPACE)) {
                    marsCraftAt = ticks;
                    var scene = SpaceScene.from(game.level, game.gameRenderer.getMainCamera(), 0);
                    Vec3 shared = CelestialBodies.sunPosition(scene.gameTime()).subtract(scene.observerPosition()).normalize();
                    double off = Math.toDegrees(Math.acos(Math.clamp(scene.sunDirection().dot(shared), -1, 1)));
                    System.out.println("COSMOS_SMOKE: Sun near Mars is " + off + " degrees from the shared Sun, "
                            + CelestialBodies.MARS.distanceToSurface(scene.observerPosition(), scene.gameTime()) + " blocks up");
                    require(off < 0.01, "The Sun must hold still near Mars: " + off + " degrees off");
                    server(player -> {
                        var craft = SpacecraftContent.PATHFINDER.get().create(player.serverLevel());
                        craft.moveTo(player.position().subtract(0, 1, 0), 0, 0);
                        player.serverLevel().addFreshEntity(craft);
                        spacecraftId = craft.getUUID();
                        require(player.startRiding(craft, true), "The pilot could not board above Mars");
                    });
                }
                boolean aboard = clientCraft() != null && game.player.getVehicle() == clientCraft();
                PathfinderControls.DESCEND.setDown(aboard && game.level.dimension().equals(CelestialBodies.SPACE));
                if (aboard && game.level.dimension().equals(CelestialBodies.MARS_DIMENSION)) {
                    if (marsLandedAt == 0) marsLandedAt = ticks;
                    if (ticks == marsLandedAt + 40) {
                        game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                        capture("40-mars-landing.png");
                        Vec3 dir = CelestialBodies.MARS.bodyDirectionAt(game.player.getX(), game.player.getZ());
                        System.out.println("COSMOS_SMOKE: landed on Mars at " + clientCraft().position() + ", latitude " + Math.toDegrees(Math.asin(dir.y)));
                        require(dir.y > 0.95, "The shuttle must land where it descended: the north polar region");
                    }
                    if (ticks > marsLandedAt + 46 && queuedCapture == null) {
                        game.options.setCameraType(CameraType.FIRST_PERSON);
                        marsSite = 0; next();
                    }
                }
                require(ticks < 2400, "The shuttle never landed on Mars");
            }
            case 101 -> {
                liveControls = false;
                double[][] sites = {{42, 118, 0}, {19, -122, 1}, {-7, -70, 2}, {84, 20, 3}, {-86, 30, 4}};
                String[] names = {"41-mars-plains", "42-mars-olympus-mons", "43-mars-valles-marineris", "44-mars-north-cap", "45-mars-south-cap"};
                if (ticks == 1) {
                    double[] site = sites[marsSite];
                    server(player -> {
                        player.stopRiding();
                        var level = player.getServer().getLevel(CelestialBodies.MARS_DIMENSION);
                        Vec3 at = MarsGameTests.surfaceAt(site[0], site[1]);
                        var pos = BlockPos.containing(at);
                        level.getChunk(pos);
                        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
                        var top = level.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
                        System.out.println("COSMOS_SMOKE: Mars " + names[(int) site[2]] + " at " + pos.getX() + "," + pos.getZ() + " ground " + ground + " top " + top.getBlock());
                        if (site[2] == 0) require(top.is(CosmosContent.MARTIAN_SAND.get()) || top.is(CosmosContent.MARTIAN_STONE.get()), "Mars plains must be Martian sand or stone: " + top);
                        if (site[2] == 3) require(top.is(Blocks.SNOW_BLOCK) || top.is(Blocks.PACKED_ICE), "The north cap must be snow or ice: " + top);
                        Vec3 eye = new Vec3(at.x, ground + 24, at.z), aim = at.add(150, -30 + ground - at.y, 60);
                        if (site[2] == 1 || site[2] == 2) {
                            double[] from = site[2] == 1 ? new double[] {19, -111.5} : new double[] {-1, -70};
                            double[] to = site[2] == 1 ? new double[] {19, -117} : new double[] {-11, -70};
                            int steps = 600, edge = 0; double jump = 0;
                            Vec3[] line = new Vec3[steps + 1]; double[] h = new double[steps + 1];
                            for (int i = 0; i <= steps; i++) {
                                line[i] = MarsGameTests.surfaceAt(from[0] + (to[0] - from[0]) * i / steps, from[1] + (to[1] - from[1]) * i / steps);
                                h[i] = MarsGeography.at(line[i].x, line[i].z).height();
                                if (i > 0 && Math.abs(h[i] - h[i - 1]) > jump) { jump = Math.abs(h[i] - h[i - 1]); edge = i; }
                            }
                            System.out.println("COSMOS_SMOKE: " + names[(int) site[2]] + " edge step " + jump + " blocks at " + line[edge]);
                            if (site[2] == 2) {
                                int rim = 0;
                                while (rim < steps && h[rim] > h[0] - 25) rim++;
                                edge = rim;
                            }
                            int outside = Math.max(0, edge - (site[2] == 1 ? 9 : 1)), inside = Math.min(steps, edge + (site[2] == 1 ? 4 : 7));
                            level.getChunk(BlockPos.containing(line[outside])); level.getChunk(BlockPos.containing(line[inside]));
                            eye = new Vec3(line[outside].x, Math.max(h[outside], h[Math.max(0, edge - 1)]) + (site[2] == 1 ? 14 : 30), line[outside].z);
                            aim = new Vec3(line[inside].x, h[inside] + (site[2] == 1 ? 12 : 0), line[inside].z);
                        }
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                        marsShotEye = eye;
                        look(player, eye, aim);
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 20) {
                    var serverPlayer = game.getSingleplayerServer().getPlayerList().getPlayer(game.player.getUUID());
                    double gravity = serverPlayer.getAttributeValue(Attributes.GRAVITY);
                    require(Math.abs(gravity - 0.08 * CelestialBodies.MARS_GRAVITY) < 1.0E-6, "Mars gravity must be 0.38 g: " + gravity);
                }
                int clientGround = game.level.getHeight(Heightmap.Types.MOTION_BLOCKING, game.player.getBlockX(), game.player.getBlockZ());
                boolean meshed = marsShotEye != null && Math.hypot(game.player.getX() - marsShotEye.x, game.player.getZ() - marsShotEye.z) < 32
                        && game.levelRenderer.hasRenderedAllSections();
                marsMeshedFor = meshed ? marsMeshedFor + 1 : 0;
                boolean arrived = marsMeshedFor > 20;
                if (marsShotAt == 0 && ticks > 40 && arrived && ready(CelestialBodies.MARS_DIMENSION) && (chunksAround(game.player.blockPosition(), 5) || ticks > 400)) {
                    marsShotAt = ticks;
                    var pos = game.player.blockPosition();
                    System.out.println("COSMOS_SMOKE: " + names[marsSite] + " client at " + pos.getX() + "," + pos.getY() + "," + pos.getZ() + " ground " + clientGround + " daylight " + MarsDimensionEffects.daylight(game.level, 0)
                            + " skylight " + game.level.getBrightness(LightLayer.SKY, pos.below(30)) + " dark " + game.level.getSkyDarken(0)
                            + " chunks " + loadedAround(game, 6) + " effects " + game.level.effects().getClass().getSimpleName()
                            + " lightmap " + Integer.toHexString(lightmapSample(game)));
                    capture(names[marsSite] + ".png");
                }
                if (marsShotAt > 0 && ticks > marsShotAt + 6 && queuedCapture == null) {
                    marsShotAt = 0;
                    if (++marsSite >= sites.length) next(); else ticks = 0;
                }
                require(ticks < 1200, "Mars exploration shot never loaded: " + names[Math.min(marsSite, names.length - 1)]
                        + " player " + game.player.position() + " eye " + marsShotEye + " ground " + clientGround
                        + " compiled " + game.levelRenderer.isSectionCompiled(new BlockPos(game.player.getBlockX(), clientGround - 1, game.player.getBlockZ()))
                        + " all " + game.levelRenderer.hasRenderedAllSections() + " chunks " + chunksAround(game.player.blockPosition(), 5));
            }
            case 102 -> {
                if (ticks == 1) server(player -> {
                    var overworld = player.getServer().overworld();
                    long time = overworld.getGameTime() + 20;
                    Vec3 at = MarsGameTests.surfaceAt(42, 118);
                    double best = -2;
                    for (double lat = -60; lat <= 60; lat += 15) for (double lon = -180; lon < 180; lon += 20) {
                        Vec3 site = MarsGameTests.surfaceAt(lat, lon);
                        for (long day = 0; day < 24_000; day += 1000) {
                            double up = marsSky(new Vec3(site.x, 100, site.z), time, day).y;
                            if (up > best) { best = up; at = site; }
                        }
                    }
                    var mars = player.getServer().getLevel(CelestialBodies.MARS_DIMENSION);
                    mars.getChunk(BlockPos.containing(at));
                    int ground = mars.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                    Vec3 eye = new Vec3(at.x, ground + 20, at.z);
                    look(player, eye, eye.add(120, 10, 40));
                    double highest = -2, duskBest = 9, lowest = 2;
                    marsClockBefore = overworld.getDayTime();
                    LongToDoubleFunction height = day -> marsSky(eye, time, day).y;
                    for (long day = 0; day < 24_000; day += 100) {
                        double up = height.applyAsDouble(day);
                        if (up > highest) { highest = up; marsDay = day; }
                        if (up < lowest) { lowest = up; marsNight = day; }
                        if (Math.abs(up - 0.03) < duskBest) { duskBest = Math.abs(up - 0.03); marsDusk = day; }
                    }
                    long step = height.applyAsDouble(marsDusk + 100) < height.applyAsDouble(marsDusk) ? 100 : -100;
                    marsAfterglow = marsDusk;
                    for (int i = 0; i < 240 && height.applyAsDouble(marsAfterglow) > -0.12; i++) marsAfterglow = Math.floorMod(marsAfterglow + step, 24_000L);
                    System.out.println("COSMOS_SMOKE: Mars day at " + marsDay + " (sun " + highest + "), dusk at " + marsDusk + ", after sunset at "
                            + marsAfterglow + ", night at " + marsNight + " (sun " + lowest + ")");
                    overworld.setDayTime(marsDay);
                });
                if (pending != null && pending.isDone()) done();
                if ((ticks == 60 || ticks == 160 || ticks == 280) && ShaderPacks.inUse())
                    marsPackSun[ticks == 60 ? 0 : ticks == 160 ? 1 : 2] = (float) Math.cos(2 * Math.PI * game.level.getTimeOfDay(0));
                if (ticks == 60) {
                    marsLight[0] = MarsDimensionEffects.daylight(game.level, 0);
                    marsWarmth[0] = lightmapBlueOverRed(game, 15);
                    marsWarmth[1] = lightmapBlueOverRed(game, 12);
                    capture("46-mars-day-sky.png");
                }
                if (ticks == 62) server(player -> {
                    var level = player.serverLevel();
                    int x = (int) Math.floor(player.getX()), z = (int) Math.floor(player.getZ());
                    int floor = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    var sand = CosmosContent.MARTIAN_SAND.get().defaultBlockState();
                    var stone = CosmosContent.MARTIAN_STONE.get().defaultBlockState();
                    var air = Blocks.AIR.defaultBlockState();
                    for (int dx = -6; dx <= 8; dx++) for (int dz = -5; dz <= 5; dz++) {
                        for (int y = floor - 3; y < floor; y++) level.setBlock(new BlockPos(x + dx, y, z + dz), sand, 2);
                        for (int y = floor; y <= floor + 10; y++) level.setBlock(new BlockPos(x + dx, y, z + dz), air, 2);
                    }
                    for (int dx = 2; dx <= 8; dx++) for (int dz = -4; dz <= 4; dz++) for (int y = floor; y <= floor + 3; y++) {
                        boolean roof = y == floor + 3, wall = dx == 8 || Math.abs(dz) == 4;
                        if (roof || wall) level.setBlock(new BlockPos(x + dx, y, z + dz), stone, 2);
                    }
                    Vec3 eye = new Vec3(x - 5.5, floor + 0.3, z + 0.5);
                    look(player, eye, eye.add(30, -0.6, 0));
                });
                if (ticks >= 70 && ticks <= 78) earthWeatherCheck(game, "Mars", ticks - 70);
                if (ticks == 100) capture("46b-mars-shade.png");
                if (ticks == 106) server(player -> {
                    player.getServer().overworld().setDayTime(marsDusk);
                    double time = player.level().getGameTime() + 20;
                    Vec3 eye = player.position().add(0, 18, 0);
                    Vec3 local = marsSky(eye, time, marsDusk);
                    look(player, eye, eye.add(local.x * 100, 8, local.z * 100));
                });
                if (ticks == 160) {
                    marsLight[1] = MarsDimensionEffects.daylight(game.level, 0);
                    marsWarmth[2] = lightmapBlueOverRed(game, 15);
                    capture("47-mars-dusk.png");
                }
                if (ticks == 166) server(player -> player.getServer().overworld().setDayTime(marsAfterglow));
                if (ticks == 220) {
                    marsLight[3] = MarsDimensionEffects.daylight(game.level, 0);
                    capture("47b-mars-after-sunset.png");
                }
                if (ticks == 226) server(player -> player.getServer().overworld().setDayTime(marsNight));
                if (ticks == 280) {
                    marsLight[2] = MarsDimensionEffects.daylight(game.level, 0);
                    System.out.println("COSMOS_SMOKE: Mars daylight day " + marsLight[0] + ", dusk " + marsLight[1] + ", after sunset " + marsLight[3]
                            + ", night " + marsLight[2]);
                    require(marsLight[0] > 0.9f && marsLight[2] < 0.1f && marsLight[1] > marsLight[2] && marsLight[1] < marsLight[0],
                            "Mars daylight must follow its Sun: day " + marsLight[0] + ", dusk " + marsLight[1] + ", night " + marsLight[2]);
                    require(marsLight[3] > marsLight[2] + 0.01f && marsLight[3] < marsLight[1],
                            "Mars's twilight must last after sunset: dusk " + marsLight[1] + ", after sunset " + marsLight[3] + ", night " + marsLight[2]);
                    System.out.println("COSMOS_SMOKE: Mars skylight blue/red: open ground by day " + marsWarmth[0] + ", shade by day " + marsWarmth[1]
                            + ", open ground at dusk " + marsWarmth[2]);
                    require(marsWarmth[1] < marsWarmth[0] - 0.04f && marsWarmth[2] < marsWarmth[0] - 0.04f,
                            "Mars's dusty skylight must warm shade and dusk: blue/red open " + marsWarmth[0] + ", shade " + marsWarmth[1] + ", dusk " + marsWarmth[2]);
                    if (ShaderPacks.inUse()) {
                        System.out.println("COSMOS_SMOKE: shader pack's Sun height on Mars: day " + marsPackSun[0] + ", dusk " + marsPackSun[1] + ", night " + marsPackSun[2]);
                        require(marsPackSun[0] > 0.5f && Math.abs(marsPackSun[1]) < 0.25f && marsPackSun[2] < -0.3f,
                                "Under a shader pack the game's Sun must stand where Mars's does: day " + marsPackSun[0]
                                        + ", dusk " + marsPackSun[1] + ", night " + marsPackSun[2]);
                    }
                    int sunlitGround = lightmapSample(game) & 0xFF;
                    System.out.println("COSMOS_SMOKE: Mars night lightmap red " + sunlitGround);
                    require(sunlitGround < 96, "Mars ground must be dark at night, lightmap red " + sunlitGround);
                    capture("48-mars-night.png");
                }
                if (ticks == 286) server(player -> player.getServer().overworld().setDayTime(marsClockBefore));
                if (ticks > 292 && queuedCapture == null) { stage = "sky".equals(System.getProperty("beyondthecosmos.smoke.only")) ? 121 : 107; ticks = 0; }
            }
            case 107 -> {
                liveControls = ticks >= 120 && ticks < 175;
                walking = ticks >= 120 && ticks < 175;
                if (ticks == 1) {
                    var view = new Matrix4f().rotateY(0.7f).rotateX(-0.3f);
                    var projection = new Matrix4f().perspective(1.2f, 16 / 9f, 0.05f, 400).translate(0.04f, -0.03f, 0);
                    var eye = new Matrix4f(projection).mul(view).invert().transform(new Vector4f(0, 0, 1, 0));
                    var expected = new Matrix4f(view).invert().transformPosition(new Vector3f(-0.04f, 0.03f, 0));
                    double error = new Vector3f(eye.x / eye.w, eye.y / eye.w, eye.z / eye.w).distance(expected);
                    System.out.println("COSMOS_SMOKE: dust devil eye unprojection error " + error);
                    require(error < 1.0E-4, "The dust devil must be traced from the bobbing eye: error " + error);
                    var test = new MarsDustDevils.Devil(0, 0, 0, 0, 1000, 3000, 3, 60, 1);
                    for (long t = 1010; t < 2990; t += 10)
                        require(test.strength(t) > 0 && test.strength(t) <= 1, "A dust devil's strength must stay up all its life: " + test.strength(t) + " at " + t);
                    require(test.strength(1500) == 1 && test.strength(2900) == 1, "A dust devil must hold full strength between building up and dying away");
                    var natural = MarsDustDevils.around(0, 0, game.level.getGameTime(), 20_000);
                    long shortest = Long.MAX_VALUE, longest = 0;
                    for (var devil : natural) { shortest = Math.min(shortest, devil.end() - devil.start()); longest = Math.max(longest, devil.end() - devil.start()); }
                    System.out.println("COSMOS_SMOKE: " + natural.size() + " random dust devils, lasting " + shortest / 20 + " to " + longest / 20 + " seconds");
                    require(natural.size() > 20 && shortest >= 400 && longest <= 3600 && longest - shortest > 600, "Random dust devils must last a random 20 seconds to 3 minutes");
                }
                if (ticks == 1) server(player -> {
                    var mars = player.getServer().getLevel(CelestialBodies.MARS_DIMENSION);
                    Vec3 at = MarsGameTests.surfaceAt(42, 118);
                    mars.getChunk(BlockPos.containing(at));
                    int ground = mars.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                    Vec3 eye = new Vec3(at.x, ground + 3, at.z);
                    player.getAbilities().flying = true; player.onUpdateAbilities();
                    look(player, eye, eye.add(40, 15, 6));
                    player.getServer().overworld().setDayTime(marsDay);
                });
                if (pending != null && pending.isDone()) done();
                long now = game.level.getGameTime();
                if (ticks == 50) {
                    var natural = MarsDustDevils.around(game.player.getX(), game.player.getZ(), now, 2000);
                    System.out.println("COSMOS_SMOKE: natural dust devils within 2 km now: " + natural.size());
                    MarsDustDevils.force(game.player.getX() + 18, game.player.getZ() + 3, now, 2000, 3.2f, 64);
                }
                if (ticks == 145) {
                    System.out.println("COSMOS_SMOKE: dust devils drawn " + MarsDustDevils.visible() + ", " + game.getFps() + " fps near one"
                            + ", nearness " + MarsDustDevils.nearness() + ", fog end " + RenderSystem.getShaderFogEnd()
                            + ", on ground " + game.player.onGround());
                    require(MarsDustDevils.visible() > 0, "A dust devil must be drawn");
                    capture("57-dust-devil-near.png");
                }
                if (ticks == 120) {
                    game.options.bobView().set(true);
                    game.player.getAbilities().flying = false;
                    server(player -> { player.getAbilities().flying = false; player.onUpdateAbilities(); });
                }
                game.options.keyUp.setDown(ticks > 150 && ticks < 166);
                if (ticks == 160) {
                    Vec3 eyeOffset = MarsDustDevils.lastEye();
                    System.out.println("COSMOS_SMOKE: walking past a dust devil, bobbing eye offset " + eyeOffset + " (" + eyeOffset.length() + "), on ground "
                            + game.player.onGround() + ", flying " + game.player.getAbilities().flying + ", bob " + game.player.bob + ", walked " + game.player.walkDist
                            + ", bobView " + game.options.bobView().get() + ", screen " + game.screen
                            + ", devils drawn " + MarsDustDevils.visible() + ", nearness " + MarsDustDevils.nearness()
                            + ", fog end " + RenderSystem.getShaderFogEnd());
                    require(eyeOffset.length() < 0.5, "The bobbing eye must stay near the camera: " + eyeOffset);
                    capture("57b-dust-devil-walking.png");
                }
                if (ticks == 170) {
                    MarsDustDevils.clearForced();
                    server(player -> {
                        var server = player.getServer();
                        var source = server.createCommandSourceStack().withEntity(player).withLevel(player.serverLevel())
                                .withPosition(player.position()).withRotation(player.getRotationVector());
                        server.getCommands().performPrefixedCommand(source, "dustdevil 90 300");
                    });
                }
                if (ticks == 200) {
                    var raised = MarsDustDevils.around(game.player.getX(), game.player.getZ(), now, 120).stream()
                            .filter(devil -> Math.abs(Math.hypot(devil.x(now) - game.player.getX(), devil.z(now) - game.player.getZ()) - 90) < 6).count();
                    System.out.println("COSMOS_SMOKE: /dustdevil 90 raised " + raised + " devil(s) 90 blocks ahead");
                    require(raised > 0, "/dustdevil must raise a dust devil where asked");
                }
                if (ticks == 280) capture("58-dust-devil-far.png");
                if (ticks == 284) server(player -> player.getServer().getCommands().performPrefixedCommand(
                        player.getServer().createCommandSourceStack().withLevel(player.serverLevel()), "dustdevil clear"));
                if (ticks == 290) {
                    long cleared = MarsDustDevils.around(game.player.getX(), game.player.getZ(), now, 120).stream()
                            .filter(devil -> Math.abs(Math.hypot(devil.x(now) - game.player.getX(), devil.z(now) - game.player.getZ()) - 90) < 6).count();
                    require(cleared == 0, "/dustdevil clear must take the raised dust devil away");
                    MarsDustDevils.clearForced();
                    MarsDustDevils.force(game.player.getX() + 1, game.player.getZ() + 1, now, 2000, 3.5f, 70);
                }
                if (ticks == 380) {
                    float near = MarsDustDevils.nearness();
                    System.out.println("COSMOS_SMOKE: inside a dust devil: nearness " + near + ", specks " + MarsDustStormEffects.specks()
                            + ", " + game.getFps() + " fps");
                    require(near > 0.8f, "Standing in a dust devil must count as inside it: " + near);
                    require(MarsDustStormEffects.specks() > 50, "A dust devil must whirl grit round the player");
                    capture("59-dust-devil-inside.png");
                }
                if (ticks == 1) { deathAt = 0; respawnedAt = 0; }
                if (ticks == 392) server(player -> player.kill());
                if (ticks > 392 && deathAt == 0 && game.player.isDeadOrDying()) deathAt = ticks;
                if (deathAt > 0 && respawnedAt == 0 && ticks == deathAt + 10) {
                    float near = MarsDustDevils.nearness();
                    System.out.println("COSMOS_SMOKE: died in a dust devil: nearness " + near + ", screen " + game.screen
                            + ", dimension " + game.level.dimension().location());
                    require(near == 0, "The view must stop shaking when the player dies in a dust devil: nearness " + near);
                    game.player.respawn();
                    game.setScreen(null);
                    respawnedAt = ticks;
                }
                if (respawnedAt > 0 && ticks == respawnedAt + 40) {
                    float near = MarsDustDevils.nearness();
                    System.out.println("COSMOS_SMOKE: respawned after dying in a dust devil: nearness " + near + ", alive " + game.player.isAlive()
                            + ", dimension " + game.level.dimension().location());
                    require(near == 0 && game.player.isAlive(), "The view must stay still after respawning: nearness " + near);
                    server(player -> {
                        var mars = player.getServer().getLevel(CelestialBodies.MARS_DIMENSION);
                        Vec3 at = MarsGameTests.surfaceAt(42, 118);
                        mars.getChunk(BlockPos.containing(at));
                        int ground = mars.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                        player.teleportTo(mars, at.x, ground + 3, at.z, 0, 0);
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                    });
                }
                if (respawnedAt > 0 && ticks > respawnedAt + 60 && ready(CelestialBodies.MARS_DIMENSION) && queuedCapture == null) {
                    MarsDustDevils.clearForced();
                    stage = 105; ticks = 0;
                }
                require(ticks < 1200, "Dying in a dust devil never came back to Mars (died at " + deathAt + ", respawned at " + respawnedAt + ")");
            }
            case 108 -> {
                liveControls = false;
                if (ticks == 1 || ticks == 121) {
                    boolean earthView = ticks == 1;
                    server(player -> {
                        player.stopRiding();
                        var space = player.getServer().getLevel(CelestialBodies.SPACE);
                        double time = space.getGameTime() + 40;
                        Vec3 target, eye;
                        if (earthView) {
                            target = CelestialBodies.EARTH.center(time);
                            eye = target.add(4000 * GROWN, 0, 0);
                        } else {
                            Vec3 moon = CelestialBodies.MOON.center(time);
                            target = CelestialBodies.EARTH.center(time);
                            eye = moon.add(moon.subtract(target).normalize().scale(1500 * GROWN)).add(0, 300 * GROWN, 0);
                        }
                        lookTrue(player, eye, target);
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 60 || ticks == 180) server(player -> look(player, player.position(),
                        CelestialBodies.EARTH.center(player.level().getGameTime())));
                if (ticks == 100 && ready(CelestialBodies.SPACE)) capture("60-earth-axial-tilt.png");
                if (ticks == 220 && ready(CelestialBodies.SPACE)) capture("61-earth-from-beyond-the-moon.png");
                if (ticks > 230 && queuedCapture == null) { stage = shelvedTested() ? 109 : 110; ticks = 0; auroraShotAt = 0; }
                require(ticks < 600, "The tilt views never loaded");
            }
            case 109 -> {
                liveControls = true;
                if (ticks == 1) server(player -> {
                    var space = player.getServer().getLevel(CelestialBodies.SPACE);
                    double time = space.getGameTime();
                    var frame = CelestialBodies.EARTH.frameAt(4200, -1300, time);
                    Vec3 at = CelestialBodies.EARTH.spacePosition(new Vec3(4200, CelestialBodies.EARTH.exitAltitude() + 40 * CelestialBodies.EARTH.surfaceScale(), -1300), time);
                    player.teleportTo(space, at.x, at.y, at.z, 0, 0);
                    var craft = SpacecraftContent.PATHFINDER.get().create(space);
                    craft.moveTo(at.x, at.y - 1, at.z, 0, 0);
                    craft.setAttitude(CraftTravel.toSpace(frame).mul(PathfinderEntity.level(0)));
                    space.addFreshEntity(craft);
                    spacecraftId = craft.getUUID();
                    require(player.startRiding(craft, true), "The pilot could not board in space");
                });
                if (pending != null && pending.isDone()) done();
                var craft = clientCraft();
                game.options.keyShift.setDown(ticks >= 60 && ticks <= 62);
                if (ticks >= 58 && ticks < 70 && craft != null) {
                    var serverCraft = game.getSingleplayerServer().getLevel(CelestialBodies.SPACE).getEntity(spacecraftId);
                    System.out.println("COSMOS_SMOKE: seat exit tick " + ticks + ": model " + craft.worldToModel(game.player.position())
                            + " riding " + game.player.isPassenger() + " client craft " + craft.position()
                            + " server craft " + (serverCraft == null ? "none" : serverCraft.position() + " v " + serverCraft.getDeltaMovement()));
                }
                if (ticks >= 70 && craft != null && ticks % 10 == 0) {
                    Vec3 local = craft.worldToModel(game.player.position());
                    System.out.println("COSMOS_SMOKE: out of the seat in space, tick " + ticks + ": model " + local + ", riding " + game.player.isPassenger()
                            + ", craft moved " + craft.position().distanceTo(craft.getBoundingBox().getCenter().subtract(0, 1.5, 0)));
                    require(!game.player.isPassenger(), "Sneak must leave the seat in space");
                    require(local.distanceTo(PathfinderEntity.BOARDING) < 1.0,
                            "Leaving the seat in space must keep the player on the port walkway, moving with the craft: model " + local);
                }
                if (ticks == 120) capture("62-out-of-the-seat-in-space.png");
                if (ticks > 130 && queuedCapture == null) { stage = 110; ticks = 0; auroraShotAt = 0; }
            }
            case 110 -> {
                liveControls = false;
                if (ticks == 1) {
                    int fewest = 99, most = 0;
                    Set<Long> densities = new HashSet<>();
                    for (long seed = 1000; seed < 1200; seed++) {
                        int count = AuroraRenderer.curtainCount(seed);
                        require(count == AuroraRenderer.curtainCount(seed), "An aurora's curtains must be the same for everyone");
                        fewest = Math.min(fewest, count); most = Math.max(most, count);
                        densities.add(Math.round(AuroraRenderer.rayDensity(seed, 0) / 10));
                    }
                    System.out.println("COSMOS_SMOKE: Earth auroras have " + fewest + " to " + most + " curtains, " + densities.size() + " ray densities");
                    require(fewest == 1 && most == 7 && densities.size() > 6, "Earth auroras must vary in curtains and rays");
                }
                if (ticks == 1) server(player -> {
                    var server = player.getServer();
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack()
                            .withLevel(server.getLevel(CelestialBodies.SPACE)), "aurora start 600");
                    player.stopRiding();
                    var earth = server.overworld();
                    earth.setDayTime(18_000);
                    earth.setWeatherParameters(12_000, 0, false, false);
                    earth.getChunk(BlockPos.containing(PAD_CRAFT));
                    int ground = earth.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) PAD_CRAFT.x, (int) PAD_CRAFT.z - 12);
                    Vec3 eye = new Vec3(PAD_CRAFT.x, ground + 2, PAD_CRAFT.z - 12);
                    player.teleportTo(earth, eye.x, eye.y, eye.z, 180, -30);
                    player.getAbilities().flying = true; player.onUpdateAbilities();
                });
                if (pending != null && pending.isDone()) done();
                if (ticks == 40) {
                    long seed = Auroras.seenStart(Auroras.Sky.EARTH);
                    Vec3 curtain = seed == 0 ? new Vec3(0, 0.6, -0.8)
                            : AuroraRenderer.curtainDirection(seed, 0, (game.level.getGameTime() + 60) / 20.0);
                    Vec3 aim = new Vec3(curtain.x, curtain.y - 0.15, curtain.z);
                    server(player -> look(player, player.position(), player.position().add(aim.scale(50))));
                }
                float earthAurora = Auroras.seen(Auroras.Sky.EARTH, game.level.getGameTime());
                float cover = AuroraRenderer.lastCloudCover();
                if (ticks == 1) {
                    game.options.cloudStatus().set(CloudStatus.FANCY);
                    cloudShots = 0;
                    fadedCloudsBefore = AuroraRenderer.fadedCloudDraws();
                }
                if (auroraShotAt == 0 && ticks > 50 && ready(Level.OVERWORLD) && queuedCapture == null) {
                    String shot = (cloudShots & 3) == 0 && cover > 0.85f ? "63a-aurora-clouds-before.png"
                            : (cloudShots & 2) == 0 && cover > 0.3f && cover < 0.5f ? "63b-aurora-clouds-thinning.png" : null;
                    if (shot != null) {
                        cloudShots |= shot.startsWith("63a") ? 1 : 2;
                        System.out.println("COSMOS_SMOKE: aurora " + earthAurora + ", cloud cover " + cover + ", faded cloud draws "
                                + (AuroraRenderer.fadedCloudDraws() - fadedCloudsBefore));
                        capture(shot);
                    }
                }
                if (auroraShotAt == 0 && ticks > 60 && ready(Level.OVERWORLD) && earthAurora > 0.97f && queuedCapture == null) {
                    auroraShotAt = ticks;
                    float drawn = AuroraRenderer.lastEarth();
                    long seed = Auroras.seenStart(Auroras.Sky.EARTH);
                    int faded = AuroraRenderer.fadedCloudDraws() - fadedCloudsBefore;
                    System.out.println("COSMOS_SMOKE: Earth aurora " + earthAurora + ", drawn at " + drawn + ", "
                            + AuroraRenderer.curtainCount(seed) + " curtains, " + game.getFps() + " fps"
                            + ", cloud cover " + cover + ", clouds drawn fading " + faded + " times");
                    if (ShaderPacks.inUse()) {
                        System.out.println("COSMOS_SMOKE: a shader pack draws Earth's sky: the aurora is drawn over it, the clouds stay the pack's");
                        require(drawn > 0.5f, "Under a shader pack the Earth aurora must still be drawn: " + drawn);
                        require(cover == 1, "Under a shader pack the clouds are the pack's own: cover " + cover);
                    } else {
                        require(drawn > 0.5f, "A strong Earth aurora must be drawn over the polar face at night: " + drawn + " (stars "
                                + game.level.getStarBrightness(0) + ", rain " + game.level.getRainLevel(0) + ", day time " + game.level.getDayTime() + ")");
                        require((cloudShots & 2) != 0 && faded > 20, "The clouds must thin away evenly as the aurora brightens: " + faded + " faded draws");
                        require(cover < 0.05f, "A strong aurora must clear the clouds: cover " + cover);
                    }
                    capture("63-aurora-earth.png");
                }
                if (auroraShotAt > 0 && auroraShotAt < 10_000 && ticks == auroraShotAt + 10) server(player -> {
                    var server = player.getServer();
                    var mars = server.getLevel(CelestialBodies.MARS_DIMENSION);
                    Vec3 at = MarsGameTests.surfaceAt(42, 118);
                    mars.getChunk(BlockPos.containing(at));
                    int ground = mars.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                    long time = mars.getGameTime() + 40, darkest = 0;
                    double lowest = 2;
                    for (long day = 0; day < 24_000; day += 200) {
                        double up = marsSky(new Vec3(at.x, ground, at.z), time, day).y;
                        if (up < lowest) { lowest = up; darkest = day; }
                    }
                    server.overworld().setDayTime(darkest);
                    player.teleportTo(mars, at.x, ground + 3, at.z, 0, -30);
                    player.getAbilities().flying = true; player.onUpdateAbilities();
                });
                if (auroraShotAt > 0 && auroraShotAt < 10_000 && ticks == auroraShotAt + 60) server(player -> look(player, player.position(), player.position().add(40, 22, 10)));
                if (auroraShotAt > 0 && auroraShotAt < 10_000 && ticks > auroraShotAt + 90 && ready(CelestialBodies.MARS_DIMENSION)) {
                    float drawn = AuroraRenderer.lastMars();
                    System.out.println("COSMOS_SMOKE: Mars aurora drawn at " + drawn + ", " + game.getFps() + " fps");
                    require(drawn > 0.5f, "A Mars aurora must glow over the night sky (over a shader pack's too): " + drawn);
                    capture("64-aurora-mars.png");
                    auroraShotAt = 10_000 + ticks;
                }
                if (auroraShotAt >= 10_000 && ticks > auroraShotAt - 10_000 + 6 && queuedCapture == null) {
                    server(player -> {
                        var server = player.getServer();
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack()
                                .withLevel(server.getLevel(CelestialBodies.SPACE)), "aurora stop");
                        server.overworld().setDayTime(marsClockBefore);
                    });
                    stage = System.getProperty("beyondthecosmos.smoke.only", "").isEmpty() ? 130 : 40; ticks = 0; nightShot = 0;
                }
                require(ticks < 1600, "The auroras never showed (Earth " + earthAurora + ")");
            }
            case 105 -> {
                liveControls = false;
                var storm = MarsDustStorm.class;
                if (ticks == 1) server(player -> {
                    var server = player.getServer();
                    var mars = server.getLevel(CelestialBodies.MARS_DIMENSION);
                    Vec3 at = MarsGameTests.surfaceAt(42, 118);
                    mars.getChunk(BlockPos.containing(at));
                    int ground = mars.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                    Vec3 eye = new Vec3(at.x, ground + 4, at.z), wind = MarsDustStormEffects.wind(mars.getGameTime());
                    player.getAbilities().flying = true; player.onUpdateAbilities();
                    look(player, eye, eye.add(wind.z * 40 - wind.x * 12, -3, -wind.x * 40 - wind.z * 12));
                    server.overworld().setDayTime(marsDay);
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "duststorm start 180");
                });
                if (pending != null && pending.isDone()) done();
                float seen = MarsDustStorm.seen(game.level.getGameTime());
                if (marsStormAt == 0 && ticks > 40 && ready(CelestialBodies.MARS_DIMENSION) && seen > 0.98f) {
                    marsStormAt = ticks;
                    float light = MarsDimensionEffects.daylight(game.level, 0);
                    System.out.println("COSMOS_SMOKE: Mars dust storm " + seen + " (" + storm.getSimpleName() + "), daylight " + light + " (clear " + marsLight[0] + ")");
                    require(light < marsLight[0] * 0.6f, "A dust storm must dim the day: " + light);
                    int specks = MarsDustStormEffects.specks();
                    System.out.println("COSMOS_SMOKE: dust specks flying " + specks);
                    require(specks > 250, "A full dust storm must blow dust past the camera: " + specks);
                    captureWithGui("50-mars-dust-storm.png");
                }
                if (marsStormAt > 0 && ticks == marsStormAt + 10) server(player -> {
                    var space = player.getServer().getLevel(CelestialBodies.SPACE);
                    double time = space.getGameTime() + 40;
                    Vec3 center = CelestialBodies.MARS.center(time);
                    Vec3 sun = CelestialBodies.sunPosition(time).subtract(center).normalize();
                    Vec3 side = sun.cross(new Vec3(0, 1, 0)).normalize();
                    Vec3 eye = center.add(sun.scale(0.45).add(side.scale(0.85)).add(0, 0.3, 0).normalize().scale(1700 * GROWN));
                    lookTrue(player, eye, center);
                    player.getAbilities().flying = true; player.onUpdateAbilities();
                });
                if (marsStormAt > 0 && ticks == marsStormAt + 60) server(player -> look(player, player.position(), CelestialBodies.MARS.center(player.level().getGameTime())));
                if (marsStormAt > 0 && ticks == marsStormAt + 90 && ready(CelestialBodies.SPACE)) capture("51-mars-dust-storm-from-orbit.png");
                if (marsStormAt > 0 && ticks == marsStormAt + 100) server(player -> {
                    var mars = player.getServer().getLevel(CelestialBodies.MARS_DIMENSION);
                    Vec3 at = MarsGameTests.surfaceAt(42, 118);
                    mars.getChunk(BlockPos.containing(at));
                    int ground = mars.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                    player.teleportTo(mars, at.x, ground + 2, at.z, 0, 0);
                    var server = player.getServer();
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "duststorm stop");
                    server.overworld().setDayTime(marsClockBefore);
                });
                if (marsStormAt > 0 && ticks > marsStormAt + 160 && queuedCapture == null && ready(CelestialBodies.MARS_DIMENSION)) {
                    require(seen < 0.98f, "/duststorm stop must start clearing the storm: " + seen);
                    marsStormAt = 0; stage = 103; ticks = 0;
                }
                require(ticks < 1600, "The dust storm never built up");
            }
            case 103 -> {
                liveControls = true;
                if (ticks == 1) server(player -> {
                    var level = player.serverLevel();
                    var craft = SpacecraftContent.PATHFINDER.get().create(level);
                    craft.moveTo(new Vec3(player.getX(), CelestialBodies.MARS.exitAltitude() - 12, player.getZ()), 0, 0);
                    level.addFreshEntity(craft);
                    spacecraftId = craft.getUUID();
                    require(player.startRiding(craft, true), "The pilot could not board on Mars");
                });
                if (pending != null && pending.isDone()) done();
                boolean aboard = clientCraft() != null && game.player.getVehicle() == clientCraft();
                game.options.keyJump.setDown(aboard && game.level.dimension().equals(CelestialBodies.MARS_DIMENSION));
                if (aboard && game.level.dimension().equals(CelestialBodies.SPACE)) {
                    followTakeoff(CelestialBodies.MARS, clientCraft());
                    if (marsLandedAt >= 0) marsLandedAt = -ticks;
                    if (ticks == -marsLandedAt + 30) {
                        double clearance = takeoffClearance("Mars", CelestialBodies.MARS, clientCraft());
                        System.out.println("COSMOS_SMOKE: took off from Mars; clearance " + clearance + takeoffClock(CelestialBodies.MARS, clientCraft()));
                        require(clearance > CelestialBodies.MARS.entryClearance() && clearance < CelestialBodies.MARS.launchClearance() + 5 + 45 / CelestialBodies.MARS.surfaceScale(),
                                "Take-off from Mars must arrive just above it in space: " + clearance);
                        capture("49-mars-takeoff.png");
                    }
                    if (ticks > -marsLandedAt + 36 && queuedCapture == null) { game.options.keyJump.setDown(false); stage = 106; ticks = 0; hyperStep = 0; }
                }
                require(ticks < 1200, "The shuttle never took off from Mars");
            }
            case 106 -> {
                liveControls = true;
                var craft = clientCraft();
                boolean aboard = craft != null && game.player.getVehicle() == craft;
                float state = craft == null ? 0 : craft.hyperState();
                switch (hyperStep) {
                    case 0 -> {
                        if (ticks == 1) server(player -> aimCraft(player, CelestialBodies.EARTH));
                        if (pending != null && pending.isDone()) done();
                        game.options.keyJump.setDown(ticks > 10 && ticks < 70);
                        if (ticks == 60) {
                            require(state <= 0, "The hyperdrive must not charge beside a world: " + state);
                            hyperJumps = PathfinderEntity.hyperdriveJumps;
                        }
                        if (ticks == 80) {
                            server(player -> {
                                var ship = (PathfinderEntity) player.getVehicle();
                                long time = player.level().getGameTime();
                                Vec3 away = truly(ship.position(), time).subtract(CelestialBodies.MARS.center(time)).normalize();
                                Vec3 center = CelestialBodies.MARS.center(time);
                                double high = CelestialBodies.MARS.entryClearance() + 20_000, along = CelestialBodies.MARS.halfSize() + high;
                                Vec3 there = center.add(away.scale(along));
                                for (int i = 0; i < 40; i++) {
                                    double lacking = high - CelestialBodies.MARS.distanceToSurface(there, time);
                                    if (Math.abs(lacking) < 1) break;
                                    along += lacking;
                                    there = center.add(away.scale(along));
                                }
                                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: the craft put %.0f blocks over Mars (its crossing %.0f over it)",
                                        CelestialBodies.MARS.distanceToSurface(there, time), CelestialBodies.MARS.entryClearance()));
                                Vec3 out = SpaceFrame.of(CelestialBodies.MARS).toLocal(there, time);
                                ship.teleportTo(out.x, out.y, out.z);
                            });
                        }
                        if (ticks == 140) server(player -> aimCraft(player, CelestialBodies.EARTH));
                        if (ticks > 160 && aboard && craft.hyperdriveAim() == CelestialBodies.EARTH && craft.hyperdriveInRange(CelestialBodies.EARTH)) {
                            hyperStep = 1; ticks = 0; hyperFrom = craft.position();
                        }
                        if (ticks == 100 || ticks == 200 || ticks == 400 || ticks == 590) {
                            System.out.println("COSMOS_SMOKE: hyperdrive by Mars, tick " + ticks + " (player's game): aboard " + aboard
                                    + ", aimed at " + aimedAt(craft) + ", Earth in range " + (craft != null && craft.hyperdriveInRange(CelestialBodies.EARTH))
                                    + ", at " + (craft == null ? "-" : craft.position()));
                            server(player -> {
                                if (!(player.getVehicle() instanceof PathfinderEntity ship)) {
                                    System.out.println("COSMOS_SMOKE: hyperdrive by Mars (server): not aboard, riding " + player.getVehicle());
                                    return;
                                }
                                long time = player.level().getGameTime();
                                Vec3 place = truly(ship.position(), time);
                                StringBuilder near = new StringBuilder();
                                for (var body : CelestialBodies.ALL) {
                                    double off = body.distanceToSurface(place, time);
                                    if (off < 3_000_000) near.append(String.format(Locale.ROOT, " %s %.0f (its shell %.0f)", body.id(), off, body.entryClearance()));
                                }
                                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: hyperdrive by Mars (server): aimed at %s, Earth in range %s, Earth %.0f off (at least %.0f), at %s (truly %s); worlds within 3M:%s",
                                        aimedAt(ship), ship.hyperdriveInRange(CelestialBodies.EARTH), CelestialBodies.EARTH.distanceToSurface(place, time),
                                        PathfinderEntity.hyperMinDistance(CelestialBodies.EARTH), ship.position(), place, near));
                            });
                        }
                        require(ticks < 600, "The craft never got clear of Mars for the hyperdrive: aboard " + aboard + ", aimed at "
                                + aimedAt(craft) + ", Earth in range " + (craft != null && craft.hyperdriveInRange(CelestialBodies.EARTH)));
                    }
                    case 1 -> {
                        game.options.keyJump.setDown(true);
                        if (state > 0.75f && state < 1 && hyperShotAt == 0) { hyperShotAt = ticks; captureWithGui("52-hyperdrive-charging.png"); }
                        if (PathfinderEntity.hyperdriveJumps > hyperJumps && state > 1.4f && state < 1.8f && hyperShotAt > 0 && hyperShotAt < 1000) {
                            hyperShotAt = 1000 + ticks; captureWithGui("53-hyperdrive-drop-out.png");
                            hyperDropOut = craft.position();
                        }
                        if (hyperShotAt >= 1000 && ticks > hyperShotAt - 1000 + 40 && queuedCapture == null) {
                            game.options.keyJump.setDown(false);
                            long time = game.level.getGameTime();
                            double clearance = CelestialBodies.EARTH.distanceToSurface(truly(craft.position(), time), time);
                            System.out.println("COSMOS_SMOKE: hyperdrive Mars to Earth: " + (int) hyperFrom.distanceTo(craft.position()) + " blocks in "
                                    + ticks + " ticks, clearance " + clearance + ", aboard " + aboard);
                            require(aboard, "The crew must stay aboard through a hyperdrive jump");
                            double climbed = craft.position().subtract(hyperDropOut).dot(craft.up());
                            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: after the jump the craft drifted %.1f blocks, %.1f of them up",
                                    craft.position().distanceTo(hyperDropOut), climbed));
                            require(climbed < 20, "Space still held after a jump must not climb: climbed " + climbed);
                            require(Math.abs(clearance - PathfinderEntity.hyperStandoff(CelestialBodies.EARTH)) < 60 + 4 * CelestialBodies.EARTH.orbitalVelocity(game.level.getGameTime()).length(), "The jump must drop out near Earth: " + clearance);
                            capture("54-hyperdrive-earth.png");
                            hyperStep = 2; ticks = 0; hyperShotAt = 0;
                        }
                        require(ticks < 600, "The hyperdrive never jumped to Earth (state " + state + ")");
                    }
                    case 2 -> {
                        if (ticks == 1) server(player -> clearWayTo(player, CelestialBodies.MOON));
                        if (ticks == 120) server(player -> aimCraft(player, CelestialBodies.MOON));
                        if (ticks == 126) System.out.println("COSMOS_SMOKE: before the jump from Earth the hyperdrive aims at "
                                + (craft.hyperdriveAim() == null ? "nothing" : craft.hyperdriveAim().id() + (craft.hyperdriveInRange(craft.hyperdriveAim()) ? "" : ", too close")));
                        if (pending != null && pending.isDone()) done();
                        int jumps = PathfinderEntity.hyperdriveJumps;
                        game.options.keyJump.setDown(ticks > 220 && ticks < 260);
                        if (ticks == 300) {
                            require(state == 0 && jumps == hyperJumps + 1, "Letting go of Space must cancel the hyperdrive: state " + state + ", jumps " + jumps);
                            hyperStep = 3; ticks = 0;
                        }
                    }
                    case 3 -> {
                        if (ticks == 1) { server(player -> aimCraft(player, CelestialBodies.MOON)); hyperFrom = craft.position(); }
                        if (pending != null && pending.isDone()) done();
                        game.options.keyJump.setDown(ticks > 5);
                        if (PathfinderEntity.hyperdriveJumps > hyperJumps + 1 && state < 1.5f && state > 1 && hyperShotAt == 0) {
                            hyperShotAt = ticks;
                            game.options.keyJump.setDown(false);
                            double clearance = CelestialBodies.MOON.distanceToSurface(truly(craft.position(), game.level.getGameTime()), game.level.getGameTime());
                            System.out.println("COSMOS_SMOKE: hyperdrive Earth to Moon: " + (int) hyperFrom.distanceTo(craft.position()) + " blocks, clearance " + clearance);
                            require(aboard && Math.abs(clearance - PathfinderEntity.hyperStandoff(CelestialBodies.MOON)) < 60 + 4 * CelestialBodies.MOON.orbitalVelocity(game.level.getGameTime()).length(), "The jump must drop out near the Moon: " + clearance);
                        }
                        if (hyperShotAt > 0 && ticks == hyperShotAt + 24) game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                        if (hyperShotAt > 0 && ticks == hyperShotAt + 30) capture("55-hyperdrive-moon.png");
                        if (hyperShotAt > 0 && ticks > hyperShotAt + 36 && queuedCapture == null) {
                            game.options.keyJump.setDown(false);
                            game.options.setCameraType(CameraType.FIRST_PERSON);
                            hyperShotAt = 0; hyperStep = 4; ticks = 0;
                        }
                        require(ticks < 600, "The hyperdrive never jumped to the Moon (state " + state + ", aimed at "
                                + (craft.hyperdriveAim() == null ? "nothing" : craft.hyperdriveAim().id()) + ")");
                    }
                    case 4 -> {
                        if (ticks == 100) server(player -> clearWayTo(player, CelestialBodies.MARS));
                        if (ticks == 210) { server(player -> aimCraft(player, CelestialBodies.MARS)); hyperFrom = craft.position(); }
                        if (ticks == 216) System.out.println("COSMOS_SMOKE: before the jump from the Moon the hyperdrive aims at "
                                + (craft.hyperdriveAim() == null ? "nothing" : craft.hyperdriveAim().id()));
                        if (pending != null && pending.isDone()) done();
                        game.options.keyJump.setDown(ticks > 220 && hyperShotAt == 0);
                        if (PathfinderEntity.hyperdriveJumps > hyperJumps + 2 && state < 1.5f && state > 1 && hyperShotAt == 0) {
                            hyperShotAt = ticks;
                            double clearance = CelestialBodies.MARS.distanceToSurface(truly(craft.position(), game.level.getGameTime()), game.level.getGameTime());
                            System.out.println("COSMOS_SMOKE: hyperdrive Moon to Mars: " + (int) hyperFrom.distanceTo(craft.position()) + " blocks, clearance " + clearance);
                            require(aboard && Math.abs(clearance - PathfinderEntity.hyperStandoff(CelestialBodies.MARS)) < 60 + 4 * CelestialBodies.MARS.orbitalVelocity(game.level.getGameTime()).length(),
                                    "The jump must drop out near Mars: " + clearance);
                        }
                        if (hyperShotAt > 0 && ticks == hyperShotAt + 30) capture("56-hyperdrive-mars.png");
                        if (hyperShotAt > 0 && ticks == hyperShotAt + 32) {
                            Vec3 toMars = CelestialBodies.MARS.center(game.level.getGameTime()).subtract(truly(game.player.getEyePosition(), game.level.getGameTime())).normalize();
                            viewYaw = (float) Math.toDegrees(Math.atan2(-toMars.x, toMars.z));
                            viewPitch = (float) -Math.toDegrees(Math.asin(toMars.y));
                        }
                        if (hyperShotAt > 0 && ticks == hyperShotAt + 42) {
                            Vec3 toMars = CelestialBodies.MARS.center(game.level.getGameTime()).subtract(truly(game.player.getEyePosition(), game.level.getGameTime())).normalize();
                            double off = Math.toDegrees(Math.acos(Math.clamp(game.player.getViewVector(1).dot(toMars), -1, 1)));
                            System.out.println("COSMOS_SMOKE: after the jump Mars is " + off + " degrees from the middle of the view");
                            require(off < 10, "After the jump to Mars the view must turn to Mars: " + off + " degrees off");
                            capture("56b-hyperdrive-mars-ahead.png");
                        }
                        if (hyperShotAt > 0 && ticks > hyperShotAt + 48 && queuedCapture == null) {
                            System.out.println("COSMOS_SMOKE: hyperdrive refused pilot moves so far " + PathfinderEntity.refusedMoves);
                            hyperShotAt = 0; stage = "mars".equals(System.getProperty("beyondthecosmos.smoke.only")) ? 108 : 150; ticks = 0;
                        }
                        require(ticks < 800, "The hyperdrive never jumped to Mars (state " + state + ")");
                    }
                    default -> {}
                }
            }
            case 125 -> {
                if (ticks == 1) { venusShotAt = 0; server(CosmosClientSmoke::venusPlainsByDay); }
                if (pending != null && pending.isDone()) done();
                boolean edition = editionPack;
                if (venusShotAt == 0 && ticks > 40 && ready(CelestialBodies.VENUS_DIMENSION) && worldTicks > 70) {
                    venusShotAt = ticks;
                    boolean drawing = ShaderPacks.inUse();
                    System.out.println("COSMOS_SMOKE: Venus under the pack: " + (drawing ? "drawing" : "off") + ", edition " + edition
                            + ", daylight " + VenusDimensionEffects.daylight(game.level, 0));
                    if (Boolean.TRUE.equals(shaderPackRun))
                        require(drawing == edition, "On Venus a shader pack must be off, unless it is a Beyond the Cosmos edition: drawing " + drawing);
                    editionLayers = PackSkyLayer.layersDrawn();
                    editionReads = PackSkyLayer.packReads();
                    capture("69-venus-under-pack.png");
                }
                int since = venusShotAt == 0 ? -1 : ticks - venusShotAt;
                if (since == 6) server(player -> look(player, player.position().add(0, 392 - player.getY(), 0), player.position().add(60, 392 - player.getY() - 6, 25)));
                if (since == 50) {
                    double ground = groundBrightness("69-venus-under-pack.png");
                    System.out.println("COSMOS_SMOKE: Venus under the pack: ground brightness " + ground + " of 255");
                    require(ground > 25, "Venus's ground must be lit by day under a pack, not black: brightness " + ground);
                    capture("69b-venus-cloud-deck-under-pack.png");
                }
                if (since == 56) server(player -> look(player, player.position().add(0, venusOverTheTops() - player.getY(), 0),
                        player.position().add(60, venusOverTheTops() - player.getY() + 8, 25)));
                if (since == 100) {
                    if (edition && ShaderPacks.inUse())
                        require(PackSkyLayer.layersDrawn() > editionLayers
                                        && PackSkyLayer.packReads() > editionReads,
                                "On Venus the edition must draw the mod's sky from its texture");
                    capture("69c-venus-cloud-tops-under-pack.png");
                }
                if (since > 110 && queuedCapture == null) {
                    server(player -> { player.getServer().overworld().setDayTime(venusClockBefore); venusClockBefore = -1; });
                    stage = 126; ticks = 0;
                }
                require(ticks < 1200, "Never reached Venus for its sky");
            }
            case 150 -> {
                liveControls = true;
                var craft = clientCraft();
                boolean aboard = craft != null && game.player.getVehicle() == craft;
                float state = craft == null ? 0 : craft.hyperState();
                if (ticks == 1) {
                    venusShotAt = 0; venusAimAt = 0;
                    hyperJumps = PathfinderEntity.hyperdriveJumps;
                    if (!aboard) server(player -> {
                        player.stopRiding();
                        var space = player.getServer().getLevel(CelestialBodies.SPACE);
                        Vec3 out = CelestialBodies.EARTH.center(space.getGameTime()).add(CelestialBodies.EARTH.faceFrame(CubeFace.TOP, space.getGameTime()).up().scale(CelestialBodies.EARTH.halfSize() + PathfinderOrbit.reach(CelestialBodies.EARTH) + 1500));
                        player.teleportTo(space, out.x, out.y + 1, out.z, 0, 0);
                        var ship = SpacecraftContent.PATHFINDER.get().create(space);
                        ship.moveTo(out, 0, 0);
                        space.addFreshEntity(ship);
                        spacecraftId = ship.getUUID();
                        require(player.startRiding(ship, true), "The pilot could not board in space to fly to Venus");
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (venusAimAt == 0 && ticks >= 230 && aboard && game.level.dimension().equals(CelestialBodies.SPACE)) {
                    venusAimAt = ticks; hyperFrom = craft.position();
                    server(player -> aimCraft(player, CelestialBodies.VENUS));
                }
                game.options.keyJump.setDown(venusAimAt > 0 && ticks > venusAimAt + 10 && venusShotAt == 0);
                if (PathfinderEntity.hyperdriveJumps > hyperJumps && state > 1 && state < 1.5f && venusShotAt == 0) {
                    venusShotAt = ticks;
                    game.options.keyJump.setDown(false);
                    double clearance = CelestialBodies.VENUS.distanceToSurface(truly(craft.position(), game.level.getGameTime()), game.level.getGameTime());
                    System.out.println("COSMOS_SMOKE: hyperdrive to Venus: " + (int) hyperFrom.distanceTo(craft.position()) + " blocks, clearance " + clearance);
                    require(aboard && Math.abs(clearance - PathfinderEntity.hyperStandoff(CelestialBodies.VENUS)) < 60 + 4 * CelestialBodies.VENUS.orbitalVelocity(game.level.getGameTime()).length(),
                            "The jump must drop out near Venus: " + clearance);
                }
                if (venusShotAt > 0 && ticks == venusShotAt + 30) capture("70-venus-hyperdrive-arrival.png");
                if (venusShotAt > 0 && ticks > venusShotAt + 36 && queuedCapture == null) { venusShotAt = 0; stage = 151; ticks = 0; }
                require(ticks < 1200, "The hyperdrive never jumped to Venus (state " + state + ", aboard " + aboard + ")");
            }
            case 151 -> {
                liveControls = false;
                if (ticks == 1 || ticks == 101) {
                    boolean terminator = ticks == 101;
                    server(player -> {
                        player.stopRiding();
                        var space = player.getServer().getLevel(CelestialBodies.SPACE);
                        double time = space.getGameTime() + 40;
                        Vec3 center = CelestialBodies.VENUS.center(time);
                        Vec3 sun = CelestialBodies.sunPosition(time).subtract(center).normalize();
                        Vec3 side = sun.cross(new Vec3(0, 1, 0)).normalize();
                        Vec3 from = terminator ? side.add(sun.scale(-0.1)).add(0, 0.2, 0) : sun.scale(0.45).add(side.scale(0.85)).add(0, 0.3, 0);
                        Vec3 eye = center.add(from.normalize().scale((terminator ? 2400 : 3200) * GROWN));
                        lookTrue(player, eye, center);
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 50 || ticks == 150) server(player -> look(player, player.position(), CelestialBodies.VENUS.center(player.level().getGameTime())));
                if (ticks == 90 && ready(CelestialBodies.SPACE)) capture("71-venus-from-orbit.png");
                if (ticks == 190 && ready(CelestialBodies.SPACE)) capture("71b-venus-terminator.png");
                if (ticks > 200 && queuedCapture == null) { stage = 152; ticks = 0; venusCraftAt = 0; venusLandedAt = 0; venusShot = 0; }
                require(ticks < 900, "Venus's orbit views never loaded");
            }
            case 152 -> {
                liveControls = true;
                if (ticks == 1) server(player -> {
                    player.stopRiding();
                    var space = player.getServer().getLevel(CelestialBodies.SPACE);
                    var venus = CelestialBodies.VENUS;
                    double time = space.getGameTime();
                    Vec3 above = venus.center(time).add(0, venus.halfSize() + venus.entryClearance() + 100, 0);
                    toSpace(player, above, 0, 30);
                });
                if (pending != null && pending.isDone()) done();
                if (venusCraftAt == 0 && ticks > 40 && ready(CelestialBodies.SPACE)) {
                    venusCraftAt = ticks;
                    server(player -> {
                        var ship = SpacecraftContent.PATHFINDER.get().create(player.serverLevel());
                        ship.moveTo(player.position().subtract(0, 1, 0), 0, 0);
                        player.serverLevel().addFreshEntity(ship);
                        spacecraftId = ship.getUUID();
                        require(player.startRiding(ship, true), "The pilot could not board above Venus");
                    });
                }
                var craft = clientCraft();
                boolean aboard = craft != null && game.player.getVehicle() == craft;
                PathfinderControls.DESCEND.setDown(aboard && venusShot < 3);
                if (aboard && game.level.dimension().equals(CelestialBodies.VENUS_DIMENSION)) {
                    if (venusLandedAt == 0) { venusLandedAt = ticks; game.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
                    double y = craft.getY(), eye = game.gameRenderer.getMainCamera().getPosition().y;
                    if (venusShot == 0 && ticks > venusLandedAt + 20 && eye < CelestialBodies.VENUS_CLOUD_TOPS - 30 && eye > CelestialBodies.VENUS_CLOUD_BASE + 30) {
                        venusShot = 1;
                        System.out.println("COSMOS_SMOKE: Venus descent in the cloud deck at Y " + y + ", deck " + VenusDimensionEffects.inDeck(eye)
                                + ", daylight " + VenusDimensionEffects.daylight(game.level, 0));
                        require(VenusDimensionEffects.inDeck(eye) > 0.95f, "The shuttle must come down through Venus's cloud deck");
                        capture("72-venus-in-the-cloud-deck.png");
                    }
                    if (venusShot == 1 && queuedCapture == null && eye < CelestialBodies.VENUS_CLOUD_BASE - 50) { venusShot = 2; capture("73-venus-under-the-clouds.png"); }
                    int ground = game.level.getHeight(Heightmap.Types.MOTION_BLOCKING, craft.getBlockX(), craft.getBlockZ());
                    venusMeshedFor = Math.abs(y - venusLastY) < 0.01 ? venusMeshedFor + 1 : 0;
                    venusLastY = y;
                    boolean resting = game.level.getBlockCollisions(craft, craft.getBoundingBox().move(0, -0.1, 0)).iterator().hasNext();
                    if (venusShot == 2 && ticks % 200 == 0) System.out.println("COSMOS_SMOKE: Venus descent at Y " + y + ", ground under the middle " + ground
                            + ", still for " + venusMeshedFor + " ticks, resting " + resting);
                    if (venusShot == 2 && queuedCapture == null && venusMeshedFor > 20 && resting) { venusShot = 3; venusTouchdown = ticks; }
                    if (venusShot == 3 && ticks == venusTouchdown + 30) {
                        Vec3 dir = CelestialBodies.VENUS.bodyDirectionAt(game.player.getX(), game.player.getZ());
                        System.out.println("COSMOS_SMOKE: landed on Venus at " + craft.position() + ", latitude " + Math.toDegrees(Math.asin(dir.y)) + ", ground " + ground);
                        require(dir.y > 0.95, "The shuttle must land where it descended: Venus's north polar region");
                        capture("74-venus-landed.png");
                    }
                    if (venusShot == 3 && ticks > venusTouchdown + 36 && queuedCapture == null) {
                        game.options.setCameraType(CameraType.FIRST_PERSON);
                        PathfinderControls.DESCEND.setDown(false);
                        venusSite = 0; venusShotAt = 0; stage = 153; ticks = 0;
                    }
                }
                if (aboard && ticks % 1000 == 0) System.out.println("COSMOS_SMOKE: Venus descent, tick " + ticks + ": Y " + craft.getY() + " in " + game.level.dimension().location());
                require(ticks < 9600, "The shuttle never landed on Venus (shot " + venusShot + ", aboard " + aboard + ", in " + game.level.dimension().location() + ")");
            }
            case 153 -> {
                liveControls = false;
                double[][] sites = {{22, -35}, {63.2, 3.2}, {1.5, -165.4}, {-14.6, 155.8}, {-2.8, 85.6}, {-56, -6}, {30.5, 11.5}};
                String[] names = {"75-venus-plains", "76-venus-maxwell-montes", "77-venus-maat-mons", "78-venus-diana-chasma",
                        "79-venus-ovda-regio", "80-venus-lava-field", "81-venus-pancake-domes"};
                if (ticks == 1) {
                    double[] site = sites[venusSite];
                    int index = venusSite;
                    server(player -> {
                        player.stopRiding();
                        var server = player.getServer();
                        var level = server.getLevel(CelestialBodies.VENUS_DIMENSION);
                        Vec3 at = VenusGameTests.surfaceAt(site[0], site[1]);
                        var pos = BlockPos.containing(at);
                        level.getChunk(pos);
                        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
                        var top = level.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
                        var column = VenusGeography.at(pos.getX(), pos.getZ());
                        System.out.println("COSMOS_SMOKE: Venus " + names[index] + " at " + pos.getX() + "," + pos.getZ() + " ground " + ground + " top " + top.getBlock() + " " + column);
                        if (index < VenusGameTests.SITES.length) require(VenusGameTests.rightTop(column.region(), top), "Wrong Venus ground at " + names[index] + ": " + top);
                        if (venusClockBefore < 0) venusClockBefore = server.overworld().getDayTime();
                        server.overworld().setDayTime(venusSunTime(new Vec3(at.x, ground, at.z), server.overworld().getGameTime() + 40, 2));
                        Vec3 eye = new Vec3(at.x, ground + 24, at.z), aim = new Vec3(at.x + 70, ground + 4, at.z + 30);
                        if (index == 1 || index == 2) {
                            Vec3 summit = VenusGameTests.surfaceAt(index == 1 ? 65.2 : 0.5, index == 1 ? 4.2 : -165.4);
                            Vec3 toward = new Vec3(summit.x - at.x, 0, summit.z - at.z).normalize();
                            level.getChunk(BlockPos.containing(at.add(toward.scale(80))));
                            int ahead = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x + toward.x * 80), (int) Math.floor(at.z + toward.z * 80));
                            eye = new Vec3(at.x, ground + 10, at.z);
                            aim = new Vec3(at.x + toward.x * 80, ahead + 6, at.z + toward.z * 80);
                        } else if (index == 3) {
                            int steps = 400, rim = 0;
                            Vec3[] line = new Vec3[steps + 1]; double[] h = new double[steps + 1];
                            for (int i = 0; i <= steps; i++) {
                                line[i] = VenusGameTests.surfaceAt(-12.2 - 2.4 * i / steps, 155.8);
                                h[i] = VenusGeography.at(line[i].x, line[i].z).height();
                            }
                            while (rim < steps && h[rim] > h[0] - 25) rim++;
                            int outside = Math.max(0, rim - 2), inside = Math.min(steps, rim + 6);
                            level.getChunk(BlockPos.containing(line[outside])); level.getChunk(BlockPos.containing(line[inside]));
                            eye = new Vec3(line[outside].x, h[outside] + 18, line[outside].z);
                            aim = new Vec3(line[inside].x, h[inside], line[inside].z);
                            System.out.println("COSMOS_SMOKE: Diana Chasma rim at step " + rim + ": " + h[outside] + " down to " + h[inside]);
                        } else if (index == 6) {
                            double[] dome = VenusGeography.domeNear(at.x, at.z);
                            require(dome != null, "Seoritsu Farra must have pancake domes");
                            if (dome != null) {
                                Vec3 center = new Vec3(dome[0], 0, dome[1]), out = new Vec3(at.x - dome[0], 0, at.z - dome[1]);
                                out = out.lengthSqr() < 1 ? new Vec3(1, 0, 0) : out.normalize();
                                Vec3 edge = center.add(out.scale(dome[2] * 1.25)), onTop = center.add(out.scale(dome[2] * 0.35));
                                level.getChunk(BlockPos.containing(edge)); level.getChunk(BlockPos.containing(onTop));
                                int low = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(edge.x), (int) Math.floor(edge.z));
                                int high = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(onTop.x), (int) Math.floor(onTop.z));
                                System.out.println("COSMOS_SMOKE: pancake dome at " + (int) dome[0] + "," + (int) dome[1] + ", radius " + (int) dome[2]
                                        + ": ground " + low + " outside, " + high + " on top");
                                require(high > low + 6, "A pancake dome must stand well above the plain round it: " + low + " to " + high);
                                eye = new Vec3(edge.x, low + 12, edge.z);
                                aim = new Vec3(onTop.x, high - 2, onTop.z);
                            }
                        }
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                        venusShotEye = eye;
                        look(player, eye, aim);
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 20 && venusSite == 0) {
                    var serverPlayer = game.getSingleplayerServer().getPlayerList().getPlayer(game.player.getUUID());
                    double gravity = serverPlayer.getAttributeValue(Attributes.GRAVITY);
                    require(Math.abs(gravity - 0.08 * CelestialBodies.VENUS_GRAVITY) < 1.0E-6, "Venus gravity must be 0.9 g: " + gravity);
                }
                boolean meshed = venusShotEye != null && Math.hypot(game.player.getX() - venusShotEye.x, game.player.getZ() - venusShotEye.z) < 32
                        && game.levelRenderer.hasRenderedAllSections();
                venusMeshedFor = meshed ? venusMeshedFor + 1 : 0;
                if (venusShotAt == 0 && ticks > 40 && venusMeshedFor > 20 && ready(CelestialBodies.VENUS_DIMENSION) && (chunksAround(game.player.blockPosition(), 5) || ticks > 400)) {
                    venusShotAt = ticks;
                    System.out.println("COSMOS_SMOKE: " + names[venusSite] + " daylight " + VenusDimensionEffects.daylight(game.level, 0)
                            + " chunks " + loadedAround(game, 6) + " lightmap " + Integer.toHexString(lightmapSample(game)) + " fps " + game.getFps());
                    capture(names[venusSite] + ".png");
                }
                if (venusShotAt > 0 && ticks > venusShotAt + 6 && queuedCapture == null) {
                    venusShotAt = 0;
                    if (++venusSite >= sites.length) { stage = 154; ticks = 0; } else ticks = 0;
                }
                require(ticks < 1200, "Venus shot never loaded: " + names[Math.min(venusSite, names.length - 1)] + " player " + game.player.position() + " eye " + venusShotEye);
            }
            case 154 -> {
                liveControls = false;
                if (ticks == 1) server(player -> {
                    venusPlainsByDay(player);
                    double time = player.getServer().overworld().getGameTime() + 40;
                    Vec3 site = new Vec3(player.getX(), player.getY() - 12, player.getZ());
                    venusDusk = venusSunTime(site, time, 0.02);
                    venusNight = venusSunTime(site, time, -2);
                    System.out.println("COSMOS_SMOKE: Venus day at " + venusDay + ", dusk at " + venusDusk + ", night at " + venusNight);
                });
                if (pending != null && pending.isDone()) done();
                if (ticks == 2) {
                    double ground = groundBrightness("75-venus-plains.png");
                    System.out.println("COSMOS_SMOKE: Venus plains by day: ground brightness " + ground + " of 255");
                    require(ground > 25, "Venus's ground must be lit by day, not black: brightness " + ground + " in 75-venus-plains.png");
                }
                if (ticks == 20) venusDiscs = VenusDimensionEffects.sunDiscsDrawn;
                if (ticks == 30) server(player -> {
                    double time = player.level().getGameTime() + 20;
                    Vec3 local = venusSky(player.position(), time, venusDay);
                    look(player, player.position(), player.position().add(local.x * 100, Math.min(local.y * 100, 40), local.z * 100));
                });
                if (ticks == 70) {
                    venusLight[0] = VenusDimensionEffects.daylight(game.level, 0);
                    venusDryLight = lightmapSample(game);
                    System.out.println("COSMOS_SMOKE: Venus day: daylight " + venusLight[0] + ", sun discs drawn " + (VenusDimensionEffects.sunDiscsDrawn - venusDiscs)
                            + ", lightmap " + Integer.toHexString(venusDryLight) + ", rain " + game.level.getRainLevel(0));
                    require(VenusDimensionEffects.sunDiscsDrawn == venusDiscs, "No direct Sun must show under Venus's clouds");
                    capture("82-venus-day-sky.png");
                }
                if (ticks == 76) server(player -> {
                    player.getServer().overworld().setDayTime(venusDusk);
                    double time = player.level().getGameTime() + 20;
                    Vec3 local = venusSky(player.position(), time, venusDusk);
                    look(player, player.position(), player.position().add(local.x * 100, 6, local.z * 100));
                });
                if (ticks == 130) { venusLight[1] = VenusDimensionEffects.daylight(game.level, 0); capture("83-venus-dusk.png"); }
                if (ticks == 136) server(player -> player.getServer().overworld().setDayTime(venusNight));
                if (ticks == 190) {
                    venusLight[2] = VenusDimensionEffects.daylight(game.level, 0);
                    int ground = lightmapSample(game) & 0xFF;
                    System.out.println("COSMOS_SMOKE: Venus daylight day " + venusLight[0] + ", dusk " + venusLight[1] + ", night " + venusLight[2] + "; night lightmap red " + ground);
                    require(venusLight[0] > 0.4f && venusLight[0] < 0.7f, "Venus's daylight under the clouds must be dim and diffuse: " + venusLight[0]);
                    require(venusLight[2] < 0.06f && venusLight[1] > venusLight[2] && venusLight[1] < venusLight[0],
                            "Venus's daylight must follow its Sun: day " + venusLight[0] + ", dusk " + venusLight[1] + ", night " + venusLight[2]);
                    require(ground < 96, "Venus's ground must be dark at night, lightmap red " + ground);
                    capture("84-venus-night.png");
                }
                if (ticks == 196) { venusRainAt = 0; server(player -> player.getServer().overworld().setDayTime(venusDay)); }
                if (ticks > 200 && venusRainAt == 0 && queuedCapture == null && Math.floorMod(game.level.getDayTime() - venusDay, 48_000L) < 400) {
                    venusRainAt = ticks;
                    venusRain = game.level.getRainLevel(1);
                    venusThunder = venusRain > 0 ? game.level.getThunderLevel(1) / venusRain : 0;
                    game.level.setRainLevel(0);
                    game.level.setThunderLevel(0);
                }
                int sinceRain = venusRainAt == 0 ? -1 : ticks - venusRainAt;
                if (sinceRain == 4) {
                    venusDryLight = lightmapSample(game);
                    game.level.setRainLevel(1);
                    game.level.setThunderLevel(1);
                }
                if (sinceRain == 8) {
                    int wet = lightmapSample(game);
                    int[] dry = {venusDryLight & 0xFF, venusDryLight >> 8 & 0xFF, venusDryLight >> 16 & 0xFF}, storm = {wet & 0xFF, wet >> 8 & 0xFF, wet >> 16 & 0xFF};
                    System.out.println("COSMOS_SMOKE: Venus day in Earth's thunderstorm: lightmap " + Integer.toHexString(wet) + " (dry " + Integer.toHexString(venusDryLight)
                            + "), rain " + game.level.getRainLevel(0) + ", daylight " + VenusDimensionEffects.daylight(game.level, 0)
                            + " (the world's own rain " + venusRain + ", thunder " + venusThunder + ")");
                    require(storm[0] > storm[1] && storm[1] > storm[2], "Venus's daylight must stay yellow-orange in Earth's rain: lightmap " + Integer.toHexString(wet));
                    for (int i = 0; i < 3; i++)
                        require(Math.abs(storm[i] - dry[i]) <= 4, "Earth's rain must not change Venus's daylight: lightmap " + Integer.toHexString(wet) + ", dry " + Integer.toHexString(venusDryLight));
                    capture("84b-venus-day-in-earths-rain.png");
                }
                if (sinceRain > 8 && queuedCapture == null) {
                    game.level.setRainLevel(venusRain);
                    game.level.setThunderLevel(venusThunder);
                    stage = 155; ticks = 0;
                }
                require(ticks < 900, "Venus's clock never came back to day for the weather check (day time " + game.level.getDayTime() + ")");
            }
            case 155 -> {
                liveControls = false;
                if (ticks == 1) {
                    venusCloudsDrawn = VenusVolumetricClouds.drawn();
                    server(player -> {
                        player.getServer().overworld().setDayTime(venusDay);
                        look(player, player.position(), player.position().add(20, 100, 8));
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 50) capture("85a-venus-overcast-from-the-ground.png");
                if (ticks == 56) server(player -> look(player, new Vec3(player.getX(), 300, player.getZ()), new Vec3(player.getX() + 60, 330, player.getZ() + 25)));
                if (ticks == 100) capture("85-venus-below-the-cloud-deck.png");
                if (ticks == 106) server(player -> look(player, new Vec3(player.getX(), 400, player.getZ()), new Vec3(player.getX() + 60, 396, player.getZ() + 25)));
                if (ticks == 150) {
                    float deck = VenusDimensionEffects.inDeck(game.gameRenderer.getMainCamera().getPosition().y);
                    require(deck > 0.95f, "Y 400 must be inside Venus's cloud deck: " + deck);
                    capture("86-venus-inside-the-cloud-deck.png");
                }
                if (ticks == 156) {
                    venusDiscs = VenusDimensionEffects.sunDiscsDrawn;
                    server(player -> {
                        double time = player.level().getGameTime() + 20;
                        Vec3 eye = new Vec3(player.getX(), venusOverTheTops(), player.getZ());
                        Vec3 local = venusSky(eye, time, venusDay);
                        look(player, eye, eye.add(local.x * 100, 22, local.z * 100));
                    });
                }
                if (ticks == 170) VenusVolumetricClouds.startTiming();
                if (ticks == 210) {
                    int discs = VenusDimensionEffects.sunDiscsDrawn - venusDiscs;
                    float open = VenusDimensionEffects.lastSunDisc;
                    System.out.println("COSMOS_SMOKE: over Venus's cloud tops: sun discs drawn " + discs + ", open sky " + open
                            + ", daylight " + VenusDimensionEffects.daylight(game.level, 0));
                    require(ShaderPacks.inUse() || discs > 10 && open > 0.3f, "Over the cloud tops the Sun must come out");
                    capture("87-venus-above-the-clouds.png");
                }
                if (ticks == 216) server(player -> {
                    double time = player.level().getGameTime() + 20;
                    Vec3 eye = player.getEyePosition();
                    Vec3 local = venusSky(eye, time, venusDay);
                    look(player, player.position(), player.position().add(-local.z * 100, -45, local.x * 100));
                });
                if (ticks == 260) {
                    double millis = VenusVolumetricClouds.averageMillis();
                    int frames = VenusVolumetricClouds.timedFrames(), drawn = VenusVolumetricClouds.drawn() - venusCloudsDrawn;
                    System.out.println("COSMOS_SMOKE: Venus's volumetric clouds: " + drawn + " frames drawn, GPU time "
                            + String.format("%.2f", millis) + " ms a frame (" + frames + " frames timed)");
                    require(drawn > 100, "Venus's volumetric clouds must be drawn up through the cloud deck: " + drawn + " frames");
                    require(frames < 10 || millis < 8, "Venus's volumetric clouds must stay cheap: " + millis + " ms a frame on the graphics card");
                    capture("87b-venus-sea-of-cloud-tops.png");
                }
                if (ticks == 280) {
                    String[][] shots = {{"85a-venus-overcast-from-the-ground.png", "0", "0.6", "0.42"}, {"85-venus-below-the-cloud-deck.png", "0", "0.6", "0.45"},
                            {"86-venus-inside-the-cloud-deck.png", "0", "1", "0.13"}, {"87b-venus-sea-of-cloud-tops.png", "0.45", "1", "0.3"}};
                    for (String[] shot : shots) {
                        double[] measured = texture(shot[0], Double.parseDouble(shot[1]), Double.parseDouble(shot[2]));
                        System.out.println("COSMOS_SMOKE: Venus cloud texture in " + shot[0] + ": " + (measured == null ? "unreadable"
                                : String.format("mean %.1f, texture %.2f", measured[0], measured[1])));
                        require(measured != null && measured[1] > Double.parseDouble(shot[3]),
                                "Venus's cloud deck must show real cloud in " + shot[0] + ", not a flat fog: texture " + (measured == null ? "unreadable" : measured[1]));
                    }
                }
                if (ticks == 284) CosmosClientConfig.VENUS_VOLUMETRIC_CLOUDS.set(false);
                if (ticks == 290) venusCloudsDrawn = VenusVolumetricClouds.drawn();
                if (ticks == 300) {
                    int drawn = VenusVolumetricClouds.drawn() - venusCloudsDrawn;
                    require(drawn == 0 && !VenusVolumetricClouds.active(),
                            "Switched off in the settings, Venus's volumetric clouds must not be drawn: " + drawn + " frames");
                    CosmosClientConfig.VENUS_VOLUMETRIC_CLOUDS.set(true);
                    venusCloudsDrawn = VenusVolumetricClouds.drawn();
                }
                if (ticks == 310) {
                    int drawn = VenusVolumetricClouds.drawn() - venusCloudsDrawn;
                    System.out.println("COSMOS_SMOKE: Venus's volumetric clouds switched off and back on in the settings: drawn again in " + drawn + " frames");
                    require(drawn > 5, "Switched back on, Venus's volumetric clouds must be drawn again: " + drawn + " frames");
                }
                if (ticks > 312 && queuedCapture == null) { stage = 159; ticks = 0; }
            }
            case 159 -> {
                liveControls = false;
                int step = ticks / 40, phase = ticks % 40;
                if (step >= VENUS_CLIMB.length) {
                    if (ticks == VENUS_CLIMB.length * 40) {
                        StringBuilder seen = new StringBuilder();
                        for (int i = 0; i < VENUS_CLIMB.length; i++) seen.append(i == 0 ? "" : ", ").append("Y ").append(venusClimbHeight(i)).append(": ").append(String.format("%.1f", venusClimbSeen[i]))
                                .append(String.format(" (lower half %.0f bright, space's view %.2f)", venusClimbShell[i], venusClimbCovered[i]));
                        System.out.println("COSMOS_SMOKE: Venus's clouds climbing through the deck (mean difference they make, of 255; over the deck, in the lower half of the view): " + seen);
                        for (int i = 0; i < VENUS_CLIMB.length; i++) {
                            int y = venusClimbHeight(i);
                            if (venusClimbCovered[i] > 0.5) {
                                require(venusClimbShell[i] > 60, "Near the exit, at Y " + y + ", space's view of Venus's cloud tops must fill the lower half of the view: "
                                        + "its brightness there is " + venusClimbShell[i] + " (more than 60)");
                                continue;
                            }
                            double least = y < CelestialBodies.VENUS_CLOUD_BASE ? 5 : y < CelestialBodies.VENUS_CLOUD_TOPS ? 3
                                    : y < CelestialBodies.VENUS_CLOUD_TOPS + 100 ? 8 : 5;
                            require(venusClimbSeen[i] > least, "Venus's clouds must stay in view at Y " + y + ": they make a difference of " + venusClimbSeen[i] + " (at least " + least + ")");
                        }
                        StringBuilder horizon = new StringBuilder();
                        for (int i = 0; i < VENUS_CLIMB.length; i++)
                            if (venusClimbHeight(i) < CelestialBodies.VENUS_CLOUD_BASE)
                                horizon.append(horizon.isEmpty() ? "" : ", ").append("Y ").append(venusClimbHeight(i)).append(": ").append(String.format("%.1f", venusClimbHorizon[i]));
                        System.out.println("COSMOS_SMOKE: Venus's clouds just above the horizon under the deck: " + horizon);
                        for (int i = 0; i < VENUS_CLIMB.length; i++) {
                            int y = venusClimbHeight(i);
                            if (y < CelestialBodies.VENUS_CLOUD_BASE)
                                require(venusClimbHorizon[i] > 2, "Under the deck Venus's clouds must reach down toward the horizon at Y " + y
                                        + ", not stop short of it: just above it they make a difference of " + venusClimbHorizon[i] + " (at least 2)");
                        }
                    }
                    if (queuedCapture == null) { stage = 156; ticks = 0; venusLandedAt = 0; }
                    break;
                }
                int y = venusClimbHeight(step);
                if (phase == 1) server(player -> {
                    double time = player.level().getGameTime() + 20;
                    Vec3 eye = new Vec3(player.getX(), y, player.getZ());
                    Vec3 local = venusSky(eye, time, venusDay);
                    look(player, eye, eye.add(local.x * 100, 0, local.z * 100));
                });
                if (pending != null && pending.isDone()) done();
                if (phase == 30) {
                    venusClimbOn = Screenshot.takeScreenshot(game.getMainRenderTarget());
                    CosmosClientConfig.VENUS_VOLUMETRIC_CLOUDS.set(false);
                }
                if (phase == 36) {
                    try (var on = venusClimbOn; var off = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
                        venusClimbSeen[step] = frameDifference(on, off, y > CelestialBodies.VENUS_CLOUD_TOPS ? 0.5 : 0, 1);
                        venusClimbHorizon[step] = frameDifference(on, off, 0.38, 0.48);
                        venusClimbShell[step] = frameBrightness(on, 0.5, 1);
                        venusClimbCovered[step] = ExitView.share();
                        Path saved = game.gameDirectory.toPath().resolve("screenshots").resolve("88v-venus-climb-y" + y + ".png");
                        Files.createDirectories(saved.getParent());
                        on.writeToFile(saved);
                        CAPTURES.incrementAndGet();
                    }
                    venusClimbOn = null;
                    CosmosClientConfig.VENUS_VOLUMETRIC_CLOUDS.set(true);
                }
            }
            case 156 -> {
                liveControls = true;
                if (ticks == 1) server(player -> {
                    var level = player.serverLevel();
                    var ship = SpacecraftContent.PATHFINDER.get().create(level);
                    ship.moveTo(new Vec3(player.getX(), CelestialBodies.VENUS.exitAltitude() - 12, player.getZ()), 0, 0);
                    level.addFreshEntity(ship);
                    spacecraftId = ship.getUUID();
                    require(player.startRiding(ship, true), "The pilot could not board on Venus");
                });
                if (pending != null && pending.isDone()) done();
                var craft = clientCraft();
                boolean aboard = craft != null && game.player.getVehicle() == craft;
                game.options.keyJump.setDown(aboard && game.level.dimension().equals(CelestialBodies.VENUS_DIMENSION));
                if (aboard && game.level.dimension().equals(CelestialBodies.SPACE)) {
                    followTakeoff(CelestialBodies.VENUS, craft);
                    if (venusLandedAt == 0) { venusLandedAt = ticks; game.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
                    if (ticks == venusLandedAt + 30) {
                        double clearance = takeoffClearance("Venus", CelestialBodies.VENUS, craft);
                        double tops = (CelestialBodies.VENUS_CLOUD_TOPS - CelestialBody.SURFACE_DATUM) / CelestialBodies.VENUS.surfaceScale();
                        System.out.println("COSMOS_SMOKE: took off from Venus; clearance " + clearance + " (cloud tops " + tops + ")" + takeoffClock(CelestialBodies.VENUS, craft));
                        require(clearance > CelestialBodies.VENUS.entryClearance() && clearance < CelestialBodies.VENUS.launchClearance() + 5 + 45 / CelestialBodies.VENUS.surfaceScale() && clearance > tops,
                                "Take-off from Venus must arrive just above it and its clouds in space: " + clearance);
                        capture("88-venus-takeoff.png");
                    }
                    if (ticks > venusLandedAt + 36 && queuedCapture == null) {
                        game.options.keyJump.setDown(false);
                        game.options.setCameraType(CameraType.FIRST_PERSON);
                        stage = 157; ticks = 0;
                    }
                }
                require(ticks < 1200, "The shuttle never took off from Venus");
            }
            case 157 -> {
                liveControls = false;
                boolean venusOnly = "venus".equals(System.getProperty("beyondthecosmos.smoke.only")) || "venusclouds".equals(System.getProperty("beyondthecosmos.smoke.only"));
                if (ticks == 1) server(player -> {
                    if (venusClockBefore >= 0) { player.getServer().overworld().setDayTime(venusClockBefore); venusClockBefore = -1; }
                    if (venusOnly) {
                        player.stopRiding();
                        var earth = player.getServer().overworld();
                        earth.getChunk(4200 >> 4, -1300 >> 4);
                        int ground = earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4200, -1300);
                        player.teleportTo(earth, 4200.5, ground + 20, -1300.5, 0, 0);
                    }
                });
                if (pending != null && pending.isDone()) done();
                if (!venusOnly) { if (ticks > 3) { stage = 160; ticks = 0; } }
                else if (ticks > 100 && ready(Level.OVERWORLD)) { stage = 40; ticks = 0; }
                require(ticks < 1200, "Never got back from Venus");
            }
            case 126 -> {
                if (ticks == 1) { mercuryShotAt = 0; server(CosmosClientSmoke::mercuryPlainsByDay); }
                if (pending != null && pending.isDone()) done();
                boolean edition = editionPack;
                if (mercuryShotAt == 0 && ticks > 40 && ready(CelestialBodies.MERCURY_DIMENSION) && worldTicks > 70) {
                    mercuryShotAt = ticks;
                    boolean drawing = ShaderPacks.inUse();
                    System.out.println("COSMOS_SMOKE: Mercury under the pack: " + (drawing ? "drawing" : "off") + ", edition " + edition
                            + ", daylight " + MercuryDimensionEffects.daylight(game.level, 0));
                    if (Boolean.TRUE.equals(shaderPackRun))
                        require(drawing == edition, "On Mercury a shader pack must be off, unless it is a Beyond the Cosmos edition: drawing " + drawing);
                    editionLayers = PackSkyLayer.layersDrawn();
                    editionReads = PackSkyLayer.packReads();
                    capture("69d-mercury-under-pack.png");
                }
                int since = mercuryShotAt == 0 ? -1 : ticks - mercuryShotAt;
                if (since == 6) {
                    Vec3 sun = ShaderPacks.inUse()
                            ? PackSky.packSun(game.level.getTimeOfDay(0)) : null;
                    server(player -> {
                        Vec3 toward = sun;
                        if (toward == null) {
                            double time = player.level().getGameTime() + 20;
                            Vec3 real = CelestialBodies.mercurySurfaceSun(player.getX(), player.getZ(), time)
                                    .subtract(CelestialBodies.MERCURY.spacePosition(player.position(), time)).normalize();
                            toward = CelestialBodies.MERCURY.frameAt(player.getX(), player.getZ(), time).toSurface(real);
                        }
                        Vec3 level = new Vec3(toward.x, 0, toward.z).lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : new Vec3(toward.x, 0, toward.z).normalize();
                        double up = Math.min(toward.y, 0.75);
                        look(player, player.position(), player.position().add(level.scale(Math.sqrt(1 - up * up) * 100)).add(0, up * 100 - 15, 0));
                    });
                }
                if (since == 50) {
                    double ground = groundBrightness("69d-mercury-under-pack.png");
                    System.out.println("COSMOS_SMOKE: Mercury under the pack: ground brightness " + ground + " of 255");
                    require(ground > 25, "Mercury's ground must be lit by day under a pack, not black: brightness " + ground);
                    capture("69e-mercury-sun-under-pack.png");
                }
                if (since == 60) {
                    if (edition && ShaderPacks.inUse())
                        require(PackSkyLayer.layersDrawn() > editionLayers
                                        && PackSkyLayer.packReads() > editionReads,
                                "On Mercury the edition must draw the mod's sky from its texture");
                }
                if (since > 66 && queuedCapture == null) {
                    MercuryOrbit.clockShift = 0;
                    stage = edition ? 122 : 40; ticks = 0;
                }
                require(ticks < 1200, "Never reached Mercury for its sky");
            }
            case 160 -> {
                liveControls = true;
                var craft = clientCraft();
                boolean aboard = craft != null && game.player.getVehicle() == craft;
                float state = craft == null ? 0 : craft.hyperState();
                if (ticks == 1) {
                    mercuryShotAt = 0; mercuryAimAt = 0;
                    hyperJumps = PathfinderEntity.hyperdriveJumps;
                    server(player -> {
                        var space = player.getServer().getLevel(CelestialBodies.SPACE);
                        if (player.getVehicle() instanceof PathfinderEntity previous) { player.stopRiding(); previous.discard(); }
                        player.stopRiding();
                        Vec3 out = CelestialBodies.EARTH.center(space.getGameTime()).add(CelestialBodies.EARTH.faceFrame(CubeFace.TOP, space.getGameTime()).up()
                                .scale(CelestialBodies.EARTH.halfSize() + PathfinderOrbit.reach(CelestialBodies.EARTH) + 1500));
                        player.teleportTo(space, out.x, out.y + 1, out.z, 0, 0);
                        var ship = SpacecraftContent.PATHFINDER.get().create(space);
                        ship.moveTo(out, 0, 0);
                        space.addFreshEntity(ship);
                        spacecraftId = ship.getUUID();
                        require(player.startRiding(ship, true), "The pilot could not board in space to fly to Mercury");
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (mercuryAimAt == 0 && ticks >= 230 && aboard && game.level.dimension().equals(CelestialBodies.SPACE)) {
                    mercuryAimAt = ticks; hyperFrom = craft.position();
                    server(player -> aimCraft(player, CelestialBodies.MERCURY));
                }
                game.options.keyJump.setDown(mercuryAimAt > 0 && ticks > mercuryAimAt + 10 && mercuryShotAt == 0);
                if (PathfinderEntity.hyperdriveJumps > hyperJumps && state > 1 && state < 1.5f && mercuryShotAt == 0) {
                    mercuryShotAt = ticks;
                    game.options.keyJump.setDown(false);
                    double clearance = CelestialBodies.MERCURY.distanceToSurface(truly(craft.position(), game.level.getGameTime()), game.level.getGameTime());
                    System.out.println("COSMOS_SMOKE: hyperdrive to Mercury: " + (int) hyperFrom.distanceTo(craft.position()) + " blocks, clearance " + clearance);
                    double standoff = PathfinderEntity.hyperStandoff(CelestialBodies.MERCURY), dropped = PathfinderEntity.lastDropOut;
                    double turning = 2 * Math.PI / CelestialBodies.mercurySiderealDay() * (CelestialBodies.MERCURY.halfSize() + standoff);
                    double most = 60 + 4 * CelestialBodies.MERCURY.orbitalVelocity(game.level.getGameTime()).length() + PathfinderEntity.HYPER_FLASH * turning;
                    System.out.println("COSMOS_SMOKE: the server dropped it out at " + dropped + " (meant " + standoff + "); the pilot's game may be " + most + " off");
                    require(Math.abs(dropped - standoff) < 5, "The jump must drop out " + standoff + " blocks from Mercury: " + dropped);
                    require(aboard && Math.abs(clearance - standoff) < most, "The jump must drop out near Mercury in the pilot's game: " + clearance);
                }
                if (mercuryShotAt > 0 && ticks == mercuryShotAt + 30) capture("90-mercury-hyperdrive-arrival.png");
                if (mercuryShotAt > 0 && ticks > mercuryShotAt + 36 && queuedCapture == null) { mercuryShotAt = 0; stage = 161; ticks = 0; }
                require(ticks < 1200, "The hyperdrive never jumped to Mercury (state " + state + ", aboard " + aboard + ")");
            }
            case 161 -> {
                liveControls = false;
                if (ticks == 1 || ticks == 101) {
                    boolean terminator = ticks == 101;
                    server(player -> {
                        player.stopRiding();
                        var space = player.getServer().getLevel(CelestialBodies.SPACE);
                        double time = space.getGameTime() + 40;
                        Vec3 center = CelestialBodies.MERCURY.center(time);
                        Vec3 sun = CelestialBodies.mercurySunPosition(time).subtract(center).normalize();
                        Vec3 side = sun.cross(new Vec3(0, 1, 0)).normalize();
                        Vec3 from = terminator ? side.add(sun.scale(-0.1)).add(0, 0.2, 0) : sun.scale(0.45).add(side.scale(0.85)).add(0, 0.3, 0);
                        Vec3 eye = center.add(from.normalize().scale((terminator ? 980 : 1300) * GROWN));
                        lookTrue(player, eye, center);
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 50 || ticks == 150) server(player -> look(player, player.position(), CelestialBodies.MERCURY.center(player.level().getGameTime())));
                if (ticks == 90 && ready(CelestialBodies.SPACE)) capture("91-mercury-from-orbit.png");
                if (ticks == 190 && ready(CelestialBodies.SPACE)) capture("91b-mercury-terminator.png");
                if (ticks > 200 && queuedCapture == null) { stage = 162; ticks = 0; mercuryCraftAt = 0; mercuryLandedAt = 0; mercuryShot = 0; }
                require(ticks < 900, "Mercury's orbit views never loaded");
            }
            case 162 -> {
                liveControls = true;
                if (ticks == 1) server(player -> {
                    player.stopRiding();
                    var space = player.getServer().getLevel(CelestialBodies.SPACE);
                    var mercury = CelestialBodies.MERCURY;
                    double time = space.getGameTime();
                    Vec3 above = mercury.center(time).add(0, mercury.halfSize() + mercury.entryClearance() + 100, 0);
                    toSpace(player, above, 0, 30);
                });
                if (pending != null && pending.isDone()) done();
                if (mercuryCraftAt == 0 && ticks > 40 && ready(CelestialBodies.SPACE)) {
                    mercuryCraftAt = ticks;
                    crewCrossing();
                    server(player -> {
                        var ship = SpacecraftContent.PATHFINDER.get().create(player.serverLevel());
                        ship.moveTo(player.position().subtract(0, 1, 0), 0, 0);
                        player.serverLevel().addFreshEntity(ship);
                        spacecraftId = ship.getUUID();
                        require(player.startRiding(ship, true), "The pilot could not board above Mercury");
                    });
                }
                var craft = clientCraft();
                boolean aboard = craft != null && game.player.getVehicle() == craft;
                boolean onMercury = game.level.dimension().equals(CelestialBodies.MERCURY_DIMENSION);
                PathfinderControls.DESCEND.setDown(aboard && mercuryShot < 2
                        && (onMercury || HeldWorlds.held(CelestialBodies.MERCURY_DIMENSION) != null));
                if (aboard && onMercury) {
                    if (mercuryLandedAt == 0) {
                        mercuryLandedAt = ticks;
                        requireCrewSwapped("Mercury");
                        game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    }
                    double y = craft.getY();
                    int ground = game.level.getHeight(Heightmap.Types.MOTION_BLOCKING, craft.getBlockX(), craft.getBlockZ());
                    if (mercuryShot == 0 && ticks > mercuryLandedAt + 20 && y < ground + 90) { mercuryShot = 1; capture("92-mercury-descent.png"); }
                    mercuryMeshedFor = Math.abs(y - mercuryLastY) < 0.01 ? mercuryMeshedFor + 1 : 0;
                    mercuryLastY = y;
                    boolean resting = game.level.getBlockCollisions(craft, craft.getBoundingBox().move(0, -0.1, 0)).iterator().hasNext();
                    if (mercuryShot == 1 && queuedCapture == null && mercuryMeshedFor > 20 && resting) { mercuryShot = 2; mercuryTouchdown = ticks; }
                    if (mercuryShot == 2 && ticks == mercuryTouchdown + 30) {
                        Vec3 dir = CelestialBodies.MERCURY.bodyDirectionAt(game.player.getX(), game.player.getZ());
                        System.out.println("COSMOS_SMOKE: landed on Mercury at " + craft.position() + ", latitude " + Math.toDegrees(Math.asin(dir.y)) + ", ground " + ground
                                + ", daylight " + MercuryDimensionEffects.daylight(game.level, 0));
                        require(dir.y > 0.95, "The shuttle must land where it descended: Mercury's north polar region");
                        double time = game.level.getGameTime();
                        Vec3 eye = CelestialBodies.MERCURY.spacePosition(game.player.position(), time), toEarth = CelestialBodies.EARTH.center(time).subtract(eye).normalize();
                        double v = MercuryOrbit.yearAngle(time);
                        double fromSun = Math.toDegrees(Math.acos(Math.clamp(CelestialBodies.mercurySurfaceSun(game.player.getX(), game.player.getZ(), time).subtract(eye).normalize().dot(toEarth), -1, 1)));
                        double fromReal = Math.toDegrees(Math.acos(Math.clamp(new Vec3(-Math.cos(v), 0, -Math.sin(v)).dot(toEarth), -1, 1)));
                        System.out.println("COSMOS_SMOKE: from Mercury Earth stands " + fromSun + " degrees from its Sun (" + fromReal + " from the real Sun's place)");
                        require(Math.abs(fromSun - fromReal) < 25, "Earth must stand where it really is against Mercury's Sun: " + fromSun + " against " + fromReal);
                        capture("93-mercury-landed-north-pole.png");
                    }
                    if (mercuryShot == 2 && ticks > mercuryTouchdown + 36 && queuedCapture == null) {
                        game.options.setCameraType(CameraType.FIRST_PERSON);
                        PathfinderControls.DESCEND.setDown(false);
                        mercurySite = 0; mercuryShotAt = 0; stage = 163; ticks = 0;
                    }
                }
                require(ticks < 3600, "The shuttle never landed on Mercury (shot " + mercuryShot + ", aboard " + aboard + ", in " + game.level.dimension().location() + ")");
            }
            case 163 -> {
                liveControls = false;
                double[][] sites = {{24, 170}, {47.39, 150.74}, {25.2, 57.6}, {56.2, 16.8}, MercuryGameTests.TYAGARAJA, {-50.5, -35.75}, {85.1, -62.6}, {-31.5, -17.3}};
                String[] names = {"94-mercury-caloris-plains", "95-mercury-caloris-montes", "96-mercury-rachmaninoff", "97-mercury-hokusai-rays",
                        "98-mercury-hollows", "99-mercury-discovery-rupes", "100-mercury-prokofiev-ice", "101-mercury-chaotic-terrain"};
                var regions = MERCURY_SITE_REGIONS;
                if (ticks == 1) {
                    double[] site = sites[mercurySite];
                    int index = mercurySite;
                    server(player -> {
                        player.stopRiding();
                        var server = player.getServer();
                        var level = server.getLevel(CelestialBodies.MERCURY_DIMENSION);
                        if (index == 5) server.overworld().setWeatherParameters(0, 12_000, true, true);
                        if (index == 7) {
                            BlockPos centre = player.blockPosition();
                            int snow = 0;
                            for (int dx = -48; dx <= 48; dx++)
                                for (int dz = -48; dz <= 48; dz++) {
                                    int x = centre.getX() + dx, z = centre.getZ() + dz;
                                    var top = level.getBlockState(new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z));
                                    if (top.is(Blocks.SNOW) || top.is(Blocks.SNOW_BLOCK)) snow++;
                                }
                            System.out.println("COSMOS_SMOKE: Prokofiev in an Earth thunderstorm: raining there " + level.isRaining() + ", snow on " + snow + " of 9409 columns round it");
                            require(level.isRaining() && snow == 0, "No snow may settle on Mercury in Earth's rain: " + snow + " columns round Prokofiev (raining " + level.isRaining() + ")");
                            server.overworld().setWeatherParameters(12_000, 0, false, false);
                        }
                        Vec3 at = MercuryGameTests.surfaceAt(site[0], site[1]);
                        if (index == 4) {
                            double[] pit = MercuryGeography.hollowNear(at.x, at.z);
                            require(pit != null, "Tyagaraja must have hollows");
                            if (pit != null) at = new Vec3(pit[0], 0, pit[1]);
                        }
                        var pos = BlockPos.containing(at);
                        level.getChunk(pos);
                        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
                        var top = level.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ()));
                        var column = MercuryGeography.at(pos.getX(), pos.getZ());
                        System.out.println("COSMOS_SMOKE: Mercury " + names[index] + " at " + pos.getX() + "," + pos.getZ() + " ground " + ground + " top " + top.getBlock() + " " + column);
                        if (regions[index] != null)
                            require(column.region() == regions[index] && MercuryGameTests.rightTop(regions[index], top), "Wrong Mercury ground at " + names[index] + ": " + top + " " + column);
                        MercuryOrbit.clockShift = mercuryShiftFor(new Vec3(at.x, ground, at.z), server.overworld().getGameTime() + 40, 2);
                        Vec3 eye = new Vec3(at.x, ground + 24, at.z), aim = new Vec3(at.x + 70, ground + 4, at.z + 30);
                        double[] toward = switch (index) {
                            case 1 -> new double[] {46.0, 151.6, 360};
                            case 2 -> new double[] {27.6, 57.6, 420};
                            case 3 -> new double[] {57.8, 16.8, 380};
                            case 5 -> new double[] {-50.5, -34.0, 0};
                            case 6 -> new double[] {84.0, -62.6, 260};
                            default -> null;
                        };
                        if (toward != null) {
                            Vec3 place = MercuryGameTests.surfaceAt(toward[0], toward[1]);
                            Vec3 way = new Vec3(place.x - at.x, 0, place.z - at.z).normalize();
                            double off = toward[2];
                            if (index == 5) {
                                while (off < 900 && MercuryGeography.at(at.x + way.x * off, at.z + way.z * off).height() < ground + 15) off += 4;
                                off += 24;
                            }
                            Vec3 there = at.add(way.scale(off));
                            level.getChunk(BlockPos.containing(there));
                            int far = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(there.x), (int) Math.floor(there.z));
                            if (index == 1) {
                                eye = new Vec3(there.x, far + 12, there.z);
                                aim = new Vec3(at.x, ground + 8, at.z);
                            } else if (index == 5) {
                                Vec3 stand = at.add(way.scale(Math.max(0, off - 24 - 140)));
                                level.getChunk(BlockPos.containing(stand));
                                eye = new Vec3(stand.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(stand.x), (int) Math.floor(stand.z)) + 8, stand.z);
                                aim = new Vec3(there.x, far + 4, there.z);
                            } else {
                                eye = new Vec3(at.x, ground + 18, at.z);
                                aim = new Vec3(there.x, far + 4, there.z);
                            }
                            System.out.println("COSMOS_SMOKE: " + names[index] + " view from ground " + ground + " to ground " + far + ", " + (int) off + " blocks off");
                            if (index == 5) require(far > ground + 12 && off < 900, "Discovery Rupes must rise as a cliff: " + ground + " to " + far + " within " + (int) off + " blocks");
                        } else if (index == 4) {
                            double[] pit = MercuryGeography.hollowNear(at.x, at.z);
                            double radius = pit == null ? 20 : pit[2];
                            Vec3 edge = at.add(radius * 1.8, 0, radius * 0.6);
                            level.getChunk(BlockPos.containing(edge));
                            eye = new Vec3(edge.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(edge.x), (int) Math.floor(edge.z)) + 14, edge.z);
                            aim = new Vec3(at.x, ground - 2, at.z);
                        }
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                        mercuryShotEye = eye;
                        look(player, eye, aim);
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 20 && mercurySite == 0) {
                    var serverPlayer = game.getSingleplayerServer().getPlayerList().getPlayer(game.player.getUUID());
                    double gravity = serverPlayer.getAttributeValue(Attributes.GRAVITY);
                    require(Math.abs(gravity - 0.08 * CelestialBodies.MERCURY_GRAVITY) < 1.0E-6, "Mercury gravity must be 0.38 g: " + gravity);
                }
                boolean meshed = mercuryShotEye != null && Math.hypot(game.player.getX() - mercuryShotEye.x, game.player.getZ() - mercuryShotEye.z) < 32
                        && game.levelRenderer.hasRenderedAllSections();
                mercuryMeshedFor = meshed ? mercuryMeshedFor + 1 : 0;
                if (mercuryShotAt == 0 && ticks > 40 && mercuryMeshedFor > 20 && ready(CelestialBodies.MERCURY_DIMENSION) && (chunksAround(game.player.blockPosition(), 5) || ticks > 400)) {
                    mercuryShotAt = ticks;
                    System.out.println("COSMOS_SMOKE: " + names[mercurySite] + " daylight " + MercuryDimensionEffects.daylight(game.level, 0)
                            + ", Sun " + String.format("%.2f", MercuryDimensionEffects.sunSize(game.level, 0)) + " times as wide as from Earth, ground "
                            + Math.round(MercuryDimensionEffects.groundTemperature(game.level, 0)) + " C, chunks " + loadedAround(game, 6)
                            + " lightmap " + Integer.toHexString(lightmapSample(game)) + " fps " + game.getFps() + ", ready after " + ticks + " ticks");
                    capture(names[mercurySite] + ".png");
                }
                if (mercuryShotAt > 0 && ticks > mercuryShotAt + 6 && queuedCapture == null) {
                    mercuryShotAt = 0;
                    if (++mercurySite >= sites.length) { stage = 164; ticks = 0; } else ticks = 0;
                }
                if (mercuryShotAt == 0 && ticks >= 400 && ticks % 200 == 0)
                    System.out.println("COSMOS_SMOKE: still waiting at " + names[mercurySite] + ", tick " + ticks + ": all sections drawn " + game.levelRenderer.hasRenderedAllSections()
                            + " (held " + mercuryMeshedFor + " ticks), chunks around " + chunksAround(game.player.blockPosition(), 5) + ", ready " + ready(CelestialBodies.MERCURY_DIMENSION)
                            + ", screen " + game.screen + ", " + game.levelRenderer.getSectionStatistics() + ", fps " + game.getFps());
                require(ticks < 1200, "Mercury shot never loaded: " + names[Math.min(mercurySite, names.length - 1)] + " player " + game.player.position() + " eye " + mercuryShotEye);
            }
            case 164 -> {
                liveControls = false;
                if (ticks == 1) server(player -> {
                    mercuryPlainsByDay(player);
                    double time = player.getServer().overworld().getGameTime() + 40;
                    Vec3 site = new Vec3(player.getX(), player.getY() - 12, player.getZ());
                    mercuryLow = mercuryShiftFor(site, time, 0.04);
                    mercuryNight = mercuryShiftFor(site, time, -2);
                    System.out.println("COSMOS_SMOKE: Mercury's sky shifted on " + mercuryDay + " ticks for day, " + mercuryLow + " for a low Sun, "
                            + mercuryNight + " for night");
                });
                if (pending != null && pending.isDone()) done();
                if (ticks == 30 || ticks == 76) {
                    boolean low = ticks == 76;
                    server(player -> {
                        if (low) MercuryOrbit.clockShift = mercuryLow;
                        double time = player.level().getGameTime() + 20;
                        Vec3 sun = CelestialBodies.mercurySurfaceSun(player.getX(), player.getZ(), time)
                                .subtract(CelestialBodies.MERCURY.spacePosition(player.position(), time)).normalize();
                        Vec3 local = CelestialBodies.MERCURY.frameAt(player.getX(), player.getZ(), time).toSurface(sun);
                        look(player, player.position(), player.position().add(local.x * 100, low ? 4 : Math.min(local.y * 100, 60), local.z * 100));
                    });
                }
                if (ticks == 70) {
                    mercuryLight[0] = MercuryDimensionEffects.daylight(game.level, 0);
                    double size = MercuryDimensionEffects.sunSize(game.level, 0);
                    System.out.println("COSMOS_SMOKE: Mercury day: daylight " + mercuryLight[0] + ", Sun " + size + " times as wide as from Earth, ground "
                            + MercuryDimensionEffects.groundTemperature(game.level, 0) + " C, lightmap " + Integer.toHexString(lightmapSample(game)));
                    require(mercuryLight[0] > 0.95, "Mercury's day must be full sunlight: " + mercuryLight[0]);
                    require(size > 2.0 && size < 3.4, "Mercury's Sun must be 2.1 to 3.2 times as wide as from Earth: " + size);
                    capture("102-mercury-sun-by-day.png");
                }
                if (ticks == 130) { mercuryLight[1] = MercuryDimensionEffects.daylight(game.level, 0); capture("103-mercury-low-sun.png"); }
                if (ticks == 136) MercuryOrbit.clockShift = mercuryNight;
                if (ticks == 190) {
                    mercuryLight[2] = MercuryDimensionEffects.daylight(game.level, 0);
                    int ground = lightmapSample(game) & 0xFF;
                    System.out.println("COSMOS_SMOKE: Mercury daylight day " + mercuryLight[0] + ", low Sun " + mercuryLight[1] + ", night " + mercuryLight[2]
                            + "; night lightmap red " + ground + ", ground " + Math.round(MercuryDimensionEffects.groundTemperature(game.level, 0)) + " C");
                    require(mercuryLight[2] < 0.06 && mercuryLight[1] > mercuryLight[2] && mercuryLight[1] < mercuryLight[0],
                            "Mercury's daylight must follow its Sun: day " + mercuryLight[0] + ", low " + mercuryLight[1] + ", night " + mercuryLight[2]);
                    require(ground < 96, "Mercury's ground must be dark at night, lightmap red " + ground);
                    capture("104-mercury-night.png");
                }
                if (ticks == 196) MercuryOrbit.clockShift = mercuryDay;
                if (ticks > 200 && mercuryWeatherAt == 0 && queuedCapture == null) mercuryWeatherAt = ticks;
                int since = mercuryWeatherAt == 0 ? -1 : ticks - mercuryWeatherAt;
                if (since >= 0 && since <= 8) earthWeatherCheck(game, "Mercury", since);
                if (since == 10) server(player -> {
                    var mercury = player.getServer().getLevel(CelestialBodies.MERCURY_DIMENSION);
                    Vec3 at = MercuryGameTests.surfaceAt(0, 0);
                    mercury.getChunk(BlockPos.containing(at));
                    int ground = mercury.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                    MercuryOrbit.clockShift = mercuryPerihelionShift(player.getServer().overworld().getGameTime() + 40);
                    player.teleportTo(mercury, at.x, ground + 3, at.z, 0, 0);
                    look(player, new Vec3(at.x, ground + 3, at.z), new Vec3(at.x + 30, ground + 100, at.z + 10));
                });
                if (since == 80) {
                    double heat = MercuryDimensionEffects.groundTemperature(game.level, 0);
                    double size = MercuryDimensionEffects.sunSize(game.level, 0);
                    System.out.println("COSMOS_SMOKE: Mercury's hot pole at perihelion noon: ground " + heat + " C, Sun " + size + " times as wide as from Earth, Sun height "
                            + MercuryDimensionEffects.sunHeight(game.level, 0));
                    require(heat > 400 && size > 3.1, "Noon at perihelion over the hot pole must be the hottest, under the biggest Sun: " + heat + " C, " + size);
                    double time = game.level.getGameTime();
                    Vec3 eye = CelestialBodies.MERCURY.spacePosition(game.player.position(), time);
                    Vec3 toSun = CelestialBodies.mercurySurfaceSun(game.player.getX(), game.player.getZ(), time).subtract(eye).normalize();
                    StringBuilder near = new StringBuilder();
                    for (var body : new CelestialBody[] {CelestialBodies.EARTH, CelestialBodies.MOON, CelestialBodies.VENUS, CelestialBodies.MARS})
                        near.append(' ').append(body.id()).append(' ').append(Math.round(Math.toDegrees(Math.acos(Math.clamp(body.center(time).subtract(eye).normalize().dot(toSun), -1, 1)))));
                    System.out.println("COSMOS_SMOKE: degrees from Mercury's Sun at perihelion noon:" + near);
                    captureWithGui("105-mercury-perihelion-noon-hot-pole.png");
                }
                if (since > 86 && queuedCapture == null) { stage = 167; ticks = 0; mercuryBehindAt = 0; mercuryBehindShot = 0; }
                require(ticks < 1400, "Mercury's sky checks never finished");
            }
            case 167 -> {
                liveControls = false;
                if (ticks == 1 && ShaderPacks.inUse()) { stage = 165; ticks = 0; mercuryLandedAt = 0; break; }
                if (ticks == 1) server(player -> {
                    var mercury = CelestialBodies.MERCURY;
                    var level = player.getServer().getLevel(CelestialBodies.MERCURY_DIMENSION);
                    double time = player.getServer().overworld().getGameTime() + 40;
                    Vec3 earth = mercury.toBodyDirection(CelestialBodies.EARTH.center(time).subtract(mercury.center(time)).normalize(), time);
                    double lon = Math.toDegrees(Math.atan2(-earth.z, earth.x)) + MercuryLandforms.LON_OFFSET;
                    double base = time - MercuryOrbit.clockShift, best = 0, nearest = Double.MAX_VALUE;
                    for (int shift = 0; shift < CelestialBodies.MERCURY_SOLAR_DAY; shift += 10) {
                        double off = Math.abs(((MercuryOrbit.subsolarLongitude(base + shift) - lon) % 360 + 540) % 360 - 180);
                        if (off < nearest) { nearest = off; best = shift; }
                    }
                    MercuryOrbit.clockShift = best;
                    Vec3 at = MercuryGameTests.surfaceAt(0, Math.rint(lon / 90) * 90);
                    level.getChunk(BlockPos.containing(at));
                    int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
                    player.teleportTo(level, at.x, ground + 12, at.z, 0, 0);
                    player.getAbilities().flying = true; player.onUpdateAbilities();
                    System.out.println("COSMOS_SMOKE: Earth stands over " + Math.round(lon) + " degrees east on Mercury; its sky shifted on " + best + " ticks to put the Sun there");
                });
                if (pending != null && pending.isDone()) done();
                if (mercuryBehindAt == 0 && ticks > 20 && pending == null && ready(CelestialBodies.MERCURY_DIMENSION)) mercuryBehindAt = ticks;
                int since = mercuryBehindAt == 0 ? -1 : ticks - mercuryBehindAt;
                if (since == 30 || since == 40) server(player -> {
                    double time = player.level().getGameTime() + 4;
                    Vec3 eye = player.getEyePosition();
                    Vec3 toEarth = CelestialBodies.EARTH.center(time).subtract(CelestialBodies.MERCURY.spacePosition(eye, time)).normalize();
                    Vec3 local = CelestialBodies.MERCURY.frameAt(eye.x, eye.z, time).toSurface(toEarth);
                    look(player, player.position(), player.position().add(local.scale(100)));
                });
                if (since == 42) game.options.hideGui = true;
                if (since >= 46 && game.options.hideGui && mercuryBehindShot == 0 && game.getMainRenderTarget().width >= 320) {
                    checkBehindSun(game);
                    game.options.hideGui = false;
                    mercuryBehindShot = 1;
                }
                if (mercuryBehindShot == 1 && since > 48) { mercuryBehindShot = ticks; capture("105b-mercury-earth-behind-the-sun.png"); }
                if (mercuryBehindShot > 1 && ticks > mercuryBehindShot + 6 && queuedCapture == null) { stage = 165; ticks = 0; mercuryLandedAt = 0; }
                require(ticks < 1200, "The view of Earth behind Mercury's Sun never loaded");
            }
            case 165 -> {
                liveControls = true;
                if (ticks == 1) server(player -> {
                    var level = player.serverLevel();
                    var ship = SpacecraftContent.PATHFINDER.get().create(level);
                    ship.moveTo(new Vec3(player.getX(), CelestialBodies.MERCURY.exitAltitude() - 12, player.getZ()), 0, 0);
                    level.addFreshEntity(ship);
                    spacecraftId = ship.getUUID();
                    require(player.startRiding(ship, true), "The pilot could not board on Mercury");
                });
                if (pending != null && pending.isDone()) done();
                var craft = clientCraft();
                boolean aboard = craft != null && game.player.getVehicle() == craft;
                game.options.keyJump.setDown(aboard && game.level.dimension().equals(CelestialBodies.MERCURY_DIMENSION));
                if (aboard && game.level.dimension().equals(CelestialBodies.SPACE)) {
                    followTakeoff(CelestialBodies.MERCURY, craft);
                    if (mercuryLandedAt == 0) { mercuryLandedAt = ticks; game.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
                    if (ticks == mercuryLandedAt + 30) {
                        double clearance = takeoffClearance("Mercury", CelestialBodies.MERCURY, craft);
                        System.out.println("COSMOS_SMOKE: took off from Mercury; clearance " + clearance + takeoffClock(CelestialBodies.MERCURY, craft));
                        require(clearance > CelestialBodies.MERCURY.entryClearance() && clearance < CelestialBodies.MERCURY.launchClearance() + 5 + 45 / CelestialBodies.MERCURY.surfaceScale(),
                                "Take-off from Mercury must arrive just above it in space: " + clearance);
                        capture("106-mercury-takeoff.png");
                    }
                    if (ticks > mercuryLandedAt + 36 && queuedCapture == null) {
                        game.options.keyJump.setDown(false);
                        game.options.setCameraType(CameraType.FIRST_PERSON);
                        stage = 166; ticks = 0;
                    }
                }
                require(ticks < 1200, "The shuttle never took off from Mercury");
            }
            case 166 -> {
                liveControls = false;
                boolean mercuryOnly = "mercury".equals(System.getProperty("beyondthecosmos.smoke.only"));
                if (ticks == 1) server(player -> {
                    MercuryOrbit.clockShift = 0;
                    if (mercuryOnly) {
                        player.stopRiding();
                        var earth = player.getServer().overworld();
                        earth.getChunk(4200 >> 4, -1300 >> 4);
                        int ground = earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4200, -1300);
                        player.teleportTo(earth, 4200.5, ground + 20, -1300.5, 0, 0);
                    }
                });
                if (pending != null && pending.isDone()) done();
                if (!mercuryOnly) { if (ticks > 3) { stage = 170; ticks = 0; } }
                else if (ticks > 100 && ready(Level.OVERWORLD)) { stage = 40; ticks = 0; }
                require(ticks < 1200, "Never got back from Mercury");
            }
            case 170, 171 -> {
                liveControls = false;
                boolean moon = stage == 170;
                String world = moon ? "the Moon" : "Mercury", shot = moon ? "95" : "96";
                var dimension = moon ? CelestialBodies.MOON_DIMENSION : CelestialBodies.MERCURY_DIMENSION;
                boolean pack = ShaderPacks.inUse();
                if (ticks == 1) {
                    game.options.hideGui = true;
                    if (airlessFovEffect < 0) airlessFovEffect = game.options.fovEffectScale().get();
                    game.options.fovEffectScale().set(0.0);
                    server(player -> {
                        var server = player.getServer();
                        var overworld = server.overworld();
                        double time = overworld.getGameTime() + 40;
                        if (airlessClockBefore < 0) airlessClockBefore = overworld.getDayTime();
                        if (moon) {
                            var level = server.getLevel(CelestialBodies.MOON_DIMENSION);
                            int x = (int) CelestialBodies.MOON_NEAR_SIDE_X - 400, z = 300;
                            Vec3 eye = new Vec3(x + 0.5, 100, z + 0.5);
                            CelestialBodies.moonClockShift = 0;
                            CelestialBodies.moonClockShift = moonShiftFor(eye, time, 0.42);
                            airlessPlatform(player, level, x, z, CosmosContent.MOON_STONE.get().defaultBlockState());
                        } else {
                            var level = server.getLevel(CelestialBodies.MERCURY_DIMENSION);
                            Vec3 at = MercuryGameTests.surfaceAt(20, 165);
                            int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
                            level.getChunk(x >> 4, z >> 4);
                            Vec3 site = new Vec3(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z + 0.5);
                            MercuryOrbit.clockShift = mercuryShiftFor(site, time, 0.42);
                            airlessPlatform(player, level, x, z, CosmosContent.MERCURIAN_ROCK.get().defaultBlockState());
                        }
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 1) airlessWallAt = 0;
                if (airlessWallAt == 0 && ticks >= 40 && ready(dimension) && pending == null) {
                    airlessWallAt = ticks;
                    Vec3 toSun;
                    if (pack) toSun = PackSky.packSun(game.level.getTimeOfDay(0));
                    else {
                        var scene = SpaceScene.from(game.level, game.gameRenderer.getMainCamera(), 0);
                        toSun = scene.directionToLocal(scene.sunDirection()).normalize();
                    }
                    require(toSun.y > 0.3 && toSun.y < 0.55, world + "'s Sun must stand about 25 degrees up for the test: " + toSun);
                    server(player -> airlessWall(player, toSun));
                }
                require(airlessWallAt > 0 || ticks < 900, "Never reached " + world + " for its light");
                if (airlessWallAt == 0) break;
                int since = ticks - airlessWallAt + 40;
                if (since == 110) {
                    require(ready(dimension), "Never reached " + world + " for its light");
                    try (var image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
                        Path saved = game.gameDirectory.toPath().resolve("screenshots");
                        Files.createDirectories(saved);
                        image.writeToFile(saved.resolve(shot + "-" + (moon ? "moon" : "mercury") + "-airless-light-from-above.png"));
                        CAPTURES.incrementAndGet();
                        System.out.println("COSMOS_SMOKE: " + world + ": the wall's shadow at " + airlessShadePoint + ", the Sun's side at " + airlessSunPoint);
                        airlessMeasure(world, image);
                        float stars = SpaceSkyRenderer.daylightStars(game.level, 0);
                        require(stars < 0.01f, "No stars may show by day on " + world + ": " + stars + " of them");
                    }
                    if (pack) server(player -> player.serverLevel().setBlock(airlessTorch, Blocks.TORCH.defaultBlockState(), 3));
                }
                if (since == 150) {
                    if (pack) try (var lit = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
                        double torch = patch(lit, screenPoint(airlessTorchPoint));
                        System.out.println("COSMOS_SMOKE: " + world + "'s shade by a torch: " + String.format("%.1f", torch) + " (" + String.format("%.1f", airlessShade) + " without)");
                        require(torch > 2 * airlessShade + 5, "A torch must still light " + world + "'s shade: " + torch + " against " + airlessShade);
                    }
                    server(player -> {
                        look(player, airlessViewEye, airlessViewAt);
                        Vec3 across = airlessSunPoint.subtract(airlessShadePoint).normalize(), axis = new Vec3(-across.z, 0, across.x);
                        Vec3 at = airlessShadePoint.add(airlessSunPoint).scale(0.5).add(across.scale(4)).add(axis.scale(Math.signum(airlessViewAt.subtract(airlessViewEye).dot(axis)) * 12));
                        var ship = SpacecraftContent.PATHFINDER.get().create(player.serverLevel());
                        ship.moveTo(at.x, at.y, at.z, 0, 0);
                        player.serverLevel().addFreshEntity(ship);
                        airlessCraft = ship.getUUID();
                        var stand = EntityType.ARMOR_STAND.create(player.serverLevel());
                        stand.moveTo(airlessShadePoint.x, airlessShadePoint.y, airlessShadePoint.z, (float) Math.toDegrees(Math.atan2(-across.x, across.z)), 0);
                        player.serverLevel().addFreshEntity(stand);
                        airlessStand = stand.getUUID();
                    });
                }
                if (since == 178 && !pack) {
                    int stand = airlessSkyLight(airlessStand), ship = airlessSkyLight(airlessCraft);
                    System.out.println("COSMOS_SMOKE: " + world + "'s sky light on an armour stand in the wall's shadow " + stand + ", on the shuttle in the Sun " + ship);
                    require(stand >= 0 && ship >= 0, "The armour stand and the shuttle must be there on " + world + ": " + stand + ", " + ship);
                    require(stand == 15 && ship == 15, world + "'s things must be lit as Minecraft lights them: " + stand + ", " + ship);
                }
                if (since == 180) capture(shot + "c-" + (moon ? "moon" : "mercury") + "-airless-light.png");
                if (since > 186 && airlessLandAt == 0 && queuedCapture == null) {
                    airlessLandAt = ticks;
                    server(player -> {
                        var server = player.getServer();
                        double time = server.overworld().getGameTime() + 40;
                        Vec3 site = airlessShadePoint;
                        Vec3 sun;
                        if (moon) {
                            CelestialBodies.moonClockShift = 0;
                            CelestialBodies.moonClockShift = moonShiftFor(site, time, 0.14);
                            sun = CelestialBodies.MOON.frameAt(site.x, site.z, time).toSurface(CelestialBodies.moonSurfaceSun(site.x, site.z, time).subtract(CelestialBodies.MOON.spacePosition(site, time)).normalize());
                        } else {
                            MercuryOrbit.clockShift = mercuryShiftFor(site, time, 0.14);
                            sun = CelestialBodies.MERCURY.frameAt(site.x, site.z, time).toSurface(CelestialBodies.mercurySurfaceSun(site.x, site.z, time).subtract(CelestialBodies.MERCURY.spacePosition(site, time)).normalize());
                        }
                        Vec3 across = new Vec3(sun.x, 0, sun.z).normalize(), side = new Vec3(-across.z, 0, across.x);
                        Vec3 eye = site.add(side.scale(-30)).add(0, 30, 0);
                        player.teleportTo(player.serverLevel(), eye.x, eye.y, eye.z, 0, 0);
                        look(player, eye, eye.add(side.scale(100)).add(0, -32, 0));
                    });
                }
                if (airlessLandAt > 0 && ticks - airlessLandAt == 60) {
                    System.out.println("COSMOS_SMOKE: " + world + " at sunrise: " + game.getFps() + " fps");
                    capture(shot + "e-" + (moon ? "moon" : "mercury") + "-airless-landscape.png");
                }
                if (airlessLandAt > 0 && ticks - airlessLandAt > 66 && queuedCapture == null) {
                    airlessLandAt = 0;
                    server(player -> {
                        for (var id : new UUID[] {airlessCraft, airlessStand})
                            if (id != null && player.serverLevel().getEntity(id) != null) player.serverLevel().getEntity(id).discard();
                        airlessCraft = null;
                        airlessStand = null;
                    });
                    if (moon) { stage = 171; ticks = 0; }
                    else { stage = 172; ticks = 0; }
                }
                require(ticks < 1200, "The airless-light test on " + world + " never finished");
            }
            case 172 -> {
                liveControls = false;
                boolean airlessOnly = "airless".equals(System.getProperty("beyondthecosmos.smoke.only"));
                if (ticks == 1) {
                    game.options.hideGui = false;
                    if (airlessFovEffect >= 0) { game.options.fovEffectScale().set(airlessFovEffect); airlessFovEffect = -1; }
                    server(player -> {
                        MercuryOrbit.clockShift = 0;
                        CelestialBodies.moonClockShift = 0;
                        if (airlessClockBefore >= 0) { player.getServer().overworld().setDayTime(airlessClockBefore); airlessClockBefore = -1; }
                        if (airlessOnly) {
                            player.stopRiding();
                            var earth = player.getServer().overworld();
                            earth.getChunk(4200 >> 4, -1300 >> 4);
                            int ground = earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4200, -1300);
                            player.teleportTo(earth, 4200.5, ground + 20, -1300.5, 0, 0);
                        }
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (!airlessOnly) { if (ticks > 3) { stage = 108; ticks = 0; } }
                else if (ticks > 100 && ready(Level.OVERWORLD)) { stage = 40; ticks = 0; }
                require(ticks < 1200, "Never got back from the airless worlds");
            }
            case 70 -> {
                liveControls = true; freeLook = true;
                if (ticks == 1) server(player -> {
                    var space = player.getServer().getLevel(CelestialBodies.SPACE);
                    Vec3 start = new Vec3(-5000.5, 300, -5000.5);
                    SpaceTravel.prewarm(space, start);
                    player.changeDimension(new DimensionTransition(space, start, Vec3.ZERO, 45, 0,
                            DimensionTransition.PLACE_PORTAL_TICKET));
                    var craft = SpacecraftContent.PATHFINDER.get().create(space);
                    craft.moveTo(start, 45, 0);
                    craft.setAttitude(PathfinderEntity.level(45));
                    space.addFreshEntity(craft);
                    spacecraftId = craft.getUUID();
                    require(player.startRiding(craft, true), "Turbo regression pilot must board");
                    var crew = EntityType.ARMOR_STAND.create(space);
                    crew.moveTo(start); space.addFreshEntity(crew); crew.startRiding(craft,true);
                    PathfinderEntity.refusedMoves = 0;
                });
                if (done()) next();
            }
            case 71 -> {
                if (ready(CelestialBodies.SPACE) && clientCraft() != null && game.player.getVehicle() == clientCraft() && ticks > 40) {
                    turboProbePrevious = turboProbeStart = clientCraft().position();
                    next();
                }
                require(ticks < 400, "Turbo regression fixture never reached the pilot");
            }
            case 72 -> {
                var craft = clientCraft();
                if (craft == null || game.player.getVehicle() != craft) {
                    System.out.println("TURBO_REGRESSION: LOST at tick " + ticks + " player=" + game.player.position()
                            + " vehicle=" + game.player.getVehicle() + " old=" + lastClientCraft
                            + " removal=" + (lastClientCraft == null ? "-" : lastClientCraft.getRemovalReason()));
                    require(false, "Turbo flight must never remove the pilot's spacecraft");
                }
                var footprint = craft.getBoundingBox().deflate(0.00001);
                for (int cx = SectionPos.blockToSectionCoord(footprint.minX);
                     cx <= SectionPos.blockToSectionCoord(footprint.maxX); cx++)
                    for (int cz = SectionPos.blockToSectionCoord(footprint.minZ);
                         cz <= SectionPos.blockToSectionCoord(footprint.maxZ); cz++) {
                        if (!game.level.getChunkSource().hasChunk(cx,cz)) {
                            Screenshot.grab(game.gameDirectory,"turbo-regression-unloaded-chunk.png",game.getMainRenderTarget(),m -> {});
                            require(false,"Flight entered an unreceived client chunk " + cx + "," + cz + " at tick " + ticks
                                    + "; Level.hasChunk says " + game.level.hasChunk(cx,cz) + " but the actual chunk cache says false");
                        }
                    }
                game.options.keyUp.setDown(ticks <= 1300);
                game.options.keySprint.setDown(ticks <= 1000);
                game.options.keyLeft.setDown(ticks >= 300 && ticks < 340 || ticks >= 650 && ticks < 700);
                if (ticks == 230 || ticks == 1130) {
                    game.getSingleplayerServer().execute(() -> {
                        System.out.println("TURBO_REGRESSION: intentional 1200ms server delay begins");
                        try { Thread.sleep(1200); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                        System.out.println("TURBO_REGRESSION: intentional server delay ends");
                    });
                }
                Vec3 step = craft.position().subtract(turboProbePrevious);
                if (ticks > 160 && ticks <= 1300) {
                    if (step.length() < 0.1) turboProbeFrozen++; else turboProbeFrozen = 0;
                    turboProbeLongestFreeze = Math.max(turboProbeLongestFreeze,turboProbeFrozen);
                    if (step.dot(craft.nose()) < -2) turboProbeSnaps++;
                    if (turboProbeFrozen == 20) captureWithGui("turbo-regression-stalled.png");
                }
                turboProbePrevious = craft.position();
                if (ticks % 50 == 0) {
                    System.out.println("TURBO_REGRESSION: tick=" + ticks + " pos=" + craft.position() + " speed=" + craft.getDeltaMovement().length()
                            + " step=" + step.length() + " frozen=" + turboProbeFrozen + " snaps=" + turboProbeSnaps);
                    server(player -> {
                        var vehicle = player.getVehicle();
                        System.out.println("TURBO_REGRESSION: server=" + vehicle + " pos=" + (vehicle == null ? "-" : vehicle.position())
                                + " visible=" + (vehicle != null && player.serverLevel().getEntity(vehicle.getUUID()) == vehicle)
                                + " ticking=" + (vehicle != null && player.serverLevel().isPositionEntityTicking(vehicle.blockPosition()))
                                + " refusals=" + PathfinderEntity.refusedMoves);
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 200 || ticks == 600 || ticks == 950 || ticks == 1200) captureWithGui("turbo-regression-" + ticks + ".png");
                if (ticks >= 1320) {
                    game.options.keyUp.setDown(false); game.options.keySprint.setDown(false); game.options.keyLeft.setDown(false);
                    require(craft.position().distanceTo(turboProbeStart) > 1500, "Turbo regression must cover a long route");
                    require(turboProbeLongestFreeze < 50, "Turbo held still for " + turboProbeLongestFreeze + " ticks while the drive stayed engaged");
                    require(turboProbeSnaps == 0, "Turbo flight pulled the pilot backwards " + turboProbeSnaps + " times");
                    require(craft.getPassengers().size() == 2, "Turbo flight lost a crew member");
                    System.out.println("TURBO_REGRESSION: PASS longestFreeze=" + turboProbeLongestFreeze + " snaps=" + turboProbeSnaps);
                    liveControls = false; freeLook = false; stage = 40; ticks = 0;
                }
            }
            case 90 -> {
                game.options.renderDistance().set(12);
                game.options.simulationDistance().set(12);
                game.options.framerateLimit().set(260);
                liveControls=true; freeLook=true;
                game.options.keyUp.setDown(false); game.options.keySprint.setDown(false); game.options.keyLeft.setDown(false);
                if (ticks==1) server(player -> {
                    if (player.getVehicle() != null) { var previous=player.getVehicle(); player.stopRiding(); previous.discard(); }
                    var space=player.getServer().getLevel(CelestialBodies.SPACE);
                    double time=space.getGameTime();
                    var moonFrame=CelestialBodies.MOON.faceFrame(CubeFace.NORTH,time);
                    Vec3 start = smoothLeg==0 ? new Vec3(-5000.5,300,-5000.5)
                            : smoothLeg==1 ? new Vec3(80.5,CelestialBodies.EARTH.halfSize()+90,0.5)
                            : CelestialBodies.MOON.center(time).add(moonFrame.up().scale(CelestialBodies.MOON.halfSize()+CelestialBodies.MOON.entryClearance()+40));
                    SpaceTravel.prewarm(space,start);
                    player.changeDimension(new DimensionTransition(space,start,Vec3.ZERO,0,0,
                            DimensionTransition.PLACE_PORTAL_TICKET));
                    var craft=SpacecraftContent.PATHFINDER.get().create(space);
                    float yaw=smoothLeg==0 ? 45 : smoothLeg==1 ? 0 : (float)Math.toDegrees(Math.atan2(-moonFrame.east().x,moonFrame.east().z));
                    craft.moveTo(start,yaw,0); craft.setAttitude(PathfinderEntity.level(yaw));
                    space.addFreshEntity(craft); spacecraftId=craft.getUUID();
                    require(player.startRiding(craft,true),"Smoothness pilot must board");
                });
                if (done()) next();
            }
            case 91 -> {
                if (ready(CelestialBodies.SPACE) && clientCraft()!=null && game.player.getVehicle()==clientCraft() && ticks>50) {
                    smoothPrevious=clientCraft().position();
                    smoothInstance=clientCraft(); smoothReplacements=0;
                    PathfinderEntity.crewTrackingHolds=0;
                    smoothSlow=smoothStopped=smoothLongest=smoothRun=smoothSamples=smoothBackwards=smoothSeatErrors=0;
                    smoothWorst=0;
                    PathfinderEntity.clientPositionCorrections=0;
                    PathfinderEntity.clientStreamLimitedTicks=0;
                    PathfinderEntity.clientStreamStoppedTicks=0;
                    PathfinderEntity.refusedMoves=0;
                    next();
                    if (System.getProperty("beyondthecosmos.smoke.only","").equals("smooth-persist")) {stage=93;ticks=0;liveControls=false;}
                }
                require(ticks<500,"Smoothness fixture did not load");
            }
            case 92 -> {
                var craft=clientCraft();
                require(craft!=null && game.player.getVehicle()==craft,"Smoothness flight lost its ship or pilot");
                game.options.keyUp.setDown(ticks<=600);
                game.options.keySprint.setDown(ticks>250 && ticks<=600);
                game.options.keyLeft.setDown(ticks>=430 && ticks<450);
                if (craft!=smoothInstance) { smoothReplacements++; smoothInstance=craft; }
                Vec3 step=craft.position().subtract(smoothPrevious);
                if (ticks>20 && ticks<=600) {
                    smoothSamples++;
                    if (step.length()<3) smoothSlow++;
                    if (step.length()<.1) { smoothStopped++; smoothRun++; } else smoothRun=0;
                    smoothLongest=Math.max(smoothLongest,smoothRun);
                    if (step.dot(craft.nose()) < -2) smoothBackwards++;
                    double eye=game.player.getEyeHeight();
                    double seated=game.player.getVehicleAttachmentPoint(craft).y;
                    Vec3 expected=craft.modelToWorld(PathfinderEntity.PILOT_SEAT.add(0,eye-seated,0));
                    if (expected.distanceTo(game.player.getEyePosition())>.1) smoothSeatErrors++;
                    long[] times=game.getSingleplayerServer().getTickTimesNanos();
                    smoothWorst=Math.max(smoothWorst,times[Math.floorMod(game.getSingleplayerServer().getTickCount()-1,times.length)]);
                }
                smoothPrevious=craft.position();
                if(ticks%100==0) {
                    System.out.println("SMOOTHNESS tick="+ticks+" leg="+smoothLeg+" pos="+craft.position()+" speed="+craft.getDeltaMovement().length()
                            +" slow="+smoothSlow+" stopped="+smoothStopped+" snaps="+smoothBackwards+" seatErrors="+smoothSeatErrors
                            +" limited="+PathfinderEntity.clientStreamLimitedTicks
                            +" corrections="+PathfinderEntity.clientPositionCorrections);
                }
                if(ticks==210 || ticks==550) captureWithGui("smooth-leg-"+smoothLeg+"-"+ticks+".png");
                if(ticks>=(System.getProperty("beyondthecosmos.smoke.only","").equals("smooth-detail")?300:620) && queuedCapture==null) {
                    String result="{\"leg\":"+smoothLeg+",\"samples\":"+smoothSamples+",\"slow\":"+smoothSlow
                            +",\"stopped\":"+smoothStopped+",\"longestStop\":"+smoothLongest+",\"backwards\":"+smoothBackwards
                            +",\"seatErrors\":"+smoothSeatErrors+",\"limited\":"+PathfinderEntity.clientStreamLimitedTicks
                            +",\"corrections\":"+PathfinderEntity.clientPositionCorrections
                            +",\"replacements\":"+smoothReplacements+",\"crewTrackingHolds\":"+PathfinderEntity.crewTrackingHolds
                            +",\"refused\":"+PathfinderEntity.refusedMoves+",\"worstServerMs\":"+(smoothWorst/1_000_000.0)+"}";
                    smoothResults.add(result); System.out.println("SMOOTHNESS RESULT "+result);
                    if (!System.getProperty("beyondthecosmos.smoke.only","").equals("smooth-detail")) {
                        require(smoothStopped<=2 && smoothLongest<=1,"Sustained flight still pauses: "+result);
                        require(smoothReplacements==0,"Flight removed and re-created the pilot ship "+smoothReplacements+" times");
                        require(smoothBackwards==0 && smoothSeatErrors==0,"Pilot snaps or lags outside the cockpit: "+result);
                        require(PathfinderEntity.clientPositionCorrections==0
                                && PathfinderEntity.refusedMoves==0,"Server corrected or refused sustained flight: "+result);
                    }
                    game.options.keyUp.setDown(false); game.options.keySprint.setDown(false); game.options.keyLeft.setDown(false);
                    if(++smoothLeg<(System.getProperty("beyondthecosmos.smoke.only","").equals("smooth-detail")?1:3)){stage=90;ticks=0;}
                    else {
                        Path report=game.gameDirectory.toPath().resolve("validation/flight-smoothness.json");
                        Files.createDirectories(report.getParent());
                        Files.writeString(report,"[\n"+String.join(",\n",smoothResults)+"\n]\n");
                        liveControls=false;freeLook=false;stage=93;ticks=0;
                    }
                }
            }
            case 93 -> {
                if (ticks==1) server(player -> {
                    var craft=(PathfinderEntity)player.getVehicle();
                    require(craft!=null,"Space persistence fixture lost its craft");
                    parkedAt=craft.position();
                    player.stopRiding(); craft.setDeltaMovement(Vec3.ZERO);
                    player.getAbilities().flying=true; player.onUpdateAbilities();
                });
                if (ticks>50 && clientCraft()!=null && done()) {
                    System.out.println("SMOOTHNESS park server="+parkedAt+" client="+clientCraft().position()+" motion="+clientCraft().getDeltaMovement());
                    captureWithGui("smooth-space-parked.png"); next();
                }
            }
            case 94 -> {
                if (ticks>20 && queuedCapture==null) {
                    game.level.disconnect(); game.disconnect(new TitleScreen()); next();
                }
            }
            case 95 -> {
                if (game.screen instanceof TitleScreen && game.getOverlay()==null && ticks>20) {
                    game.createWorldOpenFlows().openWorld(WORLD,() -> game.setScreen(new TitleScreen())); next();
                }
            }
            case 96 -> {
                if (ready(CelestialBodies.SPACE) && clientCraft()!=null && ticks>40) {
                    System.out.println("SMOOTHNESS reload expected="+parkedAt+" actual="+clientCraft().position()+" motion="+clientCraft().getDeltaMovement());
                    require(clientCraft().position().distanceTo(parkedAt)<.001,"Spacecraft position did not survive saving in space: expected "+parkedAt+" actual "+clientCraft().position());
                    require(!clientCraft().isRemoved() && !game.player.isPassenger(),"Space reload must retain parked craft and dismounted pilot");
                    System.out.println("SMOOTHNESS: space save/reload PASS at "+parkedAt);
                    captureWithGui("smooth-space-reloaded.png"); next();
                }
                require(ticks<600,"Parked spacecraft did not reload in space");
            }
            case 97 -> { if (ticks>20 && queuedCapture==null) {stage=40;ticks=0;} }
            case 80 -> {
                liveControls = false;
                if (ticks == 1) {
                    int index = moonSite;
                    server(player -> moonTourView(player, index));
                }
                if (pending != null && pending.isDone()) done();
                if (ticks == 30 && moonSite == 0) {
                    for (var item : List.of(CosmosContent.MOON_STONE_ITEM.get(), CosmosContent.MOON_REGOLITH_ITEM.get(), CosmosContent.MARE_REGOLITH_ITEM.get(),
                            CosmosContent.MARE_BASALT_ITEM.get(), CosmosContent.BRIGHT_MOON_REGOLITH_ITEM.get())) {
                        var model = game.getItemRenderer().getModel(new ItemStack(item), game.level, game.player, 0);
                        require(model != game.getModelManager().getMissingModel(), "Missing lunar block model: " + item);
                    }
                }
                boolean meshed = moonShotEye != null && Math.hypot(game.player.getX() - moonShotEye.x, game.player.getZ() - moonShotEye.z) < 32
                        && game.levelRenderer.hasRenderedAllSections();
                moonMeshedFor = meshed ? moonMeshedFor + 1 : 0;
                if (moonShotAt == 0 && ticks > 40 && moonMeshedFor > 20 && ready(CelestialBodies.MOON_DIMENSION) && (chunksAround(game.player.blockPosition(), 9) || ticks > 600)) {
                    moonShotAt = ticks;
                    System.out.println("COSMOS_SMOKE: " + MOON_TOUR[moonSite] + " daylight " + MoonDimensionEffects.daylight(game.level, 0)
                            + ", fps " + game.getFps() + ", ready after " + ticks + " ticks");
                    capture(MOON_TOUR[moonSite] + ".png");
                }
                if (moonShotAt > 0 && ticks > moonShotAt + 6 && queuedCapture == null) {
                    moonShotAt = 0;
                    if (++moonSite >= MOON_TOUR.length) {
                        server(player -> { player.getServer().overworld().setDayTime(moonTourClock); CelestialBodies.moonClockShift = 0; });
                        stage = 40; ticks = 0;
                    } else ticks = 0;
                }
                require(ticks < 1200, "Moon tour shot never loaded: " + MOON_TOUR[Math.min(moonSite, MOON_TOUR.length - 1)] + " player " + game.player.position());
            }
            case 144 -> {
                liveControls = false;
                if (ticks == 1) {
                    worldsShotAt = 0;
                    server(player -> {
                        var level = player.serverLevel();
                        if (worldsClockBefore < 0) worldsClockBefore = level.getDayTime();
                        level.setDayTime(11600);
                        BlockPos base = player.blockPosition();
                        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, base.getX(), base.getZ());
                        var stone = Blocks.STONE_BRICKS.defaultBlockState();
                        for (int dz = -14; dz <= 14; dz++) {
                            for (int dy = 0; dy < 12; dy++) if (Math.floorMod(dz, 3) == 0) level.setBlock(new BlockPos(base.getX() - 14, ground + dy, base.getZ() + dz), stone, 3);
                            for (int dx = -16; dx <= -12; dx++) level.setBlock(new BlockPos(base.getX() + dx, ground + 12, base.getZ() + dz), stone, 3);
                        }
                        player.stopRiding();
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                        Vec3 eye = new Vec3(base.getX() + 8.5, ground + 1.5, base.getZ() + 0.5);
                        look(player, eye, eye.add(-100, 9, 0));
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (worldsShotAt == 0 && ticks > 60 && ready(Level.OVERWORLD) && pending == null) {
                    worldsShotAt = ticks;
                    capture("139-earth-light-shafts.png");
                }
                if (worldsShotAt > 0 && ticks - worldsShotAt > 10 && queuedCapture == null) {
                    server(player -> { if (worldsClockBefore >= 0) { player.serverLevel().setDayTime(worldsClockBefore); worldsClockBefore = -1; } });
                    stage = 145; ticks = 0;
                }
                require(ticks < 1200, "Never set up the light-shaft view on Earth");
            }
            case 147 -> {
                liveControls = false;
                if (benchWorld >= BENCH_WORLDS.size()) {
                    server(player -> {
                        MercuryOrbit.clockShift = 0;
                        CelestialBodies.moonClockShift = 0;
                        if (venusClockBefore >= 0) { player.getServer().overworld().setDayTime(venusClockBefore); venusClockBefore = -1; }
                    });
                    stage = 40; ticks = 0;
                    break;
                }
                var dimension = BENCH_WORLDS.get(benchWorld);
                String name = dimension.location().getPath();
                if (ticks == 1) { benchReadyAt = 0; int which = benchWorld; server(player -> benchView(player, which)); }
                if (pending != null && pending.isDone()) done();
                if (benchReadyAt == 0 && ticks > 20 && pending == null && ready(dimension)) benchReadyAt = ticks;
                int since = benchReadyAt == 0 ? -1 : ticks - benchReadyAt;
                if (since == 160) System.out.println("COSMOS_SMOKE: BENCH_BEGIN " + name);
                if (since == 360) {
                    System.out.println("COSMOS_SMOKE: BENCH_END " + name);
                    capture("bench-" + name + ".png");
                    benchWorld++; ticks = 0;
                }
                require(ticks < 1800, "The benchmark view in " + name + " never loaded");
            }
            case 145, 146 -> {
                liveControls = false;
                boolean nether = stage == 145;
                var dimension = nether ? Level.NETHER : Level.END;
                if (ticks == 1) {
                    worldsShotAt = 0;
                    server(player -> {
                        var level = player.getServer().getLevel(dimension);
                        int x = 8, z = nether ? 8 : 40, floor = nether ? 70 : 64;
                        var stone = (nether ? Blocks.NETHERRACK : Blocks.END_STONE).defaultBlockState();
                        var air = Blocks.AIR.defaultBlockState();
                        level.getChunk(x >> 4, z >> 4);
                        for (int dz = -4; dz <= 4; dz++)
                            for (int dx = -4; dx <= 4; dx++) {
                                level.setBlock(new BlockPos(x + dx, floor, z + dz), stone, 3);
                                for (int dy = 1; dy <= 5; dy++) level.setBlock(new BlockPos(x + dx, floor + dy, z + dz), air, 3);
                            }
                        level.setBlock(new BlockPos(x + 2, floor + 1, z + 3), Blocks.TORCH.defaultBlockState(), 3);
                        player.stopRiding();
                        player.teleportTo(level, x + 0.5, floor + 1, z - 3.5, 0, 15);
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                    });
                }
                if (pending != null && pending.isDone()) done();
                if (worldsShotAt == 0 && ticks > 40 && ready(dimension) && worldTicks > 70) {
                    worldsShotAt = ticks;
                    if (Boolean.TRUE.equals(shaderPackRun))
                        require(ShaderPacks.inUse(), "A shader pack must stay on in " + dimension.location());
                    capture(nether ? "140-nether-under-pack.png" : "141-end-under-pack.png");
                }
                if (worldsShotAt > 0 && ticks - worldsShotAt > 10 && queuedCapture == null) {
                    if (nether) { stage = 146; ticks = 0; }
                    else { stage = 40; ticks = 0; }
                }
                require(ticks < 1200, "Never reached " + dimension.location());
            }
            case 180 -> {
                liveControls = false;
                if (SolarMapSmoke.tick(game)) { stage = System.getProperty("beyondthecosmos.smoke.only", "").isEmpty() ? 190 : 40; ticks = 0; }
            }
            case 190 -> {
                liveControls = true;
                if (HyperdriveSmoke.tick(game)) { liveControls = false; stage = System.getProperty("beyondthecosmos.smoke.only", "").isEmpty() ? 195 : 40; ticks = 0; }
            }
            case 195 -> {
                liveControls = true; freeLook = true;
                if (OrbitSmoke.tick(game)) { liveControls = false; freeLook = false; stage = System.getProperty("beyondthecosmos.smoke.only", "").isEmpty() ? 197 : 40; ticks = 0; }
            }
            case 197 -> {
                if (ArrivalSmoke.tick(game)) { stage = System.getProperty("beyondthecosmos.smoke.only", "").isEmpty() ? 196 : 40; ticks = 0; }
            }
            case 196 -> {
                walking = CrossingSmoke.falling(); liveControls = true; freeLook = true;
                if (CrossingSmoke.tick(game)) {
                    liveControls = false; freeLook = false;
                    stage = System.getProperty("beyondthecosmos.smoke.only", "").isEmpty() ? 199 : 40; ticks = 0;
                }
            }
            case 199 -> {
                walking = true; liveControls = true;
                if (EngineSmoke.tick(game)) { walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 198 -> {
                walking = true; liveControls = true;
                if (RocketSmoke.tick(game)) { walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 201 -> {
                walking = true; liveControls = true; freeLook = true;
                if (CraftCrossingSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 202 -> {
                walking = true; liveControls = true; freeLook = true;
                if (CraftSpeedSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 203 -> {
                walking = true; liveControls = true; freeLook = true;
                if (CraftLandingSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 205 -> {
                walking = true; liveControls = true; freeLook = true;
                if (OrbitMapSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 236 -> {
                walking = OrbitGroundSmoke.onDeck(); liveControls = OrbitGroundSmoke.onDeck(); freeLook = true;
                if (OrbitGroundSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 216 -> {
                walking = true; liveControls = true; freeLook = true;
                if (RescaleSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 217 -> {
                walking = true; liveControls = true; freeLook = true;
                if (NodeSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 218 -> {
                walking = true; liveControls = true; freeLook = true;
                if (ReentrySmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 219 -> {
                walking = true; liveControls = true; freeLook = true;
                if (ParachuteSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 220 -> {
                walking = true; liveControls = true; freeLook = true;
                if (ShiftSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 221 -> {
                walking = true; liveControls = true; freeLook = true;
                if (DeepSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 224 -> {
                walking = true; liveControls = true; freeLook = true;
                if (RailsOrbitSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 227 -> {
                freeLook = true;
                if (CalmSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 228 -> {
                walking = true; liveControls = true; freeLook = true;
                if (PlanSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 226 -> {
                walking = true; liveControls = true; freeLook = true;
                if (MapWarpSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 225 -> {
                walking = RailsAloneSmoke.onDeck(); liveControls = RailsAloneSmoke.onDeck(); freeLook = true;
                if (RailsAloneSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 223 -> {
                freeLook = true;
                if (RailsSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 222 -> {
                walking = true; liveControls = true; freeLook = true;
                if (WarpSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 245 -> {
                freeLook = true;
                if (JupiterMoonsSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 229 -> {
                freeLook = true;
                if (JupiterSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 232 -> {
                freeLook = true;
                if (SaturnSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 233 -> {
                freeLook = true;
                if (SaturnMoonsSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 234 -> {
                freeLook = true;
                walking = liveControls = IcyMoonsSmoke.walks();
                if (IcyMoonsSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 237 -> {
                freeLook = true;
                walking = liveControls = TitanSmoke.walks();
                if (TitanSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 248 -> {
                freeLook = true;
                walking = liveControls = GargantuaSmoke.walks();
                if (GargantuaSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 247 -> {
                freeLook = true;
                if (GargantuaRollSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 249 -> {
                freeLook = true;
                boolean done = GargantuaFallSmoke.tick(game);
                walking = liveControls = GargantuaFallSmoke.walks();
                if (done) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 252 -> {
                freeLook = true;
                if (GargantuaSpeedSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 253 -> {
                freeLook = true;
                if (WormholeSpeedSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 262 -> {
                freeLook = true;
                if (OverhangSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 257 -> {
                freeLook = true;
                walking = liveControls = BobWatchSmoke.walks();
                if (BobWatchSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 256 -> {
                freeLook = true;
                walking = liveControls = PaceWatchSmoke.walks();
                if (PaceWatchSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 264 -> {
                freeLook = true;
                if (FloatLandSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 246 -> {
                freeLook = true;
                walking = liveControls = WormholeRingSmoke.walks();
                if (WormholeRingSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 235 -> {
                freeLook = true;
                if (IcySightsSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 238 -> {
                freeLook = true;
                if (FarGroundSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 230 -> {
                freeLook = true;
                walking = liveControls = CosmosCommandSmoke.walks();
                if (CosmosCommandSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 240 -> {
                freeLook = true; walking = true; liveControls = true;
                if (SuitSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 250 -> {
                freeLook = true;
                if (OresSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 258 -> {
                freeLook = true; walking = LagWatchSmoke.walks();
                if (LagWatchSmoke.tick(game)) { freeLook = false; walking = false; stage = 40; ticks = 0; }
            }
            case 259 -> {
                freeLook = true;
                if (SkySameSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 260 -> {
                freeLook = true;
                if (VoxelPlanetsSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 270 -> {
                freeLook = true;
                if (ConfigSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 271 -> {
                freeLook = true;
                if (WorkbenchSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 272 -> {
                walking = CouplingSmoke.walking(); liveControls = true; freeLook = true;
                if (CouplingSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 300 -> {
                walking = OrbitFlightSmoke.walking(); freeLook = true;
                if (OrbitFlightSmoke.tick(game)) { walking = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 301 -> {
                walking = true; liveControls = true; freeLook = true;
                if (DismountSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 305 -> {
                walking = false; freeLook = true;
                if (LaunchSmokeSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 304 -> {
                walking = SaturnVFlightSmoke.walking(); liveControls = true; freeLook = true;
                if (SaturnVFlightSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 303 -> {
                walking = true; liveControls = true; freeLook = true;
                if (EarthFlightSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 310 -> {
                walking = true; liveControls = true; freeLook = true;
                if (HomecomingSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 316 -> {
                walking = true; liveControls = true; freeLook = true;
                if (SavedReturnSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 311 -> {
                walking = true; liveControls = true; freeLook = true;
                if (QuitAboardSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 312 -> {
                walking = true; liveControls = true; freeLook = true;
                if (CabinEyesSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 313 -> {
                walking = true; liveControls = true; freeLook = true;
                if (WallsSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 314 -> {
                walking = true; liveControls = true; freeLook = true;
                if (HullSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 315 -> {
                walking = true; liveControls = true; freeLook = true;
                if (LookDownSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 318 -> {
                walking = true; liveControls = true; freeLook = true;
                if (FalsePlaceSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 317 -> {
                walking = true; liveControls = true; freeLook = true;
                if (RingFlightSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 302 -> {
                walking = true; liveControls = true; freeLook = true;
                if (GravitySmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 290 -> {
                walking = FuelSmoke.walking(); liveControls = true; freeLook = true;
                if (FuelSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 280 -> {
                walking = LegsSmoke.walking(); liveControls = true; freeLook = true;
                if (LegsSmoke.tick(game)) { walking = false; liveControls = false; freeLook = false; stage = 40; ticks = 0; }
            }
            case 242 -> {
                walking = SpaceLightSmoke.walking();
                if (SpaceLightSmoke.tick(game)) { walking = false; stage = 40; ticks = 0; }
            }
            case 241 -> {
                freeLook = true; walking = true; liveControls = true;
                if (RoomsSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 243 -> {
                freeLook = true;
                if (PowerSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 244 -> {
                freeLook = true;
                if (EclipseSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 231 -> {
                freeLook = true;
                walking = liveControls = BeltSmoke.walks();
                if (BeltSmoke.tick(game)) { freeLook = false; walking = false; liveControls = false; stage = 40; ticks = 0; }
            }
            case 204 -> {
                freeLook = true;
                if (RealisticSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 306 -> {
                freeLook = true;
                if (ShowcaseSmoke.tick(game)) { freeLook = false; stage = 40; ticks = 0; }
            }
            case 307 -> {
                if (ShowcaseSmoke.glance(game)) { stage = 2; next(); }
            }
            case 40 -> {
                if (ticks == 1 && Boolean.TRUE.equals(shaderPackRun)) {
                    int pauses = ShaderPackSwitch.pauses(), resumes = ShaderPackSwitch.resumes();
                    System.out.println("COSMOS_SMOKE: shader pack checked in " + shaderWorldChecks + " world visits; switched off " + pauses
                            + " times beyond Earth and back on " + resumes + " times");
                    String only = System.getProperty("beyondthecosmos.smoke.only", "");
                    int visitsWanted = only.startsWith("floatland") || only.startsWith("pacewatch") ? 1 : 2;
                    if (editionPack) {
                        System.out.println("COSMOS_SMOKE: Beyond the Cosmos edition: sky layer drawn " + PackSkyLayer.layersDrawn()
                                + " frames, read by the pack " + PackSkyLayer.packReads() + " times");
                        int ownSkyPauses = ShaderPackSwitch.everyPackOffPauses();
                        require(shaderWorldChecks >= visitsWanted && pauses == ownSkyPauses && editionDrew(),
                                "A Beyond the Cosmos edition must stay on everywhere but on Titan and Gargantua's planets and draw the mod's sky: switched off " + pauses
                                        + " times, " + ownSkyPauses + " of them on those");
                    } else {
                        require(shaderWorldChecks >= visitsWanted && (only.equals("sky") || only.equals("aurora") || only.equals("worlds") || only.equals("bench")
                                        || visitsWanted == 1 || pauses > 0 && (resumes > 0 || only.equals("mars") || only.equals("night"))),
                                "The shader pack must have been switched off in space and back on at Earth or Mars");
                    }
                }
                if (ticks > 2) {
                    Path report = game.gameDirectory.toPath().resolve("validation/smoke-result.json");
                    Files.createDirectories(report.getParent());
                    Files.writeString(report, "{\n  \"status\": \"PASS\",\n  \"checks\": " + CHECKS.get()
                            + ",\n  \"screenshots\": " + CAPTURES.get() + ",\n  \"world\": \"" + WORLD
                            + "\",\n  \"completedAt\": \"" + Instant.now() + "\"\n}\n");
                    System.out.println("COSMOS_SMOKE: places told: " + OwnPlace.taken + " believed, " + OwnPlace.refused + " refused; spots on ships: " + DeckSpot.refused + " refused");
                System.out.println("COSMOS_SMOKE: PASS - " + CHECKS.get() + " checks, " + CAPTURES.get()
                            + " screenshots; mode=" + System.getProperty("beyondthecosmos.smoke.only","full"));
                    game.stop(); next();
                }
            }
        }
    }
    private CosmosClientSmoke() {}
}
