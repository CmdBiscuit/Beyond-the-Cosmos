package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.world.GargantuaLandforms;
import com.beyondthecosmos.world.IcyMoonLandforms;
import com.beyondthecosmos.world.MarsGeography;
import com.beyondthecosmos.world.MercuryLandforms;
import com.beyondthecosmos.world.MoonLandforms;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** Realistic planets built of blocks. */
public final class VoxelPlanets {
    private static ShaderInstance shader;
    static void setShader(ShaderInstance loaded) { shader = loaded; }

    static final int BLOCKS = 224;
    static final int DATUM = VoxelAtlas.DATUM;

    private record World(CelestialBody body, Supplier<VoxelAtlas.Spec> spec, double step, double levelOfRadius,
                         double far, double near, float sky, float[] wall) {}
    private static World ground(CelestialBody body, VoxelAtlas.Ground ground, double step, double far, float sky, float[] wall) {
        return new World(body, () -> VoxelAtlas.Spec.ground(ground, step), step, 0, far, 1, sky, wall);
    }
    private static World asteroid(CelestialBody body) {
        return new World(body, () -> relief(body, 10), 0, 0.006, 1, 1, 0.035f, new float[] {0.80f, 0.79f, 0.78f});
    }
    private static World jupiterMoon(CelestialBody body, int levels, float[] wall) {
        return new World(body, () -> relief(body, levels), 0, 0.0015, 1.3, 1, 0.035f, wall);
    }
    private static final float[] GREY = {0.78f, 0.78f, 0.80f}, ICE = {0.82f, 0.85f, 0.90f};
    private static final List<World> WORLDS = List.of(
            ground(CelestialBodies.MARS, VoxelPlanets::marsGround, 4, 3, 0.07f, new float[] {0.80f, 0.70f, 0.64f}),
            ground(CelestialBodies.MOON, (x, y, z) -> MoonLandforms.DATUM + MoonLandforms.at(x, y, z).height(), 6, 1.3, 0.035f, GREY),
            ground(CelestialBodies.MERCURY, (x, y, z) -> MercuryLandforms.DATUM + MercuryLandforms.at(x, y, z).height(), 6, 1.7, 0.035f,
                    new float[] {0.80f, 0.78f, 0.76f}),
            ground(CelestialBodies.RHEA, (x, y, z) -> IcyMoonLandforms.at(IcyMoonLandforms.RHEA, x, y, z).height(), 6, 1.3, 0.035f, ICE),
            ground(CelestialBodies.DIONE, (x, y, z) -> IcyMoonLandforms.at(IcyMoonLandforms.DIONE, x, y, z).height(), 6, 1.3, 0.035f, ICE),
            ground(CelestialBodies.IAPETUS, (x, y, z) -> IcyMoonLandforms.at(IcyMoonLandforms.IAPETUS, x, y, z).height(), 6, 1.3, 0.035f,
                    new float[] {0.82f, 0.82f, 0.84f}),
            new World(CelestialBodies.EARTH, VoxelAtlas.Spec::earth, 10, 0, 5, 1, 0.06f, new float[] {0.78f, 0.74f, 0.70f}),
            asteroid(CelestialBodies.CERES), asteroid(CelestialBodies.VESTA), asteroid(CelestialBodies.PALLAS), asteroid(CelestialBodies.HYGIEA),
            jupiterMoon(CelestialBodies.IO, 4, new float[] {0.82f, 0.78f, 0.68f}), jupiterMoon(CelestialBodies.EUROPA, 16, ICE),
            jupiterMoon(CelestialBodies.GANYMEDE, 16, new float[] {0.80f, 0.79f, 0.78f}),
            jupiterMoon(CelestialBodies.CALLISTO, 4, new float[] {0.80f, 0.78f, 0.76f}),
            ground(CelestialBodies.PANTAGRUEL, (x, y, z) -> GargantuaLandforms.surface(GargantuaLandforms.Planet.PANTAGRUEL, x, y, z), 1, 3, 0.08f,
                    new float[] {0.80f, 0.82f, 0.82f}),
            ground(CelestialBodies.PANURGE, (x, y, z) -> GargantuaLandforms.surface(GargantuaLandforms.Planet.PANURGE, x, y, z), 6, 1.5, 0.05f, ICE),
            ground(CelestialBodies.THELEME, (x, y, z) -> GargantuaLandforms.surface(GargantuaLandforms.Planet.THELEME, x, y, z), 5, 2, 0.06f,
                    new float[] {0.80f, 0.70f, 0.62f}));

