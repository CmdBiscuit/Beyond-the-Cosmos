package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.StandInClip;
import com.beyondthecosmos.client.space.SurfaceTerrainBridge;
import com.beyondthecosmos.space.PlanetShape;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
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

final class BobWatchSmoke {
    private static final int LENGTH = 90, SETTLE = 60;
    private static final int HIGH_Y = 240;
    private static final boolean HIGH = System.getProperty("beyondthecosmos.smoke.only", "").startsWith("bobwatch-high");
    private static final float STAND_IN_SHRINK = 0.1f;
    private static double offsetOn, offsetOff;
    private static final String[] STAGES = {"sky", "solid", "translucent", "level", "final"};
    private static int step, ticks, burstsDone;
    private static boolean listening, walkingNow, standingStill;
    private static int walkX0 = Integer.MIN_VALUE, walkY, walkZ;
    private static float yaw = -90;
    private static final float PITCH = -18;
    private static double walked, lastX = Double.NaN, lastZ = Double.NaN, bobMax;
    private static String burst;
    private static int burstFrames, burstFrame;
    private static boolean burstStages;
    private static boolean reading;
    private static final List<String> LINES = new ArrayList<>();
    private static StringBuilder frameLine;
    private static ByteBuffer pixels;
    private static ExecutorService writer;
    private static Path folder;
    private static int saved;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            NeoForge.EVENT_BUS.addListener(BobWatchSmoke::beforeFrame);
            NeoForge.EVENT_BUS.addListener(BobWatchSmoke::afterFrame);
            NeoForge.EVENT_BUS.addListener(BobWatchSmoke::stage);
            listening = true;
            StandInClip.testMode = StandInClip.Mode.WHOLE;
            writer = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "bobwatch-writer"); t.setDaemon(true); return t; });
            folder = game.gameDirectory.toPath().resolve("screenshots").resolve("bobwatch");
            try { Files.createDirectories(folder); } catch (IOException e) { throw new RuntimeException(e); }
            game.options.graphicsMode().set(GraphicsStatus.FANCY);
            game.options.renderDistance().set(12);
            game.options.fov().set(110);
            game.options.bobView().set(true);
            game.options.guiScale().set(0);
            game.options.enableVsync().set(false);
            game.getWindow().updateVsync(false);
            game.options.framerateLimit().set(240);
            game.getWindow().setFramerateLimit(240);
            game.resizeDisplay();
            System.out.println("COSMOS_SMOKE: bobwatch: Fancy, 12 chunks, fov 110, view bobbing on, at most 240, VSync off; the window "
                    + game.getWindow().getWidth() + " x " + game.getWindow().getHeight() + ", mipmaps " + game.options.mipmapLevels().get());
        }
        if (walkingNow) walk(game);
        else if (standingStill && game.player != null) {
            game.options.keyUp.setDown(false);
            game.player.setXRot(PITCH);
            game.player.xRotO = PITCH;
        }
        switch (step) {
            case 0 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(BobWatchSmoke::lay);
                if (ticks == 60 && game.player != null) {
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: bobwatch: the player at %.2f %.2f %.2f in %s, walkway from x %d at y %d, the wall's face at z %d",
                            game.player.getX(), game.player.getY(), game.player.getZ(), game.level == null ? "?" : game.level.dimension().location(), walkX0, walkY, walkZ + 2));
                    yaw = -90;
                    walkingNow = true;
                }
                if (ticks >= 220) next();
                CosmosClientSmoke.require(ticks < 400, "bobwatch: the walkway was never laid");
            }
            case 2 -> bursts(game, true, true, new String[] {"walk-on-a", "walk-on-b", "walk-on-c", "walk-on-d"}, new boolean[] {false, true, false, true});
            case 3 -> bursts(game, false, true, new String[] {"walk-off-a", "walk-off-b"}, new boolean[] {false, true});
            case 4 -> bursts(game, true, false, new String[] {"still-on-a"}, new boolean[] {true});
            case 5 -> {
                StandInClip.testMode = StandInClip.Mode.CLIPPED;
                walkingNow = false;
                standingStill = false;
                game.options.keyUp.setDown(false);
                game.options.bobView().set(true);
                game.options.framerateLimit().set(60);
                game.getWindow().setFramerateLimit(60);
                game.options.renderDistance().set(10);
                game.options.fov().set(70);
                game.options.guiScale().set(3);
                game.resizeDisplay();
                writer.shutdown();
                try { writer.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: bobwatch: walked %.0f blocks, view bobbing reached %.3f; %d pictures in %s",
                        walked, bobMax, saved, folder));
                for (String line : LINES) System.out.println("COSMOS_SMOKE: bobwatch frame: " + line);
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: bobwatch: the wall's stand-in (shrunk %.2f about the eye, under the frame's projection)"
                        + " would land at most %.1f px from the wall with bobbing on, %.1f px with it off; the stand-in drawn in %d frames",
                        STAND_IN_SHRINK, offsetOn, offsetOff, SurfaceTerrainBridge.renderedFrames));
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: bobwatch: as drawn (SkyShrink) it landed at most %.2f px from the wall with bobbing on,"
                        + " %.2f px with it off, in %d frames read", drawnOn, drawnOffBob, drawnFrames));
                if (HIGH) {
                    CosmosClientSmoke.require(drawnFrames > 20, "bobwatch-high: the terrain stand-in was drawn in only " + drawnFrames + " of the frames read at Y " + walkY);
                    CosmosClientSmoke.require(offsetOn > 20, "bobwatch-high: view bobbing never shifted the view enough to tell (" + offsetOn + " px)");
                    CosmosClientSmoke.require(drawnOn < 0.5 && drawnOffBob < 0.5, String.format(Locale.ROOT,
                            "bobwatch-high: the terrain stand-in must land on the blocks it stands in for: %.2f px off with bobbing on, %.2f off", drawnOn, drawnOffBob));
                }
                CosmosClientSmoke.require(walked > 30, "bobwatch: the player never walked (" + walked + " blocks)");
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void bursts(Minecraft game, boolean bob, boolean walking, String[] names, boolean[] stages) {
        if (ticks == 1) {
            game.options.bobView().set(bob);
            walkingNow = walking;
            standingStill = !walking;
            burstsDone = 0;
            System.out.println("COSMOS_SMOKE: bobwatch step " + step + ": bobbing " + (bob ? "on" : "off") + ", " + (walking ? "walking" : "standing still"));
        }
        if (ticks >= SETTLE && burst == null && burstsDone < names.length && (ticks - SETTLE) % 25 == 0) {
            burst = names[burstsDone];
            burstStages = stages[burstsDone];
            burstFrames = burstStages ? 3 : 8;
            burstFrame = 0;
        }
        if (burstsDone >= names.length && burst == null) next();
        CosmosClientSmoke.require(ticks < SETTLE + 25 * names.length + 400, "bobwatch: step " + step + "'s bursts never ended");
    }

    private static void walk(Minecraft game) {
        var player = game.player;
        if (player == null) return;
        player.getAbilities().flying = false;
        game.options.keyUp.setDown(true);
        game.options.keySprint.setDown(false);
        player.setSprinting(false);
        if (yaw < 0 && player.getX() > walkX0 + LENGTH - 3) yaw = 90;
        else if (yaw > 0 && player.getX() < walkX0 + 3) yaw = -90;
        if (player.getYRot() != yaw) { player.setYRot(yaw); player.yRotO = yaw; }
        if (player.getXRot() != PITCH) { player.setXRot(PITCH); player.xRotO = PITCH; }
        double wantZ = walkZ + 1.45;
        if (walkX0 != Integer.MIN_VALUE && Math.abs(player.getZ() - wantZ) > 0.02) {
            var motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, motion.y, (wantZ - player.getZ()) * 0.5);
        }
        if (!Double.isNaN(lastX)) walked += Math.hypot(player.getX() - lastX, player.getZ() - lastZ);
        lastX = player.getX();
        lastZ = player.getZ();
        bobMax = Math.max(bobMax, player.bob);
        if (walkX0 != Integer.MIN_VALUE && player.getY() < walkY - 3) {
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: bobwatch: the player fell off at %.1f %.1f %.1f: put back", player.getX(), player.getY(), player.getZ()));
            CosmosClientSmoke.server(BobWatchSmoke::putAtStart);
            yaw = -90;
            lastX = Double.NaN;
        }
    }

    private static void lay(ServerPlayer player) {
        var level = player.server.getLevel(Level.OVERWORLD);
        var spawn = level.getSharedSpawnPos();
        int x0 = spawn.getX(), z0 = spawn.getZ(), top = level.getMinBuildHeight() + 1;
        for (int x = x0 - 2; x <= x0 + LENGTH + 2; x++) for (int dz = -2; dz <= 3; dz++) {
            level.getChunkAt(new BlockPos(x, 0, z0 + dz));
            top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z0 + dz));
        }
        int y = Math.min(HIGH ? Math.max(top, HIGH_Y) : top, level.getMaxBuildHeight() - 8);
        for (int x = x0; x <= x0 + LENGTH; x++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(new BlockPos(x, y, z0 + dz), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                for (int dy = 1; dy <= 4; dy++) level.setBlock(new BlockPos(x, y + dy, z0 + dz), Blocks.AIR.defaultBlockState(), 2);
            }
            for (int dy = 0; dy <= 6; dy++) level.setBlock(new BlockPos(x, y + dy, z0 + 2), Blocks.STONE.defaultBlockState(), 2);
            if ((x - x0) % 6 == 3) level.setBlock(new BlockPos(x, y + 4, z0 + 1), Blocks.STONE.defaultBlockState(), 2);
        }
        walkX0 = x0;
        walkY = y + 1;
        walkZ = z0;
        System.out.println("COSMOS_SMOKE: bobwatch: a walkway " + (LENGTH + 1) + " blocks long at y " + y + " from " + x0 + " " + z0 + " with a wall along z " + (z0 + 2) + " (highest ground along it " + (top - 1) + ")");
        putAtStart(player);
    }

    private static void putAtStart(ServerPlayer player) {
        var level = player.server.getLevel(Level.OVERWORLD);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.teleportTo(level, walkX0 + 2.5, walkY, walkZ + 1.45, -90, PITCH);
    }

    private static void beforeFrame(RenderFrameEvent.Pre event) {
        reading = burst != null && burstFrame < burstFrames;
        if (!reading) return;
        standInsBefore = SurfaceTerrainBridge.renderedFrames;
        var game = Minecraft.getInstance();
        var p = game.player;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        frameLine = new StringBuilder(String.format(Locale.ROOT, "%s #%d t %.4f s partial %.3f", burst, burstFrame, System.nanoTime() / 1e9, partial));
        if (p != null) frameLine.append(String.format(Locale.ROOT, " bob %.4f (was %.4f) walk %.4f (was %.4f) at %.3f %.3f %.3f (was %.3f %.3f %.3f)",
                p.bob, p.oBob, p.walkDist, p.walkDistO, p.getX(), p.getY(), p.getZ(), p.xo, p.yo, p.zo));
    }

    private static void stage(RenderLevelStageEvent event) {
        if (!reading) return;
        var s = event.getStage();
        String name = s == RenderLevelStageEvent.Stage.AFTER_SKY ? "sky"
                : s == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS ? "solid"
                : s == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS ? "translucent"
                : s == RenderLevelStageEvent.Stage.AFTER_LEVEL ? "level" : null;
        if (s == RenderLevelStageEvent.Stage.AFTER_SKY) {
            frameLine.append(" | sky: event ").append(matrix(event.getProjectionMatrix())).append(" system ").append(matrix(RenderSystem.getProjectionMatrix()));
            standInOffset(event);
        }
        if (name == null) return;
        int drawing = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        frameLine.append(" | ").append(name).append(": system ").append(matrix(RenderSystem.getProjectionMatrix()))
                .append(" fb ").append(drawing).append(drawing == Minecraft.getInstance().getMainRenderTarget().frameBufferId ? " (main)" : " (not main " + Minecraft.getInstance().getMainRenderTarget().frameBufferId + ")");
        if (burstStages) save(name, drawing);
    }

    private static void afterFrame(RenderFrameEvent.Post event) {
        if (!reading) return;
        int drawing = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        save("final", drawing);
        LINES.add(frameLine.toString());
        reading = false;
        burstFrame++;
        if (burstFrame >= burstFrames) {
            System.out.println("COSMOS_SMOKE: bobwatch: burst " + burst + " read (" + burstFrames + " frames" + (burstStages ? ", every stage" : "") + ")");
            burst = null;
            burstsDone++;
        }
    }

    private static int standInsBefore;

    private static void standInOffset(RenderLevelStageEvent event) {
        if (walkX0 == Integer.MIN_VALUE) return;
        var game = Minecraft.getInstance();
        Vec3 eye = event.getCamera().getPosition();
        float dx = yaw < 0 ? 2 : -2, dy = 0, dz = (float) (walkZ + 2 - eye.z);
        Matrix4f view = event.getModelViewMatrix(), projection = event.getProjectionMatrix();
        Vector4f real = projection.transform(view.transform(new Vector4f(dx, dy, dz, 1)));
        float k = STAND_IN_SHRINK;
        Vector4f standIn = projection.transform(view.transform(new Vector4f(dx * k, dy * k, dz * k, 1)));
        var main = game.getMainRenderTarget();
        double px = (real.x / real.w - standIn.x / standIn.w) * main.width / 2, py = (real.y / real.w - standIn.y / standIn.w) * main.height / 2;
        double off = Math.hypot(px, py);
        boolean drawn = SurfaceTerrainBridge.renderedFrames > standInsBefore;
        if (game.options.bobView().get()) offsetOn = Math.max(offsetOn, off);
        else offsetOff = Math.max(offsetOff, off);
        frameLine.append(String.format(Locale.ROOT, " | the wall's stand-in under the frame's projection %.1f px off (%.1f across, %.1f up)", off, -px, -py));
        if (!drawn) { frameLine.append(", not drawn"); return; }
        float shrink = SurfaceTerrainBridge.surfaceShrink;
        Vector4f drawnAt = SurfaceTerrainBridge.surfaceProjection.transform(view.transform(new Vector4f(dx * shrink, dy * shrink, dz * shrink, 1)));
        double dpx = (real.x / real.w - drawnAt.x / drawnAt.w) * main.width / 2, dpy = (real.y / real.w - drawnAt.y / drawnAt.w) * main.height / 2;
        double drawnOff = Math.hypot(dpx, dpy);
        drawnFrames++;
        if (game.options.bobView().get()) drawnOn = Math.max(drawnOn, drawnOff);
        else drawnOffBob = Math.max(drawnOffBob, drawnOff);
        frameLine.append(String.format(Locale.ROOT, "; as drawn (shrunk %.2f) %.2f px off", shrink, drawnOff));
    }
    private static int drawnFrames;
    private static double drawnOn, drawnOffBob;

    private static String matrix(Matrix4f m) {
        return String.format(Locale.ROOT, "[%.4f %.4f %.4f %.4f / %.4f %.4f]", m.m00(), m.m01(), m.m10(), m.m11(), m.m30(), m.m31());
    }

    private static void save(String stageName, int framebuffer) {
        var main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width, h = main.height;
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
        String file = String.format(Locale.ROOT, "%s-%d-%s.png", burst, burstFrame, stageName);
        Path to = folder.resolve(file);
        saved++;
        writer.submit(() -> {
            var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            image.setRGB(0, 0, w, h, rgb, 0, w);
            try { ImageIO.write(image, "png", to.toFile()); } catch (IOException e) { System.out.println("COSMOS_SMOKE: bobwatch: could not write " + to + ": " + e); }
        });
    }

    static boolean walks() { return walkingNow || standingStill; }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: bobwatch step " + step); }

    private BobWatchSmoke() {}
}
