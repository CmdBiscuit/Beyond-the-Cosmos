package com.beyondthecosmos.client.compat;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Drawing over a shader pack's finished picture. */
public final class ShaderPackOverlay {
    private static float fogStart, fogEnd = 1;
    private static float[] fogColour = {0, 0, 0, 0};
    private static FogShape fogShape = FogShape.SPHERE;

    public static void rememberFog() {
        fogStart = RenderSystem.getShaderFogStart();
        fogEnd = RenderSystem.getShaderFogEnd();
        fogColour = RenderSystem.getShaderFogColor().clone();
        fogShape = RenderSystem.getShaderFogShape();
    }

    public static void draw(RenderLevelStageEvent event, Runnable drawing) {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        float[] colour = RenderSystem.getShaderFogColor().clone();
        FogShape shape = RenderSystem.getShaderFogShape();
        var modelView = RenderSystem.getModelViewStack();
        RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), VertexSorting.DISTANCE_TO_ORIGIN);
        modelView.pushMatrix();
        modelView.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
        RenderSystem.setShaderFogColor(fogColour[0], fogColour[1], fogColour[2], fogColour[3]);
        RenderSystem.setShaderFogShape(fogShape);
        try {
            drawing.run();
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(end);
            RenderSystem.setShaderFogColor(colour[0], colour[1], colour[2], colour[3]);
            RenderSystem.setShaderFogShape(shape);
        }
    }

    private ShaderPackOverlay() {}
}
