package com.beyondthecosmos.client.power;

import com.beyondthecosmos.power.TrackingPanelBlockEntity;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The tracking solar panel's moving parts. */
public class TrackingPanelRenderer implements BlockEntityRenderer<TrackingPanelBlockEntity> {
    public static final ModelResourceLocation HINGE = ModelResourceLocation.standalone(CelestialBodies.id("block/tracking_solar_panel_hinge"));
    public static final ModelResourceLocation PLATE = ModelResourceLocation.standalone(CelestialBodies.id("block/tracking_solar_panel_plate"));
    private static final double SWING = 0.8;
    private static final Map<TrackingPanelBlockEntity, double[]> SHOWN = new WeakHashMap<>();

    public TrackingPanelRenderer(BlockEntityRendererProvider.Context context) {}

    public static double[] shown(TrackingPanelBlockEntity panel) {
        long now = Util.getMillis();
        double[] shown = SHOWN.computeIfAbsent(panel, key -> new double[] {key.yaw(), key.pitch(), now});
        double k = 1 - Math.exp(-(now - shown[2]) / 1000.0 / SWING);
        shown[0] += Math.IEEEremainder(panel.yaw() - shown[0], 2 * Math.PI) * k;
        shown[1] += (panel.pitch() - shown[1]) * k;
        shown[2] = now;
        return shown;
    }

    @Override public void render(TrackingPanelBlockEntity panel, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var models = Minecraft.getInstance().getModelManager();
        var blocks = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
        var state = panel.getBlockState();
        Direction facing = state.hasProperty(BlockStateProperties.FACING) ? state.getValue(BlockStateProperties.FACING) : Direction.UP;
        int[] turn = TrackingPanelBlockEntity.turn(facing);
        double[] shown = shown(panel);
        float yaw = (float) shown[0], pitch = (float) shown[1];
        var buffer = buffers.getBuffer(RenderType.cutout());
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-turn[1]));
        pose.mulPose(Axis.XP.rotationDegrees(-turn[0]));
        pose.translate(-0.5, -0.5, -0.5);
        pose.translate(0.5, 11 / 16.0, 0.5);
        pose.mulPose(Axis.YP.rotation(-yaw));
        pose.translate(-0.5, -11 / 16.0, -0.5);
        blocks.renderModel(pose.last(), buffer, state, models.getModel(HINGE), 1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.cutout());
        pose.translate(0.5, 11 / 16.0, 0.5);
        pose.mulPose(Axis.XP.rotation(pitch));
        pose.translate(-0.5, -11 / 16.0, -0.5);
        blocks.renderModel(pose.last(), buffer, state, models.getModel(PLATE), 1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.cutout());
        pose.popPose();
    }

    @Override public AABB getRenderBoundingBox(TrackingPanelBlockEntity panel) { return new AABB(panel.getBlockPos()).inflate(0.5); }
}
