package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Venus's sky, light and air. */
public final class VenusDimensionEffects extends CosmosDimensionEffects {
    public static final double DECK_BASE = CelestialBodies.VENUS_CLOUD_BASE, DECK_TOP = CelestialBodies.VENUS_CLOUD_TOPS;
    static final float DIFFUSE = 0.55f, NIGHT = 0.025f;
    static final float[] HAZE = {0.80f, 0.53f, 0.25f}, DECK = {0.88f, 0.74f, 0.47f}, TOPS = {0.97f, 0.92f, 0.79f},
            DUSK = {0.58f, 0.28f, 0.10f};
    private static long litTick = Long.MIN_VALUE;
    private static float litPartial = Float.NaN, daylight = 1, twilight;

    public static float daylight(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return daylight;
    }
    static float twilight(ClientLevel level, float partialTick) {
        update(level, partialTick);
        return twilight;
    }
    private static void update(ClientLevel level, float partialTick) {
        if (level.getGameTime() == litTick && partialTick == litPartial) return;
        litTick = level.getGameTime(); litPartial = partialTick;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        SpaceScene scene = SpaceScene.from(level, camera, partialTick);
        double sun = scene.directionToLocal(scene.sunDirection()).y, y = camera.getPosition().y;
        double diffuse = diffuseShare(sun), direct = directShare(sun);
        double cloudy = DIFFUSE + (0.9 - DIFFUSE) * smooth((y - DECK_BASE) / (DECK_TOP - DECK_BASE));
        double below = NIGHT + (cloudy - NIGHT) * diffuse, above = NIGHT + (1 - NIGHT) * direct;
        daylight = (float) (below + (above - below) * clearSky(y));
        twilight = (float) twilightShare(sun);
        double steadyBelow = NIGHT + (cloudy - NIGHT) * 0.5, steadyAbove = NIGHT + (1 - NIGHT) * 0.5;
        daylight = CalmSky.light(daylight, (float) (steadyBelow + (steadyAbove - steadyBelow) * clearSky(y)));
        twilight *= CalmSky.shown();
    }
    static double diffuseShare(double sun) { return smooth((sun + 0.25) / 0.6); }
    static double directShare(double sun) { return smooth((sun + 0.05) / 0.25); }
    static double twilightShare(double sun) { return Math.exp(-(sun - 0.02) * (sun - 0.02) / 0.03); }
    public static final double OWN_SKY_TOP = 1024;
    public static float clearSky(double y) {
        double exit = Math.min(CelestialBodies.VENUS.exitAltitude(), OWN_SKY_TOP);
        return (float) smooth((y - DECK_TOP) / Math.max(1, exit - 4 - DECK_TOP));
    }
    public static float inDeck(double y) {
        return (float) (smooth((y - DECK_BASE) / 30) * (1 - smooth((y - DECK_TOP + 12) / 12)));
    }

