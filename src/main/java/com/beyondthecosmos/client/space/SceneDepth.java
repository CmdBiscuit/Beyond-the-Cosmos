package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;

/** A copy of the depth drawn so far this frame. */
final class SceneDepth {
    private static TextureTarget copy;

    static int copy(Minecraft game) {
        var main = game.getMainRenderTarget();
        if (copy == null) copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        else if (copy.width != main.width || copy.height != main.height) copy.resize(main.width, main.height, Minecraft.ON_OSX);
        if (main.isStencilEnabled() && !copy.isStencilEnabled()) copy.enableStencil();
        copy.copyDepthFrom(main);
        bindDrawn(game);
        return copy.getDepthTextureId();
    }

    static void bindDrawn(Minecraft game) {
        var weather = game.levelRenderer.getWeatherTarget();
        boolean weatherLayer = Minecraft.useShaderTransparency() && weather != null && !ShaderPacks.inUse();
        (weatherLayer ? weather : game.getMainRenderTarget()).bindWrite(false);
    }

    private SceneDepth() {}
}
