package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/** Over the last stretch below where a world gives way to space. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class ExitView {
    public static final double STRETCH = 160;
    private static TextureTarget frame;

    public static double share(CelestialBody body, double y) {
        double exit = body == CelestialBodies.VENUS ? Math.min(body.exitAltitude(), VenusDimensionEffects.OWN_SKY_TOP) : body.exitAltitude();
        double entry = exit - 16;
        return VenusDimensionEffects.smooth((y - (entry - STRETCH)) / STRETCH);
    }

    public static double share() {
        var game = Minecraft.getInstance();
        if (game.level == null) return 0;
        var world = CelestialBodies.forSurface(game.level.dimension());
        if (world.isEmpty()) return 0;
        if (ShaderPacks.inUse() && !(world.get() == CelestialBodies.VENUS && PackSkyLayer.edition())) return 0;
        return share(world.get(), game.gameRenderer.getMainCamera().getPosition().y);
    }

    static void overLayer(ClientLevel level, Camera camera, Matrix4f view,
                          Matrix4f projection, float partial, Vec3 packSun) {
        var body = CelestialBodies.VENUS;
        Vec3 eye = camera.getPosition();
        double share = share(body, eye.y);
        if (share <= 0.004) return;
        double time = SpaceClock.drawn(level, partial);
        var scene = PackSky.withSun(new SpaceScene(body.spacePosition(eye, time), null, body.frameAt(eye.x, eye.z, time), time, 0,
                level.getDayTime(), SpaceScene.sunFor(body, eye, time)), packSun);
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (frame == null) frame = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        else if (frame.width != main.width || frame.height != main.height) frame.resize(main.width, main.height, Minecraft.ON_OSX);
        frame.setClearColor(0, 0, 0, 1);
        frame.clear(Minecraft.ON_OSX);
        frame.bindWrite(true);
        boolean layer = SkyBlend.layer;
        try {
            SkyBlend.layer = false;
            RenderSystem.colorMask(true, true, true, false);
            SpaceSkyRenderer.renderScene(scene, partial, view, camera, projection, () -> {});
            RenderSystem.colorMask(true, true, true, true);
            SkyBlend.layer = layer;
            PackSkyLayer.bindLayer();
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.enableBlend();
            SkyBlend.over();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, frame.getColorTextureId());
            RenderSystem.setShaderColor(1, 1, 1, (float) share);
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.addVertex(-1, -1, 0).setUv(0, 0);
            buffer.addVertex(1, -1, 0).setUv(1, 0);
            buffer.addVertex(1, 1, 0).setUv(1, 1);
            buffer.addVertex(-1, 1, 0).setUv(0, 1);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
            coveredLayer = share;
        } finally {
            SkyBlend.layer = layer;
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            PackSkyLayer.bindLayer();
        }
    }

    public static double coveredLayer;

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || ShaderPacks.inUse() || SpaceSunShadows.perspective()) return;
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level == null) return;
        var world = CelestialBodies.forSurface(level.dimension());
        if (world.isEmpty()) return;
        var body = world.get();
        var camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        double share = share(body, eye.y);
        if (share <= 0.004) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = SpaceClock.drawn(level, partial);
        var scene = new SpaceScene(body.spacePosition(eye, time), null, body.frameAt(eye.x, eye.z, time), time, 0, level.getDayTime(),
                SpaceScene.nearSpace(body, eye, SpaceScene.sunFor(body, eye, time), time));
        var main = game.getMainRenderTarget();
        if (frame == null) frame = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        else if (frame.width != main.width || frame.height != main.height) frame.resize(main.width, main.height, Minecraft.ON_OSX);
        frame.setClearColor(0, 0, 0, 1);
        frame.clear(Minecraft.ON_OSX);
        frame.bindWrite(true);
        Matrix4f projection = event.getProjectionMatrix();
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        try {
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.colorMask(true, true, true, false);
            SpaceSkyRenderer.renderScene(scene, partial, event.getModelViewMatrix(), camera, projection, () -> {});
            RenderSystem.colorMask(true, true, true, true);
            main.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            FogRenderer.setupNoFog();
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, frame.getColorTextureId());
            RenderSystem.setShaderColor(1, 1, 1, (float) share);
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.addVertex(-1, -1, 0).setUv(0, 0);
            buffer.addVertex(1, -1, 0).setUv(1, 0);
            buffer.addVertex(1, 1, 0).setUv(1, 1);
            buffer.addVertex(-1, 1, 0).setUv(0, 1);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
            covered = share;
        } finally {
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            main.bindWrite(true);
        }
    }

    public static double covered;

    private ExitView() {}
}
