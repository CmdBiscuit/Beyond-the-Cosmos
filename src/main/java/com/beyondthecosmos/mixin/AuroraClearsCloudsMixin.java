package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.AuroraRenderer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** An aurora clears the Overworld's sky. */
@Mixin(LevelRenderer.class)
abstract class AuroraClearsCloudsMixin {
    @WrapOperation(method="renderLevel",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V"),require=0)
    private void cosmos$clearForAurora(LevelRenderer renderer, PoseStack poseStack, Matrix4f frustum, Matrix4f projection,
                                       float partialTick, double camX, double camY, double camZ, Operation<Void> draw) {
        if (!AuroraRenderer.beginClouds(camX, camZ, partialTick)) return;
        try {
            draw.call(renderer, poseStack, frustum, projection, partialTick, camX, camY, camZ);
        } finally {
            AuroraRenderer.endClouds();
        }
    }

    @Redirect(method="renderClouds",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/systems/RenderSystem;getShader()Lnet/minecraft/client/renderer/ShaderInstance;"),require=0)
    private ShaderInstance cosmos$fadingClouds() {
        return AuroraRenderer.cloudShader(RenderSystem.getShader());
    }
}
