package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.compat.ShaderPackOverlay;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.GiantWorld;
import com.beyondthecosmos.space.JupiterWorld;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Jupiter's three decks of cloud as real 3D clouds, in Jupiter's own world. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class JupiterClouds {
    static double wind() { return GiantLook.wind(); }
    private static final int STORM_STEPS = 220;
    private static final float[] HAZE = {0, 0.5f, 1 / 5000f};
    private static final double VENUS_BASE = 330;
    private static int drawn;
    private static final int[] deckDrawn = new int[3];

    public static int drawn() { return drawn; }
    public static int drawn(int deck) { return deckDrawn[deck]; }

    public static boolean active() {
        var level = Minecraft.getInstance().level;
        return level != null && GiantWorld.is(level.dimension()) && CosmosClientConfig.get(CosmosClientConfig.GIANT_STORM_CLOUDS)
                && VenusVolumetricClouds.ready();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        var level = Minecraft.getInstance().level;
        if (level == null || !GiantWorld.is(level.dimension())) return;
        GiantLook.use(level);
        boolean pack = ShaderPacks.inUse();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            if (pack) ShaderPackOverlay.rememberFog();
            else draw(event);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && pack) {
            ShaderPackOverlay.draw(event, () -> draw(event));
        }
    }

    static boolean seen(int k, double y) {
        if (y <= JupiterWorld.DECK_TOPS[k] + 80 && y >= JupiterWorld.DECK_BASES[k] - 80) return true;
        if (y > JupiterWorld.DECK_TOPS[k]) {
            for (int j = 0; j < k; j++) if (y > JupiterWorld.DECK_BASES[j]) return false;
        } else {
            for (int j = k + 1; j < 3; j++) if (y < JupiterWorld.DECK_TOPS[j]) return false;
        }
        return true;
    }

    private static void draw(RenderLevelStageEvent event) {
        var game = Minecraft.getInstance();
        if (!active()) return;
        float fade = 1 - (float) ExitView.share();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = event.getCamera().getPosition();
        var scene = SpaceScene.from(game.level, event.getCamera(), partial);
        Vec3 sun = ShaderPacks.inUse() ? PackSky.packSun(game.level, partial) : scene.directionToLocal(scene.sunDirection()).normalize();
        double diffuse = VenusDimensionEffects.diffuseShare(sun.y), direct = VenusDimensionEffects.directShare(sun.y),
                dusk = VenusDimensionEffects.twilightShare(sun.y) * CalmSky.shown();
        float[] band = JupiterBands.under(game.level, eye);
        boolean calm = GiantLook.saturn();
        float night = JupiterDimensionEffects.NIGHT;
        double time = game.level.getGameTime() + (double) partial;
        float[] flashPlaces = new float[16], flashLights = new float[16];
        float[] air = JupiterDimensionEffects.skyColour(game.level, partial, eye.y);
        float[] hazeLight = {air[0], air[1], air[2], ShaderPacks.inUse() ? 0 : 1};
        boolean any = false;
        for (int k = 0; k < 3; k++) {
            if (!seen(k, eye.y) || k == 0 && fade <= 0.004f) continue;
            float[] sunLight = new float[3], sky = new float[3], top = new float[3], base = new float[3], ground = new float[3];
            if (k == 0) {
                float lit = (float) (night + (1 - night) * diffuse);
                float[] white = {1.0f, 0.985f, 0.95f}, amber = {1.0f, 0.62f, 0.32f}, shade = {0.042f, 0.052f, 0.082f}, open = {0.11f, 0.12f, 0.14f};
                if (calm) {
                    white = new float[] {1.0f, 0.96f, 0.86f};
                    shade = new float[] {0.20f, 0.18f, 0.13f};
                    open = new float[] {0.20f, 0.19f, 0.16f};
                    direct *= JupiterDimensionEffects.ringShade(game.level, partial);
                }
                for (int i = 0; i < 3; i++) {
                    sunLight[i] = (white[i] + (amber[i] - white[i]) * (float) dusk * 0.8f) * band[i] * (float) direct * 0.9f;
                    sky[i] = open[i] * (float) direct * 0.32f;
                    top[i] = (shade[i] * band[i] + (JupiterDimensionEffects.DUSK[i] - shade[i] * band[i]) * (float) dusk * 0.45f) * lit;
                    float deck = JupiterDimensionEffects.CREAM[i] * band[i];
                    base[i] = (deck + (JupiterDimensionEffects.DUSK[i] - deck) * (float) dusk * 0.6f) * lit * JupiterDimensionEffects.MURK;
                    ground[i] = JupiterDimensionEffects.TAN[i] * lit * 0.12f;
                }
            } else {
                float most = k == 1 ? 0.6f : 0.33f, lit = (float) (night + (most - night) * diffuse);
                float[] cloud = k == 1 ? JupiterDimensionEffects.TAWNY : JupiterDimensionEffects.WATER;
                float[] above = k == 1 ? JupiterDimensionEffects.TAN : JupiterDimensionEffects.DUSKY;
                float[] below = k == 1 ? JupiterDimensionEffects.DUSKY : JupiterDimensionEffects.ABYSS;
                for (int i = 0; i < 3; i++) {
                    sky[i] = above[i] * lit * 0.9f;
                    top[i] = cloud[i] * lit * 0.95f;
                    base[i] = cloud[i] * lit * 0.75f * JupiterDimensionEffects.MURK_BELOW;
                    ground[i] = below[i] * lit * 0.15f;
                }
            }
            JupiterLightning.fill(k, eye, time, 1 - 0.55f * (float) direct * (k == 0 ? 1 : 0.5f), flashPlaces, flashLights);
            var storms = new VenusVolumetricClouds.Storms(JupiterLightning.TOWERS[k], k, JupiterLightning.shaderClock(), 1, STORM_STEPS, flashPlaces, flashLights, hazeLight, calm ? 1 : 0);
            VenusVolumetricClouds.deck(event, VENUS_BASE - JupiterWorld.DECK_BASES[k], sun, sunLight, sky, top, base, ground, k == 0 ? fade : 1, wind(), HAZE, storms);
            deckDrawn[k]++;
            any = true;
        }
        if (any) {
            drawn++;
            var projection = RenderSystem.getProjectionMatrix();
            JupiterLightning.drawBolts(eye, time, 2.0f / (Math.abs(projection.m11()) * game.getMainRenderTarget().height), fade);
        }
    }

    private JupiterClouds() {}
}