    private static final class Built {
        volatile int texture;
        volatile int lowest = DATUM, highest = DATUM;
    }
    private static final Map<CelestialBody, Built> BUILT = new ConcurrentHashMap<>();

    private static @Nullable World world(CelestialBody body) {
        for (World world : WORLDS) if (world.body == body) return world;
        return null;
    }
    static boolean builds(CelestialBody body) { return world(body) != null; }
    static boolean shown(CelestialBody body) {
        Built built = BUILT.get(body);
        return built != null && built.texture != 0 && shader != null && CosmosClientConfig.BLOCK_PLANETS.get();
    }
    public static boolean shaderLoaded() { return shader != null; }
    public static boolean ready(CelestialBody body) {
        Built built = BUILT.get(body);
        return built != null && built.texture != 0;
    }
    public static int[] levels(CelestialBody body) {
        Built built = BUILT.get(body);
        return built == null ? new int[] {DATUM, DATUM} : new int[] {built.lowest, built.highest};
    }
    public static List<CelestialBody> worlds() { return WORLDS.stream().map(World::body).toList(); }

    private static double marsGround(double x, double y, double z) {
        CelestialBody mars = CelestialBodies.MARS;
        double ground = mars.halfSize() * mars.surfaceScale(), limit = Math.toRadians(89.5);
        double latitude = Math.clamp(Math.asin(Math.clamp(y, -1, 1)), -limit, limit);
        return MarsGeography.landform(Math.atan2(-z, x) * ground, -ground * asinh(Math.tan(latitude)));
    }
    private static double asinh(double v) { return Math.log(v + Math.sqrt(v * v + 1)); }

