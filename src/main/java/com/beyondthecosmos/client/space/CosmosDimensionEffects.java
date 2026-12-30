package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public class CosmosDimensionEffects extends DimensionSpecialEffects {
    public CosmosDimensionEffects() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }
    @Override public float getCloudHeight() {
        return ShaderPacks.inUse() ? 1.0E6f : super.getCloudHeight();
    }
    @Override public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) { return Vec3.ZERO; }
    @Override public boolean isFoggyAt(int x, int z) { return false; }
    @Override public float[] getSunriseColor(float time, float partialTick) { return null; }

    static float clearNoon(ClientLevel level, float partialTicks, float flicker, int pixelX, int pixelY, Vector3f colors) {
        float b = LightTexture.getBrightness(level.dimensionType(), pixelX) * flicker;
        float sky = LightTexture.getBrightness(level.dimensionType(), pixelY);
        colors.set(b + sky, b * ((b * 0.6f + 0.4f) * 0.6f + 0.4f) + sky, b * (b * b * 0.6f + 0.4f) + sky);
        colors.lerp(new Vector3f(0.75f, 0.75f, 0.75f), 0.04f);
        float darken = Minecraft.getInstance().gameRenderer.getDarkenWorldAmount(partialTicks);
        if (darken > 0) colors.lerp(new Vector3f(colors).mul(0.7f, 0.6f, 0.6f), darken);
        return sky;
    }

    static void dimSunlight(ClientLevel level, float lit, float flicker, float skyLightLevel, int pixelX, Vector3f colors) {
        float b = LightTexture.getBrightness(level.dimensionType(), pixelX) * flicker;
        float blockR = b, blockG = b * ((b * 0.6f + 0.4f) * 0.6f + 0.4f), blockB = b * (b * b * 0.6f + 0.4f);
        float dim = skyLightLevel * (1 - lit);
        colors.set(Math.max(blockR, colors.x() - dim), Math.max(blockG, colors.y() - dim), Math.max(blockB, colors.z() - dim));
    }

    static void tintSkyLight(ClientLevel level, float flicker, int pixelX, Vector3f colors, float red, float green, float blue) {
        float b = LightTexture.getBrightness(level.dimensionType(), pixelX) * flicker;
        float blockR = b, blockG = b * ((b * 0.6f + 0.4f) * 0.6f + 0.4f), blockB = b * (b * b * 0.6f + 0.4f);
        colors.set(blockR + Math.max(0, colors.x() - blockR) * red, blockG + Math.max(0, colors.y() - blockG) * green,
                blockB + Math.max(0, colors.z() - blockB) * blue);
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f view,
                             Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        if (PackSkyLayer.layered() || SpaceSunShadows.perspective()) {
            setupFog.run();
            return true;
        }
        SpaceSkyRenderer.render(level, partialTick, view, camera, projection, setupFog);
        return true;
    }
}
