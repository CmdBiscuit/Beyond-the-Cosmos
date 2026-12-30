package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.StandInClip;
import com.beyondthecosmos.client.space.SurfaceTerrainBridge;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.PlanetShape;
import com.mojang.blaze3d.platform.GlStateManager;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

final class FloatLandSmoke {
    private static final String OWN_WORLD = System.getProperty("beyondthecosmos.smoke.world", "");
    private static final double OWN_X = -113.13, OWN_Y = 223.0, OWN_Z = -29.70;
    private static final long OWN_DAY_BACK = 920;
    private static final double LOW_Y = 223.0;
    private static final long TEST_DAY_TIME = 12_300;
    private static final double SAMPLE_Y = 230, AWAY = 150;
    private static final int SAMPLE_TICKS = 300, AWAY_TICKS = 200;
    private static final int CHANGED = 8;
    private static final double BACK_FEET = 223.0;
    private static final double[] BACK_DISTANCES = {280, 340, 400, 230};
    private static final float BACK_PITCH = 4f;
    private static final int TRAVEL_READY_TICKS = 60, TRAVEL_GIVE_UP = 2400;
    private static final String[] WAYS = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};

    private enum Kind { SPOT, BACK, HIGH }
    private record View(String name, Kind kind, double x, double feetY, double z, float yaw, float pitch) {
        boolean low() { return kind != Kind.HIGH; }
    }
    private static final List<View> VIEWS = new ArrayList<>();
    private static final double[][] BACKS = new double[8][];
    private static volatile boolean backsFound;
    private static boolean backsAsked;
    private static int backViews, backSkipped;
    private static boolean travel;
    private static int frozenFor;
    private static final StandInClip.Mode[] MODES = {StandInClip.Mode.HIDDEN, StandInClip.Mode.CLIPPED, StandInClip.Mode.WHOLE, StandInClip.Mode.HIDDEN};
    private static final String[] MODE_NAMES = {"hidden-a", "after", "before", "hidden-b"};
    private static final List<String> SUMMARY = new ArrayList<>();

    private static int step, ticks, view, shot, readyFor;
    private static boolean listening, own, frozen;
    private static double spotX, spotZ, lowFeetY;
    private static float ownYaw, ownPitch;
    private static float aimYaw, aimPitch;
    private static boolean aiming;
    private static boolean asked;
    private static long askedAfter;
    private static int[] taken;
    private static final int[][] PICTURES = new int[MODES.length][];
    private static int width, height;
    private static int bestWhole = -1, bestWholeNoise;
    private static String bestWholeView = "-";
    private static int lowViews, highViews;
    private static float lowClipY = Float.NaN, viewClipY = Float.NaN;
    private static int drawnAtSpot0, drawnAtSpot1;
    private static ByteBuffer pixels;
    private static ExecutorService writer;
    private static Path folder;
    private static int saved;

    static boolean ownWorld() { return !OWN_WORLD.isEmpty(); }
    static String ownWorldName() { return OWN_WORLD; }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            NeoForge.EVENT_BUS.addListener(FloatLandSmoke::frameDrawn);
            listening = true;
            writer = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "floatland-writer"); t.setDaemon(true); return t; });
            folder = game.gameDirectory.toPath().resolve("screenshots").resolve("floatland");
            try { Files.createDirectories(folder); } catch (IOException e) { throw new RuntimeException(e); }
        }
        if (aiming && game.player != null) {
            game.player.setYRot(aimYaw); game.player.yRotO = aimYaw; game.player.setYHeadRot(aimYaw); game.player.yHeadRotO = aimYaw;
            game.player.setXRot(aimPitch); game.player.xRotO = aimPitch;
        }
        if (step >= 5 && step < 6) game.options.hideGui = true;
        switch (step) {
            case 0 -> {
                if (game.player == null || game.level == null || game.screen != null || !game.level.dimension().equals(Level.OVERWORLD)) { ticks = 0; return false; }
                boolean maps = !PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount();
                CosmosClientSmoke.require(ticks < 4800, "floatland: the realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
                if (ticks <= 40 || !maps) return false;
                own = ownWorld();
                ownYaw = game.player.getYRot();
                ownPitch = game.player.getXRot();
                game.options.graphicsMode().set(GraphicsStatus.FANCY);
                game.options.renderDistance().set(12);
                game.options.simulationDistance().set(12);
                game.options.fov().set(82);
                game.options.bobView().set(true);
                game.options.cloudStatus().set(CloudStatus.FANCY);
                game.options.guiScale().set(0);
                game.options.enableVsync().set(false);
                game.getWindow().updateVsync(false);
                game.options.framerateLimit().set(240);
                game.getWindow().setFramerateLimit(240);
                game.resizeDisplay();
                game.options.broadcastOptions();
                double seenX = game.player.getX(), seenY = game.player.getY(), seenZ = game.player.getZ();
                CosmosClientSmoke.server(player -> {
                    var server = player.server;
                    var level = server.getLevel(Level.OVERWORLD);
                    var rules = server.getGameRules();
                    boolean dayRan = rules.getBoolean(GameRules.RULE_DAYLIGHT);
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
                    rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
                    long day = level.getDayTime();
                    level.setDayTime(own ? (dayRan ? day - OWN_DAY_BACK : day) : TEST_DAY_TIME);
                    var spawn = level.getSharedSpawnPos();
                    spotX = own ? OWN_X : spawn.getX() + 0.5;
                    spotZ = own ? OWN_Z : spawn.getZ() + 0.5;
                    level.getChunkAt(BlockPos.containing(spotX, 0, spotZ));
                    int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(spotX), (int) Math.floor(spotZ));
                    lowFeetY = own ? Math.max(OWN_Y, ground) : Math.max(LOW_Y, ground + 1);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: floatland: %s; the player was at %.2f %.2f %.2f looking yaw %.1f pitch %.1f; day %d%s, now %d; the spot %.2f %.2f %.2f",
                            own ? "the copied world " + OWN_WORLD : "the test world", seenX, seenY, seenZ, ownYaw, ownPitch, day,
                            dayRan ? " (running)" : " (held)", level.getDayTime(), spotX, lowFeetY, spotZ));
                    place(player, spotX, SAMPLE_Y, spotZ, true);
                });
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: floatland: Fancy, 12 chunks, fov 82, bobbing on, Fancy clouds; planets %s; the window %d x %d",
                        PlanetShape.round() ? "round" : "cube", game.getWindow().getWidth(), game.getWindow().getHeight()));
                next();
            }
            case 1 -> {
                if (ticks % 100 == 0) say("taking in tiles over the spot " + ticks + ": " + tiles(game));
                if (ticks >= SAMPLE_TICKS) next();
            }
            case 2, 3 -> {
                if (ticks == 1) {
                    double x = spotX + (step == 2 ? AWAY : 0), z = spotZ - (step == 3 ? AWAY : 0);
                    CosmosClientSmoke.server(player -> place(player, x, SAMPLE_Y, z, true));
                }
                if (ticks % 100 == 0) say("taking in tiles " + (step == 2 ? "east" : "north") + " of the spot " + ticks + ": " + tiles(game));
                if (ticks >= AWAY_TICKS) next();
            }
            case 4 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> place(player, spotX, lowFeetY, spotZ, false));
                if (backsAsked) {
                    CosmosClientSmoke.require(ticks < 4800, "floatland: the places to look back at the spot from were never found");
                    if (!backsFound) return false;
                    CosmosClientSmoke.server(player -> player.server.tickRateManager().setFrozen(true));
                    frozen = true;
                    VIEWS.clear();
                    if (own) VIEWS.add(new View("own-view", Kind.SPOT, spotX, lowFeetY, spotZ, ownYaw, ownPitch));
                    for (int i = 0; i < 8; i++) VIEWS.add(new View("spot-" + WAYS[i], Kind.SPOT, spotX, lowFeetY, spotZ, i * 45f, 8f));
                    for (int i = 0; i < 8; i++) {
                        double[] back = BACKS[i];
                        if (back == null) { backSkipped++; continue; }
                        VIEWS.add(new View("back-from-" + WAYS[i], Kind.BACK, back[0], BACK_FEET, back[1], i * 45f + 180f, BACK_PITCH));
                    }
                    VIEWS.add(new View("y300-down", Kind.HIGH, spotX, 300, spotZ, 0f, 90f));
                    VIEWS.add(new View("y600-down", Kind.HIGH, spotX, 600, spotZ, 0f, 90f));
                    VIEWS.add(new View("y600-slant", Kind.HIGH, spotX, 600, spotZ, -90f, 40f));
                    VIEWS.add(new View("y1000-down", Kind.HIGH, spotX, 1000, spotZ, 0f, 90f));
                    view = 0;
                    drawnAtSpot0 = SurfaceTerrainBridge.renderedFrames;
                    say(String.format(Locale.ROOT, "at the spot, the eye at Y %.2f; %s; %d views to shoot, the ticks frozen",
                            game.player.getEyeY(), tiles(game), VIEWS.size()));
                    next();
                    return false;
                }
                boolean there = game.player != null && Math.abs(game.player.getY() - lowFeetY) < 0.3
                        && Math.hypot(game.player.getX() - spotX, game.player.getZ() - spotZ) < 1 && game.levelRenderer.hasRenderedAllSections();
                readyFor = there ? readyFor + 1 : 0;
                if (ticks % 100 == 0) say("back at the spot " + ticks + ": there " + there + "; " + game.levelRenderer.getSectionStatistics() + "; " + tiles(game));
                CosmosClientSmoke.require(ticks < 2400, "floatland: never back at the spot with all round drawn: at " + (game.player == null ? "-" : game.player.position())
                        + ", " + game.levelRenderer.getSectionStatistics());
                if (readyFor > 60 && ticks > 160) {
                    backsAsked = true;
                    CosmosClientSmoke.server(FloatLandSmoke::findBacks);
                }
            }
            case 5 -> {
                if (shootView(game)) {
                    view++;
                    ticks = 0;
                    if (view >= VIEWS.size()) next();
                }
            }
            case 6 -> {
                aiming = false;
                StandInClip.testMode = StandInClip.Mode.CLIPPED;
                if (frozen) { CosmosClientSmoke.server(player -> player.server.tickRateManager().setFrozen(false)); frozen = false; }
                game.options.hideGui = false;
                game.options.framerateLimit().set(60);
                game.getWindow().setFramerateLimit(60);
                game.options.renderDistance().set(10);
                game.options.fov().set(75);
                game.options.guiScale().set(3);
                game.resizeDisplay();
                game.options.broadcastOptions();
                writer.shutdown();
                try { writer.awaitTermination(120, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
                for (String line : SUMMARY) System.out.println("COSMOS_SMOKE: floatland summary: " + line);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: floatland: %d views from the spot, %d looking back at it (%d skipped), %d from above; %d pictures in %s;"
                        + " clipped at Y %.0f from the spot; the stand-in drawn whole showed most in %s (%d pixels over the noise of %d); drawn in %d frames from the spot%s",
                        lowViews, backViews, backSkipped, highViews, saved, folder, lowClipY, bestWholeView, bestWhole, bestWholeNoise, drawnAtSpot1 - drawnAtSpot0,
                        CosmosClientSmoke.shaderPackRun() ? " (under a shader pack)" : ""));
                if (CosmosClientSmoke.shaderPackRun()) return true;
                CosmosClientSmoke.require(drawnAtSpot1 - drawnAtSpot0 > 20, "floatland: the terrain stand-in was not drawn from the spot: " + (drawnAtSpot1 - drawnAtSpot0) + " frames");
                CosmosClientSmoke.require(lowClipY == (float) StandInClip.clipY(lowFeetY + 1.62, 12), "floatland: the stand-in must be clipped at Y "
                        + StandInClip.clipY(lowFeetY + 1.62, 12) + " from the spot, not " + lowClipY);
                if (!own) CosmosClientSmoke.require(bestWhole > 2 * bestWholeNoise + width * height / 500, "floatland: the stand-in drawn whole never showed past Minecraft's chunks"
                        + " from the spot (" + bestWhole + " pixels over the noise in " + bestWholeView + "): nothing here could tell clipped from whole");
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static boolean shootView(Minecraft game) {
        View v = VIEWS.get(view);
        if (ticks == 1) {
            shot = 0;
            readyFor = 0;
            frozenFor = 0;
            asked = false;
            taken = null;
            aimYaw = v.yaw;
            aimPitch = v.pitch;
            aiming = true;
            double away = game.player == null ? 0 : Math.hypot(game.player.getX() - v.x, game.player.getZ() - v.z);
            travel = away > 64;
            if (travel) {
                CosmosClientSmoke.server(player -> { player.server.tickRateManager().setFrozen(false); place(player, v.x, v.feetY, v.z, false); });
                frozen = false;
            } else if (game.player != null && (Math.abs(game.player.getY() - v.feetY) > 0.3 || away > 1))
                CosmosClientSmoke.server(player -> place(player, v.x, v.feetY, v.z, false));
        }
        if (shot == 0 && !asked) {
            boolean there = game.player != null && Math.abs(game.player.getY() - v.feetY) < 0.3 && Math.hypot(game.player.getX() - v.x, game.player.getZ() - v.z) < 1
                    && game.levelRenderer.hasRenderedAllSections();
            if (travel) {
                there = there && footprintLoaded(game);
                if (!frozen) {
                    readyFor = there ? readyFor + 1 : 0;
                    if (ticks % 200 == 0) say("going to " + v.name + " " + ticks + ": there " + there + "; " + game.levelRenderer.getSectionStatistics());
                    if (ticks >= TRAVEL_GIVE_UP) {
                        say("the view " + v.name + " never got ready (at " + (game.player == null ? "-" : game.player.position()) + ", "
                                + game.levelRenderer.getSectionStatistics() + "): skipped");
                        if (v.kind == Kind.BACK) backSkipped++;
                        CosmosClientSmoke.require(v.kind == Kind.BACK, "floatland: the view " + v.name + " never got ready");
                        CosmosClientSmoke.server(player -> player.server.tickRateManager().setFrozen(true));
                        frozen = true;
                        return true;
                    }
                    if (readyFor < TRAVEL_READY_TICKS) return false;
                    CosmosClientSmoke.server(player -> player.server.tickRateManager().setFrozen(true));
                    frozen = true;
                    return false;
                }
                if (++frozenFor < 20 || !there) {
                    CosmosClientSmoke.require(frozenFor < 1200, "floatland: the view " + v.name + " was lost once the ticks were frozen: at "
                            + (game.player == null ? "-" : game.player.position()) + ", " + game.levelRenderer.getSectionStatistics());
                    return false;
                }
            } else {
                readyFor = there ? readyFor + 1 : 0;
                CosmosClientSmoke.require(ticks < 2400, "floatland: the view " + v.name + " never got ready: at " + (game.player == null ? "-" : game.player.position())
                        + ", " + game.levelRenderer.getSectionStatistics());
                if (readyFor < (v.low() ? 10 : 60)) return false;
            }
        }
        if (!asked) {
            StandInClip.testMode = MODES[shot];
            askedAfter = CosmosClientSmoke.framesDrawn() + 3;
            taken = null;
            asked = true;
            return false;
        }
        if (taken == null) {
            CosmosClientSmoke.require(ticks < TRAVEL_GIVE_UP + 1800, "floatland: the view " + v.name + "'s shot " + MODE_NAMES[shot] + " was never read");
            return false;
        }
        PICTURES[shot] = taken;
        if (shot < 3) save(v.name + "-" + MODE_NAMES[shot], taken);
        if (shot == 1) {
            viewClipY = StandInClip.lastClipY;
            if (v.kind == Kind.SPOT) lowClipY = viewClipY;
        }
        taken = null;
        asked = false;
        shot++;
        if (shot < MODES.length) return false;
        StandInClip.testMode = StandInClip.Mode.CLIPPED;
        if (v.kind == Kind.SPOT) drawnAtSpot1 = SurfaceTerrainBridge.renderedFrames;
        compare(game, v);
        return true;
    }

    private static void compare(Minecraft game, View v) {
        boolean pack = CosmosClientSmoke.shaderPackRun();
        int[] hiddenA = PICTURES[0], clipped = PICTURES[1], whole = PICTURES[2], hiddenB = PICTURES[3];
        int all = width * height;
        int noise = changed(hiddenA, hiddenB, 0, 0, width, height);
        int clippedOff = Math.min(changed(clipped, hiddenA, 0, 0, width, height), changed(clipped, hiddenB, 0, 0, width, height));
        int wholeOff = Math.max(changed(whole, hiddenA, 0, 0, width, height), changed(whole, hiddenB, 0, 0, width, height));
        int x0 = width * 9 / 20, x1 = width * 11 / 20, y0 = height * 9 / 20, y1 = height * 11 / 20, box = (x1 - x0) * (y1 - y0);
        int boxNoise = changed(hiddenA, hiddenB, x0, y0, x1, y1);
        int boxClippedWhole = changed(clipped, whole, x0, y0, x1, y1);
        int boxClippedShown = Math.min(changed(clipped, hiddenA, x0, y0, x1, y1), changed(clipped, hiddenB, x0, y0, x1, y1));
        try { writer.submit(() -> { }).get(60, TimeUnit.SECONDS); } catch (Exception e) { System.out.println("COSMOS_SMOKE: floatland: pictures not all written: " + e); }
        int rows = height * 5 / 6, upper = width * rows;
        int upperNoise = changed(hiddenA, hiddenB, 0, 0, width, rows);
        int upperClipped = Math.min(changed(clipped, hiddenA, 0, 0, width, rows), changed(clipped, hiddenB, 0, 0, width, rows));
        String line = String.format(Locale.ROOT, "%s (at %.0f %.0f %.0f, yaw %.0f, pitch %.0f, clipped at Y %.0f): of %d pixels %d changed between the two hidden (noise),"
                        + " clipped %d off hidden, whole %d off hidden; the middle (%d pixels): noise %d, clipped %d off whole, %d off hidden; above the lowest sixth"
                        + " (%d pixels): noise %d, clipped %d off hidden",
                v.name, v.x, v.feetY, v.z, v.yaw, v.pitch, viewClipY, all, noise, clippedOff, wholeOff, box, boxNoise, boxClippedWhole, boxClippedShown,
                upper, upperNoise, upperClipped);
        SUMMARY.add(line);
        System.out.println("COSMOS_SMOKE: floatland: " + line);
        if (v.low()) {
            if (v.kind == Kind.SPOT) {
                lowViews++;
                CosmosClientSmoke.require(clippedOff <= 1.5 * noise + all / 5000, "floatland: from the spot the clipped stand-in must show nothing: " + line);
            } else {
                backViews++;
                CosmosClientSmoke.require(upperClipped <= 1.5 * upperNoise + upper / 5000, "floatland: looking back at the spot the clipped stand-in must show nothing: " + line);
            }
            if (wholeOff - noise > bestWhole) { bestWhole = wholeOff - noise; bestWholeNoise = noise; bestWholeView = v.name; }
            if (pack) CosmosClientSmoke.require(wholeOff <= 1.5 * noise + all / 5000, "floatland: under a shader pack the stand-in must not be drawn on Earth's ground: " + line);
        } else {
            highViews++;
            if (v.pitch >= 89 && !pack) {
                CosmosClientSmoke.require(boxClippedWhole <= 1.5 * boxNoise + box / 100, "floatland: from above, the clipped stand-in must still show the ground below: " + line);
                if (v.feetY >= 600) CosmosClientSmoke.require(boxClippedShown >= box / 2, "floatland: from Y " + (int) v.feetY + " the ground below must be shown: " + line);
            }
        }
        for (int i = 0; i < PICTURES.length; i++) PICTURES[i] = null;
    }

    private static int changed(int[] a, int[] b, int x0, int y0, int x1, int y1) {
        int count = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            int p = a[y * width + x], q = b[y * width + x];
            if (Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF)) > CHANGED || Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF)) > CHANGED
                    || Math.abs((p & 0xFF) - (q & 0xFF)) > CHANGED) count++;
        }
        return count;
    }

    private static void frameDrawn(RenderFrameEvent.Post event) {
        if (!asked || taken != null || CosmosClientSmoke.framesDrawn() <= askedAfter) return;
        var main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width, h = main.height;
        int framebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (pixels == null || pixels.capacity() < w * h * 4) pixels = BufferUtils.createByteBuffer(w * h * 4);
        int reading = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
        int readWas = GL11.glGetInteger(GL11.GL_READ_BUFFER);
        GL11.glReadBuffer(framebuffer == 0 ? GL11.GL_BACK : GL30.GL_COLOR_ATTACHMENT0);
        pixels.clear();
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        GL11.glReadBuffer(readWas);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, reading);
        int[] rgb = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = ((h - 1 - y) * w + x) * 4;
            rgb[y * w + x] = (pixels.get(i) & 0xFF) << 16 | (pixels.get(i + 1) & 0xFF) << 8 | (pixels.get(i + 2) & 0xFF);
        }
        width = w;
        height = h;
        taken = rgb;
    }

    private static void save(String name, int[] rgb) {
        int w = width, h = height;
        Path to = folder.resolve(name + ".png");
        saved++;
        writer.submit(() -> {
            var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            image.setRGB(0, 0, w, h, rgb, 0, w);
            try { ImageIO.write(image, "png", to.toFile()); } catch (IOException e) { System.out.println("COSMOS_SMOKE: floatland: could not write " + to + ": " + e); }
        });
    }

    private static void place(ServerPlayer player, double x, double y, double z, boolean clear) {
        var level = player.server.getLevel(Level.OVERWORLD);
        level.getChunkAt(BlockPos.containing(x, 0, z));
        double feet = clear ? Math.max(y, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)) + 3) : y;
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.getAbilities().invulnerable = true;
        player.onUpdateAbilities();
        player.teleportTo(level, x, feet, z, player.getYRot(), player.getXRot());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: floatland: the player put at %.2f %.2f %.2f", x, feet, z));
    }

    private static void findBacks(ServerPlayer player) {
        var level = player.server.getLevel(Level.OVERWORLD);
        for (int i = 0; i < 8; i++) {
            double yaw = Math.toRadians(i * 45);
            double dirX = -Math.sin(yaw), dirZ = Math.cos(yaw);
            BACKS[i] = null;
            var tried = new StringBuilder();
            for (double distance : BACK_DISTANCES) {
                double x = spotX + dirX * distance, z = spotZ + dirZ * distance;
                level.getChunkAt(BlockPos.containing(x, 0, z));
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
                tried.append(String.format(Locale.ROOT, " %.0f off: ground %d;", distance, ground));
                if (ground <= BACK_FEET - 2) { BACKS[i] = new double[] {x, z, distance, ground}; break; }
            }
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: floatland: looking back from the %s:%s %s", WAYS[i], tried,
                    BACKS[i] == null ? "no place (the ground stands too high)" : String.format(Locale.ROOT, "from %.1f %.1f", BACKS[i][0], BACKS[i][1])));
        }
        backsFound = true;
    }

    private static boolean footprintLoaded(Minecraft game) {
        if (game.player == null || game.level == null) return false;
        int cx = game.player.getBlockX() >> 4, cz = game.player.getBlockZ() >> 4, reach = game.options.getEffectiveRenderDistance();
        for (int dx = -reach - 1; dx <= reach + 1; dx++) for (int dz = -reach - 1; dz <= reach + 1; dz++) {
            int i = Math.max(0, Math.abs(dx) - 1), j = Math.max(0, Math.abs(dz) - 1), k = Math.max(i, j), l = Math.min(i, j);
            if (k * k + l * l >= reach * reach) continue;
            if (!game.level.getChunkSource().hasChunk(cx + dx, cz + dz)) return false;
        }
        return true;
    }

    private static String tiles(Minecraft game) {
        return "stand-in tiles " + SurfaceTerrainBridge.tileCount(CelestialBodies.EARTH) + ", drawn " + SurfaceTerrainBridge.renderedFrames + " frames, " + game.fpsString;
    }

    private static void say(String text) { System.out.println("COSMOS_SMOKE: floatland: " + text); }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: floatland step " + step); }

    private FloatLandSmoke() {}
}
