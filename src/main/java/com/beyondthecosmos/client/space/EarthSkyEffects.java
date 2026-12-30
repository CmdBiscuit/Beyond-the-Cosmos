package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;

/** Vanilla Overworld effects with the cube Sun and Moon sky on Earth itself. */
public final class EarthSkyEffects extends DimensionSpecialEffects.OverworldEffects {
    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f view,
                             Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        if (!level.dimension().equals(Level.OVERWORLD) || ShaderPacks.inUse()) return false;
        FogType fluid = camera.getFluidInCamera();
        boolean blind = camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS));
        if (foggy || fluid == FogType.POWDER_SNOW || fluid == FogType.LAVA || blind) {
            setupFog.run();
            return true;
        }
        EarthSkyRenderer.render(level, partialTick, view, camera, projection, setupFog);
        return true;
    }

    private static boolean drawingClouds;
    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack pose,
                                double camX, double camY, double camZ, Matrix4f modelView, Matrix4f projection) {
        if (drawingClouds || !level.dimension().equals(Level.OVERWORLD)) return false;
        float shown = cloudsShown(camY);
        if (shown >= 0.999f) return false;
        if (shown <= 0.001f) return true;
        drawingClouds = true;
        RenderSystem.setShaderColor(1, 1, 1, shown);
        try {
            Minecraft.getInstance().levelRenderer.renderClouds(pose, modelView, projection, partialTick, camX, camY, camZ);
        } finally {
            RenderSystem.setShaderColor(1, 1, 1, 1);
            drawingClouds = false;
        }
        return true;
    }
    static float cloudsShown(double y) {
        double exit = CelestialBodies.EARTH.exitAltitude(), t = Math.clamp((y - (exit - 120)) / 110, 0, 1);
        return (float) (1 - t * t * (3 - 2 * t));
    }
}
