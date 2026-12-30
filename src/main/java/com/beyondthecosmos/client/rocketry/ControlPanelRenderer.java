package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The control panel's moving parts. */
public class ControlPanelRenderer implements BlockEntityRenderer<ControlPanelBlockEntity> {
    public static final ModelResourceLocation LEVER = ModelResourceLocation.standalone(CelestialBodies.id("block/control_panel_lever"));
    public static final ModelResourceLocation NEEDLE = ModelResourceLocation.standalone(CelestialBodies.id("block/control_panel_needle"));
    private static final float LEVER_SWING = 40;
    private static final float NEEDLE_SWING = 120;

    public ControlPanelRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public void render(ControlPanelBlockEntity panel, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var models = Minecraft.getInstance().getModelManager();
        var blocks = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
        var state = panel.getBlockState();
        float throttle = panel.throttle(), thrust = panel.ignition() ? throttle : 0;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-(state.getValue(ControlPanelBlock.FACING).toYRot() + 180)));
        pose.translate(-0.5, -0.5, -0.5);

        pose.pushPose();
        pose.translate(10.5 / 16, 9 / 16.0, 5.5 / 16);
        pose.mulPose(Axis.XP.rotationDegrees(LEVER_SWING * (2 * throttle - 1)));
        pose.translate(-10.5 / 16, -9 / 16.0, -5.5 / 16);
        blocks.renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()), state, models.getModel(LEVER), 1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.cutout());
        pose.popPose();

        pose.pushPose();
        pose.translate(8 / 16.0, 12.5 / 16, 10 / 16.0);
        pose.mulPose(Axis.ZP.rotationDegrees(NEEDLE_SWING * (2 * thrust - 1)));
        pose.translate(-8 / 16.0, -12.5 / 16, -10 / 16.0);
        blocks.renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()), state, models.getModel(NEEDLE), 1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.cutout());
        pose.popPose();
        pose.popPose();
    }
}