    static float[] skyColour(ClientLevel level, float partialTick, double y) {
        float day = daylight(level, partialTick), dusk = twilight(level, partialTick);
        float lit = Math.max(0, (day - NIGHT) / (1 - NIGHT));
        float deck = inDeck(y), tops = y > DECK_TOP - 12 ? (float) smooth((y - DECK_TOP + 12) / 12) : 0;
        float[] colour = new float[3];
        for (int i = 0; i < 3; i++) {
            float haze = HAZE[i] + (DUSK[i] - HAZE[i]) * dusk * 0.7f;
            float c = haze + (DECK[i] - haze) * deck;
            c += (TOPS[i] - c) * tops;
            colour[i] = c * Math.min(1, lit * 1.25f) * 0.97f + 0.004f;
        }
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

    public static int sunDiscsDrawn;
    public static float lastSunDisc;

    static void drawSky(ClientLevel level, Camera camera, Matrix4f view, Matrix4f projection, float partialTick, SpaceScene scene) {
        double y = camera.getPosition().y;
        float clear = clearSky(y), day = daylight(level, partialTick);
        Vec3 sun = scene.directionToLocal(scene.sunDirection());
        float glow = (1 - clear) * (float) smooth((sun.y + 0.2) / 0.5) * (0.30f + 0.25f * inDeck(y));
        if (glow > 0.004f) cloudGlow(view, sun, glow);
        lastSunDisc = clear;
        if (clear <= 0.004f) return;
        upperSky(view, clear);
        SpaceSkyRenderer.renderStars(scene, view, clear * Math.clamp(1 - day * 1.4f, 0, 1));
        SpaceSkyRenderer.renderSun(scene, view, clear, 1, 1, 1);
        sunDiscsDrawn++;
        SpaceSkyRenderer.renderBodies(scene, camera, partialTick, view, projection, clear * Math.clamp(1 - day * 0.8f, 0.2f, 1), true);
    }

    static void cloudGlow(Matrix4f view, Vec3 sun, float strength) {
        Vec3 normal = sun.normalize();
        Vec3 right = normal.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = normal.cross(right).normalize();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        SkyBlend.additive();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int rings = 12, segments = 36;
        for (int ring = 0; ring < rings; ring++) for (int segment = 0; segment < segments; segment++) {
            double a0 = ring * 1.4 / rings, a1 = (ring + 1) * 1.4 / rings;
            double b0 = segment * 2 * Math.PI / segments, b1 = (segment + 1) * 2 * Math.PI / segments;
            glowVertex(buffer, view, normal, right, up, a0, b0, strength);
            glowVertex(buffer, view, normal, right, up, a1, b0, strength);
            glowVertex(buffer, view, normal, right, up, a1, b1, strength);
            glowVertex(buffer, view, normal, right, up, a0, b1, strength);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }
    private static void glowVertex(BufferBuilder buffer, Matrix4f view, Vec3 normal, Vec3 right, Vec3 up,
                                   double angle, double around, float strength) {
        Vec3 direction = normal.scale(Math.cos(angle)).add(right.scale(Math.sin(angle) * Math.cos(around))).add(up.scale(Math.sin(angle) * Math.sin(around)));
        double edge = Math.exp(-1.4 / 0.38);
        double fall = (Math.exp(-angle / 0.38) - edge) / (1 - edge) * (direction.y < 0 ? Math.max(0, 1 + direction.y * 3) : 1);
        Vec3 point = direction.scale(90);
        buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z).setColor(1f, 0.86f, 0.58f, (float) (fall * strength));
    }

    static void upperSky(Matrix4f view, float clear) {
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        SkyBlend.over();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int rings = 8, segments = 32;
        for (int ring = 0; ring < rings; ring++) for (int segment = 0; segment < segments; segment++) {
            double e0 = ring * (Math.PI / 2) / rings, e1 = (ring + 1) * (Math.PI / 2) / rings;
            double b0 = segment * 2 * Math.PI / segments, b1 = (segment + 1) * 2 * Math.PI / segments;
            domeVertex(buffer, view, e0, b0, clear);
            domeVertex(buffer, view, e1, b0, clear);
            domeVertex(buffer, view, e1, b1, clear);
            domeVertex(buffer, view, e0, b1, clear);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }
    private static void domeVertex(BufferBuilder buffer, Matrix4f view, double elevation, double around, float clear) {
        Vec3 point = new Vec3(Math.cos(elevation) * Math.cos(around), Math.sin(elevation), Math.cos(elevation) * Math.sin(around)).scale(95);
        double dark = smooth(elevation / 0.9) * clear;
        buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z).setColor(0.02f, 0.03f, 0.07f, (float) Math.min(1, dark * 1.05));
    }

    @Override public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightLevel,
                                               float skyLightLevel, int pixelX, int pixelY, Vector3f colors) {
        float block = LightTexture.getBrightness(level.dimensionType(), pixelX) * blockLightLevel;
        float sky = LightTexture.getBrightness(level.dimensionType(), pixelY) * daylight(level, partialTicks);
        double y = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y;
        float warm = 1 - clearSky(y);
        colors.set(block + sky,
                block * ((block * 0.6f + 0.4f) * 0.6f + 0.4f) + sky * (1 - 0.18f * warm),
                block * (block * block * 0.6f + 0.4f) + sky * (1 - 0.46f * warm));
        colors.lerp(new Vector3f(0.75f, 0.75f, 0.75f), 0.04f);
        float darken = Minecraft.getInstance().gameRenderer.getDarkenWorldAmount(partialTicks);
        if (darken > 0) colors.lerp(new Vector3f(colors).mul(0.7f, 0.6f, 0.6f), darken);
    }

    static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
}
