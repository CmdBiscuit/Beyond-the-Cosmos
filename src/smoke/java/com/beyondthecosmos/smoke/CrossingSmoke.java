package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.AheadChunks;
import com.beyondthecosmos.client.space.CosmosTransitionScreen;
import com.beyondthecosmos.client.space.CosmosTravelView;
import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.LazySectionBuffers;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.SpaceFrameCamera;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.SpaceTravelEvents;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Crossings between the worlds and space as a player flies them, filmed. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
final class CrossingSmoke {
    static {
        if ("fall".equals(System.getProperty("beyondthecosmos.smoke.only"))) step = 10;
    }
    private record Run(String name, CelestialBody body, boolean up, double x, double z, boolean hover,
                       boolean ahead, boolean horizon, long dayTime) {}
    private static final Random FRESH = new Random();
    private static final double EARTH_FACE_WIDTH = 2 * CelestialBodies.EARTH.halfSize() * CelestialBodies.EARTH.surfaceScale();
    private static final Run[] RUNS = {
            new Run("up", CelestialBodies.EARTH, true, -5200.5, 2400.5, true, true, false, -1),
            new Run("down", CelestialBodies.EARTH, false, -5200.5, 2400.5, true, true, false, -1),
            new Run("down-fresh", CelestialBodies.EARTH, false, 20000.5 + FRESH.nextInt(60000), -20000.5 + FRESH.nextInt(40000), false, false, false, -1),
            new Run("venus", CelestialBodies.VENUS, false, -15000.5 + FRESH.nextInt(30000), -15000.5 + FRESH.nextInt(30000), false, true, false, -1),
            new Run("up-sky", CelestialBodies.EARTH, true, 110200.5, -8400.5, false, true, true, 1500),
            new Run("down-sky", CelestialBodies.EARTH, false, 110200.5, -8400.5, false, true, true, 1500),
            new Run("venus-up-sky", CelestialBodies.VENUS, true, 3400.5, -560.5, false, true, true, -1),
            new Run("venus-down-sky", CelestialBodies.VENUS, false, 3400.5, -560.5, false, true, true, -1),
            new Run("mars-up-sky", CelestialBodies.MARS, true, 2600.5, 1800.5, false, true, true, -1),
            new Run("mars-down-sky", CelestialBodies.MARS, false, 2600.5, 1800.5, false, true, true, -1),
            new Run("moon-up-sky", CelestialBodies.MOON, true, CelestialBodies.MOON_NEAR_SIDE_X + 1200.5, -900.5, false, true, true, -1),
            new Run("moon-down-sky", CelestialBodies.MOON, false, CelestialBodies.MOON_NEAR_SIDE_X + 1200.5, -900.5, false, true, true, -1),
            new Run("up-pole", CelestialBodies.EARTH, true, CubeFace.SOUTH.ordinal() * EARTH_FACE_WIDTH + 1800.5, 1200.5, false, true, false, -1),
            new Run("down-pole", CelestialBodies.EARTH, false, CubeFace.SOUTH.ordinal() * EARTH_FACE_WIDTH + 1800.5, 1200.5, false, true, false, -1)};
    private static final double ROUND_FAR_SOUTH_Z = 99600.5;
    private static final Run[] ROUND_RUNS = Stream.concat(Arrays.stream(RUNS, 0, RUNS.length - 2), Stream.of(
            new Run("up-pole", CelestialBodies.EARTH, true, 1800.5, ROUND_FAR_SOUTH_Z, false, true, false, -1),
            new Run("down-pole", CelestialBodies.EARTH, false, 1800.5, ROUND_FAR_SOUTH_Z, false, true, false, -1))).toArray(Run[]::new);
    private static Run[] runs() { return PlanetShape.round() ? ROUND_RUNS : RUNS; }
    private static final int FRAMES_AFTER = 24, TICKS_AFTER = 40;
    private static final double LONGEST_STILL = 200;
    private static final double LONGEST_STILL_HELD = 100;
    private static final double MOST_TURN = 2;
    private static final int DOWN_START = 40;
    private static final int MOST_TICKS_DOWN = 40;
    private static double descentLength(CelestialBody body) {
        return body.launchClearance() - body.entryClearance() + DOWN_START / body.surfaceScale();
    }
    private static int mostTicksDown(CelestialBody body) {
        double speed = CosmosConfig.SPACE_FLIGHT_SPEED.get();
        double slowing = speed / SpaceEnvironment.SINK_PER_BLOCK, top = 3 * speed / (1 - 0.6);
        return MOST_TICKS_DOWN + (int) Math.ceil(Math.max(0, descentLength(body) - slowing) / top);
    }
    private static int cameDown = -1;
    private static int followedBefore;
    private static long followedTicksBefore;
    private static int step, ticks, run, retries;
    private static volatile boolean filming, crossed;
    private static int shot, framesAfter, ticksAfter, standIns;
    private static long lastTick = -1, lastFrame;
    private static float roll;
    private static Vec3 lookBefore = Vec3.ZERO, upBefore = Vec3.ZERO;
    private static Vec3 arrival;
    private static long arrivalTick;
    private static boolean groundThere;
    private static double movedOn = -1;

