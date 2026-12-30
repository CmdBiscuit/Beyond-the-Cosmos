package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import foundry.veil.api.client.render.VeilLevelPerspectiveRenderer;
import foundry.veil.api.client.render.framebuffer.AdvancedFbo;
import foundry.veil.api.event.VeilRenderLevelStageEvent;
import foundry.veil.platform.VeilEventPlatform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** The shadows of sunlight in space without a shader pack. */
public final class SpaceSunShadows {
    static final int SIZE = 2048;
    static final boolean LATE = Boolean.getBoolean("beyondthecosmos.spacelight.lateMap");
    static final float HALF = 80, BACK = 160, FAR = 2 * BACK;
    private static AdvancedFbo fbo;
    private static int fboSize, drawnSize = SIZE;
    private static float drawnHalf = HALF;
    private static boolean registered, ready, broken;
    private static int failures;
    private static final Vector3d DRAWN_AT = new Vector3d();
    private static final Quaternionf DRAWN_TURN = new Quaternionf();
    private static final Matrix4f PROJECTION = new Matrix4f(), MATRIX = new Matrix4f(), DRAWN_PROJECTION = new Matrix4f();
    private static final Vector3d NEXT_AT = new Vector3d();
    private static final Quaternionf NEXT_TURN = new Quaternionf();
    public static int drawn, calls;
    public static float nearest() {
        if (fbo == null) return -1;
        int id = texture(), side = fboSize;
        FloatBuffer data = BufferUtils.createFloatBuffer(side * side);
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, data);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
        float least = 1;
        for (int i = 0; i < side * side; i++) least = Math.min(least, data.get(i));
        return least;
    }
    public static boolean readyNow() { return ready(); }

    public static List<String> dump(Path picture, Vec3 camera, List<Vec3> points) {
        var lines = new ArrayList<String>();
        if (fbo == null) { lines.add("no map"); return lines; }
        final int SIZE = fboSize;
        FloatBuffer data = BufferUtils.createFloatBuffer(SIZE * SIZE);
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture());
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, data);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
        int cleared = 0;
        var image = new BufferedImage(SIZE / 4, SIZE / 4, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            float d = data.get(y * SIZE + x);
            if (d >= 0.9999f) cleared++;
            if (x % 4 != 0 || y % 4 != 0) continue;
            int rgb = d >= 0.9999f ? 0x203060 : Math.clamp((int) ((d - 0.4f) / 0.2f * 255), 0, 255) * 0x010101;
            image.setRGB(x / 4, SIZE / 4 - 1 - y / 4, rgb);
        }
        lines.add(String.format(Locale.ROOT, "%.1f%% of the map cleared (nothing drawn there); drawn at %.2f %.2f %.2f, the camera now at %.2f %.2f %.2f",
                100.0 * cleared / (SIZE * SIZE), DRAWN_AT.x, DRAWN_AT.y, DRAWN_AT.z, camera.x, camera.y, camera.z));
        for (Vec3 p : points) {
            var clip = new Vector4f((float) (p.x - camera.x), (float) (p.y - camera.y), (float) (p.z - camera.z), 1).mul(MATRIX);
            float sx = clip.x / clip.w * 0.5f + 0.5f, sy = clip.y / clip.w * 0.5f + 0.5f, sz = clip.z / clip.w * 0.5f + 0.5f;
            int tx = (int) (sx * SIZE), ty = (int) (sy * SIZE);
            float there = tx >= 0 && ty >= 0 && tx < SIZE && ty < SIZE ? data.get(ty * SIZE + tx) : -1;
            lines.add(String.format(Locale.ROOT, "point %.1f %.1f %.1f: texel %d %d, its depth %.5f, the map's %.5f", p.x, p.y, p.z, tx, ty, sz, there));
            if (tx >= 0 && ty >= 0 && tx < SIZE && ty < SIZE)
                for (int k = -6; k <= 6; k++) {
                    int ix = tx / 4 + k, iy = SIZE / 4 - 1 - ty / 4;
                    if (ix >= 0 && ix < SIZE / 4) image.setRGB(ix, iy, 0xFF2020);
                    int jy = iy + k;
                    if (jy >= 0 && jy < SIZE / 4) image.setRGB(tx / 4, jy, 0xFF2020);
                }
        }
        try {
            ImageIO.write(image, "png", picture.toFile());
        } catch (IOException e) {
            lines.add("could not write " + picture + ": " + e);
        }
        return lines;
    }

    public static void register() {
        if (registered) return;
        registered = true;
        PROJECTION.setOrtho(-HALF, HALF, -HALF, HALF, -BACK, BACK);
        DRAWN_PROJECTION.set(PROJECTION);
        if (LATE) VeilEventPlatform.INSTANCE.onVeilRenderLevelStage((stage, levelRenderer, buffers, stack, frustum, projection, tick, delta, camera, culling) -> {
            if (stage == VeilRenderLevelStageEvent.Stage.AFTER_LEVEL && SpaceSunlight.drawing())
                drawBeforeFrame(camera.getPosition(), SpaceSunlight.sunWay(), delta);
        });
    }

    public static boolean mapping() { return mapping; }
    private static boolean mapping;

    public static boolean perspective() {
        if (!registered) return false;
        try {
            return VeilLevelPerspectiveRenderer.isRenderingPerspective();
        } catch (LinkageError none) {
            return false;
        }
    }

    static boolean ready() { return registered && ready && fbo != null && !broken && CosmosClientConfig.get(CosmosClientConfig.SPACE_SUN_SHADOWS); }
    static int texture() { return fbo.getDepthTextureAttachment().getId(); }
    public static float texelBlocks() { return 2 * drawnHalf / drawnSize; }
    static float depthBias() { return 0.12f / FAR; }
    static Matrix4f matrix() { return MATRIX; }

    static void frame(Vec3 camera) {
        if (!registered) return;
        MATRIX.set(DRAWN_PROJECTION).rotate(DRAWN_TURN)
                .translate((float) (camera.x - DRAWN_AT.x), (float) (camera.y - DRAWN_AT.y), (float) (camera.z - DRAWN_AT.z));
    }

    static void drawBeforeFrame(Vec3 camera, Vector3f toSun, DeltaTracker delta) {
        if (!registered || broken || perspective()) return;
        if (!CosmosClientConfig.get(CosmosClientConfig.SPACE_SUN_SHADOWS)) {
            ready = false;
            return;
        }
        calls++;
        int size = CosmosClientConfig.get(CosmosClientConfig.SHADOW_SHARPNESS).size;
        float half = CosmosClientConfig.get(CosmosClientConfig.SHADOW_REACH);
        Quaterniond turn = new Quaterniond().rotationTo(-toSun.x, -toSun.y, -toSun.z, 0, 0, -1);
        Vector3d across = turn.transform(new Vector3d(camera.x, camera.y, camera.z));
        double texel = 2.0 * half / size;
        across.x = Math.floor(across.x / texel) * texel;
        across.y = Math.floor(across.y / texel) * texel;
        Vector3d middle = new Quaterniond(turn).conjugate().transform(across);
        NEXT_AT.set(middle);
        NEXT_TURN.set((float) turn.x, (float) turn.y, (float) turn.z, (float) turn.w);
        try {
            if (fbo != null && fboSize != size) {
                fbo.free();
                fbo = null;
                ready = false;
            }
            if (fbo == null) {
                fbo = AdvancedFbo.withSize(size, size).addColorTextureBuffer().setDepthTextureBuffer()
                        .setDebugLabel("Beyond the Cosmos space sun shadows").build(true);
                fboSize = size;
            }
            PROJECTION.setOrtho(-half, half, -half, half, -BACK, BACK);
            fbo.bind(true);
            GL11.glClearColor(1, 1, 1, 0);
            fbo.clear();
            mapping = true;
            try {
                VeilLevelPerspectiveRenderer.render(fbo, new Matrix4f(), PROJECTION, NEXT_AT, NEXT_TURN,
                        (float) Math.ceil((half + FAR) / 16.0), delta, false);
            } finally {
                mapping = false;
            }
            DRAWN_AT.set(NEXT_AT);
            DRAWN_TURN.set(NEXT_TURN);
            DRAWN_PROJECTION.set(PROJECTION);
            drawnSize = size;
            drawnHalf = half;
            ready = true;
            drawn++;
            failures = 0;
        } catch (RuntimeException | LinkageError failed) {
            ready = false;
            failures++;
            if (failures == 1 || failures % 100 == 0)
                BeyondTheCosmos.LOGGER.warn("Space sunlight: the Sun's shadow map could not be drawn this frame ({} running)", failures, failed);
            if (failures >= 50 && failed instanceof LinkageError) broken = true;
            if (failures >= 50 && !broken) {
                broken = true;
                BeyondTheCosmos.LOGGER.warn("Space sunlight: the Sun's shadow map failed 50 frames running; space stays lit without shadows");
            }
        } finally {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    static void forget() { ready = false; }
    private SpaceSunShadows() {}
}
