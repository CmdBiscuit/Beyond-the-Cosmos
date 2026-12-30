package com.beyondthecosmos.client.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.jetbrains.annotations.Nullable;

/** What the crew sees and hears of the hyperdrive. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class HyperdriveEffects {
    private static final int STREAKS = 150;
    private static final int SETTLE = 40, RELEASE = 16;
    private static final float WIDEN = 0.25f;
    private static float lastState;
    private static final EasedLevel DRIVE = new EasedLevel(RELEASE, 1);
    private static final float LONG_AGO = 1000;
    private static float charge, since = LONG_AGO;
    private static float flashBefore, flashNow;
    private static double travel;
    private static long lastFrame;
    private static float drawnDrive, drawnFlash;

    @Nullable private static PathfinderEntity craft() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof PathfinderEntity craft ? craft : null;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) { DRIVE.reset(); flashBefore = flashNow = lastState = charge = 0; since = LONG_AGO; return; }
        if (game.isPaused()) return;
        var craft = craft();
        float state = craft == null ? 0 : craft.hyperState();
        if (craft != null) {
            if (lastState <= 0 && state > 0 && state <= 1) game.player.playSound(SoundEvents.BEACON_ACTIVATE, 0.8f, 1.6f);
            if (lastState > 0 && lastState < 1 && state == 0) game.player.playSound(SoundEvents.BEACON_DEACTIVATE, 0.8f, 1.6f);
            if (lastState <= 1.9f && state > 1.9f) {
                game.player.playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 1f, 0.7f);
                game.player.playSound(SoundEvents.BEACON_POWER_SELECT, 0.7f, 0.6f);
            }
        }
        lastState = state;
        charge = state > 0 && state <= 1 ? Math.clamp(charge + 1f / PathfinderEntity.HYPER_COUNTDOWN + 0.1f * (state - charge), 0, 1) : 0;
        float ago = state > 1 ? (2 - state) * PathfinderEntity.HYPER_FLASH : state < 0 ? (1 + state) * PathfinderEntity.HYPER_COOLDOWN : -1;
        since = ago < 0 ? LONG_AGO : since >= LONG_AGO ? ago : Math.max(0, since + 1 + 0.1f * (ago - since));
        DRIVE.tick(charge > 0 ? charge * charge : 1 - EasedLevel.smooth(since / SETTLE));
        flashBefore = flashNow;
        flashNow = Math.max(0, 1 - since / PathfinderEntity.HYPER_FLASH);
    }

    private static float flashAt(float partialTick, float state) {
        if (state > 1 && since >= LONG_AGO) return 1;
        return Math.max(flashNow, Mth.lerp(partialTick, flashBefore, flashNow));
    }

    public static float fovScale(float partialTick) { return 1 + WIDEN * DRIVE.at(partialTick); }

    @SubscribeEvent public static void overlay(RenderGuiEvent.Post event) {
        var game = Minecraft.getInstance();
        var craft = craft();
        if (craft == null || game.level == null || craft.autopilot().active()) return;
        var gui = event.getGuiGraphics();
        int width = gui.guiWidth(), height = gui.guiHeight();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float state = craft.hyperState();
        float drive = DRIVE.at(partialTick), flash = flashAt(partialTick, state);
        long now = Util.getNanos();
        if (lastFrame != 0 && !game.isPaused()) travel += Math.min(0.1, (now - lastFrame) / 1.0E9) * (0.35 + 2.4 * drive);
        lastFrame = now;
        drawnDrive = drive; drawnFlash = flash;
        if (drive > 0.01f || flash > 0) {
            gui.flush();
            streaks(gui, width, height, drive);
            if (flash > 0) gui.fill(0, 0, width, height, ((int) (255 * Math.min(1, 1.25f * flash * flash)) << 24) | 0xEAF4FF);
        }
        if (game.options.hideGui) return;
        var target = state > 0 && state <= 1 ? craft.hyperdriveTarget() : null;
        if (target != null) {
            Component text = Component.translatable("hud.beyondthecosmos.hyperdrive_charging", Component.translatable("body.beyondthecosmos." + target.id()));
            int y = height - 100, barWidth = 120;
            gui.drawCenteredString(game.font, text, width / 2, y, 0xBFE4FF);
            gui.fill(width / 2 - barWidth / 2, y + 12, width / 2 + barWidth / 2, y + 16, 0x80203040);
            gui.fill(width / 2 - barWidth / 2, y + 12, width / 2 - barWidth / 2 + Math.round(barWidth * charge), y + 16, 0xFF9AD8FF);
        } else if (state == 0 && craft.getControllingPassenger() == game.player) {
            var aim = craft.hyperdriveAim();
            if (aim != null && craft.hyperdriveInRange(aim))
                gui.drawCenteredString(game.font, Component.translatable("hud.beyondthecosmos.hyperdrive_ready",
                        Component.translatable("body.beyondthecosmos." + aim.id())), width / 2, height - 100, 0x9FC8E6);
        }
    }

    private static void streaks(GuiGraphics gui, int width, int height, float strength) {
        if (strength <= 0.01f) return;
        double cx = width / 2.0, cy = height / 2.0, reach = Math.hypot(cx, cy);
        var matrix = gui.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < STREAKS; i++) {
            double angle = hash(i, 1) * Math.PI * 2, phase = streakPhase(i);
            double outer = (0.06 + 0.98 * Math.pow(phase, 1.7)) * reach;
            double inner = Math.max(0.04 * reach, outer - reach * (0.01 + 0.22 * strength * phase));
            float alpha = (float) (strength * Math.min(1, phase * 3) * (0.45 + 0.4 * hash(i, 4)));
            double dx = Math.cos(angle), dy = Math.sin(angle), half = 0.5 + phase * 1.2;
            double px = -dy * half, py = dx * half;
            buffer.addVertex(matrix, (float) (cx + dx * inner + px), (float) (cy + dy * inner + py), 0).setColor(0.75f, 0.88f, 1f, 0);
            buffer.addVertex(matrix, (float) (cx + dx * inner - px), (float) (cy + dy * inner - py), 0).setColor(0.75f, 0.88f, 1f, 0);
            buffer.addVertex(matrix, (float) (cx + dx * outer - px), (float) (cy + dy * outer - py), 0).setColor(0.85f, 0.93f, 1f, alpha);
            buffer.addVertex(matrix, (float) (cx + dx * outer + px), (float) (cy + dy * outer + py), 0).setColor(0.85f, 0.93f, 1f, alpha);
        }
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }
    public static double streakPhase(int i) { return frac(travel * (0.5 + hash(i, 2) * 0.9) + hash(i, 3)); }
    public static float drawnDrive() { return drawnDrive; }
    public static float drawnFlash() { return drawnFlash; }
    private static double frac(double value) { return value - Math.floor(value); }
    private static double hash(int i, int salt) {
        int h = i * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffffffffL) / 4294967295.0;
    }
    private HyperdriveEffects() {}
}
