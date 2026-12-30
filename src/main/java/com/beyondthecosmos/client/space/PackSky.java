package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.GiantWorld;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** This mod's own sky over a shader pack, on Earth and on Mars. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class PackSky {
    private static final ResourceLocation SUN = ResourceLocation.withDefaultNamespace("textures/environment/sun.png");
    private static final ResourceLocation MOON = ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png");
    private static boolean hidden;
    private static int drawn;

    public static boolean active(ClientLevel level) {
        return ShaderPacks.inUse() && (level.dimension().equals(Level.OVERWORLD) || level.dimension().equals(CelestialBodies.MARS_DIMENSION)
                || level.dimension().equals(CelestialBodies.VENUS_DIMENSION) || GiantWorld.is(level.dimension()));
    }
    public static boolean packSunHidden() { return hidden; }
    public static int sunsDrawn() { return drawn; }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void beforeFrame(RenderFrameEvent.Pre event) {
        var level = Minecraft.getInstance().level;
        boolean hide = level != null && active(level);
        if (hide == hidden) return;
        hidden = hide;
        var textures = Minecraft.getInstance().getTextureManager();
        if (hide) {
            textures.register(SUN, new DynamicTexture(new NativeImage(1, 1, true)));
            textures.register(MOON, new DynamicTexture(new NativeImage(4, 2, true)));
        } else {
            textures.release(SUN);
            textures.release(MOON);
        }
    }

    @SubscribeEvent
    public static void afterLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var game = Minecraft.getInstance();
        ClientLevel level = game.level;
        if (level == null || !active(level) || PackSkyLayer.layered()) return;
        Camera camera = event.getCamera();
        if (!skyShows(camera)) return;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4f view = event.getModelViewMatrix(), projection = event.getProjectionMatrix();
        game.getMainRenderTarget().bindWrite(false);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        GL11.glDepthRange(1, 1);
        try {
            drawSky(level, camera, view, projection, partialTick, false);
            drawn++;
        } finally {
            GL11.glDepthRange(0, 1);
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            RenderSystem.depthMask(true);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
        }
    }

    static boolean skyShows(Camera camera) {
        boolean blind = camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS));
        return camera.getFluidInCamera() == FogType.NONE && !blind;
    }

    static void drawSky(ClientLevel level, Camera camera, Matrix4f view, Matrix4f projection, float partialTick, boolean layer) {
        Vec3 sun = packSun(level, partialTick);
        var world = level.dimension();
        if (world.equals(Level.OVERWORLD)) earth(level, camera, view, projection, partialTick, sun, layer);
        else if (world.equals(CelestialBodies.MARS_DIMENSION)) mars(level, camera, view, projection, partialTick, sun, !layer, layer);
        else if (world.equals(CelestialBodies.VENUS_DIMENSION)) venus(level, camera, view, projection, partialTick, sun, !layer);
        else if (GiantWorld.is(world)) jupiter(level, camera, view, projection, partialTick, sun, !layer);
        else if (layer && CelestialBodies.isCosmos(world))
            SpaceSkyRenderer.renderScene(withSun(SpaceScene.from(level, camera, partialTick), sun), partialTick, view, camera, projection, () -> {},
                    SpaceSkyRenderer.daylightStars(level, partialTick));
    }

    private static void earth(ClientLevel level, Camera camera, Matrix4f view, Matrix4f projection, float partialTick, Vec3 sun, boolean glow) {
        double ascent = EarthSkyRenderer.ascent(camera.getPosition().y);
        SpaceScene scene = withSun(SpaceScene.earthSky(level, camera, partialTick, 1 - ascent), sun);
        float clear = 1 - level.getRainLevel(partialTick);
        float low = (float) ((1 - Math.clamp(sun.y / 0.25, 0, 1)) * scene.haze());
        SpaceSkyRenderer.renderSun(scene, view, (float) (clear * scene.transmittance(sun)), 1, 1 - 0.28f * low, 1 - 0.5f * low, glow);
        double daylight = Math.clamp(Math.cos(level.getTimeOfDay(partialTick) * 2 * Math.PI) * 2 + 0.5, 0, 1);
        double moon = clear * lerp(lerp(0.5, 1, 1 - daylight), 1, ascent);
        SpaceSkyRenderer.renderBodies(scene, camera, partialTick, view, projection, (float) moon, true);
        AuroraRenderer.renderEarth(level, camera, view, partialTick);
    }

    private static void mars(ClientLevel level, Camera camera, Matrix4f view, Matrix4f projection, float partialTick, Vec3 sun, boolean tint, boolean glow) {
        if (tint) tintMarsSky(Minecraft.getInstance(), level, partialTick);
        SpaceScene scene = withSun(SpaceScene.from(level, camera, partialTick), sun);
        float day = MarsDimensionEffects.daylight(level, partialTick), dusk = MarsDimensionEffects.twilight(level, partialTick);
        float clear = 1 - MarsDimensionEffects.storm(level, partialTick);
        SpaceSkyRenderer.renderSun(scene, view, 0.12f + 0.88f * clear, 1 - 0.35f * dusk * clear,
                1 - 0.15f * dusk * clear - 0.35f * (1 - clear), 1 - 0.55f * (1 - clear), glow);
        SpaceSkyRenderer.renderBodies(scene, camera, partialTick, view, projection, Math.clamp(1 - day * 0.8f, 0.15f, 1) * clear, true);
        AuroraRenderer.renderMars(level, view, partialTick);
    }

    private static void venus(ClientLevel level, Camera camera, Matrix4f view, Matrix4f projection, float partialTick, Vec3 sun, boolean tint) {
        if (tint) tintSky(Minecraft.getInstance(), VenusDimensionEffects.skyColour(level, partialTick, camera.getPosition().y), 1);
        VenusDimensionEffects.drawSky(level, camera, view, projection, partialTick, withSun(SpaceScene.from(level, camera, partialTick), sun));
        if (!tint) ExitView.overLayer(level, camera, view, projection, partialTick, sun);
    }

    private static void jupiter(ClientLevel level, Camera camera, Matrix4f view, Matrix4f projection, float partialTick, Vec3 sun, boolean tint) {
        if (tint) tintSky(Minecraft.getInstance(), JupiterDimensionEffects.skyColour(level, partialTick, camera.getPosition().y), 1);
        JupiterDimensionEffects.drawSky(level, camera, view, projection, partialTick, withSun(SpaceScene.from(level, camera, partialTick), sun));
    }

    private static ShaderInstance marsTint;
    static void setMarsTintShader(ShaderInstance loaded) { marsTint = loaded; }
    private static TextureTarget sceneCopy;
    private static int tinted;
    public static int marsSkiesTinted() { return tinted; }

    private static void tintMarsSky(Minecraft game, ClientLevel level, float partialTick) {
        tintSky(game, MarsDimensionEffects.dust(level, partialTick), 1 - 0.4f * MarsDimensionEffects.storm(level, partialTick));
    }
    private static void tintSky(Minecraft game, float[] dust, float dim) {
        if (marsTint == null) return;
        float brightness = 0.299f * dust[0] + 0.587f * dust[1] + 0.114f * dust[2];
        if (brightness < 0.02f) return;
        var main = game.getMainRenderTarget();
        if (sceneCopy == null) sceneCopy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (sceneCopy.width != main.width || sceneCopy.height != main.height) sceneCopy.resize(main.width, main.height, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sceneCopy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, sceneCopy.width, sceneCopy.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(false);
        marsTint.setSampler("Scene", sceneCopy.getColorTextureId());
        marsTint.safeGetUniform("TargetSize").set((float) main.width, (float) main.height);
        marsTint.safeGetUniform("Tint").set(dust[0] / brightness * dim, dust[1] / brightness * dim, dust[2] / brightness * dim);
        marsTint.safeGetUniform("Strength").set(0.8f);
        RenderSystem.setShader(() -> marsTint);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION);
        buffer.addVertex(-1, -1, 0);
        buffer.addVertex(1, -1, 0);
        buffer.addVertex(1, 1, 0);
        buffer.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();
        tinted++;
    }

    static Vec3 packSun(ClientLevel level, float partialTick) { return packSun(level.getTimeOfDay(partialTick)); }
    public static Vec3 packSun(float timeOfDay) {
        double turn = timeOfDay * 2 * Math.PI, tilt = Math.toRadians(ShaderPacks.sunPathRotation());
        return new Vec3(-Math.sin(turn), Math.cos(turn) * Math.cos(tilt), -Math.cos(turn) * Math.sin(tilt));
    }

    static SpaceScene withSun(SpaceScene scene, Vec3 localSun) {
        var frame = scene.localFrame();
        double distance = scene.sunPosition().distanceTo(scene.observerPosition());
        Vec3 sun = scene.observerPosition().add((frame == null ? localSun : frame.toSpace(localSun)).scale(distance));
        return new SpaceScene(scene.observerPosition(), scene.surfaceBody(), frame, scene.gameTime(), scene.haze(), scene.dayTime(), sun);
    }

    private static double lerp(double from, double to, double amount) { return from + (to - from) * amount; }
    private PackSky() {}
}
