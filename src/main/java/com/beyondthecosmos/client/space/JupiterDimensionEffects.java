package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.JupiterWorld;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The sky, light and air of Jupiter's own world. */
public final class JupiterDimensionEffects extends CosmosDimensionEffects {
    static final float NIGHT = 0.02f;
    static float[] SKY = {0.76f, 0.81f, 0.86f}, CREAM = {0.94f, 0.91f, 0.84f}, TAN = {0.78f, 0.66f, 0.50f},
            TAWNY = {0.70f, 0.50f, 0.32f}, DUSKY = {0.45f, 0.36f, 0.30f}, WATER = {0.34f, 0.37f, 0.42f}, ABYSS = {0.09f, 0.09f, 0.11f},
            DUSK = {0.55f, 0.30f, 0.14f};
    private static final float[][] JUPITER_COLOURS = {SKY, CREAM, TAN, TAWNY, DUSKY, WATER, ABYSS, DUSK},
            SATURN_COLOURS = {{0.86f, 0.84f, 0.74f}, {0.97f, 0.91f, 0.73f}, {0.82f, 0.70f, 0.45f}, {0.72f, 0.56f, 0.30f},
                    {0.46f, 0.38f, 0.26f}, {0.36f, 0.38f, 0.40f}, {0.09f, 0.09f, 0.10f}, {0.58f, 0.34f, 0.14f}};
    static void look(boolean saturn) {
        float[][] colours = saturn ? SATURN_COLOURS : JUPITER_COLOURS;
        SKY = colours[0]; CREAM = colours[1]; TAN = colours[2]; TAWNY = colours[3]; DUSKY = colours[4]; WATER = colours[5]; ABYSS = colours[6]; DUSK = colours[7];
        MURK = saturn ? 0.5f : 0.25f;
        MURK_BELOW = saturn ? 0.72f : 0.67f;
        FAR_SEA_LIGHT = saturn ? 0.85f : 0.4f;
        FAR_SEA_SHOWN = saturn ? 0.5f : 0.3f;
        litTick = Long.MIN_VALUE;
    }
    static float MURK = 0.25f, MURK_BELOW = 0.67f;
    private static float FAR_SEA_LIGHT = 0.4f, FAR_SEA_SHOWN = 0.3f;
    static float farSeaLight() { return FAR_SEA_LIGHT + (1 - FAR_SEA_LIGHT) * (float) ExitView.share(); }
    static float farSeaShown() { return FAR_SEA_SHOWN + (1 - FAR_SEA_SHOWN) * (float) ExitView.share(); }
    private static long litTick = Long.MIN_VALUE;
    private static float litPartial = Float.NaN, daylight = 1, twilight, ringShade = 1;
    public static float ringShade(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return ringShade;
    }

    public static float daylight(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return daylight;
    }
    static float twilight(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return twilight;
    }
    private static void update(ClientLevel level, float partialTick) {
        GiantLook.use(level);
        if (level.getGameTime() == litTick && partialTick == litPartial) return;
        litTick = level.getGameTime(); litPartial = partialTick;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        SpaceScene scene = SpaceScene.from(level, camera, partialTick);
        double sun = scene.directionToLocal(scene.sunDirection()).y, y = camera.getPosition().y;
        double open = sunshine(y);
        double share = VenusDimensionEffects.diffuseShare(sun) + (VenusDimensionEffects.directShare(sun) - VenusDimensionEffects.diffuseShare(sun)) * open;
        ringShade = 1;
        if (GiantLook.saturn()) {
            var giant = GiantLook.body();
            double time = level.getGameTime() + (double) partialTick;
            Vec3 place = giant.toBodyDirection(scene.observerPosition().subtract(giant.center(time)), time);
            ringShade = (float) SaturnRings.shadow(place, giant.toBodyDirection(scene.sunFrom(giant), time), giant.halfSize());
            share *= 1 - (1 - ringShade) * (0.35 + 0.65 * open);
        }
        double most = Math.max(NIGHT, JupiterWorld.lightAt(y));
        double inStorm = JupiterLightning.inThunderhead(camera.getPosition(), level.getGameTime() + (double) partialTick);
        most = Math.max(NIGHT, most * (1 - 0.4 * inStorm));
        share += (VenusDimensionEffects.diffuseShare(sun) - share) * inStorm;
        daylight = (float) (NIGHT + (most - NIGHT) * share);
        twilight = (float) VenusDimensionEffects.twilightShare(sun);
        daylight = CalmSky.light(daylight, (float) (NIGHT + (most - NIGHT) * 0.5));
        twilight *= CalmSky.shown();
    }
    public static float sunshine(double y) {
        return (float) VenusDimensionEffects.smooth((y - JupiterWorld.DECK_BASES[0]) / (JupiterWorld.DECK_TOPS[0] - JupiterWorld.DECK_BASES[0]));
    }
    public static float clearSky(double y) {
        double exit = GiantLook.body().exitAltitude();
        return (float) VenusDimensionEffects.smooth((y - JupiterWorld.DECK_TOPS[0]) / Math.max(1, exit - 4 - JupiterWorld.DECK_TOPS[0]));
    }

