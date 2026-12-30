package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.space.SpaceSunShadows;
import com.beyondthecosmos.rocketry.ThrusterBlock;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A thruster's exhaust plume, in the manner of KSP's Waterfall. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class ThrusterPlumeRenderer implements BlockEntityRenderer<ThrusterBlockEntity> {
    private static final ResourceLocation STREAKS = ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "textures/effect/plume.png");
    static final RenderType LIGHT = type("plume_light", STREAKS, RenderStateShard.LIGHTNING_TRANSPARENCY),
            GAS = type("plume_gas", STREAKS, RenderStateShard.TRANSLUCENT_TRANSPARENCY),
            GLOW = type("plume_glow", ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "textures/effect/glow.png"), RenderStateShard.ADDITIVE_TRANSPARENCY);
    private static final float MOUTH = 0.37f, FLOOR = 0.24f;
    private static final int CORE = 0xFFFBEA, CORE_END = 0xFFD27A, PLUME = 0xFFB04A, PLUME_END = 0xFF5A1A, PLUME_THIN_END = 0xC0507A,
            SHEATH = 0xFF7A30, SHEATH_END = 0xA02A10, SHEATH_THIN = 0x8A7CFF, SHEATH_THIN_END = 0x3A2A8A, DIAMOND = 0xFFF2C8, DIAMOND_EDGE = 0xFF9A40;
    private static final int MOST = 512;

    private record Plume(Matrix4f matrix, Vector3f eye, float power, float air, float sky, float time, float flicker, float stretch) {}
    private static final List<Plume> WAITING = new ArrayList<>();
    private static MultiBufferSource.BufferSource ownBuffers;
    private static int drawn;

    public static volatile int ghosts;

    public ThrusterPlumeRenderer(BlockEntityRendererProvider.Context context) {}
    public static int drawn() { return drawn; }

    private static RenderType type(String name, ResourceLocation texture, RenderStateShard.TransparencyStateShard blend) {
        return RenderType.create(BeyondTheCosmos.MOD_ID + ":" + name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 8192, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.RENDERTYPE_EYES_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, true, false))
                        .setTransparencyState(blend)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    @Override public void render(ThrusterBlockEntity thruster, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = thruster.getLevel();
        if (thruster.isRemoved()) {
            ghosts++;
            return;
        }
        float power = thruster.shownPower(partialTick);
        if (level == null || power < 0.01f || WAITING.size() >= MOST || ShaderPacks.renderingShadows()) return;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(thruster.exhaust().getRotation());
        var block = thruster.getBlockState().getBlock() instanceof ThrusterBlock engine ? engine : null;
        pose.translate(0, 0.5 + (block != null ? block.nozzleOut() : 0), 0);
        if (block != null && block.nozzleScale() != 1) pose.scale(block.nozzleScale(), block.nozzleScale(), block.nozzleScale());
        Matrix4f matrix = new Matrix4f(pose.last().pose());
        pose.popPose();
        Vector3f eye = new Matrix4f(matrix).invert().transformPosition(new Vector3f());
        double height = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y + matrix.m31();
        float air = PlumeAir.pressure(level, height);
        thruster.air = air;
        float sky = PlumeAir.airy(level) && level instanceof ClientLevel world ? Mth.clamp((world.getSkyDarken(partialTick) - 0.2f) / 0.8f, 0, 1) : 0;
        float time = (level.getGameTime() % 24000 + partialTick) / 20f;
        long seed = thruster.getBlockPos().asLong();
        float phase = (seed * 0x9E3779B9L >>> 40) / (float) (1 << 24) * 100;
        WAITING.add(new Plume(matrix, eye, power, air, sky, time, 0.93f + 0.07f * Mth.sin(time * 37 + phase) * Mth.sin(time * 23.7f + phase * 2),
                0.97f + 0.03f * Mth.sin(time * 19 + phase * 3)));
    }

    @SubscribeEvent public static void stage(RenderLevelStageEvent event) {
        var stage = event.getStage();
        if (SpaceSunShadows.perspective()) return;
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) WAITING.clear();
        if (stage != RenderLevelStageEvent.Stage.AFTER_PARTICLES && stage != RenderLevelStageEvent.Stage.AFTER_WEATHER || WAITING.isEmpty()) return;
        if (ownBuffers == null) {
            var own = new LinkedHashMap<RenderType, ByteBufferBuilder>();
            for (RenderType type : List.of(GAS, LIGHT, GLOW)) own.put(type, new ByteBufferBuilder(type.bufferSize()));
            ownBuffers = MultiBufferSource.immediateWithBuffers(own, new ByteBufferBuilder(256));
        }
        for (Plume plume : WAITING) draw(ownBuffers, plume);
        WAITING.clear();
        ownBuffers.endBatch();
    }

    private static void draw(MultiBufferSource buffers, Plume plume) {
        Matrix4f matrix = plume.matrix();
        Vector3f eye = plume.eye();
        float power = plume.power(), air = plume.air(), time = plume.time(), flicker = plume.flicker(), stretch = plume.stretch();
        float thin = 1 - Mth.clamp(air, 0, 1), coloured = plume.sky(), added = 1 - coloured;
        int sides = eye.lengthSquared() > 48 * 48 ? 8 : 16;
        VertexConsumer gas = buffers.getBuffer(GAS), light = buffers.getBuffer(LIGHT);

        float sheathLength = (2.2f + 3.6f * power) * (1 + 0.8f * thin) * stretch;
        float sheathEnd = Mth.lerp(thin, 0.85f, 2.6f), sheathCurve = Mth.lerp(thin, 1, 0.55f);
        Profile sheath = t -> 0.38f + (sheathEnd - 0.38f) * (float) Math.pow(t, sheathCurve);
        int sheathFrom = mix(SHEATH, SHEATH_THIN, thin), sheathTo = mix(SHEATH_END, SHEATH_THIN_END, thin);
        cone(gas, matrix, eye, 14, sides, 0, sheathLength, sheath, sheathFrom, sheathTo, 0.3f * (1 - 0.4f * thin) * power * flicker * coloured, 0.08f, 1.4f, 2.5f, time);
        cone(light, matrix, eye, 14, sides, 0, sheathLength, sheath, sheathFrom, sheathTo, 0.3f * power * flicker * added, 0.08f, 1.4f, 2.5f, time);
        float plumeLength = (1.3f + 2.4f * power) * (1 + 0.6f * thin) * stretch;
        float plumeEnd = Mth.lerp(thin, 0.42f, 1.45f), plumeCurve = Mth.lerp(thin, 1.4f, 0.6f);
        Profile body = t -> MOUTH - 0.03f + (plumeEnd - MOUTH + 0.03f) * (float) Math.pow(t, plumeCurve);
        int plumeTo = mix(PLUME_END, PLUME_THIN_END, thin);
        cone(gas, matrix, eye, 14, sides, -0.05f, plumeLength, body, PLUME, plumeTo, 0.85f * (1 - 0.5f * thin) * power * flicker * coloured, 0.04f, 1.2f, 4, time);
        cone(light, matrix, eye, 14, sides, -0.05f, plumeLength, body, PLUME, plumeTo, 0.45f * power * flicker * added, 0.04f, 1.2f, 4, time);
        float coreLength = FLOOR + (0.55f + 0.75f * power) * (1 - 0.35f * thin) * stretch;
        float coreEnd = 0.03f + 0.1f * thin;
        cone(light, matrix, eye, 10, sides, -FLOOR, coreLength, t -> 0.2f + (coreEnd - 0.2f) * t,
                CORE, CORE_END, 0.8f * (float) Math.sqrt(power) * flicker, 0.02f, 1.1f, 6, time);
        float knots = Mth.clamp((air - 0.1f) / 0.5f, 0, 1);
        if (knots > 0) {
            float spacing = 0.55f * (1 + 1.5f * thin) * (0.8f + 0.4f * power), length = 0.45f * (1 + thin);
            for (int k = 0; k < 4; k++) {
                float radius = 0.21f * (1 - 0.3f * k / 4f);
                cone(light, matrix, eye, 6, Math.min(sides, 10), 0.45f * (1 + thin) + k * spacing - length / 2, length,
                        t -> radius * (float) Math.pow(Math.sin(Math.PI * t), 0.8), DIAMOND, DIAMOND_EDGE,
                        0.5f * (1 - k / 4.5f) * knots * power * flicker, 0, 0, 3, time);
            }
        }
        VertexConsumer glow = buffers.getBuffer(GLOW);
        billboard(glow, matrix, eye, 0.02f, 0.66f * (0.6f + 0.4f * power), PLUME, 0.6f * power * flicker);
        billboard(glow, matrix, eye, 0.3f, 1.8f + 1.5f * thin, PLUME_END, 0.16f * power);
        drawn++;
    }

    interface Profile { float radius(float t); }

    static void cone(VertexConsumer out, Matrix4f matrix, Vector3f eye, int rings, int sides, float start, float length, Profile profile,
                     int from, int to, float glow, float fadeIn, float fadeOut, float flow, float time) {
        if (glow <= 0.004f) return;
        float[] ys = new float[rings + 1], radii = new float[rings + 1], flares = new float[rings + 1], strengths = new float[rings + 1], rows = new float[rings + 1];
        int[] colors = new int[rings + 1];
        for (int i = 0; i <= rings; i++) {
            float t = i / (float) rings, before = Math.max(0, t - 0.02f), after = Math.min(1, t + 0.02f);
            ys[i] = start + length * t;
            radii[i] = profile.radius(t);
            flares[i] = (profile.radius(after) - profile.radius(before)) / ((after - before) * length);
            strengths[i] = glow * (fadeIn > 0 ? smooth(t / fadeIn) : 1) * (fadeOut > 0 ? (float) Math.pow(1 - t, fadeOut) : 1);
            colors[i] = mix(from, to, t);
            rows[i] = t * length * 0.8f - time * flow;
        }
        float[] cos = new float[sides + 1], sin = new float[sides + 1];
        for (int j = 0; j <= sides; j++) {
            cos[j] = Mth.cos(Mth.TWO_PI * j / sides);
            sin[j] = Mth.sin(Mth.TWO_PI * j / sides);
        }
        float[] seen = new float[(rings + 1) * (sides + 1)];
        for (int i = 0; i <= rings; i++) for (int j = 0; j <= sides; j++)
            seen[i * (sides + 1) + j] = seen(eye, ys[i], radii[i], flares[i], cos[j], sin[j]) * strengths[i];
        for (int i = 0; i < rings; i++) for (int j = 0; j < sides; j++) {
            for (int k = 0; k < 4; k++) {
                int ring = i + (k == 1 || k == 2 ? 1 : 0), side = j + (k >= 2 ? 1 : 0), color = colors[ring];
                out.addVertex(matrix, radii[ring] * cos[side], ys[ring], radii[ring] * sin[side])
                        .setColor(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, Mth.clamp(Math.round(255 * seen[ring * (sides + 1) + side]), 0, 255))
                        .setUv(2f * side / sides, rows[ring])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            }
        }
    }
    private static float seen(Vector3f eye, float y, float radius, float flare, float cos, float sin) {
        float wx = eye.x - radius * cos, wy = eye.y - y, wz = eye.z - radius * sin;
        float distance = Math.max(1e-4f, (float) Math.sqrt(wx * wx + wy * wy + wz * wz));
        float edgeOn = Math.abs(cos * wx - flare * wy + sin * wz) / ((float) Math.sqrt(1 + flare * flare) * distance);
        float along = wy / distance, across = Math.max(0.4f, (float) Math.sqrt(Math.max(0, 1 - along * along)));
        float facing = Math.min(1, edgeOn / across);
        return facing * (float) Math.sqrt(facing) / across * smooth((distance - 0.4f) / 2);
    }
    private static void billboard(VertexConsumer out, Matrix4f matrix, Vector3f eye, float y, float size, int color, float bright) {
        Vector3f middle = new Vector3f(0, y, 0), view = new Vector3f(eye).sub(middle);
        if (view.lengthSquared() < 1e-6f) return;
        view.normalize();
        Vector3f right = new Vector3f(view).cross(0, 1, 0);
        if (right.lengthSquared() < 1e-4f) right.set(1, 0, 0);
        right.normalize(size);
        Vector3f up = new Vector3f(right).cross(view).normalize(size);
        int r = channel(color >> 16, bright), g = channel(color >> 8, bright), b = channel(color, bright);
        float[][] corners = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
        for (float[] c : corners)
            out.addVertex(matrix, middle.x + right.x * c[0] + up.x * c[1], middle.y + right.y * c[0] + up.y * c[1], middle.z + right.z * c[0] + up.z * c[1])
                    .setColor(r, g, b, 255).setUv(c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    private static int channel(int value, float bright) { return Mth.clamp(Math.round((value & 0xFF) * bright), 0, 255); }
    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0, 1);
        int r = Math.round(Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF)), g = Math.round(Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF)),
                bl = Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
        return r << 16 | g << 8 | bl;
    }
    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    @Override public AABB getRenderBoundingBox(ThrusterBlockEntity thruster) { return new AABB(thruster.getBlockPos()).inflate(9); }
    @Override public boolean shouldRenderOffScreen(ThrusterBlockEntity thruster) { return true; }
    @Override public int getViewDistance() { return 256; }
}
