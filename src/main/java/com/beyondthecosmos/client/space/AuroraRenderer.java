package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.world.Auroras;
import com.mojang.blaze3d.platform.GlStateManager;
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
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class AuroraRenderer {
    private static final int SLICES = 140;
    private static final float RADIUS = 60;
    private static final float[][] EARTH = {{0.30f, 1.00f, 0.50f}, {0.35f, 0.95f, 0.55f}, {0.75f, 0.25f, 0.65f}};
    private static final float[][] MARS = {{0.40f, 0.95f, 0.50f}, {0.40f, 0.90f, 0.55f}, {0.30f, 0.70f, 0.55f}};
    private static float lastEarth, lastMars;
    public static float lastEarth() { return lastEarth; }
    public static float lastMars() { return lastMars; }
    public static boolean shown() { return CosmosClientConfig.get(CosmosClientConfig.SHOW_AURORAS); }

    static void renderEarth(ClientLevel level, Camera camera, Matrix4f view, float partialTick) {
        Vec3 eye = camera.getPosition();
        float strength = earthStrength(level, eye.x, eye.z, partialTick);
        lastEarth = strength;
        if (strength < 0.01f) return;
        double time = level.getGameTime() + (double) partialTick;
        long seed = Auroras.seenStart(Auroras.Sky.EARTH);
        begin();
        curtains(view, time / 20.0, seed, strength, EARTH, curtainCount(seed), 1f);
        end();
    }

    private static float earthStrength(ClientLevel level, double eyeX, double eyeZ, float partialTick) {
        if (!shown() || !level.dimension().equals(Level.OVERWORLD)) return 0;
        float aurora = Auroras.seen(Auroras.Sky.EARTH, level.getGameTime() + (double) partialTick);
        if (aurora <= 0.002f) return 0;
        float polar = smooth((magneticLatitude(eyeX, eyeZ) - 35) / 25);
        float night = Math.clamp(level.getStarBrightness(partialTick) * 2.2f, 0, 1);
        return aurora * polar * night * (1 - level.getRainLevel(partialTick));
    }
    public static double magneticLatitude(double x, double z) {
        Vec3 here = CelestialBodies.EARTH.bodyDirectionAt(x, z);
        double toPole = PlanetShape.round() ? here.dot(CelestialBodies.EARTH.bodyDirectionAt(0, 0)) : here.y;
        return Math.toDegrees(Math.asin(Math.min(1, Math.abs(toPole))));
    }

    private static ShaderInstance cloudsFade;
    static void setCloudsShader(ShaderInstance loaded) { cloudsFade = loaded; }
    private static float cloudCover = 1;
    private static float[] cloudColour;
    public static float cloudCover(double camX, double camZ, float partialTick) {
        var level = Minecraft.getInstance().level;
        cloudCover = level == null || ShaderPacks.inUse() ? 1 : 1 - earthStrength(level, camX, camZ, partialTick);
        return cloudCover;
    }
    static float packCloudCover(ClientLevel level, double camX, double camZ, float partialTick) {
        return 1 - earthStrength(level, camX, camZ, partialTick);
    }
    static float earthAurora(ClientLevel level, double camX, double camZ, float partialTick) {
        return earthStrength(level, camX, camZ, partialTick);
    }
    static float marsAurora(ClientLevel level, float partialTick) {
        float aurora = Auroras.seen(Auroras.Sky.MARS, level.getGameTime() + (double) partialTick);
        if (aurora <= 0.002f || !shown()) return 0;
        float night = Math.clamp((0.35f - MarsDimensionEffects.daylight(level, partialTick)) / 0.3f, 0, 1);
        return aurora * night * (1 - MarsDimensionEffects.storm(level, partialTick));
    }
    public static boolean beginClouds(double camX, double camZ, float partialTick) {
        float cover = cloudCover(camX, camZ, partialTick);
        if (cover <= 0.002f) return false;
        if (cover < 0.999f) {
            cloudColour = RenderSystem.getShaderColor().clone();
            RenderSystem.setShaderColor(cloudColour[0], cloudColour[1], cloudColour[2], cloudColour[3] * cover);
            fadedDraws++;
        }
        return true;
    }
    public static void endClouds() {
        if (cloudColour == null) return;
        RenderSystem.setShaderColor(cloudColour[0], cloudColour[1], cloudColour[2], cloudColour[3]);
        cloudColour = null;
    }
    public static ShaderInstance cloudShader(ShaderInstance vanilla) {
        if (cloudCover >= 0.999f || cloudsFade == null || vanilla == null || !"rendertype_clouds".equals(vanilla.getName())) return vanilla;
        if (cloudColour != null) RenderSystem.setShaderColor(cloudColour[0], cloudColour[1], cloudColour[2], cloudColour[3]);
        cloudsFade.safeGetUniform("Visible").set(cloudCover);
        return cloudsFade;
    }
    private static int fadedDraws;
    public static float lastCloudCover() { return cloudCover; }
    public static int fadedCloudDraws() { return fadedDraws; }

    public static int curtainCount(long seed) {
        return 1 + (int) (hash(seed, 0, 42) * 7);
    }
    public static double rayDensity(long seed, int curtain) {
        return 25 + hash(seed, curtain, 43) * 105;
    }
    public static Vec3 curtainDirection(long seed, int curtain, double seconds) {
        double azimuth = hash(seed, curtain, 1) * Math.PI * 2 + (hash(seed, curtain, 5) - 0.5) * 0.012 * seconds;
        double elevation = Math.toRadians(14 + hash(seed, curtain, 3) * 26 + (16 + hash(seed, curtain, 4) * 22) * 0.4);
        return new Vec3(Math.cos(elevation) * Math.cos(azimuth), Math.sin(elevation), Math.cos(elevation) * Math.sin(azimuth));
    }

    static void renderMars(ClientLevel level, Matrix4f view, float partialTick) {
        double time = level.getGameTime() + (double) partialTick;
        float aurora = Auroras.seen(Auroras.Sky.MARS, time);
        lastMars = 0;
        if (aurora <= 0.002f || !shown()) return;
        float night = Math.clamp((0.35f - MarsDimensionEffects.daylight(level, partialTick)) / 0.3f, 0, 1);
        float strength = aurora * night * (1 - MarsDimensionEffects.storm(level, partialTick));
        lastMars = strength;
        if (strength < 0.01f) return;
        begin();
        glow(view, time / 20.0, strength);
        curtains(view, time / 20.0, Auroras.seenStart(Auroras.Sky.MARS), strength * 0.35f, MARS, 2, 2.2f);
        end();
    }

    private static void begin() {
        RenderSystem.enableBlend();
        SkyBlend.additive();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }
    private static void end() {
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
    }

    private static void curtains(Matrix4f view, double seconds, long seed, float strength, float[][] palette, int count, float breadth) {
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int k = 0; k < count; k++) {
            double baseAzimuth = hash(seed, k, 1) * Math.PI * 2, span = (1.2 + hash(seed, k, 2)) * Math.min(breadth, 1.6);
            double baseElevation = 14 + hash(seed, k, 3) * 26, height = (16 + hash(seed, k, 4) * 22) * Math.min(breadth, 1.4);
            double drift = (hash(seed, k, 5) - 0.5) * 0.012;
            double[] az = new double[SLICES + 1], el = new double[SLICES + 1], tall = new double[SLICES + 1], bright = new double[SLICES + 1];
            for (int i = 0; i <= SLICES; i++) {
                double s = i / (double) SLICES;
                az[i] = baseAzimuth + drift * seconds + (s - 0.5) * span + 0.08 * Math.sin(s * 5 + seconds * 0.05 + k);
                el[i] = baseElevation + 3.5 * Math.sin(s * 7.1 + seconds * 0.21 + k) + 1.6 * Math.sin(s * 19.3 - seconds * 0.37);
                tall[i] = height * (0.8 + 0.25 * Math.sin(s * 3.3 + seconds * 0.13 + k * 2));
                double rays = noise(s * rayDensity(seed, k) / breadth + seconds * 0.9 + k * 13, seed + k);
                rays = 0.25 + 0.75 * Math.pow(rays, breadth > 1 ? 1.2 : 2.4);
                double pulse = 0.72 + 0.28 * Math.sin(seconds * 0.7 + s * 4 + k);
                bright[i] = strength * rays * pulse * Math.pow(Math.sin(Math.PI * s), 0.6);
            }
            double[] rise = {-1.2, 0, 0, 0, 0}, share = {0, 0, 0.35, 0.7, 1};
            float[] alpha = {0, 1, 0.75f, 0.3f, 0};
            int[] colour = {0, 0, 1, 2, 2};
            for (int row = 0; row < 4; row++) for (int i = 0; i < SLICES; i++) {
                for (int corner = 0; corner < 4; corner++) {
                    int slice = i + (corner == 1 || corner == 2 ? 1 : 0), level = row + (corner >= 2 ? 1 : 0);
                    double elevation = el[slice] + rise[level] + share[level] * tall[slice];
                    vertex(buffer, view, az[slice], elevation, palette[colour[level]], (float) (alpha[level] * bright[slice]));
                }
            }
        }
        draw(buffer);
    }

    private static void glow(Matrix4f view, double seconds, float strength) {
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        double[] rings = {-4, 0, 4, 10, 18, 28, 40, 55, 72, 90};
        int segments = 36;
        for (int ring = 0; ring < rings.length - 1; ring++) for (int segment = 0; segment < segments; segment++) {
            for (int corner = 0; corner < 4; corner++) {
                int r = ring + (corner >= 2 ? 1 : 0), g = segment + (corner == 1 || corner == 2 ? 1 : 0);
                double elevation = rings[r], azimuth = g * 2 * Math.PI / segments;
                double limb = 0.55 + 0.45 * (1 - Math.sin(Math.toRadians(Math.max(0, elevation))));
                double patch = 0.6 + 0.4 * noise(azimuth * 1.3 + seconds * 0.02, 7) * noise(elevation * 0.07 + seconds * 0.015, 11);
                double fade = elevation < 0 ? Math.max(0, 1 + elevation / 4) : 1;
                vertex(buffer, view, azimuth, elevation, MARS[0], (float) (strength * 0.11 * limb * patch * fade));
            }
        }
        draw(buffer);
    }

    private static void vertex(BufferBuilder buffer, Matrix4f view, double azimuth, double elevationDegrees, float[] colour, float alpha) {
        double e = Math.toRadians(elevationDegrees);
        buffer.addVertex(view, (float) (Math.cos(e) * Math.cos(azimuth) * RADIUS), (float) (Math.sin(e) * RADIUS),
                (float) (Math.cos(e) * Math.sin(azimuth) * RADIUS)).setColor(colour[0], colour[1], colour[2], Math.clamp(alpha, 0, 1));
    }
    private static void draw(BufferBuilder buffer) {
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static float smooth(double t) { t = Math.clamp(t, 0, 1); return (float) (t * t * (3 - 2 * t)); }
    private static double noise(double x, long seed) {
        long i = (long) Math.floor(x);
        double f = x - i;
        f = f * f * (3 - 2 * f);
        return hash(seed, i, 99) * (1 - f) + hash(seed, i + 1, 99) * f;
    }
    private static double hash(long seed, long a, int salt) {
        long h = seed * 0x9E3779B97F4A7C15L ^ a * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h ^= h >>> 31; h *= 0x7FB5D329728EA185L; h ^= h >>> 27; h *= 0x81DADEF4BC2DD44DL; h ^= h >>> 33;
        return (h >>> 11) / (double) (1L << 53);
    }
    private AuroraRenderer() {}
}
