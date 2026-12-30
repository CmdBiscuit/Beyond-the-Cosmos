package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.space.SpaceSunShadows;
import com.beyondthecosmos.rocketry.RcsThrusterBlockEntity;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The puffs of an RCS block's nozzles. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class RcsPuffRenderer implements BlockEntityRenderer<RcsThrusterBlockEntity> {
    private static final int GAS_NEAR = 0xF6F8FF, GAS_FAR = 0xC6D0E2;
    private static final float MOUTH_BACK = 0.1875f, MOUTH_OUT = 0.375f;
    private static final int MOST = 1024;

    private record Puff(Matrix4f matrix, Vector3f eye, float power, float air, float sky, float time, float size, float bright) {}
    private static final List<Puff> WAITING = new ArrayList<>();
    private static MultiBufferSource.BufferSource ownBuffers;
    private static int drawn, drawnOthers;

    public RcsPuffRenderer(BlockEntityRendererProvider.Context context) {}
    public static int drawn() { return drawn; }
    public static int drawnOthers() { return drawnOthers; }

    public static void queue(Matrix4f matrix, float power, float size, float bright, float time, float partialTick) {
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level == null || ShaderPacks.renderingShadows() || power < 0.05f || WAITING.size() >= MOST) return;
        Vector3f eye = new Matrix4f(matrix).invert().transformPosition(new Vector3f());
        float air = PlumeAir.pressure(level, game.gameRenderer.getMainCamera().getPosition().y + matrix.m31());
        float sky = PlumeAir.airy(level) && level instanceof ClientLevel world ? Mth.clamp((world.getSkyDarken(partialTick) - 0.2f) / 0.8f, 0, 1) : 0;
        WAITING.add(new Puff(matrix, eye, power, air, sky, time, size, bright));
    }

    @Override public void render(RcsThrusterBlockEntity rcs, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = rcs.getLevel();
        if (level == null || ShaderPacks.renderingShadows()) return;
        Direction facing = rcs.facing();
        float sky = -1, air = -1, time = (level.getGameTime() % 24000 + partialTick) / 20f;
        for (int k = 0; k < 4 && WAITING.size() < MOST; k++) {
            float power = rcs.shownFiring(k, partialTick);
            if (power < 0.05f) continue;
            Direction out = rcs.nozzle(k);
            pose.pushPose();
            pose.translate(0.5f - MOUTH_BACK * facing.getStepX() + MOUTH_OUT * out.getStepX(),
                    0.5f - MOUTH_BACK * facing.getStepY() + MOUTH_OUT * out.getStepY(),
                    0.5f - MOUTH_BACK * facing.getStepZ() + MOUTH_OUT * out.getStepZ());
            pose.mulPose(out.getRotation());
            Matrix4f matrix = new Matrix4f(pose.last().pose());
            pose.popPose();
            Vector3f eye = new Matrix4f(matrix).invert().transformPosition(new Vector3f());
            if (air < 0) {
                double height = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y + matrix.m31();
                air = PlumeAir.pressure(level, height);
                sky = PlumeAir.airy(level) && level instanceof ClientLevel world ? Mth.clamp((world.getSkyDarken(partialTick) - 0.2f) / 0.8f, 0, 1) : 0;
            }
            WAITING.add(new Puff(matrix, eye, power, air, sky, time + k * 7.3f, 1, 1));
        }
    }

    @SubscribeEvent public static void stage(RenderLevelStageEvent event) {
        var stage = event.getStage();
        if (SpaceSunShadows.perspective()) return;
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) WAITING.clear();
        if (stage != RenderLevelStageEvent.Stage.AFTER_PARTICLES && stage != RenderLevelStageEvent.Stage.AFTER_WEATHER || WAITING.isEmpty()) return;
        if (ownBuffers == null) {
            var own = new LinkedHashMap<RenderType, ByteBufferBuilder>();
            for (RenderType type : List.of(ThrusterPlumeRenderer.GAS, ThrusterPlumeRenderer.LIGHT)) own.put(type, new ByteBufferBuilder(type.bufferSize()));
            ownBuffers = MultiBufferSource.immediateWithBuffers(own, new ByteBufferBuilder(256));
        }
        for (Puff puff : WAITING) draw(ownBuffers, puff);
        WAITING.clear();
        ownBuffers.endBatch();
    }

    private static void draw(MultiBufferSource buffers, Puff puff) {
        float power = (0.75f + 0.25f * puff.power()) * (0.9f + 0.1f * Mth.sin(puff.time() * 47f));
        float thin = 1 - Mth.clamp(puff.air(), 0, 1), coloured = puff.sky(), added = 1 - coloured, bright = puff.bright();
        float haze = bright > 1 ? Math.max(coloured, 0.5f) : coloured;
        int sides = puff.eye().lengthSquared() > 32 * 32 ? 6 : 10;
        VertexConsumer gas = buffers.getBuffer(ThrusterPlumeRenderer.GAS), light = buffers.getBuffer(ThrusterPlumeRenderer.LIGHT);
        float size = puff.size(), mouth = 0.05f * size;
        float length = size * (0.35f + 0.65f * power) * (1 + 0.9f * thin), end = size * (0.12f + 0.1f * power + 0.3f * thin);
        ThrusterPlumeRenderer.Profile jet = t -> mouth + (end - mouth) * (float) Math.pow(t, 0.7);
        ThrusterPlumeRenderer.cone(gas, puff.matrix(), puff.eye(), 8, sides, 0, length, jet, GAS_NEAR, GAS_FAR,
                0.55f * (1 - 0.5f * thin) * power * haze * bright, 0.05f, 1.6f, 3, puff.time());
        ThrusterPlumeRenderer.cone(light, puff.matrix(), puff.eye(), 8, sides, 0, length, jet, GAS_NEAR, GAS_FAR,
                0.3f * power * added * bright, 0.05f, 1.6f, 3, puff.time());
        ThrusterPlumeRenderer.cone(light, puff.matrix(), puff.eye(), 4, sides, 0, size * (0.18f + 0.12f * power), t -> size * (0.045f + 0.03f * t),
                0xFFFFFF, GAS_NEAR, 0.35f * power * bright, 0.02f, 1.2f, 4, puff.time());
        drawn++;
        if (size != 1) drawnOthers++;
    }

    @Override public AABB getRenderBoundingBox(RcsThrusterBlockEntity rcs) { return new AABB(rcs.getBlockPos()).inflate(2.5); }
    @Override public int getViewDistance() { return 128; }
}
