package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.PackSkyLayer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** This mod's sky layer for a Beyond the Cosmos shader pack, drawn just before the world. */
@Mixin(GameRenderer.class)
abstract class PackSkyLayerMixin {
    @WrapOperation(method="renderLevel",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"),require=0)
    private void cosmos$skyLayer(LevelRenderer renderer, DeltaTracker delta, boolean outline, Camera camera, GameRenderer game,
                                 LightTexture light, Matrix4f view, Matrix4f projection, Operation<Void> draw) {
        PackSkyLayer.beforeLevel(camera, view, projection, delta);
        draw.call(renderer, delta, outline, camera, game, light, view, projection);
    }
}