    private static VoxelAtlas.Spec relief(CelestialBody body, int levels) {
        var location = CelestialBodies.id("textures/environment/realistic/" + body.id() + "_relief.png");
        try (var in = Minecraft.getInstance().getResourceManager().getResourceOrThrow(location).open()) {
            byte[] bytes = in.readAllBytes();
            ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                data.put(bytes).flip();
                IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), channels = stack.mallocInt(1);
                ByteBuffer pixels = STBImage.stbi_load_from_memory(data, w, h, channels, 1);
                if (pixels == null) throw new IOException(STBImage.stbi_failure_reason());
                try {
                    float[] map = new float[w.get(0) * h.get(0)];
                    for (int k = 0; k < map.length; k++) map[k] = (pixels.get(k) & 0xff) / 255f;
                    return VoxelAtlas.Spec.relief(map, w.get(0), h.get(0), 0, levels);
                } finally {
                    STBImage.stbi_image_free(pixels);
                }
            } finally {
                MemoryUtil.memFree(data);
            }
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.warn("Could not read {}'s relief: its blocks flat", body.id(), failed);
            return VoxelAtlas.Spec.relief(new float[] {0}, 1, 1, 0, 0);
        }
    }

    static void build(CelestialBody body, ByteBuffer photo, int width, int height) {
        World world = world(body);
        if (world == null) return;
        long start = System.nanoTime();
        var result = PlanetShape.as(PlanetShape.ROUND, () -> VoxelAtlas.build(BLOCKS, photo, width, height,
                Math.toRadians(body.mapLongitudeOffset()), world.spec.get()));
        var done = new CompletableFuture<Void>();
        Built built = new Built();
        built.lowest = result.lowest();
        built.highest = result.highest();
        RenderSystem.recordRenderCall(() -> {
            try {
                built.texture = upload(result.levels(), 3 * BLOCKS, 2 * BLOCKS);
                BUILT.put(body, built);
            } finally {
                done.complete(null);
            }
        });
        done.join();
        BeyondTheCosmos.LOGGER.info("{}'s blocks laid out ({} a face, levels {} to {}) in {} ms", body.id(), BLOCKS, result.lowest(),
                result.highest(), (System.nanoTime() - start) / 1_000_000);
    }
    static void letGo(CelestialBody body) {
        Built built = BUILT.remove(body);
        if (built != null && built.texture != 0) GlStateManager._deleteTexture(built.texture);
    }
    private static int upload(byte[][] levels, int width, int height) {
        int id = GlStateManager._genTexture();
        GlStateManager._bindTexture(id);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
        for (int k = 0; k < levels.length; k++) {
            ByteBuffer pixels = MemoryUtil.memAlloc(levels[k].length);
            try {
                pixels.put(levels[k]).flip();
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, k, GL11.GL_RGBA8, width >> k, height >> k, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            } finally {
                MemoryUtil.memFree(pixels);
            }
        }
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, levels.length - 1);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        return id;
    }

    static double exaggeration(CelestialBody body, double above) {
        World world = world(body);
        if (world == null) return 1;
        double t = Math.clamp((above - 2 * body.launchClearance()) / (0.35 * body.halfSize()), 0, 1);
        return world.near + (world.far - world.near) * t * t * (3 - 2 * t);
    }
    static double radius(CelestialBody body) {
        return body.halfSize();
    }
    static double topOver(CelestialBody body, SpaceScene scene) {
        World world = world(body);
        Built built = BUILT.get(body);
        if (world == null || built == null || !shown(body)) return 0;
        double r = radius(body);
        double above = scene.observerPosition().distanceTo(body.center(scene.gameTime())) - r;
        return (built.highest - DATUM) * level(world, body, r, above);
    }
    private static double level(World world, CelestialBody body, double radius, double above) {
        double plain = world.levelOfRadius > 0 ? world.levelOfRadius : world.step / body.surfaceScale() / radius;
        return plain * exaggeration(body, above);
    }

    static boolean draw(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha, @Nullable float[] underfoot, double exposure,
                        int photo, float red, float green, float blue) {
        World world = world(body);
        Built built = BUILT.get(body);
        if (world == null || built == null) return false;
        double time = scene.gameTime(), radius = radius(body);
        Vec3 fromCentre = scene.observerPosition().subtract(body.center(time));
        double above = fromCentre.length() - radius;
        double level = level(world, body, radius, above);
        double top = 1 + (built.highest - DATUM + 0.5) * level + 1.0e-5;
        if (!RoundPlanets.sphere(shader, scene, view, body, fromCentre.scale(-1), radius * top, scene.sunFrom(body), true)) return false;
        Vec3 eye = body.toBodyDirection(fromCentre, time).scale(1 / radius);
        shader.safeGetUniform("VoxelEye").set((float) eye.x, (float) eye.y, (float) eye.z);
        shader.safeGetUniform("Voxel").set((float) BLOCKS, (float) DATUM, (float) level, 1f);
        shader.safeGetUniform("VoxelLevels").set((float) built.lowest, (float) built.highest);
        double near = 0;
        if (underfoot != null) near = (Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 - 8) / body.surfaceScale() / radius;
        shader.safeGetUniform("VoxelNear").set((float) Math.max(near, 0));
        shader.safeGetUniform("LonOffset").set((float) Math.toRadians(body.mapLongitudeOffset()));
        shader.safeGetUniform("LightModel").set(PlanetLight.airless(body) ? 1f : 0f);
        shader.safeGetUniform("SkyLight").set(world.sky);
        shader.safeGetUniform("WallTint").set(world.wall[0], world.wall[1], world.wall[2]);
        shader.safeGetUniform("Exposure").set((float) (RoundPlanets.photoExposure(exposure) * PlanetLight.sunShare(body, scene.sunFrom(body), time)));
        RoundPlanets.twilight(shader, body);
        shader.safeGetUniform("FlatLight").set(underfoot == null ? 1 : underfoot[0], underfoot == null ? 1 : underfoot[1],
                underfoot == null ? 1 : underfoot[2], underfoot == null ? 0f : 1f);
        shader.safeGetUniform("BaseColor").set(red, green, blue);
        shader.safeGetUniform("Loaded").set(photo != 0 ? 1f : 0f);
        RenderSystem.setShaderTexture(0, photo);
        RenderSystem.setShaderTexture(1, built.texture);
        RoundPlanets.draw(shader, alpha, false);
        return true;
    }

    private VoxelPlanets() {}
}
