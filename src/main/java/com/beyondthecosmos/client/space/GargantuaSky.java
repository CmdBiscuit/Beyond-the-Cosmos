package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.StarSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.nio.IntBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/** Gargantua in the sky: the black hole's own shader. */
public final class GargantuaSky {
    private static ShaderInstance shader;
    static void setShader(@Nullable ShaderInstance loaded) { shader = loaded; }
    private static ShaderInstance diskShader;
    static void setDiskShader(@Nullable ShaderInstance loaded) { diskShader = loaded; diskDrawn = false; }
    private static int diskPicture;
    private static boolean diskDrawn;
    private static final int DISK_AROUND = 2048, DISK_ACROSS = 1024;
    private static final float DISK_U0 = (float) Math.log(0.9), DISK_U1 = (float) Math.log(Gargantua.DISK_OUTER / Gargantua.DISK_INNER);
    static boolean diskPictureUsed = true;

    static final Vec3 AXIS_X = new Vec3(1, 0, 0),
            AXIS_Y = new Vec3(0, Math.cos(Gargantua.DISK_TILT), Math.sin(Gargantua.DISK_TILT)),
            AXIS_Z = AXIS_X.cross(AXIS_Y);
    private static final float BRIGHTNESS = 2.7f, EXPOSURE = 1.3f;
    private static final Vector3f GALAXY_POLE = new Vector3f(-0.12f, 0.93f, 0.35f).normalize(),
            GALAXY_CORE = new Vector3f(-0.88f, -0.13f, 0.45f).normalize();
    private static double seconds;
    private static long lastNanos;

    static float daySky;

    static boolean shown(SpaceScene scene) { return scene.system() == StarSystem.GARGANTUA && shader != null; }

    static boolean somethingBehind(SpaceScene scene) {
        Vec3 eye = scene.observerPosition();
        Vec3 hole = CelestialBodies.GARGANTUA.center(scene.gameTime());
        double toHole = eye.distanceTo(hole);
        double reach = Math.asin(Math.min(1, Gargantua.DISK_OUTER * 1.4 * Gargantua.HORIZON / toHole));
        Vec3 way = hole.subtract(eye).normalize();
        for (CelestialBody body : CelestialBodies.VISIBLE) {
            if (body == CelestialBodies.GARGANTUA || !StarSystem.GARGANTUA.has(body)) continue;
            Vec3 at = body.center(scene.gameTime()).subtract(eye);
            double distance = at.length();
            if (distance <= toHole) continue;
            double apart = Math.acos(Math.clamp(at.normalize().dot(way), -1, 1));
            if (apart < reach + Math.asin(Math.min(1, body.halfSize() * 1.8 / distance))) return true;
        }
        return false;
    }

    static void background(SpaceScene scene, Matrix4f view, float stars, boolean alone) {
        if (!shown(scene)) return;
        draw(scene, view, alone ? 0 : 2, stars, true);
    }
    static void body(SpaceScene scene, Matrix4f view, float alpha) {
        if (!shown(scene)) return;
        draw(scene, view, 1, alpha, false);
    }

