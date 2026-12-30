package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.GiantWorld;
import com.beyondthecosmos.space.JupiterWorld;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class CosmosFog {
    @SubscribeEvent
    public static void color(ViewportEvent.ComputeFogColor event) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (CelestialBodies.isCosmos(level.dimension())) {
            event.setRed(0); event.setGreen(0); event.setBlue(0);
        } else if (level.dimension().equals(CelestialBodies.MARS_DIMENSION)) {
            float[] dust = MarsDimensionEffects.dust(level, (float) event.getPartialTick());
            float thin = 1 - (float) Math.clamp((event.getCamera().getPosition().y - 256) / (CelestialBodies.MARS.exitAltitude() - 256), 0, 1);
            event.setRed(dust[0] * thin); event.setGreen(dust[1] * thin); event.setBlue(dust[2] * thin);
        } else if (level.dimension().equals(CelestialBodies.VENUS_DIMENSION)) {
            float[] sky = VenusDimensionEffects.skyColour(level, (float) event.getPartialTick(), event.getCamera().getPosition().y);
            event.setRed(sky[0]); event.setGreen(sky[1]); event.setBlue(sky[2]);
        } else if (GiantWorld.is(level.dimension())) {
            float[] sky = JupiterDimensionEffects.skyColour(level, (float) event.getPartialTick(), event.getCamera().getPosition().y);
            event.setRed(sky[0]); event.setGreen(sky[1]); event.setBlue(sky[2]);
        } else if (level.dimension().equals(CelestialBodies.TITAN_DIMENSION) && event.getCamera().getFluidInCamera() == FogType.NONE && !inLiquid(event.getCamera(), level)) {
            float[] sky = TitanDimensionEffects.skyColour(level, (float) event.getPartialTick(), event.getCamera().getPosition().y);
            event.setRed(sky[0]); event.setGreen(sky[1]); event.setBlue(sky[2]);
        } else if (GargantuaWorldEffects.of(level.dimension()) != null && event.getCamera().getFluidInCamera() == FogType.NONE) {
            float[] sky = GargantuaWorldEffects.of(level.dimension()).skyColour(level, (float) event.getPartialTick(), event.getCamera().getPosition().y);
            event.setRed(sky[0]); event.setGreen(sky[1]); event.setBlue(sky[2]);
        } else if (level.dimension().equals(Level.OVERWORLD)) {
            float ascent = (float) EarthSkyRenderer.ascent(event.getCamera().getPosition().y);
            if (ascent > 0) {
                event.setRed(lerp(event.getRed(), event.getRed() * 0.28f + 0.012f, ascent));
                event.setGreen(lerp(event.getGreen(), event.getGreen() * 0.30f + 0.02f, ascent));
                event.setBlue(lerp(event.getBlue(), event.getBlue() * 0.36f + 0.05f, ascent));
                float edge = 1 - Math.clamp((ascent - 0.75f) / 0.25f, 0, 1);
                event.setRed(event.getRed() * edge); event.setGreen(event.getGreen() * edge); event.setBlue(event.getBlue() * edge);
            }
        }
    }
    @SubscribeEvent
    public static void distance(ViewportEvent.RenderFog event) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (level.dimension().equals(CelestialBodies.SPACE)) {
            event.setNearPlaneDistance(100000);
            event.setFarPlaneDistance(1000000);
            event.setCanceled(true);
        } else if (FarGround.shownIn(level) > 0 && event.getMode() == FogRenderer.FogMode.FOG_TERRAIN && event.getType() == FogType.NONE) {
            float shown = FarGround.shownIn(level), far = event.getFarPlaneDistance();
            event.setNearPlaneDistance(lerp(event.getNearPlaneDistance(), far * 8, shown));
            event.setFarPlaneDistance(lerp(far, far * 16, shown));
            event.setCanceled(true);
        } else if (level.dimension().equals(CelestialBodies.MARS_DIMENSION) && event.getMode() == FogRenderer.FogMode.FOG_TERRAIN
                && event.getType() == FogType.NONE) {
            double y = event.getCamera().getPosition().y;
            float far = event.getFarPlaneDistance() * 0.95f, near = Math.min(event.getNearPlaneDistance(), far * 0.6f);
            float height = (float) Math.max(0, y - 70), blend = (float) Math.clamp((y - 160) / 120, 0, 1);
            far = lerp(far, (float) Math.sqrt(far * far + height * height) * 1.05f, blend);
            near = lerp(near, Math.max(near, height * 0.55f), blend);
            float storm = Math.max(MarsDimensionEffects.storm(level, (float) event.getPartialTick()), MarsDustDevils.nearness() * MarsDustDevils.nearness() * 0.85f);
            event.setFarPlaneDistance(lerp(far, Math.min(far, 24 + 40 * (1 - storm)), storm));
            event.setNearPlaneDistance(lerp(near, 0, storm));
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        } else if (level.dimension().equals(CelestialBodies.VENUS_DIMENSION) && event.getMode() == FogRenderer.FogMode.FOG_TERRAIN
                && event.getType() == FogType.NONE) {
            double y = event.getCamera().getPosition().y;
            float haze = (float) (120 + Math.clamp(y - 80, 0, 220) * 0.2);
            float deck = VenusDimensionEffects.inDeck(y), tops = (float) Math.clamp((y - VenusDimensionEffects.DECK_TOP) / 4, 0, 1);
            float inCloud = VenusVolumetricClouds.active() ? 110 : 26;
            float far = Math.min(event.getFarPlaneDistance(), lerp(lerp(haze, inCloud, deck), 40, tops));
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * (0.06f * (1 - deck))));
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        } else if (GiantWorld.is(level.dimension()) && event.getMode() == FogRenderer.FogMode.FOG_TERRAIN
                && event.getType() == FogType.NONE) {
            double y = event.getCamera().getPosition().y;
            float cloud = (float) JupiterWorld.inCloud(y);
            float open = (float) Math.clamp((y - JupiterWorld.DECK_TOPS[0]) / 60, 0, 1);
            float air = lerp(420, event.getFarPlaneDistance(), open), inCloud = JupiterClouds.active() ? 110 : 26;
            float far = Math.min(event.getFarPlaneDistance(), lerp(air, inCloud, cloud));
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * (0.3f * (1 - cloud))));
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        } else if (level.dimension().equals(CelestialBodies.TITAN_DIMENSION) && event.getMode() == FogRenderer.FogMode.FOG_TERRAIN
                && event.getType() == FogType.NONE && !inLiquid(event.getCamera(), level)) {
            double y = event.getCamera().getPosition().y;
            float open = TitanDimensionEffects.clearSky(y);
            float haze = (float) (190 + Math.clamp(y - 90, 0, 400) * 0.35);
            float far = Math.min(event.getFarPlaneDistance(), lerp(haze, 60, open));
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * 0.05f));
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        } else if (GargantuaWorldEffects.of(level.dimension()) != null && GargantuaWorldEffects.of(level.dimension()).fogFar() > 0
                && event.getMode() == FogRenderer.FogMode.FOG_TERRAIN && event.getType() == FogType.NONE) {
            double y = event.getCamera().getPosition().y;
            float haze = GargantuaWorldEffects.of(level.dimension()).fogFar() + (float) Math.max(0, y - 70) * 0.8f;
            float far = Math.min(event.getFarPlaneDistance(), haze);
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * 0.08f));
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        } else if (level.dimension().equals(Level.OVERWORLD) && event.getMode() == FogRenderer.FogMode.FOG_TERRAIN
                && event.getType() == FogType.NONE) {
            double y = event.getCamera().getPosition().y;
            float blend = (float) Math.clamp((y - 200) / 120, 0, 1);
            if (blend <= 0) return;
            blend = blend * blend * (3 - 2 * blend);
            float height = (float) Math.max(0, y - level.getSeaLevel());
            float far = event.getFarPlaneDistance(), near = event.getNearPlaneDistance();
            float hazyFar = (float) Math.sqrt(far * far + height * height) * 1.02f, hazyNear = Math.max(near, height * 0.55f);
            float thin = (float) Math.clamp((EarthSkyRenderer.ascent(y) - 0.6) / 0.35, 0, 1);
            hazyNear = lerp(hazyNear, hazyFar * 0.97f, thin);
            hazyFar = lerp(hazyFar, hazyFar * 1.25f, thin);
            event.setFarPlaneDistance(lerp(far, hazyFar, blend));
            event.setNearPlaneDistance(lerp(near, hazyNear, blend));
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        }
    }
    private static float lerp(float from, float to, float amount) { return from + (to - from) * amount; }
    public static boolean inLiquid(Camera camera, Level level) {
        var at = camera.getBlockPosition();
        var fluid = level.getFluidState(at);
        return !fluid.isEmpty() && camera.getPosition().y < at.getY() + fluid.getHeight(level, at);
    }
    private CosmosFog() {}
}
