package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.mixin.HeldWorldRendererAccess;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** Where Minecraft draws the real blocks this frame. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class StandInCover {
    private static final int ACROSS_MARGIN = 2, UP_MARGIN = 1;
    private static final int EVERY = 4;
    private static final int SETTLE_FRAMES = 10;
    private static final long SETTLE_NANOS = 250_000_000L;
    private static final double JUMP = 16;
    private static final boolean OFF = Boolean.getBoolean("beyondthecosmos.smoke.cover.off");
    public static boolean testOff;

    @Nullable private static ShaderInstance shader;
    @Nullable private static Uniform viewInverse, shrink, coverOrigin, coverSize;
    private static final Matrix4f INVERSE = new Matrix4f();
    @Nullable private static DynamicTexture texture;
    private static int across, tall, lowX, lowY, lowZ;
    private static boolean[] cells = new boolean[0];
    @Nullable private static Object lastLevel, lastRenderer, lastGrid;
    private static double lastX = Double.NaN, lastY = Double.NaN, lastZ = Double.NaN;
    private static int builtX, builtY, builtZ, builtPlayerX, builtPlayerZ, builtDistance = -1, sinceBuilt;
    private static int settleFrames;
    private static long settleUntil;
    public static long framesCovered, lastBuildNanos, longestBuildNanos;
    public static int covered;

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        @SubscribeEvent public static void register(RegisterShadersEvent event) {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("stand_in"),
                        DefaultVertexFormat.POSITION_TEX_COLOR), StandInCover::setShader);
            } catch (IOException | RuntimeException failed) {
                BeyondTheCosmos.LOGGER.error("The terrain stand-in's shader (stand_in) did not load: it is drawn whole, under overhangs too", failed);
                setShader(null);
            }
        }
        private Shaders() {}
    }

    private static void setShader(@Nullable ShaderInstance loaded) {
        shader = loaded;
        viewInverse = loaded == null ? null : loaded.getUniform("ViewInv");
        shrink = loaded == null ? null : loaded.getUniform("Shrink");
        coverOrigin = loaded == null ? null : loaded.getUniform("CoverOrigin");
        coverSize = loaded == null ? null : loaded.getUniform("CoverSize");
    }

    public static boolean available() {
        return !OFF && !testOff && shader != null && viewInverse != null && shrink != null && coverOrigin != null && coverSize != null;
    }

    @SubscribeEvent public static void track(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Vec3 eye = event.getCamera().getPosition();
        LevelRenderer renderer = event.getLevelRenderer();
        lastLevel = Minecraft.getInstance().level;
        lastRenderer = renderer;
        lastGrid = ((HeldWorldRendererAccess) renderer).cosmos$viewArea();
        lastX = eye.x;
        lastY = eye.y;
        lastZ = eye.z;
    }

    @Nullable static ShaderInstance prepare(Vec3 eye, Matrix4f view, float shrinkBy) {
        ShaderInstance using = shader;
        if (!available() || using == null || ShaderPacks.inUse()) return null;
        var game = Minecraft.getInstance();
        ClientLevel level = game.level;
        if (level == null || game.player == null) return null;
        LevelRenderer renderer = game.levelRenderer;
        ViewArea grid = ((HeldWorldRendererAccess) renderer).cosmos$viewArea();
        Vec3 camera = game.gameRenderer.getMainCamera().getPosition();
        long now = System.nanoTime();
        boolean near = Math.abs(camera.x - lastX) <= JUMP && Math.abs(camera.y - lastY) <= JUMP && Math.abs(camera.z - lastZ) <= JUMP;
        if (level != lastLevel || renderer != lastRenderer || grid != lastGrid || !near) {
            settleFrames = SETTLE_FRAMES;
            settleUntil = now + SETTLE_NANOS;
            builtDistance = -1;
        }
        if (settleFrames > 0) settleFrames--;
        if (settleFrames > 0 || now < settleUntil || grid == null) return null;
        int distance = grid.getViewDistance();
        if (distance != game.options.getEffectiveRenderDistance()) { builtDistance = -1; return null; }
        int x = SectionPos.posToSectionCoord(camera.x), y = SectionPos.posToSectionCoord(camera.y), z = SectionPos.posToSectionCoord(camera.z);
        int playerX = SectionPos.posToSectionCoord(game.player.getX()), playerZ = SectionPos.posToSectionCoord(game.player.getZ());
        if (++sinceBuilt >= EVERY || distance != builtDistance || x != builtX || y != builtY || z != builtZ
                || playerX != builtPlayerX || playerZ != builtPlayerZ) {
            build(level, grid, distance, x, y, z, game.player.getX(), game.player.getZ());
            builtX = x;
            builtY = y;
            builtZ = z;
            builtPlayerX = playerX;
            builtPlayerZ = playerZ;
            builtDistance = distance;
            sinceBuilt = 0;
        }
        if (covered == 0 || texture == null) return null;
        using.setSampler("Cover", texture.getId());
        coverSize.set((float) across, (float) tall, 0f);
        viewInverse.set(INVERSE.set(view).invert());
        shrink.set(shrinkBy);
        coverOrigin.set((float) (eye.x - (lowX << 4)), (float) (lowY << 4), (float) (eye.z - (lowZ << 4)));
        framesCovered++;
        return using;
    }

    private static void build(ClientLevel level, ViewArea grid, int distance, int x, int y, int z, double playerX, double playerZ) {
        long start = System.nanoTime();
        covered = 0;
        int reach = distance - ACROSS_MARGIN, up = SpaceSectionGrid.vertical(distance) - UP_MARGIN;
        int bottom = level.getMinSection(), top = level.getMaxSection();
        int low = Math.max(bottom, y - up), high = Math.min(top - 1, y + up);
        int size = distance * 2 + 1, height = level.getSectionsCount();
        SectionRenderDispatcher.RenderSection[] sections = grid.sections;
        if (reach >= 1 && up >= 0 && low <= high && sections != null && sections.length == size * height * size) {
            across = 2 * reach + 1;
            tall = high - low + 1;
            lowX = x - reach;
            lowY = low;
            lowZ = z - reach;
            int count = across * tall * across;
            if (cells.length < count) cells = new boolean[count];
            Arrays.fill(cells, 0, count, false);
            int span = size * 16, westmost = Mth.ceil(playerX) - 8 - span / 2, northmost = Mth.ceil(playerZ) - 8 - span / 2;
            var chunks = level.getChunkSource();
            for (int dz = -reach; dz <= reach; dz++) {
                int cz = z + dz, oz = cz << 4, b = Math.max(0, Math.abs(dz) - 1);
                if (oz < northmost || oz >= northmost + span) continue;
                for (int dx = -reach; dx <= reach; dx++) {
                    int cx = x + dx, ox = cx << 4, a = Math.max(0, Math.abs(dx) - 1);
                    if (a * a + b * b >= reach * reach || ox < westmost || ox >= westmost + span) continue;
                    if (!chunks.hasChunk(cx, cz) || !chunks.hasChunk(cx - 1, cz) || !chunks.hasChunk(cx + 1, cz)
                            || !chunks.hasChunk(cx, cz - 1) || !chunks.hasChunk(cx, cz + 1)) continue;
                    int gridX = Math.floorMod(cx, size), gridZ = Math.floorMod(cz, size);
                    LevelChunk chunk = level.getChunk(cx, cz);
                    for (int sy = low; sy <= high; sy++) {
                        SectionRenderDispatcher.RenderSection section = sections[(gridZ * height + sy - bottom) * size + gridX];
                        if (section == null) continue;
                        var origin = section.getOrigin();
                        var compiled = section.getCompiled();
                        if (origin.getX() != ox || origin.getY() != sy << 4 || origin.getZ() != oz
                                || compiled == SectionRenderDispatcher.CompiledSection.UNCOMPILED
                                || compiled == SectionRenderDispatcher.CompiledSection.EMPTY && !chunk.isSectionEmpty(sy)) continue;
                        cells[((dz + reach) * tall + sy - low) * across + dx + reach] = true;
                        covered++;
                    }
                }
            }
            if (covered > 0) upload(count);
        }
        lastBuildNanos = System.nanoTime() - start;
        longestBuildNanos = Math.max(longestBuildNanos, lastBuildNanos);
    }

    private static void upload(int count) {
        int rows = across * tall;
        if (texture == null || texture.getPixels() == null || texture.getPixels().getWidth() != across || texture.getPixels().getHeight() != rows) {
            if (texture != null) texture.close();
            texture = new DynamicTexture(across, rows, true);
        }
        var pixels = texture.getPixels();
        for (int i = 0; i < count; i++) pixels.setPixelRGBA(i % across, i / across, cells[i] ? -1 : 0);
        texture.upload();
    }

    private StandInCover() {}
}