    private static void draw(SpaceScene scene, Matrix4f view, int pass, float alpha, boolean wholeSky) {
        if (alpha <= 0.004f) return;
        int picture = diskPictureUsed ? diskPicture() : 0;
        double time = scene.gameTime();
        Vec3 offset = CelestialBodies.GARGANTUA.center(time).subtract(scene.observerPosition());
        var frame = new Matrix3f();
        for (int axis = 0; axis < 3; axis++) {
            Vec3 local = new Vec3(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
            Vec3 space = scene.localFrame() == null ? local : scene.localFrame().toSpace(local);
            frame.setColumn(axis, new Vector3f((float) space.dot(AXIS_X), (float) space.dot(AXIS_Y), (float) space.dot(AXIS_Z)));
        }
        frame.mul(new Matrix3f(view).invert());
        Vec3 trueEye = offset.scale(-1 / Gargantua.HORIZON), eye = GargantuaFallView.eye(trueEye);
        shader.safeGetUniform("Static").set(eye == trueEye ? 0f : (float) GargantuaFallView.hovering());
        shader.safeGetUniform("Blue").set(ShaderPacks.inUse() ? (float) GargantuaFallView.blueshift() : 0f);
        shader.safeGetUniform("ViewToHole").set(frame);
        shader.safeGetUniform("CamPos").set((float) eye.dot(AXIS_X), (float) eye.dot(AXIS_Y), (float) eye.dot(AXIS_Z));
        shader.safeGetUniform("Disk").set((float) Gargantua.DISK_INNER, (float) Gargantua.DISK_OUTER, BRIGHTNESS);
        shader.safeGetUniform("Time").set((float) clock());
        shader.safeGetUniform("Cube").set(PlanetShape.round() ? 0f : 1f);
        shader.safeGetUniform("Pass").set((float) pass);
        shader.safeGetUniform("Exposure").set(EXPOSURE);
        shader.safeGetUniform("StarGain").set(SpaceSkyRenderer.starGain());
        shader.safeGetUniform("GalaxyPole").set(GALAXY_POLE.x, GALAXY_POLE.y, GALAXY_POLE.z);
        shader.safeGetUniform("GalaxyCore").set(GALAXY_CORE.x, GALAXY_CORE.y, GALAXY_CORE.z);
        shader.safeGetUniform("DiskPicture").set(picture != 0 ? 1f : 0f);
        shader.safeGetUniform("DiskU").set(DISK_U0, DISK_U1);
        int texture0 = RenderSystem.getShaderTexture(0);
        if (picture != 0) RenderSystem.setShaderTexture(0, picture);
        RenderSystem.setShaderColor(1, 1, 1, alpha);
        RenderSystem.disableCull();
        if (pass == 1 || alpha < 1) {
            RenderSystem.enableBlend();
            if (SkyBlend.layer) RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            else if (pass == 1) RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            else SkyBlend.over();
        } else {
            RenderSystem.disableBlend();
        }
        RenderSystem.setShader(() -> shader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        double distance = Math.max(1, offset.length());
        double reach = wholeSky ? 1 : Math.min(1, Gargantua.DISK_OUTER * 1.6 * Gargantua.HORIZON / distance);
        Vec3 center = scene.directionToLocal(offset).scale(100 / distance);
        RoundPlanets.cover(center, reach * center.length(), point -> buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z));
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.setShaderTexture(0, texture0);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private static int diskPicture() {
        if (diskDrawn) return diskPicture;
        diskDrawn = true;
        if (diskShader == null) return 0;
        if (diskPicture == 0) {
            int bound = GlStateManager._getInteger(GL11.GL_TEXTURE_BINDING_2D);
            diskPicture = GlStateManager._genTexture();
            GlStateManager._bindTexture(diskPicture);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RG32F, DISK_AROUND, DISK_ACROSS, 0, GL30.GL_RG, GL11.GL_FLOAT, (IntBuffer) null);
            GlStateManager._bindTexture(bound);
        }
        int drawing = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), reading = GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        int framebuffer = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, diskPicture, 0);
        boolean complete = GlStateManager.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        if (scissor) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        if (complete) {
            GlStateManager._viewport(0, 0, DISK_AROUND, DISK_ACROSS);
            RenderSystem.disableBlend();
            Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
            VertexSorting oldSorting = RenderSystem.getVertexSorting();
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
            var modelView = RenderSystem.getModelViewStack();
            modelView.pushMatrix();
            modelView.identity();
            RenderSystem.applyModelViewMatrix();
            diskShader.safeGetUniform("BakeSize").set((float) DISK_AROUND, (float) DISK_ACROSS);
            diskShader.safeGetUniform("DiskU").set(DISK_U0, DISK_U1);
            RenderSystem.setShader(() -> diskShader);
            BufferBuilder square = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            square.addVertex(-1, -1, 0);
            square.addVertex(1, -1, 0);
            square.addVertex(1, 1, 0);
            square.addVertex(-1, 1, 0);
            BufferUploader.drawWithShader(square.buildOrThrow());
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
        }
        if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, reading);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawing);
        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GlStateManager._glDeleteFramebuffers(framebuffer);
        if (!complete) {
            BeyondTheCosmos.LOGGER.warn("Gargantua's disk picture could not be drawn: its noise is worked out where the disk is drawn");
            GlStateManager._deleteTexture(diskPicture);
            diskPicture = 0;
        }
        return diskPicture;
    }

    private static double clock() {
        long now = System.nanoTime();
        if (lastNanos != 0 && !Minecraft.getInstance().isPaused())
            seconds = (seconds + Math.clamp((now - lastNanos) / 1.0e9, 0, 0.25) * GargantuaFallView.timeRate()) % 4800;
        lastNanos = now;
        return seconds;
    }

    private GargantuaSky() {}
}
