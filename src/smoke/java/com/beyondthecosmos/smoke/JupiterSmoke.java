package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.compat.ShaderPackSwitch;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.space.GiantFlow;
import com.beyondthecosmos.client.space.GiantRing;
import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.JupiterClouds;
import com.beyondthecosmos.client.space.JupiterLightning;
import com.beyondthecosmos.client.space.OwnPlaceTeller;
import com.beyondthecosmos.client.space.PackSky;
import com.beyondthecosmos.client.space.PackSkyLayer;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.SpaceScene;
import com.beyondthecosmos.client.space.VenusVolumetricClouds;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.Crush;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterOrbit;
import com.beyondthecosmos.space.JupiterWorld;
import com.beyondthecosmos.space.OwnPlace;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravelEvents;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

final class JupiterSmoke {
    private static int step, ticks, view;
    private static String pendingCheck;
    private static double[] globeAt;
    private static double[][] ringAt;
    private static double[][][] squareAt, shapeAt;
    private static final List<String> FAILURES = new ArrayList<>();
    private static int flowFrames;
    private static int[] decksBefore = new int[3], layerBefore = new int[2];
    private static volatile Vec3 cloudSpot, viewSpot, struck, aimed;
    private static long aimedAt;
    private static int[] lightningBefore = new int[3];

    private static final double LIT = 10, NIGHT_DISC = 0.85;
    private static final int NIGHT_WATCH = 200;
    private static final int NIGHT_SURVEY = Integer.getInteger("beyondthecosmos.smoke.flickerSurvey", 0);
    private static long nightFrame;
    private static int nightFrom, nightLitAt, nightDimAt, nightLooked, nightLit, nightGap, nightLongestGap;
    private static double nightDark, nightRadius, nightBest, nightDim, nightClock;
    private static double[] nightSpot;

    private record Depth(String name, double y, float pitch, int decks, double least, double most) {}
    private static final List<Depth> DEPTHS = List.of(new Depth("over", 600, 20, 1, 60, 250), new Depth("top-deck", 136, 0, 1, 24, 250),
            new Depth("between", -150, 0, 3, 25, 230), new Depth("deep", -1300, 0, 4, 0, 60));

    private record Built(String name, double y, double least) {}
    private static final List<Built> BUILT = List.of(new Built("over", 600, 50), new Built("between", -150, 15));

    private static void build(ServerPlayer player, double y, boolean there) {
        var world = player.serverLevel();
        BlockPos at = BlockPos.containing(viewSpot.x, y, viewSpot.z);
        var air = Blocks.AIR.defaultBlockState();
        for (int dx = -4; dx <= 4; dx++) for (int dz = 3; dz <= 11; dz++)
            world.setBlockAndUpdate(at.offset(dx, -4, dz), there ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : air);
        for (int dx = -1; dx <= 1; dx++) for (int dy = -3; dy <= -1; dy++) for (int dz = 6; dz <= 8; dz++)
            world.setBlockAndUpdate(at.offset(dx, dy, dz), there ? Blocks.IRON_BLOCK.defaultBlockState() : air);
    }

    private record Globe(String name, double radii, double fromSun, boolean far) {}
    private static final List<Globe> GLOBES = List.of(new Globe("jupiter-globe", 3.0, 30, false), new Globe("jupiter-half", 3.0, 90, false),
            new Globe("jupiter-far", 7, 40, true), new Globe("jupiter-crescent", 3.0, 150, false));

    private record Way(String name, boolean rising, boolean flown, boolean stalled) {}
    private static final List<Way> WAYS = List.of(new Way("where its cloud tops rise", true, false, false), new Way("where they sink away", false, false, false),
            new Way("where they rise, their game held up as they come out", true, false, true),
            new Way("flown, where they sink away", false, true, false), new Way("flown, where they rise", true, true, false));
    private static final int[][] ROUGH = {{20, 1100, 0}, {21, 200, 0}, {50, 0, 600}, {75, 400, 0}, {76, 150, 0}, {100, 0, 300}, {125, 300, 300},
            {126, 100, 0}, {160, 1100, 0}, {161, 250, 0}, {162, 120, 0}, {200, 0, 900}, {235, 700, 0}, {236, 200, 0}, {265, 0, 500}, {290, 500, 0}, {291, 150, 0}};
    private static double roughFrom;
    private static int roughChanges;
    private static long roughTicks, roughMost, roughClock;
    private static volatile Vec3 risingSpot, sinkingSpot;
    private static double risingBy, sinkingBy, hoveredAt;
    private static int swapsBefore, outAt;
    private static boolean climbing;
    private static LocalPlayer playerBefore;

    private static double rising(double x, double z, long time) {
        var jupiter = CelestialBodies.JUPITER;
        Vec3 up = jupiter.frameAt(x, z, time).up();
        return jupiter.surfacePoint(x, z, time + 1).subtract(jupiter.center(time + 1)).subtract(jupiter.surfacePoint(x, z, time).subtract(jupiter.center(time))).dot(up);
    }
    private static void spots(long time) {
        var jupiter = CelestialBodies.JUPITER;
        double half = jupiter.halfSize() * jupiter.surfaceScale(), middle = Math.rint(cloudSpot.x / (2 * half)) * 2 * half, out = Math.tan(0.95 * Math.PI / 2) * half;
        risingSpot = sinkingSpot = cloudSpot;
        risingBy = sinkingBy = rising(cloudSpot.x, cloudSpot.z, time);
        for (Vec3 spot : List.of(new Vec3(middle, 0, out), new Vec3(middle, 0, -out), new Vec3(middle + 0.95 * half, 0, 0), new Vec3(middle - 0.95 * half, 0, 0))) {
            double by = rising(spot.x, spot.z, time);
            if (by > risingBy + 0.01) { risingSpot = spot; risingBy = by; }
            if (by < sinkingBy - 0.01) { sinkingSpot = spot; sinkingBy = by; }
        }
    }
    private static double overJupiter(Minecraft game) {
        long tick = SpaceCarry.placeTick(game.level);
        return CelestialBodies.JUPITER.distanceToSurface(CosmosClientSmoke.truly(game.player.position(), tick), tick);
    }

