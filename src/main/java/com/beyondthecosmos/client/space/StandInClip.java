package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class StandInClip {
    public enum Mode { CLIPPED, WHOLE, HIDDEN }
    public static Mode testMode = Mode.CLIPPED;
    public static float lastClipY = Float.NaN;
    @Nullable private static ShaderInstance shader;

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("terrain_stand_in"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The terrain stand-in's clipping shader (terrain_stand_in) did not load: the stand-in is drawn whole", failed);
            shader = null;
        }
    }

    @Nullable
    static ShaderInstance forSurface(CelestialBody body, Vec3 eye, Matrix4f view, float shrink) {
        if (body != CelestialBodies.EARTH || shader == null || testMode == Mode.WHOLE
                || ShaderPacks.inUse()) return null;
        int reach = Minecraft.getInstance().options.getEffectiveRenderDistance();
        double clipY = testMode == Mode.HIDDEN ? -1.0e9 : clipY(eye.y, reach);
        lastClipY = (float) clipY;
        shader.safeGetUniform("ViewInv").set(new Matrix4f(view).invert());
        shader.safeGetUniform("Shrink").set(shrink);
        shader.safeGetUniform("ClipY").set((float) clipY);
        shader.safeGetUniform("CamInChunk").set((float) (eye.x - Math.floor(eye.x / 16) * 16), (float) (eye.z - Math.floor(eye.z / 16) * 16));
        shader.safeGetUniform("Reach").set((float) reach);
        return shader;
    }

    public static double clipY(double eyeY, int reach) {
        return Math.floor(eyeY / 16) * 16 - reach * 16 + 16;
    }

    private StandInClip() {}
}
