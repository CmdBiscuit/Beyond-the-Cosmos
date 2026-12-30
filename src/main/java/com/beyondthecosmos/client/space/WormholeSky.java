package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.StarSystem;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** The wormhole's mouths in the sky. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class WormholeSky {
    private static ShaderInstance shader;
    static void setShader(@Nullable ShaderInstance loaded) { shader = loaded; }
    private static final double RING = 1.55;
    private static final double FAR_SIDE_WITHIN = 40_000_000 * CelestialBody.KSP_SCALE;
    private static final double FINE_WITHIN = 600_000 * CelestialBody.KSP_SCALE;
    private static final int SMALL = 512, LARGE = 1024;
    private static final TextureTarget[] FACES = new TextureTarget[6];
    private static TextureTarget behind;
    @Nullable private static CelestialBody facesFor;
    private static int facesDrawn, nextFace;
    private static boolean drawingFaces;
    private static final Vec3[][] FACE_AXES = {
        {new Vec3(1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 1, 0)}, {new Vec3(-1, 0, 0), new Vec3(0, 0, -1), new Vec3(0, 1, 0)},
        {new Vec3(0, 1, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1)}, {new Vec3(0, -1, 0), new Vec3(1, 0, 0), new Vec3(0, 0, -1)},
        {new Vec3(0, 0, 1), new Vec3(-1, 0, 0), new Vec3(0, 1, 0)}, {new Vec3(0, 0, -1), new Vec3(1, 0, 0), new Vec3(0, 1, 0)}};

    static CelestialBody other(CelestialBody mouth) { return mouth == CelestialBodies.WORMHOLE ? CelestialBodies.FAR_WORMHOLE : CelestialBodies.WORMHOLE; }
    static int face(int i) { return facesDrawn >= 6 && FACES[i] != null ? FACES[i].getColorTextureId() : 0; }
    public static void dumpFaces(Path dir, String prefix) {
        String[] tags = {"px", "nx", "py", "ny", "pz", "nz"};
        for (int i = 0; i < 6; i++) {
            if (FACES[i] == null) continue;
            try (var image = new NativeImage(FACES[i].width, FACES[i].height, false)) {
                RenderSystem.bindTexture(FACES[i].getColorTextureId());
                image.downloadTexture(0, false);
                image.flipY();
                image.writeToFile(dir.resolve(prefix + "_" + tags[i] + ".png"));
            } catch (IOException failed) {
                BeyondTheCosmos.LOGGER.warn("The wormhole's far side could not be written out", failed);
            }
        }
        BeyondTheCosmos.LOGGER.info("Wormhole: the far side's six pictures written out as {}_*.png ({} drawn for {})", prefix, facesDrawn, facesFor == null ? "none" : facesFor.id());
    }

    @SubscribeEvent
    static void beforeFrame(RenderFrameEvent.Pre event) {
        var game = Minecraft.getInstance();
        if (shader == null || game.level == null || !game.level.dimension().equals(CelestialBodies.SPACE)) return;
        if (game.getSingleplayerServer() != null && !game.getSingleplayerServer().isRunning()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = game.level.getGameTime() + (double) partial;
        Vec3 eye = SpaceFrame.toTrue(game.gameRenderer.getMainCamera().getPosition(), time);
        boolean riding = ThroatRide.riding();
        CelestialBody mouth = riding ? ThroatRide.outOf() : StarSystem.of(eye) == StarSystem.GARGANTUA ? CelestialBodies.FAR_WORMHOLE : CelestialBodies.WORMHOLE;
        double distance = riding ? 0 : eye.distanceTo(mouth.center(time));
        if (distance > FAR_SIDE_WITHIN) return;
        int size = distance < FINE_WITHIN ? LARGE : SMALL;
        if (mouth != facesFor || FACES[0] == null || FACES[0].width != size) { facesFor = mouth; facesDrawn = 0; }
        int count = facesDrawn < 6 ? 6 : 1;
        for (int i = 0; i < count; i++) {
            drawFace(nextFace, other(mouth).center(time), time, partial, size);
            nextFace = (nextFace + 1) % 6;
            facesDrawn++;
        }
    }

    private static void drawFace(int face, Vec3 from, double time, float partial, int size) {
        if (FACES[face] == null) FACES[face] = new TextureTarget(size, size, false, Minecraft.ON_OSX);
        else if (FACES[face].width != size) FACES[face].resize(size, size, Minecraft.ON_OSX);
        RenderTarget target = FACES[face];
        target.setClearColor(0, 0, 0, 1);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        Vec3 forward = FACE_AXES[face][0], right = FACE_AXES[face][1], up = FACE_AXES[face][2];
        var view = new Matrix4f().set3x3(new Matrix3f(
                (float) right.x, (float) up.x, (float) -forward.x,
                (float) right.y, (float) up.y, (float) -forward.y,
                (float) right.z, (float) up.z, (float) -forward.z));
        var projection = new Matrix4f().setPerspective((float) (Math.PI / 2), 1, 0.05f, 1000);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        drawingFaces = true;
        try {
            SpaceSkyRenderer.renderFrom(from, time, partial, view, projection);
        } catch (RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The wormhole's far side could not be drawn", failed);
        } finally {
            drawingFaces = false;
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    static void draw(CelestialBody mouth, SpaceScene scene, Matrix4f view, float alpha) {
        if (shader == null || drawingFaces || alpha <= 0.004f) return;
        double time = scene.gameTime();
        Vec3 offset = mouth.center(time).subtract(scene.observerPosition());
        double distance = offset.length();
        if (distance <= Gargantua.MOUTH_RADIUS) return;
        double bent = Gargantua.MOUTH_RADIUS * RING * (PlanetShape.round() ? 1 : Math.sqrt(3));
        if (bent / distance * RenderSystem.getProjectionMatrix().m11() * Minecraft.getInstance().getMainRenderTarget().height < 1) return;
        double scale = 100 / distance;
        Vec3 center = scene.directionToLocal(offset).scale(scale);
        var turn = new Matrix3f(view);
        var viewCenter = turn.transform(new Vector3f((float) center.x, (float) center.y, (float) center.z));
        var toSpace = new Matrix3f();
        for (int axis = 0; axis < 3; axis++) {
            Vec3 local = new Vec3(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
            Vec3 space = scene.localFrame() == null ? local : scene.localFrame().toSpace(local);
            toSpace.setColumn(axis, new Vector3f((float) space.x, (float) space.y, (float) space.z));
        }
        toSpace.mul(new Matrix3f(view).invert());
        Vec3 light = scene.directionToLocal(scene.sunDirection());
        var viewLight = turn.transform(new Vector3f((float) light.x, (float) light.y, (float) light.z)).normalize();
        boolean ready = facesFor == mouth && facesDrawn >= 6;
        copyBehind();
        shader.safeGetUniform("MouthCenter").set(viewCenter.x, viewCenter.y, viewCenter.z);
        shader.safeGetUniform("MouthRadius").set((float) (Gargantua.MOUTH_RADIUS * scale));
        shader.safeGetUniform("MouthFrame").set(toSpace);
        shader.safeGetUniform("ViewToFar").set(toSpace);
        shader.safeGetUniform("LightDir").set(viewLight.x, viewLight.y, viewLight.z);
        shader.safeGetUniform("Cube").set(PlanetShape.round() ? 0f : 1f);
        shader.safeGetUniform("Behind").set(behind != null ? 1f : 0f);
        int[] were = new int[7];
        for (int i = 0; i < 7; i++) were[i] = RenderSystem.getShaderTexture(i);
        for (int i = 0; i < 6; i++) RenderSystem.setShaderTexture(i, ready ? FACES[i].getColorTextureId() : 0);
        if (behind != null) RenderSystem.setShaderTexture(6, behind.getColorTextureId());
        RenderSystem.setShaderColor(1, 1, 1, alpha);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> shader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        RoundPlanets.cover(center, Gargantua.MOUTH_RADIUS * RING * (PlanetShape.round() ? 1 : Math.sqrt(3)) * scale,
                point -> buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z));
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        for (int i = 0; i < 7; i++) RenderSystem.setShaderTexture(i, were[i]);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private static void copyBehind() {
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (behind == null) behind = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (behind.width != main.width || behind.height != main.height) behind.resize(main.width, main.height, Minecraft.ON_OSX);
        int drawing = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, drawing);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, behind.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, behind.width, behind.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, drawing);
    }

    private WormholeSky() {}
}
