package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPackOverlay;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.world.PantagruelWaves;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/** Pantagruel's waves as a player sees them. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class PantagruelWaveRenderer {
    private static final double FADE = 4_500, REACH = 6_000;
    private static final double WARN = 1_600;
    private static final double SEA_TOP = PantagruelWaves.SEA - 1.0 / 9;
    private static final double MIN_RISE = 0.5;
    private static final float[] WATER = {0x3E / 255f, 0x6E / 255f, 0x6A / 255f};
    private static final ResourceLocation UNDERWATER = ResourceLocation.withDefaultNamespace("textures/misc/underwater.png");
    private static ShaderInstance shader;
    private static int roared = Integer.MIN_VALUE, crashed = Integer.MIN_VALUE;
    private static boolean murky;
    private static float murk, murkBefore;
    private static Hum hum;
    public static int drawn;
    public static boolean hidden, sprayShown = true, flat;
    public record Frame(Vec3 eye, double time, Matrix4f inverse, int width, int height, boolean within, int waves) {}
    public static volatile Frame lastFrame;

    public static void setShader(ShaderInstance loaded) { shader = loaded; }
    public static boolean underwater() { return murky; }

    public static boolean inWave(Vec3 eye, double time) {
        double h = PantagruelWaves.nearest(eye.x, eye.z, time).height();
        return h > MIN_RISE && eye.y < SEA_TOP + h;
    }

    @SubscribeEvent
    static void render(RenderLevelStageEvent event) {
        var game = Minecraft.getInstance();
        if (shader == null || hidden || game.level == null || !game.level.dimension().equals(CelestialBodies.PANTAGRUEL_DIMENSION)) return;
        boolean pack = ShaderPacks.inUse();
        var stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            if (!pack) {
                solidDepth = SceneDepth.copy(game);
                game.getMainRenderTarget().bindWrite(false);
                draw(event, false, false);
            }
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            if (pack) ShaderPackOverlay.rememberFog();
            else draw(event, true, false);
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            if (pack) ShaderPackOverlay.draw(event, () -> {
                draw(event, false, true);
                draw(event, true, true);
            });
            solidDepth = -1;
        }
    }
    private static int solidDepth = -1;

    private static void draw(RenderLevelStageEvent event, boolean within, boolean pack) {
        var game = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = game.level.getGameTime() + (double) partial;
        Vec3 eye = event.getCamera().getPosition();
        if (inWave(eye, time) != within) return;
        var near = PantagruelWaves.nearest(eye.x, eye.z, time);
        if (!within && Math.abs(near.ahead()) > REACH + 4.2 * PantagruelWaves.BEHIND
                && Math.abs(PantagruelWaves.aheadOf(near.index() + 1, eye.x, time)) > REACH + 4.2 * PantagruelWaves.BEHIND
                && Math.abs(PantagruelWaves.aheadOf(near.index() - 1, eye.x, time)) > REACH + 4.2 * PantagruelWaves.BEHIND) return;
        var effects = GargantuaWorldEffects.of(game.level.dimension());
        float daylight = effects == null ? 1 : effects.daylight(game.level, partial);
        float[] sky = effects == null ? RenderSystem.getShaderFogColor() : effects.skyColour(game.level, partial, eye.y);
        var scene = SpaceScene.from(game.level, event.getCamera(), partial);
        Vec3 sun = scene.directionToLocal(scene.sunDirection()).normalize();
        float direct = daylight * (float) smooth((sun.y + 0.12) / 0.3);
        var target = game.getMainRenderTarget();
        var inverse = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).invert();
        RenderSystem.setShader(() -> shader);
        if (pack || solidDepth < 0) shader.setSampler("DepthSampler", SceneDepth.copy(game));
        else {
            shader.setSampler("DepthSampler", solidDepth);
            SceneDepth.bindDrawn(game);
        }
        if (!within) target.bindWrite(false);
        shader.safeGetUniform("InvViewProj").set(inverse);
        shader.safeGetUniform("TargetSize").set((float) target.width, (float) target.height);
        shader.safeGetUniform("Widths").set((float) PantagruelWaves.AHEAD, (float) PantagruelWaves.BEHIND);
        shader.safeGetUniform("Seconds").set((float) (time / 20.0 % 3_600.0));
        shader.safeGetUniform("EyeZ").set((float) (eye.z - 8_192.0 * Math.floor(eye.z / 8_192.0)));
        shader.safeGetUniform("Underwater").set(within ? 1f : 0f);
        shader.safeGetUniform("Spray").set(sprayShown ? 1f : 0f);
        shader.safeGetUniform("Flat").set(flat ? 1f : 0f);
        shader.safeGetUniform("LightDir").set((float) sun.x, (float) sun.y, (float) sun.z);
        shader.safeGetUniform("LightColour").set(direct, 0.94f * direct, 0.84f * direct);
        shader.safeGetUniform("SkyColour").set(sky[0], sky[1], sky[2]);
        shader.safeGetUniform("Water").set(WATER[0], WATER[1], WATER[2]);
        shader.safeGetUniform("Ambient").set(daylight);
        shader.safeGetUniform("Reach").set((float) FADE, (float) REACH);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(!pack && (!within || Minecraft.useShaderTransparency()));
        RenderSystem.disableCull();
        int waves = 0;
        try {
            for (int k = -1; k <= 1; k++) {
                if (within && k != 0) continue;
                int n = near.index() + k;
                double ahead = PantagruelWaves.aheadOf(n, eye.x, time);
                if (!within && Math.abs(ahead) > REACH + 4.2 * PantagruelWaves.BEHIND) continue;
                shader.safeGetUniform("Wave").set((float) ahead, (float) (SEA_TOP - eye.y), (float) PantagruelWaves.heightAt(n, 0));
                var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
                buffer.addVertex(-1, -1, 0);
                buffer.addVertex(1, -1, 0);
                buffer.addVertex(1, 1, 0);
                buffer.addVertex(-1, 1, 0);
                BufferUploader.drawWithShader(buffer.buildOrThrow());
                waves++;
            }
        } finally {
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
        drawn += waves;
        lastFrame = new Frame(eye, time, inverse, target.width, target.height, within, waves);
    }
    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        murkBefore = murk;
        if (game.level == null || game.player == null || !game.level.dimension().equals(CelestialBodies.PANTAGRUEL_DIMENSION)) {
            murky = false;
            murk = murkBefore = 0;
            return;
        }
        double time = game.level.getGameTime();
        Vec3 at = game.player.position();
        var near = PantagruelWaves.nearest(at.x, at.z, time);
        int n = near.ahead() > 0 ? near.index() : near.index() + 1;
        double ahead = PantagruelWaves.aheadOf(n, at.x, time);
        boolean caught = PantagruelWaves.holding(at, time) != null;
        if (caught && game.level.getGameTime() % 20 == 0 && !game.player.isCreative() && !game.player.isSpectator())
            game.player.displayClientMessage(Component.translatable("hud.beyondthecosmos.wave.caught"), true);
        else if (!caught && ahead > 0 && ahead < WARN && game.level.getGameTime() % 20 == 0)
            game.player.displayClientMessage(Component.translatable("hud.beyondthecosmos.wave.coming", String.format(Locale.ROOT, "%,.0f", ahead),
                    String.format(Locale.ROOT, "%.0f", ahead / PantagruelWaves.SPEED)), true);
        if (ahead > 0 && ahead < 500 && roared != n) {
            roared = n;
            game.level.playLocalSound(at.x + ahead * 0.3, at.y + 40, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.WEATHER, 6, 0.35f, false);
        }
        if (Math.abs(near.ahead()) < 25 && crashed != near.index() && near.height() + PantagruelWaves.SEA > at.y - 10) {
            crashed = near.index();
            game.level.playLocalSound(at.x, at.y, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.WEATHER, 8, 0.5f, false);
            game.level.playLocalSound(at.x, at.y, at.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.WEATHER, 6, 0.6f, false);
        }
        Vec3 eye = game.gameRenderer.getMainCamera().getPosition();
        boolean in = !hidden && inWave(eye, time);
        if (in && !murky) {
            game.level.playLocalSound(eye.x, eye.y, eye.z, SoundEvents.AMBIENT_UNDERWATER_ENTER, SoundSource.AMBIENT, 1, 1, false);
            if (hum == null || hum.isStopped()) {
                hum = new Hum();
                game.getSoundManager().play(hum);
            }
        } else if (!in && murky) {
            game.level.playLocalSound(eye.x, eye.y, eye.z, SoundEvents.AMBIENT_UNDERWATER_EXIT, SoundSource.AMBIENT, 1, 1, false);
        }
        if (in && game.level.random.nextFloat() < 0.01f)
            game.getSoundManager().play(SimpleSoundInstance.forAmbientAddition(SoundEvents.AMBIENT_UNDERWATER_LOOP_ADDITIONS));
        murky = in;
        murk = in ? Math.min(1, murk + 0.25f) : Math.max(0, murk - 0.25f);
    }

    @SubscribeEvent
    static void fov(ViewportEvent.ComputeFov event) {
        float shown = Mth.lerp((float) event.getPartialTick(), murkBefore, murk);
        if (shown <= 0) return;
        double scale = Minecraft.getInstance().options.fovEffectScale().get();
        event.setFOV(event.getFOV() * Mth.lerp(shown * scale, 1.0, 0.85714287));
    }

    public static void overlay(GuiGraphics graphics, DeltaTracker delta) {
        var game = Minecraft.getInstance();
        float shown = Mth.lerp(delta.getGameTimeDeltaPartialTick(false), murkBefore, murk);
        if (shown <= 0 || hidden || game.player == null || game.level == null || !game.options.getCameraType().isFirstPerson()) return;
        graphics.flush();
        BlockPos eye = BlockPos.containing(game.player.getX(), game.player.getEyeY(), game.player.getZ());
        float brightness = LightTexture.getBrightness(game.level.dimensionType(), game.level.getMaxLocalRawBrightness(eye));
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, UNDERWATER);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(brightness, brightness, brightness, 0.1f * shown);
        float u = -game.player.getYRot() / 64f, v = game.player.getXRot() / 64f;
        float w = graphics.guiWidth(), h = graphics.guiHeight();
        Matrix4f pose = graphics.pose().last().pose();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(pose, 0, h, 0).setUv(4 + u, 4 + v);
        buffer.addVertex(pose, w, h, 0).setUv(u, 4 + v);
        buffer.addVertex(pose, w, 0, 0).setUv(u, v);
        buffer.addVertex(pose, 0, 0, 0).setUv(4 + u, v);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    private static final class Hum extends AbstractTickableSoundInstance {
        private int fade;

        Hum() {
            super(SoundEvents.AMBIENT_UNDERWATER_LOOP, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 1;
            relative = true;
        }

        @Override public void tick() {
            var game = Minecraft.getInstance();
            if (fade < 0 || game.level == null || !game.level.dimension().equals(CelestialBodies.PANTAGRUEL_DIMENSION)) {
                stop();
                return;
            }
            fade = murky ? Math.min(40, fade + 1) : fade - 2;
            volume = Math.max(0, Math.min(1, fade / 40f));
        }
    }

    private PantagruelWaveRenderer() {}
}
