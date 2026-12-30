package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.compat.ShaderPackOverlay;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

/** Venus's cloud deck as real 3D clouds, in Venus's own world. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class VenusVolumetricClouds {
    private static final double PERIOD = 16_384;
    private static final double WIND = 3;
    private static final int STEPS = 160;
    private static final int VOLUME_UNIT = 4;
    private static ShaderInstance shader;
    static void setShader(ShaderInstance loaded) { shader = loaded; volumeLocation = -2; }
    private static int volumeLocation = -2;
    private static CompletableFuture<Built> building;
    private static int map = -1, volume = -1, storm = -1, calmStorm = -1;
    private static int drawn;
    private record Built(VenusCloudNoise.Fields fields, ByteBuffer storms, ByteBuffer calmStorms) {}

    record Storms(float towers, int deck, float clock, float stormy, int steps, float[] flashPlaces, float[] flashLights, float[] hazeLight, float calm) {
        static final Storms NONE = new Storms(0, 0, 0, 0, STEPS, new float[16], new float[16], new float[4], 0);
    }

    public static int drawn() { return drawn; }

    public static boolean active() {
        var level = Minecraft.getInstance().level;
        return level != null && level.dimension().equals(CelestialBodies.VENUS_DIMENSION) && CosmosClientConfig.VENUS_VOLUMETRIC_CLOUDS.get()
                && shader != null && noiseReady();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        boolean pack = ShaderPacks.inUse();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            if (pack) ShaderPackOverlay.rememberFog();
            else draw(event);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && pack) {
            ShaderPackOverlay.draw(event, () -> draw(event));
        }
    }

    private static boolean noiseReady() {
        if (volume != -1) return true;
        if (building == null) building = CompletableFuture.supplyAsync(() -> new Built(VenusCloudNoise.build(), StormNoise.build(0), StormNoise.build(1)), Util.backgroundExecutor());
        if (!building.isDone() || !RenderSystem.isOnRenderThread()) return false;
        upload(building.join().fields());
        storm = uploadStorms(building.join().storms());
        calmStorm = uploadStorms(building.join().calmStorms());
        return true;
    }

    private static int uploadStorms(ByteBuffer storms) {
        int storm = TextureUtil.generateTextureId();
        GlStateManager._bindTexture(storm);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, StormNoise.SIZE, StormNoise.SIZE, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, storms);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        repeatSmoothly(GL11.GL_TEXTURE_2D);
        GlStateManager._bindTexture(0);
        return storm;
    }

    private static void upload(VenusCloudNoise.Fields fields) {
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL12.GL_UNPACK_IMAGE_HEIGHT, 0);
        GlStateManager._pixelStore(GL12.GL_UNPACK_SKIP_IMAGES, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        map = TextureUtil.generateTextureId();
        GlStateManager._bindTexture(map);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, VenusCloudNoise.MAP, VenusCloudNoise.MAP, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, fields.map());
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        repeatSmoothly(GL11.GL_TEXTURE_2D);
        GlStateManager._bindTexture(0);
        volume = TextureUtil.generateTextureId();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, volume);
        int size = VenusCloudNoise.VOLUME;
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGBA8, size, size, size, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, fields.volume());
        GL30.glGenerateMipmap(GL12.GL_TEXTURE_3D);
        repeatSmoothly(GL12.GL_TEXTURE_3D);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL11.GL_REPEAT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
    }
    private static void repeatSmoothly(int target) {
        GL11.glTexParameteri(target, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(target, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(target, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(target, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
    }

    private static void draw(RenderLevelStageEvent event) {
        var game = Minecraft.getInstance();
        if (!active()) return;
        float fade = 1 - (float) ExitView.share();
        if (fade <= 0.004f) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var scene = SpaceScene.from(game.level, event.getCamera(), partial);
        Vec3 sun = scene.directionToLocal(scene.sunDirection()).normalize();

        double diffuse = VenusDimensionEffects.diffuseShare(sun.y), direct = VenusDimensionEffects.directShare(sun.y),
                dusk = VenusDimensionEffects.twilightShare(sun.y);
        float lit = (float) (VenusDimensionEffects.NIGHT + (1 - VenusDimensionEffects.NIGHT) * diffuse);
        float[] sunLight = new float[3], sky = new float[3], top = new float[3], base = new float[3], ground = new float[3];
        float[] white = {1.0f, 0.985f, 0.95f}, amber = {1.0f, 0.62f, 0.32f}, shade = {0.40f, 0.335f, 0.235f}, open = {0.11f, 0.1f, 0.085f};
        for (int i = 0; i < 3; i++) {
            sunLight[i] = (white[i] + (amber[i] - white[i]) * (float) dusk * 0.8f) * (float) direct;
            sky[i] = open[i] * (float) direct;
            top[i] = (shade[i] + (VenusDimensionEffects.DUSK[i] - shade[i]) * (float) dusk * 0.45f) * lit;
            float deck = VenusDimensionEffects.DECK[i] * 0.7f + VenusDimensionEffects.TOPS[i] * 0.3f;
            base[i] = (deck + (VenusDimensionEffects.DUSK[i] - deck) * (float) dusk * 0.6f) * lit;
            ground[i] = VenusDimensionEffects.HAZE[i] * lit * 0.12f;
        }
        deck(event, 0, sun, sunLight, sky, top, base, ground, fade, WIND, VENUS_HAZE, Storms.NONE);
        drawn++;
    }

    private static final float[] VENUS_HAZE = {1, 1, 0};

    static boolean ready() { return shader != null && noiseReady(); }

    static void deck(RenderLevelStageEvent event, double lower, Vec3 sun, float[] sunLight, float[] sky, float[] top, float[] base,
                     float[] ground, float fade, double wind, float[] haze, Storms storms) {
        var game = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = game.level.getGameTime() + (double) partial;
        Vec3 eye = event.getCamera().getPosition();

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        var inverse = new Matrix4f(projection).mul(RenderSystem.getModelViewMatrix()).invert();
        shader.safeGetUniform("InvViewProj").set(inverse);
        shader.setSampler("DepthSampler", SceneDepth.copy(game));
        shader.setSampler("MapSampler", map);
        shader.setSampler("StormSampler", storms.calm() > 0 ? calmStorm : storm);
        shader.safeGetUniform("Storm").set(storms.towers(), (float) storms.deck(), storms.clock(), storms.stormy());
        shader.safeGetUniform("Calm").set(storms.calm());
        shader.safeGetUniform("FlashPlaces").set(storms.flashPlaces());
        shader.safeGetUniform("FlashLights").set(storms.flashLights());
        var target = game.getMainRenderTarget();
        shader.safeGetUniform("TargetSize").set((float) target.width, (float) target.height);
        shader.safeGetUniform("PixelAngle").set(2.0f / (Math.abs(projection.m11()) * target.height));
        double drift = time / 20.0 * wind % PERIOD;
        shader.safeGetUniform("Origin").set((float) wrap(eye.x + drift), (float) (eye.y + lower), (float) wrap(eye.z));
        shader.safeGetUniform("Haze").set(haze[0], haze[1], haze[2]);
        shader.safeGetUniform("HazeLight").set(storms.hazeLight()[0], storms.hazeLight()[1], storms.hazeLight()[2], storms.hazeLight()[3]);
        shader.safeGetUniform("SunDir").set((float) sun.x, (float) sun.y, (float) sun.z);
        shader.safeGetUniform("SunLight").set(sunLight[0], sunLight[1], sunLight[2]);
        shader.safeGetUniform("SkyLight").set(sky[0], sky[1], sky[2]);
        shader.safeGetUniform("TopLight").set(top[0], top[1], top[2]);
        shader.safeGetUniform("BaseLight").set(base[0], base[1], base[2]);
        shader.safeGetUniform("GroundLight").set(ground[0], ground[1], ground[2]);
        shader.safeGetUniform("MaxSteps").set((float) storms.steps());
        shader.safeGetUniform("Quality").set(CosmosClientConfig.get(CosmosClientConfig.CLOUD_QUALITY).floatValue());
        shader.safeGetUniform("Fade").set(fade);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(-1, -1, 0);
        buffer.addVertex(1, -1, 0);
        buffer.addVertex(1, 1, 0);
        buffer.addVertex(-1, 1, 0);
        var mesh = buffer.buildOrThrow();
        shader.apply();
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + VOLUME_UNIT);
        int before = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, volume);
        GlStateManager._activeTexture(unit);
        if (volumeLocation == -2) volumeLocation = GL20.glGetUniformLocation(shader.getId(), "VolumeSampler");
        GL20.glUniform1i(volumeLocation, VOLUME_UNIT);
        beginTiming();
        BufferUploader.draw(mesh);
        endTiming();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + VOLUME_UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, before);
        GlStateManager._activeTexture(unit);
        shader.clear();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    private static double wrap(double value) { return (value % PERIOD + PERIOD) % PERIOD; }

    private static final int SLOTS = 4;
    private static int[] queries;
    private static final boolean[] pending = new boolean[SLOTS];
    private static int slot;
    private static boolean timing;
    private static double millis;
    private static int timed;

    public static void startTiming() { timing = true; millis = 0; timed = 0; }
    public static double averageMillis() { return timed == 0 ? -1 : millis / timed; }
    public static int timedFrames() { return timed; }

    private static void beginTiming() {
        if (!timing) return;
        if (queries == null) {
            queries = new int[SLOTS * 2];
            GL15.glGenQueries(queries);
        }
        if (pending[slot]) {
            if (GL15.glGetQueryObjecti(queries[slot * 2 + 1], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) return;
            long start = GL33.glGetQueryObjecti64(queries[slot * 2], GL15.GL_QUERY_RESULT), end = GL33.glGetQueryObjecti64(queries[slot * 2 + 1], GL15.GL_QUERY_RESULT);
            millis += (end - start) / 1.0e6;
            timed++;
            pending[slot] = false;
        }
        GL33.glQueryCounter(queries[slot * 2], GL33.GL_TIMESTAMP);
    }
    private static void endTiming() {
        if (!timing || queries == null || pending[slot]) return;
        GL33.glQueryCounter(queries[slot * 2 + 1], GL33.GL_TIMESTAMP);
        pending[slot] = true;
        slot = (slot + 1) % SLOTS;
    }

    private VenusVolumetricClouds() {}
}
