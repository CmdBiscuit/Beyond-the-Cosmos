package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.LazySectionBuffers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.VertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VertexBuffer.class)
abstract class LazyVertexBufferMixin {
    @Shadow private int vertexBufferId;
    @Shadow private int indexBufferId;
    @Shadow private int arrayObjectId;

    @WrapOperation(method="<init>",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/platform/GlStateManager;_glGenBuffers()I"))
    private int cosmos$bufferLater(Operation<Integer> make) {
        return LazySectionBuffers.making ? LazySectionBuffers.NOT_MADE : make.call();
    }

    @WrapOperation(method="<init>",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/platform/GlStateManager;_glGenVertexArrays()I"))
    private int cosmos$arrayLater(Operation<Integer> make) {
        if (!LazySectionBuffers.making) return make.call();
        LazySectionBuffers.deferred++;
        return LazySectionBuffers.NOT_MADE;
    }

    @Inject(method="bind",at=@At("HEAD"))
    private void cosmos$makeWhenFirstBound(CallbackInfo ci) {
        if (arrayObjectId != LazySectionBuffers.NOT_MADE) return;
        vertexBufferId = GlStateManager._glGenBuffers();
        indexBufferId = GlStateManager._glGenBuffers();
        arrayObjectId = GlStateManager._glGenVertexArrays();
        LazySectionBuffers.made++;
    }

    @Inject(method="close",at=@At("HEAD"),cancellable=true)
    private void cosmos$neverMade(CallbackInfo ci) {
        if (arrayObjectId != LazySectionBuffers.NOT_MADE) return;
        vertexBufferId = indexBufferId = arrayObjectId = -1;
        ci.cancel();
    }
}
