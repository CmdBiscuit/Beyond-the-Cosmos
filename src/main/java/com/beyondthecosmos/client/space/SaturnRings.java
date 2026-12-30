package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.PlanetShape;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

/** Saturn's rings: bright ice in the plane of its equator. */
public final class SaturnRings {
    private static ShaderInstance shader, cubeShader, findShader, findCubeShader;
    static void setShader(ShaderInstance loaded) { shader = loaded; }
    static void setCubeShader(ShaderInstance loaded) { cubeShader = loaded; }
    static void setFindShader(ShaderInstance loaded) { findShader = loaded; }
    static void setFindCubeShader(ShaderInstance loaded) { findCubeShader = loaded; }

    public static final double CUBE_FROM = 156 / 128.0, CUBE_SPAN = 144 / 128.0;
    public static final double ROUND_FROM = 1.1552, ROUND_SPAN = 1.1865;
    private static final ResourceLocation CUBE_STRIP = CelestialBodies.id("textures/environment/saturn_ring.png");
    public static final double CHUNKS_REACH = 1800, CELL = 24, LAYER = 96;
    public static double chunksReach() {
        return CosmosClientConfig.get(CosmosClientConfig.SATURN_RING_CHUNKS) ? CosmosClientConfig.get(CosmosClientConfig.RING_CHUNK_REACH) : 0;
    }
    private static final double REPEAT = 1024 * CELL;
    private static final double TUMBLE_LOOP = 4096;

    static boolean drawn, chunks;
    public static boolean drawn() { return drawn; }
    public static boolean chunksDrawn() { return chunks; }
    static boolean timed;
    public static void time(boolean on) {
        timed = on;
        if (on) GpuClock.reset();
    }
    public static double gpuMillis() { return GpuClock.mean(); }
    public static int gpuFrames() { return GpuClock.frames(); }
    static boolean census;
    public static void census(boolean on) { census = on; }

    public static double from() { return PlanetShape.round() ? ROUND_FROM : CUBE_FROM; }
    public static double span() { return PlanetShape.round() ? ROUND_SPAN : CUBE_SPAN; }
    private static double reach() { return (from() + span()) * (PlanetShape.round() ? 1 : Math.sqrt(2)); }
    public static double out(double along, double outward) {
        return PlanetShape.round() ? Math.hypot(along, outward) : Math.max(Math.abs(along), Math.abs(outward));
    }

    private static double along, lastAngle = Double.NaN, lastTime = Double.NaN;

    static void draw(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha) {
        drawn = false;
        chunks = false;
        boolean round = PlanetShape.round();
        ShaderInstance shader = round ? SaturnRings.shader : cubeShader;
        if (shader == null || alpha <= 0.004f) return;
        int strip = round ? RoundPlanets.ringStrip() : 0;
        if (round && strip == 0) return;
        double time = scene.gameTime();
        Vec3 offset = body.center(time).subtract(scene.observerPosition());
        double distance = offset.length(), radius = body.halfSize();
        if (distance < 1) return;
        double scale = 100 / distance;
        Vec3 center = scene.directionToLocal(offset).scale(scale);
        var turn = new Matrix3f(view);
        var viewCenter = turn.transform(vector(center));
        Vec3 axis = body.spinAxis();
        var viewNormal = turn.transform(vector(scene.directionToLocal(axis))).normalize();
        var viewSun = turn.transform(vector(scene.directionToLocal(scene.sunFrom(body)))).normalize();
        var frame = new Matrix3f();
        for (int i = 0; i < 3; i++) {
            Vec3 local = new Vec3(i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0);
            Vec3 space = scene.localFrame() == null ? local : scene.localFrame().toSpace(local);
            frame.setColumn(i, vector(body.toBodyDirection(space, time)));
        }
        frame.mul(new Matrix3f(view).invert());

        Vec3 from = offset.scale(-1);
        double height = from.dot(axis);
        Vec3 flat = from.subtract(axis.scale(height));
        Vec3 alongAxis, outwardAxis;
        double gridAlong, gridOutward, nearAlong, nearOutward;
        if (round) {
            double out = Math.max(1, flat.length());
            outwardAxis = flat.scale(1 / out);
            alongAxis = axis.cross(outwardAxis);
            Vec3 fixed = Math.abs(axis.x) < 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1);
            Vec3 e1 = fixed.subtract(axis.scale(fixed.dot(axis))).normalize(), e2 = axis.cross(e1);
            double angle = Math.atan2(flat.dot(e2), flat.dot(e1));
            if (!Double.isNaN(lastAngle) && Math.abs(time - lastTime) < 200) {
                double turned = angle - lastAngle;
                turned -= 2 * Math.PI * Math.rint(turned / (2 * Math.PI));
                double theirs = Math.sqrt(Gravity.mu(body) / (out * out * out)) * (time - lastTime) / 20;
                along = wrapped(along + out * (turned - theirs));
            }
            lastAngle = angle;
            lastTime = time;
            gridAlong = along;
            gridOutward = wrapped(out);
            nearAlong = 0;
            nearOutward = out / radius;
        } else {
            alongAxis = body.toSpaceDirection(new Vec3(1, 0, 0), time);
            outwardAxis = body.toSpaceDirection(new Vec3(0, 0, 1), time);
            Vec3 own = body.toBodyDirection(from, time);
            gridAlong = wrapped(own.x);
            gridOutward = wrapped(own.z);
            nearAlong = own.x / radius;
            nearOutward = own.z / radius;
        }
        double reach = chunksReach(), out = out(nearAlong, nearOutward), margin = (reach + LAYER) / radius;
        boolean near = reach > 0 && Math.abs(height) < reach + LAYER && out > from() - margin && out < from() + span() + margin;
        var viewAlong = turn.transform(vector(scene.directionToLocal(alongAxis))).normalize();
        var viewOutward = turn.transform(vector(scene.directionToLocal(outwardAxis))).normalize();