    static float[] airColour(double y, float[] band) {
        float[] colour = new float[3];
        double under0 = VenusDimensionEffects.smooth((JupiterWorld.DECK_TOPS[0] - y) / (JupiterWorld.DECK_TOPS[0] - JupiterWorld.DECK_BASES[0]));
        double under1 = VenusDimensionEffects.smooth((JupiterWorld.DECK_TOPS[1] - y) / (JupiterWorld.DECK_TOPS[1] - JupiterWorld.DECK_BASES[1]));
        double under2 = VenusDimensionEffects.smooth((JupiterWorld.DECK_TOPS[2] - y) / (JupiterWorld.DECK_TOPS[2] - JupiterWorld.DECK_BASES[2]));
        double d0 = JupiterWorld.inDeck(0, y), d1 = JupiterWorld.inDeck(1, y), d2 = JupiterWorld.inDeck(2, y);
        for (int i = 0; i < 3; i++) {
            double air = SKY[i] * band[i];
            air += (TAN[i] - air) * under0;
            air += (DUSKY[i] - air) * under1;
            air += (ABYSS[i] - air) * under2;
            air += (CREAM[i] * band[i] * MURK - air) * d0;
            air += (TAWNY[i] * MURK_BELOW - air) * d1;
            air += (WATER[i] * MURK_BELOW - air) * d2;
            colour[i] = (float) air;
        }
        return colour;
    }
    static float[] airColour(Vec3 at, float[] band, double gameTime) {
        float[] colour = airColour(at.y, band);
        float in = JupiterLightning.inThunderhead(at, gameTime);
        if (in > 0) for (int i = 0; i < 3; i++) colour[i] += (CREAM[i] * band[i] * MURK - colour[i]) * in;
        return colour;
    }
    static float[] skyColour(ClientLevel level, float partialTick, double y) {
        float day = daylight(level, partialTick), dusk = twilight(level, partialTick);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float[] colour = airColour(new Vec3(eye.x, y, eye.z), JupiterBands.under(level, eye), level.getGameTime() + (double) partialTick);
        float most = (float) Math.max(NIGHT, JupiterWorld.lightAt(y));
        float lit = Math.max(0, (day - NIGHT) / (1 - NIGHT)), open = clearSky(y) * 0.5f + 0.5f * (float) VenusDimensionEffects.smooth((y - JupiterWorld.DECK_BASES[0]) / 128);
        for (int i = 0; i < 3; i++) {
            float c = colour[i] + (DUSK[i] - colour[i]) * dusk * 0.6f * open;
            colour[i] = c * Math.min(1, lit / Math.max(most, 0.05f) * (0.35f + 0.65f * most)) * 0.97f + 0.003f;
        }
        float[] flash = JupiterLightning.glow(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), level.getGameTime() + (double) partialTick);
        float share = 0.3f + 0.7f * (float) JupiterWorld.inCloud(y);
        for (int i = 0; i < 3; i++) colour[i] = Math.min(1, colour[i] + flash[i] * share);
        return colour;
    }

    @Override public SkyType skyType() {
        return ShaderPacks.inUse() ? SkyType.NORMAL : super.skyType();
    }

    @Override public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f view,
                                       Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        if (ShaderPacks.inUse()) return false;
        SpaceSkyRenderer.begin();
        try {
            drawSky(level, camera, view, projection, partialTick, SpaceScene.from(level, camera, partialTick));
        } finally {
            SpaceSkyRenderer.end(setupFog);
        }
        return true;
    }

    static void drawSky(ClientLevel level, Camera camera, Matrix4f view, Matrix4f projection, float partialTick, SpaceScene scene) {
        double y = camera.getPosition().y;
        float clear = clearSky(y), day = daylight(level, partialTick);
        Vec3 sun = scene.directionToLocal(scene.sunDirection());
        float glow = (1 - clear) * (float) VenusDimensionEffects.smooth((sun.y + 0.2) / 0.5) * 0.34f * (float) JupiterWorld.lightAt(y);
        if (glow > 0.004f) VenusDimensionEffects.cloudGlow(view, sun, glow);
        if (y <= JupiterWorld.DECK_TOPS[0]) return;
        if (clear > 0.004f) {
            VenusDimensionEffects.upperSky(view, clear);
            SpaceSkyRenderer.renderStars(scene, view, clear * Math.clamp(1 - day * 1.4f, 0, 1));
        }
        SpaceSkyRenderer.renderSun(scene, view, Math.max(clear, (float) VenusDimensionEffects.smooth((y - JupiterWorld.DECK_TOPS[0]) / 40)), 1, 1, 1);
        SpaceSkyRenderer.renderBodies(scene, camera, partialTick, view, projection, clear * Math.clamp(1 - day * 0.8f, 0.2f, 1), false);
    }

    @Override public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightLevel,
                                               float skyLightLevel, int pixelX, int pixelY, Vector3f colors) {
        float block = LightTexture.getBrightness(level.dimensionType(), pixelX) * blockLightLevel;
        float sky = LightTexture.getBrightness(level.dimensionType(), pixelY) * daylight(level, partialTicks);
        double y = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y;
        float[] air = airColour(y, JupiterBands.WHITE);
        float brightest = Math.max(air[0], Math.max(air[1], air[2]));
        float warm = 1 - clearSky(y);
        float green = 1 - warm * (1 - air[1] / brightest), blue = 1 - warm * (1 - air[2] / brightest);
        colors.set(block + sky,
                block * ((block * 0.6f + 0.4f) * 0.6f + 0.4f) + sky * green,
                block * (block * block * 0.6f + 0.4f) + sky * blue);
        colors.lerp(new Vector3f(0.75f, 0.75f, 0.75f), 0.04f);
        float[] flash = JupiterLightning.glow(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), level.getGameTime() + (double) partialTicks);
        float open = LightTexture.getBrightness(level.dimensionType(), pixelY) * 1.3f;
        colors.add(flash[0] * open, flash[1] * open, flash[2] * open);
        float darken = Minecraft.getInstance().gameRenderer.getDarkenWorldAmount(partialTicks);
        if (darken > 0) colors.lerp(new Vector3f(colors).mul(0.7f, 0.6f, 0.6f), darken);
    }
}