    private static final int GRID_WIDE = 160, GRID_HIGH = 90;
    private static final int CHANGE = 24;
    private static final double MOST_CHANGED = 0.04;
    private static long ticksOver = 1;
    private static int[] lastBrightness;
    private static double[] atCrossing = new double[3];
    private static double worstAfter;
    static int[] brightness(NativeImage image) {
        int[] values = new int[GRID_WIDE * GRID_HIGH];
        for (int y = 0; y < GRID_HIGH; y++) for (int x = 0; x < GRID_WIDE; x++) {
            int pixel = image.getPixelRGBA(x * image.getWidth() / GRID_WIDE, y * image.getHeight() / GRID_HIGH);
            values[y * GRID_WIDE + x] = ((pixel & 255) * 299 + ((pixel >> 8) & 255) * 587 + ((pixel >> 16) & 255) * 114) / 1000;
        }
        return values;
    }
    private static final int BLOCK = 4;
    static double[] changed(int[] before, int[] after) {
        double[] share = new double[3];
        int wide = GRID_WIDE / BLOCK, high = GRID_HIGH / BLOCK;
        for (int by = 0; by < high; by++) for (int bx = 0; bx < wide; bx++) {
            int difference = 0;
            for (int y = by * BLOCK; y < (by + 1) * BLOCK; y++) for (int x = bx * BLOCK; x < (bx + 1) * BLOCK; x++)
                difference += after[y * GRID_WIDE + x] - before[y * GRID_WIDE + x];
            if (Math.abs(difference) >= CHANGE * BLOCK * BLOCK / 2) share[Math.min(2, by * 3 / high)]++;
        }
        for (int third = 0; third < 3; third++) share[third] /= wide * high / 3.0;
        return share;
    }