        ShaderInstance find = round ? findShader : findCubeShader;
        boolean twoPass = near && find != null;
        float pixelAngle = 2.0f / (Math.abs(RenderSystem.getProjectionMatrix().m11()) * Minecraft.getInstance().getMainRenderTarget().height);
        for (ShaderInstance program : twoPass ? new ShaderInstance[] {shader, find} : new ShaderInstance[] {shader}) {
            program.safeGetUniform("RingCenter").set(viewCenter.x, viewCenter.y, viewCenter.z);
            program.safeGetUniform("RingNormal").set(viewNormal.x, viewNormal.y, viewNormal.z);
            program.safeGetUniform("SunDir").set(viewSun.x, viewSun.y, viewSun.z);
            program.safeGetUniform("BodyFrame").set(frame);
            program.safeGetUniform("Radius").set((float) (radius * scale));
            program.safeGetUniform("Strength").set(alpha);
            program.safeGetUniform("Strip").set((float) from(), (float) span());
            if (round) program.safeGetUniform("Tint").set(1.78f, 1.70f, 1.52f);
            else program.safeGetUniform("Tint").set(1f, 1f, 1f);
            program.safeGetUniform("Blocks").set((float) radius);
            program.safeGetUniform("Near").set((float) nearAlong, (float) nearOutward, 0f, twoPass ? 1f : 0f);
            program.safeGetUniform("Local").set((float) gridAlong, (float) gridOutward, (float) height, 0f);
            program.safeGetUniform("Cell").set((float) CELL, (float) LAYER, (float) Math.max(reach, LAYER), (float) ((time / 20.0) % TUMBLE_LOOP));
            program.safeGetUniform("PixelAngle").set(pixelAngle);
            program.safeGetUniform("Census").set(census ? 1f : 0f);
            program.safeGetUniform("Along").set(viewAlong.x, viewAlong.y, viewAlong.z);
            program.safeGetUniform("Outward").set(viewOutward.x, viewOutward.y, viewOutward.z);
        }
        if (round) RenderSystem.setShaderTexture(0, strip);
        else {
            RenderSystem.setShaderTexture(0, CUBE_STRIP);
            Minecraft.getInstance().getTextureManager().getTexture(CUBE_STRIP).setFilter(false, false);
        }
        RenderSystem.disableCull();
        double size = reach() * radius * scale;
        boolean timing = timed && near;
        if (timing) GpuClock.start();
        if (twoPass && !FindPicture.draw(find, shader, view, center, size)) {
            twoPass = false;
            shader.safeGetUniform("Near").set((float) nearAlong, (float) nearOutward, 0f, 0f);
        }
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(() -> shader);
        cover(view, center, size);
        if (timing) GpuClock.stop();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        drawn = true;
        chunks = twoPass;
    }

    private static void cover(Matrix4f view, Vec3 center, double size) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        RoundPlanets.cover(center, size, point -> buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z));
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static final class FindPicture {
        private static int framebuffer, texture, width, height;
        private static boolean broken;

        static boolean draw(ShaderInstance find, ShaderInstance drawPass, Matrix4f view, Vec3 center, double size) {
            if (broken) return false;
            int[] viewport = new int[4];
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            int halfWidth = (viewport[2] + 1) / 2, halfHeight = (viewport[3] + 1) / 2;
            int drawBound = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), readBound = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            boolean ready = ready(halfWidth, halfHeight);
            if (ready) {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
                GL11.glViewport(0, 0, halfWidth, halfHeight);
                GL30.glClearBufferfv(GL11.GL_COLOR, 0, new float[] {0, 0, 0, 0});
                RenderSystem.disableBlend();
                find.safeGetUniform("HalfFit").set(viewport[2] / (2f * halfWidth), viewport[3] / (2f * halfHeight));
                RenderSystem.setShader(() -> find);
                cover(view, center, size);
            }
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBound);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBound);
            GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (!ready) return false;
            drawPass.safeGetUniform("HalfView").set((float) viewport[0], (float) viewport[1], (float) halfWidth, (float) halfHeight);
            RenderSystem.setShaderTexture(1, texture);
            return true;
        }

        private static boolean ready(int wide, int high) {
            if (framebuffer == 0) {
                texture = TextureUtil.generateTextureId();
                framebuffer = GL30.glGenFramebuffers();
            }
            if (wide == width && high == height) return true;
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, wide, high, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
            int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
                BeyondTheCosmos.LOGGER.warn("Saturn's rings: the find pass's picture could not be made (framebuffer status {}): no chunks of ice close by", status);
                broken = true;
                return false;
            }
            width = wide;
            height = high;
            return true;
        }
    }

    private static double wrapped(double blocks) { return blocks - REPEAT * Math.floor(blocks / REPEAT); }

    private static final class GpuClock {
        private static final int[] QUERIES = new int[4];
        private static final boolean[] OUT = new boolean[4];
        private static int next, active = -1, frames;
        private static double total;

        static void reset() {
            collect();
            total = 0;
            frames = 0;
        }
        static void start() {
            collect();
            if (QUERIES[0] == 0) GL15.glGenQueries(QUERIES);
            if (OUT[next]) return;
            GL15.glBeginQuery(GL33.GL_TIME_ELAPSED, QUERIES[next]);
            active = next;
        }
        static void stop() {
            if (active < 0) return;
            GL15.glEndQuery(GL33.GL_TIME_ELAPSED);
            OUT[active] = true;
            next = (active + 1) % QUERIES.length;
            active = -1;
        }
        private static void collect() {
            if (QUERIES[0] == 0) return;
            for (int i = 0; i < QUERIES.length; i++) {
                if (!OUT[i] || GL15.glGetQueryObjecti(QUERIES[i], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
                total += GL33.glGetQueryObjecti64(QUERIES[i], GL15.GL_QUERY_RESULT) / 1.0e6;
                frames++;
                OUT[i] = false;
            }
        }
        static double mean() {
            collect();
            return frames == 0 ? Double.NaN : total / frames;
        }
        static int frames() { return frames; }
    }

    public static double hides(double out) {
        if (PlanetShape.round()) {
            if (out < 1.239 || out > 2.269) return 0;
            if (out < 1.527) return 0.08 + 0.1 * (out - 1.239) / 0.288;
            if (out < 1.951) return 0.93;
            if (out < 2.027) return 0.12;
            return 0.6;
        }
        float[] strip = cubeStrip();
        int texel = (int) Math.floor((out - CUBE_FROM) / CUBE_SPAN * strip.length);
        return texel < 0 || texel >= strip.length ? 0 : strip[texel];
    }
    private static float[] cubeStrip;
    private static float[] cubeStrip() {
        if (cubeStrip != null) return cubeStrip;
        float[] read = new float[0];
        try (var in = Minecraft.getInstance().getResourceManager().getResourceOrThrow(CUBE_STRIP).open();
             var image = NativeImage.read(in)) {
            read = new float[image.getWidth()];
            for (int x = 0; x < read.length; x++) read[x] = (image.getPixelRGBA(x, 0) >>> 24 & 255) / 255f;
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.warn("Could not read Saturn's ring strip", failed);
        }
        return cubeStrip = read;
    }
    public static double shadow(Vec3 place, Vec3 toSun, double radius) {
        if (Math.abs(toSun.y) < 1.0e-4 || place.y * toSun.y >= 0) return 1;
        Vec3 crossing = place.subtract(toSun.scale(place.y / toSun.y));
        double hides = Math.min(hides(out(crossing.x / radius, crossing.z / radius)), 0.985);
        return hides <= 0 ? 1 : Math.pow(1 - hides, 1 / Math.abs(toSun.y));
    }

    private static Vector3f vector(Vec3 value) { return new Vector3f((float) value.x, (float) value.y, (float) value.z); }
    private SaturnRings() {}
}
