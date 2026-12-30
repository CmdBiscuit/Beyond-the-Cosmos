package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** The skies of Gargantua's three planets. */
public final class GargantuaWorldEffects extends CosmosDimensionEffects {
    private record Look(float[] day, float[] dusk, float[] night, float light, float starsByDay, float haze, float fogFar) {}
    private static final Look PANTAGRUEL = new Look(new float[] {0.62f, 0.74f, 0.74f}, new float[] {0.55f, 0.42f, 0.30f}, new float[] {0.010f, 0.012f, 0.016f},
            1.0f, 0f, 0.55f, 420),
            PANURGE = new Look(new float[] {0.10f, 0.14f, 0.24f}, new float[] {0.20f, 0.13f, 0.15f}, new float[] {0f, 0f, 0.005f},
                    0.9f, 0.45f, 0.12f, 0),
            THELEME = new Look(new float[] {0.52f, 0.62f, 0.78f}, new float[] {0.60f, 0.40f, 0.28f}, new float[] {0.008f, 0.008f, 0.014f},
                    0.8f, 0.05f, 0.35f, 0);
    static final float NIGHT = 0.025f;

    private final CelestialBody planet;
    private final Look look;
    private long litTick = Long.MIN_VALUE;
    private float litPartial = Float.NaN, daylight = 1, twilight, day = 1;

    public GargantuaWorldEffects(CelestialBody planet) {
        this.planet = planet;
        this.look = planet == CelestialBodies.PANTAGRUEL ? PANTAGRUEL : planet == CelestialBodies.PANURGE ? PANURGE : THELEME;
        EFFECTS.put(planet.surfaceDimension(), this);
    }
    private static final Map<ResourceKey<Level>, GargantuaWorldEffects> EFFECTS = new HashMap<>();

    @Nullable public static CelestialBody planetOf(ResourceKey<Level> dimension) {
        var effects = EFFECTS.get(dimension);
        return effects == null ? null : effects.planet;
    }
    @Nullable static GargantuaWorldEffects of(ResourceKey<Level> dimension) { return EFFECTS.get(dimension); }

    public static double haze(CelestialBody planet, double y) {
        var effects = EFFECTS.get(planet.surfaceDimension());
        float haze = effects == null ? 0 : effects.look.haze;
        return haze * (1 - thinned(planet, y));
    }
    private static double thinned(CelestialBody planet, double y) {
        return Math.clamp((y - 120) / Math.max(1, planet.exitAltitude() - 4 - 120), 0, 1);
    }

    private void update(ClientLevel level, float partialTick) {
        if (level.getGameTime() == litTick && partialTick == litPartial) return;
        litTick = level.getGameTime(); litPartial = partialTick;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        SpaceScene scene = SpaceScene.from(level, camera, partialTick);
        double sun = scene.directionToLocal(scene.sunDirection()).y;
        double out = scene.observerPosition().distanceTo(Gargantua.ORIGIN);
        double spread = Math.min(0.9, Gargantua.DISK_OUTER * Gargantua.HORIZON / Math.max(1, out));
        double t = Math.clamp((sun + spread + 0.04) / (2 * spread + 0.12), 0, 1);
        day = (float) (t * t * (3 - 2 * t));
        daylight = NIGHT + (look.light - NIGHT) * day;
        twilight = (float) Math.exp(-sun * sun / (0.02 + spread * spread * 0.5));
        daylight = CalmSky.light(daylight, (NIGHT + look.light) / 2);
        day = CalmSky.light(day, 0.5f);
        twilight *= CalmSky.shown();
    }

    float daylight(ClientLevel level, float partialTick) { update(level, partialTick); return daylight; }
    float stars(ClientLevel level, float partialTick) {
        update(level, partialTick);
        double y = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y;
        float open = (float) thinned(planet, y);
        float byDay = look.starsByDay + (1 - look.starsByDay) * open;
        return 1 - day * (1 - byDay);
    }
    float[] skyColour(ClientLevel level, float partialTick, double y) {
        update(level, partialTick);
        float open = (float) thinned(planet, y);
        float[] colour = new float[3];
        for (int i = 0; i < 3; i++) {
            float lit = look.day[i] + (look.dusk[i] - look.day[i]) * Math.min(1, twilight * 0.8f);
            float c = look.night[i] + (lit - look.night[i]) * Math.min(1, day * 1.05f);
            colour[i] = c * (1 - 0.94f * open);
        }
        return colour;
    }
    float fogFar() { return look.fogFar; }

    @Override public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightLevel,
                                               float skyLightLevel, int pixelX, int pixelY, Vector3f colors) {
        float block = LightTexture.getBrightness(level.dimensionType(), pixelX) * blockLightLevel;
        float sky = LightTexture.getBrightness(level.dimensionType(), pixelY) * daylight(level, partialTicks);
        colors.set(block + sky,
                block * ((block * 0.6f + 0.4f) * 0.6f + 0.4f) + sky * 0.94f,
                block * (block * block * 0.6f + 0.4f) + sky * 0.84f);
        colors.lerp(new Vector3f(0.75f, 0.75f, 0.75f), 0.04f);
        float darken = Minecraft.getInstance().gameRenderer.getDarkenWorldAmount(partialTicks);
        if (darken > 0) colors.lerp(new Vector3f(colors).mul(0.7f, 0.6f, 0.6f), darken);
    }
}