    private static int runTicks;
    private static double poleStartY;
    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        runTicks++;
        CosmosClientSmoke.done();
        if (step >= 10) return fall(game);
        Run here = runs()[run];
        boolean up = here.up;
        var body = here.body;
        switch (step) {
            case 0 -> {
                if (ticks == 1) game.options.hideGui = true;
                if (ticks == 20) CosmosClientSmoke.server(player -> {
                    CosmosConfig.LOAD_AHEAD.set(here.ahead);
                    if (here.dayTime >= 0) player.server.overworld().setDayTime(here.dayTime);
                    if (player.isPassenger()) player.stopRiding();
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    long time = player.level().getGameTime();
                    double dy = here.horizon ? -8 : -40, ahead = here.horizon ? 1.4 : 1;
                    if (up) {
                        var surface = player.server.getLevel(body.surfaceDimension());
                        Vec3 start = new Vec3(here.x, body.exitAltitude() - 24, here.z);
                        if (player.level() != surface) player.teleportTo(surface, start.x, start.y, start.z, 0, 0);
                        CosmosClientSmoke.look(player, start, start.add(60 * ahead, dy, 40 * ahead));
                    } else {
                        if (!player.level().dimension().equals(CelestialBodies.SPACE))
                            SpaceTravel.launch(player, CelestialBodies.forSurface(player.level().dimension()).orElse(CelestialBodies.EARTH));
                        SpaceTravel.data(player).putDouble(body.id() + "AnchorX", here.x);
                        Vec3 start = body.spacePosition(new Vec3(here.x, body.exitAltitude() + DOWN_START, here.z), time);
                        Vec3 toward = body.spacePosition(new Vec3(here.x + 60 * ahead, body.exitAltitude() + DOWN_START + dy, here.z + 40 * ahead), time);
                        var slot = SpaceFrame.of(body);
                        CosmosClientSmoke.look(player, slot.toLocal(start, time), slot.toLocal(toward, time));
                    }
                });
                ResourceKey<Level> start = up ? body.surfaceDimension() : CelestialBodies.SPACE;
                if (ticks > 60 && CosmosClientSmoke.ready(start)) {
                    poleStartY = game.player.getY();
                    next();
                    if (!here.hover) step = 2;
                    crossed = false; filming = false; shot = 0; framesAfter = 0; ticksAfter = 0; standIns = 0; movedOn = -1; arrival = null; cameDown = -1; playerBefore = null;
                    lookBefore = upBefore = Vec3.ZERO;
                    followedBefore = SpaceCarry.clockChangesFollowed;
                    followedTicksBefore = SpaceCarry.clockTicksFollowed;
                    HeldWorlds.busiestTickNanos = 0;
                    HeldWorlds.heldTickNanos = 0;
                    runTicks = 0;
                    lastBrightness = null; atCrossing = new double[3]; worstAfter = 0;
                }
                CosmosClientSmoke.require(ticks < 1200, "The crossing film never got into position for the " + here.name + " run");
            }
            case 1 -> {
                if (ticks >= 200) next();
            }
            case 2 -> {
                ResourceKey<Level> from = up ? body.surfaceDimension() : CelestialBodies.SPACE;
                if (ticks == 1 && !crossed && !game.level.dimension().equals(from) && retries < 2) {
                    retries++;
                    System.out.println("COSMOS_SMOKE: crossing " + here.name + ": already across before the run began; setting it up again");
                    step = 0; ticks = 0;
                    break;
                }
                (up ? game.options.keyJump : game.options.keyShift).setDown(true);
                double y = game.player.getY(), line = body.exitAltitude();
                boolean near = up ? game.level.dimension().equals(body.surfaceDimension()) && y > line - 8
                        : game.level.dimension().equals(CelestialBodies.SPACE) && aboveCrossing(game, body) < 12 / body.surfaceScale();
                if (near || crossed) filming = true;
                if (near && !crossed) startSampling();
                if (!up && cameDown < 0 && (crossed || game.level.dimension().equals(CelestialBodies.SPACE) && aboveCrossing(game, body) <= 0)) cameDown = ticks;
                if (crossed && ticksAfter >= TICKS_AFTER) {
                    filming = false;
                    (up ? game.options.keyJump : game.options.keyShift).setDown(false);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: filmed %d shots; the ground %s there at the new world's first frame; "
                            + "the player went on %.2f blocks (as the surface counts them) in the next ten ticks", here.name, shot, groundThere ? "was" : "was not yet", movedOn));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: the world held took at most %.2f ms of a tick, %.3f ms a tick on average over %d ticks",
                            here.name, HeldWorlds.busiestTickNanos / 1e6,
                            HeldWorlds.heldTickNanos / 1e6 / Math.max(1, runTicks), runTicks));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: at the crossing (%d ticks over it) %.1f%% of the top third of the screen changed, "
                            + "%.1f%% of the middle, %.1f%% of the bottom; afterwards at most %.1f%% of a third from one frame to the next",
                            here.name, ticksOver, atCrossing[0] * 100, atCrossing[1] * 100, atCrossing[2] * 100, worstAfter * 100));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: in space the clock moved by other than a tick %d times over the run (%d ticks in all), the player along with the world",
                            here.name, SpaceCarry.clockChangesFollowed - followedBefore,
                            SpaceCarry.clockTicksFollowed - followedTicksBefore));
                    double most = Math.max(atCrossing[0], Math.max(atCrossing[1], atCrossing[2])), allowed = MOST_CHANGED * ticksOver;
                    if (!CosmosClientSmoke.shaderPackRun())
                        CosmosClientSmoke.require(most < allowed, String.format(Locale.ROOT,
                                "At the %s crossing %.1f%% of a third of the screen changed over its %d ticks (at most %.0f%%): something popped in or out",
                                here.name, most * 100, ticksOver, allowed * 100));
                    CosmosClientSmoke.require(standIns == 0, "The " + here.name + " crossing showed the stand-in view on " + standIns
                            + " frames (the new world should be drawn from its first frame, whether or not its ground has come)");
                    CosmosClientSmoke.require(movedOn > 0.5, String.format(Locale.ROOT,
                            "After the %s crossing the player went on only %.2f blocks in ten ticks (the ground %s there): they should fly on at once",
                            here.name, movedOn, groundThere ? "was" : "was not yet"));
                    if (here.name.equals("mars-down-sky")) CosmosClientSmoke.require(nudge == 2, "The clock was never put back over Mars before the mars-down-sky run (nudge)");
                    if (!up) {
                        int mostTicks = mostTicksDown(body);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: came down to the crossing in %d ticks from a standstill %.1f space blocks above it (at most %d)",
                                here.name, cameDown, descentLength(body), mostTicks));
                        CosmosClientSmoke.require(cameDown > 0 && cameDown <= mostTicks, String.format(Locale.ROOT,
                                "Sinking onto %s (the %s run) from a standstill 56 blocks above the crossing (%.1f space blocks) took %d ticks (at most %d): it should go in at once",
                                body.id(), here.name, descentLength(body), cameDown, mostTicks));
                    }
                    if (++run < runs().length) { step = 0; ticks = 0; retries = 0; break; }
                    step = 10; ticks = 0;
                    break;
                }
                if (ticks % 200 == 0 || ticks >= 1199) {
                    double above = game.level.dimension().equals(CelestialBodies.SPACE) ? aboveCrossing(game, body) * body.surfaceScale()
                            : game.player.getY() - (body.exitAltitude() - (up ? 0 : 16));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s, tick %d: in %s, %.1f blocks from the crossing height", runs()[run].name, ticks,
                            game.level.dimension().location().getPath(), above));
                }
                CosmosClientSmoke.require(ticks < 1200, "The " + runs()[run].name + " run never crossed");
            }
        }
        return false;
    }
    private static void next() { step++; ticks = 0; }

    private static double aboveCrossing(Minecraft game, CelestialBody body) {
        long tick = SpaceCarry.placeTick(game.level);
        return body.distanceToSurface(SpaceFrame.toTrue(game.player.position(), tick), tick) - body.entryClearance();
    }

    private static final int[] FALL_SHOTS = {5600, 4800, 4000, 3200, 2400, 1400, 1150, 900, 650, 450, 320, 270, 220};
    private static final double FALL_X = -5200.5, FALL_Z = 2400.5;
    private static final double GROUND_SPREAD = 4, SEA_SPREAD = 2.5, SEA_MEAN = 120;
    private static int fall, fallTicks;
    private static final double[] fallSpread = new double[FALL_SHOTS.length], fallMean = new double[FALL_SHOTS.length];
    private static volatile boolean falling;
    private static int[] lastFallBrightness;
    private static long lastFallTick = -1;
    private static final double[] fallWorst = new double[3], fallWorstAt = new double[3], fallWorstHigh = new double[3], fallWorstHighAt = new double[3];

    static boolean falling() { return falling; }

    private static boolean fall(Minecraft game) {
        var earth = CelestialBodies.EARTH;
        switch (step) {
            case 10 -> {
                if (ticks == 1) {
                    game.options.hideGui = true; fall = 0; fallTicks = 0; falling = false; lastFallBrightness = null;
                    Arrays.fill(fallWorst, 0); Arrays.fill(fallWorstHigh, 0);
                }
                if (ticks == 20) CosmosClientSmoke.server(player -> {
                    CosmosConfig.LOAD_AHEAD.set(true);
                    player.server.overworld().setDayTime(6000);
                    if (player.isPassenger()) player.stopRiding();
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    Vec3 start = new Vec3(FALL_X, earth.exitAltitude() - 16, FALL_Z);
                    if (player.level() != player.server.overworld()) player.teleportTo(player.server.overworld(), start.x, start.y, start.z, 0, 0);
                    CosmosClientSmoke.look(player, start, start.add(60, -42, 40));
                });
                if (ticks > 60 && CosmosClientSmoke.ready(Level.OVERWORLD)) next();
                CosmosClientSmoke.require(ticks < 1200, "The fall down Earth's air never got into position");
            }
            case 11 -> {
                if (ticks == 100) {
                    falling = true;
                    game.player.getAbilities().flying = false;
                    CosmosClientSmoke.server(player -> { player.getAbilities().flying = false; player.onUpdateAbilities(); });
                    next();
                }
            }
            case 12 -> {
                game.player.getAbilities().flying = false;
                if (ticks % 100 == 0) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: fall, tick %d: at Y %.1f", ticks, game.player.getY()));
                CosmosClientSmoke.require(ticks < 1200 + 20 * (int) ((earth.exitAltitude() - 1500) / 70), String.format(Locale.ROOT, "The fall down Earth's air never got below Y %d (at %.1f)",
                        FALL_SHOTS[Math.min(fall, FALL_SHOTS.length - 1)], game.player.getY()));
                if (fall < FALL_SHOTS.length) break;
                falling = false;
                game.player.getAbilities().flying = true;
                CosmosClientSmoke.server(player -> { player.getAbilities().flying = true; player.onUpdateAbilities(); player.setDeltaMovement(Vec3.ZERO); });
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: fall: at most %.1f%% of the top third of the screen changed from one tick to the next (at Y %.0f), "
                                + "%.1f%% of the middle (at Y %.0f), %.1f%% of the bottom (at Y %.0f); above Y 300 at most %.1f%% (at Y %.0f), %.1f%% (at Y %.0f), %.1f%% (at Y %.0f)",
                        fallWorst[0] * 100, fallWorstAt[0], fallWorst[1] * 100, fallWorstAt[1], fallWorst[2] * 100, fallWorstAt[2],
                        fallWorstHigh[0] * 100, fallWorstHighAt[0], fallWorstHigh[1] * 100, fallWorstHighAt[1], fallWorstHigh[2] * 100, fallWorstHighAt[2]));
                if (!CosmosClientSmoke.shaderPackRun())
                    CosmosClientSmoke.require(fallWorstHigh[0] < MOST_CHANGED, String.format(Locale.ROOT,
                            "Falling down Earth's air, %.1f%% of the top third of the screen changed in one tick at Y %.0f (at most %.0f%%): something popped in or out",
                            fallWorstHigh[0] * 100, fallWorstHighAt[0], MOST_CHANGED * 100));
                if (!CosmosClientSmoke.shaderPackRun()) for (int i = 0; i < FALL_SHOTS.length; i++)
                    CosmosClientSmoke.require(fallSpread[i] > GROUND_SPREAD || (fallSpread[i] > SEA_SPREAD && fallMean[i] < SEA_MEAN), String.format(Locale.ROOT,
                            "Falling past Y %d the lower third of the view was nearly even (brightness spread %.1f, mean %.0f): the ground below is not shown there",
                            FALL_SHOTS[i], fallSpread[i], fallMean[i]));
                next();
            }
            case 13 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    Vec3 high = new Vec3(FALL_X, 900, FALL_Z);
                    CosmosClientSmoke.look(player, high, high.add(0.01, -100, 0));
                });
                if (ticks == 40) CosmosClientSmoke.capture("fall-earth-y0900-down.png");
                if (ticks < 46 || CosmosClientSmoke.capturing()) break;
                if (run == runs().length &&!ModList.get().isLoaded("sodium") && !ModList.get().isLoaded("embeddium"))
                    CosmosClientSmoke.require(LazySectionBuffers.deferred > 0 && LazySectionBuffers.made > 0, "Chunk sections' buffers: "
                            + LazySectionBuffers.deferred + " made without graphics objects, " + LazySectionBuffers.made + " given them since (both should be some)");
                game.options.hideGui = false;
                return true;
            }
        }
        return false;
    }

    private static void fallFrame(Minecraft game) {
        long tick = game.level.getGameTime();
        boolean shoot = fall < FALL_SHOTS.length && game.player.getY() <= FALL_SHOTS[fall];
        if (tick == lastFallTick && !shoot) return;
        var image = Screenshot.takeScreenshot(game.getMainRenderTarget());
        int[] brightness = brightness(image);
        if (tick != lastFallTick) {
            if (lastFallBrightness != null && fallTicks > 10) {
                double[] change = changed(lastFallBrightness, brightness);
                double y = game.player.getY();
                for (int third = 0; third < 3; third++) {
                    if (change[third] > fallWorst[third]) { fallWorst[third] = change[third]; fallWorstAt[third] = y; }
                    if (y > 300 && change[third] > fallWorstHigh[third]) { fallWorstHigh[third] = change[third]; fallWorstHighAt[third] = y; }
                }
            }
            fallTicks++;
            lastFallBrightness = brightness;
            lastFallTick = tick;
        }
        if (!shoot) { image.close(); return; }
        double sum = 0, squares = 0;
        int count = 0;
        for (int y = GRID_HIGH * 2 / 3; y < GRID_HIGH; y++) for (int x = 0; x < GRID_WIDE; x++, count++) {
            sum += brightness[y * GRID_WIDE + x];
            squares += (double) brightness[y * GRID_WIDE + x] * brightness[y * GRID_WIDE + x];
        }
        double mean = sum / count, spread = Math.sqrt(Math.max(0, squares / count - mean * mean));
        fallSpread[fall] = spread;
        fallMean[fall] = mean;
        String file = String.format(Locale.ROOT, "fall-earth-y%04d.png", FALL_SHOTS[fall]);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: fall %s at Y %.1f falling %.2f blocks a tick: the lower third's brightness %.0f, spread %.1f",
                file, game.player.getY(), -game.player.getDeltaMovement().y, mean, spread));
        fall++;
        var saved = new File(new File(game.gameDirectory, "screenshots"), file);
        Util.ioPool().execute(() -> {
            try { image.writeToFile(saved); } catch (Exception e) { System.out.println("COSMOS_SMOKE: could not save " + file + ": " + e); } finally { image.close(); }
        });
    }

    private static long swappedAt, collectedAtSwap;
    private static volatile boolean timingFirst;
    private static long deferredBefore, madeBefore;

    private static final Map<String, Integer> SAMPLES = new ConcurrentHashMap<>(), PATHS = new ConcurrentHashMap<>();
    private static volatile Thread sampler;
    private static void startSampling() {
        if (sampler != null) return;
        SAMPLES.clear();
        PATHS.clear();
        deferredBefore = LazySectionBuffers.deferred;
        madeBefore = LazySectionBuffers.made;
        Thread game = Thread.currentThread();
        sampler = new Thread(() -> {
            while (sampler == Thread.currentThread()) {
                var stack = game.getStackTrace();
                StringBuilder deepest = new StringBuilder();
                int shown = 0;
                for (var frame : stack) {
                    if (!own(frame)) continue;
                    deepest.append(name(frame)).append(" < ");
                    if (++shown == 6) break;
                }
                SAMPLES.merge(deepest.toString(), 1, Integer::sum);
                int from = stack.length - 1;
                while (from >= 0 && !stack[from].getMethodName().equals("handleRespawn") && !stack[from].getMethodName().equals("switchTo")) from--;
                if (from < 0) {
                    from = stack.length - 1;
                    while (from >= 0 && !stack[from].getMethodName().equals("runTick")) from--;
                }
                if (from > 0) {
                    StringBuilder path = new StringBuilder(name(stack[from]));
                    shown = 0;
                    for (int i = from - 1; i >= 0 && shown < 8; i--) {
                        if (!own(stack[i])) continue;
                        path.append(" > ").append(name(stack[i]));
                        shown++;
                    }
                    PATHS.merge(path.toString(), 1, Integer::sum);
                }
                long next = System.nanoTime() + 1_000_000;
                while (System.nanoTime() < next) Thread.onSpinWait();
            }
        }, "crossing sampler");
        sampler.setDaemon(true);
        sampler.start();
    }
    private static boolean own(StackTraceElement frame) {
        String name = frame.getClassName();
        return !(name.startsWith("java.") || name.startsWith("jdk.") || name.startsWith("sun.") || name.startsWith("org.lwjgl"));
    }
    private static String name(StackTraceElement frame) {
        String name = frame.getClassName();
        return name.substring(name.lastIndexOf('.') + 1) + '.' + frame.getMethodName();
    }
    private static void stopSampling() {
        sampler = null;
        int total = SAMPLES.values().stream().mapToInt(Integer::intValue).sum();
        System.out.println("COSMOS_SMOKE: crossing " + runs()[run].name + " samples: " + total);
        SAMPLES.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(12)
                .forEach(entry -> System.out.println("COSMOS_SMOKE: crossing " + runs()[run].name + " sample " + entry.getValue() + "x " + entry.getKey()));
        PATHS.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(16)
                .forEach(entry -> System.out.println("COSMOS_SMOKE: crossing " + runs()[run].name + " path " + entry.getValue() + "x " + entry.getKey()));
    }

    private static long unloadedAt, loadedAt, respawnScreenAt, frameBefore;
    @SubscribeEvent public static void unloaded(LevelEvent.Unload event) {
        if (filming && event.getLevel().isClientSide()) unloadedAt = System.nanoTime();
    }
    @SubscribeEvent public static void loaded(LevelEvent.Load event) {
        if (filming && event.getLevel().isClientSide()) { loadedAt = System.nanoTime(); frameBefore = lastFrame; }
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void screen(ScreenEvent.Opening event) {
        if (filming && event.getNewScreen() instanceof CosmosTransitionScreen) respawnScreenAt = System.nanoTime();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void crossing(ClientPlayerNetworkEvent.Clone event) {
        if ((filming || step == 2) && !event.getOldPlayer().level().dimension().equals(event.getNewPlayer().level().dimension())) {
            filming = true;
            crossed = true;
            heldSwap = false;
            swappedAt = System.nanoTime();
            collectedAtSwap = collected();
            PHASES.setLength(0);
            timingFirst = true;
        }
    }
    private static boolean heldSwap;
    private static Object playerBefore;
    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void swapped(HeldWorlds.Swapped event) {
        if (!filming && step != 2) return;
        filming = true;
        crossed = true;
        heldSwap = true;
        swappedAt = System.nanoTime();
        loadedAt = unloadedAt = respawnScreenAt = swappedAt;
        frameBefore = lastFrame;
        collectedAtSwap = collected();
        PHASES.setLength(0);
        timingFirst = true;
    }
    private static long collected() {
        long total = 0;
        for (var collector : ManagementFactory.getGarbageCollectorMXBeans()) total += Math.max(0, collector.getCollectionTime());
        return total;
    }

    private static final StringBuilder PHASES = new StringBuilder();
    private static void phase(String what) {
        if (timingFirst) PHASES.append(String.format(Locale.ROOT, ", %s %.0f", what, (System.nanoTime() - frameBefore) / 1e6));
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void tickStart(ClientTickEvent.Pre event) { phase("tick"); }
    @SubscribeEvent(priority = EventPriority.LOWEST) public static void tickEnd(ClientTickEvent.Post event) { phase("tick end"); }
    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void frameStart(RenderFrameEvent.Pre event) { phase("frame"); }
    @SubscribeEvent public static void stage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) phase("sky");
        else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) phase("blocks");
        else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) phase("level");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public static void angles(ViewportEvent.ComputeCameraAngles event) { roll = event.getRoll(); }

    private static int nudge;
    private static Vec3 nudgeSpot;
    private static int[] nudgeBrightness;
    @SubscribeEvent(priority = EventPriority.LOWEST) public static void nudge(RenderFrameEvent.Post event) {
        if (nudge >= 2 || step != 0 || run >= runs().length || !runs()[run].name.equals("mars-down-sky") || ticks < 5 || ticks >= 19) return;
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null || !game.level.dimension().equals(CelestialBodies.SPACE)) return;
        double drawn = game.level.getGameTime() + 1;
        Vec3 spot = CelestialBodies.MARS.surfacePosition(SpaceFrame.toTrue(game.player.position(), drawn), runs()[run].x, 0, drawn);
        var image = Screenshot.takeScreenshot(game.getMainRenderTarget());
        int[] brightness = brightness(image);
        image.close();
        if (nudge == 0) {
            nudgeSpot = spot;
            nudgeBrightness = brightness;
            game.level.setGameTime(game.level.getGameTime() - 1);
            nudge = 1;
            return;
        }
        nudge = 2;
        double moved = Math.hypot(spot.x - nudgeSpot.x, spot.z - nudgeSpot.z);
        double[] change = changed(nudgeBrightness, brightness);
        double most = Math.max(change[0], Math.max(change[1], change[2]));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing: hovering over Mars, the clock put a tick back: the player went %.2f blocks across its ground (as it is drawn), "
                + "%.1f%% of the top third of the screen changed, %.1f%% of the middle, %.1f%% of the bottom", moved, change[0] * 100, change[1] * 100, change[2] * 100));
        CosmosClientSmoke.require(moved < 2, String.format(Locale.ROOT,
                "With the clock put a tick back over Mars the player went %.1f blocks across its ground: they should go along with the world (SpaceCarry.followClock)", moved));
        if (!CosmosClientSmoke.shaderPackRun()) CosmosClientSmoke.require(most < MOST_CHANGED, String.format(Locale.ROOT,
                "With the clock put a tick back over Mars %.1f%% of a third of the screen changed in a frame (at most %.0f%%): the world under the player jumped", most * 100, MOST_CHANGED * 100));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public static void frame(RenderFrameEvent.Post event) {
        var game = Minecraft.getInstance();
        if (falling && game.level != null && game.player != null) { fallFrame(game); return; }
        if (!filming) return;
        if (game.level == null || game.player == null) return;
        long tick = game.level.getGameTime();
        if (crossed && framesAfter >= FRAMES_AFTER) {
            if (tick == lastTick) return;
            ticksAfter++;
        }
        if (crossed) framesAfter++;
        if (crossed && framesAfter == 1) ticksOver = Math.max(1, tick - lastTick);
        lastTick = tick;
        var camera = game.gameRenderer.getMainCamera();
        Vec3 look = new Vec3(camera.getLookVector()), upward = new Vec3(camera.getUpVector());
        Vec3 surfaceLook = look, surfaceUp = upward;
        if (game.level.dimension().equals(CelestialBodies.SPACE)) {
            var frame = SpaceFrameCamera.frameAt(camera.getPosition(), tick + event.getPartialTick().getGameTimeDeltaPartialTick(false));
            if (frame != null) { surfaceLook = frame.toSurface(look); surfaceUp = frame.toSurface(upward); }
        }
        boolean standIn = CosmosTravelView.hasView();
        if (crossed && standIn) standIns++;
        long now = System.nanoTime();
        if (crossed && arrival != null && movedOn < 0 && runTicks - arrivalTick >= 10)
            movedOn = game.player.position().distanceTo(arrival) * (game.level.dimension().equals(CelestialBodies.SPACE) ? runs()[run].body.surfaceScale() : 1);
        if (timingFirst) {
            timingFirst = false;
            stopSampling();
            arrival = game.player.position();
            arrivalTick = runTicks;
            groundThere = game.level.getChunkSource().hasChunk(game.player.getBlockX() >> 4, game.player.getBlockZ() >> 4);
            double still = (now - frameBefore) / 1e6;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: %s; the swap took %.2f ms; the last world held took %.1f ms at once, at most %.1f ms a tick building its grid, %.1f ms taking it up; holds %d, swaps %d, Minecraft's own changes of world %d; the same player %s",
                    runs()[run].name, heldSwap ? "swapped into the world held ready" : "went through Minecraft's change of world",
                    HeldWorlds.switchNanos / 1e6, HeldWorlds.holdNanos / 1e6,
                    HeldWorlds.buildNanos / 1e6, HeldWorlds.takeUpNanos / 1e6,
                    HeldWorlds.holds, HeldWorlds.switches,
                    HeldWorlds.respawns, game.player == playerBefore ? "went on" : "was made anew"));
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: the server's arrival lay %.2f blocks from the player's own (as the surface counts them; -1: none of their own)",
                    runs()[run].name, HeldWorlds.arrivalApart));
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: the server took the player across by %s (its clock %d ticks on from the tick that place was for); "
                            + "by its own copy of them at its own clock they would have crossed %.2f blocks from there%s",
                    runs()[run].name, SpaceTravelEvents.lastByOwnPlace ? "where their game had them" : "its own copy of them", SpaceTravelEvents.lastTicksApart,
                    SpaceTravelEvents.lastServerApart, runs()[run].up ? "" : String.format(Locale.ROOT, ", %.2f blocks higher above the crossing", SpaceTravelEvents.lastServerHigher)));
            CosmosClientSmoke.require(SpaceTravelEvents.lastByOwnPlace, "The " + runs()[run].name
                    + " crossing went by the server's own copy of the player: it should go by where their game had them (OwnPlace)");
            CosmosClientSmoke.require(playerBefore != null, "The " + runs()[run].name + " crossing came before a frame of it was filmed: "
                    + "the player was taken across before their game reached the crossing");
            CosmosClientSmoke.require(heldSwap, "The " + runs()[run].name + " crossing went through Minecraft's change of world: it should swap into the world held ready (HeldWorlds)");
            if (runs()[run].name.endsWith("-pole")) {
                double spaceY = runs()[run].up ? game.player.getY() : poleStartY;
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: in space at Y %.0f, health %.1f of %.1f",
                        runs()[run].name, spaceY, game.player.getHealth(), game.player.getMaxHealth()));
                CosmosClientSmoke.require(spaceY < -2096, "The " + runs()[run].name + " crossing should lie past space's floor: Y " + spaceY);
                CosmosClientSmoke.require(game.player.getHealth() >= game.player.getMaxHealth(), "Nothing may hurt the player past space's floor: health " + game.player.getHealth());
            }
            CosmosClientSmoke.require(game.player == playerBefore, "The " + runs()[run].name + " crossing made a new player: the same one should go on into the world held ready");
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s timing (ms from the last frame before): new world made %.0f, old world let go %.0f, "
                            + "frame without the world %.0f, new player %.0f, receiving screen %.0f, first frame end %.0f; %d chunks placed ahead in %.0f ms; "
                            + "garbage collection %d ms; section buffers made without graphics objects %d, given them since %d",
                    runs()[run].name, (loadedAt - frameBefore) / 1e6, (unloadedAt - frameBefore) / 1e6, (lastFrame - frameBefore) / 1e6, (swappedAt - frameBefore) / 1e6,
                    (respawnScreenAt - frameBefore) / 1e6, still, AheadChunks.placed,
                    AheadChunks.placingNanos / 1e6, collected() - collectedAtSwap,
                    LazySectionBuffers.deferred - deferredBefore, LazySectionBuffers.made - madeBefore));
            System.out.println("COSMOS_SMOKE: crossing " + runs()[run].name + " first frame" + PHASES);
            if (!ModList.get().isLoaded("sodium") && !ModList.get().isLoaded("embeddium")) {
                int distance = game.options.getEffectiveRenderDistance();
                int reach = game.level.dimension().equals(CelestialBodies.SPACE) ? Math.min(distance, SpaceEnvironment.SPACE_VIEW_DISTANCE) : distance;
                var counts = Pattern.compile("C: \\d+/(\\d+)").matcher(game.levelRenderer.getSectionStatistics());
                long sections = counts.find() ? Long.parseLong(counts.group(1)) : -1, expected = (2L * reach + 1) * (2L * reach + 1) * game.level.getSectionsCount();
                System.out.println("COSMOS_SMOKE: crossing " + runs()[run].name + ": section grid of " + sections + " sections (" + expected + " for "
                        + reach + " chunks out), render distance " + distance);
                CosmosClientSmoke.require(sections == expected, "Minecraft's section grid has " + sections + " sections after the " + runs()[run].name
                        + " crossing; it should have " + expected + ", " + reach + " chunks out (four in space, the render distance elsewhere)");
            }
            double turned = Math.toDegrees(Math.acos(Math.clamp(surfaceLook.dot(lookBefore), -1, 1)));
            double tilted = Math.toDegrees(Math.acos(Math.clamp(surfaceUp.dot(upBefore), -1, 1)));
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: the view turned %.2f degrees and tilted %.2f across it; the game stood still %.0f ms",
                    runs()[run].name, turned, tilted, still));
            CosmosClientSmoke.require(turned < MOST_TURN && tilted < MOST_TURN, String.format(Locale.ROOT,
                    "The view turned %.1f degrees and tilted %.1f across the %s crossing (it should look the same way)", turned, tilted, runs()[run].name));
            if (CosmosClientSmoke.shaderPackRun())
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: crossing %s: under a shader pack, Iris remade its pipeline; %.0f ms held still", runs()[run].name, still));
            else CosmosClientSmoke.require(still < (heldSwap ? LONGEST_STILL_HELD : LONGEST_STILL), String.format(Locale.ROOT,
                    "The game stood still %.0f ms at the %s crossing (at most %.0f)", still, runs()[run].name, heldSwap ? LONGEST_STILL_HELD : LONGEST_STILL));
        }
        if (!crossed) { lookBefore = surfaceLook; upBefore = surfaceUp; playerBefore = game.player; }
        String file = String.format(Locale.ROOT, "film-crossing-%s-%03d.png", runs()[run].name, shot++);
        var image = Screenshot.takeScreenshot(game.getMainRenderTarget());
        int[] brightness = brightness(image);
        if (lastBrightness != null) {
            double[] change = changed(lastBrightness, brightness);
            if (crossed && framesAfter == 1) atCrossing = change;
            else if (crossed) for (double third : change) worstAfter = Math.max(worstAfter, third);
        }
        lastBrightness = brightness;
        var saved = new File(new File(game.gameDirectory, "screenshots"), file);
        saved.getParentFile().mkdirs();
        Util.ioPool().execute(() -> {
            try { image.writeToFile(saved); } catch (Exception e) { System.out.println("COSMOS_SMOKE: could not save " + file + ": " + e); } finally { image.close(); }
        });
        Vec3 motion = game.level.dimension().equals(CelestialBodies.SPACE) ? SpaceCarry.velocity() : game.player.getDeltaMovement();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: film %s %s view=%s pos=(%.2f %.2f %.2f) look=(%.3f %.3f %.3f) up=(%.3f %.3f %.3f) roll=%.1f motion=(%.4f %.4f %.4f) tick=%d frame=%.0fms",
                file, game.level.dimension().location().getPath(), standIn ? "stand-in" : "world",
                game.player.getX(), game.player.getY(), game.player.getZ(), look.x, look.y, look.z, upward.x, upward.y, upward.z, roll, motion.x, motion.y, motion.z,
                tick, lastFrame == 0 ? 0 : (now - lastFrame) / 1e6));
        lastFrame = System.nanoTime();
    }

    private CrossingSmoke() {}
}
