package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.map.ManeuverNodes;
import com.beyondthecosmos.client.rocketry.NavTarget;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.PlanetShape;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Down the wormhole's throat. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class ThroatRide {
    public static final double SECONDS = 10;
    private static final double TURN_FROM = 1.0, TURNED = 8.5;
    private static final double HOLD = 6.5;
    private static final double MOST_WAIT = 25;
    private static ShaderInstance shader;
    static void setShader(@Nullable ShaderInstance loaded) { shader = loaded; }
    private static long began;
    private static boolean intoNear;
    private static long acrossAt;
    private static float fromYaw, fromPitch;
    @Nullable private static TextureTarget screen;
    @Nullable private static Matrix4f projection;
    public static volatile int rides;

    public static void went(boolean intoNear, boolean moved) {
        long now = System.nanoTime();
        if (riding() && acrossAt == 0 && ThroatRide.intoNear == intoNear) {
            if (moved) {
                acrossAt = now;
                BeyondTheCosmos.LOGGER.info("Wormhole: across, {} s down the throat", String.format(Locale.ROOT, "%.1f", (now - began) / 1.0e9));
            }
            return;
        }
        var game = Minecraft.getInstance();
        began = now;
        acrossAt = moved ? now : 0;
        ThroatRide.intoNear = intoNear;
        rides++;
        if (game.player != null) { fromYaw = game.player.getYRot(); fromPitch = game.player.getXRot(); }
        ManeuverNodes.clear();
        var target = NavTarget.get();
        if (target != null && CelestialBodies.wormhole(target)) NavTarget.set(null);
        BeyondTheCosmos.LOGGER.info("Wormhole: down the throat, out by {}{}", intoNear ? "Gargantua" : "Saturn", moved ? " (begun once across)" : "");
    }
    public static boolean riding() { return began != 0 && seconds() < SECONDS && !waitedTooLong(); }
    static CelestialBody outOf() { return intoNear ? CelestialBodies.FAR_WORMHOLE : CelestialBodies.WORMHOLE; }
    private static double real() { return (System.nanoTime() - began) / 1.0e9; }
    private static double seconds() {
        if (acrossAt == 0) return Math.min(real(), HOLD);
        return real() - Math.max(0, (acrossAt - began) / 1.0e9 - HOLD);
    }
    private static boolean waitedTooLong() { return acrossAt == 0 && real() > MOST_WAIT; }

    @SubscribeEvent
    static void beforeFrame(RenderFrameEvent.Pre event) {
        if (began == 0) return;
        var game = Minecraft.getInstance();
        double t = seconds();
        if (waitedTooLong()) BeyondTheCosmos.LOGGER.warn("Wormhole: no word of the move across in {} s: the ride ended", MOST_WAIT);
        if (t >= SECONDS || waitedTooLong()) { began = 0; return; }
        if (game.player == null || game.level == null || !game.level.dimension().equals(CelestialBodies.SPACE)) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = game.level.getGameTime() + (double) partial;
        Vec3 from = outOf().center(time);
        Vec3 there = intoNear ? Gargantua.ORIGIN : CelestialBodies.SATURN.center(time);
        Vec3 toward = there.subtract(from).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-toward.x, toward.z)), pitch = (float) Math.toDegrees(-Math.asin(Math.clamp(toward.y, -1, 1)));
        double k = Math.clamp((t - TURN_FROM) / (TURNED - TURN_FROM), 0, 1);
        k = k * k * (3 - 2 * k);
        float y = fromYaw + (float) (Mth.wrapDegrees(yaw - fromYaw) * k), x = Mth.lerp((float) k, fromPitch, pitch);
        game.player.setYRot(y);
        game.player.setXRot(x);
        game.player.yRotO = y;
        game.player.xRotO = x;
        game.player.setYHeadRot(y);
        game.player.yHeadRotO = y;
    }

    @SubscribeEvent
    static void afterLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && began != 0) projection = new Matrix4f(event.getProjectionMatrix());
    }

    @SubscribeEvent
    static void overWorld(RenderGuiEvent.Pre event) {
        if (began == 0) return;
        double t = seconds();
        if (t >= SECONDS) return;
        var game = Minecraft.getInstance();
        int width = game.getWindow().getGuiScaledWidth(), height = game.getWindow().getGuiScaledHeight();
        if (shader == null || projection == null) {
            int alpha = (int) (255 * Math.exp(-t * 1.5));
            if (alpha > 2) event.getGuiGraphics().fill(0, 0, width, height, (alpha << 24) | 0xDDE8FF);
            return;
        }
        copyScreen();
        float tanX = 1 / projection.m00(), tanY = 1 / projection.m11();
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        int[] were = new int[7];
        for (int i = 0; i < 7; i++) were[i] = RenderSystem.getShaderTexture(i);
        try {
            var camera = game.gameRenderer.getMainCamera();
            shader.safeGetUniform("ViewToFar").set(new Matrix3f().set(camera.rotation()));
            shader.safeGetUniform("Time").set((float) real());
            shader.safeGetUniform("Progress").set((float) (t / SECONDS));
            shader.safeGetUniform("Across").set(acrossAt == 0 ? 0f : (float) Math.min(1, (System.nanoTime() - acrossAt) / 0.3e9));
            shader.safeGetUniform("Cube").set(PlanetShape.round() ? 0f : 1f);
            for (int i = 0; i < 6; i++) RenderSystem.setShaderTexture(i, WormholeSky.face(i));
            RenderSystem.setShaderTexture(6, screen.getColorTextureId());
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShader(() -> shader);
            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            float x = tanX * 50, y = tanY * 50;
            buffer.addVertex(-x, -y, -50);
            buffer.addVertex(x, -y, -50);
            buffer.addVertex(x, y, -50);
            buffer.addVertex(-x, y, -50);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            for (int i = 0; i < 7; i++) RenderSystem.setShaderTexture(i, were[i]);
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static void copyScreen() {
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (screen == null) screen = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (screen.width != main.width || screen.height != main.height) screen.resize(main.width, main.height, Minecraft.ON_OSX);
        int drawing = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, screen.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, screen.width, screen.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, drawing);
    }

    @SubscribeEvent static void leftGame(ClientPlayerNetworkEvent.LoggingOut event) { began = 0; }

    private ThroatRide() {}
}