    private static ResourceKey<Level> tracedIn;
    private static int tracedFor;
    private static void trace(Minecraft game) {
        var jupiter = CelestialBodies.JUPITER;
        var world = game.level.dimension();
        long clock = game.level.getGameTime();
        if (!world.equals(tracedIn)) {
            tracedIn = world;
            tracedFor = 0;
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: crossing tick %d: in %s at Y %.1f (clock %d; %d swaps into a world held so far; the server's last crossing went by %s, %d ticks from its own clock; the game's word of their place then: %s)",
                    ticks, world.location(), game.player.getY(), clock, HeldWorlds.switches,
                    SpaceTravelEvents.lastByOwnPlace ? "the game's own place" : "its own copy of the player",
                    SpaceTravelEvents.lastTicksApart, SpaceTravelEvents.lastWord));
        }
        if (world.equals(CelestialBodies.SPACE) && (tracedFor < 4 || tracedFor % 20 == 0)) {
            long tick = SpaceCarry.placeTick(game.level);
            Vec3 at = game.player.position();
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: crossing tick %d: %d ticks in space, clock %d, the place for tick %d: %.1f blocks over its cloud tops (%.1f read at the clock); %d places told so far, %d taken by the server",
                    ticks, tracedFor, clock, tick, jupiter.distanceToSurface(CosmosClientSmoke.truly(at, tick), tick), jupiter.distanceToSurface(CosmosClientSmoke.truly(at, clock), clock),
                    OwnPlaceTeller.told, OwnPlace.taken));
        }
        tracedFor++;
    }

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        var jupiter = CelestialBodies.JUPITER;
        switch (step) {
            case 0 -> {
                if (ticks == 1) JupiterLightning.quiet(true);
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(JupiterSmoke::sums);
                if (ticks > 5) next();
            }
            case 2 -> {
                Globe globe = GLOBES.get(view);
                if (ticks == 1) {
                    Vec3 drawn = drawnSun(game);
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        Vec3 center = jupiter.center(time), sun = sunFrom(drawn, center, time), side = across(sun);
                        double turn = Math.toRadians(globe.fromSun);
                        Vec3 from = sun.scale(Math.cos(turn)).add(side.scale(Math.sin(turn))).add(0, 0.2, 0).normalize();
                        CosmosClientSmoke.lookTrue(player, center.add(from.scale(jupiter.halfSize() * globe.radii)), center);
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                    });
                }
                if (ticks == 80) CosmosClientSmoke.capture(globe.name + ".png");
                if (ticks > 80 && globeAt == null && !CosmosClientSmoke.capturing()) globeAt = onScreen(game, jupiter.center(game.level.getGameTime()), jupiter.halfSize());
                if (ticks == 95) pendingCheck = globe.name + ".png";
                if (ticks >= 110 && pendingCheck != null) {
                    BufferedImage image = shot(game, pendingCheck);
                    if (image != null) { checkGlobe(pendingCheck, image, globe); pendingCheck = null; }
                }
                if (ticks >= 110 && pendingCheck == null) {
                    globeAt = null;
                    if (++view < GLOBES.size()) { ticks = 0; break; }
                    view = 0;
                    next();
                }
                CosmosClientSmoke.require(ticks < 400, "The " + globe.name + " shot was never checked");
            }
            case 3 -> {
                if (ticks == 1) {
                    Vec3 drawn = drawnSun(game);
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        Vec3 center = jupiter.center(time), sun = sunFrom(drawn, center, time), side = across(sun);
                        Vec3 from = sun.scale(Math.cos(0.5)).add(side.scale(Math.sin(0.5))).add(0, 0.2, 0).normalize();
                        CosmosClientSmoke.lookTrue(player, center.add(from.scale(jupiter.halfSize() * 3)), center);
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                    });
                }
                if (ticks == 60) { flowFrames = GiantFlow.frames(); CosmosClientSmoke.capture("jupiter-flow-a.png"); }
                if (ticks == 67) CosmosClientSmoke.capture("jupiter-flow-b.png");
                if (ticks == 72 && !CosmosClientSmoke.capturing()) {
                    globeAt = onScreen(game, jupiter.center(game.level.getGameTime()), jupiter.halfSize());
                    GiantFlow.ahead(GiantFlow.CYCLE / 4);
                }
                if (ticks == 76) CosmosClientSmoke.capture("jupiter-flow-c.png");
                if (ticks >= 100) {
                    BufferedImage a = shot(game, "jupiter-flow-a.png"), b = shot(game, "jupiter-flow-b.png"), c = shot(game, "jupiter-flow-c.png");
                    if (a != null && b != null && c != null && globeAt != null) {
                        GiantFlow.ahead(0);
                        double still = differ(a, b, globeAt, 0.8 * globeAt[2]), moved = differ(b, c, globeAt, 0.8 * globeAt[2]);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: its clouds drift: seven ticks apart its disc (%.0f px in radius) differs by %.3f of 255 a pixel; with the clouds' clock a quarter of a cycle on, by %.3f; %d draws of drifting clouds meanwhile",
                                globeAt[2], still, moved, GiantFlow.frames() - flowFrames));
                        if (GiantFlow.frames() - flowFrames < 20) fail("Jupiter's clouds must be drawn drifting: " + (GiantFlow.frames() - flowFrames) + " draws");
                        if (!CosmosClientSmoke.shaderPackRun() && !(moved > 0.25 && moved > 2 * still)) fail("Jupiter's clouds must move with their clock: " + still + " still, " + moved + " moved on");
                        globeAt = null;
                        step = 40; ticks = 0;
                        System.out.println("COSMOS_SMOKE: jupiter step 40, the ring's shape from over its plane");
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shots of Jupiter's drifting clouds were never checked");
            }
            case 40 -> {
                if (ticks == 1) {
                    Vec3 drawn = drawnSun(game);
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        Vec3 center = jupiter.center(time), axis = jupiter.spinAxis(), sun = sunFrom(drawn, center, time);
                        Vec3 level = sun.subtract(axis.scale(sun.dot(axis))).normalize();
                        double over = Math.toRadians(9);
                        Vec3 at = center.add(level.scale(-Math.cos(over)).add(axis.scale(Math.sin(over))).scale(6 * jupiter.halfSize()));
                        CosmosClientSmoke.lookTrue(player, at, center);
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                    });
                }
                if (ticks == 80) CosmosClientSmoke.capture("jupiter-ring-over.png");
                if (ticks > 80 && shapeAt == null && !CosmosClientSmoke.capturing()) {
                    long time = game.level.getGameTime();
                    Vec3 center = jupiter.center(time), eye = CosmosClientSmoke.truly(game.gameRenderer.getMainCamera().getPosition(), time);
                    Vec3 side = jupiter.spinAxis().cross(eye.subtract(center)).normalize();
                    shapeAt = ringPlaces(game, jupiter, center, eye, side, time);
                    System.out.println("COSMOS_SMOKE: jupiter: from over its plane the ring was " + (GiantRing.drawn() ? "drawn" : "not drawn") + " in that frame");
                    if (!CosmosClientSmoke.shaderPackRun() && !GiantRing.drawn()) fail("from behind Jupiter and over its ring's plane, the Sun beyond it, its ring must be drawn");
                }
                if (ticks >= 110) {
                    BufferedImage image = shot(game, "jupiter-ring-over.png");
                    if (image != null && shapeAt != null) {
                        double left = 0, right = 0, corner = 0;
                        for (double[] at : shapeAt[0]) left = Math.max(left, most(image, at, 3));
                        for (double[] at : shapeAt[1]) right = Math.max(right, most(image, at, 3));
                        for (double[] at : shapeAt[2]) corner = Math.max(corner, most(image, at, 4));
                        boolean round = PlanetShape.round();
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-ring-over.png: the brightest along the %s ring's main band, either side of the planet, %.1f and %.1f (of 255)%s",
                                round ? "round" : "square", left, right, round ? "" : String.format(Locale.ROOT, "; the brightest of the square's %d corners in sight %.1f", shapeAt[2].length, corner)));
                        if (!CosmosClientSmoke.shaderPackRun()) {
                            if (Math.max(left, right) < (round ? 6 : 4.5)) fail("from over its plane the ring must show beside Jupiter against the Sun: " + left + ", " + right);
                            if (!round && corner < 5) fail("round a cube Jupiter the ring must be square: its corners must show, 2.5 half-widths from the cube's middle: " + corner);
                        }
                        shapeAt = null;
                        step = 4; ticks = 0;
                        System.out.println("COSMOS_SMOKE: jupiter step 4");
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of the ring from over its plane was never checked");
            }
            case 4 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    Vec3 center = jupiter.center(time), sun = CelestialBodies.sunPosition(time).subtract(center).normalize();
                    Vec3 at = center.subtract(sun.scale(6 * jupiter.halfSize())).add(jupiter.spinAxis().scale(0.25 * jupiter.halfSize()));
                    CosmosClientSmoke.lookTrue(player, at, center);
                });
                if (ticks == 80) CosmosClientSmoke.capture("jupiter-ring.png");
                if (ticks > 80 && ringAt == null && !CosmosClientSmoke.capturing()) {
                    long time = game.level.getGameTime();
                    Vec3 center = jupiter.center(time), eye = CosmosClientSmoke.truly(game.gameRenderer.getMainCamera().getPosition(), time);
                    Vec3 axis = jupiter.spinAxis(), side = axis.cross(eye.subtract(center)).normalize();
                    double out = 1.77 * jupiter.halfSize();
                    ringAt = new double[][] {onScreen(game, center.add(side.scale(out)), 0), onScreen(game, center.subtract(side.scale(out)), 0),
                            onScreen(game, center.add(axis.scale(out)), 0), onScreen(game, center, jupiter.halfSize())};
                    squareAt = PlanetShape.round() ? null : ringPlaces(game, jupiter, center, eye, side, time);
                    System.out.println("COSMOS_SMOKE: jupiter: the ring was " + (GiantRing.drawn() ? "drawn" : "not drawn") + " in that frame");
                    if (!CosmosClientSmoke.shaderPackRun() && !GiantRing.drawn()) fail("from behind Jupiter, the Sun beyond it, its ring must be drawn");
                }
                if (ticks >= 110) {
                    BufferedImage image = shot(game, "jupiter-ring.png");
                    if (image != null && ringAt != null) {
                        double left = most(image, ringAt[0], 10), right = most(image, ringAt[1], 10), over = mean(image, ringAt[2], 10), disc = mean(image, ringAt[3], 12);
                        double least = 12;
                        if (squareAt != null) {
                            left = 0; right = 0; least = 8;
                            for (double[] at : squareAt[0]) left = Math.max(left, most(image, at, 3));
                            for (double[] at : squareAt[1]) right = Math.max(right, most(image, at, 3));
                        }
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-ring.png: %s %.1f and %.1f (of 255), over the pole %.1f, the planet's middle %.1f; Jupiter %.0f px in radius",
                                squareAt == null ? "the ring's ends" : "the brightest along the square ring's main band, either side of the cube,", left, right, over, disc, ringAt[3][2]));
                        if (!CosmosClientSmoke.shaderPackRun()) {
                            if (Math.max(left, right) < least) fail("the ring must show either side of Jupiter against the Sun: " + left + ", " + right);
                            if (over > 6) fail("no ring over Jupiter's pole: " + over);
                            if (disc > 6) fail("Jupiter's night side must be black: " + disc);
                        }
                        ringAt = null;
                        squareAt = null;
                        step = 41; ticks = 0;
                        System.out.println("COSMOS_SMOKE: jupiter step 4, lightning on its night side");
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The ring's shot was never checked");
            }
            case 41 -> {
                if (ticks == 1) {
                    game.options.hideGui = true;
                    nightFrame = CosmosClientSmoke.framesDrawn() + 1;
                    nightDark = -1; nightSpot = null; nightBest = 0; nightDim = 255;
                    nightLooked = nightLit = nightGap = nightLongestGap = nightDimAt = 0;
                }
                long frame = CosmosClientSmoke.framesDrawn();
                if (ticks >= 5 && frame > nightFrame && game.getMainRenderTarget().width >= 320) {
                    nightFrame = frame;
                    double[] disc = onScreen(game, jupiter.center(game.level.getGameTime()), jupiter.halfSize());
                    try (var picture = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
                        double[] spot = brightest(picture, disc, NIGHT_DISC * disc[2]);
                        if (nightDark < 0) {
                            nightDark = spot[0];
                            nightRadius = disc[2];
                            save(game, picture, "jupiter-night-dark.png");
                            JupiterLightning.quiet(false);
                            nightFrame = frame + 1;
                            nightFrom = ticks;
                        } else {
                            nightLooked++;
                            nightBest = Math.max(nightBest, spot[0]);
                            if (spot[0] >= LIT) { nightLit++; nightGap = 0; } else nightLongestGap = Math.max(nightLongestGap, ++nightGap);
                            if (NIGHT_SURVEY > 0) System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: night side, tick %d of the watch (the clouds' clock %.3f s): the brightest spot %.1f at %.0f, %.0f",
                                    ticks - nightFrom, cloudClock(), spot[0], spot[1], spot[2]));
                            if (nightSpot == null && spot[0] >= LIT) {
                                nightSpot = new double[] {spot[0], spot[1], spot[2], Math.hypot(spot[1] - disc[0], spot[2] - disc[1]) / disc[2]};
                                nightLitAt = ticks;
                                nightClock = cloudClock();
                                save(game, picture, "jupiter-night-lightning.png");
                            } else if (nightSpot != null && nightDimAt == 0) {
                                double now = brightest(picture, new double[] {nightSpot[1], nightSpot[2]}, 2)[0];
                                nightDim = Math.min(nightDim, now);
                                if (now <= nightSpot[0] / 4) nightDimAt = ticks;
                            }
                        }
                    }
                }
                if (nightDark >= 0 && (NIGHT_SURVEY > 0 ? ticks - nightFrom >= NIGHT_SURVEY : nightDimAt > 0 && ticks >= 45 || ticks - nightFrom >= NIGHT_WATCH)) {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: lightning on its night side: without it its dark disc (%.0f px in radius, looked at within %.2f of it) is %.1f of 255 at its brightest; with it %s; %d of the %d frames looked at in %d ticks had a lit spot (%.0f or more), the brightest %.1f, %d frames without one at the longest",
                            nightRadius, NIGHT_DISC, nightDark,
                            nightSpot == null ? "no spot of it was lit"
                                    : String.format(Locale.ROOT, "a spot %.1f bright was lit %d ticks on, %.2f of its radius from its middle (the clouds' clock %.2f s), and %s", nightSpot[0], nightLitAt - nightFrom, nightSpot[3], nightClock,
                                            nightDimAt > 0 ? String.format(Locale.ROOT, "down to %.1f %d ticks after", nightDim, nightDimAt - nightLitAt) : String.format(Locale.ROOT, "never under %.1f after", nightDim)),
                            nightLit, nightLooked, ticks - nightFrom, LIT, nightBest, nightLongestGap));
                    if (!CosmosClientSmoke.shaderPackRun()) {
                        if (nightDark >= 3) fail("Jupiter's night side must be dark all over without its lightning: the brightest spot " + nightDark);
                        if (nightSpot == null) fail("lightning must flicker on Jupiter's night side seen from space: watched for " + (ticks - nightFrom) + " ticks, the brightest spot " + nightBest);
                        else if (nightDimAt == 0) fail("a flash of lightning on Jupiter's night side must die away: the spot lit " + nightSpot[0] + " bright was never under " + nightDim + " in the " + (ticks - nightLitAt) + " ticks after");
                    }
                    JupiterLightning.quiet(true);
                    game.options.hideGui = false;
                    step = 5; ticks = 0;
                    System.out.println("COSMOS_SMOKE: jupiter step 5");
                }
                CosmosClientSmoke.require(ticks < 400 + NIGHT_SURVEY, "Lightning on Jupiter's night side was never checked");
            }
            case 5 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    var earth = CelestialBodies.EARTH;
                    Vec3 to = jupiter.center(time).subtract(earth.center(time)).normalize();
                    Vec3 at = earth.center(time).add(to.scale(earth.halfSize() * 3)).add(across(to).scale(earth.halfSize()));
                    CosmosClientSmoke.lookTrue(player, at, jupiter.center(time));
                });
                if (ticks == 80) CosmosClientSmoke.capture("jupiter-from-earth.png");
                if (ticks > 80 && globeAt == null && !CosmosClientSmoke.capturing()) globeAt = onScreen(game, jupiter.center(game.level.getGameTime()), jupiter.halfSize());
                if (ticks >= 110) {
                    BufferedImage image = shot(game, "jupiter-from-earth.png");
                    if (image != null && globeAt != null) {
                        double disc = mean(image, globeAt, Math.max(2, globeAt[2] * 0.6));
                        long time = game.level.getGameTime();
                        double apart = jupiter.center(time).distanceTo(CelestialBodies.EARTH.center(time));
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-from-earth.png: %.1f million blocks off, %.2f degrees across, %.1f px in radius, its disc %.1f of 255",
                                apart / 1.0E6, Math.toDegrees(2 * Math.asin(jupiter.halfSize() / apart)), globeAt[2], disc));
                        if (!CosmosClientSmoke.shaderPackRun() && disc < 25) fail("from Earth Jupiter must be a lit disc: " + disc);
                        globeAt = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot from Earth was never checked");
            }
            case 6 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    var earth = CelestialBodies.EARTH;
                    Vec3 to = jupiter.center(time).subtract(earth.center(time)).normalize();
                    Vec3 spot = earth.surfacePosition(earth.center(time).add(to.scale(earth.halfSize())), 0, 200, time);
                    player.teleportTo(player.server.overworld(), spot.x, 220, spot.z, 0, -80);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 120 && CosmosClientSmoke.ready(Level.OVERWORLD)) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    var earth = CelestialBodies.EARTH;
                    Vec3 eye = earth.spacePosition(player.getEyePosition(), time);
                    var frame = earth.frameAt(player.getX(), player.getZ(), time);
                    Vec3 local = frame.toSurface(jupiter.center(time).subtract(eye).normalize());
                    Vec3 sun = frame.toSurface(CelestialBodies.earthSurfaceSun(player.getX(), player.getZ(), time).subtract(eye).normalize());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: from Earth's ground at %.0f %.0f it stands %.1f degrees up, the Sun %.1f",
                            player.getX(), player.getZ(), Math.toDegrees(Math.asin(local.y)), Math.toDegrees(Math.asin(sun.y))));
                    if (local.y < (PlanetShape.round() ? 0.9 : 0.3)) fail("the ground under Jupiter must have it high in its sky: " + Math.toDegrees(Math.asin(local.y)) + " degrees up");
                    CosmosClientSmoke.look(player, player.position(), player.position().add(local.scale(100)));
                });
                if (ticks == 180) CosmosClientSmoke.capture("jupiter-earth-sky.png");
                if (ticks > 200) next();
                CosmosClientSmoke.require(ticks < 900, "The player never got under Jupiter on Earth");
            }
            case 7 -> {
                Depth depth = DEPTHS.get(view);
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    if (cloudSpot == null) {
                        Vec3 center = jupiter.center(time), sun = CelestialBodies.sunPosition(time).subtract(center).normalize();
                        cloudSpot = jupiter.surfacePosition(center.add(sun.scale(jupiter.halfSize())), 0, 0, time);
                    }
                    var world = player.server.getLevel(CelestialBodies.JUPITER_DIMENSION);
                    CosmosClientSmoke.require(world != null, "Jupiter must have a world of its own");
                    viewSpot = clearAt(depth.y, time);
                    player.teleportTo(world, viewSpot.x, depth.y, viewSpot.z, 0, depth.pitch);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 70) {
                    decksBefore = new int[] {JupiterClouds.drawn(0), JupiterClouds.drawn(1), JupiterClouds.drawn(2)};
                    layerBefore = new int[] {PackSkyLayer.layersDrawn(), PackSkyLayer.packReads()};
                    VenusVolumetricClouds.startTiming();
                }
                if (ticks == 100 && CosmosClientSmoke.ready(CelestialBodies.JUPITER_DIMENSION)) CosmosClientSmoke.capture("jupiter-world-" + depth.name + ".png");
                if (ticks == 125) {
                    CosmosClientSmoke.require(CosmosClientSmoke.ready(CelestialBodies.JUPITER_DIMENSION), "The player never came into Jupiter's world");
                    BufferedImage image = shot(game, "jupiter-world-" + depth.name + ".png");
                    CosmosClientSmoke.require(image != null, "The shot jupiter-world-" + depth.name + ".png was never written");
                    double[] light = spread(image);
                    double y = game.player.getY(), deep = Crush.depth(game.level.dimension(), game.player.position(), game.level.getGameTime());
                    int[] drawn = {JupiterClouds.drawn(0) - decksBefore[0], JupiterClouds.drawn(1) - decksBefore[1], JupiterClouds.drawn(2) - decksBefore[2]};
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-world-%s.png: at Y %.0f (%.1f bar, %.0f C, %.0f deep in its crushing air), brightness %.1f on the whole, from %.1f to %.1f; decks drawn in 55 ticks: %d, %d, %d frames; the player has %.0f health",
                            depth.name, y, JupiterWorld.pressure(y), JupiterWorld.celsius(y), deep, light[0], light[1], light[2], drawn[0], drawn[1], drawn[2], game.player.getHealth()));
                    var target = game.getMainRenderTarget();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-world-%s.png: a deck of storms takes the graphics card %.2f ms to draw on average (%d draws timed, at %d x %d)",
                            depth.name, VenusVolumetricClouds.averageMillis(), VenusVolumetricClouds.timedFrames(), target.width, target.height));
                    if (Math.abs(y - depth.y) > 40) fail("put at Y " + depth.y + " in Jupiter's world, the player is at " + y + ": there is nothing to fall onto, and flying they stay");
                    if (Math.abs(deep - (JupiterWorld.CRUSH_FROM - y)) > 1.0E-6) fail("how deep in Jupiter's crushing air: " + deep + " at Y " + y);
                    if (CosmosClientSmoke.editionRun()) {
                        boolean drawing = ShaderPacks.inUse();
                        int layers = PackSkyLayer.layersDrawn() - layerBefore[0], reads = PackSkyLayer.packReads() - layerBefore[1];
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-world-%s.png: the shader pack is %s; the mod's sky layer drawn in %d frames and read by the pack %d times in 55 ticks; the pack's time of day %.3f",
                                depth.name, drawing ? "drawing" : "off", layers, reads, game.level.getTimeOfDay(0)));
                        if (!drawing) fail(depth.name + ": a Beyond the Cosmos shader pack must draw Jupiter's world itself, not be switched off there");
                        else if (layers < 20 || reads < 20) fail(depth.name + ": the pack must draw Jupiter's sky from the mod's sky layer: drawn " + layers + " frames, read " + reads + " times");
                    }
                    if (JupiterClouds.active()) {
                        for (int k = 0; k < 3; k++) {
                            boolean wanted = (depth.decks & 1 << k) != 0;
                            if (wanted && drawn[k] < 20) fail(depth.name + ": Jupiter's deck " + k + " of cloud must be drawn from Y " + depth.y + ": " + drawn[k] + " frames");
                            if (!wanted && drawn[k] > 0) fail(depth.name + ": Jupiter's deck " + k + " of cloud cannot be seen from Y " + depth.y + ", yet was drawn: " + drawn[k] + " frames");
                        }
                        if (light[0] < depth.least || light[0] > depth.most) fail(depth.name + ": by day the view from Y " + depth.y + " is between " + depth.least + " and " + depth.most + " bright: " + light[0]);
                    }
                    if (++view < DEPTHS.size()) { ticks = 0; break; }
                    view = 0;
                    step = 68; ticks = 0;
                    System.out.println("COSMOS_SMOKE: jupiter step 7, its night");
                }
                CosmosClientSmoke.require(ticks < 400, "The view " + depth.name + " in Jupiter's world was never checked");
            }
            case 68 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    Vec3 center = jupiter.center(time), sun = CelestialBodies.sunPosition(time).subtract(center).normalize();
                    Vec3 spot = jupiter.surfacePosition(center.subtract(sun.scale(jupiter.halfSize())), 0, 0, time);
                    spot = JupiterLightning.clearSpot(0, new Vec3(spot.x, 600, spot.z), time);
                    player.teleportTo(player.serverLevel(), spot.x, 600, spot.z, 0, -15);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 100 && CosmosClientSmoke.ready(CelestialBodies.JUPITER_DIMENSION)) CosmosClientSmoke.capture("jupiter-world-night.png");
                if (ticks == 125) {
                    BufferedImage image = shot(game, "jupiter-world-night.png");
                    CosmosClientSmoke.require(image != null, "The shot jupiter-world-night.png was never written");
                    var camera = game.gameRenderer.getMainCamera();
                    var scene = SpaceScene.from(game.level, camera, 0);
                    double sun = scene.directionToLocal(scene.sunDirection()).y;
                    double[] light = spread(image);
                    double sky = 0, darkest = 255;
                    for (int j = 0; j < 4; j++) for (int i = 0; i < 8; i++) {
                        double patch = mean(image, new double[] {(i + 0.5) * image.getWidth() / 8, (j + 0.5) * image.getHeight() / 8}, 20);
                        sky += patch / 32;
                        darkest = Math.min(darkest, patch);
                    }
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-world-night.png: the Sun %.1f degrees under the horizon; brightness %.2f on the whole (of 255), from %.2f to %.2f; the sky %.2f, at its darkest %.2f; the shader pack is %s",
                            -Math.toDegrees(Math.asin(Math.clamp(sun, -1, 1))), light[0], light[1], light[2], sky, darkest, ShaderPacks.inUse() ? "drawing" : "off"));
                    if (sun > -0.5) fail("the side of Jupiter turned from the Sun must have it far under the horizon: " + sun);
                    if (CosmosClientSmoke.editionRun() && !ShaderPacks.inUse()) fail("a Beyond the Cosmos shader pack must draw Jupiter's night too");
                    if (darkest > 2.5 || sky > 6 || light[0] > 10) fail("Jupiter's night is black: the sky " + sky + " (" + darkest + " at its darkest), the whole view " + light[0]);
                    step = 72; ticks = 0;
                    System.out.println("COSMOS_SMOKE: jupiter step 7, its lightning");
                }
                CosmosClientSmoke.require(ticks < 400, "Jupiter's night was never checked");
            }
            case 72 -> {
                if (ticks == 1) {
                    aimed = JupiterLightning.towerNear(0, game.gameRenderer.getMainCamera().getPosition(), game.level.getGameTime());
                    aimedAt = game.level.getGameTime();
                    float yaw = toward(aimed, game.gameRenderer.getMainCamera().getPosition());
                    CosmosClientSmoke.server(player -> player.teleportTo(player.serverLevel(), player.getX(), player.getY(), player.getZ(), yaw, 12));
                }
                if (ticks == 50) CosmosClientSmoke.capture("jupiter-lightning-dark.png");
                if (ticks == 70) {
                    var camera = game.gameRenderer.getMainCamera();
                    double time = game.level.getGameTime();
                    Vec3 tower = aimed == null ? null : JupiterLightning.carried(aimed, time - aimedAt);
                    System.out.println("COSMOS_SMOKE: jupiter: the nearest thunderhead " + (tower == null ? "none" : String.format(Locale.ROOT, "%.0f blocks off, its cloud up to Y %.0f",
                            tower.distanceTo(camera.getPosition()), JupiterLightning.cloudTop(0, tower.x, tower.z, time))));
                    if (tower == null) fail("thunderheads stand all over Jupiter's top deck: none within 2,400 blocks");
                    else if (JupiterClouds.active()) {
                        struck = new Vec3(tower.x, JupiterLightning.cloudTop(0, tower.x, tower.z, time) - 45, tower.z);
                        lightningBefore = new int[] {JupiterLightning.begun(), JupiterLightning.boltsDrawn(), JupiterLightning.thunders()};
                        JupiterLightning.hold(true);
                        JupiterLightning.strike(0, struck, 2, time);
                    }
                }
                if (ticks == 90) CosmosClientSmoke.capture("jupiter-lightning.png");
                if (ticks == 115) {
                    BufferedImage dark = shot(game, "jupiter-lightning-dark.png"), lit = shot(game, "jupiter-lightning.png");
                    CosmosClientSmoke.require(dark != null && lit != null, "The shots of Jupiter's lightning were never written");
                    double brighter = brightened(dark, lit);
                    int bolts = JupiterLightning.boltsDrawn() - lightningBefore[1];
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-lightning.png: a flash held over a thunderhead: the picture is up to %.1f brighter there (of 255, the mean of a patch 60 px wide), the whole view %.2f against %.2f; its bolt drawn in %d frames; the shader pack is %s",
                            brighter, spread(lit)[0], spread(dark)[0], bolts, ShaderPacks.inUse() ? "drawing" : "off"));
                    if (struck != null) {
                        if (brighter < 8) fail("a flash of lightning must light the cloud round it: the picture is " + brighter + " brighter at the most");
                        if (bolts < 10) fail("a bolt of lightning out in the air must be drawn: " + bolts + " frames");
                    }
                    JupiterLightning.hold(false);
                    JupiterLightning.quiet(false);
                    lightningBefore[0] = JupiterLightning.begun();
                }
                if (ticks == 330) CosmosClientSmoke.capture("jupiter-lightning-own.png");
                if (ticks == 520) {
                    int flashes = JupiterLightning.begun() - lightningBefore[0], thunder = JupiterLightning.thunders() - lightningBefore[2];
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: in twenty seconds %d flashes of lightning began within reach of the player, of the storms' own accord; %d claps of thunder were played since the flash asked for",
                            flashes, thunder));
                    if (JupiterClouds.active()) {
                        if (flashes < 5) fail("lightning must play in Jupiter's storms of its own accord: " + flashes + " flashes in twenty seconds");
                        if (thunder < 1) fail("thunder must follow lightning: " + thunder + " claps");
                    }
                    JupiterLightning.quiet(true);
                    step = 69; ticks = 0;
                    System.out.println("COSMOS_SMOKE: jupiter step 7, its Sun");
                }
            }
            case 69 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    viewSpot = clearAt(600, player.level().getGameTime());
                    player.teleportTo(player.serverLevel(), viewSpot.x, 600, viewSpot.z, 0, 0);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 60) {
                    CosmosClientSmoke.require(CosmosClientSmoke.ready(CelestialBodies.JUPITER_DIMENSION), "The player never came over Jupiter's top deck to see its Sun");
                    var camera = game.gameRenderer.getMainCamera();
                    var scene = SpaceScene.from(game.level, camera, 0);
                    Vec3 drawn = ShaderPacks.inUse() ? PackSky.packSun(game.level.getTimeOfDay(0)) : null;
                    Vec3 sun = (drawn != null ? drawn : scene.directionToLocal(scene.sunDirection())).normalize();
                    float yaw = (float) Math.toDegrees(Math.atan2(-sun.x, sun.z)), pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(sun.y, -1, 1)));
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: its Sun stands %.1f degrees up over the player%s", Math.toDegrees(Math.asin(sun.y)), drawn != null ? " (the shader pack's sun)" : ""));
                    if (sun.y < 0.3) fail("over Jupiter's day side the Sun must stand high: " + Math.toDegrees(Math.asin(sun.y)) + " degrees up");
                    CosmosClientSmoke.server(player -> player.teleportTo(player.serverLevel(), player.getX(), player.getY(), player.getZ(), yaw, pitch));
                }
                if (ticks == 100) CosmosClientSmoke.capture("jupiter-world-sun.png");
                if (ticks == 125) {
                    BufferedImage image = shot(game, "jupiter-world-sun.png");
                    CosmosClientSmoke.require(image != null, "The shot jupiter-world-sun.png was never written");
                    long time = game.level.getGameTime();
                    double[] middle = {image.getWidth() / 2.0, image.getHeight() / 2.0};
                    double wide = CelestialBodies.sunHalfSize() / CelestialBodies.jupiterSunDistance(time), fromEarth = CelestialBodies.sunHalfSize() / CelestialBodies.sunDistance();
                    double radius = wide * image.getHeight() / 2.0 / Math.tan(Math.toRadians(HyperdriveSmoke.shownFov()) / 2);
                    double disc = most(image, middle, 12), sky = (mean(image, new double[] {middle[0] - 160, middle[1]}, 12) + mean(image, new double[] {middle[0] + 160, middle[1]}, 12)) / 2;
                    int reach = 0;
                    for (int r = 1; r < 200; r++) {
                        double ring = 0;
                        for (int k = 0; k < 16; k++) {
                            double a = k * Math.PI / 8;
                            int x = (int) Math.round(middle[0] + r * Math.cos(a)), y = (int) Math.round(middle[1] + r * Math.sin(a));
                            ring = Math.max(ring, value(image.getRGB(x, y)));
                        }
                        if (ring > (disc + sky) / 2) reach = r;
                        else if (r > reach + 6) break;
                    }
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-world-sun.png: the Sun %.2f of its width from Earth, %.1f px in radius as drawn; in the middle of the view %.1f bright (of 255), the sky beside it %.1f; bright out to %d px from the middle; the shader pack is %s",
                            wide / fromEarth, radius, disc, sky, reach, ShaderPacks.inUse() ? "drawing" : "off"));
                    if (wide / fromEarth < 0.17 || wide / fromEarth > 0.22) fail("from Jupiter the Sun is a fifth as wide as from Earth: " + wide / fromEarth);
                    if (disc < 180 || disc < sky + 15) fail("the Sun must be drawn in Jupiter's sky where it stands: " + disc + " in the middle of the view, the sky " + sky);
                    if (reach > 45) fail("Jupiter's Sun is a small disc, " + radius + " px in radius, with its glare round it: bright out to " + reach + " px");
                    step = 73; ticks = 0;
                    System.out.println("COSMOS_SMOKE: jupiter step 7, a bolt down from a storm's base");
                }
                CosmosClientSmoke.require(ticks < 400, "Jupiter's Sun was never checked");
            }
            case 73 -> {
                if (ticks == 1) {
                    Vec3 under = new Vec3(viewSpot.x, -40, viewSpot.z);
                    aimed = JupiterLightning.towerNear(0, under, game.level.getGameTime());
                    aimedAt = game.level.getGameTime();
                    float yaw = toward(aimed, under);
                    CosmosClientSmoke.server(player -> {
                        player.teleportTo(player.serverLevel(), under.x, under.y, under.z, yaw, -6);
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                    });
                }
                if (ticks == 70) {
                    var camera = game.gameRenderer.getMainCamera();
                    double time = game.level.getGameTime();
                    Vec3 tower = aimed == null ? null : JupiterLightning.carried(aimed, time - aimedAt);
                    struck = null;
                    lightningBefore = new int[] {JupiterLightning.begun(), JupiterLightning.boltsDrawn(), JupiterLightning.thunders()};
                    if (tower == null) fail("thunderheads stand all over Jupiter's top deck: none within 2,400 blocks, from under it");
                    else if (JupiterClouds.active()) {
                        struck = new Vec3(tower.x, JupiterLightning.cloudBase(0, tower.x, tower.z, time) + 4, tower.z);
                        JupiterLightning.hold(true);
                        JupiterLightning.strike(0, struck, 3, time);
                    }
                }
                if (ticks == 90) CosmosClientSmoke.capture("jupiter-lightning-under.png");
                if (ticks == 115) {
                    int bolts = JupiterLightning.boltsDrawn() - lightningBefore[1];
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-lightning-under.png: a bolt held under a storm's base%s: drawn in %d frames; the shader pack is %s",
                            struck == null ? "" : String.format(Locale.ROOT, " at Y %.0f, %.0f blocks off", struck.y, struck.distanceTo(game.gameRenderer.getMainCamera().getPosition())),
                            bolts, ShaderPacks.inUse() ? "drawing" : "off"));
                    if (struck != null && bolts < 10) fail("a bolt of lightning down from a storm's base must be drawn: " + bolts + " frames");
                    JupiterLightning.hold(false);
                    step = 70; ticks = 0;
                    System.out.println("COSMOS_SMOKE: jupiter step 7, things built in its air");
                }
                CosmosClientSmoke.require(ticks < 400, "A bolt under Jupiter's top deck was never checked");
            }
            case 70 -> {
                Built built = BUILT.get(view);
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    viewSpot = clearAt(built.y, player.level().getGameTime());
                    build(player, built.y, true);
                    player.teleportTo(player.serverLevel(), Math.floor(viewSpot.x) + 0.5, built.y, Math.floor(viewSpot.z) + 0.5, 0, 28);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 100 && CosmosClientSmoke.ready(CelestialBodies.JUPITER_DIMENSION)) CosmosClientSmoke.capture("jupiter-world-built-" + built.name + ".png");
                if (ticks == 125) {
                    BufferedImage image = shot(game, "jupiter-world-built-" + built.name + ".png");
                    CosmosClientSmoke.require(image != null, "The shot jupiter-world-built-" + built.name + ".png was never written");
                    double iron = mean(image, new double[] {image.getWidth() / 2.0, image.getHeight() / 2.0}, 50);
                    double floor = mean(image, new double[] {image.getWidth() / 2.0, image.getHeight() * 0.85}, 40), whole = spread(image)[0];
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter-world-built-%s.png: at Y %.0f the iron in the middle is %.1f bright (of 255), the floor before it %.1f, the whole view %.1f; the shader pack is %s",
                            built.name, game.player.getY(), iron, floor, whole, ShaderPacks.inUse() ? "drawing" : "off"));
                    if (iron < built.least || floor < built.least) fail(built.name + ": what is built in Jupiter's air must be lit by day at Y " + built.y + " (" + built.least + " at the least): the iron " + iron + ", the floor " + floor);
                    CosmosClientSmoke.server(player -> build(player, built.y, false));
                    if (++view < BUILT.size()) { ticks = 0; break; }
                    view = 0;
                    step = 71; ticks = 0;
                    System.out.println("COSMOS_SMOKE: jupiter step 7, the crossing");
                }
                CosmosClientSmoke.require(ticks < 400, "What was built at Y " + built.y + " in Jupiter's world was never checked");
            }
            case 71 -> {
                Way way = WAYS.get(view);
                if (ticks == 1) {
                    if (view == 0) spots(game.level.getGameTime());
                    Vec3 spot = way.rising ? risingSpot : sinkingSpot;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: out of its world %s, at %.0f, %.0f: its cloud tops go %.1f blocks a tick along their own up there (toward space; less than nothing: away from it), and a player comes out %.0f blocks over where space gives way to its world again",
                            way.name, spot.x, spot.z, way.rising ? risingBy : sinkingBy, jupiter.launchClearance() - jupiter.entryClearance()));
                    swapsBefore = HeldWorlds.switches;
                    outAt = -1;
                    climbing = false;
                    tracedIn = null;
                    playerBefore = game.player;
                    CosmosClientSmoke.server(player -> {
                        var world = player.server.getLevel(CelestialBodies.JUPITER_DIMENSION);
                        player.teleportTo(world, spot.x, jupiter.exitAltitude() + (way.flown ? -12 : 2), spot.z, 0, 0);
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                    });
                }
                trace(game);
                boolean inSpace = game.level.dimension().equals(CelestialBodies.SPACE);
                if (way.stalled && playerBefore != null && game.player != playerBefore && inSpace) {
                    playerBefore = null;
                    System.out.println("COSMOS_SMOKE: jupiter: the game held up for three seconds, in its first tick in space");
                    Thread.sleep(3000);
                }
                if (way.flown) {
                    if (!climbing && ticks > 100 && CosmosClientSmoke.ready(CelestialBodies.JUPITER_DIMENSION)
                            && HeldWorlds.held(CelestialBodies.SPACE) != null) climbing = true;
                    if (climbing && outAt < 0 && inSpace) outAt = ticks;
                    game.options.keyJump.setDown(climbing && outAt < 0);
                }
                int judged = !way.flown ? 100 : outAt < 0 ? -1 : outAt + 70;
                if (ticks == judged) {
                    double over = inSpace ? overJupiter(game) : Double.NaN, due = jupiter.launchClearance() + (way.flown ? 0 : 2 / jupiter.surfaceScale());
                    boolean swapped = HeldWorlds.switches > swapsBefore;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: out of its world %s, the player is in %s, %.1f blocks over its cloud tops (%.0f at its edge); %s",
                            way.name, game.level.dimension().location(), over, due, swapped ? String.format(Locale.ROOT, "their game swapped into the space it held, the server's arrival %.1f blocks from its own",
                                    HeldWorlds.arrivalApart) : "through Minecraft's own change of world"));
                    if (!inSpace) fail(way.name + ": above Y " + jupiter.exitAltitude() + " in Jupiter's world the player must cross into space, and stay there: in " + game.level.dimension().location());
                    else if (over < due - (way.stalled ? 8 : 3) || over > due + (way.flown ? 45 : way.stalled ? 8 : 3)) fail(way.name + ": out of Jupiter's world the player is " + due + " blocks over its cloud tops: " + over);
                    if (way.flown && !swapped) fail(way.name + ": flown up out of Jupiter's world, the player's game must swap into the space it holds ready");
                    if (way.stalled && playerBefore != null) fail(way.name + ": the test never held the game up (no change of world seen)");
                    if (view == 0 && CosmosClientSmoke.editionRun()) {
                        boolean drawing = ShaderPacks.inUse();
                        System.out.println("COSMOS_SMOKE: jupiter: out of its world, beside Jupiter, the shader pack is " + (drawing ? "drawing" : "off"));
                        if (!drawing || ShaderPackSwitch.paused()) fail("a Beyond the Cosmos shader pack must draw on beside Jupiter, out of its world: it is never switched off there");
                    }
                    hoveredAt = over;
                    if (++view < WAYS.size()) { ticks = 0; break; }
                    view = 0;
                    step = 74; ticks = 0;
                    break;
                }
                if (ticks >= 700) {
                    game.options.keyJump.setDown(false);
                    fail(way.name + ": the player never flew up out of Jupiter's world (in " + game.level.dimension().location() + " at Y " + game.player.getY() + ")");
                    view = 0;
                    step = 74; ticks = 0;
                }
            }
            case 74 -> {
                trace(game);
                if (ticks == 20) {
                    System.out.println("COSMOS_SMOKE: jupiter: the game held up for three seconds");
                    Thread.sleep(3000);
                }
                if (ticks == 100) {
                    boolean inSpace = game.level.dimension().equals(CelestialBodies.SPACE);
                    double over = inSpace ? overJupiter(game) : Double.NaN;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: hovering beside it, their game held up for three seconds on the way, the player is in %s, %.1f blocks over its cloud tops (%.1f before)",
                            game.level.dimension().location(), over, hoveredAt));
                    if (!inSpace) fail("hovering beside Jupiter with their game held up for three seconds, the player stays in space: in " + game.level.dimension().location());
                    else if (Math.abs(over - hoveredAt) > 8) fail("hovering beside Jupiter with their game held up for three seconds, the player stays as high over its cloud tops: " + over + ", " + hoveredAt + " before");
                    step = 75; ticks = 0;
                }
            }
            case 75 -> {
                trace(game);
                boolean inSpace = game.level.dimension().equals(CelestialBodies.SPACE);
                if (ticks == 1) {
                    roughFrom = inSpace ? overJupiter(game) : Double.NaN;
                    roughChanges = SpaceCarry.clockChangesFollowed;
                    roughTicks = SpaceCarry.clockTicksFollowed;
                    roughMost = 0;
                    roughClock = game.level.getGameTime() - 1;
                    System.out.println(inSpace ? "COSMOS_SMOKE: jupiter: rough weather: the game and the server held up by turns" : "COSMOS_SMOKE: jupiter: rough weather skipped: the player is not in space");
                    if (!inSpace) { step = 76; ticks = 0; break; }
                }
                long clock = game.level.getGameTime();
                roughMost = Math.max(roughMost, Math.abs(clock - roughClock - 1));
                roughClock = clock;
                if (!inSpace) {
                    fail("hovering beside Jupiter in rough weather (their game and the server held up by turns), the player stays in space: in "
                            + game.level.dimension().location() + " at tick " + ticks + " of it; the server's last crossing: " + SpaceTravelEvents.lastWord);
                    step = 76; ticks = 0;
                    break;
                }
                for (int[] held : ROUGH) if (held[0] == ticks) {
                    int gameHeld = held[1], serverHeld = held[2];
                    if (serverHeld > 0) game.getSingleplayerServer().execute(() -> { try { Thread.sleep(serverHeld); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); } });
                    if (gameHeld > 0) Thread.sleep(gameHeld);
                }
                if (ticks == 330) {
                    double over = overJupiter(game);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: after rough weather the player is in %s, %.1f blocks over its cloud tops (%.1f before); their game went along with the world through %d changes of its clock, %d ticks in all, the most at once %d",
                            game.level.dimension().location(), over, roughFrom, SpaceCarry.clockChangesFollowed - roughChanges,
                            SpaceCarry.clockTicksFollowed - roughTicks, roughMost));
                    if (Math.abs(over - roughFrom) > 8) fail("hovering beside Jupiter in rough weather, the player stays as high over its cloud tops: " + over + ", " + roughFrom + " before");
                    if (roughMost < 5) fail("the test's rough weather never put the game's clock right by five ticks at once: " + roughMost);
                    step = 76; ticks = 0;
                }
            }
            case 76 -> {
                trace(game);
                if (ticks == 10) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    Vec3 up = jupiter.frameAt(risingSpot.x, risingSpot.z, time).up();
                    Vec3 at = jupiter.surfacePoint(risingSpot.x, risingSpot.z, time).add(up.scale(jupiter.entryClearance() - 100));
                    CosmosClientSmoke.lookTrue(player, at, at.add(across(up).scale(1000)));
                });
                if (ticks == 110) {
                    double y = game.player.getY();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: put 100 blocks under where space gives way to it, the player is in %s at Y %.0f", game.level.dimension().location(), y));
                    if (!game.level.dimension().equals(CelestialBodies.JUPITER_DIMENSION)) fail("under Jupiter's edge of space the player must cross into its world: in " + game.level.dimension().location());
                    else if (y < jupiter.exitAltitude() - 400 || y > jupiter.exitAltitude()) fail("into Jupiter's world a player comes just under its edge of space: Y " + y);
                    step = 8; ticks = 0;
                    System.out.println("COSMOS_SMOKE: jupiter step 8");
                }
            }
            case 8 -> {
                if (ticks == 1) game.setScreen(new OrbitMapScreen());
                if (ticks == 5) OrbitMapScreen.view(MapWorld.SUN, JupiterOrbit.jupiterRadius() * 2.6, 0.5, 1.25);
                if (ticks == 40) {
                    float[] at = OrbitMapScreen.worldShown(MapWorld.JUPITER);
                    System.out.println("COSMOS_SMOKE: jupiter: on the map " + (at == null ? "it is not shown" : String.format(Locale.ROOT, "its mark is at %.0f, %.0f", at[0], at[1])));
                    if (at == null || at[0] < 0 || at[1] < 0 || at[0] > game.getWindow().getGuiScaledWidth() || at[1] > game.getWindow().getGuiScaledHeight())
                        fail("Jupiter must be marked on the map with its whole orbit in view");
                    Screenshot.grab(game.gameDirectory, "jupiter-map.png", game.getMainRenderTarget(), message -> {});
                }
                if (ticks == 50) OrbitMapScreen.view(MapWorld.JUPITER, jupiter.halfSize() * 5, 0.4, 0.5);
                if (ticks == 90) Screenshot.grab(game.gameDirectory, "jupiter-map-close.png", game.getMainRenderTarget(), message -> {});
                if (ticks == 100) { game.setScreen(null); next(); }
            }
            case 9 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0));
                if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    JupiterLightning.quiet(false);
                    System.out.println("COSMOS_SMOKE: jupiter: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Jupiter: " + String.join("; ", FAILURES));
                    step = 0;
                    return true;
                }
                CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
            }
            default -> throw new AssertionError("COSMOS_SMOKE: jupiter: no step " + step);
        }
        return false;
    }

    private static void sums(ServerPlayer player) {
        long time = player.level().getGameTime();
        var jupiter = CelestialBodies.JUPITER;
        var earth = CelestialBodies.EARTH;
        Vec3 center = jupiter.center(time), sun = CelestialBodies.sunPosition(time);
        double au = CelestialBodies.sunDistance(), fromSun = center.distanceTo(sun) / au, hours = JupiterOrbit.jupiterYear() / 72_000.0;
        Vec3 going = jupiter.center(time + 10).subtract(CelestialBodies.sunPosition(time + 10)).subtract(jupiter.center(time - 10).subtract(CelestialBodies.sunPosition(time - 10))).scale(1.0);
        double speed = going.length();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: %.3f of Earth's distance from the Sun (%.1f million blocks), going %.1f blocks a second round it, its year %.0f hours; %.1f million blocks from Earth",
                fromSun, fromSun * au / 1.0E6, speed, hours, center.distanceTo(earth.center(time)) / 1.0E6));
        need(fromSun > 4.94 && fromSun < 5.47, "Jupiter stands 4.95 to 5.46 of Earth's distance from the Sun: " + fromSun);
        double longer = Math.sqrt(CelestialBody.KSP_SCALE);
        need(hours > 2500 * longer && hours < 2800 * longer, "Jupiter's year is some " + Math.round(2630 * longer) + " hours: " + hours);
        need(speed > 55 * longer && speed < 70 * longer, "Jupiter goes round the Sun at some " + Math.round(62 * longer) + " blocks a second: " + speed);
        double size = jupiter.halfSize() / earth.halfSize(), strength = Gravity.mu(jupiter) / Gravity.mu(earth);
        double low = Math.sqrt(Gravity.mu(jupiter) / jupiter.halfSize()), leave = low * Math.sqrt(2), top = CosmosConfig.CRAFT_TOP_SPEED.get();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: %.1f Earths wide (%.0f blocks from its middle to its cloud tops), %.1f Earths strong; round its cloud tops at %.0f blocks a second (a lap %.1f min), leaving them at %.0f (crafts go %.0f at the most)",
                size, jupiter.halfSize(), strength, low, 2 * Math.PI * jupiter.halfSize() / low / 60, leave, top));
        need(Math.abs(size - 11.2) < 0.01, "Jupiter is 11.2 Earths wide: " + size);
        need(leave < 0.9 * top, "Leaving Jupiter's cloud tops must be slower than the top speed of a craft in space: " + leave + " against " + top);
        double far = Gravity.far(jupiter, time), near = Gravity.near(jupiter, time);
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < 4000; i++) {
            double then = time + JupiterOrbit.jupiterYear() * 2.0 * i / 4000;
            nearest = Math.min(nearest, jupiter.center(then).distanceTo(CelestialBodies.MARS.center(then)) - far - Gravity.far(CelestialBodies.MARS, then));
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: its pull reaches %.1f million blocks, alone within %.1f; in two of its years its reach and Mars's come no nearer than %.1f million blocks",
                far / 1.0E6, near / 1.0E6, nearest / 1.0E6));
        need(nearest > 0, "Jupiter's reach must never meet Mars's: " + nearest);
        var close = Gravity.ruler(center.add(2 * jupiter.halfSize(), 0, 0), time);
        var edge = Gravity.ruler(center.add(0.95 * far, 0, 0), time);
        var out = Gravity.ruler(center.add(1.05 * far, 0, 0), time);
        need(close.body() == jupiter && edge.body() == jupiter && out.body() == null, "Jupiter rules within its reach, the Sun past it: " + close.name() + ", " + edge.name() + ", " + out.name());
        var slot = SpaceFrame.of(jupiter);
        Vec3 by = center.add(11_800_000, 0, 0), beyond = center.add(12_000_000, 0, 0);
        Vec3 local = slot.toLocal(by, time);
        need(slot == SpaceFrame.JUPITER && SpaceFrame.at(local) == SpaceFrame.JUPITER && slot.toTrue(local, time).distanceTo(by) < 0.01,
                "A place by Jupiter is in Jupiter's slot of space, and comes back from it the same");
        need(DeepSpace.home(by, time) == jupiter && DeepSpace.home(beyond, time) == null, "Jupiter's slot keeps what is within 11.9 million blocks of its middle: "
                + DeepSpace.home(by, time) + ", " + DeepSpace.home(beyond, time));
        double airTop = Atmosphere.top(Atmosphere.JUPITER);
        Vec3 up = jupiter.spinAxis();
        boolean in = Atmosphere.inAir(jupiter, center.add(up.scale(jupiter.halfSize() + 0.5 * airTop)), time), over = Atmosphere.inAir(jupiter, center.add(up.scale(jupiter.halfSize() + 1.1 * airTop)), time);
        double deep = Crush.depth(CelestialBodies.SPACE, slot.toLocal(center.add(up.scale(jupiter.halfSize() - 500)), time), time);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jupiter: its air reaches %.0f blocks over its cloud tops; 500 blocks under them reads %.1f deep", airTop, deep));
        need(in && !over, "Jupiter's air reaches its top and no farther");
        need(Math.abs(deep - 500) < 1, "500 blocks under Jupiter's cloud tops must read 500 deep: " + deep);
    }
    private static void need(boolean held, String what) {
        if (!held) fail(what);
        else CosmosClientSmoke.require(true, what);
    }

    private static void checkGlobe(String file, BufferedImage image, Globe globe) {
        if (globeAt == null) { fail("where Jupiter stood in " + file + " was never read"); return; }
        double disc = mean(image, globeAt, globeAt[2] * 0.5), whole = spread(image)[0];
        if (globe.far) {
            double inner = PlanetShape.round() ? 1.3 : 1.8;
            double[] sum = new double[16];
            int[] count = new int[16];
            double x0 = globeAt[0], y0 = globeAt[1], radius = globeAt[2];
            for (int y = Math.max(0, (int) (y0 - 2.6 * radius)); y < Math.min(image.getHeight(), y0 + 2.6 * radius); y++)
                for (int x = Math.max(0, (int) (x0 - 2.6 * radius)); x < Math.min(image.getWidth(), x0 + 2.6 * radius); x++) {
                    double out = Math.hypot(x - x0, y - y0) / radius;
                    if (out < inner || out > 2.6) continue;
                    int sector = (int) ((Math.atan2(y - y0, x - x0) + Math.PI) / (2 * Math.PI) * 16) % 16;
                    sum[sector] += value(image.getRGB(x, y));
                    count[sector]++;
                }
            double[] sectors = new double[16];
            for (int i = 0; i < 16; i++) sectors[i] = count[i] == 0 ? 0 : sum[i] / count[i];
            Arrays.sort(sectors);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: Jupiter at %.0f, %.0f, %.0f px in radius, its disc %.1f; past its air (1.3 to 2.6 radii) the brightest sectors %.1f, %.1f, %.1f",
                    file, x0, y0, radius, disc, sectors[15], sectors[14], sectors[13]));
            if (CosmosClientSmoke.shaderPackRun()) return;
            if (disc < 25) fail("Jupiter in " + file + " must be drawn and lit: " + disc);
            if (sectors[13] > 6) fail("nothing may show past Jupiter's air from its day side, its ring neither: " + sectors[13]);
            return;
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: Jupiter %.0f px in radius, its middle %.1f, the whole frame %.1f", file, globeAt[2], disc, whole));
        if (CosmosClientSmoke.shaderPackRun()) return;
        if (globe.fromSun < 60 && disc < 25) fail("Jupiter in " + file + " must be drawn and lit in the middle: " + disc);
        if (globe.fromSun >= 60 && whole < 0.8) fail("some of Jupiter in " + file + " must show: " + whole);
    }

    private static Vec3 clearAt(double y, long time) {
        int deck = y > JupiterWorld.DECK_BASES[0] ? 0 : y > JupiterWorld.DECK_TOPS[1] ? 1 : -1;
        return deck < 0 ? cloudSpot : JupiterLightning.clearSpot(deck, cloudSpot, time);
    }

    private static float toward(Vec3 place, Vec3 from) {
        return place == null ? 0 : (float) Math.toDegrees(Math.atan2(-(place.x - from.x), place.z - from.z));
    }

    private static double brightened(BufferedImage dark, BufferedImage lit) {
        double most = 0;
        for (int y0 = 0; y0 + 60 <= Math.min(dark.getHeight(), lit.getHeight()); y0 += 30) for (int x0 = 0; x0 + 60 <= Math.min(dark.getWidth(), lit.getWidth()); x0 += 30) {
            double sum = 0;
            for (int y = y0; y < y0 + 60; y += 2) for (int x = x0; x < x0 + 60; x += 2) sum += value(lit.getRGB(x, y)) - value(dark.getRGB(x, y));
            most = Math.max(most, sum / 900);
        }
        return most;
    }

    static BufferedImage shot(Minecraft game, String file) {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        if (!Files.exists(path)) return null;
        try { return ImageIO.read(path.toFile()); } catch (Exception partial) { return null; }
    }
    private static double value(int rgb) { return (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0; }
    static double mean(BufferedImage image, double[] at, double radius) {
        double sum = 0;
        int count = 0;
        for (int y = (int) (at[1] - radius); y <= at[1] + radius; y++) for (int x = (int) (at[0] - radius); x <= at[0] + radius; x++) {
            if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight() || Math.hypot(x - at[0], y - at[1]) > radius) continue;
            sum += value(image.getRGB(x, y));
            count++;
        }
        return count == 0 ? 0 : sum / count;
    }
    static double differ(BufferedImage one, BufferedImage other, double[] at, double radius) {
        double sum = 0;
        int count = 0;
        for (int y = (int) (at[1] - radius); y <= at[1] + radius; y++) for (int x = (int) (at[0] - radius); x <= at[0] + radius; x++) {
            if (x < 0 || y < 0 || x >= one.getWidth() || y >= one.getHeight() || x >= other.getWidth() || y >= other.getHeight() || Math.hypot(x - at[0], y - at[1]) > radius) continue;
            sum += Math.abs(value(one.getRGB(x, y)) - value(other.getRGB(x, y)));
            count++;
        }
        return count == 0 ? 0 : sum / count;
    }
    static double most(BufferedImage image, double[] at, double radius) {
        double most = 0;
        for (int y = (int) (at[1] - radius); y <= at[1] + radius; y++) for (int x = (int) (at[0] - radius); x <= at[0] + radius; x++)
            most = Math.max(most, mean(image, new double[] {x, y}, 1.5));
        return most;
    }
    private static double[] brightest(NativeImage frame, double[] at, double radius) {
        int x0 = (int) Math.max(1, Math.ceil(at[0] - radius)), x1 = (int) Math.min(frame.getWidth() - 2, Math.floor(at[0] + radius));
        int y0 = (int) Math.max(1, Math.ceil(at[1] - radius)), y1 = (int) Math.min(frame.getHeight() - 2, Math.floor(at[1] + radius));
        double[] best = {0, at[0], at[1]};
        if (x1 < x0 || y1 < y0) return best;
        int wide = x1 - x0 + 3;
        double[] values = new double[wide * (y1 - y0 + 3)];
        for (int y = y0 - 1; y <= y1 + 1; y++) for (int x = x0 - 1; x <= x1 + 1; x++) values[(y - y0 + 1) * wide + x - x0 + 1] = value(frame.getPixelRGBA(x, y));
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            if (Math.hypot(x - at[0], y - at[1]) > radius) continue;
            double sum = 0;
            for (int dy = 0; dy <= 2; dy++) for (int dx = 0; dx <= 2; dx++) sum += values[(y - y0 + dy) * wide + x - x0 + dx];
            if (sum / 9 > best[0]) best = new double[] {sum / 9, x, y};
        }
        return best;
    }
    private static void save(Minecraft game, NativeImage frame, String file) throws IOException {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        Files.createDirectories(path.getParent());
        frame.writeToFile(path);
        CosmosClientSmoke.CAPTURES.incrementAndGet();
        System.out.println("COSMOS_SMOKE: captured " + file);
    }
    private static double cloudClock() {
        try {
            var cycles = GiantFlow.class.getDeclaredField("cycles");
            cycles.setAccessible(true);
            return cycles.getDouble(null) * GiantFlow.CYCLE;
        } catch (ReflectiveOperationException | RuntimeException hidden) {
            return Double.NaN;
        }
    }
    static double[] spread(BufferedImage image) {
        double sum = 0, low = 255, high = 0;
        for (int j = 0; j < 6; j++) for (int i = 0; i < 8; i++) {
            double patch = mean(image, new double[] {(i + 0.5) * image.getWidth() / 8, (j + 0.5) * image.getHeight() / 6}, 20);
            sum += patch;
            low = Math.min(low, patch);
            high = Math.max(high, patch);
        }
        return new double[] {sum / 48, low, high};
    }

    static double[] onScreen(Minecraft game, Vec3 place, double radius) {
        var camera = game.gameRenderer.getMainCamera();
        long time = game.level.getGameTime();
        Vec3 offset = place.subtract(CosmosClientSmoke.truly(camera.getPosition(), time));
        var view = new Vector3f((float) offset.x, (float) offset.y, (float) offset.z).normalize().rotate(new Quaternionf(camera.rotation()).conjugate());
        double fov = HyperdriveSmoke.shownFov();
        var clip = game.gameRenderer.getProjectionMatrix(fov).transform(new Vector4f(view, 1));
        var target = game.getMainRenderTarget();
        double seen = Math.asin(Math.min(1, radius / offset.length()));
        return new double[] {(clip.x / clip.w + 1) / 2 * target.width, (1 - clip.y / clip.w) / 2 * target.height,
                target.height / 2.0 * Math.tan(seen) / Math.tan(Math.toRadians(fov) / 2)};
    }

    static Vec3 drawnSun(Minecraft game) {
        return CosmosClientSmoke.shaderPackRun() && game.level != null
                ? PackSky.packSun(game.level.getTimeOfDay(0)).normalize() : null;
    }
    static Vec3 sunFrom(Vec3 drawn, Vec3 center, long time) {
        return drawn != null ? drawn : CelestialBodies.sunPosition(time).subtract(center).normalize();
    }
    static Vec3 across(Vec3 direction) {
        Vec3 side = direction.cross(new Vec3(0, 1, 0));
        return side.lengthSqr() < 0.01 ? direction.cross(new Vec3(1, 0, 0)).normalize() : side.normalize();
    }

    private static double[][][] ringPlaces(Minecraft game, CelestialBody jupiter, Vec3 center, Vec3 eye, Vec3 side, long time) {
        List<double[]> one = new ArrayList<>(), other = new ArrayList<>(), corners = new ArrayList<>();
        double out = 1.765 * jupiter.halfSize();
        Vec3 from = jupiter.toBodyDirection(eye.subtract(center), time);
        List<Vec3> places = new ArrayList<>();
        if (PlanetShape.round()) for (int k = 0; k < 192; k++) places.add(new Vec3(Math.cos(k * Math.PI / 96), 0, Math.sin(k * Math.PI / 96)).scale(out));
        else {
            for (int edge = 0; edge < 4; edge++) for (int k = 0; k < 48; k++) {
                double along = (k + 0.5) / 48 * 2 - 1;
                places.add(new Vec3(edge == 0 ? 1 : edge == 1 ? -1 : along, 0, edge == 2 ? 1 : edge == 3 ? -1 : along).scale(out));
            }
            for (int k = 0; k < 4; k++) places.add(new Vec3(k % 2 == 0 ? out : -out, 0, k / 2 == 0 ? out : -out));
        }
        for (int i = 0; i < places.size(); i++) {
            Vec3 own = places.get(i);
            if (againstPlanet(from, own, jupiter.halfSize() * 13 / 12)) continue;
            Vec3 offset = jupiter.toSpaceDirection(own, time);
            double[] at = onScreen(game, center.add(offset), 0);
            if (i >= 192) corners.add(at);
            else (offset.dot(side) >= 0 ? one : other).add(at);
        }
        return new double[][][] {one.toArray(new double[0][]), other.toArray(new double[0][]), corners.toArray(new double[0][])};
    }
    static boolean againstPlanet(Vec3 from, Vec3 to, double size) {
        Vec3 way = to.subtract(from);
        if (PlanetShape.round()) {
            double along = Math.max(0, -from.dot(way) / way.lengthSqr());
            return from.add(way.scale(along)).length() < size;
        }
        double near = 0, far = Double.MAX_VALUE;
        double[] o = {from.x, from.y, from.z}, d = {way.x, way.y, way.z};
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(d[axis]) < 1.0E-9) { if (Math.abs(o[axis]) > size) return false; continue; }
            double a = (-size - o[axis]) / d[axis], b = (size - o[axis]) / d[axis];
            near = Math.max(near, Math.min(a, b));
            far = Math.min(far, Math.max(a, b));
        }
        return near <= far;
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: jupiter step " + step); }
    private static void fail(String what) {
        if (FAILURES.size() < 16) FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: jupiter FAILURE: " + what);
    }

    private JupiterSmoke() {}
}
