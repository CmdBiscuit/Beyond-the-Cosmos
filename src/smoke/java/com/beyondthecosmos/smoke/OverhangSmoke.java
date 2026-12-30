package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.StandInClip;
import com.beyondthecosmos.client.space.StandInCover;
import com.beyondthecosmos.client.space.SurfaceTerrainBridge;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.PlanetShape;
import com.mojang.blaze3d.platform.GlStateManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

final class OverhangSmoke {
    private static final int PAIRS = 6, LIMIT = 24;
    private static final int HIGH_Y = 241;
    private static final float PITCH = -10;
    private static int step, ticks, settle;
    private static boolean listening;
    private static int x0 = Integer.MIN_VALUE, py, z0;
    private static double belowX = Double.NaN, belowY, belowZ;
    private static int groundTop;
    private static String burst;
    private static int burstFrame;
    private static boolean reading, hiding;
    private static int drawnBefore;
    private static long coveredBefore;
    private static int[] region;
    private static int[] hidden;
    private static ByteBuffer pixels;
    private static int width, height;
    private static double worstOn = -1, leastOff = 2, leastBelow = 2;
    private static int pairsOn, pairsOff, pairsBelow, standInMissing, standInLeaking, coverMissing, coverLeaking;
    private static int[] pictureBefore, pictureAfter, pictureReal, pictureRegion;
    private static int pictureWidth, pictureHeight;
    private static Path folder;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            NeoForge.EVENT_BUS.addListener(OverhangSmoke::beforeFrame);
            NeoForge.EVENT_BUS.addListener(OverhangSmoke::afterFrame);
            NeoForge.EVENT_BUS.addListener(OverhangSmoke::stage);
            listening = true;
            StandInClip.testMode = StandInClip.Mode.WHOLE;
            folder = game.gameDirectory.toPath().resolve("screenshots").resolve("overhang");
            try { Files.createDirectories(folder); } catch (IOException e) { throw new RuntimeException(e); }
            game.options.graphicsMode().set(GraphicsStatus.FANCY);
            game.options.renderDistance().set(12);
            game.options.fov().set(90);
            game.options.bobView().set(false);
            game.options.cloudStatus().set(CloudStatus.OFF);
            game.options.hideGui = true;
            game.options.framerateLimit().set(60);
            game.getWindow().setFramerateLimit(60);
            System.out.println("COSMOS_SMOKE: overhang: Fancy, 12 chunks, fov 90, no clouds, no bobbing; the window "
                    + game.getWindow().getWidth() + " x " + game.getWindow().getHeight() + "; the stand-in's shader "
                    + (StandInCover.available() ? "loaded" : "MISSING"));
        }
        hold(game);
        switch (step) {
            case 0 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 1 -> {
                if (ticks == 1) {
                    settle = SurfaceTerrainBridge.tileCount(CelestialBodies.EARTH) > 0 ? 40 + 460 : 40 + 200;
                    CosmosClientSmoke.server(OverhangSmoke::lay);
                }
                if (ticks == 40) {
                    CosmosClientSmoke.require(x0 != Integer.MIN_VALUE, "overhang: the roof was never laid");
                    CosmosClientSmoke.server(OverhangSmoke::standOn);
                }
                if (ticks == settle) {
                    CosmosClientSmoke.require(x0 != Integer.MIN_VALUE, "overhang: the roof was never laid");
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: overhang: the player at %.2f %.2f %.2f in %s; %d tiles of stand-in, drawn in %d frames;"
                            + " the cover over %d sections (looked at in %.3f ms, at most %.3f ms)", game.player.getX(), game.player.getY(), game.player.getZ(),
                            game.level == null ? "?" : game.level.dimension().location(), SurfaceTerrainBridge.tileCount(CelestialBodies.EARTH),
                            SurfaceTerrainBridge.renderedFrames, StandInCover.covered, StandInCover.lastBuildNanos / 1e6, StandInCover.longestBuildNanos / 1e6));
                    next();
                }
                CosmosClientSmoke.require(ticks < 1200, "overhang: the scene never settled");
            }
            case 2 -> view("on", false);
            case 3 -> view("off", true);
            case 4 -> {
                if (ticks == 1) {
                    StandInCover.testOff = false;
                    game.options.renderDistance().set(6);
                    CosmosClientSmoke.server(OverhangSmoke::overGround);
                }
                if (ticks == 260) {
                    CosmosClientSmoke.require(!Double.isNaN(belowX), "overhang: the player was never put over the ground");
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: overhang: looking down from %.2f %.2f %.2f (the ground under it at most at y %d; 6 chunks,"
                            + " so Minecraft draws nothing below y %d); the cover over %d sections", game.player.getX(), game.player.getY(), game.player.getZ(),
                            groundTop, (Math.floorDiv((int) Math.floor(game.player.getEyeY()), 16) - 6) * 16, StandInCover.covered));
                    burst = "below";
                    burstFrame = 0;
                }
                if (ticks > 260 && burst == null) next();
                CosmosClientSmoke.require(ticks < 1400, "overhang: the view down never ended");
            }
            case 5 -> {
                StandInClip.testMode = StandInClip.Mode.CLIPPED;
                StandInCover.testOff = false;
                SurfaceTerrainBridge.testHide = false;
                game.options.hideGui = false;
                game.options.renderDistance().set(10);
                game.options.fov().set(70);
                game.options.cloudStatus().set(CloudStatus.FANCY);
                writePictures();
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: overhang: under the roof, the stand-in changed at most %.2f%% of the pixels with the cover"
                        + " (%d pairs) and at least %.2f%% with it off (%d pairs); looking down it changed at least %.2f%% of the middle (%d pairs)",
                        worstOn * 100, pairsOn, leastOff * 100, pairsOff, leastBelow * 100, pairsBelow));
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: overhang: the cover drawn in %d frames; its look at the sections took %.3f ms last, %.3f ms at most",
                        StandInCover.framesCovered, StandInCover.lastBuildNanos / 1e6, StandInCover.longestBuildNanos / 1e6));
                CosmosClientSmoke.require(StandInCover.available() || StandInCover.testOff, "overhang: the stand-in's shader (stand_in) did not load");
                CosmosClientSmoke.require(standInMissing == 0, "overhang: the stand-in was not drawn in " + standInMissing + " frames meant to show it");
                CosmosClientSmoke.require(standInLeaking == 0, "overhang: the stand-in was drawn in " + standInLeaking + " frames meant to leave it out");
                CosmosClientSmoke.require(coverMissing == 0, "overhang: the cover was not used in " + coverMissing + " frames meant to have it");
                CosmosClientSmoke.require(coverLeaking == 0, "overhang: the cover was used in " + coverLeaking + " frames meant to be without it");
                CosmosClientSmoke.require(pairsOn == PAIRS && pairsOff == PAIRS && pairsBelow == PAIRS,
                        "overhang: frame pairs read: " + pairsOn + " with the cover, " + pairsOff + " without, " + pairsBelow + " looking down (want " + PAIRS + " each)");
                CosmosClientSmoke.require(leastOff >= 0.25, String.format(Locale.ROOT,
                        "overhang: with the cover off the stand-in's pillar must show under the roof (else this test sees nothing): only %.2f%% changed", leastOff * 100));
                CosmosClientSmoke.require(worstOn <= 0.01, String.format(Locale.ROOT,
                        "overhang: the stand-in must not fill the open air under an overhang where the real blocks are drawn: %.2f%% of it changed", worstOn * 100));
                CosmosClientSmoke.require(leastBelow >= 0.5, String.format(Locale.ROOT,
                        "overhang: from high up the stand-in must still stand in for the ground Minecraft does not draw: only %.2f%% of the middle changed", leastBelow * 100));
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void hold(Minecraft game) {
        var player = game.player;
        if (player == null || x0 == Integer.MIN_VALUE) return;
        float yaw = -90, pitch = step >= 4 ? 90 : PITCH;
        player.setYRot(yaw);
        player.yRotO = yaw;
        player.setXRot(pitch);
        player.xRotO = pitch;
    }

    private static void view(String name, boolean off) {
        if (ticks == 1) StandInCover.testOff = off;
        if (ticks == 40) { burst = name; burstFrame = 0; }
        if (ticks > 40 && burst == null) next();
        CosmosClientSmoke.require(ticks < 600, "overhang: the view with the cover " + name + " never ended");
    }

    private static void lay(ServerPlayer player) {
        var level = player.server.getLevel(Level.OVERWORLD);
        var spawn = level.getSharedSpawnPos();
        int x = spawn.getX(), z = spawn.getZ(), top = level.getMinBuildHeight() + 1;
        for (int dx = -8; dx <= 40; dx++) for (int dz = -16; dz <= 16; dz++) top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz));
        int y = Math.min(Math.max(top + 2, HIGH_Y), level.getMaxBuildHeight() - 16);
        for (int dx = -3; dx <= 24; dx++) for (int dz = -10; dz <= 10; dz++) for (int dy = -1; dy <= 14; dy++)
            level.setBlock(new BlockPos(x + dx, y + dy, z + dz), Blocks.AIR.defaultBlockState(), 2);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
            level.setBlock(new BlockPos(x + dx, y - 1, z + dz), Blocks.STONE_BRICKS.defaultBlockState(), 2);
        for (int dx = 9; dx <= 11; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = 5; dy <= 6; dy++)
            level.setBlock(new BlockPos(x + dx, y + dy, z + dz), Blocks.STONE.defaultBlockState(), 2);
        level.setDayTime(6000);
        x0 = x;
        py = y;
        z0 = z;
        System.out.println("COSMOS_SMOKE: overhang: a platform at y " + (y - 1) + " round " + x + " " + z + ", a roof at y " + (y + 5) + " to " + (y + 6)
                + " from x " + (x + 9) + " to " + (x + 11) + " (the highest ground round it at y " + (top - 1) + ")");
    }

    private static void standOn(ServerPlayer player) {
        var level = player.server.getLevel(Level.OVERWORLD);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(level, x0 + 0.5, py, z0 + 0.5, -90, PITCH);
    }

    private static void overGround(ServerPlayer player) {
        var level = player.server.getLevel(Level.OVERWORLD);
        int x = x0 - 48, z = z0, top = level.getMinBuildHeight() + 1;
        for (int dx = -40; dx <= 40; dx += 2) for (int dz = -40; dz <= 40; dz += 2) top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz));
        groundTop = top - 1;
        int eyeSection = Math.floorDiv(groundTop, 16) + 6 + 2;
        double eye = eyeSection * 16 + 8;
        belowX = x + 0.5;
        belowY = eye - 1.62;
        belowZ = z + 0.5;
        player.teleportTo(level, belowX, belowY, belowZ, -90, 90);
    }

    private static void beforeFrame(RenderFrameEvent.Pre event) {
        reading = burst != null && burstFrame < 2 * PAIRS;
        if (!reading) return;
        hiding = burstFrame % 2 == 0;
        SurfaceTerrainBridge.testHide = hiding;
        drawnBefore = SurfaceTerrainBridge.renderedFrames;
        coveredBefore = StandInCover.framesCovered;
    }

    private static void stage(RenderLevelStageEvent event) {
        if (!reading) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) region = region(event);
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || region == null) return;
        int[] frame = read(GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING));
        boolean drawn = SurfaceTerrainBridge.renderedFrames > drawnBefore, cover = StandInCover.framesCovered > coveredBefore;
        if (hiding) {
            if (drawn) standInLeaking++;
            hidden = frame;
            return;
        }
        if (!drawn) standInMissing++;
        boolean below = burst.equals("below"), off = burst.equals("off");
        if (cover == off) { if (off) coverLeaking++; else coverMissing++; }
        if (hidden == null) return;
        int changed = 0, all = 0;
        for (int y = region[1]; y < region[3]; y++) for (int x = region[0]; x < region[2]; x++) {
            int a = hidden[y * width + x], b = frame[y * width + x];
            int d = Math.max(Math.abs((a >> 16 & 255) - (b >> 16 & 255)), Math.max(Math.abs((a >> 8 & 255) - (b >> 8 & 255)), Math.abs((a & 255) - (b & 255))));
            if (d > LIMIT) changed++;
            all++;
        }
        double share = all == 0 ? 0 : (double) changed / all;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: overhang %s pair %d: %d of %d pixels in [%d %d - %d %d] changed by the stand-in (%.2f%%)%s%s",
                burst, burstFrame / 2, changed, all, region[0], region[1], region[2], region[3], share * 100, drawn ? "" : ", NOT DRAWN", cover ? ", with the cover" : ""));
        if (all == 0) return;
        if (below) { leastBelow = Math.min(leastBelow, share); pairsBelow++; }
        else if (off) { leastOff = Math.min(leastOff, share); pairsOff++; }
        else { worstOn = Math.max(worstOn, share); pairsOn++; }
        if (burstFrame == 1 && !below) {
            if (off) pictureBefore = frame;
            else { pictureAfter = frame; pictureReal = hidden; pictureRegion = region.clone(); pictureWidth = width; pictureHeight = height; }
        }
        if (burstFrame == 1) {
            writePicture(burst + "-without.png", hidden, width, height);
            writePicture(burst + "-with.png", frame, width, height);
        }
    }

    private static void afterFrame(RenderFrameEvent.Post event) {
        if (!reading) return;
        reading = false;
        SurfaceTerrainBridge.testHide = false;
        burstFrame++;
        if (burstFrame >= 2 * PAIRS) {
            System.out.println("COSMOS_SMOKE: overhang: burst " + burst + " read");
            burst = null;
            hidden = null;
        }
    }

    private static int[] region(RenderLevelStageEvent event) {
        var main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width, h = main.height;
        if ("below".equals(burst)) return new int[] {(int) (w * 0.35), (int) (h * 0.35), (int) (w * 0.65), (int) (h * 0.65)};
        Vec3 eye = event.getCamera().getPosition();
        Matrix4f view = event.getModelViewMatrix(), projection = event.getProjectionMatrix();
        double left = Double.MAX_VALUE, top = Double.MAX_VALUE, right = -Double.MAX_VALUE, bottom = -Double.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            double y = py + ((i & 1) == 0 ? 2 : 5), z = z0 + ((i & 2) == 0 ? -3 : 4);
            Vector4f clip = projection.transform(view.transform(new Vector4f((float) (x0 + 9 - eye.x), (float) (y - eye.y), (float) (z - eye.z), 1)));
            if (clip.w <= 0) return null;
            double sx = (clip.x / clip.w + 1) / 2 * w, sy = (1 - clip.y / clip.w) / 2 * h;
            left = Math.min(left, sx);
            right = Math.max(right, sx);
            top = Math.min(top, sy);
            bottom = Math.max(bottom, sy);
        }
        double inX = (right - left) * 0.15, inY = (bottom - top) * 0.15;
        int[] r = {(int) Math.ceil(left + inX), (int) Math.ceil(top + inY), (int) Math.floor(right - inX), (int) Math.floor(bottom - inY)};
        r[0] = Math.clamp(r[0], 0, w);
        r[2] = Math.clamp(r[2], 0, w);
        r[1] = Math.clamp(r[1], 0, h);
        r[3] = Math.clamp(r[3], 0, h);
        return r[2] - r[0] < 8 || r[3] - r[1] < 8 ? null : r;
    }

    private static int[] read(int framebuffer) {
        var main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width, h = main.height;
        width = w;
        height = h;
        if (pixels == null || pixels.capacity() < w * h * 4) pixels = BufferUtils.createByteBuffer(w * h * 4);
        int readingWas = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
        int bufferWas = GL11.glGetInteger(GL11.GL_READ_BUFFER);
        GL11.glReadBuffer(framebuffer == 0 ? GL11.GL_BACK : GL30.GL_COLOR_ATTACHMENT0);
        pixels.clear();
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        GL11.glReadBuffer(bufferWas);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readingWas);
        int[] rgb = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = ((h - 1 - y) * w + x) * 4;
            rgb[y * w + x] = (pixels.get(i) & 0xFF) << 16 | (pixels.get(i + 1) & 0xFF) << 8 | (pixels.get(i + 2) & 0xFF);
        }
        return rgb;
    }

    private static void writePicture(String name, int[] rgb, int w, int h) {
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, w, h, rgb, 0, w);
        try { ImageIO.write(image, "png", folder.resolve(name).toFile()); }
        catch (IOException e) { System.out.println("COSMOS_SMOKE: overhang: could not write " + name + ": " + e); }
    }

    private static void writePictures() {
        if (pictureBefore == null || pictureAfter == null || pictureReal == null || pictureRegion == null) return;
        int w = pictureWidth, h = pictureHeight;
        int rw = pictureRegion[2] - pictureRegion[0], rh = pictureRegion[3] - pictureRegion[1];
        int cx = (pictureRegion[0] + pictureRegion[2]) / 2, cy = (pictureRegion[1] + pictureRegion[3]) / 2;
        int cw = Math.min(w, rw * 3), ch = Math.min(h, rh * 4);
        int left = Math.clamp(cx - cw / 2, 0, w - cw), top = Math.clamp(cy - ch / 2, 0, h - ch);
        int scale = Math.max(1, Math.min(3, 600 / Math.max(1, ch)));
        int label = 28, gap = 8;
        var out = new BufferedImage(3 * cw * scale + 2 * gap, ch * scale + label, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.DARK_GRAY);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        String[] names = {"Before: the stand-in whole", "After: with the cover", "The real blocks alone"};
        int[][] frames = {pictureBefore, pictureAfter, pictureReal};
        for (int i = 0; i < 3; i++) {
            var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            image.setRGB(0, 0, w, h, frames[i], 0, w);
            int at = i * (cw * scale + gap);
            g.drawImage(image.getSubimage(left, top, cw, ch), at, label, cw * scale, ch * scale, null);
            g.setColor(Color.YELLOW);
            g.setStroke(new BasicStroke(2));
            g.drawRect(at + (pictureRegion[0] - left) * scale, label + (pictureRegion[1] - top) * scale, rw * scale, rh * scale);
            g.setColor(Color.WHITE);
            g.drawString(names[i], at + 6, 20);
        }
        g.dispose();
        try { ImageIO.write(out, "png", folder.resolve("before-after.png").toFile()); }
        catch (IOException e) { System.out.println("COSMOS_SMOKE: overhang: could not write before-after.png: " + e); }
        System.out.println("COSMOS_SMOKE: overhang: pictures in " + folder);
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: overhang step " + step); }

    private OverhangSmoke() {}
}
